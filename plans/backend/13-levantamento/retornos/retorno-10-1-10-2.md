# Retorno das fatias 10.2 e 10.1 (issue #165)

Situação: **código e testes escritos; nada compilado, formatado nem testado** (o pedido proíbe). Para fechar as duas fatias faltam três coisas que não posso fazer da minha lista:

1. **Aplicar o patch da seção "Fora da lista"** (12 arquivos do painel e do e2e). Sem ele, a tela não mostra "Item 3 de 12", o e2e novo falha e o `block-properties-for-each.spec.tsx` quebra. `git apply --check` passou depois das suas edições no `run-step-states.ts`.
2. **Gravar o histórico `projection-batches.json`** e pô-lo nas listas de replay (comando e trecho abaixo).
3. **Validar**: Spotless, compilação, testes, Biome, `typecheck`, e2e e a conferência no Floci.

## Requisito e prova

| Item do pedido                                                     | Onde está                                                           | Teste que prova                                                                                                                                   |
| ------------------------------------------------------------------ | ------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| Teto de 1 a 100 no "Para cada"; vazio vale um por vez              | `ConcurrentItems.MAX`, `FieldRules`, `model/fields.ts`              | `InterpreterForEachTest.opensAHundredItemsAtOnceAndOneByOneAboveTheLimit`, `FieldRulesTest.asksAForEachForAWholeLimitFromOneToAHundred`           |
| 08:08-111, 08:08-145 e 08:08-245 na suíte                          | `RepetitionCases`, no fim de `MultiInstanceCases.all()`             | `opensAllAtOnceOrOneAtATime`, `readsTheAttributesOfTheWholeAndOfEachInstance`, `opensAHundredInstancesInTheSameStep`                              |
| Raiz `repeticao` com os cinco dados                                | `RepetitionScope`, `ExpressionEngine.Scope`, `CelExpressionEngine`  | `RepetitionScopeTest`, `ExpressionScopeTest`, `CelExpressionEngineTest` (4 novos)                                                                 |
| Fora do bloco que repete, a validação aponta                       | `DataContext`, `ExpressionFinding`                                  | `RepetitionDataTest`                                                                                                                              |
| Lotes de até 30 fatos e 2 MB, causa única e repetível              | `ProjectionBatches`                                                 | `ProjectionBatchesTest` (8)                                                                                                                       |
| Marcador só quando o passo passa de um lote; log só com mais de um | `ProjectionBatches`, `RunActivityCalls.project`                     | `InterpreterWorkflowBatchesTest`: `theStepThatFitsLeavesNeitherALineNorTheMarker`, `openingAndCancellingAHundredItemsLeaveInBatchesWithALineEach` |
| Ações de cada transação, abrindo e cancelando 100                  | `EngineActivities` e `DynamoRuns` reais sobre uma tabela em memória | `everyTransactionOfAHundredItemsFitsAndARepeatedBatchWritesNothing` (cada lote vai duas vezes, e a repetição não grava)                           |
| Encerramento com 100 incidentes                                    | `FittedWrites`, `CommandRecords.commit`                             | `FittedWritesTest` (7)                                                                                                                            |
| Replay do histórico novo                                           | nenhum arquivo: o teste refaz o próprio histórico em memória        | `theHistoryWithBatchesReplaysWithoutNonDeterminism`                                                                                               |
| Replay dos históricos antigos                                      | não mudei nada neles                                                | `RecordedHistoriesReplayTest`, **a rodar**                                                                                                        |
| Dados da repetição no valor inicial                                | `form-builder/repetition-data.tsx`                                  | `repetition-data.spec.tsx`                                                                                                                        |
| "Item 3 de 12" com ativos, concluídos e total                      | `viewer/run-step-items.tsx` **e o patch**                           | `run-step-items.spec.tsx`; e2e "abre doze itens ao mesmo tempo..."                                                                                |

