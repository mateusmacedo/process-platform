# Fatia 9.4 reduzida (issue #164), parte de serviço: retorno

**Situação: COMPLETO no código e nos testes escritos, NADA compilado nem testado** (25/12/2026). O pedido proíbe validação, e quem valida é a sessão.

Para a validação passar, três coisas fora da minha lista precisam entrar junto (seção "O que quebra fora da lista"): os dois `node-types.json`, o `openapi.yaml` do `process` e os tipos do catálogo no painel.

## Contrato para o painel

### 1. No desenho (documento do processo)

Campo novo `candidates` no `data` da tarefa humana (`human-task`) e da aprovação (`approval`), opcional, no fim da lista de campos:

```json
{
  "candidates": [
    { "kind": "role", "id": "r-finance" },
    { "kind": "group", "id": "g-compras" },
    { "kind": "card-assignee" }
  ]
}
```

| `kind`          | O que é                 | `id`                                 |
| --------------- | ----------------------- | ------------------------------------ |
| `person`        | Pessoa                  | id interno da pessoa                 |
| `role`          | Papel do workspace      | id do papel                          |
| `group`         | Grupo                   | id do agrupamento                    |
| `position`      | Cargo                   | id do agrupamento                    |
| `unit`          | Unidade                 | id do agrupamento                    |
| `card-assignee` | O responsável do cartão | não leva `id` (nem `null` com texto) |

Os nomes `group`, `position` e `unit` são os que o `task` já usa em `CandidateRequest`.

- **Sem o campo**: vale o `assignee`, como hoje; sem nenhum dos dois, a tarefa é de qualquer membro.
- **Com o campo**: valem só os candidatos. O `assignee` não pode ir junto (é problema na validação). Ao trocar de um modo para o outro, o editor tira o campo antigo do `data`.
- **`candidates: []`** quer dizer "escolhi candidatos e ainda não disse nenhum": é problema na validação e não publica. Para voltar a "qualquer membro", tire o campo.
- Não existe `anyone` no desenho. "Qualquer membro" é a falta dos dois campos.
- `assignee` continua lido e aceito. O vencimento (`expiryAssignee`) e a compensação (`compensationAssignee`) mantêm a forma de hoje. Quando dizem o responsável do cartão e o cartão não tem um: no vencimento, a etapa que usa `candidates` reabre para os candidatos dela, e a que não usa, para qualquer membro; na compensação, a tarefa é de qualquer membro.

No catálogo (`node-types.json`), o campo entra depois de `priority`, nos dois tipos de nó; a versão do catálogo continua 9:

```json
{
  "name": "candidates",
  "type": "candidates",
  "required": false,
  "requirement": "optional"
}
```

O tipo `candidates` é novo. O `block-catalog.spec.ts` e o `block-catalog-test-kit.ts` do painel enumeram os tipos e precisam dele.

### 2. Validação (respostas do `process`)

Todos são erro (impedem publicar), presos ao nó, com `field: "candidates"`, `itemId: null` e a chave `<código>:<nó>`. Sai no máximo um de cada por nó.

| Código                     | Quando                                                         | Mensagem                                                   |
| -------------------------- | -------------------------------------------------------------- | ---------------------------------------------------------- |
| `empty-candidates`         | a lista está vazia                                             | `<nó>: indique ao menos um candidato.`                     |
| `invalid-candidates`       | tipo desconhecido, sem `id`, ou responsável do cartão com `id` | `<nó>: há um candidato inválido.`                          |
| `duplicate-candidates`     | o mesmo tipo e o mesmo `id` duas vezes                         | `<nó>: há um candidato repetido.`                          |
| `too-many-candidates`      | mais de 20                                                     | `<nó>: a tarefa aceita até 20 candidatos.`                 |
| `candidates-with-assignee` | `candidates` e `assignee` no mesmo bloco                       | `<nó>: use os candidatos ou o responsável, e não os dois.` |

