package br.com.portfolio.portabilidade.central;

import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;

public record CentralResposta(
    String protocolo,
    StatusOperacao status,
    String assinatura
) {}
