package br.com.portfolio.portabilidade.agenda.service;

import br.com.portfolio.portabilidade.agenda.domain.ParcelaDesconto;
import br.com.portfolio.portabilidade.agenda.repository.ParcelaDescontoRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Component
@Profile("demo")
public class AgendaDemonstracao implements ApplicationRunner {

    private final ParcelaDescontoRepository parcelas;

    public AgendaDemonstracao(ParcelaDescontoRepository parcelas) {
        this.parcelas = parcelas;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var hoje = LocalDate.now();
        for (int numero = 1; numero <= 12; numero++) {
            String id = "DEMO-P%02d".formatted(numero);
            if (!parcelas.existsByParcelaId(id)) {
                parcelas.save(new ParcelaDesconto(id, "BEN-DEMO", "CONV-DEMO",
                    BigDecimal.valueOf(12500L + numero * 3750L, 2),
                    hoje.plusDays(numero * 7L), numero == 12 ? "FECHADA" : "ABERTA"));
            }
        }
    }
}
