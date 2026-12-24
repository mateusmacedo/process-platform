# Conferência da parte 9 (#164): Recursos e interação humana

Conferida em 24/12/2026 no checkout principal, branch `main`, commit `8adf06af9`. O levantamento foi feito em `b1bde5205`.
Detalhe por requisito (texto, seção e linha, o que falta por camada, citações): `conferencia-09/conferencia.json`.

## Contagens

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 10           | 8           |
| parcial  | 33           | 35          |
| ausente  | 29           | 29          |
| total    | 72           | 72          |

- O conjunto de ids do JSON é igual ao conjunto de ids da lista da parte (script `confere_ids.py`): nenhum de fora, nenhum repetido.
- Citações de código do JSON: **219 conferidas, 0 não batem** (217 nas linhas dos requisitos e 2 nos pré-requisitos), pelo `check_citations.py`.
- Trechos da especificação dos 72 requisitos: 171 conferidos, 0 não batem, e a linha citada em cada item da lista está entre eles.
- As 178 citações de código do levantamento para a parte continuam batendo na `main`.
- Desde o levantamento, o `apps/backend` e o `src/main` das libs não mudaram (`git diff --stat b1bde5205..8adf06af9`). No código de produção só mudou o painel (arranjo automático, normalização de texto e quadro), sem tocar a parte. Entrou a suíte de conformidade em `packages/process-graph/src/test`.

## Requisitos que mudaram desde o levantamento

### Estado

| Requisito                                                | Antes    | Depois  | Motivo                                                                                                                                                                                                                                      | Citação                                                                                 |
| -------------------------------------------------------- | -------- | ------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| 01:01-430 `ResourceRole.resourceRef` (Common Executable) | atendido | parcial | Nenhum código mudou; é correção de julgamento. O mesmo atributo está parcial em 07:07-042, e o `Resource` que ele deveria referenciar não existe (01:01-425 e 03:03-073). O responsável é papel ou pessoa, só em Tarefa humana e Aprovação. | `Assignee.java:17`, `NodeTypes.java:140`, `NodeTypes.java:149`, `assignee-field.tsx:22` |
| 07:07-162 `PotentialOwner` (elemento)                    | atendido | parcial | Nenhum código mudou; é correção de julgamento. Assumir por papel existe, mas 07:07-160 já registra que `PotentialOwner` não é papel distinto, e o responsável é único. O comportamento de assumir segue atendido em 07:07-163.              | `Assignee.java:17`, `TaskAssignee.java:86`, `HumanTask.java:257`, `task-table.tsx:139`  |

As duas reclassificações são julgamento desta conferência. Se a sessão que orquestra preferir o critério "o comportamento basta", os dois voltam a atendido e as contagens ficam 10, 33 e 29.

### Mesmo estado, com evidência ou "o que falta" diferente

| Requisito             | O que mudou                                                                                                                                            | Citação                                                            |
| --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------ |
| 07:07-140 e 07:07-239 | Ganharam caso na suíte de conformidade                                                                                                                 | `HumanTaskCases.java:30`, `HumanTaskCases.java:33`                 |
| 07:07-146 e 07:07-163 | Registrados na suíte como atendidos sem caso (ciclo de vida é do `task`)                                                                               | `ConformanceCases.java:38`, `ConformanceCases.java:39`             |
| 07:07-148             | Fato que o levantamento não registrava: `instructions` e `expectedResult` são gravados pelo editor e não chegam à tarefa. Camada `worker` acrescentada | `NodeTypes.java:142`, `draft-fields.ts:68`, `EffectViews.java:229` |
| 07:07-152             | Camada `interpretador` acrescentada (leitura dos atributos por expressões)                                                                             | `RunStepData.java:46`                                              |
| 07:07-153             | O `run` já registra quem decidiu; falta oferecer às expressões                                                                                         | `Decision.java:23`, `RunStepData.java:46`                          |
| 07:07-154             | Camada `worker` acrescentada (despacho da prioridade)                                                                                                  | `HumanTask.java:47`                                                |

## Pontos "pede decisão" (1)

**03:03-082, `ResourceParameter` (herança).** Texto da lista: "A especificação diverge: o texto diz que ResourceParameter herda pela relação com RootElement; o XSD (Table 8.63) estende tBaseElement. Recomendação: seguir o XSD; precisa de decisão do mantenedor."

Conferido no texto extraído: linhas 5304 e 5305 (relação com `RootElement`) e linhas 5603 a 5606 (`tResourceParameter` estende `tBaseElement`).

## Perguntas em aberto da parte

### Sem resposta no texto da especificação (2)

