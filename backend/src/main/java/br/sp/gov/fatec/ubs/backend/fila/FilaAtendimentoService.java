package br.sp.gov.fatec.ubs.backend.fila;

import br.sp.gov.fatec.ubs.backend.model.Agendamento;
import br.sp.gov.fatec.ubs.backend.repositories.AgendamentoRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controla a fila de atendimento (check-in na recepção -> chamada pelo médico).
 *
 * Guarda um Map<idDoMedico, FilaMedico>: cada médico tem a sua própria fila.
 * Os métodos são synchronized porque várias requisições (recepção e médicos)
 * podem mexer nas filas ao mesmo tempo.
 */
@Service
public class FilaAtendimentoService {

    /** Únicas prioridades aceitas no check-in (a tela usa esta mesma lista via GET /api/fila/prioridades). */
    public static final List<String> PRIORIDADES = List.of(
            ItemFila.IDOSO_80,
            "Idoso (60+)",
            "Gestante",
            "Lactante",
            "Pessoa com criança de colo",
            "Pessoa com deficiência",
            "Pessoa com autismo (TEA)",
            "Obeso");

    private final AgendamentoRepository agendamentoRepository;

    private final Map<Long, FilaMedico> filasPorMedico = new LinkedHashMap<>();
    /** agendamentoId -> medicoId: evita check-in duplicado e acha a fila de quem desistiu. */
    private final Map<Long, Long> agendamentosNaFila = new HashMap<>();
    private int contadorPreferencial = 0;
    private int contadorNormal = 0;
    private LocalDate diaDasFilas = LocalDate.now();

    public FilaAtendimentoService(AgendamentoRepository agendamentoRepository) {
        this.agendamentoRepository = agendamentoRepository;
    }

    /** A fila é do dia: se o dia mudou, começa tudo do zero (senhas voltam para 001). */
    private void reiniciarSeMudouODia() {
        LocalDate hoje = LocalDate.now();
        if (!hoje.equals(diaDasFilas)) {
            filasPorMedico.clear();
            agendamentosNaFila.clear();
            contadorPreferencial = 0;
            contadorNormal = 0;
            diaDasFilas = hoje;
        }
    }

    /** Recepção registra a chegada do paciente e ele entra no fim da fila do seu médico. */
    public synchronized ItemFila fazerCheckin(Long agendamentoId, String prioridadeInformada) {
        reiniciarSeMudouODia();
        Agendamento agendamento = agendamentoRepository.findById(agendamentoId)
                .orElseThrow(() -> new IllegalArgumentException("Agendamento não encontrado"));

        if (agendamentosNaFila.containsKey(agendamentoId)) {
            throw new IllegalStateException("Paciente já está na fila");
        }
        boolean emAtendimento = filasPorMedico.values().stream()
                .anyMatch(f -> f.getEmAtendimento() != null
                        && f.getEmAtendimento().getAgendamentoId().equals(agendamentoId));
        if (emAtendimento) {
            throw new IllegalStateException("Paciente já está em atendimento");
        }
        Agendamento.StatusAgendamento status = agendamento.getStatus();
        if (status != Agendamento.StatusAgendamento.AGENDADO && status != Agendamento.StatusAgendamento.CONFIRMADO) {
            throw new IllegalStateException("Agendamento com status " + status + " não pode entrar na fila");
        }

        String motivo = motivoPrioridade(prioridadeInformada);
        boolean preferencial = motivo != null;
        String senha = preferencial
                ? String.format("P%03d", ++contadorPreferencial)
                : String.format("N%03d", ++contadorNormal);

        Long medicoId = agendamento.getMedico().getId();
        ItemFila item = new ItemFila(agendamentoId, medicoId,
                agendamento.getPaciente().getNomeCompleto(), agendamento.getMedico().getNomeCompleto(),
                senha, preferencial, motivo, LocalDateTime.now(), agendamento.getDataHoraConsulta());

        filasPorMedico.computeIfAbsent(medicoId, id -> new FilaMedico()).entrar(item);
        agendamentosNaFila.put(agendamentoId, medicoId);

        agendamento.setStatus(Agendamento.StatusAgendamento.CONFIRMADO);
        agendamentoRepository.save(agendamento);
        return item;
    }

    /**
     * Médico chama o próximo paciente da sua fila. Retorna null se a fila estiver vazia.
     * Lança IllegalStateException se ainda houver alguém em atendimento com esse médico.
     */
    public synchronized ItemFila chamarProximo(Long medicoId) {
        reiniciarSeMudouODia();
        FilaMedico fila = filasPorMedico.get(medicoId);
        if (fila == null) {
            return null;
        }
        return tirarDaFila(fila.chamarProximo());
    }