O `process` não consulta o diretório: papel, pessoa e agrupamento são conferidos só na forma, como o papel e a pessoa já são hoje. Quem mostra que a referência não existe mais é o painel, ao não achar o nome.

### 3. Simulação

Cada etapa aberta ganha `candidates`:

- `null` quando o desenho não usa candidatos (hoje a resposta também não mostra o `assignee`);
- a lista `[{ "kind": "role", "id": "r-finance" }, { "kind": "card-assignee", "id": null }]` quando usa. A simulação não tem cartão, então o responsável do cartão aparece como tal, sem virar pessoa.

A resposta REST já devolve o campo (`SimulationOpenStepResponse.java`).

### 4. Execução (linha do tempo e `task.dispatched.v1`)

O corpo do `task.dispatched.v1`, que a linha do tempo da execução mostra, ganha `candidates`, opcional:

- **falta**: vale o `assignee`; sem ele também, é de qualquer membro (o comportamento de hoje);
- **`[]`**: NINGUÉM responde pela tarefa. É o caso para a linha do tempo dizer, por exemplo: `Tarefa aberta sem candidato: indique quem a faz`;
- **lista**: `[{ "kind": "person", "id": "p-ana" }, { "kind": "unit", "id": "u-sul" }]`. O `card-assignee` já chega como `person`; a mesma pessoa não se repete.

Com `candidates`, o `assignee` não vem.

### 5. Tarefa (API do `task`)

`TaskResponse.candidates` já é uma lista e passa a poder vir **vazia** (`[]`): ninguém responde por ela. Nesse caso:

- só quem tem `tasks:assign` a vê, na lista do workspace e na do quadro; ela não está na caixa ("Minhas tarefas") de ninguém;
- `eligible` é falso para todos, inclusive para quem tem `tasks:assign`: assumir e decidir respondem com a recusa de hoje para quem não é candidato;
- indicar alguém pela rota de hoje (`candidates` de 1 a 20) põe a tarefa na caixa dos indicados. Indicar lista vazia continua recusado.

A falta de candidato não é `anyone`: `[{ "kind": "anyone", "id": null }]` continua querendo dizer qualquer membro. A tela precisa distinguir os dois.

### 6. O que a pessoa vê quando a referência não existe mais

- **No desenho**: a validação do serviço não acusa. Ela já não acusa o papel nem a pessoa que saíram; o painel é que não acha o nome.
- **Na execução**: a tarefa nasce com o candidato que ninguém satisfaz. Se havia outros candidatos, eles a veem. Se era o único, ela não aparece na caixa de ninguém, e só quem tem `tasks:assign` a vê e indica outra pessoa.
- **Nesse caso não há aviso**: o `candidates` da tarefa não vem vazio, não sai o `WARN`, e `UnassignedTasks` grava 0, porque o `run` e o `task` não conferem o diretório ao abrir. A tela pode avisar quando nenhum candidato tem nome conhecido.

## Autorizações e as provas pedidas

O líder autorizou por mensagem: `packages/run-persistence/src/**` (só o responsável e os candidatos), `SimulationOpenStepResponse.java` com o teste dele, e as duas mudanças no `InterpreterWorkflow.java`. O `openapi.yaml` ficou com ele. Editei `run-persistence` e a resposta da simulação antes de a mensagem chegar, com base no registro do relatório de decisões (`6fd8c22d`); a mensagem confirmou.

