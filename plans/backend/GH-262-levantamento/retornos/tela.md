# Retorno do agente `tela`: entrar, senha nova e recuperar a senha

## Bloqueio do `isSignInPage`: resolvido

Autorizado pelo `team-lead`: `shared/hooks/use-bff-session.ts` passa a reconhecer `/entrar` e `/entrar/...` (com os casos no spec dele, inclusive `/entrarx`, que não conta). Não há bloqueio aberto.

## Segunda rodada (o que mudou)

- `isSignInPage` e o spec dele.
- Falha de troca com a senha talvez já valendo (nova senha e definir senha da recuperação): 502 e qualquer falha do servidor, rede, prazo ou sucesso ilegível mostram "Não sabemos se a senha foi trocada. Tente entrar com a senha nova e, se não der, recomece.", com "Ir para o login". Recusa `4xx` mantém o texto do `code`. Testado com 502 e rede nas duas telas. `/entrar` e o pedido do código seguem com o texto genérico.
- `password_step_expired` cobre os dois casos.
- `otherSessionsEnded: false`: diz que não houve confirmação e pede para avisar quem administra.
- Regra da senha igual à do servidor: tamanho em code points, letras e número só ASCII, lista de símbolos com o espaço, e o item "Sem espaço no começo nem no fim" só quando há espaço na ponta (`password-rule.spec.ts`).
- Código com espaço ("123 456") é aceito; a simulação do e2e também o limpa.
- Frase do convite no passo do código, igual para todos.
- `navigation.spec.ts`.
- `sign-in-errors.spec.ts`: lê o `AuthErrorCode` do OpenAPI do BFF e falha se um código não tiver texto. `password_rule_not_met` usa a mensagem do servidor.
- `backoffice-e2e/package.json`: `backoffice-bff` em `implicitDependencies`, para o contrato afetar o e2e.

**Fora da minha lista, a decidir:** o `test` do `backoffice` não tem o `openapi.yaml` do BFF como entrada. Numa mudança só do contrato, o `affected` ou o cache do Nx não repetem o `sign-in-errors.spec.ts`. A correção é em `apps/frontend/backoffice/package.json` (`implicitDependencies` ou `inputs`).

**`servers: [{ url: / }]` por caminho:** o motor do e2e aceita. Ele casa pelo caminho e ignora os `servers`; as rotas de `/auth/...` entram com `prefix: ''`. Conferido carregando o `openapi-contract.ts` com o contrato atual (por `jiti`, fora do Playwright): as cinco rotas casam, os corpos validam, um `code` fora da lista é recusado, e `/v1/client-events` e `/v1/realtime/stream` continuam casando.

## Critérios de aceite (parte do painel)

Prova "unidade" é Vitest executado e verde; "e2e" é spec **escrito e não executado**.

| Issue | Critério                                                                                                   | Situação                                | Prova                                                          |
| ----- | ---------------------------------------------------------------------------------------------------------- | --------------------------------------- | -------------------------------------------------------------- |
| #263  | `admin` e e-mail entram e chegam ao `returnTo`, só no painel                                               | tela pronta; Floci não conferido        | unidade (`sign-in-card.spec`), e2e                             |
| #263  | Usuário inexistente e senha errada com a mesma mensagem                                                    | pronto (um só `code`)                   | unidade, e2e                                                   |
| #263  | Conta desativada, excesso de tentativas e provedor fora com mensagem própria                               | pronto                                  | unidade                                                        |
| #263  | Sessão da tela nova renova, sai e vale no `access`; outra origem recusada; log e medida                    | BFF, fora do meu escopo                 | nenhuma                                                        |
| #263  | Senha não aparece em endereço (nem relato do navegador, armazenamento, console)                            | pronto no painel                        | unidade, e2e                                                   |
| #263  | Teclado, leitor de tela, e2e da entrada e dos erros                                                        | pronto no código                        | unidade (foco e rótulos), e2e; leitor de tela real não testado |
| #263  | Login antigo volta por configuração                                                                        | `mode: provider` mantém o link          | unidade, e2e                                                   |
| #264  | Recuperar do começo ao fim e entrar com a nova                                                             | tela pronta; Floci não conferido        | unidade, e2e                                                   |
| #264  | Mesma resposta para conta existente e inexistente                                                          | pronto na tela                          | unidade                                                        |
| #264  | Código errado, vencido, senha fora da regra e excesso com mensagem própria; o digitado fica, menos a senha | pronto                                  | unidade                                                        |
| #264  | Regra lida da fonte do provedor                                                                            | pronto (`GET /auth/sign-in`)            | unidade                                                        |
| #264  | Perfil leva ao fluxo                                                                                       | pronto                                  | unidade, e2e                                                   |
| #264  | Senha e código fora de endereço e relato                                                                   | pronto no painel                        | unidade                                                        |
| #264  | E-mail em português, guia do `/_aws/ses`, log e medida                                                     | fora da minha lista                     | nenhuma                                                        |
| #265  | Temporária leva a definir a nova e entra                                                                   | tela pronta; Floci não conferido        | unidade, e2e                                                   |
| #265  | Temporária vencida e passo vencido dizem o que fazer                                                       | pronto                                  | unidade, e2e (passo)                                           |
| #265  | Senha fora da regra mostra o motivo e mantém a tela                                                        | pronto                                  | unidade                                                        |
| #265  | Nenhuma tela abre antes da troca                                                                           | pronto (sem cookie, o `proxy.ts` barra) | e2e                                                            |
| #265  | Senhas fora de endereço e relato                                                                           | pronto no painel                        | unidade                                                        |
| #265  | Retirada do comando manual do guia (`docs/`), log                                                          | fora da minha lista                     | nenhuma                                                        |

