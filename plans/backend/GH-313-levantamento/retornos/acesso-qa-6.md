# Retorno do qa: painel e BFF com a chave, os erros do acesso e o último espaço (passo 4)

Pedido: `../pedidos/acesso-qa-6.md`. Testes vermelhos escritos; nenhum arquivo de produção alterado, sem commit, sem container e sem servidor.

## Arquivos

Caminhos a partir da worktree GH-326. Outros arquivos modificados na árvore (por exemplo `openapi.yaml` do `access` e `smoke-local.sh`) não são meus.

### Novos, em `apps/frontend/backoffice/src`

- `app/(painel)/administracao/wire-access-test-kit.ts`
- `app/(painel)/administracao/pessoas/intent-keys.spec.tsx`
- `app/(painel)/administracao/espacos/intent-keys.spec.tsx`
- `shared/api/access-idempotency.spec.ts`
- `shared/api/panel-api-access-errors.spec.ts`
- `shared/hooks/use-intent-key.spec.ts`
- `shared/hooks/use-bff-session-access.spec.tsx`
- `layout/workspace-dialog-recent.spec.tsx`

### Alterados, em `apps/frontend/backoffice/src` (assinatura com a chave)

`administracao/access-test-kit.tsx`; `pessoas/{person-activation,person-create-form,person-actions,people-screen}.spec.tsx`; `espacos/workspaces-screen.spec.tsx`; `espacos/espaco/{workspace-delete,role-delete,directory-panel,workspace-screen,invite-person,member-attributes,workspace-rename}.spec.tsx`; `shared/api/{access-api,access-directory-api,access-api-people,access-api-invitations}.spec.ts`.

### BFF e e2e

- Novo: `apps/backend/backoffice-bff/cmd/backoffice-bff/recent_workspaces_test.go`
- Novo: `apps/frontend/backoffice-e2e/src/workspace-recent.spec.ts`
- Alterados em `apps/frontend/backoffice-e2e/src/support`: `access-service/{fake-access-service,access-handlers,access-world}.ts`, `openapi-service.ts`, `service-types.ts`, `session-test.ts`

## Falha esperada e falha vista

| Teste                                                          | Esperada                                                   | Vista                                                                                            |
| -------------------------------------------------------------- | ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| `access-idempotency.spec.ts`, 18 casos                         | o pedido sai sem a chave ou com a assinatura antiga        | 18 falharam (`expected null to be 'chave-1'`; URL com `[object Object]` nas funções posicionais) |
| `access-idempotency.spec.ts`, cobertura do contrato            | passa hoje e reprova escrita nova sem função no painel     | passou                                                                                           |
| `use-intent-key.spec.ts`, 4 casos                              | o hook não existe                                          | o import de `./use-intent-key` não resolve                                                       |
| `panel-api-access-errors.spec.ts`, 14 casos                    | texto genérico em vez do texto do 503 e da mensagem do 403 | 14 falharam                                                                                      |
| `use-bff-session-access.spec.tsx`, 3 casos                     | abre em `w-1`; o 401 não leva ao `/entrar`                 | 3 falharam                                                                                       |
| `workspace-dialog-recent.spec.tsx`, 2 casos                    | não há `PUT` nem aviso                                     | 2 falharam                                                                                       |
| `pessoas/intent-keys.spec.tsx`, 5 casos                        | o pedido sai sem `Idempotency-Key`                         | 5 falharam                                                                                       |
| `espacos/intent-keys.spec.tsx`, 13 casos                       | idem                                                       | 13 falharam                                                                                      |
| `TestSessionDevolveOsUltimosEspacosQueOAccessInforma`, 2 casos | `/auth/session` sem o campo                                | 2 falharam                                                                                       |
| `TestAccessRoutesRepassamOUltimoEspacoComAChave`               | rota inexistente no BFF                                    | falhou (404, nenhuma chamada)                                                                    |
| `workspace-recent.spec.ts` (e2e)                               | o painel não grava o último espaço                         | **não rodado**                                                                                   |

## Decisões

