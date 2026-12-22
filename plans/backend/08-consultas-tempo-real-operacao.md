# 08. Consultas, tempo real e operação

Estado: em andamento | Depende de: 03 (e, para os critérios completos, 04 a 07) | Itens do levantamento: 1 (permissões no menu e barreira nas rotas)

Escolhas do caminho recomendado: [relatório de decisões da 08](./08-relatorio-de-decisoes.md). Decisão durável: [ADR 0045](../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md).

## Objetivo

Fechar as entregas 3 e 4 da proposta (seção 9): notificação em tempo real com reconexão e releitura, timeline durável de cartão, execução e tarefa, ferramentas de recuperação (reprocessar a fila de falhas, publicador interrompido), observabilidade com correlação, métricas de latência, atraso e custo, e a auditoria de permissões em todas as leituras, no registro de mudanças e nas telas, com `permission` em todos os itens do menu e barreira por permissão em todas as rotas do painel. O transporte é SSE pelo BFF (P34, ADR 0045), atrás de uma porta no painel e lendo um registro de mudanças em cada serviço dono.

## Estado atual (com evidência: caminho de arquivo)

Levantado no 08.1 (relatório de decisões, entradas de 10:53 a 11:02):

- Serviços: `board` (quadro, coluna, cartão), `run` (execução) e `task` (tarefa), cada um com a própria tabela; o `workflow` do plano original não existe (P01 e P02). Toda mudança desses três grava um fato na outbox na mesma transação, com `workspaceId`, `aggregateId`, `aggregateVersion`, `type`, `occurredAt` e `eventId`, e o item fica 7 dias (`packages/outbox`, `*-persistence/.../CommandRecords.java`, `OutboxItem.java`). O `process` e o `access` não têm outbox.
- Leituras que o plano previa como projeções já existem como consulta na tabela do dono: contagem por coluna (`ColumnResponse.cardCount`), "Minhas tarefas" (`GET .../me/tasks`, GSI4 do `task`), execuções (GSI1 e GSI2 do `run`), incidentes (GSI4 do `run`). "Atividade recente do workspace" não existe.
- Histórico: o do cartão (`GET .../cards/{cardId}/activity`, `board`) e a linha do tempo da execução (`GET .../runs/{runId}/timeline`, `run`) existem, paginados, sem expiração; a tarefa não tem histórico (os fatos dela só vivem na outbox, 7 dias).
- Revisão na API: `board` e `process` expõem `revision`, `ETag` e `If-Match`; `run` e `task` têm revisão interna, usada como `aggregateVersion`, mas não a expõem.
- Consumidores (`board-inbox`, `task-inbox` e `run-inbox`) deduplicam pelo `eventId` com recibo de 24 h; a DLQ guarda 14 dias (`maxReceiveCount` 5); a função `stream` e a `publisher` de cada tabela mandam o lote esgotado para `FailedBatches`; não há reprocessamento, script nem runbook.
- Logs: Quarkus em JSON (`quarkus-logging-json`), texto livre `chave=valor` e quase sem MDC; Go com `slog` JSON e lista de chaves seguras (`backoffice-bff/cmd/backoffice-bff/runtime.go`, `activity-worker/cmd/activity-worker/runtime.go`) sem `workspaceId`, `cardId`, `activationId` nem `operationId`. Nenhuma métrica.
- BFF: Lambda (`/auth/*` e `/panel-api/v1/workspaces/{proxy+}` no API Gateway, 29 s) e modo HTTP local (`serve`, porta 4020), sem imagem de container; o servidor HTTP tem `WriteTimeout` de 30 s (`runtime.go`); o repasse (`relay.go`) lê o corpo inteiro e não leva `Last-Event-ID`; o teste de contrato compara as listas de rotas com o OpenAPI de cada serviço.
- Painel: camada de rede própria (`src/shared/api`, `PanelApi`, sem TanStack nem SWR); releitura ao voltar para a aba por `useReloadOnFocus` em 7 pontos; `RevisionBook` guarda a revisão lida sem compará-la; 6 dos 8 itens do menu têm `permission` (faltam "Início" e "Espaços de trabalho", `layout/nav.ts`), e a barreira (`allowsRoute` com o `SessionGate`) já cobre o grupo `(painel)`; ações sem permissão ficam ocultas.
- E2E: 53 specs, um único workspace (`ws-e2e`) nos falsos, nada que simule SSE.
- A proposta citada (`docs/proposals/proposta-backend-kanban-processos-v0.md`) não está no repositório; o escopo segue o texto deste plano.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- **Registro de mudanças nos donos** (`board`, `run` e `task`, ADR 0045): os itens da outbox ganham as chaves de um índice esparso por workspace e instante, e cada dono serve `GET /v1/workspaces/{workspaceId}/changes?after=<cursor>`:
  - sem `after`: `200` com `items` vazio e o `cursor` atual (o ponto de partida);
  - com `after`: `200` com até 100 itens mais novos que o cursor e mais velhos que uma margem curta, em ordem, mais o `cursor` do último item e `hasMore`;
  - item: `resource` (`type`, `id`, `revision`), `scope` (`boardId`, `cardId`, `runId`, `taskId`, os que valem), `type` do fato e `occurredAt`;
  - cursor mais velho que a retenção (7 dias): `410 changes_cursor_expired`; cursor malformado: `400` com o código de entrada inválida do serviço;
  - permissão: `boards:read` no `board`, `executions:read` no `run`, `tasks:read` no `task` (porta `Grants`); sem ela, `403`.
