# 03. Execução e vínculo (percurso completo de um cartão)

Estado: não iniciada | Depende de: 01, 02 | Itens do levantamento: 2, 8 (cancelar, e pausar e retomar por paridade), 9 (subprocesso como cópia congelada), 10 (tarefa decidida pela API)

## Objetivo

Fechar a entrega 1 da proposta (seção 9): publicar uma versão com tarefa humana, vinculá-la ao quadro, mover um cartão, decidir a tarefa e ver o destino e a timeline no quadro e na tela de execução; publicar outra versão durante a espera e conferir que a execução em curso continua na versão dela. A execução passa inteira para o Step Functions, com início transacional (`runId` reservado), outbox, SQS, adaptadores e `ApplyMilestone`. O motor do navegador sai do painel nesta entrega, com paridade dos 18 tipos de nó (P07).

## Estado atual (com evidência: caminho de arquivo)

- Motor no navegador: `apps/frontend/backoffice/src/shared/process/engine*.ts` (fluxo, junções, prazos, regras, alcance), `run.ts`, `run-data.ts`, `board-run*.ts`, `plan.ts`; tipos que resolvem por "concluir" ou "escolher" em `engine-kinds.ts` (tarefa, tarefa humana, atividade automática, mensagem e temporizador são concluídos por uma pessoa; decisão, decisão inclusiva, espera por evento e aprovação, escolhidos).
- Vínculo e marcos no painel: `apps/frontend/backoffice/src/app/(painel)/quadro/model/start-bindings.ts`, `milestone-moves.ts`, `lane-guard.ts`, `binding-guards.ts`, `stored-bindings.ts`, `process-run.ts`, `process-versions.ts` (versão congelada no cartão). Testes: `quadro/kanban-process*.spec.tsx`, e2e `apps/frontend/backoffice-e2e/src/process-runs.spec.ts`.
- Lacunas no painel (item 2): vínculo não versionado; remover coluna referenciada não é barrado; arquivar cartão em execução não exige cancelamento.
- Pausar, retomar e cancelar no motor do painel, com e2e só de cancelar (item 8).
- Subprocesso aponta versão publicada fixa e roda uma cópia congelada, até 5 níveis, sem e2e (item 9).
- Tela de execuções e diagrama: `processos/execucao` (ADR 0017), lendo as execuções dos documentos dos quadros (`shared/process/board-runs-http.ts`).
- Depois da 01 e da 02 (P06): as execuções moram nos campos de transição do cartão no `workflow`; a versão publicada vem da API e é compilada no navegador.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Contextos `board` (vínculo e marcos), `run` (execução) e `task` (tarefa humana mínima; a caixa completa é a 04).

- Modelo: `BoardBindingVersion` (gatilho `card.enteredColumn` com origem humana, marcos para colunas por ID estável, colunas protegidas, `manualColumnChangesDuringRun`, `maxActivePrimaryRunsPerCard` = 1; proposta, seção 3); `ProcessRun` com `lifecycle` (início pendente, ativa, pausada, em cancelamento, encerrada) e `Activation`; `HumanTask` mínima (`HumanTask.decide(...)`); comandos `StartProcessRun` e `ApplyMilestone`.
- Portas: `Bindings`, `Runs`, `Tasks`, `ExecutionEngine` (iniciar por ARN de versão com nome idempotente, parar, descrever, enviar sucesso ou falha de token), `Outbox`.
- Adaptadores Lambda (forma conforme a P12): publicador da outbox (DynamoDB Streams), adaptador de execução (fila `run-commands`), adaptador de tarefas (fila `task-dispatch`), adaptador de marcos (fila `milestone-commands`), avaliador CEL invocado pela máquina (P09), remetente de callbacks, reconciliador por agenda.
- Rotas:

