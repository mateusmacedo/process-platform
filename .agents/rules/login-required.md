# Nenhum acesso sem login

Definição do mantenedor (30/11/2026): ninguém usa o painel sem entrar. Não existe sessão fixa, modo de demonstração nem variável que desligue o login.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: toda tela do painel exige uma sessão real, lida do `backoffice-bff` (`GET /auth/session`). Quem chega sem sessão vai para `/entrar`.
- **OBRIGATÓRIO**: o painel fala com os serviços **só pelo BFF**, pela própria origem: painel -> BFF -> serviço. O navegador nunca chama um serviço de domínio direto nem guarda token.
- **PROIBIDO**: sessão fixa, usuário padrão, "modo sem login" por variável de ambiente ou atalho que pule o `/entrar`, inclusive para desenvolvimento local.
- A conta de administração que o `pnpm nx dev backoffice` cria no Floci (definição do mantenedor, 28/12/2026) não é usuário padrão neste sentido: ela é uma pessoa do provedor e entra pelo `/entrar`, com senha, como as outras. Ela só existe no env `local`.
- O `SIGN_IN_MODE` do BFF escolhe **por onde** se entra (`panel`, a tela do painel, ou `provider`, a página do provedor), e nunca se é preciso entrar ([ADR 0021](../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)).
- **MOTIVO**: com a sessão fixa como padrão, o painel abria para qualquer um, e o caminho com login era o que ficava sem uso e sem teste.

## Testes

- Teste unitário passa a sessão no `SessionProvider` (`value`) ou simula o BFF com `fetch` falso.
- O e2e simula o BFF **no navegador** (`page.route` de `/auth/*` e das rotas do BFF que a tela usa), pela fixture de `apps/frontend/backoffice-e2e/src/support`. A sessão padrão tem `user.personId` e as permissões do quadro, de processo, de execução (`executions:read`, `executions:start`, `executions:manage`) e de tarefa (`tasks:read`, `tasks:complete`, `tasks:assign`) no workspace ativo; quem entra sem a permissão de uma rota tem teste próprio, e a segunda pessoa, sem `tasks:assign` e sem papel, é `SIGNED_IN_OTHER_PERSON`. O CI continua sem Floci.
- As rotas dos serviços `board`, `process`, `run` e `task` (`/panel-api/v1/workspaces/{workspaceId}/...`) são simuladas em memória, um estado por teste, e cada pedido e cada resposta são conferidos contra o OpenAPI do serviço dono (o teste falha se não baterem); o dono de cada chamada sai do método e do caminho, como no BFF. A barreira do servidor é o `proxy.ts` do painel, que manda para `/entrar` quem chega sem cookie de sessão.