**Lista com mais de 100 itens.** A regra existente já impede: a fonte só pode ser campo de lista de uma etapa anterior (`DataRules.sourceIssues`), e `RunFieldValues.readList` recusa a resposta com mais de `StepField.MAX_ITEMS` (100). No valor inicial, a lista maior deixa o campo em branco (`RunOpenSteps`). Sinal, mensagem e saída de atividade não trazem lista (`PayloadValues.fit`, `OfferedStep.listKeys`). O `RunCollections.itemsOf` não confere o tamanho, porque a lista não chega lá maior que isso.

## Arquivos por projeto

- **process-graph** (`packages/process-graph/src`)
  - Alterados: `ConcurrentItems.java`, `ExpressionEngine.java`, `RunOpenSteps.java`, `ScriptedExpressions.java` (testFixtures), `MultiInstanceCases.java`, `InterpreterForEachTest.java`, `ExpressionScopeTest.java`.
  - Novos: `RepetitionScope.java`, `RepetitionCases.java`, `RepetitionScopeTest.java`.
- **process-cel**: `CelExpressionEngine.java`, `CelExpressionEngineTest.java`.
- **process-core**: alterados `DataContext.java`, `DataRules.java`, `ExpressionFinding.java`, `FieldRules.java` (só o Javadoc) e `FieldRulesTest.java`; novo `RepetitionDataTest.java`.
- **run-worker** (`adapters/in/engine`): alterado `RunActivityCalls.java`; novos `ProjectionBatches.java`, `ProjectionBatchesTest.java`, `InterpreterWorkflowBatchesTest.java` e `TransactedTable.java` (apoio de teste). O `InterpreterWorkflow.java` não mudou.
- **run-persistence**: alterados `CommandRecords.java` e `MockedDynamo.java` (teste); novos `FittedWrites.java` e `FittedWritesTest.java`. O `EventBodies*` é seu.
- **backoffice** (`processos/`): alterados `model/fields.ts`, `model/expression-roots.ts`, `form-builder/field-settings.tsx` e `viewer/run-step-items.tsx`; novos `form-builder/repetition-data.tsx`, `form-builder/repetition-data.spec.tsx` e `viewer/run-step-items.spec.tsx`.
- **backoffice-e2e**: alterado `src/process-for-each.spec.ts`. O `support/execution/collections.ts` não precisou mudar: ele já abre até o teto e conta o andamento.

## Decisões

### Gravação em lotes (10.2)

1. **Causa de cada lote.** Opções: (a) sufixo `/n` em todos; (b) a causa do passo no 1º e `/2`, `/3` nos demais; (c) um hash. **Escolhida: (b).** O `HandledDeliveries.before` reconhece a entrega repetida pelo fato com a causa original, então ela precisa continuar num lote. O sufixo é curto porque a causa vira `IdempotencyKey`, de até 128 caracteres, e a pior causa de hoje, por leitura, tem de 114 a 121. Nenhuma causa atual termina em `/<número>`.
2. **Onde mora o corte.** Opções: (a) no `InterpreterWorkflow`; (b) classe própria chamada pelo `RunActivityCalls.project`. **Escolhida: (b).** Todo passo já passa por esse método, e o workflow fica sem uma linha nova.
3. **O que conta nos 2 MB.** Opções: (a) só os efeitos; (b) o corpo inteiro, com o estado das etapas. **Escolhida: (b), em 2.000.000 bytes.** O limite do Temporal vale para a entrada inteira (2.097.152 bytes). O efeito que sozinho passa disso vai num lote só dele e falha como hoje.
4. **Estado das etapas em cada lote.** Opções: (a) só no último; (b) o mesmo em todos. **Escolhida: (b).** Com (a), a execução ficaria sem o estado novo entre os lotes. Custo: o estado vai repetido.
5. **"Fatos" do log.** Opções: (a) contar os fatos gravados; (b) contar os efeitos do passo. **Escolhida: (b).** O workflow não vê os fatos, e cada efeito vira no máximo um.
6. **Encerramento com muitos incidentes.** A transação que encerra regrava todos os incidentes e passaria de 100 ações com 98 ou mais. Opções: (a) gravar o excedente antes, em transações próprias; (b) gravar depois; (c) antes, com `ConditionCheck` na revisão. **Escolhida: (a).** **Os lotes do "Para cada" não dependem desta decisão**: 30 fatos dão no máximo 93 ações, fora as inscrições de sinal e as esperas de mensagem que o passo mude. Você pode aceitá-la ou tirá-la em separado (`FittedWrites.java`, o teste dele e o `commit` do `CommandRecords`). O corte vale para toda gravação da execução que passe de 100 ações e para qualquer item derivado: incidentes, a filha, inscrições de sinal e esperas de mensagem. O teste cobre só os incidentes. Com (b), uma falha no meio deixaria no índice o incidente aberto de uma execução encerrada. A (c) exige `dynamodb:ConditionCheckItem`, que a role do `run` não tem (`apps/backend/run/serverless.yml`), e o arquivo está fora da lista. Risco aceito: se a transação da execução for recusada depois, o item derivado (o incidente fechado, a inscrição mudada) fica adiantado até a nova tentativa.
7. **Como provar o cancelamento dos 100.** Opções: (a) exceção acionada por pessoa; (b) borda de sinal. **Escolhida: (b).** A exceção acionada por pessoa cancela só o item dela (veja Dúvidas); o sinal cancela todos.
8. **Prova do replay novo.** Opções: (a) escrever um JSON à mão; (b) pôr o nome nas listas sem o arquivo; (c) refazer em memória o histórico que o próprio teste produz. **Escolhida: (c).** Gravar o arquivo exige rodar o teste, e (b) quebraria os testes de replay até lá.