1. **tarefas-lacos-recursos#48**: "O name de um ResourceRole tem efeito de execução ou é só rótulo?" Toca 01:01-428 e 07:07-041. Fato: o `tResourceRole` do XSD no texto (linhas 9557 a 9572) não declara `name`; o metamodelo do levantamento (`bpmn.json`) lista `name` em `ResourceRole`.
2. **tarefas-lacos-recursos#50**: "Um HumanPerformer precisa assumir a tarefa ou já é o dono dela?" Toca 07:07-160, 07:07-161 e 07:07-163. Fato: hoje decidir já assume, sem passo de assumir obrigatório (`HumanTask.java:327`).

### Com resposta parcial (6)

3. **07-245**: "Que ciclo de vida a especificação exige de uma UserTask além de criar, atribuir e concluir (assumir, delegar, suspender)?" Resposta parcial: o ciclo de vida é de um task manager; há distribuição, claim com `actualOwner` e conclusão, sob o ciclo de vida de Activity. Delegar e suspender não aparecem na faixa lida. Toca 07:07-140, 07:07-146 e 07:07-152.
4. **07-265**: "resourceRef pode apontar para algo além de papel ou pessoa (grupo, sistema, equipamento)?" Resposta parcial: o texto cita indivíduo, grupo, papel ou posição e organização; não cita sistema nem equipamento (a seção 8.3.12, no requisito 03:03-073, fala em "any other resource"). Toca 03:03-073, 07:07-009, 07:07-042 e 07:07-060.
5. **07-268**: "Que diferença de execução há entre Performer, HumanPerformer e PotentialOwner?" Resposta parcial: nenhum dos dois primeiros tem atributo próprio; só `PotentialOwner` tem comportamento descrito (claim). Toca 07:07-060, 07:07-160, 07:07-161 e 07:07-162.
6. **07-270**: "Com vários ResourceRole, a candidatura é a união deles? Há precedência?" Resposta parcial: todos os `Resources` das expressões vão para a subclasse, com semântica dela; não há precedência definida. Toca 01:01-428, 07:07-009 e 07:07-049.
7. **07-271**: "Que papel um recurso tem em atividade automática?" Resposta parcial: `resources` é atributo de toda Activity; não há comportamento específico para tarefa automática. Hoje Tarefa automatizada e Enviar mensagem só têm o responsável da compensação (`NodeTypes.java:172`). Toca 03:03-073, 03:03-075 e 07:07-009.
8. **08-331**: "Recursos do nível do processo são herdados pelas atividades?" A lista marca resposta parcial, mas a seção 10 responde (linhas 7393 a 7395): os recursos do Process não determinam os das Activities, que é o requisito 04:04-143. Toca 04:04-142 e 04:04-143. Na chamada, os `ResourceRole` da Call Activity substituem os do chamado (linhas 9001 a 9004), assunto da parte 12.

### De outra parte, mas que tocam esta (3)

- **tarefas-lacos-recursos#42** (parte 10): "Cada instância de uma UserTask multi-instância pode ter responsável e prazo próprios?"
- **subprocessos-chamadas-transacoes#45** (parte 12): "O que implementation e renderings determinam na execução de uma GlobalUserTask?" Toca 07:07-147, 07:07-149, 07:07-150 e 07:07-151.
- **subprocessos-chamadas-transacoes#5** (partes 11 e 15): "Um SubProcess pode ter LaneSet próprio, e ele muda quem executa as atividades de dentro?"

## Dependências que a conferência encontrou

