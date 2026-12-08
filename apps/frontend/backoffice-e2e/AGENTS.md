# backoffice-e2e: instruções para agentes

Testes ponta a ponta do painel (`apps/frontend/backoffice`) com Playwright. As convenções de teste do repositório estão na rule `testing-conventions` da raiz; as do painel, no [`AGENTS.md`](../backoffice/AGENTS.md) dele.

- Os testes ficam em `src/` (exemplo: `src/shell.spec.ts`) e cobrem os fluxos do shell. No CI, o e2e só roda se o projeto foi afetado.
- Chromium por padrão. `E2E_ALL_BROWSERS=1` (ou `pnpm e2e:full`) liga Firefox e WebKit, e a variável entra no hash do Nx.
- O `webServer` sobe o painel: localmente, o `next dev` direto em `apps/frontend/backoffice`, em `http://127.0.0.1:3000` (por isso o `allowedDevOrigins`, [ADR 0006](../../../docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md)); no CI, `backoffice:start`. Localmente o Nx fica de fora porque o `nx run` abre o painel num grupo de processos próprio, que o Playwright não encerra, e a porta 3000 ficava ocupada depois da rodada.
- Rode pelo Nx: `pnpm nx e2e backoffice-e2e`. Um arquivo só, durante o trabalho: `pnpm nx e2e backoffice-e2e -- src/board.spec.ts` (os argumentos depois de `--` vão ao `playwright test`; `-g '<trecho do nome>'` filtra o teste).

## Sessão

O painel não abre sem login (rule `login-required` da raiz), e o e2e não sobe o BFF nem o Floci.

- **OBRIGATÓRIO**: todo spec importa o `test` de `src/support/session-test.ts` ou de `src/support/mock-test.ts` (que estende o primeiro), nunca o do `@playwright/test`. A fixture automática responde `/auth/session` no navegador com a pessoa de `SIGNED_IN_ADMIN`: administra a plataforma, tem `user.personId` (o "Excluir" do comentário depende dele) e as permissões `boards:*` no workspace ativo `ws-e2e`.
- Outra pessoa, ou ninguém logado: `signIn(corpo)` ou `signIn(null)` antes do `goto` (quem entra sem `boards:read`: `src/board-access.spec.ts`). A fixture `board` responde `GET /access/workspaces/{id}` do workspace ativo; as outras rotas `/access/*` que uma tela usa são simuladas no próprio spec, com `page.route`, e valem sobre a da fixture.
- O `proxy.ts` do painel redireciona para `/entrar`, já no servidor, quem chega sem cookie de sessão. Por isso o `signIn` grava o cookie de mentira `bo_refresh=e2e` (o painel só confere a presença), e `signIn(null)` o apaga e responde 401 a `/auth/session`. A barreira tem teste próprio: `src/sign-in-required.spec.ts`.

## API, `board` simulado e mock

O painel do e2e lê e grava na API pelo caminho `/panel-api/*`, como faria pelo BFF ([guia](../../../docs/guides/backoffice-api.md), com exemplo de spec). O e2e não sobe o BFF, o `board` nem o Floci: duas fixtures automáticas de `src/support/session-test.ts` fazem o papel do BFF no navegador, com `page.route`.

- **`board`** (`src/support/board-service/`): o serviço `board` simulado em memória, novo em cada teste, já com o quadro `board-1` da base (`baseline.ts`) no workspace ativo `ws-e2e`. Responde a `/panel-api/v1/workspaces/{workspaceId}/...` como o BFF repassa: só as operações do contrato (fora dele, `404 not_found`), `If-Match` e `412`, `ETag`, `Idempotency-Key` e os `409` do serviço (coluna travada, limite rígido cheio, barreira da conclusão). Responde também `GET /access/workspaces/{id}` com as pessoas do workspace (o responsável e o autor do comentário).
- **OBRIGATÓRIO**: cada pedido do painel e cada resposta do fake passam pelo `openapi.yaml` do `board` (`apps/backend/board/openapi/openapi.yaml`, lido por `contract.ts` com o Ajv), e o teste falha no fim com a lista dos desvios. Rota nova que a tela usa entra no fake (um handler por operação, no arquivo da área) com o corpo no formato do contrato; não relaxe a conferência para fazer o teste passar.
- Semeie e leia o quadro pela fixture: `board.seedBoard(...)` antes do `goto` (os ajudantes `boardOf`, em `baseline.ts`, e `withDoneLane`, `withCardFields` e `withCardMoved`, em `board-setup.ts`), e `board.cardTitles(...)`, `board.cardByTitle(...)` ou `savedCard` com `expect.poll` para esperar o comando do painel. Os registros do fake não mudam no lugar: cada comando grava a versão nova. Gravar um card direto (`board.saveCard({ ...card, revision: card.revision + 1 })`), com a tela aberta, é a mudança de outra pessoa: a próxima edição do painel sobre ele recebe o `412`.
- **`panelApiRelay`** (`src/support/panel-api-relay.ts`): leva só `/panel-api/process-definitions*` ao mock de [`apps/frontend/backoffice-mock`](../backoffice-mock/README.md), no mesmo caminho sem o prefixo, com método, corpo e cabeçalhos (`If-Match`) na ida e a resposta inteira (`ETag`, `Location`) na volta. O mock ignora o `Bearer`, então o repasse não manda token.
- **OBRIGATÓRIO**: o mock precisa estar no ar antes do e2e (`pnpm nx run backoffice-mock:up`). O `globalSetup` falha antes do primeiro teste, com a instrução, quando ele não responde.
- O `webServer` passa `NEXT_PUBLIC_PANEL_API=on` ao painel, sem endereço. Não tire o `env` do `playwright.config.mts`: sem ele, o Nx volta a subir o `backoffice:dev` como dependência do `e2e`, sem a variável. Um servidor já aberto na porta 3000 é reaproveitado e precisa ter sido iniciado com ela.
- O estado do mock é um só: os testes rodam com `workers: 1`. Não aumente.
- Spec que depende das definições de processo importa o `test` de `src/support/mock-test.ts`, que devolve o mock à base do e2e antes de cada teste (`src/support/baseline`: o `process-1` mínimo, e não os dados de demonstração do mock). Semeie com `mock.seedDefinition`, e não pelo `localStorage`, que só serve ao que é do navegador (tema, preferências). Falha e lentidão: `mockScenario.start(...)`, que mexe só nas chamadas a `/panel-api/*`, no mock e no `board` simulado (`error` dá 500 e `unavailable`, 502 `board_unavailable`).
- O apoio de `src/support/` não importa código do painel (a regra de fronteiras do Nx não deixa um projeto importar outro por caminho relativo): o fake fala o formato do contrato do `board`, e os tipos de `mock-documents.ts` espelham os campos obrigatórios do contrato do mock (`apps/frontend/backoffice-mock/openapi.yaml`).
- Não rode `reset`, `down` nem o e2e contra um mock que outra pessoa ou outro agente esteja usando: os três apagam os dados dele.