### Expressões e validação (10.1)

9. **Forma da raiz no escopo.** Opções: (a) `Scope` com um tipo da repetição; (b) `Scope` com um mapa, e a regra em `RepetitionScope`. **Escolhida: (b).** A porta não conhece o "Para cada", e as fatias 10.4 a 10.7 montam o mesmo mapa. Os construtores antigos de `Scope` e de `DataContext` ficaram, porque o `board` e a branch da GH-185 (`BoundaryTimeRules`) os usam.
10. **O que `total` conta em sequência.** Opções: (a) as instâncias já criadas, como a D03 do desenho propõe para `numberOfInstances`; (b) os itens da lista. **Escolhida: (b)**, pelo exemplo do pedido: "Item 3 de 12". O nome em português não promete ser o atributo do BPMN. Por isso não registrei o 08:08-147.
11. **Quando se conta.** As contagens são as do momento em que o item abre, e os itens abertos no mesmo passo já se contam entre si: abrindo 100, cada um lê `ativas` = 100. A alternativa, contar na ordem de abertura, daria números diferentes a itens abertos juntos.
12. **Números como decimais**, como os demais das expressões. Num campo de texto usa-se `string(int(repeticao.numero))`.

### Painel e e2e

13. **Dados da repetição no formulário.** Opções: (a) estender o "Dados disponíveis"; (b) componente próprio abaixo do valor inicial. **Escolhida: (b).** O `available-data.tsx` está fora da lista e a linha com o botão "Copiar" não é exportada; a lista nova mostra os nomes sem esse botão.
14. **De onde vêm as contagens.** Opções: (a) campos novos na API; (b) `stepStates.progress` (concluídos e total) mais os itens abertos. **Escolhida: (b).** O dado já chega ao painel e nenhum contrato muda. Sem o andamento (execução antiga), o texto continua "Item 3: Caixa C".
15. **Texto.** "Item 3 de 12: Caixa C" e a linha "2 ativos, 1 concluído, 12 no total". Usei o masculino porque a seção se chama "Itens em curso". O texto do cartão e da tarefa não mudou: ele vem de `shared/`, e a tarefa não traz o total.
16. **Arquivos do painel não citados no pedido.** Opções: (a) editá-los, por serem consequência direta; (b) deixar o patch pronto. **Escolhida: (b).** A lista diz "só os arquivos citados e os novos", e o `run-step-states.ts` recebeu edição sua durante o meu trabalho.

## O que não foi testado

