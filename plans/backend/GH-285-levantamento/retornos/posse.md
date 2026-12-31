# Retorno: política e posse (GH-285, passo 1.1)

Base conferida: `main` em `d53da60bb`, em 31/12/2026, só por leitura. Nada foi compilado, testado nem executado.
Partes: 2 (#287), 3 (#288) e 4 (#289). Correções da milestone 38: #324 e #327.

Caminhos abreviados:

- `task/core` = `apps/backend/task/core/src/main/java/dev/processplatform/task/core`
- `persist` = `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`
- `graph` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`
- `doc` = `packages/process-document/src/main/java/dev/processplatform/process/document`
- `process/core` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core`
- `run/core` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core`
- `board/core` = `apps/backend/board/core/src/main/java/dev/processplatform/board/core`
- `painel` = `apps/frontend/backoffice/src`

## 1. Resumo

- A lógica de posse (`TaskClaim`, `Actor`, herança e rotas) está como o plano de 29/12 descreveu. #324 e #327 continuam abertas e sem commit.
- A operação assistida nasceu inteira depois do plano. A proposta dela **não consegue ligar um agente numa etapa**, mas o painel e o `process` descartam um campo de bloco que não conhecem: a ordem de entrega passa a ser obrigatória.
- Há três caminhos de hoje que tiram ou concluem a tarefa sem olhar quem é o titular, e que as issues não previram: o cartão filho, o reatribuir com `tasks:assign` e a supervisora que reassume sem ser elegível.
- Seis decisões são do mantenedor (seção 10).
- Nos relatórios GH-275 e GH-313 não há desenho registrado para #324 nem #327: o GH-313 só as ordena antes da 36 (entrada 7).

## 2. O que mudou desde 29/12 (`4dcfaefb8..d53da60bb`, 285 commits)

| Área                        | Commits                        | O que afeta                                                                                                                                                                                                                         |
| --------------------------- | ------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `apps/backend/task`         | 12 (72 arquivos, +2670/-286)   | Conferência de campo com recibo e chave (`FieldCheckReceipts`, `CheckTaskField`), 503 `access_unavailable`, arquivos de grupo (`DecisionFiles`, `TaskForm`). `HumanTask` mudou 1 linha; `TaskClaim`, `Actor` e a posse não mudaram. |
| `packages/task-persistence` | 8 (14 arquivos, +487/-29)      | Recibos e log da outbox.                                                                                                                                                                                                            |
| `packages/process-graph`    | 10 (39 arquivos, +1654/-382)   | Grupo repetido com listas, arquivos, conferência e regra (`de27567cf`); "quais etapas sempre rodam antes de outra" (`3ec42416e`), que serve à conferência dos campos lidos pelo agente.                                             |
| `packages/process-document` | 1 (+17)                        | Sem efeito na política.                                                                                                                                                                                                             |
| `apps/backend/process`      | 21 (188 arquivos, +9754/-1221) | Gravação com chave, restauração, conjuntos de exemplo, 503 do `access`, recusa de condição com opção ausente.                                                                                                                       |
| `apps/backend/run`          | 24 (183 arquivos, +7506/-540)  | Sem mudança no caminho dos candidatos.                                                                                                                                                                                              |
| `task.dispatched.v1.json`   | 1 (+126/-6)                    | O `body` segue sem `additionalProperties: false`: campo opcional novo cabe.                                                                                                                                                         |
| `task.decided.v1.json`      | 1 (+58/-2)                     | Referências de arquivo nos valores.                                                                                                                                                                                                 |
| `apps/backend/assistance`   | 23 (361 arquivos, novo)        | Três superfícies novas para a posse: proposta de desenho, ajuda para preencher e explicação do caminho.                                                                                                                             |

## 3. Parte 2 (#287): política na etapa

### 3.1 O que está pronto e o modelo a seguir

O par "candidatos" (ADR 0058) percorre todas as camadas e é o arquivo-modelo.

| Passo e camada              | Onde                                                                                                                                   | O que a política precisa                                                                                                                                             |
| --------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 2.2, campo do bloco         | `graph/NodeField.java` (`CANDIDATES`, L113), `graph/NodeTypes.java:171-190` (tarefa humana e aprovação), `graph/NodeData.java:146-149` | Campo novo só em tarefa humana. Aprovação fica de fora do `NodeTypes`.                                                                                               |
| 2.2, leitura e gravação     | `doc/DocumentValues.java:58,238-253`; `doc/DocumentValueWriter.java:56` (o `default` lança)                                            | Casos novos nos dois.                                                                                                                                                |
| 2.3, regra de forma         | `process/core/domain/model/CandidateRules.java:23-52`, ligada em `FieldRules.java:46`                                                  | Regra irmã (`AgentPolicyRules`): etapa com escolha de saída, campo que não existe, modo, ações.                                                                      |
| 2.3, publicação             | `process/core/application/service/PublishVersion.java:124-143` (leituras antes), `155-166` (validação e gravação)                      | Ler o cadastro de agentes junto de versões chamadas, conexões e colaboração, e passar ao `GraphValidator`.                                                           |
| 2.3, comparação de revisões | `process/core/domain/model/RevisionDiff.java:92-113`                                                                                   | Sai de graça: ela percorre `NodeField.values()` e usa `changeText()`.                                                                                                |
| 2.3, semântica              | `graph/Semantics.java:30` (`CURRENT` = 6)                                                                                              | Sétima semântica e predicado próprio. Nenhum outro plano reserva o número 7 (busca em `plans/backend` e `docs/adr`).                                                 |
| 2.4, execução               | `graph/RunStep.java:485-487`, `graph/RunOpenSteps.java:95-115`, `graph/RunOpenStep.java`, `graph/ResumeEntry.java:36-77`               | Levar a política também na retomada e na migração.                                                                                                                   |
| 2.4, despacho               | `run/core/domain/model/ProcessRun.java:1004-1009`, `RunFact.java:699-718`                                                              | Campo opcional em `TaskDispatched` e no esquema, com exemplo.                                                                                                        |
| 2.5, consumo                | `apps/backend/task/consumer/.../adapters/in/queue/Dispatches.java`                                                                     | Lê `JsonNode` por nome (L58-235), sem validação de esquema nos arquivos da fila lidos: campo novo é ignorado até ele aprender a ler; guardar a política na abertura. |

Cuidados:

- A tarefa de compensação (`ProcessRun.java:1236`) já sai sem candidatos, e a atividade avulsa não vem do desenho: as duas ficam sem política.
- `run/worker/adapters/out/migration/DispatchedCandidates.java:31` relê o último despacho na reanálise de migração; a política precisa do mesmo tratamento se a reanálise a usar.
- `processData` (dados das etapas anteriores, `{inputs, steps}`) é o lugar de onde vem a `reason` do piloto. Ele é opcional e limitado a 100 KB (esquema `task.dispatched.v1.json`): o passo 2.1 precisa definir como um campo lido é referenciado (etapa e chave) e o que acontece quando o dado não coube.
- O `GraphCheck` é usado também na validação e na simulação (critério de aceite). Hoje a publicação só exige `processes:publish` (`PublishVersion.java:85-87`).
- O `process` já consulta o `access`, mas só `GET .../me` (`adapters/out/rest/AccessClient.java:25-26`). A lista de agentes depende da rota da parte 1.

### 3.2 A proposta da operação assistida pode ligar um agente? Não

- A lista de operações é um enum fechado (`addStep`, `insertStep`, `addBranch`, `addField`, `connect`, `setBranchComparison`, `setFieldRule`, `setDefaultBranch`, `setAssignee`, `setDeadline`): nenhuma grava nem tira política.
- O recorte do desenho que vai ao modelo é lista do que entra (`SharedDesign.java:30-58`): propriedade nova fica de fora até alguém a pôr lá. Manter assim.
- `setAssignee` mexe em `assignee` e `candidates` e preserva o resto dos dados do bloco (`materialize-assignees.ts:23-27`). Se a equipe de retorno tiver de estar entre os candidatos (decisão D1), uma proposta pode invalidar a política; a validação e a publicação mostram.
- **Risco**: o painel lê o rascunho por `sanitizeBlockData` (`painel/app/(painel)/processos/model/draft-fields.ts:48-76`) e a lista de chaves por tipo (`model/conversion.ts`). Campo que ele não conhece cai, e a aplicação de proposta só marca `lost` (`description/use-apply-proposal.ts:104`). O `process` faz o mesmo sem avisar (`doc/DocumentReader.java:93-103`).
- **Importação e exportação**: não há rota de importar nem exportar processo no OpenAPI do `process`; há duplicar e restaurar, que copiam o documento.

### 3.3 Ordem de entrega

`task` (grava a política) antes de `run` e `run-worker` (levam), antes de `process` (publica com a semântica 7), antes do painel (grava o campo). O `Semantics.of` (L40-41) aceita qualquer número, então um `run-worker` velho não falha com 7: ele abre a tarefa **sem agente**, em silêncio.

O rascunho é guardado como texto opaco no S3 (`ProcessDocument.java`; `S3DraftDocuments.java:55-61`), e a rota aceita objeto livre (`DocumentRequest.document` é `JsonObject`): o `process` velho preserva o campo no rascunho, mas o grafo que ele publica sai sem a política.

### 3.4 Painel (passo 2.6)

`processos/properties/assignee-field.tsx`, `step-candidates-field.tsx` e `candidate-rule-fields.tsx` são o modelo da seção "Agente"; `model/draft-fields.ts`, `model/conversion.ts` e `description/model/unknown-properties.ts` precisam conhecer o campo. A seção depende da chave do espaço e da lista de agentes (parte 1). `processos/description` é área da sessão jarvis: conferir de novo antes de editar.

O passo 2.7 (cópia "Triar finalidade") parte de `apps/frontend/backoffice-e2e/src/support/process-service/samples/purchase-process.json`.

## 4. Parte 3 (#288): posse da tarefa

### 4.1 O que há hoje

- Posse = pessoa e horário: `task/core/domain/model/TaskClaim.java:7`. Ator = pessoa ou sistema: `Actor.java:10,27-32`.
- `task/core/domain/model/HumanTask.java`: herança L211-229 (copia candidatos e posse), elegibilidade L249-251, visibilidade L272-274 (`caller.assigns() || isEligible`), assumir L293-309, soltar L315-325, reatribuir L332-342 (solta **qualquer** posse), condição de decidir L365-375, decidir sem conferir posse L426-431, cartão filho L439-449, `claimOf` L602-609.
- Casos de uso: `ClaimTask.java:48-63`, `ReleaseTask.java:53-56`, `AssignTask.java:70-86`, `TaskWrites.java:30-44` (3 tentativas, relendo).
- Persistência: `persist/TaskItem.java:65-66,105-108,227-235` (`claimedBy`, `claimedAt`); `DynamoTasks.java:197-218` (gravação condicionada à revisão), L177-190 (guarda reescrevendo o item, porque o papel não tem `ConditionCheckItem`).
- Recibos: `persist/TaskTable.java:111-115` (`WS#<ws>#IDEMPOTENCY#<ator>#<chave>`). Ator lido em L146-151: **tudo que não é `system` vira pessoa**.
- API: `TaskResponse.java:72-83,124-129,205-226` (`claim {personId, claimedAt}`, `actualOwner`); rotas `POST .../claims`, `DELETE .../claims/current`, `POST .../assignments`, `POST .../decisions`. `TaskActivityEntryResponse.actor` é texto.

### 4.2 Escolhas de construção (passos 3.1 a 3.4)

- Titular como tipo selado (pessoa ou agente) com id; posse antiga lê como pessoa, como os outros padrões de leitura do `TaskItem` (L189-225).
- Gravar o titular agente também em `claimedBy`, com prefixo (`agent:<id>`), além dos atributos novos. O `TaskItem.of` grava o item inteiro: um binário anterior (ou uma volta atrás) que não conheça os atributos novos os apagaria e, sem o `claimedBy`, leria a tarefa como livre. `PersonId` só exige texto não vazio (`PersonId.java`, `Texts.require`), então o binário velho lê `agent:<id>` como pessoa, mantém ocupada e regrava o valor.
- Ator de agente com o mesmo prefixo no valor, para o recibo não colidir com o de uma pessoa e para a leitura de ator não o tomar por pessoa.
- O campo `claim` de hoje continua preenchido na tarefa de agente. É o que faz o painel velho (`painel/shared/process/task-handling.ts:90-106`), a ajuda para preencher (`FillTask.java:57-64`) e o `barrierOf` do `use-task-recheck.ts` a tratarem como ocupada. O tipo vai em campo novo.
- A concessão nunca é copiada na migração (`inherit`), e a sucessora nasce livre quando o titular era o agente.
- A pausa da execução impede a conclusão tardia do agente. O que acontece com a posse depois da retomada é decisão (D6).
- Índice de "minhas tarefas" (`gsi4`): é por candidato, e não por quem assumiu (`TaskTable.java:29-33`); o titular agente não o altera.

### 4.3 Painel e operação assistida (passo 3.5)

- `painel/shared/process/task-handling.ts`: ações L90-106, `ownerText` L116-128, `claimText` L137-140. Também `processos/tarefas/task-table.tsx`, `quadro/task-facts.tsx`, `shared/api/task-contract.ts` e leitores, `task-activity-text.ts` e os simulados (`task-api-fake*.ts`, serviços do e2e).
- Operação assistida: `adapters/out/rest/TaskClient.java:61-67` e `ExplainedTasksAdapter.java:60-61` leem `claim`; a explicação expõe `claimedBy` (`PathExplanationResponse.java:53-54`), e o painel mostra "Assumida por" (`quadro/details/path-explanation-statement.tsx`, área da jarvis). Com id de agente e sem o tipo, o nome não é achado no diretório.
- **Observabilidade (3.6)**: o tipo do titular entra nos fatos (`TaskFact`, `Occurrence.actor` é texto, `persist/TaskActivityItem.java:25,43`) e na medida do painel de tarefas.

## 5. Parte 4 (#289): encaminhar e retomar

### 5.1 O que está pronto (passos 4.2 a 4.5)

Uma mudança só do agregado já sai numa transação com recibo, outbox e atividade (`persist/CommandRecords.java:111-134,202-247`; `DynamoTasks.java:197-218`). Encaminhar e retomar são métodos novos do `HumanTask` e casos de uso no padrão do `ClaimTask`, com rotas novas. Quem pode encaminhar segue a condição de decidir (`requireDecidableBy`, L365-375): elegível, e a tarefa livre ou dela. Assim um elegível não tira a tarefa de um colega para dar ao agente.

### 5.2 Rascunho (passo 4.1 já respondido)

- O formulário da tarefa guarda modo, valores, saídas, exceção e nota só em `useState` (`painel/shared/process/use-task-decision.ts:183-193`), sem `localStorage` nem rascunho no servidor. O critério "o rascunho não enviado não aparece para o agente" vale por construção.
- O que chega ao servidor antes da decisão: arquivos enviados (`SendTaskFile`, com autor) e conferências de campo (o valor vai à API externa). `DecisionFiles.sentTo` (L40-48) devolve todos os arquivos da tarefa, sem filtro de autor; o download só entrega o que uma decisão cita (`DownloadTaskFile.java:43-78`). O agente não lê arquivo na política do piloto.
- Na tela, limpar o estado do formulário quando o titular muda, para a pessoa que reassume não herdar o texto de outra.
- Enquanto o agente é o titular, enviar arquivo e conferir campo ficam recusados a pessoas (as duas exigem poder decidir): coerente, nada a fazer.

### 5.3 Ajuda para preencher (passo 4.1 e 3.5)

- **O que o painel envia**: só a intenção `fillField`, a instrução digitada, `target {taskId, fieldId}` e uma base vazia (`painel/shared/process/use-field-help.ts:74-86`). Os valores do formulário **não** vão ao servidor; o valor atual do campo é usado só na tela, para confirmar a substituição.
- **O que vai ao modelo**: nome da etapa, rótulo do campo, instruções, resultado esperado, descrição, dados do processo e o cartão que a pessoa pode ver (`FillSources.java`, `FillCard.java`); dado do tipo grupo fica de fora (entrada 136 do GH-275). Nenhum rascunho.
- **O que fica guardado**: o pedido (com a instrução) e a sugestão são do serviço `assistance`; o prazo de guarda não foi relido aqui.
- **Com o agente titular**: `FillTask.requireAnswerableBy` (L57-64) recusa o pedido novo, porque `claim.personId` é outro; a sugestão pedida antes é barrada na inserção pelo `recheck` (`use-field-help.ts:89-100`, `use-task-recheck.ts`, `barrierOf`). Vale enquanto o `claim` antigo continuar preenchido (4.2).
- **Ajuste**: o texto "Outra pessoa assumiu a tarefa" passa a nomear o agente.

### 5.4 Os três caminhos que ignoram o titular

1. **Cartão filho**: `board` delega a tarefa sem conhecer a posse (`CardDelegating.requireDelegable`, L32-46: só cartão, estado e execução) e, ao concluir o filho, pede `task.completion-requested.v1`; o `task` conclui sem olhar quem assumiu (`CompleteDelegatedTask.java:50-64`, `HumanTask.java:426-449`). Ver D4.
2. **Reatribuir**: `tasks:assign` solta qualquer posse (`HumanTask.java:332-342`). Ver D3.
3. **Supervisora não elegível**: reassume, mas `requireDecidableBy` recusa a decisão dela e `isVisibleTo` esconde a tarefa. Ver D5.

As rotas novas devem seguir o que a #323 decidir para `If-Match` nas rotas do `task` (retorno "identidade").

## 6. #324: registro de mudanças do `task`

- **Causa, confirmada na leitura**: `task/core/application/service/ListChanges.java:37-42` exige só `tasks:read` e devolve a página inteira. Quem lê sem ser elegível recebe id, revisão e escopo de tarefa que o `ViewTask.java:46-67` e o `ListTasks.java:63-82` escondem.
- **Ponto de mudança**: o mesmo caso de uso, com a regra única `HumanTask.isVisibleTo` (via `Callers.seeing`, `Callers.java:58-64`), como o `ListTasks` faz por página. O cursor avança pelo log inteiro, mesmo com a página filtrada vazia. O log não guarda candidatos (`DynamoTaskChanges.java:56-68`): ler as tarefas da página.
- **`board` e `run`**: os `ListChanges.java` exigem `boards:read` e `executions:read`, e `ViewCard`, `ViewBoard` e `ViewRun` também não têm visibilidade por registro. Não há o que filtrar ali.
- **Quem chama**: o BFF (`apps/backend/backoffice-bff/internal/changes/client.go:100`), para o tempo real.
- **Perda ou ganho de acesso no meio**: a elegibilidade só muda com o cadastro do `access`; o filtro vale no instante da leitura, e a tarefa ganha depois aparece na próxima carga da lista. A conferir rodando.
- **Encaixe**: antes da parte 3 está certo. A regra fica num lugar só, e a parte 4 a amplia uma vez para a supervisora.
- **Observabilidade**: medida e linha das mudanças ocultadas, sem id de pessoa como dimensão.

## 7. #327: escritas simultâneas

Nenhum dos casos foi corrigido desde 29/12. Só o caso (d) passa perto da posse.

| Caso                                              | Causa na leitura                                                                                                                                                                                                                                                  | Ponto de mudança                                                                                                                                                             | Toca a posse?                                        |
| ------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------- |
| (a) ciclo na hierarquia                           | Cadeias de pais e de bloqueadores lidas antes da escrita, sem condição sobre elas (`plans/backend/01-relatorio-de-decisoes.md:429-433`)                                                                                                                           | `SetCardParent.java:56-92` e `AddCardBlocker` (`board/core`), com condição na transação sobre os itens da cadeia lida                                                        | Não                                                  |
| (b) vínculo ativado durante a remoção de coluna   | A ativação não condiciona a revisão da coluna (`03-relatorio-de-decisoes.md:1982`); `ActivateBinding.java:172-182` grava só vínculo e reservas                                                                                                                    | `packages/board-persistence`, `DynamoBindings.written` (L137-155): acrescentar a condição sobre a coluna citada; o `board` já tem `ConditionCheckItem` (`serverless.yml:91`) | Não                                                  |
| (c) papel atribuído entre a checagem e a exclusão | `DeleteRole` lê os membros e depois apaga; atribuir não mexe no item do papel (`09-relatorio-de-decisoes.md:419`; `Grants.java:108-115`; `DynamoRoles.java:54-66`)                                                                                                | A atribuição passa a reescrever o item do papel na mesma transação; o papel do `access` não tem `ConditionCheckItem` (`infra/terraform/envs/local/access/main.tf:170-175`)   | Não                                                  |
| (d) fim da execução antes da decisão              | `ReleaseDelegatedSteps` tira o elo do filho por `run.closed.v1` (`CardDelegating.endWithRun`, L133-143); o `task.decided.v1` que chega depois encontra "task was not delegated" (`FinishDelegatedCard.java`, `attempt`) (`03-relatorio-de-decisoes.md:2907,2989`) | Ao encerrar, guardar o elo como encerrado (fora da tela) para a decisão tardia ainda levar o filho à conclusão                                                               | Indireto: a decisão de um agente usa o mesmo caminho |
| (e) repetição depois de 1.000 mensagens           | O workflow guarda só as 1.000 entregas mais novas (`run/worker/.../ContinuationDraft.java:25,103,109`; `docs/adr/0029` L78)                                                                                                                                       | Reconhecimento que não dependa da contagem, fora do histórico do workflow                                                                                                    | Não                                                  |

No (e), o critério "não depende da contagem" pede armazenamento por execução: é a parte mais cara da issue e merece desenho próprio antes do código.

## 8. Contradições

1. **#289 x rota de reatribuir**: a issue diz que só reassume quem responde pela tarefa ou a supervisora; hoje quem tem `tasks:assign` tira a posse de qualquer um (`HumanTask.java:332-342`).
2. **#288 x cartão filho**: o critério diz que a tarefa na mão do agente não aceita decisão de outra pessoa sem retomada; `completeForChild` conclui sem olhar a posse.
3. **#289 e plano da parte 4 x condição de decidir**: a supervisora "reassume sem responder pela tarefa", mas só quem é elegível decide e, sem `tasks:assign`, vê.
4. **#287 x modelo de candidatos**: "equipe humana de retorno" e "sem equipe de retorno elegível" não dizem se a equipe está entre os candidatos da etapa ou se os amplia.

## 9. Riscos

- Ordem de implantação trocada apaga a política em silêncio (seção 3.3).
- Volta atrás de um binário do `task` apaga atributos novos da posse (seção 4.2).
- Retentativa do `TaskWrites` relê a tarefa: o encaminhamento e a conclusão do agente precisam reconferir concessão e geração **originais** dentro do laço, e não as relidas.
- `Actor` existe três vezes (`task`, `run`, `board`); os leitores de `run`, `board` e `integration` tratam o que não é `system` como pessoa. Nenhuma decisão de agente pode sair antes da parte 5.
- A publicação passa a depender do `access` para o cadastro de agentes (503 quando fora).

## 10. Decisões do mantenedor

### D1. A equipe de retorno está entre os candidatos da etapa?

- **A (recomendada)**: sim; a publicação recusa equipe de fora. Ganha: ninguém passa a ver nem decidir por causa do agente. Perde: não há fila de exceção separada.
- **B**: a devolução acrescenta ou troca os candidatos pela equipe. Ganha: triagem de exceções por outro time. Perde: muda quem vê e decide no meio da tarefa e a regra de visibilidade.
- **Por quê**: a proposta diz que o perfil não concede permissão e que a autoridade é a interseção (seção 3).
- **Fonte**: issue #287; `ai-operator/proposta-agentes-operadores.md:42,54`; `HumanTask.java:249-251`.
- **Bloqueia**: 2.1.

### D2. Que tipos de campo o agente pode ler e escrever?

- **A (recomendada)**: só texto, número, data, escolha e marcação; a publicação recusa arquivo, grupo repetido e campo com conferência por API, e a autonomia delimitada com campo obrigatório fora da escrita. Ganha: nada de anexo vai ao modelo e o agente não dispara chamada externa. Perde: etapas com esses campos ficam só supervisionadas ou humanas.
- **B**: qualquer tipo que o desenho ofereça. Ganha: alcance. Perde: conteúdo de arquivo ao fornecedor e valor a API externa na decisão do agente.
- **Por quê**: o piloto só precisa de texto, e a proposta manda não enviar anexos.
- **Fonte**: issue #287 (escopo e política inicial); proposta L54; `de27567cf`.
- **Bloqueia**: 2.1 e 2.3.

### D3. Quem tem `tasks:assign` reatribui a tarefa que está com o agente?

- **A (recomendada)**: sim; a mesma gravação invalida a concessão e a tela diz que a análise será interrompida. Ganha: o distribuidor continua podendo destravar qualquer tarefa. Perde: um terceiro caminho de retomada além dos dois da issue.
- **B**: não; recusar enquanto o agente for o titular. Ganha: a issue vale ao pé da letra. Perde: se quem responde e a supervisora faltarem, a tarefa espera a concessão expirar.
- **Por quê**: hoje essa permissão já tira a posse de qualquer pessoa.
- **Fonte**: issue #289; `HumanTask.java:332-342`; `AssignTask.java:70-86`; entrada 8 de `GH-285-relatorio-de-decisoes.md`.
- **Bloqueia**: 4.2 (a invariante já é escrita em 3.1).

### D4. O cartão filho concluído decide uma tarefa que está com o agente?

- **A (recomendada)**: sim; conclui em nome de quem moveu o filho e invalida a concessão na mesma gravação. Ganha: mantém o comportamento de hoje da delegação, só no `task`, e a resposta tardia do agente cai pela geração. Perde: é uma decisão sem o "Assumir agora".
- **B**: ignorar o pedido enquanto o agente for o titular. Ganha: o critério da #288 vale ao pé da letra. Perde: o filho fica concluído e a tarefa aberta, sem aviso.
- **C**: recusar encaminhar tarefa delegada e recusar delegar tarefa com agente. Ganha: os caminhos nunca se cruzam. Perde: o `board` precisa conhecer o titular (fato novo, parte 5) e o `task` saber da delegação.
- **Por quê**: A não cria dependência entre serviços.
- **Fonte**: issue #288; `CompleteDelegatedTask.java:50-64`; `apps/backend/task/consumer/.../InboxMessages.java:99-103` (o autor é a pessoa da mensagem, `personContext`); `HumanTask.java:418-449`; `DelegateTask.java:53-54`.
- **Bloqueia**: 3.1.

### D5. O que acontece quando a supervisora, sem ser elegível, reassume?

- **A (recomendada)**: a concessão cai e a tarefa volta livre a quem responde por ela; a supervisora vê a tarefa e tem só o "Assumir agora". Se for elegível, fica com ela. Ganha: nenhuma permissão de decidir nova e nenhuma tarefa presa. Perde: "Assumir agora" não a torna titular.
- **B**: fica com ela e pode decidir. Ganha: o roteiro do piloto sem depender de candidatura. Perde: ser supervisora passa a dar poder de decisão.
- **C**: fica com ela e só pode soltar. Ganha: nada novo de decisão. Perde: dois passos e uma tarefa "de" quem não a conclui.
- **Por quê**: a entrada 8 aprovou "suspende e retoma", sem nova permissão de decidir.
- **Fonte**: issue #289; `GH-285-partes/04-encaminhar-e-retomar.md:29`; `HumanTask.java:272-274,365-375`; proposta L34.
- **Bloqueia**: 4.2 e 4.3.

### D6. A tarefa que está com o agente continua com ele depois de pausar e retomar a execução?

- **A (recomendada)**: não; a pausa encerra a posse do agente e a tarefa volta a quem responde por ela. Ganha: nada fica em "em análise" sem concessão. Perde: é preciso encaminhar de novo.
- **B**: sim, com concessão nova na retomada. Ganha: o trabalho segue sozinho. Perde: uma concessão emitida sem a pessoa pedir, e a releitura da autoridade e dos dados na retomada.
- **Por quê**: a proposta só manda impedir a conclusão tardia e preservar as regras de pausa; hoje a pausa guarda a posse da pessoa, o que para o agente deixaria a tarefa presa.
- **Fonte**: proposta L92; `HumanTask.java:455-478`.
- **Bloqueia**: 3.1.

## 11. Escolhas técnicas (não voltam como pergunta)

1. Política como `NodeField` novo na tarefa humana, com regra irmã da `CandidateRules` e sétima semântica.
2. Ordem de entrega `task`, `run`, `process`, painel.
3. Operações da assistência seguem sem política e o recorte ao modelo não a inclui.
4. Titular por tipo, `claim` antigo preservado, `claimedBy` e ator com prefixo para o agente.
5. "Cliente incompatível restrito" (#288) é cumprido pelo servidor: assumir, soltar e decidir de pessoa sobre tarefa de agente respondem 409, sem detectar versão de cliente. O critério de aceite pede o teste de contrato.
6. Encaminha quem pode decidir naquele instante (elegível; livre ou dela).
7. A migração não copia a posse do agente, e a sucessora nasce livre (escopo da #288).
8. Contribuição no modo supervisionado fica registrada e a tarefa volta livre.
9. #324: filtro por página com `isVisibleTo`, sem gravar candidatos no log.
10. #327 (a) a (d): condição de escrita ou elo encerrado, como na tabela da seção 7.

## 12. A conferir rodando

- Disputa de conclusão e retomada no DynamoDB do Floci, nas duas ordens e ao mesmo tempo.
- Tempo real do painel depois do filtro da #324, com perda e ganho de acesso no meio.
- Replay do workflow com o campo novo no efeito de abertura de etapa (`EffectView.StepOpened`).
- Tamanho da mensagem de despacho com a política junto de `processData`.
- O que o simulado do e2e, conferido contra o OpenAPI, aceita no dado do bloco e na tarefa de agente.

## 13. Não conferido

`TaskFact.java` além da linha 101; corpo de `ValidateProcess`, `SimulateProcess` e `GraphValidator`; rotas do `task` no BFF; corpo de `AddCardBlocker`; componentes do editor por dentro; guarda e expiração do pedido de ajuda no `assistance`; e nada foi executado.