- **Histórico da tarefa** no `task`: registro na mesma transação do fato, sem expiração (padrão do histórico do cartão, ADR 0037), e `GET /v1/workspaces/{workspaceId}/tasks/{taskId}/activity?cursor=`, paginado como os outros.
- **Consumidores**: `board-inbox`, `task-inbox` e `run-inbox` conferidos contra mensagem repetida, atrasada, fora de ordem e com lacuna (revisão pulada), com teste para cada caso e correção onde faltar.
- **Recuperação**: reprocessamento da DLQ e de `FailedBatches` preservando o `eventId`, com o recibo de deduplicação durando ao menos a retenção da DLQ (hoje 24 h contra 14 dias) e um runbook.
- **Correlação nos logs** (MDC no Quarkus, chaves seguras no `slog` do Go) com `workspaceId`, `cardId`, `runId`, `activationId` e `operationId`, e **métricas EMF** (P31): latência de movimento, atraso entre marco e atualização do cartão, idade da mensagem mais antiga, pendências na outbox, falhas por conector, tempo de espera humana, transições por execução, conexões e consultas do canal de tempo real.
- Erros novos: `changes_cursor_expired` (410).

### BFF (rotas, allowlist, o que repassa)

- `GET /panel-api/v1/realtime/stream?workspaceId=<ws>&resource=<tipo>:<id>` (repetível; `board:<id>`, `card:<id>`, `run:<id>`, `tasks:mine`), na mesma origem, autenticado pelo cookie (ADR 0045):
  - sessão conferida e renovada na abertura, antes do primeiro byte; sem sessão, `401`;
  - lê os três registros com o `Bearer` da pessoa, em ciclo curto, e filtra pelos recursos pedidos; o dono que responde `403` sai da conexão;
  - `event: change` com `id:` igual ao cursor composto (opaco) e `data:` com `resource` e `scope`; `event: reset` quando um dono responde `410`; comentário de manutenção a cada 15 s; `retry:` inicial; `Cache-Control: no-cache, no-transform`; prazo de escrita por requisição (o `WriteTimeout` do servidor fica para as outras rotas);
  - prazo máximo da conexão de 10 minutos e encerramento quando um dono responde `401`; o `EventSource` reconecta com o `Last-Event-ID`;
  - contrato próprio do BFF para a rota (um OpenAPI do BFF), conferido nos testes do BFF e na fixture do e2e.
