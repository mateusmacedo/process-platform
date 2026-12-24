# Retorno: três testes corrigidos e a escuta de sinais na leitura da execução

Worktree ``, sem commit. Nada foi compilado, formatado nem testado (proibido no briefing). Os caminhos abaixo são relativos à worktree.

Abreviações:

- `CORE` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core`
- `CORE_TEST` = `apps/backend/run/core/src/test/java/dev/processplatform/run/core`
- `ENGINE` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`
- `ENGINE_TEST` = `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine`
- `REST` = `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest`
- `PERSISTENCE` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`

## Ações de quem orquestra

1. Rodar o Spotless nos projetos `run-core`, `run`, `run-worker`, `run-persistence` e `process-document`.
2. Regenerar o OpenAPI com `pnpm nx build run` e conferir o diff: `apps/backend/run/openapi/openapi.yaml` foi editado à mão, imitando o gerador. O formato combinado está em `contrato-escuta.md`.
3. Decidir sobre o ADR 0057, fora da minha lista de arquivos (seção "Fora do meu escopo").

## Tarefa 1

### a) `GraphDocumentDeclarationTest`, `declarations.eventDefinitions[0].type`

- **Causa**: o caso usava `"type":"signal"` como tipo inválido, e `signal` passou a ser válido. `packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationReader.java:100-112` aceita `ERROR`, `ESCALATION` e `SIGNAL`. A leitura do sinal tem teste próprio, `GraphDocumentSignalTest`.
- **O que mudou**: só o teste (linhas 203-204), que agora usa `"type":"x"`. A produção está certa.
- **Opções**: trocar por `message` (vira tipo válido numa fatia futura, e o teste envelheceria de novo); trocar por `x` (escolhida: nunca será tipo); recusar `signal` na produção (quebraria a issue #181).

### b) `ProcessRunErrorsTest.theUncertainEffectIsRegisteredAsFailureOnlyWhenOffered`

- **Causa**: o teste esperava a ordem invertida. `CORE/domain/model/Incident.java:40-41` declara `CONFIRM, RETRY`, igual à `origin/main` (linhas 36-37 do mesmo arquivo), e `allowedResolutions` (160-170) acrescenta `FAIL` no fim.
- **Outras provas da ordem**: `CORE_TEST/domain/model/ProcessRunActivitiesTest.java:118` e `apps/backend/run/src/test/java/dev/processplatform/run/adapters/in/rest/RunIncidentsResourceTest.java:211` e `233`.
- **O que mudou**: só o teste (linhas 128-130): `[CONFIRM, RETRY, FAIL]` e, sem a oferta, `[CONFIRM, RETRY]`.
- **Opção descartada**: inverter a produção, que mudaria a ordem que a API já devolve.

### c) `ProjectRunEffectsTest.savesTheListeningOfTheRunEvenWithoutFacts`

- **Causa**: `ProjectRunEffects` gravava a escuta sem fatos por um desvio próprio, mas o contrato da porta `Runs` dizia que a mudança nunca chega vazia, e o `InMemoryRuns` cobrava isso só pelos fatos.
- **Adaptador real**: já gravava certo. `DynamoRuns.save` (`PERSISTENCE/DynamoRuns.java:134-151`) monta a execução e as inscrições sem depender dos fatos, e `CommandRecords.records` (`PERSISTENCE/CommandRecords.java:106-131`) aceita a lista vazia. Faltava o teste.

| Opção                                                 | Ganha                                               | Perde                                                                  |
| ----------------------------------------------------- | --------------------------------------------------- | ---------------------------------------------------------------------- |
| 1. O `InMemoryRuns` aceita qualquer mudança sem fatos | Menor mudança                                       | Deixa de pegar gravação à toa                                          |
| 2. Criar um fato para a escuta                        | A mudança nunca é vazia                             | A escuta iria para a linha do tempo e a outbox sem ser fato de negócio |
| 3. Manter o desvio e repetir a regra no substituto    | Não mexe na porta                                   | A mesma regra em dois lugares                                          |
| **4. Um predicado no contrato da porta (escolhida)**  | Uma regra só, usada pela gravação e pelo substituto | Um método estático a mais na porta                                     |

- **O que mudou**:
  - `Runs.hasSomethingToSave(change)` (`CORE/domain/port/out/Runs.java:49`): há fatos ou a escuta mudou;
  - `RunWrites.save` (`CORE/application/service/RunWrites.java:37`) o usa;
  - `ProjectRunEffects` perdeu o desvio e chama `RunWrites.save` (linha 63);
  - `InMemoryRuns.begin` (linha 222) recusa pela mesma regra.
- **Por que na porta**: o substituto também é usado nos testes do Quarkus de `apps/backend/run`, onde um método de pacote pode falhar entre classloaders (hipótese, não conferida).
- **Provas**:
  - `ProjectRunEffectsTest.theSameListeningWritesNothing` e `theInMemoryRunsRefuseAChangeWithNothingToSave`;
  - `SignalSubscriptionsPersistenceTest.savesTheListeningWithoutFactsInTheTransactionOfTheRun`, sobre o `DynamoRuns` com o cliente do SDK simulado, o nível dos testes da lib: a transação leva a execução, as duas inscrições e o recibo, sem outbox nem linha do tempo.
- `InterpreterWorkflow.java` **não mudou**.

## Tarefa 2: `signalSubscriptions`

O contrato está em `scratchpad/contrato-escuta.md` e não mudou desde a gravação.

- **Campo**: lista em `RunResponse`, depois de `activations` (`REST/RunResponse.java:49`), com um item por escuta: `activationId`, `step`, `stepName`, `signalName` (`null` é qualquer sinal) e `exception` (`null` é a espera da própria etapa; com objeto, a borda, com `id`, `name` e `interrupting`).
- **Onde sai**: em toda resposta que traz a execução: `GET .../runs/{runId}`, as listas e as respostas das intervenções.
- **Sem escuta**: `[]`, nunca nulo. Vale para execução antiga, encerrada ou que não escuta sinal.

### Como funciona

1. O interpretador continua decidindo quem escuta (`RunSubscriptions`), e o workflow emite o mesmo efeito (`ENGINE/InterpreterWorkflow.java:2499`).
2. Na projeção, `SignalOrigins.describedIn` (arquivo novo, `ENGINE/SignalOrigins.java:39`, chamado em `RunActivityCalls.java:90`) cruza cada inscrição com o plano da versão e diz se ela é da espera ou de qual borda.
3. O agregado guarda `SignalListener` (arquivo novo): a inscrição, o nome da etapa e a borda.
4. `SignalListening` grava e apaga por inscrição (ficha e sinal), então a espera e a borda no mesmo sinal dividem um item só na tabela. `changed()` compara quem escuta.
5. `RunParts.signals` (`PERSISTENCE/RunParts.java:176` e `187`) leva e lê `stepName` e `exception` no item da execução. Os itens de inscrição não mudaram.

### Decisões

| Questão                 | Escolhida                                         | Alternativa e motivo da recusa                                                                                                                                      |
| ----------------------- | ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Onde cruzar com o plano | Na escrita, no worker, que já tem o plano         | Na leitura: a API chamaria o `process` a cada `GET` e pediria a permissão de ler a versão a quem só lê execuções                                                    |
| Onde pôr o campo        | Na execução                                       | Dentro de cada ativação, como o briefing pedia: o subprocesso embutido com borda escuta, mas não aparece em `activations`, e a escuta dele se perderia              |
| Nome da borda           | `exception`                                       | `boundary`: a API já chama a borda de `exception`                                                                                                                   |
| Marca de qualquer sinal | `signalName: null`                                | Um campo booleano a mais, que poderia contradizer o nome                                                                                                            |
| Modelo no núcleo        | `SignalListener` separado de `SignalSubscription` | Pôr nome e borda na `SignalSubscription` (fiz assim primeiro e troquei): misturava a inscrição com quem escuta e mudava o JSON do histórico `signal-broadcast.json` |
| Efeito projetado        | Tipo novo, `signal-listeners`                     | Mudar o `signal-subscriptions`: o `RecordedHistoriesReplayTest` exige o JSON antigo idêntico                                                                        |

A segunda linha é um **desvio do briefing** ("por ativação aberta"): cada item leva o `activationId`, e o painel deve indexar por `step`.

## Testes

- **Novos**:
  - `ENGINE_TEST/SignalOriginsTest.java`: 7 casos (espera, bordas, qualquer sinal, inscrição dividida, ordem, subprocesso embutido e os demais efeitos);
  - `EngineActivitiesTest.projectsWhoListensToEachSignal`;
  - `ProcessRunSignalEventsTest`: 3 casos da escuta e da inscrição dividida;
  - `ProjectRunEffectsTest`: 2 casos, citados no item c;
  - `SignalSubscriptionsPersistenceTest`: 3 casos (item único da inscrição dividida, gravação sem fatos e execução sem escuta);
  - `RunsResourceTest.java:244-301`: 4 casos (espera, bordas que interrompem ou não com qualquer sinal, subprocesso embutido e lista vazia).
- **Ajustados pelo tipo novo**: `InterpreterWorkflowSignalEventsTest`, `EngineActivitiesTest.projectsTheSignalsAndTheirListening` e os casos que já existiam em `ProcessRunSignalEventsTest`, `ProjectRunEffectsTest` e `SignalSubscriptionsPersistenceTest`.

## Arquivos alterados

- **`run-core`**: `Runs`, `RunWrites`, `ProjectRunEffects`, `Change`, `InterpreterEffect` (o efeito `SignalSubscriptions` virou `SignalListeners`), `ProcessRun`, `SignalListening`, `SignalListener` (novo), `InMemoryRuns`, `ProcessRunErrorsTest`, `ProcessRunSignalEventsTest` e `ProjectRunEffectsTest`.
- **`run`**: `RunResponse`, `RunsResourceTest`, `openapi/openapi.yaml` e `README.md` (linhas 15 e 60).
- **`run-worker`**: `SignalOrigins` (novo), `RunActivityCalls`, `EffectView`, `EffectViews`, `EffectTranslation`, `SignalOriginsTest` (novo), `EngineActivitiesTest`, `InterpreterWorkflowSignalEventsTest` e `README.md` (linha 66).
- **`run-persistence`**: `RunParts` e `SignalSubscriptionsPersistenceTest`.
- **`process-document`**: `GraphDocumentDeclarationTest`.

## O que não foi conferido

- Compilação, testes, Spotless e cobertura. Conferi só por script de texto que não há import faltando nem sobrando e que as linhas novas cabem em 80 colunas, fora os imports.
- O OpenAPI gerado contra o que escrevi à mão.
- A passagem do campo pelo BFF: a busca por `activations` em `apps/backend/backoffice-bff` não achou nada, mas não li o código da ponte.
- **Execução gravada por uma versão anterior desta branch**: o item `signals` sem `stepName` não é lido (`SignalListener` recusa o nome nulo), e o `GET` dela falharia. Não tratei porque esse formato nunca chegou à `main`. Se esta branch já foi implantada no Floci, as execuções dela que escutavam sinal precisam ser descartadas.
- `signal-broadcast.json` continua com a forma antiga da projeção e deve seguir passando. O histórico só passa a cobrir o `signal-listeners` se for regravado com `RECORD_HISTORIES` (`apps/backend/run/worker/README.md:93-108`).

## Fora do meu escopo

- `docs/adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:56` descreve as inscrições e não diz que a execução guarda quem escuta nem que a API o mostra. Sugiro acrescentar.
- A fixture do painel `incident-resolution-activity.spec.tsx:187` usa `['retry','confirm','fail']`, e a API devolve `confirm, retry, fail`.
