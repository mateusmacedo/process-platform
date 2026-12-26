Situação: FINAL

# Retorno: a execução dos eventos intermediários e de fim (partes 4 e 5)

Issues #208, #209, #210, #211, #215, #216, #217, #218, #220 e #221, na camada de execução (`run`, `run-persistence`, `contracts`, `outbox` e `task`). Ponto de partida: o commit `957b9980` e a seção "Contratos para a execução e para o painel" do [retorno do núcleo](./retorno-fluxo-e-fins-nucleo.md). Nada foi compilado nem testado: quem orquestra compila e valida.

## Andamento

| Item                                                                    | Situação                                     |
| ----------------------------------------------------------------------- | -------------------------------------------- |
| Contrato da API e dos eventos (`termination`, `terminated`)             | escrito                                      |
| Total de ocorrências pelo `TimerCycle` do núcleo                        | escrito                                      |
| #216 término (worker), com os testes                                    | escrito                                      |
| #211 tempo no fluxo (worker), com os testes                             | escrito                                      |
| #208, #209 e #210 marco, passagem, escalação, mensagem e sinal no fluxo | testes escritos; a produção já servia        |
| #217, #218 e #220 fins com resultado e o fim sem Fim                    | testes escritos; a produção já servia        |
| #221                                                                    | sem código: depende das partes 3 e 10        |
| Listas de replay                                                        | escritas; faltam gravar os quatro históricos |
| Equivalência com a simulação                                            | escrita                                      |
| Documentação (ADRs e READMEs)                                           | escrita                                      |

## O que já existia antes desta entrega

Conferido por leitura no commit `957b9980`; as linhas são as de agora. O que está pronto não foi reescrito: entrou só o teste que faltava.

Atalhos: `G/` é `packages/process-graph/src/main/java/.../graph/domain/model/`; `C/`, `apps/backend/run/core/src/main/java/.../run/core/domain/model/`; `W/`, `apps/backend/run/worker/src/main/java/.../worker/adapters/in/engine/`; `Q/`, a pasta `in/queue/` ao lado dela; `P/`, `packages/run-persistence/src/main/java/.../run/persistence/`; `TW/`, `TQ/`, `TC/` e `TP/`, as pastas de teste correspondentes.

| Issue                           | O que já funcionava                                                                                                                                                                                                                                                            | Teste que já provava                                                                                                                                | O que faltava, e entrou                                                                                                                                                                                                                  |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #208 marco no fluxo             | `G/RunFlow.java:242` lança `MilestoneReached` sem olhar o tipo do nó; `W/InterpreterWorkflow.java:2304` o projeta quando o vínculo tem o marco; `C/ProcessRun.java:964` gera `card.milestone-requested.v1`; o `board` mede `MilestoneToCardDelay` (`CommandsHandler.java:136`) | `TW/InterpreterWorkflowTest.java:263`, `:289`, `:307` (com tarefa e Fim)                                                                            | O caso do "Lançar evento" sem gatilho: `TW/InterpreterWorkflowFlowEventsTest.java:128`                                                                                                                                                   |
| #208 passagem sem marco         | `G/RunFlow.java:328` grava a saída; `G/RunStepStates.java:44` marca a etapa como feita; `W/StepStatesView.java:85` leva as duas; o painel as desenha (`run-marks.ts:67` e `:165`)                                                                                              | `InterpreterFlowEndsTest.java:49`, só no núcleo                                                                                                     | A prova pelo worker: `TW/InterpreterWorkflowFlowEventsTest.java:157` (D13)                                                                                                                                                               |
| #208 escalação lançada no fluxo | `G/RunEscalations.java:104` leva o nome do nó; fatos `EscalationThrown`, `EscalationCaught` e `EscalationUnresolved` (`C/RunFact.java:195`, `:211`, `:222`)                                                                                                                    | `TW/InterpreterWorkflowEscalationsTest.java:121` e `:144`                                                                                           | O nome do evento conferido fato a fato: `TW/InterpreterWorkflowFlowEventsTest.java:176`                                                                                                                                                  |
| #209 e #217 mensagem            | `G/RunMessageEvents.java:35` envia de qualquer nó com definição; `run.message-sent.v1` com o nome da etapa e o da mensagem (`C/RunFact.java:283`); `Q/MessageReport.java:79` e `:87` (linha e `MessageDeliveries`) não olham o tipo do nó; `traceparent` pela outbox           | `TW/InterpreterWorkflowMessagesTest.java:152`, `:198`, `:340`, `:406`; `TW/MessageSentTraceTest.java:109`; `TQ/MessageRoutesTest.java:227` e `:272` | O laço (`TW/InterpreterWorkflowFlowEventsTest.java:202`), o Fim (`TW/InterpreterWorkflowEndResultsTest.java:108`) e a contagem por origem (`TQ/MessageRoutesTest.java:255`)                                                              |
| #210 e #218 sinal               | `G/RunSignalEvents.java:39`; `run.signal-thrown.v1` (`C/RunFact.java:248`); `Q/SignalReach.java:29` (`SignalBroadcastReach`), sem olhar o tipo do nó                                                                                                                           | `TW/InterpreterWorkflowSignalEventsTest.java:85`, `:139`, `:284`; `TQ/SignalBroadcastRoutesTest.java:84`, `:130`                                    | O laço (`TW/InterpreterWorkflowFlowEventsTest.java:238`), o Fim (`TW/InterpreterWorkflowEndResultsTest.java:108`) e o zero do sinal lançado pelo processo (`TQ/SignalBroadcastRoutesTest.java:154`); só o publicado de fora tinha o caso |
| #218 erro e escalação no Fim    | `G/RunErrors.java:138`; o `WARN` "Erro sem captura" e o incidente `unhandled-error`                                                                                                                                                                                            | `TW/InterpreterWorkflowErrorsTest.java:342`, `:436`; `TW/InterpreterWorkflowEscalationsTest.java:384`                                               | O nome do Fim nos quatro fatos do mesmo processo: `TW/InterpreterWorkflowEndResultsTest.java:108`                                                                                                                                        |
| #220 os dois desfechos          | `G/RunStep.java:765` ("Concluído") e `:768` ("Caminho sem continuação"); `G/RunFlow.java:323`                                                                                                                                                                                  | Só no núcleo                                                                                                                                        | `TW/InterpreterWorkflowEndResultsTest.java:159` e `:183`                                                                                                                                                                                 |
| #211 tempo no fluxo             | O temporizador e a espera com prazo do formato antigo, sem medida do atraso                                                                                                                                                                                                    | `TW/InterpreterWorkflowTest.java`, `TW/InterpreterWorkflowResumeTest.java:73`                                                                       | A definição de evento, as linhas e a medida: código novo                                                                                                                                                                                 |
| #216 término                    | Nada na execução: as etapas que sobravam na raiz saíam como decididas                                                                                                                                                                                                          | Nenhum                                                                                                                                              | Código novo                                                                                                                                                                                                                              |
| #221                            | Nada desta camada                                                                                                                                                                                                                                                              | Nenhum                                                                                                                                              | Sem código (veja "Requisitos")                                                                                                                                                                                                           |