- Allowlist: a rota do histórico da tarefa; a dos registros de mudanças só se o teste de contrato exigir todas as operações do OpenAPI na lista.
- O BFF não guarda estado entre conexões (rule `services-bff`).

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Porta de tempo real em `src/shared/api` com o adaptador `EventSource` na própria origem. Quadro, execução, cartão e "Minhas tarefas" assinam os recursos que mostram, relêem por HTTP ao receber revisão maior que a lida, ao receber `reset` e ao reconectar, e mostram um indicador discreto de "reconectando"; a releitura ao voltar para a aba fica como reserva.
- Timeline: no cartão, "carregar mais" com estado de erro e sem perder as páginas na releitura; na execução, "mais antigos" em vez de 10 páginas de uma vez; o histórico da tarefa na tela da tarefa e na execução.
- `permission` em todos os itens do menu e barreira por permissão em todas as rotas do painel; ações sem permissão continuam ocultas.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: o índice do registro de mudanças nas tabelas do `board`, do `run` e do `task` (`infra/terraform/envs/local/data`); nenhuma fila, tabela ou SSM novo, salvo o nome do índice, se o serviço o ler do SSM.
- L4 (`serverless.yml` de cada dono): a rota `changes` e, no `task`, a do histórico, cobertas pelo proxy do API Gateway que já existe ou declaradas, conforme o serviço.
- L4, BFF: nada novo na Lambda (a rota de tempo real não entra no API Gateway); no ambiente local, o canal roda no modo HTTP; no destino, o canal em container nasce com a borda (ADR 0045).
- L5: a rota da mesma origem para o canal fica descrita no ADR 0045 para quando a borda existir.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai a releitura ao voltar para a aba como único mecanismo (fica como reserva) e o texto correspondente em `docs/guides/backoffice-api.md`.

## Fora de escopo

- Painéis de observabilidade em Terraform, alarmes e CloudWatch (gatilho do ADR 0011).
- Metas de latência e orçamento; aqui se mede, não se fixa meta.
- Mensagens do painel para o servidor pelo canal de tempo real: os comandos vão sempre por HTTP.
- Projeções novas alimentadas por evento e "atividade recente do workspace" (relatório, 11:06).
- WebSocket, bilhete de uso único e tabela de conexões (P34 e P16).
- Imagem, ECR e serviço ECS do canal de tempo real, que nascem com a borda (ADR 0045).
- Linha do tempo única entre execução e tarefas (gatilho do ADR 0045).

## Passos

- [x] 08.1 Resolver P34, P16 e P31 com o resultado da prova 00.8b, realinhar o plano aos quatro serviços e ao Temporal e registrar a P34 num ADR. Pronto quando as escolhas estão no relatório e o ADR 0045 está aceito.
- [x] 08.2 Infra L2: índice do registro de mudanças nas tabelas do `board`, do `run` e do `task`. Pronto quando `plan` e `apply` passam no Floci.
- [x] 08.3 Registro de mudanças nos três donos: chaves do índice nos itens da outbox e `GET /v1/workspaces/{workspaceId}/changes` com cursor, margem, limite, filtro por permissão e `410 changes_cursor_expired`, no OpenAPI de cada um. Pronto quando os testes cobrem cursor, ordem, margem, lista vazia, cursor vencido, cursor malformado e pessoa sem permissão.
- [x] 08.4 Histórico da tarefa no `task`, gravado na mesma transação, com rota paginada. Pronto quando os testes cobrem paginação e todos os tipos de fato da tarefa.
- [x] 08.5 Consumidores existentes contra mensagem repetida, atrasada, fora de ordem e com lacuna. Pronto quando os testes dos quatro casos passam no `board-inbox`, no `task-inbox` e no `run-inbox`.
- [x] 08.6 Canal SSE no BFF, com o contrato próprio da rota. Pronto quando `pnpm nx test backoffice-bff` cobre a entrega de eventos, o filtro por recurso, a retomada pelo `Last-Event-ID`, o comentário de manutenção, o prazo máximo, a sessão vencida na abertura e no meio, o `403` e o `410` virando `reset`.
- [x] 08.7 BFF: allowlist das rotas novas e teste de contrato. Pronto quando `pnpm nx test backoffice-bff` passa.
- [x] 08.8 Mesma origem no ambiente local: o canal pelo rewrite `/panel-api` do Next. Pronto quando o navegador recebe as mudanças sem sair da origem do painel.
- [x] 08.9 Reprocessamento da DLQ e de `FailedBatches` preservando o `eventId`, recibo de deduplicação acima da retenção da DLQ e runbook em `docs/runbooks/` no modelo `TEMPLATE.md`. Pronto quando o teste de integração reprocessa uma mensagem e o efeito acontece uma vez.
- [x] 08.10 Correlação nos logs dos serviços Java, do BFF e do `activity-worker`. Pronto quando os testes de log conferem os campos e as listas de chaves seguras.
- [x] 08.11 Métricas EMF (P31). Pronto quando cada medida da lista aparece numa execução de teste no Floci.
- [x] 08.12 Auditoria de permissões: matriz rota por permissão com teste em cada rota de leitura e comando e no registro de mudanças. Pronto quando a matriz cobre 100% das operações do OpenAPI.
- [x] 08.13 Contrato, implantação e smoke: mover um cartão e ler a revisão nova no registro do `board` (e o mesmo no `run` e no `task`). Pronto quando os smokes do `board`, do `run`, do `task` e do `backoffice-bff` passam.
- [x] 08.14 Painel: `permission` em todos os itens de `layout/nav.ts` e barreira em todas as rotas. Pronto quando o teste de `nav` falha para item sem `permission` (fitness function) e os testes de barreira passam.
- [x] 08.15 Painel: porta de tempo real com o adaptador `EventSource` e releitura no quadro, na execução, no cartão e em "Minhas tarefas", com o indicador de reconexão. Pronto quando os testes de unidade cobrem mensagem, revisão repetida, `reset`, reconexão e indicador.
- [x] 08.16 Painel: timeline no cartão e na execução e o histórico da tarefa. Pronto quando os testes de unidade passam.
- [x] 08.17 E2E: acesso entre workspaces e papéis, e reconexão do quadro durante mudanças. Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [x] 08.18 Documentação: `docs/guides/backoffice-api.md` (releitura e tempo real), guia de página nova (permissão obrigatória e assinatura), ADR 0008 ("Hoje"), ADR 0023 (rota do canal) e READMEs dos serviços. Pronto quando `pnpm format:check` e `node tools/ai/check-instructions.mjs` passam.
- [x] 08.19 Medição no Floci com um processo representativo: latência, atraso, transições e escritas por cartão concluído, e o custo do canal (consultas aos registros por conexão); resultado em `docs/guides/desempenho-e-recursos.md`, com a ressalva de que o Floci não é a AWS. Pronto quando os números estão registrados.
- [x] 08.20 Conferência pela tela, no navegador, com o Floci e dois navegadores: mudança num aparece no outro; queda e volta da conexão; sessão vencida durante a conexão; pessoa de outro workspace sem acesso. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p board board-core board-persistence board-consumer run run-core run-persistence run-consumer run-worker task task-core task-persistence task-consumer outbox'
~/.claude/bin/heavy-run 'pnpm format:check'
~/.claude/bin/heavy-run 'pnpm nx sync:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy board
pnpm nx deploy run
pnpm nx deploy task
pnpm nx smoke board
pnpm nx smoke run
pnpm nx smoke task
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

