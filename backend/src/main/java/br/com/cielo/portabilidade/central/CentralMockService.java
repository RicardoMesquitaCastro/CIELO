package br.com.cielo.portabilidade.central;

import br.com.cielo.portabilidade.operacao.domain.StatusOperacao;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Service
public class CentralMockService {

    private final CentralAssinaturaService assinaturaService;

    private final ConcurrentHashMap<String, StatusOperacao> operacoes =
        new ConcurrentHashMap<>();

    private final ScheduledExecutorService executor =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "central-mock");
            thread.setDaemon(true);
            return thread;
        });

    public CentralMockService(
            CentralAssinaturaService assinaturaService) {
        this.assinaturaService = assinaturaService;
    }

    public CentralResposta registrar(
            CentralSolicitacao solicitacao,
            String assinatura) {

        if (!assinaturaService.verificar(solicitacao, assinatura)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Assinatura HMAC invalida."
            );
        }

        if ("SIMULAR_FALHA".equalsIgnoreCase(
                solicitacao.credorCessionario())) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Central temporariamente indisponivel."
            );
        }

        String protocolo = UUID.randomUUID().toString();

        operacoes.put(protocolo, StatusOperacao.PENDENTE);

        StatusOperacao resultado =
            "SIMULAR_REJEICAO".equalsIgnoreCase(
                solicitacao.credorCessionario()
            )
            ? StatusOperacao.REJEITADA
            : StatusOperacao.CONFIRMADA;

        executor.schedule(
            () -> operacoes.replace(
                protocolo,
                StatusOperacao.PENDENTE,
                resultado
            ),
            4,
            TimeUnit.SECONDS
        );

        return new CentralResposta(protocolo, "PENDENTE");
    }

    public StatusOperacao consultar(String protocolo) {

        StatusOperacao status = operacoes.get(protocolo);

        if (status == null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Protocolo nao encontrado na Central."
            );
        }

        return status;
    }
}