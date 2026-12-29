package br.com.portfolio.portabilidade.autorizacao.api;

import br.com.portfolio.portabilidade.central.CentralMockService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/autorizacoes")
public class AutorizacaoController {

    private final CentralMockService central;

    public AutorizacaoController(CentralMockService central) {
        this.central = central;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AutorizacaoResponse registrar(
            @Valid @RequestBody AutorizacaoRequest request) {

        return AutorizacaoResponse.from(
            central.registrarAutorizacao(
                request.beneficiarioId(),
                request.convenioId()
            )
        );
    }
}
