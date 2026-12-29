package br.com.portfolio.portabilidade.operacao;

import br.com.portfolio.portabilidade.agenda.domain.ParcelaDesconto;
import br.com.portfolio.portabilidade.agenda.repository.ParcelaDescontoRepository;
import br.com.portfolio.portabilidade.autorizacao.domain.Autorizacao;
import br.com.portfolio.portabilidade.autorizacao.repository.AutorizacaoRepository;
import br.com.portfolio.portabilidade.central.*;
import br.com.portfolio.portabilidade.operacao.api.*;
import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;
import br.com.portfolio.portabilidade.operacao.service.OperacaoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static br.com.portfolio.portabilidade.operacao.domain.StatusOperacao.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:operacoes;DB_CLOSE_DELAY=-1",
    "central.mock.atraso-ms=1200",
    "portabilidade.consulta-ms=80",
    "portabilidade.backoff-inicial-ms=200",
    "portabilidade.agendador-ms=25"
})
@ActiveProfiles("test")
class OperacaoIntegrationTest {

    @Autowired OperacaoService service;
    @Autowired ParcelaDescontoRepository parcelas;
    @Autowired AutorizacaoRepository autorizacoes;
    @Autowired CentralMockService central;
    @Autowired CentralAssinaturaService assinatura;
    @Value("${local.server.port}") int porta;

    @Test
    void confirmaAutomaticamenteEAtualizaContaApenasNaConfirmacao() throws Exception {
        var pedido = pedido("CREDOR-FICTICIO");
        var antes = parcela(pedido);
        var inicial = service.solicitar(pedido, chave()).operacao();
        assertEquals(PENDENTE, inicial.status());
        assertNull(inicial.contaRecebimento());
        assertNotNull(inicial.protocolo());
        var pendente = parcela(pedido);
        assertEquals(antes.getContaRecebimento(), pendente.getContaRecebimento());
        assertEquals("ABERTA", pendente.getStatus());

        var confirmada = aguardar(inicial.operacaoId(), CONFIRMADA);
        assertEquals(new OperacaoResponse.ContaEfetivada(
            pedido.contaRecebimento().banco(), pedido.contaRecebimento().agencia(),
            pedido.contaRecebimento().conta()), confirmada.contaRecebimento());
        var depois = parcela(pedido);
        assertEquals("PORTADA", depois.getStatus());
        assertEquals(pedido.contaRecebimento().banco(), depois.getBancoRecebimento());
        assertEquals(pedido.contaRecebimento().agencia(), depois.getAgenciaRecebimento());
        assertEquals(pedido.contaRecebimento().conta(), depois.getContaRecebimento());

        var historico = service.historico(inicial.operacaoId());
        assertEquals("SOLICITACAO_RECEBIDA", historico.getFirst().tipo());
        assertEquals("PENDENTE -> CONFIRMADA", historico.getLast().descricao());
        assertTrue(historico.stream().anyMatch(e -> inicial.protocolo().equals(e.retornoCentral())));
        service.processar(inicial.operacaoId());
        assertEquals(historico, service.historico(inicial.operacaoId()));
        exigirStatus(HttpStatus.CONFLICT, () -> service.solicitar(pedido, chave()));
    }

    @Test
    void rejeicaoPreservaContaELiberaParcela() throws Exception {
        var pedido = pedido("SIMULAR_REJEICAO");
        var inicial = service.solicitar(pedido, chave()).operacao();
        exigirStatus(HttpStatus.CONFLICT, () -> service.solicitar(pedido, chave()));
        assertNull(aguardar(inicial.operacaoId(), REJEITADA).contaRecebimento());
        assertNull(parcela(pedido).getContaRecebimento());
        assertEquals("ABERTA", parcela(pedido).getStatus());
        assertNotEquals(inicial.operacaoId(), service.solicitar(pedido, chave()).operacao().operacaoId());
    }

