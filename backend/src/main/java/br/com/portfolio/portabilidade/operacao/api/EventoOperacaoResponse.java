package br.com.portfolio.portabilidade.operacao.api;

import br.com.portfolio.portabilidade.operacao.domain.EventoOperacao;

import java.time.Instant;
import java.util.UUID;

public record EventoOperacaoResponse(
    UUID eventoId,
    String tipo,
    String descricao,
    String retornoCentral,
    Instant ocorridoEm
) {
    public static EventoOperacaoResponse from(EventoOperacao evento) {
        return new EventoOperacaoResponse(evento.getId(), evento.getTipo(), evento.getDescricao(),
            evento.getRetornoCentral(), evento.getOcorridoEm());
    }
}