- **Nada rodou**: nem compilação, nem formatação, nem teste. As assinaturas foram conferidas por leitura; as do Temporal, com `javap`.
- O replay dos 22 históricos gravados. Espero que passe porque o marcador só é consultado no passo que não cabe num lote; é leitura, e não prova.
- O tamanho real do item da execução com 100 itens abertos (limite de 400 KB do DynamoDB).
- **`repeticao` fora do valor inicial**: o `RepetitionDataTest` cobre só o valor inicial de uma tarefa humana. Condição de ramo, assunto e prioridade da tarefa, entradas e saídas de subprocesso, entradas de atividade, carga de mensagem e de evento passam pelo mesmo `ExpressionFinding`, conferido por leitura. A regra de exibição e a correlação já recusam qualquer raiz que não seja a delas, e a fonte do "Para cada" só aceita `etapas`.
- A CEL de verdade junto do interpretador num "Para cada" que usa `repeticao`: cada parte tem teste próprio, e nenhum teste junta as duas.
- O e2e novo e a conferência no Floci. O desenho da parte 10 cita um `flociTest` com 100 tarefas; o `FlociForEachTest` de hoje usa teto 2 e 5 itens. O pedido não o inclui.

## Fora da lista

### Patch do painel e do e2e

Pronto em `tmp/friday-13/pacote-165/fora-da-lista-10-1-10-2.patch` e copiado no fim deste arquivo, para leitura. Aplicar o arquivo com `git apply`, na raiz da worktree. Se o `run-step-states.ts` ou o `run-step-panel.tsx` mudarem antes disso, usar `git apply --3way`.

| Arquivo                                             | Motivo                                                                   |
| --------------------------------------------------- | ------------------------------------------------------------------------ |
| `viewer/step-details.ts`                            | Campo opcional `progress` nos detalhes da etapa                          |
| `viewer/run-step-panel.tsx`                         | Passa o andamento ao `RunStepItems` (a GH-185 mexe perto)                |
| `execucao/run-step-states.ts`                       | Preenche o andamento na execução                                         |
| `simulation-step-details.ts`                        | Preenche o andamento na simulação                                        |
| Os três specs desses arquivos                       | Cobrem o campo novo                                                      |
| `properties/block-properties-for-each.spec.tsx`     | **Quebra sem o patch**: espera "de 1 a 10" e usa 12 como valor inválido  |
| `model/draft-fields.spec.ts`                        | Continua passando, mas o 12 deixou de ser "fora do teto"                 |
| `model/blocks.ts`, `properties/for-each-fields.tsx` | Javadoc com "de 1 a 10"                                                  |
| `support/execution/step-forms.ts` (e2e)             | `MAX_CONCURRENCY` 10 para 100; **sem isso os 12 itens abrem um por vez** |

### Busca do que mais poderia quebrar

Como nada compilou, procurei com `git grep --untracked` em `apps` e `packages`, e os construtores também na branch `feat/GH-185-service-interfaces-and-contracts`:

- **Teto antigo** (`de 1 a 10`, `MAX_CONCURRENCY`, `maxConcurrency` com dois dígitos): só os arquivos do patch. Nenhum teste Java usa de 11 a 100 como valor inválido.
- **`new Scope(`**: o `board`, a `process-cel` e o `process-graph` usam os construtores de 2 e 3 argumentos, que continuam. Só o próprio `ExpressionEngine.java` usa os outros. Na GH-185, o mesmo.
- **`new DataContext(`**: todos com 3 argumentos, que continuam, inclusive o `BoundaryTimeRules` da GH-185.

