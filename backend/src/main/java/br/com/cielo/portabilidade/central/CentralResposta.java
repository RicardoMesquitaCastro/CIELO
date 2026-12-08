package br.com.cielo.portabilidade.central;

import br.com.cielo.portabilidade.operacao.domain.StatusOperacao;

public record CentralResposta(
    String protocolo,
    StatusOperacao status,
    String assinatura
) {}