| Condição                                                             | Testes (escritos, ainda não rodados)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| -------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Migrada com `candidates: []` continua sem ninguém                    | `InterpreterWorkflowCandidatesTest.theMigratedTaskOfNobodyIsStillOfNobody`; `DispatchedCandidatesTest.theEmptyListIsOfNobodyAndNotAnAbsence` e `theReanalysisTakesTheCandidatesOfTheOpenTaskToTheNewRun`; `RunMigrationAnalyzerTest.theEntryKeepsTheCandidatesOfTheTaskEvenWhenItIsOfNobody`; `TaskCandidateBodiesTest.readsBackTheCandidatesOfTheResumeEntry`; `HumanTaskCandidatesTest.theTaskOfTheNewVersionInheritsThatNobodyAnswersForIt`                                                                                 |
| Migrada sem o campo segue como hoje                                  | `InterpreterWorkflowCandidatesTest.theMigratedTaskWithoutCandidatesStaysWithoutThem`; `DispatchedCandidatesTest.aBodyWithoutTheListHasNoCandidates`; `TaskCandidateBodiesTest.anEntryStoredBeforeTheCandidatesHasNone`                                                                                                                                                                                                                                                                                                         |
| Desenho com `candidates` e sem `assignee` não abre a qualquer membro | **Provado na abertura**, na retomada por migração e no vencimento, com ou sem `expiryAssignee`: `InterpreterWorkflowCandidatesTest.theTaskOfACardWithoutAnAssigneeOpensToNobodyWithAWarning` e `theReassignmentPolicyWithoutAValidAssigneeKeepsTheCandidates`, e os dois da reatribuição ao cartão, abaixo; `TaskCandidateBodiesTest.writesTheEmptyListOfTheTaskOfNobody`; `DispatchCandidatesTest.theMessageWithoutCandidatesIsOfAnyMemberAndTheEmptyListIsOfNobody`. **Duas exceções mantidas por decisão sua**: veja abaixo |

### Onde o "nunca" ainda não vale (decidido pelo líder)

Eram três caminhos em que a tarefa de um desenho com `candidates` ainda chegava a qualquer membro. Um foi corrigido, e dois ficam por decisão sua:

1. **Vencimento com `expiryAssignee` "responsável do cartão", num cartão sem responsável: CORRIGIDO.** A etapa que usa `candidates` reabre para os candidatos dela; se o único era o do cartão, continua de ninguém, e o `WARN` sai de novo na reabertura. A etapa sem `candidates` segue como hoje: reabre a qualquer membro. A mudança é só na condição de `Incidents.reassignByPolicy`. Testes em `InterpreterWorkflowCandidatesTest`, escritos e ainda não rodados:
   - `theReassignmentToACardWithoutAnAssigneeKeepsTheCandidates`: com candidatos, reabre para eles;
   - `theReassignmentToACardWithoutAnAssigneeKeepsTheTaskOfNobody`: o do cartão era o único candidato, e a lista continua vazia;
   - `theStepWithoutCandidatesStillReopensToAnyMemberInThatCard`: sem candidatos, nada muda.
2. **Compensação sem quem desfaz que valha, num cartão sem responsável: MANTIDO.** A tarefa que desfaz a etapa abre a qualquer membro (`EffectViews.compensationStarted`, ADR 0043).
3. **Incidente resolvido com "Qualquer membro com a permissão": MANTIDO.** É a escolha explícita de quem resolve (`Incidents.reassignByResolution`).

Fora deles, a tarefa de qualquer membro que migra para um desenho com `candidates` continua de qualquer membro, como você pediu (A7).

## Arquivos por projeto

`(novo)` marca o arquivo criado. Os caminhos Java omitem `src/main/java/...` e `src/test/java/...`.

