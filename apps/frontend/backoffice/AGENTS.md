# backoffice: instruções para agentes

Painel administrativo em Next.js 16 (App Router) com CoreUI React 5 ([ADR 0003](../../../docs/adr/0003-coreui-free-no-backoffice-nextjs.md)). As convenções gerais estão no [`AGENTS.md`](../../../AGENTS.md) da raiz, e as de todo app de frontend no [`AGENTS.md`](../AGENTS.md) de `apps/frontend`; não se repetem aqui. Estrutura e extensão do painel: [`README.md`](./README.md). O bloco no fim deste arquivo é escrito pelo `next dev`: não edite entre os marcadores.

## Next.js 16

- **OBRIGATÓRIO**: esta versão do Next.js difere do que modelos conhecem. Antes de escrever código, leia o guia relevante em `node_modules/next/dist/docs/` e siga a rule `nextjs-16` (`.agents/rules/nextjs-16.md`), que lista o que o modelo costuma escrever errado. Na dúvida, Context7 `/vercel/next.js/v16.4.5`.
- **OBRIGATÓRIO**: o servidor do painel roda **sempre na porta 3000**, em qualquer situação: desenvolvimento, conferência de resultado, teste no navegador, MCP `next-devtools` e e2e (o `webServer` do `apps/frontend/backoffice-e2e` espera a 3000). Suba com `pnpm nx dev backoffice`, que já usa a 3000; nunca passe `--port` com outro valor nem suba uma segunda instância noutra porta, por motivo nenhum. Se a 3000 estiver ocupada, descubra o processo que a ocupa e pergunte ao usuário antes de agir.
- MCP `next-devtools` (`.mcp.json` da raiz, versão fixa): só funciona com `pnpm nx dev backoffice` rodando. Tools: `nextjs_index` (descobre o servidor de desenvolvimento), `nextjs_call` (chama as tools dele: `get_errors`, `get_logs`, `get_routes`, `get_page_metadata` e outras), `nextjs_docs` (aponta os docs da versão instalada) e `browser_eval` (aponta a CLI `agent-browser`).
- `allowedDevOrigins` em `next.config.js` existe por causa do e2e local; leia o [ADR 0006](../../../docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md) antes de mudar.

## Código

- Alias `@/` aponta para `src`.
- Imports no modo `bundler`: relativo **sem** sufixo, `import type` ou `type` inline. `interface` nos contratos, `function` nos componentes.
- Texto de interface em PT-BR e acessível: rótulos, `aria-*` e papéis corretos.
- Caixa de marcação: use o `CheckField` (`src/shared/ui/check-field.tsx`), e não o `CFormCheck` do CoreUI, que recria o `<input>` a cada renderização e tira o foco de quem usa o teclado.
- **OBRIGATÓRIO**: **nenhum segredo em `NEXT_PUBLIC_*`.** Essas variáveis entram no bundle do navegador no build. Segredos ficam no servidor.
- Configuração pública passa por `src/core/config/app-config.ts`; não leia `process.env` espalhado pelo código.

## API do painel

- `NEXT_PUBLIC_PANEL_API=on` (`appConfig.panelApiEnabled`) liga a API; vazia, desliga, e outro valor falha o build. Ela não leva endereço: o cliente chama a própria origem, em `/panel-api/*`, e o `backoffice-bff` repassa à API com o token de quem está logado (no ambiente local, pelo rewrite do `next.config.js`, com `BFF_URL`; [ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)).
- **O quadro só existe com a API**: ele lê e grava pelo serviço `board`, no workspace ativo, e não guarda nada do quadro no `localStorage`, só as preferências de tela ([ADR 0028](../../../docs/adr/0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)). Com a flag desligada, `/quadro` e as telas que leem quadros (a lista de execuções, as tarefas e o editor de processos, ao ler os quadros) mostram "Os quadros precisam da API do painel, que está desligada neste ambiente.". As definições de processo ainda têm os dois modos, que **precisam continuar funcionando** até saírem: a porta delas tem o adaptador do navegador e o da API.
- As telas pedem a API por `usePanelApi()` (`src/shared/api/panel-api-context.tsx`), que devolve `null` com a flag desligada; em teste, troque por `<PanelApiProvider>`. Não chame `fetch` fora de `src/shared/api`.
- Falha de rede, de servidor, sessão vencida (401, com a mensagem "Sua sessão expirou. Entre de novo para continuar.") e conflito de revisão (412) chegam como **valor** (`ApiResult`), com a mensagem pronta para a tela.
- O contrato do quadro é o OpenAPI do serviço `board` (`apps/backend/board/openapi/openapi.yaml`), e o das definições de processo é o `openapi.yaml` de [`apps/frontend/backoffice-mock`](../backoffice-mock/AGENTS.md); mudança de formato começa pelo contrato. Localmente, as definições vêm do mock, por trás do BFF, e o e2e simula o `board` no navegador, conferido contra o contrato dele ([guia](../../../docs/guides/backoffice-api.md), [ADR 0018](../../../docs/adr/0018-contrato-openapi-e-mock-da-api-do-backoffice.md)).

## Estrutura

```text
src/
  app/                       rotas do App Router; (painel)/ é o grupo do shell
  layout/                    shell, nav.ts e routes.ts
  shared/ui, shared/hooks    componentes e hooks reutilizáveis
  shared/api                 cliente HTTP da API do painel, tipos do contrato e `usePanelApi`
  shared/process             roteiro, execução, motor e catálogo de processos, sem React Flow
  core/                      configuração pública e sessão
  proxy.ts                   barreira de login no servidor (o `proxy` do Next 16)
```

