# Retorno do agente `retirada-painel`

O painel e o e2e não têm mais o caminho pela página do provedor. Nada foi commitado.

## O que mudou por arquivo

### `apps/frontend/backoffice`

- `src/app/entrar/provider-password-note.tsx`: excluído (lixeira).
- `src/app/entrar/sign-in-card.tsx`: saíram o link para o provedor (`ProviderSignInLink`), os textos de `?erro=` e a leitura de `GET /auth/sign-in`. O formulário aparece direto. A linha do nome do painel não mudou.
- `src/app/entrar/page.tsx`: o comentário cita só `returnTo`.
- `src/app/entrar/sign-in-options.tsx`: o comentário diz que lê a regra da senha.
- `nova-senha/new-password-card.tsx` e `recuperar-senha/recover-password-card.tsx`: sem o desvio por `mode`.
- `src/shared/api/sign-in-contract.ts`: saíram `SignInMode` e `mode`; a leitura exige só `passwordRule`.
- `src/shared/api/session-api.ts`: `end()` passou a `Promise<void>`; saiu `logoutUrlOf`.
- `src/shared/hooks/use-bff-session.ts`: sair vai para `/entrar` depois da resposta, boa ou não; `signIn` ("Entrar de novo") vai para `signInPageUrl`.
- `src/core/session/session-routes.ts`: saíram `SIGN_IN_ROUTE` e `signInRouteUrl`.
- `src/app/bff-session-provider.tsx`: comentário da navegação completa reescrito.
- Testes: `sign-in-card.spec`, `new-password-card.spec`, `recover-password-card.spec`, `session-routes.spec`, `session-api.spec`, `use-bff-session.spec`, `bff-session-provider.spec`, `proxy.spec` e `sign-in-test-kit.ts` (`PANEL_OPTIONS` virou `SIGN_IN_OPTIONS`).
- `src/shared/api/sign-in-errors.ts`: saiu o texto do `not_found`.
- `README.md` e `AGENTS.md`: estado final (no README, o "Sair" revoga o token no provedor e leva a `/entrar`).

### `apps/frontend/backoffice-e2e`

- `src/sign-in-panel.spec.ts`: saíram os dois casos do modo `provider`; entrou o teste de sair.
- `src/support/auth-service/fake-auth-service.ts`: sem `mode`.
- `src/support/session-test.ts`: a fixture `session` responde `POST /auth/logout` com `204` e encerra a sessão.
- `src/support/user-menu.ts`: `openUserMenuItem` acha também item que é botão ("Sair"). Outros specs usam a mesma função.
- `AGENTS.md`: estado final.

## Decisões

| Questão                                                  | Opções                                               | Escolhida                                        | Porquê                                                                                                                                                                                          |
| -------------------------------------------------------- | ---------------------------------------------------- | ------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Leitura de `GET /auth/sign-in` em `/entrar`              | manter a espera; formulário direto                   | formulário direto                                | sem `mode`, a tela não usa nada da resposta (pedido, item 3); `nova-senha` e `recuperar-senha` continuam lendo a regra                                                                          |
| `signIn` da sessão, que ia para `/auth/login`            | apontar para `/entrar`; retirar `signIn`             | `signInPageUrl`, com o caminho de volta          | a rota deixa de existir e `default-layout.tsx` usa o `signIn` no "Entrar de novo"                                                                                                               |
| Retorno de `end()`                                       | `Promise<boolean>`; `Promise<void>`                  | `void`                                           | o destino é `/entrar` nos dois casos, como hoje quando o BFF não responde                                                                                                                       |
| Nomes `SignInOptions` e `SignInOptionsGate`              | renomear para regra da senha; manter                 | manter                                           | menor mudança; o nome segue o schema do OpenAPI                                                                                                                                                 |
| Testes "lê de novo" e "opções fora do formato"           | apagar com o caso do provedor; mover                 | movidos para `recover-password-card.spec`        | o gate continua existindo                                                                                                                                                                       |
| Texto `not_found` ("A forma de entrar mudou...")         | retirar; manter                                      | retirado, com o caso dele no `sign-in-card.spec` | o `not_found` saiu do enum `AuthErrorCode` durante o trabalho, e nenhuma rota de entrar responde mais `404`; conferido no contrato e confirmado depois pelo `retirada-bff` e por quem orquestra |
| Falso do sair no e2e                                     | pelo motor do OpenAPI; `page.route` simples          | `page.route` na fixture `session`                | o OpenAPI do BFF declara que `/auth/session` e `/auth/logout` ficam fora dele                                                                                                                   |
| Teste da navegação padrão do provider                    | endereço de sair `#saiu`; `reload` com `currentPath` | `reload`                                         | sair não recebe mais endereço, e o jsdom só navega por hash                                                                                                                                     |
| Exemplos `/auth/callback` e `?erro=` em testes que ficam | manter; trocar o exemplo                             | `/auth/logout` e `?returnTo=`                    | a rota e o parâmetro saíram; a asserção é a mesma                                                                                                                                               |

## Validação

- Vitest (`src/app/entrar src/shared/api src/shared/hooks src/core/session src/app/bff-session-provider.spec.tsx src/proxy.spec.ts`): 119 arquivos e 1445 testes passaram.
- Depois de retirar o `not_found` (`src/app/entrar src/shared/api/sign-in src/shared/api/session-api`): 8 arquivos e 111 testes passaram.
- `biome check` em `backoffice/src` e `backoffice-e2e`: sem problemas.
- `git grep` dos símbolos retirados em `apps/frontend`: nada.

## Não testado

- `typecheck` do painel e do e2e.
- E2E, inclusive o teste novo de sair e a mudança em `openUserMenuItem`.
- O restante da suíte do painel.
- A tela no navegador, contra o BFF real.

## Fora da minha lista

- `.agents/rules/login-required.md`: ainda cita `SIGN_IN_MODE` e a página do provedor.
