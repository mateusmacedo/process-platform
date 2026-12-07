# ADR 0023: API do painel pelo BFF e barreira de login no servidor

- **Status**: Aceito
- **Data**: 2026-11-30

## Contexto

A rule `login-required` ([`.agents/rules/login-required.md`](../../.agents/rules/login-required.md)) exige que o painel fale com os serviços só pelo BFF, pela própria origem, e que nenhuma tela abra sem sessão. O [ADR 0021](./0021-identidade-com-cognito-e-servico-access.md) pôs o `backoffice-bff` no meio: ele guarda o token em cookie `HttpOnly` e o troca pelo `Bearer` em cada chamada ao `access`. A API do painel (quadros e definições de processo, contrato do [ADR 0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md)) ficou de fora desse caminho:

- o painel a chamava direto do navegador, pelo endereço de `NEXT_PUBLIC_API_URL` (`appConfig.apiBaseUrl`), sem sessão e sem token, o que contrariava a rule e foi registrado como pendência obrigatória;
- a página só exigia login no cliente: o `SessionGate` lê `GET /auth/session` depois de a tela já ter sido entregue, então quem chegava sem sessão recebia a casca da tela antes do redirecionamento.

Fatos que pesam na decisão:

- o cookie de sessão é `HttpOnly`: o JavaScript do painel não o lê, e a API de domínio não lê cookie (rule `services-bff`);
- o documento do quadro leva os anexos dentro, e cada anexo pode ter até 500 KB (cerca de 667 KB em base64): dois anexos já passam de 1 MiB. A Lambda recebe e devolve no máximo 6 MB por invocação síncrona;
- o e2e roda sem BFF e sem Floci, e o mock da API escuta em `127.0.0.1:4010` do host;
- o Next.js 16 trocou o `middleware` pelo `proxy`.

## Decisão

**A API do painel passa pelo BFF.** O painel chama a própria origem, em `/panel-api/*`, e o BFF leva a chamada à API com o `Bearer` de quem está logado.

- O prefixo é `/panel-api`, e só passam as rotas de uma lista explícita de método e caminho, por destino:
  - as quatro de definições de processo do contrato do mock: `GET` e `POST /process-definitions`, `GET` e `PUT /process-definitions/{id}`. O `/health` e a administração do mock (`/mockoon-admin/*`) ficam de fora;
  - as operações do contrato do serviço `board` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)), o `apps/backend/board/openapi/openapi.yaml`, em `/panel-api/v1/workspaces/{workspaceId}/...`, que vão para `/v1/workspaces/{workspaceId}/...` no endereço `BOARD_BASE_URL` (SSM `board/api/base-url`). Um teste do BFF lê o contrato e falha se a lista divergir dele. As rotas de quadros do mock (`/boards`) não passam mais.
- Rota ou método fora da lista responde `404` com `not_found`, no corpo de erro do BFF.
- A sessão e a renovação do token funcionam como na tradução para o `access`, com o mesmo `internal/relay`. Sem sessão, `401`.
- Os cabeçalhos passam por lista de permissão. Na ida, `If-Match`, `If-None-Match`, `Idempotency-Key` e o `Content-Type` e o `Accept` do painel (sem eles, `application/json`), e o `X-Request-Id` com o id do BFF; cookie, o `Authorization` do navegador e os cabeçalhos de salto não passam. Na volta, `Content-Type`, `ETag`, `Location` (posto sob `/panel-api`) e os do download de arquivo, `Content-Disposition`, `X-Content-Type-Options` e `Cache-Control`; o `Set-Cookie` do serviço não volta. O status e o corpo de erro do serviço voltam como vieram, e toda resposta do BFF leva o `X-Request-Id` dele.
- O corpo passa sem transformação, inclusive o binário, também com o BFF na Lambda (o `aws-lambda-go-api-proxy` devolve em base64 o corpo que não é UTF-8 válido). O pedido acima do teto responde `413` com `payload_too_large`, e a resposta acima dele vira `502`, em vez de um corpo cortado. A resposta tem teto de 5 MiB nos dois destinos, abaixo dos 6 MB da Lambda. O pedido tem 5 MiB nas definições de processo, que são gravadas como documento inteiro, e 1 MiB no `board`, cujos comandos são granulares: o maior pedido legítimo é o anexo no teto de 500 KB, em base64 no JSON, com cerca de 683 KB ([ADR 0036](./0036-anexos-do-cartao-no-s3-pelo-bff.md)).
- `BOARD_BASE_URL` é obrigatória; `PANEL_API_BASE_URL` é opcional, e sem ela as rotas das definições de processo não são registradas (`404`). Destino fora do ar ou sem resposta no prazo (10 s por chamada, o bastante para a partida a frio do serviço): `502` com `board_unavailable` ou `panel_api_unavailable`.
- No painel, a flag `NEXT_PUBLIC_PANEL_API` substitui `NEXT_PUBLIC_API_URL`: `on` liga, vazia desliga e outro valor falha o build (`appConfig.panelApiEnabled`). A flag não leva endereço, porque o painel só conhece a própria origem; quem sabe o endereço da API é o BFF. No ambiente local, o rewrite `/panel-api/:path*` do `next.config.js` leva a chamada ao BFF, com `BFF_URL`. Sem a flag, as definições de processo continuam no `localStorage`; o quadro só existe com ela, e sem ela as telas que leem quadros dizem que precisam da API ([ADR 0028](./0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)).
- O 401 chega à tela como "Sua sessão expirou. Entre de novo para continuar.".

