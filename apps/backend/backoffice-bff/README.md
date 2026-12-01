# backoffice-bff

BFF (backend for frontend) do painel, em Go, no runtime `provided.al2023`. Cuida da sessão de quem usa o painel: manda a pessoa para a página de login do provedor de identidade, guarda os tokens em cookies `HttpOnly` e encerra a sessão. A decisão está no [ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md), e o limite do que cabe aqui, na rule `services-bff` de `apps/backend`: só sessão, tradução e composição, sem regra de negócio.

## Rotas

| Rota                 | O que faz                                                                                                                                                                                                                                                                                             |
| -------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /auth/login`    | Inicia o login por código de autorização com PKCE e redireciona para o provedor. `?returnTo=/caminho` diz para onde voltar depois; só aceita caminho do próprio painel.                                                                                                                               |
| `GET /auth/callback` | Recebe o retorno do provedor, troca o código pelos tokens, grava os cookies e volta para o painel. Se falhar, volta para `/entrar?erro=indisponivel`, `invalido` ou `negado`.                                                                                                                         |
| `GET /auth/session`  | Devolve `{ "user": { "displayName", "email" }, "platformAdmin", "workspaces" }`, ou `401` com `unauthenticated`. Com o provedor de identidade ou o `access` fora do ar, `502` com `identity_unavailable` ou `authorization_unavailable`. Renova os tokens quando o ID token ou o access token venceu. |
| `POST /auth/logout`  | Revoga o refresh token, apaga os cookies e devolve `{ "logoutUrl" }`, o endereço de sair do provedor. Requisição vinda de outro site é recusada.                                                                                                                                                      |
| `GET /health`        | `204`, para o health check.                                                                                                                                                                                                                                                                           |
| `/access/*`          | Tradução para o [`access`](../access/README.md), com o `Bearer` de quem está logado (seção abaixo).                                                                                                                                                                                                   |
| `/panel-api/*`       | Tradução para a API do painel (quadros e definições de processo), com o `Bearer` de quem está logado. Só existe com `PANEL_API_BASE_URL` (seção abaixo).                                                                                                                                              |

### Tradução para o access

O painel administra espaços de trabalho, papéis e membros chamando o `access` pelo BFF, em `/access/<caminho do access>`. Só passam as rotas da lista, e o BFF não é um proxy aberto:

| Rota do BFF                                                 | Rota do `access`                                     |
| ----------------------------------------------------------- | ---------------------------------------------------- |
| `GET /access/permissions`                                   | `GET /permissions` (catálogo)                        |
| `GET /access/people?query=`                                 | `GET /people?query=` (busca de pessoas)              |
| `GET` e `POST /access/workspaces`                           | `GET` e `POST /workspaces`                           |
| `GET /access/workspaces/{id}`                               | `GET /workspaces/{id}`                               |
| `POST /access/workspaces/{id}/roles`                        | `POST /workspaces/{id}/roles`                        |
| `PUT /access/workspaces/{id}/roles/{roleId}`                | `PUT /workspaces/{id}/roles/{roleId}`                |
| `PUT` e `DELETE /access/workspaces/{id}/members/{personId}` | `PUT` e `DELETE /workspaces/{id}/members/{personId}` |

A resposta volta como veio, com o status e o `code` de erro do `access`, que é quem decide a permissão. Se o `access` recusa o token (`401`), o BFF renova a sessão uma única vez e repete a chamada; sem sessão, responde `401` com `unauthenticated` e apaga os cookies. Com o `access` fora do ar, `502` com `access_unavailable`, e o detalhe vai para o log (`access_relay_failed`). Corpo acima de 64 KiB é recusado com `413`. Escrita vinda de outro site é recusada pela mesma proteção de CSRF.

### Tradução para a API do painel

Os quadros e as definições de processo ficam na API do painel, cujo contrato é o [`openapi.yaml`](../../frontend/backoffice-mock/openapi.yaml) do `backoffice-mock`. O painel a chama pelo BFF, em `/panel-api/<caminho da API>`, e só passam as rotas do contrato; o `/health` e a administração do mock (`/mockoon-admin/*`) ficam de fora:

| Rota do BFF                                       | Rota da API                             |
| ------------------------------------------------- | --------------------------------------- |
| `GET` e `POST /panel-api/boards`                  | `GET` e `POST /boards`                  |
| `GET`, `PUT` e `DELETE /panel-api/boards/{id}`    | `GET`, `PUT` e `DELETE /boards/{id}`    |
| `GET` e `POST /panel-api/process-definitions`     | `GET` e `POST /process-definitions`     |
| `GET` e `PUT /panel-api/process-definitions/{id}` | `GET` e `PUT /process-definitions/{id}` |

A sessão, a renovação do token e o `401` funcionam como na tradução para o `access`. A concorrência otimista atravessa o BFF: `If-Match` e `If-None-Match` vão para a API, e `ETag` e `Location` voltam ao painel, com o `Location` posto sob `/panel-api`; os demais cabeçalhos não passam. O `412` de revisão desatualizada volta como veio, com o corpo. Com a API fora do ar, `502` com `panel_api_unavailable`, e o detalhe vai para o log (`panel_api_relay_failed`). O corpo do pedido e a resposta vão até 5 MiB, abaixo do limite de 6 MB da Lambda: a gravação leva o quadro inteiro, com os anexos dentro, e a lista de quadros pode trazer cada documento inteiro; acima disso, `413` no pedido e `502` na resposta. Sem `PANEL_API_BASE_URL`, as rotas não existem (`404`).

As duas traduções usam o mesmo `internal/relay`. Nas duas, a resposta acima do teto é falha (`502`), e não um corpo cortado.

A proteção contra requisição forjada por outro site (CSRF) é a `http.CrossOriginProtection` da biblioteca padrão do Go, com a origem do painel declarada como confiável.

`platformAdmin` e `workspaces` (cada um com `id`, `name` e `permissions`) vêm do [`access`](../access/README.md), numa única chamada a `GET /me` com o access token da pessoa: ela diz se a pessoa administra a plataforma e traz os workspaces que ela pode usar, com as permissões de cada um (todos, por nome, para quem administra a plataforma). O BFF só repassa a resposta: quem decide a lista e a permissão é a API (rule `services-bff`). Se a chamada falhar ou o `access` não responder no prazo, a resposta é `502` com `authorization_unavailable`, e a falha vai para o log (`authorization_lookup_failed`). A sessão continua válida: os cookies ficam, e os renovados são gravados. O BFF não responde uma sessão sem permissões nesse caso, porque o painel a leria como a de quem não participa de nenhum workspace.

O painel alcança essas rotas pela **própria origem** (rewrite no ambiente local, roteamento por caminho na borda): os cookies são de primeira parte, e não há CORS.

## Estrutura

- `internal/core/`: a sessão (`Sessions`), com a renovação do access token antes de repetir uma chamada recusada (`WithAccessToken`), e as portas `IdentityProvider` e `Authorizations`. Sem `net/http`, sem ambiente e sem tipo de provedor.
- `internal/access/`: o adaptador do `access`, com o `net/http` da biblioteca padrão: a porta `Authorizations` chama `GET /me`, com o `Bearer` da pessoa e prazo de 10 s.
- `internal/relay/`: leva uma chamada a um serviço de domínio com o `Bearer` da pessoa e os cabeçalhos da lista, e devolve a resposta como veio; serve as rotas de `/access/*` e de `/panel-api/*`.
- `internal/oidc/`: o adaptador do provedor, sobre duas bibliotecas: `golang.org/x/oauth2` (fluxo de código com PKCE, troca e renovação) e `github.com/coreos/go-oidc` (descoberta pelo `/.well-known/openid-configuration` e verificação do ID token). O código próprio é só o que elas não cobrem: revogar o refresh token, montar o endereço de sair e levar as chamadas do servidor por outra origem no Floci.
- `cmd/backoffice-bff/`: configuração, cookies, rotas e a partida nos dois runtimes (Lambda e HTTP).

O BFF sabe quem está logado pelo **ID token**, que ele verifica localmente (assinatura, emissor, client e validade), sem chamar o provedor a cada leitura de sessão. O **access token** é opaco para ele: segue para a API de domínio, que o valida. Quando o ID token vence, o BFF renova os tokens; por isso uma sessão revogada no provedor só cai na renovação seguinte, em até a validade do ID token (60 min no ambiente local).

## Configuração

Lida do ambiente em um só ponto e validada na partida, com todos os problemas listados de uma vez.

| Variável                    | Obrigatória | Valor                                                                                                                     |
| --------------------------- | ----------- | ------------------------------------------------------------------------------------------------------------------------- |
| `PUBLIC_BASE_URL`           | sim         | Origem do painel. `http` só em `localhost`; nesse caso os cookies saem sem `Secure` e sem o prefixo `__Host-`.            |
| `OIDC_ISSUER`               | sim         | Emissor dos tokens.                                                                                                       |
| `OIDC_CLIENT_ID`            | sim         | ID do app client confidencial.                                                                                            |
| `OIDC_CLIENT_SECRET_ARN`    | sim         | ARN do segredo no Secrets Manager, com `client_secret`. O segredo é lido na partida e nunca fica em variável de ambiente. |
| `OIDC_SCOPES`               | não         | Padrão `openid email profile`.                                                                                            |
| `OIDC_LOGOUT_URL`           | não         | Endereço de sair, para o provedor que não publica `end_session_endpoint` (o Cognito).                                     |
| `OIDC_REVOCATION_URL`       | não         | Endereço de revogação, para o provedor que não publica `revocation_endpoint`.                                             |
| `OIDC_BACKCHANNEL_BASE_URL` | não         | Origem pela qual o servidor alcança o provedor, quando é outra que a do navegador (a Lambda dentro do Floci).             |
| `ACCESS_BASE_URL`           | sim         | Endereço da API de autorização (o `access`).                                                                              |
| `PANEL_API_BASE_URL`        | não         | Endereço da API do painel. Sem ela, as rotas `/panel-api/*` não são registradas.                                          |

No `serverless.yml`, os valores vêm do contrato da plataforma no SSM: `platform/cognito-user-pool/{issuer,oauth-base-url}`, `backoffice/cognito-client/{id,secret-arn}` e `backoffice/panel/base-url`. O endereço do `access` vem do contrato que ele publica, `access/api/base-url` (no stage local, montado com `access/api/id` e o nome que o DNS do Floci resolve); por isso o `access` é implantado antes do BFF. A API do painel ainda não tem serviço nem contrato no SSM, e o mock dela escuta só no loopback do host, fora do alcance da Lambda na rede do Floci: no `serverless.yml`, `PANEL_API_BASE_URL` fica vazia. No modo HTTP (`serve`), o `scripts/local-env.sh` aponta para o mock em `http://127.0.0.1:4010` (`BACKOFFICE_MOCK_PORT` muda a porta; `PANEL_API_BASE_URL=` vazia desliga).

## Comandos

```bash
pnpm nx test backoffice-bff
pnpm nx lint backoffice-bff
pnpm nx build backoffice-bff
pnpm nx serve backoffice-bff     # modo HTTP contra o Floci, na porta 4020
pnpm nx smoke backoffice-bff     # entra, lê a sessão com a autorização do access, renova e sai
pnpm nx deploy backoffice-bff    # deploy no Floci
```

O `serve` e o `smoke` precisam do Floci no ar, da plataforma aplicada (`pnpm nx run infra-local:local:provision`) e do `access` implantado (`pnpm nx deploy access`). Eles leem a configuração do SSM por `scripts/local-env.sh`.

## Usuário local

A página de login do Floci só tem o formulário de entrar, sem criar conta nem recuperar senha. No ambiente local, crie a pessoa pela administração:

```bash
export AWS_ENDPOINT_URL=http://localhost:4566 AWS_REGION=us-east-1 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test
POOL=$(aws ssm get-parameter --name /playground/local/us-east-1/platform/cognito-user-pool/id --query Parameter.Value --output text)
aws cognito-idp admin-create-user --user-pool-id "$POOL" --username ana@example.com --message-action SUPPRESS \
  --user-attributes Name=email,Value=ana@example.com Name=email_verified,Value=true Name=name,Value=Ana
aws cognito-idp admin-set-user-password --user-pool-id "$POOL" --username ana@example.com --password 'Uma-Senha-Longa-1' --permanent
```
