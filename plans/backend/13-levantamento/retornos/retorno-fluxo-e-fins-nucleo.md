# Eventos intermediários e de fim (issues #208, #209, #210, #211, #215, #216, #217, #218, #220 e #221), núcleo e API do `process`: retorno

Situação: FINAL

Base: `9b840813`. Nada foi compilado, formatado nem testado: o pedido deixa a validação com quem orquestra. Cada API usada foi conferida lendo a declaração dela.

Siglas dos caminhos: `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`; `GT` = `packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model`; `CF` = `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`; `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`; `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`; `CT` = `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model`; `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`; `W` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `R` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model`. "Desenho 4" é o `plans/backend/13-partes/04-eventos-intermediarios.md`, "desenho 5" é o `05-eventos-de-fim.md`, e "4.D05" é a decisão D05 do desenho 4.

Mais siglas: `X` = `packages/process-graph/src/testFixtures/java/dev/processplatform/process/graph/domain/model`; `DT` = `packages/process-document/src/test/java/dev/processplatform/process/document`; `AT` = `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest`.

## Para decidir ou conferir

1. **O fim implícito da #220 não foi construído, e a issue não pode ser dada por completa sem uma decisão.** A `proposta-de-escopo.md:185` mantém "#220 Fim simples e fim implícito", mas a linha 163 tira "o processo sem Início nenhum (início implícito)" da #198, de que a #220 depende. A especificação (10.4.3) só dispensa o Fim no nível que também não tem Início; com Início, o Fim é obrigatório. Sem o início implícito, o fim implícito não tem onde valer: o desenho sem Início já é recusado por `missing-start`. O que fiz: a publicação passou a exigir o Fim quando há Início (`missing-end`, 10:10-150), e o interpretador já consome a ficha da etapa sem saída e espera os paralelos, o que os casos 10:10-151 e 10:10-152 provam. O que não fiz: publicar um nível sem Início e sem Fim (10:10-148 e 10:10-149), e trocar o desfecho "Caminho sem continuação" por "Concluído" (5.D10).
   1. Tirar da #220 os requisitos 10:10-148 e 10:10-149, com o mesmo destino do início implícito (**recomendada**: é a consequência do corte que o mantenedor já fez).
   2. Devolver o início implícito ao escopo da #198 e construir os dois juntos.
2. **O tempo que não se calcula no meio do fluxo fica com uma pessoa.** Nenhum desenho dizia o que fazer. Na borda, a atividade segue sem o relógio; aqui, a ficha ficaria presa para sempre. Escolhi abrir a etapa para uma pessoa, com o motivo na trilha (decisão 6). A alternativa é o incidente que a borda que se repete já abre no `run` (ADR 0060). Conferir se o mantenedor quer as duas iguais.
3. **O rascunho com "Aguardar evento" vazio deixa de publicar.** Era o aviso `incomplete-eventName`, e virou o erro `missing-event-definition` (11:11-062, 4.D05). A espera com o nome do evento do formato antigo continua publicando, e as versões publicadas não mudam.
4. **Núcleo e execução entram juntos.** A publicação passa a gravar a semântica 6, e nela o `timer` e o `wait-event` com definição de tempo só vencem quando o `run` ler `times().timer()`. Com só o núcleo na `main`, a etapa vira tarefa de pessoa e nunca vence sozinha (`W/InterpreterWorkflow.java:2411-2436` e `:2863-2874`). E o término na raiz deixa as etapas interrompidas registradas como **concluídas**, sem cancelar a atividade automática em curso (tabela "O que o workflow precisa fazer").
5. **Semântica 6, e não a 5.** 4.D11 e 4.D17 dizem que o marco e o conjunto não precisam de número novo. O pedido e o relatório de decisões ("Número da semântica do pacote C") mandam criar a 6, e foi o que segui. O marco e a exigência do Fim valem em qualquer semântica: o primeiro já executava, e a segunda é regra de publicação.
6. **Três arquivos fora dos meus caminhos ficam desatualizados**: `apps/frontend/backoffice-e2e/src/support/process-service/node-types.json` precisa ser igual ao golden do `process`; `apps/backend/run/scripts/smoke-journey.sh:567-568` e `apps/backend/run/worker/scripts/smoke-activities.sh:251-253` ainda esperam a semântica 3 (já estavam errados na base). O do `process` corrigi para 6 (`apps/backend/process/scripts/smoke-local.sh:323`).
7. **A execução parada numa etapa que ficou com a pessoa (item 2) não migra.** A ativação não tem vencimento, e a retomada de uma etapa de tempo o exige (`G/RunResume.java:41-44`, `RESUME_DUE`). O `run` confere isso antes do ponto sem volta (`R/RunMigrationAnalyzer.java:209`) e responde `TARGET_NOT_RESUMABLE`: a execução segue na versão em que está. É seguro, e a pessoa pode concluir a etapa e migrar depois.

## O que já existia no código, requisito a requisito

As linhas são as da base `9b840813`. "Pronto" é o que a parte 1 ou a parte 2 já tinha feito e que não refiz: a coluna da prova diz o teste. Os desenhos 4 e 5 foram escritos antes delas e marcam quase tudo como ausente.

### #208, marco e escalação no meio do fluxo (17 requisitos)

| Requisito                                                                 | Já existia na base                                                                                                                                                                                                       | Prova que já existia                                                                                           | O que faltava no núcleo                                                              |
| ------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ |
| 01:01-234 a 237, 01:01-587, 10:10-206: escalação lançada no meio do fluxo | Pronto. O bloco `throw-event` aceita escalação (`G/NodeTypes.java:87` e `:234`), o compilador a resolve (`G/RunCompiler.java:284`) e o interpretador a lança e segue (`G/RunSettle.java:72`, `G/RunEscalations.java:34`) | `CF/EscalationCases.java:33-49` (10:10-011, 013, 014, 161, 162 e 163); `GT/InterpreterEscalationsTest.java:52` | Nada                                                                                 |
| 02:02-154: `escalationCode` obrigatório                                   | Pronto: `missing-escalation-reference` e `missing-escalation-code` (`C/EventRules.java:248` e `:256`), no Fim e no `throw-event`, em toda publicação (4.D02)                                                             | `CT/EscalationRulesTest.java:75`                                                                               | Nada                                                                                 |
| 02:02-143: erro no fluxo normal                                           | Pronto: recusado por `event-definition-not-allowed` (`C/EventRules.java:149-161`), porque `throw-event` e `wait-event` não têm `ERROR` na lista (`G/NodeTypes.java:87` e `:90`) (4.D01)                                  | `CT/EventRulesTest.java:99`                                                                                    | Nada                                                                                 |
| 01:01-601, 10:10-192: captura ou lançamento                               | Pronto: `wait-event` e `timer` capturam, `throw-event` lança (`G/NodeTypes.java:219`, `:234` e `:244`)                                                                                                                   | `CF/EventCases.java:51`; `CF/MessageCases.java:45`                                                             | Nada                                                                                 |
| 01:01-583, 10:10-197, 11:11-003, 11:11-059: o intermediário sem gatilho   | O `throw-event` sem definição já atravessa e já registra o marco do quadro (`G/RunSettle.java:69`, `G/RunFlow.java:236`); a validação avisa que ele "não lança nada" (`C/EventRules.java:196-200`)                       | `GT/InterpreterTest.java:200` prova o marco numa tarefa; nenhum teste no `throw-event`                         | Deixar de avisar: sem definição, o bloco é o marco (4.D05); testes                   |
| 10:10-194: o gatilho ocorre na chegada e a ficha segue                    | O interpretador lança antes de atravessar (`G/RunSettle.java:69-73` e `:110`)                                                                                                                                            | Nenhum caso com o número                                                                                       | O caso de conformidade                                                               |
| 10:10-198: sem gatilho só no fluxo normal                                 | `throw-event` não tem pai de borda; a borda sem definição é a do formato antigo, a que a pessoa aciona (`C/EventRules.java:169-177`)                                                                                     | `CT/EventRulesTest.java:108`                                                                                   | Nada: a borda sem definição é compatibilidade com o já publicado, decisão da parte 2 |
| 11:11-062: captura sem definição recusada                                 | Só o aviso `incomplete-eventName` (`C/NodeRules.java:43` e `:158`)                                                                                                                                                       | `CT/NodeRulesTest.java:183`                                                                                    | O erro `missing-event-definition` na captura sem definição e sem nome de evento      |

### #209, mensagem no fluxo normal (22 requisitos)

| Requisito                                          | Já existia na base                                                                                                                  | Prova que já existia                                                                             | O que faltava no núcleo                                                         |
| -------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------- |
| 01:01-185 a 188, 389 a 392: captura de mensagem    | Pronto: `wait-event` aceita `MESSAGE` (`G/NodeTypes.java:90`), espera e segue por `received` (`G/RunMessageEvents.java:55` e `:99`) | `CF/MessageCases.java:51-57` (10:10-202, três casos); `GT/InterpreterMessageEventsTest.java:120` | Nada                                                                            |
| 01:01-393 e 394: dados recebidos                   | Pronto: a saída da definição guarda a carga (`G/RunCompiler.java:360`, `G/RunPayloads.java:84`)                                     | `GT/InterpreterMessageEventsTest.java:102`                                                       | Nada                                                                            |
| 01:01-189 a 192, 395 a 398: lançamento de mensagem | Pronto: `throw-event` aceita `MESSAGE` e envia (`G/RunMessageEvents.java:35`)                                                       | `CF/MessageCases.java:45` e `:48` (10:10-008); `GT/InterpreterMessageEventsTest.java:324`        | Nada                                                                            |
| 01:01-399 e 400: dados enviados                    | Pronto: as entradas da definição montam a carga (`G/RunCompiler.java:398`, `G/RunPayloads.java:31`)                                 | `GT/InterpreterMessageEventsTest.java:354`; `CT/MessageRulesTest.java:97`                        | Nada                                                                            |
| 10:10-195, 10:10-320: espera e consumo             | Pronto                                                                                                                              | `CF/EventCases.java:51` e `:54`, com o nome antigo do evento                                     | Um caso de cada com a mensagem declarada, com título próprio, como a issue pede |

### #210, sinal no fluxo normal (9 requisitos)

| Requisito                            | Já existia na base                                                                                                     | Prova que já existia                                                  | O que faltava no núcleo                           |
| ------------------------------------ | ---------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- | ------------------------------------------------- |
| 01:01-242 a 245: captura de sinal    | Pronto: `wait-event` aceita `SIGNAL` (`G/NodeTypes.java:90`), abre a inscrição e recebe (`G/RunSignalEvents.java:178`) | `CF/SignalCases.java:47-69`; `GT/InterpreterSignalEventsTest.java:52` | Um caso de sinal intermediário com título próprio |
| 01:01-246 a 249: lançamento de sinal | Pronto: `throw-event` difunde (`G/RunSignalEvents.java:38`)                                                            | `CF/SignalCases.java:44`; `GT/InterpreterSignalEventsTest.java:146`   | Um caso de sinal intermediário com título próprio |
| 01:01-592: evento de sinal           | Pronto, nas posições do escopo (`G/NodeTypes.java:84-95`)                                                              | As duas linhas acima                                                  | Nada                                              |

### #211, tempo no fluxo normal (24 requisitos)

| Requisito                                                                                                     | Já existia na base                                                                                                                                                                               | Prova que já existia                                         | O que faltava no núcleo                                                                                                      |
| ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------- |
| 01:01-204 a 206, 401 a 403, 671, 672: a espera por tempo                                                      | Pronto no formato antigo: `duration` e `until` (`G/RunStep.java:446` e `:458`), vencidos por `DeadlineReached` (`G/RunSignals.java:39`)                                                          | `CF/EventCases.java:39`; `GT/InterpreterSignalsTest.java:55` | A espera pela definição, e os casos de data passada, duração e ciclo                                                         |
| 01:01-207, 404, 472 a 474, 585, 10:10-204, 11:11-074, 075, 077, 080, 081, 083: definição, expressão e formato | O tipo, o cálculo e o formato existem para a borda: `TimerDefinition` (`G/EventDefinition.java:159`), `G/RunTimers.java:47`, `G/RunTimer.java`, `G/TimerCycle.java` e `C/BoundaryTimeRules.java` | `CF/BoundaryCases.java`; `CT/BoundaryTimeRulesTest.java`     | Aceitar a definição no `timer` e no `wait-event`, calcular na chegada, expor o vencimento e conferir o formato fora da borda |
| 11:11-076, 079, 082: exclusividade                                                                            | `timer-without-time`, `timer-with-many-times` e `repeated-timer-definition`, só na borda (`C/TimerRules.java:29-61`)                                                                             | `CT/TimerRulesTest.java:68` e `:112`                         | As mesmas recusas no fluxo, e a exclusividade entre a definição e os campos antigos                                          |

### #215, requisitos gerais (23 requisitos)

| Requisito                                                                                                                       | Já existia na base                                                       | Prova que já existia        | O que faltava no núcleo                                                                                                                                                    |
| ------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ | --------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-559, 577, 579, 02:02-159, 160, 03:03-002, 10:10-002: tipos e momentos                                                     | Pronto (`G/NodeTypes.java:143`, `:219`, `:234`, `:244`, `:312` e `:330`) | `GT/NodeTypesTest.java:128` | Nada                                                                                                                                                                       |
| 01:01-557, 01:01-580, 11:11-099                                                                                                 | O comportamento existe por tipo                                          | Nenhum caso com o número    | Os três casos, com o processo de prova                                                                                                                                     |
| 01:01-026, 556, 576, 582, 02:02-158, 10:10-001, 003, 185, 186, 191, 196, 286, 11:11-084: requisitos que enumeram todos os tipos | Mensagem, sinal, erro, escalação, tempo e sem gatilho                    | Os casos por tipo           | A parte de compensação, cancelamento, condicional, Link, vários gatilhos e coreografia saiu do escopo e fica marcada com o destino ("Os 159 requisitos", na parte da #215) |

### #216, fim de término (14 requisitos)

| Requisito                                                      | Já existia na base                                                                                                 | O que faltava no núcleo                       |
| -------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------ | --------------------------------------------- |
| 01:01-126 a 129, 470, 471, 593, 11:11-073: a definição         | Nada: `EventDefinition.Type` não tem `terminate` (`G/EventDefinition.java:23-27`)                                  | O tipo, o documento, o catálogo e a validação |
| 08:08-211, 10:10-016, 171, 315, 11:11-126, 198: o encerramento | O encerramento de um nível existe, privado, só para o erro (`G/RunErrors.java:160`, `G/RunFlow.java:145` e `:225`) | O término, o efeito e os seis casos           |

### #217, fim de mensagem (13 requisitos)

| Requisito                                       | Já existia na base                                                                                                                                                                           | Prova que já existia                                                                                                            | O que faltava no núcleo |
| ----------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- | ----------------------- |
| 01:01-118 a 121, 382 a 387, 10:10-004, 040, 156 | Pronto: o Fim aceita `MESSAGE` e `eventInputs` (`G/NodeTypes.java:84` e `:330`), o compilador resolve (`G/RunMessageCompiler.java:46`) e o envio acontece na chegada (`G/RunSettle.java:70`) | `CF/MessageCases.java:48` (10:10-008 no Fim); `GT/InterpreterMessageEventsTest.java:324`; `CT/MessageRulesTest.java:69` e `:97` | Nada                    |
| 5.D12, a operação da mensagem                   | Pronto pela parte 1: `operationRef` da `MessageEventDefinition` (`G/EventDefinition.java:127`), com a operação embutida quando nada foi escolhido (`G/OperationRefs.java:112`)               | `CF/OperationCases.java:40-50`                                                                                                  | Nada                    |

### #218, fins de erro, escalação e sinal (15 requisitos)

| Requisito                             | Já existia na base                                                                                                 | Prova que já existia                                                                                             | O que faltava no núcleo |
| ------------------------------------- | ------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------- | ----------------------- |
| 01:01-224 a 227, 02:02-142: erro      | Pronto (`G/RunErrors.java:26`; `missing-error-reference` e `missing-error-code`, `C/EventRules.java:230` e `:236`) | `CF/ErrorCases.java:50-83`; `CT/EventRulesTest.java:132`                                                         | Nada                    |
| 01:01-238 a 241, 02:02-153: escalação | Pronto (`G/RunEscalations.java:34`; `C/EventRules.java:248` e `:256`)                                              | `CF/EscalationCases.java:45`; `GT/InterpreterEscalationsTest.java:148`; `CT/EscalationRulesTest.java:60` e `:75` | Nada                    |
| 01:01-181 a 184: sinal                | Pronto (`G/RunSignalEvents.java:38`; `missing-signal-reference`, `C/EventRules.java:269`)                          | `CT/SignalRulesTest.java:57` e `:69`                                                                             | Nada                    |
| 10:10-170: o sinal do Fim             | O comportamento existe                                                                                             | Nenhum caso com o número                                                                                         | O caso                  |

### #220, fim simples e fim implícito (19 requisitos)

| Requisito                                                            | Já existia na base                                                                                                          | Prova que já existia                                                      | O que faltava no núcleo                                                                                             |
| -------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| 01:01-111 a 113, 324 a 326, 600, 10:10-043, 154: o Fim sem resultado | Pronto (`G/RunSettle.java:81-86`)                                                                                           | `CF/EventCases.java:42`                                                   | Nada no comportamento                                                                                               |
| 10:10-143, 144, 176                                                  | Pronto                                                                                                                      | `CF/EventCases.java:42`, `:45` e `:48`                                    | Nada                                                                                                                |
| 10:10-146: independência entre níveis                                | Pronto: cada nível é validado e concluído por si (`C/GraphValidator.java`, `G/RunSettle.java:196`)                          | `CT/GraphValidatorTest.java:142`; `GT/InterpreterSubprocessTest.java:112` | Nada                                                                                                                |
| 10:10-147: vários Fins no nível                                      | Pronto: o desfecho é o do último caminho a terminar na raiz (`G/RunFlow.java:279-285`)                                      | `CF/EventCases.java:48`                                                   | O teste do desfecho com Fins diferentes (5.D07)                                                                     |
| 10:10-150: com Início, o Fim é obrigatório                           | Só por efeito indireto: `no-exit` e `no-output` (`C/GraphValidator.java:184`, `C/NodeRules.java:121`)                       | `CT/GraphValidatorTest.java:81`                                           | A regra explícita, com código próprio                                                                               |
| 10:10-148, 149, 151, 152: o nível sem Fim e o fim implícito          | Um nó sem saída termina o caminho com o desfecho "Caminho sem continuação" (`G/RunFlow.java:292-303`), e a execução conclui | Nenhum caso com o número                                                  | Os dois casos. O nível sem Início nem Fim **não foi construído**: ver o ponto 1 da seção "Para decidir ou conferir" |

### #221, conclusão da instância por nível (3 requisitos)

| Requisito                                    | Já existia na base                                                                     | O que faltava no núcleo                                                          |
| -------------------------------------------- | -------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- |
| 10:10-313, 11:11-200: condições da conclusão | A execução conclui quando não resta ficha (`G/RunFlow.java:312-326`), com um só Início | Os casos. O gateway instanciador não existe e saiu do escopo                     |
| 11:11-201: término no subprocesso            | Nada                                                                                   | O término por nível e o caso. O subprocesso multi-instância é da parte 10 (#165) |

## Decisões

As decisões dos desenhos foram seguidas pela recomendada: 4.D01, D02, D05, D06, D07, D11, D12, D16 e D18, e 5.D01 a D08, D12, D13 e D14. As exceções são 4.D11 e 4.D17, no número da semântica (ponto 5 acima), e 5.D09 e 5.D10, do fim implícito (ponto 1). Aqui estão as que os desenhos não fechavam.

| #   | Questão                                                        | Opções                                                                                                                  | Escolhida                      | Por quê e fonte                                                                                                                                                                                                                                                    |
| --- | -------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- | ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1   | O número da semântica                                          | (a) acrescentar à 5; (b) criar a 6                                                                                      | (b)                            | Já decidido pelo pedido (item 10) e pelo `13-relatorio-de-decisoes.md:2378`: a 5 entra na `main` antes, e mudá-la mudaria versão publicada                                                                                                                         |
| 2   | Um método de `Semantics` para tudo, ou um por comportamento    | (a) um só; (b) `runsTerminateEvents()` e `runsTimerEvents()`                                                            | (b)                            | O pedido manda um por comportamento, e é o padrão da borda (`G/Semantics.java:136` e `:145`)                                                                                                                                                                       |
| 3   | A publicação da espera sem evento nenhum                       | (a) manter o aviso `incomplete-eventName` ao lado do erro novo; (b) trocar o aviso pelo erro `missing-event-definition` | (b)                            | Os dois diriam a mesma coisa em duas linhas. Desenho 4, L314, e 4.D05: captura sem definição é recusada                                                                                                                                                            |
| 4   | Onde moram as regras do fluxo                                  | (a) em `EventRules`; (b) numa classe própria, `FlowCatchRules`, que reusa `TimerRules` e `BoundaryTimeRules`            | (b)                            | `EventRules` está perto do teto de acoplamento (`java:S6539`), e a outra sessão mexe nos arquivos vizinhos. As regras do tempo são as mesmas da borda, e não uma cópia (`C/FlowCatchRules.java:23`, chamada em `C/EventRules.java:56`)                             |
| 5   | A definição de tempo junto com o tempo antigo do bloco `timer` | (a) a definição vence em silêncio; (b) recusar, com código próprio                                                      | (b)                            | Dois tempos no mesmo bloco, e só um valeria. É a exclusividade de 11:11-076, 079 e 082 aplicada ao formato antigo. No `wait-event` o par é `conflicting-deadline`, que o desenho já trazia (4.D07, L318)                                                           |
| 6   | A expressão de tempo que falha na chegada da ficha             | (a) recusar o passo; (b) incidente no `run`; (c) abrir a etapa para uma pessoa, com o aviso `timer-not-evaluated`       | (c)                            | A (a) trava a execução no passo anterior. A (b) depende do `run` e deixa a simulação sem saída. A (c) é o que a decisão que a regra não resolve já faz (ADR 0019), sai igual na simulação, e o `run` já abre tarefa para a etapa `PERSON`. **A conferir**: ponto 2 |
| 7   | O tempo e outro gatilho no mesmo `wait-event`                  | (a) aceitar os dois; (b) recusar                                                                                        | (b), `timer-with-other-events` | Vários gatilhos no fluxo são a #214, que saiu do escopo (`proposta-de-escopo.md:179`); aceitar sem executar seria pior                                                                                                                                             |
| 8   | O que a etapa de tempo recebe como vencimento                  | (a) um acontecimento novo; (b) o `DeadlineReached` sem borda, que já existe                                             | (b)                            | O `timer` já vence por ele, e o workflow já o manda (`W/InterpreterWorkflow.java:1302`)                                                                                                                                                                            |
| 9   | O relógio da etapa na simulação                                | (a) em `boundaryTimers`; (b) em `times.timer`                                                                           | (b)                            | Não é uma borda, e a tela mostra os dois em lugares diferentes. `duration` e `until` ficam nulos nesse caso, para a tela não mostrar dois tempos (`A/SimulationOpenStepResponse.java:127` e `:141`)                                                                |
| 10  | O efeito do término                                            | (a) um `StepWithdrawn` por etapa; (b) um `ScopeTerminated` por nível, com as fichas das atividades e as contagens       | (b)                            | É a forma dos efeitos de borda (`cancelledActivities`), e o `run` já descobre as etapas que saíram comparando as fichas (`W/InterpreterWorkflow.java:2898`, `closedSteps`)                                                                                         |
| 11  | O que conta como etapa encerrada pelo término                  | (a) contar as fichas; (b) contar o "para cada" uma vez, com os itens à parte, e não contar o subprocesso que envolve    | (b)                            | Um "para cada" de cem itens não são cem etapas para quem lê a linha do tempo, e o subprocesso já aparece pelas etapas dele (`G/RunTermination.java:21-31`)                                                                                                         |
| 12  | Término com erro no mesmo Fim                                  | (a) o término engole o erro; (b) o término encerra o nível e o erro ainda sobe                                          | (b)                            | 5.D08: mensagem, sinal e escalação, depois o término, por último o erro. O erro é tratado pelo nível de fora, que o término não toca                                                                                                                               |
| 13  | A execução filha que termina                                   | (a) um desfecho próprio para a mãe; (b) nenhum tratamento, a mãe segue pela saída normal                                | (b)                            | 13.4.6: os níveis de cima não são afetados. O desfecho do Fim vai no `ProcessFinished` da filha, como hoje                                                                                                                                                         |
| 14  | `missing-end` ao lado de `no-output` e `no-exit`               | (a) mostrar só um deles; (b) mostrar os que valem                                                                       | (b)                            | Um diz o que falta no processo, os outros dizem em qual bloco. Esconder um exigiria uma ordem entre regras que hoje não existe (`C/GraphValidator.java:163-171` e `:197`, `C/NodeRules.java:118`)                                                                  |
| 15  | O marco no `throw-event`                                       | (a) efeito novo `EventReached`; (b) o `MilestoneReached` que já existe                                                  | (b)                            | 4.D11: o marco é o campo "Marco do quadro". Sem ele preenchido, o bloco só aparece no caminho percorrido (`takenExits`)                                                                                                                                            |
| 16  | `RunState` com campo novo                                      | (a) construtor novo obrigatório; (b) 12º componente que aceita falta, com o construtor de 11                            | (b)                            | O estado viaja em JSON entre históricos: o gravado antes do campo lê nulo, que vira lista vazia. Provado em `RunStateJsonTest.readsTheStateWrittenBeforeTheTimeOfTheFlow`                                                                                          |

Trocas de abordagem durante o trabalho:

- `timer` chegou a entrar no conjunto dos nós que capturam evento com dados (`catchesEvents`); desfiz, porque o tempo não leva carga, e `eventOutputs` num `timer` precisa continuar recusado por `unknown-event-output`.
- Dois nomes que eu supunha não existem (`RunRefusal.NOT_WAITING` e `RunEffect.TakenExit`): usei `NOT_ACTIONABLE` e `ExitTaken`, lidos na declaração.

## Os 159 requisitos

"Pronto antes" quer dizer que a tabela de cima dá a prova. As linhas agora são as do código novo.

### #208, marco e escalação (17)

| Requisito                                                    | Nesta camada                                                                                                                                                                                                                                                                                                                                    | Fica para                           |
| ------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------- |
| 01:01-234, 235, 236, 237, 587, 10:10-206 (escalação lançada) | Pronto antes                                                                                                                                                                                                                                                                                                                                    | Painel: já desenha pela parte 1     |
| 02:02-154 (`escalationCode`)                                 | Pronto antes                                                                                                                                                                                                                                                                                                                                    |                                     |
| 02:02-143 (erro no fluxo normal)                             | Pronto antes: recusado                                                                                                                                                                                                                                                                                                                          |                                     |
| 01:01-601, 10:10-192 (captura ou lançamento)                 | Pronto antes                                                                                                                                                                                                                                                                                                                                    |                                     |
| 01:01-583, 10:10-197, 11:11-003, 11:11-059 (sem gatilho)     | O `throw-event` sem definição publica sem aviso (`C/EventRules.java`), registra o marco e segue (`G/RunFlow.java:242`). Prova: `InterpreterFlowEndsTest.theMilestoneIsRecordedAndTheTokenGoesOnInTheSameStep` e `aThrowEventWithoutTriggerAndWithoutMilestoneOnlyPasses`; `EscalationRulesTest.acceptsTheThrowEventWithoutATriggerAsAMilestone` | Painel: o nome e o desenho do marco |
| 10:10-194 (lança na chegada e segue)                         | Dois casos em `CF/FlowEventCases.java`                                                                                                                                                                                                                                                                                                          |                                     |
| 10:10-198 (sem gatilho só no fluxo normal)                   | Pronto antes                                                                                                                                                                                                                                                                                                                                    |                                     |
| 11:11-062 (captura sem definição)                            | Erro `missing-event-definition` (`C/FlowCatchRules.java:56`). Prova: `FlowCatchRulesTest.theWaitSaysWhatItWaitsFor`                                                                                                                                                                                                                             | Painel: o texto do código           |

### #209, mensagem (22)

| Requisito                   | Nesta camada                                                                                                                                                             | Fica para |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------- |
| 01:01-185 a 192 e 389 a 400 | Pronto antes                                                                                                                                                             |           |
| 10:10-195, 10:10-320        | Pronto antes com a mensagem (`CF/MessageCases.java`, 10:10-202); acrescentei a espera por tempo e por sinal e o começo da contagem na chegada (`CF/FlowEventCases.java`) |           |

### #210, sinal (9)

| Requisito             | Nesta camada                                                                                                         | Fica para |
| --------------------- | -------------------------------------------------------------------------------------------------------------------- | --------- |
| 01:01-242 a 249 e 592 | Pronto antes. Acrescentei os casos do sinal intermediário: captura em 10:10-195 e 11:11-099, lançamento em 10:10-194 |           |

### #211, tempo (24)

| Requisito                                                                       | Nesta camada                                                                                                                                                               | Fica para                                                                         |
| ------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------- |
| 01:01-204, 205, 206, 401, 402, 403, 671                                         | Pronto antes no formato antigo, que segue executando (`InterpreterFlowTimersTest.theTimeOfTheBlockStillRunsWithoutADefinition` e `theDeadlineInsideTheWaitStillExpiresIt`) |                                                                                   |
| 01:01-207, 404, 472, 473, 474, 585, 10:10-204, 11:11-074 (a definição de tempo) | `timer` e `wait-event` aceitam `TimerEventDefinition` (`G/NodeTypes.java:93` e `:95`, `G/FlowEvent.java:14`), que arma quando a ficha chega (`G/RunStepClocks.java:51`)    | Execução: ler `times().timer()`. Painel: trocar os campos do bloco pela definição |
| 01:01-672 (o comportamento da espera)                                           | Casos da data, também já passada, e da repetição (`CF/FlowEventCases.java`)                                                                                                | Execução: o vencimento de verdade                                                 |
| 11:11-075, 081 (data e duração como expressão)                                  | Calculada uma vez, na chegada, com os dados de até ali (`theExpressionIsCalculatedWithTheDataOnArrival`)                                                                   |                                                                                   |
| 11:11-076, 079, 082 (exclusividade)                                             | `timer-with-many-times`, `repeated-timer-definition`, `conflicting-timer-field` e `conflicting-deadline`                                                                   | Painel: os textos                                                                 |
| 11:11-077, 080, 083 (ISO 8601)                                                  | `timer-not-iso` e as regras do ciclo, que eram só da borda, valem no fluxo (`C/TimerRules.java`, `C/BoundaryTimeRules.java`)                                               |                                                                                   |

O ciclo no fluxo vence uma vez, na próxima ocorrência depois da chegada (4.D12): a ficha sai e não volta a esperar. Sem ocorrência futura, vence em seguida, como a data que já passou.

### #215, requisitos gerais (23)

O processo de prova da camada do núcleo é o desenho `FlowEventGraphs.everyEvent()` (`X/FlowEventGraphs.java`): marco, mensagem enviada e esperada, tempo, subprocesso que lança uma escalação e termina num erro, as duas bordas, sinal lançado e esperado, e o fim de término. Ele é validado sem erro (`FlowCatchRulesTest.acceptsAProcessWithEveryEvent`), simulado até o fim (`SimulationTest.aProcessWithEveryEventIsSimulatedToTheEnd`) e executado pelo interpretador (`CF/FlowEventCases.java`, 01:01-557). A tela, a publicação e o motor são do e2e e da conferência final.

| Requisito                                                                         | Situação                                                                                     | Destino do que falta                                                                                                                            |
| --------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-559, 577, 579, 02:02-159, 160, 03:03-002, 10:10-002 (tipos e momentos)      | Atendidos                                                                                    |                                                                                                                                                 |
| 01:01-557, 11:11-099                                                              | Atendidos, com caso                                                                          |                                                                                                                                                 |
| 01:01-580 (o intermediário não inicia nem termina o processo)                     | Atendido, com caso. O requisito cita também a coreografia                                    | Coreografia: parte 18, fora do escopo (`proposta-de-escopo.md:41` e `:66`)                                                                      |
| 10:10-003, 11:11-084 (captura e tratamento)                                       | Mensagem, sinal, erro, escalação e tempo capturam, no fluxo ou na borda                      | Condicional (#194, #203 e #212) e vários gatilhos (#204 e #214): milestone 32. Compensação e cancelamento: parte 13, também na 32 (#197 e #222) |
| 10:10-001, 185, 191, 196, 286, 01:01-582, 02:02-158 (a lista dos tipos de evento) | Mensagem, tempo, erro, escalação, sinal, término e sem gatilho; o fluxo normal recusa o erro | Condicional, vários gatilhos e Link (#213): milestone 32. Compensação, cancelamento e Transaction: parte 13, na 32                              |
| 10:10-186 (os usos do evento intermediário)                                       | Mensagem enviada e esperada, atraso e desvio do fluxo por exceção                            | Compensação: parte 13, na milestone 32                                                                                                          |
| 01:01-026, 556, 576 (todos os tipos, em todo momento)                             | Os tipos acima                                                                               | Os das linhas de cima, com os mesmos destinos, e a coreografia (parte 18)                                                                       |

A milestone 32 é a "BPMN: próximas etapas", para onde foi o que saiu do escopo (`plans/backend/13-catalogo-de-nos-bpmn.md:34`). O corte de cada issue está na `proposta-de-escopo.md` (linhas 78, 79, 159, 162, 169, 177 a 179, 187 e 192).

### #216, fim de término (14)

| Requisito                                               | Nesta camada                                                                                                                                                                                                                                           | Fica para                                                       |
| ------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------- |
| 01:01-126 a 129, 470, 471, 593, 11:11-073 (a definição) | `TerminateDefinition` (`G/EventDefinition.java:198`), no documento (`D/DeclarationReader.java:157` e `DeclarationWriter.java:125`), no catálogo só do Fim (`G/NodeTypes.java:87`) e no hash (`GraphHashTest.writesTheTerminationWithItsIdAndTypeOnly`) | Painel: a escolha no Fim                                        |
| 10:10-016, 171, 315, 11:11-126 (o encerramento)         | `G/RunTermination.java:18`, com casos em `CF/EndEventCases.java`                                                                                                                                                                                       | Execução: retirar as etapas, cancelar as atividades e as filhas |
| 08:08-211 (dentro do subprocesso)                       | O nível de fora segue pela saída do subprocesso; caso próprio                                                                                                                                                                                          |                                                                 |
| 11:11-198 (as outras instâncias)                        | Caso próprio: duas execuções do mesmo plano, uma termina e a outra segue                                                                                                                                                                               |                                                                 |

### #217, fim de mensagem (13)

| Requisito                                       | Nesta camada               | Fica para |
| ----------------------------------------------- | -------------------------- | --------- |
| 01:01-118 a 121, 382 a 387, 10:10-004, 040, 156 | Pronto antes, com os dados |           |

### #218, fins de erro, escalação e sinal (15)

| Requisito                                             | Nesta camada                            | Fica para |
| ----------------------------------------------------- | --------------------------------------- | --------- |
| 01:01-181 a 184, 224 a 227, 238 a 241, 02:02-142, 153 | Pronto antes                            |           |
| 10:10-170 (o sinal do Fim atravessa os níveis)        | Caso próprio em `CF/EndEventCases.java` |           |

### #220, fim simples e fim implícito (19)

| Requisito                                                              | Nesta camada                                                                                                                                                               | Fica para                                      |
| ---------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------- |
| 01:01-111, 112, 113, 324, 325, 326, 600, 10:10-043, 143, 144, 154, 176 | Pronto antes                                                                                                                                                               |                                                |
| 10:10-146 (níveis independentes)                                       | Pronto antes; o término e o desfecho por nível têm teste                                                                                                                   |                                                |
| 10:10-147 (vários Fins)                                                | O último Fim alcançado na raiz dá o desfecho (5.D07): `InterpreterFlowEndsTest.theLastEndReachedGivesTheOutcome` e `twoEndsReachedInTheSameStepFollowTheOrderOfTheDrawing` | Painel: dizer isso onde o desfecho é escolhido |
| 10:10-150 (com Início, o Fim é obrigatório)                            | Erro `missing-end` (`C/GraphValidator.java:163`), em cada nível                                                                                                            | Painel: o texto                                |
| 10:10-151, 152 (sem Fim, o caminho termina na etapa sem saída)         | Casos em `CF/EndEventCases.java`, sobre o interpretador. A publicação não deixa esse desenho passar                                                                        | Ponto 1                                        |
| 10:10-148, 149 (o Fim opcional e o implícito)                          | **Não construídos**                                                                                                                                                        | Ponto 1                                        |

### #221, conclusão por nível (3)

| Requisito                                                        | Nesta camada                                                                                      | Fica para                                                                                                                     |
| ---------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| 10:10-313, 11:11-200                                             | Casos em `CF/EndEventCases.java`: não conclui com atividade em curso, e conclui sem ficha nenhuma | O trecho do gateway que instancia o processo saiu com a #206 (`proposta-de-escopo.md:171`)                                    |
| 11:11-201 (o término no subprocesso não afeta os níveis de fora) | Caso com três níveis                                                                              | O trecho do subprocesso com várias instâncias é da parte 10 (#165): hoje o "para cada" repete uma etapa, e não um subprocesso |

## Contratos para a execução e para o painel

### Semântica 6: o que muda e o que fica igual

| Método de `G/Semantics.java`   | Na 6                                                            | Da 1 à 5                                                   |
| ------------------------------ | --------------------------------------------------------------- | ---------------------------------------------------------- |
| `runsTerminateEvents()` (:136) | O Fim com `terminate` encerra o que está em curso no nível dele | A definição é ignorada: o Fim encerra só o próprio caminho |
| `runsTimerEvents()` (:145)     | `timer` e `wait-event` esperam o tempo da definição             | A definição é ignorada; valem os campos do bloco           |

O formato antigo (`timer` com duração ou data, e o prazo do `wait-event`) segue igual em todas, inclusive na 6. Prova: `InterpreterTerminateTest.aVersionPublishedBeforeOnlyEndsThePath`, `InterpreterFlowTimersTest.aVersionPublishedBeforeIgnoresTheDefinition`, `theTimeOfTheBlockStillRunsWithoutADefinition` e `theDeadlineInsideTheWaitStillExpiresIt`.

### Efeito novo

| Efeito                                                                                                                              | Quando                                 | O que o workflow faz                                                                                                                                  |
| ----------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ScopeTerminated(scope, step, name, cancelledActivities, cancelledSteps, cancelledItems, droppedArrivals)` (`G/RunEffect.java:423`) | A ficha chega a um Fim com `terminate` | Cancela as atividades de `cancelledActivities`, retira as etapas com o motivo `terminated`, encerra as filhas pelo `cancelPropagation` e grava o fato |

