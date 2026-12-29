package br.com.portfolio.portabilidade.agenda;

import br.com.portfolio.portabilidade.autorizacao.domain.Autorizacao;
import br.com.portfolio.portabilidade.autorizacao.repository.AutorizacaoRepository;
import br.com.portfolio.portabilidade.agenda.domain.ParcelaDesconto;
import br.com.portfolio.portabilidade.agenda.repository.ParcelaDescontoRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AgendaControllerIntegrationTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private AutorizacaoRepository autorizacaoRepository;

    @Autowired
    private ParcelaDescontoRepository parcelaRepository;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void limparBanco() {
        parcelaRepository.deleteAll();
        autorizacaoRepository.deleteAll();
    }

    @Test
    void deveBloquearBeneficiarioSemAutorizacao() throws Exception {

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(
                "http://localhost:" + port +
                "/api/beneficiarios/BEN-001/agenda"
            ))
            .GET()
            .build();

        HttpResponse<String> response = client.send(
            request,
            HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(403, response.statusCode());
    }

    @Test
    void deveConsultarAgendaOrdenadaEIsoladaPorBeneficiario()
            throws Exception {

        autorizacaoRepository.saveAndFlush(
            new Autorizacao("BEN-001", "CONV-001")
        );

        parcelaRepository.saveAll(List.of(

            new ParcelaDesconto(
                "P-002", "BEN-001", "CONV-001",
                new BigDecimal("250.00"),
                LocalDate.now().plusDays(20),
                "ABERTA"
            ),

            new ParcelaDesconto(
                "P-001", "BEN-001", "CONV-001",
                new BigDecimal("150.00"),
                LocalDate.now().plusDays(10),
                "ABERTA"
            ),

            new ParcelaDesconto(
                "P-003", "BEN-001", "CONV-SEM-AUTORIZACAO",
                new BigDecimal("100.00"),
                LocalDate.now().plusDays(30),
                "ABERTA"
            ),

            new ParcelaDesconto(
                "P-999", "BEN-002", "CONV-002",
                new BigDecimal("900.00"),
                LocalDate.of(2027, 1, 5),
                "ABERTA"
            )
        ));

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(
                "http://localhost:" + port +
                "/api/beneficiarios/BEN-001/agenda"
            ))
            .GET()
            .build();

        HttpResponse<String> response = client.send(
            request,
            HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(200, response.statusCode());

        String body = response.body();

        assertTrue(body.contains("P-001"));
        assertTrue(body.contains("P-002"));
        assertFalse(body.contains("P-999"));

        assertTrue(
            body.indexOf("P-001") < body.indexOf("P-002"),
            "Parcelas devem estar ordenadas por data."
        );

        assertTrue(body.contains("150.00"));
        assertTrue(body.matches("(?s).*\"parcelaId\"\\s*:\\s*\"P-002\"[^}]*\"elegivel\"\\s*:\\s*true.*"));
        assertTrue(body.matches("(?s).*\"parcelaId\"\\s*:\\s*\"P-003\"[^}]*\"elegivel\"\\s*:\\s*false.*"));
        assertTrue(body.contains("250.00"));
    }
}
