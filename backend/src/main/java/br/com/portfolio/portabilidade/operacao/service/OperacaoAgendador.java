package br.com.portfolio.portabilidade.operacao.service;

import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;
import br.com.portfolio.portabilidade.operacao.repository.OperacaoPortabilidadeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class OperacaoAgendador {

    private static final Logger LOG = LoggerFactory.getLogger(OperacaoAgendador.class);

    private final OperacaoPortabilidadeRepository operacoes;
    private final OperacaoService service;

    public OperacaoAgendador(OperacaoPortabilidadeRepository operacoes, OperacaoService service) {
        this.operacoes = operacoes;
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${portabilidade.agendador-ms:500}",
        initialDelayString = "${portabilidade.agendador-atraso-inicial-ms:500}")
    public void processarPendentes() {
        for (var id : operacoes.buscarAgendadas(StatusOperacao.PENDENTE, Instant.now())) {
            try {
                service.processar(id);
            } catch (RuntimeException e) {
                LOG.error("Falha ao processar operacao de portabilidade {}", id, e);
            }
        }
    }
}