- `scope`: o endereço do subprocesso, ou nulo na raiz, quando a execução inteira termina.
- `step` e `name`: o Fim. É daqui que sai o membro opcional `termination` de `run.closed.v1` (5.D03): o `ScopeTerminated` com `scope` nulo do último passo. Ele não fica no `RunState`.
- `cancelledSteps` conta o "para cada" uma vez, com os itens abertos em `cancelledItems`; os subprocessos que envolvem as etapas não contam. `droppedArrivals` são os caminhos que já tinham saído de um bloco e não chegaram ao seguinte.
- Ordem no Fim: marco, mensagem, sinal, escalação, término, `PathEnded` e, na raiz, `ProcessFinished`. Com erro no mesmo Fim, ele sobe depois do término (`G/RunSettle.java:118-129`).
- A raiz termina com o desfecho do Fim de término, e a causa do encerramento continua `completed`.

O marco do `throw-event` sai pelo `MilestoneReached` que já existia, com `step` igual ao bloco.

### O tempo da etapa

| O que                        | Onde                                                                                              | Uso                                                                                          |
| ---------------------------- | ------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| O tempo calculado na chegada | `RunOpenStep.times().timer()` (`G/RunOpenStep.java:72`), um `RunTimer`, ou nulo no formato antigo | Na abertura: `timer.dueAt(agora)`                                                            |
| O relógio armado             | `RunState.stepTimers()` (`G/RunState.java:35`), lista de `RunStepTimer(step, token, timer)`       | Depois de `clocksStartedAt(agora)`, `timer.dueAt(...)` conta sempre do mesmo começo          |
| O vencimento                 | `RunEvent.DeadlineReached(step, token, null)`, que já existia                                     | O `timer` segue pela saída; o `wait-event`, por "Evento recebido", com `ResolvedBy.DEADLINE` |

