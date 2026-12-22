# GH-75. O último papel com `roles:manage` na edição de papel

Estado: concluído, PR [#99](https://github.com/mateusmacedo/process-platform/pull/99) mesclado em 22/12/2026 (`2dcc6565e`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#75](https://github.com/mateusmacedo/process-platform/issues/75) (milestone `Escoteiros`) | Relatório: [GH-75-relatorio-de-decisoes.md](./GH-75-relatorio-de-decisoes.md)

## Objetivo

Impedir que a edição de um papel tire `roles:manage` do último papel do espaço que a tem, com o mesmo erro `last_admin_role` da exclusão, para o espaço nunca ficar sem papel que administre papéis.

## Estado atual (com evidência)

- `Grants.deletedRole` recusa com `409 last_admin_role` o último papel com `roles:manage` (`requireNotLastRoleManager`, `Grants.java`); `Grants.changedRole` só exige `roles:manage` do ator e que as permissões de antes e de depois estejam entre as dele.
- Quem administra os papéis pode, hoje, desmarcar `roles:manage` do último papel que a tem e deixar o espaço sem administração de papéis.
- O `UpdateRole` mapeia o papel (`Grants.changedRole`) antes de gravar, então uma exceção do `Grants` impede a gravação sem mudar o caso de uso.
- O `AccessError.lastAdminRole` e o `ErrorMapper` já devolvem 409; o BFF repassa o corpo como veio (`access_routes.go`), e a tela de papéis mostra a mensagem do servidor num alerta dentro do diálogo de edição (`roles-panel.tsx`), então o código do painel e o do BFF não mudam.
- O PUT do papel não declara `409` no OpenAPI, nem o `conflict` por versão que ele já pode devolver (`Roles.save`).
- A lacuna foi registrada como "fora do escopo, reportada" na decisão 3 do 09.6 ([09-relatorio-de-decisoes.md](./09-relatorio-de-decisoes.md)).

## Escopo

- `Grants`: a regra do último papel com `roles:manage` vale na edição e na exclusão, num só método privado (`requireRoleManagerRemains`); a edição que mantém `roles:manage` (renomear, por exemplo) continua permitida.
- Testes do núcleo: `GrantsTest` e `UpdateRoleTest`.
- A rota: `@APIResponse` 409 no PUT de `WorkspaceRolesResource`, o `openapi.yaml` regenerado pelo build do `access` (nunca à mão) e o teste `WorkspaceRoleUpdateTest`.
- O painel: um teste novo em `workspace-screen.spec.tsx` para a recusa `last_admin_role` na edição; a tela já mostra o 409.
- Documentação da rota: `apps/backend/access/README.md` e `docs/guides/permissoes-por-rota.md`; um passo no `smoke-local.sh`.

## Fora do escopo

- O fake do e2e do `access` (sem handler do PUT de papel): achado do Escoteiro.
- A corrida entre duas edições, ou uma edição e uma exclusão, de papéis diferentes que têm `roles:manage`: a guarda de versão protege só o próprio papel, e a exclusão já tem a mesma lacuna; achado do Escoteiro.

## Validação

- `spotlessApply` do `access` e do `access-core`, e os testes de `GrantsTest`, `UpdateRoleTest`, `DeleteRoleTest` (núcleo) e `WorkspaceRoleUpdateTest`, `WorkspaceRoleDeletionTest`, `WorkspacesResourceTest`, `PermissionMatrixTest` e `ErrorMapperTest` (aplicação), num comando só pelo `heavy-run`.
- O teste novo do painel e a conferência do contrato regenerado (o diff do `openapi.yaml` é só o bloco `409` do PUT).
- A esteira inteira (lint, typecheck, test, build, e2e e Sonar) fica com quem orquestra, na hora do PR.

Resultado da rodada de 21/12/2026: `GrantsTest` (26), `UpdateRoleTest` (5), `DeleteRoleTest` (9), `WorkspaceRoleUpdateTest` (3), `WorkspaceRoleDeletionTest` (8), `WorkspacesResourceTest` (31), `PermissionMatrixTest` (68) e `ErrorMapperTest` (11), sem falhas; o `:access:quarkusBuild` regenerou o `openapi.yaml` com só o bloco `409` do PUT; `workspace-screen.spec.tsx` com 20 testes passando. O passo novo do `smoke-local.sh` só foi conferido por `bash -n` e `shellcheck`, porque o `pnpm nx smoke access` precisa do Floci.

## Como voltar atrás

Reverter os commits devolve a edição sem a guarda; nenhum dado nem contrato de gravação muda, só o bloco `409` do OpenAPI.