O `go test -race` e a cobertura do Go rodam pelo `test` do projeto (rule `services-go`). A lista de projetos do `spotlessCheck` acompanha os que a entrega tocar.

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Entrega 3 da seção 9 completa (com 03.24, 03.9, 07.13 e 01.14).
- Entrega 4 da seção 9: acesso entre workspaces e papéis, reconexão durante mudanças, histórico após cancelamento, latência, atraso e custo medidos.
- Todo item do menu declara `permission` e toda rota do painel tem barreira.
- O painel recebe mudanças sem sair da própria origem e sem token no navegador (rule `login-required`).

## Riscos e como voltar atrás

- **Rewrite do Next em desenvolvimento**: segura os eventos em gzip sem `no-transform` e corta aos 30 s sem tráfego (00.8b); o canal manda `no-transform` e o comentário a cada 15 s.
- **Gravações concorrentes e índice eventualmente consistente**: um item gravado com instante anterior pode aparecer depois de o cursor passar; a margem curta da consulta cobre, e a repetição é inofensiva (o painel só relê revisão maior).
- **Partição quente por workspace** no índice: aceitável no volume atual; medir no 08.19.
- **Limite de conexões por origem** no HTTP/1.1 (cerca de seis por navegador): uma conexão por aba, com todos os recursos da tela.
- **Custo por conexão**: três consultas por ciclo em cada conexão; medir no 08.19.
- **Streaming pelo ALB do Floci não provado**: fica para quando a borda existir (ADR 0045).
- Voltar atrás: o painel continua relendo ao voltar para a aba; desligar o adaptador de tempo real não quebra nada; trocar de transporte muda só o painel e o BFF (o registro de mudanças fica).

## Decisões pendentes (com recomendação)

