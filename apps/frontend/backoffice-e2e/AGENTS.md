# backoffice-e2e: instruções para agentes

Testes ponta a ponta do painel (`apps/frontend/backoffice`) com Playwright. As convenções de teste do repositório estão na rule `testing-conventions` da raiz; as do painel, no [`AGENTS.md`](../backoffice/AGENTS.md) dele.

- Os testes ficam em `src/` (exemplo: `src/shell.spec.ts`) e cobrem os fluxos do shell. No CI, o e2e só roda se o projeto foi afetado.
- Chromium por padrão. `E2E_ALL_BROWSERS=1` (ou `pnpm e2e:full`) liga Firefox e WebKit, e a variável entra no hash do Nx.
- O `webServer` sobe o painel: localmente, o `next dev` direto em `apps/frontend/backoffice`, em `http://127.0.0.1:3000` (por isso o `allowedDevOrigins`, [ADR 0006](../../../docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md)); no CI, `backoffice:start`. Localmente o Nx fica de fora porque o `nx run` abre o painel num grupo de processos próprio, que o Playwright não encerra, e a porta 3000 ficava ocupada depois da rodada.
- Rode pelo Nx: `pnpm nx e2e backoffice-e2e`.

## Sessão

O painel não abre sem login (rule `login-required` da raiz), e o e2e não sobe o BFF nem o Floci.

- **OBRIGATÓRIO**: todo spec importa o `test` de `src/support/session-test.ts` ou de `src/support/mock-test.ts` (que estende o primeiro), nunca o do `@playwright/test`. A fixture automática responde `/auth/session` no navegador com a pessoa de `SIGNED_IN_ADMIN`, que administra a plataforma.
- Outra pessoa, ou ninguém logado: `signIn(corpo)` ou `signIn(null)` antes do `goto`. As rotas `/access/*` do BFF que uma tela usa são simuladas no próprio spec, com `page.route`.
- O `proxy.ts` do painel redireciona para `/entrar`, já no servidor, quem chega sem cookie de sessão. Por isso o `signIn` grava o cookie de mentira `bo_refresh=e2e` (o painel só confere a presença), e `signIn(null)` o apaga e responde 401 a `/auth/session`. A barreira tem teste próprio: `src/sign-in-required.spec.ts`.

## API e mock

O painel do e2e lê e grava na API pelo caminho `/panel-api/*`, servida pelo mock de [`apps/frontend/backoffice-mock`](../backoffice-mock/README.md) ([guia](../../../docs/guides/backoffice-api.md), com exemplo de spec).

- O e2e não sobe o BFF: a fixture automática `panelApiRelay` (`src/support/panel-api-relay.ts`) faz o papel dele no navegador. Ela captura `/panel-api/*` com `page.route` e leva a chamada ao mock, no mesmo caminho sem o prefixo, com método, corpo e cabeçalhos (`If-Match`) na ida e a resposta inteira (`ETag`, `Location`) na volta. O mock ignora o `Bearer`, então o repasse não manda token.
- **OBRIGATÓRIO**: o mock precisa estar no ar antes do e2e (`pnpm nx run backoffice-mock:up`). O `globalSetup` falha antes do primeiro teste, com a instrução, quando ele não responde.
- O `webServer` passa `NEXT_PUBLIC_PANEL_API=on` ao painel, sem endereço. Não tire o `env` do `playwright.config.mts`: sem ele, o Nx volta a subir o `backoffice:dev` como dependência do `e2e`, sem a variável. Um servidor já aberto na porta 3000 é reaproveitado e precisa ter sido iniciado com ela.
- O estado do mock é um só: os testes rodam com `workers: 1`. Não aumente.
- Spec que depende dos dados da API importa o `test` de `src/support/mock-test.ts`, que devolve o mock à base do e2e antes de cada teste (`src/support/baseline`: o `board-1` e o `process-1` mínimos, e não os dados de demonstração do mock). Semeie com `mock.seedBoard` e `mock.seedDefinition`, e não pelo `localStorage`, que agora só serve ao que é do navegador (tema, preferências). Falha e lentidão: `mockScenario.start(...)`, que mexe só nas chamadas a `/panel-api/*`.
- O apoio de `src/support/` não importa código do painel: os tipos de `mock-documents.ts` espelham os campos obrigatórios do contrato (`apps/frontend/backoffice-mock/openapi.yaml`), e os demais passam como campo livre.
- Não rode `reset`, `down` nem o e2e contra um mock que outra pessoa ou outro agente esteja usando: os três apagam os dados dele.
