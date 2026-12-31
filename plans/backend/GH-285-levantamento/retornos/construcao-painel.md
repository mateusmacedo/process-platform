# GH-323: painel, simulado do e2e, checagem e roteiros

## Atenção antes do commit

1. **e2e e `typecheck` não foram rodados** (ficam com o orquestrador). O código do e2e não foi executado nem tipado.
2. O OpenAPI do `access` precisa sair regravado pelo Gradle antes do e2e: o simulado não aceita mais corpo de erro
   que o contrato não declara.

## Alterado

- **backoffice**: `revision` nos contratos, leitores e gravações do `access` e da tarefa; `If-Match` em todas (`"0"`
  para quem não participa); `412` relê, mostra o valor atual (`record-refusal.tsx`, `current-values.ts`), conserva o
  digitado e deixa repetir (espaço, papel, grupo, membro, atributos, prioridade, devolução e reatribuição).
- **backoffice-e2e**: o `access` e o `task` simulados comparam a revisão (`support/revisions.ts`: `428`, `400`, `412`);
  saiu o `409` forçado; `renameElsewhere` sobe a revisão; cenário de duas pessoas em `access-workspace.spec.ts`;
  `access-admin.spec.ts` e os dois diretórios simulados devolvem `revision`.
- **checagem**: `tools/ai/check-if-match.mjs` e spec, em `package.json`, `ci.yml` e `tools/ai/vitest.config.mts`.
- **roteiros**: `access` (`smoke-local.sh`, `smoke-workspace-deletion.sh`), `activity-worker`, `board`, `integration`,
  `process`, `task`, `run` (três) e `run/worker` (dois). O `access` ganhou os casos `428` e `412`, e as renomeações
  simultâneas passam a esperar `200` ou `412`.
- **backoffice-bff**: teste do repasse de `If-Match` e `ETag` nas rotas do `access` (o repasse já era genérico).
- **docs**: `docs/guides/backoffice-api.md`.

## Critérios de aceite (parte minha)

- Duas edições no painel: `stale-revision.spec.tsx` (espaço, papel, grupo, membro), o caso novo de
  `use-reassignment.spec.tsx`, o de `task-inbox-priority.spec.tsx` e o cenário do e2e.
- Rota sem revisão reprovada na esteira: `check-if-match.spec.mjs`.
- Reprodução: `tmp/repro/painel.patch` (specs). **Não foi rodado contra o código antigo**, e foi gravado depois da
  correção, contra a ordem pedida.

## Testes existentes que mudaram

Só pelo contrato novo: specs de API do `access` e da tarefa (pedem `If-Match`/`revision`), specs de componente que
conferiam o pedido (agora com `revision`) os dois testes do e2e que esperavam o `409` forçado (agora `412`, com o
valor atual) e, em `process-tasks.spec.ts`, a prioridade depois do vencimento: a primeira confirmação recebe `412`
(o vencimento muda a revisão) e a segunda, a recusa de prazo.

## Decisões

| Questão                                  | Opções                                         | Escolhida e porquê                                                                             |
| ---------------------------------------- | ---------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| `revision` na lista de espaços do painel | sim / não                                      | Não: o painel não grava a partir da lista                                                      |
| Diálogo aberto                           | guardar o registro / reler pelo id             | Relê pelo id (contrato `painel.md`); a cópia fica só de reserva                                |
| Releitura ao excluir papel               | em `404`, `409`, `412` / só `412`              | Só `412`, para não mudar o `409 role_in_use`                                                   |
| Membro removido no meio                  | recusar / mandar `"0"`                         | `"0"` com aviso                                                                                |
| Revisão nos roteiros                     | ler sempre / `"0"` fixo em espaço recém-criado | `"0"` fixo: o criador não vira membro (`CreateWorkspace.java`); o `smoke-local` do `access` lê |
| `revision` nas sementes do e2e           | obrigatória / opcional com `1`                 | Opcional, para não mexer em specs fora da lista                                                |

## Verificado

- Vitest: `stale-revision.spec.tsx` (4), os specs do painel alterados e os vizinhos de `shared/process`, e `check-if-match.spec.mjs` (30), passando.
- Biome nos arquivos alterados; `check-if-match` e `check-floci-only` passam; `bash -n` nos roteiros.

## Não rodado ou não feito