| Rota                                                                                  | Permissão                      | Retorno e erros                                                                              |
| ------------------------------------------------------------------------------------- | ------------------------------ | -------------------------------------------------------------------------------------------- |
| `GET /v1/boards/{id}/bindings`, `PUT /v1/boards/{id}/bindings/{key}`                  | `boards:read`, `boards:update` | `422 binding_invalid` (versão não publicada, marco sem destino válido)                       |
| `POST /v1/cards/{id}/moves` (já existe)                                               | `boards:update`                | `200` com `runId` reservado e `startPending`; `409 card_guarded_column` com `allowedActions` |
| `POST /v1/cards/{id}/runs`                                                            | `executions:start`             | `202`; `409 card_has_active_run`                                                             |
| `GET /v1/runs/{id}`, `GET /v1/cards/{id}/runs`, `GET /v1/workspaces/{ws}/runs?state=` | `executions:read`              | ciclo de vida, ativações em curso, resultado, versão                                         |
| `POST /v1/runs/{id}/cancellations`                                                    | `executions:manage`            | `202`; `409` se já encerrada                                                                 |
| `POST /v1/runs/{id}/pauses`, `POST /v1/runs/{id}/resumptions`                         | `executions:manage`            | `202` (paridade: pausa bloqueia decisões; a pausa em ponto seguro é da 06)                   |
| `GET /v1/workspaces/{ws}/tasks?state=open`, `GET /v1/tasks/{id}`                      | `tasks:read`                   | lista simples por workspace (a caixa da pessoa é a 04)                                       |
| `POST /v1/tasks/{id}/decisions`                                                       | `tasks:complete`               | recibo e estado de entrega ao motor; `409 task_closed`, `409 run_paused`                     |
| `POST /v1/cards/{id}/archive` (já existe)                                             | `boards:update`                | `409 card_has_active_run`                                                                    |
| `DELETE /v1/boards/{id}/columns/{columnId}` (já existe)                               | `boards:update`                | `409 column_in_use` (referenciada por versão de vínculo em uso)                              |

- Esquemas em `packages/contracts`: `StartProcessRun.v1`, `ApplyMilestone.v1`, `task.dispatched.v1`, `task.decided.v1`, `run.closed.v1` e `card.moved.v1` com `origin`.

### BFF (rotas, allowlist, o que repassa)

- Allowlist das rotas da tabela acima sob `/panel-api/v1/*`, com `Idempotency-Key`, `If-Match`, `ETag` e `Location`. Nada de regra.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Configuração do vínculo nas configurações do quadro: tipo de cartão, versão publicada, coluna de início, destino de cada marco, colunas protegidas. Estados: carregando, sem versões publicadas ("Publique o processo antes de vincular"), erro `binding_invalid` por campo.
- Seção de processo do cartão lendo a execução da API, com os estados da proposta (seção 1): "movimento salvo", "início do processo pendente", "aguardando sua decisão", "falha ao executar", cada um com causa, última mudança e próxima ação. Decidir, cancelar, pausar e retomar pela API.
- Tela "Execuções" (`/processos/execucao`) e o diagrama (ADR 0017) lendo `GET /v1/workspaces/{ws}/runs` e `GET /v1/runs/{id}`. Item de menu com `permission: 'executions:read'`.
- Tela "Tarefas" (`/processos/tarefas`) passa a ler `GET /v1/workspaces/{ws}/tasks` (o filtro manual continua até a 04).
- Arraste incompatível devolve a ação disponível (`allowedActions`).

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2 (`infra-local-data`): filas `run-commands`, `task-dispatch`, `milestone-commands` e as DLQs; barramento de domínio se a 01 não o criou. SSM `workflow/<fila>/{url,arn}`, `events/domain-bus/{name,arn}`.
- L1: a role das máquinas (02) ganha permissão nas filas e na Lambda avaliadora, pelos ARNs do SSM.
- `serverless.yml` do `workflow`: as Lambdas e gatilhos da lista acima, a agenda do reconciliador e da varredura da outbox, `states:StartExecution`, `StopExecution`, `DescribeExecution`, `SendTaskSuccess`, `SendTaskFailure` restritas ao prefixo; publica o ARN da Lambda avaliadora em `workflow/cel-evaluator/arn` para a ASL.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai: o motor inteiro (`shared/process/engine*.ts`, `run*.ts`, `board-run*.ts`, `plan.ts`, `plan-parse.ts`, `engine-test-*.ts`), `processos/model/plan-compile.ts`, `shared/process/expression.ts` e `cel-expressions.ts` (com `@bufbuild/cel` saindo do catálogo do pnpm se ninguém mais usar), `quadro/model/start-bindings.ts`, `milestone-moves.ts`, `lane-guard.ts`, `binding-guards.ts`, `stored-bindings.ts`, `stored-process.ts`, `process-run.ts` e a lógica de `process-*.ts`, `step-*.ts`, `pending-steps.ts`, `delegated-step.ts`, `completion.ts`, as regras `doneWaitsProcess` e `processEndMovesCard` (passam ao backend), a leitura de execuções dos documentos (`board-runs-http.ts`, `board-runs-source.ts`, `run-view-store.ts`).
- Saem os campos de transição (P06) do contrato e do painel.
- Muda: ADR 0017 (fonte do diagrama passa a ser a API), ADR 0019 (onde as expressões são avaliadas), `apps/frontend/backoffice/AGENTS.md`.

