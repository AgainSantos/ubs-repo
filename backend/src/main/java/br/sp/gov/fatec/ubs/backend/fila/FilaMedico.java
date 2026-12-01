package br.sp.gov.fatec.ubs.backend.fila;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Fila de atendimento de UM médico.
 *
 * Usa FILAS (FIFO - o primeiro que chega é o primeiro a ser chamado):
 *  - preferencial: pacientes que a recepção marcou com uma prioridade no check-in.
 *    Dentro dela, idosos 80+ (Lei 13.466/2017) ficam numa fila própria ("especial")
 *    que é sempre atendida antes dos outros preferenciais.
 *  - normal: demais pacientes (prioridade "Nenhuma")
 *
 * Regra de chamada: a fila preferencial tem prioridade, mas depois de
 * {@value #MAX_PREFERENCIAIS_SEGUIDOS} chamadas preferenciais seguidas, se houver alguém
 * na fila normal, ele é chamado. Assim a fila normal nunca fica parada para sempre.
 *
 * ArrayDeque é a implementação de fila do Java: offer() coloca no fim e
 * poll() tira do começo, as duas em O(1).
 */
public class FilaMedico {

    public static final int MAX_PREFERENCIAIS_SEGUIDOS = 2;

    private final Queue<ItemFila> especial = new ArrayDeque<>();      // idosos 80+
    private final Queue<ItemFila> preferencial = new ArrayDeque<>();  // demais preferenciais
    private final Queue<ItemFila> normal = new ArrayDeque<>();
    private int preferenciaisSeguidos = 0;
    private ItemFila emAtendimento;

    /** Coloca o paciente no FIM da fila correspondente (enqueue). */
    public void entrar(ItemFila item) {
        if (item.isPrioridadeEspecial()) {
            especial.offer(item);
        } else if (item.isPreferencial()) {
            preferencial.offer(item);
        } else {
            normal.offer(item);
        }
    }

    /**
     * Tira o próximo paciente do COMEÇO da fila (dequeue), seguindo a regra 2 preferenciais : 1 normal.
     * Na vez do preferencial, o 80+ vai antes dos outros preferenciais.
     * Retorna null se não houver ninguém esperando.
     * Não deixa chamar enquanto alguém está em atendimento: senão esse paciente
     * se perderia (não daria para finalizar e ele voltaria para o check-in).
     */
    public ItemFila chamarProximo() {
        garantirConsultorioLivre();
        return iniciarAtendimento(proximoSegundoARegra(especial, preferencial, normal, preferenciaisSeguidos));
    }

    /**
     * Chamada MANUAL: a recepção/médico escolhe de qual fila chamar, furando a regra 2:1.
     * Dentro da fila escolhida continua valendo a ordem de chegada (e, na preferencial, o 80+ primeiro).
     * A chamada conta na regra: chamar um normal zera a sequência de preferenciais seguidos.
     * Retorna null se a fila escolhida estiver vazia.
     */
    public ItemFila chamarDaFila(boolean filaPreferencial) {
        garantirConsultorioLivre();
        ItemFila proximo;
        if (filaPreferencial) {
            proximo = !especial.isEmpty() ? especial.poll() : preferencial.poll();
        } else {
            proximo = normal.poll();
        }
        return iniciarAtendimento(proximo);
    }

    private void garantirConsultorioLivre() {
        if (emAtendimento != null) {
            throw new IllegalStateException("Finalize o atendimento de " + emAtendimento.getNomePaciente()
                    + " (" + emAtendimento.getSenha() + ") antes de chamar o próximo");
        }
    }

    /** Coloca o paciente em atendimento e atualiza a contagem da regra 2:1. */
    private ItemFila iniciarAtendimento(ItemFila proximo) {
        if (proximo != null) {
            preferenciaisSeguidos = proximo.isPreferencial() ? preferenciaisSeguidos + 1 : 0;
            proximo.registrarChamada();
        }
        emAtendimento = proximo;
        return proximo;
    }

    /**
     * Chama de novo a senha de quem está em atendimento (o paciente não apareceu no consultório).
     * Não mexe nas filas. Retorna null se não houver ninguém em atendimento.
     */
    public ItemFila chamarDeNovo() {
        if (emAtendimento != null) {
            emAtendimento.registrarChamada();
        }
        return emAtendimento;
    }

    /** Aplica a regra de chamada nas filas recebidas (tira o escolhido da fila dele). */
    private static ItemFila proximoSegundoARegra(Queue<ItemFila> esp, Queue<ItemFila> pref,
                                                 Queue<ItemFila> norm, int seguidos) {
        boolean temPreferencial = !esp.isEmpty() || !pref.isEmpty();
        boolean vezDoPreferencial = temPreferencial
                && (seguidos < MAX_PREFERENCIAIS_SEGUIDOS || norm.isEmpty());
        if (vezDoPreferencial) {
            return !esp.isEmpty() ? esp.poll() : pref.poll();
        }
        return norm.poll();
    }

    /** Libera o médico (consulta realizada ou paciente não compareceu), se for desse agendamento. */
    public boolean finalizarAtendimento(Long agendamentoId) {
        if (emAtendimento != null && emAtendimento.getAgendamentoId().equals(agendamentoId)) {
            emAtendimento = null;
            return true;
        }
        return false;
    }

    /** Remove um paciente que desistiu de esperar. */
    public boolean remover(Long agendamentoId) {
        return especial.removeIf(i -> i.getAgendamentoId().equals(agendamentoId))
                || preferencial.removeIf(i -> i.getAgendamentoId().equals(agendamentoId))
                || normal.removeIf(i -> i.getAgendamentoId().equals(agendamentoId));
    }

    /**
     * Retorna a ordem em que os pacientes SERÃO chamados, simulando a regra
     * em cópias das filas (as filas reais não são alteradas).
     */
    public List<ItemFila> ordemDeChamada() {
        Queue<ItemFila> esp = new ArrayDeque<>(especial);
        Queue<ItemFila> pref = new ArrayDeque<>(preferencial);
        Queue<ItemFila> norm = new ArrayDeque<>(normal);
        int seguidos = preferenciaisSeguidos;
        List<ItemFila> ordem = new ArrayList<>();

        ItemFila proximo;
        while ((proximo = proximoSegundoARegra(esp, pref, norm, seguidos)) != null) {
            ordem.add(proximo);
            seguidos = proximo.isPreferencial() ? seguidos + 1 : 0;
        }
        return ordem;
    }

    /** Fila preferencial na ordem em que será atendida: primeiro os 80+, depois os demais (cópia). */
    public List<ItemFila> listaPreferencial() {
        List<ItemFila> lista = new ArrayList<>(especial);
        lista.addAll(preferencial);
        return lista;
    }
    /** Pacientes da fila normal, na ordem de chegada (cópia, não altera a fila). */
    public List<ItemFila> listaNormal() { return new ArrayList<>(normal); }

    public ItemFila getEmAtendimento() { return emAtendimento; }
    public int tamanhoPreferencial() { return especial.size() + preferencial.size(); }
    public int tamanhoNormal() { return normal.size(); }
    public int total() { return tamanhoPreferencial() + normal.size(); }
}