- Página nova mexe em três lugares: `src/app/(painel)/<rota>`, `src/layout/nav.ts` e `src/layout/routes.ts` ([guia](../../../docs/guides/backoffice-nova-pagina.md)).
- O menu é hierárquico: a rota filha de outra entra em `nav.ts` como filho do grupo do pai, e não como link solto. Se o pai ainda é um link, ele vira o grupo, e a rota dele passa a ser o primeiro filho.
- A dependência aponta para dentro: `app` depende de `layout` e `shared`, que não dependem de `app`.
- `quadro` e `processos` não se importam, em nenhum sentido, e o React Flow (`@xyflow/react`) só entra em `src/app/(painel)/processos`. O que os dois dividem mora em `src/shared/process`. O diagrama da execução de um card mora em `/processos/execucao` por causa disso (ADRs [0016](../../../docs/adr/0016-react-flow-no-editor-de-processos.md) e [0017](../../../docs/adr/0017-diagrama-da-execucao-em-processos-execucao.md)).
- As expressões (condição de um ramo, valor inicial de um campo, entradas e saídas de um subprocesso) passam pela porta `ExpressionEngine` (`src/shared/process/expression.ts`). A biblioteca do CEL (`@bufbuild/cel`) só entra em `src/shared/process/cel-expressions.ts`, e as regras do dialeto estão no [ADR 0019](../../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md).

## Autorização, sessão e erros

- O menu lateral filtra por permissão, e a `permission` do item vale também para a rota dele: o `SessionGate` leva para `/sem-acesso` quem a abre sem a permissão no workspace ativo (`allowsRoute` em `layout/nav.ts`). As duas coisas são conveniência de interface; autorização de verdade é do servidor.
- Na sessão do BFF, `permissions` são as do **workspace ativo**, escolhido no seletor do cabeçalho (`layout/workspace-switcher.tsx`) e guardado no `localStorage`; se o guardado não está mais na lista, vale o primeiro (`core/session/active-workspace.ts`). `platformAdmin` libera o menu inteiro. Quem não administra a plataforma e não participa de nenhum workspace (`core/session/no-workspace.ts`) vai para `/sem-acesso` em qualquer rota, porque o `SessionGate` confere a cada troca de rota, e fica com o menu lateral vazio. Os itens usam as permissões do catálogo do `access` no formato `<recurso>:<ação>`; hoje só o "Quadro" declara a dele (`boards:read`).
- **OBRIGATÓRIO**: nenhum acesso sem login (rule `login-required` da raiz). A sessão vem sempre do BFF, lida de `GET /auth/session`; não existe sessão fixa nem variável que desligue o login. O painel nunca vê token: quem guarda os cookies `HttpOnly` é o `backoffice-bff`, alcançado pela própria origem (`/auth/*`, `/access/*` e `/panel-api/*`). O e2e simula o BFF no navegador, sem Floci. Entrar, criar conta e recuperar senha são páginas do provedor; o painel só tem a página `/entrar` ([ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)).
- **Barreira no servidor**: `src/proxy.ts` (o `proxy` do Next 16, que substitui o `middleware`) redireciona (307) para `/entrar?returnTo=...` quem chega a uma tela sem cookie de sessão (`bo_access` ou `bo_refresh`, com ou sem o prefixo `__Host-`). Ele confere **só a presença**: quem valida o token é o BFF, e o painel nunca o lê. Ficam fora do `matcher`: `/entrar`, `/auth`, `/access`, `/panel-api`, `/_next/` e `favicon.ico`. **Não cobre** o cookie vencido (fica com o `SessionGate` e o BFF) nem a casca estática servida direto por uma CDN, sem passar pelo Next ([ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)).
- Chamada ao BFF fica em `src/shared/api/session-api.ts`, e os endereços de login em `src/core/session/session-routes.ts`. `BFF_URL` é variável **do servidor** (o rewrite do `next.config.js`), nunca `NEXT_PUBLIC_*`.
- Erro esperado é **valor**: estado de erro na tela (`ErrorState` de `shared/ui/states.tsx`); `error.tsx` só para o inesperado.

## Performance

- **Server Component por padrão**; `'use client'` só na folha que precisa de estado, efeito ou evento. Busca de dado no servidor, em paralelo quando independente.
- Importe ícones e componentes pelo nome (`@coreui/icons`, `@coreui/react`), sem carregar o pacote inteiro; carregamento dinâmico para o que é pesado e raro.
- Nada de lib grande no cliente para resolver o que o servidor resolve.

## Testes

- Vitest com `jsdom` e `@testing-library/react` (`fireEvent`; não há `user-event`), com os globals do Vitest ligados. Exemplo: `src/layout/nav.spec.ts`.
- Teste o comportamento visível ao usuário e consulte por papel e rótulo (`getByRole`), não por classe.
- O projeto não tem target `typecheck`: o `next build` faz a checagem de tipos.

## Assets de IA deste projeto

- Rule `nextjs-16` (`.agents/rules/`), que carrega ao mexer em `src/**` e `next.config.*`.
- As skills de React (`skill-react-best-practices` e `skill-react-component-structure`) são do escopo [`apps/frontend`](../AGENTS.md), porque servem a todo app React; os exemplos delas são deste painel.

<!-- BEGIN:nextjs-agent-rules -->

## This is NOT the Next.js you know

This version has breaking changes — APIs, conventions, and file structure may all differ from your training data. Read the relevant guide in `node_modules/next/dist/docs/` (resolved from this file's directory; in monorepos the `next` package may not be visible from the repo root) before writing any code. Heed deprecation notices.

This block is written and re-added by `next dev` — verify at `node_modules/next/dist/server/lib/generate-agent-files.js`. Removing it from a diff only re-creates the uncommitted change; committing it with your work keeps the tree clean.

<!-- END:nextjs-agent-rules -->
