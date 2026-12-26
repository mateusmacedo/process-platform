# Fatias 8.2 e 9.8: parte de serviço

**Situação: CÓDIGO E TESTES ESCRITOS, NADA COMPILADO NEM RODADO** (a validação é da sessão). O caminho está ligado de ponta a ponta: interpretador, worker, projeção, `task.dispatched.v1`, consumidor, tarefa e `GET` do detalhe.

O que falta para o recurso valer, fora da minha lista: regerar o `openapi.yaml` do `task`, corrigir os textos já aplicados e aplicar os que faltam (seção "Textos prontos") e a parte do painel (outro agente). Detalhe na seção "O que quebra ou falta fora da lista".

## Contrato para o painel

### 1. Campos novos do desenho (tarefa humana e aprovação)

Vêm no fim da lista de campos de `human-task` e de `approval` no catálogo (`NodeTypes.VERSION` = 9), os dois opcionais:

| id         | tipo no catálogo | rótulo     | no documento                                                                          | vazio                   |
| ---------- | ---------------- | ---------- | ------------------------------------------------------------------------------------- | ----------------------- |
| `subject`  | `text`           | Assunto    | texto com uma expressão CEL que resulta em texto                                      | assunto = nome da etapa |
| `priority` | `text`           | Prioridade | texto com uma expressão CEL que resulta em inteiro de 0 (mais alta) a 10 (mais baixa) | prioridade = 5          |

- `null` ou a chave ausente é o mesmo que vazio; texto só com espaços também.
- Os dois são **texto com expressão**, inclusive a prioridade: o documento leva `"priority": "3"`. O número JSON `3` faz o serviço recusar o documento inteiro (400), porque o campo é de texto.
- Constante também é expressão: o assunto fixo precisa de aspas dentro do texto (`"subject": "'Revisar o pedido'"`), e a prioridade fixa é só o número em texto (`"priority": "3"`).
- As expressões leem o mesmo que as das entradas: `etapas.<chave>.<dado>` e, dentro de subprocesso, `entrada.<dado>`. Não leem `formulario`.
- `instructions` (tarefa humana e aprovação) e `expectedResult` (só tarefa humana) já existem no catálogo e não mudam: são texto simples, sem expressão.

Exemplo de nó:

```json
{
  "id": "aprovar",
  "type": "approval",
  "data": {
    "label": "Aprovar compra",
    "instructions": "Confira o orçamento antes de decidir.",
    "subject": "'Compra de ' + etapas.pedido.item",
    "priority": "etapas.pedido.valor > 1000.0 ? 1 : 5"
  }
}
```

### 2. Problemas na publicação e na simulação

| código                | chave                      | campo (`field`) | gravidade     | quando                                                                                                                                    |
| --------------------- | -------------------------- | --------------- | ------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| `subject-expression`  | `subject-expression:<nó>`  | `subject`       | erro ou aviso | erro de escrita, dado que não existe, constante que não é texto ou é texto em branco; aviso quando o bloco lido pode não ter rodado antes |
| `priority-expression` | `priority-expression:<nó>` | `priority`      | erro ou aviso | erro de escrita, dado que não existe, constante que não é inteiro de 0 a 10; aviso igual ao do assunto                                    |

O tipo do resultado só é conferido na publicação quando a expressão não lê nenhum dado. A que lê dado e resulta em outro tipo não é problema do desenho: a tarefa abre com o padrão.

### 3. Corpo da tarefa no serviço `task`

Campos novos em **toda** resposta com tarefa (detalhe, listas, "minhas tarefas" e respostas dos comandos):

| campo            | tipo                           | valor                                                                              |
| ---------------- | ------------------------------ | ---------------------------------------------------------------------------------- |
| `subject`        | texto, sempre presente         | o assunto calculado (até 200 caracteres) ou, sem ele, o nome da etapa (`stepName`) |
| `instructions`   | texto ou `null`                | as instruções do desenho                                                           |
| `expectedResult` | texto ou `null`                | o resultado esperado do desenho                                                    |
| `priority`       | inteiro de 0 a 10 (já existia) | começa com a do desenho; sem ela, 5                                                |

`description` continua como está (hoje, só a da compensação).

Campo novo **só no detalhe** (`GET /v1/workspaces/{workspaceId}/tasks/{taskId}`):

| campo         | tipo                                                      | valor                                                              |
| ------------- | --------------------------------------------------------- | ------------------------------------------------------------------ |
| `processData` | objeto; o campo **não vem** quando a tarefa não tem dados | os dados do processo no instante em que a tarefa abriu, só leitura |

`processData`:

- `inputs`: lista de campos, as entradas do subprocesso em que a etapa está; vazia fora de subprocesso.
- `steps`: lista de etapas anteriores, na ordem em que deixaram os dados, cada uma com `step` (endereço da etapa na execução, o mesmo formato do `step` da tarefa), `name` e `fields`. Etapa sem dado não vem. `step` não se repete na lista.
- `omittedFields`: inteiro, sempre presente; quantos campos ficaram de fora porque não couberam: o teto é de 100 KB e diminui quando o formulário é longo. `0` = nada cortado. Se **todos** foram cortados, `processData` vem com `inputs` e `steps` vazios e `omittedFields` maior que zero: a tela precisa mostrar a contagem mesmo sem nenhum dado.