`RunTimer.dueAt` dá um instante no passado para a data que já passou, e o próprio começo para o ciclo sem ocorrência futura: nos dois casos a etapa vence em seguida.

| Recusa (`G/RunRefusal.java`)       | Código                                                 | Quando                                                |
| ---------------------------------- | ------------------------------------------------------ | ----------------------------------------------------- |
| `STEP_TIMER_NOT_ARMED` (nova, :65) | `timer-not-armed`                                      | O vencimento veio para a etapa que ficou com a pessoa |
| `NO_MESSAGE`                       | já existia                                             | Resolução direta por mensagem numa espera por tempo   |
| `RESUME_DUE` (:82)                 | já existia; o texto deixou de falar só do temporizador | Retomada de etapa de tempo sem o vencimento           |
| `NOT_ACTIONABLE`, `UNKNOWN_TOKEN`  | já existiam                                            | Ficha que falhou, ou que já saiu: vencimento tardio   |

Tempo que não se calcula: `NodeProblem` com `timer-not-evaluated` e o texto "Tempo da espera não calculado. (motivo) A etapa ficou com uma pessoa." O `StepOpened` e o `RunOpenStep` da etapa vêm com `waiting` = `PERSON`, e a pessoa a conclui com `complete`.

`TimerCycle.total()` (`G/TimerCycle.java:140`) dá o número escrito depois do `R`, vazio sem ele. `total(startedAt)` (:152) dá as ocorrências do ciclo contadas do começo do relógio, também quando quem limita é o fim escrito. É essa que substitui a busca de `BoundaryCycle.occurrences()`, usada em `R/ArmedBoundary.java:41-44` e em `RunResponse.java:294`: `total()` sozinho deixaria sem número o ciclo com fim escrito. Uma diferença: no intervalo de tamanho absurdo, `total(startedAt)` conta as ocorrências escritas até `Integer.MAX_VALUE`, e a busca parava perto de 2^30.

