package br.com.portfolio.portabilidade.central;

import br.com.portfolio.portabilidade.autorizacao.domain.Autorizacao;
import br.com.portfolio.portabilidade.autorizacao.service.AutorizacaoService;
import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CentralMockService {

    private final CentralAssinaturaService assinaturaService;
    private final AutorizacaoService autorizacaoService;
    private final long atrasoMillis;
    private final ConcurrentHashMap<String, Registro> registros = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Registro> protocolos = new ConcurrentHashMap<>();

    public CentralMockService(CentralAssinaturaService assinaturaService, AutorizacaoService autorizacaoService,
            @Value("${central.mock.atraso-ms:4000}") long atrasoMillis) {
        this.assinaturaService = assinaturaService;
        this.autorizacaoService = autorizacaoService;
        this.atrasoMillis = atrasoMillis;
    }

    public Autorizacao registrarAutorizacao(String beneficiarioId, String convenioId) {
        return autorizacaoService.registrar(beneficiarioId, convenioId);
    }

    public CentralResposta registrar(CentralSolicitacao solicitacao, String assinatura) {
        if (!assinaturaService.verificar(solicitacao, assinatura)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assinatura HMAC invalida.");
        }

        var novo = new Registro(solicitacao, UUID.randomUUID().toString(),
            Instant.now().plusMillis(atrasoMillis));

        var registro = registros.compute(solicitacao.chaveIdempotencia(), (chave, anterior) -> {
            if (anterior != null) {
                if (!anterior.solicitacao().equals(solicitacao)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Chave de idempotencia da Central ja utilizada com outro conteudo.");
                }
                return anterior;
            }
            if (simula(solicitacao, "SIMULAR_FALHA") || simula(solicitacao, "SIMULAR_INDISPONIBILIDADE")) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Central temporariamente indisponivel.");
            }
            protocolos.put(novo.protocolo(), novo);
            return novo;
        });

        if (registro == novo && simula(solicitacao, "SIMULAR_TIMEOUT")) {
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                "Tempo de resposta esgotado apos o registro na Central.");
        }
        return assinaturaService.assinarResposta(registro.protocolo(), StatusOperacao.PENDENTE);
    }

    public CentralResposta consultar(String protocolo, String assinatura) {
        if (!assinaturaService.verificarConsulta(protocolo, assinatura)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assinatura HMAC invalida.");
        }
        var registro = protocolos.get(protocolo);
        if (registro == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Protocolo nao encontrado na Central.");
        }
        if (simula(registro.solicitacao(), "SIMULAR_RESPOSTA_INESPERADA")) {
            return null;
        }
        if (Instant.now().isBefore(registro.resultadoDisponivelEm())) {
            return assinaturaService.assinarResposta(protocolo, StatusOperacao.PENDENTE);
        }
        if (simula(registro.solicitacao(), "SIMULAR_REJEICAO")) {
            return assinaturaService.assinarResposta(protocolo, StatusOperacao.REJEITADA);
        }
        return assinaturaService.assinarResposta(protocolo, StatusOperacao.CONFIRMADA);
    }

    private boolean simula(CentralSolicitacao solicitacao, String cenario) {
        return cenario.equalsIgnoreCase(solicitacao.credorCessionario());
    }

    private record Registro(CentralSolicitacao solicitacao, String protocolo, Instant resultadoDisponivelEm) {}
}