**Barreira de login no servidor.** O `src/proxy.ts` do painel redireciona (`307`) para `/entrar?returnTo=...` quem chega a uma tela sem cookie de sessão (`bo_access` ou `bo_refresh`, com ou sem o prefixo `__Host-`).

- Ele confere **só a presença** do cookie. Quem valida o token é o BFF, e o painel nunca o lê.
- Ficam fora do `matcher`: `/entrar`, `/auth`, `/access`, `/panel-api`, `/_next/` e `favicon.ico`.
- Não cobre o cookie vencido, que fica com o `SessionGate` e o BFF, nem a casca estática servida direto por uma CDN, sem passar pelo Next.

**E2E.** O e2e continua sem BFF e sem Floci, e faz o papel do BFF no navegador com `page.route`: a fixture `board` (`apps/frontend/backoffice-e2e/src/support/board-service/`) responde às rotas do `board` como o BFF as repassa (só as operações do contrato, `If-Match`, `ETag`, `Idempotency-Key`, status e corpo do serviço sem mudança), conferindo cada pedido e cada resposta contra o OpenAPI do serviço, e a `panelApiRelay` (`apps/frontend/backoffice-e2e/src/support/panel-api-relay.ts`) leva `/panel-api/process-definitions*` ao mock, com os cabeçalhos de revisão na ida e `ETag` e `Location` na volta. O `signIn` grava o cookie de mentira `bo_refresh=e2e` (e `signIn(null)` o apaga), porque o `proxy.ts` só confere a presença, e o `sign-in-required.spec.ts` cobre a barreira.

Alternativas descartadas:

- **O painel chamar a API direto, com CORS**: contraria a rule `login-required`, deixa o navegador com o endereço da API no bundle e sem como mandar o `Bearer`, que está num cookie `HttpOnly`; a API teria de ler cookie ou o token teria de sair do cookie.
- **O `proxy.ts` validar o token**: o painel passaria a ler o token, o que o `AGENTS.md` do painel proíbe, e duplicaria a verificação de assinatura, emissor e validade que já é do BFF, com o conhecimento do provedor de identidade indo para o painel.
- **Um Route Handler do Next como proxy da API**: criaria um segundo intermediário, dentro do painel, com a sessão, a renovação do token e o `Bearer` repetidos fora do BFF, que é o dono dessas responsabilidades (rule `services-bff`).

## Consequências

- **Ganhos**:
  - nenhuma chamada do navegador a um serviço de domínio e nenhum token fora do cookie `HttpOnly`;
  - mesma origem, então sem CORS e com cookie de primeira parte;
  - quem chega sem cookie nem recebe a casca da tela;
  - o contrato é sempre o do destino (o do ADR 0018 nas definições de processo, o OpenAPI do `board` no quadro): o BFF não muda formato, só o caminho.
- **Custos e riscos**:
  - mais um salto (painel, BFF, API) em toda leitura e gravação;
  - o teto de 5 MiB limita o documento da definição de processo, e a gravação acima dele falha com `413`. O mock sozinho aceita 20 MB, então o limite só aparece pelo BFF;
  - a lista de rotas do `board` no BFF acompanha o contrato dele: uma rota nova do serviço só chega ao painel depois de entrar na lista, e o teste do contrato falha até lá;
  - o `proxy.ts` aceita qualquer cookie não vazio: um cookie vencido ou forjado entra na tela e cai no `SessionGate` e no `401` do BFF, e a casca estática por CDN não é barrada. A proteção do dado é do BFF e da API, não do `proxy.ts`;
  - o `serverless.yml` do BFF declara no API Gateway só `/auth/*` e as rotas do `board` (`ANY /panel-api/v1/workspaces/{proxy+}`, com a lista conferida no BFF), então `/access/*` e as definições de processo só funcionam no modo HTTP local (`pnpm nx serve backoffice-bff`), pelo rewrite do Next, e nada roteia o API Gateway do BFF para a origem do painel;
  - no stage `local` do Floci, `panelApiBaseUrl` fica vazio: a Lambda não alcança o mock, que escuta em `127.0.0.1:4010` do host, e a API do painel ainda não tem serviço nem contrato no SSM;
  - o mock ignora o `Bearer`; o `board` valida o JWT, como toda API de domínio.
- **Gatilho de revisão**: a chegada dos outros serviços de processos (`process`, `run` e `task`), que ganham cada um a sua lista, com o endereço no SSM, no lugar das rotas do mock; o deploy do BFF com `/access/*` declarada no API Gateway e o roteamento na borda; a necessidade de barrar o cookie vencido já no servidor.