### O que o workflow (`run-worker`) precisa fazer

Nenhum `switch` de `apps/backend/run` nem de `packages/run-persistence` é exaustivo sobre `RunEffect`, `EventDefinition` ou `EventDefinition.Type`: os projetos continuam compilando (lido, não compilado). `W/MessageViews.java:38-50` e `W/MessageResult.java:49` são exaustivos sobre tipos que não mudaram. Os que precisam de caso novo, todos com `default` hoje:

| Lugar                                                                      | O que falta                                                                                                                                                                                                                                             |
| -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `W/InterpreterWorkflow.java:2863-2874` (`timerDueAt`)                      | Com `step.times().timer()` preenchido, usar `timer.dueAt(now())`. Hoje só lê a duração e a data (`W/EffectViews.java:267`), devolve nulo, e a etapa abre como tarefa de pessoa                                                                          |
| `W/InterpreterWorkflow.java:2411` (`waitFor`)                              | O `wait-event` por tempo já chega com `waiting` = `TIME`, então cai no mesmo caminho; conferir que o vencimento dele não vira espera por sinal                                                                                                          |
| `W/InterpreterWorkflow.java:2323` (`viewsOf`, `default -> List.of()`)      | `ScopeTerminated`: a visão e o fato                                                                                                                                                                                                                     |
| `W/InterpreterWorkflow.java:2945-2975` (`closedView`)                      | **O término na raiz registra as etapas interrompidas como concluídas**: `closedByTheEnd` é verdadeiro quando a execução acaba e nenhuma borda interrompeu a etapa. Com `ScopeTerminated` no passo, a etapa do nível dele sai retirada, com `terminated` |
| `W/InterpreterWorkflow.java:3009-3028` (`withdrawalOf` e `interrupts`)     | O motivo `terminated`; sem ele, no subprocesso, sai `path_ended`                                                                                                                                                                                        |
| `W/InterruptedActivities.java:43-52`                                       | Só cancela a atividade quando uma borda a interrompeu (`Interruption.of`). Falta cancelar as de `ScopeTerminated.cancelledActivities`; sem isso, a chamada segue em curso depois do término                                                             |
| `W/Interruption.java:39-64`                                                | Não acrescentar o término aqui: o registro fala de uma borda (`exception`, `trigger`), e o término não tem nenhuma. É melhor um tipo irmão                                                                                                              |
| `W/InterpreterWorkflow.java:2684-2730` (as filhas) e `Incidents.withdrawn` | O mesmo motivo; a filha segue o `cancelPropagation` do bloco                                                                                                                                                                                            |
| `W/BoundaryClocks.java:231-241` (`notEvaluated`)                           | O aviso de uma etapa do fluxo não casa com borda nenhuma e hoje passa sem log: falta o `WARN`                                                                                                                                                           |
| `R/ProcessRun.java`, `R/RunFact.java`, `EventBodies`                       | O fato novo e o membro `termination`                                                                                                                                                                                                                    |

