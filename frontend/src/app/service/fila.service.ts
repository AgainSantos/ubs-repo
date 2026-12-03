import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { apiUrl } from '../core/api';

export interface ItemFila {
  agendamentoId: number;
  medicoId: number;
  nomePaciente: string;
  nomeMedico: string;
  senha: string;
  preferencial: boolean;
  prioridadeEspecial: boolean;   // idoso 80+: passa na frente dos outros preferenciais
  motivoPrioridade: string | null;
  horaChegada: string;
  dataHoraConsulta: string | null; // data e horário marcados no agendamento
  vezesChamado: number;          // quantas vezes a senha foi chamada (0 enquanto espera)
}

export interface SituacaoFila {
  medicoId: number;
  emAtendimento: ItemFila | null;
  filaPreferencial: ItemFila[];  // só preferenciais: primeiro os 80+, depois os demais (por chegada)
  filaNormal: ItemFila[];        // só normais, por ordem de chegada
  totalPreferencial: number;
  totalNormal: number;
}

@Injectable({ providedIn: 'root' })
export class FilaService {
  private apiUrl = apiUrl('api/fila'); // passa pelo nginx (/ubs-api), como os outros serviços

  constructor(private http: HttpClient) {}

  /** Prioridades aceitas pelo backend no check-in. */
  prioridades(): Observable<string[]> {
    return this.http.get<string[]>(`${this.apiUrl}/prioridades`);
  }

  checkin(agendamentoId: number, prioridade?: string): Observable<ItemFila> {
    return this.http.post<ItemFila>(`${this.apiUrl}/checkin/${agendamentoId}`, { prioridade: prioridade || null });
  }

  /** Chama o primeiro da fila escolhida pela recepção (null = fila vazia). */
  chamarDaFila(medicoId: number, fila: 'preferencial' | 'normal'): Observable<ItemFila | null> {
    return this.http.post<ItemFila | null>(`${this.apiUrl}/medico/${medicoId}/chamar-${fila}`, {});
  }

  chamarDeNovo(medicoId: number): Observable<ItemFila> {
    return this.http.post<ItemFila>(`${this.apiUrl}/medico/${medicoId}/chamar-de-novo`, {});
  }

  naoCompareceu(medicoId: number, agendamentoId: number): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/medico/${medicoId}/nao-compareceu/${agendamentoId}`, {});
  }

  finalizar(medicoId: number, agendamentoId: number): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/medico/${medicoId}/finalizar/${agendamentoId}`, {});
  }

  situacaoGeral(): Observable<SituacaoFila[]> {
    return this.http.get<SituacaoFila[]>(this.apiUrl);
  }

  remover(agendamentoId: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${agendamentoId}`);
  }
}
