package br.com.cielo.portabilidade.operacao.api;

import br.com.cielo.portabilidade.operacao.domain.OperacaoPortabilidade;
import br.com.cielo.portabilidade.operacao.domain.StatusOperacao;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record OperacaoResponse(
    UUID operacaoId,
    String protocolo,
    String beneficiarioId,
    Set<String> parcelas,
    StatusOperacao status,
    Instant solicitadaEm,
    Instant atualizadaEm,
    String mensagem
) {
    public static OperacaoResponse from(
            OperacaoPortabilidade operacao,
            String mensagem) {

        return new OperacaoResponse(
            operacao.getId(),
            operacao.getProtocolo(),
            operacao.getBeneficiarioId(),
            operacao.getParcelas(),
            operacao.getStatus(),
            operacao.getSolicitadaEm(),
            operacao.getAtualizadaEm(),
            mensagem
        );
    }
}