Regras que a execução herda do núcleo:

1. **Término e outro caminho no mesmo passo** (5.D14): o que chegou antes do término também é encerrado, mesmo tendo aberto etapa no próprio passo. A lista de etapas abertas do resultado já vem sem ela; os efeitos trazem o `StepOpened` seguido do `ScopeTerminated`.
2. **Compensação**: o término não compensa (10.4, Table 10.88). O que a execução guarda para o cancelamento não roda aqui.
3. **Execução filha que termina**: a mãe recebe o desfecho e segue pela saída normal do bloco.
4. **Recomeço do histórico**: `RunState.stepTimers` aceita falta no JSON gravado antes. O vencimento já viaja também em `RunContinuation.Waiting` (`dueAt`), então nada mais é preciso.
5. **Migração**: a etapa de tempo leva o vencimento em `ResumeEntry.dueAt`, como o `timer` antigo; o relógio arma nesse instante (`theResumedStepIsDueWhenTheRunBeforeSaid`).
6. **Pausa**: o núcleo não a conhece. O relógio corre, e o que ele abre fica no portão.

### JSON do documento

```json
[
  {
    "id": "fim-1",
    "type": "end",
    "data": {
      "label": "Encerrar tudo",
      "outcome": "cancelled",
      "eventDefinitions": [{ "id": "ed-9", "type": "terminate" }]
    }
  },
  {
    "id": "espera-1",
    "type": "timer",
    "data": {
      "label": "Aguardar dois dias",
      "eventDefinitions": [
        { "id": "ed-10", "type": "timer", "timeDuration": "P2D" }
      ]
    }
  },
  {
    "id": "marco-1",
    "type": "throw-event",
    "data": { "label": "Pedido separado", "milestone": "Separação" }
  }
]
```

