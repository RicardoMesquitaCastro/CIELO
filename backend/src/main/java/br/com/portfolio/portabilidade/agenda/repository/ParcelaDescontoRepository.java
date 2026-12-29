package br.com.portfolio.portabilidade.agenda.repository;

import br.com.portfolio.portabilidade.agenda.domain.ParcelaDesconto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.UUID;

public interface ParcelaDescontoRepository
        extends JpaRepository<ParcelaDesconto, UUID> {

    boolean existsByParcelaId(String parcelaId);

    List<ParcelaDesconto> findByBeneficiarioIdOrderByDataDescontoAsc(
        String beneficiarioId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ParcelaDesconto> findByBeneficiarioIdAndParcelaIdInOrderByParcelaId(
        String beneficiarioId,
        List<String> parcelaIds
    );
}
