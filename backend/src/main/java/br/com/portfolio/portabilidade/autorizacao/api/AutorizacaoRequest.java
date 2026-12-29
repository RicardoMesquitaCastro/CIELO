package br.com.portfolio.portabilidade.autorizacao.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AutorizacaoRequest(
    @NotBlank @Size(max = 100) String beneficiarioId,
    @NotBlank @Size(max = 100) String convenioId
) {}