package br.com.cielo.portabilidade.operacao.repository;

import br.com.cielo.portabilidade.operacao.domain.OperacaoPortabilidade;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface OperacaoPortabilidadeRepository
        extends JpaRepository<OperacaoPortabilidade, UUID> {

    Optional<OperacaoPortabilidade> findByChaveIdempotencia(
        String chaveIdempotencia
    );

    Optional<OperacaoPortabilidade> findByProtocolo(String protocolo);
}