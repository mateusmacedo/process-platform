# Retorno: núcleo do temporizador de borda cíclico (`ciclo-nucleo`, issue #191)

Situação: FINAL

Sem bloqueios. Base: `9c3c3bb5`, com as mudanças sem commit na worktree `agent-a5bb7d42a63d8dea7`. **Nada foi compilado, formatado nem testado**: o pedido proíbe build e teste aqui.

Siglas de caminho: `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`; `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`; `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`; `W` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `R` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model`; `P` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`. As linhas marcadas com **[borda-execucao]** são da worktree daquele agente, lidas em 25/12, e podem ter mudado.

## 1. O que foi feito, por item do pedido

| Item                                 | Onde                                                                                                                                                                                                                  | Estado                                |
| ------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------- |
| 0. Borda que a pessoa registra (E15) | `G/RunBoundaries.java:23-66`, `G/RunStep.java:624`, `G/RunOpenSteps.java:92-102`                                                                                                                                      | Escrito, com testes                   |
| 1. `TimerCycle`                      | `G/TimerCycle.java`                                                                                                                                                                                                   | Escrito, com testes                   |
| 2. `timeCycle` na definição          | `G/EventDefinition.java:182`, `G/BoundaryClock.java`; o documento já lia e gravava o campo (`packages/process-document/.../TimerDefinitionJson.java:36,48`) e o hash já o levava (`C/CanonicalDeclarations.java:109`) | Escrito, com testes                   |
| 3. Validação                         | `C/TimerRules.java:51-61`, `C/BoundaryTimeRules.java:86-92`                                                                                                                                                           | Escrito, com testes                   |
| 4. Interpretador                     | `G/RunClocks.java:56`, `G/RunBoundaries.java:79`, `G/RunTimer.java:89`                                                                                                                                                | Escrito, com testes                   |
| 5. Estado levado pelo recomeço       | `G/RunState.java:111`, `G/ResumeEntry.java:45`                                                                                                                                                                        | Escrito, com ida e volta em JSON      |
| 6. Simulação                         | `A/SimulationEffectResponse.java:458,482`, `A/SimulationOpenStepResponse.java:66`                                                                                                                                     | Escrito, com testes                   |
| 7. API do `process`                  | `apps/backend/process/openapi/openapi.yaml`                                                                                                                                                                           | Editado à mão, na forma do vizinho    |
| 8. Conformidade                      | `BoundaryCycleCases.java`                                                                                                                                                                                             | 4 casos em 11:11-106 e 1 em 11:11-103 |

## 2. A pessoa e a borda (E15)

### O que a pessoa aciona, por tipo de borda

| Borda                                         | Semântica 4                | Semântica 5            |
| --------------------------------------------- | -------------------------- | ---------------------- |
| Sem definição (erro genérico)                 | Aciona                     | Aciona                 |
| Erro com definição                            | Recusa `thrown-only`       | **Aciona**             |
| Escalação com definição, interrompendo ou não | Recusa `thrown-only`       | **Aciona**             |
| Sinal                                         | Recusa `thrown-only`       | Recusa `thrown-only`   |
| Mensagem                                      | Recusa `thrown-only`       | Recusa `thrown-only`   |
| Tempo                                         | Aciona (é como ela vencia) | Recusa `by-clock-only` |

- **A regra é da borda, e não da atividade** (`G/RunStep.java:624`): vale também para o subprocesso e a tarefa automatizada, como já valia para a borda sem definição.
- **O que a pessoa escreveu**: chega em `RunEvent.Raise(step, token, exception, note)` (`G/RunEvent.java:52`) e passa por `RunActions.cleanText` (`G/RunActions.java:264`).
- **Saídas de dados** (`G/RunBoundaries.java:56`): `code` e `name` vêm da declaração e `message` é a justificativa. Só entram os campos que a estrutura declara. O campo de outro tipo não é guardado, sai um `NodeProblem` ("Dados do erro não capturados." ou "Dados da escalação não capturados.") e o caminho abre assim mesmo.
- **Origem**: `ExceptionRaised.origin` = `PERSON` (`G/RunEffect.java:84`).
- **Oferta**: `RunOpenStep.exceptions` já inclui essas bordas. O `run` lê a oferta dali (`W/EffectViews.java:292`), então ela muda sem código novo no `run`.
- **Sinal e mensagem**: a recusa usa o mesmo código, com texto próprio: "Este evento de borda só dispara quando o sinal ou a mensagem dele chega." (`G/RunRefusal.java:56`). O texto da semântica 4 não mudou.