Cada campo:

- `id`: o id do campo no desenho. A saída seguida vem com o id `saida` e o rótulo "Caminho seguido"; o parecer, com o id `parecer` e o rótulo "Parecer" na aprovação e "Observação" nas demais. O dado capturado por evento usa o nome da propriedade como id e o título dela como rótulo; a entrada e a saída de subprocesso usam a própria chave como id e rótulo.
- `label`: rótulo para a tela; nunca vem vazio.
- `type`: `text`, `long-text`, `number`, `date`, `choice`, `checkbox`, `list`, `group` ou `file`.
- `itemType`: só em `list`: `text`, `number` ou `date`.
- `fields`: só em `group`: os subcampos, cada um com `id`, `label` e `type`.
- `value`, conforme o tipo: texto em `text`, `long-text` e `choice`; número em `number`; `AAAA-MM-DD` em `date`; `true` ou `false` em `checkbox`; lista de textos ou números em `list`; lista de linhas em `group`, cada linha um objeto **pelo `id` do subcampo**; em `file`, só o **nome** do arquivo (sem referência para baixar).
- No resultado de um "para cada", `type` é o tipo do campo do item e `value` é uma **lista**, com `null` na posição do item sem valor.

Exemplo completo do detalhe:

```json
{
  "taskId": "run-1.token-4",
  "runId": "run-1",
  "cardId": "card-1",
  "boardId": "board-1",
  "processId": "compras",
  "processVersion": 3,
  "step": "aprovar",
  "stepName": "Aprovar compra",
  "state": "open",
  "nodeKind": "approval",
  "resolution": "choose",
  "choices": [
    { "id": "approved", "name": "Aprovado" },
    { "id": "rejected", "name": "Reprovado" }
  ],
  "exceptions": [],
  "fields": [],
  "initialValues": {},
  "decision": null,
  "openedAt": "2026-12-25T18:00:00Z",
  "rejection": null,
  "candidates": [{ "kind": "anyone", "id": null }],
  "eligible": true,
  "claim": null,
  "dueAt": null,
  "successor": null,
  "item": null,
  "description": null,
  "subject": "Compra de Notebook",
  "instructions": "Confira o orçamento antes de decidir.",
  "expectedResult": null,
  "priority": 1,
  "activityState": "active",
  "actualOwner": null,
  "processData": {
    "inputs": [],
    "steps": [
      {
        "step": "pedido",
        "name": "Registrar pedido",
        "fields": [
          { "id": "f1", "label": "Item", "type": "text", "value": "Notebook" },
          { "id": "f2", "label": "Valor", "type": "number", "value": 4500.0 },
          {
            "id": "f3",
            "label": "Orçamento",
            "type": "file",
            "value": "orcamento.pdf"
          },
          {
            "id": "f4",
            "label": "Centros de custo",
            "type": "group",
            "fields": [
              { "id": "s1", "label": "Área", "type": "text" },
              { "id": "s2", "label": "Percentual", "type": "number" }
            ],
            "value": [{ "s1": "TI", "s2": 100.0 }]
          },
          {
            "id": "f5",
            "label": "Fornecedores",
            "type": "list",
            "itemType": "text",
            "value": ["Alfa", "Beta"]
          },
          {
            "id": "parecer",
            "label": "Observação",
            "type": "text",
            "value": "Urgente"
          }
        ]
      }
    ],
    "omittedFields": 0
  }
}
```

### 4. O que a lista e os comandos não trazem

- `processData` **não vem** nas listas nem nas respostas dos comandos (assumir, soltar, decidir, trocar responsável, mudar prioridade). Ao trocar a tarefa pela resposta de um comando, o painel precisa guardar o `processData` que já tinha do detalhe: ele não muda enquanto a tarefa existe.
- Tarefa aberta antes desta entrega, de versão publicada com semântica anterior à 4, de outro tipo de bloco (Etapa, decisão manual) e a de compensação: sem `processData`, com `subject` igual ao nome da etapa, `instructions` e `expectedResult` em `null` e prioridade 5.

### 5. Reaproveitar `valueText` do painel

O `valueText({ value, field })` de `apps/frontend/backoffice/src/shared/process/process-data.ts` já cobre todos os valores acima. Ele procura a célula do grupo pela **chave** do subcampo; como aqui a linha vem pelo `id`, monte o `StepField` com `key` igual ao `id`, inclusive nos subcampos.

## Revisão depois das autorizações (25/12, fim da tarde)

O que mudou desde a primeira entrega deste retorno, a pedido da sessão:

1. **A linha do tempo ficou menor.** O despacho sai de lá sem `processData`, sem `instructions` e sem `expectedResult`; o assunto e a prioridade ficam. A tarefa sem nada além do formulário e os outros tipos de fato gravam o corpo do evento, byte a byte.
2. **Os dados cedem espaço ao formulário.** O teto continua em 100 KB, mas formulário, textos e dados juntos não passam de 240 KB (`TaskBriefViews.MAX_DISPATCH_BYTES`). O porquê está na conta abaixo.
3. **Correção deste retorno:** a primeira versão não dizia que `NodeTypes` e `Semantics` dão conflito na junção com a jarvis. A lista completa está em "Junção".

### Linhas exatas nos arquivos que a jarvis também mudou

| Arquivo                                | Minha mudança                                                                                                | Mudança dela                                        | Junção       |
| -------------------------------------- | ------------------------------------------------------------------------------------------------------------ | --------------------------------------------------- | ------------ |
| `EventBodies.java` (`run-persistence`) | linha 406, em `dispatched`: `TaskBriefingBodies.write(body, form.briefing());`                               | import (linha 13) e `case AboutMessage` (linha 204) | sem conflito |
| `EffectTranslation.java`               | linhas 228 e 229, no fim de `formOf`                                                                         | `case EffectView.MessageView` (linha 196)           | sem conflito |
| `InterpreterWorkflow.java`             | import na linha 42; linha 1836, em `dispatch`: `briefed(step, waitFor(step))`; método `briefed`, logo abaixo | 44 trechos, nenhum nessas linhas                    | sem conflito |
| `EffectView.java`                      | `FormView` (componente `brief`, construtor de 8 e `withBrief`)                                               | outros trechos                                      | sem conflito |
| `EventBodiesTest.java`                 | uma linha em `assertBody`                                                                                    | testes novos                                        | sem conflito |

`TaskForm.java`, `TimelineItem.java` e `EffectViews.java` ela não mudou. Conferi com `git merge-file` em cópias fora do repositório, contra a ponta local de `feat/GH-182-bpmn-messages`.

O WARN "Apresentação incompleta" tem o texto em `TaskBriefViews.report` e usa o `log` do próprio `InterpreterWorkflow` (`Workflow.getLogger`), o mesmo das linhas vizinhas. A chamada ficou em `dispatch`, e não dentro de `waitFor`, porque `waitFor` tem várias saídas e só a que abre tarefa interessa. Não há teste de que a linha não se repete no replay: isso vem do logger do SDK.

### Provas pedidas (testes escritos, não rodados)

| Prova                                              | Teste                                                                                                                                                                                                                                                                                                    |
| -------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| O despacho anterior à semântica 4 sai idêntico     | `TaskBriefingBodiesTest.theTaskOfAnEarlierSemanticsLeavesAsBeforeTheBriefing` compara o texto inteiro do corpo; `InterpreterWorkflowBriefTest.theVersionOfAnEarlierSemanticsOpensAsBefore` prova que essa versão não leva o `brief`; os testes antigos do `EventBodiesTest` seguem com os mesmos valores |
| A outbox tem o campo novo e a linha do tempo não   | `TaskBriefingBodiesTest.theTimelineKeepsTheDispatchWithoutWhatOnlyTheTaskShows`                                                                                                                                                                                                                          |
| Os outros fatos têm o mesmo corpo nos dois lugares | uma linha em `EventBodiesTest.assertBody`, que passa a valer para todos os fatos que aquele teste já monta                                                                                                                                                                                               |
| Compensação sem o campo                            | `EffectViewsTest` (já existia) compara o formulário inteiro dela, sem `brief`                                                                                                                                                                                                                            |
| Incidente sem o campo                              | `InterpreterWorkflowBriefTest.theIncidentOfTheExpiredTaskKeepsOnlyTheForm`                                                                                                                                                                                                                               |
| Os dados cedem ao formulário longo                 | `TaskBriefViewsTest.theDataGiveWayToALongForm` e `theFormThatTakesAllTheRoomLeavesOnlyTheCountOfTheData`                                                                                                                                                                                                 |

### Tamanho da mensagem no caminho inteiro

| Trecho                                | Limite                                                     | Fonte                                                                                                                                                             | Cabe com o corte em 240 KB?                                               |
| ------------------------------------- | ---------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| Histórico do Temporal                 | 2 MB por payload                                           | ADR 0041                                                                                                                                                          | sim, por tarefa; o lote é a dúvida 1                                      |
| Item da outbox no DynamoDB            | 400 KB por item, 4 MB por transação                        | ADR 0041 e ADR 0058; modelo do DynamoDB no botocore 1.44.12                                                                                                       | sim                                                                       |
| Publicador e barramento (`PutEvents`) | menos de 1 MB por evento no SDK 2.57.12; 256 KB no 2.54.13 | Javadoc dos dois jars de fontes em `~/.m2`. Não conferi qual dos dois o build do `run` resolve                                                                    | sim, nos dois                                                             |
| **Fila de entrada do `task` (SQS)**   | **262.144 bytes, o menor do caminho**                      | `max_message_size` das 10 filas no estado do Terraform local (`infra/terraform/envs/local/data`). O módulo `sqs-queue` não define o valor; a API aceita até 1 MiB | sim: sobram 16 KB para os envelopes, os identificadores e o nome da etapa |
| Lambda do `task-consumer`             | 6 MB por chamada                                           | ADR 0023; `batchSize: 10`                                                                                                                                         | sim: 10 mensagens somam até 2,5 MB                                        |

