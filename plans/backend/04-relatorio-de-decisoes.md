# Entrega 04: relatório de decisões

Relatório pedido pelo mantenedor em 12/12/2026, às 01:23 (os horários com "~" foram corrigidos às 01:58: as entradas tinham horários estimados à frente do relógio; a ordem das entradas é a ordem real das escolhas): a entrega 04 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. O progresso de cada passo continua no "Registro" de [04-tarefas-humanas.md](./04-tarefas-humanas.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                                                               | Escolha                                                                                                                                 |
| ----------- | --------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| 12/12 01:23 | Como conduzir a entrega 04                                            | "Seguir até finalizar a entrega adotando os caminhos recomendados", registrando tudo neste arquivo                                      |
| 12/12 01:23 | Pendências que bloqueiam a 04                                         | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                  |
| 12/12 05:31 | Commit, push e PR da entrega                                          | Commit, push e PR (a recomendação): commits agrupados por projeto, em Conventional Commits, e o PR pelo `pr-create.mjs` com `Closes #7` |
| 12/12 10:28 | Os dois achados do SonarCloud e o relatório depois do merge do PR #34 | Ficam sem commit e entram no commit da próxima branch (entrega 05)                                                                      |
| 12/12 10:29 | Fechamento da 04 (milestone, status update, README, branch local)     | Fazer agora (a recomendação); o que fica sem commit entra no commit da branch da 05                                                     |

## Pendências do programa resolvidas pela recomendação

| Passo | Pendência                       | Escolha                                                                                                                           |
| ----- | ------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| 04.1  | P15: o que é "grupo"            | O papel do workspace (do `access`), gravado pelo ID; nenhum grupo novo no provedor                                                |
| 04.1  | Política de expiração padrão    | Seguir o caminho de vencimento desenhado (porta `expired`), obrigatório quando há prazo                                           |
| 04.1  | P53: formulário por JSON Schema | Deixa de bloquear a 04 (o formulário da tarefa saiu na 03.28c e a 04 não o muda); passa a bloquear a 07, com a premissa corrigida |

## Escolhidas pelo assistente, pelo caminho recomendado

### Início (12/12 01:27): onde ficam as alterações sem commit da #33

- **Questão**: o checkout principal está na `main` com o `plans/backend/README.md` e o `plans/backend/03-relatorio-de-decisoes.md` alterados e sem commit (fechamento da 03), que o mantenedor mandou para o PR da [#33](https://github.com/mateusmacedo/process-platform/issues/33) em 11/12, às 20:43. A 04 precisa de uma branch nova a partir da `main`.
- **Opções**: 1) levar as duas alterações para uma worktree interna da branch `chore/GH-33-pending-sonar-findings` (`.claude/worktrees/GH-33-pending-sonar-findings`) e fazer a 04 no checkout principal, numa branch nova da `main`: ganha a 04 com `node_modules`, caches do Gradle, `.env` e Floci já prontos; perde: os dois PRs mexem no README do programa (tabela e Registro), e o segundo a entrar resolve o conflito no rebase. 2) fazer a 04 numa worktree nova e deixar a #33 no checkout principal: ganha o checkout principal intocado; perde uma instalação nova de dependências e de configuração local numa cópia nova, com o custo de disco e memória que a rule global `resource-safety` manda evitar. 3) levar as alterações para a branch da 04: perde a decisão do mantenedor (elas entram no PR da #33) e mistura as duas entregas num PR. 4) commitar as alterações na branch da #33 agora: não está autorizado (commit só com pedido explícito).
- **Escolhida**: 1.
- **Por quê**: a rule global `worktrees` manda a cópia de trabalho paralela para `.claude/worktrees/`, e a #33 só tem arquivos Markdown, que não pedem instalação; a 04, que roda Gradle, Nx, Floci e e2e, fica onde tudo já está pronto. O conflito no README é de duas linhas e previsível.
- **Fonte**: `git status --short` e `git branch --list` às 01:25 (a branch `chore/GH-33-pending-sonar-findings` existe em `129ceeab`, sem commits próprios); decisão do mantenedor no [relatório da 03](./03-relatorio-de-decisoes.md) ("O README e o relatório entram no mesmo PR da #33").

### Início (12/12 01:27): datas da #7 no Project com o começo um dia antes

- **Questão**: o Project 6 tem a #7 com início em 13/12 e fim previsto em 14/12; o trabalho começa em 12/12, às 01:27.
- **Opções**: 1) manter as datas do Project e das milestones e anotar o começo real no Registro: ganha o cronograma que o mantenedor aprovou, sem status update de mudança de cronograma; perde a data de início real no Project. 2) mudar o início da #7 para 12/12: ganha o Project fiel ao dia de início; perde: é mudança de cronograma, e antecipar a 04 e as seguintes foi decisão do mantenedor nas outras vezes. 3) antecipar a 04 e as seguintes em um dia: perde o mesmo, em escala maior.
- **Escolhida**: 1.
- **Por quê**: em 11/12, às 20:43, ao fechar a 03 um dia antes, o cronograma ficou sem mudança, porque antecipar é escolha do mantenedor (relatório da 03, "status update"); o mesmo critério vale aqui. Se a 04 também fechar antes, o status update de fechamento diz isso.
- **Fonte**: `gh project item-list 6` às 01:25 (#7: `Todo`, P2, estimativa 8, de 13/12 a 14/12); tabela do cronograma em `plans/backend/README.md`.

### 04.1 (12/12 ~01:36): fonte do estado atual para o realinhamento

- **Questão**: o plano 04 foi escrito para um serviço só (`workflow`) e para o Step Functions; antes de reescrevê-lo, de onde tirar o estado real depois da 03.
- **Opções**: 1) três agentes de leitura em paralelo, cada um com um escopo exclusivo (`task` e `run`; `process`, `access` e infra; painel, BFF e e2e): ganha o levantamento em minutos sem encher o contexto principal; perde a conferência direta de cada linha, que fica para os passos. 2) ler tudo no contexto principal: ganha a leitura própria; perde boa parte do contexto da sessão numa entrega de 17 passos.
- **Escolhida**: 1.
- **Por quê**: rule global `ferramentas` (exploração de mais de 3 arquivos vai para subagente) e rule `agent-orchestration` (até 3 agentes, listas exclusivas, só leitura não valida nada).
- **Fonte**: retornos dos agentes entre 01:33 e 01:35, gravados resumidos em `/tmp/claude-1000/s/325280143504/scratchpad/04/` (`inv-backend.md`, `inv-process-access.md`, `inv-front.md`); os agentes eram só de leitura e não tomaram decisões.

### 04.1 (12/12 ~01:38): realinhamento do plano aos quatro serviços e ao Temporal

- **Questão**: o plano cita o serviço `workflow`, a ASL (`TimeoutSeconds`, `Catch` de `States.Timeout`), a "projeção da 01", a tabela "do `workflow`" e rotas fora do workspace; nada disso existe depois da 00 a 03.
- **Opções**: 1) reescrever o escopo, os passos e a validação para os donos reais: `task` (tarefa, atribuição, elegibilidade, assumir, prazo), `process` e `process-graph` (catálogo e interpretador), `run` (despacho e temporizador no workflow do Temporal), `board` (responsável do cartão no pedido de início), tabela `process-platform-local-task` em `infra-local-data` (L2), e manter os 17 passos com o mesmo número e o mesmo "pronto quando" sempre que couber: ganha o histórico dos passos e um plano executável; perde a comparação literal com o texto antigo, que fica no git. 2) acrescentar um passo de tradução e manter o texto antigo: ganha nada que o git não guarde; perde um plano que contradiz o código.
- **Escolhida**: 1 (o índice do programa manda cada entrega rever no primeiro passo a divisão em quatro serviços e trocar `workflow` pelo dono de cada parte, "como já faz com a P48"; a issue #7 diz o mesmo: "revisto no primeiro passo para os quatro serviços e para o Temporal").
- **Por quê**: é a recomendação escrita no índice e na issue; a 02 e a 03 fizeram o mesmo no primeiro passo.
- **Fonte**: `plans/backend/README.md` ("Nomes e fronteira"); corpo da #7; inventários do 04.1.

### 04.1 (12/12 ~01:38): P15, o que é "grupo" na atribuição

- **Opções**: 1) o papel do workspace (do `access`) faz o papel de grupo, gravado pelo `RoleId`: ganha nenhum conceito novo e a gestão de papéis que já tem tela; perde grupos que atravessem workspaces. 2) grupos do provedor (Cognito): perde a porta de administração do provedor, que só nasce na 09, e o Cognito hoje só tem `platform-admins` (ADR 0021).
- **Escolhida**: 1 (recomendada no índice e no plano).
- **Por quê**: recomendação registrada; o nome do papel muda pelo `PUT /roles`, por isso a referência é o ID, nunca o nome.
- **Fonte**: `plans/backend/README.md` (P15); plano 04 ("Decisões pendentes"); `infra/terraform/envs/local/platform/identity.tf:36-41`; `apps/backend/access/README.md:20`.

### 04.1 (12/12 ~01:38): política de expiração padrão e a política "reatribuir"

- **Questão**: o plano recomenda "seguir o caminho de vencimento desenhado, obrigatório quando há prazo" e lista também "reatribuir" como política; o temporizador real do Temporal não existe (a 03 deixou o temporizador para a 06.4).
- **Opções**: 1) o prazo da tarefa humana e da aprovação (`dueIn`, que já existe) passa a valer, com um temporizador no workflow; o caminho de vencimento é a porta `expired` do próprio nó, que só existe com o prazo preenchido (o padrão que a espera por evento já usa com o `deadline`), e a validação exige que ela esteja ligada; "reatribuir" passa para a 06, junto da política "abrir intervenção": ganha uma regra só, que reaproveita o catálogo e o interpretador, e cabe no prazo da entrega; perde, até a 06, a reatribuição automática no vencimento (a manual, com `tasks:assign`, entra nesta entrega). 2) as duas políticas agora, com um campo de política e uma mensagem nova do `run` para o `task` (reatribuir sem fechar a etapa): ganha o escopo inteiro do plano; perde mais um contrato e um laço de prazo renovado, numa entrega de dois dias. 3) caminho de vencimento pela exceção presa ao nó com gatilho de tempo: perde a clareza, com dois prazos (o `dueIn` e o `timeout` da exceção) para a mesma etapa.
- **Escolhida**: 1.
- **Por quê**: segue a recomendação do plano (seguir o caminho, obrigatório quando há prazo) e reaproveita o padrão existente (`PortSpec` de `expired` condicionada a um campo, `NodeTypes.java:72`, `Ports.java:73`; `RunSignals.deadline` já escolhe `expired` na espera por evento). A reatribuição automática pede o mesmo campo de política que a 06 vai criar para "abrir intervenção"; criar o campo duas vezes custa mais do que esperar a 06.
- **Corte de escopo**: "reatribuir" como política de expiração sai da 04 e entra na 06 (anotado no plano 06).
- **Fonte**: plano 04 ("Decisões pendentes" e "Fora de escopo"); plano 06 (linha 32); `packages/process-graph/.../RunSignals.java:33-51`.

### 04.1 (12/12 ~01:38): P53, formulário da tarefa por JSON Schema

- **Questão**: o índice diz que a P53 (JSON Schema 2020-12 e RJSF no painel) bloqueia a 04; a recomendação pede, antes de adotar, a paridade entre `ajv` e `networknt`, mensagens em PT-BR, acessibilidade e widgets do CoreUI, e conta com a CEL no painel pelo `@bufbuild/cel`.
- **Opções**: 1) adotar agora: trocar o formato `StepField` por JSON Schema no contrato, no `task` e no painel, com RJSF e a prova de paridade: ganha um formato só com os campos do cartão (ADR 0035); perde dois a três dias para refazer o que a 03.28c entregou e testou, sem mudança visível para quem decide. 2) registrar que a P53 deixa de bloquear a 04 e passa a bloquear a 07 (formulário gerado do esquema de entrada da atividade, onde o JSON Schema é a entrada natural), com a premissa corrigida: ganha a 04 focada na atribuição, no assumir e no prazo; perde a convivência dos dois formatos até a 07.
- **Escolhida**: 2. Não é desvio da recomendação, porque a recomendação continua de pé; o que mudou é o motivo do bloqueio. A P53 bloqueava a 04 porque o formulário da tarefa nasceria aqui, e ele nasceu na 03.28c (`StepField`, valores iniciais em CEL no despacho).
- **Por quê**: a premissa da CEL no painel caiu com a revisão do ADR 0019 em 11/12 (CEL só no backend, `docs/adr/0019-...md:3,20`), e a recomendação exige provas que nenhum passo da 04 prevê.
- **Fonte**: `plans/backend/README.md` (P53); plano 04 (P53); `plans/backend/pesquisa-open-source.md:101-102,177`; inventário do 04.1 (`StepField.java:7-21`, `TaskForm.java:13-31`, `pnpm-workspace.yaml` sem RJSF).

### 04.1 (12/12 ~01:38): rotas sob o workspace

- **Opções**: 1) `GET /v1/workspaces/{ws}/me/tasks`, `POST /v1/workspaces/{ws}/tasks/{id}/claims`, `DELETE /v1/workspaces/{ws}/tasks/{id}/claims/current` e `POST /v1/workspaces/{ws}/tasks/{id}/assignments`: ganha o padrão da P04 e do ADR 0033, e o BFF, o `serverless.yml` do BFF e o roteamento do e2e sem mudança de forma; perde o texto do plano. 2) as rotas do plano (`/v1/me/tasks?workspaceId=`, `/v1/tasks/{id}/...`): perde a P04 e o ADR 0033 e pede rota nova no API Gateway do BFF. 3) filtro `?assignee=me` na lista do workspace: ganha uma rota a menos; perde a separação entre a caixa da pessoa (índice por responsável) e a lista do quadro (índices por workspace e por quadro).
- **Escolhida**: 1.
- **Por quê**: a P04 (decidida em 02/12) põe o workspace em todas as rotas; o inventário mostrou que rotas fora de `/panel-api/v1/workspaces/{proxy+}` nem chegam à Lambda do BFF.
- **Fonte**: `plans/backend/README.md` (P04); `docs/adr/0033-...md:14`; `apps/backend/backoffice-bff/serverless.yml:109-111`.

### 04.1 (12/12 ~01:38): forma da atribuição e responsável do cartão

- **Opções**: 1) campo novo `assignee` na tarefa humana e na aprovação, com três formas: papel (`RoleId`), pessoa (`PersonId`) e responsável do cartão; o `role` em texto (raia e rótulo) continua só descritivo; sem `assignee`, a tarefa é de qualquer membro com a permissão (o comportamento de hoje); o responsável do cartão viaja no `run.start-requested.v1` (campo opcional), e o `run` o resolve para pessoa no despacho: ganha versões publicadas e raias sem migração e nenhuma consulta ao `board` (ADR 0040: "Ninguém consulta o `board`"); perde a troca do responsável do cartão durante a execução, que não alcança a tarefa (a reatribuição manual cobre). 2) trocar o `role` em texto por `RoleId`: perde as raias, a simulação e as versões publicadas, que usam o nome. 3) o `task` consultar o `board` na leitura: perde o ADR 0040.
- **Escolhida**: 1.
- **Por quê**: o ADR 0040 proíbe a consulta ao `board`; os dados locais podem ser recriados (beta), mas manter o `role` em texto evita mexer nas raias, que não são escopo da 04.
- **Fonte**: `Card.java:27` (`Optional<PersonId> assignee`); `CardRunning.java` (emite o pedido de início); `docs/adr/0040-...md:37`; `RunCompiler.java:90-102`.

### 04.1 (12/12 ~01:38): papéis de quem chama e membros

- **Opções**: 1) porta `People` no `task`, com o `GET /workspaces/{ws}/members/{personId}` do `access` (o padrão do `board`, ADR 0033): serve aos papéis de quem chama (a si mesmo) e à recusa de quem não é membro na reatribuição: ganha nenhuma mudança no `access`; perde uma chamada a mais por leitura da caixa. 2) acrescentar os papéis ao `GET /me`: ganha uma chamada só; perde uma mudança no contrato do `access`, que o BFF e quatro serviços leem.
- **Escolhida**: 1.
- **Por quê**: reaproveita o padrão já escrito no ADR 0033 e no `board` (rule global `reuse-before-build`); o `access` recusa token de máquina, então a elegibilidade por papel se decide na leitura, com o token de quem chama, e a mudança de papel vale na leitura seguinte, como o plano pede.
- **Fonte**: `docs/adr/0033-...md:18-19`; `apps/backend/board/core/.../port/out/People.java:15-17`; `apps/backend/access/.../WorkspaceMembersResource.java:58-66`.

### 04.1 (12/12 ~01:38): quem vê a tarefa e quem assume

- **Questão**: o critério de aceite diz "quem não tem o papel não vê a tarefa"; hoje a lista do workspace mostra todas as tarefas a quem tem `tasks:read`, e a visão "Etapas" do quadro usa a mesma lista. O plano pede `tasks:read` para assumir.
- **Opções**: 1) uma regra de visibilidade no núcleo: vê a tarefa quem é elegível (pessoa, um dos seus papéis ou tarefa sem responsável) ou tem `tasks:assign` (quem distribui o trabalho; quem administra a plataforma tem todas as permissões); a caixa (`/me/tasks`) mostra só as elegíveis; assumir pede `tasks:complete` e elegibilidade; decidir pede `tasks:complete`, elegibilidade e a tarefa livre ou assumida pela própria pessoa, e decidir assume implicitamente: ganha o critério de aceite em todas as telas e nenhuma pessoa que assume sem poder decidir; perde a visão completa do quadro para quem só tem `tasks:read`. 2) restringir só a caixa: perde o critério de aceite na visão "Etapas" e no cartão. 3) assumir com `tasks:read`, como no plano: perde, porque quem assume e não pode decidir prende a tarefa.
- **Escolhida**: 1.
- **Por quê**: cumpre o critério de aceite do plano; a mudança na permissão de assumir corrige um caso que o plano não previa, e decidir sem assumir antes mantém o caminho de decisão que o cartão e a caixa já usam.
- **Fonte**: plano 04 ("Critérios de aceite" e tabela de rotas); inventário do painel (`use-open-tasks.ts:28`, `pending-steps-view.tsx:146`).

### 04.1 (12/12 ~01:38): contrato das mensagens

- **Opções**: 1) campos opcionais nos esquemas v1: `cardAssignee` no `run.start-requested.v1`; `assignee` e `dueAt` no `task.dispatched.v1`; o motivo `expired` no `task.withdrawn.v1`: ganha a forma que a 03.28c usou para `initialValues` e nenhuma versão nova de esquema; perde: o motivo novo exige que o `task` seja implantado junto do `run`. 2) esquemas v2: perde dois tópicos de transição sem consumidor antigo a proteger.
- **Escolhida**: 1.
- **Por quê**: produtor e consumidor são do mesmo repositório e sobem juntos no Floci; os dados locais podem ser recriados.
- **Fonte**: `packages/contracts/schemas/task.dispatched.v1.json:73-88,242-255`; `task.withdrawn.v1.json:91-92`; `run.start-requested.v1.json:84-130`.

### 04.1 (12/12 ~01:38): índice por responsável

- **Opções**: 1) um índice novo (`gsi4`) na tabela do `task`, com a chave do responsável (`WS#<ws>#ASSIGNEE#<PERSON|ROLE|ANYONE>#<id>`) e a ordem de estado, abertura e ID: cada tarefa tem um responsável só, então um item só; a caixa junta as consultas da pessoa, de cada papel e das sem responsável: ganha um índice só e a reatribuição como troca de chave; perde uma junção de consultas na leitura. 2) dois índices (pessoa e papel): ganha nada, porque a tarefa tem um responsável só. 3) um item por papel elegível: perde, pelo mesmo motivo.
- **Escolhida**: 1.
- **Por quê**: o módulo `dynamodb-table` já aceita qualquer lista de índices (`infra/terraform/modules/dynamodb-table/main.tf:44-55`); a role do `task` ganha a linha do índice (`apps/backend/task/serverless.yml:80-82`).
- **Fonte**: inventário do 04.1 (`infra/terraform/envs/local/data/main.tf:96-108`).

### 04.2 (12/12 ~01:40): o filtro por quadro da caixa de tarefas

- **Questão**: o plano manda sair o "filtro manual em `localStorage`"; o que sobrou dele é o seletor de quadro (`task-filters.tsx`), guardado em `backoffice:processos:tarefas:filtro:v2` (`use-task-filter.ts:11`).
- **Opções**: 1) tirar o seletor e o `localStorage` juntos: a caixa mostra as tarefas da pessoa, e quem quer ver por quadro usa a visão "Etapas" do quadro: ganha uma tela mais simples e nenhum estado guardado no navegador; perde o recorte por quadro dentro da caixa. 2) manter o seletor sem guardar no navegador: ganha o recorte; perde um parâmetro a mais no `/me/tasks`, que junta consultas por responsável e teria de filtrar o quadro depois.
- **Escolhida**: 1.
- **Por quê**: o plano retira "o filtro manual", e o recorte por quadro já existe na visão "Etapas" (`quadro/pending-steps-view.tsx:146`), que continua lendo a lista do workspace.
- **Fonte**: plano 04 ("Retirada"); inventário do painel (`task-filters.tsx:27-54`, `use-task-filter.ts:11,26-64`).

### 04.3 e 04.4 (12/12 ~01:41): quem faz o núcleo do `task` e o catálogo

- **Questão**: o 04.3 (núcleo do `task`) e o 04.4 (catálogo e interpretador em `process-graph` e `process-core`) não dividem arquivo; o 04.5 depende dos dois.
- **Opções**: 1) dois agentes em paralelo, com listas exclusivas (agente A: `apps/backend/task/core`, `packages/task-persistence` e o `ErrorMapper` do `task`; agente B: `packages/process-graph` e `apps/backend/process/core`), cada um rodando uma vez, no fim, só os testes do que mudou, pela trava e pelo `heavy-run`; o desenho de cada um vem das escolhas do 04.1: ganha os dois passos no tempo de um e o contexto principal livre para o 04.5 em diante; perde a conferência linha a linha, que fica na leitura dos retornos e na validação do lote. 2) os dois passos no contexto principal, um depois do outro: ganha a leitura própria; perde o dobro do tempo e boa parte do contexto da sessão.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (até 3 agentes, listas que não se cruzam, validação pesada um por vez pela trava, alvos do CI com quem orquestra) e rule global `ferramentas` (delegar para manter o contexto principal).
- **Fonte**: inventários do 04.1; `settings.gradle` (projetos `task-core`, `task-persistence`, `process-graph`, `process-core`).

### 04.5 (12/12 ~01:46): responsável do cartão no corpo do pedido de início

- **Questão**: o corpo das mensagens do `board` sai do registro do fato inteiro, pelo Jackson (`packages/board-persistence/.../CommandRecords.java:224-227`); nenhum fato do `board` tem campo opcional hoje, e o esquema recusa `cardAssignee` nulo.
- **Opções**: 1) componente `cardAssignee` anulável no `RunStartRequested`, e o `body()` passa a deixar de fora todo campo nulo: ganha uma regra só, para este e para os próximos campos opcionais, sem mudar nenhum corpo de hoje (nenhum fato tem nulo); perde: um nulo por engano passa a sumir do corpo em vez de chegar como `null` (o esquema do tipo ainda recusa o campo obrigatório que faltar). 2) `Optional<String>` no fato: perde, porque o Jackson do `board` não tem o módulo do JDK 8 e gravaria `{"present":true}`. 3) anotação do Jackson no fato: perde o núcleo sem dependência de framework.
- **Escolhida**: 1.
- **Por quê**: o núcleo continua puro e a mudança fica no único lugar que monta o corpo; a validação contra o esquema no publicador continua cobrando os campos obrigatórios.
- **Fonte**: `CommandRecords.java:222-227`; `CardFact.java:372-385`; esquema `run.start-requested.v1` (campo opcional, `minLength` 1).

