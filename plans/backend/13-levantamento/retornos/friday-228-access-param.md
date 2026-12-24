# Retorno: nome do parâmetro do espaço nas rotas do diretório do `access`

As rotas `/workspaces/{id}/groups` e `/workspaces/{id}/groups/{groupId}` agora usam `{id}`, como as vizinhas. Nada foi compilado, formatado nem testado.

## Pendência que quebra o e2e (fora da minha lista)

O `access` simulado do e2e lê `apps/backend/access/openapi/openapi.yaml` (`fake-access-service.ts:13`) e procura o handler por `método caminho` (`openapi-service.ts:171`). Com o contrato novo, criar, alterar e excluir agrupamento respondem 500 com `sem handler no fake`, até estes pontos mudarem:

| Arquivo em `apps/frontend/backoffice-e2e/src` | Linhas         | Troca                                                                                             |
| --------------------------------------------- | -------------- | ------------------------------------------------------------------------------------------------- |
| `support/access-service/access-handlers.ts`   | 250, 251 e 252 | `/workspaces/{workspaceId}/groups...` vira `/workspaces/{id}/groups...`                           |
| `support/access-service/access-handlers.ts`   | 203, 215 e 224 | `params.workspaceId` vira `params.id`                                                             |
| `access-directory.spec.ts`                    | 136            | `'put /workspaces/{workspaceId}/groups/{groupId}'` vira `'put /workspaces/{id}/groups/{groupId}'` |

## Outras pendências fora da lista (só texto)

- `apps/backend/backoffice-bff/README.md:37` e `:38`: a segunda coluna, que é o caminho no `access`, ainda diz `/workspaces/{workspaceId}/groups...`. A primeira coluna (`/access/...`) está certa.
- `apps/backend/backoffice-bff/cmd/backoffice-bff/access_directory_test.go`, comentário `WHY:` de `routeShapes`: diz que o `access` usa `{id}` "nas rotas antigas e nas do membro"; agora usa em todas. O teste compara a forma do caminho, com `{}` no lugar do nome, e pela leitura não depende da troca.
- Desenho da parte 09, decisão D37, opção A: descreve o filtro "lendo `workspaceId` ou, nas rotas antigas, `id`". O filtro agora lê só `id`. A parte do BFF com `{workspaceId}` continua valendo.
- A decisão 10 de `retorno-9-2-access.md` foi trocada por esta.

## Arquivos e linhas alterados

Em `apps/backend/access`:

| Arquivo                                                                                       | Linhas                                        | O que mudou                                                                                                            |
| --------------------------------------------------------------------------------------------- | --------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `src/main/java/dev/processplatform/access/adapters/in/rest/WorkspaceGroupsResource.java`      | 38, 78, 80, 83, 107, 110, 113, 130, 132 e 135 | `@Path` com `{id}` e o parâmetro `@RestPath @NotBlank String id`, igual ao `WorkspaceRolesResource`                    |
| `src/main/java/dev/processplatform/access/adapters/in/rest/RequestCapture.java`               | 17 e 18, 22, 37 a 43                          | `NOTE` reescrito, constante `WORKSPACE_PARAMETER` e um ramo só para o espaço                                           |
| `src/test/java/dev/processplatform/access/adapters/in/rest/RequestCaptureLogContextTest.java` | imports, 48 a 51                              | O teste parametrizado (`workspaceId` e `id`) virou um `@Test` com os parâmetros da rota do diretório: `id` e `groupId` |
| `src/test/java/dev/processplatform/access/adapters/in/rest/PermissionMatrixTest.java`         | 61, 374 e a antiga 421                        | `GROUPS = WORKSPACE + "/groups"`; saíram a condição e o `replace` do nome antigo                                       |
| `src/test/java/dev/processplatform/access/adapters/in/rest/TracingTest.java`                  | 86                                            | Nome do span: `DELETE /workspaces/{id}/groups/{groupId}`                                                               |
| `serverless.yml`                                                                              | 167, 170 e 173                                | Caminho dos três eventos                                                                                               |
| `openapi/openapi.yaml`                                                                        | 841 a 1013                                    | Bloco dos dois caminhos com `{id}`, movido para antes de `/invitations`                                                |
| `README.md`                                                                                   | 34, 35 e 36                                   | Tabela de rotas                                                                                                        |
| `AGENTS.md`                                                                                   | 11                                            | A regra agora é `{id}` em toda rota de um workspace                                                                    |

