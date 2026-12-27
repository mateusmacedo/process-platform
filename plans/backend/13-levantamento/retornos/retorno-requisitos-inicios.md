Situação: FINAL

# Retorno: listas de requisitos do Início por evento, do gateway e da chamada

## O que falta e cabe nesta entrega

Nenhum dos 51 requisitos do Início (todos em `inicio-por-evento.md`, nenhum em outra lista) nem dos 29 do gateway ficou sem código. O que ficou sem prova ou pede decisão:

1. **Critério da #201, "`startOccurred` repetido escreve `INFO` e o recusado escreve `WARN`"**: sem prova. Não há `startOccurred` em `apps/backend/run/worker/src/main/java`, e não achei nos retornos do núcleo e da execução a decisão que o trocou. A ocorrência por mensagem passa por `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/FireStartOccurrence.java`. O critério precisa ser reescrito ou marcado como trocado.
2. **Borda, erro e escalonamento na chamada** (`chamada-e-globais.md`, 01:01-024, 353, 361, 08:08-067 e 214): as linhas dizem que não funcionam, e há testes que indicam o contrário (`CaughtByCallerTest`, `InterpreterChildRunsTest.anExceptionInterruptsTheStepThatWaitsForTheChild`). Mantive o texto sobre a borda; as cinco pedem uma conferência própria.
3. **10:10-065** (chamada de processo com vários Inícios sem gatilho, escolhendo pela ligação de entrada): a chamada exige um só (`call-start`, `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CallRules.java:25`). Ficou em "Ausentes".
4. **Casos de conformidade**: 12:12-107, 12:12-110, 01:01-658 e 08:08-064 não têm caso em `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/`. Os três primeiros têm teste unitário citado na lista. Há casos de 12:12-107, 12:12-110 e 01:01-658 na árvore, ainda sem commit (`EventGatewayCases.java`), que não citei.

### Sem destino escrito no corte

A linha diz só o fato: 01:01-168 (`eventGatewayType` no inclusivo), 01:01-357 (InputSet e OutputSet), 09:09-102 (dados declarados pelo processo chamado), 10:10-065 e a direção mista com o gateway único que junta e divide (01:01-025, 562, 619 e 12:12-001).

## Por issue

| Issue | Requisitos | Atendidos | Parciais | Ausentes |
| ----- | ---------- | --------- | -------- | -------- |
| #198  | 24         | 19        | 1        | 4        |
| #199  | 8          | 8         | 0        | 0        |
| #200  | 6          | 6         | 0        | 0        |
| #201  | 13         | 13        | 0        | 0        |
| #162  | 29         | 28        | 1        | 0        |

Não atendidos:

- **01:01-578** (parcial): a definição inclui a coreografia, fora pelo corte.
- **10:10-055, 058, 060 e 134** (ausentes): processo sem Início, fora pelo corte.
- **12:12-132** (parcial): `instantiate`, `eventGatewayType` e a direção gravada estão fora pelo corte.
- O desenho 07-e-12 lista 29 ids que ficam na #162; o retorno do núcleo fala em 30. Segui a lista do desenho.

Gateway, fora do que fica na #162:

- 01:01-168, 172, 330, 331, 624 e 10:10-307, 308, 311, 318, 319 seguem ausentes, com o destino escrito.
- 01:01-025, 562, 619, 03:03-039 e 12:12-001, 002, 010 seguem parciais, sem a frase de que o gateway de eventos não existe.

