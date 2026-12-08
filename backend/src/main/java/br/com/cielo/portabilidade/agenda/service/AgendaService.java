package br.com.cielo.portabilidade.agenda.service;

import br.com.cielo.portabilidade.agenda.api.ParcelaResponse;
import br.com.cielo.portabilidade.agenda.repository.ParcelaDescontoRepository;
import br.com.cielo.portabilidade.autorizacao.repository.AutorizacaoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AgendaService {

    private final AutorizacaoRepository autorizacaoRepository;
    private final ParcelaDescontoRepository parcelaRepository;

    public AgendaService(
            AutorizacaoRepository autorizacaoRepository,
            ParcelaDescontoRepository parcelaRepository) {
        this.autorizacaoRepository = autorizacaoRepository;
        this.parcelaRepository = parcelaRepository;
    }

    @Transactional(readOnly = true)
    public List<ParcelaResponse> consultar(String beneficiarioId) {

        boolean autorizado =
            autorizacaoRepository.existsByBeneficiarioIdAndStatus(
                beneficiarioId,
                "AUTORIZADA"
            );

        if (!autorizado) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Beneficiario sem autorizacao para consulta."
            );
        }

        return parcelaRepository
            .findByBeneficiarioIdOrderByDataDescontoAsc(beneficiarioId)
            .stream()
            .map(ParcelaResponse::from)
            .toList();
    }
}