### Histórico gravado e listas de replay (`run-worker`)

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowBatchesTest.openingAndCancellingAHundredItemsLeaveInBatchesWithALineEach'
```

- Depois de gravar, acrescentar `"projection-batches"` no fim de `HISTORIES` e de `CURRENT_SHAPE`, no `RecordedHistoriesReplayTest`, e na lista do `WorkflowTracingReplayTest`.
- Frase para o Javadoc do `RecordedHistoriesReplayTest` e para o `README.md` do worker: "O `projection-batches` sai do cenário principal do `InterpreterWorkflowBatchesTest` e prova o passo que abre e o que cancela 100 itens, gravados em lotes (ADR 0041)."
- O comando acima também entra na lista de comandos do `README.md` do worker.

### Conformidade das expressões

`packages/contracts/conformance/expression-cases.json` não tem caso com a raiz `repeticao`. Os testes estão no `CelExpressionEngineTest`; recomendo acrescentar um caso lá quando a pasta estiver livre.

## Textos prontos

**ADR 0041, parágrafo do "para cada"**: trocar "(de 1 a 10)" por "(de 1 a 100)" e acrescentar ao fim:

> O valor inicial dos campos do item lê também a raiz `repeticao`: `item` (o valor), `numero` (a posição, a partir de 1), `total` (os itens da lista), `ativas` (os abertos) e `concluidas` (os terminados), no momento em que o item abre. A raiz só existe em bloco que repete; fora dele, a validação aponta o problema. Na execução e na simulação, o painel da etapa mostra "Item 3 de 12", com os ativos, os concluídos e o total.

**ADR 0041, parágrafo novo, depois do resultado do "para cada"**:

> **O passo que muda muitas etapas é gravado em lotes.** Uma transação do DynamoDB aceita 100 ações, e abrir 100 itens pediria 202. A projeção do passo sai em lotes de até 30 fatos e até 2 MB de corpo, um depois do outro, atrás do marcador `bpmn-projection-batches`, consultado só quando o passo não cabe num lote: histórico anterior continua igual. O primeiro lote leva a causa do passo, e os seguintes, a causa com `/2`, `/3` e assim por diante, para a repetição achar o recibo de cada um. Entre um lote e outro, a execução aparece com parte dos itens. Os itens derivados da execução (incidentes e inscrições) que não cabem na transação dela, como no encerramento com muitos incidentes, são gravados antes. O `run-worker` registra "Passo projetado em lotes" (`INFO`), com a causa, o número de fatos e o de lotes. Mudar um limite, ou o JSON de um efeito, muda o corte de um passo já gravado e pede versão nova do marcador.

**ADR 0041, "Custos e riscos"**: trocar a frase dos tetos por:

> O teto de 100 itens por lista e por abertura, com a gravação em lotes, mantém o "para cada" abaixo de 2 MB por payload e de 2.000 ações pendentes do Temporal. As ativações abertas continuam no item da execução (400 KB).

**ADR 0019, linha 24**: depois de "Só existem os grupos `etapas` e, dentro de um subprocesso, `entrada`.", acrescentar:

> No valor inicial dos campos de um bloco que repete existe também o grupo `repeticao` ([ADR 0041](./0041-listas-laco-declarado-e-para-cada.md)).

**`README.md` do backoffice, "Dados entre etapas", linha "Valor inicial"**: acrescentar:

> No "Para cada", a expressão também lê `repeticao.item`, `repeticao.numero`, `repeticao.total`, `repeticao.ativas` e `repeticao.concluidas`; "Dados de cada item", logo abaixo do campo, lista os cinco.

**`README.md` da `run-persistence`, linha 30**: trocar "Com dois itens por fato, cabem cerca de 49 fatos numa gravação (a `TransactWriteItems` aceita 100 ações)." por:

> A `TransactWriteItems` aceita 100 ações: o `run-worker` manda no máximo 30 fatos por gravação, e os itens derivados que não cabem, como os incidentes de um encerramento, são gravados antes, em transações próprias (`FittedWrites`).

**ADR 0040, "Só o worker fala com o Temporal"**: acrescentar:

> O passo que não cabe numa transação é projetado em lotes, cada um com a própria causa e o próprio recibo ([ADR 0041](./0041-listas-laco-declarado-e-para-cada.md)).

**`AGENTS.md` do backoffice, linha 46**: na lista das raízes, trocar "e, só na correlação, `mensagem`" por:

> , só na correlação, `mensagem` e, só no valor inicial dos campos de um bloco que repete, `repeticao`

Nenhum guia de `docs/guides` cita o "Para cada" nem o teto; não há texto a mudar neles.

## Dúvidas

1. **Exceção acionada por pessoa num item do "Para cada".** Hoje ela cancela só a ficha daquele item, e o bloco continua com os outros. Já era assim e não mexi. Recomendo decidir na 10.4, que trata as bordas da multi-instância.
2. **Simulação e execução contam em momentos diferentes.** A simulação recalcula os valores iniciais a cada passo, então `ativas` e `concluidas` mudam depois que o item abre; na execução, ficam como eram na abertura. Recomendo aceitar por ora e registrar no ADR.
3. **Teto vazio.** O interpretador trata como um por vez, como o pedido diz, mas a publicação já o recusa (`invalid-max-concurrency`) e o catálogo o marca como obrigatório. Mantive. Se vazio deve publicar, a mudança é no catálogo e no `FieldRules`.
4. **Item da execução perto de 400 KB.** Cem ativações com formulários grandes podem se aproximar do limite. O corte em lotes não resolve isso, porque o item é um só. Recomendo medir na conferência do Floci.

5. **Leitura no meio dos lotes.** Todos os lotes levam o estado final do passo, mas as ativações e a linha do tempo chegam aos poucos. Quem abre a execução entre um lote e outro vê a etapa em curso com parte dos itens. Recomendo aceitar, porque o lote seguinte sai logo depois.
6. **O corte por bytes depende do JSON.** Trocar o serializador, um limite ou o formato de um efeito muda o corte no replay de uma execução aberta, e o Temporal acusa não determinismo. O aviso está no Javadoc do `ProjectionBatches`; recomendo mantê-lo também no ADR.

## Achados do Escoteiro (não corrigidos)

- `properties/available-data.tsx`: exportar o `ReferenceRow` daria o botão "Copiar" também à lista "Dados de cada item".
- `shared`, `collectionItemText`: o cartão e a tarefa continuam com "Item 3: Caixa C", sem o total. Mostrá-lo na tarefa pede campo novo no contrato (D24).

## Patch fora da lista

```diff
--- a/apps/frontend/backoffice/src/app/(painel)/processos/viewer/step-details.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/viewer/step-details.ts
@@ -7,6 +7,7 @@
 import {
   type DataEntry,
   type RunEvent,
+  type StepProgress,
   type StepState,
   stepRefPath,
 } from '@/shared/process/step-marks';