Nenhuma bloqueia a 08. Resolvidas no 08.1: P34 pelo mantenedor (SSE pelo BFF, ADR 0045); P16 cai com ela; P31 pela recomendação, com a delegação do mantenedor (EMF em linhas JSON). As demais escolhas do realinhamento estão no relatório de decisões.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: a pedido do mantenedor, SSE pelo BFF incluído como alternativa ao WebSocket, com o transporte atrás de uma porta e um feed de mudanças no `workflow`; P34 criada, P16 passa a depender dela; passos renumerados de 08.1 a 08.22 (novos: 08.4 feed de mudanças e 08.8 adaptador SSE).
- 01/12/2026: candidatas da pesquisa de projetos open source anotadas na P34 (SSE com o que já existe, Centrifugo e AppSync Events como escala, custo do response streaming da Lambda) e a ligação com o ADR 0025 para o que sair do serverless; nenhum passo mudou.
- 15/12/2026: começo da entrega, onze dias antes do início previsto (26/12) e antes da 09, da 11 e da 10, a pedido do mantenedor; branch `feat/GH-11-queries-realtime-and-operations` a partir da `main` (`e68de42b`), levando os registros do merge da 07 sem commit; #11 em `In Progress`. O mantenedor decidiu a P34 (SSE pelo BFF) e pediu a entrega até o merge na `main` pelo caminho recomendado; escolhas no [relatório de decisões](./08-relatorio-de-decisoes.md).
- 15/12/2026: 08.1 concluído. Três inventários somente leitura (serviços Java e worker; BFF e infraestrutura; painel e e2e) mostraram o plano escrito para o `workflow`, a outbox de `board`, `run` e `task` já com recurso, revisão e espaço em todo fato, as leituras previstas como projeções já servidas pelo dono, a tarefa sem histórico, o BFF sem container e com `WriteTimeout` de 30 s, a DLQ sem reprocessamento e com recibo de 24 h, e 2 itens do menu sem `permission`. P34 (SSE pelo BFF) decidida pelo mantenedor; P16 cai; P31 (EMF) e o realinhamento pela recomendação: registro de mudanças em cada dono sobre a outbox, sem projeções novas, histórico da tarefa no `task`, o canal em container só no destino, com a borda. ADR 0045 aceito; plano reescrito com 20 passos. Validação: só Markdown, conferido com `pnpm format:check` nos arquivos do passo.
- 15/12/2026: 08.2 concluído. Índice `gsi5` (esparso, projeção `INCLUDE` de 10 atributos) nas tabelas do `board`, do `run` e do `task` (`infra/terraform/envs/local/data/main.tf`), com o módulo `dynamodb-table` aceitando `projection_type` e `non_key_attributes` (padrão `ALL`) e três casos no `tftest`; nenhuma fila, tabela ou SSM novo. Validação: `pnpm nx run infra-local-data:plan` (0 a criar, 3 a mudar, 0 a destruir) e `apply` no Floci, e `describe-table` com o `gsi5` `ACTIVE` nas três tabelas.
- 15/12/2026: 08.3, 08.4, 08.6, 08.14, 08.15 e 08.16 concluídos em três agentes paralelos (decisões no relatório, entradas de 11:33 a 12:00). Registro de mudanças nos três donos: todo item da outbox leva as chaves do `gsi5` (instante da gravação e `eventId`), o tipo do recurso e o escopo, e `GET /v1/workspaces/{workspaceId}/changes` (100 por página, margem de 1 s, `hasMore`, `410 changes_cursor_expired`, `400`, `403`) existe no `board`, no `run` e no `task`; histórico da tarefa na mesma transação, sem expiração, com `GET .../tasks/{taskId}/activity`. Canal SSE no BFF (`GET /panel-api/v1/realtime/stream`, com `ready`, `change`, `reset`, bloco só com `id:`, comentário a cada 15 s, 10 minutos de prazo, sessão conferida na abertura) e o OpenAPI do BFF. Painel: `permission` obrigatória com o marcador `ANY_SESSION`, a fitness function no `nav.spec.ts` e os testes de barreira; porta `RealtimeChannel` com o adaptador `EventSource` no quadro, na execução, no cartão e em "Minhas tarefas", com o aviso "Reconectando…"; timeline paginada na execução, erro com nova tentativa no cartão e histórico da tarefa em "Minhas tarefas". Validação do lote, um alvo por vez: `pnpm nx affected -t lint` (4 projetos), `-t test` (17 projetos e 164 tarefas), `-t typecheck`, `-t build` (16 projetos), `spotlessCheck` dos 10 projetos Java tocados, `pnpm format:check`, `pnpm nx sync:check` e `node tools/ai/check-instructions.mjs`, todos aprovados.
- 15/12/2026: 08.5, 08.7, 08.10 e 08.12 concluídos no lote 2 (decisões no relatório, entradas de 12:20 a 13:32), e 08.9 e 08.11 implementados, à espera da conferência no Floci (08.13). 08.5: o `board` não conferia a ordem dos pedidos de marco, e o mais velho levava o cartão de volta (corrigido com a revisão do último pedido na reserva e `milestone_superseded`); o `task` passou a guardar um registro por execução, e a tarefa que chega depois da pausa ou do encerramento nasce bloqueada ou fechada; o `run-inbox` já cobria os quatro casos. 08.7: histórico da tarefa na lista do `task`; `/changes` fora do repasse, com a exclusão testada. 08.9: recibo de deduplicação de 30 dias (cobre a DLQ de 14), runbook `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md` com o redrive nativo e o `flociTest` do reprocessamento. 08.10: MDC com `workspaceId`, `cardId`, `runId`, `activationId` e `operationId` (o `correlationId`) nos serviços Java, e as chaves nas listas seguras do BFF e do worker. 08.11: linhas EMF (namespace `ProcessPlatform`, dimensão `Service`) nos serviços Java, no canal do BFF e nos conectores do worker. 08.12: `PermissionMatrixTest` nos cinco serviços, cobrindo as 129 operações pelo OpenAPI vivo, e o guia `docs/guides/permissoes-por-rota.md`; os quatro desvios de ordem achados (três no `access`, e a resposta guardada antes da permissão no `Commands` de `board`, `run` e `task`) corrigidos na causa, este com a constante `REQUIRED` de cada caso de uso. Validação do lote, um alvo por vez: `pnpm nx affected -t lint` (5 projetos), `-t test` (21 projetos e 199 tarefas), `-t typecheck`, `-t build` (20 projetos), `spotlessCheck` de 17 projetos Java, `pnpm format:check`, `pnpm nx sync:check` e `node tools/ai/check-instructions.mjs`, todos aprovados.
- 15/12/2026: 08.17 concluído (decisões no relatório, entradas de 16:05 a 16:20). O canal de tempo real é simulado em todo teste por um `EventSource` falso ligado a um BFF simulado no Node, conferido contra o OpenAPI do BFF; participação por workspace na fixture (`grants`); specs novos `board-realtime.spec.ts` (mudança, revisão repetida, `reset`, queda e volta com o aviso "Reconectando…"), `workspace-access.spec.ts` (troca de workspace, papéis, `/sem-acesso` e a recusa do serviço) e `process-task-history.spec.ts`. A primeira rodada (252 de 256) achou um defeito do painel (o "Histórico" dentro do cabeçalho da linha de "Minhas tarefas"), corrigido com uma coluna própria, e um teste novo que dependia do modo de desenvolvimento; os 4 specs rodaram de novo e passaram (13 de 13). Validação: `pnpm nx test backoffice` (429 arquivos), `lint` e `typecheck` do `backoffice-e2e` e `biome check`. Commits `7f709d02` e `835a03a8`.
- 15/12/2026: 08.9 e 08.13 concluídos (decisões no relatório, entradas de 13:52 a 17:25). Implantação no Floci: imagens do `run-worker` e do `activity-worker`, `apply` do `infra-local-services`, deploy de `access`, `board` (API antes do consumidor), `board-consumer`, `run`, `run-consumer`, `task`, `task-consumer` e `backoffice-bff`, e a versão `sha-345d416` do `run-worker` promovida (`IMAGE_TAG`, porque os commits seguintes não mudam a imagem). No caminho, três defeitos anteriores à entrega: a escrita lenta do Floci pelo diário do PITR (PITR desligado nas tabelas locais, `92006564`), a jornada que lia a tarefa vencida sem esperar a mensagem do `task` (agora espera pelo estado) e o `FlociPublisherTest`, que disputa a `run-inbox` com o worker implantado (causa provada, passa com o worker parado; vai ao Escoteiro). Validação: smokes de `access`, `board`, `run`, `task`, `backoffice-bff` e `run-worker`, `run:smoke:journey` (60 conferências), `run-worker:smoke:activities` e o `flociTest` do `board-consumer`, com `appliesTheMilestoneOnceWhenTheMessageComesBackFromTheDlq` (o reprocessamento pela DLQ aplica o efeito uma vez). Métricas EMF vistas nos logs do Floci: `CardMoveLatency`, `MilestoneToCardDelay`, `MessageAge`, `OutboxPending`, `HumanWaitTime`, `RunTransitions`, `ConnectorCallDuration` e `ConnectorFailures`; as do canal do BFF ficam para a conferência no navegador (08.20).
- 15/12/2026: 08.11, 08.18 e 08.19 concluídos. 08.11: as 13 medidas aparecem numa execução no Floci, as 8 dos serviços nos logs da CloudWatch do Floci e as 5 do canal na saída do BFF local, durante a conferência pela tela. 08.18: guia da API do painel (tempo real), guia de página nova (permissão obrigatória e `useRealtime`), README do painel, ADRs 0008, 0023 e 0040, guia de permissões por rota, runbook de reprocessamento e o índice de `docs/`. 08.19: medidas e medição de 15/12 em `docs/guides/desempenho-e-recursos.md` ("Medidas da operação no Floci"): `CardMoveLatency` p95 de 158 ms, `MilestoneToCardDelay` p50 de cerca de 2 s, `MessageAge` p50 de 1,5 s, 5 transações para um cartão criado, renomeado três vezes e movido, e o canal com cerca de 30 consultas por minuto por dono acompanhado, com a ressalva de que o Floci não é a AWS.
- 15/12/2026: 08.8 e 08.20 concluídos, conferidos pela tela no navegador contra o Floci (decisões no relatório, entradas de 17:35 a 18:05). Painel em `next dev` na 3000 e BFF local na 4020; workspace "Conferência 08" criado pela Ana nas telas de administração, com a Fabi e a Ana como membros e o quadro "Tempo real"; a Fabi observou pelo MCP do Playwright e a Ana mudou o cartão por um script Playwright com a própria sessão. 08.8: o canal abre na origem do painel (`localhost:3000/panel-api/v1/realtime/stream`), pelo rewrite do Next. 08.20: (1) o título e o movimento feitos pela Ana apareceram na tela da Fabi sem recarregar, em até cerca de 10 s; (2) com o BFF parado, "Reconectando…"; a conferência achou um defeito (a recusa da reconexão fechava o `EventSource` de vez e a releitura da sessão trocava a tela por um erro), corrigido com a reabertura com espera crescente e a releitura silenciosa da sessão, e repetida: o painel ficou no quadro, voltou sozinho quando o BFF subiu e mostrou a mudança seguinte em 3 s; (3) com a sessão encerrada durante a conexão, o painel foi a `/entrar?returnTo=` o quadro, em cerca de 80 s (limite de uma conferência da sessão por minuto); (4) o Gil, de outro espaço, foi a `/sem-acesso`, recebeu `403 forbidden` da API do espaço da Fabi e, no canal pedido para o quadro dela, só o `ready`, sem nenhuma mudança, mesmo com a Ana mudando o cartão no intervalo. Validação do painel: `pnpm nx test backoffice` (3766 testes) e `biome check`.
- 15/12/2026: validação de fechamento, um alvo por vez pela trava e pelo `heavy-run`: `pnpm nx affected -t lint`, `-t test`, `-t typecheck` e `-t build`; `VITEST_COVERAGE=1 pnpm nx test backoffice` (linhas 96,72%, ramos 91,97%); `spotlessCheck` de 17 projetos Java; `pnpm format:check`; `pnpm nx sync:check`; `node tools/ai/check-instructions.mjs`; e `pnpm nx e2e backoffice-e2e` (256 de 256), todos aprovados.
- 16/12/2026: PR #40 mesclado na `main` por rebase às 13:34 (`41870970`), com 59 commits e todas as verificações verdes. Antes do último push, a esteira inteira rodou na máquina (rule `local-ci-first`, decisão do mantenedor de 15/12): o gate do SonarQube ficou OK, com as notas do código novo em A, cobertura de 98,1%, duplicação de 2,75% e nenhum achado aberto. O único job vermelho foi o `Checks`, por tempo esgotado do `@nx/gradle` no executor, e passou na nova execução. A #11 foi fechada e está `Done` no Project; a milestone 08 foi fechada, e a #39 (Temporal no Floci) passou para a 09.
