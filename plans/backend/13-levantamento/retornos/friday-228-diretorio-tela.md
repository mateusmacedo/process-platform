# Fatia 9.2: BFF, tela e e2e do diretório do espaço

Nada foi compilado, formatado nem testado: a tarefa proíbe a validação. Só rodaram checagens de leitura: `gofmt -l` nos arquivos Go (sem saída) e o leitor de sintaxe do TypeScript nos 37 arquivos do painel e do e2e (sem erro de sintaxe; tipos não foram conferidos).

## O que foi feito

1. **BFF**: as 4 rotas novas na lista do repasse, com `{workspaceId}` (D37); teto da resposta do `access` de 1 para 5 MiB; teste de paridade da lista com o OpenAPI do `access`, que não existia; README.
2. **Cliente do painel** (`shared/api`): leitura de `groups` e `attributes`, as 4 gravações, o texto de `group_name_taken` e os nomes de tela dos tipos.
3. **Tela**: aba **Diretório** em `/administracao/espacos/espaco` (grupos, cargos e unidades, com as pessoas de cada um; criar, editar e excluir) e **Editar atributos** na linha de cada membro, na aba Membros.
4. **E2E**: `access-directory.spec.ts` (10 testes), o `access` simulado com as rotas novas e a remoção de membro, e a leitura de membros do `board` simulado com o diretório.

## Contrato do que o painel expõe

### Ler os agrupamentos do espaço, para o seletor de candidatos

- **Função**: `createAccessApi().workspace(workspaceId)`, em `apps/frontend/backoffice/src/shared/api/access-api.ts`. Devolve `Promise<ApiResult<WorkspaceDetails>>`; qualquer membro do espaço pode ler.
- **Tipos**, em `shared/api/access-contract.ts`:
  - `WorkspaceDetails.groups: readonly WorkspaceGroup[]`;
  - `WorkspaceGroup { kind: GroupKind; id: string; name: string; members: readonly string[] }` (`members` são `personId`);
  - `WorkspaceMember.groups: readonly GroupReference[]` (`{ kind, id }`) e `WorkspaceMember.attributes: Readonly<Record<string, string>>`;
  - `GroupKind = 'group' | 'position' | 'unit'` e `GROUP_KINDS`, na ordem da tela.
- **Nomes de tela**: `GROUP_KIND_LABELS[kind].singular` e `.plural`, em `shared/api/access-group-labels.ts` (Grupo/Grupos, Cargo/Cargos, Unidade/Unidades).
- **O que falta para a tela de tarefas**: ela lê o espaço por `shared/process/workspace-directory.tsx`, fora da minha lista. O leitor padrão dele já é o `createAccessApi()`, então os agrupamentos chegam; falta `DirectoryDetails` declarar `groups` e o `directoryOf` levá-los ao `WorkspaceDirectory`.
- Resposta sem `groups` ou `attributes` (um `access` anterior ao diretório) é lida como vazia. Tipo desconhecido recusa a leitura inteira.

### Gravações (`AccessApi`, tudo com `workspace:manage`)

- `createGroup({ workspaceId, kind, group: { name, members } })`
- `updateGroup({ workspaceId, groupId, group: { name, members } })`
- `deleteGroup({ workspaceId, groupId })`
- `changeMemberAttributes({ workspaceId, personId, attributes })`

Texto do `group_name_taken` (`accessErrorMessage`): "Já existe outro grupo, cargo ou unidade do mesmo tipo com esse nome." Na janela, ele aparece no campo Nome. Os outros códigos mostram a mensagem do `access`.

### Rotas do BFF

`POST /access/workspaces/{workspaceId}/groups`, `PUT` e `DELETE /access/workspaces/{workspaceId}/groups/{groupId}` e `PUT /access/workspaces/{workspaceId}/members/{personId}/attributes`. Corpo, status e `code` passam como vieram do `access`.

### E2E, para o spec da tarefa indicada a um grupo

- `board.defineGroup({ kind, id, name, members })`, `board.groups` e `board.groupsOf(personId)`, em `support/board-service/world.ts`. O `GET /access/workspaces/{id}` do `board` simulado traz `groups` no espaço e, em cada membro, `groups` e `attributes` (sempre `{}`).
- No `access` simulado: `legalWorkspace({ groups: [TAX_GROUP, SOUTH_UNIT] })`, em `support/access-seeds.ts`.

## A tela