### 04.4 (12/12 ~01:55): decisões do agente do catálogo e do interpretador

Origem: retorno do agente do 04.4, lido por volta de 01:55 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0404.md`, seção "Decisões"), transcrito sem mudança de conteúdo. A validação dele passou na primeira rodada (`process-graph`: 0,9958 de linhas e 0,9648 de ramos; `process-core`: 0,9973 e 0,9771; `process`, `run-core` e `run-worker` compilam).

#### 04.4 D1. Um tipo para o valor gravado e outro para o responsável interpretado

- **Opções**: 1) `Assignee` (o que o documento grava, com `kind` em texto e `isValid()`) mais `StepAssignee` (interpretado, com `Kind` enum e `id` opcional): ganha a validação `invalid-assignee` para forma desconhecida e um tipo fechado para quem executa; perde um tipo a mais. 2) um tipo só, com `kind` enum: ganha um tipo; perde a forma desconhecida, que o leitor do documento teria de recusar como documento quebrado (400 `invalid_input`), e não como problema de validação. 3) um tipo só, com `kind` em texto: perde o tipo fechado no `run`, que teria de reinterpretar o texto.
- **Escolhida**: 1.
- **Por quê**: o briefing pede código de validação próprio para `kind` fora das três formas, o que exige guardar o valor cru (o padrão do `Duration`, que guarda o que vier e diz se serve por `isValid()`), e pede o responsável "já interpretado" no `RunStep`.
- **Fonte**: briefing (itens 1 e 5); `Duration.java` (NOTE do valor fora da regra).

#### 04.4 D2. `kind` obrigatório no valor gravado

- **Opções**: 1) `kind` não nulo, como o `unit` do `Duration` e o `definitionId` do `CalledProcess`: objeto sem `kind` é documento quebrado; perde a mensagem de validação nesse caso raro. 2) `kind` opcional, e a falta vira `invalid-assignee`: ganha a mensagem; perde a simetria com os outros valores estruturados.
- **Escolhida**: 1.
- **Por quê**: segue o padrão dos valores estruturados da lib; o painel sempre grava o `kind`.

#### 04.4 D3. O que é "id presente" no responsável do cartão

- **Opções**: 1) presente = não nulo (mesmo vazio): ganha a leitura literal (o membro existe no JSON) e nenhum lixo no documento, que entra no hash; perde tolerância a um `"id":""` do painel. 2) presente = não em branco: ganha tolerância; perde: um `id` em branco ficaria gravado e entraria no hash sem significar nada.
- **Escolhida**: 1.
- **Por quê**: leitura literal do briefing; o painel (04.14) monta o valor sem `id`.

#### 04.4 D4. `id` de papel e pessoa

- **Opções**: 1) em branco é inválido; o interpretado leva o `id` sem espaços nas pontas (`Names.trim`): ganha o mesmo tratamento que o compilador dá a rótulos e chaves; perde nada. 2) aceitar o texto como veio: perde um `id` com espaço que não casaria com o papel.
- **Escolhida**: 1.

#### 04.4 D5. Onde o `RunStep` expõe o responsável

- **Opções**: 1) método derivado do nó (`assignee()`, como `dueIn()` e `deadline()`): ganha nenhum construtor alterado; perde nada (o valor só depende do nó). 2) componente novo do record, preenchido pelo `RunCompiler`: perde a assinatura do construtor canônico do `RunStep`.
- **Escolhida**: 1.

#### 04.4 D6. Responsável inválido na execução

- **Opções**: 1) fica de fora (`null`, a tarefa é de quem puder decidi-la), como o compilador já faz com prazo inválido e campo sem tipo, e a validação impede publicar: ganha a execução que não cai por dado ruim; perde nada, porque o grafo publicado não tem responsável inválido. 2) recusar ou lançar: perde a simulação de um rascunho com o campo mal preenchido.
- **Escolhida**: 1.
- **Fonte**: NOTE do `RunCompiler.java` ("o que a validação aponta e não dá para executar fica de fora sem derrubar o resto").

#### 04.4 D7. Posição do campo `assignee`

- **Opções**: 1) logo depois do `role`, no enum e no catálogo das duas: ganha o papel e o responsável juntos, na ordem do painel; perde nada. 2) no fim: perde a ordem de leitura do painel.
- **Escolhida**: 1. O 04.14 segue essa ordem no editor.

#### 04.4 D8. Fonte da porta `expired` condicionada

- **Opções**: 1) `PortSpec(expired, EXPIRED, "Prazo expirado", presentWith = DUE_IN)` nas portas fixas da tarefa humana e da aprovação, e `Ports.outputsOf` passando a ler o `presentWith` do catálogo para toda porta condicionada (inclusive a da espera, que estava fixa no código): ganha uma fonte só, e o catálogo servido pelo `GET /node-types` não diverge das portas reais; perde nada (a espera devolve as mesmas portas). 2) mais um caso fixo em `Ports` por tipo: perde a fonte única e duplica o que o catálogo já declara.
- **Escolhida**: 1.
- **Fonte**: briefing (item 2: reaproveitar o mecanismo do `PortSpec`); `NodeTypes.java:72`, `Ports.java:73`.

#### 04.4 D9. Ordem da porta `expired`

- **Opções**: 1) por último (`[out, expired]`, `[approved, rejected, expired]`): ganha o `firstExit()` da tarefa humana ainda em `out` e a mesma ordem da espera; perde nada. 2) antes: perde o `firstExit()`, por onde a tarefa humana segue ao ser concluída.
- **Escolhida**: 1.

#### 04.4 D10. A pessoa pode escolher "Prazo expirado" na aprovação?

- **Opções**: 1) não: `RunStep.choices()` só oferece `expired` na espera por evento com prazo válido: ganha o formulário de decisão (que vem das escolhas) só com aprovado e rejeitado; perde a simulação de "vencer" escolhendo a saída (a simulação vence pelo `DeadlineReached`). 2) sim, como a espera: perde: a pessoa poderia decidir "venceu" no `task`.
- **Escolhida**: 1. Na espera por evento nada mudou.

#### 04.4 D11. Como o prazo vencido leva a etapa adiante

- **Opções**: 1) ação nova `RunActions.expire` (ficha pendente, segue pelas saídas `expired`, sem valores nem observação, `ResolvedBy.DEADLINE`), usada também pela espera por evento: ganha uma ação só para todo vencimento; o efeito da espera ficou idêntico (mesmas saídas, entradas vazias, dado com a saída), e os testes antigos da espera passaram. 2) reaproveitar o `choose`: perde, porque recusaria a tarefa humana (resolução `COMPLETE`), a aprovação (`expired` fora das escolhas) e cobraria os campos obrigatórios, que ninguém preencheu. 3) ação nova só para os dois tipos, mantendo a espera no `choose`: perde a unidade, com dois caminhos para o mesmo acontecimento.
- **Escolhida**: 1. O fim comum de `choose` e `expire` foi para `follow(...)`, sem mudar o que o `choose` produz.

#### 04.4 D12. Precedência entre o `dueIn` e a exceção por tempo

- **Opções**: 1) `DeadlineReached` sem exceção escolhida segue `expired`; com a exceção escolhida, aciona a exceção: ganha o que o javadoc do `RunSignals.deadline` já dizia ("vale o prazo da própria etapa ou, sem ele, a exceção por tempo que vence primeiro") e deixa o workflow (04.10) mandar o id da exceção no temporizador dela; perde nada. 2) a que vencer primeiro: perde, porque a ordem dos temporizadores é do workflow, e não do interpretador.
- **Escolhida**: 1.

#### 04.4 D13. `dueIn` preenchido, mas inválido

- **Opções**: 1) como a espera com `deadline` inválido: a porta existe (o campo está preenchido), a validação aponta `invalid-dueIn` e `port-unlinked`, e a execução não vence pelo prazo (cai na exceção por tempo ou `NO_DEADLINE`): ganha o mesmo comportamento dos dois prazos; perde nada. 2) porta só com prazo válido: perde a simetria e esconderia a porta enquanto a pessoa digita.
- **Escolhida**: 1.

#### 04.4 D14. Regra "prazo sem caminho de vencimento"

- **Opções**: 1) reaproveitar `port-unlinked` (erro), que já valia para a espera com `deadline`: ganha nenhum código novo, a mesma mensagem da tela; perde um código específico. 2) código próprio: perde: duas regras para o mesmo fato.
- **Escolhida**: 1 (o briefing manda reaproveitar quando a regra genérica se aplica e é erro). Chave `port-unlinked:expired:<nó>`; coberta por teste no `NodeRulesTest` e na recusa do `PublicationTest`.

#### 04.4 D15. Onde e como vale o `invalid-assignee`

- **Opções**: 1) em `FieldRules.formatIssues`, junto dos prazos inválidos, para qualquer nó que traga o campo, como erro, com `field = assignee` e a mensagem "<nó>: responsável inválido." (padrão "<rótulo> inválido"): ganha o mesmo tratamento do `invalid-dueIn`; perde nada. 2) só na tarefa humana e na aprovação: perde a simetria com os prazos, que valem em qualquer nó. 3) aviso: perde, porque o publicado teria um responsável que a execução ignora.
- **Escolhida**: 1.

#### 04.4 D16. `RunOpenStep` sem quebrar quem o constrói

- **Opções**: 1) componente `assignee` entre `role` e `times`, e um construtor com a assinatura antiga que põe `null`: ganha os dois testes de fora (`EffectViewsTest` do `run-worker` e `SimulationResponseTest` do `process`) compilando sem mudança; perde: um construtor a mais, a remover quando os de fora migrarem. 2) no fim, sem construtor: quebra os dois testes. 3) dentro de `Times`: perde, porque não é prazo.
- **Escolhida**: 1. Nenhum código do repositório desestrutura o `RunOpenStep` por padrão posicional (busca por `RunOpenStep(`).

#### 04.4 D17. Forma canônica do responsável

- **Opções**: 1) `{"id":...,"kind":...}`, membros em ordem e `id` só quando existe, como os outros valores: ganha o hash estável; perde nada. Sem isso, o `CanonicalGraph` lançaria exceção com o tipo novo, e o hash do rascunho quebraria.
- **Escolhida**: 1.

#### 04.4 D18. README da lib

- **Opções**: 1) não mexer no `packages/process-graph/README.md`, que descreve as classes em linhas gerais (catálogo, interpretador, etapas abertas) e continua correto: ganha nada a manter; perde a menção ao `StepAssignee`. 2) citar os tipos novos: ganha detalhe; perde: o README não lista tipos nesse nível.
- **Escolhida**: 1.

#### 04.4 D19. Como validar

- **Opções**: o comando do briefing, uma vez, pela trava e pelo `heavy-run`, em segundo plano com log.
- **Escolhida**: essa; passou na primeira rodada.

### 04.4 (12/12 ~01:56): o que o agente deixou fora da lista dele

- **Questão**: o agente apontou que o `packages/process-document` ainda não lê nem grava o `assignee` (um documento com o campo seria recusado com `400 invalid_input`) e que dois testes da aplicação `process` mudam com o catálogo (`src/test/resources/node-types.json` e as portas da aprovação no `NodeTypesResourceTest`).
- **Opções**: 1) devolver ao mesmo agente, com a lista ampliada para `packages/process-document` e os testes da aplicação `process`: ganha o contexto que ele já tem do campo e da porta; perde alguns minutos de espera. 2) fazer no contexto principal: ganha a leitura própria; perde contexto e repete a leitura que o agente já fez. 3) deixar para o 04.14 (editor): perde, porque o passo 04.4 não está pronto enquanto o documento recusa o campo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (quem orquestra manda a instrução nova ao agente que ainda está com o contexto, antes de encerrá-lo); as listas continuam sem cruzar com o agente do 04.3.
- **Fonte**: retorno do agente do 04.4, seção "Fora da minha lista".

### 04.4 (12/12 02:02): decisões do agente na continuação

Origem: seção "Continuação" do retorno do agente do 04.4, lida às 02:02 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0404.md`), transcrita sem mudança de conteúdo. Validação dele: `process-document` com 21 testes (0,9912 de linhas e 0,9112 de ramos) e `process` com 192 testes (0,9914 e 0,9810), sem falha.

#### 04.4 C1. O que a leitura do documento aceita no `assignee`

- **Opções**: 1) guardar a forma como veio (`kind` em texto, obrigatório; `id` em texto, opcional) e recusar só a estrutura quebrada (valor que não é objeto, `kind` ausente ou não texto, `id` não texto): ganha a forma desconhecida chegando à validação como `invalid-assignee`, com a mensagem no nó; perde nada. 2) recusar na leitura o `kind` desconhecido e o `id` que falta ou sobra: perde, porque viraria 400 `invalid_input` no documento inteiro, em vez de um problema apontado no nó.
- **Escolhida**: 1.
- **Por quê**: segue D1 e D2 (o `Assignee` guarda o valor cru, como o `Duration`) e o pedido do coordenador ("o valor fora da regra, como o `Assignee` guarda").

#### 04.4 C2. Como gravar o `assignee`

- **Opções**: 1) por cima do valor de origem, como `duration` e `called`: as chaves que o modelo não conhece ficam, e o `id` sai quando falta (`putOrRemove`): ganha o desenho preservado; perde: um `"id": null` explícito no documento vira ausente ao regravar (o mesmo que já acontece com os outros opcionais). 2) objeto novo a cada gravação: perde as chaves desconhecidas, contra o contrato da lib ("sem perder o desenho").
- **Escolhida**: 1.

#### 04.4 C3. A tabela de paridade da validação

- **Questão**: o `ValidationParityTest` compara a validação Java com as issues que o painel deu para cada fixture; com a porta `expired` nova, o Java passa a apontar `port-unlinked` em 21 nós de 9 fixtures (e um `inner-issues` a mais em duas), e o painel ainda não tem a porta.
- **Opções**: 1) acrescentar à mão as issues esperadas, na ordem do validador, e registrar no NOTE da classe: ganha a tabela afirmando o contrato novo, que o painel terá de cumprir quando ganhar a porta, sem mexer nos desenhos; perde a fixture como saída literal do painel. 2) desenhar o caminho de vencimento nos documentos das fixtures: perde os desenhos das demos (o fluxo de vencimento de cada uma seria adivinhado) e o painel de hoje acusaria a ligação como inválida (porta que ele não conhece). 3) tirar da comparação a porta `expired` da tarefa humana e da aprovação, como as regras só do Java: perde, porque o filtro dependeria do tipo do nó e da contagem do resumo do subprocesso, e esconderia a divergência em vez de fixar o contrato.
- **Escolhida**: 1.
- **Por quê**: a regra nova é a decisão do 04.1 ("caminho de vencimento obrigatório quando há prazo"), e o teste existe para o painel e o serviço darem as mesmas issues; a expectativa mudou porque o requisito mudou, e não para o teste passar.
- **Fonte**: script de leitura das fixtures (nós com `dueIn` sem ligação na porta `expired`); ordem do `GraphValidator.validateLevel` (por nó: entrada, saídas; depois alcance; depois resumo do subprocesso).

#### 04.4 C4. O OpenAPI do `process`

