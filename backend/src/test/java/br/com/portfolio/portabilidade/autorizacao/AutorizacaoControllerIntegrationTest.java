package br.com.portfolio.portabilidade.autorizacao;

import br.com.portfolio.portabilidade.autorizacao.repository.AutorizacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AutorizacaoControllerIntegrationTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private AutorizacaoRepository repository;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void limparBanco() {
        repository.deleteAll();
    }

    @Test
    void deveRegistrarAutorizacaoValida() throws Exception {

        String json = """
            {
                "beneficiarioId": "BEN-001",
                "convenioId": "CONV-001"
            }
            """;

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/autorizacoes"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build();

        HttpResponse<String> response = client.send(
            request,
            HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(201, response.statusCode());
        assertTrue(response.body().contains("BEN-001"));
        assertTrue(response.body().contains("CONV-001"));
        assertTrue(response.body().contains("AUTORIZADA"));

        Pattern uuidPattern = Pattern.compile(
            "\"autorizacaoId\"\\s*:\\s*\"([^\"]+)\""
        );

        var matcher = uuidPattern.matcher(response.body());

        assertTrue(matcher.find(), "UUID não encontrado na resposta");

        assertDoesNotThrow(
            () -> UUID.fromString(matcher.group(1))
        );

        assertEquals(1, repository.count());
    }

    @Test
    void repeticoesSimultaneasDoOptInRetornamUmaUnicaAutorizacao() throws Exception {
        var request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/autorizacoes"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("""
                {"beneficiarioId":"BEN-001","convenioId":"CONV-001"}
                """))
            .build();
        var primeira = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var segunda = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var repeticao = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(201, primeira.get().statusCode());
        assertEquals(201, segunda.get().statusCode());
        assertEquals(201, repeticao.statusCode());
        assertEquals(primeira.get().body(), segunda.get().body());
        assertEquals(primeira.get().body(), repeticao.body());
        assertEquals(1, repository.count());
    }

    @Test
    void deveRejeitarBeneficiarioVazio() throws Exception {

        String json = """
            {
                "beneficiarioId": "",
                "convenioId": "CONV-001"
            }
            """;

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/autorizacoes"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json))
            .build();

        HttpResponse<String> response = client.send(
            request,
            HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(400, response.statusCode());
        assertEquals(0, repository.count());
    }
}
