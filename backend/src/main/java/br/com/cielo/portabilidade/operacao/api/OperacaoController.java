package br.com.cielo.portabilidade.operacao.api;

import br.com.cielo.portabilidade.operacao.service.OperacaoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/operacoes-portabilidade")
public class OperacaoController {

    private final OperacaoService service;

    public OperacaoController(OperacaoService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OperacaoResponse> solicitar(
            @RequestHeader("Idempotency-Key") String chaveIdempotencia,
            @Valid @RequestBody OperacaoRequest request) {

        var resultado = service.solicitar(
            request,
            chaveIdempotencia
        );

        if (resultado.falhaIntegracao()) {
            return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(resultado.operacao());
        }

        return ResponseEntity
            .accepted()
            .body(resultado.operacao());
    }
}