## 3. Decisões

Todas são do agente, pelo caminho recomendado. As do desenho (E09 a E28, em `plans/backend/13-partes/02-eventos-de-borda.md:167-359`) foram seguidas na opção A.

1. **Onde fica a origem da pessoa.** Opções: (A) campo `ResolvedBy origin` no fim de `ExceptionRaised`; (B) valor novo em `ErrorOrigin`; (C) efeito novo. **Escolhida: A.** B quebraria a tradução por valor do `run` (`EffectTranslation.java:132-151`), e C criaria dois efeitos para o mesmo fato. O campo falta (`null`) em todo acionamento da semântica 4, porque nela o prazo da borda e a pessoa chegam pelo mesmo caminho (`G/RunActions.java:235`).
2. **Mais de uma definição na borda.** Opções: (A) vale a primeira; (B) a pessoa escolhe a definição. **Escolhida: A.** O `Raise` só diz a borda, e a borda com vários gatilhos é de outra fatia (B7). A borda que mistura erro com sinal ou mensagem não é oferecida.
3. **O número depois do `R`.** Opções: (A) total de ocorrências; (B) repetições além da primeira. **Escolhida: A.** É a leitura da documentação do Camunda para `R3/PT10H` e a do exemplo do ISO 8601 "R5/2008-03-01T13:00:00Z/P1Y2M10DT2H30M", "repeat five times" (lido na Wikipédia, e não na norma). Contra: a documentação do Camunda 7 tem também um exemplo em que `R4/início/PT5M` dá 5 disparos. `R0` é recusado, e `R-1` fica fora da forma: "sem fim" se escreve `R/`.
4. **De onde a ocorrência conta.** Opções: (A) do começo da contagem, `começo + n × intervalo`; (B) do vencimento previsto da anterior; (C) do instante do disparo. **Escolhida: A.** C acumula atraso, o que o pedido proíbe. B encolhe o mês: 31/01, 28/02, 28/03. Com A: 31/01, 28/02, 31/03.
5. **Como o interpretador sabe o começo, sem ler a hora.** Opções: (A) quem executa grava o começo no estado com `RunState.clocksStartedAt(now)`; (B) instante opcional no `DeadlineReached`; (C) o ciclo fora do estado, só no workflow. **Escolhida: A.** O item 5 exige que o estado baste sozinho no recomeço do histórico, e B só diria o instante depois do primeiro disparo. Sem a chamada nada quebra: cada ocorrência conta de quando armou, e acumula a latência do worker.
6. **Worker parado por várias ocorrências.** Opções: (A) disparam todas, em ordem, com o número e o instante previsto de cada uma; (B) dispara uma só, atrasada, e pula para a próxima futura. **Escolhida: A**, coerente com a D09 do Início por tempo (`plans/backend/13-partes/03-inicio-por-evento.md:165`) e com a especificação: a borda que não interrompe responde a cada ocorrência (13.4.3). Custo: rajada. Um ciclo de 1 minuto com o worker parado por 8 horas abre 480 caminhos na volta, e uma pausa longa enche o portão do mesmo jeito, porque o relógio corre na pausa (E09). As automações do `board` fazem o contrário e pulam o que passou (`AutomationTrigger.java:62`).
7. **Migração no meio do ciclo.** Opções: (A) `BoundaryDue.cycle` leva o relógio que corria (ciclo, ocorrência e começo); (B) só o instante, e o ciclo da versão nova recomeça. **Escolhida: A**, pela E28. Sem `cycle`, a borda dispara uma vez em `dueAt`. O ciclo desenhado na versão nova vale a partir da próxima ativação.
8. **Ciclo todo no passado.** Opções: (A) vence no começo, uma vez; (B) não arma; (C) vira problema. **Escolhida: A**, como a data que já passou (E11) e como a D12 da parte 4.
9. **Ordem dos efeitos.** Opções: (A) o `BoundaryTimerArmed` da ocorrência seguinte sai depois do `BoundaryTriggered`; (B) antes. **Escolhida: A.** Com B, quem executa apagaria o relógio novo, porque a chave é a mesma. Está escrito como `INVARIANT` em `G/RunEffect.java:395`.
10. **Ciclo na borda que interrompe.** Opções: (A) aviso; (B) recusa. **Escolhida: A**, porque a E12 define o comportamento e o desenho é válido.
11. **Fuso.** Opções: (A) o `TimerCycle` já recebe o fuso, e a borda usa UTC até a definição ter o campo; (B) criar o campo agora. **Escolhida: A**: o campo é da D07 (parte 3). Quando ele existir, precisa ir também no `RunTimer`.
12. **Simulação sem relógio.** Opções: (A) contar só pelo número de repetições; (B) pedir um instante a quem simula. **Escolhida: A**, porque a simulação não tem hora. O fim escrito no ciclo não encerra nada nela: `R/P1D/2026-12-31T18:00` segue até quem simula parar.
13. **Reuso.** O repositório tem um cálculo parecido, o `nextFireAfter` das automações do `board` (`AutomationTrigger.java:62`). Opções: (A) `TimerCycle` novo, só com `java.time` e o leitor que já existia (`IsoTime`); (B) levar o do `board` para uma lib comum. **Escolhida: A.** O do `board` anda em segundos fixos, sem mês nem ano, sem número de ocorrências e pulando as perdidas; dele só caberia uma divisão. O `Schedule.java` só valida.

