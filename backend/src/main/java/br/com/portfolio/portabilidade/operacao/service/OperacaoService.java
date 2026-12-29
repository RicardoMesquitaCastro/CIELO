package br.com.portfolio.portabilidade.operacao.service;

import br.com.portfolio.portabilidade.agenda.domain.ParcelaDesconto;
import br.com.portfolio.portabilidade.agenda.repository.ParcelaDescontoRepository;
import br.com.portfolio.portabilidade.autorizacao.repository.AutorizacaoRepository;
import br.com.portfolio.portabilidade.central.*;
import br.com.portfolio.portabilidade.operacao.api.*;
import br.com.portfolio.portabilidade.operacao.domain.*;
import br.com.portfolio.portabilidade.operacao.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static br.com.portfolio.portabilidade.operacao.domain.StatusOperacao.*;

@Service
public class OperacaoService {

    private static final int LIMITE_FALHAS = 4;

    private final OperacaoPortabilidadeRepository operacoes;
    private final EventoOperacaoRepository eventos;
    private final ParcelaDescontoRepository parcelas;
    private final AutorizacaoRepository autorizacoes;
    private final CentralMockService central;
    private final CentralAssinaturaService assinatura;
    private final TransactionTemplate transacao;
    private final long intervaloConsultaMs;
    private final long backoffInicialMs;

    public OperacaoService(OperacaoPortabilidadeRepository operacoes, EventoOperacaoRepository eventos,
            ParcelaDescontoRepository parcelas, AutorizacaoRepository autorizacoes,
            CentralMockService central, CentralAssinaturaService assinatura,
            PlatformTransactionManager gerenciador,
            @Value("${portabilidade.consulta-ms:1000}") long intervaloConsultaMs,
            @Value("${portabilidade.backoff-inicial-ms:1000}") long backoffInicialMs) {
        this.operacoes = operacoes;
        this.eventos = eventos;
        this.parcelas = parcelas;
        this.autorizacoes = autorizacoes;
        this.central = central;
        this.assinatura = assinatura;
        this.transacao = new TransactionTemplate(gerenciador);
        this.intervaloConsultaMs = intervaloConsultaMs;
        this.backoffInicialMs = backoffInicialMs;
    }

    public ResultadoSolicitacao solicitar(OperacaoRequest request, String chave) {
        if (chave == null || chave.isBlank() || chave.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Informe uma chave de idempotencia de ate 100 caracteres.");
        }
        if (new HashSet<>(request.parcelas()).size() != request.parcelas().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A solicitacao contem parcelas duplicadas.");
        }

        var conta = request.contaRecebimento();
        var mensagem = new CentralSolicitacao(request.beneficiarioId(), request.parcelas(),
            request.credorCessionario(), conta.banco(), conta.agencia(), conta.conta(), chave);

        try {
            return transacao.execute(status -> criarOuRepetir(mensagem));
        } catch (DataIntegrityViolationException concorrencia) {
            // A restricao unica tambem cobre requisicoes concorrentes com parcelas disjuntas.
            return transacao.execute(status -> operacoes.findByChaveIdempotencia(chave)
                .map(existente -> repetir(existente, mensagem))
                .orElseThrow(() -> concorrencia));
        }
    }

    private ResultadoSolicitacao criarOuRepetir(CentralSolicitacao mensagem) {
        var existente = operacoes.findByChaveIdempotencia(mensagem.chaveIdempotencia());
        if (existente.isPresent()) {
            return repetir(existente.get(), mensagem);
        }

        var selecionadas = parcelas.findByBeneficiarioIdAndParcelaIdInOrderByParcelaId(
            mensagem.beneficiarioId(), mensagem.parcelas());
        existente = operacoes.findByChaveIdempotencia(mensagem.chaveIdempotencia());
        if (existente.isPresent()) {
            return repetir(existente.get(), mensagem);
        }
        validarParcelas(mensagem, selecionadas);

        var operacao = operacoes.saveAndFlush(new OperacaoPortabilidade(
            mensagem.beneficiarioId(), mensagem.chaveIdempotencia(), mensagem.credorCessionario(),
            mensagem.banco(), mensagem.agencia(), mensagem.conta(), Set.copyOf(mensagem.parcelas())));
        registrar(operacao, "SOLICITACAO_RECEBIDA", "Solicitacao de portabilidade registrada.", null);

        boolean enviada = integrar(operacao);
        return new ResultadoSolicitacao(resposta(operacao), !enviada);
    }

