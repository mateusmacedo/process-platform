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

- O prefixo é `/panel-api`. Só passam as nove rotas do contrato: `GET` e `POST /boards`, `GET`, `PUT` e `DELETE /boards/{id}`, `GET` e `POST /process-definitions`, `GET` e `PUT /process-definitions/{id}`. O `/health` e a administração do mock (`/mockoon-admin/*`) ficam de fora.
- A sessão e a renovação do token funcionam como na tradução para o `access`, com o mesmo `internal/relay`. Sem sessão, `401`.
- A concorrência otimista atravessa o BFF: `If-Match` e `If-None-Match` vão para a API, e `ETag` e `Location` voltam ao painel (o `Location` posto sob `/panel-api`). Os demais cabeçalhos não passam. O `412` volta como veio.
- O corpo do pedido e a resposta têm teto de 5 MiB: o pedido acima dele responde `413`, e a resposta acima dele vira `502`, em vez de um corpo cortado. O teto cobre o quadro inteiro com os anexos dentro (a lista de quadros também pode trazer cada documento inteiro) e fica abaixo dos 6 MB da Lambda.
- `PANEL_API_BASE_URL` é opcional. Sem ela, as rotas `/panel-api/*` não são registradas (`404`). API fora do ar: `502` com `panel_api_unavailable`.
- No painel, a flag `NEXT_PUBLIC_PANEL_API` substitui `NEXT_PUBLIC_API_URL`: `on` liga, vazia desliga e outro valor falha o build (`appConfig.panelApiEnabled`). A flag não leva endereço, porque o painel só conhece a própria origem; quem sabe o endereço da API é o BFF. No ambiente local, o rewrite `/panel-api/:path*` do `next.config.js` leva a chamada ao BFF, com `BFF_URL`. Sem a flag, o painel continua guardando tudo no `localStorage`, e os dois modos seguem valendo.
- O 401 chega à tela como "Sua sessão expirou. Entre de novo para continuar.".

**Barreira de login no servidor.** O `src/proxy.ts` do painel redireciona (`307`) para `/entrar?returnTo=...` quem chega a uma tela sem cookie de sessão (`bo_access` ou `bo_refresh`, com ou sem o prefixo `__Host-`).

- Ele confere **só a presença** do cookie. Quem valida o token é o BFF, e o painel nunca o lê.
- Ficam fora do `matcher`: `/entrar`, `/auth`, `/access`, `/panel-api`, `/_next/` e `favicon.ico`.
- Não cobre o cookie vencido, que fica com o `SessionGate` e o BFF, nem a casca estática servida direto por uma CDN, sem passar pelo Next.

**E2E.** O e2e continua sem BFF e sem Floci. A fixture `panelApiRelay` (`apps/frontend/backoffice-e2e/src/support/panel-api-relay.ts`) faz o papel do BFF no navegador: captura `/panel-api/*` com `page.route` e leva a chamada ao mock, com os cabeçalhos de revisão na ida e `ETag` e `Location` na volta. O `signIn` grava o cookie de mentira `bo_refresh=e2e` (e `signIn(null)` o apaga), porque o `proxy.ts` só confere a presença, e o `sign-in-required.spec.ts` cobre a barreira.

Alternativas descartadas:

- **O painel chamar a API direto, com CORS**: contraria a rule `login-required`, deixa o navegador com o endereço da API no bundle e sem como mandar o `Bearer`, que está num cookie `HttpOnly`; a API teria de ler cookie ou o token teria de sair do cookie.
- **O `proxy.ts` validar o token**: o painel passaria a ler o token, o que o `AGENTS.md` do painel proíbe, e duplicaria a verificação de assinatura, emissor e validade que já é do BFF, com o conhecimento do provedor de identidade indo para o painel.
- **Um Route Handler do Next como proxy da API**: criaria um segundo intermediário, dentro do painel, com a sessão, a renovação do token e o `Bearer` repetidos fora do BFF, que é o dono dessas responsabilidades (rule `services-bff`).

## Consequências

- **Ganhos**:
  - nenhuma chamada do navegador a um serviço de domínio e nenhum token fora do cookie `HttpOnly`;
  - mesma origem, então sem CORS e com cookie de primeira parte;
  - quem chega sem cookie nem recebe a casca da tela;
  - o contrato do ADR 0018 continua o único, e o painel não muda de formato, só de caminho.
- **Custos e riscos**:
  - mais um salto (painel, BFF, API) em toda leitura e gravação;
  - o teto de 5 MiB limita o documento: um quadro com oito anexos no limite de 500 KB já passa dele, e a gravação falha com `413`. O mock sozinho aceita 20 MB, então o limite só aparece pelo BFF;
  - o `proxy.ts` aceita qualquer cookie não vazio: um cookie vencido ou forjado entra na tela e cai no `SessionGate` e no `401` do BFF, e a casca estática por CDN não é barrada. A proteção do dado é do BFF e da API, não do `proxy.ts`;
  - o `serverless.yml` do BFF só declara `/auth/*` no API Gateway, então `/access/*` e `/panel-api/*` só funcionam no modo HTTP local (`pnpm nx serve backoffice-bff`), pelo rewrite do Next;
  - no stage `local` do Floci, `panelApiBaseUrl` fica vazio: a Lambda não alcança o mock, que escuta em `127.0.0.1:4010` do host, e a API do painel ainda não tem serviço nem contrato no SSM;
  - o mock ignora o `Bearer`: validar o JWT fica para a API real.
- **Gatilho de revisão**: a chegada da API real do painel (que valida o token, publica o endereço no SSM e permite preencher `panelApiBaseUrl`); o deploy do BFF com `/access/*` e `/panel-api/*` declaradas no API Gateway e roteadas na borda; o quadro com anexos passar do teto de 5 MiB na prática (pede operações granulares, gatilho já previsto no ADR 0018); a necessidade de barrar o cookie vencido já no servidor.
