package br.com.cielo.portabilidade.agenda.api;

import br.com.cielo.portabilidade.agenda.domain.ParcelaDesconto;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ParcelaResponse(
    String parcelaId,
    String convenioId,
    BigDecimal valor,
    LocalDate dataDesconto,
    String status,
    boolean elegivel
) {
    public static ParcelaResponse from(ParcelaDesconto parcela, boolean elegivel) {
        return new ParcelaResponse(
            parcela.getParcelaId(),
            parcela.getConvenioId(),
            parcela.getValor(),
            parcela.getDataDesconto(),
            parcela.getStatus(),
            elegivel
        );
    }
}
