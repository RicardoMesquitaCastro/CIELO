package br.com.portfolio.portabilidade.agenda.service;

import br.com.portfolio.portabilidade.agenda.api.ParcelaResponse;
import br.com.portfolio.portabilidade.agenda.repository.ParcelaDescontoRepository;
import br.com.portfolio.portabilidade.autorizacao.repository.AutorizacaoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.HashMap;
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

        var hoje = LocalDate.now();
        var conveniosAutorizados = new HashMap<String, Boolean>();
        return parcelaRepository
            .findByBeneficiarioIdOrderByDataDescontoAsc(beneficiarioId)
            .stream()
            .map(parcela -> ParcelaResponse.from(parcela,
                "ABERTA".equalsIgnoreCase(parcela.getStatus()) && parcela.getDataDesconto().isAfter(hoje)
                    && conveniosAutorizados.computeIfAbsent(parcela.getConvenioId(), convenio ->
                        autorizacaoRepository.existsByBeneficiarioIdAndConvenioIdAndStatus(
                            beneficiarioId, convenio, "AUTORIZADA"))))
            .toList();
    }
}
