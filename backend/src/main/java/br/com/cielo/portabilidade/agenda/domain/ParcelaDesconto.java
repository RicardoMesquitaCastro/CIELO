package br.com.cielo.portabilidade.agenda.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
    name = "parcelas_desconto",
    uniqueConstraints = @UniqueConstraint(
        columnNames = "parcela_id"
    )
)
public class ParcelaDesconto {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "parcela_id", nullable = false, length = 100)
    private String parcelaId;

    @Column(nullable = false, length = 100)
    private String beneficiarioId;

    @Column(nullable = false, length = 100)
    private String convenioId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false)
    private LocalDate dataDesconto;

    @Column(nullable = false, length = 30)
    private String status;

    protected ParcelaDesconto() {}

    public ParcelaDesconto(
            String parcelaId,
            String beneficiarioId,
            String convenioId,
            BigDecimal valor,
            LocalDate dataDesconto,
            String status) {

        this.parcelaId = parcelaId;
        this.beneficiarioId = beneficiarioId;
        this.convenioId = convenioId;
        this.valor = valor;
        this.dataDesconto = dataDesconto;
        this.status = status;
    }

    public String getParcelaId() { return parcelaId; }
    public String getBeneficiarioId() { return beneficiarioId; }
    public String getConvenioId() { return convenioId; }
    public BigDecimal getValor() { return valor; }
    public LocalDate getDataDesconto() { return dataDesconto; }
    public String getStatus() { return status; }
}