## Para decidir ou conferir

1. **#220, Fim opcional e implícito** (10:10-148 e 149): o núcleo os recusa, e a execução não tem o que fazer. É o ponto 1 do retorno do núcleo; a issue não fecha completa sem a decisão do mantenedor.
2. **`run-consumer` antes do worker**: a #216 só pede o `task` antes. O `run-consumer` antigo recusa de vez o aviso com `terminated`, e a tarefa ficaria aberta na caixa da pessoa (seção "Implantação").
3. **A mãe espera as filhas que o término encerra** antes de o workflow fechar (D6). A tela não espera, porque o fechamento já foi gravado.
4. **O tempo que não se calcula no fluxo abre a etapa para uma pessoa**, com `WARN` (D12). É a decisão 6 do núcleo; a alternativa é o incidente que a borda que se repete já abre.
5. **Dois marcadores novos, e não três**: sem o `bpmn-end-results` que o desenho 5 citava (D9).
6. **A projeção que a conciliação corrige fica sem `termination`** (D16).

## O que o painel e o BFF precisam saber

### 1. A execução encerrada por término

`GET /v1/workspaces/{workspaceId}/runs/{runId}` e as demais respostas que levam `closing`. A causa continua `completed` e o desfecho é o do Fim de término; o que diz que houve término é o membro novo `termination`, que vem `null` nas outras execuções, inclusive nas já gravadas.

```json
{
  "closing": {
    "cause": "completed",
    "outcome": { "kind": "other", "label": "Pedido encerrado" },
    "reason": null,
    "closedAt": "2026-12-26T12:00:00Z",
    "termination": { "step": "fim-termino", "name": "Encerrar tudo" }
  }
}
```

- `step` é o endereço do Fim, e `name`, o nome dele no desenho.
- `termination` só existe quando o término foi na raiz. O término dentro de um subprocesso não encerra a execução: ele aparece só na linha do tempo (item 2).
- O `run.closed.v1` da linha do tempo leva o mesmo membro no corpo, `termination: { step, name }`, e o omite quando não houve término.

### 2. O fato do término na linha do tempo: `run.scope-terminated.v1`

Um por término alcançado, na raiz e no subprocesso. Na raiz ele sai logo antes do `run.closed.v1`.

```json
{
  "type": "run.scope-terminated.v1",
  "body": {
    "runId": "run-1",
    "level": "subprocess",
    "scope": "node-conferencia",
    "scopeName": "Conferência",
    "step": "node-conferencia/node-fim",
    "stepName": "Encerrar conferência",
    "cancelledSteps": 2,
    "cancelledItems": 3,
    "cancelledActivities": 1,
    "droppedArrivals": 0
  }
}
```

| Campo                 | O que é                                                                                               |
| --------------------- | ----------------------------------------------------------------------------------------------------- |
| `level`               | `process` (a raiz) ou `subprocess`                                                                    |
| `scope` e `scopeName` | O endereço e o nome do subprocesso que terminou; faltam em `level: "process"`                         |
| `step` e `stepName`   | O Fim de término                                                                                      |
| `cancelledSteps`      | Quantas etapas abertas saíram                                                                         |
| `cancelledItems`      | Quantos itens de "para cada" ficaram sem terminar                                                     |
| `cancelledActivities` | Quantas atividades automáticas estavam em curso, só a contagem; maior que zero pede o aviso do efeito |
| `droppedArrivals`     | Quantos caminhos do mesmo passo chegaram depois do término e não seguiram                             |

### 3. O que saiu por causa do término

- **Motivo novo `terminated`** no campo `reason` dos fatos de retirada: `task.withdrawn.v1`, `run.timer-withdrawn.v1`, `run.signal-wait-withdrawn.v1`, `run.message-wait-withdrawn.v1`, `run.child-withdrawn.v1`, `run.activity-withdrawn.v1` e `run.incident-withdrawn.v1`, ao lado de `interrupted`, `path_ended` e `expired`. A tarefa retirada no serviço `task` tem o mesmo motivo. Tela sem o texto novo mostra o motivo sem tradução.
- **Atividade automática em curso**: sai `run.activity-cancelled.v1`, o fato que já existe para a borda, sem `exception`, `exceptionName`, `trigger` nem `messageName`, e com `termination: { step, name }` do Fim:

```json
{
  "type": "run.activity-cancelled.v1",
  "body": {
    "runId": "run-1",
    "activationId": "token-7",
    "step": "node-cobrar",
    "stepName": "Cobrar cliente",
    "activityTitle": "Requisição HTTP",
    "termination": { "step": "fim-termino", "name": "Encerrar tudo" }
  }
}
```

O texto é o mesmo aviso de hoje: o efeito pode ter ocorrido, e o término não desfaz.

- **Execução filha** de uma etapa que o término tirou: com "cancelar junto" ela fecha com `closing.cause` = `cancelled` e `closing.reason` = "Encerrada pelo término do processo que a chamou.", sem as tarefas que desfazem as etapas; com "deixar terminar" ela segue sozinha. Na mãe, a etapa sai em `run.child-withdrawn.v1` com `reason` = `terminated`.

### 4. O tempo no fluxo

Nada muda na forma: a etapa de tempo (`timer` e `wait-event` por tempo) sai em `activations` com `waiting: "time"` e `dueAt`, e a linha do tempo tem `run.timer-started.v1` com o vencimento já calculado, também quando ele vem de um ciclo. A etapa cujo tempo não se calcula abre para uma pessoa, como na simulação.

### 5. A passagem sem parada

O marco sem gatilho e o lançamento sem marco não abrem ativação. O diagrama os marca pelo mesmo caminho do gateway: `stepStates.states` e `stepStates.takenExits`. Não há campo novo.

### 6. O que fica errado na tela até ela mudar

Conferido em `apps/frontend/backoffice/src/shared/process/`.

| Onde                                                                                      | O que aparece sem a mudança do painel                                                                         |
| ----------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| `run.closed.v1` da execução terminada (`timeline-text.ts`, `closedText`)                  | "Processo concluído: <desfecho>", sem dizer que um término encerrou o resto                                   |
| `run.scope-terminated.v1` (`timelineText`)                                                | O nome técnico do tipo, porque ele não está em `TEXTS`                                                        |
| `task.withdrawn.v1` com `terminated` (`withdrawnText`)                                    | **Texto errado**: "Etapa fechada: o caminho dela terminou", que é o de cada motivo diferente de `interrupted` |
| As outras retiradas com `terminated` (`wait-withdrawals.ts`, `withdrawalText`)            | "Espera do sinal retirada", sem o motivo                                                                      |
| `run.activity-cancelled.v1` do término (`boundary-timeline-text.ts`, `cancellationCause`) | **Causa errada**: sem `trigger`, o texto assume o gatilho de mensagem, e não o término                        |

