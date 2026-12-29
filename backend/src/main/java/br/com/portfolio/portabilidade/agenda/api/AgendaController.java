package br.com.portfolio.portabilidade.agenda.api;

import br.com.portfolio.portabilidade.agenda.service.AgendaService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/beneficiarios")
public class AgendaController {

    private final AgendaService service;

    public AgendaController(AgendaService service) {
        this.service = service;
    }

    @GetMapping("/{beneficiarioId}/agenda")
    public List<ParcelaResponse> consultar(
            @PathVariable String beneficiarioId) {
        return service.consultar(beneficiarioId);
    }
}