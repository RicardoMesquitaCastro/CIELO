package br.com.portfolio.portabilidade.autorizacao.api;

import br.com.portfolio.portabilidade.autorizacao.domain.Autorizacao;
import java.time.Instant;
import java.util.UUID;

public record AutorizacaoResponse(
    UUID autorizacaoId,
    String beneficiarioId,
    String convenioId,
    String status,
    Instant criadaEm
) {
    public static AutorizacaoResponse from(Autorizacao a) {
        return new AutorizacaoResponse(
            a.getId(),
            a.getBeneficiarioId(),
            a.getConvenioId(),
            a.getStatus(),
            a.getCriadaEm()
        );
    }
}