### Quem mais usa o `TimerCycle`

- **Borda**: `next(começo da ativação, n)`, com `n` = ocorrências que já houve.
- **Início por tempo** (parte 3, D07 e F2): `next(começo da inscrição, última)`, com o fuso da definição.
- **Temporizador do fluxo** (parte 4, I4 e D12): `next(chegada, 0)`, uma vez; vazio quer dizer "ciclo esgotado", e quem chama dispara em seguida.

## 4. Requisitos

- **10:10-235** (data, duração ou ciclo dispara a borda): grafo, documento, validação, interpretador, simulação e API do `process` prontos para o ciclo. Falta, na execução: gravar o começo, recomeçar o histórico e projetar o número. Falta, no painel: escrever o ciclo e mostrar a ocorrência.
- **11:11-106** (sem interromper, a cada ocorrência a atividade continua e sai uma ficha em paralelo): quatro casos novos em `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/BoundaryCycleCases.java`. Falta a prova com o Temporal.
- **11:11-103** (interromper): um caso novo, "O ciclo na borda que interrompe só tem a primeira ocorrência". Fica fora do 11:11-106 porque é a regra oposta.

## 5. Contratos para a execução e para o painel

### Records que cresceram (todos com o construtor anterior mantido)

| Record                        | Campo novo, no fim                                        | O que ler                                  |
| ----------------------------- | --------------------------------------------------------- | ------------------------------------------ |
| `RunEffect.ExceptionRaised`   | `ResolvedBy origin`                                       | `PERSON`, ou `null`                        |
| `RunEffect.BoundaryTriggered` | `Integer occurrence`                                      | Número da ocorrência; `null` sem ciclo     |
| `RunTimer`                    | `String timeCycle, Integer occurrence, Instant startedAt` | `dueAt(now)` já resolve os três tempos     |
| `ResumeEntry.BoundaryDue`     | `RunTimer cycle`                                          | O relógio que corria na execução anterior  |
| `RunStep.Catch`               | `String name`                                             | Nome da declaração de erro ou de escalação |
| `BoundaryClock`               | `String timeCycle`                                        | Interno do compilador                      |

Nenhum efeito, evento ou tipo de definição novo entrou: **nenhum `switch` precisa de caso novo para compilar**. A busca não achou desestruturação desses records fora de `A/SimulationEffectResponse.java`, já ajustado.

### O que o workflow precisa fazer