    /**
     * Chamada manual de uma fila específica (preferencial ou normal), furando a regra 2:1.
     * Retorna null se essa fila estiver vazia; lança IllegalStateException se houver alguém em atendimento.
     */
    public synchronized ItemFila chamarDaFila(Long medicoId, boolean filaPreferencial) {
        reiniciarSeMudouODia();
        FilaMedico fila = filasPorMedico.get(medicoId);
        if (fila == null) {
            return null;
        }
        return tirarDaFila(fila.chamarDaFila(filaPreferencial));
    }

    private ItemFila tirarDaFila(ItemFila chamado) {
        if (chamado != null) {
            agendamentosNaFila.remove(chamado.getAgendamentoId());
        }
        return chamado;
    }

    /** Médico terminou a consulta: libera o médico e o agendamento vira REALIZADO. */
    public synchronized void finalizarAtendimento(Long medicoId, Long agendamentoId) {
        encerrarAtendimento(medicoId, agendamentoId, Agendamento.StatusAgendamento.REALIZADO);
    }

    /** Paciente chamado não apareceu no consultório: libera o médico e o agendamento vira FALTOU. */
    public synchronized void naoCompareceu(Long medicoId, Long agendamentoId) {
        encerrarAtendimento(medicoId, agendamentoId, Agendamento.StatusAgendamento.FALTOU);
    }

    /**
     * Chama de novo a senha de quem está em atendimento com esse médico.
     * Lança IllegalArgumentException se não houver ninguém em atendimento.
     */
    public synchronized ItemFila chamarDeNovo(Long medicoId) {
        FilaMedico fila = filasPorMedico.get(medicoId);
        ItemFila atual = fila == null ? null : fila.chamarDeNovo();
        if (atual == null) {
            throw new IllegalArgumentException("Nenhum paciente em atendimento com esse médico");
        }
        return atual;
    }

    private void encerrarAtendimento(Long medicoId, Long agendamentoId, Agendamento.StatusAgendamento novoStatus) {
        FilaMedico fila = filasPorMedico.get(medicoId);
        if (fila == null || !fila.finalizarAtendimento(agendamentoId)) {
            throw new IllegalArgumentException("Esse paciente não está em atendimento com esse médico");
        }
        agendamentoRepository.findById(agendamentoId).ifPresent(a -> {
            a.setStatus(novoStatus);
            agendamentoRepository.save(a);
        });
    }

    /** Paciente desistiu: sai da fila e o agendamento é marcado como FALTOU. */
    public synchronized void removerDaFila(Long agendamentoId) {
        Long medicoId = agendamentosNaFila.remove(agendamentoId);
        if (medicoId == null) {
            throw new IllegalArgumentException("Paciente não está na fila");
        }
        filasPorMedico.get(medicoId).remover(agendamentoId);
        agendamentoRepository.findById(agendamentoId).ifPresent(a -> {
            a.setStatus(Agendamento.StatusAgendamento.FALTOU);
            agendamentoRepository.save(a);
        });
    }

    /** Situação da fila de um médico: quem está sendo atendido e a ordem de quem vem depois. */
    public synchronized Map<String, Object> situacao(Long medicoId) {
        FilaMedico fila = filasPorMedico.getOrDefault(medicoId, new FilaMedico());
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("medicoId", medicoId);
        resposta.put("emAtendimento", fila.getEmAtendimento());
        resposta.put("aguardando", fila.ordemDeChamada());
        resposta.put("filaPreferencial", fila.listaPreferencial());
        resposta.put("filaNormal", fila.listaNormal());
        resposta.put("totalPreferencial", fila.tamanhoPreferencial());
        resposta.put("totalNormal", fila.tamanhoNormal());
        return resposta;
    }

    /** Situação de todas as filas (tela da recepção). */
    public synchronized List<Map<String, Object>> situacaoGeral() {
        reiniciarSeMudouODia();
        List<Map<String, Object>> lista = new ArrayList<>();
        for (Long medicoId : filasPorMedico.keySet()) {
            lista.add(situacao(medicoId));
        }
        return lista;
    }

    /**
     * Decide se o paciente é preferencial. Retorna o motivo ou null se for atendimento normal.
     * Só a recepção decide: o paciente vai para a fila preferencial apenas se uma prioridade
     * for escolhida no check-in (idoso, gestante, PcD...). Nada é marcado automaticamente;
     * "Nenhuma" = fila normal. Só aceita valores da lista {@link #PRIORIDADES}.
     */
    static String motivoPrioridade(String prioridadeInformada) {
        if (prioridadeInformada == null || prioridadeInformada.isBlank()) {
            return null;
        }
        String prioridade = prioridadeInformada.trim();
        if (!PRIORIDADES.contains(prioridade)) {
            throw new IllegalArgumentException("Prioridade inválida: " + prioridade);
        }
        return prioridade;
    }

    /** true se for vazia ("Nenhuma") ou uma das prioridades da lista. */
    public static boolean prioridadeValida(String prioridadeInformada) {
        return prioridadeInformada == null || prioridadeInformada.isBlank()
                || PRIORIDADES.contains(prioridadeInformada.trim());
    }
}