O BFF repassa o corpo do `run`: nenhuma rota nova, nenhuma permissão nova, nenhum campo obrigatório novo.

## Decisões

### D1. Como a execução terminada aparece em `run.closed.v1`

- **Opções**: (a) causa nova `terminated`; (b) causa `completed` com o membro aditivo `termination: { step, name }`; (c) nada em `run.closed.v1`, só o fato do término.
- **Escolhida**: (b).
- **Por quê**: é o que o desenho 5 decidiu (D03, linhas 104 a 111). A causa nova quebraria o enum do esquema e quem decide por ela: o `board` compara a causa em `apps/backend/board/consumer/.../InboxCommands.java:218-220`.
- **Consumidores conferidos**: nenhum recusa o valor novo. O `board` lê os campos pelo nome (`InboxCommands.java:43` e `:99`, `InboxMessage.java:82`), e o `task` também (`apps/backend/task/consumer/.../InboxMessages.java:37` e `InboxMessage.java:75`). O `integration` guarda o corpo como texto e o repassa inteiro em `data` (`FanOutEvent.java:92-94` e `WebhookPayload.java:34`): quem assina `run.closed` passa a ver `termination`, um membro a mais.

### D2. O fato do término também na raiz, ao lado de `run.closed.v1`

- **Opções**: (a) fato só no subprocesso, porque a raiz já fecha a execução; (b) fato nos dois níveis.
- **Escolhida**: (b).
- **Por quê**: as contagens do que saiu e a medida `ScopeTerminated` com `level`=`process` (desenho 5, linhas 351 e 388) só existem no fato, e a medida é escrita onde o fato é gravado.

### D3. `run.scope-terminated.v1` não tem esquema em `packages/contracts`

- **Opções**: (a) esquema, como o `run.boundary-triggered.v1`; (b) sem esquema.
- **Escolhida**: (b).
- **Por quê**: o `README` de `packages/contracts` só dá esquema ao fato que alguém fora do serviço consome, e ninguém consome este. Sem esquema, `packages/outbox/.../Messages.java` (`published`) não o leva ao barramento: ele fica na linha do tempo, na outbox, até o TTL.

### D4. A atividade cancelada pelo término usa o fato que já existe

- **Opções**: (a) fato novo; (b) `run.activity-cancelled.v1` com `termination` no lugar da borda.
- **Escolhida**: (b).
- **Por quê**: o que aconteceu com a atividade é o mesmo (cancelada, com o efeito possível), e a tela já tem o aviso.

### D5. A filha encerra por um sinal da mãe, e não pelo cancelamento

- **Opções**: (a) cancelar a filha pelo Temporal, como hoje; (b) cancelar e mandar junto um aviso de "não compense"; (c) um sinal novo, `terminate`, que a filha cumpre pelo caminho do cancelamento sem compensar.
- **Escolhida**: (c), em `RunWorkflow.terminate(String callerRunId)`.
- **Por quê**: é o desenho 5 (linhas 285 a 298). Em (a), a filha cancelada abre as tarefas que desfazem as etapas, e o término não compensa. Em (b), nada garante que o aviso chegue antes do cancelamento.
- **Consequência**: a filha termina normalmente para o Temporal e devolve à mãe a visão com `status` = `cancelled` (`RunView.CANCELLED`); a mãe a lê como cancelada (`InterpreterWorkflow.closingOf`), e a conciliação também (`TemporalExecutionEngine.closedWith`).

### D6. A mãe espera as filhas que o término encerra antes de fechar

- **Opções**: (a) fechar logo; (b) esperar o fim delas num escopo destacado.
- **Escolhida**: (b), em `Terminations.awaitChildren`.
- **Por quê**: a filha de "cancelar junto" tem a política `REQUEST_CANCEL`: a mãe que fechasse antes pediria o cancelamento, e a filha compensaria. O `run.closed.v1` da mãe já saiu quando a espera começa, e por isso a tela não espera.

### D7. O motivo `terminated` vale por etapa, e o passo que encerra a execução também retira

- **Opções**: (a) na raiz, tratar as etapas que sobraram como decisão tomada, como no Fim comum; (b) retirar cada uma com o motivo `terminated`.
- **Escolhida**: (b), em `InterpreterWorkflow.endingOf` e `closedView`.
- **Por quê**: o critério de aceite da #216 pede a tarefa retirada com o motivo do término. A etapa que uma borda interrompeu antes do término no mesmo passo continua `interrupted`, e a que venceu pelo prazo, `expired`: vale o primeiro motivo do passo (`Terminations.of`).

### D8. `cancelledActivities` do fato conta só a atividade que estava em curso

- **Opções**: (a) o número de fichas do efeito do núcleo; (b) as que o worker cancelou de fato.
- **Escolhida**: (b), em `Terminations.reached`.
- **Por quê**: a lista do núcleo inclui a atividade parada num incidente (`RunMessageEvents.java:164-178` do `process-graph`), que não estava rodando. Contá-la daria um aviso de efeito possível que não existe.

### D9. Um marcador por mudança do workflow: `bpmn-terminate` e `bpmn-intermediate-timers`

- **Opções**: (a) nenhum, porque nenhuma versão publicada antes aceita os elementos (o precedente da repetição, ADR 0043, linha 76); (b) um por fatia, como o desenho 4 pede (linhas 241 e 343); (c) também `bpmn-end-results` (desenho 5, linha 190).
- **Escolhida**: (b), sem o `bpmn-end-results`.
- **Por quê**: os fins com dados, de erro, escalação e sinal saem por efeitos que já têm marcador (`bpmn-errors`, `bpmn-escalations`, `bpmn-signals`, `bpmn-messages`), e um marcador que não guarda comando nenhum só ocuparia o histórico. Os dois novos só são consultados no passo que tem o elemento novo, e os históricos gravados não os ganham.

### D10. O atraso do temporizador do fluxo vai dentro da decisão da etapa

- **Opções**: (a) fato novo de disparo; (b) os três instantes (previsto, armado e disparado) como membro opcional do efeito `decision-taken`, só para a medida; (c) medir no workflow.
- **Escolhida**: (b), em `EffectView.DecisionTaken.firing`, `InterpreterEffect.DecisionTaken.firing` e `RunFact.StepDecided.firing`.
- **Por quê**: a etapa de tempo já sai como decisão tomada, e a medida é escrita uma vez, onde o fato é gravado. Em (c), ela se repetiria quando o Temporal refaz a tarefa. O corpo do `run.step-decided.v1` não muda, e o membro sai do JSON quando falta.
- **Consequência**: a projeção do temporizador passa a levar `firing`. Os testes que comparam essa decisão por igualdade mudaram por causa do contrato novo (lista em "Testes").

### D11. O instante em que o relógio armou atravessa o recomeço