| Projeto                                 | Código                                                                                                                                                                                         | Testes                                                                                                                                                                                               |
| --------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `packages/process-graph`                | `Candidate`, `StepCandidate`, `StepCandidates` (novos); `FieldType`, `NodeField`, `NodeTypes`, `NodeData`, `Semantics`, `RunStep`, `RunOpenStep`, `RunOpenSteps`, `ResumeEntry`                | `CandidateTest` (novo); `NodeTypesTest`, `SemanticsTest`, `RunOpenStepsTest`, `conformance/HumanTaskCases`                                                                                           |
| `packages/process-document`             | `DocumentValues`, `DocumentValueWriter`                                                                                                                                                        | `CandidatesDocumentTest` (novo)                                                                                                                                                                      |
| `apps/backend/process/core`             | `CandidateRules` (novo); `FieldRules`, `CanonicalGraph`                                                                                                                                        | `CandidateRulesTest` (novo); `GraphHashTest`, `SimulationTest`                                                                                                                                       |
| `apps/backend/run/core`                 | `TaskCandidate`, `TaskCandidates` (novos); `InterpreterEffect`, `RunFact`, `ProcessRun`, `RunMigrationAnalyzer`                                                                                | `TaskCandidatesTest` (novo); `RunMigrationAnalyzerTest`                                                                                                                                              |
| `apps/backend/run/worker`               | `CandidateViews`, `DispatchedCandidates` (novos); `EffectView`, `EffectViews`, `EffectTranslation`, `Incidents`, `InterpreterWorkflow` (duas mudanças), `ProcessMigrationReanalysis`           | `CandidateViewsTest`, `InterpreterWorkflowCandidatesTest`, `DispatchedCandidatesTest` (novos)                                                                                                        |
| `packages/contracts`                    | `schemas/task.dispatched.v1.json`, `README.md`                                                                                                                                                 | exemplos novos: `valid/human-task-with-candidates.json`, `valid/human-task-without-any-candidate.json`, `invalid/unresolved-card-candidate.json`                                                     |
| `packages/outbox`                       | `MetricLines` (a constante `UNASSIGNED_TASKS`)                                                                                                                                                 |                                                                                                                                                                                                      |
| `apps/backend/task`                     | `core`: `TaskCandidates`, `TaskDispatch`, `HumanTask`, `TaskFact`; `consumer`: `DispatchCandidates` (novo), `Dispatches`; API: `TaskResponse` (só Javadoc); `README.md` e `consumer/README.md` | `HumanTaskCandidatesTest`, `DispatchCandidatesTest`, `UnassignedTaskResourceTest` (novos); `TaskSamples`, `TaskCandidatesTest`, `OpenTaskTest`, `ListTasksTest`, `ListMyTasksTest`, `AssignTaskTest` |
| `packages/task-persistence`             | `CandidateItem`, `TaskItem`, `EventBodies`, `DynamoTasks`, `README.md`                                                                                                                         | `TaskItemTest`, `CandidateItemTest`, `EventBodiesTest`, `DynamoTasksMetricTest`                                                                                                                      |
| `packages/run-persistence` (autorizado) | `TaskCandidateBodies` (novo); `EventBodies`, `MigrationVerdicts`                                                                                                                               | `TaskCandidateBodiesTest` (novo)                                                                                                                                                                     |
| `apps/backend/process` (autorizado)     | `SimulationOpenStepResponse`                                                                                                                                                                   | `SimulationCandidatesTest` (novo)                                                                                                                                                                    |

**As duas mudanças no `InterpreterWorkflow.java`** (aprovadas pelo líder): em `briefed`, uma linha que chama `CandidateViews.report(...)`, o `WARN`; em `waitFor`, o ramo da retomada passa por `CandidateViews.offered(...)`, para a tarefa migrada manter os candidatos.

**Testes que já existiam e mudaram de sentido**, com o motivo:

- `TaskCandidatesTest.refusesNoCandidateOrMoreThanTheLimit` virou `refusesMoreThanTheLimit`: a lista vazia passou a ser válida. A recusa de indicar ninguém continua, agora na reatribuição (`HumanTaskCandidatesTest.theIndicationSaysAtLeastOneCandidate`).
- `EventBodiesTest` do `task-persistence`: o corpo esperado do `task.opened.v1` ganhou `candidateCount`.
- `NodeTypesTest`: o teste do assunto e da prioridade passou a cobrir os candidatos, e a lista de campos da aprovação ganhou o campo novo.

