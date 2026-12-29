# backoffice: instruções para agentes

Painel administrativo em Next.js 16 (App Router) com CoreUI React 5 ([ADR 0003](../../../docs/adr/0003-coreui-free-no-backoffice-nextjs.md)). As convenções gerais estão no [`AGENTS.md`](../../../AGENTS.md) da raiz, e as de todo app de frontend no [`AGENTS.md`](../AGENTS.md) de `apps/frontend`; não se repetem aqui. Estrutura e extensão do painel: [`README.md`](./README.md). O bloco no fim deste arquivo é escrito pelo `next dev`: não edite entre os marcadores.

## Next.js 16

- **OBRIGATÓRIO**: esta versão do Next.js difere do que modelos conhecem. Antes de escrever código, leia o guia relevante em `node_modules/next/dist/docs/` e siga a rule `nextjs-16` (`.agents/rules/nextjs-16.md`), que lista o que o modelo costuma escrever errado. Na dúvida, Context7 `/vercel/next.js/v16.4.5`.
- **OBRIGATÓRIO**: a origem do painel é **sempre a porta 3000**, em qualquer situação: desenvolvimento, conferência de resultado, teste no navegador, MCP `next-devtools` e e2e (o Playwright local abre o painel do Floci na 3000). O painel roda no Floci, no ECS: a 3000 é a do listener HTTPS do ALB, publicada no host pelo compose, e a origem é `https://localhost:3000` (a 8080 é só a porta interna da tarefa; [ADR 0050](../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). São dois modos no mesmo endereço, um por vez, depois dos deploys das APIs: `pnpm nx dev backoffice`, com hot reload, para escrever tela, e `pnpm nx docker:run backoffice`, o painel compilado, para conferir o que vai para produção. Não existe `next dev` nem servidor do painel no host, e o standalone que o e2e sobe é do CI. O painel compilado pode ter a borda na frente (env `infra-local-edge`, opcional): aí a origem é `https://backoffice.localhost:3000`, o acesso direto responde 403 e o modo de desenvolvimento não sobe. Nunca passe `--port` com outro valor nem suba uma segunda instância noutra porta, por motivo nenhum. Com o Floci no ar, a 3000 já é dele por desenho; se for outro processo que a ocupa, descubra qual e pergunte ao usuário antes de agir.
- MCP `next-devtools` (`.mcp.json` da raiz, versão fixa): precisa alcançar o servidor de desenvolvimento do painel; com o painel no Floci, isso é `https://localhost:3000`, com certificado autoassinado, e essa combinação ainda não foi conferida. Tools: `nextjs_index` (descobre o servidor de desenvolvimento), `nextjs_call` (chama as tools dele: `get_errors`, `get_logs`, `get_routes`, `get_page_metadata` e outras), `nextjs_docs` (aponta os docs da versão instalada) e `browser_eval` (aponta a CLI `agent-browser`).
- `allowedDevOrigins` em `next.config.js` mantém o `127.0.0.1`, que o e2e local não usa mais (ele abre o painel do Floci em `backoffice.localhost`, que o Next aceita como todo `*.localhost`); leia o [ADR 0006](../../../docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md) antes de mudar.

## Código

- Alias `@/` aponta para `src`.
- Imports no modo `bundler`: relativo **sem** sufixo, `import type` ou `type` inline. `interface` nos contratos, `function` nos componentes.
- Texto de interface em PT-BR e acessível: rótulos, `aria-*` e papéis corretos.
- Caixa de marcação: use o `CheckField` (`src/shared/ui/check-field.tsx`), e não o `CFormCheck` do CoreUI, que recria o `<input>` a cada renderização e tira o foco de quem usa o teclado.
- **OBRIGATÓRIO**: **nenhum segredo na configuração pública.** Tudo o que está em `AppConfig` chega ao navegador. Segredos ficam no servidor.
- **OBRIGATÓRIO**: **nenhuma variável `NEXT_PUBLIC_*`.** O Next grava o valor dela no JavaScript do build, e a imagem do painel é uma só para todos os ambientes.
- A configuração pública é lida pelo servidor na partida, em `src/core/config/app-config.ts`, e chega aos componentes por `useAppConfig()` (`app-config-context.tsx`), que suspende: quem a usa fica dentro de um `<Suspense>` próprio e pequeno. Em teste, `<FakeAppConfigProvider>` (`app-config-fake.tsx`). Ambiente inválido impede a partida (`instrumentation-node.ts`). Não leia `process.env` espalhado pelo código.
- O log do servidor sai em JSON por `src/core/log`, sempre com a versão que atendeu: uma linha por pedido (`request-log.ts`), o erro de um pedido pelo `onRequestError` e o que o Next escreve no `console`, uma linha por erro e sem o texto dele. O caminho só entra no log quando é uma rota do painel, que são só palavras e hífens; rota nova com parte dinâmica muda o `routeOf`. Não use `console` no código do servidor.

## API do painel

- A API está sempre ligada: não existe variável que a desligue. O cliente chama a própria origem, em `/panel-api/*`, e o `backoffice-bff` repassa à API com o token de quem está logado (no ambiente local, o balanceador leva o caminho direto ao BFF; [ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)).
- **O quadro, os processos, as execuções e as tarefas só existem pela API**: o quadro lê e grava por comandos no serviço `board` (inclusive os vínculos com os processos, o início à mão e a delegação de uma etapa a um card filho); as definições (lista, rascunho por revisão, validação, simulação, comparação e versões), o catálogo das atividades automáticas e as conexões do workspace (o que a atividade de um bloco usa para falar com um sistema externo, [ADR 0044](../../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)) vêm do serviço `process`; as execuções (situação, linha do tempo, os pedidos de cancelar, pausar e retomar e as intervenções, que são as etapas paradas esperando uma pessoa, as execuções filhas dos subprocessos chamados e a compensação, que são as tarefas que desfazem etapas concluídas de um processo cancelado) do `run`; e as tarefas humanas do `task` (a caixa de cada pessoa, assumir, devolver, reatribuir, alterar a prioridade e decidir), todos no workspace ativo; os papéis e os membros do workspace vêm do `access` (`GET /access/workspaces/{id}`, em `shared/process/workspace-directory.tsx`). O diretório do espaço (grupos, cargos, unidades e atributos de membro) vem na mesma leitura (`WorkspaceDetails.groups`, em `shared/api/access-contract.ts`) e é administrado em `/administracao/espacos`, na aba Diretório e na linha de cada membro. **O painel não executa processo**: não há motor nem roteiro compilado no navegador, e a única expressão que ele avalia é a regra de exibição de um campo (`visibleWhen`), para o campo aparecer enquanto a pessoa preenche, com o backend conferindo de novo; a tela mostra o que o `run` e o `task` devolvem, e o editor mostra os problemas que a validação do `process` aponta. O painel não guarda nada disso no `localStorage`, só preferências de tela ([ADR 0028](../../../docs/adr/0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)).
- As telas pedem a API por `usePanelApi()` (`src/shared/api/panel-api-context.tsx`), com uma chave por serviço e recurso (`board`, `cards`, `bindings`, `processes`, `connections`, `runs`, `tasks`); o catálogo de atividades não tem chave própria: é o `listActivityTypes` da chave `processes`, ao lado do catálogo de nós; em teste, troque por `<PanelApiProvider>` com os falsos em memória (`*-api-fake.ts`). Não chame `fetch` fora de `src/shared/api`.
- Falha de rede, de servidor, sessão vencida (401, com a mensagem "Sua sessão expirou. Entre de novo para continuar.") e conflito de revisão (412) chegam como **valor** (`ApiResult`), com a mensagem pronta para a tela. O texto de cada `code` é do painel, por serviço e recurso (`board-errors.ts`, `connection-errors.ts`, `run-errors.ts`, `task-errors.ts`); o `409 card_guarded_column` traz as ações possíveis (`allowedActions`), que o aviso do arraste mostra.
- O contrato de cada serviço é o OpenAPI dele: `apps/backend/board/openapi/openapi.yaml`, `apps/backend/process/openapi/openapi.yaml`, `apps/backend/run/openapi/openapi.yaml` e `apps/backend/task/openapi/openapi.yaml`; mudança de formato começa pelo contrato. O e2e simula no navegador as rotas do BFF que as telas usam, conferidas contra o contrato do serviço dono ([guia](../../../docs/guides/backoffice-api.md)).

## Estrutura

```text
src/
  app/                       rotas do App Router; (painel)/ é o grupo do shell
  layout/                    shell, nav.ts e routes.ts
  shared/ui, shared/hooks    componentes e hooks reutilizáveis
  shared/api                 cliente HTTP da API do painel, tipos do contrato e `usePanelApi`
  shared/process             o que quadro e processos dividem: catálogo, decisão de tarefa, arquivos do formulário, dados do processo, pedidos à execução e tipos do diagrama, sem React Flow
  core/                      configuração pública, sessão e log do servidor
  proxy.ts                   barreira de login no servidor (o `proxy` do Next 16)
```

- Página nova mexe em três lugares: `src/app/(painel)/<rota>`, `src/layout/nav.ts` e `src/layout/routes.ts` ([guia](../../../docs/guides/backoffice-nova-pagina.md)).
- O menu é hierárquico: a rota filha de outra entra em `nav.ts` como filho do grupo do pai, e não como link solto. Se o pai ainda é um link, ele vira o grupo, e a rota dele passa a ser o primeiro filho.
- A dependência aponta para dentro: `app` depende de `layout` e `shared`, que não dependem de `app`.
- `quadro` e `processos` não se importam, em nenhum sentido, e o React Flow (`@xyflow/react`) só entra em `src/app/(painel)/processos`. O que os dois dividem mora em `src/shared/process`. O diagrama da execução de um card mora em `/processos/execucao` por causa disso (ADRs [0016](../../../docs/adr/0016-react-flow-no-editor-de-processos.md) e [0017](../../../docs/adr/0017-diagrama-da-execucao-em-processos-execucao.md)).
- As expressões (condição de um ramo, valor inicial de um campo, entradas e saídas de um subprocesso, entrada de cada campo da atividade de um bloco, valor de uma propriedade de correlação em cada mensagem e, na assinatura de uma chave, nos dados do processo) são texto no editor: quem confere e avalia é o backend (a exceção é a regra de exibição de um campo, que o painel também avalia), e o painel mostra os problemas que a validação do `process` aponta ([ADR 0019](../../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)). As raízes delas (`etapas`, `entrada`, só no valor inicial de um bloco que repete, `repeticao`, só na regra de exibição, `formulario` e, só na correlação, `mensagem`) ficam em `processos/model/expression-roots.ts`.

## Autorização, sessão e erros

- O menu lateral filtra por permissão, e a `permission` do item vale também para a rota dele: o `SessionGate` leva para `/sem-acesso` quem a abre sem a permissão no workspace ativo (`allowsRoute` em `layout/nav.ts`). As duas coisas são conveniência de interface; autorização de verdade é do servidor.
- Na sessão do BFF, `permissions` são as do **workspace ativo**, escolhido no seletor do cabeçalho (`layout/workspace-switcher.tsx`) e guardado no `localStorage`; se o guardado não está mais na lista, vale o primeiro (`core/session/active-workspace.ts`). `platformAdmin` libera o menu inteiro. Quem não administra a plataforma e não participa de nenhum workspace (`core/session/no-workspace.ts`) vai para `/sem-acesso` em qualquer rota, porque o `SessionGate` confere a cada troca de rota, e fica com o menu lateral vazio. Os itens usam as permissões do catálogo do `access` no formato `<recurso>:<ação>`: "Quadro" (`boards:read`), "Editor" (`processes:read`), "Execuções" (`executions:read`), "Minhas tarefas" (`tasks:read`) e "Intervenções" (`executions:read`) e, no grupo "Administração", "Conexões" (`workspace:manage`; a leitura da lista, no serviço `process`, aceita também `processes:read`, que o editor usa para escolher a conexão de um bloco) e "Parceiros" (`workspace:manage`; a leitura, no serviço `process`, aceita também `processes:read`). As ações conferem a delas na tela pelo `sessionAllows` (`core/session/session-permissions.ts`): ver o processo do card (`executions:read`), iniciá-lo à mão (`executions:start`), pausar, retomar, cancelar e resolver uma intervenção (`executions:manage`), assumir, devolver e decidir a tarefa (`tasks:complete`), reatribuí-la e alterar a prioridade dela (`tasks:assign`) e delegar a etapa a um card filho (`boards:update` e `tasks:complete`, e mais responder pela etapa ou ter `tasks:assign`, como o `board` confere ao ler a tarefa com o token da pessoa; regra em `quadro/details/step-task-offers.ts`). Assumir e decidir aparecem também só para quem responde pela tarefa, e quem diz isso é o `task`, no campo `eligible` de cada tarefa: a tela não repete a regra dos candidatos. O que o `eligible` não diz (tarefa livre, prazo, pausa e `tasks:complete`) a tela confere em `shared/process/task-handling.ts`.
- **OBRIGATÓRIO**: nenhum acesso sem login (rule `login-required` da raiz). A sessão vem sempre do BFF, lida de `GET /auth/session`; não existe sessão fixa nem variável que desligue o login. O painel nunca vê token: quem guarda os cookies `HttpOnly` é o `backoffice-bff`, alcançado pela própria origem (`/auth/*`, `/access/*` e `/panel-api/*`). O e2e simula o BFF no navegador, sem usar os serviços do Floci (localmente abre o painel do Floci). Entrar (`/entrar`), trocar a senha temporária (`/entrar/nova-senha`) e recuperar a senha (`/entrar/recuperar-senha`) são telas do painel, sobre as rotas `/auth/sign-in*` e `/auth/password-reset*` do BFF (contrato em `apps/backend/backoffice-bff/openapi/openapi.yaml`). Sair chama `POST /auth/logout` e leva a `/entrar` com carga completa da página. Usuário, senha e código vão só no corpo desses pedidos: nunca no endereço, no armazenamento, no console nem no relato de erro ([ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)).
- **Barreira no servidor**: `src/proxy.ts` (o `proxy` do Next 16, que substitui o `middleware`) redireciona (307) para `/entrar?returnTo=...` quem chega a uma tela sem cookie de sessão (`bo_access` ou `bo_refresh`, com ou sem o prefixo `__Host-`). Ele confere **só a presença**: quem valida o token é o BFF, e o painel nunca o lê. Ficam fora do `matcher`: `/entrar`, `/auth`, `/access`, `/panel-api`, `/health` e `/health/backoffice` (a saúde; o balanceador pede a segunda, que só o painel responde), `/_next/` e `favicon.ico`. **Não cobre** o cookie vencido (fica com o `SessionGate` e o BFF) nem a casca estática servida direto por uma CDN, sem passar pelo Next ([ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)).
- Chamada ao BFF fica em `src/shared/api/session-api.ts` (sessão) e `sign-in-api.ts` (entrar e senha, com o texto de cada `code` em `sign-in-errors.ts`), e os endereços de login em `src/core/session/session-routes.ts`. O painel não sabe o endereço do BFF: quem leva esses caminhos a ele é o balanceador ou a borda, nos dois modos.
- Erro esperado é **valor**: estado de erro na tela (`ErrorState` de `shared/ui/states.tsx`); `error.tsx` só para o inesperado.

## Performance

- **Server Component por padrão**; `'use client'` só na folha que precisa de estado, efeito ou evento. Busca de dado no servidor, em paralelo quando independente.
- Importe ícones e componentes pelo nome (`@coreui/icons`, `@coreui/react`), sem carregar o pacote inteiro; carregamento dinâmico para o que é pesado e raro.
- Nada de lib grande no cliente para resolver o que o servidor resolve.

## Testes

- Vitest com `jsdom` e `@testing-library/react` (`fireEvent`; não há `user-event`), com os globals do Vitest ligados. Exemplo: `src/layout/nav.spec.ts`.
- Teste o comportamento visível ao usuário e consulte por papel e rótulo (`getByRole`), não por classe.
- O target `typecheck` confere os tipos do código e dos testes (`tsconfig.spec.json`), declarado no `package.json`, porque o plugin do Nx não o cria em projeto Next. O `next build` confere só o código.

## Assets de IA deste projeto

- Rule `nextjs-16` (`.agents/rules/`), que carrega ao mexer em `src/**` e `next.config.*`.
- As skills de React (`skill-react-best-practices` e `skill-react-component-structure`) são do escopo [`apps/frontend`](../AGENTS.md), porque servem a todo app React; os exemplos delas são deste painel.

<!-- BEGIN:nextjs-agent-rules -->

## This is NOT the Next.js you know

This version has breaking changes — APIs, conventions, and file structure may all differ from your training data. Read the relevant guide in `node_modules/next/dist/docs/` (resolved from this file's directory; in monorepos the `next` package may not be visible from the repo root) before writing any code. Heed deprecation notices.

This block is written and re-added by `next dev` — verify at `node_modules/next/dist/server/lib/generate-agent-files.js`. Removing it from a diff only re-creates the uncommitted change; committing it with your work keeps the tree clean.

<!-- END:nextjs-agent-rules -->