@@ -52,6 +53,8 @@
   readonly events: readonly RunEvent[];
   /** Os itens do "para cada" em curso na etapa, um por ativação; sem eles, nenhum. */
   readonly openItems?: readonly CollectionItem[];
+  /** O andamento do "para cada" ou do Laço em curso na etapa; sem ele, nenhum. */
+  readonly progress?: StepProgress;
   /** Os vencimentos (ISO 8601) dos temporizadores em curso na etapa, do mais próximo ao mais distante, sem repetir. */
   readonly timerDueAts?: readonly string[];
   /** As esperas por sinal em curso na etapa, na ordem das ativações; sem elas, nenhuma. */
--- a/apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-step-panel.tsx
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-step-panel.tsx
@@ -133,7 +133,10 @@
         )}
       </p>
       <RunStepOwner owner={block.owner} onSelectBlock={onSelectBlock} />
-      <RunStepItems items={details?.openItems ?? []} />
+      <RunStepItems
+        items={details?.openItems ?? []}
+        progress={details?.progress}
+      />
       <RunStepTimers dueAts={details?.timerDueAts ?? []} />
       <RunStepSignals
         waits={details?.signalWaits ?? []}
--- a/apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-step-states.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-step-states.ts
@@ -4,6 +4,7 @@
 import {
   exitKey,
   type RunEvent,
+  type StepProgress,
   type StepState,
   type StepStates,
 } from '@/shared/process/step-marks';
@@ -71,6 +72,7 @@
   readonly events: Map<string, RunEvent[]>;
   /** Os itens do "para cada" em curso, pelo endereço da etapa, um por ativação. */
   readonly items: Map<string, CollectionItem[]>;