1. **Gravar o começo**, no único ponto que adota o passo, `W/InterpreterWorkflow.java:1766` **[borda-execucao]**: `state = accepted.state().clocksStartedAt(now)`, com o **mesmo** instante que `BoundaryClocks.follow` usa para armar. É uma função pura, não gera comando no histórico e, para a data e a duração, dá o mesmo vencimento de hoje.
2. **Rearmar**: nada novo. O `BoundaryTimerArmed` da ocorrência seguinte chega depois do `BoundaryTriggered`, e `BoundaryClocks.arm` já calcula com `one.timer().dueAt(now)`. O vencimento pode já ter passado; nesse caso a borda dispara em seguida. A linha `INFO` "Tempo da borda já passado ao armar" sairia uma vez por ocorrência atrasada: no ciclo, avalie juntar numa só.
3. **Número no fato e na projeção** **[borda-execucao]**: `W/EffectView.java:401`, `W/BoundaryClocks.java:247`, `W/BoundaryTranslation.java:46`, `R/InterpreterEffect.java:578`, `R/ProcessRun.java:1569` (desestrutura o record), `R/RunFact.java:402`, `P/BoundaryBodies.java:25` e o contrato da linha do tempo em `packages/contracts`.
4. **Borda armada na projeção** **[borda-execucao]**: `W/EffectView.java:391` e `R/ArmedBoundary.java:17` só levam `dueAt`. Para a migração, precisam levar também `timeCycle`, `occurrence` e `startedAt`.
5. **Migração** **[borda-execucao]**: `R/MigrationBoundaryDues.java:37` e `P/MigrationVerdicts.java:139` montam o `BoundaryDue` com dois campos. No ciclo, passam o terceiro: `new RunTimer(null, null, timeCycle, occurrence, startedAt)`. Sem ele, a borda migrada dispara uma vez só e o ciclo se perde **sem erro**. O ciclo que já acabou não está na projeção e segue como hoje: `dueAt` nulo, não arma.
6. **Recomeço do histórico**: o `RunState` basta para os relógios. Na continuação, reconstrua o mapa com `timer.dueAt(now)` de cada item de `state.boundaryTimers()`; com `startedAt` gravado, `now` não muda o resultado. O estado não guarda o instante em que a ocorrência atual armou, que hoje vai no fato: leve-o à parte ou use o começo da contagem. Ponto seguro: sem filha, atividade nem atualização em andamento, e sem disparo ainda por projetar (`BoundaryClocks.fired`).
7. **Incidente**: perto do teto do histórico (51.200 eventos ou 50 MB, E13) e sem ponto seguro, abrir incidente. O núcleo não sabe do teto.
8. **Pausa**: o relógio corre e as ocorrências disparam; o que elas abrem fica no portão (E09).
9. **Compatibilidade do JSON**: o código novo lê o estado antigo (`RunStateJsonTest`, ainda não rodado). O worker antigo **não** lê o estado novo, porque o conversor padrão do Temporal recusa campo desconhecido (configuração lida no `temporal-sdk-1.42.0.jar`). Com `PINNED`, a continuação fica no mesmo build ([ADR 0049](../../../../docs/adr/0049-migracao-de-execucoes-entre-versoes.md)), e isso não aparece.

### Trechos do `run` a completar

Nenhum quebra a compilação; sem eles, a informação se perde em silêncio. Linhas da minha base.

- `W/InterpreterWorkflow.java:1961` (`viewsOf`): não tem caso para `ExceptionRaised`, então a origem da pessoa não chega à linha do tempo por ali. Se a decisão da etapa fechada já a mostra: não conferido.
- `W/InterpreterWorkflow.java:2641`: já trata `ExceptionRaised`; nada a mudar.
- `R/RunMigrationAnalyzer.java:257` (`entryFor`): monta a `ResumeEntry` sem as bordas; o agente da execução já criou o `MigrationBoundaryDues`.

### Observabilidade

O núcleo não registra log. Quem executa grava um fato por ocorrência, com o número; mede o atraso de cada disparo no `TimerFireDelay`; registra a continuação em `INFO` e o incidente em `WARN`. O ciclo pede um histórico próprio nas duas listas de replay (`boundary-cycles.json`).

### JSON da definição

```json
{ "id": "aviso", "type": "timer", "timeCycle": "R3/PT1H" }
```