    private void validarParcelas(CentralSolicitacao mensagem, List<ParcelaDesconto> selecionadas) {
        if (!autorizacoes.existsByBeneficiarioIdAndStatus(mensagem.beneficiarioId(), "AUTORIZADA")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Beneficiario sem autorizacao.");
        }
        if (selecionadas.size() != mensagem.parcelas().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Uma ou mais parcelas nao pertencem ao beneficiario.");
        }
        boolean autorizado = selecionadas.stream().map(ParcelaDesconto::getConvenioId).distinct()
            .allMatch(convenio -> autorizacoes.existsByBeneficiarioIdAndConvenioIdAndStatus(
                mensagem.beneficiarioId(), convenio, "AUTORIZADA"));
        if (!autorizado) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ha parcelas de convenio sem autorizacao.");
        }
        var hoje = LocalDate.now();
        boolean elegiveis = selecionadas.stream()
            .allMatch(p -> "ABERTA".equalsIgnoreCase(p.getStatus()) && p.getDataDesconto().isAfter(hoje));
        if (!elegiveis) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Selecione parcelas abertas com data futura.");
        }
        if (operacoes.contarReservas(List.of(PENDENTE, FALHA_INTEGRACAO), mensagem.parcelas()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Uma ou mais parcelas estao reservadas por outra operacao.");
        }
    }

    private ResultadoSolicitacao repetir(OperacaoPortabilidade operacao, CentralSolicitacao solicitada) {
        if (!mensagemDe(operacao).equals(solicitada)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Chave de idempotencia utilizada com outra solicitacao.");
        }
        return new ResultadoSolicitacao(resposta(operacao), operacao.getStatus() == FALHA_INTEGRACAO
            || (operacao.getStatus() == PENDENTE && operacao.getProtocolo() == null));
    }

    @Transactional
    public void processar(UUID id) {
        var operacao = operacoes.bloquear(id).orElse(null);
        if (operacao == null || operacao.getStatus() != PENDENTE
                || (operacao.getProximaTentativaEm() != null
                    && operacao.getProximaTentativaEm().isAfter(Instant.now()))) {
            return;
        }
        integrar(operacao);
    }

    private boolean integrar(OperacaoPortabilidade operacao) {
        boolean envio = operacao.getProtocolo() == null;
        registrar(operacao, envio ? "TENTATIVA_ENVIO" : "TENTATIVA_CONSULTA",
            "Tentativa " + (operacao.getFalhasConsecutivas() + 1) + " na etapa atual.",
            operacao.getProtocolo());

        try {
            if (envio) {
                var mensagem = mensagemDe(operacao);
                var retorno = central.registrar(mensagem, assinatura.assinar(mensagem));
                if (!assinatura.verificarResposta(retorno) || retorno.protocolo().isBlank()
                        || retorno.status() != PENDENTE) {
                    return registrarFalha(operacao, "Resposta inesperada no envio a Central.");
                }
                operacao.registrarProtocolo(retorno.protocolo());
                registrar(operacao, "ENVIADA_CENTRAL", "Protocolo recebido. Central em estado PENDENTE.",
                    retorno.protocolo());
            } else {
                var protocolo = operacao.getProtocolo();
                var resposta = central.consultar(protocolo, assinatura.assinarConsulta(protocolo));
                if (!assinatura.verificarResposta(resposta) || !protocolo.equals(resposta.protocolo())) {
                    return registrarFalha(operacao, "Resposta inesperada na consulta a Central.");
                }
                var retorno = resposta.status();
                if (retorno != PENDENTE && retorno != CONFIRMADA && retorno != REJEITADA) {
                    return registrarFalha(operacao, "Resposta inesperada na consulta a Central.");
                }
                registrar(operacao, "RESPOSTA_CENTRAL", "Resultado da consulta a Central.", retorno.name());
                if (retorno != PENDENTE) {
                    return concluir(operacao, retorno);
                }
            }
        } catch (ResponseStatusException e) {
            return registrarFalha(operacao, e.getStatusCode().value() + " " + e.getReason());
        }

        operacao.agendar(Instant.now().plusMillis(intervaloConsultaMs), 0);
        return true;
    }

    private boolean concluir(OperacaoPortabilidade operacao, StatusOperacao resultado) {
        if (resultado == CONFIRMADA) {
            var selecionadas = parcelas.findByBeneficiarioIdAndParcelaIdInOrderByParcelaId(
                operacao.getBeneficiarioId(), List.copyOf(operacao.getParcelas()));
            if (selecionadas.size() != operacao.getParcelas().size()) {
                return registrarFalha(operacao,
                    "Parcelas da operacao indisponiveis para efetivar a confirmacao.");
            }
            selecionadas.forEach(p -> p.confirmarPortabilidade(
                operacao.getBanco(), operacao.getAgencia(), operacao.getConta()));
        }
        transicionar(operacao, resultado);
        return true;
    }

    private boolean registrarFalha(OperacaoPortabilidade operacao, String detalhe) {
        registrar(operacao, "FALHA_INTEGRACAO", "Falha ao integrar com a Central.", detalhe);
        int falhas = operacao.getFalhasConsecutivas() + 1;
        if (falhas >= LIMITE_FALHAS) {
            transicionar(operacao, FALHA_INTEGRACAO);
        } else {
            long atraso = backoffInicialMs * (1L << (falhas - 1));
            operacao.agendar(Instant.now().plusMillis(atraso), falhas);
        }
        return false;
    }

    private void transicionar(OperacaoPortabilidade operacao, StatusOperacao resultado) {
        operacao.atualizarStatus(resultado);
        registrar(operacao, "TRANSICAO", "PENDENTE -> " + resultado, null);
    }

    private CentralSolicitacao mensagemDe(OperacaoPortabilidade operacao) {
        return new CentralSolicitacao(operacao.getBeneficiarioId(), List.copyOf(operacao.getParcelas()),
            operacao.getCredorCessionario(), operacao.getBanco(), operacao.getAgencia(),
            operacao.getConta(), operacao.getChaveIdempotencia());
    }

    private void registrar(OperacaoPortabilidade operacao, String tipo, String descricao, String retorno) {
        eventos.save(new EventoOperacao(operacao, tipo, descricao, retorno));
    }

    @Transactional(readOnly = true)
    public OperacaoResponse consultar(UUID id) {
        return resposta(encontrar(id));
    }

    @Transactional(readOnly = true)
    public List<OperacaoResponse> listar() {
        return operacoes.findAllByOrderBySolicitadaEmDescIdAsc().stream().map(this::resposta).toList();
    }

    @Transactional(readOnly = true)
    public List<EventoOperacaoResponse> historico(UUID id) {
        encontrar(id);
        return eventos.findByOperacaoIdOrderByOcorridoEmAsc(id).stream()
            .map(EventoOperacaoResponse::from).toList();
    }

    private OperacaoPortabilidade encontrar(UUID id) {
        return operacoes.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Operacao de portabilidade nao encontrada."));
    }

    private OperacaoResponse resposta(OperacaoPortabilidade operacao) {
        String mensagem = switch (operacao.getStatus()) {
            case PENDENTE -> operacao.getProtocolo() == null
                ? "Solicitacao registrada. Aguardando reenvio automatico a Central."
                : "Solicitacao aceita pela Central. Aguardando confirmacao.";
            case CONFIRMADA -> "Portabilidade confirmada. Conta de recebimento atualizada.";
            case REJEITADA -> "Portabilidade rejeitada pela Central. Parcelas liberadas.";
            case FALHA_INTEGRACAO -> "Limite de tentativas atingido. Parcelas reservadas para conciliacao.";
        };
        return OperacaoResponse.from(operacao, mensagem);
    }

    public record ResultadoSolicitacao(OperacaoResponse operacao, boolean falhaIntegracao) {}
}
