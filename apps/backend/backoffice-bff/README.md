# backoffice-bff

BFF (backend for frontend) do painel, em Go, na Lambda (runtime `provided.al2023`) e, em modo HTTP, em container (imagem distroless). Cuida da sessão de quem usa o painel: confere usuário e senha no provedor de identidade, troca a senha temporária, recupera a senha, guarda os tokens em cookies `HttpOnly` e encerra a sessão. A decisão está no [ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md), e o limite do que cabe aqui, na rule `services-bff` de `apps/backend`: só sessão, tradução e composição, sem regra de negócio.

## Rotas

| Rota                                       | O que faz                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| ------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /auth/sign-in`                        | Diz a regra da senha nova (`passwordRule`), para a tela.                                                                                                                                                                                                                                                                                                                                                                                        |
| `POST /auth/sign-in`                       | Entra com usuário e senha. Responde `signed_in`, com os cookies da sessão, ou `new_password_required`, quando a senha é a temporária.                                                                                                                                                                                                                                                                                                           |
| `POST /auth/sign-in/new-password`          | Troca a senha temporária e entra. O passo vale 10 minutos e fica num cookie próprio.                                                                                                                                                                                                                                                                                                                                                            |
| `POST /auth/password-reset/code`           | Pede o código por e-mail. `204`, exista ou não a conta; o motivo de não ter enviado vai para o log e para a medida.                                                                                                                                                                                                                                                                                                                             |
| `POST /auth/password-reset`                | Confere o código, define a senha nova e encerra as sessões da pessoa. `otherSessionsEnded: false` diz que a senha mudou, mas o provedor não confirmou o fim das outras sessões.                                                                                                                                                                                                                                                                 |
| `GET /auth/session`                        | Devolve `{ "user": { "displayName", "email", "personId" }, "platformAdmin", "workspaces" }`, ou `401` com `unauthenticated`. Com o provedor de identidade ou o `access` fora do ar, `502` com `identity_unavailable` ou `authorization_unavailable`. Renova os tokens quando o ID token ou o access token venceu.                                                                                                                               |
| `POST /auth/logout`                        | Revoga o refresh token no provedor, apaga os cookies e responde `204`, sem corpo; com o provedor fora do ar, apaga os cookies do mesmo jeito. Requisição vinda de outro site é recusada.                                                                                                                                                                                                                                                        |
| `GET /health`                              | `204`, para o health check. O balanceador pede `GET /health/backoffice-bff`, a mesma resposta num caminho que só o BFF tem.                                                                                                                                                                                                                                                                                                                     |
| `/access/*`                                | Tradução para o [`access`](../access/README.md), com o `Bearer` de quem está logado (seção abaixo).                                                                                                                                                                                                                                                                                                                                             |
| `/panel-api/v1/workspaces/{workspaceId}/*` | Tradução para o [`board`](../board/README.md) (quadros, colunas, cartões, anexos, vínculos, início manual, delegação e automações), para o [`process`](../process/README.md) (definições de processo, rascunho, validação, simulação, comparação, versões, catálogo de atividades e conexões), para o [`run`](../run/README.md) (execuções) e para o [`task`](../task/README.md) (tarefas), com o `Bearer` de quem está logado (seções abaixo). |
| `GET /panel-api/v1/realtime/stream`        | Canal de tempo real do painel, por Server-Sent Events, com os recursos da tela na consulta ([ADR 0045](../../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md); seção abaixo).                                                                                                                                                                                                                                                           |
| `POST /panel-api/v1/client-events`         | Relato do que só o navegador vê: tela que quebrou, erro de script, pedido sem resposta e as medidas de tela (seção abaixo).                                                                                                                                                                                                                                                                                                                     |

### Entrar, trocar a senha temporária e recuperar a senha

O contrato, com os códigos de erro, está no [`openapi.yaml`](./openapi/openapi.yaml). O que vale para as cinco rotas:

- **Quem é a conta.** Aceita o e-mail ou só o nome; sem `@`, o BFF completa com `ACCOUNT_EMAIL_DOMAIN` (`admin` vira `admin@process-platform.local`).
- **O que a recusa revela.** Usuário desconhecido e senha errada têm a mesma resposta. A conta desativada é a exceção, e diz isso.
- **Senha e código** chegam só no corpo, não são guardados e não entram em log, medida nem trace.
- **O passo da senha temporária** fica em até dois cookies `HttpOnly`, `SameSite=Strict`, de 10 minutos (`__Host-bo_password_step_1` e `_2`), porque o provedor devolve um valor de até 4.096 caracteres.
- **Quem ainda tem a senha temporária** não recebe código: entra com ela e define a nova.

No log, cada desfecho tem uma linha: `sign_in_completed`, `sign_in_new_password_required`, `temporary_password_replaced`, `password_reset_code_requested` e `password_reset_completed`, em `INFO`; as recusas, com o sufixo `_refused` e o `reason`, em `WARN`; e as falhas do provedor, com o sufixo `_failed`, em `ERROR`, como a `password_reset_sessions_not_ended`. A renovação da sessão recusada pelo provedor (refresh token vencido ou revogado, pessoa apagada ou desativada) tem a linha `session_renewal_refused`, em `INFO`, e quem chega sem cookie não gera linha; a falha da renovação sai em `ERROR`, na linha da rota que a pediu. A medida `RequestRefusals` conta as recusas por `code`, inclusive as que o `204` do pedido de código esconde.

### Tradução para o access

O painel administra espaços de trabalho, papéis, membros, o diretório do espaço (grupos, cargos, unidades e atributos de membro), pessoas e a administração da plataforma, e mostra o perfil de quem está logada, chamando o `access` pelo BFF, em `/access/<caminho do access>`. Só passam as rotas da lista (`accessRoutePatterns`, em `cmd/backoffice-bff/access_routes.go`), e o BFF não é um proxy aberto; um teste lê o [`openapi.yaml`](../access/openapi/openapi.yaml) do `access` e falha se a lista divergir dele, fora a consulta de um membro, que é dos serviços de domínio:

| Rota do BFF                                                          | Rota do `access`                                                           |
| -------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| `GET /access/me`                                                     | `GET /me` (perfil de quem está logada)                                     |
| `GET /access/permissions`                                            | `GET /permissions` (catálogo)                                              |
| `GET /access/people?query=`                                          | `GET /people?query=` (busca de pessoas)                                    |
| `POST /access/people`                                                | `POST /people` (criar pessoa; quem administra a plataforma)                |
| `POST /access/people/{personId}/deactivation` e `/reactivation`      | `POST /people/{personId}/deactivation` e `/reactivation`                   |
| `GET /access/platform-admins`                                        | `GET /platform-admins`                                                     |
| `PUT` e `DELETE /access/platform-admins/{personId}`                  | `PUT` e `DELETE /platform-admins/{personId}`                               |
| `GET` e `POST /access/workspaces`                                    | `GET` e `POST /workspaces`                                                 |
| `GET`, `PATCH` e `DELETE /access/workspaces/{workspaceId}`           | `GET`, `PATCH` e `DELETE /workspaces/{id}`                                 |
| `POST /access/workspaces/{workspaceId}/roles`                        | `POST /workspaces/{id}/roles`                                              |
| `PUT` e `DELETE /access/workspaces/{workspaceId}/roles/{roleId}`     | `PUT` e `DELETE /workspaces/{id}/roles/{roleId}`                           |
| `PUT` e `DELETE /access/workspaces/{workspaceId}/members/{personId}` | `PUT` e `DELETE /workspaces/{id}/members/{personId}`                       |
| `POST /access/workspaces/{workspaceId}/invitations`                  | `POST /workspaces/{id}/invitations` (convite por e-mail)                   |
| `POST /access/workspaces/{workspaceId}/groups`                       | `POST /workspaces/{id}/groups` (grupo, cargo ou unidade do diretório)      |
| `PUT` e `DELETE /access/workspaces/{workspaceId}/groups/{groupId}`   | `PUT` e `DELETE /workspaces/{id}/groups/{groupId}`                         |
| `PUT /access/workspaces/{workspaceId}/members/{personId}/attributes` | `PUT /workspaces/{id}/members/{personId}/attributes` (atributos do membro) |

A resposta volta como veio, com o status e o `code` de erro do `access`, que é quem decide a permissão. Se o `access` recusa o token (`401`), o BFF renova a sessão uma única vez e repete a chamada; sem sessão, responde `401` com `unauthenticated` e apaga os cookies. Com o `access` fora do ar, `502` com `access_unavailable`, e o detalhe vai para o log (`access_relay_failed`). Corpo acima de 64 KiB é recusado com `413`, e a resposta vai até 5 MiB, como nos outros serviços; acima disso, `502`. Escrita vinda de outro site é recusada pela mesma proteção de CSRF. As rotas do diretório usam `{workspaceId}` no caminho, o nome que leva o espaço à linha `request_completed`; as anteriores a ele usam `{id}` e não o levam.

### Tradução para o board

O painel usa o quadro chamando o [`board`](../board/README.md) pelo BFF, em `/panel-api/<caminho do board>`: `/panel-api/v1/workspaces/{workspaceId}/...` vai para `/v1/workspaces/{workspaceId}/...`. Só passam as operações do contrato do `board`, o [`openapi.yaml`](../board/openapi/openapi.yaml), numa lista explícita de método e caminho (`boardRoutePatterns`, em `cmd/backoffice-bff/board_routes.go`); um teste lê o contrato e falha se as duas listas divergirem, então rota nova do `board` só chega ao painel depois de entrar na lista. A tabela das rotas, das permissões e dos códigos de erro é a do README do `board`.

- **Sessão**: como na tradução para o `access`: o access token da sessão vai no `Bearer`, o navegador nunca o vê, o `401` do `board` renova a sessão uma vez e repete a chamada, e sem sessão a resposta é `401` com `unauthenticated`.
- **Ida**: passam `Idempotency-Key` (toda escrita do `board` a exige), `If-Match` e `If-None-Match`, o `Content-Type` e o `Accept` do painel (sem eles, `application/json`) e o `X-Request-Id` com o `requestId` do BFF. Cookie, o `Authorization` do navegador, cabeçalhos de salto (`Connection`, `Keep-Alive`) e qualquer outro não passam.
- **Volta**: voltam o status e o corpo como vieram, com `Content-Type`, `ETag` (a revisão, entre aspas) e, no download do anexo, `Content-Disposition`, `X-Content-Type-Options` e `Cache-Control`. O `board` manda `Location` só na criação de automação (`201`), e o BFF o reescreve para o caminho do painel. Toda resposta do BFF leva o `X-Request-Id` dele; o corpo de erro do `board` traz o `requestId` do próprio `board`.
- **Corpo binário**: o repasse não transforma o corpo em nenhum sentido. O download do anexo (`GET .../attachments/{attachmentId}/content`, `application/octet-stream`) chega com os mesmos bytes também com o BFF na Lambda: o `aws-lambda-go-api-proxy` devolve em base64 o corpo que não é UTF-8 válido, e o API Gateway o decodifica; o mesmo vale para o corpo em base64 que o API Gateway entrega no pedido.
- **Tetos**: o pedido vai até 1 MiB, acima do maior pedido legítimo (o anexo no teto de 500 KB chega em base64 dentro do JSON, com cerca de 683 KB); acima disso, `413` com `payload_too_large`. O anexo acima de 500 KB, até cerca de 768 KiB (o que cabe em 1 MiB de base64 no JSON), chega ao `board`, que responde `413` com `attachment_too_large`. A resposta vai até 5 MiB, abaixo do limite de 6 MB da Lambda; acima disso, `502`.
- **Erros**: o erro do `board` volta como veio, com o status e o corpo `{"error":{...}}` (por exemplo, `409 column_wip_limit`, `412 precondition_failed`, `413 attachment_too_large`, `422 invalid_card_fields` com `fields`). Os erros do próprio BFF usam o mesmo formato: `404` com `not_found` para a rota ou o método fora da lista, `413` com `payload_too_large`, `401` com `unauthenticated` e, com o `board` fora do ar ou sem resposta no prazo, `502` com `board_unavailable` (o detalhe vai para o log, `board_relay_failed`).
- **Prazo**: 10 s por chamada, o bastante para a partida a frio do `board` e do `access` juntos; o pior caminho (chamar, renovar o token e chamar de novo) fica abaixo dos 29 s da função.

As automações do quadro (`GET /v1/workspaces/{workspaceId}/automation-templates` e as rotas `.../boards/{boardId}/automations`, com o item e o `test-runs`) seguem a mesma tradução. Os testes em `cmd/backoffice-bff/board_automation_routes_test.go` cobrem o `Location` da criação, o `If-Match` e o `ETag` da alteração e a recusa de método fora do contrato.

### Tradução para o process

O painel usa as definições de processo chamando o [`process`](../process/README.md) pelo BFF, em `/panel-api/<caminho do process>`: `/panel-api/v1/workspaces/{workspaceId}/...` vai para `/v1/workspaces/{workspaceId}/...`, como no `board`. Só passam as rotas de uma lista explícita de método e caminho (`processRoutePatterns`, em `cmd/backoffice-bff/process_routes.go`), todas sob `/panel-api/v1/workspaces/{workspaceId}`:

- `GET` e `POST /processes`; `GET` e `PATCH /processes/{processId}`; `POST /processes/{processId}/archive`, `/restore` e `/duplicates`.
- `GET` e `PUT /processes/{processId}/draft`; `GET /processes/{processId}/draft/revisions` e `/revisions/{number}`; `POST /processes/{processId}/draft/revisions/{number}/restore`.
- `GET` e `POST /processes/{processId}/sample-sets`; `GET`, `PUT` e `DELETE /processes/{processId}/sample-sets/{sampleSetId}` (os conjuntos de exemplo da simulação).
- `GET /node-types`; `POST /processes/{processId}/validations` e `/simulations`; `POST /processes/{processId}/contract-readings` (a leitura do contrato de um serviço externo, que devolve as operações ou a proposta de definições, sem gravar nada); `GET /processes/{processId}/comparisons?from=&to=`.
- `GET` e `POST /processes/{processId}/versions`; `GET /processes/{processId}/versions/{number}`; `POST /processes/{processId}/versions/{number}/deactivation`.
- `GET /activity-types` (o catálogo das atividades automáticas); `POST /schema-conversions` (a conversão de um arquivo JSON Schema na estrutura de um item de dados, sem gravar nada); `GET` e `POST /connections`; `GET`, `PATCH` e `DELETE /connections/{connectionId}` (as conexões do workspace; o segredo só vai no corpo da ida e nunca volta); `GET` e `POST /partners`; `GET`, `PATCH` e `DELETE /partners/{partnerId}` (os parceiros do workspace).

Um teste lê o contrato do `process`, o [`openapi.yaml`](../process/openapi/openapi.yaml), e falha se uma operação dele não estiver na lista, então rota nova do `process` só chega ao painel depois de entrar nela. A tabela das rotas, das permissões e dos códigos de erro é a do README do `process`. As rotas antigas `/panel-api/process-definitions*`, servidas pelo mock, não existem mais: respondem `404`.

- **Sessão**: como nas outras traduções: o access token da sessão vai no `Bearer`, o navegador nunca o vê, o `401` do `process` renova a sessão uma vez e repete a chamada, e sem sessão a resposta é `401` com `unauthenticated`.
- **Ida**: passam `If-Match` (a revisão do processo, do rascunho ou da conexão), `If-None-Match`, `Idempotency-Key` (toda gravação do `process` a exige), o `Content-Type` e o `Accept` do painel (sem eles, `application/json`) e o `X-Request-Id` com o `requestId` do BFF. Cookie, o `Authorization` do navegador, cabeçalhos de salto e qualquer outro não passam.
- **Volta**: voltam o status e o corpo como vieram, com `Content-Type`, `ETag` (a revisão, entre aspas) e `Location` (a versão publicada ou a conexão criada), que o BFF põe sob `/panel-api`. Toda resposta do BFF leva o `X-Request-Id` dele.
- **Tetos**: o pedido e a resposta vão até 5 MiB, abaixo do limite de 6 MB da Lambda: o rascunho, a validação e a simulação levam o grafo inteiro, e o rascunho e a versão voltam inteiros; acima disso, `413` com `payload_too_large` no pedido e `502` na resposta.
- **Erros**: o erro do `process` volta como veio, com o status e o corpo `{"error":{...}}` (por exemplo, `422 invalid_graph` com `issues`, `412`, `428`, `409 name_taken`, `409 revision_already_published` e, nas conexões, `409 connection_name_taken`, `409 connection_in_use` e `422 invalid_destination`). Os erros do próprio BFF usam o mesmo formato: `404` com `not_found` para a rota ou o método fora da lista, `413` com `payload_too_large`, `401` com `unauthenticated` e, com o `process` fora do ar ou sem resposta no prazo, `502` com `process_unavailable` (o detalhe vai para o log, `process_relay_failed`).
- **Prazo**: 10 s por chamada, o mesmo do `board`, porque o `process` também consulta o `access` a cada comando; o pior caminho (chamar, renovar o token e chamar de novo) fica abaixo dos 29 s da função.

### Tradução para o run e para o task

O painel usa as execuções e as tarefas chamando o `run` e o `task` pelo BFF, também em `/panel-api/<caminho do serviço>`, cada um com a sua lista explícita de método e caminho (`runRoutePatterns`, em `cmd/backoffice-bff/run_routes.go`, e `taskRoutePatterns`, em `task_routes.go`), todas sob `/panel-api/v1/workspaces/{workspaceId}`. O serviço dono de cada rota é o do contrato dela:

- `board`: `GET /boards/{boardId}/bindings`; `PUT /boards/{boardId}/bindings/{bindingKey}`; `POST /cards/{cardId}/runs` (início manual, `202` com `Location` para a execução); `POST /cards/{cardId}/delegations`.
- `run`: `GET /runs`; `GET /runs/{runId}`; `GET /runs/{runId}/timeline`; `GET /runs/{runId}/children` (execuções filhas); `GET /cards/{cardId}/runs`; `GET /boards/{boardId}/start-subscriptions` (os Inícios por evento que os vínculos do quadro inscreveram); `POST /runs/{runId}/cancellations`, `/pauses` e `/resumptions`; `POST /runs/{runId}/signals` e `/messages`; `GET /incidents` (intervenções abertas do workspace, com `state` e `cursor` repassados sem alteração); `POST /runs/{runId}/incidents/{incidentId}/resolutions`.
- `task`: `GET /me/tasks` (a caixa de quem está logado, com `state` e `cursor` repassados sem alteração); `GET /tasks` (com `state`, `boardId` e `cursor` repassados sem alteração); `GET /tasks/{taskId}`; `GET /tasks/{taskId}/activity` (o histórico da tarefa, com `cursor` repassado sem alteração); `POST /tasks/{taskId}/claims` e `DELETE /tasks/{taskId}/claims/current` (assumir e devolver); `POST /tasks/{taskId}/assignments` (reatribuir); `PUT /tasks/{taskId}/priority` (alterar a prioridade); `POST /tasks/{taskId}/decisions`; `POST /tasks/{taskId}/files` (o arquivo de um campo, em base64) e `GET /tasks/{taskId}/files/{fileId}/content` (o download, com os cabeçalhos do `task` repassados). O `taskId` tem a forma `<runId>.<activationId>`, com ponto, e chega inteiro ao serviço. A caixa fica sob o segmento literal `me`, que nenhuma outra lista usa depois do workspace.

O caminho `/cards/{cardId}/runs` tem dois donos, um por método: o `POST` é do `board` e o `GET` é do `run`; o `ServeMux` separa os dois pelo método. O `Location` do início manual vem do `board` como `/v1/workspaces/{workspaceId}/runs/{runId}`, e o BFF o devolve sob `/panel-api`, que cai na lista do `run`.

Um teste lê o contrato de cada serviço ([`run`](../run/openapi/openapi.yaml) e [`task`](../task/openapi/openapi.yaml)) e falha se as duas listas divergirem, então rota nova do `run` ou do `task` só chega ao painel depois de entrar na lista dele. A tabela das rotas, das permissões e dos códigos de erro é a do README de cada serviço.

### Tradução para o integration

O painel administra os webhooks de saída e as integrações de entrada do workspace chamando o `integration` pelo BFF, em `/panel-api/v1/workspaces/{workspaceId}/webhooks...` e `/panel-api/v1/workspaces/{workspaceId}/inbound-integrations...`, com a lista explícita `integrationRoutePatterns` (em `cmd/backoffice-bff/integration_routes.go`). O sufixo é o do serviço. Webhooks: `GET` e `POST /webhooks`; `PATCH` e `DELETE /webhooks/{webhookId}`; `GET /webhooks/{webhookId}/deliveries`; `POST /webhooks/{webhookId}/deliveries/{deliveryId}/redeliveries`. Entradas externas: `GET` e `POST /inbound-integrations`; `PATCH` e `DELETE /inbound-integrations/{integrationId}`; `GET /inbound-integrations/{integrationId}/receptions`. Não há rota de `changes`: webhooks e entradas não entram no canal de tempo real.

- O cabeçalho `If-Match` (a revisão, que dá `412` ou `428` quando falta ou está velha) e `Idempotency-Key` seguem para o serviço; o `ETag` e o `Location` voltam ao painel, e o `Location` sob `/panel-api`.
- A criação devolve o segredo de assinatura uma única vez, na resposta `201`. O BFF repassa esse corpo sem registrá-lo em log nem em métrica; um teste (`TestIntegrationRoutesNaoRegistramOSegredoDaCriacaoNoLog`) prova isso.
- A lista é conferida contra o contrato do `integration` ([`openapi.yaml`](../integration/openapi/openapi.yaml)) pelo teste `TestIntegrationRoutesSeguemOContratoDoIntegration`.

### Tradução para o assistance

O painel usa a operação assistida chamando o `assistance` pelo BFF, em `/panel-api/v1/workspaces/{workspaceId}/assistance/...`: a configuração do espaço (ler e trocar) e as sugestões (listar, pedir, ler, cancelar e parar). A rota repassa `Idempotency-Key`, `If-Match` e o `ETag`, nenhum campo do pedido ou da sugestão vai para o log, e o serviço fora do ar vira `502` com `assistance_unavailable`. O pedido tem teto de 1 MiB, a resposta, de 5 MiB, e o prazo é de 10 s. O corpo passa como veio: os campos de gasto da configuração e a etapa, a revisão e o prazo da sugestão são do contrato do `assistance`.

- A lista é conferida contra o contrato do `assistance` ([`openapi.yaml`](../assistance/openapi/openapi.yaml)) pelo teste `TestAssistanceRoutesSeguemOContratoDoAssistance`.

O registro de mudanças, `GET /v1/workspaces/{workspaceId}/changes`, é a única operação dos contratos que fica fora do repasse: o caminho é o mesmo no `board`, no `run`, no `task` e no `assistance`, e o `ServeMux` encaminha cada rota a um dono só. O painel não o chama; quem o lê, direto de cada dono, é o canal de tempo real. Os testes de contrato tiram essa operação da comparação de forma declarada (e falham se ela sumir do contrato), e `GET /panel-api/v1/workspaces/{workspaceId}/changes` responde `404` com `not_found`.

- **Sessão, ida e volta**: como no `board` e no `process`: `Bearer` da sessão, `Idempotency-Key` e `If-Match` na ida, `ETag` e `Location` na volta, o `401` renova a sessão uma vez e repete a chamada.
- **Tetos**: o pedido vai até 1 MiB e a resposta até 5 MiB, abaixo do limite de 6 MB da Lambda; acima disso, `413` com `payload_too_large` no pedido e `502` na resposta.
- **Erros**: o erro do serviço volta como veio (por exemplo, `409 run_closed`, `409 run_paused`, `409 task_closed`, `409 task_already_claimed`, `403 not_eligible`, `422 assignee_not_member`). Com o `run` ou o `task` fora do ar ou sem resposta no prazo, `502` com `run_unavailable` ou `task_unavailable` (o detalhe vai para o log, `run_relay_failed` ou `task_relay_failed`).
- **Prazo**: 10 s por chamada, o mesmo do `board`; o pior caminho (chamar, renovar o token e chamar de novo) fica abaixo dos 29 s da função.

As sete traduções (`access`, `board`, `process`, `run`, `task`, `integration` e `assistance`) usam o mesmo `internal/relay`. Em todas, a resposta acima do teto é falha (`502`), e não um corpo cortado, e a rota fora da lista responde `404` com `not_found`.

A linha de log `request_completed` de cada pedido leva `method`, `route`, `status`, `durationMs` e o `requestId` e, quando a rota os tem no caminho, o `workspaceId`, o `cardId` e o `runId` (até 128 caracteres), que a ligam aos logs dos serviços de domínio. A do pedido respondido com erro leva também o `code` do corpo de erro, o do BFF ou o que o serviço devolveu, e cada um desses pedidos sai na medida `RequestRefusals` (1), com o `code`, o `status` e a rota como campos da linha, a mesma das APIs Java. O `code` do serviço só entra com o formato de um código (minúsculas e sublinhado, até 64 caracteres); a recusa da origem de outro site, que não chega a uma rota, sai com a rota `unmatched`.

A proteção contra requisição forjada por outro site (CSRF) é a `http.CrossOriginProtection` da biblioteca padrão do Go, com a origem do painel declarada como confiável.

`user.personId`, `platformAdmin` e `workspaces` (cada um com `id`, `name` e `permissions`) vêm do [`access`](../access/README.md), numa única chamada a `GET /me` com o access token da pessoa: ela traz o ID interno da pessoa no `access`, o mesmo que os serviços de domínio gravam como autor, diz se a pessoa administra a plataforma e traz os workspaces que ela pode usar, com as permissões de cada um (todos, por nome, para quem administra a plataforma). O BFF só repassa a resposta: quem decide a lista e a permissão é a API (rule `services-bff`). Se a chamada falhar ou o `access` não responder no prazo, a resposta é `502` com `authorization_unavailable`, e a falha vai para o log (`authorization_lookup_failed`). A sessão continua válida: os cookies ficam, e os renovados são gravados. O BFF não responde uma sessão sem permissões nesse caso, porque o painel a leria como a de quem não participa de nenhum workspace.

O painel alcança essas rotas pela **própria origem** (roteamento por caminho no balanceador do ambiente local e, na AWS, na borda): os cookies são de primeira parte, e não há CORS.

### Erros vistos só pelo navegador

`POST /panel-api/v1/client-events` recebe do painel o que nenhum serviço registra. O contrato é o [`openapi.yaml`](./openapi/openapi.yaml) do BFF, e a resposta aceita é `204`.

- **Tipos** (`kind`): `screen_error` (a tela quebrou), `script_error` (erro de script fora da tela) e `request_failed` (o pedido ficou sem resposta, por rede ou por prazo).
- **Corpo**: até 10 eventos e 4 KiB. Cada campo tem um formato fechado, e o campo desconhecido recusa o relato inteiro com `400` e `invalid_input`; acima do tamanho, `413` com `payload_too_large`. Mensagem, pilha, endereço completo e id não têm campo: a rota vem pelo modelo, com `{id}`.
- **Sessão**: sem ela, `401` com `unauthenticated`. A pessoa sai do ID token, sem consulta ao `access`.
- **Teto**: 40 linhas por pessoa a cada 10 minutos, na memória do processo. O que passa dele não vira linha de log, mas conta na medida.
- **Log**: `client_event` em `WARN`, sem dizer quem é a pessoa: `kind`, `route`, `appVersion`, `workspaceId` quando há um, e os campos do tipo (`errorName`, `digest`, `apiRoute`, `method`, `reason`, `durationMs`).
- **Métricas**: `ClientEvents` e `ClientEventsUnwritten` (os que passaram do teto), por `Kind`, no gráfico "Erros vistos só pelo navegador" do dashboard **Tempo real e BFF**.
- **Avisos de medida**: os `kind` `web_vital` (`LCP`, `INP` ou `CLS`), `screen_ready` (tempo até os dados da tela) e `action_abandoned` (formulário mexido que fechou sem sucesso, com `action` e `reason` de listas fechadas) não escrevem a linha `client_event`: viram as métricas `ClientWebVital` (por `Route` e `Name`), `ClientScreenReady` (por `Route`) e `ClientActionAbandoned` (por `Action` e `Reason`, com a rota e a duração como propriedades da linha da métrica). Têm cota própria, de 120 por pessoa a cada 10 minutos, para não calar os erros; o que passa dela conta em `ClientMeasuresUnrecorded`, por `Kind`.

### Canal de tempo real

`GET /panel-api/v1/realtime/stream?workspaceId=<ws>&resource=<tipo>:<id>` avisa o painel, por Server-Sent Events, que um recurso da tela mudou de revisão; o painel relê a visão autorizada por HTTP ([ADR 0045](../../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md)). O contrato é o [`openapi.yaml`](./openapi/openapi.yaml) do BFF, e um teste confere que a rota registrada no router está nele.

- **Recursos** (`resource`, repetível, até 20): `board:<id>` lê o registro de mudanças do `board`; `card:<id>`, os do `board`, do `run` e do `task`; `run:<id>`, os do `run` e do `task`; `tasks:mine`, o do `task` inteiro, que o `task` já recorta para a pessoa; `suggestions`, o do `assistance`, das sugestões da operação assistida, que o `assistance` já recorta para a pessoa (o item dele vem plano, sem escopo). Parâmetro inválido: `400` com `invalid_input`.
- **Abertura**: a sessão vem do cookie. A primeira consulta aos donos confere o access token e, se ele venceu, o BFF renova a sessão e grava os cookies antes do primeiro byte. Sem sessão, `401` com `unauthenticated`; com o provedor fora do ar na renovação, `502` com `identity_unavailable`. Depois vêm `retry: 3000` e o evento `ready`.
- **Ciclo**: 2 s depois de cada rodada, o BFF lê `GET /v1/workspaces/{workspaceId}/changes?after=<cursor>` de cada dono, em paralelo, com o `Bearer` da pessoa e prazo de 1,5 s por consulta; com `hasMore`, lê de novo na hora. Cada mudança de um recurso pedido vira um evento `change` com `data: {"resource":{...},"scope":{...}}`; a mudança de outro recurso só move o `Last-Event-ID`, num bloco só com `id:`. Um comentário `: keepalive` sai a cada 15 s, abaixo dos 60 s em que o ALB fecha a conexão ociosa.
- **Retomada**: o `id:` de cada evento é o cursor composto (base64url do JSON com o cursor de cada dono), que o `EventSource` devolve no `Last-Event-ID`; o BFF não guarda nada entre conexões. Só o último evento de uma página leva o cursor do fim dela, para a retomada não perder item. `Last-Event-ID` inválido vale como ausente.
- **Donos**: o `403` tira o dono da conexão, sem erro para o painel; o `410` com `changes_cursor_expired` vira o evento `reset`, e o dono recomeça do fim do registro. O dono que falha descansa 1, 2, 4 e 8 rodadas, e os outros continuam a ser lidos. O `401` de um dono, cinco falhas seguidas do mesmo dono (cerca de 40 s), o prazo máximo de 10 minutos e o cliente que saiu encerram a resposta, e o `EventSource` reconecta.
- **Cabeçalhos e prazo**: `Content-Type: text/event-stream`, `Cache-Control: no-cache, no-transform` (o `no-transform` impede um intermediário de comprimir o fluxo e segurar os eventos) e `X-Accel-Buffering: no`. O prazo de escrita é renovado a cada escrita, e o `WriteTimeout` do servidor continua valendo para as outras rotas.
- **Onde roda**: no modo HTTP; no ambiente local, como serviço ECS do Floci (env `infra-local-backoffice`, [ADR 0050](../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)), atrás da regra do ALB que leva `/panel-api/*` direto a ele. O SSE passou sem buffer pelo ALB do Floci (eventos a cada 15 s por 75 s, sem corte aos 30 s). O `serverless.yml` não declara a rota no API Gateway, que guarda a resposta em buffer e corta em 30 s.
- **Log**: `realtime_stream_ended` com `reason` (`max_age`, `client_gone`, `session_expired`, `owner_unavailable`) e `events`; `realtime_owner_forbidden` e `realtime_cursor_expired` com `owner`; `realtime_owner_unavailable` com o erro. A linha `request_completed` do canal leva o `workspaceId` da consulta.
- **Métricas**: linhas EMF (Embedded Metric Format da CloudWatch) no stdout, fora do log e da redação dele, no namespace `ProcessPlatform`, cada uma em dois conjuntos de dimensões, `Service` e `Service` com `Application` (as duas com `backoffice-bff`), como nos serviços Java. Na abertura, `RealtimeConnectionsOpened` (1) e `RealtimeOpenConnections` (as conexões abertas no processo); no fim, `RealtimeConnectionDuration` (ms), `RealtimeOwnerQueries` (as consultas aos donos na conexão), `RealtimeEventsSent` (`ready`, `change` e `reset`) e `RealtimeOpenConnections` de novo. `requestId`, `workspaceId` e, no fim, `reason` vão como campos da linha.

## Estrutura

- `internal/core/`: a sessão (`Sessions`), com a renovação do access token antes de repetir uma chamada recusada (`WithAccessToken`), e as portas `SessionRenewer` (renovar e revogar), `IdentityVerifier` (conferir o ID token) e `Authorizations`; entrar com senha, trocar a temporária e recuperar a senha (`AccountAccess`), com a regra da senha nova e a porta `PasswordProvider`; e a conexão do canal de tempo real (`Watch`: o filtro pelos recursos, os cursores, os donos ativos e as falhas), com a porta `ChangeLog`. Sem `net/http`, sem ambiente e sem tipo de provedor.
- `internal/changes/`: o adaptador do registro de mudanças de cada dono (`GET /v1/workspaces/{workspaceId}/changes`), com o `Bearer` da pessoa; traduz o `401`, o `403` e o `410` nos erros do núcleo.
- `internal/access/`: o adaptador do `access`, com o `net/http` da biblioteca padrão: a porta `Authorizations` chama `GET /me`, com o `Bearer` da pessoa e prazo de 10 s.
- `internal/relay/`: leva uma chamada a um serviço de domínio com o `Bearer` da pessoa e os cabeçalhos da lista, e devolve a resposta como veio; serve as rotas de `/access/*` e as do `board`, do `process`, do `run` e do `task`, em `/panel-api/*`.
- `internal/cognito/`: o adaptador das portas `PasswordProvider` e `SessionRenewer`, com o SDK da AWS: as chamadas de senha do Cognito, a renovação (`GetTokensFromRefreshToken`) e a revogação (`RevokeToken`), com prazo por operação, o segredo do client (a senha manda a prova dele, o `SECRET_HASH`; renovar e revogar mandam o próprio segredo) e a tradução das recusas nos erros do núcleo. A troca da temporária, o pedido de código e a redefinição saem sem retentativa, porque repetir gastaria o código ou o passo.
- `internal/oidc/`: o adaptador da porta `IdentityVerifier`, sobre o `github.com/coreos/go-oidc` (descoberta pelo `/.well-known/openid-configuration` e verificação do ID token). O código próprio só leva as chamadas do servidor por outra origem no Floci.
- `cmd/backoffice-bff/`: configuração, cookies, rotas, o fluxo SSE do canal de tempo real, as métricas EMF dele, a das recusas (`refusals.go`) e a partida nos dois runtimes (Lambda e HTTP).
- `openapi/openapi.yaml`: o contrato das rotas próprias do BFF (entrar e recuperar a senha, o canal de tempo real e os erros vistos pelo navegador).
- `Dockerfile`: a imagem do modo HTTP, com o binário estático compilado dentro do Docker e base distroless, usuário `65532` e `PORT` 8080; os alvos são `docker:build`, `docker:push-floci` (repositório `process-platform-backoffice-bff` no ECR do Floci) e `docker:run` (aplica o env `backoffice` no Floci).

O BFF sabe quem está logado pelo **ID token**, que ele verifica localmente (assinatura, emissor, client e validade), sem chamar o provedor a cada leitura de sessão. O **access token** é opaco para ele: segue para a API de domínio, que o valida. Quando o ID token vence, o BFF renova os tokens; por isso uma sessão revogada no provedor só cai na renovação seguinte, em até a validade do ID token (60 min no ambiente local).

## Configuração

Lida do ambiente em um só ponto e validada na partida, com todos os problemas listados de uma vez.

| Variável                       | Obrigatória | Valor                                                                                                                                                    |
| ------------------------------ | ----------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `PUBLIC_BASE_URL`              | sim         | Origem do painel. `http` só em `localhost`; nesse caso os cookies saem sem `Secure` e sem o prefixo `__Host-`.                                           |
| `OIDC_ISSUER`                  | sim         | Emissor dos tokens.                                                                                                                                      |
| `OIDC_CLIENT_ID`               | sim         | ID do app client confidencial.                                                                                                                           |
| `OIDC_CLIENT_SECRET_ARN`       | sim         | ARN do segredo no Secrets Manager, com `client_secret`. O segredo é lido na partida e nunca fica em variável de ambiente.                                |
| `OIDC_BACKCHANNEL_BASE_URL`    | não         | Origem pela qual o servidor alcança o provedor, quando é outra que a do navegador (a Lambda e o ECS no Floci).                                           |
| `COGNITO_USER_POOL_ID`         | sim         | ID do user pool, para as chamadas de senha.                                                                                                              |
| `ACCOUNT_EMAIL_DOMAIN`         | sim         | Domínio que completa o nome da conta digitado sem `@`.                                                                                                   |
| `PASSWORD_MIN_LENGTH`          | sim         | Tamanho mínimo da senha nova, de 6 a 99, o mesmo da política do provedor.                                                                                |
| `PASSWORD_REQUIRED_CHARACTERS` | sim         | Tipos exigidos na senha nova, separados por vírgula: `lowercase`, `uppercase`, `number` e `symbol`.                                                      |
| `ACCESS_BASE_URL`              | sim         | Endereço da API de autorização (o `access`).                                                                                                             |
| `BOARD_BASE_URL`               | sim         | Endereço do serviço de quadros (o `board`).                                                                                                              |
| `PROCESS_BASE_URL`             | sim         | Endereço do serviço de processos (o `process`).                                                                                                          |
| `RUN_BASE_URL`                 | sim         | Endereço do serviço de execuções (o `run`).                                                                                                              |
| `TASK_BASE_URL`                | sim         | Endereço do serviço de tarefas (o `task`).                                                                                                               |
| `INTEGRATION_BASE_URL`         | sim         | Endereço do serviço de integrações (o `integration`), dos webhooks.                                                                                      |
| `ASSISTANCE_BASE_URL`          | sim         | Endereço da operação assistida (o `assistance`).                                                                                                         |
| `OTEL_EXPORTER_OTLP_ENDPOINT`  | não         | Endereço do Collector (OTLP sobre HTTP). Vazio, o BFF não gera trace ([ADR 0052](../../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)). |

No `serverless.yml`, os valores vêm do contrato da plataforma no SSM: `platform/cognito-user-pool/{id,arn,issuer,account-email-domain,password-min-length,password-required-characters}`, `backoffice/cognito-client/{id,secret-arn}` e `backoffice/edge/base-url`. Os endereços do `access`, do `board`, do `process`, do `run` e do `task` vêm do contrato que cada um publica, `access/api/base-url`, `board/api/base-url`, `process/api/base-url`, `run/api/base-url` e `task/api/base-url` (no stage local, montados com `access/api/id`, `board/api/id`, `process/api/id`, `run/api/id` e `task/api/id` e o nome que o DNS do Floci resolve); por isso a ordem de implantação é `access`, depois `board`, `process`, `run` e `task` e, por último, o BFF. No API Gateway, o BFF declara `/auth/*` e `ANY /panel-api/v1/workspaces/{proxy+}`, que leva as rotas do `board`, do `process`, do `run` e do `task`: a lista do que passa fica no BFF, que responde `404` ao resto; `/access/*` segue só no modo HTTP local. O `scripts/local-env.sh`, que o `smoke` usa, lê os mesmos endereços do SSM. No ECS do Floci, o env Terraform `backoffice` monta as variáveis a partir do mesmo contrato, com o endereço do navegador onde o navegador usa (o emissor) e o da rede dos containers onde o servidor chama (as APIs, o provedor e o Secrets Manager, em `http://floci:4566`); `PUBLIC_BASE_URL` é `https://localhost:3000`, e os cookies saem com `Secure` e o prefixo `__Host-`.

## Traces

Com `OTEL_EXPORTER_OTLP_ENDPOINT`, cada pedido atendido vira um span, que continua nas chamadas aos serviços, e as linhas de log levam `traceId` e `spanId` ([ADR 0052](../../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)). O contexto que o navegador manda é ignorado; `/health` e o canal de tempo real ficam sem span; a chamada ao provedor que confere ou troca a senha, renova ou revoga a sessão vira um span só com o nome da operação e o resultado. O envio é em lote, e a fila é descarregada no desligamento do container.

## Comandos

```bash
pnpm nx test backoffice-bff
pnpm nx lint backoffice-bff
pnpm nx build backoffice-bff
pnpm nx smoke backoffice-bff     # entra pelo BFF do Floci (origem do painel), lê a sessão, usa o board e lê as integrações pelo repasse (HTTP e Lambda), renova e sai
pnpm nx deploy backoffice-bff    # deploy no Floci
pnpm nx docker:build backoffice-bff        # imagem do modo HTTP
pnpm nx docker:push-floci backoffice-bff   # publica no ECR do Floci (o build vem antes)
pnpm nx docker:run backoffice-bff          # publica a imagem e aplica o env backoffice (BFF e painel) no ECS do Floci
pnpm nx run infra-local-backoffice:apply   # sobe o BFF (modo HTTP) e o painel no ECS do Floci, depois dos deploys das APIs
```

O modo HTTP roda só no Floci, no env `backoffice` (não existe `serve` no host; [ADR 0050](../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)): os logs ficam em `aws logs tail /ecs/backoffice-bff --follow`.
O `test` roda com `-count=1` (`go test -race -coverprofile=coverage.out -count=1 ./...`): os testes de paridade leem os `openapi.yaml` dos serviços, que ficam fora do módulo Go, e o cache de testes do Go não os rastreia; com ele ligado, um contrato novo passaria despercebido (o cache do Nx, que declara esses arquivos nas `inputs`, continua valendo).

O `smoke` precisa do Floci no ar, da plataforma aplicada (`pnpm nx run infra-local:local:provision`) e do `access`, do `board`, do `process`, do `run` e do `task` implantados (`pnpm nx docker:run access`, depois `pnpm nx deploy board`, `pnpm nx deploy process`, `pnpm nx deploy run` e `pnpm nx deploy task`), do painel e do BFF no ar (`pnpm nx dev backoffice`, depois dos deploys) e da Lambda implantada depois da última troca do `backoffice/edge/base-url` (`pnpm nx deploy backoffice-bff`). Ele lê a configuração do SSM por `scripts/local-env.sh`.

O `smoke` fala com o BFF do Floci (modo HTTP) pela origem do painel, `https://localhost:3000`, e, com uma pessoa e um workspace descartáveis (a pessoa administra a plataforma, o que dá a ela as permissões do workspace no `/me` do `access`), confere pelo repasse: a lista de quadros, criar quadro (com o `ETag` e a mesma `Idempotency-Key` repetida), coluna e cartão, o `412` do `board` com revisão velha, um anexo de 500 KB de bytes aleatórios enviado e baixado com o SHA-256 e os quatro cabeçalhos do download conferidos, o `413 attachment_too_large` do `board`, o `404 not_found` do BFF para rota fora da lista e para a rota antiga `/panel-api/boards`, e a remoção do anexo. O `run` e o `task` entram só com a lista de execuções e a de tarefas, que devem responder `200`. Com os mesmos cookies, mandados pelo cabeçalho, repete a lista, o envio e o download na Lambda implantada, pelo API Gateway do Floci. Na saída, apaga o usuário no Cognito e, direto nas tabelas e no bucket, os itens do workspace (inclusive o da outbox) e os da pessoa descartável (`PERSON#`, `IDENTITY#` e `EMAIL#`).

## Usuário local

O `pnpm nx dev backoffice` cria a conta que administra a plataforma quando ela não existe, e a refaz se alguém a apagar, desativar ou tirar do grupo (`infra/terraform/envs/local/backoffice/admin.tf`). Ela só existe no Floci:

| Campo   | Valor                          |
| ------- | ------------------------------ |
| Usuário | `admin@process-platform.local` |
| Senha   | `Admin*321!`                   |

Na tela do painel, `admin` basta: o BFF completa o domínio. Se você trocar a senha, a subida seguinte não a desfaz.

As outras pessoas nascem na tela "Pessoas" da administração ou pelo convite do espaço. A senha temporária e o código de recuperação ficam na caixa local do SES, em `http://localhost:4566/_aws/ses`. Para um teste que precisa de uma pessoa sem passar pela tela, crie-a no provedor:

```bash
export AWS_ENDPOINT_URL=http://localhost:4566 AWS_REGION=us-east-1 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test
POOL=$(aws ssm get-parameter --name /process-platform/local/us-east-1/platform/cognito-user-pool/id --query Parameter.Value --output text)
aws cognito-idp admin-create-user --user-pool-id "$POOL" --username ana@example.com --message-action SUPPRESS \
  --user-attributes Name=email,Value=ana@example.com Name=email_verified,Value=true Name=name,Value=Ana
aws cognito-idp admin-set-user-password --user-pool-id "$POOL" --username ana@example.com --password 'Uma-Senha-Longa-1' --permanent
```
