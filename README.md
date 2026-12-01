## Grupos turma 2026

- Caio
- Caua
- Diogo
- Gabriel Braga
- Gabriel Paulino
- Raul
- Samuel
- Vitor


---

## Funcionalidade extra (Avaliação P3 – Vitor): Fila de Atendimento com Prioridade

Tela **Fila de Atendimento** (menu do administrador) onde a recepção faz o *check-in* dos pacientes
que têm consulta no dia e o médico chama o próximo paciente.

**Estrutura de dados: Fila (Queue / FIFO)** — `java.util.ArrayDeque`.
Cada médico tem duas filas, mostradas lado a lado na tela: **preferencial** e **normal**.
No check-in a recepção escolhe a prioridade (Idoso 60+, Gestante, Lactante, Pessoa com deficiência...);
se escolher **"Nenhuma"**, o paciente vai para a fila normal. Nada é marcado automaticamente pelo cadastro.
Quem chega primeiro é chamado primeiro dentro de cada fila. Para a fila normal não ficar parada,
a cada **2 preferenciais** é chamado **1 normal**. O médico só pode chamar o próximo depois de
**finalizar** o atendimento atual. As filas de cada médico ficam num `Map<idMedico, FilaMedico>`.

- **Idoso 80+ (Lei 13.466/2017):** dentro da preferencial, os maiores de 80 anos ficam numa fila
  própria que é atendida antes dos outros preferenciais (a regra 2:1 com a fila normal continua valendo).
- **Prioridades válidas:** o backend só aceita as prioridades da lista (`GET /api/fila/prioridades`);
  qualquer outro valor é recusado com erro 400.
- **Chamada automática ou manual:** "Chamar próximo (2:1)" segue a regra automática; os botões
  "Chamar preferencial" e "Chamar normal" deixam a recepção escolher a fila quando precisar
  (ex.: muitos preferenciais esperando). Dentro da fila escolhida vale a ordem de chegada (80+ primeiro),
  e a chamada manual também conta na regra 2:1.
- **Paciente chamado que não aparece:** o médico pode **chamar de novo** a senha (a tela mostra
  quantas vezes já foi chamada) ou marcar **não compareceu**, que libera o consultório e marca o
  agendamento como FALTOU (em vez de REALIZADO).
- **Tempo de espera:** a tela mostra há quanto tempo cada paciente está esperando e destaca em
  vermelho quem passou de 30 minutos.

Arquivos principais:
- `backend/.../fila/FilaMedico.java` – as filas (80+, preferencial, normal) e a regra de chamada
- `backend/.../fila/FilaAtendimentoService.java` – check-in, chamada, finalização e desistência
- `backend/.../fila/FilaAtendimentoController.java` – endpoints `/api/fila`
- `frontend/src/app/fila/` – tela Angular
- `backend/src/test/.../fila/FilaMedicoTest.java` – testes da fila

Endpoints:
| Método | URL | O que faz |
|---|---|---|
| POST | `/api/fila/checkin/{agendamentoId}` | coloca o paciente no fim da fila (corpo opcional `{"prioridade":"Gestante"}`; 400 se a prioridade não for válida) |
| GET | `/api/fila/prioridades` | lista de prioridades aceitas no check-in |
| POST | `/api/fila/medico/{medicoId}/chamar` | tira o próximo da fila (204 se vazia, 409 se ainda há paciente em atendimento) |
| POST | `/api/fila/medico/{medicoId}/chamar-preferencial` | chamada manual do primeiro da fila preferencial (204 se vazia, 409 se há alguém em atendimento) |
| POST | `/api/fila/medico/{medicoId}/chamar-normal` | chamada manual do primeiro da fila normal (204 se vazia, 409 se há alguém em atendimento) |
| GET | `/api/fila` | situação de todas as filas (`filaPreferencial`, `filaNormal` e `aguardando` na ordem de chamada) |
| GET | `/api/fila/medico/{medicoId}` | situação da fila de um médico |
| POST | `/api/fila/medico/{medicoId}/finalizar/{agendamentoId}` | médico terminou a consulta (agendamento vira REALIZADO) |
| POST | `/api/fila/medico/{medicoId}/chamar-de-novo` | chama de novo a senha de quem está em atendimento (404 se ninguém) |
| POST | `/api/fila/medico/{medicoId}/nao-compareceu/{agendamentoId}` | paciente chamado não apareceu (libera o médico e o agendamento vira FALTOU) |
| DELETE | `/api/fila/{agendamentoId}` | paciente desistiu (sai da fila e o agendamento vira FALTOU) |

Como testar: faça login como admin → **Agendamentos** → crie agendamentos para hoje →
**Fila de Atendimento** → faça o check-in de todos, escolhendo uma prioridade para alguns e "Nenhuma"
para os outros → clique em **Chamar próximo** / **Finalizar** e veja a ordem P, P, N, P, N...

### Rodar localmente com banco em memória (sem MySQL/Docker)

Perfil `local`: usa banco **H2 em memória** e já cria dados de exemplo (2 médicos, 7 pacientes e
agendamentos para hoje). Os dados somem quando o backend é desligado.

```bash
# backend (porta 8080)
cd backend
LISTA_HOSTS=http://localhost:4200 ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

```bash
# frontend (porta 4200), em outro terminal
cd frontend
npm install
npx ng serve
```

Acesse http://localhost:4200 e entre com o admin padrão do projeto (`super.admin@email.com` / `123456`),
depois abra **Fila de Atendimento**.

> No Windows, se o usuário tiver acento no nome e o backend falhar com
> `Unable to establish loopback connection`, adicione
> `-Dspring-boot.run.jvmArguments="-Djdk.net.unixdomain.tmpdir=C:/Users/Public"`.