- **Opções**: (a) medir o atraso só pelo vencimento; (b) guardar o instante em `RunContinuation.Waiting.armedAt`, opcional.
- **Escolhida**: (b).
- **Por quê**: a data que já tinha passado ao armar dispara na hora, e contar desde ela mostraria um atraso que não existiu (`TimerFiring.delay`). No histórico anterior, sem o campo, o atraso conta do vencimento.

### D12. O tempo que não se calcula numa etapa do fluxo avisa em `WARN`

- **Opções**: (a) só o problema na trilha, que o núcleo já grava; (b) também uma linha, como a da borda.
- **Escolhida**: (b), em `StepClocks.warnNotEvaluated`, sem a frase do problema, que pode citar a expressão e os valores.
- **Por quê**: a etapa abre para uma pessoa em vez de esperar o relógio, e quem opera precisa saber sem abrir a trilha.

### D13. A passagem sem marco aparece pelo que já existe

- **Opções**: (a) o que já existe: a etapa entra em `stepStates.states` como feita, e a saída dela, em `stepStates.takenExits`; (b) um fato novo na linha do tempo; (c) uma linha de log.
- **Escolhida**: (a), com um teste que a prova (`InterpreterWorkflowFlowEventsTest.thePassageWithoutAFactShowsInTheStateOfTheSteps`).
- **Por quê**: o critério da #208 pede que a passagem apareça na execução, e ela já aparece no diagrama, como o gateway. O fato novo encheria a linha do tempo com algo que não teve efeito, e poria um comando a mais em cada histórico.
- **Fonte**: `RunFlow.depart` grava a saída, `RunStepStates` marca a etapa como feita, `StepStatesView` leva as duas à projeção, e o painel as desenha em `run-marks.ts`.

### D14. Os casos de medida ficam em `DynamoRunsMetricTest`

- **Opções**: (a) no teste novo da persistência do término; (b) em `DynamoRunsMetricTest`, ao lado das medidas que já existem.
- **Escolhida**: (b).
- **Por quê**: a #211 e a #216 pedem a prova "no molde de `DynamoRunsMetricTest`", e lá a linha EMF sai da gravação de verdade.

### D15. Nenhum tipo de nó nas medidas de mensagem e de sinal

- **Opções**: (a) acrescentar a origem (fluxo, borda ou Fim) a `MessageDeliveries` e a `SignalBroadcastReach`; (b) deixar como estão.
- **Escolhida**: (b).
- **Por quê**: as issues pedem que o evento conte na medida que existe. Quem entrega não sabe o tipo do nó, e a linha do tempo já diz a etapa.

### D16. A projeção corrigida pela conciliação fica sem `termination`

- **Opções**: (a) o workflow devolver o Fim de término no resultado, para a conciliação gravá-lo; (b) deixar a execução corrigida sem ele.
- **Escolhida**: (b).
- **Por quê**: a conciliação só age quando a projeção do fechamento se perdeu, e o que ela grava hoje já é o mínimo (`TemporalExecutionEngine.closedWith`). A execução fica concluída com o desfecho certo; falta só o nome do Fim. **Pede conferência**, se o mantenedor quiser o dado também nesse caso.

## Requisitos, por issue, na camada de execução

A coluna "Situação" fala só desta camada; a validação, a simulação e a suíte de conformidade estão no retorno do núcleo, e a tela, no do painel. "Escrito" quer dizer escrito e relido, sem compilar.

| Issue e requisitos                                                                                                   | Situação nesta camada                                                                                                                                                                                                                                              | Onde                                                                                                                      |
| -------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------- |
| **#208** 01:01-583, 10:10-194, 197, 11:11-003, 059 (sem gatilho: o marco e a passagem)                               | Pronto antes; prova nova                                                                                                                                                                                                                                           | `TW/InterpreterWorkflowFlowEventsTest.java:128` e `:157`                                                                  |
| **#208** 01:01-234 a 237, 587, 02:02-154, 10:10-206 (escalação lançada)                                              | Pronto antes; prova nova                                                                                                                                                                                                                                           | `TW/InterpreterWorkflowFlowEventsTest.java:176`                                                                           |
| **#208** 01:01-601, 02:02-143, 10:10-192, 198, 11:11-062                                                             | Só validação: nada a executar                                                                                                                                                                                                                                      | Retorno do núcleo                                                                                                         |
| **#209** 01:01-185 a 192, 389 a 400, 10:10-195, 320                                                                  | Pronto antes; prova nova, no laço                                                                                                                                                                                                                                  | `TW/InterpreterWorkflowFlowEventsTest.java:202`; `TQ/MessageRoutesTest.java:255`                                          |
| **#210** 01:01-242 a 249, 592                                                                                        | Pronto antes; prova nova, no laço                                                                                                                                                                                                                                  | `TW/InterpreterWorkflowFlowEventsTest.java:238`; `TQ/SignalBroadcastRoutesTest.java:154`                                  |
| **#211** 01:01-204 a 206, 401 a 403, 671 (formato antigo)                                                            | Continua; a medida passa a contar                                                                                                                                                                                                                                  | `TW/InterpreterWorkflowTest.java` (temporizador do bloco)                                                                 |
| **#211** 01:01-207, 404, 472 a 474, 585, 672, 10:10-204, 11:11-074, 077, 080, 083 (definição, data, duração e ciclo) | Escrito                                                                                                                                                                                                                                                            | `W/StepClocks.java`; `TW/InterpreterWorkflowIntermediateTimersTest.java:87`, `:133`, `:152`                               |
| **#211** 11:11-075, 081 (expressão)                                                                                  | Escrito                                                                                                                                                                                                                                                            | `TW/InterpreterWorkflowIntermediateTimersTest.java:175` e `:192`                                                          |
| **#211** 11:11-076, 079, 082 (exclusividade)                                                                         | Só validação                                                                                                                                                                                                                                                       | Retorno do núcleo                                                                                                         |
| **#215** 01:01-557, 11:11-099 e os tipos construídos                                                                 | O processo com cada evento roda no worker até o Fim de término                                                                                                                                                                                                     | `TW/InterpreterWorkflowFlowEventsTest.java:276`; `TW/SimulationEquivalenceTest.java:268`                                  |
| **#215** os demais (tipos fora do escopo)                                                                            | Destino na tabela da #215 do retorno do núcleo                                                                                                                                                                                                                     | Retorno do núcleo                                                                                                         |
| **#216** 01:01-126 a 129, 470, 471, 593, 11:11-073 (a definição)                                                     | Escrito: a execução cumpre o que o núcleo devolve                                                                                                                                                                                                                  | `W/Terminations.java`, `W/EndTranslation.java`                                                                            |
| **#216** 10:10-016, 171, 315, 11:11-126 (o encerramento)                                                             | Escrito: etapas, itens, atividades e filhas do nível saem, sem compensar                                                                                                                                                                                           | `TW/InterpreterWorkflowTerminateTest.java:116`, `:190`; `TW/InterpreterWorkflowTerminatedChildrenTest.java:139`, `:215`   |
| **#216** 08:08-211 (dentro do subprocesso)                                                                           | Escrito                                                                                                                                                                                                                                                            | `TW/InterpreterWorkflowTerminateTest.java:160` e `:250`                                                                   |
| **#216** 11:11-198 (as outras instâncias)                                                                            | Cada execução é um workflow próprio; o sinal `terminate` só vai às filhas das etapas que saíram                                                                                                                                                                    | `W/InterpreterWorkflow.java:1776`; a filha de `let-finish` segue: `TW/InterpreterWorkflowTerminatedChildrenTest.java:139` |
| **#217** 01:01-118 a 121, 382 a 387, 10:10-004, 040, 156                                                             | Pronto antes; prova nova, com os dados                                                                                                                                                                                                                             | `TW/InterpreterWorkflowEndResultsTest.java:108`                                                                           |
| **#218** 01:01-181 a 184, 224 a 227, 238 a 241, 02:02-142, 153, 10:10-170                                            | Pronto antes; prova nova                                                                                                                                                                                                                                           | `TW/InterpreterWorkflowEndResultsTest.java:108`                                                                           |
| **#220** 01:01-111 a 113, 324 a 326, 600, 10:10-043, 143, 144, 146, 147, 150 a 152, 154, 176                         | Pronto antes; prova nova dos dois desfechos                                                                                                                                                                                                                        | `TW/InterpreterWorkflowEndResultsTest.java:159` e `:183`                                                                  |
| **#220** 10:10-148, 149 (Fim opcional e implícito)                                                                   | **Não construídos**: o núcleo os recusa (ponto 1 de "Para decidir ou conferir" do retorno dele)                                                                                                                                                                    | Decisão do mantenedor                                                                                                     |
| **#221** 10:10-313, 11:11-200, 201 (conclusão por nível)                                                             | Sem código. Hoje o "para cada" repete uma etapa, e não um subprocesso: o término dentro de um subprocesso de várias instâncias, e dizer qual delas terminou, depende da parte 10 (#165). O gateway paralelo que inicia o processo depende da parte 3 (#158, P3-F9) | Fica com as duas partes                                                                                                   |

