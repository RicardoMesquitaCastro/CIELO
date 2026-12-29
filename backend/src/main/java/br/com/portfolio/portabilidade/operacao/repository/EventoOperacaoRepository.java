package br.com.portfolio.portabilidade.operacao.repository;

import br.com.portfolio.portabilidade.operacao.domain.EventoOperacao;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface EventoOperacaoRepository
        extends JpaRepository<EventoOperacao, UUID> {

    List<EventoOperacao> findByOperacaoIdOrderByOcorridoEmAsc(UUID operacaoId);
}