## Arquivos

- `apps/frontend/backoffice`: `src/app/entrar/**` (inclui `nova-senha/` e `recuperar-senha/`, specs e `sign-in-test-kit.ts`), `src/shared/api/sign-in-{api,contract,errors}.ts`, `src/core/session/session-routes.ts`, `src/shared/hooks/use-bff-session{.ts,.spec.tsx}`, `src/app/(painel)/perfil/profile-screen{,.spec}.tsx`, `AGENTS.md`, `README.md`.
- `apps/frontend/backoffice-e2e`: `src/sign-in-panel.spec.ts`, `src/support/auth-service/fake-auth-service.ts`, `src/support/session-test.ts` (fixture `auth`), `src/support/openapi-service.ts` (gancho `settle`), `src/sign-in-required.spec.ts`, `src/access-profile.spec.ts`, `AGENTS.md`.

A leitura do `appConfig` segue num ponto só de `sign-in-card.tsx` (`SignInFrame`, usado pelas três telas).

## Specs que mudaram

- `sign-in-card.spec.tsx`: a tela agora lê as opções e, no modo `panel`, é um formulário; os casos antigos passaram para o modo `provider`, e as mensagens de `?erro=` continuam.
- `page.spec.tsx`: o link "Entrar" não existe antes da leitura das opções; confere o título da tela.
- `profile-screen.spec.tsx` e `access-profile.spec.ts`: o link da senha agora é "Trocar a senha", para a tela do painel.
- `access-admin.spec.ts` e `sign-in-required.spec.ts`: "Entrar" passou de link a botão (o modo padrão da simulação é `panel`).

## Decisões

1. **Onde ficam cliente e erros.** Opções: `shared/api` (padrão do painel) ou dentro de `app/entrar`. Escolhida: `shared/api`, porque o `AGENTS.md` do painel não deixa chamar `fetch` fora dele.
2. **Navegação depois de entrar e para a senha nova.** Opções: roteador do Next; carga completa. Escolhida: carga completa para os dois, pelo pedido (entrar) e para haver um mecanismo só, com `navigate` injetável como no `BffSessionProvider`.
3. **Conta e código entre os passos.** Opções: query; estado do componente. Escolhida: estado, para não irem ao endereço. Recarregar a tela volta ao primeiro passo.
4. **Conferência no navegador antes de enviar.** Opções: só o servidor; também a tela. Escolhida: também a tela (regra e repetição), porque o contrato já dá a regra; o servidor continua decidindo.
5. **Modo `provider` na senha nova.** Opções: redirecionar; dizer onde a senha é cuidada. Escolhida: o mesmo aviso com link da recuperação, porque os `POST` dão 404 nesse modo.
6. **Símbolos da regra.** Opções: qualquer não alfanumérico; a lista do Cognito. Escolhida: a lista do Cognito (a conferir com o BFF real no Floci).
7. **Modo padrão da simulação do e2e.** Opções: `provider` (specs antigos sem mudança) ou `panel`. Escolhida: `panel`, o caminho novo.
8. **Cookie de sessão na simulação.** Opções: `Set-Cookie` no `route.fulfill`; gancho no motor que grava o cookie antes de entregar. Escolhida: gancho `settle`, porque usa o mesmo caminho do `signIn` da fixture.

9. **Contrato mudou durante o trabalho** (commit `be026f902`): `POST /auth/password-reset` passou a responder `200 { otherSessionsEnded }`. Opções: ignorar o campo; avisar quando for `false`. Escolhida: avisar que não houve confirmação e pedir para falar com quem administra (texto definido pelo `team-lead`).
10. **Texto de erro sem `code` conhecido.** Opções: mensagem fixa pelo tipo; `error.message`. Escolhida: `error.message`, que leva o código de suporte como nas outras telas.

11. **Quando a troca pode ter valido.** Opções: só 502 e falta de resposta; também os demais `5xx` e o sucesso ilegível. Escolhida: também, porque só o `4xx` garante que a senha não trocou.
12. **Teste da lista de códigos.** Opções: unidade no painel, lendo o OpenAPI; e2e. Escolhida: unidade, que roda na máquina e sem navegador.

## Validação

- Vitest (`src/app/entrar`, `perfil`, `core/session`, `sign-in-errors`, `use-bff-session`): 13 arquivos, 156 testes passando.
- Cobertura do código novo e do hook: 98,2% de linhas e 94,7% de ramos.
- `typecheck` do `backoffice` e do `backoffice-e2e`, Biome nas pastas alteradas e `check-instructions`: passaram.

## O que não foi testado

- E2E (os specs foram escritos, nunca executados), build e a suíte inteira.
- Nada contra o BFF real nem no Floci; temas claro e escuro e contraste não foram vistos no navegador.

## Contrato

Conferido contra o contrato atual da worktree: os `code` do `AuthErrorCode` têm texto no painel (`password_rule_not_met` usa a mensagem do servidor). Nada faltou.
