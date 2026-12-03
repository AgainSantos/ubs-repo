package br.sp.gov.fatec.ubs.backend.fila;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

/**
 * Representa um paciente esperando na fila de atendimento de um médico.
 * Não é uma entidade do banco: a fila fica só na memória do servidor
 * enquanto a UBS está funcionando no dia.
 */
public class ItemFila {

    /** Prioridade especial (Lei 13.466/2017): maiores de 80 anos passam na frente dos outros preferenciais. */
    public static final String IDOSO_80 = "Idoso (80+)";

    private final Long agendamentoId;
    private final Long medicoId;
    private final String nomePaciente;
    private final String nomeMedico;
    private final String senha;          // ex.: P001 (preferencial) ou N001 (normal)
    private final boolean preferencial;
    private final String motivoPrioridade;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private final LocalDateTime horaChegada;

    /** Data e horário marcados no agendamento (pode ser null em testes). */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private final LocalDateTime dataHoraConsulta;

    /** Quantas vezes a senha já foi chamada no painel (0 enquanto espera na fila). */
    private int vezesChamado = 0;

    public ItemFila(Long agendamentoId, Long medicoId, String nomePaciente, String nomeMedico,
                    String senha, boolean preferencial, String motivoPrioridade, LocalDateTime horaChegada) {
        this(agendamentoId, medicoId, nomePaciente, nomeMedico, senha, preferencial, motivoPrioridade,
                horaChegada, null);
    }

    public ItemFila(Long agendamentoId, Long medicoId, String nomePaciente, String nomeMedico,
                    String senha, boolean preferencial, String motivoPrioridade, LocalDateTime horaChegada,
                    LocalDateTime dataHoraConsulta) {
        this.dataHoraConsulta = dataHoraConsulta;
        this.agendamentoId = agendamentoId;
        this.medicoId = medicoId;
        this.nomePaciente = nomePaciente;
        this.nomeMedico = nomeMedico;
        this.senha = senha;
        this.preferencial = preferencial;
        this.motivoPrioridade = motivoPrioridade;
        this.horaChegada = horaChegada;
    }

    public Long getAgendamentoId() { return agendamentoId; }
    public Long getMedicoId() { return medicoId; }
    public String getNomePaciente() { return nomePaciente; }
    public String getNomeMedico() { return nomeMedico; }
    public String getSenha() { return senha; }
    public boolean isPreferencial() { return preferencial; }
    public String getMotivoPrioridade() { return motivoPrioridade; }
    /** true para idosos 80+, que ficam à frente dos outros preferenciais. */
    public boolean isPrioridadeEspecial() { return IDOSO_80.equals(motivoPrioridade); }
    public LocalDateTime getHoraChegada() { return horaChegada; }
    public LocalDateTime getDataHoraConsulta() { return dataHoraConsulta; }
    public int getVezesChamado() { return vezesChamado; }

    /** Registra mais uma chamada da senha (primeira chamada ou "chamar de novo"). */
    void registrarChamada() { vezesChamado++; }
}
