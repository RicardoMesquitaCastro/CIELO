package br.com.cielo.portabilidade.operacao.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
    name = "operacoes_portabilidade",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_operacao_idempotencia",
            columnNames = "chave_idempotencia"
        ),
        @UniqueConstraint(
            name = "uk_operacao_protocolo",
            columnNames = "protocolo"
        )
    }
)
public class OperacaoPortabilidade {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String beneficiarioId;

    @Column(name = "chave_idempotencia", nullable = false, length = 100)
    private String chaveIdempotencia;

    @Column(length = 100)
    private String protocolo;

    @Column(nullable = false, length = 100)
    private String credorCessionario;

    @Column(nullable = false, length = 100)
    private String banco;

    @Column(nullable = false, length = 30)
    private String agencia;

    @Column(nullable = false, length = 30)
    private String conta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusOperacao status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "operacao_parcelas",
        joinColumns = @JoinColumn(name = "operacao_id")
    )
    @Column(name = "parcela_id", nullable = false, length = 100)
    private Set<String> parcelas = new HashSet<>();

    @Column(nullable = false, updatable = false)
    private Instant solicitadaEm;

    @Column(nullable = false)
    private Instant atualizadaEm;

    protected OperacaoPortabilidade() {}

    public OperacaoPortabilidade(
            String beneficiarioId,
            String chaveIdempotencia,
            String credorCessionario,
            String banco,
            String agencia,
            String conta,
            Set<String> parcelas) {

        this.beneficiarioId = beneficiarioId;
        this.chaveIdempotencia = chaveIdempotencia;
        this.credorCessionario = credorCessionario;
        this.banco = banco;
        this.agencia = agencia;
        this.conta = conta;
        this.parcelas = new HashSet<>(parcelas);
        this.status = StatusOperacao.PENDENTE;
        this.solicitadaEm = Instant.now();
        this.atualizadaEm = this.solicitadaEm;
    }

    public void registrarProtocolo(String protocolo) {
        this.protocolo = protocolo;
        this.atualizadaEm = Instant.now();
    }

    public void atualizarStatus(StatusOperacao status) {
        this.status = status;
        this.atualizadaEm = Instant.now();
    }

    public UUID getId() { return id; }
    public String getBeneficiarioId() { return beneficiarioId; }
    public String getChaveIdempotencia() { return chaveIdempotencia; }
    public String getProtocolo() { return protocolo; }
    public String getCredorCessionario() { return credorCessionario; }
    public String getBanco() { return banco; }
    public String getAgencia() { return agencia; }
    public String getConta() { return conta; }
    public StatusOperacao getStatus() { return status; }
    public Set<String> getParcelas() { return Set.copyOf(parcelas); }
    public Instant getSolicitadaEm() { return solicitadaEm; }
    public Instant getAtualizadaEm() { return atualizadaEm; }
}