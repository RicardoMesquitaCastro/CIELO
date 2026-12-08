package br.com.cielo.portabilidade.autorizacao.service;

import br.com.cielo.portabilidade.autorizacao.domain.Autorizacao;
import br.com.cielo.portabilidade.autorizacao.repository.AutorizacaoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AutorizacaoService {

    private final AutorizacaoRepository repository;

    public AutorizacaoService(AutorizacaoRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Autorizacao registrar(String beneficiarioId, String convenioId) {
        Autorizacao autorizacao =
            new Autorizacao(beneficiarioId, convenioId);

        return repository.save(autorizacao);
    }
}