## Critérios de observabilidade

| Issue | Critério                                                                                         | Situação e prova                                                                                                                                                             |
| ----- | ------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #208  | O None com marco grava o mesmo fato e conta na mesma medida                                      | O mesmo `card.milestone-requested.v1`: `TW/InterpreterWorkflowFlowEventsTest.java:128`. A medida `MilestoneToCardDelay` é do `board`, que conta por mensagem, sem saber o nó |
| #208  | A passagem sem marco aparece na execução                                                         | `TW/InterpreterWorkflowFlowEventsTest.java:157` (D13)                                                                                                                        |
| #208  | A escalação do fluxo grava os fatos com o nome do evento                                         | `TW/InterpreterWorkflowFlowEventsTest.java:176`                                                                                                                              |
| #208  | Código novo de validação com texto no painel                                                     | Painel                                                                                                                                                                       |
| #209  | Captura e lançamento contam em `MessageDeliveries` e escrevem a linha                            | `TQ/MessageRoutesTest.java:255`, com o evento intermediário, o Fim e o de dentro de um subprocesso                                                                           |
| #209  | Um fato e uma publicação por passagem do laço                                                    | `TW/InterpreterWorkflowFlowEventsTest.java:202`                                                                                                                              |
| #209  | Dados fora do log                                                                                | Conferido no mesmo cenário                                                                                                                                                   |
| #209  | `intermediate-messages.json` nas duas listas                                                     | Listas escritas; **falta gravar**                                                                                                                                            |
| #210  | Captura em `SignalBroadcastReach`, com o zero e a linha                                          | `TQ/SignalBroadcastRoutesTest.java:84` e `:154`                                                                                                                              |
| #210  | Um fato e uma publicação por passagem                                                            | `TW/InterpreterWorkflowFlowEventsTest.java:238`                                                                                                                              |
| #211  | `TimerFireDelay` com `timerKind` = `intermediate`, uma vez, e sem atraso falso                   | `TP/DynamoRunsMetricTest.java:274`                                                                                                                                           |
| #211  | `INFO` da data já passada e do ciclo sem ocorrência, com a execução, a operação e a etapa        | `TW/InterpreterWorkflowIntermediateTimersTest.java:87` e `:152`                                                                                                              |
| #211  | `run.timer-started.v1` com o vencimento calculado                                                | `TW/InterpreterWorkflowIntermediateTimersTest.java:87` e `:133`                                                                                                              |
| #211  | O bloco antigo também conta                                                                      | `TW/InterpreterWorkflowTest.java`, nos dois testes de temporizador, que passaram a comparar `firing`                                                                         |
| #211  | `intermediate-timers.json` nas duas listas                                                       | Listas escritas; **falta gravar**                                                                                                                                            |
| #215  | O processo com cada evento na pilha local, a busca no Loki sem valores da carga e as DLQs vazias | **Conferência final**, no Floci                                                                                                                                              |
| #216  | O fato com o Fim, o nível, as contagens e a retirada `terminated`                                | `TW/InterpreterWorkflowTerminateTest.java:116` e `:160`; `TC/ProcessRunTerminationTest.java:45`; `TP/TerminationPersistenceTest.java:102` e `:110`                           |
| #216  | `WARN` da atividade cancelada; `INFO` da mãe, da filha, do repetido e do retido                  | `TW/InterpreterWorkflowTerminateTest.java:116` e `:214`; `TW/InterpreterWorkflowTerminatedChildrenTest.java:139` e `:267`                                                    |
| #216  | `ScopeTerminated` uma vez, com `level`                                                           | `TP/DynamoRunsMetricTest.java:137` e `TP/TerminationPersistenceTest.java:166`                                                                                                |
| #216  | Exemplos dos dois contratos e o `task` que aceita `terminated` implantado antes                  | Exemplos escritos; a ordem está em "Implantação"                                                                                                                             |
| #216  | `terminate.json` nas duas listas                                                                 | Listas escritas; **falta gravar**                                                                                                                                            |
| #216  | Painel "Execução" com os términos por nível                                                      | Texto pronto abaixo: `infra/` está fora da minha lista                                                                                                                       |
| #217  | O fato com o nome da mensagem e o do Fim, `traceparent` e `MessageDeliveries`                    | `TW/InterpreterWorkflowEndResultsTest.java:108`; `TW/MessageSentTraceTest.java:109`, que já existia; `TQ/MessageRoutesTest.java:255`                                         |
| #217  | Dados fora do log e `end-results.json` nas duas listas                                           | O mesmo cenário; listas escritas, **falta gravar**                                                                                                                           |
| #218  | Cada fim grava o fato com o nome dele e o da declaração                                          | `TW/InterpreterWorkflowEndResultsTest.java:108`                                                                                                                              |
| #218  | O Fim de erro sem captura abre incidente e `WARN` com a origem e o código                        | `TW/InterpreterWorkflowEndResultsTest.java:108`                                                                                                                              |
| #218  | O sinal do Fim conta em `SignalBroadcastReach`, com o zero                                       | `TQ/SignalBroadcastRoutesTest.java:154`                                                                                                                                      |
| #220  | Os dois desfechos                                                                                | `TW/InterpreterWorkflowEndResultsTest.java:159` e `:183`                                                                                                                     |