    @Test
    void reenviaTimeoutComMesmaOperacaoEProtocolo() throws Exception {
        var pedido = pedido("SIMULAR_TIMEOUT");
        var chave = chave();
        var inicial = service.solicitar(pedido, chave);
        assertTrue(inicial.falhaIntegracao());
        assertNull(inicial.operacao().protocolo());
        var id = inicial.operacao().operacaoId();
        assertEquals(id, service.solicitar(pedido, chave).operacao().operacaoId());

        var confirmada = aguardar(id, CONFIRMADA);
        var mensagem = mensagem(pedido, chave);
        assertEquals(confirmada.protocolo(), central.registrar(mensagem, assinatura.assinar(mensagem)).protocolo());
        var historico = service.historico(id);
        assertEquals(2, contar(historico, "TENTATIVA_ENVIO"));
        assertEquals(1, contar(historico, "SOLICITACAO_RECEBIDA"));
        assertEquals(1, contar(historico, "ENVIADA_CENTRAL"));
        assertTrue(historico.stream().anyMatch(e -> e.retornoCentral() != null
            && e.retornoCentral().startsWith("504 ")));
    }

    @Test
    void limitaRetriesComBackoffNaIndisponibilidade() throws Exception {
        var pedido = pedido("SIMULAR_INDISPONIBILIDADE");
        var inicial = service.solicitar(pedido, chave());
        assertTrue(inicial.falhaIntegracao());
        var id = inicial.operacao().operacaoId();
        aguardar(id, FALHA_INTEGRACAO);

        var historico = service.historico(id);
        var tentativas = historico.stream().filter(e -> "TENTATIVA_ENVIO".equals(e.tipo())).toList();
        assertEquals(4, tentativas.size());
        for (int i = 1; i < tentativas.size(); i++) {
            var intervalo = Duration.between(tentativas.get(i - 1).ocorridoEm(), tentativas.get(i).ocorridoEm());
            assertTrue(intervalo.toMillis() >= 200L * (1L << (i - 1)), intervalo.toString());
        }
        assertEquals(4, contar(historico, "FALHA_INTEGRACAO"));
        assertEquals("PENDENTE -> FALHA_INTEGRACAO", historico.getLast().descricao());
        service.processar(id);
        assertEquals(historico, service.historico(id));
        assertNull(parcela(pedido).getContaRecebimento());
    }

    @Test
    void respostaInesperadaNaConsultaNaoEfetivaPortabilidade() throws Exception {
        var pedido = pedido("SIMULAR_RESPOSTA_INESPERADA");
        var inicial = service.solicitar(pedido, chave()).operacao();
        assertNotNull(inicial.protocolo());
        var falha = aguardar(inicial.operacaoId(), FALHA_INTEGRACAO);
        assertEquals(inicial.protocolo(), falha.protocolo());
        assertEquals(4, contar(service.historico(inicial.operacaoId()), "TENTATIVA_CONSULTA"));
        assertNull(parcela(pedido).getContaRecebimento());
        exigirStatus(HttpStatus.CONFLICT, () -> service.solicitar(pedido, chave()));
    }

    @Test
    void centralValidaAssinaturaEImpedeReutilizacaoDaChave() throws Exception {
        var mensagem = mensagem(pedido("CREDOR-FICTICIO"), chave());
        var hmac = assinatura.assinar(mensagem);
        exigirStatus(HttpStatus.BAD_REQUEST, () -> central.registrar(mensagem, "invalida"));
        var outraChave = new CentralSolicitacao(mensagem.beneficiarioId(), mensagem.parcelas(),
            mensagem.credorCessionario(), mensagem.banco(), mensagem.agencia(), mensagem.conta(), chave());
        exigirStatus(HttpStatus.BAD_REQUEST, () -> central.registrar(outraChave, hmac));
        var respostas = concorrentes(() -> central.registrar(mensagem, hmac),
            () -> central.registrar(mensagem, hmac));
        assertEquals(respostas.getFirst(), respostas.getLast());
        var resposta = respostas.getFirst();
        assertTrue(assinatura.verificarResposta(resposta));
        assertFalse(assinatura.verificarResposta(new br.com.portfolio.portabilidade.central.CentralResposta(
            resposta.protocolo(), StatusOperacao.CONFIRMADA, resposta.assinatura())));
        exigirStatus(HttpStatus.BAD_REQUEST, () -> central.consultar(resposta.protocolo(), "invalida"));
        var alterada = new CentralSolicitacao(mensagem.beneficiarioId(), mensagem.parcelas(),
            mensagem.credorCessionario(), mensagem.banco(), mensagem.agencia(), "CONTA-OUTRA",
            mensagem.chaveIdempotencia());
        exigirStatus(HttpStatus.CONFLICT, () -> central.registrar(alterada, assinatura.assinar(alterada)));
    }