**Pior caso do formulário:** não existe. O código não limita quantos campos uma etapa tem, nem o tamanho do rótulo, da opção ou do texto que vem como valor inicial; só limita a lista (100 itens) e o grupo (50 linhas de 10 subcampos). Por isso um teto fixo menor para os dados não garantiria nada, e o teto passou a depender do formulário:

- formulário com os textos até cerca de 140 KB: os dados têm os 100 KB inteiros;
- entre 140 KB e 240 KB: os dados ficam com o que sobra;
- acima de 240 KB: nenhum dado vai, só a contagem. A mensagem fica do tamanho que já teria hoje, mais o assunto, as instruções e o resultado esperado, e pode não caber na fila. O risco do formulário já existia; o dos textos novos se fecha com a dúvida 2.

### Quem enxerga `processData`

A regra é a que a rota `GET .../tasks/{taskId}` já aplica (`ViewTask` e `HumanTask.isVisibleTo`):

- precisa de `tasks:read` no espaço **e** ser candidato da tarefa (pessoa indicada, papel, grupo, cargo, unidade ou qualquer membro, na tarefa de `anyone`) **ou** ter `tasks:assign`;
- os demais recebem `404`, e a leitura dos dados nem acontece;
- a lista, a caixa e as respostas de assumir, liberar, reatribuir e decidir não trazem os dados.

**Consequência a confirmar:** a pessoa não precisa de `executions:read`. Quem só responde pela tarefa passa a ler o que as etapas anteriores recolheram, e na tarefa de `anyone` isso vale para todo membro com `tasks:read`. É o objetivo da fatia, mas o desenho não tem como esconder um campo. Recomendo dizer isso no editor, junto do responsável da etapa.

## Arquivos por projeto

Todos em `.`. (N) = novo.

**`packages/process-graph`** (`src/main/java/dev/processplatform/process/graph/domain/model/` e os testes)

- `NodeField.java`, `NodeTypes.java` (versão 9), `Semantics.java` (`briefsHumanTasks()`)
- (N) `TaskBrief.java`, `TaskBriefs.java`, `TaskPresentation.java`, `RunTaskPresentation.java`, `TaskData.java`, `RunTaskData.java`
- testes: `NodeTypesTest.java`, `SemanticsTest.java`, `conformance/HumanTaskCases.java`, (N) `TaskBriefsTest.java`, (N) `RunTaskDataTest.java`; `src/test/resources/conformance/requirements.tsv` (linha `07:07-154`)

**`packages/process-document`**

- só teste: (N) `TaskPresentationDocumentTest.java` (a leitura e a gravação já saem do catálogo)

**`apps/backend/process/core`**

- (N) `domain/model/PresentationRules.java`; `domain/model/DataRules.java` (3 linhas); (N) teste `PresentationRulesTest.java`

**`apps/backend/run/core`**

- `domain/model/TaskForm.java` (componente `briefing` e construtor de compatibilidade); (N) `domain/model/TaskBriefing.java`; (N) teste `TaskBriefingTest.java`

**`apps/backend/run/worker`** (`adapters/in/engine/`)

- `EffectView.java`, `EffectViews.java`, `EffectTranslation.java` (só `formOf`), `InterpreterWorkflow.java` (`dispatch` e o método `briefed`)
- (N) `TaskBriefView.java`, `TaskBriefViews.java`, `TaskBriefingTranslation.java`
- testes (N): `TaskBriefViewsTest.java`, `InterpreterWorkflowBriefTest.java`, `TaskBriefingTranslationTest.java`

**`packages/run-persistence`**

- `EventBodies.java` (uma chamada), `TimelineItem.java` (uma chamada e o Javadoc); (N) `TaskBriefingBodies.java`; testes `EventBodiesTest.java` (uma linha), (N) `TaskBriefingBodiesTest.java`

**`packages/contracts`**

- `schemas/task.dispatched.v1.json`; exemplos (N) `valid/human-task-with-presentation-and-process-data.json`, `valid/human-task-with-process-data-cut.json`, `invalid/process-data-field-without-label.json`, `invalid/priority-over-ten.json`
- `task.opened.v1` não tem esquema em `contracts`, então nada mudou ali

**`packages/task-persistence`**

- `DynamoTasks.java`, `TaskTable.java`, `TaskParts.java`, `EventBodies.java`, `README.md`; (N) `ProcessDataItem.java`
- testes: `DynamoTasksTest.java`, `DynamoRunStatusTest.java`, `EventBodiesTest.java`, `TaskItemTest.java`, (N) `DynamoProcessDataTest.java`

**`apps/backend/task/core`**

