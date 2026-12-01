package br.sp.gov.fatec.ubs.backend.fila;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/fila")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'USER', 'MEDICO')")
public class FilaAtendimentoController {

    private final FilaAtendimentoService filaService;

    public FilaAtendimentoController(FilaAtendimentoService filaService) {
        this.filaService = filaService;
    }

    /** Check-in do paciente. Corpo opcional: { "prioridade": "Gestante" } */
    @PostMapping("/checkin/{agendamentoId}")
    public ResponseEntity<?> checkin(@PathVariable Long agendamentoId,
                                     @RequestBody(required = false) Map<String, String> body) {
        String prioridade = body != null ? body.get("prioridade") : null;
        if (!FilaAtendimentoService.prioridadeValida(prioridade)) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Prioridade inválida: " + prioridade));
        }
        try {
            return ResponseEntity.ok(filaService.fazerCheckin(agendamentoId, prioridade));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("erro", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("erro", e.getMessage()));
        }
    }

    /** Médico chama o próximo. 204 = fila vazia; 409 = ainda tem paciente em atendimento. */
    @PostMapping("/medico/{medicoId}/chamar")
    public ResponseEntity<?> chamarProximo(@PathVariable Long medicoId) {
        try {
            ItemFila proximo = filaService.chamarProximo(medicoId);
            return proximo == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(proximo);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("erro", e.getMessage()));
        }
    }

    /** Chamada manual da fila preferencial (fura a regra 2:1). 204 = fila vazia; 409 = alguém em atendimento. */
    @PostMapping("/medico/{medicoId}/chamar-preferencial")
    public ResponseEntity<?> chamarPreferencial(@PathVariable Long medicoId) {
        return chamarDaFila(medicoId, true);
    }

    /** Chamada manual da fila normal (fura a regra 2:1). 204 = fila vazia; 409 = alguém em atendimento. */
    @PostMapping("/medico/{medicoId}/chamar-normal")
    public ResponseEntity<?> chamarNormal(@PathVariable Long medicoId) {
        return chamarDaFila(medicoId, false);
    }

    private ResponseEntity<?> chamarDaFila(Long medicoId, boolean filaPreferencial) {
        try {
            ItemFila chamado = filaService.chamarDaFila(medicoId, filaPreferencial);
            return chamado == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(chamado);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("erro", e.getMessage()));
        }
    }

    /** Médico terminou a consulta do paciente que está em atendimento. */
    @PostMapping("/medico/{medicoId}/finalizar/{agendamentoId}")
    public ResponseEntity<?> finalizar(@PathVariable Long medicoId, @PathVariable Long agendamentoId) {
        try {
            filaService.finalizarAtendimento(medicoId, agendamentoId);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("erro", e.getMessage()));
        }
    }

    /** Chama de novo a senha de quem está em atendimento. 404 = ninguém em atendimento. */
    @PostMapping("/medico/{medicoId}/chamar-de-novo")
    public ResponseEntity<?> chamarDeNovo(@PathVariable Long medicoId) {
        try {
            return ResponseEntity.ok(filaService.chamarDeNovo(medicoId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("erro", e.getMessage()));
        }
    }

    /** Paciente chamado não apareceu: libera o médico e o agendamento vira FALTOU. */
    @PostMapping("/medico/{medicoId}/nao-compareceu/{agendamentoId}")
    public ResponseEntity<?> naoCompareceu(@PathVariable Long medicoId, @PathVariable Long agendamentoId) {
        try {
            filaService.naoCompareceu(medicoId, agendamentoId);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("erro", e.getMessage()));
        }
    }

    @GetMapping("/medico/{medicoId}")
    public ResponseEntity<Map<String, Object>> situacao(@PathVariable Long medicoId) {
        return ResponseEntity.ok(filaService.situacao(medicoId));
    }

    /** Lista de prioridades aceitas no check-in (a tela monta o seletor com ela). */
    @GetMapping("/prioridades")
    public List<String> prioridades() {
        return FilaAtendimentoService.PRIORIDADES;
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> situacaoGeral() {
        return ResponseEntity.ok(filaService.situacaoGeral());
    }

    /** Paciente desistiu de esperar. */
    @DeleteMapping("/{agendamentoId}")
    public ResponseEntity<?> remover(@PathVariable Long agendamentoId) {
        try {
            filaService.removerDaFila(agendamentoId);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("erro", e.getMessage()));
        }
    }
}