Um só entre `timeDate`, `timeDuration` e `timeCycle`, literal ou expressão. Formas aceitas: `R/PT1H`, `R5/P1D`, `R/2026-01-05T09:00/P7D`, `R3/P1D/2026-01-31T18:00` e início com fim. O número vai de 1 a 999999.

### Códigos de validação (campo `eventDefinitions`)

| Código                                         | Nível         | Texto                                                                                                                        |
| ---------------------------------------------- | ------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| `timer-without-time` (texto novo)              | erro          | indique a data, a duração ou a repetição do evento de tempo                                                                  |
| `timer-cycle-without-repetition`               | erro          | a repetição precisa acontecer ao menos uma vez; o número depois do R é o total de ocorrências                                |
| `timer-cycle-too-short`                        | erro          | o intervalo da repetição precisa ser de pelo menos 1 minuto                                                                  |
| `timer-cycle-interrupting`                     | aviso         | a borda interrompe a atividade, e só a primeira ocorrência da repetição vale; para repetir, use uma borda que não interrompe |
| `timer-not-iso` (agora também na repetição)    | erro          | a repetição precisa estar em ISO 8601, como R3/PT1H ou R/P1D                                                                 |
| `timer-expression` (agora também na repetição) | erro ou aviso | o texto que já existia, com "a repetição"                                                                                    |
| `timer-cycle-unsupported`                      | **removido**  |                                                                                                                              |

A expressão que não é constante só é conferida ao armar. Resultado que não serve não arma o relógio, a atividade segue e sai o `NodeProblem` `timer-not-evaluated`, com o motivo: "A expressão precisa resultar em repetição em ISO 8601.", "A repetição precisa acontecer ao menos uma vez." ou "O intervalo da repetição precisa ser de pelo menos 1 minuto.".

### O que a tela precisa fazer

- **Editor**: "Repetição" como terceira opção do tempo, com intervalo, número de vezes (vazio = sem fim), início e fim; a opção de expressão continua. Dizer que o número é o total de ocorrências.
- **Tarefa**: a lista de exceções passa a trazer a borda de erro e a de escalação com definição; a justificativa é opcional.
- **Simulação**: `boundaryTimers[].timeCycle` e `.occurrence`; cada `deadline` passa uma ocorrência; `boundary-triggered.occurrence` diz qual foi; `exception-raised.origin` vem `person` ou `null`.
- **Linha do tempo**: "ocorrência N", depois que a execução projetar o número.

## 6. Encaixe com a outra sessão

- `RunCollections` não foi tocado. No `RunCompiler`, uma linha em cada uma das duas criações de `Catch` (`:251` e `:276`). No `RunEffect`, só os campos acima.
- Nenhum nome reservado foi usado. `RunSettle.arrive`, `RunActions.reopen` e `RunActions.complete` não mudaram.
- Não percorri `edges()` em lugar nenhum: nada a adaptar ao `DataObjects.flowOf`.

## 7. Textos prontos para os ADRs

### ADR 0060

Trocar o item "O que se escreve":

> - **O que se escreve**: uma data (`timeDate`), uma duração (`timeDuration`) ou uma repetição (`timeCycle`) em ISO 8601, literal ou por expressão que resulta em ISO 8601. Data sem fuso vale em UTC, e meses e anos contam no calendário em UTC.

Acrescentar, depois de "Data que já passou":

> - **Repetição**: o ciclo do ISO 8601 (`R/PT1H`, `R5/P1D`), com início ou fim opcionais. O número depois do `R` é o total de ocorrências; sem ele, o ciclo só acaba com a atividade. O menor intervalo é de 1 minuto. A borda que não interrompe dispara a cada ocorrência, e a que interrompe, só na primeira: a publicação avisa.
> - **Atraso**: cada ocorrência conta do começo da contagem, e não do disparo anterior. As que venceram com o worker parado disparam todas, em ordem, cada uma com o seu número.

Acrescentar, depois do parágrafo "O interpretador não lê a hora":

> **O histórico longo recomeça.** Um ciclo sem fim passaria do teto do histórico do Temporal. O workflow recomeça o histórico num ponto seguro e leva o estado do interpretador, que guarda a ocorrência esperada e o começo da contagem de cada relógio: o vencimento sai do estado, e nada recomeça ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)).