| Estado                 | Diretório                                                                                                       | Atributos                                                                  |
| ---------------------- | --------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| Carregando e erro      | os da leitura do espaço, que já existiam (`LoadingState`, `ErrorState` com nova tentativa)                      | os mesmos                                                                  |
| Vazio                  | "Nenhum grupo, cargo ou unidade.", com o botão de criar para quem administra; tipo sem item diz "Nenhum cargo." | sem atributo, a linha mostra só os papéis; a janela diz "Nenhum atributo." |
| Sem `workspace:manage` | mostra tudo, sem os botões                                                                                      | mostra os atributos, sem o botão                                           |
| Recusa                 | nome repetido no campo; o resto num aviso na janela, que continua aberta                                        | aviso na janela; chave e valor recusados no campo                          |
| `404` e `409`          | além do aviso, lê o espaço de novo                                                                              | o mesmo                                                                    |

Teclado: Enter grava nas duas janelas; incluir um atributo leva o foco à chave nova, e remover leva ao botão de incluir. O aviso de remover um membro passou a dizer que ele sai também dos agrupamentos, quando está em algum.

## Decisões

**1. Onde editar os atributos.** _Opções:_ A, na linha do membro, na aba Membros; ganha o atributo junto da pessoa; perde ter tudo do diretório numa aba só. B, na aba Diretório; ganha uma aba só; perde repetir a lista de membros. _Escolhida:_ A. _Por quê e fonte:_ a tabela de telas do desenho diz "mesma, linha do membro" (`09-recursos-e-interacao-humana.md:780`).

**2. Texto do `group_name_taken`.** _Opções:_ A, a mensagem do `access`, como os outros códigos deste cliente; ganha nenhum texto novo; perde porque diz "agrupamento", palavra que a tela não usa. B, texto do painel por código. _Escolhida:_ B, só para este código. _Fonte:_ desenho, linha 983; `connection-errors.ts:32`.

**3. Teto da resposta do `access` no BFF.** _Opções:_ A, manter 1 MiB; ganha nada a mudar; perde porque a leitura do espaço agora traz diretório e atributos, e um espaço grande que abria passaria a responder `502`. B, 5 MiB, o teto dos outros cinco serviços. _Escolhida:_ B. _Fonte:_ `board_routes.go`, `task_routes.go:33`.

**4. Teste de paridade com o contrato do `access`.** _Opções:_ A, só testar as 4 rotas; ganha menos código; perde porque rota nova do `access` continuaria podendo faltar na lista. B, paridade da lista inteira, como nos outros serviços, comparando método e forma do caminho, porque o nome do parâmetro difere (`{id}` e `{workspaceId}`). _Escolhida:_ B. _Fonte:_ `task_routes_test.go:29`. O `openapi.yaml` do `access` entrou nas entradas do alvo `test` do BFF.

**5. Arquivos do cliente.** _Opções:_ A, tudo em `access-api.ts` (iria a cerca de 470 linhas); ganha nenhum arquivo novo. B, `access-directory-api.ts` com as gravações novas e `access-routes.ts` com as funções comuns, tiradas de `access-api.ts` sem mudar o que fazem. _Escolhida:_ B. _Fonte:_ `board-routes.ts`, que já faz isso para as outras APIs; rule `file-size-limits`.

**6. Tipo de agrupamento desconhecido na leitura.** _Opções:_ A, recusar a leitura; perde a tela inteira se o `access` ganhar um tipo antes do painel. B, ignorar o item; perde porque quem edita não saberia que ele existe. _Escolhida:_ A. _Fonte:_ o NOTE de `listOf`, em `access-contract.ts`.

**7. Pessoa que saiu com a janela aberta.** _Opções:_ A, mandar a lista como estava; perde porque o `access` recusa o pedido inteiro e a pessoa não aparece para desmarcar. B, mandar só quem ainda participa. _Escolhida:_ B.

**8. Limites repetidos na tela** (1000 pessoas, 20 atributos, formato e tamanho da chave e do valor). _Opções:_ A, deixar só o `access` recusar; perde porque parte das recusas chega como "Entrada inválida", sem dizer o quê. B, repetir na tela. _Escolhida:_ B. Se o mantenedor mudar os números do `access`, mudam também `GROUP_MAX_MEMBERS` e as constantes de `member-attributes-draft.ts`. **Precisa do mantenedor**, com a decisão 6 do retorno do `access`.

**9. Filtro na lista de pessoas da janela.** _Opções:_ A, lista em ordem de nome, com rolagem; ganha simplicidade; perde agilidade num espaço com centenas de membros. B, campo de filtro. _Escolhida:_ A. O desenho não pede filtro. **Precisa do mantenedor**, se os espaços forem grandes.

**10. Quem tem `workspace:manage` e não `members:manage`.** O texto "não alterá-los" ficaria errado para quem muda atributos; esse caso ganhou texto próprio. _Opções:_ manter o texto ou separar. _Escolhida:_ separar.