Em `docs/guides/permissoes-por-rota.md`: linhas 209, 210 e 211.

## O que ficou, e por quê

| Onde                                                                          | Linhas         | Motivo                                                                                                                 |
| ----------------------------------------------------------------------------- | -------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `DirectoryLog.java`                                                           | 36 e 37        | Argumento Java que alimenta a chave de log                                                                             |
| `RequestCapture.java`                                                         | 18             | Texto sobre a chave de log                                                                                             |
| `RequestCaptureLogContextTest.java`                                           | 84             | Chave no objeto `mdc` do log                                                                                           |
| `AGENTS.md`                                                                   | 11             | Chave de log                                                                                                           |
| `README.md`                                                                   | 72 e 137       | Corpo do evento e chave de log                                                                                         |
| `MembershipItem`, `WorkspaceItem`, `WorkspaceOutbox` e `DynamoWorkspacesTest` | todas          | Persistência e evento                                                                                                  |
| `scripts/smoke-local.sh`                                                      | 216, 234 e 487 | Filtro da tabela, linha de log e corpo do evento. As chamadas usam o valor do ID no caminho, então o arquivo não mudou |
| `scripts/smoke-workspace-deletion.sh`                                         | 167 e 174      | Filtro da tabela e linha de log                                                                                        |
| `consumer/`                                                                   | todas          | Fora da troca, pelo pedido                                                                                             |
| `docs/guides/backoffice-api.md`                                               | 26             | As rotas de grupos citadas são do BFF (`/access/...`). O arquivo não mudou                                             |

## Decisões

1. **Ramo do `RequestCapture`**
   - Opções: (a) manter a leitura de `workspaceId` com `id` de reserva; (b) ler sempre `id` para a chave do espaço.
   - Escolhida: b.
   - Por quê: nenhuma rota do `access` tem mais `{workspaceId}`, e o ramo ficaria morto. O resultado no log é o mesmo.
   - Fonte: `grep` de `@Path` em `src/main/java` e o pedido, que manda avaliar o ramo.
2. **Teste do filtro**
   - Opções: (a) manter o parametrizado só com `id`; (b) um `@Test` com `id` e `groupId`.
   - Escolhida: b, com o nome `putsTheKeysOfTheDirectoryRouteInTheMdcUntilTheResponse`.
   - Por quê: um caso só dispensa a parametrização, e os dois parâmetros são os da rota do diretório. O caso `workspaceId` saiu porque a rota deixou de existir.
   - Fonte: o pedido, que manda manter essa prova.
3. **Posição e ordem no OpenAPI**
   - Opções: (a) trocar só o nome, no lugar; (b) mover o bloco e pôr `groupId` antes de `id`.
   - Escolhida: b.
   - Por quê: os contratos gerados trazem os caminhos em ordem alfabética, e os parâmetros de caminho também (`boardId` antes de `workspaceId`).
   - Fonte: `openapi/openapi.yaml` de `board`, `process`, `run`, `task` e do próprio `access`.
4. **Regra do `AGENTS.md`**
   - Opções: (a) apagar a linha; (b) reescrevê-la com a decisão nova.
   - Escolhida: b.
   - Por quê: ela mandava usar `{workspaceId}` em recurso novo, o contrário do decidido. Era de hoje e ainda sem commit.
   - Fonte: `git diff HEAD` do arquivo.

## Conferido por leitura

- Nenhum `{workspaceId}` em `apps/backend/access` nem na seção do `access` do guia de permissões.
- O OpenAPI de antes e o de agora são iguais fora do nome, da posição e da ordem dos parâmetros (comparação do YAML por script).
- Os caminhos do `serverless.yml` e os do OpenAPI são os mesmos.
- A lista do `git status --short` é igual à de antes da troca.

## Não conferido

- Compilação, testes, Spotless e Biome.
- O OpenAPI contra o gerado pelo build: a ordem dos parâmetros é a observada nos outros contratos.
- A implantação no Floci e o smoke.

Cópia dos arquivos antes da troca: `/tmp/claude-backups/20261224_184522/`.