Acrescentar às alternativas:

> - **Disparar só uma das ocorrências atrasadas**: esconderia as outras de quem conta com elas; o custo é a rajada na volta do worker.
> - **Contar cada ocorrência a partir da anterior**: o atraso se acumularia, e o dia 31 viraria 28 para sempre.

Trocar, em "A publicação confere", "a definição de tempo sem data nem duração ou fora do ISO 8601" por "a definição de tempo sem data, duração nem repetição, fora do ISO 8601, com repetição que nunca acontece ou com intervalo menor que 1 minuto".

### ADR 0057, linha 43

O arquivo **já traz** a frase da semântica 5, e nada precisa mudar. Se for reescrita, o texto é:

> Na semântica 5, a pessoa também registra a borda de erro e a de escalação com definição, e as saídas de dados recebem o código, o nome da declaração e a justificativa dela; a de sinal e a de mensagem continuam só do gatilho ([ADR 0060](./0060-eventos-de-borda.md)).

### ADR 0029, em "Decisão"

Descreve o que a execução ainda vai construir: só entra junto com ela.

> - **Histórico longo**: o Temporal limita o histórico de uma execução a 51.200 eventos ou 50 MB. Perto disso, o workflow recomeça o histórico com `continueAsNew` e leva o estado do interpretador em JSON. Ele só recomeça num ponto seguro: sem execução filha, atividade nem pedido em andamento. Para a plataforma, a execução é a mesma. Com `PINNED`, a continuação fica na versão do worker em que a execução começou. Sem ponto seguro perto do teto, abre um incidente.

## 8. O que não foi compilado, testado nem conferido

- Compilação, Spotless e todos os testes, novos e antigos. O Spotless deve reformatar trechos: conferi as 80 colunas, e não as quebras de linha.
- `openapi.yaml`: o build o regenera; a ordem dos campos pode mudar.
- Cobertura acima de 90%: os testes foram escritos para isso, mas ela não foi medida.
- A ida e volta do `RunState` usa um mapeador que **repete** a configuração do conversor do Temporal, e não o conversor em si, porque o `process` não depende dele. A prova com o conversor real cabe no `run-worker`, ao lado do `CorrelationPayloadsTest`.
- Configuração própria do conversor no worker: não achei nenhuma na busca.

## 9. Arquivos por projeto

- **`process-graph`**, produção (`G/`): `TimerCycle` (novo), `BoundaryClock`, `EventDefinition`, `IsoTime`, `ResumeEntry`, `RunBoundaries`, `RunBoundaryTimer`, `RunClocks`, `RunCompiler`, `RunEffect`, `RunErrors`, `RunEscalations`, `RunOpenSteps`, `RunRefusal`, `RunState`, `RunStep`, `RunTimer`, `RunTimers`; e o `README.md`.
- **`process-graph`**, testes: `TimerCycleTest`, `RunTimerTest`, `InterpreterBoundaryCyclesTest`, `InterpreterPersonBoundariesTest` e `conformance/BoundaryCycleCases` (novos); `InterpreterErrorsTest`, `InterpreterEscalationsTest`, `InterpreterMessageEventsTest` e `conformance/ConformanceCases`; fixtures `BoundaryGraphs` e `RunDriver`.
- **`process-document`**: só o teste `GraphDocumentTimerTest`.
- **`process-core`**: `TimerRules`, `BoundaryTimeRules`; testes `TimerRulesTest`, `BoundaryTimeRulesTest`, `SimulationTest`.
- **`process`**: `SimulationEffectResponse`, `SimulationOpenStepResponse`, `openapi/openapi.yaml`, `README.md`; testes `RunStateJsonTest` (novo), `SimulationResponseTest`, `SimulationResourceTest`.
- `process-cel`: nada.

### Testes antigos que mudaram, e por quê

- `InterpreterErrorsTest` e `InterpreterEscalationsTest`: esperavam a recusa da borda com definição na semântica corrente, o que a E15 mudou. Passam a provar a semântica 4.
- `InterpreterMessageEventsTest`: espera o texto novo da recusa; o código é o mesmo.
- `TimerRulesTest`: o ciclo deixa de ser recusado, e o texto de `timer-without-time` cita a repetição.