## Documentação

Alterados: os ADRs 0029 e 0043 (adendo novo), 0049 e 0057 (a frase), o `README.md` do `run` e o do `run-worker`, o de `packages/contracts` e o do `task-consumer`. A ordem dos tipos no mesmo Fim, do 0057, foi conferida em `G/RunSettle.java:67-76` e `reachEnd`.

Os adendos não citam o ADR novo, que ainda não tem número: um link sem destino quebraria. Quando ele existir, acrescentar o link no 0029, no 0043 e no 0057.

### Texto pronto do que está fora da minha lista

**ADR novo**: o texto do retorno do núcleo ("Texto para os ADRs") confere com o código da execução. O trecho do tempo que não se calcula deixa de estar pendente do lado da execução: a etapa abre para uma pessoa, com uma linha `WARN`. Acrescentar, depois do parágrafo do término:

> **A execução cumpre o término sem compensar.** A atividade em curso recebe o pedido de cancelamento, e a execução não espera a resposta: o efeito externo pode ter ocorrido, e a linha do tempo e o log dizem isso. A filha que encerra junto recebe um pedido próprio, e não o cancelamento do motor, que a faria abrir as tarefas de compensação. A execução mãe grava o fechamento e só então espera as filhas. O que saiu leva o motivo `terminated`, e o fato `run.scope-terminated.v1` diz o nível, o Fim e as contagens.

**ADR 0039**, linha 18: "prazo vencido, da tarefa ou de uma borda" passa a "prazo vencido, da tarefa, de uma borda ou de uma espera de tempo no fluxo".

**ADR 0040**, linha 35, na descrição de `task.withdrawn.v1`: "a tarefa fica superada (exceção interruptiva, `interrupted`; fim do caminho, `path_ended`; o nível dela encerrado por um Fim de término, `terminated`) ou vencida (...)".

**ADR 0044**, adendo novo no fim:

> ## Adendo (26/12/2026): atividade encerrada pelo Fim de término
>
> O término pede o cancelamento da atividade em curso e não espera a resposta, como a borda que interrompe. A chamada pode já ter saído: a linha do tempo grava `run.activity-cancelled.v1` com o Fim que a cancelou, e o log avisa que o efeito pode ter ocorrido. A atividade parada num incidente não estava em curso: o incidente é encerrado, e ela não entra na contagem.

**ADR 0060**, linha 26, no fim do item "Data ou duração que não se calcula": acrescentar "No meio do fluxo, a etapa abre para uma pessoa."

**`docs/guides/observabilidade-de-recurso-novo.md`**, na tabela das medidas:

- linha do `TimerFireDelay`: `timerKind` passa a "`boundary` ou `intermediate`", e a fonte ganha "[EventMeasures.java:77](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventMeasures.java#L77) (`metrics.milliseconds(MetricLines.TIMER_FIRE_DELAY, firing.delay(),`), na etapa de tempo do fluxo";
- linha nova: `ScopeTerminated`, número, propriedade "`level` (`process` ou `subprocess`)", fonte "[EventMeasures.java:126](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventMeasures.java#L126) (`Measure.of(MetricLines.SCOPE_TERMINATED)`), depois de gravar o fato".

O mesmo guia cita linhas de arquivos que mudaram. Cada link dele para um arquivo alterado foi comparado com o commit de partida; andaram estas (antes, agora, na mesma ordem):

| Arquivo                            | Antes                                                                        | Agora                                                                        |
| ---------------------------------- | ---------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| `InterpreterEffect.java`           | 218                                                                          | 233                                                                          |
| `ProcessRun.java`                  | 408 e 411                                                                    | 409 e 412                                                                    |
| `RunFact.java`                     | 428, 635 e 763                                                               | 438, 643 e 784                                                               |
| `EffectTranslation.java`           | 166                                                                          | 167                                                                          |
| `ExchangedEvents.java`             | 191                                                                          | 209                                                                          |
| `Incidents.java`                   | 116, 133, 148 e 194                                                          | 117, 134, 149 e 195                                                          |
| `InterpreterWorkflow.java`         | 383, 1307, 1671, 1715, 1737, 1738, 1750, 1752, 2224, 2383, 2483, 2675 e 2719 | 404, 1385, 1794, 1838, 1860, 1861, 1879, 1881, 2358, 2519, 2620, 2812 e 2856 |
| `TemporalExecutionEngine.java`     | 556                                                                          | 559                                                                          |
| `RecordedHistoriesReplayTest.java` | 97                                                                           | 106                                                                          |
| `WorkflowTracingReplayTest.java`   | 221, 225, 227, 229, 310 e 348                                                | 222, 226, 228, 230, 311 e 349                                                |
| `MetricLines.java`                 | 158 e 180                                                                    | 160 e 182                                                                    |
| `EventBodies.java`                 | 155                                                                          | 156                                                                          |
| `EventMeasures.java`               | 73, 86, 101 e 108                                                            | 84, 97, 112 e 119                                                            |
| `DynamoRunsMetricTest.java`        | 50                                                                           | 53                                                                           |

O texto citado nos links não muda; as linhas 1750 e 1752 saíram de `signalChildren` para o método novo `tellChild`.

O formatador pode mudar esses números: conferir depois do `spotlessApply`.

**`infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json`**. O gráfico 17 já separa por `timerKind` e mostra `intermediate` sozinho; só a descrição muda: "Do instante previsto até a borda ou a etapa de tempo disparar, o maior do intervalo. A data que já tinha passado ao armar não conta como atraso." Gráfico novo, depois dele:

```json
{
  "id": 18,
  "type": "timeseries",
  "title": "Términos por nível",
  "description": "Cada Fim de término alcançado: o processo inteiro ou só um subprocesso.",
  "datasource": { "type": "loki", "uid": "loki" },
  "gridPos": { "x": 0, "y": 69, "w": 12, "h": 9 },
  "targets": [
    {
      "refId": "A",
      "expr": "sum by (nivel) (count_over_time({service_name=\"run-worker\"} |= `CloudWatchMetrics` | regexp `\"Name\":\"(?P<medida>\\w+)\"` | medida=~`ScopeTerminated` | json nivel=\"level\" [$__auto]))",
      "datasource": { "type": "loki", "uid": "loki" },
      "queryType": "range",
      "legendFormat": "{{nivel}}"
    }
  ],
  "fieldConfig": {
    "defaults": {
      "unit": "short",
      "decimals": 0,
      "custom": { "drawStyle": "bars", "fillOpacity": 60 }
    },
    "overrides": []
  }
}
```

**`infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`**, depois da asserção do atraso (linha 289):

```hcl
  assert {
    condition = anytrue([
      for panel in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["RUNS_DASHBOARD"]).panels :
      strcontains(panel.targets[0].expr, "ScopeTerminated") && strcontains(panel.targets[0].expr, "sum by (nivel)") && strcontains(panel.targets[0].expr, "nivel=\"level\"")
    ])
    error_message = "O painel da execução precisa mostrar os términos por nível."
  }
