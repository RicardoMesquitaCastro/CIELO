package br.com.portfolio.portabilidade.operacao.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "eventos_operacao")
public class EventoOperacao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operacao_id", nullable = false)
    private OperacaoPortabilidade operacao;

    @Column(nullable = false, length = 50, updatable = false)
    private String tipo;

    @Column(nullable = false, length = 500, updatable = false)
    private String descricao;

    @Column(length = 1000, updatable = false)
    private String retornoCentral;

    @Column(nullable = false, updatable = false)
    private Instant ocorridoEm;

    protected EventoOperacao() {}

    public EventoOperacao(
            OperacaoPortabilidade operacao,
            String tipo,
            String descricao,
            String retornoCentral) {

        this.operacao = operacao;
        this.tipo = tipo;
        this.descricao = descricao;
        this.retornoCentral = retornoCentral;
        this.ocorridoEm = Instant.now();
    }

    public UUID getId() { return id; }
    public OperacaoPortabilidade getOperacao() { return operacao; }
    public String getTipo() { return tipo; }
    public String getDescricao() { return descricao; }
    public String getRetornoCentral() { return retornoCentral; }
    public Instant getOcorridoEm() { return ocorridoEm; }
}
