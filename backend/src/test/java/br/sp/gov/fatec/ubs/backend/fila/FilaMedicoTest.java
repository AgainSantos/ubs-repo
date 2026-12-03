package br.sp.gov.fatec.ubs.backend.fila;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FilaMedicoTest {

    private static final boolean PREFERENCIAL = true;
    private static final boolean NORMAL = false;

    private ItemFila item(long id, boolean preferencial) {
        return new ItemFila(id, 1L, "Paciente " + id, "Dr. Teste",
                (preferencial ? "P" : "N") + id, preferencial, preferencial ? "Idoso (60+)" : null, LocalDateTime.now());
    }

    private ItemFila idoso80(long id) {
        return new ItemFila(id, 1L, "Paciente " + id, "Dr. Teste",
                "P" + id, true, ItemFila.IDOSO_80, LocalDateTime.now());
    }

    /** Chama o primeiro da fila escolhida e já finaliza o atendimento (o médico só chama outro depois de finalizar). */
    private Long chamarEFinalizar(FilaMedico fila, boolean filaPreferencial) {
        ItemFila chamado = fila.chamarDaFila(filaPreferencial);
        if (chamado == null) {
            return null;
        }
        fila.finalizarAtendimento(chamado.getAgendamentoId());
        return chamado.getAgendamentoId();
    }

    private List<Long> ids(List<ItemFila> itens) {
        return itens.stream().map(ItemFila::getAgendamentoId).toList();
    }

    // ---------- FIFO: ordem de chegada ----------

    @Test
    void filaNormalRespeitaOrdemDeChegada() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.entrar(item(3, false));

        assertEquals(1L, chamarEFinalizar(fila, NORMAL));
        assertEquals(2L, chamarEFinalizar(fila, NORMAL));
        assertEquals(3L, chamarEFinalizar(fila, NORMAL));
        assertNull(fila.chamarDaFila(NORMAL));        // fila vazia
    }

    @Test
    void filaPreferencialRespeitaOrdemDeChegada() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(10, true));
        fila.entrar(item(11, true));
        fila.entrar(item(12, true));

        assertEquals(10L, chamarEFinalizar(fila, PREFERENCIAL));
        assertEquals(11L, chamarEFinalizar(fila, PREFERENCIAL));
        assertEquals(12L, chamarEFinalizar(fila, PREFERENCIAL));
        assertNull(fila.chamarDaFila(PREFERENCIAL));
    }

    @Test
    void separaPacientesNasDuasFilas() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(10, true));
        fila.entrar(item(2, false));
        assertEquals(List.of(10L), ids(fila.listaPreferencial()));
        assertEquals(List.of(1L, 2L), ids(fila.listaNormal()));
    }

    @Test
    void recepcaoEscolheDeQualFilaChamar() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(10, true));
        fila.entrar(item(1, false));
        fila.entrar(item(11, true));

        // mesmo com preferenciais esperando, a recepção pode chamar a normal
        assertEquals(1L, chamarEFinalizar(fila, NORMAL));
        assertEquals(10L, chamarEFinalizar(fila, PREFERENCIAL));
        assertNull(fila.chamarDaFila(NORMAL));        // normal vazia: não "pula" para a preferencial
        assertEquals(1, fila.total());                // P11 continua esperando
    }

    @Test
    void listasNaoAlteramAFila() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, true));
        fila.entrar(item(2, false));
        fila.listaPreferencial().clear();             // mexer na cópia não mexe na fila
        fila.listaNormal().clear();
        assertEquals(2, fila.total());
    }

    // ---------- Idoso 80+ ----------

    @Test
    void idoso80PassaNaFrenteDosOutrosPreferenciais() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(10, true));     // preferencial que chegou primeiro
        fila.entrar(idoso80(80));        // 80+ chegou depois
        fila.entrar(item(11, true));
        fila.entrar(idoso80(81));

        // 80+ primeiro (entre eles, ordem de chegada); depois os outros preferenciais
        assertEquals(List.of(80L, 81L, 10L, 11L), ids(fila.listaPreferencial()));
        for (Long id : List.of(80L, 81L, 10L, 11L)) {
            assertEquals(id, chamarEFinalizar(fila, PREFERENCIAL));
        }
    }

    @Test
    void desistenciaDeIdoso80() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(idoso80(80));
        fila.entrar(item(10, true));
        assertTrue(fila.remover(80L));
        assertEquals(1, fila.tamanhoPreferencial());
        assertEquals(10L, chamarEFinalizar(fila, PREFERENCIAL));
    }

    // ---------- Atendimento ----------

    @Test
    void naoChamaOutroSemFinalizarOAtual() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.entrar(item(10, true));
        fila.chamarDaFila(NORMAL);

        assertThrows(IllegalStateException.class, () -> fila.chamarDaFila(NORMAL));
        assertThrows(IllegalStateException.class, () -> fila.chamarDaFila(PREFERENCIAL));
        assertEquals(1L, fila.getEmAtendimento().getAgendamentoId()); // paciente 1 não se perdeu
        assertEquals(2, fila.total());                                 // os outros continuam esperando

        assertTrue(fila.finalizarAtendimento(1L));
        assertEquals(2L, fila.chamarDaFila(NORMAL).getAgendamentoId());
    }

    @Test
    void finalizarLiberaOMedico() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.chamarDaFila(NORMAL);
        assertFalse(fila.finalizarAtendimento(99L));
        assertTrue(fila.finalizarAtendimento(1L));
        assertNull(fila.getEmAtendimento());
    }

    @Test
    void chamarDeNovoContaAsChamadasSemMexerNaFila() {
        FilaMedico fila = new FilaMedico();
        assertNull(fila.chamarDeNovo());           // ninguém em atendimento

        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        ItemFila chamado = fila.chamarDaFila(NORMAL);
        assertEquals(1, chamado.getVezesChamado());

        assertSame(chamado, fila.chamarDeNovo());
        assertSame(chamado, fila.chamarDeNovo());
        assertEquals(3, chamado.getVezesChamado());
        assertEquals(1, fila.total());              // paciente 2 continua esperando
        assertEquals(0, fila.listaNormal().get(0).getVezesChamado());
    }

    @Test
    void naoCompareceuLiberaOMedicoParaOProximo() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.chamarDaFila(NORMAL);
        fila.chamarDeNovo();

        // "não compareceu" libera o médico do mesmo jeito que finalizar (o status FALTOU é gravado no service)
        assertTrue(fila.finalizarAtendimento(1L));
        assertEquals(2L, fila.chamarDaFila(NORMAL).getAgendamentoId());
    }

    @Test
    void removerPacienteQueDesistiu() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        assertTrue(fila.remover(1L));
        assertFalse(fila.remover(99L));
        assertEquals(2L, fila.chamarDaFila(NORMAL).getAgendamentoId());
    }

    // ---------- Prioridade no check-in ----------

    @Test
    void preferencialSoQuandoARecepcaoEscolhe() {
        // "Nenhuma" (vazio) = fila normal, mesmo que o paciente seja idoso/PcD no cadastro
        assertNull(FilaAtendimentoService.motivoPrioridade(null));
        assertNull(FilaAtendimentoService.motivoPrioridade(""));
        assertNull(FilaAtendimentoService.motivoPrioridade("   "));
        assertEquals("Gestante", FilaAtendimentoService.motivoPrioridade(" Gestante "));
        assertEquals("Idoso (60+)", FilaAtendimentoService.motivoPrioridade("Idoso (60+)"));
    }

    @Test
    void recusaPrioridadeQueNaoEstaNaLista() {
        assertTrue(FilaAtendimentoService.prioridadeValida(null));
        assertTrue(FilaAtendimentoService.prioridadeValida(""));
        assertTrue(FilaAtendimentoService.prioridadeValida("Idoso (80+)"));
        assertFalse(FilaAtendimentoService.prioridadeValida("abc"));
        assertFalse(FilaAtendimentoService.prioridadeValida("VIP"));
        assertThrows(IllegalArgumentException.class, () -> FilaAtendimentoService.motivoPrioridade("abc"));
    }

    @Test
    void itemGuardaDataEHorarioMarcados() {
        LocalDateTime marcado = LocalDateTime.of(2026, 12, 1, 9, 0);
        ItemFila item = new ItemFila(1L, 1L, "Maria", "Dr. Teste", "N001", false, null,
                LocalDateTime.now(), marcado);
        assertEquals(marcado, item.getDataHoraConsulta());
        assertNull(item(2, false).getDataHoraConsulta()); // construtor antigo continua funcionando
    }
}