- A definição de tempo é a mesma da borda (`timeDate`, `timeDuration` ou `timeCycle`), e vale também no `wait-event`.
- `terminate` só tem `id`, `type` e, opcionais, `documentation` e `extensionElements`. Membro a mais é recusado na leitura.
- A definição pode ser própria ou reutilizada, por `eventDefinitionRefs`.

### Catálogo de nós, versão 11

- `end`: tipo `terminate`. `wait-event`: tipo `timer`. `timer`: campos `eventDefinitions` e `eventDefinitionRefs`, com o tipo `timer`.
- Em `GET /node-types`, muda a lista de tipos dos três e os dois campos do `timer`; a versão não sai na resposta.

### Códigos da validação

O texto chega com o nome do nó na frente ("Aguardar dois dias: …"), menos o de `missing-end`.

| Código                                            | Gravidade         | Campo              | Texto                                                                |
| ------------------------------------------------- | ----------------- | ------------------ | -------------------------------------------------------------------- |
| `missing-end` (novo)                              | Erro, do processo | sem campo          | O processo não tem um bloco Fim.                                     |
| `missing-event-definition` (mudou)                | Erro              | `eventDefinitions` | escolha o evento que o bloco espera                                  |
| `conflicting-deadline` (novo)                     | Erro              | `deadline`         | a espera por um tempo não aceita prazo; apague o prazo da espera     |
| `conflicting-timer-field` (novo)                  | Erro              | `eventDefinitions` | o tempo já está no evento; apague a duração e a data do bloco        |
| `timer-with-other-events` (novo)                  | Erro              | `eventDefinitions` | a espera por um tempo não aceita outro evento no mesmo bloco         |
| `repeated-timer-definition` (novo no fluxo)       | Erro              | `eventDefinitions` | o bloco espera um só tempo; use outro bloco para o segundo           |
| `timer-without-time` (novo no fluxo)              | Erro              | `eventDefinitions` | indique a data, a duração ou a repetição do evento de tempo          |
| `timer-with-many-times` (novo no fluxo)           | Erro              | `eventDefinitions` | o evento de tempo aceita só um entre a data, a duração e a repetição |
| `timer-not-iso`, `timer-expression` e os do ciclo | Os da borda       | `eventDefinitions` | Os mesmos da borda                                                   |

Saíram o aviso `incomplete-eventName` da espera, que virou o erro acima, e o aviso `missing-event-definition` do `throw-event` sem definição, que agora é o marco. O `timer` sem tempo nenhum, nem no bloco nem na definição, continua com `missing-duration`. `timer-cycle-interrupting` é só da borda.

### Simulação (`POST /v1/workspaces/{workspaceId}/processes/{processId}/simulations`)

- Variante nova da trilha: `scope-terminated`, com os campos do efeito.
- Campo novo da etapa aberta: `times.timer`, com `timeDate`, `timeDuration` e `timeCycle`, já calculados; nulo no formato antigo. Quando ele vem, `times.duration` e `times.until` vêm nulos.
- Para fazer a etapa vencer, a resposta é a que já existia: `{ "type": "deadline", "step": "...", "token": "..." }`.
- Problema novo em `issues`: `timer-not-evaluated`, na etapa; ela vem com `waiting` de pessoa.
- Nenhuma rota nova.

### O que a tela precisa fazer

1. Oferecer "Encerrar tudo" (`terminate`) no Fim, com o texto do que acontece no nível e o desenho do evento de término.
2. Trocar os campos de duração e data do `timer` pela definição de tempo, com o mesmo editor da borda. O desenho antigo continua aberto e executado; na edição, gravar só um dos dois formatos, por causa de `conflicting-timer-field`.
3. Oferecer o tempo no "Aguardar evento" e, com ele, tirar o prazo e os outros gatilhos.
4. Mostrar o "Lançar evento" sem gatilho como marco, com o campo "Marco do quadro".
5. Dizer, onde o desfecho é escolhido, que vale o do último Fim alcançado, e que o de término decide na hora.
6. No Fim com término e outra definição com dados, a regra que já existia pede uma entrada de `eventInputs` por definição: gravar uma vazia para o término.
7. Mostrar os códigos novos. A lista dos códigos de tempo que o campo mostra está em `apps/frontend/backoffice/src/app/(painel)/processos/properties/timer-definition-fields.tsx:35-36`.
8. Na simulação e na execução: ler `times.timer`, oferecer o vencimento da etapa e mostrar `scope-terminated` na trilha e na linha do tempo.
9. Copiar o golden do catálogo para o e2e (seção "Testes").

## Texto para os ADRs

**ADR novo**, no próximo número livre (em `docs/adr/` da base, o último é o 0060). O texto descreve também o que a execução precisa fazer: confira-o contra o código dela antes de gravar. Os trechos marcados com "(pendente)" dependem dos pontos 1 e 2 de "Para decidir ou conferir".

