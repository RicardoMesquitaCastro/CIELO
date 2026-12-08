package br.com.cielo.portabilidade.autorizacao.api;

import br.com.cielo.portabilidade.autorizacao.service.AutorizacaoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/autorizacoes")
public class AutorizacaoController {

    private final AutorizacaoService service;

    public AutorizacaoController(AutorizacaoService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AutorizacaoResponse registrar(
            @Valid @RequestBody AutorizacaoRequest request) {

        return AutorizacaoResponse.from(
            service.registrar(
                request.beneficiarioId(),
                request.convenioId()
            )
        );
    }
}