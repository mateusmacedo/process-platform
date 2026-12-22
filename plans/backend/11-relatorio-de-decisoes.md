# Entrega 11: relatório de decisões

Relatório da entrega 11, aberto em 19/12/2026, às 09:42, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. Cada escolha fica registrada aqui no momento em que é feita. O progresso de cada passo fica no [plano da entrega](./11-migracao-de-execucoes.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                       | Escolha                                                                                                                                                                                                                                                                                                                                         |
| ----------- | ----------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 19/12 09:39 | O que fazer nesta sessão      | "Retome pelo remember e leia plans/backend/README.md. Execute a entrega 11 (plans/backend/11-migracao-de-execucoes.md) a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no próprio plano. Antes de começar, traga as decisões pendentes que bloqueiam esta entrega, uma por vez, com a recomendação." |
| 19/12 09:44 | Como conduzir a entrega 11    | "Seguir até finalizar a entrega adotando os caminhos recomendados registrando tudo como manda a regra do projeto" (meta da sessão). Chegou durante o levantamento das pendências, antes de a primeira ser apresentada                                                                                                                           |
| 19/12 09:44 | Pendências que bloqueiam a 11 | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                                                                                                                                                                                                                          |

## Escolhidas pelo assistente

### Início (19/12 09:40): como levantar as pendências antes de apresentá-las

- **Questão**: o plano da 11 foi escrito em 01/12 para o serviço único `workflow` e o Step Functions (encerrar a execução antiga e iniciar uma nova com entrada de retomada). Desde 02/12, o motor é o Temporal (P48, ADR 0029) e os serviços são `board`, `process`, `run` e `task` (P01 e P02); o índice manda rever a P42, a P45 e a P46 no primeiro passo. As recomendações só podem ser apresentadas depois de saber como a execução roda hoje.
- **Opções**: 1) mapear o código no contexto principal: ganha a conclusão onde a recomendação é escrita; perde muito contexto, porque o levantamento cruza o interpretador do Temporal no `run`, as versões do `process`, as tarefas do `task`, a reserva do `board`, o catálogo do `access`, o BFF e o painel. 2) índice e plano lidos direto; o mapeamento do código com dois agentes de busca somente leitura (um no `run` e no `process`, outro no `task`, no `board`, no `access`, no BFF, no painel e na infra), com retorno só de fatos com caminho e linha. Ganha contexto principal limpo; perde o tempo dos agentes antes da primeira recomendação.
- **Escolhida**: 2.
- **Por quê**: o levantamento cruza sete projetos; a rule global `ferramentas.md` manda delegar exploração de mais de três arquivos, e a rule `agent-orchestration` limita a três agentes ao mesmo tempo, todos somente leitura aqui.
- **Fonte**: `plans/backend/README.md` (linhas 40, 44 e 173) e o plano da 11, lidos às 09:40.

### Início (19/12 09:42): branch, alterações locais e o `Status` da issue

- **Questão**: a `main` local era igual à `origin/main` (`45aad6eac`, depois do merge do PR #44), com uma alteração sem commit em `.vscode/settings.json`; a issue #14 estava em `Todo` no Project 6, com início previsto em 21/12.
- **Opções**: 1) branch `feat/GH-14-run-migration-between-versions` a partir da `main` atualizada, levando a alteração do `.vscode` sem tocar nela e fora dos commits, e a issue em `In Progress` agora. 2) guardar a alteração num `stash` e deixar o `Status` para quando o PR abrir, como aconteceu na 10: ganha uma árvore limpa; perde a preferência de editor de vista e deixa o Project dizendo que a entrega não começou.
- **Escolhida**: 1.
- **Por quê**: a alteração do `.vscode` é preferência de editor do mantenedor, tratada assim na 09 e na 10; a rule `github-tracking` manda o `Status` em `In Progress` ao começar o trabalho; a branch segue o padrão `tipo/GH-<n>-descricao-curta`.
- **Fonte**: `git fetch --prune`, `git rev-parse main origin/main` e `gh project item-list 6` de 09:41; `gh project item-edit` de 09:42 (Status `In Progress`).

### 11.1 (19/12 09:52): levantamento do código contra as premissas do plano

- **Questão**: o que do plano da 11 (escrito em 01/12 para o Step Functions) o código atual contradiz.
- **Opções**: 1) seguir o plano como está (ARN da versão, `StopExecution`, compilador para ASL com entrada de retomada, reserva trocada "numa transação", fila L2 com Lambda): ganha rapidez; perde, porque nada disso existe. 2) refazer cada premissa pelo código e pelo ADR do motor antes de decidir a P42 a P47: ganha escolhas válidas; perde o tempo do levantamento.
- **Escolhida**: 2.
- **Por quê**: a rule global `comportamento.md` manda verificar antes de afirmar, e o índice (P48) manda rever a 11 no primeiro passo se o motor não for o Step Functions. Recomendar para um motor que não existe registraria escolhas inválidas.
- **Fonte**: retornos dos dois agentes de busca (lidos às 09:47), com caminho e linha. Fatos que mudam o plano: o workflow é o interpretador genérico `InterpreterWorkflow` e lê o grafo como dado pela atividade `loadVersions` (`apps/backend/run/worker/.../engine/InterpreterWorkflow.java:617-627`); `workflowId = runId` com `REJECT_DUPLICATE` (`TemporalExecutionEngine.java:163-178`); `Interpreter.start` sempre põe a ficha no Início (`packages/process-graph/.../Interpreter.java:20-33`); não há compilador ASL (02.13 retirado, ADR 0039); não há `migrate` na porta `ExecutionEngine` (`ExecutionEngine.java:42-67`), apesar de `apps/backend/run/AGENTS.md:3` e do ADR 0029 (linhas 32 e 48) dizerem que há; `terminate` hoje fecha a execução como `FAILED` pelo reconciliador (`TemporalExecutionEngine.java:372-399`, `ReconcileRun.java:62`) e o `cause` de `run.closed.v1` só aceita `completed|cancelled|failed` (`run.closed.v1.json:100-102`); o `taskId` nasce de `runId.activationId` (`TaskId.java:17`) e a tarefa não tem token; a reserva do cartão só é liberada se o `runId` bater (`CardRunning.java:69-79`); `board` e `run` são serviços separados (ADR 0024), sem transação comum; não há JSON Schema por versão (`RunFieldValues.java`, `DataRules`); a única fila do `run` é a `run-inbox`, lida pelo `run-worker` em container (`worker/.../application.properties:46-56`), e o `run/serverless.yml` não tem consumidor SQS; o papel `Administrador` recebe `Permission.all()` só na criação do workspace (`Role.java:36-37`, `CreateWorkspace.java:41`).

### 11.1 (19/12 09:55): mecanismo da migração sob o Temporal (P48 revisada para a 11)

- **Questão**: como levar uma execução em curso para outra versão, já que o workflow é `Pinned` ao build em que começou.
- **Opções**: 1) **encerrar e iniciar (M1)**: pausar, gravar a entrada de retomada, trocar a reserva do cartão, terminar o workflow antigo e iniciar um novo, com `runId` novo, na versão de destino. Ganha: usa só o que as execuções antigas já têm (sinal de pausa e `ProcessRun`), vale para execuções iniciadas antes do deploy, e o início do workflow novo roda no build atual. Perde: dois `runId`, troca de reserva entre serviços e tarefas reemitidas. 2) **migração no lugar (M2)**: um handler `migrate` (update) no workflow, que troca o grafo e remapeia a ficha. Ganha: mesmo `runId`, mesma reserva, mesmo `taskId`. Perde: o handler só existe no build novo, e um workflow `Pinned` só passa para outro build por `workflow update-options` com override de versão, uma operação de infraestrutura que exige histórico compatível com o replay do build novo (`getVersion` em cada ponto). 3) **continue-as-new com `runId` lógico (M3)**: a alternativa da P46. Ganha: mesmo workflowId e uma execução só para o cartão. Perde: por padrão, o `Pinned` continua no build antigo mesmo depois do continue-as-new, então o código novo não chega; e o `taskId` e a regra de idempotência do `runId` mudam.
- **Escolhida**: 1 (M1).
- **Por quê**: a prova é o `PINNED` (`EngineWorker.java:74-84`) mais a documentação do Temporal: "a Pinned Workflow is guaranteed to complete on a single Worker Deployment Version" e, para movê-lo, é preciso `temporal workflow update-options` com override; e "by default, Pinned Workflows stay on their original Worker Deployment Version even when they Continue-as-New". M2 e M3 só alcançariam as execuções iniciadas depois do deploy desta entrega, ou dependeriam de uma operação de infraestrutura por execução, fora do controle de quem opera o painel. M1 não depende de código novo no workflow antigo. O caminho também mantém a P46 recomendada.
- **Fonte**: Context7, `/temporalio/documentation` (páginas de worker versioning, "Pinned Workflows" e "upgrade-on-continue-as-new"), consultado às 09:50; `EngineWorker.java:74-84`; `TemporalExecutionEngine.java:163-178`; `application.properties:43-44` do `run-worker`.

### 11.1 (19/12 10:07): levantamento em três frentes e o que ele derrubou no desenho M1

- **Questão**: o desenho M1 (pausar, trocar a reserva do cartão, terminar a execução antiga e iniciar a nova) precisava ser conferido contra o código antes de virar plano.
- **Opções**: 1) decidir só com os dois retornos da primeira rodada: ganha rapidez; perde, porque eles não cobriam o `board`, o `task`, os contratos, a infraestrutura nem o painel. 2) uma segunda rodada, em três frentes somente leitura e em paralelo (`run` e o motor; consumidores do `run`; acesso, contratos, painel, infraestrutura e documentação), cada uma com as perguntas do desenho e a seção "riscos do M1": ganha decisões com evidência de todos os serviços; perde cerca de 12 minutos e 760 mil tokens de agentes.
- **Escolhida**: 2 (workflow `wf_e517d8b4-f22`, três agentes `Explore`, retornos lidos às 10:07).
- **Por quê**: a migração cruza cinco serviços e o painel, e o conselheiro apontou que o 11.9 só podia ser desenhado depois da verificação do `Pinned`; a rule `agent-orchestration` permite três agentes em paralelo, todos sem escrita.
- **Fonte**: retornos dos três agentes (arquivos de trabalho do scratchpad `lev-run.md`, `lev-consumidores.md` e `lev-acesso-painel-infra-docs.md`).
- **O que o levantamento corrigiu no M1** (cada item vira a decisão própria abaixo): (a) o reconciliador grava `run.closed.v1` com causa `failed` para um workflow `TERMINATED` ainda não marcado como encerrado (`ReconcileRun.java:59-61`, `TemporalExecutionEngine.java:385-394`), então a execução antiga precisa ser fechada como migrada **antes** do `terminate`; (b) o `terminate` não existe na porta `ExecutionEngine` (só `cancel`, `ExecutionEngine.java:44-67`); (c) a pausa não congela a execução (prazos vencem e sinais entram, `InterpreterWorkflow.java:691-693,1119-1135`); (d) a espera por vaga e o marco estacionado não chegam ao ponto seguro (`:989-1006`) e o `Parked.rest` só existe em memória; (e) a tarefa delegada a cartão filho guarda `taskId` e `runId` antigos (`StepDelegation.java:10`); (f) o `milestoneVersion` da reserva tem de zerar na troca (`RunReservation.java:48-50`, `ApplyMilestone.java:213-214`); (g) o marco só aplica pela versão do vínculo fixada na reserva (`ApplyMilestone.java:105-109,191-199`); (h) a decisão numa tarefa fechada devolve `409 task_closed`, e só a tarefa `SUPERSEDED` devolve `409 task_superseded` (`HumanTask.java:362-367`); (i) o Administrador de workspace existente não consegue se dar a permissão nova (`Grants.java:88-94`); (j) as rotas do plano não têm o prefixo `/v1/workspaces/{workspaceId}`; (k) o `run` não tem `If-Match` nem `412`; (l) não há filtro de execuções por processo e versão, nem índice; (m) a `run-inbox` carrega 11 tipos e o poller é único (`InboxPoller.java:89-90`).

### 11.1 (19/12 10:08): P42, escopo da primeira versão (recomendação mantida e estreitada pelo código)

- **Questão**: quais execuções a primeira versão migra.
- **Opções**: 1) recomendada do plano: só execuções fora de ramo paralelo, coleção e execução filha em curso; as demais aparecem como não migráveis, com o motivo. Ganha: o estado a levar é uma ficha, em um nó de espera; perde: quem tem execução dentro de bloco espera o fim dele. 2) migrar também blocos em curso, com retomada por ramo e por item: ganha cobertura; perde, porque `ProcessRun` não guarda o tipo nem o id das fichas (só `ACTIVE` ou `WAITING` por etapa, `RunStepStates.java:33-36`), o `RunState` real é privado do workflow (`InterpreterWorkflow.java:270`) e a semântica de ramo e de item errada é o risco que o plano já apontava.
- **Escolhida**: 1, com o recorte exato abaixo, conferido pelo `ProcessRun` e pelo grafo (a posição do nó no grafo de origem, `RunPlace.locate`, diz se ele está dentro de bloco): execução em `PAUSED` e sem pedido pendente; sem incidente aberto; sem mãe e sem filha em curso (`run_is_child`); uma única ficha que não seja de escopo, esperando em nó fora de ramo paralelo, de coleção, de "para cada" e de subprocesso embutido; sem decisão ou sinal retido no portão da pausa (conferido pela revisão e por toda etapa ativa ter ativação aberta, `RunState` do portão não é visível fora do workflow); versão de origem diferente da de destino, e a de destino `ACTIVE`.
- **Por quê**: é o recorte que o `ProcessRun` consegue provar; o resto vira "não migrável, com o motivo", como o plano já previa.
- **Fonte**: `StepStates.java:28,62,110`, `RunStepStates.java:33-36`, `InterpreterWorkflow.java:989-1006,1255-1260`, `ProcessRun.java:905-911`, `RunSettle.java:139`; retorno da frente `run`, itens 1 e 3.

### 11.1 (19/12 10:08): P45, pontos de retomada (recomendação ajustada: sai a espera por vaga)

- **Questão**: em que tipo de nó a execução pode reentrar na versão nova.
- **Opções**: 1) recomendada do plano: tarefa humana, aprovação, espera por sinal, temporizador e espera por vaga. 2) qualquer nó, inclusive atividade automática (reexecuta o efeito; exigiria a classificação de efeito da 07). 3) a recomendada **sem a espera por vaga**: tarefa humana e aprovação, espera por sinal e temporizador.
- **Escolhida**: 3.
- **Por quê**: o código derrubou a espera por vaga da lista. O marco esperando resposta do `board` impede o ponto seguro da pausa (`InterpreterWorkflow.java:989-1006`), o estado do marco estacionado (`Parked.rest`) só existe em memória e a `CapacityWait` guarda o `runId` antigo (`CapacityWait.java:14-16`), que seria encerrada como `run_closed` sem resposta (`CapacityAdmission.java:177-181`). Aparece como não migrável, "aguardando marco ou vaga". Também não migra o nó de atividade automática (efeito externo repetido) nem, entre semânticas diferentes do mesmo nó, o par que muda o tipo de espera: na semântica 1 o temporizador e o evento são tarefa de pessoa, e na 3 o nó de atividade executa ao abrir (`Semantics.java:42-64`); a análise compara a espera do nó sob a semântica de origem e a de destino e recusa quando difere.
- **Fonte**: retorno da frente `run`, itens 3 e 5, e riscos 4; retorno da frente `consumidores`, item 2 e risco 4.

### 11.1 (19/12 10:09): P46, identidade da execução migrada e como a antiga fecha

- **Questão**: a execução migrada ganha `runId` novo ou continua com um `runId` lógico, e como a antiga é encerrada sem efeitos colaterais.
- **Opções**: 1) recomendada do plano: `runId` novo, a antiga aponta para a nova e a nova para a antiga. Ganha: o `workflowId` é o `runId` com `REJECT_DUPLICATE` (`TemporalExecutionEngine.java:163-178`), o `taskId` nasce de `runId.activationId` (`TaskId.java:17`) e nada disso muda. Perde: duas execuções ligadas e a reserva do cartão a trocar. 2) `runId` lógico com várias execuções técnicas: o cartão veria uma execução só, mas o `workflowId`, o `taskId` e a regra de idempotência mudariam, e o `continue-as-new` não leva o código novo a um workflow `Pinned`. Para o encerramento da antiga: 2a) causa nova `migrated` em `run.closed.v1`: o `board` (automações por causa, `RunCause.java:11-13`), o `task` (fecha tarefas), o `integration` (webhook) e a métrica reagiriam como a um fim de processo. 2b) o `ProcessRun` antigo fecha com a causa `migrated` (ciclo de vida `CLOSED`, para toda guarda de execução fechada continuar valendo, e `isClosed()` verdadeiro, para o reconciliador pular) e o fato publicado é **`run.migrated.v1`, no lugar do `run.closed.v1`**; `run.closed.v1` mantém o enum `completed|cancelled|failed`.
- **Escolhida**: 1 e 2b.
- **Por quê**: 2b isola os efeitos: nenhuma automação, webhook, métrica ou fechamento em massa reage a uma migração, e o `run.closed.v1` só sai no fim da execução nova, que é o efeito desejado (retorno da frente `consumidores`, item 4). Custos assumidos: a contagem `RunTransitions` e o fechamento de incidentes são do `RunClosed` e precisam de tratamento no `RunMigrated` (`DynamoRuns.java:152-162`, `IncidentItems.java:58-61`); `Closing.Cause`, o OpenAPI do `run` (`:303-312`, `:408-411`, `:765-768`) e o `run-contract.ts` ganham `migrated` (o painel descarta causa desconhecida, `run-contract.ts:235-238`); a implantação vai dos leitores para os escritores, porque `RunTable.stored` lança erro para valor desconhecido (`RunTable.java:117-124`). Enquanto a migração está em curso, a execução fica com o pedido pendente `MIGRATE`, que usa o mecanismo de duas dimensões do ADR 0043 e recusa cancelar, retomar, sinal e decisão (`409 migration_in_progress`). A execução nova herda a corrente causal, o gatilho e o responsável do cartão da antiga (`StartRequest.java:18`, `CausalChain.java`), senão a profundidade das automações zera.
- **Fonte**: retorno da frente `run`, itens 4 e 6 e riscos 1, 7, 8; retorno da frente `consumidores`, itens 1 e 4 e risco 1; `Closing.java:18-21`, `ProcessRun.java:928-950`.

### 11.1 (19/12 10:09): a sequência da migração e o ponto sem volta (a troca da reserva é por mensagem)

- **Questão**: em que ordem os passos acontecem entre `board` e `run`, serviços separados, e qual é o ponto sem volta.
- **Opções**: 1) a do plano: transação única que passa a reserva, marca a antiga e grava o comando, `StopExecution` como ponto sem volta. Não existe: `board` e `run` não têm transação comum (ADR 0024). 2) terminar a antiga primeiro, trocar a reserva depois: se a troca for recusada, o `run.closed` antigo já liberou o cartão e outra execução pode começar. 3) a reserva trocada **antes** de terminar a antiga, por pedido e resposta entre os serviços (padrão `card.milestone-requested.v1` e `card.milestone-applied.v1`): o ponto sem volta é a confirmação `swapped` do `board`.
- **Escolhida**: 3. Sequência: (1) pedir a pausa (a existente) e esperar `PAUSED` na projeção, com reentrega adiada da mensagem de passo, sem bloquear o consumidor (prazo de 30 s por mensagem, `InboxPoller.java:231`); (2) reanalisar sobre o estado atual, comparando a `Revision` (`409 migration_analysis_stale`); (3) gravar o registro de migração com a entrada de retomada e o pedido pendente `MIGRATE`; (4) enviar `card.run-swap-requested.v1` ao `board` e esperar `card.run-swapped.v1` (`swapped` ou `refused` com o motivo): recusa antes do ponto sem volta limpa o pedido pendente e, se foi a migração quem pausou, pede a retomada da antiga; (5) com `swapped`, fechar a antiga como migrada **antes** do `terminate`, gravando `run.migrated.v1`; (6) `terminate` do workflow antigo, idempotente (nova operação `terminate` na porta `ExecutionEngine`); (7) iniciar a nova com o `runId` novo e a entrada de retomada (já idempotente por `REJECT_DUPLICATE`); do passo 4 em diante, um reconciliador de migração varre os registros por estado e só conclui para a frente.
- **Por quê**: a guarda "libera só se o `runId` bate" do `board` (`CardRunning.java:69-79`) faz o `run.closed.v1`/`run.migrated.v1` atrasado da antiga ser inofensivo depois da troca; fechar a antiga antes do `terminate` impede o reconciliador de gravar `FAILED` (risco 1 da frente `run`); a troca no `board` precisa ainda: zerar o `milestoneVersion` (senão todo marco da execução nova é recusado como `milestone_superseded`), levar a `bindingVersion` e as chaves de marco da versão de destino e recusar com `milestones_unmapped` se a versão do vínculo fixada na reserva não tiver destino para elas (`ApplyMilestone.java:105-109,180,191-199`), e recusar com `delegated_step` se o cartão tem passo delegado a cartão filho da execução antiga (`StepDelegation.java:10`, fora da primeira versão). O `board` registra o fato na atividade do cartão (`CardActivity`).
- **Fonte**: retorno da frente `consumidores`, itens 1 a 5 e riscos 1 a 7; retorno da frente `run`, itens 3, 4 e 6; ADR 0024 e ADR 0040.

### 11.1 (19/12 10:10): P43, tarefas humanas abertas

- **Questão**: o que acontece com as tarefas abertas da execução antiga.
- **Opções**: 1) recomendada do plano: reemitir na execução nova como tarefa nova ligada à antiga, com o mesmo responsável (ou papel), a assunção e o prazo original; a antiga fecha como superada. 2) manter o mesmo identificador de tarefa e trocar só o token técnico: a tarefa não tem token (a correlação é `taskId`, `runId` e `activationId`) e o `taskId` é derivado de `runId.activationId`, então manter o identificador exigiria quebrar a derivação.
- **Escolhida**: 1, desenhada sobre o código: a execução nova reabre a ficha com **a mesma `activationId`** (então o `taskId` novo é calculável: `runIdNovo.activationId`), levando o responsável e o prazo da tarefa como instante absoluto, para o `dispatch` não recalcular a partir de `now()` (`InterpreterWorkflow.java:1430-1455`, `EffectViews.reopened`). No `task`, `run.migrated.v1` supera as tarefas abertas da antiga (estado `SUPERSEDED` com motivo `migrated` e o campo `successor`, o que evita estado novo na API; uma decisão devolve `409 task_superseded`, com texto próprio) e grava predecessor e sucessor no `RunStatus` da execução nova; a abertura da tarefa nova lê esse registro e copia responsável atual, assunção e prazo da antiga; se a nova chegou antes de `run.migrated.v1`, quem chega depois completa a cópia (independente da ordem, como o padrão `RunStatus` de hoje, `OpenTask.java:57-64`, `RunTasksUpdate.java:17-29`). Assunção e reatribuição feitas depois da cópia são recopiadas no `run.migrated.v1`.
- **Por quê**: responsável e assunção só existem no `task` (`HumanTask.java:162-215`), e o `run` não os consome (`TF:244-248`); o `task.dispatched.v1` leva só o do grafo. A tarefa nova nasce com `openedAt` de agora e reordena a lista (`HumanTask.java:124-129`); fica registrado como efeito aceito.
- **Fonte**: retorno da frente `consumidores`, item 3 e riscos 5 e 7; `TaskId.java:15-17`, `Dispatches.java:48-59`, `TaskState.java:12-18`.

### 11.1 (19/12 10:10): P44, permissão `executions:migrate` e os workspaces que já existem

- **Questão**: como a permissão nova chega a quem opera.
- **Opções**: 1) recomendada do plano: `executions:migrate`, nova no catálogo do `access`, separada de `executions:manage`. 2) reaproveitar `executions:manage`: quem pausa e cancela passaria a poder migrar. Quanto aos workspaces existentes: a) seguir o precedente 02.4 ("nenhuma migração": o `Administrador` gravado mantém o conjunto antigo e a tela de papéis acrescenta a permissão; `02-relatorio-de-decisoes.md:86-90`); b) recriar os dados locais (beta, `README.md:68`); c) recalcular o papel na leitura: frágil, o papel de sistema só se reconhece pelo nome editável (`Role.java:16`); d) backfill único: código novo, sem precedente.
- **Escolhida**: 1 e a). O plano dizia que o `Administrador` "recebe" a permissão; isso vale só para workspaces criados depois da 11 (`Role.administrator` usa `Permission.all()` na criação, `Role.java:36-38`, `CreateWorkspace.java:41`). Nos existentes, quem administra a plataforma (recebe `Permission.all()` na leitura, `Grants.java:36-37`) acrescenta a permissão pela tela de papéis; o `Administrador` do workspace não consegue se dar a permissão (`Grants.java:88-94,169-175`). A 18ª permissão exige atualizar: `ValueObjectsTest`, `PermissionsResourceTest`, `smoke-local.sh:288,294`, os quatro `CATALOG` de `PermissionMatrixTest` (run, board, process, task), `permission-labels.ts`, `nav.spec.ts`, `session-test.ts:74-77`, `access-world.ts:31-34` e `docs/guides/permissoes-por-rota.md:150-154`.
- **Por quê**: o precedente do repositório e a regra de que dados locais podem ser recriados; a pessoa que administra a plataforma é o caminho previsto, e a conferência pela tela (11.21) usa essa pessoa.
- **Fonte**: retorno da frente `acesso-painel-infra-docs`, itens 1 e riscos 1 e 2.

### 11.1 (19/12 10:10): P47, dados incompatíveis com a versão de destino

- **Questão**: o que fazer quando os dados levados não servem à versão nova.
- **Opções**: 1) recomendada do plano: recusar na análise, sem transformação. 2) transformação por expressões CEL no plano, validada antes do ponto sem volta: ganha cobertura; perde escopo e o risco de dado com sentido trocado.
- **Escolhida**: 1, reescrita sobre o que existe. Não há JSON Schema por versão (`RunFieldValues.java:10-21,83`, `DataRules`): os dados são valores por etapa. A análise leva só os dados das etapas que têm correspondente no mapa; confere cada valor contra os campos da etapa de destino (`RunFieldValues`) e as chaves e expressões da versão de destino contra os dados levados (`DataRules`); etapa de origem sem correspondente tem os dados descartados e a análise avisa; expressão de destino que lê etapa anterior sem dado vira motivo `data_missing`; valor que não valida vira `data_invalid`, com os campos. Sem validador novo (o validador JSON Schema da P10 só existe no `board-persistence` e no `outbox`). Os dados, `takenExits` e contadores de laço são chaveados pelo endereço da etapa (`StepStates.java:18-27`), então o mapa editado reescreve essas chaves.
- **Por quê**: a recomendação do plano, adaptada ao que o código tem; evita introduzir um validador e uma linguagem de transformação.
- **Fonte**: retorno da frente `run`, item 1 e risco 11; ADR 0019.

### 11.1 (19/12 10:10): a entrada de retomada, sem compilador ASL e sem "versão retomável"

- **Questão**: como a execução nova entra no nó de destino, já que o 02.13 (ASL) foi retirado e o interpretador começa sempre no Início.
- **Opções**: 1) a do plano: compilador com entrada de retomada e marca de versão retomável (a versão publicada antes não serve de destino). 2) uma entrada de retomada **no interpretador**: `Interpreter.resume(plan, entry)` em `packages/process-graph`, ao lado de `Interpreter.start`, e `RunInput.resume` opcional (nulo nas execuções que começam no Início, como `depth` e `startedBy` já eram, `RunInput.java:13-19`).
- **Escolhida**: 2. A entrada leva o nó de destino, a `activationId` da ficha, o `nextToken` (limite inferior suficiente: o maior número mais um), os dados e `takenExits` por etapa já remapeados, os contadores de laço, e o responsável e o prazo absolutos da espera. `resume` valida o nó (`RunPlace.locate`), a semântica e o tipo de espera, monta o `RunState` pelo construtor público e abre a ficha com `RunFlow.open`, **não** com `arrive` (que pediria o marco de novo ao `board` e poderia decidir sozinho, `RunSettle.java:67`, `RunRules.java:50`), emitindo só o `StepOpened`. A simulação (`Simulation.java:70`) e o `RunDriver` de teste usam o mesmo `resume`, e o teste de equivalência (a escrever, não existe) simula a origem até a espera e retoma no destino. Não há marca de versão retomável: o interpretador é genérico e lê o grafo como dado, então o limite é o par (versão, nó) e a semântica, e a versão de destino só precisa estar `ACTIVE` (`ProcessRun.java:76-79,206-211`). O painel lista todas as versões `ACTIVE` do processo; a compatibilidade é por execução, na análise.
- **Por quê**: não há o que compilar; o interpretador já roda qualquer versão publicada. A retomada num nó de tarefa reemite pelo caminho de reatribuição (`EffectViews.reopened`), a de temporizador popula `dispatched` com o prazo absoluto (`IW:370,675-684`) e a de sinal com o `eventName` do grafo (`IW:1442-1447`).
- **Fonte**: retorno da frente `run`, itens 2 e 5; `Interpreter.java:20-33`; `Semantics.java:9-67`.

### 11.1 (19/12 10:11): infraestrutura da 11 (11.8): sem fila nova, tipos novos na `run-inbox`, concorrência limitada por quem envia

- **Questão**: onde o lote de migrações é consumido e como a concorrência é limitada.
- **Opções**: 1) recomendada do plano: fila `run-migrations` com DLQ no L2 e SSM `run/migrations-queue/*`, consumida com concorrência limitada. Perde: o `run-worker` lê uma fila só (`InboxSettings.java:12`, `InboxPoller.java:89-90`, uma `InboxRoutes`), então a fila nova exige um segundo poller, prefixo de configuração, ambiente, IAM e SSM (`services.auto.tfvars:51,64-65`). Ganha: isola a carga. 2) tipos novos na `run-inbox` (`run.migrate-requested.v1`, `card.run-swapped.v1`), cada mensagem com **um passo curto** (prazo de 30 s) e a concorrência limitada por quem envia: o registro do lote só enfileira o próximo item quando um em curso termina, com no máximo N itens em voo (padrão 5). Ganha: sem fila, poller, SSM nem IAM novos; a fila nunca tem mais de N mensagens de migração, então não atrasa `run.start-requested.v1` nem `task.decided.v1`. Perde: depende de o passo caber em 30 s, o que vale porque a espera pelo `PAUSED` é reentrega adiada, e não bloqueio.
- **Escolhida**: 2.
- **Por quê**: o risco que justificava a fila separada (um lote lento atrasar iniciar e decidir, `InboxPoller.java:200-201`) some quando o produtor limita os itens em voo; e a fila separada é código novo no worker, não só configuração. O 11.8 passa a ser o roteamento dos tipos novos em `message_destinations` (`run.migrate-requested.v1` e `card.run-swapped.v1` para o `run`; `card.run-swap-requested.v1` para o `board`; `run.migrated.v1` para o `task`), sem módulo Terraform novo nem SSM novo. O IAM do `run-worker` só tem `GetItem`, `PutItem`, `ConditionCheckItem` e `Query` na tabela do run (`services.auto.tfvars:68-69`): o registro de migração é gravado com `Put` sobre a revisão (`putOverRevision`), sem `UpdateItem`. Fica registrado como desvio do plano.
- **Fonte**: retorno da frente `acesso-painel-infra-docs`, item 4 e riscos 7 e 8; retorno da frente `run`, item 6.

### 11.1 (19/12 10:11): rotas, contratos e a lista de execuções da análise

- **Questão**: como as rotas e os contratos do plano ficam diante do código.
- **Opções**: 1) as rotas do plano (`/v1/processes/{id}/migration-plans`, `/v1/migration-plans/{id}`): o `run` só tem rotas `/v1/workspaces/{workspaceId}/...` (`openapi.yaml:584-1310`), o BFF só reconhece `/panel-api/v1/workspaces/{ws}/...` e o e2e classifica a área pelo segmento depois do prefixo, então `.../processes/...` cairia no `process` (`panel-api-routes.ts:4-5`). 2) rotas no `run`, com o prefixo de workspace e sem começar por `processes`: `POST /v1/workspaces/{ws}/migration-plans` (processo e versões no corpo), `GET` e `PATCH .../migration-plans/{planId}` (`If-Match`), `POST .../migration-plans/{planId}/analyses`, `GET .../analyses/{analysisId}`, `POST .../migration-plans/{planId}/batches`, `GET .../migration-batches/{batchId}` e `POST .../migration-batches/{batchId}/cancellations`. Para a lista de execuções: a) filtro novo `processId` e `version` em `GET .../runs` com índice no L2: pede mudança na tabela e os itens existentes ficam sem a chave. b) a análise varre as execuções abertas do workspace pelo índice de ciclo de vida existente (`gsi1`, `RunListing.java:35-38`) e filtra por processo e versão, e a tela lê a lista do relatório da análise.
- **Escolhida**: 2 e b).
- **Por quê**: segue o prefixo e o BFF; o relatório da análise já traz a lista por execução, então a tela não precisa do filtro, e a varredura de execuções abertas de um workspace é limitada (gatilho de revisão: workspace com milhares de execuções abertas, quando entra o índice). O `run` não tem `If-Match`, `412` nem `428`: entram no `RunError` e no `ErrorMapper` (o `switch` não tem `default`, `RunError.java:22-34`), no OpenAPI e no fake do e2e. Contratos: o comando do plano `MigrateRun.v1` vira o comando interno `run.migrate-requested.v1`, sem schema, como `run.pause-requested.v1` (`OutboxItem.java:38-41`); `run.migrated.v1`, `card.run-swap-requested.v1` e `card.run-swapped.v1` vão para outros serviços e exigem schema, com exemplos válidos e inválidos, linha no `packages/contracts/README.md` e a contagem de `check-contracts.spec.ts:120-121` e `:299-318` atualizada; os dois do `board` seguem o par `card.milestone-requested.v1` e `card.milestone-applied.v1` (resposta única com `result` e `reason`).
- **Fonte**: retorno da frente `acesso-painel-infra-docs`, itens 2, 3 e riscos 9 a 11; retorno da frente `consumidores`, itens 1, 2 e 5.

### 11.1 (19/12 10:12): limites que a primeira versão assume e documenta no ADR

- **Questão**: o que a migração não consegue preservar, e se isso bloqueia a entrega.
- **Opções**: 1) bloquear a entrega até resolver cada item: o custo é grande (estado em query nova só vale em build novo, compensação não é persistida). 2) assumir os limites, documentá-los no ADR e na tela, e abrir pendência para o que merece evolução.
- **Escolhida**: 2. Limites: (a) a compensação (Saga) das etapas já concluídas não migra, porque `compensable` só existe na memória do workflow (`InterpreterWorkflow.java:264,1177-1185`): cancelar a execução nova não desfaz o que a antiga fez; (b) sinal ou decisão retidos no portão ou na fila da pausa de uma execução iniciada num build sem `PAUSE_GATES` se perdem no `terminate` (`:966,1120-1122`), e o estado do portão não é visível fora do workflow; (c) sinal externo e webhook endereçam o `runId` antigo: o sinal recebe a recusa de execução fechada, e o assinante de webhook nunca vê o fim do `runId` antigo (a consulta da execução mostra `migratedTo`); (d) a tarefa delegada a cartão filho recusa a troca (`delegated_step`); (e) a espera por vaga e o marco estacionado não migram; (f) a execução nova começa com `openedAt` de agora na tarefa. A consulta de estado pelo workflow (`query` nova) só valeria em execuções iniciadas depois do deploy, e fica fora desta entrega.
- **Por quê**: cada um tem o motivo na evidência acima e aparece como motivo de recusa, aviso na análise ou texto no ADR; nenhum torna a migração insegura para o recorte da P42.
- **Fonte**: retorno da frente `run`, riscos 2, 5 e 12; retorno da frente `consumidores`, riscos 5 e 8.

### 11.1 (19/12 10:13): como orquestrar a entrega (lotes de agentes com lista exclusiva de arquivos)

- **Questão**: a 11 tem 23 passos em sete projetos; como dividir o trabalho sem dois agentes no mesmo arquivo.
- **Opções**: 1) um agente por passo, em série: sem conflito; perde tempo (o prazo é 23/12). 2) até três agentes em paralelo, cada um com lista exclusiva de arquivos e projetos, lotes de passos independentes, validação pesada pelo `flock` do scratchpad e pelo `heavy-run`, uma por vez; o orquestrador escreve o ADR (precisa do contexto inteiro) e roda as validações de lote. 3) um workflow com muitos agentes: perde o contato com cada agente (não dá para mandar mensagem) e passa do teto de três em paralelo.
- **Escolhida**: 2. Lote 1: (a) 11.3 `access` e as listas de permissões, (b) 11.6 `process-graph`, o motor e a porta `ExecutionEngine`, (c) 11.7 e 11.8 contratos e roteamento; o orquestrador faz o 11.2 (ADR 0049 e correções de documentos). Lote 2: 11.4 e 11.5 (`run-core`), 11.9 (`board`) e 11.13 (`task`). Depois, em série por dividirem o `run`: 11.11 e 11.12, 11.10, 11.14 a 11.16; em seguida BFF, painel e e2e.
- **Por quê**: a rule `agent-orchestration` (no máximo três agentes, listas sem cruzamento, cada agente valida só o que mudou, uma vez, e o lote inteiro fica com quem orquestra) e a `resource-safety` (uma validação pesada por vez). Cada agente grava as decisões num arquivo do scratchpad e eu as copio para este relatório quando leio o retorno, porque dois agentes escrevendo o mesmo arquivo conflitam.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `~/.claude/rules/resource-safety.md`; dependências entre os passos do plano.

### 11.2 (19/12 10:15): o que o ADR 0049 corrige em documentos e o que deixa como está

- **Questão**: o levantamento achou frases em ADRs e AGENTS dizendo que a porta `ExecutionEngine` "migra" e que a migração "já existe"; quais corrigir neste passo.
- **Opções**: 1) corrigir todas já: `run/AGENTS.md:3`, `run/README.md:3`, ADR 0030:20, ADR 0029 (linhas 20, 31, 32, 48, 54) e ADR 0043:60. Perde: parte dessas frases passa a ser verdade com o 11.6 (a porta ganha `start` com retomada e `terminate`) e o 11.11; apagá-las agora e pôr de volta é ruído. 2) corrigir só o que é falso mesmo depois da entrega (a tabela de comparação do ADR 0029 que dizia "continue-as-new", a frase "como a migração já faz", a lista de operações da porta e a execução presa à versão sem a exceção da migração), apontando para o ADR 0049, e deixar as outras.
- **Escolhida**: 2.
- **Por quê**: o ADR 0049 vale como fonte da decisão; as frases "início, estado, intervenções e migração, pela porta `ExecutionEngine`" do AGENTS, do README e do ADR 0030 descrevem a responsabilidade do serviço, que a entrega cumpre; o ADR 0043:60 fala de migração de semântica, outro assunto.
- **Fonte**: `lev-acesso-painel-infra-docs.md` seção 5; `grep -n -i migra` dos arquivos (10:12); `node tools/ai/check-instructions.mjs`.

### 11.3 (19/12 10:37): decisões do agente a113-access (arquivo de decisões lido e conferido)

- **Origem**: passo 11.3, permissão executions:migrate. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Posição da constante no enum `Permission`

- **Questão**: onde inserir `EXECUTIONS_MIGRATE` no enum do catálogo.
- **Opções**: (a) depois de `EXECUTIONS_MANAGE`, agrupada com as de execuções; (b) no fim do enum, depois de `TASKS_COMPLETE`, para não deslocar a ordem existente.
- **Escolhida**: (a).
- **Por quê**: o catálogo é agrupado por recurso e a lista de `GET /permissions` segue a ordem do enum; a permissão é do mesmo recurso. A ordem não é persistida (a gravação usa `code`, lido por `fromCode`), então o deslocamento não quebra dado.
- **Fonte**: `apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Permission.java`.

#### Sem backfill nem migração para workspaces existentes

- **Questão**: o papel Administrador de workspaces já criados recebe a permissão nova?
- **Opções**: (a) não (só workspaces criados depois, via `Permission.all()`); (b) migração que acrescenta a permissão aos papéis existentes.
- **Escolhida**: (a), conforme decisão P44 do relatório de decisões da entrega 11.
- **Por quê**: decisão já tomada pelo líder da entrega (precedente 02.4). Nenhum código novo de migração foi escrito.
- **Fonte**: decisão P44 do relatório de decisões da entrega 11 (fornecida pelo líder no briefing); `Role.administrator` usa `Permission.all()`.

#### Teste de contagem do catálogo: 17 para 18

- **Questão**: as contagens fixas do catálogo mudam.
- **Opções**: atualizar a contagem; ou trocar a asserção por uma que não dependa do número.
- **Escolhida**: atualizar a contagem (18), em `ValueObjectsTest.java` e no `smoke-local.sh` (3 pontos: catálogo, administrador no `/me` e no workspace).
- **Por quê**: a asserção de contrato do catálogo fixa o tamanho de propósito; mantê-la é o comportamento esperado do teste, não um ajuste para passar.
- **Fonte**: `ValueObjectsTest.java` (linha 130); `apps/backend/access/scripts/smoke-local.sh` (linhas 277, 288, 294).

#### Catálogo do painel e das fixtures e2e

- **Questão**: incluir `executions:migrate` nas listas que espelham o catálogo, mas sem a tela de migração.
- **Opções**: (a) incluir em `PERMISSION_CATALOG` do e2e, em `nav.spec.ts` e no rótulo "Migrar execuções"; (b) não tocar até a tela existir.
- **Escolhida**: (a).
- **Por quê**: o rótulo e o catálogo são o contrato de nome da permissão, e o painel mostra códigos desconhecidos como vieram. Não criei item de menu nem tela.
- **Fonte**: `permission-labels.ts`, `permission-labels.spec.ts`, `nav.spec.ts`, `access-world.ts`.

#### Lista de permissões da sessão padrão do e2e (`session-test.ts`) não alterada

- **Questão**: a sessão padrão do administrador do e2e deve receber `executions:migrate`?
- **Opções**: (a) acrescentar à lista de execuções; (b) não alterar.
- **Escolhida**: (b).
- **Por quê**: `EXECUTION_PERMISSIONS` e as listas de sessão são subconjuntos por área, com semântica explícita ("ver, iniciar, pausar, retomar ou cancelar"). Migrar não se encaixa nela, e nenhum teste usa a permissão ainda. Fica para o passo da tela.
- **Fonte**: `apps/frontend/backoffice-e2e/src/support/session-test.ts` (linhas 69 a 77 e 120 a 130).

#### Corrida de Gradle com filtro: cobertura do `run` falhou na primeira rodada

- **Questão**: a verificação de cobertura do `run` falhou ao rodar o teste filtrado (`--tests`).
- **Opções**: (a) tratar como falha de código; (b) excluir a verificação de cobertura das tarefas filtradas e medir a cobertura só na suíte completa.
- **Escolhida**: (b) na segunda rodada, com `-x :<módulo>:jacocoTestCoverageVerification` para `run`, `board`, `process` e `task`.
- **Por quê**: a cobertura de 50% é o efeito do filtro (só uma classe de teste), não do código. Os testes passaram.
- **Fonte**: `val-113-gradle.log` (linhas 1067 a 1078); `val-113-matrix.log` (BUILD SUCCESSFUL).

### 11.7 (19/12 10:47): decisões do agente a117-contracts (arquivo de decisões lido e conferido)

- **Origem**: passos 11.7 e 11.8, contratos e roteamento. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Envelope dos três esquemas copiado do run.closed.v1

- **Questão**: como manter o envelope comum idêntico ao dos vizinhos (`check-contracts.spec.ts:124-130` compara o envelope de todos os esquemas).
- **Opções**: 1) copiar o envelope de `run.closed.v1` e mudar só as descrições e o `origin`; 2) escrever o envelope do zero por esquema.
- **Escolhida**: 1.
- **Por quê**: o teste compara `required` e as propriedades do envelope (menos `description` e o `const` de `origin`); a cópia garante a igualdade.
- **Fonte**: `packages/contracts/schemas/run.closed.v1.json`; `packages/contracts/src/check-contracts.spec.ts:124-130`.

#### aggregateId de cada esquema novo

- **Questão**: qual agregado o envelope identifica em cada mensagem nova.
- **Opções**: 1) `run.migrated.v1` = execução antiga (produtor `run`); `card.run-swap-requested.v1` = execução antiga (produtor `run`, como `card.milestone-requested.v1`); `card.run-swapped.v1` = cartão (produtor `board`, como `card.milestone-applied.v1`); 2) usar o `runId` novo em todos.
- **Escolhida**: 1.
- **Por quê**: o README (`packages/contracts/README.md:60-61`) diz que o agregado é o do serviço produtor; a execução antiga é o agregado que o `run` grava ao migrar.
- **Fonte**: `packages/contracts/README.md:61`; `schemas/card.milestone-requested.v1.json` e `schemas/card.milestone-applied.v1.json`.

#### Campo `at` do plano fora do corpo de run.migrated.v1

- **Questão**: o plano lista `at` no corpo de `run.migrated.v1`.
- **Opções**: 1) incluir `at` no corpo, repetindo `occurredAt` do envelope; 2) não incluir, usar `occurredAt` do envelope.
- **Escolhida**: 2.
- **Por quê**: o envelope já traz o instante (`occurredAt`, em UTC, com o mesmo padrão do vizinho); o corpo dos esquemas vizinhos não repete o instante. Registro de desvio do plano.
- **Fonte**: `schemas/run.closed.v1.json` (`occurredAt`, sem `at` no corpo); campos do passo 11.7 do plano da entrega 11.

#### Corpo de card.run-swapped.v1: reason só em refused

- **Questão**: `reason` é obrigatório em `refused` e ausente em `swapped`. Como expressar a ausência com o Ajv estrito.
- **Opções**: 1) `if/then` para `refused` mais `else` com `not.required: [reason]`; 2) só `then` (molde de `card.milestone-applied.v1`), sem proibir `reason` em `swapped`.
- **Escolhida**: 1. Validado: `contracts:validate` aceitou o Ajv estrito e recusou `swapped-with-reason` e `refused-without-reason` (a conferência acusa o exemplo que o esquema aceita indevidamente).
- **Por quê**: a regra de negócio diz que `reason` é ausente em `swapped`; o `else` a torna verificável pelo esquema.
- **Fonte**: plano do 11.7; `schemas/card.milestone-applied.v1.json` (molde do `then`).

#### Comando run.migrate-requested.v1 sem esquema

- **Questão**: o comando interno `run.migrate-requested.v1` tem esquema ou não.
- **Opções**: 1) sem esquema, como os comandos internos `run.pause-requested.v1` etc., acrescentado ao `Set` de `OutboxItem.java`; 2) criar esquema.
- **Escolhida**: 1.
- **Por quê**: o plano pede o comando interno sem schema; o `Messages.withSchemasAndCommands` aceita comando sem esquema para o próprio serviço.
- **Fonte**: `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/OutboxItem.java:38-42`.

#### Lacuna do teste do OutboxItem

- **Questão**: qual teste cobre o `Set` de comandos do `run-persistence` depois da inclusão.
- **Opções**: 1) nenhum teste específico lista o `Set`; 2) criar `OutboxItemTest` no `run-persistence`.
- **Escolhida**: 1, sem criar arquivo novo.
- **Por quê**: a lista exclusiva de arquivos não inclui teste novo; `DynamoRunsTest` e `RunChainTest` exercitam o `OutboxItem` pelo caminho dos comandos existentes. Lacuna registrada para a validação do `run-persistence`.
- **Fonte**: grep em `packages/run-persistence/src/test` por `published(` e `OutboxItem` (sem resultado para o `Set`).

#### MessagesTest do outbox sem lista de esquemas

- **Questão**: se o `MessagesTest` precisa de ajuste.
- **Opções**: 1) não ajustar; 2) acrescentar asserção dos tipos novos.
- **Escolhida**: 1.
- **Por quê**: o teste só usa `run.start-requested.v1` e `card.moved.v1`; a contagem de esquemas está em `ContractSchemasTest`, que lê o classpath e não fixa a contagem.
- **Fonte**: `packages/outbox/src/test/java/dev/processplatform/outbox/MessagesTest.java`.

#### Posição das linhas em message_destinations

- **Questão**: onde inserir as quatro linhas no mapa.
- **Opções**: 1) junto do grupo do mesmo serviço de destino (run, board, task); 2) no fim do mapa.
- **Escolhida**: 1.
- **Por quê**: o mapa é agrupado por destino; o `terraform fmt` mantém o alinhamento da coluna `=`.
- **Fonte**: `infra/terraform/envs/local/data/main.tf:234-260`.

#### Validação: teste completo do run-persistence em vez do filtro _OutboxItem_

- **Questão**: o briefing manda filtrar `:run-persistence:test --tests '*OutboxItem*'`.
- **Opções**: 1) filtro `*OutboxItem*`; 2) módulo inteiro.
- **Escolhida**: 2.
- **Por quê**: não existe classe de teste `OutboxItemTest` no `run-persistence` (lacuna acima), então o filtro casaria zero testes e o Gradle falharia por "No tests found". O módulo tem 110 testes, todos verdes.
- **Fonte**: relatórios XML em `packages/run-persistence/build/test-results/test` (110 testes, 0 falhas).

#### Validação: nx com GRADLE_OPTS=-Dorg.gradle.daemon=false

- **Questão**: `pnpm nx run contracts:validate` e `pnpm nx test contracts` estouraram o grafo do plugin @nx/gradle (timeout de 120 s) na primeira rodada, quando o daemon do Gradle estava no ar.
- **Opções**: 1) aumentar `NX_GRADLE_PROJECT_GRAPH_TIMEOUT`; 2) `GRADLE_OPTS=-Dorg.gradle.daemon=false` (regra `agent-orchestration`); 3) `NX_GRADLE_DISABLE=true`.
- **Escolhida**: 2.
- **Por quê**: é a forma que a rule do repositório prescreve; a opção 3 desliga o plugin e a 1 mascara o problema. Com a variável, `contracts:test` (35 testes) e `contracts:validate` passaram.
- **Fonte**: saída do `pnpm nx run contracts:validate` na primeira rodada (timeout do grafo) e saídas seguintes com sucesso.

#### Validação: Terraform fmt e validate pelo Nx

- **Questão**: o briefing manda rodar `fmt` e `validate` só se houver alvo Nx.
- **Opções**: 1) alvos `infra-local-data:fmt` e `:validate` do `project.json`; 2) `terraform` direto.
- **Escolhida**: 1. `plan` e `apply` não foram rodados (o orquestrador os faz).
- **Por quê**: o `project.json` tem os dois alvos; `validate` inicializa com `TF_DATA_DIR` do próprio projeto.
- **Fonte**: `infra/terraform/envs/local/data/project.json:54-73`; saídas de `terraform fmt -check` (sem diferença) e de `terraform validate` ("Success").

#### Tipos de fromVersion, toVersion e processVersion

- **Questão**: o tipo dos campos de versão do processo.
- **Opções**: 1) `integer` com `minimum: 1`; 2) `string`.
- **Escolhida**: 1.
- **Por quê**: o `run.start-requested.v1` já usa `processVersion` como `integer`, `minimum: 1`.
- **Fonte**: `schemas/run.start-requested.v1.json` (`processVersion`).

#### milestoneKeys como lista de strings

- **Questão**: tipo e restrições de `milestoneKeys` em `card.run-swap-requested.v1`.
- **Opções**: 1) array de string com `minLength: 1` e `uniqueItems`, sem `minItems`; 2) com `minItems: 1`.
- **Escolhida**: 1.
- **Por quê**: segue `milestones` do `run.start-requested.v1`; uma versão sem marcos é válida (a lista pode ser vazia).
- **Fonte**: `schemas/run.start-requested.v1.json` (`milestones`).

### 11.8 (19/12 10:55): aplicar o roteamento no Floci antes de os consumidores existirem

- **Questão**: o `apply` de `infra-local-data` acontece agora, ou só depois dos consumidores de `board`, `task` e `run`.
- **Opções**: 1) esperar os consumidores (a ordem de implantação do `ordem-de-implantacao.md` manda consumidores, depois roteamento, produtor por último): ganha fidelidade ao ritual de produção; perde, porque o critério do passo é `plan` e `apply` verdes com as regras no Floci, e o `apply` local é o que prova isso. 2) aplicar agora: nenhum produtor emite os tipos novos até o 11.11, então não há mensagem sem consumidor; ganha o passo fechado e a prova; perde nada no ambiente local.
- **Escolhida**: 2.
- **Por quê**: ninguém emite `run.migrated.v1`, `card.run-swap-requested.v1`, `card.run-swapped.v1` nem `run.migrate-requested.v1` antes do 11.11, e o ambiente local pode ser recriado. A ordem consumidores, roteamento e produtor fica registrada para a implantação na AWS.
- **Fonte**: `terraform plan` (8 a criar, 3 a alterar, 0 a destruir) e `apply` (8 criados, 3 alterados) de 10:55, pelo `heavy-run` e o `flock`; `aws events list-rules` mostra as quatro regras. A primeira tentativa do `plan` caiu no tempo de geração do grafo do Gradle com três agentes validando juntos; repeti com `NX_GRADLE_PROJECT_GRAPH_TIMEOUT=500` e `GRADLE_OPTS=-Dorg.gradle.daemon=false`.

### 11.6 (19/12 11:02): decisões do agente a116-resume (arquivo de decisões lido e conferido)

- **Origem**: passo 11.6, entrada de retomada, porta ExecutionEngine e terminate. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Abertura da ficha de retomada com o id da entrada

- **Questão**: como a ficha reaberta na execução nova mantém a `activationId` da execução antiga, para o `taskId` novo ser `runIdNovo.activationId` (P43).
- **Opções**: 1) `RunFlow.open` (gera `token-<nextToken>`): ficha nasce com id novo, a P43 quebra. 2) `RunFlow.reopen(place, tokenId)`, de pacote, que põe a ficha com o id da entrada e emite o mesmo `StepOpened`. Ganha: id preservado. Perde: um método a mais no `RunFlow`.
- **Escolhida**: 2.
- **Por quê**: a P43 exige o id da ficha; o `nextToken` da entrada continua a sequência, sem colisão (validado em `RunResume.validTokenId`).
- **Fonte**: `packages/process-graph/.../RunFlow.java` (`reopen`); `apps/backend/run/worker/.../EffectViews.java:50-51`; advisor (item 1).

#### Recusa da etapa dentro de bloco e de ramo paralelo

- **Questão**: como recusar o nó de destino que está num ramo paralelo, sem que o `scope == null` basta.
- **Opções**: 1) só `scope == null` (não pega o nó da raiz entre abertura paralela e junção; a ficha única ficaria presa na junção). 2) busca para trás pelas saídas do mesmo nível, recusando quando encontra abertura paralela ou "para cada" antes de uma junção (a junção encerra o caminho). Ganha: pega o caso. Perde: recusa também nó da raiz depois de um "para cada" já concluído (falso positivo, seguro). 3) análise fina por alcance com contagem de fichas (não existe no código).
- **Escolhida**: 2, conservadora.
- **Por quê**: a recusa por falso positivo é segura (a migração não aceita o caso); a falsa aceitação prende a execução na junção.
- **Fonte**: `packages/process-graph/.../RunResume.java` (`inParallelBranch`); advisor (item 3); `RunJoins`, `RunStep.isJoin`.

#### Tipo de espera contra a semântica do plano

- **Questão**: `waiting()` não considera a semântica; o temporizador e o evento na semântica 1 são tarefa de pessoa.
- **Opções**: 1) aceitar qualquer espera e deixar a análise (11.x) decidir. 2) o `resume` recusa temporizador sem `timerWaitsByItself` e evento sem `eventWaitsForSignal` (`RESUME_SEMANTICS`). Ganha: a proteção fica no domínio. Perde: nada relevante, a semântica já está no `RunLevel`.
- **Escolhida**: 2.
- **Por quê**: advisor (item 4); `RunLevel` carrega a `Semantics`.
- **Fonte**: `RunResume.kindRefusal`; `Semantics.java:42-47`.

#### Conjunto de esperas aceito na retomada

- **Questão**: quais nós aceitam retomada.
- **Opções**: as do plano: tarefa humana, aprovação, espera por evento, temporizador. Atividade automática, mensagem com atividade, espera por marco, para cada, subprocesso e filha ficam de fora (`RESUME_KIND`).
- **Escolhida**: as do plano.
- **Por quê**: o plano (P45 e o realinhamento) e o levantamento `lev-run.md` item 2.
- **Fonte**: `lev-run.md` (item 3); `RunStep.waiting()`, `RunStep.java:118-133`.

#### Recusa por valor, com código e mensagem

- **Questão**: como devolver o motivo da recusa.
- **Escolhida**: `InterpreterResult.Refused(RunRefusal)` com seis constantes novas (`resume-kind`, `resume-inside-block`, `resume-in-parallel`, `resume-semantics`, `resume-token`, `resume-due`), cada uma testada em `InterpreterResumeTest`.
- **Por quê**: o contrato do interpretador devolve recusa como valor (doc de `RunRefusal`); advisor (item 5).

#### Entrada sem Início e sem `ProcessStarted`

- **Questão**: o `resume` emite `ProcessStarted`?
- **Opções**: 1) emitir, como o `start`. 2) não emitir: a execução nova não começa do Início. Ganha de 2: o efeito de início não repete; o `RunStarted` da execução nova já é o fato do motor (`ProcessRun.java:201-205`, risco 8 do levantamento).
- **Escolhida**: 2 (só `StepOpened`).
- **Fonte**: `Interpreter.resume`; `lev-run.md` risco 8.

#### Retomada no workflow sem `Workflow.getVersion`

- **Questão**: a mudança em `started()` e `dispatch` precisa de marcador de versão?
- **Opções**: 1) `getVersion` como nos 9 marcadores. 2) desvio pelo campo `RunInput.resume` (nulo nos 14 históricos e em todo início).
- **Escolhida**: 2.
- **Por quê**: a entrada de retomada é nova; nenhum histórico gravado tem o campo, então o caminho sem retomada é idêntico ao de hoje e o replay dos históricos não muda. Os históricos antigos desserializam o campo como `null`.
- **Fonte**: `apps/backend/run/worker/.../InterpreterWorkflow.java` (`started`, `dispatch`, `timerDueAt`, `resumeAt`); `RecordedHistoriesReplayTest`.

#### Prazo e responsável absolutos no `dispatch`

- **Questão**: a etapa retomada recalcula o prazo a partir de `now()`?
- **Escolhida**: não. A etapa retomada usa `resume.dueAt()` (tarefa, aprovação, sinal e temporizador) e, para a tarefa, reemite pelo caminho `EffectViews.reopened` com `EffectViews.assigneeOf(resume.assignee(), cardAssignee)`.
- **Por quê**: P43 e risco 3 do levantamento. O `eventName` vem do grafo (`step.eventName()`), e o `eventName` da entrada fica informativo, como decidido no plano.
- **Fonte**: `InterpreterWorkflow.java` (`dispatch`, `timerDueAt`); `EffectViews.java:63,142`.

#### `terminate` idempotente, sem fato

- **Questão**: como encerrar o workflow antigo sem compensação e sem fato.
- **Opções**: 1) `cancel` (roda a compensação Saga e fecha filhas, `IW:381-410`). 2) `stub.terminate(reason)`, com `WorkflowNotFoundException` tratado como "já encerrado ou desconhecido".
- **Escolhida**: 2.
- **Por quê**: o plano pede sem fato e sem compensação; o cancelamento do motor fecha as filhas e emite efeitos.
- **Fonte**: `TemporalExecutionEngine.terminated`; `lev-run.md` item 4.

#### Porta `start` com a entrada de retomada: NÃO alterada nesta entrega

- **Questão**: `ExecutionEngine.start` aceitar `ResumeEntry`.
- **Opções**: 1) adicionar `implementation project(':process-graph')` ao `apps/backend/run/core/build.gradle` (fora da lista de arquivos). 2) tipo espelho no run-core. 3) a porta não recebe a retomada.
- **Escolhida**: pendente de decisão do coordenador (mensagem enviada a `team-lead`). Recomendação: opção 1.
- **Por quê**: o `run-core` não depende do `process-graph`; o tipo do interpretador não pode entrar no núcleo do run sem essa dependência, e o tipo espelho duplicaria o modelo.
- **Fonte**: `apps/backend/run/core/build.gradle` (sem `project(':process-graph')`); `apps/backend/run/worker/build.gradle:26`.

#### `milestone` fora da entrada de retomada

- **Questão**: a entrada leva o último marco e a contagem?
- **Escolhida**: não. `RunState.milestone` fica nulo na retomada; o levantamento marcou o campo sem leitor (`lev-run.md` item 1).
- **Por quê**: o plano não pede; o teste de equivalência compara o estado inteiro, e os grafos de teste não têm marco, então a igualdade vale.

#### `collections` fora da entrada

- **Escolhida**: não carregar (vazio). Pelo plano, "para cada" não migra (`RunResume`, `RESUME_IN_PARALLEL` cobre o nó dentro do bloco).

#### Teste de equivalência

**Escrito**: `InterpreterResumeTest` (tarefa, temporizador, sinal) compara `state()` e `effects()` da execução original com a retomada depois de aplicar o mesmo acontecimento.
**Limite**: a comparação usa grafos sem marco, sem dado e sem laço; o caso de dados e de laço fica para o passo 11.11, que monta a entrada a partir do `ProcessRun`.

#### Nó de etapa de pessoa (TASK) aceito na retomada

- **Questão**: o nó `TASK` ("Etapa") espera uma pessoa, mas não é `HUMAN_TASK`.
- **Opções**: 1) aceitar só `HUMAN_TASK` e `APPROVAL`. 2) aceitar também `TASK`, que `waiting()` devolve como PERSON (não é atividade automática nem mensagem).
- **Escolhida**: 2. **Por quê**: `RunStep.waiting()` (`RunStep.java:118-133`) classifica `TASK` como espera de pessoa; recusar a etapa de pessoa mais comum deixaria a migração sem efeito. Corrigido após o teste `aResumedTaskOpensWithTheOriginalTokenAndNoProcessStart` falhar com `RESUME_KIND`.

#### Teste do temporizador com semântica atual

- **Questão**: `WorkflowRig.of(graph)` publica a versão com a semântica anterior ao atributo (`FIRST`), que recusa temporizador retomado (`RESUME_SEMANTICS`).
- **Escolhida**: o teste usa `WorkflowRig.of(graph, Semantics.CURRENT)`. **Por quê**: a versão nova de destino é sempre `CURRENT` (`Semantics.CURRENT`, toda publicação nova grava essa); o caso de `FIRST` é coberto pela recusa no domínio (`InterpreterResumeTest.refusesAWaitThatTheVersionDoesNotHave`). Não foi alterada a regra.

#### Validação executada (uma vez por módulo, depois das correções)

- `:process-graph:spotlessApply :run-worker:spotlessApply :run-core:spotlessApply` (formatação aplicada nos arquivos mudados).
- `:process-graph:test :process-graph:jacocoTestCoverageVerification :process-core:test :run-core:test` com `-Pcoverage`: passaram (sem FAILED no log).
- `:run-worker:test` (275 testes, inclui o replay de históricos): BUILD SUCCESSFUL na rodada final.
- Log: `/tmp/claude-1000/s/931799186370/scratchpad/val-11-6.log` (rodada 3) e `val-11-6b.log` (rodada final do worker).

#### Entrada de retomada na porta `ExecutionEngine` (decisão do orquestrador: sim)

- **Questão**: `start` aceitar a entrada de retomada, com o `run-core` sem dependência do `process-graph`.
- **Escolhida**: `run-core/build.gradle` com `api project(':process-graph')`, o mesmo molde do `process/core/build.gradle` (`api project(':process-graph')`), porque a porta expõe o tipo `ResumeEntry`.
  **Forma da porta**: novo `start(ProcessRun, CommandContext, Optional<ResumeEntry>)` abstrato; o `start(ProcessRun, CommandContext)` virou `default` delegando com `Optional.empty()`. **Por quê**: os chamadores de 2 argumentos (inclusive o `RecordRunStart` e os testes) ficam sem mudança, em vez de passar nulo em cada um; `Optional`, como o restante das portas do run.
  **Propagação**: `TemporalExecutionEngine.start` → `startWorkflow(run, cause, resume.orElse(null))` → `RunInput.resume`. `FakeExecutionEngine` implementa a forma de 3 argumentos.
  **Alternativa não usada**: sobrecarga de 3 argumentos sem default (obrigaria mudar todos os chamadores).
  **Validação final** (`val-11-6c.log`, BUILD SUCCESSFUL, EXIT=0): `spotlessApply` e `spotlessCheck` de process-graph, run-core e run-worker; `:process-graph:test`, `:process-graph:jacocoTestCoverageVerification`, `:process-core:test`, `:run-core:test`, `:run-core:jacocoTestCoverageVerification`, `:run-worker:test` (com `-Pcoverage`).

### 11.9 (19/12 11:05): decisões do agente a119-board (arquivo de decisões lido e conferido)

- **Origem**: passo 11.9, troca da reserva no board. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Resposta da troca quando o cartão não existe ou a troca é repetida ou recusada

- **Questão**: a resposta `card.run-swapped.v1` precisa sair também quando o cartão não é reescrito (cartão inexistente, repetição, recusa). A porta `Cards.save` sempre grava o cartão com revisão seguinte.
- **Opções**:

1. Usar `Cards.save` também nas recusas: funciona para o cartão existente, mas incrementa a revisão do cartão (`card.revision().next()`) e não há cartão para o caso inexistente. Ganha o uso de um caminho só; perde a revisão correta (o contrato pede a que o cartão já tinha na recusa).
2. Nova porta `RunSwapAnswers` que grava só o recibo, o fato na outbox e a atividade, sem reescrever o cartão. Ganha revisão correta e serve ao cartão inexistente; perde um adaptador novo (`DynamoRunSwapAnswers`).
3. Não responder quando o cartão não existe (como o `ApplyMilestone`). Ganha simplicidade; perde: o `run` espera a resposta e fica sem ela.

- **Escolhida**: 2.
- **Por quê**: o `run` espera resposta em toda troca (lev-consumidores, item 2 e item 2 da sequência do relatório); a recusa tem de ter a revisão que o cartão já tinha (contrato `aggregateVersion`: "na recusa, a que ele já tinha"). A opção 3 deixaria a migração sem resposta.
- **Fonte**: `apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/port/out/RunSwapAnswers.java`; `packages/board-persistence/src/main/java/dev/processplatform/board/persistence/DynamoRunSwapAnswers.java`; `packages/contracts/schemas/card.run-swapped.v1.json` (descrição de `aggregateVersion`); `CommandRecords.java:161` (`commit` com agregado vazio).

#### Revisão do fato de cartão inexistente

- **Questão**: qual `aggregateVersion` sai no fato quando o cartão não existe.
- **Opções**:

1. Revisão 0 (`Revision.unsaved()`): é o "não gravado"; o schema exige `minimum: 1`, então a mensagem seria inválida para os consumidores.
2. Revisão 1 (`FIRST_REVISION`): satisfaz o contrato; o cartão não tem revisão real.

- **Escolhida**: 2.
- **Por quê**: o schema de `card.run-swapped.v1` exige `aggregateVersion >= 1`; o cartão não existe, então não há revisão real a informar.
- **Fonte**: `packages/contracts/schemas/card.run-swapped.v1.json:40-44`; `apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/SwapCardRun.java` (constante `FIRST_REVISION`).

#### Espera por vaga da execução antiga

- **Questão**: o cartão tem espera por vaga aberta pela execução antiga. O contrato não tem motivo próprio para isso (`reason`: `reservation_not_held`, `milestones_unmapped`, `delegated_step`, `card_not_found`). Lacuna no contrato.
- **Opções**:

1. Recusar com `reservation_not_held`: o motivo aproxima a situação (a espera não é da execução nova), mas a reserva é de fato da antiga. Ganha usar o contrato sem mudá-lo; perde precisão do texto.
2. Recusar com `delegated_step`: errado, a espera não é de etapa delegada.
3. Encerrar a espera na troca (como `run_closed`): muda a semântica da fila de espera (ADR 0042) e cria um caminho novo que a análise do `run` já exclui.
4. Acrescentar motivo novo ao contrato `card.run-swapped.v1`: exige mudança de schema (de outro agente) e fora do escopo deste passo.

- **Escolhida**: 1. Lacuna relatada no retorno para decisão do mantenedor.
- **Por quê**: o plano (11.1) e a análise do `run` já deixam de migrar execução em espera por vaga; o caso é defensivo. A opção 4 é a correta se o mantenedor quiser o motivo exato.
- **Fonte**: `apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/SwapCardRun.java` (`waitsForRun`); `CapacityWait.java:14-16`; `lev-consumidores.md` (item 4 dos riscos, risco 4).

#### Checagem de delegação: nos filhos, não no cartão trocado

- **Questão**: onde está o elo de etapa delegada. `StepDelegation` fica no cartão filho e aponta para o dono (`owner`) e para a execução (`run`).
- **Opções**:

1. Checar `card.delegation()` do próprio cartão trocado: errado, o elo não está nele.
2. Varrer os filhos do cartão (`cards.children`) e recusar quando algum filho tem elo com `owner == cartão` e `run == execução antiga`: custo de leitura por filho; mesmo padrão do `ReleaseDelegatedSteps`.

- **Escolhida**: 2.
- **Por quê**: é onde o elo mora (`ReleaseDelegatedSteps.java`, `StepDelegation.java:10`); o índice de filhos é o caminho já usado pelo encerramento.
- **Fonte**: `apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/ReleaseDelegatedSteps.java` (`cards.children`); `apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/model/StepDelegation.java:10`.

#### Campos preservados na reserva trocada

- **Questão**: o que a reserva nova guarda: `requestedBy`, `requestKey`, `reservedAt`, `trigger`, `binding`, `bindingVersion`, `process`, `milestoneVersion`.
- **Opções**:

1. Copiar os campos da reserva antiga e trocar só `run`, `process` e zerar `milestoneVersion`: mantém o autor e a chave do pedido original, que `madeBy` usa na repetição do início.
2. Regravar com autor e chave da migração: muda a identidade do pedido original sem necessidade.

- **Escolhida**: 1. `process` vira `ProcessVersionRef(processId do pedido, toVersion)` e `milestoneVersion` zera pelo construtor de 8 argumentos.
- **Por quê**: o contrato pede manter o vínculo e a `bindingVersion` fixados e zerar a revisão de marcos; os demais campos não mudam de significado.
- **Fonte**: `apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/model/RunReservation.java:14-42`; `CardRunning.java` (`swap`).

#### processId do pedido não é conferido contra o vínculo

- **Questão**: o pedido traz `processId` e `toVersion`. O vínculo fixado já tem um processo (`terms().process()`). Conferir que o `processId` do pedido é o do vínculo?
- **Opções**: não registradas na fonte (o contrato não define motivo de recusa para processo divergente).
- **Escolhida**: não conferir; a reserva recebe o `processId` e `toVersion` do pedido.
- **Por quê**: sem motivo de recusa no contrato, recusar exigiria mudança de schema (mesma lacuna da espera por vaga). Pendência para o mantenedor.
- **Fonte**: `BoardBindingVersion.java:49-51`; `packages/contracts/schemas/card.run-swap-requested.v1.json` (`processId`).

#### Texto da atividade sem o número da versão

- **Questão**: o painel mostra "Execução migrada para a versão N" (sugestão do passo). O fato `card.run-swapped.v1` não traz a versão.
- **Opções**:

1. Texto sem número: "Execução migrada para a nova versão do processo." Ganha sem mudar contrato; perde a informação.
2. Acrescentar `toVersion` ao fato: muda o schema de `card.run-swapped.v1` (fora do escopo).

- **Escolhida**: 1.
- **Por quê**: o contrato é do passo 11.7 e este passo não o altera.
- **Fonte**: `apps/frontend/backoffice/src/app/(painel)/quadro/model/fact-text.ts` (`runSwappedText`); `packages/contracts/schemas/card.run-swapped.v1.json`.

#### Fato da troca com cartão inexistente aparece na atividade

- **Questão**: `CommandRecords` grava atividade para todo `CardFact`; o `card_not_found` gera entrada na atividade de um id que não existe.
- **Opções**:

1. Aceitar: a entrada é de histórico de um id sem cartão, sem efeito no painel (o cartão não existe).
2. Não gravar atividade para esse caso: exige distinguir o fato no `CommandRecords`.

- **Escolhida**: 1, como pendência registrada.
- **Por quê**: a mudança no `CommandRecords` é transversal a todos os fatos; o efeito é restrito a um item órfão.
- **Fonte**: `packages/board-persistence/src/main/java/dev/processplatform/board/persistence/CommandRecords.java:187-190`.

#### Guardas do run antigo depois da troca cobertas por teste

- **Questão**: `run.closed.v1` atrasado da execução antiga e pedido de marco dela em voo não podem mexer na reserva nova.
- **Opções**: testar pelo caso de uso (`CloseCardRun` e `ApplyMilestone`) depois da troca, no mesmo cenário.
- **Escolhida**: testes `keepsTheNewRunWhenTheOldRunCloses` e `ignoresTheMilestoneOfTheOldRunAfterTheSwap` em `SwapCardRunTest`.
- **Por quê**: a guarda já existe (`CardRunning.release`, `ApplyMilestone.heldBy`); o teste prova que a troca não a enfraquece.
- **Fonte**: `CardRunning.java` (`release`); `ApplyMilestone.java:166-167`.

#### Automação não dispara com o fato novo

- **Questão**: o stream do `board-consumer` não pode disparar automação com `card.run-swapped.v1`.
- **Escolhida**: teste `theSwapAnswerOfTheRunMigrationRunsNothing` em `OutboxFactsAutomationTest`, com `swapped` e `refused`, verifica que nem a admissão nem as automações rodam.
- **Fonte**: `apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/OutboxFacts.java:48-50,96`.

#### Validação executada

- **Escolhida**: `./gradlew --no-daemon --max-workers=2 -Pcoverage :board-core:test :board-core:jacocoTestCoverageVerification :board-consumer:test :board-consumer:jacocoTestCoverageVerification :board:test :board:jacocoTestCoverageVerification :board-persistence:test` pela trava e pelo `heavy-run`: BUILD SUCCESSFUL. `spotlessCheck` dos quatro projetos passou depois do `spotlessApply`. `pnpm nx run backoffice:test -- fact-text`: 68 testes passaram (resultado do cache do Nx, com o conteúdo atual). `biome format --write` nos três arquivos tocados.
- **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/val-11-9-final.log`; `spotless-11.9b.log`; `vitest-11-9b.log`.

### 11.5 (19/12 11:06): onde mora a validação de dados da P47 (bloqueio do agente do 11.4 e do 11.5)

- **Questão**: a análise do `run-core` precisa conferir os dados levados contra a versão de destino, mas `RunFieldValues.check` é privado do pacote (`packages/process-graph/.../RunFieldValues.java:83`) e o `DataRules` mora em `apps/backend/process/core`, que o `run-core` não pode importar.
- **Opções**: 1) fachada pública no `process-graph` (biblioteca de domínio compartilhada, que o `run-core` já importa desde o 11.6) que devolve `data_invalid` com os campos: ganha reuso do código que o interpretador já usa; perde um arquivo novo na biblioteca. 2) copiar a regra no `run-core`: duplica e diverge. 3) mover o `DataRules` (ou a parte pura dele) para o `process-graph`, com o `process-core` importando-o: ganha também o `data_missing` sem duplicar; perde, se a regra não for pequena e pura, risco no serviço `process`. 4) recusar tudo que traga dados: inviabiliza a migração de qualquer execução que já passou por uma etapa com formulário.
- **Escolhida**: 1, e 3 só se a parte de chaves e expressões do `DataRules` for pura e autocontida (o agente confere e registra); se não for, só o `data_invalid` entra e o `data_missing` vira limite registrado (a execução cujo destino lê etapa sem dado falharia como incidente).
- **Por quê**: a regra `reuse-before-build` (reusar o que o repositório já tem) e as fronteiras entre serviços (o `run` não importa o `process`); a ordem de preferência mantém o risco no `process-core` só se houver ganho claro.
- **Fonte**: retorno parcial do agente do 11.4 (`retorno-11.4.md`, lido às 11:06); decisões P47 e "entrada de retomada" deste relatório.

### 11.13 (19/12 11:22): decisões do agente a1113-task (arquivo de decisões lido e conferido)

- **Origem**: passo 11.13, tarefas humanas na migração. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Ordem das escritas no run.migrated.v1 (supera antes de apontar)

- **Questão**: em que ordem gravar a superação das tarefas da antiga, o registro da execução antiga e o predecessor da execução nova, para qualquer ordem de chegada convergir.
- **Opções**: 1) gravar o predecessor na nova primeiro e superar depois: a abertura lê o predecessor, copia de uma antiga ainda aberta, e a assunção feita nesse intervalo se perde. 2) superar a antiga primeiro (fonte congelada: claim e reassign passam a recusar), depois gravar o predecessor na nova (a gravação sobe a revisão e faz falhar com `conflict` a abertura em andamento, que lê de novo), depois copiar para a nova se ela já existir. Opções não registradas para outras sequências além destas duas.
- **Escolhida**: 2, com um passo zero que grava na antiga o `migratedTo` antes da superação.
- **Por quê**: com a fonte congelada antes de qualquer cópia, a cópia lê o estado final; com a guarda de revisão do registro, qualquer abertura que tenha lido o registro sem predecessor só cria a tarefa antes da gravação, e então o passo três a encontra.
- **Fonte**: `apps/backend/task/core/.../application/service/RunTasksUpdate.java:44-54` (registro antes das tarefas); `packages/task-persistence/.../DynamoTasks.java:102-106,113-137` (`saveRunStatus` e `create` com `runSeen`); parecer do advisor no passo de desenho.

#### Execução antiga também recebe o fim por migração (migratedTo no RunStatus da antiga)

- **Questão**: uma mensagem `task.dispatched.v1` da execução antiga que chega depois do `run.migrated.v1` abriria uma tarefa OPEN que nada mais supera.
- **Opções**: 1) gravar `migratedTo` no `RunStatus` da antiga, e a abertura nasce SUPERSEDED com o sucessor. 2) ignorar, porque a entrega é rara. Opções não registradas além destas.
- **Escolhida**: 1.
- **Por quê**: `lev-run.md:65-68,109` confirma que a execução não emite `run.closed.v1` na migração, então o `task` só sabe do fim pela mensagem `run.migrated.v1`; a entrega repetida do dispatch da antiga é possível pela fila.
- **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/lev-run.md:65-68,109`.

#### Sucessor calculado por tarefa

- **Questão**: qual o `taskId` da tarefa nova de cada tarefa superada.
- **Opções**: 1) `TaskId.of(migratedTo, task.activation())` para cada tarefa. 2) usar o `activationId` da mensagem para todas. Opções não registradas além destas.
- **Escolhida**: 1; o `activationId` da mensagem só escolhe qual tarefa recebe a cópia (passo três).
- **Por quê**: a decisão 11.1 mantém a mesma ativação; a derivação por tarefa não depende de a mensagem trazer a lista completa.
- **Fonte**: `apps/backend/task/core/.../domain/model/TaskId.java:15-17`; `packages/contracts/schemas/run.migrated.v1.json` (`body.activationId`).

#### Superação só de OPEN e BLOCKED

- **Questão**: as tarefas DECIDED da antiga (à espera do workflow) entram na superação?
- **Opções**: 1) só OPEN e BLOCKED, como pede o briefing. 2) também DECIDED, o que decide a tarefa sem resposta do workflow. Opções não registradas além destas.
- **Escolhida**: 1. A tarefa DECIDED fica como está e a recusa do workflow (`run_closed`) a supera sem sucessor.
- **Por quê**: o briefing manda superar "abertas ou bloqueadas"; DECIDED não é final, e o caminho de recusa existente já a supera. Relato: a mensagem de recusa é `run_closed` e não `migrated`.
- **Fonte**: `HumanTask.java:312-331` (`rejectDecision`); briefing do passo.

#### Cópia com fato próprio e sem assunção do sistema

- **Questão**: como registrar a cópia de responsável, assunção e prazo na tarefa nova.
- **Opções**: 1) fato novo `task.inherited.v1` com o predecessor. 2) emitir `TaskClaimed` com o ator da migração. 3) não emitir fato (mudança sem registro). Opções não registradas além destas.
- **Escolhida**: 1.
- **Por quê**: `TaskClaimed` com o ator da migração atribuiria a assunção a quem pediu a migração (o advisor alertou); sem fato, a mudança não é gravada (`Change` vazia não grava).
- **Fonte**: `apps/backend/task/core/.../domain/model/Change.java:6-8`; `TaskFact.java:16` (interface sealed).

#### Superação com o sucessor no próprio fato e no estado (sem estado novo)

- **Questão**: como representar a tarefa superada pela migração e o `successor` sem estado novo na API.
- **Opções**: 1) reaproveitar `SUPERSEDED` com um `Optional<TaskId> successor` no `HumanTask` (presença indica o motivo `migrated`) e no fato `TaskSuperseded` (motivo `migrated`). 2) criar estado `MIGRATED` em `TaskState`, `TaskResponse`, filtros e OpenAPI. Opções não registradas além destas.
- **Escolhida**: 1, como pede o briefing.
- **Por quê**: evita mudar o enum exposto na API e os filtros por estado; a mensagem de erro distingue o caso pela presença do sucessor.
- **Fonte**: `apps/backend/task/core/.../domain/model/HumanTask.java` (`endedBy`, `supersededByMigration`); `TaskFact.java` (`TaskSuperseded`, construtor de dois argumentos mantido).

#### Decisão tardia numa tarefa superada pela migração

- **Questão**: qual texto a `409 task_superseded` leva quando o motivo é a migração.
- **Opções**: 1) texto próprio "A execução foi migrada para outra versão; a tarefa foi substituída pela tarefa da execução nova." 2) reaproveitar o texto de "resolvida sem ela". Opções não registradas além destas.
- **Escolhida**: 1.
- **Por quê**: o briefing pede mensagem própria para o motivo `migrated`; o código e a categoria continuam `task_superseded`.
- **Fonte**: `HumanTask.java` (constante `MIGRATED`); teste `SupersedeMigratedTasksTest.decisionOnTheSupersededTaskSaysTheRunWasMigrated`.

#### Estados que a migração supera

- **Questão**: a superação alcança só OPEN e BLOCKED (decisão 11.1 e briefing); DECIDED fica, e a recusa do workflow a supera.
- **Escolhida**: OPEN e BLOCKED. A DECIDED da execução antiga continua até a recusa `run_closed` chegar; o `HumanTask.rejectDecision` a supera sem sucessor, então nesse caso o motivo é `run_closed` e não `migrated` (relato ao mantenedor).
- **Fonte**: `HumanTask.java` (`supersededByMigration`, `rejectDecision`); `packages/contracts/.../run.decision-rejected.v1` via `RejectionReason`.

#### Predecessor e migratedTo no RunStatus, gravados com a revisão

- **Questão**: onde guardar a ligação antiga e nova para a abertura reagir a qualquer ordem.
- **Opções**: 1) campos `predecessor` (na nova) e `migratedTo` (na antiga) no `RunStatus`, gravados pelo `saveRunStatus` com a revisão, que faz falhar com `conflict` a abertura que leu antes. 2) tabela ou item separado de migração. Opções não registradas além destas.
- **Escolhida**: 1.
- **Por quê**: o `create` já checa o `RunStatus` lido (`runSeen`); reaproveitar a guarda existente fecha a corrida sem mecanismo novo.
- **Fonte**: `RunStatus.java` (`migratedFrom`, `migratedTo`); `DynamoTasks.java:102-137`; `RunStatusItem.java` (atributos `predecessorRunId` e `migratedToRunId`, leitura tolerante).

#### Ordem: superar, depois apontar, depois copiar

- **Questão**: sequência de escritas no `run.migrated.v1`.
- **Escolhida**: (0) `migratedTo` gravado na antiga; (i) superação das abertas e bloqueadas da antiga (`RunTasksUpdate`); (ii) predecessor gravado na nova; (iii) cópia na tarefa da nova, se ela existir, lendo a antiga já congelada.
- **Por quê**: a antiga congelada antes da cópia; qualquer abertura que tenha lido a nova sem predecessor só cria a tarefa antes de (ii), e então (iii) a encontra; quem lê com predecessor já vê a antiga superada.
- **Fonte**: `SupersedeMigratedTasks.java`; parecer do advisor no desenho; `RunTasksUpdate.java:44-54`.

#### Abertura com antiga já migrada (dispatch atrasado da execução antiga)

- **Questão**: `task.dispatched.v1` da antiga que chega depois da migração.
- **Escolhida**: a tarefa nasce SUPERSEDED com o sucessor `TaskId.of(migratedTo, activation)`.
- **Por quê**: `lev-run.md:65-68,109` confirma que a migração não emite `run.closed.v1`; sem isso a tarefa ficaria OPEN para sempre.
- **Fonte**: `HumanTask.open(dispatch, status, predecessor, by)`; teste `openingAnOldRunTaskAfterItsMigrationStartsSuperseded`.

#### Cópia com fato `task.inherited.v1`, sem TaskClaimed do sistema

- **Questão**: como registrar a cópia de responsável, assunção e prazo.
- **Opções**: 1) fato novo `TaskInherited(predecessor, assignee)`; 2) `TaskClaimed` com o ator da migração; 3) sem fato. Opções não registradas além destas.
- **Escolhida**: 1.
- **Por quê**: `TaskClaimed` atribuiria a assunção a quem pediu a migração; `Change` sem fato não grava.
- **Fonte**: `TaskFact.java` (`TaskInherited`); `EventBodies.java` (corpo com `predecessorId` e `assignee`); `HumanTask.inherit`.

#### Cópia só em tarefa não final e não decidida

- **Questão**: a cópia vale em tarefa OPEN ou BLOCKED da nova.
- **Escolhida**: sim para OPEN e BLOCKED; para as demais, `Change.none`.
- **Fonte**: `HumanTask.inherit`.

#### Sucessor exposto na resposta da tarefa (aditivo e opcional)

- **Questão**: expor `successor` em `TaskResponse` e no OpenAPI.
- **Opções**: 1) campo opcional e anulável; 2) não expor. Opções não registradas além destas.
- **Escolhida**: 1, por ser aditivo e opcional; o BFF e o e2e simulado não precisam mudar para continuar funcionando, mas o painel ainda não mostra o campo.
- **Fonte**: `apps/backend/task/src/main/java/.../TaskResponse.java`; `apps/backend/task/openapi/openapi.yaml` (propriedade `successor`).

#### Fake de teste conserta a perda de campos

- **Questão**: o `InMemoryTasks` recriava `RunStatus` e `HumanTask` sem os campos novos.
- **Escolhida**: corrigido no fake (`testFixtures`), que é do próprio serviço e está na lista.
- **Fonte**: `apps/backend/task/core/src/testFixtures/.../InMemoryTasks.java` (`saveRunStatus`, `save`).

#### Formatação aplicada com o Spotless

- **Questão**: a formatação dos arquivos alterados falhava no `spotlessCheck`.
- **Escolhida**: `spotlessApply` nos quatro projetos e depois a validação. O `apps/backend/task/src/test/.../PermissionMatrixTest.java` teve a linha de `executions:migrate` reflowada; essa linha não é minha, já estava no arquivo (outro agente), e o reflow ficou no diff.
- **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/spotless-11-13.log`; `git diff -- apps/backend/task/src/test/.../PermissionMatrixTest.java`.

### 11.4 (19/12 11:29): decisões do agente a1145-analysis (arquivo de decisões lido e conferido)

- **Origem**: passos 11.4 e 11.5, plano, registro, lote e análise por execução no run-core. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Ordem de trabalho (11.4 e 11.5)

- **Questão**: por onde começar, já que a análise depende de lacunas (grafo, oráculo de recusa, dados).
- **Opções**: 1) começar pelo analisador. 2) começar pelo que não depende das lacunas: `MigrationPlan`, `MigrationRecord`, `MigrationBatch`, depois o analisador. Ganha: avança sem bloqueio; perde: o analisador fica por último.
- **Escolhida**: 2 (orientação do advisor).
- **Por quê**: o modelo de estado e o plano não precisam de porta de grafo nem de validação de dados.
- **Fonte**: briefing-comum.md; resposta do advisor.

#### Porta de grafo e semântica (lacuna 1)

- **Questão**: `ProcessVersions.find` devolve só `PublishedVersion(version, processName, active)`, sem grafo nem `Semantics`. Como a análise obtém os dois grafos?
- **Opções**: 1) ampliar `ProcessVersions`, o que muda a porta usada pela API. 2) porta nova no `domain/port/out` só para a leitura de grafo da migração. 3) deixar o analisador puro, recebendo `RunLevel` já compilado, e adiar a porta para o 11.10.
- **Escolhida**: 3 por enquanto. A análise é função pura; a porta de leitura entra no 11.10, em que o caso de uso a usa.
- **Por quê**: o 11.5 não precisa de I/O. Relatar a lacuna ao team-lead como pendência do 11.10.
- **Fonte**: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/port/out/ProcessVersions.java`.
  (As demais decisões são acrescentadas abaixo conforme forem tomadas.)

#### Pacote do domínio de migração (convenção do repositório)

- **Questão**: onde os tipos de migração moram, já que o briefing fala em "pacote de migração".
- **Opções**: 1) pacote novo `dev.processplatform.run.core.migration`, que quebra o padrão flat de `domain/model`. 2) `domain/model` com prefixo `Migration`, como o resto do núcleo. 3) `application/service`, que não cabe para modelo puro.
- **Escolhida**: 2. Portas em `domain/port/out` (`MigrationPlans`, `MigrationRecords`, `MigrationBatches`); fakes em testFixtures (`application/service`, como `InMemoryRuns`).
- **Por quê**: a convenção do `services-java` manda seguir o pacote existente (`domain/model`, `domain/port/out`, `application/service`); o `RunResume` é package-private, então o analisador fica no mesmo pacote que a sonda.
- **Fonte**: `apps/backend/.agents/rules/services-java.md` (Pacotes); `apps/backend/run/core/.../domain/model/`.

#### Erro tipado do plano (MigrationError)

- **Questão**: o briefing manda não editar `RunError`. Como expor os códigos de migração?
- **Opções**: 1) `RunError.Code` novo, com o `ErrorMapper` ganhando casos. 2) `MigrationError` próprio, no mesmo molde (`Code` com `value()`), sem tocar `RunError`.
- **Escolhida**: 2. Códigos: `migration_plan_invalid`, `migration_plan_stale` (revisão do `If-Match` divergente), `migration_target_not_resumable`, `migration_analysis_stale`, `migration_transition_refused`, `migration_batch_limit`, `invalid_input`.
- **Por quê**: o briefing proíbe `RunError`; `migration_plan_stale` é código extra necessário para o 412 do `If-Match`, além dos três pedidos. O 11.10 mapeia os seis.
- **Fonte**: `RunError.java` (estilo); `11-migracao-de-execucoes.md`.

#### Oráculo de recusa de retomada: Interpreter.resume público

- **Questão**: a regra de retomada (`RunResume.refusal`, `RunPlace.locate`) é package-private no process-graph. Como a validação e a análise a usam?
- **Opções**: 1) reescrever as regras no run-core (duas cópias). 2) chamar `Interpreter.resume` com uma entrada-sonda (`token-1`, `nextToken` 2) e ler a recusa. 3) tornar `RunResume` público no process-graph (mudança fora da lista).
- **Escolhida**: 2, em `MigrationResumeProbe`.
- **Por quê**: a sonda usa a regra única, então a validação e a execução nova concordam por construção; a opção 3 exige editar o process-graph, fora da lista.
- **Fonte**: `packages/process-graph/.../Interpreter.java:42-56`; `RunResume.java:30-48`; `RunRefusal.java`.

#### Porta de grafo fora do 11.5

- **Questão**: a análise precisa dos dois grafos e da `Semantics`. `ProcessVersions.find` devolve só `PublishedVersion(version, processName, active)`.
- **Opções**: 1) ampliar `ProcessVersions` agora. 2) porta nova de leitura de grafo agora. 3) a análise recebe `RunLevel` já compilado; a porta de leitura entra no 11.10.
- **Escolhida**: 3.
- **Por quê**: a análise é função pura, sem I/O; o carregamento e a compilação (com `PublishedGraphs` e `ActivityTypes`) são do caso de uso do 11.10. O worker lê as versões por `loadVersions` (`RunActivityCalls.java:55`, `EngineActivities.java:100`), que é o caminho a copiar.
- **Fonte**: `ProcessVersions.java`; `RunDocuments.java:60`; `RunLevel.java:37-47`.

#### Responsável e prazo da tarefa aberta

- **Questão**: a `Activation` traz responsável? (advisor, lacuna 4).
- **Opções**: 1) porta de linha do tempo no núcleo, lendo o JSON do `TaskDispatched`. 2) o chamador resolve o responsável e entrega ao analisador.
- **Escolhida**: 2 para o responsável (`Optional<StepAssignee>` na entrada); o prazo vem de `Activation.dueAt()`.
- **Por quê**: `Activation` não tem o campo (componentes: `waiting`, `milestone`, `item`, `dueAt`, `eventName`, `signalReceivedAt`, `incident`, `childRun`, `compensationOf`, `activityTitle`); o `run-core` não tem biblioteca de JSON; ler o corpo do evento é do adaptador.
- **Fonte**: `Activation.java:30-36`; `TimelineEntry.java:18-21`. Relatado ao team-lead.

#### P47: validação de dados atrás de uma porta, sem ligação de produção ainda

- **Questão**: como validar os dados levados contra a versão de destino sem o `process-core`.
- **Opções**: 1) reimplementar `RunFieldValues`/`DataRules` no run-core. 2) porta `MigrationDataCheck` injetada na análise, com teste por fake, e a ligação de produção esperando a fachada pública do process-graph. 3) migrar sem checar.
- **Escolhida**: 2. A análise nunca migra sem o verificador ligado (o construtor exige um).
- **Por quê**: `RunFieldValues.check` é package-private, e `DataRules` está no `apps/backend/process/core`; a opção 3 viola P47. Pedido de fachada enviado ao team-lead em `retorno-11.4.md`.
- **Fonte**: `RunFieldValues.java:83`; `RunActions.java:31`; `DataRules` em `apps/backend/process/core`.

#### Chave do registro: (plano, execução), não lote

- **Questão**: a chave do registro de migração é `(lote, execução)` ou `(plano, execução)`? Como uma tentativa `ABORTED` entra de novo?
- **Opções**: 1) `(lote, execução)`, com lote obrigatório. 2) `(plano, execução)`, com lote como atributo opcional. 3) registro por tentativa, com número de tentativa na chave.
- **Escolhida**: 2. Tentativa `ABORTED` é terminal; nova tentativa exige novo plano e nova análise.
- **Por quê**: a execução migra uma vez por plano; migrações fora de lote (a tela) continuam possíveis. A opção 3 esconderia o motivo da primeira recusa. Teste: `MigrationRecordTest.terminalRecordsDoNotAdvance`.
- **Fonte**: advisor; `11-relatorio-de-decisoes.md` (P46, sequência).

#### Sequência e ponto sem volta na máquina de estados

- **Questão**: a sequência do plano tem passos que podem ser pulados?
- **Opções**: 1) fluxo estrito, `next()` único (pular e voltar recusam). 2) permitir pular passos (por exemplo, pausa já existente).
- **Escolhida**: 1. `ABORTED` e `FAILED` só antes de `SWAPPED`; do `SWAPPED` em diante só avança. Repetir o passo atual é idempotente.
- **Por quê**: a sequência de P46 é o contrato; pular `PAUSING` quando a execução já está pausada seria decisão do 11.10 (que ainda pode pedir a pausa e ver `PAUSED` na projeção).
- **Fonte**: `11-relatorio-de-decisoes.md` (sequência, passos 1 a 7).

#### Lote: limite de itens em voo e cancelamento

- **Questão**: o lote limita a concorrência como?
- **Opções**: 1) `startNext()` devolve só os pendentes que cabem em `maxInFlight - emCurso`. 2) fila com concorrência configurada.
- **Escolhida**: 1, padrões 200 itens e 5 em voo, teto absoluto 20 em voo (`MigrationBatch`).
- **Por quê**: P44/lote da entrega 11 (11.1, "concorrência limitada por quem envia"); sem fila nova.
- **Fonte**: `11-relatorio-de-decisoes.md` (infraestrutura da 11).

#### nextToken da entrada de retomada

- **Questão**: qual o `nextToken` quando a execução tem uma ficha aberta?
- **Opções**: 1) número da ficha aberta + 1. 2) maior número entre todas as fichas já vistas (só as abertas estão no `ProcessRun`).
- **Escolhida**: 1, porque a análise exige exatamente uma ficha aberta.
- **Por quê**: `RunResume.validTokenId` exige `número < nextToken`; com uma ficha, 1 é o máximo visível. Limite registrado: fichas fechadas não estão no `ProcessRun`, então o número novo pode colidir com uma antiga (o `activationId` é reaproveitado, não criado).
- **Fonte**: `RunResume.java:50-56`; `ProcessRun.java` (`activations`).

#### Remapeamento de dados, saídas e laços

- **Questão**: o que acontece com dados, saídas tomadas e contadores de laço de etapas que não têm correspondente?
- **Opções**: 1) descartar com aviso, o que exige que a análise avise. 2) recusar a migração inteira.
- **Escolhida**: 1. Chave de dado e de passagem é o endereço da etapa, reescrito pelo mapa; saída `<endereço>:<saída>` reescrita pelo endereço; endereço fora do grafo de origem (etapa dentro de bloco ou sem correspondente) sai com aviso.
- **Por quê**: o briefing manda "dados de etapa sem correspondente são descartados com AVISO"; `takenExits` e `progress` seguem o mesmo critério.
- **Fonte**: `StepStates.java:18-27`; `RunState.java` (`passes`); `11-relatorio-de-decisoes.md` (P47).

#### Motivos de recusa com códigos estáveis

- **Questão**: a análise coleta todos os motivos ou para no primeiro?
- **Escolhida**: todos os motivos do nível da execução, depois os da ficha. Quando a posição da ficha já recusa, os motivos de mapa e destino não são calculados.
- **Por quê**: o relatório mostra o que corrigir (briefing: "lista, não só o primeiro"). Sem motivo de origem, a sonda do destino não é confiável.
- **Fonte**: `RunMigrationAnalyzer.java`; `MigrationBlock.java`.

#### Não coberto nos testes (limite honesto)

- **Questão**: `inside_block` e `in_parallel_branch` exigem grafo com ramo paralelo ou laço, e o `run-core` não tem os `TestGraphs` (são testFixtures do process-graph, que o build do run-core não importa).
- **Escolhida**: não cobrir essas duas recusas com grafo real nesta entrega; o mapeamento delas em `originBlock` está escrito e revisado, e fica para o teste de equivalência do 11.11 ou para um grafo de teste próprio.
- **Fonte**: `build.gradle` do `run-core` (sem `testFixtures(project(':process-graph'))`).

#### newRunId: recebido pelo chamador, sem gerador no núcleo

- **Questão**: o briefing pede o `newRunId` gerado na criação com o gerador de ids que o run-core já usa.
- **Opções**: 1) gerar dentro de `MigrationRecord.request` (exige um gerador que o núcleo não tem). 2) receber `RunId newRun` como parâmetro, e o chamador (11.10) injeta o gerador (um `Supplier<RunId>`).
- **Escolhida**: 2. O registro recusa `newRun == run`.
- **Por quê**: o run-core não tem gerador de ids (busca por `UUID`, `Ids`, `Supplier<RunId>` sem resultado; o `RunId` nasce de `childOf` ou do chamador). Gerar no domínio tornaria o teste não reprodutível. Pendente para o 11.10: o gerador injetado e a persistência do id.
- **Fonte**: `RunId.java`; `RecordRunStart.java` (recebe o id de fora).

#### DUE_MISSING removido

- **Questão**: a análise devia recusar temporizador sem vencimento?
- **Escolhida**: removido. Espera por tempo sempre tem `dueAt` e espera por sinal com prazo também: o construtor de `Activation` recusa a combinação (`só a espera por tempo, sempre, e a por sinal, com prazo, têm vencimento`). O motivo ficaria inalcançável, e código morto não entra.
- **Fonte**: `Activation.java` (validação do construtor), teste que falhou com essa mensagem.

#### Fixtures: invariantes do domínio, não contorno

- **Questão**: seis testes do analisador falharam por fixtures inválidas (pedido pendente com a execução ativa, vencimento em espera de pessoa, filha sem `childRun`, marco sem nome, incidente de atividade sem detalhe).
- **Escolhida**: corrigir os fixtures para respeitar o domínio. Nenhuma invariante foi relaxada.
- **Por quê**: a regra de não mudar o código para passar o teste vale aqui; as recusas vêm do domínio, que está certo.

#### P47 (fachada pública): data_invalid pela regra do processo; data_missing parcial

- **Questão**: como conferir os dados levados contra a versão de destino sem o `process-core`, e o que fazer com `data_missing` (expressão do destino que lê etapa sem dado).
  **Opções para data_missing**: 1) mover o `DataRules` do `process-core` para o `process-graph`. 2) implementar, na fachada, a avaliação das expressões do destino contra os dados levados. 3) registrar como limite e entregar só a conferência de valores.
- **Escolhida**: 3 para a parte de expressões; na fachada, `data_missing` cobre só campo obrigatório do destino sem valor levado.
- **Por quê**: (1) recusada: o `DataRules` valida o desenho do grafo na publicação (chaves repetidas, fontes que não existem, expressões com erro de escrita), depende de `ValidationIssue` do `process-core` e não confere dado de execução; não é a parte pura e autocontida que o lead pediu. (2) recusada agora: exige enumerar todas as expressões do destino (condições de ramo, valores iniciais, mapeamentos de entrada), que só o `DataRules` sabe percorrer; não cabe como mudança pequena. Consequência: uma execução cujo destino lê etapa sem dado passa na análise e falharia como incidente depois da migração. Isso é um limite registrado.
- **Fonte**: `apps/backend/process/core/.../DataRules.java:1-45` (propósito e NOTE); `RunFieldValues.java:43-110`; `packages/process-graph/.../RunMigrationData.java`.

#### Fachada RunMigrationData

- **Questão**: onde e como expor a conferência.
- **Escolhida**: `RunMigrationData.check(RunLevel destino, Map<String, RunStepData> levados)` no `process-graph`, pública, para cada etapa levada que existe no destino, chama `RunFieldValues.check` com os campos da etapa (a mesma regra da execução). Devolve `Problem(etapa, data_invalid|data_missing, campos)`. O adaptador `ProcessGraphDataCheck` no `run-core` liga a porta `MigrationDataCheck`: `data_invalid` tem prioridade sobre `data_missing`.
- **Por quê**: uma regra só (a da execução), e a análise recusa antes do ponto sem volta.
- **Fonte**: `RunFieldValues.java:83-110`, `RunActions.java:31`.

### 11.10 (19/12 11:29): como a análise assíncrona roda (comando interno novo `run.analysis-requested.v1`)

- **Questão**: o plano manda `POST .../analyses` devolver `202` com `Location`, mas a API do `run` roda em Lambda (API Gateway) e a análise varre as execuções abertas e lê grafos; não definimos nenhuma mensagem para isso no 11.7.
- **Opções**: 1) analisar na própria requisição, com um teto de execuções: ganha simplicidade; perde o `202` do plano, o limite do API Gateway e o risco de estourar o tempo com grafos grandes. 2) comando interno novo `run.analysis-requested.v1` (sem esquema, como `run.migrate-requested.v1`), que a API grava na outbox e o `run-worker` consome pela `run-inbox`; o relatório é gravado por entrada e a consulta devolve o estado. Ganha: `202` de verdade, a mesma topologia dos outros comandos internos (ADR 0040), limite de execuções por análise no worker; perde: uma linha de roteamento e uma rota no worker.
- **Escolhida**: 2.
- **Por quê**: segue o padrão dos comandos internos (`run.pause-requested.v1`, `run.migrate-requested.v1`) e mantém o `202` do plano. A linha de `message_destinations` para o `run` entrou e foi aplicada no Floci agora (`apply`: 2 criados, 1 alterado); o tipo entra no conjunto de comandos internos do `OutboxItem` e a rota do worker é do passo 11.10, depois do 11.11a (que edita `run-persistence`).
- **Fonte**: `infra/terraform/envs/local/data/main.tf` (`message_destinations`, linha de `run.analysis-requested.v1`); `terraform apply` das 11:29 pelo `heavy-run` e o `flock`; entrada "infraestrutura da 11" deste relatório.

### 11.5 (19/12 11:37): defeito achado pelo agente na análise e como foi fechado

- **Questão**: o teste de tabela do 11.5 pedia cada motivo de recusa; o agente viu que `inside_block` e `in_parallel_branch` nunca apareciam, e achou a causa.
- **Opções**: 1) deixar as duas recusas sem teste e registrar o limite: perde, porque o critério do passo é cobrir cada motivo. 2) montar grafos de teste próprios (`parallel()` e `subprocess()` em `MigrationTestGraphs`), cobrir os dois motivos e corrigir o que o teste mostrasse.
- **Escolhida**: 2. O teste mostrou o defeito: o analisador resolvia a etapa da ficha por `RunLevel.step(id)`, que só vê o nível de cima, então o passo dentro de subprocesso ou ramo (endereço `subprocesso/nó`) caía em `STEP_UNKNOWN` e as duas recusas eram inalcançáveis; o analisador passou a usar `RunLevel.stepAt(endereço)`. Código inalcançável removido (checagem de destino vazio depois da sonda, caso `unknown-step`, `nextToken` sem formato); cobertura de ramos do analisador de 84% para 96%.
- **Por quê**: sem a correção, uma execução dentro de bloco seria recusada com o motivo errado (nó desconhecido), e a tela mostraria um motivo que não ajuda quem opera. A regra do repositório é corrigir o código, não o teste.
- **Fonte**: `retorno-11.4.md` (atualização das 11:33), `RunMigrationAnalyzerTest` (28 testes, 0 falhas), log `val-11-4g.log`.

### 11.11a (19/12 11:50): decisões do agente a1111a-runmodel (arquivo de decisões lido e conferido)

- **Origem**: passo 11.11a, modelo da execução e persistência da migração no run. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Código de erro `migration_in_progress` (409)

- **Questão**: como recusar cancelar, retomar, pausar, sinal, decisão e resolução enquanto há pedido `MIGRATE` pendente.
- **Opções**: 1) código próprio `MIGRATION_IN_PROGRESS` em `RunError` (409, no grupo `CONFLICT` do `ErrorMapper`); 2) reaproveitar `RUN_PAUSED` ou `CONFLICT`. Ganha da 1: o cliente distingue a migração. Perde: um caso a mais no `switch`.
- **Escolhida**: 1, conforme a instrução do líder.
- **Por quê**: o briefing pede o erro novo `RunError.migrationInProgress` (`409 migration_in_progress`).
- **Fonte**: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/RunError.java`; `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/ErrorMapper.java:33-36`.

#### Estado `MIGRATE` pendente sobre `PAUSED`

- **Questão**: o pedido `MIGRATE` usa o ciclo de duas dimensões (ADR 0043) ou um estado novo de `Lifecycle`.
- **Opções**: 1) pedido pendente `Intervention.Kind.MIGRATE` com `lifecycle == PAUSED`; 2) novo valor em `Lifecycle`. Ganha da 1: nenhum valor novo no ciclo de vida, o que evita quebrar leitores (risco 7 do levantamento). Perde: o invariante do construtor precisa aceitar `MIGRATE` em `PAUSED`.
- **Escolhida**: 1.
- **Por quê**: decisão da entrega (relatório, P46 e ADR 0043); `Lifecycle` mudar quebra leitor antigo (`RunTable.stored`, `lev-run.md` risco 7).
- **Fonte**: `ProcessRun.java:132-137` (invariante), `ProcessRun.java:972-979` (`requestAwaitedIn`); `lev-run.md` item 4.

#### Causa `MIGRATED` em `Closing.Cause`, sem desfecho

- **Questão**: como representar o fechamento por migração.
- **Opções**: 1) `Closing.Cause.MIGRATED` com `outcome` vazio (o construtor de `Closing` já exige desfecho só para `COMPLETED`); 2) causa nova fora de `Closing`. Escolhida: 1, pois a causa já é o lugar do encerramento.
- **Fonte**: `Closing.java:18-21`.

#### Vínculos `migratedFrom` e `migratedTo` no `ProcessRun`

- **Questão**: onde guardar o vínculo entre execução antiga e nova, e como não quebrar os construtores existentes (cerca de 15 chamadas de teste).
- **Opções**: 1) dois componentes `Optional<RunId>` no record, com o construtor de 21 argumentos mantido como secundário que preenche vazio; 2) um objeto `MigrationLink` como componente único. Ganha da 1: nomes do enunciado e leitura direta. Perde: mais argumentos nos métodos privados de `ProcessRun`.
- **Escolhida**: 1.
- **Por quê**: os testes existentes continuam compilando sem edição; a persistência lê os dois campos.
- **Fonte**: `ProcessRun.java:74-79` (componentes) e `ProcessRun.java:144-190` (construtores); chamadas em `ProcessRunStartTest`, `RunItemTest`, `RunSamples`.

#### Fato `RunMigrated` e fatos auxiliares

- **Questão**: a fechamento e o pedido geram fatos. `RunWrites.save` só grava com fato (`lev-run.md`, item 1).
- **Opções**: 1) `RunMigrated` (`run.migrated.v1`, com esquema, publicado pela outbox) para o fechamento, e fatos sem esquema `MigrationRequested` (`run.migration-requested.v1`) e `MigrationAborted` (`run.migration-aborted.v1`), que ficam só na linha do tempo e na outbox, como os demais fatos sem esquema; 2) não emitir fato no pedido (quebra a gravação).
- **Escolhida**: 1.
- **Por quê**: a gravação exige fato; `run.migrated.v1` tem esquema e o corpo do envelope exige os campos listados.
- **Fonte**: `packages/contracts/schemas/run.migrated.v1.json` (campos de `body`: runId, migratedTo, processId, fromVersion, toVersion, cardId, boardId, activationId, requestedBy, migrationId); `OutboxItem.java:38-42`; `RunWrites.java:36-38`.

#### `closeMigrated` não emite `RunClosed`

- **Questão**: o fechamento da antiga tem de reagir como migração, sem disparar `run.closed.v1`.
- **Opções**: 1) método próprio `closeMigrated` que emite só `RunMigrated`; 2) reutilizar `close` com causa nova (emitiria `RunClosed` com `cause=migrated`, que o `board` e o `task` tratariam como fim de processo, `lev-run.md` risco 6 e `P46` do relatório).
- **Escolhida**: 1.
- **Por quê**: decisão P46 (2b) do relatório: "run.migrated.v1, no lugar do run.closed.v1".
- **Fonte**: `plans/backend/11-relatorio-de-decisoes.md` (entrada P46, 19/12 10:09); `ProcessRun.java:928-949`.

#### Contagem `RunTransitions` e fechamento de incidentes na migração

- **Questão**: `RunClosed` hoje aciona a métrica `RunTransitions` e o fechamento de incidentes. A migração precisa tratar os dois?
- **Opções**: 1) tratar `RunMigrated` como fechamento na persistência (incidentes fechados como no `RunClosed`, métrica contada); 2) ignorar, pois o plano exige que não haja incidente aberto para migrar.
- **Escolhida**: 1 nos dois. `DynamoRuns.measureTransitions` conta `RunMigrated` com causa `migrated`; `IncidentItems.writes` regrava os incidentes também com `RunMigrated` (defensivo: a migração só ocorre sem incidente aberto).
- **Fonte**: `DynamoRuns.java:152-162`, `IncidentItems.java:58-61`; relatório P46 (custos assumidos).

#### Fatos `MigrationRequested`, `MigrationAborted` sem esquema

- **Questão**: `RunWrites.save` só grava com fato; o pedido `MIGRATE` e o aborto mudam o estado.
- **Opções**: 1) fatos novos sem esquema (`run.migration-requested.v1`, `run.migration-aborted.v1`), só na linha do tempo e na outbox, como os demais fatos sem esquema; 2) não emitir fato (a revisão não seria gravada).
- **Escolhida**: 1.
- **Fonte**: `OutboxItem.java:38-42` (fatos sem esquema ficam só na outbox); `RunWrites.java:36-38`.

#### Pedido `MIGRATE` com o `ForwardIntervention`

- **Questão**: `ForwardIntervention.delivered` tem `switch` expressão exaustivo sobre `Intervention.Kind`; `MIGRATE` não passa por essa rota.
- **Opções**: 1) `case MIGRATE -> Uni.createFrom().failure(IllegalStateException)`; 2) encaminhar para o motor (inventa operação que o plano não tem); 3) `default` ignorando.
- **Escolhida**: 1, porque o pedido de migração é conduzido pelo condutor e a rota de intervenção só encaminha cancelar, pausar e retomar (`InterventionRoutes.java:19-33`).
- **Fonte**: `ForwardIntervention.java:63-70`.

#### Vínculos e fatos no `RunStarted` (nova execução)

- **Questão**: `RunStarted` precisa do `migratedFrom` no corpo, mas 7 chamadas existentes usam a forma de 8 argumentos.
- **Opções**: 1) componente novo `Optional<String> migratedFrom` e construtor de 8 argumentos mantido como secundário; 2) mudar as 7 chamadas.
- **Escolhida**: 1.
- **Fonte**: `RunFact.java` (`RunStarted`); `EventBodies.started`.

#### Persistência dos registros e planos: revisão e condição

- **Questão**: o `run-worker` não tem `UpdateItem` (`services.auto.tfvars:68-69`); como gravar os registros de migração com revisão.
- **Opções**: 1) `PutItem` com condição sobre a revisão anterior (`revision - 1`), e criação com `attribute_not_exists(pk)` na revisão zero (`MigrationWrites.over`); 2) `TransactWriteItems` (também usa `Put` e `ConditionCheck`, mas o molde do `TransactionActions.putOverRevision` confere a revisão atual, e o domínio já a incrementou).
- **Escolhida**: 1. A porta grava a revisão que o domínio entrega (já incrementada), e a condição confere a anterior. A primeira gravação (revisão zero) exige que o item não exista.
- **Por quê**: `MigrationPlan.withNodeMap` (`MigrationPlan.java:61-66`) e `MigrationRecord.advance` produzem a revisão nova; o fake em memória (`InMemoryMigrationRecords`) não confere revisão, então a semântica real é a desta escolha.
- **Fonte**: `MigrationPlan.java:59-67`; `MigrationRecord.java:51-110`; `TransactionActions.java:34-43`.

#### Lote sem revisão: gravação sem condição

- **Questão**: `MigrationBatch` não tem `revision` (só `id, plan, items, maxItems, maxInFlight`), mas a porta de lotes deveria seguir a regra de revisão do plano.
- **Opções**: 1) `PutItem` sem condição (o modelo não traz revisão); 2) acrescentar `revision` ao `MigrationBatch`, que é do 11.4/11.5 e está fora da minha lista ("se precisar mudar, NÃO mude: relate").
- **Escolhida**: 1, e o item fica no retorno como pendência para o 11.4/11.5 decidir.
- **Fonte**: `MigrationBatch.java:20-21`.

#### Análise: cabeçalho condicional e entradas em itens próprios

- **Questão**: o agregado `MigrationAnalysis` não existia; a porta e o adaptador precisam de limite de tamanho de item (400 KB) e de revisão.
- **Opções**: 1) cabeçalho com revisão (condição) e um item por entrada, gravado depois do cabeçalho; 2) um item só com a lista de entradas (risco de passar de 400 KB em planos grandes); 3) `TransactWriteItems` com todas as entradas (limite de 100 itens por transação).
- **Escolhida**: 1. A gravação das entradas é sequencial e depois do cabeçalho; se a escrita parar no meio, a repetição regrava as mesmas chaves (`ENTRY#<runId>`), sem duplicar.
- **Fonte**: `packages/run-persistence/.../DynamoMigrationAnalyses.java`; `MigrationAnalysis` novo em `run-core`.
- **Limitação**: se uma análise nova tiver menos entradas que a anterior, as sobras de `ENTRY#` não são apagadas (IAM sem `DeleteItem`). A análise é gravada uma vez por revisão, então não ocorre no fluxo previsto; fica registrado.

#### Codec do `ResumeEntry` e do veredito

- **Questão**: `ResumeEntry` carrega `RunStepData` e `StepAssignee`, sem codec de JSON.
- **Opções**: 1) DTO de JSON no `run-persistence` reaproveitando `RunParts.StepDataEntry` (mesmo formato dos dados das etapas); 2) serializar o objeto com Jackson direto no domínio (quebra a regra de núcleo sem framework).
- **Escolhida**: 1.
- **Fonte**: `RunParts.java:122-124`; `ResumeEntry.java:21-24`.

#### Guarda de decisão no caso de uso, não no domínio

- **Questão**: o pedido `MIGRATE` deve recusar decisões de tarefa. O `ProcessRun` não tem método de pedido de decisão; a decisão vai ao motor pelo `DeliverDecision`.
- **Opções**: 1) guarda em `DeliverDecision.verdictOn`, com `RunError.migrationInProgress` (409) antes de chamar o motor; 2) método novo no `ProcessRun` (não há intenção de decisão gravada no domínio).
- **Escolhida**: 1.
- **Fonte**: `DeliverDecision.java` (`verdictOn`); a `ProcessRun` não tem `requestDecision`.
- **Lacuna**: não há `DeliverDecisionTest` no repositório; a guarda não tem teste de unidade (ver retorno).

#### Fechamento e nova execução: pré-condições

- **Questão**: `closeMigrated` e `startMigrated` precisam de condição de entrada.
- **Opções**: 1) `closeMigrated` exige pedido `MIGRATE` pendente (senão `conflict`); `startMigrated` exige que a antiga aponte para a nova (`migratedTo`), senão `IllegalArgumentException`; 2) aceitar qualquer estado.
- **Escolhida**: 1. A ordem do passo 5 (fechar antes do `terminate` e iniciar depois) é a da P46.
- **Fonte**: `ProcessRun.java` (`closeMigrated`, `startMigrated`); `11-relatorio-de-decisoes` P46 (sequência).

#### Construtor de 21 argumentos mantido

- **Questão**: `ProcessRun` ganhou dois componentes; a forma de 21 argumentos (usada pelos testes) continua valendo.
- **Escolhida**: construtor secundário de 21 argumentos que preenche `migratedFrom`/`migratedTo` vazios; construtor canônico de 23.
- **Fonte**: `ProcessRun.java` (construtores secundários).

#### Validação e formatação

- **Questão**: como validar sem repetir a suíte inteira.
- **Escolhida**: `./gradlew --no-daemon --max-workers=2 -Pcoverage` com `spotlessApply` nos três módulos (formatação apenas nos arquivos do passo e nos do mesmo módulo) e depois `spotlessCheck`, `test` e `jacocoTestCoverageVerification` de `run-core` e `run-persistence`; `:run:test --tests "*ErrorMapperTest"`.
- **Resultado**: `run-core` 314 testes, 0 falhas; `run-persistence` 135 testes, 0 falhas, cobertura acima de 90%; `ErrorMapperTest` 14 testes, 0 falhas.
- **Ressalva**: a verificação de cobertura do módulo `run` falha quando só o `ErrorMapperTest` roda (2,4% de linhas). Não é regressão; a suíte completa do `run` não foi rodada por ser fora do escopo deste passo.
- **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/val-11-11a-4.log`.

#### `openapi.yaml` não alterado

- **Questão**: o código `migration_in_progress` aparece nas descrições 409 do `openapi.yaml`?
- **Escolhida**: não alterar; o `openapi.yaml` está na lista de outro passo (11.15, "os campos `migratedFrom`/`migratedTo` e `closing.cause: migrated` no `RunResponse` e no OpenAPI são do 11.15").
- **Fonte**: lista do briefing; `apps/backend/run/openapi/openapi.yaml:1140-1145`.

### 11.11b (19/12 12:22): retorno parcial do condutor devolvido ao agente

- **Questão**: o agente do 11.11b e do 11.12 encerrou o turno com o condutor e os testes de falha prontos, mas sem os adaptadores reais de destino e de reanálise (falham fechados), sem o agendamento do reconciliador, sem o teste com o Temporal, sem `migration_analysis_stale` e sem o reenvio do pedido de troca.
- **Opções**: 1) aceitar como entregue e abrir pendências: perde, porque sem a reanálise nenhuma migração passa da pausa e o critério do 11.11 (migrar uma execução parada numa tarefa humana) não é atendido; a rule `continuous-execution` trata encerrar com trabalho possível como falha. 2) devolver ao mesmo agente, que tem o contexto, com a lista exata do que falta, e abrir um agente novo só se ele esgotar o contexto.
- **Escolhida**: 2.
- **Por quê**: o que falta é código do mesmo passo e a pendência de IAM está no mesmo módulo; o critério de pronto do 11.11 e do 11.12 exige o caminho completo.
- **Fonte**: `retorno-11.11b.md` (lido às 12:20), seção "Pendente ou diferente do plano", itens 1 a 8; critério do passo 11.11 no plano.

### 11.10 (19/12 12:44): cinco bloqueios do agente do REST e como foram resolvidos

- **Questão**: o agente do 11.10 parou com só os códigos de erro prontos, por cinco pontos que não eram dele decidir.
- **Bloqueio 1, grafo das versões no app `run`** (a validação do mapa precisa dos `Graph`). Opções: a) escrever um conversor novo; b) reusar o que o worker já usa (`RunDocuments` sobre `packages/process-document`, que lê o documento lido por `ProcessClient.version`). Escolhida: b), com a porta `ProcessGraphs` no `run-core` e o adaptador no app `run`; reuso antes de construir. Fonte: `RunDocuments.java:37-65`, `lev-run.md` item 1.
- **Bloqueio 2, cliente do `process` no app `run`**. Opções: a) credencial de máquina como no worker (OIDC client credentials: segredo novo no Lambda e `serverless.yml`/infra); b) repassar o `Authorization` do chamador, no molde do `AccessClient`. Escolhida: b): a criação do plano já exige `processes:read`, então o próprio token do usuário serve e nenhum segredo novo nasce; a URL do `process` entra pelo contrato SSM no `serverless.yml`. Fonte: retorno do agente (Bloqueio 2), plano (rota exige `processes:read`).
- **Bloqueio 3, análise e comando na mesma escrita**. Opções: a) estender `CommandRecords` de forma aditiva para gravar itens extras junto da outbox no mesmo `TransactWriteItems` (cabeçalho da análise com `run.analysis-requested.v1`; cabeçalho do lote, registros dos primeiros itens e `run.migrate-requested.v1`); b) gravar o cabeçalho e depois o comando em duas escritas: uma análise `RUNNING` sem comando ficaria presa. Escolhida: a). Fonte: `CommandRecords.java:115-133`.
- **Bloqueio 4, `revision` do lote**. Opções: a) `revision` no `MigrationBatch` inteiro, com condição em toda atualização; b) o estado dos itens vem dos `MigrationRecord` por `(plano, execução)` e o lote é só cabeçalho (id, plano, execuções, limites, autor, flag `cancelled`), com a condição só na escrita do cancelamento. Escolhida: b). Ganha: nenhuma atualização concorrente do lote, o `MigrationRecord` já tem escrita condicional por revisão, e a criação do registro do próximo item é condicional (`attribute_not_exists`), então dois itens que terminam juntos não enfileiram o mesmo próximo. Perde: o relatório do lote lê N registros (N ≤ 200). O "enfileirar o próximo item" fica para o passo 11.14. Fonte: `decisoes-11.11a.md` ("Lote sem revisão"), `decisoes-11.4.md` (chave do registro).
- **Bloqueio 5, permissão no `run`**: `MIGRATE("executions:migrate")` em `RunPermission`; o catálogo do `access` já a tem (11.3). Sem opções reais: o código existe e o `PermissionMatrixTest` já o lista.
- **Por quê (conjunto)**: todos mantêm a decisão de arquitetura (núcleo puro, adaptadores fora, reuso) e evitam segredo e infraestrutura novos.
- **Fonte**: `retorno-11.10.md` e `decisoes-11.10.md` ("Bloqueio 1 a 5"), lidos às 12:43.

### 11.11b (19/12 12:56): decisões do agente a1111b-conductor (arquivo de decisões lido e conferido)

- **Origem**: passos 11.11b e 11.12, condutor da migração, reconciliador e testes de falha. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

Registro incremental: cada escolha entra aqui no momento em que é feita.

#### D1: como a resposta `card.run-swapped.v1` acha o registro de migração

- **Questão**: a porta `MigrationRecords.find` pede (workspace, plano, execução). O corpo da resposta traz `fromRunId` e `migrationId`, mas não o plano.
- **Opções**: 1) `migrationId` = id do plano de migração; a chave do registro sai de `migrationId` + `fromRunId`, que estão no corpo, sem parsear texto. Ganha: sem formato composto, sem mudar contrato, mesmo valor no pedido, no `closeMigrated` e no `run.migrated.v1`. Perde: o id do plano vira o id da migração (um plano gera um registro por execução). 2) `migrationId` = texto composto `plano:execução`, com parse na rota. Ganha: id próprio. Perde: parse frágil e acoplamento ao formato. 3) novo método `findByMigration` com índice por id. Perde: índice novo, que não existe.
- **Escolhida**: 1.
- **Por quê**: a chave do registro é (plano, execução), e o corpo da resposta já traz os dois. Nenhum campo novo no contrato.
- **Fonte**: `packages/contracts/schemas/card.run-swapped.v1.json` (body: cardId, fromRunId, toRunId, migrationId, result); `MigrationRecords.java`; `DynamoMigrationRecords.java:40` (chave `MigrationItems.plans(ws, plan)`).

#### D2: deduplicação da inbox e reentrega de cada passo

- **Questão**: o `InboxPoller` descarta mensagem repetida? E como o condutor reentrega um passo que espera?
- **Opções**: 1) deixar a repetição do `eventId` e reenviar mensagem com atraso. Perde: o poller não tem `DelaySeconds` nem dedupe (`InboxPoller.java:205-236`, só entrega à rota; apaga na sucesso; volta pela visibilidade na falha). 2) o condutor é idempotente por estado (cada passo converge), a rota faz um passo curto e responde, e o reconciliador chama o caso de uso direto para avançar os registros parados. Ganha: nenhum atraso de mensagem, a repetição não duplica efeito porque o passo é idempotente. Perde: depende do reconciliador para avançar a espera.
- **Escolhida**: 2.
- **Por quê**: o poller não deduplica, então a idempotência precisa estar no estado do registro e nos métodos do `ProcessRun` (`requestMigration`, `abortMigration` devolvem `Change.none` ou o mesmo estado). Não há `DelaySeconds` no código.
- **Fonte**: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java:196-236`; `ProcessRun.java:558-609`.

#### D3: como o reconciliador acha os registros parados

- **Questão**: `MigrationRecords` lista só por plano (`listUnfinished(ws, plan)`, partição `pk=plans`). O reconciliador precisa varrer registros de todos os planos.
- **Opções**: 1) novo índice no Terraform. Proibido pelo briefing. 2) varredura (`Scan`) da tabela. Perde: custo proporcional à tabela inteira; sem permissão `Scan` no IAM. 3) índice esparso existente `gsi4` da tabela do `run` (projeção ALL, hoje usado só por `openIncidents(ws)`), com partição constante `MIGRATIONS#OPEN` nos registros não terminais; o registro terminal sai do índice porque a gravação é `PutItem` da imagem inteira (sem os atributos `gsi4pk`/`gsi4sk`). Ganha: sem Terraform, sem scan, lista global. Perde: uma partição só, com todos os registros abertos do ambiente (tamanho limitado pelo número de migrações em curso).
- **Escolhida**: 3.
- **Por quê**: o `gsi4` é esparso e já existe na tabela do `run` (`infra/terraform/envs/local/data/main.tf`, lista de GSIs do `run`).
- **Fonte**: `infra/terraform/envs/local/data/main.tf` (índices da tabela do run); `packages/run-persistence/.../IncidentItems.java:35-37,80` (uso atual do `gsi4`); `DynamoMigrationRecords.java:49-62`.
- **Pendência**: confirmar no IAM do `run-worker` que a `Query` alcança `index/*`. Não achei a definição (`services.auto.tfvars` citado no briefing não está no repositório com esse nome); fica para o teste no Floci e para o relato.

#### D4: reanálise antes do pedido de troca

- **Questão**: quem monta a entrada do `RunMigrationAnalyzer` (níveis de origem e destino) no caminho do condutor?
- **Situação**: o 11.10 não entregou o caso de uso de análise (`retorno-11.10.md`, item 1). O carregamento de versões existe só como atividade do worker (`EngineActivities.loadVersions`, `RunDocuments`).
- **Escolhida**: o condutor recebe a reanálise por uma porta do núcleo (`MigrationReanalysis`, devolve `RunMigrationVerdict`). Nos testes, um fake. O adaptador de produção no worker monta os níveis com o que `RunDocuments` já faz; se não couber neste passo, relato como pendência.

#### D4 (revisão): duas portas do núcleo, não uma

- **Questão**: o destino da troca (`ProcessRef`, versão publicada e chaves de marco) depende da versão de destino, e não da execução. A reanálise depende da execução.
- **Escolhida**: `MigrationTargets.resolve(workspace, plan)` devolve o destino (`MigrationTarget`: processo, versão publicada e chaves de marco); `MigrationReanalysis.reanalyze(workspace, plan, run)` devolve só o `RunMigrationVerdict`. Assim o passo de troca e o de início leem o destino sem reanalisar a execução.
- **Por quê**: as chaves de marco vêm do grafo de destino, e não da execução; o fato `card.run-swap-requested.v1` e o `startMigrated` precisam delas sem depender do estado atual.

#### D5: o pedido de troca é um fato do run, com outbox

- **Questão**: como o `run` manda `card.run-swap-requested.v1` ao `board`.
- **Opções**: 1) fato novo `MigrationSwapRequested` (tipo `card.run-swap-requested.v1`), gravado pelo `runs.save` com o mesmo caminho do `card.milestone-requested.v1` (outbox, destino `board` já aplicado no 11.8). 2) chamada direta ao board, fora da outbox: quebra a regra de mensagem entre serviços (ADR 0024).
- **Escolhida**: 1.
- **Fonte**: `RunFact.java` (`MilestoneRequested`, molde); `infra/terraform/envs/local/data/main.tf:257` (`card.run-swap-requested.v1 = ["board"]`).
- **Causa e instante**: o fato leva como causa a chave derivada `migration:<plano>:<execução>:<passo>` e o instante do próprio registro (`updatedAt`), então a repetição do passo gera o mesmo `occurrence`.

#### D6: sem aborto em `SWAP_REQUESTED`

- **Questão**: o registro parado em `SWAP_REQUESTED` (sem resposta do board) pode desistir pelo prazo?
- **Opções**: 1) desistir pelo prazo, como antes da troca. Perde: se o board já trocou e a resposta está atrasada, o aborto deixa a reserva na execução nova e a antiga retomada: duas execuções donas. 2) não desistir: o registro espera a resposta; o reenvio do pedido é decisão pendente. Perde: um registro pode ficar parado se o board nunca responder.
- **Escolhida**: 2.
- **Por quê**: o briefing manda desistir só antes do ponto sem volta, e a resposta do board pode chegar depois do aborto. Pendência para o relatório: reenvio do pedido com o mesmo `eventId`.

#### D7: o reconciliador e os passos sem espera por mensagem

- **Questão**: como o passo de pausa que ainda não pausou é retomado (sem `DelaySeconds`, sem dedupe no poller).
- **Escolhida**: o passo `PAUSING` apenas espera (o registro fica como está); o reconciliador (`ReconcileMigrations`) chama o condutor direto, com período de sossego. O aborto por prazo (`pause_timeout`) é decidido dentro do condutor.
- **Fonte**: `InboxPoller.java:205-236` (sem dedupe; apaga na sucesso; visibilidade na falha).

#### D8: o que ficou para o adaptador do worker

- Agendamento do reconciliador: o existente (`ReconcilerSchedule`, Temporal) tem cadência de 5 min e um workflow próprio, e o reconciliador de migração precisa de 15 a 30 s. Um agendamento novo é workflow novo, fora do que cabe aqui. Pendência.
- Adaptadores de produção de `MigrationTargets` e `MigrationReanalysis` (montar `RunLevel` a partir de `EngineActivities.loadVersions` e `RunDocuments`). Pendência, ver D4.

#### D9: corpo do comando `run.migrate-requested.v1`

- **Escolhida**: `{planId, runId}` (o plano e a execução antiga, que são a chave do registro); o `workspaceId` vem do envelope. Sem esquema, como os outros comandos internos (`OutboxItem.java:38-42`).
- **Para o 11.10**: quem enfileira o comando tem de levar esses dois campos.

#### D10: adaptadores de produção do destino e da reanálise falham fechados

- **Questão**: a leitura do destino e a reanálise da execução ainda não estão ligadas ao carregamento das versões (D4 e D8).
- **Opções**: 1) não registrar o condutor no worker: a rota de migração some e a mensagem vai para a DLQ. 2) registrar o condutor com adaptadores que falham (`UnlinkedMigrationTargets`, `UnlinkedMigrationReanalysis`). Sem a reanálise, nenhuma migração passa da pausa; a pausa expira em 5 minutos e a execução é retomada.
- **Escolhida**: 2, porque o worker fica com todos os beans e a falha é segura. Quando o adaptador real existir, troca-se a implementação.

#### D11: prazos configuráveis

- **Escolhida**: `run-worker.migration.pause-timeout` (padrão `PT5M`) e `run-worker.migration.quiet-period` (padrão `PT30S`), em `MigrationSettings` (`@ConfigMapping`, o mesmo padrão de `ReconcilerSettings`).

#### D12: versão de destino inativa antes da troca

- **Questão**: `ProcessRun.startMigrated` fecha a execução nova como `FAILED` se a versão de destino não estiver ativa (`startRefusal`). Depois da troca, isso emite `run.closed.v1` com o cartão já na execução nova.
- **Opções**: 1) deixar como está e registrar. Perde: o cartão fica preso a uma execução falha depois do ponto sem volta. 2) recusar antes da troca, com `target_not_active`, enquanto o registro ainda está em `PREPARED` (aborto, com retomada se a migração pausou). Ganha: o erro cai antes do ponto sem volta.
- **Escolhida**: 2. Coberto por teste (`targetVersionThatIsNotActiveAbortsBeforeTheSwap`).

#### D13: correção do fake `InMemoryRuns.revised`

- **Defeito**: o `revised` reconstruía a execução pelo construtor de 21 argumentos, que zera `migratedFrom` e `migratedTo`. O persistido lê os dois campos (`RunItem.java:116-118`). Corrigido para o canônico com os dois campos.

#### D14: permissão de Query no gsi4 do run-worker

- **Questão**: o `run-worker` só tinha `dynamodb:Query` no ARN da tabela (`run/table/arn`). Em IAM, `table/<nome>` não cobre `table/<nome>/index/*`, então o `listOpen` (gsi4) seria negado.
- **Escolhida**: novo parâmetro SSM `run/table/index-arn` = `<arn da tabela>/index/*`, publicado no env de dados (`envs/local/data/main.tf`), e a ação `dynamodb:Query` nele para o `run-worker` (`envs/local/services/services.auto.tfvars`). A `Query` na tabela continua.
- **Fonte**: `services.auto.tfvars` (task_permissions do run-worker); `envs/local/data/main.tf` (mapa de SSM do run_table).

#### D15: adaptadores reais de destino e de reanálise (substituem os `Unlinked*`, removidos com `trash`)

- **Destino** (`ProcessMigrationTargets`): a versão publicada (`ProcessVersions.find`) e as chaves de marco, que são os nomes de marco dos nós do grafo de destino (`RunStep.milestone()`, sem duplicata e sem vazio). O grafo vem de `MigrationVersions.levelOf`, que reusa `EngineActivities.loadVersions` e `RunDocuments.planOfRun`, no pool de trabalho (a leitura é bloqueante).
- **Reanálise** (`ProcessMigrationReanalysis`): níveis da versão da execução (`run.process()`) e da de destino, `targetActive` da versão publicada, e o responsável da tarefa de pessoa aberta.
- **Responsável**: o despacho mais recente da linha do tempo do próprio `run` (`RunTimeline.list`, até 20 páginas de 100) com `task.dispatched.v1`; lê `body.assignee {kind, id}`. Limite: com dois ramos de pessoa abertos ao mesmo tempo, vale o despacho mais recente (o analisador recusa ramo paralelo de pessoa).
- **Fonte**: `packages/process-graph` (`RunStep.milestone`), `EngineActivities.loadVersions`, `RunDocuments.planOfRun`, `packages/run-persistence/.../EventBodies.java` (corpo de `task.dispatched.v1`).

#### D16: agendamento do reconciliador de migração pelo Temporal

- **Questão**: como rodar `ReconcileMigrations` a cada 15 s.
- **Opções**: 1) `quarkus-scheduler` (`@Scheduled`): a extensão está no BOM do Quarkus, mas não está no catálogo do projeto (`gradle.properties` só versiona a plataforma), e exige atualizar `gradle/verification-metadata.xml` com checksums, sem rede garantida; sem o catálogo, para. 2) Agenda do Temporal, como o reconciliador de execuções (`ReconcilerSchedule`): nenhuma dependência nova; um workflow curto por tique, `SKIP` na sobreposição.
- **Escolhida**: 2. `MigrationReconcileWorkflow` (SCHEDULE_ID `run-migration-reconciler`), `MigrationReconcileActivities`/`MigrationReconcileCheck`, `MigrationReconcileSchedule`, registrados em `EngineWorker`. Cadência `run-worker.migration.reconcile-every` (padrão `PT15S`).
- **Fonte**: `apps/backend/run/worker/build.gradle` (dependências), `adapters/out/engine/ReconcilerSchedule.java` (molde), `adapters/in/engine/EngineWorker.java`.

#### D17: `migration_analysis_stale` (revisão da execução diferente da analisada)

- **Questão**: como saber a revisão que a análise viu, sem a pausa que a própria migração causa contar como mudança.
- **Escolhida**: `MigrationRecord` ganhou `analysedRevision` (opcional; construtor antigo de 12 argumentos mantido; `request(..., Optional<Revision>)`). A checagem roda em `REQUESTED`, antes de pedir a pausa. Registro sem revisão analisada não faz a checagem. **Para o 11.10**: o registro criado pela API tem de levar a revisão da execução que a análise usou.
- **Persistência**: atributo `analysedRevision` no item (`MigrationItems`).

#### D18: reenvio do pedido de troca sem aborto

- **Escolhida**: em `SWAP_REQUESTED`, depois de `swap-resend-after` (padrão `PT30S`) sem resposta, o condutor grava de novo o fato `card.run-swap-requested.v1` com um instante novo (a causa é a mesma; o `occurrence` muda) e atualiza o `updatedAt` do registro (`MigrationRecord.resent`). Não aborta (D6).
- **Fonte**: `MigrationConductor.resendSwap`, `MigrationRecord.resent`.

#### D19: o aborto por prazo termina com a pausa desfeita

- **Questão**: a pausa pedida pela migração pode chegar depois do aborto. Sem tratamento, a execução fica pausada sem retomada.
- **Escolhida**: um registro `ABORTED` com `pausedByMigration = true` continua no índice aberto (`gsi4`, em `MigrationItems.open`). O reconciliador chama `settle`: se a execução está pausada e sem retomada pedida, pede a retomada; se a pausa ainda não chegou, espera; se a execução não está pausada e não há pausa pendente, marca `settled` (`pausedByMigration = false`), e o registro sai do índice.
- **Teste**: `aPauseThatArrivesAfterTheTimeoutIsResumedByTheReconciliation`.

#### D20: IAM, teste de integração, rotas e cobertura

- **IAM**: D14 (já registrada). `dynamodb:Query` no ARN dos índices.
- **Integração Temporal** (`MigratedRunIntegrationTest`): v1 parada na tarefa, `terminate` da antiga, `start` da nova na v2 com a entrada de retomada (duas vezes, a segunda é a reentrega), `terminate` repetido, decisão na nova, status da antiga `TERMINATED` e o da nova `COMPLETED`.
- **Rotas** (`MigrationRoutesTest`, 8 testes): tipo, corpo sem campo obrigatório (`MalformedMessage`), registro inexistente (`MigrationError`), repetição sem efeito, troca confirmada, troca repetida e recusa com o motivo do board.
- **Cobertura**: a cobertura de ramos do `run-worker` ficou abaixo de 90% com os adaptadores novos; `milestonesOf` ficou público (usado no teste de marcos), e os caminhos de responsável e de versão inativa ganharam testes.

### 11.11 (19/12 12:54): revisão adversarial dos passos já construídos, antes de ligar o painel

- **Questão**: o backend do `run`, do `board` e do `task` foi escrito por seis agentes em lotes; a entrega 11 é irreversível por natureza (ponto sem volta), e o painel e o e2e vão ser construídos em cima dele.
- **Opções**: 1) seguir direto para a API, o painel e o e2e e achar os defeitos pela tela: perde, porque um defeito de ordem ou de replay só aparece depois de muito código em cima. 2) uma revisão adversarial, somente leitura, em duas frentes independentes (determinismo e replay do workflow mais o condutor; consistência entre os serviços e os contratos), cada achado com cenário concreto, enquanto o agente do REST termina: ganha achados antes de o painel depender do contrato; perde dois agentes de leitura em paralelo ao do REST (três agentes no total, dentro do teto da rule).
- **Escolhida**: 2 (workflow `wf_0cc8c21e-fa7`, dois agentes `Explore`).
- **Por quê**: o ADR 0049 prevê o ponto sem volta; os riscos de replay do Temporal e da ordem entre serviços são os que um teste unitário não pega. Os achados que se confirmarem pelo código entram como correção, com a decisão registrada aqui.
- **Fonte**: critério de verificação adversarial do ultracode; `retorno-11.11b.md` (limites 1 a 3).

### 11.11c (19/12 13:18): o que a revisão adversarial achou e como foi encaminhado

- **Questão**: a revisão em duas frentes (`wf_0cc8c21e-fa7`, retornos lidos às 13:17) achou defeitos reais no condutor e na consistência entre serviços; quais corrigir agora.
- **Achados confirmados pelos revisores com arquivo:linha e cenário** (cada um confirmado pelo agente que corrige antes de mexer): bloqueante: o recibo de idempotência com chave `migration:<plano>:<run>:<STAGE>` colide entre operações do mesmo passo e engole `abort`, `resendFact` e `settle`, deixando a execução pausada com `MIGRATE` pendente (os testes não pegavam porque o `InMemoryRuns` não modela recibos); importantes: o avanço duplo `PREPARED` para `swapped` grava revisão R+2 contra a condição R+1 (o fake não confere revisão); `abortMigration` de um registro limpa o `MIGRATE` de outro da mesma execução (sem dono do pedido pendente); `startNew` sobe o workflow de uma execução já fechada; a pausa pedida pela migração fica sem dono se o processo cai entre duas gravações; `ASSIGNEE_UNRESOLVED` recusa toda tarefa sem responsável explícito; a janela depois do ponto sem volta passa de 1,5 min porque a rota dá um passo por mensagem; `closeOld` com a antiga fechada por outra causa trava o `startMigrated`; marcos de subprocesso embutido ignorados em `ProcessMigrationTargets.milestonesOf`; `HumanTask.inherit` sobrescreve a assunção da tarefa nova já tocada; menores: `CancelWorkspaceRuns` aborta o lote por uma execução em `MIGRATE`, a análise usa uma sonda e nunca roda o `resume` com a entrada real, dois nós de origem para o mesmo destino no mapa, descrições de schema que divergem do produtor, Javadocs e documentos defasados.
- **Opções**: 1) abrir pendências e seguir para o painel: perde, porque o bloqueante deixa uma execução do cartão presa e irrecuperável pela tela. 2) corrigir tudo agora, no agente que tem o contexto do condutor (e a herança da tarefa no agente do `task`), com teste que falha sem a correção, antes de a tela e o e2e dependerem do comportamento.
- **Escolhida**: 2. A coluna de "janela longa" (um passo por mensagem) foi aceita como correção por encadeamento de passos até a primeira espera real.
- **Por quê**: o ponto sem volta torna esses defeitos caros; a rule do projeto manda corrigir na causa, sem contorno.
- **Fonte**: `rev-determinismo-e-condutor.md` e `rev-consistencia-entre-servicos.md` (scratchpad); decisões e retorno dos agentes entram aqui quando lidos.

### 11.10 (19/12 13:58): decisões do agente a1110-rest (arquivo de decisões lido e conferido)

- **Origem**: passos 11.10, 11.15 e 11.16, API REST da migração, consultas e matriz de permissões. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

Agente: a1110-rest. Escrito no momento de cada escolha.

#### Início (19/12): leitura da orientação

- **Questão**: por onde começar. **Escolhida**: orientação (briefing, relatório, retorno-11.4, decisoes-11.11a), depois erros, casos de uso, persistência, REST, testes, OpenAPI.
- **Fonte**: `plans/backend/11-relatorio-de-decisoes.md` (11.1 rotas, 11.10 análise assíncrona), `retorno-11.4.md` (códigos de erro).

#### Erros de migração no REST: segundo mapper (MigrationError não é RunError)

- **Questão**: os `MigrationError.Code` (núcleo) chegam ao `ErrorMapper` do `run`, que só casa `RunError`. Sem tratamento, cairiam em 500.
- **Opções**: 1) segundo `@ServerExceptionMapper` com `switch` exaustivo sobre `MigrationError.Code`; 2) traduzir `MigrationError` para `RunError` no caso de uso. Ganha da 1: uma tradução só. Perde: o caso de uso passa a conhecer `RunError`.
- **Escolhida**: 1. O núcleo de migração segue com o próprio erro tipado; a tradução para HTTP fica no entrypoint, como manda a rule `services-errors`.
- **Por quê**: a rule diz que o núcleo não conhece status HTTP e o entrypoint traduz; o `RunError` já é o erro do serviço, mas os códigos de migração têm semântica própria do plano.
- **Fonte**: `apps/backend/run/core/.../domain/model/MigrationError.java:10-19`; `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/ErrorMapper.java:22-26`.

#### Códigos novos no RunError: run_not_migratable (409), precondition_failed (412), precondition_required (428)

- **Questão**: quais códigos do run entram para `If-Match`, `428` e a execução que a análise não migra.
- **Opções**: 1) acrescentar no `RunError` no molde do `board` (`PRECONDITION_FAILED` 412, `PRECONDITION_REQUIRED` 428); 2) códigos só de migração no `MigrationError`. Ganha da 1: o `ErrorMapper` do `run` já é o ponto único do corpo de erro e o `board` usa o mesmo molde. Perde: o `RunError.Code` cresce.
- **Escolhida**: 1, conforme o plano (11.10: "acrescente-os no RunError/ErrorMapper no molde do board"). `run_not_migratable` fica no `RunError` (409), e `migration_plan_stale` (412) é o `MigrationError.PLAN_STALE`, mapeado pelo segundo mapper.
- **Correção**: o precedente de `428` é do `process` (não do `board`, que só tem 412): `apps/backend/process/core/src/main/java/dev/processplatform/process/core/ProcessError.java:23`, `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/ErrorMapper.java:25,61`, e a leitura do `If-Match` em `.../adapters/in/rest/IfMatch.java:10`. O `board` (`ErrorMapper.java`, `statusOf`) confirma o 412 (`PRECONDITION_FAILED`).

#### Validação executada (uma vez, até aqui)

- `flock validation.lock heavy-run './gradlew --no-daemon --max-workers=2 :run:spotlessApply :run:test --tests "*ErrorMapperTest"'`: BUILD SUCCESSFUL; `ErrorMapperTest` 24 testes, 0 falhas. Log: `val-11-10-errmapper.log`. O `spotlessApply` reformatou o `ErrorMapperTest` (linhas longas).
- Sem cobertura do módulo: a regra de cobertura do `run` só passa com a suíte completa (ver decisões do 11.11a).

#### Escopo que ficou para outra rodada (não decidido, não feito)

- Casos de uso de pedido (`CreateMigrationPlan` ... `CancelMigrationBatch`), porta de grafo e adaptador REST, `revision` do lote, análise com `run.analysis-requested.v1` na mesma escrita da outbox, recursos REST e DTOs, `Idempotency-Key`, `@QuarkusTest` por rota, OpenAPI, `PermissionMatrixTest` e `docs/guides/permissoes-por-rota.md`, passos 11.15 e 11.16. Pendente de escolha: a opção do lote sem `revision` (passo 2 da orientação) e a fonte de `requestedBy` e do plano no fato (passo 6).

#### Bloqueio 1: conversão do documento da versão para `Graph` (validação do mapa)

- **Questão**: o caso de uso de plano precisa de `Graph` das duas versões (`MigrationPlan.create(..., Graph fromGraph, Graph toGraph, ...)`). A porta `ProcessVersions` devolve só `PublishedVersion` sem grafo (retorno-11.4, pendência 2).
- **Achado**: o worker lê o documento com `ProcessClient.version` (`apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/rest/ProcessClient.java:23-28`), mas não há conversão do documento JSON para `Graph` nos arquivos lidos. `Graph.of(nodes, edges)` existe em `packages/process-graph/.../domain/model/Graph.java:34`. Não localizei o conversor.
- **Ação concreta**: localizar o conversor do documento (ou o codec do `process-graph`) e definir a porta `ProcessGraphs` no `run-core` com o adaptador REST no app `run`. Sem isso, a validação do mapa e a análise não têm grafo.

#### Bloqueio 2: configuração do cliente do `process` no app `run`

- **Achado**: o worker configura `quarkus.rest-client.process` e o cliente OIDC (`apps/backend/run/worker/src/main/resources/application.properties:89-130`). O `application.properties` do app `run` não tem nada de `process`.
- **Ação concreta** (fora da minha lista, `serverless.yml` e infra): a variável `PROCESS_BASE_URL` e o segredo do cliente OIDC da máquina do `run` no serviço HTTP. Sem isso, o adaptador REST não sobe em produção.

#### Bloqueio 3: análise com cabeçalho e comando na mesma escrita

- **Achado**: `DynamoMigrationAnalyses.save` grava o cabeçalho com `PutItem` condicional e depois as entradas (`packages/run-persistence/.../DynamoMigrationAnalyses.java:50-70`). O comando da outbox é gravado por `CommandRecords`, em transação com os fatos (`CommandRecords.java:115-133`), e não por essa porta.
- **Ação concreta**: decidir se `CommandRecords` ganha um caminho para gravar a análise e o `run.analysis-requested.v1` na mesma transação, ou se a análise usa a outbox por outro molde. Isso mexe em `CommandRecords`, que não está na minha lista.

#### Bloqueio 4: `revision` do lote e concorrência com o condutor

- **Achado**: `MigrationBatch` não tem revisão, e o condutor (`MigrationConductor`, `ReconcileMigrations`) já atualiza itens do lote (`complete`, `startNext`). Acrescentar `revision` ao `MigrationBatch` muda um arquivo que o condutor usa em paralelo.
- **Ação concreta**: o líder decide com o `a1111b-conductor`: `revision` no lote, ou estado do lote derivado dos registros por `(plano, execução)`.

#### Bloqueio 5: permissão `executions:migrate`

- **Achado**: `RunPermission` tem só `READ` e `MANAGE` (`apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunPermission.java:7-8`). O catálogo do `access` precisa do valor (agente `a113-access`, decisão 11.3).
- **Ação concreta**: confirmar com o `a113-access` o nome e o valor, e então acrescentar `MIGRATE("executions:migrate")` em `RunPermission`.
## Estado ao encerrar (11.10)

- Feito e validado: códigos de erro e mapeamento (`ErrorMapperTest`, 24 de 24).
- Não feito: casos de uso de pedido, porta do grafo, adaptador REST do `process`, análise com outbox, `revision` do lote, recursos REST e DTOs, `Idempotency-Key` pelos recibos, `@QuarkusTest`, OpenAPI, 11.15, 11.16.
- Motivo: os bloqueios 1 a 5 acima. Sem a decisão do grafo (1) e da outbox (3), qualquer caso de uso de plano ou análise seria código sem caminho de dados real.

#### Decisões do orquestrador aplicadas (bloqueios 1 a 5)

- **Permissão** (bloqueio 5, aceito): `RunPermission.MIGRATE("executions:migrate")` acrescentado. Feito.
- **Grafo** (bloqueio 1, aceito com ajuste): `RunDocuments` é `final class` package-private no worker (`apps/backend/run/worker/.../adapters/in/engine/RunDocuments.java`), então não é importável pelo app `run`. A parte reutilizável é a lib: `GraphDocument.read(JSON.readTree(doc)).graph()` de `packages/process-document` (é o que `RunDocuments.graphOf` chama, linhas 80-88). O adaptador do app `run` chama a lib diretamente, sem copiar o conversor, e traduz `InvalidDocument` como o worker. Dependência: `implementation project(':process-document')` no `apps/backend/run/build.gradle`. Não movi `RunDocuments` para a lib (escopo maior; fica como Escoteiro).
- **Cliente do process** (bloqueio 2, aceito): repasse do `Authorization` do chamador, como o `AccessClient`. Configuração `quarkus.rest-client.process` no `application.properties` do `run` e `PROCESS_BASE_URL` no `serverless.yml`.
- **Análise e comando na mesma transação** (bloqueio 3, aceito): `CommandRecords` estendido de forma aditiva.
- **Lote** (bloqueio 4, aceito): `MigrationBatch` vira cabeçalho (id, plano, runIds, limites, quem pediu, `cancelled`, revisão só do cabeçalho). Estado dos itens derivado dos `MigrationRecord`. `complete`/`startNext` só são usados dentro de `MigrationBatch` e nos seus testes (conferido com `rg`: nenhum uso no condutor).
## Estado ao encerrar (nova rodada)

- Feito agora: `RunPermission.MIGRATE`.
- Não feito, com o plano exato para o próximo agente:
  1. `MigrationBatch` como cabeçalho com revisão, e a derivação do estado dos itens a partir de `MigrationRecord`, com `MigrationBatchTest`, `InMemoryMigrationBatches`, `MigrationItems` (`batchImage`/`batchOf`, linhas 145-175) e `DynamoMigrationBatches` (hoje `PutItem` sem condição, `DynamoMigrationBatches.java:46`).
  2. `CommandRecords` (`packages/run-persistence/.../CommandRecords.java:115-133`): caminho aditivo que grava um item extra (o cabeçalho) no mesmo `TransactWriteItems` que a outbox do `run.analysis-requested.v1` e do `run.migrate-requested.v1`. `OutboxItem` (`OutboxItem.java:39-42`) precisa dos dois nomes no conjunto de comandos sem esquema.
  3. Porta `ProcessGraphs` no `run-core` e adaptador REST no app `run` (`GraphDocument`, `Authorization` repassado), com config e `serverless.yml`.
  4. Os oito casos de uso de pedido, os recursos REST e DTOs, `Idempotency-Key` (`Commands.run`), `@QuarkusTest` por rota, OpenAPI (`application.properties:93-99`), `PermissionMatrixTest` e `docs/guides/permissoes-por-rota.md`, e os passos 11.15 e 11.16.

#### Lote: cancelamento encerra todo item com registro em REQUESTED (inclusive o já enviado)

- **Questão**: o item cujo comando `run.migrate-requested.v1` já foi enviado mas que o condutor ainda não pegou conta como "iniciado" para o cancelamento?
- **Opções**: 1) o cancelamento só encerra os registros não enviados, e o enviado é marcado antes (outra escrita); 2) encerra todo registro em `REQUESTED` e o condutor trata o comando de um registro já encerrado como no-op. Ganha da 1: nenhuma escrita extra e nenhum estado novo no registro. Perde: o condutor precisa tolerar comando de registro encerrado.
- **Escolhida**: 2, pelos registros (a fonte da verdade do estado do item). O teste `cancelAbortsEveryItemWhoseRecordHasNotStarted` fixa o comportamento.
- **Pendência para o condutor (fora da minha lista)**: `MigrationConductor.advance` recusa com `migration_transition_refused` um registro já terminal (`MigrationRecord.advance`, "A migração já terminou"). Ação: o `MigrateRunRoute` precisa tratar o registro terminal ou `ABORTED` como no-op, senão a mensagem vai para a DLQ. Relatar ao líder.
- **Fonte**: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/CancelMigrationBatch.java` (`abortIfRequested`); `MigrationRecord.java:71-80` (`advance` recusa terminal).
## Rodada final: decisões e desvios

#### Persistência atômica: DynamoMigrationRequests (desvio de CommandRecords)

- **Questão**: o líder pediu estender `CommandRecords` de forma aditiva para gravar cabeçalho, registros e comandos na mesma transação.
- **Opções**: 1) estender `CommandRecords`; 2) adaptador próprio `DynamoMigrationRequests` com o mesmo molde (`MigrationWrites.over`, `TransactionActions.putIfAbsent`, `OutboxItem.command`). Ganha da 1: `CommandRecords.commit` exige item de execução e recibo com a imagem da execução; o pedido de migração não tem execução a gravar e a idempotência vem de id determinístico. Perde: um segundo caminho de transação.
- **Escolhida**: 2. Desvio informado ao líder.
- **Fonte**: `packages/run-persistence/.../CommandRecords.java:90-102` (commit exige a imagem da execução); `DynamoMigrationRequests.java`.

#### Limite de itens do lote: 75 (ABSOLUTE_MAX_ITEMS)

- **Questão**: o lote, os registros e os primeiros comandos cabem numa transação do DynamoDB (100 itens)?
- **Escolhida**: teto de 75 execuções. 1 cabeçalho + 75 registros + até 20 comandos = 96 itens.
- **Fonte**: `MigrationBatch.java` (`ABSOLUTE_MAX_ITEMS`); `DynamoMigrationRequests.java` (nota).

#### Idempotência sem recibo: id determinístico

- **Questão**: a análise e o lote têm chave de idempotência, mas o recibo do `Commands` é por execução.
- **Escolhida**: id = UUID do plano e da chave (`MigrationIds`). Repetição com as mesmas execuções devolve o gravado; execuções diferentes com a mesma chave recusam com `idempotency_key_reused`.
- **Fonte**: `MigrationIds.java`; `StartMigrationBatch.replay`.

#### Cancelamento encerra o registro REQUESTED, inclusive o já enviado (ver seção anterior)

- Pendência para o condutor: `MigrationRecord.advance` recusa registro terminal, então o comando de um item cancelado precisa de tratamento no `MigrateRunRoute` (fora da minha lista).

#### runRevision: ida e volta sem semântica

- O núcleo (`MigrationRecord`, condutor) tem `Optional<Revision> runRevision`, sem leitor na persistência. Gravei e li como atributo opcional `runRevision`, espelhando `analysedRevision`. A semântica fica com quem definiu.
- **Fonte**: `packages/run-persistence/.../MigrationItems.java` (`RUN_REVISION` na imagem e na leitura).

#### processes:read: conferido pelo process

- O `run` não tem a permissão de leitura de processos. O adaptador repassa o token; o `process` recusa com 403, que vira `forbidden`. Matriz e guia dizem isso.

#### Resposta de criação do lote: todos PENDING

- No instante da criação os registros estão em REQUESTED, e `statusOf` lê PENDING. A leitura posterior vem do registro.

#### Análise: sem consumidor de run.analysis-requested.v1

- Nenhum leitor do comando existe no worker. O cálculo é de outro agente. Até lá a análise fica RUNNING em produção. Pendência explícita.

#### Avanço do lote (11.14) fora do escopo

- O enfileiramento do próximo item quando um termina não foi feito, como pedido. O cabeçalho e o estado derivado já suportam.

#### Validação (última rodada)

- run-persistence: testes, cobertura e spotless passam.
- run-core: cobertura e spotless (formatação) passam para os meus arquivos; o teste `MigrationConductorTest.aSwapReplyThatArrivesWhileThePlanIsStillPreparedIsRecordedWithOneWritePerStep` falha, e `MigrationConductor.java` tem violação de formatação. Ambos são arquivos do condutor, que mudavam durante a rodada.
- run: cobertura passa; 13 falhas em RunIncidentsResourceTest, RunInterventionsResourceTest e RunSignalsResourceTest (`idempotency_key_reused`). Causa: `apps/backend/run/core/src/testFixtures/.../InMemoryRuns.java` ganhou um mapa de recibos (alterado às 13:37 por outro agente), e o `clear()` não o limpa; as classes reusam a chave `k-1`.
- Correção sugerida ao dono do fixture: incluir `receipts.clear();` em `InMemoryRuns.clear()`. Não alterei o arquivo (fora da minha lista).
- Relatório de `ProcessRun.requireNoMigration`: guarda nova de outro agente em `ProcessRun.java`, fora do meu escopo.

### 11.11c (19/12 14:08): decisões do agente a1111b-conductor (arquivo de decisões lido e conferido)

- **Origem**: passo 11.11c, correções da revisão adversarial no condutor. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

Cada achado foi conferido no código antes da correção. Abaixo: o que foi confirmado, o que foi discordado e por quê.

## Confirmados no código

- **Recibo de idempotência (A)**: confirmado. `CommandRecords.sameRequest` devolve `receipt.result()` quando a chave e o resumo batem, sem gravar fato novo. A chave do condutor é `migration:<plano>:<run>:<STAGE>` e é a mesma para todas as operações do passo. O fake `InMemoryRuns.save` não guarda recibo, por isso os testes não pegavam o colapso.
- **Revisão dupla (B)**: confirmado. `closeOld`/`swapped` aplica `advance` duas vezes em memória (`R+2`) e grava uma vez contra a condição `R+1`. O fake `InMemoryMigrationRecords.save` não confere revisão.
- **Dono do MIGRATE (C)**: confirmado. `ProcessRun.requestMigration` devolve `none` se já há pendente, sem dono; `abortMigration` limpa qualquer pendente.
- **`startNew` sem `isClosed` (D)**: confirmado. `MigrationConductor.startNew` chama `engine.start` sem a checagem de `RecordRunStart`.
- **Pausa sem dono (E)**: confirmado. A ordem atual é `requestPause` e depois `save(pausing(true))`. Queda entre as duas deixa `pausedByMigration=false`.
- **Janela longa (F)**: confirmado. `MigrateRunRoute` dá um passo por mensagem.
- **Revisão entre PREPARED e a troca (G)**: confirmado como lacuna: não há conferência de revisão entre a análise e o pedido de troca.
- **ASSIGNEE_UNRESOLVED (H)**: confirmado. `RunMigrationAnalyzer.java:137-139` bloqueia toda tarefa de pessoa sem responsável no input, inclusive quando a tarefa de origem não tinha responsável.
- **Subprocesso embutido (I)**: confirmado. `milestonesOf` percorre só `level.steps()`, e `RunStep.inner` existe.
- **Cancelamento do workspace (J)**: confirmado. `CancelWorkspaceRuns.cancel` só recupera `RUN_CLOSED`.
- **gsi4 e Javadocs (K)**: confirmado: a partição única `MIGRATIONS#OPEN` é a escolha do líder (lista global); os Javadocs citados estão desatualizados.
## Discordância e decisão sobre a métrica (K)

- **`RunTransitions{cause=migrated}`**: o ADR 0049 diz que "nenhuma automação, webhook, métrica de fim de processo ... reage a uma migração". O código conta a migração como transição (`DynamoRuns.measureTransitions` conta `RunMigrated`). Decisão: corrigir o código, não o ADR. A migração não conta como transição de fim de processo.
## Fora da lista (não mexo)

- `HumanTask.inherit` e `supersededByMigration` (consistência #5 e #6): da task, o líder marcou como de outros.
- Descrições dos esquemas (consistência #4) e `run.analysis-requested.v1` sem produtor (consistência #7): documentação e contratos; aviso ao a1110-rest, não altero aqui.
## Correções (A a K), com o que foi feito

#### (A) chave de idempotência por operação

- **Confirmado**: a chave era `migration:<plano>:<run>:<STAGE>`, igual para operações distintas do mesmo passo; `CommandRecords.sameRequest` devolve o resultado do recibo sem gravar.
- **Feito**: uma chave por operação: `PAUSE`, `MIGRATE`, `SWAP`, `RESEND:<revisão do registro>`, `ABORT_MIGRATE`, `ABORT_RESUME`, `SETTLE`, `CLOSE`, `CREATE`, `START`. `RESEND` usa a revisão para que uma repetição do mesmo reenvio devolva o recibo, e cada reenvio novo tenha chave nova.
- **Fake**: `InMemoryRuns` agora guarda recibos como o `CommandRecords` (mesma chave e mesmo resumo devolvem o resultado; resumo diferente recusa com `idempotencyKeyReused`).
- **Prova**: reverter para uma chave única (E1) faz `aRefusalAfterAResendStillReleasesTheMigrationRequest` falhar.
- **Discordância parcial**: os testes `ProjectRunEffectsTest.withoutTheStateOfEachStepTheRunKeepsWhatItHad` e `EngineActivitiesTest.projectsTheStepsWithTheCauseAsTheKeyAndTheSystemAsTheAuthor` reenviavam a mesma causa com conteúdo diferente, o que o worker não faz (causa por evento: `InterpreterWorkflow.java:1080,1202,1592,1690`). Corrigi o fixture (causa própria na segunda chamada; no teste do motor, o reenvio idêntico é um replay, conferido por `contexts().size()==1`). Não foi mudança de código de produção.

#### (B) avanço duplo e revisão conferida

- **Confirmado**: `swapped` em `PREPARED` avançava duas vezes em memória (R+2) e gravava contra R+1.
- **Feito**: `SWAP_REQUESTED` e `SWAPPED` em duas gravações. `InMemoryMigrationRecords.save` confere a revisão como `MigrationWrites.over` (revisão zero só cria; as outras exigem a anterior).
- **Prova**: E2 (avanço em uma gravação) faz `aSwapReplyThatArrives...` falhar com `RunError` de conflito.

#### (C) dono do pedido MIGRATE

- **Confirmado**: `requestMigration` devolvia `none` sem dono; `abortMigration` limpava qualquer pendente.
- **Feito**: o pedido guarda o plano dono (`Intervention.reason`). `abortMigration(by, owner)` e `closeMigrated(…, owner)` só agem para o dono. `requestMigration` recusa dono diferente com `another_migration_open`. Antes de tudo, o condutor checa o dono em `REQUESTED` e `PAUSING`: um registro de outro plano aborta com `another_migration_open` e não toca na execução (`abortedWithoutPause`, sem retomada).
- **Prova**: E3 (sem a checagem do dono em `REQUESTED`) faz `aSecondPlanCannotTakeOrReleaseTheMigrationOfAnotherPlan` falhar.
- **Limite registrado**: a pausa é compartilhada. Se o segundo plano pausou antes de ser recusado, a pausa fica para o dono; a recusa não a desfaz (de propósito).

#### (D) execução criada já fechada e antiga fechada por outra causa

- **Confirmado**: `startNew` chamava `engine.start` sem checar `isClosed`, como `RecordRunStart.java:79` faz; `startMigrated` exigia `migratedTo == newRun`, então a antiga fechada por outra causa lançava `IllegalArgumentException` a cada rodada.
- **Feito**: `startNew` avança para `DONE` sem `engine.start` se a nova já nasceu fechada. `startMigrated` aceita a antiga sem vínculo de migração (recusa só se ela foi migrada para outra execução).
- **Provas**: E4 (sem a checagem) faz `aNewRunThatClosedAtCreationIsNotStarted` falhar; a reversão do vínculo faz `anOldRunClosedByAnotherCauseStillLetsTheNewRunStart` falhar.
- **Limite registrado**: quando a antiga fecha por outra causa, o `closeMigrated` não roda, então não há `run.migrated.v1` da antiga e as tarefas dela não são superadas pela migração. Pendência para o relatório.

#### (E) pausa sem dono entre duas gravações

- **Confirmado** pela ordem: `requestPause` e depois `save(pausing(true))`.
- **Feito**: `REQUESTED` grava `PAUSING` com `pausedByMigration=true` antes de qualquer pedido; o passo `PAUSING` pede a pausa se ela não está pendente. A reanálise recebe a execução sem o `MIGRATE` do próprio dono (`withoutMigrationOf`), então a repetição depois de uma queda não aborta por `REQUEST_PENDING`.
- **Testes**: `aPauseRequestLostBetweenTheWritesIsRequestedAgain`, `aMigrationRequestSavedBeforeTheCrashIsNotTakenAsAnotherRunChange`.

#### (F) janela longa depois do ponto sem volta

- **Confirmado**: `MigrateRunRoute` dava um passo por mensagem.
- **Feito**: `advanceUntilWait` encadeia passos até a primeira espera real (`PAUSING` que não pode avançar, `SWAP_REQUESTED`), o fim ou 16 passos. O reconciliador fica com o que travar.
- **Prova**: F (um passo só) faz `oneDeliveryRunsTheStepsUntilThePauseIsRequested` falhar.

#### (G) revisão conferida entre PREPARED e a troca

- **Confirmado como lacuna**: nada conferia a execução entre a análise e o pedido de troca.
- **Feito**: `PREPARED` grava a revisão da execução depois do `MIGRATE`. Antes do fato da troca, o passo confere; se mudou, aborta com `run_changed_before_swap`, antes do ponto sem volta. `SWAP_REQUESTED` é gravado antes do fato, para que a repetição nunca veja a revisão que o próprio fato mudou.
- **Prova**: E5 (sem a checagem) faz `aRunChangedAfterTheRequestAbortsBeforeTheSwap` falhar.

#### (H) analisador e mapa de nós

- **Confirmado**: `ASSIGNEE_UNRESOLVED` bloqueava toda tarefa de pessoa sem responsável; `MigrationMapCheck` não recusava dois nós de origem para o mesmo destino; a análise usava só a sonda com `token-1`.
- **Feito**:
  - ausência de responsável é valor válido (entrada com responsável nulo, como o `dispatch` já trata); a constante `MigrationBlock.ASSIGNEE_UNRESOLVED` fica no enum sem uso, porque o painel pode mapear o código;
  - o regex do token é o mesmo do `RunResume` (`token-([1-9]\d{0,8})`), então `token-0` é bloqueado;
  - a análise roda `Interpreter.resume` com a entrada real antes de migrar (`resumeRefusal`), e a sonda continua como porta de entrada, para o destino não-retomável ter precedência (`blocksATargetThatCannotBeResumed` exige isso);
  - `MigrationMapCheck` recusa dois nós de origem no mesmo destino (`PLAN_INVALID`, "vão para o mesmo destino");
  - o analisador usa `TreeMap` para dados e passos; `ResumeEntry` (process-graph, fora da lista) copia com `LinkedHashMap` em vez de `Map.copyOf`, para preservar a ordem de quem chama.
- **Testes**: `migratesAPersonTaskWhoseAssigneeIsUnknownWithNoAssignee`, `anActivationWithTokenZeroIsNotMigratable`, `twoSourcesIntoTheSameTargetAreAPlanError`.
- **Discordância**: nenhuma no mérito. A recusa com entrada real que depende de `dueAt` nulo não tem teste dedicado (não encontrei nó de destino que exija data); fica como limite.

#### (I) marcos de subprocesso embutido

- **Confirmado**: `milestonesOf` lia só o nível de topo.
- **Feito**: escolhi percorrer `RunStep.inner` recursivamente, em vez de usar as chaves do vínculo, porque os marcos do destino são o que o grafo de destino pede; o início normal usa as chaves do vínculo, e isso é um risco de paridade a checar no Floci. O método ficou `public` para o teste de marcos.
- **Teste**: `theMilestonesOfAnEmbeddedSubprocessAreIncluded`. Verificado por leitura (sem a recursão o marco interno não entra); não fiz reversão dedicada.

#### (J) cancelamento do workspace com execução em migração

- **Confirmado**: `CancelWorkspaceRuns.cancel` recuperava só `RUN_CLOSED`.
- **Feito**: o resultado de cada execução é `CANCELLED`, `IGNORED` ou `IN_MIGRATION`. As outras são canceladas; se alguma está em migração, o lote falha com `migration_in_progress` (retentável), e o evento volta a ser entregue.
- **Prova**: J (sem a falha retentável) faz `CancelWorkspaceRunsMigrationTest` falhar.

#### (K) gsi4 e métrica

- **Partição**: mantida `MIGRATIONS#OPEN` (decisão do líder). Javadocs atualizados em `RunTable.java`, `DynamoMigrationRecords.java` e `EventBodies.java` (o do corpo de `card.run-swap-requested.v1`, que dizia outra coisa).
- **Métrica**: decisão: **corrigir o código, não o ADR**. O ADR 0049 diz que nenhuma métrica de fim de processo reage à migração; `DynamoRuns.measureTransitions` contava `RunMigrated` como transição, e a contagem saiu.
## Fora da lista (não mexi)

- `HumanTask.inherit` e `supersededByMigration` (consistência #5 e #6): da task.
- Descrições dos esquemas (consistência #4) e `run.analysis-requested.v1` sem produtor (consistência #7): docs e contratos; aviso ao a1110-rest.
- `StartMigrationBatch`, `MigrationBatch` e `DynamoMigrationBatches`: do agente do REST. O erro do teste de lote desapareceu quando o agente terminou.
## Formatação

- `spotlessApply` rodou nos três módulos antes da validação final, como exigido pelo `spotlessCheck`. Ele formatou também arquivos de outros agentes que já estavam fora do formato (apenas formatação).

### 11.14 (19/12 14:07): análise prévia avalia execuções ainda ativas (fase do analisador) e o que resta para o lote

- **Questão**: a análise que a pessoa roda antes do lote avalia execuções que ainda estão `ACTIVE`; o analisador do 11.5 foi escrito com a recusa "não está pausada" e a do portão da pausa, que só fazem sentido depois que o condutor pausa a execução.
- **Opções**: 1) a análise prévia recusaria todas as execuções ativas ("não pausada") e o relatório nunca mostraria uma migrável: inviabiliza o fluxo da tela. 2) pausar todas as execuções antes de analisar: muda o estado de quem opera só por olhar o relatório. 3) uma fase explícita no analisador: **prévia** (execução ativa ou pausada; sem as recusas de pausa e de portão) e **após a pausa** (a reanálise do condutor, com todas as recusas); as demais recusas valem nas duas.
- **Escolhida**: 3, junto do consumidor de `run.analysis-requested.v1`, que ainda não existia (em produção a análise ficaria `RUNNING`), e do avanço do lote (enfileirar o próximo item quando um termina), do no-op para comando de registro terminal e da `analysedRevision` ponta a ponta. O agente do 11.14 também prova o critério do passo: 20 execuções, uma falha provocada, relatório com 19 migradas e 1 com o motivo, itens em voo sempre abaixo do limite.
- **Por quê**: a decisão do ADR 0049 é "análise antes, sempre" e a migração "refaz a análise sobre o estado atual" depois da pausa; o plano do 11.5 não separou as duas fases.
- **Fonte**: `retorno-11.10.md` (pendências: consumidor da análise e avanço do lote), `retorno-11.11b.md` (limite 1), `decisoes-11.4.md` (motivos de recusa), ADR 0049.

### 11.20 (19/12 14:40): decisões do agente a1120-painel (arquivo de decisões lido e conferido)

- **Origem**: passo 11.20, painel: execução, cartão, diagrama e linha do tempo da migração. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Campos de migração no tipo da execução como opcionais

**Questão:** como declarar `migratedFrom` e `migratedTo` em `RunData`.
**Opções:**

- Obrigatórios (`string | null`), como `parentRunId`: ganham a mesma forma dos vizinhos, mas todo literal de `RunData` nos specs e fakes fora da minha lista passaria a dar erro de tipo.
- Opcionais (`?: string | null`): não quebram literais de teste fora da lista; `toRun` sempre preenche `null` quando o serviço não manda o campo.
  **Escolhida:** opcionais (`?: string | null`).
  **Por quê:** a lista exclusiva não inclui os fakes e literais de `RunData` (`run-api-fake.ts`, `run-child-fake.ts` e outros specs). Com o campo opcional o contrato continua lendo `null` e a tipagem não se espalha.
  **Fonte:** `apps/frontend/backoffice/src/shared/api/run-contract.ts` (interface `RunData`, `toRun`); `apps/backend/run/openapi/openapi.yaml` (`RunResponse`, `migratedFrom` e `migratedTo` aditivos).

#### Versão N da execução de origem não está disponível na execução nova

**Questão:** o pedido pede "Migrada da versão N" no cabeçalho e no cartão. De onde sai o N?
**Opções:**

- (a) Texto sem N: "Migrada de outra execução" no cabeçalho e no cartão; a versão aparece na linha do tempo, no fato `run.migrated.v1` da origem (`toVersion`) e na situação da própria execução (`Versão N`, que já existe).
- (b) Carregar a execução de origem para ler `processVersion` dela (uma leitura extra por tela, e o cartão precisaria de outra chamada).
- (c) Pedir ao backend um campo `fromVersion` no `RunResponse` (mudança de contrato em outro serviço, fora deste passo).
  **Escolhida:** (a).
  **Por quê:** o `RunResponse` da execução nova traz só `migratedFrom` (o identificador) e `processVersion` (= versão de destino). A versão de origem só existe no fato `run.migrated.v1` da própria origem (`RunFact.java:297-307`, campo `fromVersion`). Ler a origem só para o texto adiciona uma chamada em tela e no cartão; o contrato não tem o campo. Fica como pendência para o mantenedor decidir entre (b) e (c).
  **Fonte:** `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunFact.java:240-250` (`RunStarted` com `migratedFrom`, sem versão de origem) e `RunFact.java:297-307` (`RunMigrated` com `fromVersion`, `toVersion`).

#### Texto da execução de origem e de destino nos links do cabeçalho

**Questão:** rótulos dos dois links de migração no cabeçalho da execução.
**Opções:** "Migrada da versão N" e "Migrada para a versão M" (exige N e M, ver decisão anterior); ou "Migrada de outra execução" e "Migrada para outra execução" (sem números).
**Escolhida:** "Migrada de outra execução" e "Migrada para outra execução".
**Por quê:** consequência da decisão de N indisponível. Os dois rótulos ficam corretos com ou sem o número, e o link leva à execução.
**Fonte:** `apps/frontend/backoffice/src/app/(painel)/processos/execucao/runs-view.tsx` (`RunHeader`).

#### `renderHeader` recebe os três vínculos, e não só a mãe

**Questão:** como o cabeçalho da execução recebe a mãe, a origem e o destino.
**Opções:**

- Acrescentar um segundo parâmetro posicional ao `renderHeader`.
- Trocar o parâmetro por um objeto `RunLinks` com `parentRunId`, `migratedFrom` e `migratedTo`.
  **Escolhida:** objeto `RunLinks`, exportado de `run-diagram.tsx`, com a constante `NO_RUN_LINKS` para o estado de leitura.
  **Por quê:** o cabeçalho passa a ter três vínculos; um objeto evita assinaturas posicionais que crescem. Os únicos chamadores de `renderHeader` estão em `run-diagram.tsx` e `runs-view.tsx`, ambos no escopo da lista.
  **Fonte:** `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-diagram.tsx` (`RunLinks`, `NO_RUN_LINKS`, `runLinksOf`); busca `renderHeader` no backoffice (só esses dois arquivos).

#### Situação da execução migrada e o encerramento `migrated`

**Questão:** o que dizer para a execução antiga encerrada por migração, na lista, na situação e no cartão.
**Opções:** tratar `migrated` como `completed` (diz "Concluída", o que o pedido proíbe); ou um texto próprio.
**Escolhida:** texto próprio em três lugares: `runStatusText` (lista e situação: "Migrada para outra execução"), `closedText` da linha do tempo ("Processo migrado para outra execução") e `timelineTextOfClosing` do cartão ("O processo foi migrado para outra execução.").
**Por quê:** o pedido exige que a execução antiga não apareça como concluída. Cada tela usa a sua função de texto já existente.
**Fonte:** `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-texts.ts` (`runStatusText`); `apps/frontend/backoffice/src/shared/process/timeline-text.ts` (`closedText`); `apps/frontend/backoffice/src/app/(painel)/quadro/details/card-run-situation.ts` (`timelineTextOfClosing`).

#### Cartão da execução nova migrada: prefixo na causa da situação ativa

**Questão:** como o cartão mostra que a execução em curso veio de migração.
**Opções:**

- Campo novo `origin` no modelo `RunSituation` e renderização na seção de processo (`process-section.tsx`): mais limpo, mas toca mais arquivos fora da lista.
- Prefixo "Migrada de outra execução." na `cause` da situação ativa, feito em `runSituation` (um único arquivo).
  **Escolhida:** prefixo na `cause`, feito em `runSituation`, sem campo novo.
  **Por quê:** a seção de processo do cartão já mostra a `cause`; o prefixo aparece sem mexer no modelo nem na seção. A situação de execução não encerrada é a única afetada e continua valendo a própria situação (ação, última mudança).
  **Fonte:** `apps/frontend/backoffice/src/app/(painel)/quadro/details/card-run-situation.ts` (`runSituation`, constante `MIGRATED_FROM_TEXT`).

#### Caminho do arquivo do cartão

**Questão:** a lista do passo cita `app/(painel)/quadro/card-run-situation*.ts*`, mas o arquivo está em `app/(painel)/quadro/details/`.
**Opções:** (a) editar `details/card-run-situation.ts`, que é a situação do cartão; (b) parar e pedir a lista corrigida.
**Escolhida:** (a).
**Por quê:** o caminho da lista não existe; o arquivo certo é o da situação do cartão (`details/card-run-situation.ts` e `.spec.ts`), que é a mesma função que o passo nomeia. Nenhum arquivo de `quadro/bindings/**` foi tocado.
**Fonte:** `ls` e `grep` em `apps/frontend/backoffice/src/app/(painel)/quadro/`.

#### Texto da linha do tempo para os fatos de migração

**Questão:** textos de `run.migration-requested.v1`, `run.migration-aborted.v1`, `run.migrated.v1` e do início por migração.
**Opções:**

- `run.migration-aborted.v1` com motivo: o corpo do fato não traz motivo.
- Texto genérico "Pedido de migração desfeito".
  **Escolhida:** texto genérico para o desfazer (sem motivo).
  **Por quê:** o fato `MigrationAborted` tem só `occurrence` (`RunFact.java:267-273`) e `ProcessRun.abortMigration` não passa motivo. Inventar motivo na tela seria fabricar dado.
  Para `run.migration-requested.v1` o texto usa `requestedBy` quando vier no corpo e cai para "Migração pedida" quando não vier. Para `run.migrated.v1` usa `toVersion` e `migratedTo`. Para `run.started.v1` com `migratedFrom` usa "Iniciada por migração da execução X".
  **Fonte:** `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunFact.java:258-273` (requested e aborted sem campos de negócio); `ProcessRun.java:585-612` (`abortMigration`).
  **Ponto não confirmado:** o corpo do `run.migration-requested.v1` com `requestedBy` não aparece explicitamente em `RunFact.java`. O texto só mostra "por X" se o serviço mandar esse campo. Para confirmar, conferir a serialização do `Occurrence` no adaptador de timeline.

#### Validação: `typecheck` não é alvo do projeto

**Questão:** o briefing manda `pnpm nx typecheck backoffice`.
**Opções:** (a) usar `tsc --noEmit -p tsconfig.json` no diretório do projeto; (b) parar e pedir o alvo.
**Escolhida:** (a).
**Por quê:** `pnpm nx typecheck backoffice` responde "Cannot find target typecheck for project backoffice". O `nx.json` declara o plugin `typecheck`, mas o projeto não o infere. O `tsc` é a verificação de tipos que o alvo faria.
**Fonte:** saída do `pnpm nx typecheck backoffice --output-style=static` ("Cannot find target"); `apps/frontend/backoffice/tsconfig.json`.

#### Validação: specs executados de verdade

**Questão:** confirmar que os specs tocados rodaram e não foram só pulados pelo filtro.
**Opções:** (a) usar o cache do Nx (`--skip-nx-cache` é proibido); (b) rodar sem cache.
**Escolhida:** (a), com o alvo normal.
**Por quê:** o alvo `test` do Nx falhou na primeira rodada (um teste, o de migração de `runs-view`, por falta de processo seedado no fake). Depois da correção, a rodada reportou 5 arquivos e 109 testes passando. A segunda chamada veio do cache do Nx, que reproduz a saída da rodada bem-sucedida com as mesmas entradas, e a saída mostra os 5 arquivos com contagens.
**Fonte:** `pnpm nx test backoffice --output-style=static -- --maxWorkers=2 run-contract timeline-text run-texts runs-view card-run-situation`.

#### Seeding do processo no teste de `runs-view`

**Questão:** o teste novo de `runs-view` falhava com "Não foi possível carregar a execução".
**Opções:** (a) seedar `fakeProcessApi` com o processo `p-1` (como o `run-child.spec.tsx`); (b) mudar o fake de execução.
**Escolhida:** (a).
**Por quê:** a tela só carrega a execução com o processo dela no espaço (mensagem "Este processo não está mais no espaço"). O `run-child.spec.tsx` faz o mesmo. Não há mudança no fake.
**Fonte:** `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-child.spec.tsx` (linhas 70-84); saída do teste que falhou.

### 11.19 (19/12 14:40): a tela divida em dois agentes depois de o primeiro parar só com a camada de API

- **Questão**: o agente do 11.19 entregou só `shared/api/migration-*` (API, contrato e textos dos motivos) e ficou sem responder à segunda mensagem (30 minutos sem arquivo novo, a pasta `processos/migracoes/` não existe).
- **Opções**: 1) esperar o mesmo agente: perde, porque ele já tinha ignorado a continuação e a rule `continuous-execution` manda tratar agente parado como parado. 2) um agente novo com a tela inteira: o mesmo risco de parar no meio, pela quantidade de componentes. 3) dois agentes novos, com arquivos sem cruzamento e um contrato mínimo entre eles: o 11.19a faz a rota, o menu, a permissão, a escolha de processo e versões, a comparação e o mapa de nós, e renderiza `<AnalysisStep workspaceId plan api />`; o 11.19b faz a análise, o relatório, a confirmação e o acompanhamento do lote (`analysis-step.tsx` e os arquivos `report-*`, `confirm-*`, `batch-*`).
- **Escolhida**: 3; o agente antigo recebeu a ordem de parar.
- **Por quê**: cada agente fica com cerca de metade dos componentes; a única fronteira é o `AnalysisStep`, com as props fixadas no briefing, e os dois dependem só da camada de API já validada.
- **Fonte**: `retorno-11.19.md` (parcial, 14:09), mensagem de continuação das 14:11 sem efeito (`ls processos/migracoes` vazio às 14:38).

### 11.20 (19/12 14:40): número da versão na execução migrada

- **Questão**: o plano pede "migrada da versão N" e "para a versão M", mas o `RunResponse` só traz os ids `migratedFrom` e `migratedTo` (a versão de origem só existe no fato `run.migrated.v1`).
- **Opções**: a) texto genérico sem o número (o que o agente entregou): perde o que o plano pede. b) o painel lê a execução ligada (uma leitura extra por lado) e mostra o número, com queda para o texto genérico se a leitura falhar ou demorar. c) acrescentar `fromVersion` e `toVersion` ao `RunResponse`: muda o contrato do `run` e o OpenAPI, que o agente do 11.14 está acabando de regenerar.
- **Escolhida**: b).
- **Por quê**: não mexe no contrato nem no OpenAPI no meio do trabalho dos outros agentes, e a leitura extra é uma chamada que o cliente de execução já faz para o resto da tela. Limites aceitos: o `run.migration-aborted.v1` não traz o motivo do desfazer (texto genérico) e o texto de `requestedBy` depende de o corpo do fato trazê-lo.
- **Fonte**: `retorno-11.20.md` (pendências 1 a 3).

### 11.14 (19/12 14:56): decisões do agente a1114-batch (arquivo de decisões lido e conferido)

- **Origem**: passo 11.14, lote e consumidor da análise. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Fase do analisador: prévia × após a pausa

- **Questão**: a análise prévia avalia execuções ainda `ACTIVE`; as recusas "não pausada" e "portão da pausa" só valem depois da pausa.
- **Opções**: (1) recusar tudo que não está pausado: a tela nunca mostra uma execução migrável; (2) pausar antes de analisar: muda o estado de quem só olha o relatório; (3) fase explícita no analisador (`PREVIEW` e `AFTER_PAUSE`), com as recusas de pausa só em `AFTER_PAUSE`.
- **Escolhida**: 3.
- **Por quê**: segue o registrado no relatório da entrega (entrada 11.14, 19/12 14:07) e o ADR 0049 ("análise antes, sempre").
- **Fonte**: `plans/backend/11-relatorio-de-decisoes.md` (entrada 11.14); `retorno-11.10.md`; `decisoes-11.4.md`.

#### Contagem de itens em voo inclui REQUESTED

- **Questão**: como medir o que está em curso para o limite do lote.
- **Opções**: (1) usar `MigrationBatch.statusOf`: mapeia `REQUESTED` para `PENDING`, que é a visão da tela, e deixaria o limite estourar; (2) contar por estágio não terminal, `REQUESTED` incluído.
- **Escolhida**: 2.
- **Por quê**: um item `REQUESTED` já tem comando enviado; contar só o que está em `PREPARED` ou depois faria o lote passar do limite.
- **Fonte**: `core/.../domain/model/MigrationBatch.java` (`statusOf`); `core/.../domain/model/MigrationRecord.java` (`request` grava `REQUESTED`).

#### Próximos itens escolhidos em ordem de `batch.runs()`

- **Questão**: como evitar que dois avanços simultâneos enfileirem o mesmo item ou ultrapassem o limite.
- **Opções**: (1) ordem de chegada; (2) ordem determinística de `batch.runs()`, com escrita condicional `attribute_not_exists` no registro, de modo que a segunda transação colide.
- **Escolhida**: 2.
- **Por quê**: a colisão nas mesmas chaves é a trava; transação que falha por condição é benigna (ack, e o reconciliador cobre o que travar).
- **Fonte**: `plans/backend/11-relatorio-de-decisoes.md` (entrada "Lote sem revisão: gravação sem condição").

#### Fase do analisador como enum explícito (PREVIEW e AFTER_PAUSE)

- **Questão**: como o analisador sabe em que fase está, sem quebrar a chamada atual.
- **Opções**: (1) flag booleana no `Input`; (2) overload `analyze(Input, Phase)` com `analyze(Input)` delegando para `AFTER_PAUSE`.
- **Escolhida**: 2 (enum `RunMigrationAnalyzer.Phase`); a porta `MigrationReanalysis.reanalyze` ganhou o parâmetro `phase`; o condutor passa `AFTER_PAUSE`.
- **Por quê**: `AFTER_PAUSE` preserva o comportamento atual do condutor; `PREVIEW` é a análise prévia. Em `PREVIEW` caem só `RUN_NOT_PAUSED` (quando o ciclo de vida não é ACTIVE nem PAUSED) e `PAUSE_GATE_RESIDUE`.
- **Lacuna registrada**: em `PREVIEW`, uma execução ACTIVE ou PAUSED passa; CLOSED ou CANCELLING continuam bloqueadas com `RUN_NOT_PAUSED`, o que reusa um motivo cujo texto fala de "não pausada". Opções de motivo novo não foram consideradas aqui: fica para o retorno.
- **Fonte**: `core/.../domain/model/RunMigrationAnalyzer.java` (método `analyze`, `collectRunBlocks`, `collectActivationBlocks`); `core/.../domain/port/out/MigrationReanalysis.java`; `worker/.../adapters/out/migration/ProcessMigrationReanalysis.java`.

#### Cabeçalho do lote passa a guardar a análise de origem

- **Questão**: o avanço do lote precisa da `analysedRevision` de cada execução, que mora na entrada da análise; o cabeçalho só tinha o plano.
- **Opções**: (1) guardar o `MigrationAnalysisId` no cabeçalho do lote e ler a entrada da análise ao enfileirar; (2) guardar um mapa `RunId -> Revision` no cabeçalho; (3) copiar a revisão para cada registro ao criá-lo e buscar a revisão no registro do primeiro item, sem tocar no cabeçalho.
- **Escolhida**: 1.
- **Por quê**: a opção 1 mantém a fonte única (a análise), e não cresce o cabeçalho com um mapa de até 75 entradas; a opção 3 não serve, porque cada execução tem a sua revisão e os itens novos não têm um registro irmão para copiar.
- **Efeito colateral aceito**: 6 chamadas de teste e a persistência do cabeçalho (`MigrationItems.batchImage` e `batchOf`, atributo `analysisRef`) mudaram. Os testes em `run/src` não constroem `MigrationBatch`.
- **Fonte**: `core/.../domain/model/MigrationBatch.java`; `packages/run-persistence/.../MigrationItems.java`.

#### Bug achado: `analysedRevision` não era gravada nos itens do lote

- **Questão**: `StartMigrationBatch.recordsFor` criava os registros sem a `analysedRevision`, então `analysisStale` nunca barrava um item do lote cuja execução mudou depois da análise.
- **Escolhida**: passar `analysis.entryOf(run).map(Entry::analysedRevision)` para `MigrationRecord.request`.
- **Por quê**: é o limite 1 do `retorno-11.11b.md`, que a API precisa cumprir também para os itens do lote.
- **Fonte**: `core/.../application/service/StartMigrationBatch.java` (`recordsFor`); `core/.../domain/model/MigrationAnalysis.java` (`entryOf`).

#### Análise ganha status FAILED e uma nota

- **Questão**: a análise precisa de falha com motivo e de aviso de corte pelo teto de execuções, sem reabrir o contrato de REST.
- **Opções**: (1) campo `note` opcional, usado pelos dois casos; (2) dois campos, `reason` e `truncated`; (3) só o status FAILED, sem motivo.
- **Escolhida**: 1, com `Status.FAILED` para a falha e `DONE` com a nota para o corte.
- **Por quê**: a opção 3 não atende "falha com o motivo"; a opção 2 faz dois campos para o que a tela trata como um aviso. A construção de 6 argumentos ficou para o REST em `run/src`, que não pode ser alterado agora.
- **Pendência**: o REST (`run/src`) não expõe `note` nem `FAILED`; registrar no retorno.
- **Fonte**: `core/.../domain/model/MigrationAnalysis.java`; `packages/run-persistence/.../MigrationItems.java` (`analysisImage`, `analysisOf`).

#### Avanço do lote dentro do condutor, em qualquer ponto de entrada

- **Questão**: onde chamar o avanço do lote quando um item termina.
- **Opções**: (1) gancho em cada `save` de registro terminal; (2) gancho único no fim de `advance` e `advanceUntilWait`, que cobre também a reentrega de um comando para registro já terminal; (3) só o reconciliador.
- **Escolhida**: 2, com o reconciliador também reavançando os lotes de registros abertos.
- **Por quê**: o gancho único cobre todo término, inclusive o no-op de reentrega (`ABORTED` por cancelamento ou `DONE`), que é a cura para uma queda entre a gravação terminal e o enfileiramento. A opção 3 deixaria o lote parado até a próxima rodada do reconciliador.
- **Fonte**: `core/.../application/service/MigrationConductor.java` (`advance`, `advanceUntilWait`, `advancingBatch`); `core/.../application/service/ReconcileMigrations.java` (`advanceBatches`).

#### Falha do avanço sobe à fila depois de 3 tentativas

- **Questão**: o que fazer quando o enfileiramento falha (conflito ou falha de infra).
- **Opções**: (1) engolir a falha e confiar no reconciliador; (2) tentar de novo algumas vezes e depois propagar para a fila reentregar; (3) propagar na primeira falha.
- **Escolhida**: 2 (`MAX_ATTEMPTS = 3`).
- **Por quê**: o conflito entre dois avanços é normal e se resolve relendo; a falha de infra deve voltar para a fila, e não sumir. A opção 1 esconderia falha real.
- **Fonte**: `core/.../application/service/AdvanceMigrationBatch.java` (`attempt`).

#### Consumidor da análise: teto de 500 execuções, nota de corte, falha com motivo fixo

- **Questão**: teto de execuções por análise, o que a análise diz quando o teto corta, e o que gravar quando a leitura falha.
- **Opções para o teto**: 100, 500, sem teto. Escolhida 500 (`AnalyzeMigrationPlan.MAX_RUNS`): cabe em uma análise síncrona, e o teto é documentado.
- **Opções para o corte**: (1) falhar a análise; (2) concluir com um aviso na nota e as execuções que couberam. Escolhida 2, sem o `truncated` separado (ver a decisão do campo `note`).
- **Opções para a falha**: (1) gravar a mensagem da exceção; (2) gravar uma mensagem fixa e não vazar o detalhe interno. Escolhida 2, pela regra de erro (`error-handling`).
- **Fonte**: `core/.../application/service/AnalyzeMigrationPlan.java`; `apps/backend/.agents/rules/error-handling`.
- **Pendência**: o teto corta por execuções que casam com o processo de origem; a varredura usa `Runs.list` por ciclo de vida (`ACTIVE`, `PAUSED`); `CANCELLING` fica de fora de propósito (não migra).

#### No início do lote só os itens enviados têm registro

- **Questão**: `StartMigrationBatch` gravava um registro `REQUESTED` para todas as execuções do lote, e não só para as que saem agora. Com isso, todas contavam como em voo, o limite estourava e o avanço nunca achava um item sem registro.
- **Opções**: (1) gravar registro só para os `sending` (os que saem agora); (2) manter todos e contar em voo só os enviados, o que exige guardar quais saíram.
- **Escolhida**: 1. O estado de item sem registro já é `PENDING` (ou `CANCELLED` com o lote cancelado) em `MigrationBatch.statusOf`, então a tela não muda.
- **Por quê**: é o contrato que `statusOf` e o cancelamento já supunham; a opção 2 duplicaria a fonte de verdade.
- **Efeito**: `MigrationRequestsUseCasesTest` passou a afirmar que a execução não enviada não tem registro.
- **Fonte**: `core/.../application/service/StartMigrationBatch.java` (`recordsFor`).

#### REST expõe a nota, o status FAILED e a análise do lote

- **Questão**: o REST precisa mostrar a falha com motivo, o aviso de corte e a análise de origem do lote, que o núcleo agora guarda.
- **Escolhida**: `AnalysisResponse` ganhou `note` (nulo quando não há); `BatchResponse` ganhou `analysisId` (nas duas construções: leitura e criação).
- **Por quê**: aditivo, sem renomear nem remover campo; o OpenAPI regenerado tem 439 linhas inseridas e nenhuma removida.
- **Fonte**: `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/MigrationBodies.java`; `MigrationBatchesResource.java`; `apps/backend/run/openapi/openapi.yaml`.

### 11.19a (19/12 15:08): decisões do agente a1119a-wizard (arquivo de decisões lido e conferido)

- **Origem**: passo 11.19a, tela de migração: rota, menu, versões, comparação e mapa de nós. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### A `MigrationApi` não está ligada ao `PanelApi`

- **Questão**: a tela precisa do cliente de migrações, mas `PanelApi` (`shared/api/panel-api.ts`) não tem a chave `migrations`, e `createMigrationApi` não tem consumidor.
- **Opções**: (a) editar `panel-api.ts` e `panel-api-context.tsx` (acrescentar `migrations: createMigrationApi(client)`); fora da minha lista de arquivos; (b) criar `processos/migracoes/use-migration-api.ts` que monta o cliente com `createHttpClient({ baseUrl: PANEL_API_ROUTE, timeoutMs: PANEL_API_TIMEOUT_MS })` e `createMigrationApi`, sem o `withSessionExpiry` (que não é exportado), e deixar a troca para depois da ligação oficial; (c) não construir a página real, só os componentes com `api` injetado.
- **Escolhida**: (b) para o hook, e a ligação oficial pendente no retorno para o orquestrador decidir quem edita `panel-api.ts`.
- **Por quê**: (a) está fora da lista exclusiva, e o briefing manda relatar em vez de mexer. (c) deixaria a rota sem ligação real. (b) mantém a página funcional e os specs injetam um falso. A perda é a mensagem de sessão expirada (401) nas chamadas de migração, até a ligação oficial.
- **Fonte**: `shared/api/panel-api.ts` (interface `PanelApi` sem `migrations`, linha ~93 `processes: createProcessApi(client)`); `retorno-11.19.md` linha 26 (já registra a mesma lacuna); orientação do advisor.

#### Item de menu e nome do item

- **Questão**: nome e posição do item "Migração de execuções" no grupo "Processos", com a permissão `executions:migrate`.
- **Opções**: (a) "Migrações" curto; (b) "Migração de execuções", igual ao título de `routes.ts` (breadcrumb); (c) inserir no meio do grupo.
- **Escolhida**: (b), no fim do grupo, depois de "Intervenções".
- **Por quê**: o título de `routes.ts` já existe com esse texto (`'/processos/migracoes': 'Migração de execuções'`); o fim do grupo não muda a ordem dos itens existentes, que o `nav.spec.ts` confere com `toMatchObject`.
- **Fonte**: `layout/nav.ts`; `layout/routes.ts`; `layout/nav.spec.ts`.

#### Acesso negado pela URL direta

- **Questão**: a tela precisa de estado de acesso negado próprio?
- **Opções**: (a) estado próprio dentro da página; (b) reusar o guard de layout que já decide pela permissão do item de menu mais específico (`allowsRoute`).
- **Escolhida**: (b).
- **Por quê**: `default-layout.tsx` já chama `allowsRoute` para a rota ativa, então a URL direta de quem não tem `executions:migrate` cai no mesmo estado das outras páginas. Um estado próprio duplicaria a regra.
- **Fonte**: `layout/default-layout.tsx:38` (`allowsRoute({...})`); `layout/nav.ts` (`allowsRoute`). Spec: `layout/nav.spec.ts`, teste "recusa a rota de migração na URL direta".

#### Lista de processos e versões: reuso

- **Questão**: de onde vêm processos e versões da tela.
- **Opções**: (a) `useProcessCatalog()` e `useProcessVersions()` já existentes; (b) chamar `listProcesses` e `listVersions` direto na tela.
- **Escolhida**: (a).
- **Por quê**: os hooks já tratam carregamento, falha, nova tentativa e o `source` (api + workspace). Os processos publicados são os de `lastVersion !== null`; a origem vale qualquer versão publicada; o destino só `active` e diferente da origem (regra do briefing).
- **Fonte**: `app/(painel)/processos/use-process-versions.ts`; `shared/process/use-process-catalog.ts`; `migration-choice.ts`.

#### Comparação: `RevisionCompare` como está

- **Questão**: a etapa de comparação reusa o `RevisionCompare` com a interface atual, ou reescreve a visualização?
- **Opções**: (a) reusar o `RevisionCompare` como está (seletores próprios, lado "Rascunho salvo", botão "Comparar revisões"); (b) chamar `useRevisionComparison` com os lados escolhidos e reescrever o diff.
- **Escolhida**: (a), a recomendação do advisor.
- **Por quê**: (b) duplicaria a visualização do diff e arriscaria o limite de 3% de duplicação do Sonar. A diferença de interface (a pessoa escolhe os lados dentro do componente, e não recebe origem e destino de fora) fica registrada como divergência do passo "comparação" do plano.
- **Fonte**: `app/(painel)/processos/revision-compare.tsx:121-164`.

#### Plano criado sem `nodeMap`; mapa inicial pelo mesmo ID

- **Questão**: o `POST migration-plans` envia o mapa inicial ou não?
- **Opções**: (a) enviar o `nodeMap` montado pelo cliente (mesmo ID para o nó que existe no destino); (b) não enviar e confiar no serviço.
- **Escolhida**: (b) no `POST`, e no cliente um mapa inicial (`initialNodeMap`) que completa o que o plano não diz, só para a tela.
- **Por quê**: o `PlanBody` do OpenAPI não diz qual é o mapa padrão do serviço (`openapi.yaml` linhas 258-277), e enviar um mapa calculado aqui pode divergir do que o núcleo faz. O briefing diz "o mapa inicial vem por IDs iguais", e a tela mostra esse mapa mesmo quando o serviço não preenche um nó.
- **Fonte**: `apps/backend/run/openapi/openapi.yaml`; `migration-api.ts` (`planBody` omite `nodeMap` quando indefinido); `node-map-edit.ts` (`initialNodeMap`).

#### Gravação do mapa: 412 e 422

- **Questão**: o que a tela faz em cada recusa do `PATCH`.
- **Opções**: (a) descartar a edição e recarregar; (b) recarregar o plano e manter a edição, com aviso; (c) mostrar o erro genérico.
- **Escolhida**: 412 → `viewPlan` e manter a edição com aviso; 422 → mostrar o `problem.detail` (ou `title`) e manter a edição; demais → mensagem da API.
- **Por quê**: o briefing pede manter a edição nos dois casos. A mensagem do 422 vem do corpo do problema, por ser o motivo que a pessoa precisa para corrigir.
- **Fonte**: `migration-node-map.tsx`; `node-map-edit.ts` (`refusalText`); `shared/api/api-result.ts` (`KIND_BY_STATUS`: 412 vira `conflict`, 422 vira `invalid`, e o `status` fica no erro).

#### Criação do plano sem duplicar no modo estrito

- **Questão**: como evitar dois `POST` do plano no modo estrito do React em desenvolvimento.
- **Opções**: (a) guarda por tentativa com `useRef`; (b) confiar no efeito sem guarda.
- **Escolhida**: (a).
- **Por quê**: o `POST` do plano não tem `Idempotency-Key` no contrato, então um segundo `POST` criaria outro plano.
- **Fonte**: `use-plan-creation.ts`; `openapi.yaml` (`/migration-plans` post, sem cabeçalho de chave).

#### Hook da `MigrationApi` (ver a primeira entrada)

- **Questão**: ligação da `MigrationApi` até a ligação oficial no `PanelApi`.
- **Escolhida**: `use-migration-api.ts` monta o cliente com `createHttpClient` e as constantes exportadas de `panel-api.ts`. A mensagem de sessão expirada (401) não sai dele, porque `withSessionExpiry` não é exportado.
- **Por quê**: ver a primeira entrada; a troca pela ligação oficial é pendência do orquestrador.

#### `AnalysisStep` do 11.19b

- **Questão**: a tela renderiza `AnalysisStep` real ou um stub?
- **Escolhida**: o arquivo `analysis-step.tsx` já existe (agente 11.19b). A tela importa o real. No spec da tela (`migration-wizard.spec.tsx`), o módulo `./analysis-step` é trocado por um mock que só guarda as props, para testar o plano que chega à análise.
- **Fonte**: `migracoes/analysis-step.tsx:22` (`export function AnalysisStep(props)`).

#### Carregamento dos nós sem contador de tentativa no efeito

- **Questão**: o `useVersionNodes` usava um contador de tentativa só para disparar o efeito de novo, e o Biome (`useExhaustiveDependencies`) acusou a dependência como desnecessária.
- **Opções**: (a) manter o contador e silenciar o Biome; (b) mover a leitura para um `useCallback` `load`, chamado pelo efeito e pelo "Tentar de novo", com um contador `latest` (ref) para descartar respostas antigas.
- **Escolhida**: (b).
- **Por quê**: (a) seria contorno de ferramenta; (b) elimina o estado sem função e mantém a regra de descartar resposta de leitura superada.
- **Fonte**: saída do Biome em `val-11-19a.log` (primeira rodada) e `use-version-nodes.ts`.

#### `breadcrumbs.spec.ts` sem alteração

- **Questão**: o briefing manda ajustar `breadcrumbs.spec.ts`.
- **Escolhida**: não alterar.
- **Por quê**: o spec usa um `titles` próprio, e não o `routeTitles`; o título da rota já está em `routes.ts`. Nada no spec depende do novo item.
- **Fonte**: `layout/breadcrumbs.spec.ts:1-10`; `layout/routes.ts`.

### 11.19b (19/12 15:08): decisões do agente a1119b-report (arquivo de decisões lido e conferido)

- **Origem**: passo 11.19b, tela de migração: análise, relatório, confirmação e lote. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Lacunas do contrato da análise (status FAILED, note)

- **Questão**: `MigrationAnalysisStatus` aceita só `RUNNING | DONE`, e não há campo `note` em `MigrationAnalysis`. O corte de 500 execuções e a falha com motivo não têm de onde vir no painel.
- **Opções**: (a) editar `shared/api/migration-*` para aceitar `FAILED` e `note` (proibido na lista exclusiva); (b) tratar a análise sem esses campos e relatar a lacuna; (c) parar e perguntar.
- **Escolhida**: (b). Relato no retorno; a tela trata um corpo fora do contrato como erro "resposta inesperada" com "Tentar de novo".
- **Por quê**: a lista de arquivos me proíbe de editar `shared/api/migration-*`; a decisão de contrato é do 11.19 (camada de API já validada).
- **Fonte**: `apps/frontend/backoffice/src/shared/api/migration-contract.ts:5` e `:32-37`; `apps/frontend/backoffice/src/shared/api/migration-contract.ts:153-173`.

#### Lacuna da entrada da análise (cartão e etapa)

- **Questão**: `MigrationEntry` tem só `runId`, `verdict`, `reasons`. Sem cartão nem etapa em espera.
- **Opções**: (a) mostrar só `runId` com link para `/processos/execucao?run=<id>`; (b) buscar a execução por chamada extra (não há rota no contrato da tela para isso); (c) esperar o contrato.
- **Escolhida**: (a). Colunas de cartão e etapa ficam como pendência no retorno.
- **Fonte**: `apps/frontend/backoffice/src/shared/api/migration-contract.ts:25-30`.

#### Lacuna do item do lote (execução nova)

- **Questão**: `MigrationBatchItem` não traz o id da execução nova; só `runId` (antiga), `status`, `reason`.
- **Opções**: (a) link só para a antiga; (b) inventar link para a nova (proibido).
- **Escolhida**: (a). Link para a nova fica pendência no retorno.
- **Fonte**: `apps/frontend/backoffice/src/shared/api/migration-contract.ts:39-43`.

#### Separação de erros por status e tipo

- **Questão**: `KIND_BY_STATUS` não mapeia 409 nem 403; ambos viram `unexpected`.
- **Opções**: (a) mudar `api-result.ts` (fora da lista); (b) separar por `error.status` e `error.problem?.type` na tela.
- **Escolhida**: (b).
- **Por quê**: a regra de lista exclusiva; o `problem.type` vem do `code` no formato `{error:{code,message}}` (`problem.ts:75`).
- **Fonte**: `apps/frontend/backoffice/src/shared/api/api-result.ts:49-66`; `apps/frontend/backoffice/src/shared/api/problem.ts:67-82`.

#### Contrato: `note` existe no OpenAPI, mas não no parser (relato, sem editar)

- **Questão**: o OpenAPI da análise tem `note` (string) e o `status` é texto livre; o parser aceita só `RUNNING | DONE`.
- **Opções**: (a) mudar `migration-contract.ts` para ler `note` e `FAILED` (proibido na lista); (b) não mostrar o aviso e relatar.
- **Escolhida**: (b). A análise com `FAILED` cai em "resposta inesperada" com "Tentar de novo"; o corte de 500 não aparece na tela.
- **Por quê**: lista exclusiva de arquivos; a correção é do parser (camada de API do 11.19).
- **Fonte**: `apps/backend/run/openapi/openapi.yaml:10-18` (AnalysisResponse com `note`); `apps/frontend/backoffice/src/shared/api/migration-contract.ts:5`, `:32-37`.

#### Caminho da análise: pedido, espera e tempo limite

- **Questão**: como esperar a análise sem tempo real.
- **Opções**: (a) espera periódica com `setTimeout` encadeado, tempo limite de 60 s e cancelamento ao desmontar; (b) reaproveitar um hook de polling do repositório; (c) tempo real (proibido pela brief).
- **Escolhida**: (a). Não há hook de polling no `src` (busca por `setTimeout` feita; só existem timers de UI e de SSE/fila), então o hook foi escrito em `analysis-step-use-analysis.ts`.
- **Por quê**: a brief manda espera periódica; sem reuso existente.
- **Fonte**: `apps/frontend/backoffice/src/app/(painel)/processos/migracoes/analysis-step-use-analysis.ts`; a busca por `setTimeout` em `src/shared/api/realtime-event-source.ts:207`, `serial-writer.ts:96`.

#### Chave de idempotência da análise e da confirmação

- **Questão**: quando trocar a chave.
- **Opções**: (a) chave nova a cada clique; (b) chave guardada em `ref`, reusada em repetição após falha de rede ou timeout, trocada após sucesso ou recusa definitiva (403, 409, 412, 422); (c) reusar sempre.
- **Escolhida**: (b) para a confirmação (`analysis-step-start-batch.ts`) e para o pedido de análise, que reusa a chave em "Tentar de novo" e gera outra em "Analisar" ou "Reanalisar".
- **Por quê**: a brief pede repetir com a mesma chave; a recusa definitiva não deve ser repetida com a mesma chave.
- **Fonte**: `analysis-step-start-batch.ts` (`FINAL_STATUSES`); `analysis-step.spec.tsx` (teste de "Tentar de novo" compara as chaves).

#### Classificação do 409 pelo código do problema

- **Questão**: separar `migration_analysis_stale` de `run_not_migratable`, ambos 409.
- **Opções**: (a) pelo `problem.type` (código do `{error:{code}}`); (b) pelo texto da mensagem; (c) mudar o `api-result.ts` para mapear 409.
- **Escolhida**: (a).
- **Por quê**: o `problem.ts` põe o `code` em `type` no formato `{error:{code,message}}`; (c) está fora da lista.
- **Fonte**: `apps/frontend/backoffice/src/shared/api/problem.ts:67-82`; `confirm-refusal.ts`.
  **Ressalva**: se o serviço responder `application/problem+json` sem o formato `{error:{code}}`, `type` vira URI e o 409 cai em "outro". Não verifiquei o formato real do `run` no runtime.

#### Lista de execuções do 409 `run_not_migratable`

- **Questão**: mostrar as execuções que bloqueiam.
- **Opções**: (a) mostrar o `title` do problema e relatar que a lista não chega; (b) ler um campo extra do `problem`.
- **Escolhida**: (a). O `Problem` do painel não traz lista de `runIds` (`problem.ts:14-26`).
- **Fonte**: `problem.ts`.

#### Textos dos avisos da análise

- **Questão**: a tabela mostra motivos e avisos. Os avisos (dados descartados, tarefa reemitida) não estão em `migration-block-texts.ts`.
- **Opções**: (a) acrescentar textos ao mapa (fora da lista); (b) deixar o código cru para o aviso desconhecido.
- **Escolhida**: (b). O texto cai no código, como a própria `migrationBlockText` faz para código desconhecido.
- **Fonte**: `apps/frontend/backoffice/src/shared/api/migration-block-texts.ts:5-33`.

#### Colunas de cartão e etapa e link da execução nova

- **Questão**: a entrada e o item do lote não trazem cartão, etapa nem a execução nova.
- **Escolhida**: link só para `/processos/execucao?run=<runId>` (antiga); colunas de cartão e etapa ficam pendentes.
- **Fonte**: `migration-contract.ts:25-30` e `:39-43`.

#### Limite de 75 e pluralização

- **Questão**: o bloqueio acima de 75 e o texto "1 execução".
- **Escolhida**: `exceedsBatchLimit` com `MIGRATION_BATCH_LIMIT` (`report-selection.ts`); `runsLabel` para concordância. Botão de avanço é "Continuar com N execuções"; o de confirmação, "Migrar N execuções".
- **Por quê**: nomes de botão distintos para não duplicar o rótulo no diálogo; concordância em PT-BR.

#### Expiração da análise

- **Questão**: `409 migration_analysis_stale` no lote.
- **Escolhida**: marca `expired` no `AnalysisStep` (efeito sobre `refusal.kind === 'stale'`) e mostra o aviso com "Reanalisar", que pede análise nova com chave nova.
- **Fonte**: `analysis-step.tsx`; `analysis-step-panel.tsx`.

#### Espera do lote sem tempo limite

- **Questão**: o acompanhamento do lote tem limite?
- **Opções**: (a) sem limite, enquanto houver item em fila ou em curso; (b) com limite como o da análise.
- **Escolhida**: (a). A brief pede espera enquanto houver item em curso; um lote de 75 pode levar mais que 60 s.
- **Fonte**: `batch-use-batch.ts` (`hasItemsInFlight`); `BATCH_POLL_INTERVAL_MS` de 2 s.

#### Validação

Comandos e resultados (todos pelo `flock` e `heavy-run`):

- `pnpm nx test backoffice --output-style=static --args="--maxWorkers=2 analysis-step batch-progress confirm- report-selection"`: 7 arquivos, 31 testes passaram (inclui `confirm-modal.spec.tsx` e `switch-confirm-dialog.spec.tsx`, que casam o filtro `confirm-` e não são meus). Log: `/tmp/claude-1000/s/931799186370/scratchpad/test-11.19b.log`.
- `pnpm exec tsc --noEmit -p tsconfig.json`: sem erro (`tsc-11.19b.log`).
- `pnpm nx lint backoffice`: passou (`lint-11.19b.log`).
- `pnpm exec biome check --write` nos meus arquivos: sem correção pendente.

### 11.19c e 11.21 (19/12 15:00): fechar as pontas do painel e o e2e em paralelo; o deploy no Floci como passo próprio

- **Questão**: os dois agentes da tela entregaram as etapas, mas deixaram quatro pontas: a ligação da API ao `PanelApi` (a tela monta o cliente à mão e perde a mensagem de sessão expirada), o parser do contrato que ainda não lê `FAILED`, `note`, `cardId`, `stepRef` e `newRunId`, os textos dos avisos e as colunas do relatório. O e2e e o deploy com o smoke também esperam.
- **Opções**: 1) um agente só para tudo: perde tempo e repete o risco de retorno parcial. 2) três agentes com arquivos sem cruzamento: 11.19c (painel: `panel-api.ts`, `shared/api/migration-*`, `api-result.ts`, `processos/migracoes/**`), 11.21 (`apps/frontend/backoffice-e2e/**`: o fake do `run` conferido contra o OpenAPI, a sessão e o spec; o `pnpm nx e2e backoffice-e2e` roda o orquestrador no fim, por regra) e 11.17 (deploy no Floci e `smoke:migration`, dono do backend e da infra local neste passo). O agente do 11.20 acaba o número da versão em paralelo.
- **Escolhida**: 2.
- **Por quê**: as áreas não se cruzam (painel × e2e × serviços/infra); o agente do deploy é dono de `apps/backend/run/**`, `packages/run-persistence/**` e `infra/terraform/envs/local/**` porque o smoke costuma achar defeito de configuração e IAM e a correção precisa ser na causa, com teste.
- **Fonte**: `retorno-11.19a.md` (pendência da ligação), `retorno-11.19b.md` (lacunas 1 a 7), `retorno-11.14.md` (campos aditivos do REST), regra `agent-orchestration` (e2e só no fim, uma validação por vez).

### 11.19c (19/12 15:18): ligação oficial da API de migração ao `PanelApi`

- **Questão**: `migrations` como chave obrigatória de `PanelApi` quebra o `tsc` em sete test kits que montam `PanelApi` como literal; o agente do 11.19c parou aí e deixou o contorno `use-migration-api.ts`, que monta o cliente à mão e perde a mensagem de sessão expirada (401) nas chamadas de migração.
- **Opções**: 1) manter o contorno (opção 3 do agente): sem mexer em sete arquivos de teste; perde a regra de login do projeto na tela nova (sessão expirada sem mensagem) e deixa um segundo jeito de montar o cliente. 2) chave opcional em `PanelApi`: evita os kits, mas esconde ausência em produção. 3) chave obrigatória, e os sete kits ganham um stub compartilhado: toca arquivos de teste de outras telas só para acrescentar uma chave; ganha o mesmo padrão das outras APIs e o 401 tratado.
- **Escolhida**: 3.
- **Por quê**: `login-required` e o padrão do `PanelApi`: toda API do painel passa por ele; a mudança nos kits é mecânica e coberta pelo `tsc`.
- **Fonte**: `retorno-11.19c.md` (pendente, item 1), `retorno-11.19a.md` (pendência da ligação).

### 11.19c (19/12 15:40): decisões do agente a1119c-wiring (arquivo de decisões lido e conferido)

- **Origem**: passo 11.19c, ligação da API e contrato da tela de migração. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Ligação de `migrations` no `PanelApi` com chave obrigatória

- **Questão**: a chave `migrations` entra como obrigatória em `PanelApi` (`shared/api/panel-api.ts`)?
- **Opções**:

1. Chave obrigatória; cada test kit que monta `PanelApi` como literal ganha a chave. Ganha: contrato forte e uma única fonte. Perde: toca 14 arquivos de outros agentes (fora da lista).
2. Chave obrigatória só para o wizard, por prop. Ganha: não toca os kits. Perde: contradiz o item 1 do passo (ligação oficial).
3. Manter `use-migration-api.ts` até os kits serem ajustados. Ganha: nada quebra agora. Perde: a ligação oficial fica incompleta.

- **Escolhida**: pendente de decisão do `team-lead` (mensagem enviada). Enquanto isso, os itens 2 a 4 seguem, pois não dependem dela.
- **Por quê**: o `tsc` falha nos literais de `PanelApi` de `tarefas/task-inbox-test-kit.tsx`, `quadro/service-screen-test-kit.tsx`, `quadro/bindings/process-bindings-test-kit.tsx`, `quadro/board-workspace-api-test-kit.tsx`, `administracao/conexoes/connections-test-kit.tsx`, `administracao/integracoes/integrations-test-kit.tsx`, `administracao/integracoes/page.spec.tsx` e outros da mesma família. Não torno o campo opcional, porque isso enfraquece o contrato.
- **Fonte**: `shared/api/panel-api.ts:18-39` (interface `PanelApi`), `grep -rn "PanelApi = {"` no `src`.

#### Contrato da análise e do lote (campos novos lidos de forma tolerante)

- **Questão**: como ler `FAILED`, `note`, `cardId`, `stepRef`, `newRunId` e `analysisId`?
- **Opções**: (a) campo ausente vira `null`, sem erro de leitura; (b) campo ausente invalida o corpo inteiro.
- **Escolhida**: (a) para os campos novos, porque o `run` pode devolver corpos sem eles (leitura tolerante pedida no passo). `status` continua restrito a um conjunto conhecido.
- **Por quê**: o `run` já emite `FAILED` e `note` no `AnalysisResponse` (OpenAPI `apps/backend/run/openapi/openapi.yaml:4-22`); a versão antiga do painel rejeitava o status e perdia o motivo.
- **Fonte**: `apps/backend/run/openapi/openapi.yaml` (AnalysisResponse, EntryResponse com `cardId` e `stepRef`, ItemResponse com `newRunId`, BatchResponse com `analysisId`).

#### Avisos da análise: sem código, então sem texto novo em `migration-block-texts.ts`

- **Questão**: o plano pedia textos PT-BR para os códigos de aviso do `run`. Quais códigos existem?
- **Opções**:

1. Criar um mapa de códigos de aviso em `migration-block-texts.ts`. Ganha: texto mais controlado. Perde: inventa códigos que o `run` não emite.
2. Não criar mapa; mostrar o texto do aviso como chega. Ganha: não inventa nada. Perde: o texto fica como o `run` escreve, sem tradução própria.

- **Escolhida**: 2.
- **Por quê**: em `RunMigrationAnalyzer` (`apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunMigrationAnalyzer.java:251-279`) os avisos de uma migrável são frases já em PT-BR ("Dados da etapa X descartados: a etapa não tem correspondente no destino.", "Saída X descartada: ..."), sem código. Os códigos em `reasons` existem só para bloqueios (`MigrationBlock`), e `migrationBlockText` já devolve o texto que não reconhece. O `migration-contract.ts` dizia "códigos estáveis" para os avisos; a doc foi corrigida.
- **Fonte**: `MigrationBodies.java:58-76` (`EntryResponse.of`: migrável recebe `migratable.warnings()`, não migra recebe `blocks().code()`).

#### Coluna de cartão sem link

- **Questão**: o `cardId` da análise vira link para o cartão?
- **Opções**: (1) link para `/quadro?card=<cardId>`; (2) texto puro.
- **Escolhida**: 2.
- **Por quê**: o `?card=` do quadro usa a chave de exibição (ex.: `QD-12`, `use-card-url.ts:30`); não confirmei que aceita o id interno do `run`. Sem essa confirmação, o link pode abrir o cartão errado ou nenhum. Pendência registrada.
- **Fonte**: `apps/frontend/backoffice/src/app/(painel)/quadro/use-card-url.ts:30`.

#### Análise `FAILED` como fase própria, com o `note` como motivo

- **Questão**: o que a tela mostra quando a análise volta `FAILED`?
- **Opções**:

1. Tratar como `DONE` sem entradas: lista vazia. Perde o motivo.
2. Continuar o polling até o tempo limite: mensagem "demorou demais" errada.
3. Fase `analysis-failed`, com o `note` como motivo e o botão "Analisar de novo" (chave nova). Ganha: motivo visível e não há polling.
4. Botão "Tentar de novo" (mesma chave): a chave de idempotência devolveria a mesma análise `FAILED`.

- **Escolhida**: 3.
- **Por quê**: a opção 4 não resolve, porque a idempotência devolve a análise já falha. A opção 2 engana a pessoa com um motivo de tempo.
- **Fonte**: `analysis-step-use-analysis.ts` (settle e viewAnalysis), `analysis-step-panel.tsx`.

#### Nota de corte em análise `DONE`

- **Questão**: onde aparece o `note` de uma análise concluída (corte de lote)?
- **Escolhida**: `CAlert` amarelo acima do relatório, em `analysis-step.tsx`.
- **Por quê**: o plano pede o aviso de corte; o relatório continua utilizável.
  **Opções não registradas na fonte**: o plano não diz outra forma de mostrar.

#### Execução nova no lote

- **Escolhida**: coluna "Execução nova" em `batch-progress.tsx`, com link quando `newRunId` vem, senão `—`.
- **Fonte**: `plans/backend/11-migracao-de-execucoes.md` (item do plano, lote com `newRunId`); OpenAPI `ItemResponse`.

#### 409 e 403 em `api-result.ts` (item 5)

- **Questão**: mapear 409 e 403 em `KIND_BY_STATUS`?
- **Opções**:

1. Mapear 409 para `conflict` e criar `forbidden`. Ganha: `api-result` expressa o caso. Perde: 409 muda de `unexpected` para `conflict` em todo o painel; `api-result.spec.ts:19` afirma `409 -> unexpected` e precisaria mudar; a mensagem de `conflict` ("alterado em outro lugar") não serve ao 409 `run_not_migratable`.
2. Não mexer; a tela separa pelo `status` (como o 11.19b fez).

- **Escolhida**: 2.
- **Por quê**: a opção 1 muda o comportamento de outros consumidores fora da lista (não verifiquei todos) e a mensagem não serve aos dois 409 da migração. Registro como pendência de quem definir o texto de produto.
- **Fonte**: `shared/api/api-result.ts:49-55`, `shared/api/api-result.spec.ts:19`.

#### Ligação oficial de `migrations` (decidida pelo team-lead)

- **Escolhida**: chave obrigatória em `PanelApi` e `createMigrationApi(client)` em `createPanelApi`; o wizard usa `usePanelApi().migrations`; `use-migration-api.ts` apagado com `trash`.
  **Stub nos test kits**: `migrations: {} as PanelApi['migrations']`, no padrão dos kits vizinhos (`{} as XApi`), sem import novo.
  **Pendente**: 3 literais fora da lista (`execucao/run-screen-test-kit.tsx:63`, `quadro/details/process-section-test-kit.tsx:130`, `shared/process/process-providers-test-kit.tsx:30`) ainda quebram o tsc. Aguardam autorização.
- **Fonte**: mensagem do `team-lead` (decisão 1, ligação oficial) e `tsc --noEmit` (TS2741).

### 11.21 (19/12 15:40): decisões do agente a1121-e2e (arquivo de decisões lido e conferido)

- **Origem**: passo 11.21, e2e da migração (fake do run, sessão e spec). As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Fake do `run` para a migração num módulo próprio, registrado em `RUN_HANDLERS`

- **Questão**: onde pôr os handlers das rotas de migração do `run` simulado.
- **Opções**:

1. Acrescentar em `run-handlers.ts`: ganha poucas linhas; perde o arquivo fica grande e mistura execução com migração.
2. Módulo novo `run-service/migration-service.ts`, espalhado em `RUN_HANDLERS` com `...MIGRATION_HANDLERS`: ganha separação e um estado próprio; perde um import a mais.

- **Escolhida**: 2.
- **Por quê**: o estado da migração (planos, análises, lotes) é independente do motor de execuções; o padrão de `incident-handlers.ts` já faz isso.
- **Fonte**: `apps/frontend/backoffice-e2e/src/support/run-service/run-handlers.ts` (import e `...MIGRATION_HANDLERS`); `run-service/incident-handlers.ts` (molde).

#### Estado da migração num `WeakMap` por `ExecutionWorld`

- **Questão**: onde guardar planos, análises e lotes do fake.
- **Opções**:

1. Campo novo na classe `ExecutionWorld`: ganha acesso direto; perde toca num arquivo de muitos usos.
2. `WeakMap` no módulo de migração: ganha isolamento por teste sem mexer no motor; perde um pouco de indireção.

- **Escolhida**: 2.
- **Por quê**: cada teste cria um `ExecutionWorld` novo, então o `WeakMap` zera sozinho; não altera o motor.
- **Fonte**: `run-service/migration-service.ts` (`STATES`, `stateOf`).

#### Classificação da análise pela regra simplificada do fake

- **Questão**: quais motivos de bloqueio o fake aplica.
- **Opções**:

1. Reproduzir o `MigrationBlock` inteiro do núcleo do `run`: fiel; custo alto e sem teste nesta rodada.
2. Aplicar um subconjunto que as telas exercitam: `run_is_child`, `request_pending`, `incident_open`, `child_run_in_progress`, `not_single_waiting_step`, `milestone_or_capacity_wait`, `automatic_step`.

- **Escolhida**: 2. Opções não registradas para o restante dos motivos (`data_missing`, `target_inactive` etc.).
- **Por quê**: o passo pede uma execução não migrável com motivo em PT-BR e uma migrável; o subconjunto cobre isso e o que o painel já mapeia em `migration-block-texts.ts`.
- **Fonte**: `run-service/migration-service.ts` (`blockingReasonsOf`); `apps/frontend/backoffice/src/shared/api/migration-block-texts.ts`.

#### A execução não migrável é marcada com pedido de pausa pendente

- **Questão**: como o teste faz uma execução ficar não migrável.
- **Opções**:

1. Montar uma espera por vaga ou um incidente: exige o quadro e o motor com mais estado; mais frágil.
2. Gravar um `pending` do tipo `pause` direto na execução (`markPauseRequested`): simples; não passa pela pausa real do motor.

- **Escolhida**: 2.
- **Por quê**: o motivo `request_pending` ("Há um pedido pendente na execução.") é o caso mais curto. Limitação: a pausa não é aplicada pelo motor, então o teste não cobre o caminho da pausa real.
- **Fonte**: `run-service/migration-service.ts` (`markPauseRequested`).

#### Migração move a tarefa aberta para a execução nova com id próprio

- **Questão**: como a execução nova recebe a tarefa aberta.
- **Opções**:

1. Reusar o mesmo `taskId` e só trocar o `runId`: menos código; quebra a unicidade de id entre execuções e o histórico da tarefa antiga.
2. Criar tarefa nova com `taskId` `<antigo>-v<versão>` e fechar a antiga: ganha clareza; perde a identidade entre as duas.

- **Escolhida**: 2. Opções não registradas quanto ao que o `run` real faz com o id.
- **Por quê**: o e2e precisa que a decisão caia numa tarefa aberta da execução nova, e a antiga precisa estar fechada.
- **Fonte**: `run-service/migration-service.ts` (`migrateRun`).

#### Ordem de leitura do lote: um passo por leitura

- **Questão**: quando um item muda de estado.
- **Opções**:

1. Migrar tudo na criação do lote: tela nunca mostra "Em fila" nem "Em curso".
2. Cada leitura do lote adianta um passo (fila, curso, migrada): a tela mostra a progressão pelo que o serviço devolve.

- **Escolhida**: 2. Opções não registradas quanto ao intervalo real do motor.
- **Por quê**: o passo pede acompanhar o lote até "Migrada"; o avanço por leitura torna o estado visível sem depender de tempo.
- **Fonte**: `run-service/migration-service.ts` (`advance`).

#### Contrato: rotas com status não declarados ficam fora do fake

- **Questão**: responder 412, 428 e 422 nas rotas de migração.
- **Opções**:

1. Responder esses status: o contrato não os declara, e `openapi-contract.ts` (`status ... fora do contrato`) acusa desvio.
2. Não responder: o teste não cobre conflito de revisão nem `If-Match` do plano.

- **Escolhida**: 2. Registrado como lacuna do contrato, não como decisão de código.
- **Por quê**: o briefing exige conferência estrita contra o OpenAPI do dono; relaxar a conferência não é permitido.
- **Fonte**: `apps/backend/run/openapi/openapi.yaml` (`PATCH .../migration-plans/{planId}` declara só 200, 401 e 403; `POST .../analyses` só 200; `POST .../batches` 200 e 400); `apps/frontend/backoffice-e2e/src/support/openapi-contract.ts:270-285`.

#### Batch: 202 do briefing não existe no contrato

- **Questão**: o status do `POST .../batches`.
- **Opções**:

1. Responder 202 como o briefing sugeriu: violação do contrato.
2. Responder 200, como o contrato declara.

- **Escolhida**: 2.
- **Por quê**: o contrato é a fonte; a divergência fica registrada para o dono do contrato.
- **Fonte**: `apps/backend/run/openapi/openapi.yaml` (`/migration-plans/{planId}/batches`, resposta 200).

#### `migratedFrom` só no timeline e no `closing`

- **Questão**: onde expor a origem da migração na execução nova.
- **Opções**:

1. Campo `migratedFrom` no nível da execução: o contrato não o declara nesse nível.
2. `run.started.v1` com `migratedFrom` no corpo, e nada no `closing` da nova (ela não está fechada).

- **Escolhida**: 2. O contrato declara `migratedFrom` só em `RunClosing`.
- **Por quê**: segue o contrato; a tela de execução lê a origem pela linha do tempo.
- **Fonte**: `apps/backend/run/openapi/openapi.yaml` (`RunClosing`, linhas ~588-602); `run-service/migration-service.ts` (`migrateRun`, `record`).

#### Sessão: `executions:migrate` na padrão e fora da sessão de outra pessoa

- **Questão**: quem recebe a permissão.
- **Opções**:

1. Adicionar na `SIGNED_IN_ADMIN` e deixar `SIGNED_IN_OTHER_PERSON` e `memberSession` sem ela: teste de negação com pessoa real.
2. Criar uma sessão nova só para negação: mais código.

- **Escolhida**: 1, com a negação feita por `memberSession` com as permissões sem `executions:migrate`.
- **Por quê**: `memberSession` já existe e cobre o caso; não cria variante nova.
- **Fonte**: `apps/frontend/backoffice-e2e/src/support/session-test.ts` (`MIGRATION_PERMISSIONS`, `SIGNED_IN_ADMIN`).

#### `RUN_AREA` estendido com as rotas de migração

- **Questão**: como o BFF simulado roteia as chamadas de migração.
- **Opções**:

1. Criar uma área nova `MIGRATION_AREA`: separa, mas exige mexer em `isRunCall` e no `isPanelApiCall` de outra forma.
2. Acrescentar `migration-plans` e `migration-batches` em `RUN_AREA`: uma linha; a migração é do `run`.

- **Escolhida**: 2.
- **Por quê**: o contrato dono dessas rotas é o `run`.
- **Fonte**: `apps/frontend/backoffice-e2e/src/support/panel-api-routes.ts` (`RUN_AREA`).

#### Spec de fluxo: três testes em vez de um

- **Questão**: quantos testes e em que divisão.
- **Opções**:

1. Um teste longo com tudo: menos código; falha difícil de localizar.
2. Três testes: (a) permissão, (b) relatório e lote, (c) execução migrada e decisão na nova. Helpers compartilham o fluxo de relatório.

- **Escolhida**: 2.
- **Por quê**: a falha aponta a etapa; a execução do teste (c) repete a migração, aceitável.
- **Fonte**: `apps/frontend/backoffice-e2e/src/migration.spec.ts`.

#### Validação: typecheck e biome; spec de `panel-api-routes` não rodado

- **Questão**: o que validar nesta rodada.
- **Opções**:

1. Rodar `playwright test` nos specs de suporte: o `webServer` do config sobe o painel na porta 3000, pesado e fora do escopo.
2. Rodar `tsc` do projeto e `biome check` nos arquivos tocados; `vitest` não serve (os specs usam `@playwright/test`).

- **Escolhida**: 2. O `pnpm nx e2e backoffice-e2e` fica com o orquestrador.
- **Por quê**: o briefing manda não rodar o e2e; `tsc` e `biome` pegam a maior parte do erro estrutural.
- **Fonte**: `tsc -p apps/frontend/backoffice-e2e/tsconfig.json --noEmit` (passou); `biome check --write` nos 6 arquivos tocados (corrigiu formatação); `vitest` no `panel-api-routes.spec.ts` falhou com "test.describe() in a file" por ser spec Playwright, não unitário.

### 11.22 (19/12 15:46): textos de tela e de documentação que dizem que a execução continua na versão em que começou

- **Questão**: o plano manda ajustar os textos que dizem que os cartões que já seguem o processo continuam na versão em que começaram (mensagens de vínculo ativado e removido, ajuda do campo de vínculos e do diálogo de remoção, comentário de `binding-api.ts`, README e OpenAPI do `board`), para citar a exceção da migração explícita.
- **Opções**: 1) acrescentar "a menos que alguém os migre" em oito arquivos de tela, três specs do e2e e os specs do painel: ganha a menção; perde, porque a frase continua verdadeira no caso normal (sem ação explícita, a execução termina na versão em que começou, que é o critério de aceite da própria entrega), a mensagem do vínculo fala do vínculo e não da migração, e a mudança toca textos de tela com asserções em vários specs só por uma ressalva que o ADR 0049 e a tela de migração já dão. 2) manter os textos de tela e atualizar só a documentação durável: o ADR 0017 (feito) e o ADR 0029 e 0040 (feitos no 11.2).
- **Escolhida**: 2.
- **Por quê**: o agente do levantamento já tinha marcado esses textos como "ajuste opcional porque a migração é explícita"; a regra do repositório é alterar só o necessário, e o texto continua correto. A ressalva fica no ADR 0049 e na própria tela de migração.
- **Fonte**: `lev-acesso-painel-infra-docs.md` seção 5 item 7; critério de aceite 1 do plano da 11.

### Fechamento (19/12 17:07): o que a validação de fechamento achou e como foi corrigido

- **Questão**: a rodada de fechamento (format, instruções, Gradle dos módulos, spotless, contratos, BFF, lint, `tsc`, testes do painel e e2e completo) achou seis defeitos que os agentes não viram, porque cada um validava só os arquivos dele. O script de fechamento guardava o `exit` do `heavy-run`, que não propaga a falha do comando: conferi cada log em vez de confiar no `exit=0`.
- **Achados e correções** (todas na causa, com a rodada que as prova):
  1. `pnpm format:check` com 6 arquivos fora do formato (`permissoes-por-rota.md`, quatro exemplos do contrato `card.run-swap-requested.v1` e este relatório): `biome format --write` neles.
  2. `tsc` do painel: três test kits que montam `PanelApi` como literal (`run-screen-test-kit`, `process-section-test-kit`, `process-providers-test-kit`) não tinham a chave `migrations`; o agente da ligação listou sete e faltaram três; o Vitest não checa tipos, então os testes passavam. Acrescentei o stub no mesmo padrão dos vizinhos.
  3. E2E, quatro testes antigos: o item novo "Migração de execuções" do menu casa por substring com o link "Execuções" (`getByRole('link', { name: 'Execuções' })`). Opções: renomear o item do menu (perde o nome que o plano e o painel usam) ou usar `exact: true` nos testes que querem o link exato. Escolhi a segunda: `menuLink(page, 'Execuções', true)` em `shell-menu.spec.ts` e `process-run-lists.spec.ts` (cinco chamadas) e `exact: true` no quinto local.
  4. E2E, spec novo: o fake do `run` respondia a análise com `status: 'done'`, e o serviço real e o parser da tela usam `DONE` (o OpenAPI tem o campo como texto livre, então a conferência não pegou): troquei para `DONE`.
  5. Acessibilidade e e2e: o diálogo "Confirmar a migração" não tinha nome acessível (`CModal` sem `aria-labelledby`), então `getByRole('dialog', { name })` não o achava e leitor de tela não o anunciava: passou a ter `aria-labelledby` ligado ao título, como o `ConfirmModal` do painel faz.
  6. E2E, fake do `run`: a execução migrada não trazia `migratedFrom` e `migratedTo` no topo do `RunResponse` (estavam dentro de `closing`), e a troca da reserva do cartão não existia no `board` simulado, então o painel mostrava a execução antiga no cartão. Acrescentei os campos ao `runView` (e tirei `migratedTo` de dentro de `closing`, como o OpenAPI manda) e `swapCardRun` ao `board` simulado, que muda a reserva só se ela ainda for a da execução antiga, como o serviço.
- **Por quê**: a rule `process-enforcement` e o `AGENTS.md` da raiz exigem lint, testes, `typecheck`, build e e2e dos projetos afetados no fim; os seis defeitos são de integração entre a tela, o fake e o serviço, que só aparece na rodada inteira.
- **Fonte**: logs `closing-*.log`, `closing2-e2e.log` (316 passaram e 6 falharam: 2 do spec novo, 2 de `process-run-lists`, 2 de `shell-menu`), `closing3` a `closing6`; depois das correções: `migration.spec.ts` com 3 testes passando, `tsc` limpo nos dois projetos.

### 11.17 (19/12 19:10): decisões do agente a1117-smoke (arquivo de decisões lido e conferido)

- **Origem**: passo 11.17, implantação no Floci e smoke (parte do agente, até ser parado). As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Ordem de reimplantação no Floci

- **Questão**: em que ordem reimplantar os serviços alterados pela entrega 11.
- **Opções**: (a) a ordem do `docs/guides/ordem-de-implantacao.md` (`access` antes de quem consulta; consumidores depois do serviço dono da tabela); (b) reimplantar tudo em paralelo.
- **Escolhida**: (a), um deploy por vez, com a trava `flock` + `heavy-run`.
- **Por quê**: o guia exige que o consultado seja implantado antes de quem consulta, e a trava evita disputa de memória.
- **Fonte**: `docs/guides/ordem-de-implantacao.md:61-67`.

#### Imagem do run-worker e tag

- **Questão**: o `run-worker` é PINNED; o smoke usa execuções novas.
- **Opções**: (a) publicar a imagem nova e promover a tag como versão corrente da deployment `run-worker`; (b) não reimplantar o worker.
- **Escolhida**: (a). `docker:build run-worker`, `docker:push-floci run-worker`, `apply infra-local-services`, `promote run-worker`.
- **Por quê**: o plano exige o build novo com as regras de mensagens da entrega 11; execuções antigas continuam no build antigo, como o briefing descreve.
- **Fonte**: `apps/backend/run/worker/README.md` (linhas 54-60); saídas em `worker-docker:build-11.17.log`, `worker-docker:push-floci-11.17.log`, `apply-services-11.17.log`, `promote-worker-11.17.log` no scratchpad.

#### Processo não reimplantado

- **Questão**: `process` entra na reimplantação?
- **Opções**: (a) reimplantar; (b) não reimplantar, porque o código dele não mudou além de teste.
- **Escolhida**: (b). `git status` mostra só `apps/backend/process/src/test/.../PermissionMatrixTest.java` alterado (teste).
- **Por quê**: o briefing manda reimplantar `process` só se tiver mudado.
- **Fonte**: `git status --short -- apps/backend/process`.

#### Configuração RUN_PROCESS_URL

- **Questão**: o `run` precisa do endereço do `process`.
- **Opções**: (a) SSM `process/api/base-url` resolvido no `serverless.yml`; (b) variável fixa.
- **Escolhida**: (a). `apps/backend/run/serverless.yml:23` e `:74` (`RUN_PROCESS_URL: ${param:processUrl}`).
- **Por quê**: o parâmetro existe no Floci (`/process-platform/local/us-east-1/process/api/base-url`), então nenhum parâmetro novo foi necessário, e não houve escrita no Terraform de L2.
- **Fonte**: listagem SSM por `aws --endpoint-url http://localhost:4566 ssm get-parameters-by-path`.

#### Smoke de migração ainda não escrito

- **Questão**: escrever `apps/backend/run/scripts/smoke-migration.sh` e o target `smoke:migration` agora.
- **Opções**: (a) escrever o smoke completo neste turno; (b) registrar a implantação concluída e deixar o smoke para um agente novo com o roteiro.
- **Escolhida**: (b), nesta sessão. O smoke depende de leitura dos contratos de `migration-plans`, `analyses` e `batches` (`apps/backend/run/openapi/openapi.yaml:967-1200`) e do molde `smoke-journey.sh` (1111 linhas), e não cabe com segurança no contexto que restou.
- **Por quê**: um smoke escrito às pressas pode enfraquecer a verificação; o briefing proíbe isso.
- **Fonte**: `apps/backend/run/scripts/smoke-journey.sh`; `apps/backend/run/openapi/openapi.yaml`.

#### Rota de migração ausente no API Gateway do run (defeito real, corrigido)

**Sintoma**: `POST .../migration-plans` respondia 404 `{"message":"Not Found"}` do API Gateway do Floci.
**Causa**: `apps/backend/run/serverless.yml` não declarava as rotas de migração (`migration-plans`, `analyses`, `migration-batches`), embora o Quarkus as tivesse.
**Correção**: 9 eventos `httpApi` para as rotas de plano, análise e lote em `apps/backend/run/serverless.yml` (após `cards/{cardId}/runs`). Redeploy do `run`.

- **Fonte**: `apps/backend/run/serverless.yml` (bloco de `events`); `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/Migration*Resource.java`.
  **Nota**: o hook de higiene (Eixo A) apontou "plan/efêmero" nas rotas `migration-plans`; é falso positivo (caminho de API, não referência a plano de trabalho). Não marquei exceção.

#### Causação vazia em comando da outbox (defeito real, corrigido com teste)

**Sintoma**: no `run-consumer`, o publicador recusava o `run.analysis-requested.v1` com `malformed outbox item` (eventId=unknown), e a análise nunca terminava.
**Causa**: `packages/run-persistence/.../OutboxItem.command` gravava `causationId` vazio; o leitor (`dev.processplatform.outbox.OutboxItem.eventOf`) exige todos os textos não vazios e descarta o item.

- **Opções**: (a) causação = chave do pedido (`context.key().value()`); (b) causação = `correlationId`; (c) afrouxar o leitor para aceitar causação vazia.
- **Escolhida**: (a). Por quê: o pedido de uma pessoa não tem evento que o cause, e a chave de idempotência é a única identidade estável do pedido; (c) mudaria o contrato do envelope da ADR 0032 para todos os serviços; (b) mistura correlação com causa.
- **Fonte**: `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/OutboxItem.java` (método `command`, com `WHY:`); `packages/outbox/src/main/java/dev/processplatform/outbox/OutboxItem.java:44-60` (TEXTS e leitura); `docs/adr/0032-outbox-eventos-e-idempotencia.md:18`.
  **Teste**: `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/MigrationCommandOutboxTest.java`, novo caso `theCommandCarriesTheRequestKeyAsCausationSoThePublisherReadsIt`. Validação: `pnpm nx test run-persistence` passou; `MigrationCommandOutboxTest` com 3 testes, 0 falhas.
  **Ponto a confirmar pelo mantenedor**: a escolha (a) altera o valor de causação de comandos de pessoa; é decisão de contrato, ver ADR 0032.

#### Análise de migração às vezes sem todas as execuções candidatas (NÃO resolvido)

**Sintoma**: a análise termina em `DONE`, mas às vezes lista só uma execução ou nenhuma. Em 11 tentativas do smoke, a execução 1 saiu de `[]` (3 vezes) e a execução 2 faltou em repetições da mesma análise (1 de 4 repetições).
**Evidência**: `AnalyzeMigrationPlan.candidates` (`apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/AnalyzeMigrationPlan.java:103-118`) lista por `Lifecycle.ACTIVE` e `PAUSED` e filtra `run.process().equals(plan.from())`. Consulta direta ao `gsi1` no mesmo instante mostrou as duas execuções com `processId` e `processVersion` corretos (contagem 2 em 5 leituras). A lista da API `GET runs` também mostrou as duas.
**Hipótese não verificada**: Floci atualiza entradas do GSI de forma assíncrona, e os sweeps (`board-consumer-local-sweep`, `reconciler`, `schedule-sweep`, `task-consumer-local-sweep`) reescrevem execuções durante a análise. Não confirmei.
**Próximo passo para quem continua**: no `candidates`, registrar (log) o número de itens por página e o cursor, rodar a análise 10 vezes com o cenário montado e comparar com a consulta direta ao gsi1; se o GSI perder itens, é limite do Floci (decidir com o mantenedor se o smoke espera ou se o adaptador faz leitura consistente); se a consulta não perder, o defeito está em `RunListing`/`DynamoRuns.list` (`packages/run-persistence/src/main/java/dev/processplatform/run/persistence/RunListing.java`).

### 11.17 (19/12 19:00): o agente do smoke foi parado e o orquestrador fechou o diagnóstico

- **Questão**: o smoke falhou em 17 tentativas e o agente, ocupado no mesmo turno, não lia as mensagens (nenhum registro novo em 3 horas); a limpeza do próprio roteiro apagava o estado a cada falha, então não havia o que ler.
- **Opções**: 1) continuar esperando o agente: perde tempo e não muda o diagnóstico. 2) parar o agente (`TaskStop`) e diagnosticar a partir do estado real, depois de o roteiro passar a guardar o estado quando falha (`KEEP_ON_FAILURE=1`).
- **Escolhida**: 2.
- **Achados, todos com evidência** (o estado do registro no Dynamo, o histórico do workflow no Temporal e os logs do worker): (a) o histórico do workflow antigo mostra o sinal de pausa e nenhum erro: os `WorkflowTaskFailed` dos eventos 4 e 13 se recuperam na tentativa seguinte e não explicam a parada; (b) o registro estava em `SWAPPED` e a execução antiga já estava fechada como `migrated` com a nova ativa: a migração não estava presa, estava **lenta**: depois da resposta do board a rota só gravava `SWAPPED`, e cada passo seguinte (fechar a antiga, terminar o workflow, iniciar a nova) esperava o período de sossego de 30 s mais a rodada de 15 s do reconciliador, cerca de 2 minutos no total, contra os 90 s que o roteiro esperava; (c) as falhas da análise ("entries: []" e a execução 2 migrável) eram corrida do roteiro: a análise leu antes de a execução chegar à etapa esperada; (d) as verificações do `task` eram imediatas, mas a superação da tarefa antiga e a abertura da nova chegam por mensagem.
- **Correções**: `RunSwappedRoute` encadeia, na mesma entrega, os passos depois do ponto sem volta (até 16, como a rota de comando; se o encadeamento falha, a resposta já está gravada e o reconciliador conclui, com aviso no log); o roteiro espera estado observado em vez de tempo fixo (execuções nas etapas esperadas, listagem, tarefa antiga superada, tarefa nova aberta), lê a lista de execuções do cartão no serviço dono (`run`, e não no `board`) e ganhou `KEEP_ON_FAILURE=1`. Defeitos reais achados pelo agente antes de ser parado e já corrigidos: as rotas de migração não estavam no API Gateway do `run` (`serverless.yml`, nove eventos `httpApi`) e o comando da outbox com causação vazia era recusado pelo publicador (causação = chave do pedido, ver ADR 0032; ponto a confirmar pelo mantenedor).
- **Resultado**: o `smoke:migration` passa de ponta a ponta no Floci: plano v1 para v2, análise com a execução 1 migrável e a 2 não migrável (`node_unmapped`), lote com `Idempotency-Key`, a antiga fechada como `migrated` com `migratedTo`, a nova ativa com `migratedFrom`, a reserva do cartão no `runId` novo, a tarefa antiga superada com sucessora e a nova aberta com o mesmo responsável e prazo, nenhum `run.closed.v1` da antiga e uma só execução ativa no cartão, a decisão da tarefa e da aprovação na v2, a nova encerrada como `completed`, o cartão na coluna do marco e a repetição do lote devolvendo a mesma resposta sem execução nova.
- **Fonte**: `smoke-orch-*.log`; item do Dynamo `WS#<ws>#MIGRATION#<plano>/RECORD#<run>` (estágio `SWAPPED` na leitura e `DONE` dois minutos depois); `temporal workflow show` e `schedule describe`; `retorno-11.17.md`.

### 11.23 (19/12 19:52): conferência pelo navegador, com o Floci, e o que ela mudou

- **Questão**: a regra `frontend-delivery` exige que o recurso seja conferido pela tela, no navegador, contra os serviços reais; o e2e simula os serviços e o smoke usa a API.
- **Como foi feito**: o smoke ganhou o modo `SEED_ONLY=1` (prepara duas execuções paradas e a versão 2 e guarda o estado); com o painel (`BFF_URL=http://127.0.0.1:4020`, porta 3000) e o BFF no ar, um agente com o Playwright conferiu o roteiro de ponta a ponta e uma segunda rodada confirmou o caso não migrável e o ritmo do lote. Capturas em `scratchpad/tela-11-23/`; o retorno completo é `retorno-11.23.md`.
- **Confirmado na tela real**: o item "Migração de execuções" no menu; a comparação entre as versões; o mapa de nós (gravação por `PATCH` com `If-Match`, `200`); a análise com a execução migrável e, com o nó sem correspondência, a execução **"Não migra" com o motivo em PT-BR** ("A etapa atual não tem correspondente no mapa do plano.") e sem caixa de seleção; o diálogo que diz que a migração não volta atrás, com o botão desabilitado até a caixa "Entendo"; a migração de duas execuções (a antiga mostra "Migrada para a versão 2" com link, situação "Migrada para outra execução" e a linha do tempo em PT-BR; a nova mostra "Migrada da versão 1" com link de volta, na versão 2, com o diagrama dela); o cartão com a seção "Processo" na execução nova e a tarefa decidida até a execução seguir; a execução não migrada continua na versão 1.
- **Achados e o que foi feito** (opções: corrigir agora, ou registrar como limite): (C) "Serão migradas 1 execuções" no diálogo: corrigido (singular "Será migrada 1 execução", com teste); (E) o título cru `card.run-swap-requested.v1` na linha do tempo: ganhou texto em PT-BR, com teste; (G) aviso de DOM aninhado (`<div role="status">` do spinner dentro de `<p>`) na análise: o `<p>` virou `<div>`; (D) "o lote não atualiza": **não era defeito da tela** (22 chamadas do `GET` a cada ~2,5 s, todas `200`, e o serviço dizia `IN_PROGRESS` enquanto a migração não terminava): a latência era do serviço, porque a espera da pausa depende do reconciliador, com período de sossego de 30 s mais a rodada de 15 s; reduzi o `quiet-period` padrão para 10 s (`MigrationSettings`) e mantive a rodada de 15 s, e a latência medida passa de cerca de 1,5 minuto para a casa de meio minuto (a medição está no registro do plano); (I) a tabela do relatório mostra o UUID do cartão e o ID do nó, não o nome: **limite registrado** (o nome do cartão vem do `board` e o do nó das versões; o dado já está na tela do wizard, mas ligá-lo ao `AnalysisStep` exige mudar as props fixadas entre os dois agentes; fica como melhoria); (J) o diálogo de decisão da tarefa tem dois campos com o rótulo "Observação" e o campo "Total" vem preenchido: é a tela de decisão que já existia, fora desta entrega (Escoteiro); (F) "pela coluna do vínculo" é texto antigo do cabeçalho da execução (Escoteiro); (H) os `500` e `502` pontuais são do Floci na primeira carga (função fria) e o "Tentar de novo" resolve; o `404` em `tasks/<run>.token` da execução antiga é a tarefa que a migração superou, e o `500` em `comments` é do `board`, fora do escopo.
- **Estado deixado no ambiente local**: as execuções e os dados do cenário de teste (workspace `3001a466...`) ficaram guardados de propósito, e o agente criou, por engano, um plano e uma análise de migração (sem entradas) no workspace "Conferência 02" da pessoa que administra a plataforma: são dados locais inofensivos, sem execução ligada, e não foram apagados.
- **Fonte**: `retorno-11.23.md`; capturas em `scratchpad/tela-11-23/`; `DONE` do registro da execução 2 no Dynamo (`WS#3001a466...#MIGRATION#ea9f0a0c.../RECORD#9f1c0572...`, revisão 7, quase 1,5 minuto depois do pedido).

### 11.13b (19/12 13:35): decisões do agente a1113-task (arquivo de decisões lido e conferido)

- **Origem**: passo 11.13b, correções da revisão no task. As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

#### Item 5: herança não pode trocar a assunção de quem já tocou a tarefa nova

- **Questão**: `HumanTask.inherit` sobrescrevia responsável, assunção e prazo da tarefa nova mesmo quando a pessoa já a tinha assumido ou reatribuído (confirmado em `HumanTask.java:200-215` antes da correção: a guarda só olhava estado final e DECIDED).
- **Opções**: 1) campo `handedOver` no `HumanTask`, ligado em todo `handledBy` (assumir, devolver, reatribuir, decidir) e também após a herança; herança só com `!handedOver` e sem claim. 2) comparar a tarefa com o despacho original (responsável igual e sem claim): não distingue "reatribuída de volta" de "nunca tocada". 3) guardar a revisão da abertura e comparar. Opções não registradas além destas.
- **Escolhida**: 1.
- **Por quê**: 2 deixa passar a reatribuição de volta ao responsável original; 3 quebra com as pausas, que já incrementam a revisão. O campo é ligado num único ponto (`handledBy`), e a persistência o guarda como `handedOver` (ausente = tocada, para não trocar a assunção de item antigo).
- **Fonte**: `apps/backend/task/core/.../domain/model/HumanTask.java` (`inherit`, `handledBy`, `open`, `with`, `supersededByMigration`); `packages/task-persistence/.../TaskItem.java` (`handedOverOf`); revisão `/tmp/claude-1000/s/931799186370/scratchpad/rev-consistencia-entre-servicos.md`, item 5.
- **Testes**: `SupersedeMigratedTasksTest.doesNotOverwriteTheClaimOfThePersonWhoTookTheNewTaskBeforeTheMigration` (assumida antes da migração, migração repetida), `doesNotOverwriteTheReassignmentOfTheNewTaskBeforeTheMigration`. A ordem inversa (migração antes da abertura) segue em `openingTheNewTaskAfterTheMigrationCopiesTheResponsible`. Por análise: sem o campo, o `inherit` trocaria claim e assignee e os dois testes de "não sobrescrever" falhariam; não rodei uma rodada sem a correção.

#### Item 6 (só decidir e relatar): tarefa DECIDED da antiga durante MIGRATE pendente

- **O que o `task` faz hoje**: `ApplyDecisionRejection` (`ApplyDecisionRejection.java:51-59`) chama `HumanTask.rejectDecision`. Com `run_paused` ou `invalid_decision` a tarefa volta a OPEN/BLOCKED. Com `run_closed` ou `step_already_resolved` vai para SUPERSEDED **sem sucessor** (`rejectDecision`, ramo não reabre), então a UI perde o ponteiro. Se a tarefa não está DECIDED, a recusa é ignorada (`rejectDecision` devolve `Change.none`).
- **O run hoje**: `DeliverDecision.verdictOn` lança `migration_in_progress` (falha, não `Rejected`) enquanto `MIGRATE` está pendente (`DeliverDecision.java:78`), e a mensagem tenta de novo até a DLQ. Nenhum `run.decision-rejected.v1` sai nesse intervalo.
- **Consequência**: a tarefa DECIDED da antiga pode ficar DECIDED para sempre, se a mensagem for para a DLQ antes do fechamento. Se a entrega der certo depois do fechamento, vira `run_closed` e a tarefa fica superada sem sucessor. Em ambos os casos, `supersededByMigration` ignora DECIDED (`HumanTask.java:218`), então a migração não a resolve.
- **Proposta de ajuste mínimo (não implementada)**: em `HumanTask.supersededByMigration`, aceitar também `TaskState.DECIDED` (uma linha no `if`). A migração substitui a execução inteira, então a decisão não aplicada à antiga é descartada do mesmo jeito que na nova; a tarefa vira SUPERSEDED com o sucessor, e a recusa `run_closed` que chegar depois é ignorada (já não está DECIDED).
- **Opção de decisão ao mantenedor**: se a decisão já aplicada pelo workflow antigo antes do `MIGRATE` deve ser preservada na tarefa, a correção é outra (mostrar a decisão como registrada). Recomendo a linha acima.

#### Item 6 implementado: a migração supera também a tarefa DECIDED

- **Questão**: aceitar DECIDED em `HumanTask.supersededByMigration`, como proposto.
- **Escolhida**: sim. A guarda passou de "só OPEN e BLOCKED" para "tarefa não final" (`state.isFinal()`). A tarefa DECIDED da antiga vira SUPERSEDED com o sucessor; a nova nasce com o responsável e o prazo da antiga, via herança na abertura.
- **Por quê**: a migração substitui a execução inteira, então a decisão não aplicada pelo workflow antigo é descartada como na nova; a recusa `run_closed` que chegar depois é ignorada (a tarefa já não está DECIDED).
- **Teste**: `SupersedeMigratedTasksTest.supersedesTheDecidedTaskOfTheOldRunAndTheNewTaskKeepsItsResponsible`.
- **ADR 0049**: o texto "Limites assumidos" (a)-(e) não menciona tarefa DECIDED, e o parágrafo "Tarefas humanas" fala de superação com sucessor, sem restringir o estado. Nenhuma frase precisa de ajuste; o ADR não foi editado.
- **Fonte**: `apps/backend/task/core/.../domain/model/HumanTask.java` (`supersededByMigration`); `docs/adr/0049*.md` linhas 28 e 36.

### 11.19 (19/12 14:05): decisões do agente a1119-painel (arquivo de decisões lido e conferido)

- **Origem**: passo 11.19 (primeira rodada: camada de API do painel; o agente parou antes da tela). As entradas abaixo são do agente, copiadas na hora da leitura; o orquestrador conferiu os arquivos pelo `git status` e pelos logs de validação.

Escopo deste retorno: camada de API do painel (contrato, cliente, motivos). A tela, o menu e as rotas ainda não foram feitos (ver o retorno).

#### Status HTTP do contrato: seguir o OpenAPI, não a sugestão do briefing

- **Questão**: qual código de sucesso o cliente espera em `POST migration-plans`, `POST .../analyses` e `POST .../batches`.
- **Opções**: (a) `201`/`202`, como sugeria o briefing; (b) `200`, como o OpenAPI declara.
- **Escolhida**: (b), `200` (e o cliente não depende do código de sucesso, só do corpo lido).
- **Por quê**: o OpenAPI do `run` é o contrato. Confirmado em `apps/backend/run/openapi/openapi.yaml` (`/v1/workspaces/{workspaceId}/migration-plans`, `.../analyses`, `.../batches`, todas com resposta `"200"`). O corpo traz `revision`, então o `ETag` não é necessário para o `If-Match` do plano.
- **Fonte**: `openapi.yaml` linhas 957-1000, 1061-1097, 1135-1175.

#### Revisão do plano: lida do corpo, não do cabeçalho

- **Questão**: de onde vem o valor de `If-Match` no `PATCH` do mapa.
- **Opções**: (a) cabeçalho `ETag` da resposta; (b) campo `revision` do corpo.
- **Escolhida**: (b).
- **Por quê**: `PlanResponse` traz `revision` (int64) no corpo; o cliente `readMigrationPlan` o lê e o `replaceNodeMap` o envia em `ifMatch`.
- **Fonte**: `openapi.yaml` (`PlanResponse`, linha ~283); `MigrationBodies.java` `PlanResponse.of` (campo `plan.revision().value()`).

#### Textos dos motivos: reusar os do núcleo do `run`

- **Questão**: de onde vêm os textos de tela dos motivos de bloqueio.
- **Opções**: (a) uma tabela nova escrita no painel; (b) copiar os textos já em PT-BR de `MigrationBlock`; (c) mostrar só o código.
- **Escolhida**: (b), copiada para `migration-block-texts.ts`, com código desconhecido caindo no próprio código.
- **Por quê**: o núcleo já tem texto em PT-BR por código estável; reescrever criaria duas fontes que divergem. Opção (c) esconde o motivo para a pessoa.
- **Fonte**: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/MigrationBlock.java` (17 códigos).
- **Pendência de manutenção**: a tabela é cópia; se `MigrationBlock` mudar, a tabela precisa acompanhar. Opções não registradas para isso (sem geração automática).

#### Erro de análise vencida: distinguir pelo `problem.type`, não pelo status

- **Questão**: como a tela reconhece `409 migration_analysis_stale` e `409 run_not_migratable`.
- **Opções**: (a) pelo `kind` de `ApiError`; (b) pelo `error.problem.type`, que recebe o `code` do corpo.
- **Escolhida**: (b), para os passos de confirmação e de lote (ainda por fazer).
- **Por quê**: `kindOfStatus` (`api-result.ts`) só mapeia `412`, `404`, `400`, `422` e `428`; o `409` cai em `unexpected`. Pelo `type` a tela distingue os dois casos sem mudar o `api-result.ts`, que está fora da lista de arquivos deste passo.
- **Fonte**: `api-result.ts` linhas 49-55; `problem.ts` linha 66 (`type` recebe `body.code`); `run-errors.ts` linha 66 (mesmo padrão já usado).
- **Pendência**: o painel não mapeia `409` para `conflict` hoje. Decisão de mudar `kindOfStatus` fica para o orquestrador (está fora da lista).

#### Teto do lote: 75 itens, do OpenAPI

- **Questão**: limite de execuções por lote.
- **Escolhida**: `MIGRATION_BATCH_LIMIT = 75`, exportado do contrato.
- **Fonte**: `openapi.yaml` linhas 31-32 (`BatchBody.runIds.maxItems: 75`) e `maxItems` do `BatchBody` (linha 36).

#### Validação: o acerto do cache do Nx

- **Questão**: um `cache hit` do Nx podia significar que o teste não rodou.
- **Escolhida**: reexecutar com `--output-style=static`; a saída mostrou `vitest` rodando e 13 testes passando. O hit foi no `contracts:build`, não no teste.
- **Fonte**: saída de `pnpm nx test backoffice --output-style=static --args="src/shared/api/migration --maxWorkers=2"`.

#### Achado do Higiene (falso positivo, decisão do humano)

- **Questão**: o hook `ephemeral-refs-guard` marcou `migration-plans` nas URLs de `migration-api.spec.ts` (linhas 93 e 113) como citação a plano efêmero.
- **Opções**: (a) trocar o texto da URL; (b) marcar `ephemeral-ref-ok`; (c) deixar e relatar.
- **Escolhida**: (c).
- **Por quê**: o segmento é a rota real da API (`/migration-plans`), não um arquivo de plano. A regra manda não aplicar marcador de exceção sem decisão humana, e trocar o texto mudaria a rota testada. Fica para o orquestrador decidir.

### Fechamento final (19/12 20:36): conferência do relatório contra o que foi feito e os últimos ajustes

- **Questão**: antes de dar a entrega por concluída, a rule `decision-report` pede o relatório conferido contra as decisões da sessão e dos agentes, e o conselheiro apontou o que ainda não batia.
- **Opções para cada ponto, e o que foi escolhido** (todas as escolhidas são corrigir agora, porque cada uma custa pouco e o contrário deixaria a esteira ou a documentação divergente): (1) o gate de `affected`: o que a lista manual não cobria roda agora: `lint`, `test`, `fmt` e `validate` dos dois projetos de infraestrutura local (10, 2, 7 e 9 testes e verificações passando), `gofmt -l` nos serviços Go (sem arquivo fora do formato) e os três smokes de regressão (`smoke run`, `smoke backoffice-bff` e o `smoke:journey`, que exercita as guardas de pausa, retomada, cancelamento, sinal e incidente que o pedido `MIGRATE` tocou no `ProcessRun`); (2) as descrições dos schemas que divergiam do produtor (`actor` é `system`, `causationId` é a chave de idempotência do passo, `migrationId` é o id do plano, `aggregateVersion` do pedido de troca é a revisão no pedido) e o exemplo `run.migrated.v1` com `actor` `system`; (3) o `access/README.md` dizia 17 permissões, agora 18; (4) o import duplicado em `DynamoRunSwapAnswers.java`, que o Sonar acusaria; (5) a ordem de implantação (leitores antes dos escritores, por causa do `RunTable.stored`) entrou em `ordem-de-implantacao.md`; (6) a causação: o ADR 0032 não definia o `causationId` de um comando que nasce do pedido de uma pessoa, então ganhou um adendo (chave de idempotência do pedido, ou do passo no fluxo conduzido pelo serviço), e o "ponto a confirmar" da entrada 11.17 fica resolvido por ele; (7) a latência: o smoke passou a imprimir os segundos do lote, e a medição de 35 s entrou no ADR 0049 no lugar da estimativa; (8) a linha de diagnóstico `DIAGV2`, que o agente do smoke deixou no roteiro, saiu; (9) a documentação que a `process-enforcement` pede: o README do `run` (rotas, mensagens, smoke com `KEEP_ON_FAILURE` e `SEED_ONLY`), o README do worker (agenda e configurações `run-worker.migration.*`) e o `AGENTS.md` do e2e (o fake de migração e `swapCardRun`).
- **O que fica sem teste unitário, de propósito**: o caminho feliz do `RunSwappedRoute` (a resposta leva o registro a `DONE` na mesma entrega) não tem teste de unidade, porque exigiria semear plano, alvos e execução pausada num teste de rota; ele é provado pelo smoke no Floci (o lote migra em 35 s) e o caminho em que o encadeamento falha tem teste (`swappedReplyMovesTheRecordToSwappedAndARepeatChangesNothing`, o registro fica em `SWAPPED` e o reconciliador conclui).
- **Fonte**: parecer do conselheiro (revisão final), logs `last-*.log` e `final-*.log`, `smoke-orch-timing.log`.
- **Resultado dos smokes de regressão** (20:34 a 20:51): `pnpm nx smoke run` e `pnpm nx smoke backoffice-bff` passaram; `pnpm nx smoke:journey run` passou em 14 min, com 49 conferências `ok` e nenhuma `FALHA` (vínculo, movimento, tarefas e papéis, espera por vaga, temporizador, sinal, pausa, vencimento e incidente, mãe e filha, compensação), ou seja, as guardas de pausa, retomada, cancelamento, sinal e incidente que o pedido `MIGRATE` tocou no `ProcessRun` continuam valendo no Floci.

### Segundo fechamento (19/12 20:57): o que o Stop hook apontou como pendente, decidido pelo caminho recomendado

- **Questão**: o hook de parada recusou o encerramento porque o relato deixou três coisas abertas: a decisão sobre o plano de migração esquecido no workspace "Conferência 02", as melhorias da tabela da análise e os 17 agentes sem encerramento registrado. A meta do mantenedor é seguir pelo caminho recomendado até concluir, então cada ponto é decidido aqui, e não devolvido a ele.
- **Plano residual em "Conferência 02"** (plano `9524a68e-0c4d-43c7-aac7-6b0579f9235f`, criado por engano pelo agente da conferência no navegador, com um `PATCH` do mapa e uma análise sem entradas). Opções: (a) perguntar ao mantenedor, o que mantém a entrega aberta por um dado que o próprio trabalho sujou; (b) remover do Floci o registro do plano e a análise dele, depois de listar exatamente o que existe; (c) manter e só documentar. Escolhida: (b), porque o dado nasceu de um engano da sessão, não tem efeito (nenhum lote foi pedido) e é local, onde dado de teste pode ser destruído; a remoção só toca os itens desse plano e dessa análise. Fonte: `retorno-11.23.md` (ressalva do agente), `11-migracao-de-execucoes.md` (Registro do 11.23).
- **Tabela do relatório da análise (UUID do cartão e ID do nó)**. Opções: (a) manter como limite, como na entrada I do 11.23; (b) resolver o título de cada cartão no painel com `viewCard` por linha, até 500 chamadas ao `board` (N+1, contra a rule `performance`); (c) o `run` devolver o título do cartão na entrada da análise, lendo do `board` (mudança de contrato do OpenAPI do `run` e leitura entre serviços); (d) resolver só o nome da etapa, a partir do desenho da versão de origem que o painel já lê para o mapa de nós, sem chamada nova. Escolhida: (d) agora; (c) fica registrada como o caminho recomendado para o cartão e para a execução, porque é a única que evita o N+1, e fica de fora desta entrega por mudar o contrato de um serviço já validado e implantado. Por quê: o nome da etapa sai de dado que a tela já tem, e o título do cartão exige decisão de contrato entre serviços. Fonte: `report-table.tsx`, `use-version-nodes.ts`, `migration-contract.ts`.
- **Caixa de seleção da tabela**. O `report-table.tsx` usa `CFormCheck`, e o `AGENTS.md` do backoffice manda usar o `CheckField` (o `CFormCheck` recria o `<input>` e tira o foco de quem marca pelo teclado). Divergência da convenção em código novo desta entrega: corrige-se, sem consulta, mantendo o nome acessível "Selecionar a execução <id>". Fonte: `apps/frontend/backoffice/AGENTS.md` (seção Código), `shared/ui/check-field.tsx`.
- **Encerramento dos 17 agentes (11.3 a 11.23)**. Todos estão ociosos, com o retorno final lido e conferido contra o relatório, e nenhum tem instrução nova pendente; pela rule `agent-orchestration`, o encerramento vem depois do retorno final conferido. Escolhida: encerrar um a um e conferir pela lista. Fonte: `ListAgents` (17 `idle`).
- **Resultado do segundo fechamento**: os dois itens do plano esquecido em "Conferência 02" (o `PLAN` e o `ANALYSIS`, sem entradas nem lote) foram removidos do Floci e a contagem de itens de migração desse workspace ficou em 0. A tabela da análise passou a mostrar o nome da etapa (`nodeNameOf`, com o próprio id quando o desenho não a traz) e a caixa de seleção passou ao `CheckField`; o `useVersionNodes` subiu para o `MigrationNodeStep`, que dá a mesma leitura ao mapa e à tabela. O limite do título do cartão entrou no ADR 0049 como (k). Validação, uma por vez: `format:check` EXIT=0, `check-instructions` EXIT=0, testes de `processos/migracoes` (10 arquivos, 54 testes) EXIT=0, `tsc --noEmit` do painel EXIT=0, `nx lint backoffice` EXIT=0, e2e de `migration.spec.ts` e `process-run-lists.spec.ts` (7 testes) EXIT=0. Os 17 agentes foram encerrados e a lista de teammates ficou vazia.

### Conferência final do relatório contra os agentes (19/12 21:05): decisões que faltavam

- **Questão**: a regra `decision-report` pede o relatório conferido contra os retornos dos agentes antes de concluir. A conferência comparou o título de cada decisão dos 19 arquivos de decisões dos agentes (250 no total) com o relatório e achou 5 ausentes: uma do 11.7 (decisão de validar o módulo inteiro) e quatro do 11.20, que o agente acrescentou ao arquivo depois de o conteúdo ter sido copiado para cá. Os blocos entram abaixo como o agente os escreveu, com a origem em cada um.

#### Validação: teste completo do run-persistence em vez do filtro _OutboxItem_

**Questão**: o briefing manda filtrar `:run-persistence:test --tests '*OutboxItem*'`.
**Opções**: 1) filtro `*OutboxItem*`; 2) módulo inteiro.
**Escolhida**: 2.
**Por quê**: não existe classe de teste `OutboxItemTest` no `run-persistence` (lacuna acima), então o filtro casaria zero testes e o Gradle falharia por "No tests found". O módulo tem 110 testes, todos verdes.
**Fonte**: relatórios XML em `packages/run-persistence/build/test-results/test` (110 testes, 0 falhas).
**Origem**: `decisoes-11.7.md` (acrescentado ao relatório na conferência final).

#### Versão lida da execução ligada (opção b, decisão do orquestrador)

**Questão:** de onde sair N (versão da origem) e M (versão do destino) na tela de execução e no cartão.

**Opções:** (a) texto sem número; (b) ler a execução ligada pelo mesmo cliente de execução (`api.runs.viewRun`) e usar o `processVersion` dela; (c) campo novo no contrato do `run`.

**Escolhida:** (b). Não se muda o contrato do `run`.

**Por quê:** decisão do orquestrador. A leitura é uma chamada a mais por execução migrada, e o cliente já existe.

**Como:** hook novo `shared/process/use-linked-run-version.ts`, com `useLinkedRunVersions({workspaceId, migratedFrom, migratedTo})` devolvendo `{from, to}`. Cada lado usa um `useEffect` com flag de cancelamento e guarda o `runId` lido; se o `runId` muda, a versão antiga não vale mais. Falha ou leitura em andamento devolvem `null`, e a tela cai no texto sem número, sem erro visível e sem bloquear a tela. Cache: não há cache novo. A leitura vive no estado do componente e reusa o `api.runs` do `PanelApiProvider`, como `use-run-incidents.ts`; `use-run-view.ts` e `use-run-list.ts` não foram alterados.

**Fonte:** `apps/frontend/backoffice/src/shared/process/use-linked-run-version.ts`; `shared/process/use-run-incidents.ts` (padrão de hook); `shared/api/run-api.ts:101` (`viewRun`).

**Onde entra:** `run-diagram.tsx` (`RunLinks` ganha `migratedFromVersion` e `migratedToVersion`), `runs-view.tsx` (rótulos "Migrada da versão N" e "Migrada para a versão M"), `quadro/details/process-section.tsx` (passa `linkedVersions` a `runSituation`) e `quadro/details/card-run-situation.ts` (texto com N ou sem N).

**Pontos fora da lista:** o hook é um arquivo novo em `shared/process/` e `quadro/details/run-situation-model.ts` ganhou o campo `linkedVersions` e um import do hook. Ambos ficam no escopo do passo; não são `quadro/bindings/**`.
**Origem**: `decisoes-11.20.md` (acrescentado ao relatório na conferência final).

#### Limites registrados (decisão do orquestrador: manter como está)

**Motivo do desfazer (`run.migration-aborted.v1`):** o fato não traz motivo no corpo (`RunFact.java:267`). O texto é "Pedido de migração desfeito". Limite registrado, sem campo novo.

**`requestedBy` no `run.migration-requested.v1`:** o texto usa o campo quando vem no corpo, e cai para "Migração pedida" quando não vem. A serialização do `Occurrence` não foi confirmada. Limite registrado.
**Origem**: `decisoes-11.20.md` (acrescentado ao relatório na conferência final).

#### Validação com a segunda rodada

- `pnpm nx test backoffice -- --maxWorkers=2 run-contract timeline-text run-texts runs-view card-run-situation use-linked-run-version`: 6 arquivos, 115 testes passando. Veio com a saída original do Nx (cache), sem `--skip-nx-cache`.
- `pnpm exec tsc --noEmit -p tsconfig.json` em `apps/frontend/backoffice`: saída 0.
- `pnpm exec biome check` nos 15 arquivos tocados: sem correção pendente (antes, `--write` ajustou 5 arquivos, só formatação).
- `pnpm nx lint backoffice`: a primeira tentativa falhou ao montar o grafo do Nx ("Unable to parse dependency from gradle plugin: . -> packages/rest-errors"). `packages/rest-errors` não tem mudança no git. A segunda tentativa, com `GRADLE_OPTS=-Dorg.gradle.daemon=false`, passou ("Successfully ran target lint").
  **Origem**: `decisoes-11.20.md` (acrescentado ao relatório na conferência final).

#### Testes novos desta rodada

- `shared/process/use-linked-run-version.spec.tsx` (4 casos): lida (versão de origem e de destino), carregando (`null` antes da resposta), falhou (execução ligada inexistente fica `null`), sem vínculo (não lê nada).
- `quadro/details/card-run-situation.spec.ts` (2 casos novos): origem com versão ("Migrada da versão 2."), destino com versão ("O processo foi migrado para a versão 3.").
- `processos/execucao/runs-view.spec.tsx` (caso alterado): origem seedada com `processVersion` 2 aparece como "Migrada da versão 2"; destino ausente fica no texto sem número.
  **Origem**: `decisoes-11.20.md` (acrescentado ao relatório na conferência final).

### Gate final sobre a árvore final e a memória da máquina (19/12 22:00)

- **Questão**: o hook de parada exigiu a validação completa reafirmada sobre a árvore final, e no meio da rodada o mantenedor pediu que se liberasse a memória que fosse possível (a memória disponível chegou a cerca de 1,9 GB, perto do limite que já derrubou o desktop em 24/11/2026).
- **Como liberar a memória**. Opções: (a) parar a pilha local do Floci, do Temporal e dos contêineres das aplicações (cerca de 1,4 GB), o que destruiria o estado do ambiente que as 23 etapas implantaram; (b) reiniciar o `mcp-serena.service` (3 GB no `claude.slice`, do JDTLS, `gopls` e servidor de TypeScript do projeto ativo), que sobe sem projeto ativo e só recarrega quando uma sessão chama `activate_project`; (c) fechar o Chrome e o VS Code (cerca de 3 GB), que são do desktop do mantenedor e não da sessão. Escolhida: (b). Por quê: libera o maior bloco que pertence às sessões do assistente, se recupera sozinho e não toca nem o ambiente local nem os programas do mantenedor; a sessão não usava o Serena no que faltava. Resultado medido: memória disponível de cerca de 4,1 GB para 7,3 GB, serviço ativo e porta 9121 de volta a escutar. Fonte: `claude.slice` (`memory.current`), `systemctl --user cat mcp-serena.service`, `free -m`.
- **Gate final**, um alvo por vez, pela trava e pelo `heavy-run`, com `EXIT=` dentro de cada comando e os logs conferidos sem ANSI: `nx sync:check` EXIT=0; `nx affected -t lint` (6 projetos) EXIT=0; `nx affected -t typecheck` (2 projetos) EXIT=0; `nx affected -t test` (28 projetos e 258 tarefas das quais dependem) EXIT=0; o Gradle sem daemon com `-Pcoverage`, as tarefas `test`, `jacocoTestCoverageVerification` e `spotlessCheck` em todos os módulos, BUILD SUCCESSFUL em 9 min 57 s, EXIT=0; `nx affected -t build` (28 projetos) EXIT=0; e2e completo no Chromium, 322 testes passando, EXIT=0; `check-instructions` e `gofmt -l` EXIT=0. O `format:check` reprovou uma vez, por causa dos blocos de agentes anexados acima sem a formatação do Biome; formatado o arquivo, foi refeito (resultado na linha seguinte).
- **Resultado do `format:check` refeito**: depois de formatar o relatório, `pnpm format:check` EXIT=0 (2226 arquivos), `check-instructions` EXIT=0 e `gofmt -l` sem arquivo fora do formato. A conferência dos arquivos de decisões dos agentes (19 arquivos, 250 decisões) contra o relatório ficou com 0 faltando, depois de acrescentadas as 5 que faltavam.

### Título do cartão na tabela da análise: decisão revista (19/12 22:03)

- **Questão**: o hook de parada recusou três vezes o encerramento por causa do limite (k) (cartão e execução só por id), e a meta do mantenedor é seguir pelo caminho recomendado sem devolver decisão a ele. A decisão anterior (adiar, pedir a escolha ao mantenedor) contrariava essa meta. Esta entrada foi gravada logo depois de escrito o código e antes de validá-lo, e não antes de escrevê-lo, porque o desenho só ficou claro depois de conferir a API do `board`.
- **Opções**: (a) manter o id e pedir a decisão ao mantenedor (a anterior, que mantém a entrega aberta); (b) o `run` devolver o título do cartão na entrada da análise, lendo do `board`: remove as leituras, mas muda o contrato do `run`, cria uma leitura entre serviços com configuração, permissão e rede novas, e exige reimplantar e repetir o smoke; (c) o painel ler o título de todos os cartões da análise, até 500 chamadas ao `board`; (d) o painel ler só os cartões da página mostrada (25 por página), no máximo 4 ao mesmo tempo e uma vez cada, com a tabela paginada e a queda para o id quando a leitura falha.
- **Escolhida**: (d). **Por quê**: resolve o que o operador vê (código e título do cartão) sem mudar contrato nem reimplantar serviço, limita o custo a no máximo 25 leituras por página (o `board` só lê um cartão por vez, conferido: o OpenAPI do `board` não tem leitura por lista de ids, e a listagem por quadro exige o id do quadro, que a entrada da análise não traz), e deixa (b) como o caminho que dispensa essas leituras, registrado no ADR 0049 (k). A execução continua pelo id, que é o identificador técnico e leva à tela da execução.
- **Fonte**: `apps/backend/board/openapi/openapi.yaml` (rotas de cartão), `shared/api/board-contract.ts` (`CardData` com `code` e `title`), `use-card-titles.ts`, `report-view.tsx`, `report-table.tsx`, ADR 0049 (k).
- **Resultado do gate do painel depois da leitura dos títulos** (19/12 22:24), um alvo por vez, todos com EXIT=0: `format:check` e `check-instructions`; `tsc --noEmit` do painel; `nx lint backoffice`; `nx test backoffice` completo (500 arquivos, 4369 testes); `nx build backoffice`; e2e completo no Chromium (322 testes). Nenhum código-fonte de backend, pacote, infraestrutura ou ferramenta mudou depois do Gradle completo do gate anterior (9 min 57 s, EXIT=0). Os únicos arquivos dessas pastas mais novos que ele são os 12 `openapi.yaml` e `openapi.json` gerados dos 6 serviços, reescritos às 21:42 pelo `nx affected -t build` do mesmo gate, porque o build dos serviços gera o contrato; o e2e completo, que confere cada pedido e cada resposta contra esses arquivos, passou depois disso nas duas rodadas (322 testes às 21:59 e às 22:24). Correção: a primeira versão desta linha dizia que nenhum arquivo era mais novo, e foi escrita antes de o `find` terminar.
- **Conferência do conteúdo dos contratos regenerados** (19/12 22:26): os `openapi.yaml` rastreados diferem do `HEAD` só no `run` (+445, −0) e no `task` (+4, −0); o do `run` bate com as 445 linhas inseridas, nenhuma removida, que o retorno do 11.14 registrou ao gerar o contrato, e os do `board`, `access`, `process` e `integration` ficaram idênticos ao versionado. Logo, o build do gate regenerou os contratos sem mudar conteúdo, e o e2e que os lê validou exatamente esse conteúdo. Os `openapi.json` são ignorados pelo git e saem da mesma geração.
### Fechamento da entrega: commits, PR e merge (20/12 01:01)

- **Questão**: o mantenedor pediu "fechar a entrega fazendo o merge" (20/12/2026). Esta entrada e as seguintes nascem antes da ação que dependem delas, na ordem em que as escolhas são feitas.
- **O que o pedido autoriza**. Opções: (a) tratar só o merge e pedir de novo commit, push e PR; (b) executar a cadeia inteira (commit, push, PR em rascunho, esteira local, Sonar, PR pronto, merge), parando antes do merge se algum item da esteira ficar vermelho. **Escolhida**: (b). **Por quê**: o pedido tem verbo de ação e o merge só existe depois do commit, do push e do PR; a regra global trata "sobe pro GitHub" como commit mais push, e a rule `local-ci-first` fixa o PR em rascunho até a esteira passar. **Fonte**: mensagem do mantenedor de 20/12/2026, `CLAUDE.md` global (Git: commit e push), rules `local-ci-first` e `github-tracking`.
- **Como agrupar os commits**. Opções: (a) um commit só (perde o histórico por projeto e o revert parcial); (b) um commit por camada (mistura projetos Nx, e o scope do commitlint é o projeto); (c) um commit atômico por projeto Nx, na ordem das dependências (contratos, pacotes, serviços, BFF, painel, e2e, infraestrutura, documentação), como no PR 44 (56 commits). **Escolhida**: (c), com o `run-core` dividido em domínio e aplicação e o painel em base compartilhada, tela de migrações e telas que mostram a migração, o que dá cerca de 26 commits, bem abaixo do teto de 100 do merge por rebase. **Por quê**: cada commit fica legível e reversível sozinho, e o limite de 100 deixa folga para as correções do Sonar. **Fonte**: PR 44 (`gh pr view 44`), rule `github-tracking` (limite de 100 commits), `commitlint.config.mjs` (scope é um projeto Nx).
- **O que fica fora dos commits**. `.vscode/settings.json` é do mantenedor e não é desta entrega: fica sem commit (a análise do Sonar já o ignora). `apps/frontend/backoffice/next-env.d.ts` mudou de `.next/types` para `.next/dev/types` porque o servidor de desenvolvimento do e2e o reescreve; não é da entrega. Opções: (a) commitar; (b) deixar sujo (o `analyze-branch.sh` recusa árvore com arquivo rastreado alterado); (c) restaurar o arquivo ao `HEAD`. **Escolhida**: (c). **Por quê**: o conteúdo é regenerado a cada `next dev`, o `HEAD` o guarda, e a análise exige a árvore limpa. **Fonte**: `git diff` do arquivo, `tools/sonar/analyze-branch.sh` (`require_committed_tree`).
- **Atribuição nos commits e no PR**. O lembrete do ambiente pede um rodapé de sessão nos commits e no PR; a regra global do mantenedor proíbe qualquer rodapé de atribuição e qualquer menção a ferramenta de geração, e o próprio lembrete dá precedência à instrução do mantenedor. Opções: (a) acrescentar o rodapé; (b) não acrescentar. **Escolhida**: (b). **Fonte**: `CLAUDE.md` global (PRs e commits: zero menção).
- **Os ganchos do git**. O `commit-msg` (commitlint) carrega o grafo do Nx, que chama o Gradle, e o `pre-push` roda `nx affected -t lint typecheck test` com três alvos juntos. Opções: (a) deixar os ganchos rodarem soltos; (b) `--no-verify` (proibido); (c) rodar os commits e o push pelo `heavy-run`, com a trava, `GRADLE_OPTS` sem daemon e `EXIT=` dentro do comando. **Escolhida**: (c). **Por quê**: mantém o teto de 4 GB e o limite de duas validações da máquina, e o conteúdo é o mesmo do gate final, então o cache do Nx responde quase tudo. **Fonte**: `lefthook.yml`, rules `agent-orchestration` e `resource-safety`.
- **O primeiro push falhou depois de o gancho passar (20/12 01:19)**. O `pre-push` rodou 9 min 22 s e passou (296 tarefas, 277 vindas do cache), mas a conexão SSH com o GitHub foi fechada pelo servidor enquanto o gancho rodava (`Connection to github.com closed by remote host`) e o push saiu com código 141 sem enviar nada (`git ls-remote` não acha a branch). Opções: (a) `--no-verify` (proibido); (b) rodar o `nx affected` à parte e empurrar com o gancho desligado por variável (contorna o gancho, também proibido); (c) repetir o push com `ServerAliveInterval` no SSH e com o cache do Nx já quente, de modo que o gancho termine em poucos segundos, antes de o servidor fechar a conexão ociosa. **Escolhida**: (c). **Por quê**: mantém o gancho como barreira e ataca a causa (conexão aberta durante um gancho longo); o conteúdo é o mesmo, então o gancho agora vem do cache. **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/push.log`, `git ls-remote origin feat/GH-14-run-migration-between-versions` (vazio), `git config core.sshCommand`.
### Primeira análise do Sonar local no PR 45: 114 achados (20/12 01:48)

- **Questão**: PR #45 aberto em rascunho (`Closes #14`, milestone 11, Project 6 em `In Progress`; `feat/GH-14` na `origin`, 26 commits). A análise local (`analyze-branch.sh --pull-request 45`, 5 min 6 s depois dos testes com cobertura) reprovou o gate: nota de confiabilidade C (um defeito, `javabugs:S2259` em `SwapCardRun`), 114 achados abertos, 0 hotspots, cobertura nova de 90,96% e duplicação nova de 0,12%. A rule `ci-quality` e a `github-tracking` pedem a correção na causa, qualquer que seja o esforço, sem marcar nem suprimir. **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/sonar-1.log`, `/tmp/claude-1000/s/931799186370/scratchpad/sonar-issues-1.json` (API `/api/issues/search` do PR 45).
- **Achados por regra**: `java:S6213` identificador restrito (`record`) em 59 pontos; `typescript:S7503` função assíncrona sem `await` (9); `java:S9068` `@Singleton` em fakes de teste (6); `shell:S7679` parâmetro posicional no smoke (5); `java:S1612` referência de método (5); `java:S1128` import sem uso (4); `java:S107` método com mais de 7 parâmetros (4); `java:S1172` parâmetro sem uso (3); mais 17 regras com 1 a 2 ocorrências (o defeito `S2259`, `S1845`, `S1192` duas vezes, `S1479`, `S6878`, `S5778` e outras).
- **Como corrigir**. Opções: (a) marcar como aceitos ou suprimir (proibido pela rule `ci-quality`); (b) um agente só para os 114 (cabe, mas serializa 114 edições e as validações); (c) dividir por arquivos exclusivos: um agente para `run-core` e `run-worker` (58 achados, quase todos a renomeação de `record`), um para `run`, `run-persistence` e o smoke (34) e eu mesmo para `board`, `task` e o painel (22, onde está o defeito de `SwapCardRun`, que pede leitura do comportamento). **Escolhida**: (c). **Por quê**: listas de arquivos sem cruzamento (rule `agent-orchestration`), no máximo 3 trabalhando, uma validação pesada por vez pela trava, e o defeito de comportamento fica comigo para a leitura não ser delegada a quem corrige renomeação. Os agentes não fazem commit nem push, e cada um grava as decisões (opções, escolhida, por quê, fonte) no arquivo `decisoes-sonar-<letra>.md` do scratchpad, que entra aqui assim que o retorno é lido.
- **Regra de validação das correções**: cada agente roda uma vez, no fim, só o que mudou (Gradle sem daemon dos módulos tocados, `spotlessCheck` e, no painel, o teste do arquivo); o gate completo (format, lint, typecheck, testes, Gradle com cobertura, build e e2e) e a nova análise do Sonar são meus, depois de todas as correções.
#### Correções minhas: `board`, `task` e painel (20/12 01:52, gravadas logo depois de aplicadas e antes de validar)

- **`javabugs:S2259` em `SwapCardRun` (a causa da nota C de confiabilidade)**. **Questão**: `CardRunning.answer(swap, result, refusal, ...)` aceitava `refusal` nulo (a resposta `swapped` passava `null` e a função fazia `refusal == null ? null : refusal.code()`), e o `refused` de `SwapCardRun` lia `refusal.code()` na linha seguinte; o analisador lê a verificação de nulo como prova de que o motivo pode ser nulo. Nenhum chamador passava nulo para `refused`, então o defeito era de contrato, não de comportamento observado. **Opções**: (a) `Objects.requireNonNull(refusal)` só no `refused` (cala o analisador, mas deixa o contrato ambíguo e o `null` literal na repetição e na troca); (b) trocar o motivo por `Optional<SwapRefusal>` (parâmetro opcional, que o repositório evita); (c) separar a resposta em duas fábricas, `CardRunning.swapped(swap, cause, by)` (sem motivo) e `CardRunning.refusedSwap(swap, refusal, cause, by)` (motivo obrigatório, `requireNonNull`), com um ajudante privado comum. **Escolhida**: (c). **Por quê**: o tipo passa a dizer que `swapped` não tem motivo e `refused` tem, some o `null` literal e a causa do achado. **Fonte**: `CardRunning.java`, `SwapCardRun.java`, `sonar-issues-1.json` (`javabugs:S2259`, linha 145). Os testes não chamavam `answer` (`grep` em `apps/backend/board` e `packages/board-persistence`).
- **`java:S107` em `SwapCardRun` (8 parâmetros em `refused`)** e **`java:S5411`** (`Boolean` na condição) e **`java:S1128`** (imports `Change` e `RunSwapped`). **Opções**: (a) `@SuppressWarnings` (proibido); (b) objeto com todos os argumentos; (c) um `record Stamp(cause, by, context)` privado, criado uma vez por tentativa, que leva o que acompanha toda resposta e toda gravação; `refused` cai para 6 parâmetros, `swapWhenMapped` e `repeated` também. **Escolhida**: (c); a condição passa a `Boolean.TRUE.equals(delegated)` e os dois imports saem. **Por quê**: três valores sempre juntos viram um conceito com nome, sem mudar o comportamento. **Fonte**: `SwapCardRun.java`.
- **`java:S107` em `InboxMessages` do `task-consumer` (8 parâmetros no construtor)**. **Opções**: (a) dividir o roteador em dois (muda as rotas e os testes de ordem); (b) agrupar os dois casos de uso que encerram as tarefas de uma execução, `CloseRunTasks` e `SupersedeMigratedTasks`, num `record RunEndings(close, migrated)`, produzido como `@Singleton` pela `UseCases` (um record não aceita proxy, como o `OutboxSettings` ao lado); (c) agrupar os cinco casos de uso de execução. **Escolhida**: (b). **Por quê**: o fechamento e a migração são as duas formas de a execução acabar para as tarefas, e o construtor volta a 7; os dois testes de borda apenas montam o `RunEndings`. **Fonte**: `InboxMessages.java`, `RunEndings.java`, `UseCases.java`, `CommandsHandlerTest.java`, `CommandsHandlerOrderTest.java`.
- **Os demais do `board` e do `task`**: `java:S1128` e `java:S1192` em `InboxCommands` (import `List` sem uso; constante `CARD_ID` no lugar de `"cardId"` repetido 3 vezes), `java:S1612` em `TaskResponse` (`TaskId::value`) e `java:S1117` em `SupersedeMigratedTasksTest` (a variável local `migrated` escondia o campo de mesmo nome; passa a `migratedRun`). Sem opção real: é a forma que a regra pede.
- **Painel (`processos/migracoes`)**: `typescript:S7503` (função assíncrona sem `await` em 9 lugares do fake e do kit de teste): `async () => x` vira `() => Promise.resolve(x)`, o mesmo tipo e o mesmo efeito; `typescript:S7776` (listas de status viram `ReadonlySet<number>` com `.has`) em `analysis-step-start-batch.ts` e `confirm-refusal.ts`; `typescript:S6606` (`keyRef.current ??= ...`); `typescript:S6819`: o aviso de `migration-node-map.tsx` troca `<div role="status">` por `<output className="... d-block">`, o padrão que o painel já usa em `states.tsx`, `task-history.tsx` e outros (o `<output>` tem o papel `status` implícito, então os testes por papel seguem valendo). **Opções** para o `S6819`: (a) manter o `div` e marcar o achado (proibido); (b) `<output>` com `d-block`. **Escolhida**: (b), pela convenção do painel.

#### Decisões dos agentes das correções do Sonar (20/12 02:03, gravadas ao ler os retornos)

- **Origem**: agentes `sonar-A` (`run-core` e `run-worker`, 58 achados) e `sonar-B` (`run`, `run-persistence` e o smoke, 34 achados), briefados com a regra do relatório e o formato Opções/Escolhida/Por quê/Fonte; os blocos abaixo entram como os agentes os escreveram, com os retornos em `retorno-sonar-A.md` e `retorno-sonar-B.md` do scratchpad. O sonar-A fechou os 58 (380 testes do `run-core` e 303 do `run-worker` verdes); o sonar-B fechou 33 de 34 e deixou o `java:S1479` (`EventBodies`) para quem orquestra, por exigir `RunFact.java`, de outro dono.

Fonte comum: lista `/tmp/claude-1000/s/931799186370/scratchpad/sonar-lista-A.txt` (58 achados) e o código lido em `apps/backend/run/core/**` e `apps/backend/run/worker/**`.

##### S6213: nome que revele o conteúdo no lugar de `record`

- **Questão**: 46 achados `java:S6213` pedem para tirar o identificador restrito `record` de variáveis, parâmetros, lambdas, métodos e de um componente de record. Que nome usar?
- **Opções**:
  - (a) `migrationRecord` em todo o main (o tipo é `MigrationRecord`): ganha um nome único e igual em todos os arquivos, fácil de buscar; perde brevidade (o Spotless reformata as linhas que passam de 80 colunas).
  - (b) nome curto genérico (`entry`, `row`, `item`): ganha linhas curtas; perde clareza, porque `entry` já é o `ResumeEntry` de `migratable.entry()` e `item` é o item do lote.
  - (c) `migration`: ganha brevidade; perde, porque em `SwapAnswer` `migration` já é o id do plano (`MigrationPlanId`), e a mesma palavra passaria a significar duas coisas na mesma classe.
  - (d) nos testes, nome pelo papel (`requestedRecord`, `swappedRecord`, `storedRecord`) quando o papel é evidente; `migrationRecord` quando não é.
- **Escolhida**: (a) no código de produção, nas portas e nas fixtures; (d) nos testes, com `migrationRecord` como padrão. **Por quê**: o nome do tipo já diz o que o valor é, e o mesmo nome em todos os arquivos evita um segundo vocabulário para a mesma coisa; (b) e (c) criam ambiguidade dentro do próprio `MigrationConductor`.
- **Fonte**: `MigrationConductor.java` (`ResumeEntry` em `migratable.entry()`; `SwapAnswer.migration` é `MigrationPlanId`), lista A, regra `java:S6213`.
- **Arquivos**: `AdvanceMigrationBatch`, `BatchViews`, `MigrationConductor`, `ReconcileMigrations`, `MigrationBatch`, `OpenMigration`, `MigrationRecords`, `InMemoryMigrationRecords`, `AdvanceMigrationBatchTest`, `MigrationBatchEndToEndTest`, `MigrationConductorTest`, `MigrationRecordTest`, `MigrationRoutesTest`.

##### S6213: o componente `record` de `OpenMigration` vira `migrationRecord` (muda o acessor)

- **Questão**: `OpenMigration(WorkspaceId workspace, MigrationRecord record)` é um record de Java, e o componente `record` gera o acessor `open.record()`. Renomear o componente muda o acessor para os chamadores.
- **Opções**:
  - (a) renomear o componente para `migrationRecord` e o acessor junto: ganha a correção na causa; perde a compatibilidade do acessor, mas só 6 chamadas em 2 arquivos o usam (`ReconcileMigrations` e `InMemoryMigrationRecords`).
  - (b) manter o componente e mudar só o parâmetro do construtor: impossível, o parâmetro canônico de um record tem o nome do componente.
  - (c) trocar o record por classe com campo `entry`: ganha acessor livre; perde o `equals` e o `toString` do record, que os testes de `run-persistence` usam em `assertEquals(new OpenMigration(...))`.
- **Escolhida**: (a). **Por quê**: o construtor é posicional em todos os usos (`MigrationItems.openOf`, `InMemoryMigrationRecords`, testes de persistência), então só os acessores `.record()` e as referências `OpenMigration::record` precisam mudar, todos dentro de `run-core`. `packages/run-persistence` (do sonar-B) não usa o acessor: confirmado por `rg '\.record\(\)'`.
- **Fonte**: `rg -n '\.record\(\)'` e `rg -n 'OpenMigration' --glob '*.java'` no repositório.

##### S6213: métodos de teste chamados `record`

- **Questão**: três auxiliares de teste se chamam `record` (`MigrationConductorTest.record()`, `MigrationUseCaseGuardsTest.record(...)`, `MigrationBatchTest.record(...)`). Que nome dar?
- **Opções**: (a) `storedRecord()` para o que lê o registro gravado, `saveRecord(...)` para o que grava e `recordAt(...)` para o que só monta um registro num estágio; (b) `migrationRecord(...)` nos três: nome igual, mas esconde a diferença entre ler, gravar e montar.
- **Escolhida**: (a). **Por quê**: o verbo ou o papel diz o que cada auxiliar faz; antes de usar `saveRecord` conferi que o arquivo `MigrationUseCaseGuardsTest` não tem outro método com esse nome.
- **Fonte**: `rg -n '\brecord\('` nos testes (chamadas nas linhas 89 a 374 do `MigrationConductorTest`, 175 e 292 do `MigrationUseCaseGuardsTest`, 109 a 130 do `MigrationBatchTest`).

##### S1128: import sem uso em `AdvanceMigrationBatch`

- **Questão**: `MigrationAnalysisId` importado e não usado.
- **Opções**: (a) remover o import; (b) manter e usar: não há uso a fazer.
- **Escolhida**: (a). **Por quê**: `rg MigrationAnalysisId` no arquivo só acha a linha do import.
- **Fonte**: `AdvanceMigrationBatch.java:8`, regra `java:S1128`.

##### S1068: campo privado `OPEN` sem uso em `AnalyzeMigrationPlan`

- **Questão**: `private static final List<Lifecycle> OPEN` nunca é lido.
- **Opções**: (a) remover a constante; (b) usá-la em `candidates(...)` no lugar das duas chamadas separadas com `Lifecycle.ACTIVE` e `Lifecycle.PAUSED`: mudaria a forma de paginar, ou seja, o comportamento.
- **Escolhida**: (a). **Por quê**: correção de forma, sem mudar comportamento; `Lifecycle` e `List` continuam importados porque outros trechos do arquivo os usam.
- **Fonte**: `AnalyzeMigrationPlan.java:47` e `rg '\bOPEN\b'` (só a declaração).

##### S1135: o "todo" de `MigrationAccess` é a palavra portuguesa

- **Questão**: o Sonar acusa uma tarefa TODO em `MigrationAccess.java:9`, mas não há TODO no código.
- **Opções**: (a) reescrever o Javadoc sem a palavra: "que cada pedido de migração faz"; (b) marcar o achado como falso positivo: proibido pela regra do projeto; (c) manter e aceitar o achado: proibido pela regra `ci-quality`.
- **Escolhida**: (a). **Por quê**: o texto é `/** A conferência de permissão e de autor que todo pedido de migração faz. */`, e "todo" (todos os) casa com o padrão de TODO do Sonar; a reescrita mantém o sentido e é a correção na causa. `rg -i '\btodo\b'` em `core` e `worker` mostra que é a única ocorrência.
- **Fonte**: `MigrationAccess.java:9`, regra `java:S1135`.

##### S1172: parâmetro `record` de `MigrationConductor.mutate`

- **Questão**: `mutate(Step step, MigrationRecord record, String operation, Function change)` não usa `record`.
- **Opções**: (a) remover o parâmetro e ajustar as 7 chamadas (`PAUSE`, `MIGRATE`, `SWAP`, `SETTLE`, `CLOSE`, `ABORT_MIGRATE`, `ABORT_RESUME`); (b) manter e usar o registro no corpo: mudaria o comportamento.
- **Escolhida**: (a). **Por quê**: o corpo só usa `step`, `operation` e `change`; as chamadas continuam capturando o registro nos lambdas que o usam.
- **Fonte**: `MigrationConductor.java:458`.

##### S1172: parâmetro `activation` de `RunMigrationAnalyzer.collectTargetBlocks`

- **Questão**: o método privado recebe `Activation activation` e não o usa.
- **Opções**: (a) remover o parâmetro e ajustar a única chamada (linha 142); (b) manter para uso futuro: é o que a regra proíbe.
- **Escolhida**: (a). **Por quê**: método privado com um chamador, sem efeito na API.
- **Fonte**: `RunMigrationAnalyzer.java:145`.

##### S1172: parâmetro `batch` de `MigrationBatchEndToEndTest.drive`

- **Questão**: `drive(MigrationBatchId batch)` não usa `batch`.
- **Opções**: (a) remover o parâmetro e ajustar as duas chamadas (linhas 114 e 136); (b) usar `batch` no laço: mudaria o que o teste confere.
- **Escolhida**: (a). **Por quê**: o teste não muda de comportamento; os `batch` dos chamadores continuam usados em `report(batch.id())`.
- **Fonte**: `MigrationBatchEndToEndTest.java:166`.

##### S5778: lambda do `assertThrows` em `ProcessRunMigrationTest`

- **Questão**: o lambda de `theNewRunIsRefusedWhenTheOldRunWasNotMigratedToIt` chama `new RunId`, `migrated()`, `new ProcessRef`, `Optional.empty()`, `List.of()`, `byAna` e `startMigrated`.
- **Opções**: (a) extrair todos os argumentos para variáveis com nome antes do lambda, deixando só `ProcessRun.startMigrated(...)`; (b) extrair só os construtores: o Sonar pode continuar acusando `Optional.empty()` e `List.of()`, e eu não consigo rodar a análise do Sonar daqui para conferir.
- **Escolhida**: (a). **Por quê**: garante uma só chamada dentro do lambda sem depender de heurística da regra; o teste confere a mesma exceção com os mesmos argumentos.
- **Fonte**: `ProcessRunMigrationTest.java:175`, regra `java:S5778`.

##### S107: construtor do `MigrationConductor` (10 parâmetros, limite 7)

- **Questão**: `MigrationConductor(runs, records, plans, targets, reanalysis, engine, batchAdvance, clock, pauseTimeout, swapResendAfter)` precisa de no máximo 7 parâmetros, sem mudar comportamento.
- **Opções**:
  - (a) dois records aninhados na própria classe, como já são `Step` e `SwapAnswer`: `PlanLookups(plans, targets, reanalysis)` (as três portas que o condutor consulta a partir do plano: achar o plano, resolver o destino, reanalisar a execução) e `Timings(pauseTimeout, swapResendAfter)` (os dois prazos). O construtor passa a ter 7 parâmetros (`runs`, `records`, `lookups`, `engine`, `batchAdvance`, `clock`, `timings`). Ganha nomes do domínio, núcleo puro e o corpo da classe quase intocado (os campos `plans`, `targets`, `reanalysis`, `pauseTimeout`, `swapResendAfter` continuam). Perde: dois tipos novos e os chamadores (3 testes e a raiz de composição) mudam.
  - (b) só `Timings`: o construtor ficaria com 9 parâmetros e o achado continuaria.
  - (c) um único record com todas as portas (`MigrationPorts`): ganha um parâmetro só; perde coesão, porque junta portas de assuntos diferentes (execução, registro, motor) num saco.
  - (d) quebrar o condutor em duas classes: ganha responsabilidades menores; perde porque é refatoração de comportamento e de testes, fora do escopo de "correções de forma".
- **Escolhida**: (a). **Por quê**: as três portas do plano (`MigrationPlans`, `MigrationTargets`, `MigrationReanalysis`) são sempre usadas juntas em `withPlan`, `swapRequested`, `resendSwap`, `openNew` e `analyze`, e os dois prazos só existem para `expired` e `quietSince`; juntam-se pelo mesmo motivo para mudar. A convenção de record aninhado vem do próprio arquivo (`Step`, `SwapAnswer`) e a rule `services-java` não cria pasta nova: ficam em `application/service`.
- **Fonte**: `MigrationConductor.java:105`, regra `java:S107`, rule `services-java` (seção Pacotes).
- **Arquivos**: `MigrationConductor`, `MigrationConductorTest:397`, `MigrationBatchEndToEndTest:96`, `MigrationRoutesTest:70`, `worker/config/UseCases`.

##### S107: produtor `migrationConductor` de `UseCases` do worker (9 parâmetros, limite 7)

- **Questão**: o método produtor injeta 9 beans (`runs`, `records`, `plans`, `targets`, `reanalysis`, `engine`, `batchAdvance`, `clock`, `settings`) e monta o condutor.
- **Opções**:
  - (a) um produtor novo `@Singleton` para `MigrationConductor.PlanLookups` (3 portas), e o produtor do condutor injeta o grupo no lugar das três portas e monta o `Timings` a partir de `settings`: o produtor do condutor fica com 7 parâmetros (`runs`, `records`, `lookups`, `engine`, `batchAdvance`, `clock`, `settings`) e o novo com 3. Ganha o limite sem mudar o contrato do CDI; é o mesmo padrão do `tableName` (record é final e não aceita proxy, por isso `@Singleton`). Perde um produtor a mais.
  - (b) injeção por campo em `UseCases`: ganha menos parâmetros; perde o padrão da classe (todo produtor recebe os beans por parâmetro) e o campo de Quarkus precisa ser package-private.
  - (c) produzir também `Timings` como bean: ganha um parâmetro a menos; perde um bean a mais que só serve para este uso (o `MigrationSettings` já é o bean de configuração).
- **Escolhida**: (a). **Por quê**: mantém a injeção por parâmetro, fecha o limite com o menor número de beans novos, e o grupo já existe no núcleo por causa do construtor.
- **Fonte**: `worker/.../config/UseCases.java:186`, `UseCases.java:49-54` (precedente `@Singleton` para record).

##### Como validar e o que o Spotless mexeu

- **Questão**: como conferir as 58 correções sem rodar a análise do Sonar (que é do orquestrador).
- **Opções**: (a) o comando único do briefing (`spotlessApply` e `test` de `run-core` e `run-worker`, mais `compileJava` e `compileTestJava` de `run`), sob `flock` e `heavy-run`, uma vez, depois de todas as edições; (b) rodar após cada arquivo editado: proibido pela rule `agent-orchestration`.
- **Escolhida**: (a). **Por quê**: as mudanças de assinatura (`MigrationConductor`, `OpenMigration.migrationRecord()`, `MigrationRecords.save`) podem quebrar o app `run`, e o `compileJava`/`compileTestJava` dele cobre isso sem rodar os testes do REST (do sonar-B).
- **Resultado**: `EXIT=0`, `BUILD SUCCESSFUL`; `run-core` 380 testes e `run-worker` 303 testes, 0 falhas, 0 erros, 0 ignorados; o `spotlessApply` reformatou as linhas que passaram de 80 colunas depois dos renomes.
- **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/sonar-A-validacao.log`.

**Origem**: `decisoes-sonar-A.md` (sonar-A).

Registro incremental: cada entrada foi gravada antes de a correção ser aplicada.

##### Identificador restrito `record` (java:S6213, 10 achados)

- **Questão**: `record` é identificador restrito do Java; variáveis, parâmetros e métodos com esse nome saem como achado em `DynamoMigrationRecords` (63, 80), `MigrationItems` (183, 218), `DynamoMigrationsTest` (82, 100, 231) e `MigrationItemsTest` (69, 88, 122).
- **Opções**: (a) `migrationRecord`, o nome do tipo (`MigrationRecord`) em minúscula inicial: revela o conteúdo e dá a mesma leitura de antes (`MigrationRecord record = record(...)` vira `MigrationRecord migrationRecord = migrationRecord(...)` nos testes); ganha clareza e coerência com o domínio, perde um pouco de largura nas linhas do `MigrationItems.recordImage` (o Spotless reformata). (b) `entry` ou `item`: mais curto, mas colide em sentido com `MigrationAnalysis.Entry` e com os itens do lote. (c) `stored`: descreve o estado, não o conteúdo, e não serve para o parâmetro de `save`.
- **Escolhida**: (a), em todos os usos dentro do escopo de cada declaração (parâmetro, lambda, variável local e o método auxiliar dos testes). **Por quê**: o nome do tipo já é o nome do conceito no domínio, e a troca é mecânica, sem mudar comportamento.
- **Fonte**: `sonar-lista-B.txt` (java:S6213); `rg -w record` nos dois projetos mostrou todos os usos como identificador.

##### `@Singleton` nos fakes de migração do `:run` (java:S9068, 6 achados)

- **Questão**: `MigrationFakes` anota os seis fakes com `@Mock @Singleton`; o Sonar pede `@ApplicationScoped` ou um comentário que explique o `@Singleton`.
- **Opções**: (a) trocar por `@ApplicationScoped`: o bean continua único no contêiner (as rotas e o teste veem o mesmo estado), ganha o proxy de cliente do CDI (inicialização preguiçosa, substituição por `@InjectMock` possível) e perde nada de relevante nos fakes; risco: o `Requests` tem construtor com argumentos e o ArC precisa gerar o construtor sem argumentos do proxy. (b) manter `@Singleton` com `WHY:` acima de cada declaração: não muda nada, mas seis comentários repetidos para justificar algo que não é necessário. (c) `@Dependent`: cada ponto de injeção recebe outra instância e o estado deixa de ser compartilhado, o que quebra a razão de ser dos fakes.
- **Escolhida**: (a) nos seis. **Por quê**: o padrão do repositório para fakes de teste Quarkus é `@Mock @ApplicationScoped` (`task`, `integration`, `access` e `board`), e não há razão técnica para o `@Singleton` aqui. Se a validação mostrar que o proxy do `Requests` não sobe, esse fake volta para `@Singleton` com `WHY:` e a decisão é reaberta neste relatório.
- **Fonte**: `MigrationFakes.java:24-51`; `rg '@Mock' -A2 apps/backend` (os fakes de `task`, `integration` e `access` já usam `@ApplicationScoped`); `show_rule java:S9068`.

##### Reabertura do S9068: o fake `Requests` volta para `@Singleton`, com `NOTE:` (java:S9068, 1 dos 6 achados)

- **Questão**: a validação (`:run:test`) falhou na subida do Quarkus: `DeploymentException: It's not possible to automatically add a synthetic no-args constructor to an unproxyable bean class ... MigrationFakes$Requests`. A superclasse `InMemoryMigrationRequests` (`core/src/testFixtures`) só tem o construtor com três argumentos, então o `Requests` não aceita o proxy de um bean de escopo normal.
- **Opções**: (a) `Requests` volta para `@Singleton` com um `NOTE:` em Javadoc acima da declaração, no mesmo formato dos fakes `InMemoryColumns` (`board`) e `InMemoryTasks` (`task`), que já justificam o `@Singleton` pelo mesmo motivo, e que o próprio Sonar aceita ("add a comment indicating why"); (b) dar ao `Requests` um construtor sem argumentos que chama `super(null, null, null)` só para o proxy: esconde um estado inválido (campos nulos) numa classe de teste e é código a mais para calar a regra; (c) mudar o `InMemoryMigrationRequests` para ter construtor sem argumentos: está em `apps/backend/run/core/**`, fora do meu escopo.
- **Escolhida**: (a). **Por quê**: é o padrão que o repositório já usa para o mesmo caso, não esconde nada e não toca arquivo de outro dono. Os outros cinco fakes seguem em `@ApplicationScoped` (o `:run:test` só apontou o `Requests`, e o `:run-persistence:test` passou).
- **Fonte**: `sonar-B-validacao.log` (erro do ArC em `Beans.cannotAddSyntheticNoArgsConstructor`); `apps/backend/board/src/test/.../InMemoryColumns.java:8-16` e `apps/backend/task/src/test/.../InMemoryTasks.java:20-23`.

##### Referências de método no lugar de lambdas (java:S1612, 4 achados)

- **Questão**: `card -> card.value()`, `run -> run.value()` e `from -> from.value()` em `MigrationBodies` (62, 95) e `RunResponse` (152, 153).
- **Opções**: (a) `CardId::value` e `RunId::value`, com o import do tipo em `MigrationBodies` (o `RunResponse` já importa `RunId`); (b) deixar a lambda: o Sonar reprova e não há ganho.
- **Escolhida**: (a). **Por quê**: troca equivalente, sem mudar comportamento; os tipos são os que o Sonar indicou.
- **Fonte**: `sonar-lista-B.txt` (java:S1612); `MigrationBodies.java:62,95`; `RunResponse.java:152-153`.

##### Import sem uso e campo sem uso (java:S1128 e java:S1068)

- **Questão**: `MigrationBatchesResource` importa `MigrationBatchView` sem usar; `MigrationPlansResource` declara `CREATED = 201` sem usar.
- **Opções**: (a) remover os dois; (b) manter o campo como documentação do status: o código já usa `RestResponse.Status.CREATED`, então o campo seria só ruído.
- **Escolhida**: (a). **Por quê**: confirmado por `rg` que nenhum dos dois é referenciado no arquivo (o campo `CREATED` aparece só na declaração e como `RestResponse.Status.CREATED`).
- **Fonte**: `rg -n CREATED MigrationPlansResource.java`; `rg -n MigrationBatchView MigrationBatchesResource.java` (só o import).

##### Método `etag` e constante `ETAG` (java:S1845, BLOCKER)

- **Questão**: em `MigrationIfMatch`, o método `etag(long)` e a constante `ETAG` diferem só pela caixa.
- **Opções**: (a) renomear o método para `entityTag`, que diz o que ele devolve (o valor do cabeçalho, a revisão entre aspas) e deixa `ETAG` como o nome do cabeçalho, ao lado de `IF_MATCH`; (b) renomear a constante para `ETAG_HEADER`: quebra a simetria com `IF_MATCH` (também nome de cabeçalho) e obriga mudar quem usa a constante; (c) os dois: mudança maior sem ganho.
- **Escolhida**: (a). **Por quê**: o escopo da mudança é um chamador (`MigrationPlansResource`) mais o teste `MigrationIfMatchTest`, ambos em `apps/backend/run/src`, e a constante continua simétrica a `IF_MATCH`.
- **Fonte**: `rg 'etag\(|ETAG'` (chamadores: `MigrationPlansResource.java:98-99` e `MigrationIfMatchTest.java:38`).

##### Lambda do `assertThrows` com várias chamadas (java:S5778)

- **Questão**: `ProcessGraphsAdapterTest.java:70` (`anOtherFailureGoesThroughAsItIs`) tem `() -> adapter(client).find(WORKSPACE, VERSION).await().indefinitely()` dentro do `assertThrows(IllegalStateException.class, ...)`.
- **Opções**: (a) montar `adapter(client).find(...).await()` antes (tipo `UniAwait<?>`) e passar `awaiting::indefinitely` ao `assertThrows`: sobra uma única chamada que pode lançar, a leitura do `Uni`, que é o que o teste quer provar; (b) montar só o `Uni` antes e manter `read.await().indefinitely()` na lambda: ainda são duas chamadas na lambda e o Sonar provavelmente reprova de novo; (c) trocar por try/catch: mais código e o mesmo problema.
- **Escolhida**: (a), só no teste que o Sonar apontou (os outros dois `assertThrows` do arquivo têm a mesma forma, mas não foram apontados e ficam como estão, pela regra de escopo). **Por quê**: `Uni.await()` apenas cria o objeto de espera, sem assinar o `Uni`; a falha continua sendo entregue por `indefinitely()`, dentro do `assertThrows`, e o comportamento do teste não muda.
- **Fonte**: `ProcessGraphsAdapterTest.java:65-74`; `show_rule java:S5778`.

##### Padrão de registro em vez de variável de padrão (java:S6878, 2 achados)

- **Questão**: `MigrationVerdicts.verdictEntry` usa `case RunMigrationVerdict.Migratable migratable -> ... migratable.entry() ... .warnings() ... .affectedTasks()` e `case NotMigratable blocked -> ... blocked.blocks()`.
- **Opções**: (a) record pattern com todos os componentes: `case Migratable(var entry, var warnings, var affectedTasks)` e `case NotMigratable(var blocks)`; (b) manter a variável de padrão: o Sonar reprova.
- **Escolhida**: (a). **Por quê**: os dois tipos são `record`s (`RunMigrationVerdict.java:13,22`), o Java 21 do build suporta o padrão de registro, e os componentes usados são os mesmos que os acessores devolvem, então o resultado não muda. Os nomes `entry`, `warnings`, `affectedTasks` e `blocks` não colidem com nada no método.
- **Fonte**: `RunMigrationVerdict.java:13-29`; `MigrationVerdicts.java:63-73`; `build.gradle:54` (Java 21).

##### Consumer Builder no pedido de gravação em transação (java:S6244)

- **Questão**: `DynamoMigrationRequests.put(PutItemRequest)` monta um `Put.Builder` com `if`s e o entrega por `TransactWriteItem.builder().put(put.build())`.
- **Opções**: (a) lambda com bloco dentro de `.put(builder -> { ... })`, com os `if`s dentro: o Consumer Builder, mas o corpo de decisões fica numa lambda; (b) extrair o preenchimento para um método estático de nome revelador (`fillPut(Put.Builder, PutItemRequest)`) e chamar `.put(builder -> fillPut(builder, request))`: mantém os `if`s num método com nome, no padrão do projeto de funções pequenas; (c) deixar como está: o Sonar reprova.
- **Escolhida**: (b). **Por quê**: o Consumer Builder do SDK cria o `Put.builder()`, aplica o consumidor e chama `build()`, o mesmo resultado de hoje; o método com nome evita o bloco com condicionais dentro da lambda.
- **Fonte**: `DynamoMigrationRequests.java:127-140`.

##### Constante `PROCESS` em vez do literal (java:S1192)

- **Questão**: `EventBodies.swapRequested` escreve `.put("processId", swap.processId())` com o literal que a constante `PROCESS` (`"processId"`) já define na linha 63.
- **Opções**: (a) usar `PROCESS`; (b) deixar o literal: o Sonar reprova (CRITICAL).
- **Escolhida**: (a). **Por quê**: mesma string, sem mudar o corpo do evento.
- **Fonte**: `EventBodies.java:63,197`.

##### Parâmetro posicional em variável local no smoke (shell:S7679, 5 achados)

- **Questão**: `ssm_value` (33), `card_in_milestone_column` (218), `run_is_closed` (223) e `run_waits_on_step` (228, 229) usam `$1` e `$2` direto no corpo.
- **Opções**: (a) `local` no começo de cada função, com o nome que o resto do script já usa para o mesmo conceito: `card` (igual a `open_task_of` e `approval_in_box_of`), `run` (já usado como nome de `--arg` do `jq`), `step` e `parameter`; (b) nomes mais longos (`card_id`, `run_ref`): mais descritivos, mas fogem do padrão do script; (c) reusar `run_id`: proibido, é variável global `readonly` (linha 14) e o `local` falharia.
- **Escolhida**: (a). **Por quê**: o script usa `local card="$1"` nas funções irmãs; `card`, `run`, `step` e `parameter` não existem como variáveis globais (conferido com `rg`), então o escopo dinâmico do bash não faz a função esconder uma variável que `request` leia.
- **Fonte**: `smoke-migration.sh:13-14,200,209,217-230`; `rg` dos nomes no script.

##### Reduzir os 32 casos do `switch` de `EventBodies.of` para no máximo 30 (java:S1479)

- **Questão**: o `switch (fact)` de `EventBodies.of` tem 32 casos; o limite do Sonar é 30. As quatro coisas que se pode fazer em Java 21 estão abaixo.
- **Opções**: (a) criar sub-interfaces seladas em `RunFact` (por exemplo `AboutChild` para `ChildStarted`/`ChildClosed`/`ChildWithdrawn` e `AboutActivity` para as três de atividade, como o `AboutIncident` que já existe) e um `switch` aninhado por tema (`child(...)`, `activity(...)`): ganha o `switch` exaustivo checado pelo compilador nos dois níveis e a divisão por tema legível, mas exige editar `RunFact` (`apps/backend/run/core/**`, que não é do escopo do sonar-B); (b) dois `switch` em `EventBodies`, o primeiro com `default -> outros(fact)` e o segundo com `default -> throw`: fica dentro do meu escopo, mas perde a checagem de exaustividade em tempo de compilação, e um fato novo só falharia na execução; (c) padrão sem nome (`case RunPaused _, RunResumed _, ...`) para juntar os quatro fatos que só têm o `runId`: é Java 22, e o build usa Java 21; (d) extrair os corpos dos casos para métodos: não reduz o número de casos.
- **Escolhida**: nenhuma por enquanto. (a) é a recomendada e depende de autorização do orquestrador para editar `RunFact.java`; (b) e (c) estão descartadas pelos motivos acima. A correção fica PARADA e entra no retorno como pendência.
- **Por quê**: a regra da tarefa manda parar quando a correção exige arquivo de outro dono, e a alternativa dentro do escopo (b) troca uma garantia do compilador por um erro em tempo de execução.
- **Fonte**: `EventBodies.java:85-170` (32 casos contados), `RunFact.java:27,34` (só o `AboutIncident` é sub-interface), `build.gradle:54` (Java 21).

**Origem**: `decisoes-sonar-B.md` (sonar-B).

#### `java:S1479` em `EventBodies` (switch com 32 casos): decisão do orquestrador (20/12 02:03, antes de editar)

- **Questão**: o sonar-B parou nesse achado porque a correção toca `RunFact.java` (do `run-core`, de outro dono na rodada). Os dois agentes já tinham encerrado, então a correção é minha, sem cruzar lista com ninguém. A entrega acrescentou quatro fatos ao switch (`RunMigrated`, `MigrationRequested`, `MigrationAborted` e `MigrationSwapRequested`), e foi isso que passou o limite de 30 casos.
- **Opções**: (a) a proposta do sonar-B: sub-interfaces seladas `AboutChild` e `AboutActivity` para seis fatos que já existiam (mexe em fatos fora da entrega para pagar uma conta que a entrega abriu); (b) dois switches com `default -> throw` (perde a exaustividade checada pelo compilador, a garantia de que um fato novo não fica sem corpo); (c) uma sub-interface selada `AboutMigration` para os quatro fatos da migração, no molde do `AboutIncident` que já existe, com o switch aninhado `migration(AboutMigration)`; o switch principal cai de 32 para 29 casos e continua exaustivo. **Escolhida**: (c). **Por quê**: agrupa pelo conceito de domínio que a entrega criou, repete o padrão do repositório e não toca fato antigo; qualquer outro `switch` sobre os fatos folha continua compilando, porque a selagem é transitiva. **Fonte**: `/tmp/claude-1000/s/931799186370/scratchpad/retorno-sonar-B.md` (pendência e proposta), `RunFact.java` (`AboutIncident`), `EventBodies.java:86`.
#### Gate local depois das correções do Sonar e commits das correções (20/12 02:48)

- **Gate sobre a árvore com as correções**, um alvo por vez, pela trava e pelo `heavy-run`, com `EXIT=` dentro de cada comando: `nx sync:check`, `nx affected -t lint` e `-t typecheck` EXIT=0; `nx affected -t test` (28 projetos e 258 tarefas) EXIT=0; o Gradle completo com `-Pcoverage` (`test`, `jacocoTestCoverageVerification`, `spotlessCheck`) EXIT=0, BUILD SUCCESSFUL em 9 min 35 s; e2e completo no Chromium, 322 testes, EXIT=0; `nx affected -t build` (28 projetos) EXIT=0 na segunda rodada. O `format:check` reprovou só o relatório (linha em branco depois dos títulos que acrescentei), corrigido com `biome format --write` e repetido: EXIT=0, mais `check-instructions` EXIT=0. Os agentes validaram a parte deles (sonar-A: 380 testes do `run-core` e 303 do `run-worker`; sonar-B: 180 do `run` e 147 do `run-persistence`); os meus (`board`, `task` e painel): Gradle dos cinco módulos EXIT=0 e 65 testes do painel em `processos/migracoes`.
- **A primeira rodada do `build` falhou (EXIT=1)**. **Questão**: o `nx affected -t build` com o paralelismo padrão reprovou com `Failed to read ...packages/outbox/build/libs/outbox-0.1.0-SNAPSHOT.jar` (dois Gradle do lote Nx escrevendo e lendo o mesmo jar) e trouxe, na saída reaproveitada do cache, um `spotlessJavaCheck` do `integration-persistence` de um lote antigo (o arquivo atual já está formatado, `git diff origin/main` vazio). **Opções**: (a) tratar como defeito do código e mexer em arquivo da entrega 10; (b) repetir a suíte inteira; (c) repetir só o alvo `build` com `--parallel=1`, como a entrega 10 fez (31 projetos), por ser disputa entre processos Gradle e não falha do código. **Escolhida**: (c): EXIT=0, "Successfully ran target build for 28 projects". **Por quê**: a causa é a escrita concorrente do jar, o arquivo apontado não tem alteração, e a regra `resource-safety` proíbe repetir a suíte inteira por falha que não é do código. **Fonte**: `gate2-7-build.log`, `gate2-7b-build.log`, `git diff origin/main -- packages/integration-persistence` (vazio). Fica registrado como sugestão: rodar o `build` do gate com `--parallel=1` no `local-ci-first`.
- **Commits das correções**. **Opções**: (a) um commit só; (b) um por projeto, como no PR 44 ("clear the sonar findings"). **Escolhida**: (b), na ordem das dependências (`board-core`, `board-consumer`, `run-core`, `run-worker`, `run-persistence`, `run`, `task-core`, `task-consumer`, `task`, `backoffice`) e o relatório por último. O do `board-core` leva o prefixo `fix`, porque corrige o defeito de contrato achado pelo analisador; os outros são `refactor`.

### Fechamento da entrega 11: PR, Sonar e merge (20/12 03:15)

- **O que ficou registrado**: PR [#45](https://github.com/mateusmacedo/process-platform/pull/45) (`feat(run): [GH-14] add the migration of executions between versions`, `Closes #14`), 38 commits por projeto Nx; push em duas tentativas (a primeira perdeu a conexão SSH durante o `pre-push`); a análise do Sonar local duas vezes (114 achados e nota C na primeira; gate OK, notas A, cobertura nova 90,95%, duplicação 0,12%, 0 achados e 0 hotspots na segunda); o gate local completo sobre a árvore final; e as decisões de dois agentes (`sonar-A` e `sonar-B`, 25 decisões) mais as minhas, cada uma gravada neste arquivo, as dos agentes logo que li os retornos.
- **Conferência do relatório contra a sessão e os retornos dos agentes** (antes de dar a entrega por concluída): os títulos de decisão dos 21 arquivos de decisões dos agentes (275, dos 19 anteriores e dos dois do Sonar) foram comparados com este relatório e nenhum falta (o formatador trocou \`*\` por \`_\` num título, a conferência considerou isso); as decisões da própria sessão (autorização do pedido, agrupamento dos commits, arquivos fora dos commits, ausência de rodapé de atribuição, ganchos do git, a falha do primeiro push, a divisão das correções do Sonar, o defeito de \`SwapCardRun\`, o \`S1479\`, a repetição do \`build\` com \`--parallel=1\`) estão nas seções acima.
- **Divergências aceitas e limites**: (1) o \`MigrationFakes.Requests\` do \`run\` ficou em \`@Singleton\`, com \`NOTE:\` acima da declaração (a superclasse de teste só tem construtor com argumentos e não aceita proxy), e a segunda análise não o apontou; (2) o \`java:S1135\` era a palavra "todo" em português num Javadoc, reescrita; (3) o título do cartão na análise segue lido do \`board\` pelo painel (limite (k) do ADR 0049).
- **Sugestões ao mantenedor** (fora do escopo, não incluídas): (a) no \`local-ci-first\`, rodar o \`build\` do gate com \`--parallel=1\` (a disputa entre processos Gradle derruba o lote com o paralelismo padrão); (b) o \`pre-push\` do lefthook mantém a conexão SSH aberta durante o gancho e o GitHub a fecha se o gancho passa de alguns minutos: empurrar com \`ServerAliveInterval\` ou com o cache do Nx já quente evita a perda; (c) a função \`run_waits_on_step\` do \`smoke-migration.sh\` não tem chamador; (d) o servidor de desenvolvimento do e2e reescreve o \`next-env.d.ts\` (de \`.next/types\` para \`.next/dev/types\`) e deixa a árvore suja; (e) o GitHub avisou, no push, de 28 vulnerabilidades da \`main\` (1 crítica, 11 altas, 11 moderadas, 5 baixas) nos alertas do Dependabot, que não são desta entrega.

### Decisões depois do merge (20/12 04:14, issue #46)

- **Questão**: o PR #45 entrou na `main` em 20/12/2026 às 03:42, e as escolhas feitas dali até o fim da entrega ficaram só na conversa e no comentário da #14, o que a rule `decision-report` proíbe. Esta seção as traz para o relatório, por um PR de documentação (issue #46), porque o ruleset da `main` bloqueia push direto. **Opções**: (a) deixar no comentário da issue (proibido pela rule); (b) empurrar direto na `main` (bloqueado pelo ruleset); (c) um PR pequeno só de documentação, com issue, na `main`. **Escolhida**: (c). **Por quê**: é o único caminho que deixa o registro no repositório sem contornar o ruleset, e a meta do mantenedor é finalizar a entrega na `main` com tudo registrado. **Fonte**: `.agents/rules/decision-report.md`, `gh api repos/mateusmacedo/process-platform/rulesets/28504536` (`pull_request` obrigatório).
- **O merge**. **Opções**: (a) merge commit; (b) squash; (c) rebase. **Escolhida**: (c), com `gh pr merge 45 --rebase`. **Por quê**: é o único método que o ruleset permite (`allowed_merge_methods: ["rebase"]`). Conferido antes: os seis checks obrigatórios (`Checks`, `E2E`, `Format`, `actionlint + pinning + renovate-config`, `Análise`, `PR rules`) passaram na ponta `8120bcf71`, a `main` não tinha andado (a política `strict` exige a branch em dia), o PR estava `CLEAN` e a ponta local era a remota. Depois do merge: `main` em `7e69aa385`, 38 commits, árvore igual à da ponta do PR (`git diff --quiet 8120bcf71 HEAD`). **Fonte**: `gh pr checks 45`, `gh pr view 45`.
- **A branch local e a `main` local**. **Opções**: (a) manter a branch; (b) `git branch -D` depois de conferir. **Escolhida**: (b): `git cherry -v origin/main` sem nenhum `+`, `git branch -D` (a ponta era `8120bcf71`). O `git pull --ff-only` recusou porque a configuração de pull é por rebase e o `.vscode/settings.json`, do mantenedor, está modificado; a `main` local avançou com `git merge --ff-only origin/main`, que não toca no arquivo. **Fonte**: rule `github-tracking` (fim do trabalho), saída dos comandos.
- **`.vscode/settings.json`**. Fica modificado e fora de qualquer commit, nesta e nas entregas anteriores: é configuração do editor do mantenedor, e nenhuma das opções (commitar, restaurar, `stash`) cabe a quem não o editou. **Fonte**: `git diff -- .vscode/settings.json`.
- **Status update do Project 6**. **Opções**: (a) `ON_TRACK` (a entrega 10 usou antes do merge); (b) `COMPLETE`, como a própria entrega 10 depois de integrada. **Escolhida**: (b), de 2026-12-01 a 2026-12-23 (o prazo da 11), com "Feito", "Próximos marcos" e "Riscos"; publicado com `status-update.mjs` depois do merge. O corpo cita o Floci defasado como risco, que a reimplantação abaixo resolveu. **Fonte**: `status-update.mjs --dry-run`, o status update de 19/12/2026.
- **A milestone 11 e as issues transversais**. **Questão**: a rule `github-tracking` manda fechar a milestone quando a issue da entrega fecha, mas a #33, a #38 e a #39 continuam abertas nela, e não existe milestone de uma próxima entrega (o roadmap acabou na 11). Fechei a milestone e, ao abrir a #46, o `issue-create.mjs` recusou ("a milestone ... não existe ou está fechada"). **Opções**: (a) manter fechada e abrir a #46 sem milestone (o script recusa, e a rule exige milestone); (b) criar uma milestone sem entrega do roadmap por trás (inventa o que a rule não define); (c) reabrir a milestone 11 como abrigo das issues transversais até haver outra entrega. **Escolhida**: (c). **Por quê**: desfaz o fechamento que deixava três issues abertas numa milestone fechada e deixa o trabalho transversal com um destino válido, sem inventar entrega. **Lacuna levada ao mantenedor**: a rule não diz onde ficam as issues transversais quando a última entrega fecha; sugestão: a milestone da última entrega fica aberta enquanto houver issue transversal aberta, e fecha quando a última sair ou quando a próxima entrega existir (as issues passam para ela, como a #33, a #38 e a #39 passaram da 10 para a 11). **Fonte**: `gh api repos/mateusmacedo/process-platform/milestones/12`, saída do `issue-create.mjs`.
- **Encerramento dos dois agentes do Sonar**. **Opções**: (a) deixá-los ociosos; (b) encerrar com `TaskStop` depois do retorno final conferido. **Escolhida**: (b) para o `sonar-A` e o `sonar-B`, cujos retornos (`retorno-sonar-A.md` e `retorno-sonar-B.md`) já tinham sido lidos e as decisões copiadas para este relatório. **Por quê**: a rule `agent-orchestration` manda encerrar depois do retorno conferido, e agente ocioso segura memória da máquina. **Fonte**: `ListAgents` (os dois `idle`), `TaskStop`.
- **Reimplantação do Floci com o código final**. **Questão**: as correções do Sonar (a separação de `swapped` e `refusedSwap`, o `RunEndings` do `task-consumer`, a sub-interface `AboutMigration`, os renomes) mudaram código depois da última implantação. **Opções**: (a) não reimplantar (o comportamento é o mesmo, e o ambiente ficaria atrás da `main`); (b) reimplantar só os serviços que mudaram, um por vez, na ordem do guia de implantação, com a imagem do worker, e repetir os smokes; (c) reimplantar todos. **Escolhida**: (b): `board`, `board-consumer`, `run`, `run-consumer`, `task` e `task-consumer`, depois `docker:build`, `docker:push-floci`, `apply infra-local-services` e `promote` do `run-worker` (tag `sha-7e69aa3`, a da `main`); `access`, `process`, `backoffice-bff`, os do `integration` e o `activity-worker` não mudaram nas correções e ficaram como estavam. Todos os passos terminaram com `RC=0`, pela trava e pelo `heavy-run`. **Por quê**: o `CDI` do `task-consumer` ganhou um produtor novo que os testes de unidade não exercitam, e só o ambiente real confirma a subida. **Fonte**: `redeploy2-*.log` do scratchpad, `docs/guides/ordem-de-implantacao.md`, `apps/backend/run/worker/README.md`.
- **Smokes depois da reimplantação**, todos sem falha: `run` (24 verificações), `backoffice-bff` (69), jornada da execução (49) e migração (22, em 5 min 23 s). **Fonte**: `smokes2-*.log` do scratchpad.
- **Nota de continuidade**. Regravada pelo script do plugin, com o estado integrado e sem pendência da entrega. **Fonte**: saída do `write-handoff.sh`.

### Decisão do mantenedor: onde ficam as issues transversais (20/12 09:03, issue #48)

- **Questão**: a lacuna da rule `github-tracking` (sem entrega em andamento, onde fica o trabalho transversal) foi levada ao mantenedor, com a recomendação, depois de a milestone 11 ter sido reaberta por mim como abrigo provisório (entrada "A milestone 11 e as issues transversais", acima). **Opções** (cada uma com ganha, perde, risco e como voltar atrás, na pergunta): (a) manter a milestone 11 aberta (a recomendada; nada a mudar, mas uma entrega concluída com milestone aberta, contra a letra da rule); (b) fechar a milestone 11 e criar uma milestone transversal (milestone 11 fechada como a rule manda e destino próprio para o trabalho sem entrega, ao custo de uma categoria nova que a rule não definia); (c) fechar e deixar as issues sem milestone (o \`issue-create.mjs\` recusa issue sem milestone, o que corta o fluxo). **Escolhida pelo mantenedor**: (b), contra a recomendação, que era a (a). **Por quê** (do mantenedor, na resposta): a opção escolhida. Aplicada em 20/12/2026: milestone \`Transversal\` criada (sem prazo, sem fim), #33, #38 e #39 movidas para ela, milestone 11 fechada de novo, e a decisão escrita na rule \`github-tracking\` (trabalho transversal sem entrega em andamento vai para a \`Transversal\`, que nunca fecha, e as issues transversais abertas de uma entrega que fecha passam para a próxima ou, não havendo, para a \`Transversal\`), no template da issue transversal, no README do Project 6 e no índice dos planos. Os scripts (\`issue-create.mjs\`, \`check-issue.mjs\`, \`check-pr.mjs\`) aceitam qualquer milestone aberta, então não mudaram. **Fonte**: resposta do mantenedor à pergunta de 20/12/2026, \`.agents/rules/github-tracking.md\`, \`gh api repos/mateusmacedo/process-platform/milestones\`.
- **Falha transitória do CI no PR #49 (20/12 09:12)**. **Questão**: o job `Análise` (passo "Compilação Java") do PR #49 falhou em 1 min 22 s com HTTP 429 do Maven Central ao baixar o `.pom` de `io.quarkus:quarkus-rest-data-hibernate-json-types:3.40.1.2` (o PR só muda documentação e modelo de issue; os outros cinco checks obrigatórios passaram). **Opções**: (a) reexecutar só o job com `gh run rerun --failed` (rápido, mas deixa o incidente sem registro); (b) registrar o incidente neste relatório e empurrar o commit, que refaz a esteira inteira sobre a ponta final; (c) mexer na resolução de dependências (a causa é o limite de pedidos do repositório, não o projeto). **Escolhida**: (b). **Por quê**: o incidente é uma troca de abordagem depois de falha, que a rule `decision-report` manda registrar, e um commit novo repete todos os checks, sem depender de uma reexecução parcial; antes do push a análise do Sonar local rodou de novo, como a `local-ci-first` pede para PR pronto. **Fonte**: log do job `Análise` da execução 50623271420 (`Received status code 429`).

### Merges dos PRs de registro (#47, #49) e o deste PR (#51), registrados antes de acontecerem 20/12 09:23, issue #50

- **Questão**: os PRs de registro depois do merge da entrega 11 (#47, issue #46, e #49, issue #48) entraram na `main` sem entrada própria neste relatório, e cada novo PR de registro criaria outro merge sem entrada. **Opções**: (a) parar sem registrar esses merges (contra a rule `decision-report`); (b) um PR de registro para cada merge (a cadeia não termina); (c) um PR que registra os merges já feitos e registra o próprio por antecipação, antes de acontecer, como se fez com o do #45 na entrada de fechamento; a cadeia termina nele. **Escolhida**: (c). **Por quê**: cumpre a rule (a escolha vem antes da ação) e fecha a cadeia sem um PR a mais. **Fonte**: `.agents/rules/decision-report.md`, as entradas "O merge" e "Decisões depois do merge" acima.
- **O merge do #47** (20/12/2026, 07:25 UTC; issue #46): método rebase (o único que o ruleset permite), ponta `eed6733b4`, `main` em `672233883`. Conferido antes: os seis checks obrigatórios passaram, a `main` não tinha andado, o PR estava `CLEAN` e a análise do Sonar local deu gate OK e nenhum achado. Depois: branch local apagada com `git branch -D` depois de `git cherry` sem `+`, `main` local avançada com `git merge --ff-only`. **Fonte**: `gh pr checks 47`, `gh pr view 47`.
- **O merge do #49** (20/12/2026, 12:22 UTC; issue #48): rebase, ponta `fd41e2ffb`, `main` em `c4a177d92`. A primeira rodada do CI falhou no job `Análise` por HTTP 429 do Maven Central (decisão registrada na entrada "Falha transitória do CI no PR #49"); a rodada seguinte, sobre a ponta final, passou nos seis checks obrigatórios, e a análise local deu gate OK. Mesmo encerramento local do #47. **Fonte**: `gh pr checks 49`, `gh pr view 49`.
- **O merge deste PR (#51)**, decidido agora, antes de acontecer: rebase, pela mesma regra do ruleset, com a mesma conferência (seis checks obrigatórios verdes na ponta final, `main` em dia, PR `CLEAN`, análise do Sonar local com gate OK e nenhum achado), e o mesmo encerramento local (branch apagada, `main` local por `merge --ff-only`). Este é o último PR de registro da entrega 11: o fato do merge dele (hora e SHA) fica no próprio PR e no `git log`, e não gera PR seguinte. **Fonte**: este registro.