> # ADR NNNN: Eventos intermediários e de fim
>
> - **Status**: Aceito
> - **Data**: (a do merge)
>
> ## Contexto
>
> A mensagem, o sinal, a escalação e o erro já funcionavam no meio do fluxo e no Fim ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), e o tempo, na borda das atividades ([ADR 0060](./0060-eventos-de-borda.md)). Faltavam três coisas. O tempo no meio do fluxo tinha um formato próprio, sem repetição nem expressão. O "Lançar evento" sem gatilho era aceito com um aviso de que não lançava nada. E nenhum Fim encerrava o processo: cada um terminava só o próprio caminho.
>
> ## Decisão
>
> **O tempo se escreve de um jeito só.** O temporizador e a espera por evento aceitam a mesma definição de tempo da borda: data, duração ou repetição, em ISO 8601 ou por expressão, calculada uma vez, quando o caminho chega ao bloco. O formato antigo dos dois continua lido e executado; os dois formatos no mesmo bloco são recusados.
>
> - **Repetição no fluxo**: vence uma vez, na próxima ocorrência depois da chegada, porque o caminho segue e não volta a esperar. Na borda que não interrompe, ela dispara a cada ocorrência.
> - **Data que já passou, ou repetição sem ocorrência futura**: vence em seguida.
> - (pendente) **Tempo que não se calcula**: a etapa abre para uma pessoa, com o motivo na trilha. Na borda, a atividade segue sem o relógio; aqui, o caminho ficaria preso.
>
> **O lançamento sem gatilho é o marco.** O "Lançar evento" sem definição registra o "Marco do quadro" e segue no mesmo passo. A espera sem evento nenhum é recusada: esperaria para sempre.
>
> **O fim de término encerra o nível dele.** Saem na hora as etapas, os itens do "para cada", os subprocessos, os caminhos que ainda iam chegar a um bloco e as execuções filhas, que seguem o `cancelPropagation` do bloco ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)).
>
> - Nada é compensado, e nenhuma borda captura o término.
> - Dentro de um subprocesso, o nível de fora segue pela saída normal. A execução mãe não é afetada pelo término da filha.
> - Na raiz, a execução termina com o desfecho daquele Fim. A causa do encerramento continua `completed`, com o membro opcional `termination`, para quem consome `run.closed.v1` não mudar de comportamento.
> - No mesmo Fim, a ordem é mensagem, sinal, escalação, término e, por último, o erro, que o nível de fora trata.
>
> **O desfecho é o do último Fim alcançado.** Com caminhos paralelos em Fins diferentes, a execução acaba quando não sobra caminho, com o desfecho do último. O de término decide na hora.
>
> **Processo com Início precisa de Fim.** A publicação recusa o nível que tem Início e não tem Fim. (pendente) O Fim implícito, no nível sem Início e sem Fim, não existe: o Início é obrigatório.
>
> **Semântica 6.** O tempo por definição no fluxo e o término valem para a versão publicada a partir dela. A publicada antes mantém o comportamento e o hash.
>
> Alternativas que ficaram de fora:
>
> - Causa própria para o encerramento por término: o quadro move o cartão quando a causa é `completed`, e a causa nova o deixaria parado.
> - Motivo de retirada `path_ended` para o que o término tirou: a etapa não chegou ao fim do caminho dela, e a linha do tempo precisa dizer quem a encerrou.
> - Compensar no término: a especificação o proíbe (10.4).
> - Recusar o passo quando o tempo não se calcula: a falha travaria a etapa anterior, que não tem culpa.
>
> ## Consequências
>
> - **Ganhos**: um formato de tempo para o fluxo e para a borda; o processo pode ser encerrado de dentro; a mesma regra na simulação e na execução.
> - **Custos e riscos**: mais uma semântica viva no interpretador; o efeito externo da atividade que o término cancelou pode já ter ocorrido, e a execução só registra isso; o rascunho com a espera sem evento deixa de publicar.
> - **Gatilho de revisão**: o início implícito, que traria o fim implícito; vários gatilhos no mesmo bloco; o primeiro processo que precise compensar antes de encerrar.

**ADR 0057**, no item "Fim com mais de um tipo" (linha 46): trocar a frase por

> - **Fim com mais de um tipo**: primeiro a mensagem, depois o sinal, a escalação, o término e, por último, o erro ([ADR NNNN](./NNNN-eventos-intermediarios-e-de-fim.md)). Havendo erro, a captura de escalação que interromperia é descartada.

**ADR 0039**, em "Interpretador puro do grafo" (linha 18): na lista de acontecimentos, "prazo vencido, da tarefa ou de uma borda" passa a "prazo vencido, da tarefa, de uma borda ou de uma espera de tempo no fluxo".

**ADR 0043**, adendo novo no fim, com a data do merge:

> ## Adendo: término e execuções filhas
>
> O fim de término encerra as etapas do nível dele que esperam uma execução filha, e cada filha segue o `cancelPropagation` do bloco: `cancel` a cancela, e `let-finish` a deixa terminar. A filha cancelada pelo término não compensa (ADR NNNN).

**ADR 0044**, adendo novo no fim:

> ## Adendo: atividade encerrada pelo fim de término
>
> O término pede o cancelamento da atividade em curso e não espera a resposta, como a borda que interrompe. A chamada pode já ter saído: a execução registra a atividade cancelada com o efeito possível (ADR NNNN).

**ADR 0049**, em "Escopo da primeira versão" (linha 23), depois da frase sobre as execuções não migráveis:

> A etapa que espera um tempo no fluxo leva o instante do vencimento, venha ele do bloco ou da definição de evento. A que ficou com uma pessoa, porque o tempo não se calculou, não tem vencimento a levar e não migra enquanto estiver aberta.

**ADR 0060**, em "Data ou duração que não se calcula": acrescentar "No meio do fluxo, a etapa fica com uma pessoa (ADR NNNN)."

A frase do 0043 sobre a filha não compensar segue 5.D04 e 5.D05 e depende do `run`: não conferida no código dele.

Os READMEs de `packages/process-graph` e de `apps/backend/process` ganharam a seção dos eventos do fluxo e de fim sem link para o ADR novo: acrescentar o link quando ele tiver número.

## Observabilidade

O núcleo é puro e não escreve log nem medida. O que ele decide sai como resultado, para quem executa registrar. A base não registra nada disso sozinha: `viewsOf` tem `default -> List.of()`, então o efeito novo passa em silêncio até ganhar o caso.

| O que aconteceu                           | Como sai do núcleo                                      | O que a execução registra                                                                                                                                                                  |
| ----------------------------------------- | ------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Etapa de tempo abriu                      | `StepOpened` com `waiting` = `TIME` e `times().timer()` | `run.timer-started.v1` com o vencimento, que já existe (`R/RunFact.java:635`)                                                                                                              |
| Tempo venceu                              | `StepResolved` com `ResolvedBy.DEADLINE`                | A medida `TimerFireDelay`, com `timerKind` = `intermediate`; hoje ela só sai para a borda (`BoundaryMeasures.java:49`)                                                                     |
| Data já passada, ou ciclo sem ocorrência  | `RunTimer.dueAt` no passado, ou igual ao começo         | `INFO` com a etapa (desenho 4, L400)                                                                                                                                                       |
| Tempo não calculado                       | `NodeProblem` `timer-not-evaluated`                     | `WARN` com a execução e a etapa. O motivo pode citar a expressão e os valores: é da trilha, e não do log                                                                                   |
| Marco alcançado                           | `MilestoneReached`                                      | O que já existe: `card.milestone-requested.v1`, `run.milestone-settled.v1`, `MilestoneToCardDelay` e o `WARN` "Marco recusado pelo board"                                                  |
| "Lançar evento" sem marco                 | Nenhum efeito; só `RunState.takenExits`                 | Só o histórico de passagem (desenho 4, ponto em aberto 1)                                                                                                                                  |
| Término                                   | `ScopeTerminated`                                       | O fato `run.scope-terminated.v1` (proposto no desenho 5) com o Fim, o nível e as contagens; a medida `ScopeTerminated`, com `level` = `process` ou `subprocess`; o texto na linha do tempo |
| Atividade em curso cancelada pelo término | `cancelledActivities` não vazio                         | `WARN`, com o efeito possível                                                                                                                                                              |
| Filhas no término                         | A ficha da etapa sai                                    | `INFO` na mãe, com quantas espera e quantas seguem; `INFO` na filha                                                                                                                        |
| Vencimento recusado                       | As recusas de "O tempo da etapa"                        | `INFO` no tardio (`UNKNOWN_TOKEN`); `WARN` nas demais                                                                                                                                      |

Também do guia (`docs/guides/observabilidade-de-recurso-novo.md`, L327-344): `EffectView`, `EffectTranslation`, `InterpreterEffect`, a aplicação no `ProcessRun` e o texto na linha do tempo. A história gravada `terminate.json` entra nas duas listas de replay (`RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest`).

O motivo `terminated` de `task.withdrawn.v1` não existe hoje: `WithdrawalReason`, do `task`, só conhece `interrupted`, `path_ended` e `expired`. O `task` precisa aceitá-lo antes de o worker o mandar.

Na simulação, `scope-terminated` e o problema saem na resposta da rota que já existe, coberta pela linha `request_completed` (lido no código, não visto em execução).

## Testes

Escritos e **não rodados nem compilados**. Cobertura não medida. Os três do processo de prova (`FlowEventGraphs.everyEvent()`) atravessam mais regras de uma vez e são os primeiros a olhar se algo falhar: segui o caminho deles só pela leitura das regras.

- **`process-graph`**, novos: `InterpreterTerminateTest` (17), `InterpreterFlowTimersTest` (18), `InterpreterFlowEndsTest` (6) e, na conformidade, `FlowEventCases` (12 casos) e `EndEventCases` (13 casos). Fixture nova: `FlowEventGraphs`. Casos novos em `TimerCycleTest` (`total`), `DeclarationsTest`, `NodeTypesTest` e `SemanticsTest`. Conferi por script que cada identificador está no índice, que nenhum par de identificador e título se repete e que nenhum está em `withoutCase()`.
- **`process-document`**, novo: `GraphDocumentFlowEventTest`.
- **`process-core`**, novo: `FlowCatchRulesTest`. Casos novos em `GraphValidatorTest`, `EventRulesTest`, `BoundaryTimeRulesTest`, `GraphHashTest` e `SimulationTest`.
- **`process`**: casos novos em `RunStateJsonTest`, `SimulationResponseTest` e `SimulationResourceTest`.

