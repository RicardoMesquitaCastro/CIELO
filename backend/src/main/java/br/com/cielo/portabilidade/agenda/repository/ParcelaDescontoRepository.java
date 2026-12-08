package br.com.cielo.portabilidade.agenda.repository;

import br.com.cielo.portabilidade.agenda.domain.ParcelaDesconto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ParcelaDescontoRepository
        extends JpaRepository<ParcelaDesconto, UUID> {

    List<ParcelaDesconto> findByBeneficiarioIdOrderByDataDescontoAsc(
        String beneficiarioId
    );

    List<ParcelaDesconto> findByBeneficiarioIdAndParcelaIdIn(
        String beneficiarioId,
        List<String> parcelaIds
    );
}