package br.com.portfolio.portabilidade.operacao.api;

import br.com.portfolio.portabilidade.operacao.domain.OperacaoPortabilidade;
import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;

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
    String mensagem,
    ContaEfetivada contaRecebimento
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
            mensagem,
            operacao.getStatus() == StatusOperacao.CONFIRMADA
                ? new ContaEfetivada(operacao.getBanco(), operacao.getAgencia(), operacao.getConta())
                : null
        );
    }

    public record ContaEfetivada(String banco, String agencia, String conta) {}
}
