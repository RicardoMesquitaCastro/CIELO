package br.com.portfolio.portabilidade.autorizacao.domain;

import jakarta.persistence.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "autorizacoes")
public class Autorizacao {

    @Id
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
        String par = beneficiarioId.length() + ":" + beneficiarioId + convenioId;
        this.id = UUID.nameUUIDFromBytes(par.getBytes(StandardCharsets.UTF_8));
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