- `typecheck`, e2e, roteiros (Floci) e build.
- `go test ./cmd/...` do BFF: falta `packages/go-tracing/span-attributes.json`, gerado por `contracts:sync-go` (`nx`,
  proibido para mim). O teste novo do BFF **não rodou**; o `./internal/relay` passou.
- `backoffice-e2e/AGENTS.md` ainda descreve o `409` forçado (fora da lista).
- `support/openapi-service.ts` inclui o `If-Match` no resumo da chave; o serviço o deixa de fora (só relato).
- `apps/backend/assistance/scripts` não foi lido (proibido).

## Arquivos que alterei

Os demais do `git status` são dos outros agentes (inclusive `backoffice-bff/internal/core/watch_test.go`).

### ferramentas, CI e docs (6)

- `.github/workflows/ci.yml`
- `docs/guides/backoffice-api.md`
- `package.json`
- `tools/ai/vitest.config.mts`
- `tools/ai/check-if-match.mjs`
- `tools/ai/check-if-match.spec.mjs`

### roteiros e BFF (13)

- `apps/backend/access/scripts/smoke-local.sh`
- `apps/backend/access/scripts/smoke-workspace-deletion.sh`
- `apps/backend/activity-worker/scripts/smoke-check-batch.sh`
- `apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes_test.go`
- `apps/backend/board/scripts/smoke-local.sh`
- `apps/backend/integration/scripts/smoke-local.sh`
- `apps/backend/process/scripts/smoke-local.sh`
- `apps/backend/run/scripts/smoke-journey.sh`
- `apps/backend/run/scripts/smoke-local.sh`
- `apps/backend/run/scripts/smoke-migration.sh`
- `apps/backend/run/worker/scripts/prove-start.sh`
- `apps/backend/run/worker/scripts/smoke-activities.sh`
- `apps/backend/task/scripts/smoke-local.sh`

### backoffice-e2e (13)

- `apps/frontend/backoffice-e2e/src/access-admin.spec.ts`
- `apps/frontend/backoffice-e2e/src/access-workspace.spec.ts`
- `apps/frontend/backoffice-e2e/src/process-tasks.spec.ts`
- `apps/frontend/backoffice-e2e/src/support/access-service/access-handlers.ts`
- `apps/frontend/backoffice-e2e/src/support/access-service/access-records.ts`
- `apps/frontend/backoffice-e2e/src/support/access-service/access-world.ts`
- `apps/frontend/backoffice-e2e/src/support/board-service/card-content-handlers.ts`
- `apps/frontend/backoffice-e2e/src/support/board-service/workspace-details.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/records.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/world.ts`
- `apps/frontend/backoffice-e2e/src/support/second-workspace-directory.ts`
- `apps/frontend/backoffice-e2e/src/support/task-service/task-handlers.ts`
- `apps/frontend/backoffice-e2e/src/support/revisions.ts`

### backoffice (51)