+  readonly progress?: ReadonlyMap<string, StepProgress>;
 }
 
 function addDecided(draft: MarksDraft, entry: TimelineEntry) {
@@ -179,6 +181,7 @@
       entries: [],
       events: draft.events.get(stepRef) ?? [],
       openItems: draft.items.get(stepRef),
+      progress: draft.progress?.get(stepRef),
       timerDueAts: nearestFirst(draft.timerDueAts.get(stepRef)),
       signalWaits: draft.signalWaits.get(stepRef),
       signalSubscriptions: draft.signalSubscriptions.get(stepRef),
@@ -213,6 +216,7 @@
     names: new Map(),
     events: new Map(),
     items: new Map(),
+    progress: run.stepStates?.progress,
     ...emptyWaitMarks(),
   };
   const incidentsOfRun = incidents.filter((item) => item.runId === run.runId);
--- a/apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-step-states.spec.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-step-states.spec.ts
@@ -68,9 +68,10 @@
       },
     });
 
-    expect(runMarks({ run, timeline: [], steps: STEPS }).progress).toEqual(
-      progress,
-    );
+    const marks = runMarks({ run, timeline: [], steps: STEPS });
+
+    expect(marks.progress).toEqual(progress);
+    expect(marks.details.get('route')?.progress).toEqual({ done: 1, total: 2 });
   });
 
   it('marca em curso a etapa que espera o quadro, além do estado do run', () => {
--- a/apps/frontend/backoffice/src/app/(painel)/processos/simulation-step-details.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/simulation-step-details.ts
@@ -257,6 +257,7 @@
       entries: entriesOf({ step, trace }),
       events: trace.events,
       openItems: items.get(stepRef),
+      progress: result.progress?.get(stepRef),
     });
   }
   return details;
--- a/apps/frontend/backoffice/src/app/(painel)/processos/simulation-step-details.spec.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/simulation-step-details.spec.ts
@@ -103,6 +103,7 @@
           openStep({ ...item, token: 't2', item: { index: 1, value: 'B' } }),
           openStep({ token: 't3', step: 'a' }),
         ],
+        progress: new Map([['b', { done: 1, total: 3 }]]),
       }),
     });
 
@@ -110,7 +111,9 @@
       { index: 0, value: 'A' },
       { index: 1, value: 'B' },
     ]);
+    expect(details.get('b')?.progress).toEqual({ done: 1, total: 3 });
     expect(details.get('a')?.openItems).toBeUndefined();
+    expect(details.get('a')?.progress).toBeUndefined();
   });
 
   it('diz o caminho de uma decisão, com a regra do caminho padrão', () => {
--- a/apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-step-panel.spec.tsx
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-step-panel.spec.tsx
@@ -179,6 +179,7 @@
           { index: 2, value: 'C' },
           { index: 0, value: 'A' },
         ],
+        progress: { done: 1, total: 12 },
       }),
     });
 
@@ -187,7 +188,7 @@
       within(items)
         .getAllByRole('listitem')
         .map((item) => item.textContent),