## Fora de escopo

- "Aguardando vaga" no marco com a coluna cheia (05): nesta entrega o movimento pedido pelo processo **ignora o WIP rígido**, como o motor do navegador faz hoje, e isso fica escrito como lacuna até a 05.
- Caixa da pessoa logada, assumir, atribuição por papel, prazo e expiração (04).
- Sinais externos, temporizador real, pausa em ponto seguro, intervenções, subprocesso como execução filha (06).
- Execução real de atividades automáticas (07): continuam concluídas por uma pessoa (ADR 0019).
- Tempo real (08): a tela relê ao voltar para a aba e após cada comando.

## Passos

- [ ] 03.1 Resolver com o mantenedor P07, P09 e P12 (se ainda aberta). Pronto quando as escolhas estão no Registro e no ADR do motor.
- [ ] 03.2 Inventário do que sai do painel (lista acima) e dos testes que cobrem cada comportamento, incluindo `process-runs.spec.ts` e os `kanban-process*.spec.tsx`. Pronto quando a seção "Retirada do TypeScript" virou tabela e cada comportamento tem um teste de destino no backend ou no painel.
- [ ] 03.3 Infra L2: filas, DLQs e barramento, com SSM. Pronto quando `plan` e `apply` de `infra-local-data` passam e as filas aparecem no Floci.
- [ ] 03.4 Esquemas de comandos e eventos em `packages/contracts`. Pronto quando o `validate` do projeto `contracts` passa com exemplos válidos e inválidos.
- [ ] 03.5 Núcleo `board`: `BoardBindingVersion` e as regras de gatilho, marcos e colunas protegidas. Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 03.6 Rotas de vínculo: ativar exige versão publicada e destinos válidos para os marcos (proposta, seção 4, última frase de "Publicação"); cada ativação grava uma nova versão do vínculo. Pronto quando os testes cobrem `binding_invalid` por motivo.
- [ ] 03.7 Núcleo `run` e `task`: `ProcessRun`, `Activation`, `HumanTask` mínima. Pronto quando os testes de estado cobrem cada transição do ciclo de vida.
- [ ] 03.8 Início transacional: no `MoveCard` de origem humana para a coluna de gatilho, a mesma transação reserva o `runId` (condição de não haver execução ativa), fixa a versão do vínculo e grava `StartProcessRun` na outbox; início manual com a mesma reserva. Pronto quando os testes cobrem a reserva, a recusa da segunda e a resposta com `startPending`.
- [ ] 03.9 Publicador da outbox por Streams, com marcação de envio e varredura agendada das pendências. Pronto quando o teste de integração com o Floci mostra o comando na fila e, com o publicador desligado, a varredura o envia depois.
- [ ] 03.10 Adaptador de execução: `StartExecution` pelo ARN da versão com nome igual ao `runId` e entrada imutável; reconciliação de `ExecutionAlreadyExists`; falha visível no cartão com ação de tentar de novo (proposta, seção 7, primeira linha). Pronto quando o teste de integração entrega o mesmo comando duas vezes e uma execução só existe.
- [ ] 03.11 Avaliador CEL (P09) chamado pela máquina, com a regra que não decide levando a escolha a uma pessoa (ADR 0019). Pronto quando a decisão automática e a que cai para pessoa passam no Floci.
- [ ] 03.12 Adaptador de tarefas: cada `task.dispatched` vira `HumanTask` ligada à ativação, ao cartão e ao token, que fica só no item técnico e nunca na resposta nem no log (proposta, seção 8). Pronto quando o teste confere que nenhuma rota devolve o token.
- [ ] 03.13 Decisão: `POST /v1/tasks/{id}/decisions` grava a decisão e o callback pendente na mesma transação; o remetente chama `SendTaskSuccess` e reconcilia resposta perdida; decisão tardia vira "superada". Pronto quando os testes cobrem duas pessoas decidindo ao mesmo tempo (uma vence) e a repetição da decisão.
- [ ] 03.14 Marcos: `ApplyMilestone` resolve a coluna pela versão fixada do vínculo, move com `origin=workflow` (sem reativar o gatilho humano) e confirma o token depois do movimento gravado. Pronto quando o teste de integração mostra o cartão na coluna do marco e o processo seguindo só depois.
- [ ] 03.15 Colunas protegidas e movimento manual durante a execução: `409 card_guarded_column` com as ações do processo; reordenar e editar campos permitidos continua livre. Pronto quando os testes cobrem cada caso da tabela da proposta (seção 3, "Movimento manual e retorno automático").
- [ ] 03.16 Arquivar cartão em execução exige cancelamento (`409 card_has_active_run`); coluna referenciada por versão de vínculo em uso não sai (`409 column_in_use`). Pronto quando os dois testes passam (fecha as lacunas do item 2).
- [ ] 03.17 Encerramento: `run.closed` libera a reserva só se o `runId` ainda corresponder; resultado nomeado (`aprovado`, `devolvido`); regras `doneWaitsProcess` e `processEndMovesCard` no backend. Pronto quando o teste cobre a devolução, o novo início com outro `runId` e a reserva que não é liberada por execução antiga.
- [ ] 03.18 Cancelamento: registra quem pediu e o motivo, para a execução, invalida tarefas abertas. Pronto quando o teste de integração cancela uma execução esperando tarefa e a tarefa fica fechada.
- [ ] 03.19 Pausa e retomada por paridade (P07): pausada recusa decisões (`409 run_paused`) e retoma preservando as concluídas. Pronto quando os testes cobrem pausa, decisão recusada e retomada.
- [ ] 03.20 Reconciliador: execuções sem estado terminal confirmado são conferidas no motor (evento nativo de mudança de status, se a prova da 00 o confirmou; senão, consulta agendada). Pronto quando o teste mostra uma execução encerrada no motor e aberta no registro sendo corrigida.
- [ ] 03.21 Consultas: execução, execuções do cartão, execuções e tarefas do workspace; atividade do cartão com os fatos da execução (timeline). Pronto quando os testes cobrem paginação e o conteúdo da timeline.
- [ ] 03.22 Retirar os campos de transição (P06) do backend e do contrato. Pronto quando o OpenAPI não os tem e os dados locais foram recriados (beta).
- [ ] 03.23 Contrato, implantação e smoke do percurso completo: script que publica uma versão com tarefa humana, vincula, move o cartão, decide e confere a coluna final, com token de teste. Pronto quando `pnpm nx smoke workflow` passa no Floci.
- [ ] 03.24 Recuperação: testes de integração que reentregam início, marco e decisão e conferem um único efeito (proposta, seção 9, entrega 3, primeira parte). Pronto quando os três passam.
- [ ] 03.25 BFF: allowlist das rotas novas. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 03.26 Painel: configuração do vínculo pela API. Pronto quando os testes da tela cobrem carregando, sem versões, erro por campo e sucesso.
- [ ] 03.27 Painel: seção de processo do cartão, ações e estados da proposta (seção 1), pela API; arraste incompatível mostra a ação disponível. Pronto quando os testes de unidade passam com o cliente simulado na porta.
- [ ] 03.28 Painel: execuções, diagrama (ADR 0017) e tarefas pela API; `permission` nos itens "Execuções" e "Tarefas"; ações com `executions:start`, `executions:manage` e `tasks:complete`. Pronto quando os testes de tela cobrem quem tem e quem não tem cada permissão.
- [ ] 03.29 Retirada (D2) do que o inventário marcou; atualizar `apps/frontend/backoffice/AGENTS.md`, o status dos ADRs 0017 e 0019 e os guias. Pronto quando `rg` não acha referência ao motor do navegador e `pnpm nx test backoffice` passa.
- [ ] 03.30 E2E (P05): os fluxos de `process-runs.spec.ts` e do cartão com processo reescritos sobre o novo contrato, mais o e2e de subprocesso que faltava (item 9). Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 03.31 Build nativo do `workflow`, uma vez e sozinho, para conferir que compila com as Lambdas novas: `pnpm nx build workflow -c prod`, depois `./gradlew --stop`. Pronto quando o zip nativo sai e o tamanho e o tempo ficam no Registro.
- [ ] 03.32 Conferência pela tela, no navegador, com o Floci: o roteiro inteiro da entrega 1 (seção 9), incluindo publicar a versão nova durante a espera e conferir que o cartão em curso continua na anterior. Pronto quando cada passo foi visto e anotado no Registro, e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core'
~/.claude/bin/heavy-run 'pnpm format:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy workflow
pnpm nx smoke workflow
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