- **Opções**: 1) não mudar: os tipos de campo e os ids de porta do catálogo são `string` livres, o documento é `JsonObject` e a resposta da simulação continua sem o responsável; o contrato só é gravado pelo build (`pnpm nx build process`, `README.md` do `process`), e nada nele muda: ganha nenhum diff sem conteúdo. 2) regenerar mesmo assim: perde um build pesado sem diferença no arquivo.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/process/openapi/openapi.yaml` (`Port`, `Field`, `SimulationRequest`, `Times`); `apps/backend/process/README.md:38`.

#### 04.4 C5. JSON de teste editado como texto

- **Opções**: 1) inserir os trechos como texto, no formato dos arquivos (Biome, listas curtas numa linha): ganha o diff só com o que mudou; perde nada. 2) reescrever com um serializador: perde, porque reformataria listas curtas em várias linhas (conferido: `demo-1-v1.json` não volta igual).
- **Escolhida**: 1.

#### 04.4 C6. Asserção a mais no `NodeTypesResourceTest`

- **Opções**: 1) corrigir as portas da aprovação e acrescentar as da tarefa humana: ganha a porta nova coberta pela rota; perde nada. 2) só corrigir a aprovação.
- **Escolhida**: 1.

### 04.4 (12/12 02:03): demos e amostras com prazo sem caminho de vencimento

- **Questão**: com a porta `expired` obrigatória quando há prazo, as demos do painel (`demo-1` a `demo-5`, `sample-definition-*`) e a amostra do e2e `purchase-process.json` passam a ter a publicação recusada no `process` real; a paridade de validação (`ValidationParityTest`) ganhou à mão as issues `port-unlinked:expired` que o validador do painel ainda não dá.
- **Opções**: 1) corrigir as demos e a amostra no 04.14 (editor), junto da porta e do campo no painel, dando a cada tarefa com prazo um caminho de vencimento: ganha demos que publicam e mostram o recurso novo; perde: até lá, a paridade fica com issues escritas à mão, registradas no comentário da classe. 2) tirar o prazo das demos: ganha menos trabalho; perde a demonstração do prazo. 3) afrouxar a regra para aviso: perde a recomendação do 04.1 ("obrigatório quando há prazo").
- **Escolhida**: 1.
- **Por quê**: mantém a regra recomendada e põe a correção no passo que já mexe no editor e na validação do painel.
- **Fonte**: retorno do agente do 04.4 ("O que fica para outro lugar"); plano 04 (04.14).

### 04.5 (12/12 02:03): quem faz o lado do `run` no despacho

- **Questão**: falta, no 04.5, levar o responsável do cartão do pedido de início até o workflow e pôr `assignee` e `dueAt` no `task.dispatched.v1` (`run-core`, `run-persistence`, `run-worker`); o `task-consumer` espera o agente do 04.3.
- **Opções**: 1) o agente do 04.4, que já conhece o `RunOpenStep` e o `StepAssignee` que ele mesmo criou, com a lista `apps/backend/run/**` e `packages/run-persistence/**` (sem cruzar com o agente do 04.3): ganha o contexto pronto e o passo em paralelo com o 04.3; perde a leitura própria do workflow, que fica na leitura do retorno. 2) fazer no contexto principal: perde contexto e o paralelismo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (listas exclusivas, até 3 agentes) e rule global `ferramentas`.
- **Fonte**: retorno do agente do 04.4; mapa do caminho no `run` (`StartRequest.java`, `RunInput.java`, `TemporalExecutionEngine.java:136`, `InterpreterWorkflow.java:313-316`).

### 04.14 (12/12 02:03): editor do painel antes das rotas do `task`

- **Questão**: a parte do editor no 04.14 (campo de responsável, porta "Prazo expirado", a regra `port-unlinked:expired` no validador do painel e as demos com caminho de vencimento) depende só do `process-graph`, que está pronto; a tarefa no cartão depende das rotas do `task` (04.7).
- **Opções**: 1) um terceiro agente agora, só na parte do editor (`apps/frontend/backoffice/src/app/(painel)/processos/**` fora de `tarefas/`, os modelos e as demos do editor, e a amostra `purchase-process.json` do e2e), deixando a tarefa no cartão para depois do 04.7: ganha a parte do editor em paralelo com o 04.3 e o 04.5; perde a ordem numérica dos passos, que o Registro explica. 2) esperar o 04.7 e fazer o 04.14 inteiro depois: perde o paralelismo sem ganhar nada, porque as duas partes não dividem arquivo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (até 3 agentes, listas que não se cruzam); a regra obrigatória do 04.1 deixa as demos sem publicar até o editor acompanhar.
- **Fonte**: retorno do agente do 04.4 ("O que fica para outro lugar"); inventário do painel.

### 04.3 (12/12 02:07): decisões do agente do núcleo do `task`

Origem: retorno do agente do 04.3, lido às 02:07 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0403.md`, seção "Decisões"), transcrito sem mudança de conteúdo. Validação dele: `task-core` com 157 testes (100% de linhas e de ramos) e `task-persistence` com 74 testes (100% de linhas e 99,26% de ramos), sem falha; `task` e `task-consumer` compilam (main e testes).

#### 04.3 D1. A porta `People` sinaliza "não é membro" com `null` no `Uni`

- **Opções**: 1) `Uni<WorkspaceMember>` que emite `null` para quem não é membro: ganha o padrão da `People` do `board` e do `Tasks.find`; perde a ausência explícita no tipo. 2) `Uni<Optional<WorkspaceMember>>`: ganha a ausência no tipo; perde a coerência com as outras portas do repositório.
- **Escolhida**: 1.
- **Por quê**: o briefing manda espelhar a do `board` (`apps/backend/board/core/.../People.java`, "emite null quando a pessoa não participa").

#### 04.3 D2. Quem calcula a elegibilidade: o domínio, a partir de um valor `Caller`

- **Opções**: 1) a assinatura do briefing, `claim(person, eligible, now)`, com o booleano calculado pelo caso de uso: ganha a forma literal; perde a regra, que ficaria fora do domínio. 2) um valor de domínio `Caller(person, roles, assigns)` e `HumanTask.isEligible`, `isVisibleTo`, `claim(caller, by)` e `decide(decision, caller, by)`, com o instante tirado do `Authorship`: ganha a regra num lugar só, testável sem porta; perde a assinatura literal.
- **Escolhida**: 2.
- **Por quê**: o briefing pede a regra "valor ou serviço de domínio puro", e a skill `skill-ddd` põe a regra no `domain/model`. O `Authorship` já leva o instante e o autor dos fatos.

#### 04.3 D3. Ler os papéis do `access` só quando a resposta depende deles

- **Opções**: 1) ler sempre os papéis pela `People` em ver, listar, assumir e decidir: ganha código mais simples; perde uma chamada a mais ao `access` por pedido, mesmo quando a tarefa é de uma pessoa, sem responsável, ou quando quem pede tem `tasks:assign`. 2) ler só quando a tarefa é de um papel e, em ver e listar, quando quem pede não tem `tasks:assign` (classe `Callers`): ganha manter a latência de hoje no caso comum; perde algumas linhas a mais e um `Caller` com papéis vazios quando eles não importam (está documentado no `Caller`).
- **Escolhida**: 2. A `ListMyTasks` sempre lê, porque precisa dos papéis.
- **Por quê**: rule `performance` (evitar chamada desnecessária) e o ADR 0033 (uma consulta ao `access` por pedido). Os testes conferem a contagem de leituras do `FakePeople`.

#### 04.3 D4. Construtores de transição em `ListTasks`, `ViewTask` e `DecideTask`, com `NoPeople`

- **Opções**: 1) editar o `UseCases` da aplicação: perde a lista exclusiva (o arquivo está fora dela). 2) manter os construtores antigos, com uma `People` que falha alto (500): ganha a montagem errada aparecendo logo; perde a tela, que quebraria. 3) manter os construtores antigos, com uma `People` em que ninguém é membro (`NoPeople`): ganha uma regra que fecha por padrão, porque a tarefa de um papel só é vista por quem distribui e ninguém a decide pelo papel, e o `:task:compileJava` passa; perde: até a montagem da porta, a tarefa de um papel fica escondida sem aviso.
- **Escolhida**: 3, sem `@Deprecated`, para não gerar o achado S1133 no Sonar, mas com NOTE no Javadoc.
- **Por quê**: a validação exige o `:task:compileJava`, e nenhuma tarefa de papel existe antes de o despacho levar o responsável. Os casos novos só têm o construtor com `People`.

#### 04.3 D5. Nomes: `releaseClaim` no domínio e os fatos novos

- **Opções**: 1) `release(person)`, como no briefing: perde, porque já existe `release(long runVersion, Authorship)` (retomada da pausa), e uma sobrecarga com outro sentido confunde. 2) `releaseClaim(person, by)` no domínio, mantendo `ReleaseTask` no caso de uso; fatos `task.claimed.v1`, `task.unclaimed.v1` (e não `task.released.v1`, que já é o da pausa), `task.assigned.v1` e `task.expired.v1`.
- **Escolhida**: 2.
- **Por quê**: evitar a colisão com o fato e o método da pausa. Os fatos novos ficam internos (sem esquema em `contracts`), como os outros que não saem do serviço.

#### 04.3 D6. Ordem das conferências da decisão (`decide` com quem pede)

- **Opções**: 1) a ordem de hoje (pausa antes do estado), com as novas no fim: perde, porque a pessoa receberia `run_paused` numa tarefa que já venceu ou que não é dela e ficaria esperando à toa. 2) primeiro o que não muda mais, depois o que pode mudar: estado final ou decidido (`task_expired` > `task_superseded` > `task_closed`), prazo vencido (`task_expired`), quem responde ou quem assumiu (`not_assignee`), pausa (`run_paused`), formulário (`invalid_input`).
- **Escolhida**: 2.
- **Por quê**: o erro mais duradouro diz à pessoa o que vale de fato. O prazo vence antes da elegibilidade porque a tarefa vencida não é de mais ninguém. A elegibilidade vem antes da pausa porque, para a pessoa, "não é sua" não muda quando a execução volta. Os testes `theDueDateWeighsMoreThanWhoAnswersAndThanThePause` e `aTaskThatIsNotOpenRefusesTheDecisionWithTheErrorOfItsState` fixam a ordem.

#### 04.3 D7. Assumir: estados aceitos e ordem

- **Opções**: 1) só `OPEN`: perde assumir durante a pausa, que não causa dano. 2) `OPEN` e `BLOCKED`, como o briefing, nesta ordem: estado (a decidida recusa com `task_closed`), prazo, elegibilidade (`not_eligible`), mesma pessoa (sem mudança), outra pessoa (`task_already_claimed`).
- **Escolhida**: 2.
- **Por quê**: o briefing lista as conferências nessa ordem. A elegibilidade vem antes do claim porque quem perdeu o papel precisa saber disso, mesmo que tenha assumido antes.

#### 04.3 D8. Devolver: idempotente primeiro, sem conferir prazo

- **Opções**: 1) conferir estado e prazo antes de tudo: perde a repetição do `DELETE`, que passaria a falhar numa tarefa já devolvida e depois vencida. 2) sem claim, sem mudança; claim de outra pessoa, `not_assignee`; só então o estado (decidida ou final recusam com o erro do estado); o prazo não é conferido.
- **Escolhida**: 2.
- **Por quê**: o briefing define "sem claim, sem mudança" e "outra pessoa, `not_assignee`". Devolver uma tarefa vencida não muda nada que importe, e o vencimento fecha a tarefa logo depois.

#### 04.3 D9. Reatribuir: só o estado final recusa

- **Opções**: 1) recusar também a decidida e a de prazo vencido: ganha coerência com o assumir; perde o que o briefing pede. 2) como o briefing: só o estado final recusa, com o erro do estado; mesmo responsável e livre, sem mudança; mesmo responsável com claim, solta o claim.
- **Escolhida**: 2.
- **Por quê**: segue o briefing ("tarefa em estado final, o erro de estado correspondente"). Reatribuir a decidida serve ao caso em que o workflow recusa a decisão e a tarefa volta.

#### 04.3 D10. Decidir assume a tarefa: o que é gravado

- **Opções**: 1) sempre um claim novo com o instante da decisão: perde o instante em que a pessoa assumiu. 2) quem já tinha assumido guarda o instante original; a pessoa que decide sem ter assumido ganha o claim com o instante da decisão; o sistema não assume.
- **Escolhida**: 2.
- **Por quê**: o claim registra quando a pessoa assumiu, e não quando decidiu. O fato da decisão já leva o instante dela.

#### 04.3 D11. O `decide(decision, by)` sem quem pede continua público

- **Opções**: 1) tirar ou esconder: perde a compilação de testes da aplicação e do consumidor fora da lista (`TaskDecisionsResourceTest`, `CommandsHandlerTest`) e o caminho do cartão filho. 2) mantê-lo como o caminho que não confere quem responde (cartão filho, cujo `tasks:complete` o `board` conferiu), agora com o estado e o prazo conferidos.
- **Escolhida**: 2.
- **Por quê**: lista exclusiva e o `:task:compileTestJava`/`:task-consumer:compileTestJava` da validação. O caso de uso da API usa só a forma com quem pede.

#### 04.3 D12. O cartão filho depois do prazo

- **Opções**: 1) recusar com `task_expired`: perde, porque a mensagem do `board` voltaria à fila até a DLQ sem nunca ter como passar. 2) deixar a tarefa como está (sem mudança), como já faz com a que não está aberta.
- **Escolhida**: 2.
- **Por quê**: as mensagens que chegam tarde não mudam nada (o padrão do `HumanTask`). O vencimento do workflow fecha a etapa.

#### 04.3 D13. Onde entram os campos novos do `HumanTask` e do `TaskDispatch`

- **Opções**: 1) agrupar os três num valor (`TaskAssignment`): ganha um record mais estreito; perde acesso direto e muda mais código. 2) três componentes no fim do record, mantendo os construtores de 15 e 16 argumentos (e o de 10 do `TaskDispatch`) com os padrões `Anyone`, sem claim e sem prazo.
- **Escolhida**: 2.
- **Por quê**: o briefing descreve os três campos no `HumanTask` e pede o construtor do consumidor compilando. Os testes da aplicação usam os construtores antigos.

#### 04.3 D14. Visibilidade na lista do workspace: filtro por página

- **Opções**: 1) filtrar a página que a porta devolve: ganha o código simples e o mesmo índice; perde páginas que podem vir curtas ou vazias, ainda com cursor. 2) ler páginas até encher: perde um número de leituras sem limite quando há muitas tarefas invisíveis. 3) filtrar na porta (`FilterExpression`): perde, porque o DynamoDB também devolve páginas curtas, e a porta passaria a conhecer a regra.
- **Escolhida**: 1, documentada no Javadoc da `ListTasks`.
- **Por quê**: quem distribui as tarefas, como quem administra, recebe a lista inteira. A caixa da pessoa (`/me/tasks`) já vem filtrada pelo índice.

#### 04.3 D15. Tipo da página da `ListMyTasks`

- **Opções**: 1) um `Page` próprio: perde, porque a aplicação precisaria de um segundo mapeamento para o mesmo corpo. 2) reaproveitar `ListTasks.Page`.
- **Escolhida**: 2.
- **Por quê**: o corpo da resposta é o mesmo (tarefas e próximo cursor). A `ListTasks.Page` é pública e já é usada pela aplicação.

#### 04.3 D16. Cursor da junção: posição por partição

- **Opções**: 1) cursor único com a última chave entregue e consulta por faixa (`gsi4sk > :after`, ou `BETWEEN` com o estado): ganha um cursor menor; perde as tarefas do papel ganho entre duas páginas que vêm antes da posição, que somem até a próxima primeira página, e depende de truques de faixa. 2) a posição de cada partição (como o briefing), com `ExclusiveStartKey` remontado da chave de ordenação: a partição ausente do cursor (papel ganho) começa do início, e a do cursor que saiu do pedido (papel perdido) é esquecida, e não recusada.
- **Escolhida**: 2.
- **Por quê**: segue o briefing e não perde tarefas quando o papel muda entre páginas. O custo é a ordem entre páginas, que pode não ser estrita nesse caso (está no contrato da porta).

#### 04.3 D17. Corte da página na menor parada

- **Opções**: 1) juntar o que cada consulta trouxe e cortar só no limite: perde a ordem, porque uma partição que parou antes do fim, pelo limite ou pelo teto de 1 MB, pode ter tarefas anteriores às das outras. 2) entregar só até a menor chave em que alguma consulta parou (`LastEvaluatedKey`).
- **Escolhida**: 2.
- **Por quê**: correção da junção ordenada. Os testes cobrem uma parada, duas paradas e a mais cedo vindo da segunda partição.

#### 04.3 D18. Leituras das partições em paralelo, até 4

- **Opções**: 1) uma depois da outra: perde latência, com uma partição por papel. 2) todas de uma vez: perde o limite de concorrência. 3) `Uni.join().all(...).usingConcurrencyOf(4)`.
- **Escolhida**: 3.
- **Por quê**: o mesmo padrão e o mesmo limite que o `board` já usa (`CardGraph.CONCURRENCY = 4`), rule `performance` ("em paralelo, com limite").

#### 04.3 D19. Como os campos novos ficam no item

- **Opções**: 1) o responsável e o claim em JSON (`TaskParts`): perde a leitura simples e as chaves do índice. 2) atributos próprios: `assigneeKey` sempre; `claimedBy` e `claimedAt` só com claim; `dueAt` só com prazo; `gsi4pk` e `gsi4sk` em todo estado.
- **Escolhida**: 2.
- **Por quê**: o briefing nomeia os atributos. O `gsi4` em todo estado atende o filtro `state` da caixa, e o item antigo lê como `Anyone`.

#### 04.3 D20. Corpo dos fatos novos na outbox

- **Opções**: 1) repetir a pessoa no corpo (`personId`): perde, porque o envelope já tem o autor. 2) só o `taskId`, e o `task.assigned.v1` com a chave do responsável novo.
- **Escolhida**: 2.
- **Por quê**: o padrão do `EventBodies` ("os fatos que ficam na tarefa levam os próprios campos e o `taskId`").

#### 04.3 D21. Vencimento como fato próprio

- **Opções**: 1) `task.superseded.v1` com motivo `expired`: perde, porque o fato contradiria o estado `EXPIRED`. 2) `task.expired.v1`.
- **Escolhida**: 2.
- **Por quê**: o fato diz o que aconteceu ao estado.

#### 04.3 D22. Atribuição: o que o `AssignTask` confere e quando

- **Opções**: 1) conferir o membro dentro do laço de retentativa: perde uma chamada ao `access` por tentativa. 2) conferir uma vez, antes do laço, só para o destino pessoa; papel e `Anyone` (tirar o responsável) não consultam o `access`.
- **Escolhida**: 2.
- **Por quê**: o briefing ("destino papel não é conferido"). Ser membro não depende da revisão da tarefa.

#### 04.3 D23. Permissão de devolver

- **Opções**: 1) exigir também a elegibilidade: perde, porque quem perdeu o papel não conseguiria soltar a tarefa. 2) `tasks:complete`, como a tabela de rotas do plano, e só quem assumiu.
- **Escolhida**: 2.
- **Por quê**: o plano (tabela de rotas: "`tasks:complete` e elegível" vale para a rota de claims, e a regra "só quem assumiu" do briefing já cobre quem pode devolver).

#### 04.3 D24. Erros de quem não vê a tarefa ao assumir ou decidir

- **Opções**: 1) `not_found`, como a leitura: ganha não revelar a tarefa; perde o código que o briefing e o plano pedem. 2) `not_eligible` e `not_assignee` (403), como pedido.
- **Escolhida**: 2, com o achado 7 acima para o mantenedor.
- **Por quê**: o briefing e a tabela de rotas do plano definem os códigos. A revelação fica dentro do próprio workspace.

#### 04.3 D25. Como validar

- **Opções**: 1) só o comando do briefing, uma vez: perde a cobertura dos construtores de compatibilidade. 2) o comando do briefing, e uma segunda rodada depois de acrescentar o teste desses construtores.
- **Escolhida**: 2 (2 de 3 rodadas permitidas).
- **Por quê**: a segunda rodada custou 17 s. Com ela, o `task-core` ficou com 100% em linhas e ramos.

### 04.3 (12/12 02:07): 403 ou 404 para quem não vê a tarefa ao assumir ou decidir

- **Questão**: o agente apontou (D24) que assumir ou decidir uma tarefa que a pessoa não vê responde 403 (`not_eligible`, `not_assignee`), como a tabela de rotas do plano manda, e que isso revela, dentro do workspace, que a tarefa existe; a leitura (`GET .../tasks/{id}`) responde 404.
- **Opções**: 1) manter o 403 da tabela do plano: ganha a mensagem que diz por que a ação foi recusada; perde o sigilo da existência da tarefa dentro do workspace, que o cartão e a execução já mostram (a etapa aparece no cartão). 2) 404 também nas ações: ganha o sigilo; perde a mensagem e contraria a tabela do plano.
- **Escolhida**: 1.
- **Por quê**: é o que o plano especifica (`403 not_eligible`, `403 not_assignee`), e a existência da etapa já é visível para os membros pelo cartão; o isolamento que importa é entre workspaces, que continua com 404 (ADR 0033).
- **Fonte**: retorno do agente do 04.3 (D24 e "Achados", item 6); plano 04 (tabela de rotas).

### 04.7 a 04.9 e 04.5 (12/12 02:08): quem faz a aplicação do `task` e o consumidor

- **Questão**: falta a aplicação do `task` (adaptador REST da `People`, raiz de composição, rotas `/me/tasks`, `claims` e `assignments`, resposta com responsável, assumida e prazo, OpenAPI, README) e o `task-consumer` ler `assignee`, `dueAt` e o motivo `expired` (parte do 04.5).
- **Opções**: 1) o agente do 04.3, que escreveu o núcleo e conhece as portas e os casos de uso, com a lista `apps/backend/task/**` (aplicação, consumidor, OpenAPI e README): ganha o contexto pronto e o 04.7, o 04.8 e o 04.9 juntos, porque o núcleo deles já está feito; perde nada, porque as listas dos outros dois agentes (`run` e editor do painel) não cruzam com a dele. 2) fazer no contexto principal: perde contexto e o paralelismo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (quem orquestra manda a instrução nova ao agente que ainda está com o contexto).
- **Fonte**: retorno do agente do 04.3 ("Achados fora do meu escopo", itens 1, 2 e 4).

### 04.5 (12/12 02:12): decisões do agente no lado do `run`

Origem: retorno do agente do 04.4 no trabalho do 04.5, lido às 02:12 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0405-run.md`), transcrito sem mudança de conteúdo. Validação dele: `run-core` 123 testes (0,9990/0,9915), `run-persistence` 66 (1,0000/0,9806), `run-worker` 123 (0,9677/0,9329), sem falha; o replay dos três históricos gravados passou; `run` e `run-consumer` compilam.

#### 04.5 R1. Onde o responsável do cartão é resolvido para pessoa

- **Opções**: 1) no workflow, no despacho, com o `cardAssignee` da entrada (`EffectViews.assigneeOf`), e o `run-core` recebe o responsável já resolvido no efeito: ganha o mesmo ponto que já monta o formulário da etapa e um núcleo que só registra o que o motor fez (o motor é a verdade, NOTE do `ProcessRun`); perde nada. 2) no `ProcessRun.openStep`, com o `cardAssignee` do agregado: perde, porque o efeito teria de trazer a forma "responsável do cartão" ao núcleo, e o núcleo passaria a decidir o que o workflow já sabe.
- **Escolhida**: 1.
- **Por quê**: segue o pedido do coordenador ("no despacho do `InterpreterWorkflow`/`EffectViews`, resolve o responsável da etapa pelo `StepAssignee` do `RunOpenStep`") e o padrão atual (o formulário também é montado no workflow).

#### 04.5 R2. Tipo do responsável no núcleo

- **Opções**: 1) `TaskAssignee(Kind, id)` novo no `run-core`, com `Kind` `PERSON` e `ROLE` (as duas formas do contrato): ganha um tipo fechado, sem a forma "responsável do cartão", que no fato já não existe; perde nada. 2) reaproveitar o `StepAssignee` da `process-graph`: perde, porque ele tem a terceira forma, que o `task.dispatched.v1` recusa (`unresolved-card-assignee` nos exemplos inválidos), e o núcleo do `run` passaria a depender da lib do grafo.
- **Escolhida**: 1.

#### 04.5 R3. Responsável do cartão sem responsável no cartão

- **Opções**: 1) ausente (qualquer membro com a permissão), como pede o contrato ("Opcional: sem ele, essas etapas ficam para qualquer membro"): ganha a tarefa sempre operável; perde nada. 2) recusar ou encerrar a etapa: perde a execução parada por um dado do cartão.
- **Escolhida**: 1 (instrução do coordenador e descrição do `run.start-requested.v1`).

#### 04.5 R4. Forma do `dueAt` e do responsável no histórico do Temporal

- **Opções**: 1) `String dueAt` (ISO-8601, `Instant.toString`) e `AssigneeView(kind, id)` com textos, como os demais campos das formas serializáveis e como o `checkedUntil` do reconciliador: ganha o histórico legível e nenhum módulo do Jackson a mais no conversor do Temporal; perde a conversão na tradução. 2) `Instant` direto: perde, porque depende do conversor do Temporal tratar `java.time` (não conferido aqui) e mudaria o padrão das formas serializáveis.
- **Escolhida**: 1.
- **Fonte**: `ClosedRunsReconciliation.java:46-50` (instante em texto no histórico).

#### 04.5 R5. Compatibilidade com os históricos e as projeções antigas

- **Opções**: 1) componentes novos anuláveis (`RunInput.cardAssignee`, `EffectView.StepOpened.assignee` e `dueAt`), que o Jackson lê como `null` quando faltam, e nenhum construtor secundário nesses records: ganha o replay dos históricos gravados e a atividade de um workflow anterior funcionando; perde nada. 2) construtores secundários com a assinatura antiga: perde, porque record com mais de um construtor pode confundir a desserialização do Jackson, e todos os que constroem estão na minha lista.
- **Escolhida**: 1. Conferido pelo `RecordedHistoriesReplayTest`.

#### 04.5 R6. Construções dos records alterados nos testes

- **Opções**: 1) atualizar cada construção (todas na minha lista), sem construtor de conveniência no núcleo: ganha cada ponto decidindo explicitamente (o fixture `InMemoryRuns` e o `RunItem` precisavam carregar o campo, ou o perderiam em silêncio); perde um diff maior nos testes. 2) construtores antigos de conveniência: perde, porque esconderiam exatamente esses pontos.
- **Escolhida**: 1. Conferido por um script que contou os argumentos de cada construção antes da validação.

#### 04.5 R7. Cálculo do vencimento

- **Opções**: 1) abertura (`Workflow.currentTimeMillis()`) mais o prazo, numa data em UTC (`OffsetDateTime`), com a unidade pelo mapa `minutes`/`hours`/`days`/`weeks` -> `ChronoUnit`: ganha semana e dia pelo calendário, sem horário de verão (UTC), e o relógio determinístico do workflow; perde nada (o grafo não tem mês). 2) converter tudo em minutos (`Duration`): ganha um caminho só; perde a leitura direta "dias e semanas pelo calendário" que o coordenador pediu.
- **Escolhida**: 1. O prazo chega já válido (`RunStep.dueIn()` só devolve quantidade inteira de 1 a 999 numa unidade conhecida), então o mapa sempre acha a unidade.

#### 04.5 R8. Onde o `dueAt` fica guardado para o 04.10

- **Opções**: 1) no mapa `dispatched` do workflow, como `Dispatched(step, dueAt)`, calculado uma vez no despacho: ganha o mesmo instante para o temporizador do 04.10, sem recalcular (o replay repete o relógio do workflow); perde: o componente `dueAt` fica sem leitor até o 04.10 (uma análise estática pode apontá-lo como não usado). 2) recalcular no 04.10: perde a garantia de usar o mesmo instante da mensagem.
- **Escolhida**: 1 (instrução do coordenador).

#### 04.5 R9. O responsável do cartão no item da execução

- **Opções**: 1) atributo `cardAssignee` em texto, fora do item quando falta (como `processName`): ganha a reentrega do início, que relê a execução gravada antes de chamar o motor, levando o mesmo responsável ao workflow; perde nada. 2) não gravar: perde o responsável quando a reentrega encontra a execução já gravada (`RecordRunStart.foundOrRecorded`).
- **Escolhida**: 1.

#### 04.5 R10. O responsável do cartão no fato `run.started.v1`

- **Opções**: 1) não acrescentar (o fato fica na execução, sem consumidor de fora, e o pedido não falou dele): ganha nenhum campo sem uso; perde o responsável na linha do tempo. 2) acrescentar: perde, porque não foi pedido e não há leitor.
- **Escolhida**: 1.

#### 04.5 R11. Como validar

- O comando do coordenador, uma vez, pela trava e pelo `heavy-run`, em segundo plano com log e espera pela linha `exit=` com tempo limite. Passou na primeira rodada.

### 04.10 (12/12 02:12): quem faz o temporizador e o motivo `expired`

- **Questão**: o 04.10 mexe no `InterpreterWorkflow` (temporizador do prazo, versão do código do workflow), no fato `TaskWithdrawn` (motivo `expired` quando a etapa fecha pelo prazo) e num teste contra o Floci; o `task` já trata o motivo e o estado `expired` (04.3, e o consumidor está com o outro agente).
- **Opções**: 1) o mesmo agente do `run`, que acabou de guardar o `dueAt` junto da etapa despachada e conhece o workflow e o rig de teste, com a mesma lista (`apps/backend/run/**`, `packages/run-persistence/**`): ganha o contexto pronto; perde nada, porque a lista não cruza com os outros dois agentes. 2) fazer no contexto principal: perde contexto e o paralelismo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration`.
- **Fonte**: retorno do 04.5 no `run` ("`Dispatched.dueAt` ainda não é lido por ninguém").

### 04.7 a 04.9 e 04.5 (12/12 02:22): decisões do agente na aplicação do `task` e no consumidor

Origem: retorno do agente do 04.3 no trabalho do 04.7 a 04.9 e do consumidor do 04.5, lido às 02:22 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0407.md`), transcrito sem mudança de conteúdo. Validação dele: `task-core` 155 testes (100%/100%), `task-persistence` 74 (100%/99,26%), `task` 92 (98,61%/95,89%), `task-consumer` 37 (95,77%/93,15%), sem falha; OpenAPI regenerado pelo build.

#### 04.7 F1. `Idempotency-Key` nas três escritas novas

- **Opções**: 1) exigir, como na decisão: ganha a regra do `board` ("todo pedido de escrita exige `Idempotency-Key`") e do ADR 0032, o mesmo caminho (`Commands`, recibo na transação) e a mesma resposta na repetição; perde que o cliente gera uma chave a mais por ação, mas o painel já faz isso para a decisão. 2) opcional, com chave gerada no servidor quando falta: perde, porque são dois caminhos e a repetição sem chave não devolve a resposta original. 3) nenhuma, confiando na idempotência natural: perde, porque a reatribuição repetida depois de outra pessoa reatribuir sobrescreveria a dela, e o recibo da transação precisa de uma chave de qualquer jeito.
- **Escolhida**: 1.
- **Por quê**: segue a regra do `board` (`apps/backend/board/README.md`, "Idempotência") e o ADR 0032. A natureza idempotente de assumir e devolver continua valendo, como segunda proteção.

#### 04.7 F2. Status de sucesso

- **Opções**: 1) `200` com a tarefa como ficou nas três rotas: ganha o painel atualizado sem nova leitura e o mesmo corpo na repetição pelo recibo. 2) `201` com `Location` para o claim e `204` para o `DELETE`: perde o corpo, e o `201` mentiria na repetição sem mudança. 3) `202`, como a decisão: perde, porque o efeito é síncrono e não há entrega a outro serviço.
- **Escolhida**: 1.
- **Por quê**: a mudança acontece toda na gravação (não há processo depois). A decisão usa `202` porque o workflow aplica a decisão depois.

#### 04.7 F3. Forma do corpo da reatribuição e do responsável na resposta

- **Opções**: 1) `{"kind":"person"|"role"|"anyone","id"}`, igual ao `assignee` do `task.dispatched.v1`, com `anyone` explícito e `id` nulo: ganha um formato só no contrato e na API e o "qualquer membro" visível. 2) `{"assignee":{...}}` aninhado: ganha nada além de mais um nível. 3) `assignee: null` para qualquer membro: perde a explicitação e complica o corpo da reatribuição ("tirar o responsável").
- **Escolhida**: 1.
- **Por quê**: o esquema do `contracts` usa `{kind, id}` e quem orquestra pediu "pessoa, papel ou qualquer membro".

#### 04.7 F4. Validação do corpo da reatribuição

- **Opções**: 1) estrita: pessoa e papel exigem `id` não vazio, e `anyone` com `id` recusa (`400 invalid_input`). 2) tolerante: ignora o `id` em `anyone`. Ganha menos `400`; perde o pedido ambíguo, que passa sem aviso.
- **Escolhida**: 1.
- **Por quê**: rule `security` (validar na fronteira com esquema explícito). O `kind` é conferido pelo `@Pattern` e o `id` no `toAssignee`, os dois com o corpo comum de erro.

#### 04.7 F5. Memória da consulta de membros por requisição

- **Opções**: 1) uma chamada ao `access` a cada uso, como o `AccessPeople` do `board`: perde, porque a retentativa da gravação, até 3, relê os papéis a cada tentativa. 2) uma leitura por pessoa e workspace por requisição (`memoize` num bean `@RequestScoped`), como o `AccessGrants` faz com o `/me`.
- **Escolhida**: 2.
- **Por quê**: limita a duas consultas por comando (o `/me` e um membro), o que o `AccessClientDeadlineTest` fixa contra os 29 s da função. A mudança de papel continua valendo no pedido seguinte.

#### 04.7 F6. Falhas do `access` na consulta de membro

- **Opções**: 1) `404` = não participa (`null`); o resto vira erro interno (500), com a causa no log: ganha o padrão do `AccessGrants` e do `board`, sem vazar o status do `access`. 2) repassar o status do `access`: perde, porque um 401 do `access` chegaria como se fosse do `task`.
- **Escolhida**: 1.
- **Por quê**: o padrão que quem orquestra pediu ("o padrão do `AccessGrants`") e a rule `error-handling`.

#### 04.7 F7. Fim dos construtores de transição e do `NoPeople`

- **Opções**: 1) tirar, porque a aplicação passou a montar a `People` e o consumidor não usa esses casos de uso. 2) manter: perde, porque fica código morto que fecha por padrão sem aviso.
- **Escolhida**: 1.
- **Por quê**: pedido de quem orquestra ("se não sobrar uso"), e o `rg` não acha mais uso.

#### 04.7 F8. Onde ficam as rotas novas

- **Opções**: 1) uma classe por caminho base (`MyTasksResource`, `TaskClaimsResource` com `POST` e `DELETE current`, `TaskAssignmentsResource`), como o `TaskDecisionsResource`. 2) tudo no `TasksResource`: perde classes enxutas e mistura leitura com escrita.
- **Escolhida**: 1, com os parâmetros comuns das listas no `ListQuery`, em vez de duplicar `stateOf` e `given`.
- **Por quê**: o padrão vigente no serviço (o recurso da decisão já é separado) e a rule de organização (um conceito por arquivo).

#### 04.7 F9. Rotas no `serverless.yml`

- **Opções**: 1) declarar as quatro no `httpApi`: ganha as rotas alcançáveis no Floci e na AWS. 2) não mexer: perde, porque o API Gateway não encaminharia as rotas novas.
- **Escolhida**: 1.
- **Por quê**: o `serverless.yml` lista cada rota; o briefing permite mudá-lo "só se for preciso", e é.

#### 04.7 F10. Mensagem do `run` com responsável ou prazo inválido

- **Opções**: 1) recusar a mensagem (volta à fila e, esgotadas as entregas, vai para a DLQ), como o `MessageValues` faz com campo inválido: ganha o erro de contrato visível. 2) abrir a tarefa como de qualquer membro e sem prazo: perde, porque esconde o erro e abre a tarefa para quem não devia.
- **Escolhida**: 1. `null` vale como ausente (o esquema diz "opcional").
- **Por quê**: o padrão do consumidor (`MessageValues`, "o campo que falta ou vem com outro tipo recusa a mensagem inteira") e a regra de fechar por padrão.

#### 04.7 F11. Como testar "duas pessoas assumindo ao mesmo tempo" na aplicação

- **Opções**: 1) pedidos HTTP concorrentes: perde, porque o servidor de teste no runtime da Lambda atende um pedido por vez (rule `services-java`). 2) a interferência do `InMemoryTasks` (o claim de Bruno gravado logo antes da gravação de Ana), que exercita a condição de revisão e a releitura pela rota inteira.
- **Escolhida**: 2, mais um teste sequencial (Bruno assume, Ana recebe `409`).
- **Por quê**: é a corrida real (revisão velha, releitura, erro de domínio), reproduzível.

#### 04.7 F12. Regeneração do OpenAPI

- **Opções**: 1) `./gradlew :task:quarkusBuild`, o comando que o `build` do Nx roda (`tools/serverless/.../resolve-java-targets.ts`), à parte dos testes e na mesma trava. 2) editar o YAML à mão: perde, porque o README diz que só o build grava o contrato.
- **Escolhida**: 1.
- **Por quê**: o README do `task` ("Só o build grava o contrato") e o pedido de quem orquestra.

#### 04.7 F13. Segunda rodada de validação

- **Opções**: 1) ficar com a rodada 1 (todos os projetos acima da meta): perde a cobertura da repetição pela chave em devolver e reatribuir, código novo meu. 2) acrescentar três testes e rodar só o `task` de novo, junto com a regeneração do OpenAPI, que precisava de uma execução à parte de qualquer jeito.
- **Escolhida**: 2.
- **Por quê**: custo de 31 s de teste, que entraram na mesma execução da regeneração do OpenAPI.

#### 04.7 F14. 403 x 404 para quem não vê a tarefa ao assumir ou decidir

- **Escolhida**: o 403 (`not_eligible`, `not_assignee`) da tabela do plano, como quem orquestra confirmou depois do 04.3. Nada mudou no código.

### 04.7 (12/12 02:22): delegar a etapa a um cartão filho e a visibilidade

- **Questão**: o `board` lê a tarefa no `task` com o token de quem delega (`TaskServiceTasks`); com a regra de visibilidade do 04.1, quem não responde pela tarefa e não tem `tasks:assign` recebe 404 e não consegue delegar a etapa.
- **Opções**: 1) aceitar: delegar resolve a etapa por um cartão filho, e só quem responde por ela (ou distribui o trabalho) deve poder fazê-lo; o painel mostra a ação só para quem pode (04.15): ganha a mesma regra em todas as formas de agir sobre a tarefa; perde a delegação por quem só tinha `tasks:complete` e não é elegível. 2) o `board` ler a tarefa com credencial de máquina: perde, porque o ADR 0033 deixa a máquina fora do `access` e a autorização tem de ser a da pessoa.
- **Escolhida**: 1.
- **Por quê**: segue a escolha "quem vê a tarefa e quem assume" do 04.1 e o ADR 0033 (a API autoriza com a identidade da pessoa).
- **Fonte**: retorno do agente ("Achados para quem orquestra", item 2); `apps/backend/board/src/main/java/dev/processplatform/board/adapters/out/rest/TaskServiceTasks.java`.

### 04.12 (12/12 02:22): quem faz a allowlist do BFF

- **Questão**: o teste de contrato do BFF (`task_routes_test.go`) exige a lista de rotas do `task` igual ao OpenAPI, que ganhou quatro rotas; faltam também o README e o smoke local do BFF.
- **Opções**: 1) o agente da aplicação do `task`, que escreveu as rotas e o OpenAPI, com a lista `apps/backend/backoffice-bff/**`: ganha o contexto das rotas; perde nada, porque nenhum outro agente está no BFF. 2) fazer no contexto principal: perde contexto.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration`.
- **Fonte**: retorno do 04.7 ("Achados", item 1).

### 04.10 (12/12 02:23): decisões do agente no temporizador e no vencimento

Origem: retorno do agente do `run` no 04.10, lido às 02:23 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0410.md`), transcrito sem mudança de conteúdo. Validação dele: `run-core` 124 testes (0,9990/0,9915), `run-persistence` 66 (1,0000/0,9806), `run-worker` 130 (0,9647/0,9321), sem falha; replay dos históricos gravados passou; o `FlociExpiryTest` compila e roda depois da implantação (04.11).

#### 04.10 E1. Mecanismo de versão do código do workflow

- **Opções**: 1) `Workflow.getVersion("deadline-timers", DEFAULT_VERSION, 1)` só quando há etapa com prazo, além do Worker Versioning `PINNED` que o worker já usa: ganha o histórico gravado e qualquer execução anterior refeitos sem temporizador (mesmos comandos), e a proteção continua de pé se o motor passar a `AUTO_UPGRADE` na AWS (ADR 0029, linha 31); perde um marcador no histórico das execuções com prazo. 2) só o `PINNED`: ganha nenhum marcador; perde a garantia no replay de um histórico antigo com prazo e na troca para `AUTO_UPGRADE`. 3) gravar de novo os históricos: perde a prova de que o código novo refaz os antigos.
- **Escolhida**: 1.
- **Por quê**: pedido do coordenador; o `getVersion` chamado só quando há etapa com prazo não deixa marcador nas execuções sem prazo, e os históricos gravados (sem `dueIn`, conferido decodificando os payloads) nem chegam a chamá-lo.
- **Fonte**: `EngineWorker.java:70-77` (`PINNED`); ADR 0029; payloads de `src/test/resources/histories/*.json`.

#### 04.10 E2. Como esperar o vencimento

- **Opções**: 1) `Workflow.await(prazo restante, fila não vazia)` a cada volta do laço, recalculando o mais próximo: ganha o código mais curto e óbvio; perde: cada decisão ou sinal que chega antes do prazo cancela o temporizador e cria outro na volta seguinte (mais eventos no histórico). 2) um `Workflow.newTimer` por prazo, guardado até vencer: ganha um temporizador por prazo; perde mais estado no workflow (o temporizador de cada etapa e o cancelamento quando ela sai).
- **Escolhida**: 1 (sugerida pelo coordenador).

#### 04.10 E3. Decisão e vencimento juntos

- **Opções**: 1) a fila primeiro: a decisão que o validador do update já aceitou resolve a etapa, e o prazo dela deixa de valer; o vencimento só vale com a fila vazia: ganha a decisão da pessoa, que o `task` só repassa antes do `dueAt` (o `task` recusa a decisão tardia com `task_expired`); perde: uma decisão aceita entre o `dueAt` e o disparo do temporizador vence o prazo. 2) o vencimento primeiro: perde a decisão tomada dentro do prazo e já aceita, que seria recusada com `step_already_resolved` depois.
- **Escolhida**: 1. A decisão que chega depois do vencimento aplicado é recusada pelo validador com `step_already_resolved` (coberto por teste).

#### 04.10 E4. O prazo durante a pausa

- **Opções**: 1) o prazo corre, mas nada vence enquanto a execução está pausada; a etapa que venceu na pausa vence na retomada, logo depois de o motor voltar a correr: ganha a pausa sem efeito nenhum e o `dueAt` publicado no `task.dispatched.v1` sempre verdadeiro; perde: a pessoa que pausou encontra a tarefa vencida na retomada. 2) vencer durante a pausa: perde a pausa, que para a execução, e a decisão recusada na pausa. 3) congelar o prazo e estendê-lo pela duração da pausa: perde o `dueAt` que o `task` já recebeu e usa para recusar a decisão tardia, que ficaria diferente do vencimento real.
- **Escolhida**: 1.

#### 04.10 E5. O aviso ao `task` quando o vencimento encerra a execução

- **Opções**: 1) a etapa vencida sai sempre como `task.withdrawn.v1` com `expired`, também no passo que encerra a execução (projetado antes do `run.closed.v1`): ganha a tarefa fechada como vencida em todos os casos; perde: a tarefa recebe também o `run.closed.v1`, que para ela já fechada não muda nada. 2) seguir a regra do passo que encerra (só `DecisionTaken`, e o `run.closed.v1` fecha): perde o motivo `expired` quando o caminho de vencimento vai direto ao Fim.
- **Escolhida**: 1 (pedido do coordenador: "quando a etapa fecha pelo prazo, o aviso ao `task` é o `task.withdrawn.v1` com `reason` `expired`").

#### 04.10 E6. Quais prazos o temporizador cobre

- **Opções**: 1) só o `dueAt` das etapas despachadas (tarefa humana e aprovação com prazo válido): ganha o escopo do passo; perde o prazo da espera por evento e o temporizador do desenho (nó Temporizador), que continuam resolvidos por fora. 2) também os da espera e do Temporizador: perde o escopo e muda etapas que a 04 não cobre.
- **Escolhida**: 1. O vencimento da espera e o nó Temporizador são de outra entrega (o plano 06 trata do temporizador do desenho).

#### 04.10 E7. Recusa do vencimento pelo interpretador

- **Opções**: 1) a etapa fica sem prazo e um `warn` vai ao log: ganha o laço sem repetição sem fim, que travaria a tarefa do workflow (detector de impasse do Temporal); perde: o caso fica só no log. 2) falhar a tarefa do workflow: perde a execução parada, tentando de novo para sempre. 3) não tratar: perde o mesmo que 2.
- **Escolhida**: 1. Pelo desenho, não acontece (só etapas com prazo válido têm `dueAt`), e por isso não tem teste.

#### 04.10 E8. Causa da projeção do vencimento

- **Opções**: 1) `<runId>/expired-<ficha>`, no padrão das causas que o próprio workflow cria (`<runId>/<causa>` e `<runId>/<estado>-<n>`): ganha uma chave estável e única por vencimento, para a atividade repetida não projetar duas vezes; perde nada. 2) um id novo a cada tentativa: perde a idempotência da projeção.
- **Escolhida**: 1.

#### 04.10 E9. Como provar "decisão e vencimento juntos" no teste

- **Opções**: 1) pausar, deixar o prazo vencer, segurar a atividade da retomada (`holdResults`) e mandar a decisão enquanto ela está segura: ganha a fila com a decisão e o prazo vencido na mesma volta do laço, de forma determinística; perde um portão a mais no `FakeActivities`. 2) mandar a decisão perto do prazo e torcer pela ordem: perde o teste estável.
- **Escolhida**: 1, no padrão do `holdLoads` que o rig já tem.

#### 04.10 E10. O processo da prova no Floci

- **Opções**: 1) um segundo processo no `prove-start.sh`, com a tarefa humana de prazo de 1 min (o menor `Duration` válido) e o caminho de vencimento ligado a uma tarefa: ganha a prova isolada dos outros `flociTest` e um passo visível (`late`) para esperar; perde mais um processo no workspace descartável (apagado no fim). 2) mudar o processo que os outros testes usam: perde os testes existentes, que esperam as duas etapas de hoje.
- **Escolhida**: 1.

#### 04.10 E11. Onde fica o `FlociExpiryTest`

- **Opções**: 1) `adapters/in/engine`, porque prova o temporizador do workflow, entregando o início pela rota da fila como os outros: ganha o teste junto do que ele prova; perde nada. 2) `adapters/in/queue`, junto do `FlociRunStartTest`: perde a relação com o workflow.
- **Escolhida**: 1.

#### 04.10 E12. Como validar

- O comando do coordenador, uma vez, pela trava e pelo `heavy-run`, em segundo plano, esperando a linha `exit=` com tempo limite. Passou na primeira rodada; o `flociTest` só foi compilado.

### 04.11 (12/12 02:24): onde fica o smoke de duas pessoas

- **Questão**: o 04.11 pede o smoke "pessoa A assume e decide; pessoa B não vê tarefa de papel que não tem"; o `task:smoke` só confere saúde, 401, 403 e lista vazia, e o `run:smoke:journey` já publica um processo, inicia a execução num cartão, espera a tarefa e decide.
- **Opções**: 1) estender o `run:smoke:journey` com a tarefa atribuída a um papel, duas pessoas (uma com o papel, outra sem), a caixa (`/me/tasks`) de cada uma, assumir e decidir; o `task:smoke` ganha só as rotas novas sem tarefa (401, 403, caixa vazia): ganha o percurso inteiro num script que já tem a execução de ponta a ponta; perde um smoke do `task` que dependa do `run` para ter tarefa. 2) montar a tarefa só no `task:smoke`: perde, porque a tarefa só nasce pelo despacho do `run` (não há rota de criação).
- **Escolhida**: 1, com o agente do `run` (lista `apps/backend/run/**` e `apps/backend/task/scripts/**`; o agente do BFF está só no `backoffice-bff`).
- **Por quê**: a tarefa nasce da execução (ADR 0040), e o script da jornada já faz o caminho até ela.
- **Fonte**: plano 04 (04.11); inventário do 04.1 (`task:smoke` e `run:smoke:journey`).

### 04.14 (12/12 02:25): decisões do agente do editor do painel

Origem: retorno do agente do editor, lido às 02:25 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0414-editor.md`), transcrito sem mudança de conteúdo. Validação dele: 162 testes em 12 specs do painel, sem falha; `tsc --noEmit` do `tsconfig.spec.json` só com um erro anterior e fora da lista (`src/shared/hooks/use-bff-session.spec.tsx:55`); Biome limpo.

#### 04.14 D1. Onde fica a regra `port-unlinked:expired` e o `invalid-assignee` no painel

- **Questão**: o briefing pede que a validação do painel dê a mesma issue que o Java para a tarefa com prazo sem ligação na porta `expired` e o `invalid-assignee` para a forma inválida.
- **Fonte**: `apps/frontend/backoffice/AGENTS.md` ("o editor mostra os problemas que a validação do `process` aponta", ADR 0028); `processos/use-document-validation.ts` (o editor pede a validação ao serviço a cada edição); `processos/validation-issues.ts` (só converte as issues do serviço); `rg "port-unlinked|invalid-dueIn" apps/frontend` sem resultado. O painel não tem mais validador próprio.
- **Opções**: 1) não escrever regra no painel: as issues da tela já são as do `process` (que, depois do 04.4, dá `port-unlinked:expired:<nó>` e `invalid-assignee`); o painel só precisa desenhar a porta e gravar o campo para a pessoa conseguir ligar e corrigir: ganha a paridade por construção (uma fonte só); perde nada. 2) reescrever um validador local para essas duas regras: perde, porque recria o que a ADR 0028 tirou do navegador e abre uma segunda fonte que pode divergir.
- **Escolhida**: 1.
- **Por quê**: a paridade de hoje é por construção; o `ValidationParityTest` compara o Java com fixtures, e não roda código do painel. O comentário dele ("antes de o painel ter a porta: o painel precisa dar as mesmas") ficou desatualizado; não edito (fora da lista) e relato.

#### 04.14 D2. Quais demos e amostras do painel ganham o caminho de vencimento

- **Questão**: o briefing pede caminho de vencimento em "demo-1 a demo-5, sample-definition-*, sample-process.ts, onde estiverem no backoffice".
- **Fonte**: `rg -l dueIn apps/frontend/backoffice/src` e `fd demo|sample` no painel e no e2e: as demos `demo-1` a `demo-5` e as `sample-definition-*` não existem mais no painel (só como fixtures do Java em `apps/backend/process/src/test/resources/validation-parity/`); o `processos/model/sample-process.ts` não tem prazo (Início, "Primeira etapa" do tipo `task` e Fim). A única amostra com tarefa com prazo é a do e2e, `purchase-process.json` (`request`, 2 dias, e `approve`, 1 dia, no rascunho e na versão 1).
- **Opções**: 1) mexer só no `purchase-process.json`, e relatar que as fixtures do Java ficam como estão (fora da lista): ganha o escopo da lista; perde nada no painel. 2) dar prazo e vencimento ao `sample-process.ts`: perde, porque o exemplo com que o processo novo nasce é o menor fluxo completo, sem prazo, e mudar isso não foi pedido.
- **Escolhida**: 1.
- **Por quê**: não há demo do painel com prazo; inventar uma seria escopo novo.

#### 04.14 D3. Como o editor lê os papéis e os membros do workspace ativo

- **Questão**: o campo de responsável escolhe um papel (ID) ou uma pessoa entre os membros (ID interno), sem `GET /access/people` (que exige `members:manage`).
- **Fonte**: `src/shared/api/access-api.ts` (`workspace(id)`, `GET /access/workspaces/{id}`, devolve `roles` e `members` com `personId`); `apps/backend/access/core/.../ResolveGrants.java` e `Grants.of` (qualquer membro do workspace, ou quem administra a plataforma, lê; sem conferir permissão); o quadro já usa a mesma leitura para as pessoas (`quadro/store/board-readings.ts:63`, `quadro/store/use-workspace-store.ts:28`, com `createAccessApi()` como padrão).
- **Opções**: 1) reaproveitar `AccessApi.workspace` sem mudar o `access-api.ts`: ganha nenhuma função nova e a mesma leitura do quadro; perde nada. 2) acrescentar leituras separadas de papéis e membros: perde, porque o `access` não tem `GET` de papéis nem de membros em lista (`openapi.yaml`: só `POST /roles`, `PUT /roles/{id}`, `GET /members/{personId}`).
- **Escolhida**: 1.

#### 04.14 D4. Como o painel abre a porta "Prazo expirado" da tarefa humana e da aprovação

- **Questão**: `model/ports.ts` só abria a `expired` na espera por evento com `deadline`, num caso fixo (`eventPorts`).
- **Fonte**: decisão D8 do 04.4 (no Java, uma fonte só: o `PortSpec` com `presentWith`, lido por `Ports.presentOutputs` para toda porta condicionada) e D9 (a `expired` vem por último: `[out, expired]`, `[approved, rejected, expired]`).
- **Opções**: 1) uma tabela do painel com o campo de prazo que abre a saída em cada tipo (`wait-event` -> `deadline`; `human-task` e `approval` -> `dueIn`), aplicada depois das saídas do modo de saída: ganha o mesmo desenho do Java e a ordem do D9, e a espera continua com as mesmas portas; perde nada. 2) mais dois casos fixos nas funções de cada modo: perde a fonte única e repete a mesma regra três vezes.
- **Escolhida**: 1.
- **Por quê**: espelha o `presentWith` do catálogo; o resto do editor (ligar, apagar a ligação quando o prazo sai, rótulo e significado da conexão, inserir bloco numa conexão pela primeira saída) já lê `outputPorts` e passa a valer sem mudança.

#### 04.14 D5. Como o bloco desenha a tarefa humana com duas saídas

- **Questão**: `nodes/block-node.tsx` desenhava uma saída só em todo tipo de saída única (`spec.output === 'single'`), e a `expired` da tarefa humana com prazo não apareceria no canvas.
- **Opções**: 1) saída única só quando o tipo é de saída única e tem uma saída; com a `expired`, as saídas com nome (`NamedOutputs`), como na aprovação e na espera, e a saída normal sem nome visível (o nome acessível continua "Saída de X"): ganha os nomes acessíveis de hoje sem mudança (o e2e procura "Saída de ..."); perde: a saída normal fica sem legenda ao lado de "Prazo expirado". 2) dar nome à saída normal ("Concluída") quando há prazo: perde, porque o nome entra no rótulo da conexão (`edgeLabel`) e no nome acessível ("Saída Concluída de X"), e diverge do Java (`OutputPort(out, NEXT, null)`).
- **Escolhida**: 1.
- **Por quê**: mantém a porta igual à do Java e os nomes acessíveis de hoje; a legenda "Prazo expirado" já distingue as duas.

#### 04.14 D6. O que a leitura do rascunho no painel aceita no `assignee`

- **Questão**: o Java (C1 do 04.4) guarda qualquer objeto com `kind` em texto e `id` opcional, e a validação aponta `invalid-assignee`; o painel lê cada campo do rascunho "pela mesma regra da tela" e tira o que não serve, contando o ajuste (`draft-fields.ts`, `sanitizeBlockData`).
- **Opções**: 1) a regra da tela: fica o papel e a pessoa com o `id` (texto com conteúdo) ou ainda sem ele (escolha em andamento, que a validação do `process` aponta como `invalid-assignee`), e o responsável do cartão sem `id`; sai a forma desconhecida, e sai o `id` do responsável do cartão ou o `id` que não é texto com conteúdo, com a contagem de ajuste: ganha o mesmo tratamento dos outros campos do painel (prazo, canal, desfecho) e uma tela que só mostra o que sabe editar; perde: a forma desconhecida vinda de fora some na abertura do editor, com o aviso de valores ajustados, em vez de aparecer como problema no bloco. 2) guardar o valor cru, como o Java: perde, porque o seletor da tela não tem como mostrar uma forma que não conhece, e o painel passaria a ter um campo fora do padrão de leitura dos demais.
- **Escolhida**: 1.
- **Por quê**: segue o padrão do módulo (rule `typescript`: "problema igual, solução igual"); o `invalid-assignee` continua aparecendo para o caso que a tela produz (papel ou pessoa sem a escolha), que vem da validação do serviço.

#### 04.14 D7. Quando e onde o editor lê os papéis e os membros

- **Questão**: o campo precisa da lista de papéis e de membros do workspace ativo; a leitura custa um `GET /access/workspaces/{id}` (que, no `access`, busca o perfil de cada membro).
- **Fonte**: padrões do editor: `callable-processes.tsx` e `block-catalog-context.tsx` (contexto com valor padrão fora do editor); `use-block-catalog.ts` (leitura por workspace, com nova tentativa); quadro: `quadro/store/use-workspace-store.ts` (`people ?? createAccessApi()`, leitura sob demanda e guardada uma vez em `board-readings.ts:55-70`). O e2e do editor não simula `/access/workspaces/{id}` (só o do quadro, `support/board-service/workspace-details.ts`, fora da minha lista).
- **Opções**: 1) contexto no `ProcessWorkspace`, uma leitura por workspace, feita só quando o campo precisa da lista (papel ou pessoa escolhidos) e guardada para os blocos seguintes, com nova tentativa na falha; o cliente do `access` entra por uma prop opcional com o `createAccessApi()` como padrão, como no quadro: ganha nenhuma chamada nova para quem não usa papel nem pessoa (inclusive nos e2e do editor de hoje e no `page.spec.tsx`), e a lista lida uma vez; perde um provedor com estado. 2) ler ao abrir o editor, como o catálogo de nós: ganha o código mais curto; perde: toda abertura do editor chamaria o `access`, e os e2e de hoje fariam um pedido que ninguém simula. 3) ler dentro do campo, a cada bloco selecionado: perde: um pedido por seleção.
- **Escolhida**: 1.
- **Por quê**: a lista só é necessária na escolha de papel ou pessoa; o padrão de injeção é o do quadro, e o de contexto é o do editor.

#### 04.14 D8. Como a tela monta o responsável

- **Questão**: quatro formas (nenhum, papel, pessoa, responsável do cartão); papel e pessoa pedem uma segunda escolha, na lista do workspace.
- **Opções**: 1) um seletor "Responsável" com as quatro formas e, para papel e pessoa, um segundo seletor ("Papel" ou "Pessoa") com a lista; escolher a forma grava `{kind}` já na hora (o papel e a pessoa sem `id` até a escolha, que a validação do `process` aponta como `invalid-assignee`), e voltar a "Qualquer membro" apaga o campo: ganha a tela como reflexo direto do documento (o padrão de "Outro" no desfecho, que grava `outcomeLabel: ''` e pede o nome) e o `invalid-assignee` visível enquanto a escolha não termina; perde: um rascunho salvo nesse meio-tempo leva o responsável incompleto, que a publicação recusa. 2) só gravar quando o papel ou a pessoa forem escolhidos, guardando a forma em estado local: perde, porque a tela e o documento divergem (trocar de bloco e voltar perde a forma) e o estado local some na troca de bloco. 3) um seletor só, com papéis e pessoas misturados em grupos: perde a clareza e o lugar do responsável do cartão.
- **Escolhida**: 1.
- **Por quê**: o documento é a fonte de verdade da tela; a validação já aponta o incompleto.
- **Textos da tela**: "Qualquer membro com a permissão", "Um papel do espaço", "Uma pessoa do espaço", "O responsável do cartão", com uma ajuda por forma; o id que não está mais na lista aparece como "Papel que não está mais neste espaço" ou "Pessoa que não participa mais deste espaço", para a escolha gravada não sumir do seletor.

#### 04.14 D9. O rótulo do "Tem prazo de atendimento"

- **Opções**: 1) "Tem prazo de atendimento (abre a saída Prazo expirado)", como o da espera ("Tem prazo (abre a saída Prazo expirado)"): ganha o aviso, na hora de ligar o prazo, de que aparece uma saída que precisa de ligação; perde: o teste de unidade que procura o rótulo antigo muda junto (`block-properties-tasks.spec.tsx`); o e2e não usa esse rótulo (`rg` em `backoffice-e2e/src`). 2) manter o rótulo: perde a pista de por que a saída nova apareceu.
- **Escolhida**: 1.
- **Por quê**: o comportamento mudou (o prazo passou a abrir a saída), e o rótulo da espera já é o padrão do editor para isso.

#### 04.14 D10. O caminho de vencimento da amostra `purchase-process.json` do e2e

- **Questão**: a tarefa `request` (2 dias) e a aprovação `approve` (1 dia) têm prazo, no rascunho e na versão 1, e sem ligação na `expired` a publicação é recusada no `process` real.
- **Fonte**: o que o e2e confere da amostra: `support/execution/run-scripts.ts` (paradas por id: `request`, `approve`, `quote`, `reserve`, `payment/pay-check`, e os fins "Compra feita" e "Compra recusada"); `process-runs.spec.ts`, `process-subprocess.spec.ts`, `process-tasks.spec.ts`, `board-process*.spec.ts`, `board-views.spec.ts` e `process-run-lists.spec.ts` (nomes de etapas e do processo, nenhuma contagem de blocos ou conexões da amostra); a validação simulada do e2e (`support/process-service/validation-answers.ts`) só olha se o bloco tem alguma saída ligada.
- **Opções**: 1) um fim novo, "Pedido vencido" (`overdue`, desfecho `expired`), ligado às duas saídas `expired`, no rascunho e na versão 1: ganha o recurso visível na amostra, com o desfecho "Expirado" que já existe, sem mudar nenhum nome nem caminho conferido; perde: um bloco e duas conexões a mais no diagrama. 2) ligar as duas saídas ao fim "Compra recusada": ganha nenhum bloco novo; perde: vencer o prazo de preencher o pedido não é recusa, e o fim deixaria de dizer o desfecho real. 3) um fim por tarefa: perde, porque repete o mesmo desfecho sem ganho.
- **Escolhida**: 1.
- **Por quê**: mantém os nomes e os caminhos que o e2e confere e dá à amostra um desfecho próprio de vencimento. Edição como texto, no formato do arquivo (o `json.dumps` do Python não devolve o arquivo igual).

#### 04.14 D11. Como validar (comandos)

- **Questão**: o briefing pede `pnpm nx typecheck backoffice`, mas o `backoffice` não tem o alvo `typecheck` (`pnpm nx show project backoffice --json`: só `test` = `vitest`, `lint` = `eslint .`, `build` = `next build`; o `AGENTS.md` do painel diz que "o `next build` faz a checagem de tipos").
- **Opções**: 1) `pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.spec.json` pelo `heavy-run`: ganha a checagem de tipos do `src` e dos specs (o `tsconfig.json` exclui os specs), sem o build inteiro, e grava só o `tsbuildinfo` em `out-tsc/` (ignorado pelo git); perde: é o `tsc` direto, e não um alvo do Nx. 2) `pnpm nx build backoffice`: ganha o alvo do Nx; perde: build inteiro do Next (pesado) e não confere os specs. 3) pular a checagem de tipos: perde a garantia pedida.
- **Escolhida**: 1.
- **Testes**: `pnpm nx test backoffice -- <filtros>`, com os specs alterados e os vizinhos que montam o mesmo código (`page.spec.tsx`, que monta o `ProcessWorkspace` com o cliente padrão; `properties-panel.spec.tsx`; `event-fields.spec.tsx`, que usa o mesmo `OptionalDuration`).

#### 04.14 D12. Formatação depois do Biome, sem nova rodada de testes

- **Questão**: o `biome check` apontou 7 problemas, todos de formatação (quebra de linha) e de ordem de imports (`organizeImports`), nenhum de regra de lint.
- **Opções**: 1) `biome check --write` só nos 20 arquivos da entrega e conferir de novo, sem repetir os testes, porque a mudança é só de espaço e de ordem de import sem efeito colateral: ganha uma rodada a menos (rule `agent-orchestration`: uma rodada por agente); perde: os testes rodaram sobre o texto antes da formatação. 2) repetir os testes depois: perde uma rodada sem informação nova.
- **Escolhida**: 1.

### 04.14 (12/12 02:25): correção da premissa sobre as demos e a validação do painel

- **Questão**: a entrada "04.4: demos e amostras com prazo sem caminho de vencimento" partia de duas premissas do retorno do agente do 04.4: que as demos `demo-1` a `demo-5` e `sample-definition-*` eram do painel e que o painel tinha um validador próprio a alinhar. O agente do editor conferiu que o painel não valida desde o ADR 0028 (os problemas do editor vêm do `process`) e que essas demos só existem como fixtures do teste de paridade do Java; a única amostra real com prazo era a do e2e (`purchase-process.json`), que ganhou o caminho de vencimento.
- **Opções**: 1) corrigir o registro e o passo: a regra vale no painel por construção, e só o comentário da classe `ValidationParityTest` (que diz que o painel ainda não dá a issue) precisa mudar; o "Pronto quando" do 04.14 deixa de citar a paridade do painel: ganha o registro fiel ao código; perde nada. 2) manter o texto: perde a verdade do registro.
- **Escolhida**: 1.
- **Por quê**: rule `decision-report` (a correção feita sobre o trabalho de um agente também é decisão) e a rule global `undo-completely` (o que nasceu da premissa errada é desfeito por completo: o texto do 04.14 no plano e o comentário do teste).
- **Fonte**: retorno do agente do editor ("Achados que mudaram o plano"); `docs/adr/0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md`.

### 04.13 a 04.16 (12/12 02:25): quem faz o resto do painel

- **Questão**: falta no painel a caixa "Minhas tarefas" (04.13), a tarefa no cartão (parte do 04.14), as ações conforme `tasks:*` (04.15), a retirada do filtro guardado no navegador (parte do 04.16) e a opção "Prazo vencido" na simulação do editor para a tarefa humana e a aprovação com prazo (apontada pelo agente do editor); a API do `task` já está no OpenAPI.
- **Opções**: 1) o agente do editor, que conhece o painel, o `workspace-directory.tsx` (papéis e membros do workspace) e o padrão de testes, com a lista `apps/frontend/backoffice/src/**` (sem o e2e): ganha o contexto e o passo em paralelo com o BFF e os smokes; perde nada, porque os outros dois agentes estão no BFF e nos scripts. 2) um agente novo: perde o contexto do painel e passa do limite de 3 agentes.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration`; o e2e (04.16) fica para depois, com a tela pronta.
- **Fonte**: retorno do agente do editor ("Pendências"); OpenAPI do `task` (`apps/backend/task/openapi/openapi.yaml`).

### 04.12 (12/12 02:25): decisões do agente no BFF

Origem: retorno do agente do `task` no 04.12, lido às 02:25 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0412.md`), transcrito sem mudança de conteúdo. Validação dele: `pnpm nx run backoffice-bff:test` (pacote das rotas com 92,7% de cobertura; `TestTaskRoutesSeguemOContratoDoTask` passou com o OpenAPI novo) e `pnpm nx run backoffice-bff:lint`, sem falha.

#### 04.12 G1. Ordem das rotas na lista

- **Opções**:
  1. Acrescentar no fim.
     - Ganha: diff menor.
     - Perde: a lista fica fora da ordem em que o OpenAPI do `task` as gera, e a conferência a olho fica mais difícil.
  2. A ordem dos caminhos do OpenAPI.
- **Escolhida**: 2.
- **Por quê**: o teste do contrato compara as listas como conjuntos, então a ordem não muda o comportamento. Na mesma ordem do contrato, quem confere lê as duas listas lado a lado.

#### 04.12 G2. Repasse do `Idempotency-Key`

- **Opções**:
  1. Código novo por rota.
     - Perde: duplica o que o `internal/relay` já faz.
  2. Nenhum código novo: o relay já repassa `If-Match`, `If-None-Match` e `Idempotency-Key` em toda rota da lista; um teste fim a fim prova isso nas três escritas novas, inclusive no `DELETE`.
- **Escolhida**: 2.
- **Por quê**: rule global `reuse-before-build` e rule `services-bff` (o BFF só traduz). O teste com o `httptest` confere o cabeçalho que chega ao serviço.

#### 04.12 G3. Como confirmar que o roteamento não colide

- **Opções**:
  1. Só a análise das listas.
     - Perde: fica sem prova executável.
  2. Análise e testes.
     - Análise: depois de `{workspaceId}`, todas as listas usam segmentos literais (`boards`, `cards`, `processes`, `runs`, `tasks`); `me` é novo, e nenhuma lista tem curinga nessa posição.
     - Testes: o `buildRouter` de produção registra os cinco serviços no mesmo `ServeMux`, que entra em pânico ao registrar padrões em conflito; o teste da execução manda cada rota nova só ao `task`, com `board` e `run` no mesmo roteador; os vizinhos fora da lista respondem 404 sem chegar ao serviço.
- **Escolhida**: 2.
- **Por quê**: o pedido de quem orquestra ("confirme que o roteamento por método e caminho não colide"), com evidência executável.

#### 04.12 G4. O smoke do BFF

- **Opções**:
  1. Acrescentar ao smoke `GET .../me/tasks` com 200.
     - Ganha: a rota nova testada pelo API Gateway e pela Lambda.
     - Perde: passa do pedido ("se ele lista as rotas do `task`") e liga o smoke do BFF à reimplantação do `task` com as rotas novas.
  2. Não mexer, porque o smoke não lista as rotas do `task`; ele só confere a lista de tarefas.
- **Escolhida**: 2.
- **Por quê**: escopo do pedido. O smoke das rotas novas cabe no 04.11, junto do smoke do `task` e do `run`, se quem orquestra quiser incluí-lo lá.

#### 04.12 G5. O serviço falso guarda o método

- **Opções**:
  1. Conferir o método só pelo `stubRelay`.
     - Perde: não prova o `DELETE` pelo cliente HTTP de verdade.
  2. Guardar `method` no `receivedByService` do `fake_service_test.go`.
     - Ganha: o teste fim a fim confere o método.
     - Perde: mexe num auxiliar que outros testes usam, mas só acrescenta um campo.
- **Escolhida**: 2.
- **Por quê**: o pedido cita o método `DELETE`. Um campo a mais não muda os testes que já existem.

### 04.16 (12/12 02:26): suporte do e2e antes das specs

- **Questão**: o e2e de duas pessoas (04.16) precisa que o `task` simulado saiba quem chama (elegibilidade, caixa, assumir, reatribuir), que o `access` simulado tenha papéis e membros com papel, e que a sessão de teste tenha `tasks:assign`; as specs dependem dos textos da tela que o agente do painel está fazendo.
- **Opções**: 1) o agente do `task`, que escreveu as regras e o OpenAPI, faz agora só o suporte (`apps/frontend/backoffice-e2e/src/support/**`), conferido contra o OpenAPI como o resto do suporte; as specs vêm depois do retorno do painel: ganha o suporte em paralelo com o painel; perde nada, porque as listas não cruzam. 2) esperar o painel e fazer tudo junto: perde o paralelismo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration`; rule `login-required` (o e2e simula o BFF no navegador e confere cada pedido e resposta contra o OpenAPI do serviço dono).
- **Fonte**: inventário do painel (seção e2e); plano 04 (04.16).

### 04.11 (12/12 02:26): implantação no Floci enquanto o painel e o e2e são feitos

- **Questão**: o código Java da entrega está estável (04.3 a 04.10 e 04.12); os agentes em curso mexem só no painel, no suporte do e2e e nos scripts de smoke.
- **Opções**: 1) implantar agora, na ordem do README do `run` (o consultado antes de quem consulta: `process`, `run`, `run-consumer`, imagem do `run-worker` com `apply` do `infra-local-services` e `promote`, `task`, `task-consumer`, `board`, `board-consumer`, `backoffice-bff`), um alvo por vez, pela trava e pelo `heavy-run`, e rodar os smokes quando os scripts voltarem: ganha a implantação em paralelo com o trabalho dos agentes; perde nada, porque nenhum agente mexe no que é implantado (o BFF já voltou). 2) esperar todos os agentes: perde o tempo da implantação, que é o trecho mais longo do 04.11.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (a validação pesada é de quem orquestra, uma por vez) e o README do `run` (ordem da implantação).
- **Fonte**: `apps/backend/run/README.md` ("O `smoke:journey` precisa de tudo implantado no Floci, nesta ordem"); `apps/backend/run/worker/README.md` ("Comandos").

### 04.11 (12/12 02:28): decisões do agente nos smokes

Origem: retorno do agente do `run` nos smokes do 04.11, lido às 02:28 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0411-smoke.md`), transcrito sem mudança de conteúdo. Conferência dele: `bash -n` nos dois scripts; `shellcheck` 0.11.0 sem aviso novo (os dois que aparecem já existiam no `HEAD`). Os smokes rodam depois da implantação.

#### 04.11 S1. Nova etapa ou troca da existente no percurso

- **Opções**: 1) acrescentar a `approve` (tarefa humana do papel) entre a `review` e o Fim: ganha tudo o que já se conferia intacto (valor inicial, estados, dados da `review`) e o cenário de duas pessoas na mesma execução; perde um trecho a mais de espera no percurso. 2) trocar a `review` por uma tarefa humana do papel: perde a decisão da pessoa que monta o percurso e obriga a refazer as conferências da `review` com A.
- **Escolhida**: 1 (o coordenador pediu "sem tirar o que já confere").

#### 04.11 S2. Pessoas A e B fora do grupo `platform-admins`

- **Opções**: 1) A e B sem o grupo, com as permissões só pelos papéis do workspace: ganha a prova real da elegibilidade e da caixa (quem administra a plataforma tem todas as permissões, inclusive `tasks:assign`, e veria a tarefa em todas as telas); perde nada. 2) com o grupo, como a primeira pessoa: perde o que se quer provar.
- **Escolhida**: 1.
- **Fonte**: README do `access` (linha 28: "Quem administra a plataforma tem todas as permissões em qualquer workspace") e README do `task` ("Vê a tarefa quem responde por ela ou quem tem `tasks:assign`").

#### 04.11 S3. Ordem das conferências da caixa

- **Opções**: 1) esperar a tarefa na caixa de A e só então conferir que a de B não a tem: ganha uma ausência que significa algo (o índice por responsável já tem a tarefa quando B lê); perde nada. 2) conferir B primeiro: perde, porque a ausência poderia ser só o índice ainda sem a tarefa.
- **Escolhida**: 1.

#### 04.11 S4. O `assignee` no documento

- **Opções**: 1) um modelo com `@APPROVERS_ROLE@` trocado pelo id do papel por substituição de texto do bash, depois de criar o papel: ganha o documento legível, no formato dos outros, e o id real; perde nada. 2) montar o documento inteiro com `jq`: perde a leitura do desenho, que hoje está escrito como o painel grava.
- **Escolhida**: 1. O `role` em texto ("Aprovadores") fica também, para o desenho não ter o aviso de papel faltando e porque as raias e a tela ainda o mostram.

#### 04.11 S5. "Sem permissão" na caixa do `task:smoke`

- **Opções**: 1) a caixa num workspace de que a pessoa não participa (`403 forbidden`), como o script já faz com a lista: ganha nenhuma pessoa nova no smoke; perde o caso do membro com papel sem `tasks:read`. 2) criar uma segunda pessoa membro sem `tasks:read`: ganha esse caso; perde a simplicidade do smoke de rotas, e o caso de papel já está no percurso (B tem `tasks:read`, e a recusa de elegibilidade é provada lá).
- **Escolhida**: 1.

#### 04.11 S6. A decisão de A

- **Opções**: 1) `{"action":"complete"}`, o mínimo do `DecisionRequest` (só `action` é obrigatório) para a tarefa humana sem campos: ganha o pedido mais simples; perde nada. 2) com valores e observação: perde nada, mas a `approve` não tem campos.
- **Escolhida**: 1.

#### 04.11 S7. A limpeza

- **Opções**: 1) Cognito das três pessoas, a partição do workspace no `access` (papéis e membros moram nela) e, por pessoa, perfil e vínculo, numa função `delete_person` reaproveitada pelas três: ganha o que o smoke criou apagado sem sobrar nada e sem repetir o bloco três vezes; perde nada. 2) repetir o bloco da primeira pessoa para A e B: perde três cópias do mesmo trecho.
- **Escolhida**: 1.

### 04.16 (12/12 02:36): decisões do agente no suporte do e2e

Origem: retorno do agente do `task` no suporte do e2e, lido às 02:36 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0416-support.md`), transcrito sem mudança de conteúdo. Validação dele: Biome nos 16 arquivos editados, typecheck e lint do `backoffice-e2e`, sem falha; o e2e não rodou (fica com quem orquestra, com o painel pronto).

#### 04.16 H1. Como os fakes sabem quem está logado

- **Opções**:
  1. Um fixture interno `session` (automático), que instala a sessão padrão e é compartilhado pelo `signIn` e pelo `runs`.
     - Ganha: a dependência explícita entre os fixtures e o `signIn` com a mesma assinatura.
     - Perde: o `signIn` deixa de ser automático; o `session` faz o papel que ele fazia.
  2. Um `WeakMap` por página: perde, porque o acoplamento fica escondido.
  3. Um `signIn` com uma propriedade pendurada na função: perde, porque é um truque.
- **Escolhida**: 1.
- **Por quê**: código simples e explícito. O fixture usa `page` e `baseURL`, sem o padrão de desestruturação vazia que o Biome recusa.

#### 04.16 H2. Permissões no `task` simulado

- **Opções**:
  1. Não conferir, como os outros fakes.
     - Ganha: nenhuma mudança de comportamento.
     - Perde: a visibilidade por `tasks:assign`, que precisa das permissões de qualquer jeito, e a regra do serviço nas outras rotas.
  2. Conferir `tasks:read`, `tasks:complete` e `tasks:assign`, como o serviço.
- **Escolhida**: 2.
- **Por quê**: quem orquestra pediu "aplica as mesmas regras do serviço". Conferi as combinações das specs atuais (Validação), e o risco é um `403` real numa tela nova que esqueça a permissão.

#### 04.16 H3. Onde moram os papéis

- **Opções**:
  1. No `BoardWorld`, que já responde `GET /access/workspaces/{id}`, com os membros editáveis por getter (a API `board.members` não muda).
  2. Um `AccessWorld` novo.
     - Perde: são duas fontes de membros, e o fixture `board` teria de mudar mais.
- **Escolhida**: 1, mantendo a posição na lista em cada troca, para a ordem que a tela lê não mudar.
- **Por quê**: o `access` simulado já mora ali (AGENTS.md do e2e: "A fixture `board` responde `GET /access/workspaces/{id}`").

#### 04.16 H4. Como o teste cria a tarefa com responsável e prazo

- **Opções**:
  1. Pelo roteiro (`ScriptStep.assignee` e `dueAt`), o mesmo caminho do `task.dispatched.v1`, com ajudantes para o que outra pessoa ou o tempo fazem (`claimAs`, `assign`, `expire`).
  2. Um `seedTask` direto no `task`.
     - Perde: tarefa sem execução coerente, e o `board` e o `run` ficariam fora de sincronia.
- **Escolhida**: 1.
- **Por quê**: a regra do AGENTS.md do e2e ("o `run` simulado segue o roteiro"). Os ajudantes passam pelas mesmas funções dos handlers, então as regras valem também na preparação.

#### 04.16 H5. O vencimento simulado

- **Opções**:
  1. `expire(taskId)` marca a tarefa como `expired`, grava `task.withdrawn.v1` com `reason: expired` e resolve a etapa com a saída `expired`; a parada seguinte do roteiro é o caminho do vencimento. Só para a tarefa aberta ou bloqueada.
  2. Só mudar o estado da tarefa.
     - Perde: a execução ficaria parada na etapa.
- **Escolhida**: 1.
- **Por quê**: no fake, a decisão já é aplicada na hora, então a decidida não está mais em curso; vencê-la avançaria a execução de novo (comentário `WHY` no código).

#### 04.16 H6. Decisão: ordem das recusas, autor e claim

- **Opções**:
  1. Manter a ordem antiga (pausa antes do estado) e o autor `world.actor`.
     - Perde: diverge do serviço, que confere primeiro o estado e o prazo e grava como autor quem pede.
  2. A ordem do serviço, `decidedBy` igual a quem pede e o claim gravado.
- **Escolhida**: 2.
- **Por quê**: as mesmas regras do serviço. Nenhuma spec lê o `decidedBy` (busca por `decidedBy` nas specs), e para a sessão padrão ele continua `person-e2e`.

#### 04.16 H7. Quem não está logado e quem não é membro

- **Opções**:
  1. Sem sessão, uma pessoa sentinela sem permissões (`403`); quem é de fora do `board`, sem papéis. É o mesmo que a `People` do serviço faz com o `404`.
  2. Falhar o teste: perde, porque o painel já redireciona sem sessão, e as specs de acesso entram como `person-bruno`, que não está nos membros.
- **Escolhida**: 1.
- **Por quê**: espelha o serviço e mantém as specs de acesso.

#### 04.16 H8. Paginação da caixa no fake

- **Opções**:
  1. Uma página só, `nextCursor: null`, na ordem de inserção, como a lista do workspace no fake já fazia.
  2. Simular a junção ordenada e o cursor.
     - Perde: complexidade sem uso nas specs; a regra tem teste no backend.
- **Escolhida**: 1.
- **Por quê**: o AGENTS.md do e2e ("não repetem a regra do serviço, que tem teste no backend") e o fake atual.

#### 04.16 H9. Papel de exemplo na base

- **Opções**:
  1. `BUYERS_ROLE` exportado em `baseline.ts`, sem ninguém com ele.
     - Ganha: nenhuma spec atual muda.
  2. Dar o papel à pessoa padrão já na base.
     - Perde: muda a resposta do `access` em todas as specs.
- **Escolhida**: 1.
- **Por quê**: manter passando as specs atuais.

#### 04.16 H10. Como validar

- **Opções**:
  1. Só o typecheck e o lint do Nx.
     - Perde: o lint do Nx é o ESLint das fronteiras e não passa pelo Biome.
  2. Biome nos arquivos editados, o typecheck e o lint, um por vez pela trava; o e2e não, como pedido.
- **Escolhida**: 2.
- **Por quê**: o `pnpm lint` da raiz passa pelo Biome; rodar o Biome agora evita um achado de formatação no fim do lote.

### Validação (12/12 02:47): o lote de testes do backend antes do painel

- **Questão**: o AGENTS.md manda rodar, ao fim, lint, testes e build dos afetados, um alvo por vez; o agente do painel ainda edita `apps/frontend/backoffice`.
- **Opções**: 1) rodar agora `pnpm nx affected -t test` sem `backoffice` e `backoffice-e2e` (o resto da entrega está parado), e depois o lote inteiro com o painel pronto, aproveitando o cache do Nx: ganha a falha do backend descoberta mais cedo; perde nada, porque o cache evita a repetição. 2) esperar o painel para rodar tudo: perde o tempo de espera.
- **Escolhida**: 1.
- **Por quê**: rule `resource-safety` (não validar enquanto se edita o mesmo projeto) e AGENTS.md da raiz (um alvo por chamada).
- **Fonte**: `AGENTS.md` ("Comandos de validação"); rule `process-enforcement` ("Nada em paralelo").

### 04.13 a 04.15 (12/12 02:53): decisões do agente no painel

Origem: retorno do agente do painel, lido às 02:53 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0413.md`), transcrito sem mudança de conteúdo (as decisões vêm com o prefixo "painel" para não confundir com as E1 a E12 do 04.10). Validação dele: 206 testes em 22 specs do painel, sem falha; `tsc --noEmit` do `tsconfig.spec.json` só com o erro anterior de `src/shared/hooks/use-bff-session.spec.tsx:55`; Biome limpo depois do `--write` (sem nova rodada de testes, E14).

#### 04.13 painel E1. Como o painel sabe se a pessoa responde pela tarefa (elegibilidade)

- **Questão**: "a ação que o backend recusaria não aparece". O backend decide pela pessoa (`TaskAssignee.admits`: a pessoa dela, um dos papéis dela agora, ou qualquer membro) e mostra a tarefa a quem responde por ela ou tem `tasks:assign` (`HumanTask.isVisibleTo`). O contrato não traz um campo "você responde".
- **Fonte**: `apps/backend/task/core/.../HumanTask.java:131-137,150-215`, `TaskAssignee.java`, `Caller.java`; `apps/backend/task/README.md` ("Quem vê e quem responde").
- **Opções**: 1) calcular no painel: `anyone` responde sempre; `person` pela pessoa da sessão (`user.personId`); `role` pelos papéis da pessoa no workspace, lidos dos membros do `GET /access/workspaces/{id}` (a mesma leitura do responsável no editor); e, sem `tasks:assign`, toda tarefa que a lista mostra já é de quem responde (a visibilidade do backend garante), sem precisar dos papéis; quando o dado falta (papéis ainda não lidos ou a sessão sem `personId`), a ação aparece e o backend decide: ganha o cálculo sem consulta extra no caso comum (quem não distribui tarefas) e a mesma regra do `task`; perde: com `tasks:assign` e tarefa de papel, a ação espera a lista de membros. 2) cruzar com a caixa (`/me/tasks`): perde, porque a caixa é paginada e a visão "Etapas" e o cartão precisariam ler todas as páginas. 3) mostrar sempre e deixar o backend recusar: perde o pedido do coordenador.
- **Escolhida**: 1.
- **Por quê**: espelha a regra do núcleo e usa a visibilidade que o backend já aplica; a falta de dado não esconde uma ação que pode valer.

#### 04.13 painel E2. Onde ficam os papéis e os membros (promoção do `workspace-directory`)

- **Questão**: o editor (`processos`), a caixa (`processos/tarefas`) e o quadro (cartão e "Etapas") precisam dos papéis e dos membros; `quadro` e `processos` não se importam (`AGENTS.md` do painel).
- **Opções**: 1) mover `processos/workspace-directory.tsx` para `src/shared/process/workspace-directory.tsx` (rule `file-organization`: dois ou mais consumidores de pastas diferentes), acrescentar os papéis de cada membro e aceitar a forma mínima que o quadro já injeta (`WorkspacePeopleApi`: só `members` com `personId` e `name`), para o quadro passar o mesmo `people` que já recebe: ganha uma leitura só, injetável nos testes como hoje; perde: o tipo do leitor fica mais largo que o `WorkspaceDetails`. 2) uma segunda leitura no quadro: perde, porque repete o código.
- **Escolhida**: 1.

#### 04.13 painel E3. O que a caixa "Minhas tarefas" lista

- **Opções**: 1) `GET me/tasks?state=open`, como a caixa de hoje lia só as abertas; a tarefa aberta com o prazo passado (o backend já recusa assumir e decidir com `task_expired`, antes de o workflow fechá-la) aparece como vencida, sem as ações; 2) todos os estados: perde, porque a caixa viraria histórico (decididas, fechadas, superadas, vencidas) e a página mistura estados; 3) abertas e bloqueadas em duas leituras: perde a simplicidade sem pedido.
- **Escolhida**: 1.
- **Por quê**: a caixa é do trabalho a fazer; o estado `expired` aparece no cartão e nas etapas pelo que o serviço devolve.

#### 04.13 painel E4. A chave de idempotência de assumir, devolver e reatribuir

- **Fonte**: `shared/process/use-task-decision.ts:175` (a decisão guarda a chave da intenção num `ref` e a repete nas novas tentativas).
- **Opções**: 1) uma chave nova por clique (`crypto.randomUUID()`), porque cada clique é uma intenção nova e não há nova tentativa automática: ganha o código simples; perde: o clique repetido depois de uma falha de rede manda outra chave (o backend trata assumir de novo a própria tarefa como nada a fazer, e devolver a que ninguém assumiu também). 2) guardar a chave até o sucesso, como a decisão: perde: a chave valeria para outra tarefa ou outro destino se a pessoa mudar de ideia.
- **Escolhida**: 1.

#### 04.13 painel E5. Quais ações cada lugar oferece

- **Opções**: 1) a caixa "Minhas tarefas" com assumir, devolver, decidir e reatribuir; o cartão (seção de processo) e a visão "Etapas" mostram responsável, quem assumiu e prazo e mantêm as ações que já tinham (decidir, e delegar no cartão), agora só quando o `task` aceitaria: ganha o pedido do coordenador ("as ações respeitam a elegibilidade") sem multiplicar botões; perde: assumir e devolver só pela caixa. 2) as quatro ações nos três lugares: perde, porque o cartão e as "Etapas" são vistas do quadro, e o trabalho da pessoa fica na caixa.
- **Escolhida**: 1.

#### 04.13 painel E6. Como a tela reatribui

- **Opções**: 1) uma janela (`ConfirmModal`) com "Para quem" (qualquer membro, um papel do espaço, uma pessoa do espaço) e o papel ou a pessoa da lista do espaço (`workspace-directory`), começando pelo responsável atual, com a recusa do serviço (por exemplo, `assignee_not_member`) dentro da janela: ganha o mesmo vocabulário do editor e a lista já lida; perde nada. 2) menu de ação na linha com os destinos: perde, porque a lista de pessoas e papéis não cabe num menu.
- **Escolhida**: 1.

#### 04.13 painel E7. O que mostra a linha da tarefa com outra pessoa e a vencida

- **Opções**: 1) a coluna "Com quem" mostra quem assumiu ("Você", o nome ou "Outra pessoa"), e a linha fica sem assumir e decidir; a coluna "Prazo" mostra "Vencido em <data>" com o selo "Vencida", e a linha fica sem assumir e decidir (reatribuir continua, porque o `task` não confere o prazo ao reatribuir): ganha o estado visível na própria linha; perde nada. 2) esconder as linhas: perde, porque a pessoa não entenderia por que a tarefa sumiu.
- **Escolhida**: 1.

#### 04.13 painel E8. Onde o quadro lê a lista do espaço

- **Opções**: 1) o `WorkspaceDirectoryProvider` no `WorkspaceBoards` (`quadro/service-board-workspace.tsx`), com o `people` que o quadro já recebe (padrão `createAccessApi()`), para o cartão e a visão "Etapas"; a leitura só começa quando uma tarefa aparece: ganha a injeção que os testes do quadro já usam e nenhum pedido a mais em quem não abre etapa; perde nada. 2) dentro do `CardProcessScopeProvider` e da visão "Etapas", cada um com a sua: perde, porque leriam duas vezes.
- **Escolhida**: 1. Os componentes montados sem o provedor (testes de unidade da seção e da visão) ficam com a lista "indisponível": nomes genéricos ("Um papel do espaço") e a ação que depende do papel aparece, como em E1.

#### 04.13 painel E9. Como a visão "Etapas" mostra responsável, quem assumiu e prazo

- **Fonte**: `backoffice-e2e/src/board-views.spec.ts:9-17,105` confere os cabeçalhos exatos da tabela (`Cartão`, `Coluna`, `Etapa`, `Tipo`, `Responsável`, `Desde`, `Ações`); a coluna "Responsável" de hoje é a do cartão (`pending-steps-view.tsx:43-53`).
- **Opções**: 1) uma linha a mais na célula da etapa ("Responde: ... · Com: ... · Prazo: ..."), com o selo "Vencida", sem mudar os cabeçalhos: ganha os dados da tarefa junto da etapa e o e2e sem mudança; perde: a linha fica mais alta. 2) três colunas novas: ganha a leitura em coluna; perde: os cabeçalhos do e2e mudam (fora da minha lista) e a tabela fica com dois "responsáveis" (o do cartão e o da etapa) lado a lado. 3) trocar a coluna "Responsável" do cartão pela da etapa: perde a informação do cartão, que a visão já mostra hoje.
- **Escolhida**: 1. O mesmo resumo serve à seção de processo do cartão.

#### 04.13 painel E10. A decisão na etapa delegada (cartão filho)

- **Questão**: a seção da etapa delegada (`quadro/details/delegated-step-section.tsx`) decide pela mesma rota do `task` (`decideTask`), que confere quem responde pela tarefa.
- **Opções**: 1) aplicar a mesma regra (E1) e o mesmo resumo (responsável, com quem, prazo): ganha o pedido ("a ação que o backend recusaria não aparece") em todo lugar que decide; perde nada. 2) deixar como está (`tasks:complete` e estado aberto): perde, porque a tarefa de papel ou de pessoa recusaria com `not_assignee`.
- **Escolhida**: 1. A delegação (`Delegar a um cartão filho`) continua só pela permissão, porque quem a confere é o `board`, e o painel não sabe as regras dele além da permissão.

#### 04.13 painel E11. "Prazo vencido" na simulação do editor

- **Fonte**: `processos/simulation-step.tsx:87-89` (o botão só na espera com prazo e no temporizador); `OpenStep.times.dueIn` (`shared/api/process-simulation-contract.ts:219-224`), que só a tarefa humana e a aprovação preenchem; D11 e D12 do 04.4 (`RunSignals.deadline` vence a etapa com `dueIn` pela saída `expired`).
- **Opções**: 1) uma regra só para o botão ("o tempo vence a etapa"): o temporizador, a espera com prazo e a etapa de pessoa com `dueIn`, e o botão sai das ações de sinal para aparecer também junto das ações de pessoa: ganha uma fonte única para o botão; perde nada. 2) mais um caso dentro das ações de pessoa: perde, porque o mesmo botão ficaria em dois lugares.
- **Escolhida**: 1.

#### 04.13 painel E12. Como organizar os testes da caixa

- **Opções**: 1) tirar a montagem do `task-inbox.spec.tsx` para um `task-inbox-test-kit.tsx` (o padrão `*-test-kit.tsx` do painel) e pôr as ações novas num `task-inbox-actions.spec.tsx`, mantendo no spec antigo a leitura, os estados e o fluxo de decisão: ganha arquivos abaixo de ~300 linhas e os testes de decisão intactos; perde nada. 2) um spec só: perde, porque passaria de 500 linhas.
- **Escolhida**: 1.

#### 04.13 painel E13. O falso do `task` (`shared/api/task-api-fake.ts`)

- **Opções**: 1) o falso ganha quem chama (`FakeCaller`: pessoa, papéis e `tasks:assign`; o padrão vê tudo, para os testes de hoje não mudarem), os membros do workspace e o relógio, e aplica as mesmas conferências do `HumanTask` na mesma ordem (estado, prazo, quem responde, posse, pausa), com a caixa filtrando por quem responde e a lista e a leitura pela visibilidade: ganha telas testadas contra as regras do serviço; perde: o arquivo passa de 300 linhas (o `process-api-fake.ts` já é maior). 2) respostas fixas por teste: perde, porque cada teste repetiria a regra.
- **Escolhida**: 1. A decisão do falso passou a recusar a tarefa superada com `task_superseded` (antes, `task_closed`), como o serviço.

### 04.16 e documentação (12/12 02:53): specs do e2e, documentação do painel e o tamanho do falso do `task`

- **Questão**: faltam as specs do e2e (fluxo de duas pessoas e as specs que a tela nova muda: `process-tasks`, `process-run-access`, `process-subprocess`, `board-views`, `board-process-steps`, `board-process-delegation`), a documentação do painel que descreve a caixa antiga (`apps/frontend/backoffice/README.md`, `AGENTS.md` do painel, `docs/guides/backoffice-nova-pagina.md`), e o `shared/api/task-api-fake.ts` passou de 300 para 428 linhas (rule `file-size-limits`: ao passar de ~300, avisar e propor a decomposição).
- **Opções**: 1) o agente do suporte do e2e escreve as specs (lista: specs `*.spec.ts` do `backoffice-e2e`), e o agente do painel atualiza a documentação e divide o falso do `task` por papel (o estado e as leituras de um lado, as regras de assumir, devolver, reatribuir e decidir do outro), sem mudar o comportamento: ganha as duas frentes em paralelo, com quem tem o contexto, e o falso coeso; perde nada, porque as listas não cruzam. 2) deixar o falso como está e só avisar: perde a recomendação da rule, que, com a delegação do mantenedor, é seguida. 3) dividir o falso por tamanho puro: perde a coesão, que a rule pede para preservar.
- **Escolhida**: 1.
- **Por quê**: rules `agent-orchestration`, `file-size-limits` (dividir por papel, não de forma mecânica) e `process-enforcement` (documentação que descreve o que mudou muda na mesma entrega).
- **Fonte**: retornos do agente do painel ("Pendente") e do suporte do e2e; `.agents/rules/file-size-limits.md`.

### 04.16 (12/12 03:00): decisões do agente do painel na documentação e no falso do `task`

Origem: seção "Continuação" de `/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0413.md`, lida às 03:00, transcrita sem mudança de conteúdo (prefixo "painel" para não confundir com as F1 a F14 do 04.7). Validação dele: 204 testes em 34 specs que usam o falso ou o `ServiceBoardWorkspace`, sem falha; `tsc` sem erro novo; Biome limpo; `node tools/ai/check-instructions.mjs` ok. O falso do `task` ficou em `task-api-fake.ts` (230 linhas) e `task-api-fake-rules.ts` (263 linhas).

#### 04.16 painel F1. O que muda no README do painel

- **Fonte**: `apps/frontend/backoffice/README.md`: a rota na tabela (linha 17), a seção "Tarefas" (154-156), a visão "Etapas" do quadro (91, que já dizia "da que vence primeiro para as sem prazo, com filtro por papel", o que a tela não faz: ela lê da que espera há mais tempo, `use-open-tasks.ts`, e não tem filtro por papel) e a parte "Etapas" da seção de processo do card (103).
- **Opções**: 1) as linhas pedidas e as duas que descrevem as telas que mudaram no 04.13 a 04.15 (visão "Etapas" e etapas do card), com o texto do que a tela faz hoje: ganha o README fiel às telas desta entrega; perde nada. 2) só as linhas pedidas: perde, porque a visão "Etapas" e o card continuariam descritos sem o responsável e com o "Decidir" de antes.
- **Escolhida**: 1. O campo "Responsável" do editor (04.14) não está descrito no README; não acrescentei (fora do pedido) e relato.

#### 04.16 painel F2. Onde fica a regra de quem responde, no AGENTS.md do painel

- **Opções**: 1) reescrever no lugar o parágrafo de permissões ("Minhas tarefas", as ações por `tasks:*` e a regra, apontando `shared/process/task-handling.ts` e `workspace-directory.tsx`) e a frase do `task` na "API do painel", sem linha nova: ganha a fonte única (o AGENTS.md diz o que vale; o código, o como) e o arquivo abaixo do teto de 200 linhas do `check-instructions`; perde nada. 2) uma seção nova: perde, porque repetiria o README.
- **Escolhida**: 1.

#### 04.16 painel F3. Como dividir o `task-api-fake.ts` (428 linhas)

- **Fonte**: rule `file-size-limits` (~300 linhas por arquivo `.ts`); o arquivo tem dois papéis: o estado do falso (tarefas guardadas, falhas enfileiradas, pedidos anotados, páginas) e as regras do serviço (quem responde e quem vê, e as conferências de assumir, devolver, reatribuir e decidir, na ordem do `HumanTask`).
- **Opções**: 1) `task-api-fake-rules.ts` com as regras como funções puras (recebem a tarefa, quem chama, a hora e os membros e devolvem a tarefa como fica e a resposta, ou a recusa), mais `taskRefusal` e `FakeCaller`, de que as regras dependem; `task-api-fake.ts` com o estado, as leituras e a ligação de cada rota a uma regra (`apply`, que acha a tarefa visível, aplica a regra e guarda o resultado): ganha a regra testável sem o estado, o mesmo comportamento e a dependência num sentido só (o falso usa as regras; as regras não conhecem o falso); perde: os três specs que importam `taskRefusal` e o que importa `FakeCaller` passam a importá-los das regras. 2) as leituras de um lado e as escritas do outro: perde, porque as escritas e as leituras dividem quem vê a tarefa, e o estado ficaria nos dois. 3) reexportar `taskRefusal` e `FakeCaller` pelo `task-api-fake.ts`, para os specs não mudarem: perde a rule `file-organization` ("sem barrel files... reexport só na API pública de uma lib").
- **Escolhida**: 1.

#### 04.16 painel F4. Formatação depois dos testes, sem nova rodada

- **Opções**: 1) `biome format --write` nos três Markdown e `biome check --write` nos cinco arquivos de código (só espaço e ordem de import), conferidos de novo, sem repetir os testes: ganha uma rodada a menos; perde: os testes rodaram antes da formatação. 2) repetir os testes: perde uma rodada sem informação nova.
- **Escolhida**: 1 (como D12 e E14).

### 04.16 (12/12 03:00): decisões do agente nas specs do e2e

Origem: retorno do agente do e2e, lido às 03:00 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0416-specs.md`), transcrito sem mudança de conteúdo. Resultado dele: 7 arquivos de spec no Chromium, 24 de 25 na primeira rodada (a falha era um seletor da spec nova), e a spec nova `process-task-assignment.spec.ts` com os 7 testes passando na segunda; typecheck do e2e e Biome limpos.

#### 04.16 I1. Como provar a "decisão recusada" da tarefa vencida

- **Opções**:
  1. Abrir a janela de decisão com a tarefa no prazo, vencer o prazo no `task` simulado (`runs.expire`) e enviar a decisão.
     - Ganha: a recusa real do serviço (`409 task_expired`), com o texto do painel, sem depender do relógio.
  2. Tarefa com o prazo já passado.
     - Perde: a tela não oferece "Decidir" (regra E7 do painel), e não há decisão para recusar.
  3. Prazo a alguns segundos no futuro.
     - Perde: o teste depende do relógio e fica instável (rule `testing-conventions`, "Determinismo").
- **Escolhida**: 1, mais o teste 5, que confere como a tarefa vencida aparece na caixa.
- **Por quê**: é determinístico e passa pelo mesmo caminho da decisão tardia (a decisão que chega depois do temporizador).

#### 04.16 I2. Ordem da reatribuição no teste 7

- **Opções**:
  1. Primeiro para o papel, que a pessoa padrão tem, e depois para a Ana.
     - Ganha: as duas reatribuições pela mesma caixa, porque a tarefa continua na caixa depois da primeira.
  2. Primeiro para a Ana.
     - Perde: a tarefa sai da caixa da pessoa padrão (ela não responde mais), e a segunda reatribuição não teria onde ser feita, porque só a caixa oferece "Reatribuir" (E5 do painel).
- **Escolhida**: 1.
- **Por quê**: é o que a tela permite; a chegada à caixa da Ana fecha o fluxo das duas pessoas.

#### 04.16 I3. Reatribuir para quem não é membro (`422`)

- **Opções**:
  1. Fora do e2e.
     - Ganha: a tela só lista os membros do espaço, então a pessoa de fora não é escolhida; o `422` já tem teste no `task` (`TaskAssignmentsResourceTest`) e no BFF.
  2. Forçar o caso tirando a pessoa do `access` simulado com a janela aberta.
     - Perde: exige um método novo no suporte só para isso.
- **Escolhida**: 1.
- **Por quê**: o pedido de quem orquestra cita a reatribuição para uma pessoa e para um papel, e o `422` já está coberto nas camadas de baixo.

#### 04.16 I4. Onde fica o fluxo novo

- **Opções**:
  1. Um arquivo novo (`process-task-assignment.spec.ts`), com 276 linhas.
     - Ganha: `process-tasks.spec.ts` continua sendo a tela e os estados.
  2. Acrescentar ao `process-tasks.spec.ts`.
     - Perde: o arquivo passaria de 400 linhas e misturaria tela com regra.
- **Escolhida**: 1.
- **Por quê**: o limite de tamanho (rule `file-size-limits`, cerca de 300 linhas) e um assunto por arquivo.

#### 04.16 I5. O nome da etapa na visão "Etapas"

- **Opções**:
  1. Conferir o nome pelo começo do texto e conferir a linha "Responde: …" à parte.
     - Ganha: o teste segue o desenho do painel (E9: o resumo fica na mesma célula, sem mudar os cabeçalhos).
  2. Pedir ao painel que tire o resumo da célula.
     - Perde: é decisão do painel, e a pessoa vê a linha com as informações da tarefa junto da etapa.
- **Escolhida**: 1.
- **Por quê**: a tela é a fonte, e a spec confere o que a pessoa vê.

#### 04.16 I6. Rodadas

- **Opções**:
  1. Rodar de novo os 7 arquivos depois da correção.
     - Perde: cerca de 40 s sem informação nova, porque os outros 6 passaram e a correção só mexeu na spec nova.
  2. Rodar de novo só a spec nova.
- **Escolhida**: 2. Foram 2 das 3 rodadas permitidas.
- **Por quê**: rule global `resource-safety` ("Não repetir a suíte por causa de um teste"); a correção não toca os outros arquivos.

Origem da F5: a mesma seção do retorno, lida às 03:00.

#### 04.16 painel F5. Onde o README descreve o responsável e a porta "Prazo expirado"

- **Fonte**: `apps/frontend/backoffice/README.md` não tem seção do painel de propriedades; os campos de bloco aparecem nas tabelas de "Dados entre etapas" (chave, decisão automática, valor inicial) e de "Catálogo" (a linha "Marco do quadro").
- **Opções**: 1) duas linhas na tabela de "Catálogo", logo depois de "Marco do quadro", o outro campo de bloco que liga o desenho à execução: ganha o texto ao lado do campo parecido, sem seção nova; perde nada. 2) uma seção nova: perde, porque o pedido é só o texto no lugar existente.
- **Escolhida**: 1.

### 04.16 (12/12 03:11): regressão do "Decidir a etapa" na execução pausada

- **Questão**: no e2e completo (158 de 159), `process-run-pause.spec.ts` ("pausada pelo card, a etapa para de aceitar decisão até a retomada") falhou: com a execução pausada, a tarefa fica `blocked`, e a regra nova do cartão (decisão E5 do painel) esconde o "Decidir a etapa", enquanto o "Delegar a um cartão filho" aparece desabilitado; antes, os dois apareciam desabilitados, que é o que a spec da 03 confere.
- **Opções**: 1) corrigir o painel: a etapa da tarefa `blocked` de quem responde por ela mostra "Decidir a etapa" desabilitado, como antes e como o "Delegar"; teste de unidade do caso e a spec do e2e de novo: ganha o comportamento combinado na 03 e a coerência entre os dois botões; perde nada. 2) mudar a spec para esperar o botão escondido: perde, porque o teste não está errado (rule global `git`: teste quebrado se resolve no código de produção).
- **Escolhida**: 1, com o agente do painel (que escreveu a regra).
- **Por quê**: `AGENTS.md` da raiz ("Não altere um teste só para fazê-lo passar") e rule `decision-report` (correção no trabalho de um agente).
- **Fonte**: `/tmp/claude-1000/s/325280143504/scratchpad/04/val-e2e.log` (linhas da falha) e o `error-context.md` do Playwright (a etapa com "Delegar a um cartão filho" desabilitado e sem "Decidir a etapa").

### 04.17 (12/12 03:11): pessoas de teste da conferência pela tela

- **Questão**: a conferência pede duas pessoas, uma com o papel e outra sem; o Cognito do Floci já tem a `ana@example.com` (no grupo `platform-admins`) e pessoas de conferências anteriores, com senhas que não estão registradas.
- **Opções**: 1) a Ana como quem administra (cria o workspace, os papéis e os membros pelas telas de administração) e duas pessoas novas, criadas pela administração do Cognito (ADR 0021, comando do README do BFF), com senha definida agora: `duda.tarefas@example.com` (terá o papel) e `edu.tarefas@example.com` (não terá): ganha pessoas sem histórico e senhas conhecidas; perde duas contas a mais no Floci local. 2) redefinir a senha da Bia e do Caio: perde, porque eles podem ter workspaces e papéis de conferências anteriores que confundem a leitura.
- **Escolhida**: 1.
- **Por quê**: o plano (04.17) pede "duas pessoas de teste (criadas pela administração do Cognito, ADR 0021)"; dados locais podem ser recriados.
- **Fonte**: `aws cognito-idp list-users` e `list-users-in-group` no Floci às 03:11; `apps/backend/backoffice-bff/README.md` (criação da pessoa de teste).

### 04.16 (12/12 03:15): decisões do agente do painel na correção da regressão

Origem: `/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0413.md`, lida às 03:15, transcrita sem mudança de conteúdo. Resultado dele: `process-run-pause` e `process-task-assignment` no Chromium, 10 de 10; 8 specs de unidade, 79 testes, sem falha. Conferência de quem orquestra sobre o incidente do Biome (F7): os arquivos alterados nos 8 minutos anteriores eram só os da correção e o relatório (escrita do orquestrador às 03:12).

#### 04.16 painel F6. Como mostrar a decisão que espera a retomada

- **Questão**: o e2e `backoffice-e2e/src/process-run-pause.spec.ts:37` espera "Decidir a etapa" **desabilitado** na etapa da execução pausada (tarefa `blocked`), como antes desta entrega (`process-steps.tsx` desabilitava pela execução não ativa). Com E1, `taskActionsOf` só dava `decide` para a tarefa `open`, e o botão sumia.
- **Fonte**: `shared/process/task-handling.ts` (`taskActionsOf`); `HumanTask.decide` recusa a bloqueada com `409 run_paused` (o botão habilitado seria recusado); a visão "Etapas" lê só as tarefas `open` (`shared/process/use-open-tasks.ts`), e a caixa também (`me/tasks?state=open`).
- **Opções**: 1) `TaskActions` ganha `decideAfterResume` (a tarefa `blocked` que a pessoa decidiria depois da retomada: responde por ela, no prazo, livre ou com ela, com `tasks:complete`), e o cartão e a visão "Etapas" mostram "Decidir" desabilitado nesse caso, como o "Delegar": ganha o comportamento de antes, a pessoa vê que a decisão é dela e espera a retomada, e a ação que o `task` recusaria continua sem poder ser usada; perde um campo a mais. 2) dar `decide` também à tarefa `blocked` e deixar cada tela desabilitar pela pausa: perde, porque a caixa e a visão "Etapas" não sabem da execução e mostrariam "Decidir" habilitado numa tarefa que o `task` recusaria. 3) tratar só no cartão, olhando o estado da tarefa: perde a regra num lugar só.
- **Escolhida**: 1. A etapa delegada (cartão filho) continua como antes desta entrega: sem o botão na tarefa que não está aberta.

#### 04.16 painel F7. O `biome check --write` que rodou no repositório inteiro

- **O que aconteceu**: passei os arquivos ao `heavy-run` numa variável de array (`"${F[@]}"`), que o shell dele não expandiu; o `biome check --write` rodou sobre os 1641 arquivos do repositório e corrigiu 2. A segunda passada (também no repositório inteiro) não achou problema.
- **Fonte**: `04/val-0413e-biome.log` ("Checked 1641 files... Fixed 2 files"); `stat` dos arquivos mudados nos últimos minutos: só `quadro/details/process-steps.tsx` e `quadro/pending-steps-table.spec.tsx` (os meus) foram gravados às 03:13:50, no fim da rodada; o `plans/backend/04-relatorio-de-decisoes.md` foi gravado às 03:11:51, antes dela, e não foi tocado.
- **Opções**: 1) manter: as duas correções são de formatação nos meus arquivos, e nenhum arquivo de outro agente mudou; 2) desfazer as duas: perde a formatação que o `biome check` exige.
- **Escolhida**: 1. Dali em diante, os caminhos vão escritos no comando, sem variável (rule global `zsh-commands`).

### 04.17 (12/12 03:15): quem faz a conferência pela tela

- **Questão**: a conferência no navegador (atribuir por papel, assumir, decidir, vencer o prazo, com duas pessoas) é longa e lê muitas páginas; o servidor do painel tem de estar na porta 3000 (`AGENTS.md` do painel) e o BFF local na 4020, contra o Floci já implantado.
- **Opções**: 1) um agente com o Playwright do MCP compartilhado, que sobe o BFF e o painel, faz o roteiro com a Ana, a Duda e o Edu, guarda capturas de tela no scratchpad e para os servidores no fim: ganha o contexto principal livre para o fechamento; perde a leitura direta das telas, que fica nas capturas e no retorno. 2) no contexto principal: perde boa parte do contexto restante da sessão com as leituras das páginas.
- **Escolhida**: 1 (o agente do painel, que conhece as telas que fez).
- **Por quê**: rule `frontend-delivery` (o recurso só está pronto conferido pela tela, no navegador) e rule global `ferramentas` (delegar o que lê muito).
- **Fonte**: plano 04 (04.17); `apps/frontend/backoffice/README.md` (BFF na 4020 e painel por `localhost:3000`).

### 04.17 (12/12 03:28): decisões do agente na primeira rodada da conferência pela tela

Origem: retorno do agente da conferência, lido às 03:28 (`/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0417.md`; capturas em `/tmp/claude-1000/s/325280143504/scratchpad/04/tela/`), transcrito sem mudança de conteúdo (as G1 a G4 daqui são da conferência, não as do BFF do 04.12). Conferidos pela tela: passos 1, 2, 3, 5 e 6; parados por defeito: o passo 4 e o fim do 7.

#### 04.17 G1. As permissões dos papéis "Compras" e "Conferentes"

- **Questão**: o roteiro pede os dois papéis "com `tasks:read` e `tasks:complete`", e os passos 4 e 5 conferem o cartão; o quadro pede `boards:read` (item "Quadro" do menu e a rota) e a seção "Processo" do cartão pede `executions:read` (`apps/frontend/backoffice/AGENTS.md`, "Autorização, sessão e erros"; `card-process-scope.tsx`).
- **Opções**: 1) os dois papéis com "Ver tarefas" e "Concluir tarefas", mais "Ver quadros" e "Ver execuções", só leitura, para Duda e Edu abrirem o cartão: ganha os passos 4 e 5 inteiros pela tela; perde: os papéis têm duas permissões além das do roteiro (nenhuma de escrita, e nenhuma de tarefa). 2) só as duas do roteiro: perde a conferência do cartão por Edu e Duda (eles não abririam o quadro). 3) um terceiro papel de leitura para os dois: perde a simplicidade sem ganho.
- **Escolhida**: 1. As permissões de tarefa continuam só `tasks:read` e `tasks:complete` (sem `tasks:assign`), que é o que a conferência mede.

#### 04.17 G2. Duda e Edu entram uma vez antes de virarem membros

- **Questão**: a busca de pessoa na administração responde "Ninguém encontrado. A pessoa precisa ter entrado no painel ao menos uma vez." para "duda" (as duas pessoas são novas).
- **Opções**: 1) entrar como Duda e depois como Edu (cada um cai em "Sem acesso", sem workspace) e voltar como Ana para adicioná-los: ganha o caminho que a própria tela indica, só pela tela; perde alguns minutos. 2) criar o perfil por fora (API ou script): perde, porque o roteiro pede os dados só pelas telas.
- **Escolhida**: 1. A troca de pessoa é pelo "Sair" do painel e por um novo login no Cognito do Floci.

#### 04.17 G3. Onde o navegador grava as capturas

- **Questão**: o MCP do Playwright recusa gravar fora do repositório ("outside allowed roots": só `<repo>/.playwright-mcp` e `<repo>`).
- **Opções**: 1) gravar em `.playwright-mcp/tela-0417/` (ignorado pelo git) e copiar cada captura para `/tmp/claude-1000/s/325280143504/scratchpad/04/tela/`: ganha o destino pedido sem arquivo novo no git; perde nada. 2) gravar na raiz do repositório: perde, porque deixaria arquivos fora do `.gitignore`.
- **Escolhida**: 1.

### 04.17 (12/12 03:28): defeito "quem distribui o trabalho não acha onde reatribuir"

- **Questão**: a Ana (com `tasks:assign`, sem o papel "Compras") vê a tarefa na lista do espaço pela API, mas a caixa dela vem vazia, e "Reatribuir" só existe na caixa (decisões E3 e E5 do painel); o cartão também mostra "Aguardando sua decisão" a quem não pode decidir.
- **Opções**: 1) pôr "Reatribuir" (com `tasks:assign`) no cartão e na visão "Etapas", que já leem a lista do espaço, e o título da situação do cartão pela regra de quem responde: ganha o recurso operável por quem distribui o trabalho sem tela nova, reaproveitando as leituras que existem; perde a lista do espaço inteiro numa tela só (fica por quadro, na visão "Etapas"). 2) uma visão "Todas as tarefas do espaço" na caixa, para quem tem `tasks:assign`: ganha a lista única; perde uma tela e um estado novos no fim da entrega. 3) deixar como está: perde, porque a reatribuição só seria possível por `curl` (rule `frontend-delivery`).
- **Escolhida**: 1 (recomendada pelo agente da conferência).
- **Por quê**: rule `frontend-delivery` (todo recurso operado por pessoas tem tela) e rule global `reuse-before-build` (as telas que leem a lista do espaço já existem); a correção é do painel, e o backend já aceita o pedido.
- **Fonte**: retorno do agente da conferência (capturas `12-ana-caixa-vazia-sem-reatribuir.png` e `13-ana-cartao-c-sem-reatribuir.png`).

### 04.17 (12/12 03:42): decisões do agente na correção da reatribuição e no fim da conferência

Origem: seção "Continuação" de `/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0417.md`, lida às 03:42, transcrita sem mudança de conteúdo (as H1 a H6 daqui são da conferência, não as do suporte do e2e). Ressalva registrada pelo próprio agente: a H6 foi escrita no retorno dele depois da conferência, e não no momento da escolha. Resultado: 158 testes de unidade em 25 arquivos; Biome nos 16 arquivos; e2e `process-task-assignment`, `process-run-pause` e `board-views`, 15 de 15; `tsc` só com o erro anterior. Pela tela (capturas 14 a 23): passo 4 (Edu sem as tarefas do papel "Compras", etapa "de outra pessoa", sem "Decidir" e sem "Reatribuir") e passo 7 (Ana reatribui pelo cartão para Edu, que vê, assume e decide; processo "Concluído").

#### 04.17 H1. Onde mora a reatribuição, agora em três telas

- **Opções**: 1) a janela (`reassign-dialog.tsx`) e os pedidos ao `task` (`use-task-commands.ts`) saem de `processos/tarefas/` para `src/shared/process/`, com um hook novo, `use-reassignment.ts` (a tarefa na janela, o pedido, a recusa dentro da janela e o aviso no fim), usado pela caixa, pelo cartão e pela visão "Etapas"; o botão "Reatribuir" aparece pela mesma regra de sempre (`taskActionsOf().reassign`: `tasks:assign` e a tarefa que não terminou): ganha uma solução só para o mesmo problema (rule `typescript`) e a promoção que a rule `file-organization` pede (dois consumidores de pastas diferentes); perde: a caixa muda o código dela para usar o hook. 2) copiar o estado da janela no cartão e nas "Etapas": perde, porque seriam três cópias.
- **Escolhida**: 1.

#### 04.17 H2. O título da situação do cartão

- **Fonte**: `quadro/details/card-run-situation.ts:116-130` (o título "Aguardando sua decisão" e a próxima ação vinham só de `tasks:complete`); a conferência mostrou o título a Ana, que não tem o papel da etapa.
- **Opções**: 1) a seção do cartão lê as tarefas das etapas uma vez (a leitura sobe de `process-steps.tsx` para `process-section.tsx`) e passa à situação se quem olha responde por alguma etapa que espera uma pessoa, pela regra de E1 (sem a leitura pronta, ou com falha, vale a permissão, como antes); com a permissão e sem responder, o título fica "Aguardando decisão" e a próxima ação diz "A etapa é de outra pessoa ou de um papel que você não tem: quem responde por ela decide."; sem a permissão, o texto de antes: ganha a frase certa sem segunda leitura do `task`; perde: até a leitura voltar, o título segue a permissão. 2) ler de novo as tarefas só para o título: perde, porque repete os pedidos.
- **Escolhida**: 1.

#### 04.17 H3. O `task` simulado padrão do kit da seção do cartão

- **Questão**: `process-section-test-kit.tsx` monta a seção com `fakeTaskApi()` vazio; com H2, a tarefa da etapa (`run-1.a-1`) volta `404` e o título passa a "Aguardando decisão", e os testes que esperam "Aguardando sua decisão" (`process-section.spec.tsx`, `process-section-data.spec.tsx`) só passariam pelo instante antes da leitura.
- **Opções**: 1) o padrão do kit passa a ter a tarefa da etapa do `fakeRun()` (`fakeTask()`, sem responsável, que todos respondem), e o teste que quer a tarefa escondida passa `fakeTaskApi()` vazio: ganha os testes estáveis e o caso comum como padrão; perde nada (o teste do "de outra pessoa" já passa o falso vazio). 2) mudar cada teste: perde, porque repete a mesma montagem.
- **Escolhida**: 1.

#### 04.17 H4. A cobertura do e2e para a reatribuição pelo cartão

- **Opções**: 1) um teste novo em `process-task-assignment.spec.ts`: a tarefa da pessoa `OTHER_PERSON`, vista por quem distribui (a pessoa padrão do e2e tem `tasks:assign`), sem "Decidir a etapa" e com "Aguardando decisão"; "Reatribuir a etapa" para "Qualquer membro com a permissão" grava `{kind:"anyone"}` no `task` simulado e faz "Decidir a etapa" aparecer: ganha o defeito da conferência coberto no e2e com o suporte que já existe (`post /tasks/{taskId}/assignments`); perde nada. 2) não mexer no e2e: perde a regressão do defeito.
- **Escolhida**: 1 (o pedido autoriza só essa spec).

#### 04.17 H5. Que tarefa usar nos passos 4 e 7, e com que prazo

- **Questão**: a tarefa do "Pedido C" venceu às 06:26:41Z (prazo de 1 minuto), e a reatribuição recusa a tarefa que terminou (`task_expired`). Os passos 4 e 7 pedem uma tarefa aberta do papel "Compras" enquanto Edu olha, depois a reatribuição por Ana e a caixa de Edu: três trocas de pessoa, uns 20 s cada, mais que 1 minuto.
- **Opções**: 1) publicar a versão 2 de "Compra 04" com o prazo de 10 minutos (o passo 6 já conferiu o vencimento com 1 minuto), mudar o vínculo do quadro para a versão 2 e usar um cartão novo, "Pedido D": ganha os passos 4 e 7 inteiros pela tela, sem pressa; perde: o cartão do passo 7 é o "Pedido D", e não o "Pedido C". 2) tentar com o prazo de 1 minuto: perde, porque a tarefa venceria no meio (como em G4). 3) reatribuir o C vencido: perde, porque o `task` recusa.
- **Escolhida**: 1.

### Correção (o que mudou)

- `src/shared/process/reassign-dialog.tsx` e `src/shared/process/use-task-commands.ts`: movidos de `processos/tarefas/` (H1).
- `src/shared/process/use-reassignment.ts` (novo): a janela de reatribuir, o pedido e a recusa dentro da janela.
- `processos/tarefas/use-inbox-actions.ts` e `task-inbox.tsx`: a caixa usa o hook compartilhado.
- `quadro/details/process-steps.tsx`: "Reatribuir a etapa" na etapa da tarefa lida, pela regra `taskActionsOf().reassign` (`tasks:assign` e a tarefa que não terminou), com a janela; a seção lê as tarefas uma vez (`process-section.tsx`) e passa à situação `respondsToAStep` (em `use-step-tasks.ts`).
- `quadro/details/card-run-situation.ts`: `respondsToStep`; com a permissão e sem responder, "Aguardando decisão" e "A etapa é de outra pessoa ou de um papel que você não tem: quem responde por ela decide." (H2).
- `quadro/pending-steps-table.tsx` e `pending-steps-view.tsx`: "Reatribuir" por linha com `tasks:assign`; a coluna "Ações" aparece para quem decide ou reatribui.
- Testes: `quadro/details/process-section.spec.tsx` (reatribui pelo cartão com `tasks:assign`; sem `tasks:assign`, sem o botão; com a permissão e sem responder, "Aguardando decisão"), `quadro/details/card-run-situation.spec.ts` (as três frases), `quadro/pending-steps-view.spec.tsx` (reatribui a uma pessoa pela visão; sem `tasks:assign`, sem o botão), `quadro/details/process-section-test-kit.tsx` (H3); e2e `process-task-assignment.spec.ts` (H4).

### Validação da correção

Pela trava `heavy.lock` e pelo `heavy-run`, um comando por vez (load 0,1):

1. `pnpm nx test backoffice --output-style=static -- processos/tarefas/ quadro/details/ quadro/pending-steps quadro/kanban-steps.spec.tsx shared/process/task-handling.spec.ts`: **25 arquivos, 158 testes, todos passando** (`04/val-0417c-test-1.log`).
2. `pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.spec.json`: só o erro anterior de `use-bff-session.spec.tsx(55,26)` (`04/val-0417c-tsc-1.log`).
3. `pnpm exec biome check --write` e `biome check` dos 16 arquivos, com os caminhos escritos no comando: 4 reformatados, depois sem problema (`04/val-0417c-biome.log`).
4. `pnpm nx run backoffice-e2e:e2e src/process-task-assignment.spec.ts src/process-run-pause.spec.ts src/board-views.spec.ts --reporter=line`, no Chromium, com o servidor do Playwright na 3000: **15 testes, todos passando**, em 26,3 s (`04/val-0417c-e2e-1.log`).

### Passos 4 e 7, retomados pela tela

Servidores subidos como antes (BFF na 4020, painel na 3000; logs em `04/srv-bff-2.log` e `04/srv-web-2.log`) e parados no fim (portas 3000 e 4020 livres). Capturas em `/tmp/claude-1000/s/325280143504/scratchpad/04/tela/` (cópia de `.playwright-mcp/tela-0417/`, H5 e G3).

Preparação (H5), como Ana: "Compra 04" com o prazo de 10 minutos publicada como versão 2 ("Versão 2 publicada."); vínculo do quadro "Compras 04" mudado para a versão 2 ("Vínculo ativado na versão 2. Os cartões que já seguem o processo continuam na versão em que começaram."); cartão "Pedido D" (CP-4) criado em "Entrada" e arrastado para "Em aprovação" às 03:37 (06:37Z), com o prazo da tarefa às 03:47; execução `5aaca15b-a4f6-4fb1-8271-6e8502d789ee`.

**Passo 4 (Edu, papel "Conferentes")** — conferido:

- "Minhas tarefas": "Nenhuma tarefa para você neste espaço." (a tarefa do papel "Compras" não aparece) — `14-edu-caixa-sem-tarefas-de-compras.png`.
- Cartão "Pedido D", seção "Processo": título "Aguardando decisão", próxima ação "A etapa é de outra pessoa ou de um papel que você não tem: quem responde por ela decide.", e na etapa "Esta etapa é de outra pessoa ou de um papel que você não tem neste espaço."; sem "Decidir a etapa" e sem "Reatribuir a etapa" (Edu não tem `tasks:assign`). O `GET tasks/{id}` devolveu 404, como o `task` faz para quem não vê — `15-edu-cartao-etapa-de-outra-pessoa.png`.

**Passo 7 (Ana reatribui, Edu recebe e decide)** — conferido:

- Ana (administra a plataforma, fora de "Compras") no cartão "Pedido D": "Aguardando decisão" com a frase nova (não mais "Aguardando sua decisão"), "Responde: Papel Compras · Com: Ninguém · Prazo: 12/12/2026, 03:47", sem "Decidir a etapa" e com "Reatribuir a etapa" — `16-ana-cartao-reatribuir-a-etapa.png`.
- Janela "Reatribuir: Aprovar compra": "Para quem" = "Uma pessoa do espaço", "Pessoa" = "Edu" (a lista oferece Duda e Edu) — `17-ana-janela-reatribuir-para-edu.png`.
- Depois de "Reatribuir": aviso do quadro "Aprovar compra: tarefa reatribuída." e a etapa com "Responde: Edu · Com: Ninguém" — `18-ana-cartao-responde-edu.png`.
- Visão "Etapas" do quadro, como Ana: a linha "Pedido D / Aprovar compra / Responde: Edu", com a coluna "Ações" e o botão "Reatribuir: Aprovar compra" (sem "Decidir"); os cabeçalhos seguem Cartão, Coluna, Etapa, Tipo, Responsável, Desde, Ações. A captura `19-ana-visao-etapas-reatribuir.png` mostra só o topo da página (a tabela ficou abaixo da dobra); a linha foi conferida pela árvore de acessibilidade.
- Edu em "Minhas tarefas": "1 tarefa aberta", "Aprovar compra", cartão "CP-4 Pedido D", responsável "Você", com "Assumir" e "Decidir" — `20-edu-caixa-com-a-tarefa-reatribuida.png`.
- Edu assumiu: "Aprovar compra: tarefa assumida. Ela fica com você até decidir ou devolver.", "Com quem: Você", com "Decidir" e "Devolver" — `21-edu-assumiu.png`.
- Edu decidiu ("Concluir etapa"): "Aprovar compra: Decisão gravada. O processo segue em instantes." e a caixa vazia — `22-edu-decidiu.png`.
- Cartão "Pedido D": "O processo terminou: Concluído." às 03:39 — `23-edu-cartao-processo-concluido.png`.

Observações, sem defeito novo achado:

- Ana, que não responde pela etapa, vê "Delegar a um cartão filho" no cartão (a oferta segue só `boards:update` e `tasks:complete`, como o `AGENTS.md` do painel descreve). Fica como pergunta ao mantenedor se a delegação também deve seguir a regra de quem responde.
- O histórico do cartão mostra as ações de Ana como "por Pessoa fora do espaço" (ela administra a plataforma e não é membro); é a regra que já existia.
- O console do `next dev` acusa em `/quadro` o aviso "Could not validate that a segment in your UI has instant navigation" (`quadro/page.tsx`), que já aparecia antes da correção.

#### 04.17 H6. O título da situação enquanto a tarefa ainda está sendo lida

- **Questão**: `respondsToAStep` devolve `undefined` enquanto a leitura da tarefa não volta ou falha; a situação então segue só a permissão.
- **Opções**: 1) seguir a permissão (com `tasks:complete`, "Aguardando sua decisão" por um instante): ganha o mesmo texto de antes para quem responde e nenhum salto para quem responde; perde um instante de texto otimista para quem não responde. 2) mostrar "Aguardando decisão" até ler: ganha nenhum texto otimista; perde um salto de título para quem responde, o caso comum. 3) esconder a situação até ler: perde a situação inteira por causa de uma leitura secundária.
- **Escolhida**: 1. Na tela (passos 4 e 7), o título já chegou certo depois da leitura (Edu e Ana viram "Aguardando decisão").
- **Registro**: a escolha foi feita ao escrever `respondsToAStep` (`use-step-tasks.ts`), e esta entrada só foi escrita depois da conferência pela tela, fora do momento que a rule `decision-report` pede.

### Tamanho dos arquivos (rule `file-size-limits`)

- `quadro/details/process-section.spec.tsx` tem 485 linhas (339 na `HEAD`; a entrega 04 e esta correção acrescentaram os casos de tarefa). Proposta, sem aplicar: separar os casos de tarefa (decidir, reatribuir, a etapa de outra pessoa e o título da situação) num `process-section-tasks.spec.tsx`, com o mesmo kit. Os demais arquivos tocados ficam abaixo de 300 (o maior é `process-steps.tsx`, com 285).

### Arquivos alterados nesta continuação (projeto `backoffice`, mais a spec do `backoffice-e2e`)

- Novos ou movidos: `src/shared/process/use-reassignment.ts`, `src/shared/process/reassign-dialog.tsx` e `src/shared/process/use-task-commands.ts` (os dois últimos vieram de `processos/tarefas/`).
- Alterados: `processos/tarefas/use-inbox-actions.ts`, `processos/tarefas/task-inbox.tsx`, `quadro/details/card-run-situation.ts`, `quadro/details/card-run-situation.spec.ts`, `quadro/details/use-step-tasks.ts`, `quadro/details/process-section.tsx`, `quadro/details/process-steps.tsx`, `quadro/details/process-section-test-kit.tsx`, `quadro/details/process-section.spec.tsx`, `quadro/pending-steps-table.tsx`, `quadro/pending-steps-view.tsx`, `quadro/pending-steps-view.spec.tsx`; `apps/frontend/backoffice-e2e/src/process-task-assignment.spec.ts`.
- Dados do Floci criados pela tela: "Compra 04" versão 2 (prazo de 10 minutos), vínculo do quadro na versão 2 e o cartão "Pedido D" (CP-4), concluído.

### 04.17 (12/12 03:42): a oferta de "Delegar a um cartão filho" e o tamanho do spec da seção do cartão

- **Questão**: o agente apontou que "Delegar a um cartão filho" aparece por permissão, mesmo para quem não responde pela etapa; e que `process-section.spec.tsx` está com 485 linhas (339 no último commit; rule `file-size-limits`, ~300).
- **Opções da delegação**: 1) a oferta segue a mesma regra que o backend aplica: quem responde pela etapa ou tem `tasks:assign` (o `board` lê a tarefa com o token da pessoa, e quem não a vê recebe 404; entrada do 04.7 sobre a delegação): ganha a tela que não oferece o que o serviço recusa; perde nada. 2) deixar pela permissão: perde, porque quem não responde nem distribui recebe uma recusa do serviço.
- **Opções do spec**: 1) separar os casos de tarefa da seção do cartão num spec próprio, por papel, como o agente propôs: ganha arquivos coesos dentro da referência; perde nada. 2) deixar: perde a recomendação da rule, que, com a delegação do mantenedor, é seguida.
- **Escolhidas**: 1 e 1, com o agente do painel.
- **Por quê**: decisão "delegar a etapa a um cartão filho e a visibilidade" do 04.7; rule `file-size-limits`.
- **Fonte**: retorno do agente da conferência ("Para decidir").

### 04.17 (12/12 03:47): decisões do agente na oferta de delegar e na divisão do spec

Origem: seção "Continuação 2" de `/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0417.md`, lida às 03:47, transcrita sem mudança de conteúdo (as I1 a I4 daqui não são as do e2e do 04.16). Resultado: 122 testes de unidade em 23 arquivos (na primeira rodada, um caso novo falhou por esperar o que a sessão de teste sem `personId` não permite, e a verificação ficou só no teste puro); Biome nos 5 arquivos; `tsc` só com o erro anterior; e2e `board-process-delegation` e `process-task-assignment`, 10 de 10.

#### 04.17 I1. A regra da oferta de "Delegar a um cartão filho"

- **Questão**: o `board` lê a tarefa com o token de quem pede, e quem não a vê recebe 404; o `task` só mostra a tarefa a quem responde por ela ou tem `tasks:assign`. A tela oferecia a delegação só pela permissão (`boards:update` e `tasks:complete`).
- **Opções**: 1) oferecer com a permissão e (`tasks:assign` ou a tarefa lida): a leitura pronta já diz que quem olha responde, porque sem `tasks:assign` o `task` só devolve a tarefa de quem responde; carregando, com falha ou escondida (404), sem `tasks:assign`, não oferece: ganha a mesma regra do backend, sem botão que o serviço recusaria; perde o botão no instante da leitura. 2) oferecer também enquanto lê ou com a leitura falha, e esconder só no 404: ganha o botão sem espera; perde, porque com a falha a tela não sabe e o pedido pode ser recusado. 3) conferir a regra de quem responde pela lista do espaço (`eligibilityOf`) em vez da leitura: perde, porque sem `tasks:assign` a tarefa lida já é de quem responde, e com `tasks:assign` a regra já oferece; a conta seria redundante.
- **Escolhida**: 1.
- **Fonte**: pedido do coordenador; `shared/process/task-handling.ts` (`eligibilityOf`, o `WHY:` da regra do `task`); `quadro/details/process-steps.tsx`.

#### 04.17 I2. Onde mora a regra das ofertas da etapa

- **Questão**: `process-steps.tsx` tem 285 linhas; a regra nova o levaria além de ~300.
- **Opções**: 1) um módulo puro `quadro/details/step-task-offers.ts` com `decisionOffer` (movido sem mudança) e a regra nova, e o spec dele com os casos da regra: ganha o arquivo do componente menor e a regra testada sem montar a tela; perde um arquivo a mais. 2) deixar tudo em `process-steps.tsx`: perde o limite de tamanho.
- **Escolhida**: 1.

#### 04.17 I3. Como separar os casos de tarefa do spec da seção

- **Opções**: 1) `process-section-tasks.spec.tsx` com os casos de tarefa (decidir, o título da situação, quem responde, outra pessoa, vencida, pausa, a leitura que falha, reatribuir e delegar), copiados sem mudar o que conferem, com o mesmo `section()` local que o `process-section-data.spec.tsx` já usa: ganha os dois arquivos abaixo de ~300 sem mexer no kit nem no spec de dados; perde o `section()` repetido em três specs, como já era em dois. 2) levar o `section()` ao kit: ganha a repetição removida; perde, porque mexe no spec de dados, fora do pedido. 3) três specs (decisão, reatribuição, delegação): perde, porque o pedido é um spec próprio para os casos de tarefa.
- **Escolhida**: 1.

#### 04.17 I4. O tamanho do spec novo

- **Questão**: com os dois casos novos da delegação na tela, `process-section-tasks.spec.tsx` ficou com 309 linhas.
- **Opções**: 1) enxugar só o `section()` local (o cartão fixo, sem o parâmetro `card`, que nenhum caso de tarefa usa), e aceitar ~307 linhas como dentro da referência: ganha os casos da tela completos; perde 7 linhas acima de 300. 2) tirar um dos casos de tela da delegação, já que o spec puro `step-task-offers.spec.ts` cobre a regra: perde a conferência da ligação da regra ao botão. 3) um terceiro spec só da delegação: perde, pelo mesmo motivo de I3.
- **Escolhida**: 1.

### O que mudou

- `quadro/details/step-task-offers.ts` (novo): `stepTaskOffers` diz o que a etapa oferece a quem olha: a decisão (`decisionOffer`, movida de `process-steps.tsx` sem mudança), a delegação pela regra de I1 (com a permissão e com `tasks:assign` ou a tarefa lida) e a tarefa a reatribuir.
- `quadro/details/process-steps.tsx`: `PersonStep` usa `stepTaskOffers`; o comentário do componente diz a regra nova. Agora tem 262 linhas.
- `quadro/details/step-task-offers.spec.ts` (novo): a regra de delegar (responde e lê; sem `tasks:assign`, nada para a escondida, a que ainda é lida e a de leitura com falha; com `tasks:assign`, a de outra pessoa, mesmo antes de ler; sem a permissão, nada), e decidir e reatribuir.
- `quadro/details/process-section-tasks.spec.tsx` (novo, 304 linhas): os 11 casos de tarefa saíram de `process-section.spec.tsx` iguais, letra por letra (conferido por script), mais dois casos da tela: sem responder e sem `tasks:assign`, sem "Delegar a um cartão filho"; com `tasks:assign`, a etapa de outra pessoa com "Delegar a um cartão filho".
- `quadro/details/process-section.spec.tsx`: fica com os casos do início, da pausa, do cancelamento, da falha e da execução encerrada (258 linhas), sem os imports que só os casos de tarefa usavam.

### Validação da continuação 2

Pela trava `heavy.lock` e pelo `heavy-run`, um comando por vez:

1. `pnpm nx test backoffice --output-style=static -- quadro/details/ quadro/pending-steps`: na primeira rodada, 1 falha num caso novo meu: ele afirmava que a etapa de outra pessoa não oferece "Decidir", mas a sessão do kit não tem `personId`, a tela não sabe de quem é a tarefa e oferece a decisão (a regra de antes, coberta em `step-task-offers.spec.ts` com `personId`). Tirei essa afirmação do caso da tela; na segunda rodada, **23 arquivos, 122 testes, todos passando** (`04/val-0417d-test-1.log` e `04/val-0417d-test-2.log`).
2. `tsc --noEmit -p apps/frontend/backoffice/tsconfig.spec.json`: só o erro anterior de `use-bff-session.spec.tsx(55,26)` (`04/val-0417d-tsc.log`).
3. `biome check --write` e `biome check` dos 5 arquivos, com os caminhos escritos no comando: 1 reformatado (`step-task-offers.ts`), depois sem problema (`04/val-0417d-biome.log`).
4. e2e `src/board-process-delegation.spec.ts` e `src/process-task-assignment.spec.ts`, no Chromium, com a 3000 livre antes: **10 testes, todos passando**, em 19,5 s (`04/val-0417d-e2e-1.log`).

### Pendência fora da lista desta continuação

- O `AGENTS.md` do painel (`apps/frontend/backoffice/AGENTS.md`, seção "Autorização, sessão e erros") diz que delegar pede `boards:update` e `tasks:complete`, e que "Assumir e decidir aparecem também só para quem responde pela tarefa"; ele não diz que a delegação também pede responder pela etapa ou ter `tasks:assign`. O arquivo está fora de `apps/frontend/backoffice/src/**`, então não o mudei: fica para quem orquestra.

### 04.17 (12/12 03:48): decisão G4 da primeira rodada da conferência, que faltava

Origem: `/tmp/claude-1000/s/325280143504/scratchpad/04/ret-0417.md` (G4), transcrita às 03:48 na conferência do relatório contra os retornos dos agentes, feita antes de dar a entrega por concluída (rule `decision-report`): a extração da primeira rodada parou na seção entre a G3 e a G4. As demais 161 decisões dos 12 retornos estão transcritas.

#### 04.17 G4. A ordem dos passos 4 a 6 diante do prazo de 1 minuto

- **Questão**: com o prazo de 1 minuto e uma pessoa por vez no navegador (cada troca de pessoa leva uns 20 s pelas telas), a tarefa do "Pedido A" venceu antes de Duda decidi-la: ela a assumiu às 03:23:01, com o prazo em 03:22, e a tela passou a mostrá-la "Vencida", só com "Devolver".
- **Opções**: 1) seguir com o que o tempo permitiu: Duda viu as duas tarefas na caixa, assumiu a do "Pedido A" (que venceu), decidiu a do "Pedido B" ainda no prazo, e o "Pedido A" ficou como o caso vencido do passo 6; a conferência de Edu (passo 4) passou para depois, e o cartão "de outra pessoa" é conferido com o "Pedido C" do passo 7, enquanto a tarefa dele está aberta: ganha todos os comportamentos do roteiro na mesma rodada, sem publicar outra versão; perde: os papéis de "A" e "B" ficaram trocados nos passos 5 e 6, e a ordem dos passos mudou. 2) publicar uma versão 2 com prazo maior e refazer: perde o prazo de 1 minuto que o passo 6 pede e mais tempo. 3) dar "Alterar quadros" a Duda para ela mesma mover os cartões: perde o passo 3 feito por Ana.
- **Escolhida**: 1.

### 04.5 e 04.7 (12/12 03:48): duas escolhas do orquestrador registradas na conferência do relatório

Registradas às 03:48, na conferência do relatório contra a sessão, e não no momento da escolha (01:46 e 02:09): ficaram de fora quando foram feitas.

- **Exemplo inválido de data no contrato (04.5)**. Opções: 1) retirar o exemplo `due-at-not-a-date.json` do `task.dispatched.v1`, porque a conferência dos contratos roda com `validateFormats: false` (`packages/contracts/src/check-contracts.ts:35`) e o aceitaria: ganha a conferência coerente com a configuração; perde a prova de formato no contrato (o consumidor recusa a data inválida, decisão F10). 2) ligar a validação de formato no Ajv: perde, porque muda a conferência de todos os esquemas fora do escopo da entrega. Escolhida: 1.
- **Estado `expired` no `board` (04.7)**. Opções: 1) acrescentar `EXPIRED` ao `TaskState` do `board` (`board/core/.../TaskState.java`), que lê o estado da tarefa no `task` para a delegação: ganha a leitura da tarefa vencida sem cair em "estado desconhecido"; perde nada. 2) deixar o `board` sem o estado: perde, porque `TaskState.of("expired")` voltaria vazio. Escolhida: 1, com o teste de leitura do valor (`ExecutionModelTest`).

### PR #34 (12/12 10:13): checks que falharam sem relação com o código do PR

- **Questão**: no PR [#34](https://github.com/mateusmacedo/process-platform/pull/34), o "Checks" (run 48953232784) parou no `nx sync:check`, com o `@nx/gradle` passando de 10 minutos no `createNodes` (a terceira vez, depois do "E2E" e do "PR rules" do PR #32 em 11/12; o PR não muda arquivo de build e o cache do Gradle foi restaurado), e a "Análise" (run 48953232765) parou antes do SonarCloud, com 1 de 130 testes do `run-worker` falhando (`TemporalExecutionEngineTest.confirmsTheMilestoneOnceAndIgnoresAClosedWorkflow`, linha 237, a espera de 10 s pela atividade do cancelamento, logo depois de um `ACTIVITY_UNKNOWN` do servidor de teste do Temporal); o teste passou nas três rodadas locais da entrega, e o caminho dele não usa o temporizador novo.
- **Decidido pelo mantenedor** às 10:13: rodar de novo só os jobs que falharam (a recomendação), para ter o resultado do SonarCloud e ver se o teste falha de novo; se falhar, a causa é investigada no teste.
- **Fonte**: logs dos jobs 150565140938 e 150565140697; `git diff main..HEAD` sem arquivo de build.

### PR #34 (12/12 10:28): a nova rodada e os dois achados do SonarCloud

- **Resultado da nova rodada**: todos os checks do PR passaram ("Checks" em 13 min, "Análise" em 11 min, com o teste do `run-worker` passando); o quality gate do SonarCloud no PR ficou `OK` (cobertura do código novo 98,0%, duplicação 0,2%), com dois achados abertos de severidade MINOR.
- **Achados**: `typescript:S7765` em `processos/model/draft-fields.ts:257` (`.some()` para conferir a presença de um valor) e `typescript:S7503` em `processos/tarefas/task-inbox-test-kit.tsx:127` (função `async` sem `await`).
- **Opções**: 1) corrigir os dois na causa: `.includes()` sobre a lista das formas, depois de conferir que o valor é texto; e o falso devolvendo `Promise.resolve(...)` sem `async`, como `quadro/service-board-commands-test-kit.ts:72` já faz: ganha o PR sem achado, como a rule `github-tracking` exige antes do merge; perde nada. 2) deixar para depois: perde, porque a rule proíbe deixar achado como pendência no PR.
- **Escolhida**: 1.
- **Por quê**: rules `github-tracking` e `ci-quality` (achado corrigido na causa, sem suprimir).
- **Validação**: 4 specs do painel (56 testes) sem falha; `biome check` dos dois arquivos limpo; `tsc` só com o erro anterior de `use-bff-session.spec.tsx:55`.
- **Fonte**: `search_sonar_issues_in_projects` e `get_project_quality_gate_status` do PR 34 às 10:28.

### Fechamento (12/12 10:30): a #33 aberta na milestone 04

- **Questão**: a milestone "04 Tarefas humanas" tem a #7 e o PR #34 fechados e a [#33](https://github.com/mateusmacedo/process-platform/issues/33) aberta (achados do SonarCloud do PR #32, trabalho transversal aberto durante a 04).
- **Opções**: 1) levar a #33 para a milestone "05 Paralelismo, capacidade e coleções" e fechar a 04: ganha a 04 fechada com tudo dela fechado, e a #33 na entrega em curso, como a rule manda para o trabalho transversal; perde nada. 2) fechar a 04 com a #33 aberta: perde a milestone coerente (fechada com issue aberta). 3) deixar a 04 aberta até a #33 fechar: perde a regra "a milestone fecha quando a issue da entrega fecha".
- **Escolhida**: 1.
- **Por quê**: rule `github-tracking` ("Trabalho transversal entra na milestone da entrega em andamento"; "A milestone fecha quando a issue da entrega fecha").
- **Fonte**: `gh issue list --milestone '04 Tarefas humanas' --state open` às 10:30.

### Fechamento (12/12 10:30): status update e cronograma

- **Questão**: a 04 fechou em 12/12, dois dias antes do fim previsto (14/12), e a rule pede um status update a cada entrega fechada.
- **Opções**: 1) `ON_TRACK`, de 2026-12-01 a 2026-12-31, mantendo o cronograma das próximas entregas: ganha o critério de 11/12 (antecipar é decisão do mantenedor); perde o ganho de dois dias no cronograma. 2) antecipar a 05 e as seguintes: perde, porque é mudança de cronograma que o mantenedor decide.
- **Escolhida**: 1.
- **Por quê**: o mesmo critério do fechamento da 03 (relatório da 03, "status update").
- **Fonte**: `plans/backend/README.md` (cronograma); corpo em `/tmp/claude-1000/s/325280143504/scratchpad/status-update-04.md`.

### Fechamento (12/12 10:30): resultado

- Branch local `feat/GH-7-human-tasks` apagada (era `c5c79247`; os 21 commits estão na `main`, `git cherry` só com `-`); `main` local atualizada em `b317869d`, com as alterações pendentes levadas pelo stash.
- Milestone "04 Tarefas humanas" fechada (2 fechados, 0 abertos), depois de a #33 passar para a 05.
- Status update publicado no Project 6: `ON_TRACK`, de 2026-12-01 a 2026-12-31.
- `plans/backend/README.md`: 04 `concluída` na tabela, "12/12 (concluída)" no cronograma e a linha de 12/12 no Registro.
- Sem commit, para a próxima branch (decisão do mantenedor): as duas correções do SonarCloud, este relatório e o README do programa. O fechamento da 03 continua na worktree da #33.
