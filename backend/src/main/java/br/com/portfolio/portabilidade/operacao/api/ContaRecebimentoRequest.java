package br.com.portfolio.portabilidade.operacao.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContaRecebimentoRequest(
    @NotBlank @Size(max = 100) String banco,
    @NotBlank @Size(max = 30) String agencia,
    @NotBlank @Size(max = 30) String conta
) {}