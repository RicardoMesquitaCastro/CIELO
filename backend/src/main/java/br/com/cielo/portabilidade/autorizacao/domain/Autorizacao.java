package br.com.cielo.portabilidade.autorizacao.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "autorizacoes")
public class Autorizacao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String beneficiarioId;

    @Column(nullable = false, length = 100)
    private String convenioId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false, updatable = false)
    private Instant criadaEm;

    protected Autorizacao() {}

    public Autorizacao(String beneficiarioId, String convenioId) {
        this.beneficiarioId = beneficiarioId;
        this.convenioId = convenioId;
        this.status = "AUTORIZADA";
        this.criadaEm = Instant.now();
    }

    public UUID getId() { return id; }
    public String getBeneficiarioId() { return beneficiarioId; }
    public String getConvenioId() { return convenioId; }
    public String getStatus() { return status; }
    public Instant getCriadaEm() { return criadaEm; }
}