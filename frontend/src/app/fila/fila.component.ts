import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSelectModule } from '@angular/material/select';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { AgendamentoService } from '../service/agendamento.service';
import { FilaService, ItemFila, SituacaoFila } from '../service/fila.service';
import { Agendamento, StatusAgendamento } from '../model/agendamento.model';

@Component({
  selector: 'app-fila',
  standalone: true,
  imports: [CommonModule, FormsModule, MatCardModule, MatButtonModule, MatIconModule,
    MatSelectModule, MatFormFieldModule, MatSnackBarModule],
  templateUrl: './fila.component.html',
  styleUrls: ['./fila.component.scss']
})
export class FilaComponent implements OnInit, OnDestroy {
  agendamentosDeHoje: Agendamento[] = [];
  filas: SituacaoFila[] = [];
  agendamentoSelecionado: number | null = null;
  prioridadeSelecionada = '';
  prioridades: string[] = [];   // vem do backend (GET /api/fila/prioridades)
  /** Momento da última atualização, usado para calcular o tempo de espera. */
  agora = Date.now();
  static readonly ESPERA_LONGA_MIN = 30;
  private atualizacao?: ReturnType<typeof setInterval>;

  constructor(
    private filaService: FilaService,
    private agendamentoService: AgendamentoService,
    private snackBar: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.filaService.prioridades().subscribe(p => this.prioridades = p);
    this.carregar();
    // atualiza filas E agendamentos a cada 10s (outra recepção/médico pode ter mexido)
    this.atualizacao = setInterval(() => this.carregar(), 10000);
  }

  ngOnDestroy(): void {
    clearInterval(this.atualizacao);
  }

  carregar(): void {
    this.carregarFilas();
    this.agendamentoService.listarTodos().subscribe(lista => {
      const hoje = new Date().toDateString();
      this.agendamentosDeHoje = lista
        .filter(a => new Date(a.dataHoraConsulta).toDateString() === hoje)
        .filter(a => a.status === StatusAgendamento.AGENDADO || a.status === StatusAgendamento.CONFIRMADO)
        .sort((a, b) => a.dataHoraConsulta.localeCompare(b.dataHoraConsulta));
    });
  }

  carregarFilas(): void {
    this.filaService.situacaoGeral().subscribe(f => {
      this.filas = f;
      this.agora = Date.now();
    });
  }

  /** Minutos que o paciente está esperando desde o check-in. */
  minutosEsperando(item: ItemFila): number {
    return Math.max(0, Math.floor((this.agora - new Date(item.horaChegada).getTime()) / 60000));
  }

  textoEspera(item: ItemFila): string {
    const min = this.minutosEsperando(item);
    if (min < 1) return 'agora';
    if (min < 60) return `há ${min} min`;
    return `há ${Math.floor(min / 60)}h${String(min % 60).padStart(2, '0')}`;
  }

  esperaLonga(item: ItemFila): boolean {
    return this.minutosEsperando(item) >= FilaComponent.ESPERA_LONGA_MIN;
  }

  /** Agendamentos de hoje que ainda não estão em nenhuma fila. */
  get disponiveisParaCheckin(): Agendamento[] {
    const naFila = new Set(this.filas.flatMap(f => f.aguardando.map(i => i.agendamentoId)));
    const atendidos = new Set(this.filas.map(f => f.emAtendimento?.agendamentoId));
    return this.agendamentosDeHoje.filter(a => !naFila.has(a.id) && !atendidos.has(a.id));
  }

  fazerCheckin(): void {
    if (!this.agendamentoSelecionado) return;
    this.filaService.checkin(this.agendamentoSelecionado, this.prioridadeSelecionada).subscribe({
      next: item => {
        this.mensagem(`Senha ${item.senha} – ${item.nomePaciente}` +
          (item.preferencial ? ` (preferencial: ${item.motivoPrioridade})` : ''));
        this.agendamentoSelecionado = null;
        this.prioridadeSelecionada = '';
        this.carregar();
      },
      error: err => this.mensagem(err.error?.erro || 'Erro ao fazer check-in')
    });
  }

  chamar(fila: SituacaoFila): void {
    this.filaService.chamarProximo(fila.medicoId).subscribe({
      next: item => {
        this.mensagem(item ? `Chamando senha ${item.senha}: ${item.nomePaciente}` : 'Fila vazia');
        this.carregarFilas();
      },
      error: err => {
        this.mensagem(err.error?.erro || 'Erro ao chamar próximo');
        this.carregarFilas();
      }
    });
  }

  finalizar(item: ItemFila): void {
    this.filaService.finalizar(item.medicoId, item.agendamentoId).subscribe({
      // recarrega também os agendamentos: senão o paciente (agora REALIZADO) volta a aparecer no check-in
      next: () => { this.mensagem(`Atendimento de ${item.nomePaciente} finalizado`); this.carregar(); },
      error: () => this.mensagem('Erro ao finalizar atendimento')
    });
  }

  /** Chamada manual: a pessoa escolhe de qual fila chamar, furando a regra 2:1. */
  chamarDaFila(fila: SituacaoFila, tipo: 'preferencial' | 'normal'): void {
    this.filaService.chamarDaFila(fila.medicoId, tipo).subscribe({
      next: item => {
        this.mensagem(item ? `Chamando senha ${item.senha}: ${item.nomePaciente} (chamada manual)` : `Fila ${tipo} vazia`);
        this.carregarFilas();
      },
      error: err => {
        this.mensagem(err.error?.erro || 'Erro ao chamar');
        this.carregarFilas();
      }
    });
  }

  chamarDeNovo(item: ItemFila): void {
    this.filaService.chamarDeNovo(item.medicoId).subscribe({
      next: atual => {
        this.mensagem(`Chamando novamente senha ${atual.senha}: ${atual.nomePaciente} (${atual.vezesChamado}ª chamada)`);
        this.carregarFilas();
      },
      error: err => this.mensagem(err.error?.erro || 'Erro ao chamar de novo')
    });
  }

  naoCompareceu(item: ItemFila): void {
    if (!confirm(`${item.nomePaciente} (${item.senha}) não compareceu? O agendamento será marcado como falta.`)) {
      return;
    }
    this.filaService.naoCompareceu(item.medicoId, item.agendamentoId).subscribe({
      next: () => { this.mensagem(`${item.nomePaciente} não compareceu (falta)`); this.carregar(); },
      error: err => this.mensagem(err.error?.erro || 'Erro ao registrar falta')
    });
  }

  remover(item: ItemFila): void {
    this.filaService.remover(item.agendamentoId).subscribe({
      next: () => { this.mensagem(`${item.nomePaciente} saiu da fila (falta)`); this.carregar(); },
      error: () => this.mensagem('Erro ao remover da fila')
    });
  }

  nomeMedico(fila: SituacaoFila): string {
    return fila.emAtendimento?.nomeMedico || fila.aguardando[0]?.nomeMedico || `Médico ${fila.medicoId}`;
  }

  // trackBy: evita recriar a lista inteira a cada atualização automática
  porId = (_: number, a: Agendamento) => a.id;
  porMedico = (_: number, f: SituacaoFila) => f.medicoId;
  porAgendamento = (_: number, i: ItemFila) => i.agendamentoId;

  hora(s: string): string {
    return new Date(s).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });
  }

  /** Data e horário marcados, ex.: "01/12/2026 às 09:00". */
  dataHora(s: string): string {
    const d = new Date(s);
    return `${d.toLocaleDateString('pt-BR')} às ${this.hora(s)}`;
  }

  private mensagem(msg: string): void {
    this.snackBar.open(msg, 'Fechar', { duration: 4000 });
  }
}