Chamada (#167):

- Atendidos agora: 01:01-358, 01:01-359 e 10:10-091 (este pelos vários Inícios).
- De ausente para parcial: 08:08-064 (depende da parte 14.10) e 09:09-102.
- Parciais reescritos: 01:01-024, 353, 357 e 08:08-063.
- Ausente reescrito: 10:10-065.

## Linhas vistas e não alteradas (fora do recorte do pacote D)

- `chamada-e-globais.md`, 01:01-360 (laço na chamada) e 09:09-179 (Start e End trocando dados por chamada e por Message Flow): não reconferidos.
- `inicio-por-evento.md` tem outras linhas parciais e ausentes fora das quatro issues; não foram reconferidas.
- `13-catalogo-de-nos-bpmn.md`, linha 226: o total "2.687 requisitos a implementar" não foi recalculado.

## Critérios de aceite

Os testes abaixo foram localizados, e não executados.

### Comuns às seis issues

- Requisitos atendidos ou com destino: as tabelas acima.
- Casos de conformidade: `StartEventCases`, `StartOccurrenceCases`, `EventGatewayCases` e `CallCases` (exceções no item 4 do topo).
- Elemento montado, simulado, publicado e acompanhado pela tela: `board-event-bindings.spec.ts` (#198), `process-start-timer.spec.ts`, `process-start-signal.spec.ts`, `process-start-message.spec.ts`, `process-event-gateway.spec.ts` e `process-called-data.spec.ts`. Os serviços são simulados no navegador.
- Versões publicadas antes: `RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest` (`start-points`, `start-timer`, `event-gateway`, `call-inputs`; as histórias estão em `apps/backend/run/worker/src/test/resources/histories/`).
- Checks verdes, Sonar em A e conferência no Floci: sem prova (fora do que este pedido permite).

### #198, observabilidade

- Por qual Início a execução começou: `shared/process/run-start-text.spec.ts`, "diz o evento e o Início dele" e "diz o Início sem gatilho que o vínculo escolheu". O "implícito" saiu com o processo sem Início.
- Texto dos códigos novos: `event-gateway-issues.spec.tsx` cobre `multiple-starts`; as recusas do vínculo por evento estão em `event-binding.spec.tsx` e `binding-refusals.spec.ts`. Sem prova código a código.
- Histórias do ponto de início: `start-points` nas duas classes de replay.

### #199, observabilidade

- Ativar e remover o vínculo: `BindingRoutesTest.theActivationSubscribesEachStartAndTellsTheCounts`, `theRemovalTakesTheStartsAndTellsTheCounts` e os dois de contagem zero.
- Ocorrência em linha e em `StartOccurrences`: `StartTimerTest.theMeasuresTellTheTriggerTheResultAndTheWorkspace` e `theRepeatedAndTheRefusedOccurrencesAreToldAndCounted`.
- Versão desativada: `EventStartRoutesTest.theVersionThatIsNoLongerActiveIsRefusedAndShownOnTheBinding` (mensagem ou sinal) e `TimerStartFiringsTest.theRefusalTellsItsReasonAndNoRun` (tempo).
- Disparos perdidos em `WARN`, com quantidade e instantes: `StartTimerTest.theOverdueOnesAreToldInOneLineAndFireInOrder`.
- `TimerFireDelay` com `timerKind=start`: `StartTimerTest.java:177`.
- `board`, `Inbox message handled`: `CardStartObservabilityTest` (`writesTheCreatedCard`, `writesTheRepeatedOccurrence`, `writesTheOccurrenceThatWaitsForASlot`, `writesTheReasonOfTheRefusal`).
- Esquemas, exemplos, destinos e runbook: `packages/contracts/examples/{binding.activated.v1,binding.removed.v1,card.start-requested.v1}/valid/with-traceparent.json`, `infra/terraform/envs/local/data/main.tf:251`, `:252`, `:284` e `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md:24`.
- Trace depois do `continueAsNew`: `StartTimerTracingTest.eachFiringHasItsOwnTraceAlsoAfterTheHistoryIsRenewed`. A decisão dos pontos 2 e 3 da seção 4.12 não foi conferida.
- Histórias: `start-timer` nas duas classes. Painel: `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl:286` e `:302`.

### #200, observabilidade

- Difusão com execuções e Inícios: `EventStartRoutesTest.theSignalReachesTheWaitingRunAndTheStartOfEachProcess`; sem ninguém: `SignalBroadcastRoutesTest.theSignalNobodyHearsIsLoggedAndMeasuredAsZero`.
- Cadeia acima do máximo: `EventStartRoutesTest.theChainAboveTheLimitIsRefusedWithItsDepthAndTheSignal`.
- Sem valores do sinal: `EventStartRoutesTest.noLineAndNoMeasureCarriesAValueOfTheEventOrOfTheKey`.

### #201, observabilidade

- `started`, `delivered` e `retained`, com medida: `EventStartRoutesTest.theMessageNobodyAwaitsStartsTheProcess`, `theMessageOfTheKeyOfAnOpenRunIsDeliveredAndStartsNothing` e `theSecondMessageOfTheKeyWaitsForTheRunTheFirstOneStarted` (linhas 290, 314 e 349).
- Reserva perdida sem o valor da chave: `noLineAndNoMeasureCarriesAValueOfTheEventOrOfTheKey`.
- `startOccurred`: item 1 do topo.
- Mensagem antes de a execução existir: `theSecondMessageOfTheKeyWaitsForTheRunTheFirstOneStarted`.
- Recusa do nome em uso, com texto na tela: `quadro/bindings/event-binding.spec.tsx:221`.
- "Iniciada pela mensagem", sem a carga: `run-start-text.spec.ts`, "diz o evento e o Início, e nunca a carga"; a tela usa em `processos/execucao/run-situation.tsx:108`.

### #162 e #167

- Pontos de decisão registrados: `plans/backend/13-relatorio-de-decisoes.md`, "Pacote D: decisões 15 a 35" (linha 2661), "a saída da chamada que lê as entradas" (2874) e "a execução dos inícios por evento, da corrida e dos dados da chamada" (3003). Só li os títulos.
- Diagrama da execução: #162 em `process-event-gateway.spec.ts`, "o prazo que vence antes tira a resposta da espera, e o diagrama diz o que ocorreu primeiro". #167: o e2e `process-called-data.spec.ts` prova o texto da execução filha; prova no diagrama: sem prova.

## Contagens

| Lista                  | Antes (ausentes/parciais/atendidos) | Depois   | Soma |
| ---------------------- | ----------------------------------- | -------- | ---- |
| `inicio-por-evento.md` | 69/21/15                            | 54/5/46  | 105  |
| `gateways.md`          | 76/57/55                            | 56/49/83 | 188  |
| `chamada-e-globais.md` | 29/23/11                            | 26/23/14 | 63   |

No plano, a coluna "A implementar" (ausentes mais parciais) das partes 3, 7 e 12 passou de 90, 133 e 52 para 59, 105 e 49, como o pedido manda. A coluna da parte 1 não acompanhou os pacotes anteriores (141 de 199).

## Decisões de critério

1. **Requisito que pede também algo cortado** (01:01-578, 12:12-132). Opções: atendido pelo que existe; parcial com o destino. Escolhida: parcial. Por quê: é o critério 1 de `retorno-requisitos-listas.md`.
2. **10:10-303 e a Conversation.** Opções: parcial, porque o elemento saiu; atendido pela identificação por chave. Escolhida: atendido. Por quê: o texto identifica a Conversation pela correlação da ocorrência, a D13 do desenho 03 adota a chave, e a reserva está em `FireStartOccurrence` com teste. A linha diz que o elemento está fora.
3. **11:11-078.** Opções: parcial, porque a captura no meio do fluxo não repete; atendido, porque o atributo existe, repete no Início e é aceito na borda. Escolhida: atendido. Por quê: o texto só diz que o `timeCycle` pode ser informado.
4. **12:12-119 e 120** (gatilhos válidos e inválidos). Opções: parcial, porque Conditional e Multiple não existem; atendido, porque a regra é de restrição. Escolhida: atendido. Por quê: nada fora da lista do texto consegue ser escrito; os dois gatilhos ausentes são eventos cortados.
5. **01:01-380, 381, 358 e 359** (associações de dados). Opções: esperar a parte 14; aceitar os dados na saída do Início e as expressões da chamada como associação. Escolhida: a segunda. Por quê: é o critério 4 de `retorno-requisitos-listas.md`.
6. **Chamada: linhas fora da passagem de dados.** Opções: reconferir a lista inteira; limitar ao que o pedido pede e relatar o resto. Escolhida: limitar. Por quê: o item 3 da tarefa restringe à #167. Exceção: 10:10-091 e 10:10-065, que os vários Inícios mudaram.
7. **11:11-089** (dois Inícios na mesma atividade). Opções: parcial, porque a ligação direta é recusada (uma entrada só); atendido pela junção. Escolhida: atendido. Por quê: o texto é de execução, e cada ocorrência cria uma execução que ativa a atividade; a linha diz que é por junção.
8. **09:09-102 parcial com 01:01-359 atendido.** Opções: alinhar as duas; manter. Escolhida: manter. Por quê: a 359 pede a associação explícita, que as expressões de saída fazem; a 102 pede a correspondência sem associação, com dados declarados pelo chamado, que não existem.
9. **01:01-117 e 379.** Opções: parcial pela referência e operação que o "Falta" antigo citava; atendido. Escolhida: atendido. Por quê: é o estado da captura (01:01-188), com a mesma definição de mensagem.

## Conferência

- `HEAD`: `fe8012194d6e74c13f86bcc75b3b6a71127b4f3d`.
- Conferência das citações contra o `HEAD` (`git show`), depois da última edição: início 202, gateway 186, chamada 25; nenhuma fora da linha.
- `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/EventGatewayCases.java` está sendo alterado na árvore por outra pessoa. Contra a árvore, o `realinha-lista.py` acusa 9 citações movidas em `gateways.md` (nenhuma ausente). Depois do commit dele, rodar `python3 -I tmp/bpmn-13/realinha-lista.py plans/backend/13-requisitos/gateways.md --apply`.
- Os testes citados foram localizados no arquivo pelo nome.
- `13-relatorio-de-decisoes.md` está modificado por outra pessoa, e não o toquei.
- As linhas que mudaram de seção entraram na ordem do identificador.

## O que não foi conferido

- Nenhum teste, build ou e2e foi executado.
- As linhas que já estavam em "Atendidos" não foram reconferidas.
- O texto da especificação BPMN não foi aberto: usei a redação que as próprias listas trazem. As decisões 2, 3 e 4 dependem dela.
