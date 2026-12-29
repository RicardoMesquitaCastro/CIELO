package br.com.portfolio.portabilidade.central;

import java.util.List;

public record CentralSolicitacao(
    String beneficiarioId,
    List<String> parcelas,
    String credorCessionario,
    String banco,
    String agencia,
    String conta,
    String chaveIdempotencia
) {
    public CentralSolicitacao {
        parcelas = parcelas.stream().sorted().toList();
    }
}