    @Test
    void repeticoesLocaisConcorrentesRetornamMesmoId() throws Exception {
        var pedido = pedido("CREDOR-FICTICIO");
        var chave = chave();
        var resultados = concorrentes(() -> service.solicitar(pedido, chave),
            () -> service.solicitar(pedido, chave));
        var operacao = resultados.getFirst().operacao();
        assertEquals(operacao.operacaoId(), resultados.getLast().operacao().operacaoId());
        assertEquals(operacao.protocolo(), resultados.getLast().operacao().protocolo());
        assertEquals(1, contar(service.historico(operacao.operacaoId()), "SOLICITACAO_RECEBIDA"));
        var alterado = new OperacaoRequest(pedido.beneficiarioId(), pedido.parcelas(), "OUTRO-CREDOR",
            pedido.contaRecebimento());
        exigirStatus(HttpStatus.CONFLICT, () -> service.solicitar(alterado, chave));
    }

    @Test
    void concorrenciaComChavesDiferentesNaoDuplicaReserva() throws Exception {
        var pedido = pedido("CREDOR-FICTICIO");
        var resultados = concorrentes(() -> statusSolicitacao(pedido, chave()),
            () -> statusSolicitacao(pedido, chave()));
        assertTrue(resultados.containsAll(List.of(202, 409)));
    }

    @Test
    void concorrenciaComMesmaChaveEParcelasDisjuntasGeraConflito() throws Exception {
        var primeiro = pedido("CREDOR-FICTICIO");
        var segundo = pedido("CREDOR-FICTICIO");
        var chave = chave();
        var resultados = concorrentes(() -> statusSolicitacao(primeiro, chave),
            () -> statusSolicitacao(segundo, chave));
        assertTrue(resultados.containsAll(List.of(202, 409)));
    }

    @Test
    void validaTitularidadeConvenioDataEElegibilidade() {
        var pedido = pedido("CREDOR-FICTICIO");
        var outro = pedido("CREDOR-FICTICIO");
        exigirStatus(HttpStatus.BAD_REQUEST, () -> service.solicitar(comParcela(pedido,
            outro.parcelas().getFirst()), chave()));

        var semConvenio = salvarParcela(pedido.beneficiarioId(), "CONV-SEM-AUTORIZACAO",
            LocalDate.now().plusDays(1), "ABERTA");
        exigirStatus(HttpStatus.FORBIDDEN, () -> service.solicitar(comParcela(pedido, semConvenio), chave()));

        var hoje = salvarParcela(pedido.beneficiarioId(), "CONV-FICTICIO", LocalDate.now(), "ABERTA");
        exigirStatus(HttpStatus.CONFLICT, () -> service.solicitar(comParcela(pedido, hoje), chave()));

        var fechada = salvarParcela(pedido.beneficiarioId(), "CONV-FICTICIO",
            LocalDate.now().plusDays(1), "FECHADA");
        exigirStatus(HttpStatus.CONFLICT, () -> service.solicitar(comParcela(pedido, fechada), chave()));
    }