- `HumanTask.java`, `TaskDispatch.java`, `TaskFact.java`, `TaskForm.java`, `domain/port/out/Tasks.java`, `OpenTask.java`, `ViewTask.java`; (N) `ProcessData.java`, `TaskPresentation.java`
- `testFixtures`: `InMemoryTasks.java`; testes: `TaskSamples.java`, `OpenTaskTest.java`, `ViewTaskTest.java`, `HumanTaskOpeningTest.java`, (N) `ProcessDataTest.java`, (N) `TaskPresentationTest.java`

**`apps/backend/task/consumer`**

- `CommandsHandler.java`, `Dispatches.java`, `README.md`; (N) `ProcessDataBodies.java`; testes: `CommandsHandlerLinesTest.java`, (N) `DispatchBriefTest.java`

**`apps/backend/task`** (API)

- `TaskResponse.java`, `TaskReplies.java`, `TasksResource.java`, `README.md`; (N) `ProcessDataResponse.java`; (N) teste `TaskBriefResourceTest.java`

Nenhum arquivo do repositório foi apagado. Mandei para a lixeira só um patch meu, desta pasta, que deixou de ser necessário quando a lista foi ampliada.

## Decisões

Cada uma com as opções (O), a escolhida (E) e o porquê (P).

1. **Onde o retrato é calculado.** O: (a) dentro de `RunOpenStep`; (b) numa função à parte, chamada só no despacho. E: b (`TaskBriefs.of`). P: a etapa aberta entra na projeção e no hash; calcular fora deixa `RunStep`, `RunCompiler` e `RunOpenStep(s)` intactos e as versões antigas idênticas.
2. **Métodos da semântica.** O: um por recurso; um só. E: um só, `briefsHumanTasks()`. P: dados, assunto e prioridade ligam juntos, na semântica 4, e não há caso de um sem o outro.
3. **Motor de expressões no worker.** O: (a) método novo no `RunInterpreter`; (b) um `CelExpressionEngine` próprio em `TaskBriefViews`. E: b. P: o `RunInterpreter` está fora da lista e a jarvis o altera. Pode virar (a) depois da junção.
4. **Forma no `FormView`.** O: cinco campos anuláveis; um componente `brief`. E: `brief`, fora do JSON quando não há nada. P: uma linha a mais no record e o histórico gravado antes igual.
5. **Teto.** O: (a) cortar a etapa inteira; (b) parar no primeiro campo que não cabe; (c) pular o campo e seguir. E: c, com 100 × 1024 bytes UTF-8 do JSON, entradas primeiro. O teto diminui quando o formulário é longo (seção da revisão). P: um campo longo não esconde os curtos que vêm depois. A etapa que fica sem campo sai da lista, e os campos dela entram na contagem.
6. **Padrões (nome da etapa e 5).** O: o worker os escreve no evento; o `task` os aplica. E: o `task`. P: o evento continua sem o que não foi definido, e o padrão mora num lugar só.
7. **Onde o `run-core` guarda a parte nova.** O: componentes soltos no `TaskForm`; um record. E: record `TaskBriefing`, que reaproveita o `TaskData` do `process-graph`. P: um componente só, sem construtor de 14 parâmetros nem um terceiro espelho dos mesmos campos.
8. **Linha do tempo.** A decisão é da sessão: sem os dados, as instruções e o resultado esperado; o assunto pode ficar. Como fazer, O: (a) variante do `EventBodies`; (b) tirar os campos do corpo pronto. E: b, em `TaskBriefingBodies.forTimeline`, só quando a tarefa leva algo além do formulário. P: o `EventBodies` fica com uma linha a mais, e os outros corpos nem são relidos. A prioridade, que a sessão não citou, ficou junto com o assunto.
9. **Apresentação no `task`.** O: componente em `HumanTask`; atributos próprios no item; dentro do `TaskForm`. E: `TaskForm`, no JSON `form`, como a `description`. P: `HumanTask` é copiado em muitos lugares, e a tarefa sucessora e o recibo já levam o formulário.
10. **Retrato no `task`.** Item `DATA` na partição da tarefa, sem chave de índice, na transação da abertura, como o pedido manda. Escolhas minhas: gravar só quando há dados (ou contagem de cortados), e sem condição própria. P: a condição da tarefa já vale para a transação inteira.
11. **Tarefa sucessora.** O: copiar; apontar; nenhum dos dois. E: nenhum. P: no código, trocar o responsável (`reassign`) mantém a tarefa e o `taskId`, então o item `DATA` continua valendo. `successor` só existe na migração de versão, e a tarefa nova nasce de um `task.dispatched.v1` próprio, com o retrato calculado de novo.
12. **Leitura do retrato no detalhe.** O: junto com a tarefa; depois de conferir a visibilidade. E: depois. P: quem não vê a tarefa nunca provoca a leitura dos dados.
13. **Tolerância do consumidor.** O: recusar a mensagem com dado fora do esperado; aceitar. E: aceitar em `processData`, recusar prioridade fora de 0 a 10. P: um dado só de leitura não pode deixar a etapa sem tarefa; a prioridade fora da faixa é erro de contrato, como nos demais campos.
14. **Linha "Task opened with process data cut".** O: no `InboxMessages`; no `CommandsHandler`, depois do resultado. E: `CommandsHandler`. P: leva as chaves do MDC da mensagem. A linha pode se repetir numa reentrega.
15. **`07:07-154` no `requirements.tsv`.** Acrescentado. P: o `ConformanceRegistryTest` reprova caso fora do índice.
16. **Detalhe sem dados.** O: `processData: null`; a chave ausente. E: ausente. P: a mesma resposta serve lista e detalhe, e a lista não ganha chave que nunca preenche.