**Onde a diferença entre a falta e a lista vazia está provada**: contrato (um exemplo válido de cada), grafo (`HumanTaskCases`, `RunOpenStepsTest`), histórico do Temporal (`CandidateViewsTest.theHistoryTellsNobodyFromTheStepWithoutCandidates`), núcleo do `run` (`TaskCandidatesTest`), mensagem gravada (`TaskCandidateBodiesTest`), migração (`DispatchedCandidatesTest`, `RunMigrationAnalyzerTest`), consumidor (`DispatchCandidatesTest`), núcleo do `task` (`HumanTaskCandidatesTest`) e item no DynamoDB (`TaskItemTest`).

## Decisões

**A1. Como representar "não usa candidatos" e "ninguém".** Opções: (a) lista que pode ser `null`; (b) lista e uma marca à parte; (c) um tipo próprio (`StepCandidates`, `TaskCandidates`), que falta quando não se usa e fica vazio quando é ninguém. **Escolhida**: (c). **Por quê**: em (a), o hábito de trocar `null` por lista vazia apagaria a diferença, que é o maior risco da fatia, e o Sonar acusa o método de lista que devolve `null`; em (b) os dois campos podem se contradizer.

**A2. Histórico do Temporal.** Opções: (a) omitir o campo só quando é `null`; (b) omitir também o vazio. **Escolhida**: (a). **Por quê**: em (b), a tarefa de ninguém voltaria como "de qualquer membro". O histórico anterior não tem o campo e dá `null`.

**A3. `candidates` e `assignee` juntos na mensagem.** Opções: (a) o esquema proíbe; (b) o consumidor dá preferência a `candidates`. **Escolhida**: (b). **Por quê**: o `run` nunca manda os dois, e recusar a mensagem deixaria a etapa sem tarefa. O desenho continua proibindo os dois (D15).

**A4. `candidates` que não é uma lista** (inclusive `null`). Opções: (a) ler como falta; (b) recusar. **Escolhida**: (b), a mensagem volta à fila. **Por quê**: ler como falta abriria a tarefa a todos.

**A5. O que a validação confere.** Opções: (a) só a forma; (b) consultar o diretório. **Escolhida**: (a). **Por quê**: é o que o `process` faz hoje com a pessoa e o papel; ele não consulta o `access`.

**A6. Candidatos em bloco que não os usa.** Opções: (a) problema novo; (b) ignorar. **Escolhida**: (b). **Por quê**: o interpretador só os lê na tarefa humana e na aprovação.

**A7. Tarefa aberta que migra de versão.** Opções: (a) valem os candidatos do desenho novo; (b) valem os da tarefa aberta. **Escolhida**: (b), lidos do último `task.dispatched.v1` da linha do tempo. **Por quê**: é como o `assignee` já migra. Se a tarefa não usava candidatos, vale o responsável dela, e não o desenho novo.

**A8. Vencimento com reatribuição que não dá em ninguém.** Vale para o desenho sem `expiryAssignee` válido e para o que diz o responsável do cartão num cartão sem um. Opções: (a) seguir o caminho de hoje; (b) reabrir para os candidatos, quando a etapa os usa. **Escolhida**: (b); o segundo caso foi decidido pelo líder em 25/12/2026. **Por quê**: (a) abriria a qualquer membro uma tarefa que diz quem a faz. Com um `expiryAssignee` que dá em alguém, e na etapa sem candidatos, nada mudou.

**A9. Motivo do `WARN`.** Opções: (a) um motivo só; (b) dois: `card_without_assignee`, quando o responsável do cartão era o único candidato, e `no_candidate`, nos outros casos, como a tarefa que migra já sem candidato. **Escolhida**: (b). **Por quê**: o motivo diz se o acerto é no cartão. A linha: `Tarefa sem candidato run=<id> ativação=<token> etapa=<id> motivo=<motivo>`. No replay ela não se repete, porque o log é o do Temporal.