1. **Assinatura das escritas.** Opções: chave como segundo argumento, ou dentro de um objeto nomeado. Escolhida: objeto com `idempotencyKey` (`createPerson({email,name,idempotencyKey})`, `renameWorkspace({workspaceId,name,idempotencyKey})`, `deleteWorkspace({workspaceId,idempotencyKey})`, `grantPlatformAdmin({personId,idempotencyKey})` e as demais). Por quê: `.agents/rules/typescript.md` (duas ou mais entradas viram objeto) e o `run-api.ts`.
2. **Hook.** `useIntentKey(content): { current(); renew() }`, em `shared/hooks/use-intent-key.ts`. O nome vem do desenho; a forma e o arquivo são minha escolha.
3. **Chave observada na rede.** Opções: conferir os argumentos do falso, ou o cabeçalho enviado. Escolhida: o cabeçalho, com leituras falsas e escritas reais sobre um `fetch` que responde 503.
4. **Specs existentes.** Atualizei as chamadas e expectativas para a assinatura nova, para não ficarem em conflito com os testes novos.
5. **Último espaço na troca.** Testado pelo `WorkspaceDialog`. O texto do aviso de falha fica preso a `/não foi possível guardar .*espaço/i`; a redação é minha, o desenho não a fixa.
6. **401.** Testado pelo hook da sessão, para o `panel-api` e o `access-api`, com destino `/entrar?returnTo=...`.
7. **e2e do `access`.** O pedido dá o apoio ao qa; a seção 7 do `desenho-acesso.md` o dá ao frontend. Segui o pedido.
8. **Recusa sem chave no e2e.** `400 invalid_input`, "O cabeçalho Idempotency-Key é obrigatório", como `KeyedRequests.java:29` e `:69`. O contrato já acusava o cabeçalho ausente; agora o falso também recusa.
9. **Outro navegador no e2e.** Opções: segundo contexto (exigiria reinstalar as rotas), ou limpar `sessionStorage` e `localStorage`. Escolhida: limpar, e a sessão simulada passa a trazer os `recentWorkspaceIds` que o falso gravou.
10. **503 no e2e.** Não criei nada: `access.failOperation({operation, status: 503, code: 'access_unavailable', message})` já faz o pedido.
11. **`-overlay` no `go test`.** `packages/go-tracing/span-attributes.json` é cópia ignorada pelo git e não existe nesta worktree; o `cmd` não compila sem ela. Apontei para `packages/contracts/telemetry/span-attributes.json` por `-overlay`, sem escrever no repositório.

## Depende de outro papel

- **Contrato do `access`:** `PUT /me/recent-workspaces/{workspaceId}` ainda não está no `openapi.yaml`, nem, pelo que vi, na rota do serviço (não conferi o Java). Até lá, o falso do e2e acusa "fora do contrato" e o cenário falha. A chave do handler usa `{workspaceId}`; se o contrato nomear `{id}`, ajusta-se a chave.
- **Ordem no BFF:** `access_directory_test.go:55` compara `accessRoutePatterns` com o contrato. A rota no BFF antes do contrato reprova esse teste.
- **`/me`:** precisa devolver `recentWorkspaceIds`. Se o schema declarar o campo obrigatório, o `viewMe` do falso precisa mandá-lo sempre (hoje só quando há algum).
- **Frontend, manifesto:** `access-idempotency.spec.ts` lê o `openapi.yaml` do `access`. Acrescentar `{workspaceRoot}/apps/backend/access/openapi/openapi.yaml` aos `test.inputs` de `apps/frontend/backoffice/package.json`, senão o cache do Nx não o invalida.
- **Escritas do painel:** as specs de e2e do `access` que já gravam passam a falhar até o painel mandar a chave.

## Sem cobrir

- Não rodei: as specs existentes que alterei, `tsc`/`typecheck` (deve falhar até o hook e as assinaturas existirem), a suíte inteira, `nx` e o e2e (inclusive o `typecheck` dele).
- O 403 com texto próprio por código (`forbidden`) não tem teste; só o `person_inactive`.
- "Sucesso troca a chave" é testado no hook (`renew()`), e não tela a tela.
- **Ponto aberto:** o desenho não diz se uma recusa definitiva (4xx) libera a chave quando o conteúdo não muda. Não testei nem um lado nem outro.

## Comandos usados

Todos pelo `heavy-run`: `pnpm exec vitest run <arquivo>` (um por vez, em `apps/frontend/backoffice`); `go test -p 2 -overlay <arquivo> ./cmd/...` (em `apps/backend/backoffice-bff`; antes, `go test ./...`, com os pacotes `internal/*` passando); `pnpm exec biome check --write` nas pastas alteradas.