    @Test
    void apiDisponibilizaOperacaoListaHistoricoEMensagemDeErro() throws Exception {
        var inicial = service.solicitar(pedido("CREDOR-FICTICIO"), chave()).operacao();
        try (var cliente = HttpClient.newHttpClient()) {
            var base = "/api/operacoes-portabilidade";
            var individual = get(cliente, base + "/" + inicial.operacaoId());
            assertEquals(200, individual.statusCode());
            assertTrue(individual.body().contains(inicial.protocolo()));
            var lista = get(cliente, base);
            assertEquals(200, lista.statusCode());
            assertTrue(lista.body().contains(inicial.operacaoId().toString()));
            var historico = get(cliente, base + "/" + inicial.operacaoId() + "/historico");
            assertEquals(200, historico.statusCode());
            assertTrue(historico.body().contains("SOLICITACAO_RECEBIDA"));
            var ausente = get(cliente, base + "/" + UUID.randomUUID());
            assertEquals(404, ausente.statusCode());
            assertTrue(ausente.body().contains("Operacao de portabilidade nao encontrada."));
        }
    }

    private HttpResponse<String> get(HttpClient cliente, String caminho) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
            .timeout(Duration.ofSeconds(5)).GET().build();
        return cliente.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private OperacaoRequest pedido(String credor) {
        String beneficiario = "BEN-" + chave();
        String convenio = "CONV-FICTICIO";
        autorizacoes.saveAndFlush(new Autorizacao(beneficiario, convenio));
        String parcela = salvarParcela(beneficiario, convenio, LocalDate.now().plusDays(30), "ABERTA");
        return new OperacaoRequest(beneficiario, List.of(parcela), credor,
            new ContaRecebimentoRequest("BANCO-FICTICIO", "AG-FICTICIA", "CONTA-FICTICIA"));
    }

    private String salvarParcela(String beneficiario, String convenio, LocalDate data, String estado) {
        return parcelas.saveAndFlush(new ParcelaDesconto("PAR-" + chave(), beneficiario, convenio,
            BigDecimal.TEN, data, estado)).getParcelaId();
    }

    private OperacaoRequest comParcela(OperacaoRequest pedido, String parcela) {
        return new OperacaoRequest(pedido.beneficiarioId(), List.of(parcela),
            pedido.credorCessionario(), pedido.contaRecebimento());
    }

    private CentralSolicitacao mensagem(OperacaoRequest pedido, String chave) {
        var conta = pedido.contaRecebimento();
        return new CentralSolicitacao(pedido.beneficiarioId(), pedido.parcelas(),
            pedido.credorCessionario(), conta.banco(), conta.agencia(), conta.conta(), chave);
    }

    private ParcelaDesconto parcela(OperacaoRequest pedido) {
        return parcelas.findByBeneficiarioIdOrderByDataDescontoAsc(pedido.beneficiarioId()).getFirst();
    }

    private OperacaoResponse aguardar(UUID id, StatusOperacao esperado) throws InterruptedException {
        var limite = Instant.now().plusSeconds(10);
        var resposta = service.consultar(id);
        while (resposta.status() == PENDENTE && Instant.now().isBefore(limite)) {
            Thread.sleep(25);
            resposta = service.consultar(id);
        }
        assertEquals(esperado, resposta.status());
        return resposta;
    }

    private long contar(List<EventoOperacaoResponse> historico, String tipo) {
        return historico.stream().filter(e -> tipo.equals(e.tipo())).count();
    }

    private String chave() {
        return UUID.randomUUID().toString();
    }

    private int statusSolicitacao(OperacaoRequest pedido, String chave) {
        try {
            return service.solicitar(pedido, chave).falhaIntegracao() ? 503 : 202;
        } catch (ResponseStatusException e) {
            return e.getStatusCode().value();
        }
    }

    private void exigirStatus(HttpStatus esperado, Runnable acao) {
        assertEquals(esperado, assertThrows(ResponseStatusException.class, acao::run).getStatusCode());
    }

    private <T> List<T> concorrentes(Callable<T> primeira, Callable<T> segunda) throws Exception {
        var barreira = new CyclicBarrier(2);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> {
                barreira.await(5, TimeUnit.SECONDS);
                return primeira.call();
            });
            var b = executor.submit(() -> {
                barreira.await(5, TimeUnit.SECONDS);
                return segunda.call();
            });
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
    }
}