Os testes de integração com o Floci ficam em arquivos separados (rule `testing-conventions`) e rodam com o Floci no ar, por target próprio a criar no `workflow` (por exemplo `integration-test`), também via `heavy-run`.

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Entrega 1 da seção 9 demonstrada pela tela no Floci, inclusive a versão do cartão em curso preservada após nova publicação.
- Reentrega de início, marco e decisão produz um único efeito confirmado (parte da entrega 3).
- As lacunas do item 2 fechadas: vínculo versionado, coluna referenciada barrada, arquivamento exige cancelamento.
- Nenhuma execução roda mais no navegador; os 18 tipos de nó executam no motor com a semântica atual.

## Riscos e como voltar atrás

- **Maior entrega do programa** (32 passos). Se crescer além disso, separar "vínculo e início" de "tarefa, marcos e encerramento", cada metade com tela; o motor do navegador só sai quando as duas estiverem prontas.
- **Paridade (P07)**: um tipo de nó que a ASL não represente bem (por exemplo, a decisão inclusiva com junção) pode exigir desenho especial; o teste de equivalência da 02 aponta cedo.
- **Partida a frio de várias Lambdas Quarkus JVM no Floci** pode deixar o percurso lento localmente; medir no smoke e registrar.
- **Custo por transição** na AWS (proposta, seção 8): a avaliação CEL em Lambda acrescenta transições; medir na 08.
- Voltar atrás: até o passo 03.29, o motor do navegador continua no código e os campos de transição podem ser religados; depois, `git revert` dos commits da entrega e recriação dos dados locais.

