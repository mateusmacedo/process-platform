# apps/frontend: instruções para agentes

Apps de frontend, todos no mesmo nível ([ADR 0026](../../docs/adr/0026-apps-agrupados-em-backend-e-frontend.md)): o painel `backoffice` (Next.js 16 com CoreUI), o e2e dele `backoffice-e2e` (Playwright) e o contrato e o mock da API do painel `backoffice-mock` (OpenAPI e Mockoon). Um app mobile está previsto e ainda não existe. Este arquivo vale para todo app daqui; o que é só de um app fica no `AGENTS.md` dele. As convenções gerais estão no [`AGENTS.md`](../../AGENTS.md) da raiz e não se repetem aqui.

## Assets de IA deste escopo

- Skills (`.agents/skills/`): `skill-react-best-practices` (decisões de React 19, Server ou Client Component, formulários e testes) e `skill-react-component-structure` (onde colocar e como nomear componentes, hooks e páginas). Servem a todo app React; hoje os exemplos delas são do painel.
- A rule `nextjs-16` é só do painel e fica no escopo dele.

## App novo

- Nasce de um gerador do Nx em `apps/frontend/<nome>` (skill `nx-generate`), com o próprio `AGENTS.md` e `CLAUDE.md` e a linha no índice de escopos do `AGENTS.md` da raiz.
- O que uma pessoa opera chega à plataforma pela tela, e a tela fala com os serviços só pelo BFF: rules `frontend-delivery` e `login-required` da raiz.
- Caminho relativo até a raiz do repositório tem um nível a mais que em `apps/<nome>` (`../../../tsconfig.base.json`).