17. **Incidente sem a parte nova.** O item da execução (`RunParts`) guarda só o formulário do incidente, e o incidente da tarefa vencida não leva assunto, instruções nem dados. O: levar também; deixar como está. E: deixar. P: o pedido cobre a tarefa, e o `task.dispatched.v1` sai direto do efeito (`ProcessRun.openStep`), sem passar pelo item gravado. A tarefa reaberta depois do incidente recalcula tudo.
18. **Teto dos dados com formulário longo.** O: (a) baixar o teto fixo; (b) teto que depende do formulário; (c) aumentar o limite da fila para 1 MiB no Terraform. E: b. P: sem limite no formulário, nenhum valor fixo garante que a mensagem cabe; (c) muda a infraestrutura, fora da minha lista, e fica como opção da sessão.

## O que não foi testado

- Nada foi compilado, formatado nem rodado: nem os testes Java, nem o Ajv de `contracts`, nem o Spotless. Compilei "de cabeça", relendo os arquivos novos. É provável que o `spotlessApply` ajuste quebras de linha. A única conferência feita foi a do esquema com o `jsonschema` do Python: os exemplos válidos passam e os inválidos falham pelo motivo do nome.
- O replay de um histórico gravado antes está coberto por teste escrito, não rodado.
- O caminho no Floci (tarefa de verdade com dados, com corte e com a prioridade do desenho) fica para a conferência do fim da entrega.
- **Testes que já existiam e abrem tarefa**, conferidos por leitura: nenhum deve mudar de valor. O `SimulationEquivalenceTest` compara o formulário inteiro, mas a simulação roda na semântica 1 e o documento do workflow vai sem número (`WorkflowRig` sem `Semantics`), que também é a 1; o `InterpreterWorkflowIncidentsTest:192` compara o do incidente com o da tarefa, num desenho sem dado anterior nem instruções; os demais só conferem o endereço da etapa. Nenhum padrão de record (`case`, `instanceof`) desmonta os records que ganharam componente.
- O alinhamento da tabela de rotas de `apps/backend/task/README.md` precisa do `pnpm format`: a linha do `GET` da tarefa ficou mais larga que as outras.
- Tamanho real: nenhuma medida de mensagem de 100 KB na fila, no Temporal ou no DynamoDB.

## O que quebra ou falta fora da lista

| Arquivo                                                                                                                                | O que fazer                                                                                          | Motivo                                                                                                                         |
| -------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| `apps/backend/process/src/test/resources/node-types.json` e `apps/frontend/backoffice-e2e/src/support/process-service/node-types.json` | nada: a sessão já aplicou os dois campos nas duas cópias                                             | `NodeTypesResponseTest` e `process-collaboration.spec.ts` reprovam sem os dois campos                                          |
| `apps/backend/task/openapi/openapi.yaml`                                                                                               | regerar pelo build                                                                                   | campos novos em `TaskResponse` e os esquemas `ProcessDataResponse`, `DataStep`, `DataField` e `DataSubfield`                   |
| simulação do `task` no e2e (`apps/frontend/backoffice-e2e/src/support/execution/`)                                                     | `subject`, `instructions` e `expectedResult` em toda resposta com tarefa, e `processData` no detalhe | não reprova sozinho (o `TaskResponse` do OpenAPI não tem lista `required`), mas o painel lê o `subject` como sempre presente   |
| `apps/frontend/backoffice`                                                                                                             | editor (dois campos), janela da tarefa, caixa                                                        | parte do painel                                                                                                                |
| `board/adapters/out/rest/TaskServiceTasks.java`                                                                                        | nada                                                                                                 | lê o REST do `task` com o `TaskClient.Task`, que já declara só parte dos campos da resposta de hoje; campo a mais não o quebra |

**Quem confere a versão do catálogo**: só `NodeTypes.java` (a constante) e `NodeTypesTest.java:181` (`assertEquals(9, NodeTypes.VERSION)`). As cópias do `node-types.json` não trazem o número. O README do `process-graph` cita a versão por escrito, na seção "Colaboração" (versão 7).

**Quem lê o conteúdo do catálogo**, conferido um a um:

