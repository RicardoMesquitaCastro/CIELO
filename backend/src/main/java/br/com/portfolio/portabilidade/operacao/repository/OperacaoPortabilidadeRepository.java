package br.com.portfolio.portabilidade.operacao.repository;

import br.com.portfolio.portabilidade.operacao.domain.OperacaoPortabilidade;
import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperacaoPortabilidadeRepository extends JpaRepository<OperacaoPortabilidade, UUID> {

    Optional<OperacaoPortabilidade> findByChaveIdempotencia(String chaveIdempotencia);

    Optional<OperacaoPortabilidade> findByProtocolo(String protocolo);

    List<OperacaoPortabilidade> findAllByOrderBySolicitadaEmDescIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OperacaoPortabilidade o where o.id = :id")
    Optional<OperacaoPortabilidade> bloquear(@Param("id") UUID id);

    @Query("""
        select o.id from OperacaoPortabilidade o
        where o.status = :status and (o.proximaTentativaEm is null or o.proximaTentativaEm <= :agora)
        order by o.solicitadaEm, o.id
        """)
    List<UUID> buscarAgendadas(@Param("status") StatusOperacao status, @Param("agora") Instant agora);

    @Query("""
        select count(distinct o.id) from OperacaoPortabilidade o join o.parcelas parcela
        where o.status in :estados and parcela in :parcelas
        """)
    long contarReservas(@Param("estados") Collection<StatusOperacao> estados,
        @Param("parcelas") Collection<String> parcelas);
}
