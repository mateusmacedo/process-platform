# Retorno do frontend: a chave, os erros do acesso e o último espaço no painel (passo 4)

Pedido: `../pedidos/acesso-frontend.md`. Sem commit, sem container, sem servidor.

## Situação: ainda não está verde

`src/shared/api/access-api-people.spec.ts:129` chama `api[method]('p/1')`, a assinatura antiga; 2 casos
(desativa e reativa) falham. Contradiz `access-idempotency.spec.ts:49-50`. É do qa; não editei. A chamada certa é
`api[method]({ personId: 'p/1', idempotencyKey: 'chave-1' })`.

## Validação feita (um arquivo do Vitest por vez, pelo `heavy-run`)

- Os 7 specs novos do painel que rodam no Vitest passam (4, 19, 14, 3, 2, 5 e 13 casos).
- 66 specs que tocam no que mudou (lista por `grep`): só o arquivo acima falha. Na primeira metade, filtrei as
  linhas `OK` e li só a ausência de `FAIL`.
- Depois da troca de tipo em `group-form-dialog.tsx`, rodei de novo `directory-panel`, `espacos/intent-keys` e
  `leaving-forms`: passam.
- `biome check` (saída 0) e `node tools/ai/check-instructions.mjs` (ok).
- A carga da máquina estava em 14 (`uptime`), com outros agentes.

**Não rodado**: `tsc`/`typecheck` (mudei assinaturas; o spec acima deve reprovar nele), suíte inteira, `nx`, build,
e2e e `go test` do BFF.

## Arquivos (em `apps/frontend/backoffice`)

- Novos: `src/shared/hooks/use-intent-key.ts`, `use-session-expiry-recheck.ts`;
  `src/shared/api/access-failures.ts`, `recent-workspaces-api.ts`; `src/layout/use-remember-workspace.ts`.
- API e sessão: `shared/api/{access-api,access-directory-api,access-routes,panel-api,session-api,client-event-routes}.ts`,
  `shared/hooks/use-bff-session.ts`, `shared/ui/toast.tsx`, `layout/workspace-dialog.tsx`.
- Telas com a chave: `administracao/pessoas/{person-create-form,person-actions,person-activation}.tsx`;
  `administracao/espacos/workspaces-screen.tsx`; `espacos/espaco/{workspace-delete,workspace-rename,invite-person,role-delete,roles-panel,group-delete-dialog,group-form-dialog,member-attributes-dialog,member-dialogs,members-panel}.tsx`.
- `package.json` (o `openapi.yaml` do `access` nos `inputs` do teste), `README.md`, `AGENTS.md` e
  `docs/guides/backoffice-nova-pagina.md`.

## Decisões (opções, escolhida, porquê)

1. **Conteúdo do `useIntentKey`**: campos soltos por tela, ou o próprio pedido sem a chave. Escolhido o pedido: o que
   se compara é o que se envia, com o alvo. A comparação é feita no envio, e desfazer uma edição mantém a chave.
2. **Onde traduzir `401`, `403` e `503`**: em cada `*-errors.ts`, ou num envoltório do cliente
   (`access-failures.ts`) para o `panel-api` e o `access-api`. Escolhido o envoltório (`desenho-acesso.md` 4.4). No
   `access-api`, o `access_unavailable` deixa de ser sobrescrito pelo status.
3. **`403`**: deixar como estava (a mensagem genérica "resposta inesperada" nas telas de serviço), ou usar a mensagem
   do servidor. Escolhida a do servidor, pedida pelo teste; vale para todos os serviços quando a tela não tem texto
   próprio para o `code`.
4. **`503`**: o texto leva o código do atendimento quando há `requestId`, como os outros `5xx` do painel.
5. **`401` e releitura**: reler a cada `401`, ou no máximo uma vez por minuto. Escolhida a segunda, no molde do `403`:
   com a sessão válida no BFF, a tela entraria em ciclo.
6. **Aviso da gravação no diálogo**: exigir `ToastProvider` (quebra specs existentes do diálogo e do histórico), ou
   `useOptionalToast`. Escolhida a segunda.
7. **Relato do navegador**: só o do `http-client` (rede e tempo esgotado), ou também `reportScriptError` com o nome
   `RecentWorkspaceNotSaved` na recusa com status. Escolhida a segunda. O BFF aceita o nome
   (`client_event_report.go:27`) e a rota modelada (`:26`); acrescentei `recent-workspaces` à lista de palavras.
8. **Quando gravar o último espaço**: toda mudança do espaço ativo, ou só a escolha no diálogo de troca (que inclui a
   tela de recusa). Escolhida a segunda ("a troca grava"). **Não gravam**: voltar ou avançar, abrir um link e a troca
   automática por perda de acesso. Se o mantenedor quiser "o último usado" também nesses casos, é outra mudança.
9. **Lista de recentes na tela**: reler a sessão depois de gravar, ou não. Escolhido não: a ordem "recentes primeiro"
   do diálogo só muda na próxima leitura da sessão.

## Sabotagem (mudei o código, rodei o teste e restaurei)

| Proteção                                  | Sabotagem                           | Resultado                                                           |
| ----------------------------------------- | ----------------------------------- | ------------------------------------------------------------------- |
| mesma chave na nova tentativa             | M1 chave nova a cada envio          | falham o hook (1) e `pessoas/intent-keys` (5)                       |
| chave nova no sucesso (hook)              | M2 `renew` vazio                    | falha 1 no hook                                                     |
| `401` relê a sessão                       | M4 sem o hook                       | 2 falham                                                            |
| troca grava                               | M6 sem a chamada                    | 2 falham                                                            |
| troca não espera a gravação               | M9 espera sem fim                   | 2 falham (nenhum `PUT` sai; não prova a ordem com o `push`)         |
| falha avisa na tela                       | M10 sem o aviso                     | 1 falha                                                             |
| sessão entrega os recentes                | M11 sem o campo                     | 1 falha                                                             |
| **sucesso troca a chave na tela**         | M3 `person-create-form` sem `renew` | **nada falha**                                                      |
| **limite de releitura**                   | M5 sem o limite                     | **nada falha**                                                      |
| **relato da recusa**                      | M7 sem `reportScriptError`          | **nada falha**                                                      |
| **`503` não sobrescrito no `access-api`** | M8 sem a condição                   | **nada falha** (o kit usa como texto do servidor o mesmo do painel) |

`403` e `503` do `panel-api` e as 18 chaves: a prova é o vermelho do qa que ficou verde. "Dois cliques" não tem teste
próprio: a chave fica num `ref` e nasce no envio.

**Pedidos ao qa**, além do spec vermelho: cobrir M3, M5, M7 e M8 (nesta, texto do servidor diferente do do painel).

## Depende de outro papel

- **Contrato do `access`**: `recent-workspaces` ainda não está em `apps/backend/access/openapi/openapi.yaml`. O BFF já
  tem a rota (`access_routes.go:10`). Sem o contrato e o serviço, toda troca avisa falha, e o e2e reprova.
- O backend precisa devolver `recentWorkspaceIds` e o BFF repassá-lo em `/auth/session` (não conferi o repasse).

## Notei também

- `access-api.ts` já passava das 300 linhas e foi a 418: vale dividir por recurso (pessoas, espaços, papéis, membros).
- Diálogo fechado e reaberto gera chave nova: um tempo esgotado numa criação, seguido de reabrir e reenviar, pode
  criar em dobro (o convite e o nome repetido são recusados; papel e espaço, não conferido).