**A10. Quantos candidatos no `task.opened.v1`.** Opções: (a) `candidateCount` só no corpo gravado; (b) criar esquema em `packages/contracts`. **Escolhida**: (a). **Por quê**: o fato é interno do `task` e não tem esquema; criá-lo o publicaria. "Qualquer membro" conta 1; só a de ninguém conta 0.

**A11. A medida.** `UnassignedTasks`, com a propriedade `stepKind`, gravada depois do commit da criação. Opções: (a) gravar só o 1; (b) 1 no vazio e 0 nas outras. **Escolhida**: (b), a do pedido. A soma conta as tarefas sem candidato, e a média dá a proporção. Limite: duas entregas simultâneas da mesma mensagem podem contar duas vezes, porque a que perde a disputa recebe a tarefa gravada como se fosse dela; o `HumanWaitTime` já tem o mesmo limite.

**A12. Item da tarefa de ninguém no DynamoDB.** Opções: (a) não gravar nada; (b) gravar `candidateKeys` vazia e ficar fora do índice da caixa. **Escolhida**: (b). **Por quê**: em (a) a leitura a tomaria pela tarefa antiga, que é de qualquer membro.

**A13. Uma pessoa só como candidata.** A tarefa não nasce reservada para ela (D12 do desenho). **Por quê**: não está no pedido reduzido. Veja as dúvidas.

**A14. READMEs.** Acertei as frases que ficariam falsas nos quatro READMEs da lista. Nas duas tabelas, o texto novo tem a largura do antigo, para não realinhar as outras linhas.

## O que não foi testado

- **Nada foi compilado.** Conferi só por leitura e por um roteiro próprio (largura de 80 colunas, import sem uso ou repetido, espaço no fim). O Spotless ainda não passou nos arquivos.
- Os exemplos do contrato foram só lidos como JSON; o Ajv não rodou.
- O replay dos históricos gravados (`RecordedHistoriesReplayTest`) não rodou. Pela leitura, as versões antigas não têm o campo e seguem o caminho de antes.
- Nada rodou no Floci.

Sugiro começar por `process-graph`, `process-document`, `run-core`, `run-persistence`, `run-worker`, `process-core`, `process`, `task-core`, `task-persistence`, `task-consumer`, `task` e `contracts`.

## O que quebra fora da lista

1. **`apps/backend/process/src/test/resources/node-types.json`** e **`apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`** (hoje iguais). `NodeTypesResponseTest` falha até isto entrar. Nos dois tipos, `human-task` e `approval`, logo depois do objeto de `priority` (linhas 454 a 458 e 565 a 569), com a vírgula no fim dele:

```json
{
  "name": "candidates",
  "type": "candidates",
  "required": false,
  "requirement": "optional"
}
```

2. **`apps/backend/process/openapi/openapi.yaml`**. O build do Quarkus o regrava (`store-schema-directory=openapi`); prefira o que ele gerar. O esperado: um esquema `Candidate` e, no fim de `SimulationOpenStepResponse`:

```yaml
Candidate:
  type: object
  properties:
    kind:
      type: string
    id:
      type:
        - string
        - 'null'
```

```yaml
candidates:
  type:
    - array
    - 'null'
  items:
    $ref: '#/components/schemas/Candidate'
```

3. **Painel**: o tipo `candidates` no catálogo (`block-catalog.spec.ts`, `block-catalog-test-kit.ts`), o tipo gerado do contrato do `process` e o campo na simulação.
4. **`apps/frontend/backoffice/src/shared/process/timeline-text.ts`**, linha 246: sem mudança, a linha do tempo diz "à espera de uma pessoa" também na tarefa de ninguém, e o pedido quer o caso visível ali. O corpo já traz `candidates: []`. Sugestão: `Etapa "<nome>" sem candidato: indique quem a faz`.
5. **`ValidationParityTest`** (`JAVA_ONLY`): só se alguma fixture passar a ter candidatos com problema. Os códigos são os cinco da seção 2.
6. **`openapi.yaml` do `task`**: nada a mudar. `TaskResponse.candidates` já é lista, e a indicação continua com ao menos um.

