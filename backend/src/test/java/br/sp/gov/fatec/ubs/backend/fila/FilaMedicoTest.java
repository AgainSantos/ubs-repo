package br.sp.gov.fatec.ubs.backend.fila;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FilaMedicoTest {

    private ItemFila item(long id, boolean preferencial) {
        return new ItemFila(id, 1L, "Paciente " + id, "Dr. Teste",
                (preferencial ? "P" : "N") + id, preferencial, preferencial ? "Idoso (60+)" : null, LocalDateTime.now());
    }

    private ItemFila idoso80(long id) {
        return new ItemFila(id, 1L, "Paciente " + id, "Dr. Teste",
                "P" + id, true, ItemFila.IDOSO_80, LocalDateTime.now());
    }

    @Test
    void idoso80PassaNaFrenteDosOutrosPreferenciais() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(10, true));     // preferencial que chegou primeiro
        fila.entrar(item(1, false));
        fila.entrar(idoso80(80));        // 80+ chegou depois
        fila.entrar(item(11, true));
        fila.entrar(idoso80(81));

        // na vez do preferencial, os 80+ (por ordem de chegada) vão antes; a regra 2:1 continua valendo
        List<Long> esperado = List.of(80L, 81L, 1L, 10L, 11L);
        assertEquals(esperado, fila.ordemDeChamada().stream().map(ItemFila::getAgendamentoId).toList());
        assertEquals(List.of(80L, 81L, 10L, 11L),
                fila.listaPreferencial().stream().map(ItemFila::getAgendamentoId).toList());
        for (Long id : esperado) {
            assertEquals(id, chamarEFinalizar(fila));
        }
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
    void desistenciaDeIdoso80() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(idoso80(80));
        fila.entrar(item(10, true));
        assertTrue(fila.remover(80L));
        assertEquals(1, fila.tamanhoPreferencial());
        assertEquals(10L, chamarEFinalizar(fila));
    }

    /** Chama o próximo e já finaliza o atendimento dele (o médico só chama outro depois de finalizar). */
    private Long chamarEFinalizar(FilaMedico fila) {
        ItemFila proximo = fila.chamarProximo();
        if (proximo == null) {
            return null;
        }
        fila.finalizarAtendimento(proximo.getAgendamentoId());
        return proximo.getAgendamentoId();
    }

    @Test
    void filaNormalRespeitaOrdemDeChegada() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.entrar(item(3, false));

        assertEquals(1L, chamarEFinalizar(fila));
        assertEquals(2L, chamarEFinalizar(fila));
        assertEquals(3L, chamarEFinalizar(fila));
        assertNull(fila.chamarProximo());
    }

    @Test
    void naoChamaProximoSemFinalizarOAtual() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.chamarProximo();

        assertThrows(IllegalStateException.class, fila::chamarProximo);
        assertEquals(1L, fila.getEmAtendimento().getAgendamentoId()); // paciente 1 não se perdeu
        assertEquals(1, fila.total());                                 // paciente 2 continua esperando

        assertTrue(fila.finalizarAtendimento(1L));
        assertEquals(2L, fila.chamarProximo().getAgendamentoId());
    }

    @Test
    void chamaDoisPreferenciaisParaCadaNormal() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.entrar(item(10, true));
        fila.entrar(item(11, true));
        fila.entrar(item(12, true));

        // P10, P11, N1, P12, N2
        List<Long> esperado = List.of(10L, 11L, 1L, 12L, 2L);
        assertEquals(esperado, fila.ordemDeChamada().stream().map(ItemFila::getAgendamentoId).toList());
        for (Long id : esperado) {
            assertEquals(id, chamarEFinalizar(fila));
        }
    }

    @Test
    void chamarDeNovoContaAsChamadasSemMexerNaFila() {
        FilaMedico fila = new FilaMedico();
        assertNull(fila.chamarDeNovo());           // ninguém em atendimento

        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        ItemFila chamado = fila.chamarProximo();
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
        fila.chamarProximo();
        fila.chamarDeNovo();

        // "não compareceu" libera o médico do mesmo jeito que finalizar (o status FALTOU é gravado no service)
        assertTrue(fila.finalizarAtendimento(1L));
        assertEquals(2L, fila.chamarProximo().getAgendamentoId());
    }

    @Test
    void ordemDeChamadaNaoAlteraAFila() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, true));
        fila.entrar(item(2, false));
        fila.ordemDeChamada();
        assertEquals(2, fila.total());
    }

    @Test
    void finalizarLiberaOMedico() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.chamarProximo();
        assertFalse(fila.finalizarAtendimento(99L));
        assertTrue(fila.finalizarAtendimento(1L));
        assertNull(fila.getEmAtendimento());
    }

    @Test
    void removerPacienteQueDesistiu() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        assertTrue(fila.remover(1L));
        assertFalse(fila.remover(99L));
        assertEquals(2L, fila.chamarProximo().getAgendamentoId());
    }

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
    void separaPacientesNasDuasFilas() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(10, true));
        fila.entrar(item(2, false));
        assertEquals(List.of(10L), fila.listaPreferencial().stream().map(ItemFila::getAgendamentoId).toList());
        assertEquals(List.of(1L, 2L), fila.listaNormal().stream().map(ItemFila::getAgendamentoId).toList());
    }

    @Test
    void itemGuardaDataEHorarioMarcados() {
        LocalDateTime marcado = LocalDateTime.of(2026, 12, 1, 9, 0);
        ItemFila item = new ItemFila(1L, 1L, "Maria", "Dr. Teste", "N001", false, null,
                LocalDateTime.now(), marcado);
        assertEquals(marcado, item.getDataHoraConsulta());
        assertNull(item(2, false).getDataHoraConsulta()); // construtor antigo continua funcionando
    }

    @Test
    void chamadaManualEscolheAFilaERespeitaOrdemDeChegada() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(2, false));
        fila.entrar(item(10, true));
        fila.entrar(idoso80(80));

        // pela regra 2:1 o próximo seria o 80+, mas a pessoa escolhe a fila normal
        assertEquals(1L, fila.chamarDaFila(false).getAgendamentoId());
        fila.finalizarAtendimento(1L);
        // na preferencial manual, o 80+ continua na frente
        assertEquals(80L, fila.chamarDaFila(true).getAgendamentoId());
        fila.finalizarAtendimento(80L);
        assertEquals(10L, fila.chamarDaFila(true).getAgendamentoId());
        fila.finalizarAtendimento(10L);
        assertNull(fila.chamarDaFila(true));          // preferencial vazia
        assertEquals(1, fila.total());                // paciente 2 continua na normal
    }

    @Test
    void chamadaManualContaNaRegraDoisParaUm() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(10, true));
        fila.entrar(item(11, true));
        fila.entrar(item(12, true));
        fila.entrar(item(1, false));

        assertEquals(10L, chamarEFinalizar(fila));                 // automático: 1º preferencial
        assertEquals(11L, fila.chamarDaFila(true).getAgendamentoId()); // manual: 2º preferencial seguido
        fila.finalizarAtendimento(11L);
        assertEquals(1L, chamarEFinalizar(fila));                  // automático: já foram 2 P -> vez do normal
    }

    @Test
    void chamadaManualTambemExigeFinalizarOAtual() {
        FilaMedico fila = new FilaMedico();
        fila.entrar(item(1, false));
        fila.entrar(item(10, true));
        fila.chamarProximo();
        assertThrows(IllegalStateException.class, () -> fila.chamarDaFila(false));
        assertThrows(IllegalStateException.class, () -> fila.chamarDaFila(true));
    }
}