- `apps/frontend/backoffice/src/app/(painel)/administracao/access-test-kit.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/directory-panel.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/directory-panel.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/directory-view.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/group-delete-dialog.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/group-form-dialog.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/member-attributes-dialog.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/member-attributes.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/member-dialogs.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/members-panel-invitations.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/members-panel.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/role-delete.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/role-delete.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/roles-panel.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/stale-reading.ts`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-delete.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-delete.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-rename.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-rename.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-screen.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-screen.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/tarefas/task-inbox-priority.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/tarefas/use-inbox-actions.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/tarefas/use-prioritization.ts`
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/process-steps.tsx`
- `apps/frontend/backoffice/src/app/(painel)/quadro/pending-steps-view.tsx`
- `apps/frontend/backoffice/src/shared/api/access-api-invitations.spec.ts`
- `apps/frontend/backoffice/src/shared/api/access-api.spec.ts`
- `apps/frontend/backoffice/src/shared/api/access-api.ts`
- `apps/frontend/backoffice/src/shared/api/access-contract.spec.ts`
- `apps/frontend/backoffice/src/shared/api/access-contract.ts`
- `apps/frontend/backoffice/src/shared/api/access-directory-api.spec.ts`
- `apps/frontend/backoffice/src/shared/api/access-directory-api.ts`
- `apps/frontend/backoffice/src/shared/api/access-idempotency.spec.ts`
- `apps/frontend/backoffice/src/shared/api/access-members-api.ts`
- `apps/frontend/backoffice/src/shared/api/access-roles-api.ts`
- `apps/frontend/backoffice/src/shared/api/access-workspaces-api.ts`
- `apps/frontend/backoffice/src/shared/api/task-api-fake-rules.ts`
- `apps/frontend/backoffice/src/shared/api/task-api-fake.spec.ts`
- `apps/frontend/backoffice/src/shared/api/task-api-fake.ts`
- `apps/frontend/backoffice/src/shared/api/task-api.spec.ts`
- `apps/frontend/backoffice/src/shared/api/task-api.ts`
- `apps/frontend/backoffice/src/shared/api/task-contract-readers.ts`
- `apps/frontend/backoffice/src/shared/api/task-contract.ts`
- `apps/frontend/backoffice/src/shared/api/task-errors.ts`
- `apps/frontend/backoffice/src/shared/process/use-reassignment.spec.tsx`
- `apps/frontend/backoffice/src/shared/process/use-reassignment.ts`
- `apps/frontend/backoffice/src/shared/process/use-task-commands.ts`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/current-values.ts`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/record-refusal.tsx`
- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/stale-revision.spec.tsx`

De fronteira: `support/execution/records.ts` e `world.ts` (a revisão da tarefa simulada mora no motor da execução);
`board-service/workspace-details.ts` e `second-workspace-directory.ts` (respondem `GET /access/workspaces/{id}`, cujo
contrato agora pede `revision`); `card-content-handlers.ts` (comentário do simulado).

## Rodada depois das liberações

- `apps/backend/assistance/scripts/smoke-local.sh`: `If-Match: "0"` no `PUT` de membro (só `bash -n`; não rodado no
  Floci).
- `assignee-field.spec.tsx`: `revision` no literal `WorkspaceDetails` (18 testes passam).
- Vitest (`--maxWorkers=2`): `card-extras.spec`, `service-board-content.spec`, `card-extras-api.spec`,
  `card-extras-contract.spec` passam; os dois vermelhos estão acima. Biome nos arquivos do frontend sem problemas.
- Arquivos desta rodada: os cinco do item 2 (menos os dois não alterados), o spec acima e o roteiro.

## Rodada do fim da exceção

- `undeclaredErrorSchema` saiu de `openapi-service.ts`, `openapi-contract.ts` (o desvio "corpo numa resposta sem corpo
  JSON" não tem mais escape) e `fake-access-service.ts`.
- O resumo da `Idempotency-Key` do simulado passou a ser só o corpo (sem `If-Match`).
- `backoffice-e2e/AGENTS.md`: linha do `access` com `428`/`400`/`412` e sem o `409` forçado.
- Biome e `check-instructions` passam. **e2e e `typecheck` não rodados.**
- Depende do contrato: na leitura de agora, `apps/backend/access/openapi/openapi.yaml` ainda declara sem corpo os
  erros de `PUT /me/recent-workspaces/{id}` e de desativar/reativar pessoa (fica com você). Também sem corpo: `401` em
  várias rotas e `403` em `GET /me`, `GET /permissions` e `GET /workspaces`. O simulado só os emite se um teste os
  injetar com `failOperation`; hoje os testes injetam `500` em `get /me` e `409` no `put` do agrupamento. Não apurei
  outra rota em que o simulado devolva erro com corpo não declarado: só o e2e confirma.
- `access-directory.spec.ts` ("o 409 de outra pessoa…") ainda injeta `409` para edição concorrente, que no serviço
  agora é `412`. Não troquei: o teste segue válido como recusa genérica, e não posso rodá-lo.

## Fim do comentário e edição concorrente do diretório

- Excluir comentário leva `If-Match`: `board-intents.ts` (campo `revision`), `board-reading-views.ts` (copia do
  comentário lido), `card-extra-requests.ts` e `service-card-commands.ts` (repassam). Specs
  `card-extra-requests.spec.ts` (6 passam) e `fake-card-extras.spec.ts` (9 passam) mandam `revision: 1`. Biome limpo.
- A tela relê e avisa no `412` pelo caminho comum do quadro (`intent-refusal.ts`); não há spec próprio para o `412`
  do comentário.
- `access-directory.spec.ts`: o caso do `409` injetado virou `412` real (`access.changeGroup` por fora), conferindo
  o valor atual, o digitado mantido e a nova gravação. Não executado.