## Junção com a `origin/main`

A branch `feat/GH-182-bpmn-messages` não existe mais, e a `origin/main` local (`24d72140`) está 94 commits à frente da base. Simulei a junção de cada arquivo meu em cópias no scratchpad, sem tocar no repositório. Conflitos em que a minha parte entra:

| Arquivo                                        | Como juntar                                                                                                                                                                                                                                                                                |
| ---------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `ResumeEntry`                                  | Os dois lados acrescentaram um componente no fim. Forma final: `..., uncheckedFields, List<RunKeyValue> keys, StepCandidates candidates`. **Cuidado**: os dois criaram o mesmo construtor auxiliar de 10 argumentos; fica um só, que passa `List.of(), null`. Mantenha o de 11 com `keys`. |
| `RunMigrationAnalyzer.entryFor`                | `remapped.uncheckedFields(), input.run().correlationKeys(), candidatesFor(input, activation)`                                                                                                                                                                                              |
| `MigrationVerdicts`                            | Os dois componentes no `ResumeEntryEntry`, `keys` antes de `candidates`, e o mesmo em `resumeEntry` e `resumeOf`                                                                                                                                                                           |
| `ProcessMigrationReanalysis.reanalyze`         | A assinatura de lá, com `correlationId`, e o miolo daqui: `dispatchOf` no lugar de `assigneeOf`, com os dois `flatMap`                                                                                                                                                                     |
| `Semantics`, `SemanticsTest`, `SimulationTest` | Ficam os dois lados                                                                                                                                                                                                                                                                        |

Depois da junção, três testes meus precisam de acerto: `InterpreterWorkflowCandidatesTest` e `TaskCandidateBodiesTest` passam `List.of()` antes dos candidatos no `ResumeEntry`; `DispatchedCandidatesTest` ganha o `correlationId` em `reanalyze`, `levelOf` e `find`. `NodeTypes`, `NodeTypesTest` e `RunStep` também conflitam, mas sem relação com esta fatia (versão do catálogo e `closesCycle`).

**Ordem de implantação**: `task` (API e consumidor) antes do `run`. O consumidor antigo ignora `candidates` e abriria a tarefa a qualquer membro.

## Textos prontos

### ADR 0058

No item 7, trocar "A tarefa tem de 1 a 20 candidatos" por "A tarefa tem até 20 candidatos" e o trecho "A tarefa nasce com um só, porque o `task.dispatched.v1` não mudou: ele leva uma pessoa, um papel ou nenhum responsável, e sem responsável vale qualquer membro. Os vários entram pela reatribuição" por:

> A tarefa nasce com os candidatos do desenho, que o `task.dispatched.v1` leva em `candidates`; sem esse campo, ela nasce com o responsável único (`assignee`) ou, sem ele, para qualquer membro. A reatribuição

(a frase segue como está: "(`tasks:assign`), que troca a lista inteira e solta a tarefa de quem a assumiu", sem o "que").

Item novo, no fim da seção:

> **A lista vazia é de ninguém, e a falta dela é de qualquer membro.** O desenho da tarefa humana e da aprovação diz um ou mais candidatos: pessoa, papel, grupo, cargo, unidade ou o responsável do cartão, que o `run` troca pela pessoa ao abrir. Se o cartão não tem responsável, valem os outros candidatos; se não havia outro, a tarefa abre com a lista vazia. Ela não está na caixa de ninguém, nem quem a distribui pode assumi-la sem antes indicar alguém, e só quem tem `tasks:assign` a vê. O `run-worker` escreve o `WARN` "Tarefa sem candidato", a linha do tempo guarda a lista vazia, o `task.opened.v1` traz `candidateCount` 0 e a medida `UnassignedTasks` conta 1. Vale para versões publicadas com a semântica 4 em diante. O candidato que não existe mais no diretório não é conferido na abertura: ninguém o satisfaz, e a tarefa não conta como vazia.