```

## Implantação

A #216 pede o `task` antes do worker. Conferindo quem lê o formato novo, a lista é maior:

1. `task-consumer` (e o `task`, do mesmo núcleo): aceita o motivo `terminated`.
2. **`run-consumer`**: publica a outbox conferindo cada evento contra o esquema que leva dentro dele (`OutboxPublisher.java:87` e `:102`). O antigo **recusa de vez** o `task.withdrawn.v1` com `terminated`, e a tarefa fica aberta na caixa da pessoa.
3. **`run`** (a API): lê o item da execução com um `ObjectMapper` que recusa propriedade desconhecida (`JsonText.java:18` e `RunParts.java:554`). A antiga falha ao ler a execução encerrada por término.
4. `run-worker`, com o `promote`.
5. `process`, que publica na semântica 6, e por último o painel.

A volta atrás segue a ordem inversa. O `run` não volta enquanto houver execução encerrada por término na tabela; o `run-consumer` e o `task-consumer`, enquanto houver aviso com `terminated` por publicar ou por consumir.

## Testes

### Novos

| Projeto           | Classe                                      | Casos | O que prova                                                                                  |
| ----------------- | ------------------------------------------- | ----- | -------------------------------------------------------------------------------------------- |
| `run-core`        | `ProcessRunTerminationTest`                 | 11    | O fato, o fechamento, a retirada e a atividade cancelada; o atraso do relógio                |
| `run-persistence` | `TerminationPersistenceTest`                | 8     | Os corpos, o esquema do `run.closed.v1`, a ida e volta do fechamento e a medida              |
| `run-worker`      | `InterpreterWorkflowTerminateTest`          | 6     | O término na raiz, no subprocesso, com incidente, na pausa e na semântica anterior           |
| `run-worker`      | `InterpreterWorkflowTerminatedChildrenTest` | 6     | As filhas: `cancel`, `let-finish`, pausada, neta, pedido repetido e pedido adiantado         |
| `run-worker`      | `TerminationsTest`                          | 5     | Qual término tirou a etapa                                                                   |
| `run-worker`      | `EndTranslationTest`                        | 6     | A tradução do efeito para o núcleo do `run`                                                  |
| `run-worker`      | `InterpreterWorkflowIntermediateTimersTest` | 7     | Data, duração, ciclo, expressão, falha do cálculo, recomeço e semântica anterior             |
| `run-worker`      | `InterpreterWorkflowFlowEventsTest`         | 6     | Marco, passagem, escalação, mensagem e sinal no laço, e o processo com cada evento           |
| `run-worker`      | `InterpreterWorkflowEndResultsTest`         | 3     | Os fins com resultado e os dois desfechos da #220 (um caso parametrizado, com dois desenhos) |

### Alterados, e por quê

| Classe                                                                             | O que mudou                                         | Motivo                                                                                                       |
| ---------------------------------------------------------------------------------- | --------------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| `InterpreterWorkflowTest`                                                          | Dois casos de temporizador comparam `firing`        | A decisão do relógio passou a levar os três instantes (D10)                                                  |
| `InterpreterWorkflowResumeTest`                                                    | `aResumedTimerKeepsItsAbsoluteDue` compara `firing` | O mesmo                                                                                                      |
| `ContinuationDraftTest` e `RunContinuationTest`                                    | A espera leva `armedAt`; caso novo                  | O componente novo da continuação (D11)                                                                       |
| `BoundaryTranslationTest`                                                          | Caso novo do término                                | `ActivityCancelled` ganhou o Fim                                                                             |
| `TemporalExecutionEngineTest`                                                      | Caso novo da filha encerrada pela mãe               | O resultado `cancelled` do workflow (D5)                                                                     |
| `SimulationEquivalenceTest`                                                        | 8 casos novos                                       | Um por elemento novo, pedido do item 10. A atividade em curso fica de fora, porque a simulação não a executa |
| `RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest`                        | Os quatro históricos novos nas listas               | Item 7                                                                                                       |
| `MessageRoutesTest`, `SignalBroadcastRoutesTest` e `DynamoRunsMetricTest`          | Casos novos                                         | Critérios de observabilidade                                                                                 |
| `RunsResourceTest`                                                                 | `closing.termination`                               | O campo novo da API                                                                                          |
| `TaskValuesTest`, `HumanTaskEndingsTest` e `CommandsHandlerTest` (`task-consumer`) | O motivo `terminated`                               | O motivo novo                                                                                                |
| `check-contracts.spec.ts`                                                          | 337 para 340 exemplos                               | Os três exemplos novos                                                                                       |

Nenhuma expectativa antiga foi afrouxada: as que mudaram ganharam um campo.

### A rodar, nesta ordem

1. Formatar: `:run-core`, `:run-persistence`, `:outbox`, `:run`, `:run-worker`, `:task-core` e `:task-consumer` (`spotlessApply`), e o Biome nos Markdown e JSON.
2. `:run-core:test --tests '*ProcessRunTerminationTest'`, depois o projeto inteiro.
3. `packages/contracts` (`check-contracts.spec.ts`) e `:outbox:test` (o nome novo em `MetricLines`).
4. `:run-persistence:test --tests '*TerminationPersistenceTest' --tests '*DynamoRunsMetricTest'`, depois o projeto inteiro.
5. `:run-worker:test` com `TerminationsTest`, `EndTranslationTest`, `BoundaryTranslationTest`, `ContinuationDraftTest` e `RunContinuationTest`.
6. `:run-worker:test` com `InterpreterWorkflowTerminateTest`, `InterpreterWorkflowTerminatedChildrenTest`, `InterpreterWorkflowIntermediateTimersTest`, `InterpreterWorkflowFlowEventsTest` e `InterpreterWorkflowEndResultsTest`.
7. `RecordedHistoriesReplayTest#theProjectionsOfTheRecordedHistoriesKeepTheirJson` e `#replaysEveryRecordedHistoryWithoutNonDeterminism` **antes** de gravar os quatro: devem falhar só pela falta deles. Uma falha num histórico antigo é regressão.
8. Gravar os quatro históricos (abaixo) e rodar `RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest`.
9. `SimulationEquivalenceTest`, `InterpreterWorkflowTest`, `InterpreterWorkflowResumeTest`, `TemporalExecutionEngineTest`, `MessageRoutesTest` e `SignalBroadcastRoutesTest`; depois o `:run-worker:test` inteiro.
10. `:run:test`, `:task-core:test` e `:task-consumer:test`. O build do `run` regrava `openapi/openapi.yaml`: a diferença contra o que escrevi à mão deve ser vazia.