**11. Remoção de membro no `409`.** A janela lê o espaço de novo no conflito, porque o `access` passou a devolver esse código. _Opções:_ só mostrar a mensagem ou também reler. _Fonte:_ `workspace-rename.tsx:82`.

**12. Regras do `access` simulado.** Nome único por tipo, pessoa que participa, atributo no formato e membro removido que sai dos agrupamentos. O conflito de versão não é simulado: o teste o pede com `failOperation`.

## O que a fatia registra

| Sinal                    | O quê                                                                                | Onde                         | Prova                                                                          |
| ------------------------ | ------------------------------------------------------------------------------------ | ---------------------------- | ------------------------------------------------------------------------------ |
| Log                      | `request_completed` com `route` e `workspaceId` nas 4 rotas, sem a pessoa do caminho | BFF, `access_routes.go`      | `TestAccessRoutesDoDiretorioLevamOEspacoNaLinhaDoPedido`                       |
| Log                      | `access_relay_failed` com o `access` fora do ar; vem da base                         | BFF, `relay_routes.go`       | teste que já existia                                                           |
| Trace e medidas por rota | vêm da base, pelo modelo da rota                                                     | BFF                          | teste que já existia, em outra rota                                            |
| Tela                     | texto do código novo e o motivo de cada recusa                                       | `access-api.ts` e as janelas | `access-api.spec.ts`, `directory-panel.spec.tsx`, `member-attributes.spec.tsx` |
| Fato e medida de negócio | nenhum; quem registra a mudança do diretório é o `access`                            | -                            | -                                                                              |

## Testes que já existiam e mudaram

- `access-api.spec.ts`, `access-api-invitations.spec.ts` e `access-contract.spec.ts`: o membro e o espaço lidos ganharam `groups` e `attributes`.
- `members-panel-invitations.spec.tsx`: o membro de exemplo ganhou os dois campos, e o painel, a propriedade `canManageAttributes`.
- `access-test-kit.tsx`: fica em `administracao/`, um nível acima da pasta da lista. Mudou porque o falso implementa a `AccessApi` inteira, e o `next build` confere os tipos dele.

## Não testado

Tudo: `go vet`, testes do BFF, Biome, ESLint, `next build` (a conferência de tipos do painel), Vitest, cobertura, tipos do e2e e o e2e. A tela não foi aberta num navegador.

## Não conferido

- A ordem dos imports e as quebras de linha que o Biome escolheria; rode o formatador antes do lint.
- Os tipos dos `*.spec.tsx`, que o `next build` não confere.
- A leitura de um espaço grande de verdade: tamanho da resposta e tempo da tela.

## Mudanças necessárias fora da minha lista

1. **`apps/frontend/backoffice/src/shared/process/workspace-directory.tsx`** (tela de tarefas): `groups` em `DirectoryDetails` e em `WorkspaceDirectory`, para o seletor de candidatos.
2. **`apps/frontend/backoffice/src/app/(painel)/processos/properties/assignee-field.spec.tsx:18`**: a constante `details`, do tipo `WorkspaceDetails`, precisa de `groups: []` no espaço e de `groups: []` e `attributes: {}` em cada membro. O teste roda sem isso; só o tipo fica incompleto.
3. **`apps/frontend/backoffice-e2e/src/support/task-service/` e `support/execution/`**: a elegibilidade por grupo pode usar `board.groupsOf(personId)`.
4. **`docs/guides/observabilidade-de-recurso-novo.md:184` e `:530`**: o `access` já tem o filtro das chaves, e as rotas do diretório no BFF usam `{workspaceId}`.

Frases para os documentos que eu não podia editar:

- **`apps/frontend/backoffice/README.md`**, tabela de rotas (não há linha da administração de espaços):

  > `/administracao/espacos` | Administração › Espaços de trabalho | Os espaços de que a pessoa participa e, em cada um, três abas no serviço `access`: Membros (papéis, convite e atributos de cada pessoa), Papéis (as permissões de cada um) e Diretório (grupos, cargos e unidades, com as pessoas). O diretório diz quem responde por uma tarefa e não dá permissão. Todo membro vê; mudar o diretório e os atributos pede `workspace:manage`.

- **`apps/frontend/backoffice/AGENTS.md`**, no item "O quadro, os processos, as execuções e as tarefas só existem pela API", depois de "os papéis e os membros do workspace vêm do `access`":

  > O diretório do espaço (grupos, cargos, unidades e atributos de membro) vem na mesma leitura (`WorkspaceDetails.groups`, em `shared/api/access-contract.ts`) e é administrado em `/administracao/espacos`, na aba Diretório e na linha de cada membro.