| Lugar                                                                                         | O que confere                                                      | Quebra com os dois campos?              |
| --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------ | --------------------------------------- |
| `apps/backend/process/.../rest/NodeTypesResponseTest.java:25`                                 | o JSON inteiro contra a cópia do `process`                         | não mais: a cópia já tem os dois campos |
| `apps/frontend/backoffice-e2e/src/process-collaboration.spec.ts:578`                          | as duas cópias iguais                                              | sim, se só uma for alterada             |
| `apps/backend/process/.../rest/NodeTypesResourceTest.java`                                    | quantidade de tipos, portas e `outputMode`                         | não                                     |
| `backoffice-e2e/src/support/process-service/validation-answers.ts:32`                         | limites de entrada e saída de cada tipo                            | não                                     |
| `backoffice-e2e/src/support/process-service/analysis-handlers.ts:23`                          | nada: só devolve a cópia ao painel                                 | não                                     |
| `backoffice-e2e/src/support/process-shapes-sample.ts:259`                                     | só os `kind`                                                       | não                                     |
| `backoffice/.../processos/model/collaboration-test-kit.ts:8` e `block-catalog-test-kit.ts:18` | tabelas escritas à mão, do lado do fluxo de mensagem e dos eventos | não                                     |

Texto exato que entra nas duas cópias do `node-types.json`, depois de `compensationAssignee`, em `human-task` e em `approval`:

```json
{
  "name": "subject",
  "type": "text",
  "required": false,
  "requirement": "optional"
},
{
  "name": "priority",
  "type": "text",
  "required": false,
  "requirement": "optional"
}
```

**Junção com `feat/GH-182-bpmn-messages`**

- `RunTaskData`: lá o `scopeOf` usa `step.captures()` e `boundary.captures()`. `Source.of(step)` precisa somar uma `Part` por `step.captures()`, e `Source.of(boundary)` usar `captures()`; sem isso o dado capturado aparece com a chave no lugar do nome.
- **Conflitos que vão aparecer** (`git merge-file` em cópias): `NodeTypes.java` e `NodeTypesTest.java`, no número da versão (9 aqui, 8 lá), e o 9 vale; `Semantics.java` e `SemanticsTest.java`, porque os dois lados somam métodos no mesmo ponto, e ficam todos. Os `README.md` de `process-graph`, `run/worker` e `run-persistence` também conflitam.
- `EffectTranslation`, `EventBodies`, `InterpreterWorkflow` e `EffectView`: sem conflito.
- `apps/backend/task/README.md`: ela também o altera.

## Textos prontos

**Corrigir os que a sessão já aplicou.** A revisão mudou três frases:

| Arquivo                                               | Trocar                                                                                | Por                                                                                                                                                                                                        |
| ----------------------------------------------------- | ------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `docs/adr/0040-topologia-de-mensagens-da-execucao.md` | "`processData`, até 100 KB, com a contagem" e "guarda o despacho sem o `processData`" | "`processData`, até 100 KB e menos quando o formulário é longo, para a mensagem caber nos 256 KiB da fila, com a contagem" e "guarda o despacho sem o `processData`, as instruções e o resultado esperado" |
| `packages/run-persistence/README.md`                  | "sem os dados do processo, que já estão na execução e com a tarefa"                   | "sem os dados do processo, as instruções e o resultado esperado, que ficam com a tarefa"                                                                                                                   |
| `apps/backend/run/worker/README.md`                   | "com o teto de 100 KB do JSON"                                                        | "com o teto de 100 KB do JSON, que diminui quando o formulário é longo (formulário, textos e dados somam até 240 KB, porque a fila aceita 256 KiB)"                                                        |

No `packages/contracts/README.md`, "ocupa até 100 KB" continua certo.

Já aplicados, por estarem na lista: os READMEs de `apps/backend/task`, `apps/backend/task/consumer` e `packages/task-persistence`. Faltam:

**`docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md`**, tabela "Onde as expressões entram", linha nova no fim:

```md
| Tarefa humana e aprovação | Calculam o assunto (texto, até 200 caracteres) e a prioridade (inteiro de 0 a 10) com que a tarefa abre; o que não se calcula fica no padrão, com uma linha `WARN` no worker |
```

**`docs/adr/0040-topologia-de-mensagens-da-execucao.md`**, linha do `task.dispatched.v1`, no fim da célula:

```md
; na tarefa humana e na aprovação das versões da semântica 4 em diante, leva também o assunto e a prioridade calculados pelas expressões do desenho (`subject`, `priority`), as instruções e o resultado esperado (`instructions`, `expectedResult`) e os dados do processo no escopo da etapa quando a tarefa abriu (`processData`, até 100 KB, com a contagem dos campos cortados em `omittedFields`), todos opcionais. A linha do tempo da execução guarda o despacho sem o `processData`
```

**`docs/adr/0058-diretorio-do-espaco-e-candidatos-da-tarefa.md`**, item 12, depois de "na escala do WS-HumanTask 1.1.":

```md
A tarefa nasce com a prioridade que a execução calculou pela expressão do desenho (`priority` da tarefa humana e da aprovação) ou, sem ela, com a padrão.
```

**`packages/contracts/README.md`**, linha do `task.dispatched.v1`, depois de "o item;", e parágrafo novo depois do que fala da `key` e da `visibleWhen`:

```md
Na tarefa humana e na aprovação, o evento pode levar `subject`, `priority`, `instructions`, `expectedResult` e `processData`, os dados do processo que a pessoa consulta. O `processData` basta sozinho (cada etapa com o nome, cada campo com o rótulo e o tipo), traz o arquivo só pelo nome e ocupa até 100 KB; `omittedFields` conta os campos que não couberam e falta quando coube tudo.
```

**`packages/run-persistence/README.md`**, no item do corpo da outbox, depois de "o que o campo de arquivo aceita em `file`", e no item da linha do tempo, depois de "e o corpo":

```md
, o que a pessoa lê na tarefa além do formulário (`TaskBriefingBodies`)
```

```md
(o do `task.dispatched.v1`, sem os dados do processo, que já estão na execução e com a tarefa)
```

**`apps/backend/run/worker/README.md`**, item de `adapters/in/engine/`:

```md
Na tarefa humana e na aprovação das versões da semântica 4 em diante, o despacho leva o que a pessoa lê além do formulário (`TaskBriefViews`): o assunto e a prioridade calculados, as instruções, o resultado esperado e os dados do processo no escopo da etapa, com o teto de 100 KB do JSON. A expressão que não se calcula, ou que sai da faixa, deixa a tarefa no padrão e a linha `WARN` `Apresentação incompleta`, com a execução, a etapa, o campo e o motivo.
```

**`packages/process-graph/README.md`**, seção nova depois de "Sinais (semântica 4)":

```md
## O que a pessoa lê na tarefa (semântica 4)

- **Catálogo de nós, versão 9**: a tarefa humana e a aprovação ganham `subject` e `priority`, duas expressões CEL opcionais.
- **`TaskBriefs.of(plan, state, ref, expressions)`**: o que a tarefa aberta leva além do formulário (`TaskBrief`): a apresentação (`TaskPresentation`, com um `Problem` por expressão que não serviu) e os dados do escopo da etapa (`TaskData`), os mesmos que as expressões dela leem. Vazio nos outros tipos de bloco e nas versões anteriores à semântica 4.
- O teto do tamanho não é da lib: quem despacha a tarefa corta e conta.
```

**`apps/backend/process/README.md`**, junto das regras de validação:

```md
A tarefa humana e a aprovação aceitam uma expressão no assunto (`subject`) e outra na prioridade (`priority`). A validação aponta `subject-expression` e `priority-expression` para a expressão mal escrita, o dado que não existe e a constante de outro tipo ou fora de 0 a 10; o tipo do resultado de uma expressão que lê dados só se conhece na execução.
```

**Dashboards** (`infra/terraform/modules/observability-stack/config/`), dois quadros no `grafana-dashboard-runs.json`:

- "Apresentações incompletas" (série): `sum(count_over_time({service_name="run-worker"} |= "Apresentação incompleta" [5m]))`.
- "Tarefas com dados cortados" (série): `sum(count_over_time({service_name=~".*task.*"} |= "Task opened with process data cut" [5m]))`. O valor exato de `service_name` da função do `task-consumer` **não foi conferido**, porque o Floci está parado.

## Dúvidas e riscos, com a recomendação

1. **Tamanho somado.** Cada tarefa cheia leva até 100 KB. A transação do DynamoDB aceita 4 MB e o Temporal, 2 MB por payload: cerca de 20 tarefas cheias abertas no mesmo passo estouram o Temporal antes do DynamoDB. A sessão já registrou que as fatias 10.1 e 10.2 cortam o lote por tamanho; recomendo que esse corte considere os 2 MB do Temporal.
2. **Limites de `instructions` e `expectedResult`.** O desenho não limita os dois. Recomendo 5.000 e 1.000 caracteres, conferidos na publicação. Não implementei.
3. **Tipo do resultado na publicação.** Expressão que lê dado e devolve outro tipo só aparece na execução, como "Apresentação incompleta". Para apontar antes, o `Checked` da porta de expressões precisaria do tipo do resultado.
4. **Motivo no log.** O motivo do erro vem do CEL e pode citar o nome de uma chave (por exemplo, a de um índice calculado), nunca o valor de um campo. Recomendo aceitar.
5. **Migração e prioridade.** A tarefa migrada herda a prioridade da antiga (regra do ADR 0058), mesmo que a versão nova traga outra no desenho. Mantive.
6. **Campos sem conferência** (`uncheckedFields`, ADR 0054). O retrato não diz que um valor passou sem a API responder. Recomendo tratar numa fatia própria, se for preciso.
7. **Volta atrás.** Código anterior a esta fatia não lê o JSON `form` com os campos novos (recusa propriedade desconhecida), o mesmo risco dos campos acrescentados antes. A tarefa aberta com assunto, instruções ou resultado esperado não é lida pela versão antiga; as demais, sim.
8. **Simulação.** A validação cobre os dois campos, mas a resposta da simulação (`apps/backend/process`) não mostra o assunto, a prioridade nem o retrato.
9. **Fora do retrato por construção**: "para cada", Etapa, decisão manual e compensação não levam dados nem apresentação, porque o pedido cobre só tarefa humana e aprovação.
