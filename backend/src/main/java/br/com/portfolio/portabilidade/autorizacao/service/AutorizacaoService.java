package br.com.portfolio.portabilidade.autorizacao.service;

import br.com.portfolio.portabilidade.autorizacao.domain.Autorizacao;
import br.com.portfolio.portabilidade.autorizacao.repository.AutorizacaoRepository;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AutorizacaoService {

    private final AutorizacaoRepository repository;
    private final EntityManager entityManager;
    private final TransactionTemplate transacao;

    public AutorizacaoService(AutorizacaoRepository repository, EntityManager entityManager,
            PlatformTransactionManager gerenciador) {
        this.repository = repository;
        this.entityManager = entityManager;
        this.transacao = new TransactionTemplate(gerenciador);
    }

    public Autorizacao registrar(String beneficiarioId, String convenioId) {
        var existente =
            repository.findFirstByBeneficiarioIdAndConvenioIdAndStatusOrderByCriadaEmAscIdAsc(
                beneficiarioId, convenioId, "AUTORIZADA");
        if (existente.isPresent()) {
            return existente.get();
        }
        var nova = new Autorizacao(beneficiarioId, convenioId);
        try {
            transacao.executeWithoutResult(status -> {
                entityManager.persist(nova);
                repository.flush();
            });
            return repository.findById(nova.getId()).orElseThrow();
        } catch (DataIntegrityViolationException concorrencia) {
            return repository
                .findFirstByBeneficiarioIdAndConvenioIdAndStatusOrderByCriadaEmAscIdAsc(
                    beneficiarioId, convenioId, "AUTORIZADA")
                .orElseThrow(() -> concorrencia);
        }
    }
}
