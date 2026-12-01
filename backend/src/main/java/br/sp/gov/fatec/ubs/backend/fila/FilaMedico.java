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
 * A recepção decide DE QUAL fila chamar ("Chamar preferencial" ou "Chamar normal");
 * dentro de cada fila, quem chegou primeiro é chamado primeiro.
 *
 * ArrayDeque é a implementação de fila do Java: offer() coloca no fim e
 * poll() tira do começo, as duas em O(1).
 */
public class FilaMedico {

    private final Queue<ItemFila> especial = new ArrayDeque<>();      // idosos 80+
    private final Queue<ItemFila> preferencial = new ArrayDeque<>();  // demais preferenciais
    private final Queue<ItemFila> normal = new ArrayDeque<>();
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
     * Tira o primeiro paciente da fila escolhida (dequeue) e coloca em atendimento.
     * Na preferencial, o 80+ vai antes dos outros preferenciais.
     * Retorna null se a fila escolhida estiver vazia.
     * Não deixa chamar enquanto alguém está em atendimento: senão esse paciente
     * se perderia (não daria para finalizar e ele voltaria para o check-in).
     */
    public ItemFila chamarDaFila(boolean filaPreferencial) {
        if (emAtendimento != null) {
            throw new IllegalStateException("Finalize o atendimento de " + emAtendimento.getNomePaciente()
                    + " (" + emAtendimento.getSenha() + ") antes de chamar o próximo");
        }
        ItemFila proximo;
        if (filaPreferencial) {
            proximo = !especial.isEmpty() ? especial.poll() : preferencial.poll();
        } else {
            proximo = normal.poll();
        }
        if (proximo != null) {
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

    /** Libera o médico (consulta realizada ou paciente não compareceu), se for desse agendamento. */
    public boolean finalizarAtendimento(Long agendamentoId) {
        if (emAtendimento != null && emAtendimento.getAgendamentoId().equals(agendamentoId)) {
            emAtendimento = null;
            return true;
        }
        return false;
    }

    /** Remove um paciente que desistiu de esperar (O(n): precisa procurar na fila). */
    public boolean remover(Long agendamentoId) {
        return especial.removeIf(i -> i.getAgendamentoId().equals(agendamentoId))
                || preferencial.removeIf(i -> i.getAgendamentoId().equals(agendamentoId))
                || normal.removeIf(i -> i.getAgendamentoId().equals(agendamentoId));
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