- **Parte 8 (#163)**: a Manual Task não existe (07:07-139); a lista de tarefas é a dona dela.
- **ItemDefinition** (partes 1 e 14): não existe na `main`; 03:03-084 e 03:03-133 dependem dele.
- **Lugar do `Resource`**: documento do processo, `process` ou `access` está por decidir. Não é item "pede decisão" da lista, mas bloqueia as fatias de `Resource`.

## O que a plataforma tem hoje para a parte

Caminhos abreviados: `PG` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`; `TASK` = `apps/backend/task/core/src/main/java/dev/processplatform/task/core`; `WORKER` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `PROCESSOS` = `apps/frontend/backoffice/src/app/(painel)/processos`; `SHARED` = `apps/frontend/backoffice/src/shared/process`.

### Catálogo e documento

- Responsável é o par `kind` e `id`: `PG/Assignee.java:17`. Três formas: papel, pessoa e responsável do cartão (`PG/StepAssignee.java:23-25`). A existência não é conferida ali (`PG/Assignee.java:15`).
- Só Tarefa humana e Aprovação declaram o responsável (`PG/NodeTypes.java:140` e `:149`), com instruções, prazo, política de vencimento e campos. Resultado esperado só na Tarefa humana (`PG/NodeTypes.java:142`).
- Outros responsáveis: o da reatribuição por vencimento (`PG/NodeField.java:33-34`) e o da compensação, também em Tarefa automatizada e Enviar mensagem (`PG/NodeField.java:79`, `PG/NodeTypes.java:172`).
- "Papel responsável" é texto livre (`PG/NodeField.java:25`), com o nome da raia como reserva (`PG/RunCompiler.java:114-121`); é descritivo e aparece na simulação, sem atribuir a tarefa.
- O processo não tem recurso: `Graph` é nós, ligações e raias (`PG/Graph.java:18`); o documento é versão 2 (`packages/process-document/.../DocumentReader.java:32`).

### Validação (`process`)

- Aponta responsável inválido (`apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/FieldRules.java:111`).
- A consulta ao `access` é o `GET /me`, de permissões (`apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/rest/AccessClient.java:26`); não há conferência de papel ou pessoa na publicação.

### Execução (`run` e worker)

- A etapa aberta leva o responsável resolvido (`WORKER/EffectViews.java:54`); o responsável do cartão vira pessoa ou fica vazio (`WORKER/EffectViews.java:153`).
- O formulário despachado leva tipo, escolhas, exceções, campos, valores iniciais e item, sem instruções nem resultado esperado (`WORKER/EffectViews.java:228-229`).
- A intervenção reatribui a pessoa, papel ou qualquer membro (`apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/ResolutionAssignee.java:19`, `WORKER/InterpreterWorkflow.java:1513`).

### Tarefas (`task`) e papéis (`access`)

- `TaskAssignee` é pessoa, papel ou qualquer membro (`TASK/domain/model/TaskAssignee.java:17` e `:90`); sem responsável no despacho vira qualquer membro (`apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/Dispatches.java:65`).
- Elegibilidade e assumir: `TASK/domain/model/HumanTask.java:240`, `:257` e `:270`. Reatribuição: `TASK/domain/model/HumanTask.java:296` e `TASK/application/service/AssignTask.java:67`. Caixa por pessoa, papel e sem responsável: `TASK/application/service/ListMyTasks.java:67`.
- Estados próprios da tarefa (`TASK/domain/model/TaskState.java:13-18`). Não há prioridade.
- Papel do `access`: id, nome e permissões (`apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Role.java:14`). Não há grupo, posição nem organização no domínio do `access`.

### Contratos

- `task.dispatched.v1` aceita `person` e `role` (`packages/contracts/schemas/task.dispatched.v1.json:474`).
- O OpenAPI do `task` devolve `assignee` e `claim` (`apps/backend/task/openapi/openapi.yaml:445-446`).

### Painel e e2e

- Escolha do responsável: papel, pessoa, cartão ou qualquer membro (`PROCESSOS/properties/assignee-field.tsx:22-24`). A tabela de campos por bloco põe o responsável em Tarefa humana e Aprovação, e o da compensação também em Tarefa automatizada e Enviar mensagem (`PROCESSOS/model/conversion.ts:16`, `FIELDS_BY_KIND`).
- Caixa de tarefas com Assumir e Reatribuir (`PROCESSOS/tarefas/task-table.tsx:139` e `:164`); a tela é montada dos campos (`SHARED/task-decision-dialog.tsx:200`).
- e2e: `apps/frontend/backoffice-e2e/src/process-task-assignment.spec.ts:85` e `:232`.

### Suíte de conformidade

- Da parte, 13 requisitos estão no índice: 2 com caso (07:07-140 e 07:07-239), 2 registrados sem caso (07:07-146 e 07:07-163) e 9 sem caso (03:03-074, 03:03-077, 03:03-078, 04:04-143, 07:07-049, 07:07-052, 07:07-053, 07:07-055 e 07:07-056). Os outros 59 não são de execução e ficam fora do índice.

## O que não foi conferido

- Nenhum teste, build, e2e ou execução no Floci ou no navegador (fora do escopo: conferência por leitura). "Atendido" é o que o código e os testes existentes mostram, sem rodar.
- Os testes existentes foram citados, não executados.
- A especificação não foi relida inteira: foram conferidos por script os trechos citados de cada requisito e lidas à mão só as seções dos pontos de decisão, das perguntas e das reclassificações. A base é a 2.0 (formal/2011-01-03); a 2.0.2 não foi obtida (P13-06).
- As ausências foram conferidas por busca textual dos termos registrados em `absenceSearch` e pela leitura dos modelos de domínio; um conceito equivalente com outro nome, fora dos arquivos lidos, não seria achado pela busca.
- Nenhuma worktree de `.claude/worktrees/` foi lida: o que a trilha de eventos (partes 1 a 5) está fazendo não entra aqui.
- Os contratos OpenAPI do `process` e do `run` não foram lidos por inteiro; a ausência de recurso neles vem da busca textual.
- O texto "o que falta por camada" é proposta desta conferência a partir do código e da lista, e não decisão de desenho.