### Gravação dos históricos

```bash
export RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories"
./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowTerminateTest.theTerminateEndCancelsWhatIsRunningAndClosesTheRun'
./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowIntermediateTimersTest.eachTimeIsDueOnceAndTheDecisionCarriesItsInstants'
./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowFlowEventsTest.eachPassOfTheLoopReceivesAndSendsItsMessageOnce'
./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowEndResultsTest.eachEndDeliversItsResultWithItsName'
```

Saem `terminate.json`, `intermediate-timers.json`, `intermediate-messages.json` e `end-results.json`. Nenhum outro arquivo da pasta pode mudar.

## O que não foi testado nem compilado

- **Nada foi compilado, formatado ou testado.** O que foi conferido sem compilar, em cada `.java` do repositório:
  - os registros que ganharam componente (`Closing`, `RunClosed`, `StepDecided`, `DecisionTaken`, `ActivityCancelled`, `Finished` e `Waiting`) mantêm um construtor com a forma antiga; `ClosingEntry` e `RunClosing` só são criados em um lugar cada. Nenhuma chamada tem número de argumentos que a declaração não aceite, e por isso os testes antigos que os constroem não mudaram;
  - cada desconstrução desses registros tem o número de componentes de agora;
  - cada `switch` sem `default` sobre os tipos selados cobre os subtipos novos;
  - os métodos cuja assinatura mudou (`BoundaryCycle.ends` e `ContinuationDraft.waits`) não têm chamador na forma antiga;
  - `path_ended` só aparece em um esquema, o de `task.withdrawn.v1`: os outros fatos de retirada não têm lista fechada de motivos.
  - nos 57 arquivos `.java` novos ou alterados, cada tipo usado está importado, declarado ou no mesmo pacote, e nenhum `import` sobra ou aponta para um tipo que não existe.
- Os tipos dos argumentos e o que o compilador confere além disso não foram conferidos por ferramenta.
- O OpenAPI foi escrito à mão, no formato do gerador.
- A cobertura acima de 90% não foi medida.
- O comportamento do Temporal de verdade com a mãe que espera as filhas (`Terminations.awaitChildren`) só é exercitado pelo servidor de teste do SDK, quando os testes rodarem.
- A conferência no Floci, os traces na pilha local (o span do sinal `terminate` entre a mãe e a filha) e a ausência de valores da carga no Loki ficam para o fim da entrega.

## Arquivos por projeto

**`run-core`** (9, em `apps/backend/run/core/`)

- `BoundaryCycle.java`
- `Closing.java`
- `InterpreterEffect.java`
- `ProcessRun.java`
- `RunFact.java`
- `TerminatedScope.java` **novo**
- `Termination.java` **novo**
- `TimerFiring.java` **novo**
- `ProcessRunTerminationTest.java` (teste) **novo**

**`run-worker`** (35, em `apps/backend/run/worker/`)

- `README.md`
- `BoundaryClocks.java`
- `BoundaryTranslation.java`
- `ContinuationDraft.java`
- `EffectTranslation.java`
- `EffectView.java`
- `EndTranslation.java` **novo**
- `ExchangedEvents.java`
- `Incidents.java`
- `InterpreterWorkflow.java`
- `InterruptedActivities.java`
- `RunContinuation.java`
- `RunView.java`
- `RunWorkflow.java`
- `StepClocks.java` **novo**
- `Terminations.java` **novo**
- `TemporalExecutionEngine.java`
- `BoundaryTranslationTest.java` (teste)
- `ContinuationDraftTest.java` (teste)
- `EndTranslationTest.java` (teste) **novo**
- `InterpreterWorkflowEndResultsTest.java` (teste) **novo**
- `InterpreterWorkflowFlowEventsTest.java` (teste) **novo**
- `InterpreterWorkflowIntermediateTimersTest.java` (teste) **novo**
- `InterpreterWorkflowResumeTest.java` (teste)
- `InterpreterWorkflowTerminateTest.java` (teste) **novo**
- `InterpreterWorkflowTerminatedChildrenTest.java` (teste) **novo**
- `InterpreterWorkflowTest.java` (teste)
- `RecordedHistoriesReplayTest.java` (teste)
- `RunContinuationTest.java` (teste)
- `SimulationEquivalenceTest.java` (teste)
- `TerminationsTest.java` (teste) **novo**
- `WorkflowTracingReplayTest.java` (teste)
- `MessageRoutesTest.java` (teste)
- `SignalBroadcastRoutesTest.java` (teste)
- `TemporalExecutionEngineTest.java` (teste)

**`run`** (4, em `apps/backend/run/`)

- `README.md`
- `openapi/openapi.yaml`
- `RunResponse.java`
- `RunsResourceTest.java` (teste)

**`run-persistence`** (7, em `packages/run-persistence/`)

- `BoundaryBodies.java`
- `EventBodies.java`
- `EventMeasures.java`
- `RunParts.java`
- `TerminationBodies.java` **novo**
- `DynamoRunsMetricTest.java` (teste)
- `TerminationPersistenceTest.java` (teste) **novo**

**`outbox`** (1, em `packages/outbox/`)

- `MetricLines.java`

**`contracts`** (7, em `packages/contracts/`)

- `README.md`
- `examples/run.closed.v1/invalid/termination-without-name.json` **novo**
- `examples/run.closed.v1/valid/completed-by-termination.json` **novo**
- `examples/task.withdrawn.v1/valid/terminated.json` **novo**
- `schemas/run.closed.v1.json`
- `schemas/task.withdrawn.v1.json`
- `src/check-contracts.spec.ts`

**`task-core`** (3, em `apps/backend/task/core/`)

- `WithdrawalReason.java`
- `HumanTaskEndingsTest.java` (teste)
- `TaskValuesTest.java` (teste)

**`task-consumer`** (2, em `apps/backend/task/consumer/`)

- `README.md`
- `CommandsHandlerTest.java` (teste)

**`docs`** (4, em `docs/`)

- `adr/0029-motor-de-execucao-temporal-auto-hospedado.md`
- `adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md`
- `adr/0049-migracao-de-execucoes-entre-versoes.md`
- `adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md`

## Bloqueios

Nenhum no código. Duas dependências de quem orquestra:

- os quatro históricos precisam ser gravados antes de rodar a suíte inteira do `run-worker`;
- o texto da seção "Texto pronto" precisa entrar pelos donos dos arquivos (`docs/`, `infra/`).

## Notei também

Já existia, e não mexi:

- Comentário ou javadoc longo acima do limite de aviso de higiene em `C/RunFact.java:61` e `:112`, em cinco pontos de `C/ProcessRun.java` e no `InterpreterWorkflow`.
- `P/BoundaryMeasures.java:32-38` tem dois javadocs seguidos para o mesmo membro.
