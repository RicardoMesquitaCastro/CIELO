package br.com.cielo.portabilidade.operacao.service;

import br.com.cielo.portabilidade.agenda.domain.ParcelaDesconto;
import br.com.cielo.portabilidade.agenda.repository.ParcelaDescontoRepository;
import br.com.cielo.portabilidade.autorizacao.repository.AutorizacaoRepository;
import br.com.cielo.portabilidade.central.*;
import br.com.cielo.portabilidade.operacao.api.*;
import br.com.cielo.portabilidade.operacao.domain.*;
import br.com.cielo.portabilidade.operacao.repository.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class OperacaoService {

    private final OperacaoPortabilidadeRepository operacaoRepository;
    private final EventoOperacaoRepository eventoRepository;
    private final ParcelaDescontoRepository parcelaRepository;
    private final AutorizacaoRepository autorizacaoRepository;
    private final CentralMockService central;
    private final CentralAssinaturaService assinaturaService;

    public OperacaoService(
            OperacaoPortabilidadeRepository operacaoRepository,
            EventoOperacaoRepository eventoRepository,
            ParcelaDescontoRepository parcelaRepository,
            AutorizacaoRepository autorizacaoRepository,
            CentralMockService central,
            CentralAssinaturaService assinaturaService) {

        this.operacaoRepository = operacaoRepository;
        this.eventoRepository = eventoRepository;
        this.parcelaRepository = parcelaRepository;
        this.autorizacaoRepository = autorizacaoRepository;
        this.central = central;
        this.assinaturaService = assinaturaService;
    }

    public ResultadoSolicitacao solicitar(
            OperacaoRequest request,
            String chaveIdempotencia) {

        if (chaveIdempotencia == null ||
                chaveIdempotencia.isBlank() ||
                chaveIdempotencia.length() > 100) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Chave de idempotencia obrigatoria."
            );
        }

        Set<String> parcelasSolicitadas =
            new HashSet<>(request.parcelas());

        if (parcelasSolicitadas.size() != request.parcelas().size()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "A solicitacao contem parcelas duplicadas."
            );
        }

        // Idempotencia: mesma chave e mesmo conteúdo não gera nova operação.
        var existente = operacaoRepository
            .findByChaveIdempotencia(chaveIdempotencia);

        if (existente.isPresent()) {
            OperacaoPortabilidade operacao = existente.get();

            boolean mesmaSolicitacao =
                operacao.getBeneficiarioId().equals(request.beneficiarioId()) &&
                operacao.getParcelas().equals(parcelasSolicitadas) &&
                operacao.getCredorCessionario().equals(request.credorCessionario()) &&
                operacao.getBanco().equals(request.contaRecebimento().banco()) &&
                operacao.getAgencia().equals(request.contaRecebimento().agencia()) &&
                operacao.getConta().equals(request.contaRecebimento().conta());

            if (!mesmaSolicitacao) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Chave de idempotencia utilizada com outra solicitacao."
                );
            }

            return new ResultadoSolicitacao(
                OperacaoResponse.from(operacao, "Solicitacao ja registrada."),
                false
            );
        }

        // Verificação de autorização.
        boolean autorizado =
            autorizacaoRepository.existsByBeneficiarioIdAndStatus(
                request.beneficiarioId(),
                "AUTORIZADA"
            );

        if (!autorizado) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Beneficiario sem autorizacao."
            );
        }

        // Verificação de existência, titularidade e elegibilidade.
        List<ParcelaDesconto> parcelas =
            parcelaRepository.findByBeneficiarioIdAndParcelaIdIn(
                request.beneficiarioId(),
                request.parcelas()
            );

        if (parcelas.size() != parcelasSolicitadas.size()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Uma ou mais parcelas nao pertencem ao beneficiario."
            );
        }

        boolean todasElegiveis = parcelas.stream()
            .allMatch(p -> "ABERTA".equalsIgnoreCase(p.getStatus()));

        if (!todasElegiveis) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Existem parcelas que nao estao elegiveis."
            );
        }

        var conta = request.contaRecebimento();

        OperacaoPortabilidade operacao =
            new OperacaoPortabilidade(
                request.beneficiarioId(),
                chaveIdempotencia,
                request.credorCessionario(),
                conta.banco(),
                conta.agencia(),
                conta.conta(),
                parcelasSolicitadas
            );

        operacao = operacaoRepository.saveAndFlush(operacao);

        eventoRepository.save(new EventoOperacao(
            operacao,
            "SOLICITACAO_RECEBIDA",
            "Solicitacao de portabilidade registrada.",
            null
        ));

        // Montagem e assinatura da mensagem destinada à Central Mock.
        CentralSolicitacao mensagem = new CentralSolicitacao(
            request.beneficiarioId(),
            request.parcelas(),
            request.credorCessionario(),
            conta.banco(),
            conta.agencia(),
            conta.conta()
        );

        String assinatura = assinaturaService.assinar(mensagem);

        try {
            CentralResposta resposta =
                central.registrar(mensagem, assinatura);

            operacao.registrarProtocolo(resposta.protocolo());
            operacao = operacaoRepository.save(operacao);

            eventoRepository.save(new EventoOperacao(
                operacao,
                "ENVIADA_CENTRAL",
                "Central recebeu a solicitacao.",
                "Protocolo: " + resposta.protocolo()
            ));

            return new ResultadoSolicitacao(
                OperacaoResponse.from(
                    operacao,
                    "Solicitacao aceita pela Central. Aguardando confirmacao."
                ),
                false
            );

        } catch (ResponseStatusException e) {

            operacao.atualizarStatus(StatusOperacao.REJEITADA);
            operacao = operacaoRepository.save(operacao);

            eventoRepository.save(new EventoOperacao(
                operacao,
                "FALHA_INTEGRACAO",
                "Falha ao enviar solicitacao para a Central.",
                e.getReason()
            ));

            return new ResultadoSolicitacao(
                OperacaoResponse.from(
                    operacao,
                    "Falha de integracao: " + e.getReason()
                ),
                true
            );
        }
    }

    public record ResultadoSolicitacao(
        OperacaoResponse operacao,
        boolean falhaIntegracao
    ) {}
}