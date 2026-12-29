package br.com.portfolio.portabilidade.operacao.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record OperacaoRequest(
    @NotBlank @Size(max = 100) String beneficiarioId,
    @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 100) String> parcelas,
    @NotBlank @Size(max = 100) String credorCessionario,
    @NotNull @Valid ContaRecebimentoRequest contaRecebimento
) {}