### Guias

Linha para a tabela "Medidas de negócio (EMF)" de `docs/guides/observabilidade-de-recurso-novo.md`, depois de `HumanWaitTime` (o formatador alinha):

```md
| `UnassignedTasks` | número | | `stepKind` | [DynamoTasks.java:161](../../packages/task-persistence/src/main/java/dev/processplatform/task/persistence/DynamoTasks.java#L161) (`metrics.count(MetricLines.UNASSIGNED_TASKS,`) |
```

O link de `HumanWaitTime` na mesma tabela aponta para a linha 241 do `DynamoTasks.java`, que andou com esta mudança.

Linha para `docs/guides/desempenho-e-recursos.md`, depois de `HumanWaitTime`:

```md
| `UnassignedTasks` | `task` | Tarefa criada: 1 na que ninguém pode assumir, 0 nas outras |
```

### `apps/backend/process/README.md`

Linha para a tabela de campos do catálogo:

```md
| `candidates` | tarefa humana e aprovação, depois de `priority` | Quem pode assumir a tarefa, no lugar de `assignee`: até 20 entre pessoa, papel, grupo, cargo, unidade e o responsável do cartão; a tarefa abre para a união deles | `empty-candidates`, `invalid-candidates`, `duplicate-candidates`, `too-many-candidates`, `candidates-with-assignee` |
```

### O quadro da medida

**Não existe dashboard de tarefas.** Os cinco do Grafana são Serviços, Serviço, Logs, Execução e o da pilha. O texto abaixo segue o formato do dashboard "Execução" (`grafana-dashboard-runs.json`) e cabe nele, embaixo dos atuais:

```json
{
  "id": 8,
  "type": "timeseries",
  "title": "Tarefas sem candidato",
  "description": "Tarefas que abriram sem ninguém que possa assumi-las; quem distribui as tarefas precisa indicar alguém.",
  "datasource": { "type": "loki", "uid": "loki" },
  "gridPos": { "x": 0, "y": 24, "w": 8, "h": 9 },
  "targets": [
    {
      "refId": "A",
      "expr": "sum by (etapa) (sum_over_time({service_name=\"task-consumer\"} |= `CloudWatchMetrics` | regexp `\"Name\":\"(?P<medida>\\w+)\"` | medida=~`UnassignedTasks` | json etapa=\"stepKind\", tarefas=\"UnassignedTasks\" | unwrap tarefas | __error__=`` [$__auto]))",
      "datasource": { "type": "loki", "uid": "loki" },
      "queryType": "range",
      "legendFormat": "{{etapa}}"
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

A consulta não foi executada. O `service_name` é `task-consumer` porque é ele quem cria a tarefa, e o coletor tira o nome do grupo de log da Lambda.

## Dúvidas, com a minha recomendação

**Todas respondidas pelo líder em 25/12/2026, com a recomendação mantida**: não nasce assumida, o quadro vai no painel "Execução" e o cartão filho fica como está.

1. **Uma pessoa só como candidata deveria nascer com a tarefa já assumida (D12)?** Recomendo não, por ora: o pedido reduzido não cita, e hoje a tarefa com uma pessoa em `assignee` também não nasce assumida.
2. **Onde fica o quadro da medida, sem dashboard de tarefas?** Recomendo no "Execução", com o texto acima.
3. **Cartão filho que conclui uma tarefa de ninguém.** Quando a pessoa leva o cartão filho à coluna de conclusão, o `board` confere o `tasks:complete` dela, e o `task` conclui a tarefa sem conferir se ela é candidata (`HumanTask.decide` sem `Caller`). Isso já é assim hoje, e vale também para a tarefa de ninguém. Recomendo manter.