**Versão publicada antes, provada por teste**: `GraphHashTest.keepsTheTextAndTheHashOfTheWaitsWrittenInTheBlock` fixa o texto canônico e o hash do formato antigo; o comportamento da semântica 5 está nos dois testes citados em "Semântica 6".

**Testes que existiam e mudaram**, e por quê:

| Teste                                                                                       | O que mudou                                                                           | Por quê                                    |
| ------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- | ------------------------------------------ |
| `SemanticsTest`, `VersionsResourceTest`, `ActivityBlocksResourceTest`                       | O número corrente é 6                                                                 | Semântica nova                             |
| `NodeTypesTest`, `node-types.json`                                                          | Versão 11 e os tipos novos                                                            | Catálogo                                   |
| `DeclarationsTest`                                                                          | A conferência do que não refere declaração virou um método, usado também pelo término | Definição nova                             |
| `EscalationRulesTest.warnsWhenTheThrowEventThrowsNothing`                                   | Virou `acceptsTheThrowEventWithoutATriggerAsAMilestone`                               | O lançamento sem gatilho é o marco (4.D05) |
| `SignalRulesTest`, `NodeRulesTest` e `validation-parity/rule-node-ports-and-operation.json` | `incomplete-eventName` virou `missing-event-definition`, erro                         | 11:11-062 (decisão 3)                      |
| `TimerRulesTest.onlyABoundaryTakesATime`                                                    | Virou `aThrowingEventTakesNoTime`, sem o `wait-event`                                 | A espera passou a aceitar o tempo          |
| `ValidationParityTest`                                                                      | Só o comentário                                                                       | Diz que a mudança acima foi feita à mão    |

**`SimulationEquivalenceTest`** (`apps/backend/run/worker`), fora da minha escrita. `Answer.expire(etapa, null)` já serve para o vencimento da etapa: a borda nula passa direto ao `DeadlineReached` (`SimulationEquivalenceTest.java:92-93` e `:131`). Casos a escrever:

1. `timer` e `wait-event` com duração, data, repetição e expressão;
2. data já passada: no workflow vence sozinha, e na simulação espera a resposta. É a única diferença esperada;
3. expressão que falha: a etapa fica com a pessoa dos dois lados;
4. término na raiz com duas tarefas abertas, um "para cada" e uma atividade em curso;
5. término dentro do subprocesso, com outro caminho aberto fora;
6. término e erro no mesmo Fim, com a borda capturando;
7. o processo de prova, `FlowEventGraphs.everyEvent()`.

Os testes de `apps/backend/run` que usam `Semantics.CURRENT` passam a rodar na 6. O formato antigo do tempo não mudou nela, e nenhum desenho deles usa `terminate`, que não existia. Não espero quebra, mas não rodei.

Para validar: `./gradlew --no-daemon :process-graph:spotlessApply :process-document:spotlessApply :process-core:spotlessApply :process:spotlessApply`, depois `testClasses` dos quatro. `pnpm nx build process` regrava o `openapi.yaml`, que escrevi à mão no formato dele. A cópia do catálogo para o e2e é `cp apps/backend/process/src/test/resources/node-types.json apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`.

## Arquivos da base

O mínimo de linhas em cada um, sem reordenar. Os que a outra sessão muda estão marcados.

| Arquivo                                                                                                                                  | Linhas (+/-)                   | O que entrou                                                                                 | Cruza          |
| ---------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------ | -------------------------------------------------------------------------------------------- | -------------- |
| `G/NodeTypes.java`                                                                                                                       | 10/5                           | Versão 11, `terminate` no Fim, `timer` nos dois blocos de espera                             | sim: `VERSION` |
| `G/Semantics.java`                                                                                                                       | 22/5                           | Semântica 6 e dois métodos                                                                   | sim: `CURRENT` |
| `G/RunStep.java`                                                                                                                         | 21/3                           | `flowEvent` no fim, com o construtor anterior; `waiting()`                                   | sim            |
| `G/RunCompiler.java`                                                                                                                     | 2/1                            | Uma chamada                                                                                  | sim            |
| `G/RunFlow.java`, `G/RunSettle.java`                                                                                                     | 42/10, 22/7                    | O marco, o anúncio da etapa, o término e a ordem no Fim                                      | vizinho        |
| `G/RunEffect.java`, `G/RunRefusal.java`                                                                                                  | 17/0, 4/1                      | `ScopeTerminated`, uma recusa e um texto                                                     | vizinho        |
| `G/RunState.java`, `G/RunOpenStep.java`, `G/RunOpenSteps.java`                                                                           | 20/3, 9/1, 10/3                | `stepTimers`, `Times.timer` e quem resolve a etapa                                           | não previsto   |
| `G/RunSignals.java`, `G/RunResume.java`, `G/Interpreter.java`, `G/ResumeEntry.java`                                                      | 19/6, 2/1, 1/0, 1/1            | O vencimento da etapa e a retomada                                                           | não previsto   |
| `G/BoundaryClock.java`, `G/RunTimers.java`, `G/TimerCycle.java`, `G/RunErrors.java`, `G/RunMessageEvents.java`                           | 12/7, 21/3, 32/0, 2/10, 5/2    | O tempo comum à borda e ao fluxo, `total` e o encerramento do nível, que saiu de `RunErrors` | não previsto   |
| `G/EventDefinition.java`, `G/Declarations.java`, `D/DeclarationReader.java`, `D/DeclarationWriter.java`                                  | 26/2, 4/0, 13/0, 2/0           | A definição de término                                                                       | vizinho        |
| `C/GraphValidator.java`, `C/EventRules.java`, `C/NodeRules.java`, `C/FieldRules.java`, `C/DeclarationRules.java`, `C/BoundaryRules.java` | 13/0, 11/7, 3/8, 4/0, 1/0, 1/0 | `missing-end` e as chamadas das regras do fluxo                                              | não previsto   |
| `C/TimerRules.java`, `C/BoundaryTimeRules.java`, `C/CanonicalDeclarations.java`                                                          | 28/17, 28/16, 24/15            | As regras do tempo sem o texto preso à borda, e o texto canônico do término                  | não previsto   |

Records públicos que o `run` usa e que cresceram, com o construtor anterior mantido: `RunState` (12º componente), `RunStep` (18º) e `RunOpenStep.Times` (5º).

## Arquivos alterados ou criados

- **process-graph** (`packages/process-graph`), criados: `FlowEvent`, `RunStepClocks`, `RunStepTimer`, `RunTermination`; fixture `FlowEventGraphs`; testes `InterpreterTerminateTest`, `InterpreterFlowTimersTest`, `InterpreterFlowEndsTest`, `FlowEventCases`, `EndEventCases`. Alterados: `BoundaryClock`, `Declarations`, `EventDefinition`, `Interpreter`, `NodeTypes`, `ResumeEntry`, `RunCompiler`, `RunEffect`, `RunErrors`, `RunFlow`, `RunMessageEvents`, `RunOpenStep`, `RunOpenSteps`, `RunRefusal`, `RunResume`, `RunSettle`, `RunSignals`, `RunState`, `RunStep`, `RunTimers`, `Semantics`, `TimerCycle`, `README.md`; testes `ConformanceCases`, `DeclarationsTest`, `NodeTypesTest`, `SemanticsTest`, `TimerCycleTest`.
- **process-document** (`packages/process-document`), criado: teste `GraphDocumentFlowEventTest`. Alterados: `DeclarationReader`, `DeclarationWriter`.
- **process-core** (`apps/backend/process/core`), criados: `FlowCatchRules`, teste `FlowCatchRulesTest`. Alterados: `BoundaryRules`, `BoundaryTimeRules`, `CanonicalDeclarations`, `DeclarationRules`, `EventRules`, `FieldRules`, `GraphValidator`, `NodeRules`, `TimerRules`; testes `BoundaryTimeRulesTest`, `EscalationRulesTest`, `EventRulesTest`, `GraphHashTest`, `GraphValidatorTest`, `NodeRulesTest`, `SignalRulesTest`, `SimulationTest`, `TimerRulesTest`.
- **process** (`apps/backend/process`), nenhum criado. Alterados: `SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationOpenStepResponse`, `openapi/openapi.yaml`, `README.md`, `scripts/smoke-local.sh`; testes `RunStateJsonTest`, `ActivityBlocksResourceTest`, `SimulationResourceTest`, `SimulationResponseTest`, `ValidationParityTest`, `VersionsResourceTest`, `node-types.json`, `validation-parity/rule-node-ports-and-operation.json`.
- **Retorno**: este arquivo.- `packages/process-cel`: nada mudou.

## Achados fora do escopo

- Blocos de comentário com mais de 6 linhas que já existiam, em `RunStep`, `RunOpenSteps`, `RunSignals`, `ResumeEntry`, `RunEffect` e `SimulationOpenStepResponse` (o javadoc de `Field`). Não mexi.
- Os dois roteiros do `run` do ponto 6 já estavam errados antes da semântica 6.
- `packages/process-graph/README.md` não tem linha em branco antes de "## Uso". Já era assim.
- As tabelas deste retorno não estão alinhadas como o Biome as deixa: o `pnpm format` as muda.