-    ).toEqual(['Item 1: A', 'Item 3: C']);
+    ).toEqual(['Item 1 de 12: A', 'Item 3 de 12: C']);
   });
 
   it('não mostra a seção dos itens na etapa sem item em curso', () => {
--- a/apps/frontend/backoffice/src/app/(painel)/processos/model/blocks.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/model/blocks.ts
@@ -243,7 +243,7 @@
   readonly maxPasses?: number;
   /** A lista que o "para cada" percorre: o caminho `etapas.<bloco>.<campo>` de um campo de lista de uma etapa anterior. */
   readonly source?: string;
-  /** Quantos itens o "para cada" deixa abertos ao mesmo tempo: um inteiro de 1 a 10, que a validação confere. */
+  /** Quantos itens o "para cada" deixa abertos ao mesmo tempo: um inteiro de 1 a 100, que a validação confere. */
   readonly maxConcurrency?: number;
   /** O objeto de dados representa uma lista, e não um valor só. */
   readonly collection?: boolean;
--- a/apps/frontend/backoffice/src/app/(painel)/processos/properties/for-each-fields.tsx
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/properties/for-each-fields.tsx
@@ -123,8 +123,8 @@
 }
 
 /**
- * O teto de itens abertos ao mesmo tempo: um inteiro de 1 a 10. O valor fora disso fica no rascunho como foi digitado,
- * com o aviso no campo, e a publicação o recusa.
+ * O teto de itens abertos ao mesmo tempo: um inteiro de 1 a 100. O valor fora disso fica no rascunho como foi
+ * digitado, com o aviso no campo, e a publicação o recusa.
  */
 function ConcurrencyField({
   value,
--- a/apps/frontend/backoffice/src/app/(painel)/processos/properties/block-properties-for-each.spec.tsx
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/properties/block-properties-for-each.spec.tsx
@@ -7,7 +7,7 @@
 import { renderBlock } from './block-properties-test-kit';
 
 const CEILING_PROBLEM =
-  'O número de itens ao mesmo tempo precisa ser um número inteiro de 1 a 10.';
+  'O número de itens ao mesmo tempo precisa ser um número inteiro de 1 a 100.';
 
 const volumes: StepField = {
   id: 'f-volumes',
@@ -106,16 +106,16 @@
     ).toBeTruthy();
   });
 
-  it('grava o teto digitado e avisa o que foge de 1 a 10', () => {
+  it('grava o teto digitado e avisa o que foge de 1 a 100', () => {
     const commands = renderBlock({
-      graph: forEachGraph({ maxConcurrency: 12 }),
+      graph: forEachGraph({ maxConcurrency: 101 }),
       nodeId: 'check',
     });
     const ceiling = screen.getByLabelText<HTMLInputElement>(
       'Itens ao mesmo tempo',
     );
 
-    expect(ceiling.value).toBe('12');
+    expect(ceiling.value).toBe('101');
     expect(screen.getByText(CEILING_PROBLEM)).toBeTruthy();
     fireEvent.change(ceiling, { target: { value: '3' } });
     fireEvent.change(ceiling, { target: { value: '' } });
--- a/apps/frontend/backoffice/src/app/(painel)/processos/model/draft-fields.spec.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/model/draft-fields.spec.ts
@@ -595,21 +595,21 @@
 });
 
 describe('sanitizeBlockData: lista e teto do "para cada"', () => {
-  it('mantém a lista de origem e o teto, mesmo fora de 1 a 10, para a validação apontar', () => {
+  it('mantém a lista de origem e o teto, mesmo fora de 1 a 100, para a validação apontar', () => {
     expect(
       sanitizeBlockData({
         label: 'Conferir',
         raw: {
           label: 'Conferir',
           source: 'etapas.pedido.itens',
-          maxConcurrency: 12,
+          maxConcurrency: 101,
         },
       }),
     ).toEqual({
       data: {
         label: 'Conferir',
         source: 'etapas.pedido.itens',
-        maxConcurrency: 12,
+        maxConcurrency: 101,
       },
       adjusted: 0,
     });
--- a/apps/frontend/backoffice-e2e/src/support/execution/step-forms.ts
+++ b/apps/frontend/backoffice-e2e/src/support/execution/step-forms.ts
@@ -36,7 +36,7 @@
 /** O teto do "para cada" que o processo aceita; fora dele, o rascunho simulado abre um item por vez. */
 const MIN_CONCURRENCY = 1;
 
-const MAX_CONCURRENCY = 10;
+const MAX_CONCURRENCY = 100;
 
 const CHOSEN_KINDS = new Set(['approval', 'decision', 'inclusive-split']);
 
@@ -183,7 +183,7 @@
   return fields;
 }
 
-/** Quantos itens o "para cada" deixa abertos ao mesmo tempo, pelo bloco do desenho; fora de 1 a 10, um por vez. */
+/** Quantos itens o "para cada" deixa abertos ao mesmo tempo, pelo bloco do desenho; fora de 1 a 100, um por vez. */
 export function maxConcurrencyOf(params: StepFormParams): number {
   const value = nodeAt(params).node.data.maxConcurrency;
   const valid =
```