- **`apps/frontend/backoffice-e2e/AGENTS.md`**, item do `access`: na lista de rotas, trocar "a exclusão de papel e o convite" por "a exclusão de papel, o convite, a remoção de membro, os atributos do membro e o diretório"; nas regras, acrescentar `group_name_taken`; e, no fim:

  > O diretório é semeado em `legalWorkspace({ groups: [TAX_GROUP, SOUTH_UNIT] })`; o conflito de versão de um agrupamento não é simulado, e o teste o pede com `access.failOperation`. Exemplo: `src/access-directory.spec.ts`.

- **`apps/frontend/backoffice-e2e/AGENTS.md`**, item do `board`: depois de `board.addMember(member)`:

  > O diretório entra por `board.defineGroup(group)` e volta no espaço e em cada membro; `board.groupsOf(personId)` diz em quais agrupamentos a pessoa está.

## Validação que a sessão deve rodar, uma por vez

```bash
gofmt -l apps/backend/backoffice-bff
~/.claude/bin/heavy-run 'cd apps/backend/backoffice-bff && go vet ./... && go test -count=1 ./...'
pnpm format
pnpm format:check
~/.claude/bin/heavy-run 'pnpm nx run-many -t lint -p backoffice backoffice-e2e backoffice-bff'
~/.claude/bin/heavy-run 'pnpm nx build backoffice'
~/.claude/bin/heavy-run 'pnpm nx typecheck backoffice-e2e'
~/.claude/bin/heavy-run 'pnpm nx test backoffice -- src/shared/api/access src/app/\(painel\)/administracao'
pnpm nx e2e backoffice-e2e -- src/access-directory.spec.ts src/access-workspace.spec.ts src/access-roles-invitations.spec.ts src/access-admin.spec.ts
```

Não conferi se o alvo `test` do painel aceita filtros depois do `--`, nem se o `backoffice-e2e` tem o alvo `typecheck`. O e2e precisa do painel no Floci ou roda no CI.

Conferência no Floci, no fim da entrega: mudar um grupo pela tela e achar, pelo `X-Request-Id`, a `request_completed` do BFF com `workspaceId` e a `directory_group_changed` do `access`.

## Arquivos

### Alterados

- apps/backend/backoffice-bff/README.md
- apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go
- apps/backend/backoffice-bff/project.json
- apps/frontend/backoffice/src/app/(painel)/administracao/access-test-kit.tsx
- apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/member-dialogs.tsx
- apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/members-panel-invitations.spec.tsx
- apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/members-panel.tsx
- apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/workspace-screen.tsx
- apps/frontend/backoffice/src/shared/api/access-api-invitations.spec.ts
- apps/frontend/backoffice/src/shared/api/access-api.spec.ts
- apps/frontend/backoffice/src/shared/api/access-api.ts
- apps/frontend/backoffice/src/shared/api/access-contract.spec.ts
- apps/frontend/backoffice/src/shared/api/access-contract.ts
- apps/frontend/backoffice-e2e/src/support/access-seeds.ts
- apps/frontend/backoffice-e2e/src/support/access-service/access-handlers.ts
- apps/frontend/backoffice-e2e/src/support/access-service/access-records.ts
- apps/frontend/backoffice-e2e/src/support/access-service/access-world.ts
- apps/frontend/backoffice-e2e/src/support/access-service/fake-access-service.ts
- apps/frontend/backoffice-e2e/src/support/board-service/workspace-details.ts
- apps/frontend/backoffice-e2e/src/support/board-service/world.ts

### Criados

- apps/backend/backoffice-bff/cmd/backoffice-bff/access_directory_test.go
- apps/frontend/backoffice/src/shared/api/access-directory-api.ts e access-directory-api.spec.ts
- apps/frontend/backoffice/src/shared/api/access-group-labels.ts
- apps/frontend/backoffice/src/shared/api/access-routes.ts
- em apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/: directory-panel.tsx e directory-panel.spec.tsx, directory-view.ts e directory-view.spec.ts, group-delete-dialog.tsx, group-form-dialog.tsx, group-form-fields.tsx, member-actions.tsx, member-attributes-dialog.tsx, member-attributes-fields.tsx, member-attributes.spec.tsx, member-attributes-draft.ts e member-attributes-draft.spec.ts, stale-reading.ts
- apps/frontend/backoffice-e2e/src/access-directory.spec.ts
- apps/frontend/backoffice-e2e/src/support/access-service/directory-rules.ts
