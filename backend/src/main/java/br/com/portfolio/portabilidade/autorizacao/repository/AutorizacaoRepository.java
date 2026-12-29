package br.com.portfolio.portabilidade.autorizacao.repository;

import br.com.portfolio.portabilidade.autorizacao.domain.Autorizacao;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface AutorizacaoRepository
        extends JpaRepository<Autorizacao, UUID> {

    Optional<Autorizacao> findFirstByBeneficiarioIdAndConvenioIdAndStatusOrderByCriadaEmAscIdAsc(
        String beneficiarioId, String convenioId, String status
    );

    boolean existsByBeneficiarioIdAndStatus(
        String beneficiarioId,
        String status
    );

    boolean existsByBeneficiarioIdAndConvenioIdAndStatus(
        String beneficiarioId, String convenioId, String status
    );
}