## Decisões pendentes (com recomendação)

- **P07** escopo de execução: (recomendado) paridade com os 18 tipos de nó do painel, com a semântica atual (atividade automática, mensagem, temporizador e espera por evento concluídos por pessoa via callback; subprocesso como cópia congelada embutida; pausa por bloqueio de decisões). Alternativa: só o subconjunto da entrega 1 da proposta, com a publicação recusando os demais tipos até a 05 e a 06 (lacuna para quem já usa esses tipos).
- **P09** CEL na execução: (recomendado, se a P48 escolher o Step Functions) Lambda avaliadora em Java com a mesma porta do simulador, seguida de `Choice` sobre o resultado; uma implementação da linguagem. Alternativa: traduzir CEL para JSONata da ASL (sem Lambda, menos transições), com risco de dialeto divergente e suporte do Floci não conferido. Com Operaton ou Temporal, a CEL roda no mesmo processo do motor, pela porta `ExpressionEngine`, e a Lambda avaliadora deixa de existir.
- **P12**: ver 00.14; depende também da P49 (com o `workflow` em container, os consumidores usam o driver de container do ADR 0008).
- **P48** motor de execução (decidido na 00): esta entrega foi escrita para o Step Functions (`StartExecution` pelo ARN da versão, callback `.waitForTaskToken`, `SendTaskSuccess`, reconciliador por evento de status). O adaptador da porta `ExecutionEngine` e as intervenções dependem da P48: com Operaton, a tarefa humana é a user task do BPMN, os marcos e os sinais usam mensagens e sinais nativos e a modificação de instância cobre mover e repetir passo (06); com Temporal, a tarefa humana e os marcos usam sinais e updates sobre o workflow interpretador, e a pausa é nativa. Se a P48 não for o Step Functions, o primeiro passo da entrega é revisar 03.9 a 03.20 e a seção de infra conforme o ADR do motor (00.11); as regras do núcleo (`board`, `run`, `task`), a outbox, as rotas e as telas não mudam. Candidatas da pesquisa: `pesquisa-open-source.md`.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: dependência da P48 (motor) anotada no adaptador de execução, nas intervenções, na P09 e na P12 (esta também da P49); nenhum passo mudou.
