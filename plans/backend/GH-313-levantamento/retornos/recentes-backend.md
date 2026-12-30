# Retorno do backend: os últimos espaços da pessoa (#365, `access` e BFF)

Código de produção escrito no `access` (núcleo, adaptador, REST) e no BFF. **O Java não foi compilado nem testado** (Gradle é de quem orquestra). O `go test` do BFF rodou: **um teste antigo falha e outro espera o `openapi.yaml`** (ver abaixo).

## Arquivos

`apps/backend/access/`:

- Novos: `core/src/main/java/.../core/domain/model/RecentWorkspaceList.java`, `core/.../domain/port/out/RecentWorkspaces.java`, `core/.../application/service/{SaveRecentWorkspace,ListRecentWorkspaces}.java`, `src/main/java/.../adapters/out/persistence/DynamoRecentWorkspaces.java`.
- Alterados: `adapters/in/rest/{MeResource,MeResponse}.java`, `adapters/out/persistence/AccessTable.java`, `config/UseCases.java`.

`apps/backend/backoffice-bff/`: `internal/access/client.go`, `internal/core/session.go`, `cmd/backoffice-bff/{auth,access_routes}.go`.

O `scripts/smoke-local.sh` do BFF já aparecia modificado e não é meu. O `openapi.yaml` do `access` não foi editado.

## O que ficou

- `PUT /me/recent-workspaces/{id}`: `204`; `404 not_found` igual para o que não existe, o excluído, o convite pendente e o de outras pessoas; `400` sem chave; `409` para a chave reusada (o hash leva método, caminho e corpo, `IncomingRequest.java`).
- `GET /me` leva `recentWorkspaceIds`, filtrado pelos mesmos espaços da resposta, sem leitura extra deles.
- Item `PERSON#<id>` / `RECENT_WORKSPACES`, com `workspaceIds` (lista) e `version`.
- BFF: repassa a rota; `GET /auth/session` leva `recentWorkspaceIds`, sempre lista (`[]` quando não há).
- Observabilidade: INFO `Recent workspace saved workspaceId=<id>` e a medida `WorkspaceSwitches` (sem dimensão de pessoa nem de espaço), só na primeira execução; a repetição sai na linha e na medida que já existem (`operation=save_recent_workspace`); a recusa é contada em `RequestRefusals` pelo caminho que já existe.

## `RequestCapture` nesta rota

Leva o `{id}` do caminho ao MDC como `workspaceId`, mais o `requestId` como `operationId` (`RequestCapture.java:24,36-50`). Vale também na recusa: um id desconhecido ou alheio, escrito por quem chama, aparece como `workspaceId` no log. Nenhum identificador de pessoa entra.

## Pessoa removida da plataforma

O `access` não apaga pessoa: só desativa (`DeactivatePerson.java`), e os `deleteItem` do serviço são de grupos, papéis e vínculos. O item da lista **fica**, como o `PROFILE` e o `IDENTITY`. A pessoa desativada recebe `403` em qualquer rota (`apps/backend/access/README.md:46`), então a lista não é lida. Se um dia a pessoa for apagada, o item entra na mesma remoção.

## Testes do BFF

Rodado pelo `heavy-run`. Passam os dois testes novos (`recent_workspaces_test.go`), os pacotes `internal/*`, e o `gofmt -l` sai vazio.

Falham dois em `cmd/backoffice-bff`:

1. `TestAccessRoutesSeguemOContratoDoAccess` (`access_directory_test.go:64`): a rota não está no `openapi.yaml` do `access`. **Esperado**: passa depois da geração.
2. `TestSessionDevolveAAutorizacaoQueOAccessInforma` (`auth_test.go:130-145`): **teste desatualizado, para o qa**. Ele compara o corpo inteiro da sessão sem `recentWorkspaceIds`, e o teste novo exige `[]` quando o `access` não informa nada. Os dois não cabem juntos. Correção: acrescentar `,"recentWorkspaceIds":[]` ao `want`.

`go vet ./...` rodou junto, na primeira tentativa de `./cmd/...`; a saída dele não foi conferida em separado.

Para rodar, copiei `packages/contracts/telemetry/span-attributes.json` para `packages/go-tracing/` (é o que o `contracts:sync-go` faz; o arquivo é ignorado pelo git) e mandei a cópia para a lixeira depois.

## Sabotagem

Executada no BFF (cada uma desfeita em seguida):

| Mutação                                   | Quem pegou                                       |
| ----------------------------------------- | ------------------------------------------------ |
| tirar a rota `PUT` da lista de repasse    | `TestAccessRoutesRepassamOUltimoEspacoComAChave` |
| devolver `nil` no lugar de `[]`           | `.../sem_o_campo,_lista_vazia`                   |
| não copiar a lista no cliente do `access` | `.../na_ordem_do_access`                         |

No Java, **não rodada** (mutação e teste que deve pegar):

| Mutação                           | Quem deve pegar                                                              |
| --------------------------------- | ---------------------------------------------------------------------------- |
| sem o teto de 5                   | `RecentWorkspaceListTest.keepsOnlyTheFiveNewest`                             |
| sem a conversão de `403` em `404` | `SaveRecentWorkspaceTest.answersNotFoundForAWorkspaceOfOtherPeople`          |
| sem o filtro `among`              | `ListRecentWorkspacesTest.leavesOutWhatThePersonNoLongerReaches`             |
| gravar sem condição               | `DynamoRecentWorkspacesTest.writesTheListInItsOwnItemTogetherWithTheReceipt` |
| sem retentativa                   | `keepsBothWorkspacesWhenAnotherTabWroteFirst`                                |
| retentar também o recibo recusado | `readsARefusedReceiptAsAnotherAttemptWithoutTryingAgain`                     |
| leitura fraca                     | `readsTheListWithAStrongReadBeforeWritingIt`                                 |
| log e medida também na repetição  | `logsAndMeasuresTheChoiceOnceWithoutThePerson`                               |

## Decisões

1. **Forma da repetição.** Opções: `KeyedCommand.run` (confere a permissão atual) ou `runWithoutResponse`. Escolhida: a segunda, porque não há resposta a proteger (entrada 53; decisão 4 do qa; `KeyedCommand.java`).
2. **Leitura do `of`.** Opções: eventual (metade do custo) ou forte. Escolhida: forte, porque o `GET /me` vem logo depois do `PUT`.
3. **Retentativa da lista.** Opções: imediata; com pausa crescente e sorteio. Escolhida: 9 retentativas (10 transações), pausa de 10 a 100 ms e sorteio de 0,5, pela `senior-engineering` (seção 4); o teto de 10 é o do teste. Esgotada, responde `409 conflict`.
4. **O que se retenta.** Recusa da condição da lista e disputa de transação; recibo recusado ou disputado vira `ReceiptContended` sem nova tentativa (`ReceiptWrites.settling`); qualquer outra falha sobe como veio.
5. **Onde o log e a medida moram.** Opções: método novo no `KeyedRequests`; na própria rota. Escolhida: na rota (`MeResource`), que é a única que os usa; as chaves da rota são lidas na entrada, como o `DirectoryLog` faz.
6. **Lista no BFF.** Opções: filtrar pelos `workspaces` no BFF; repassar. Escolhida: repassar, porque quem decide o alcance é o `access` (rule `services-bff`).

## Para quem orquestra

```bash
./gradlew --no-daemon :access:spotlessApply :access-core:spotlessApply
./gradlew --no-daemon :access-core:test
./gradlew --no-daemon :access:test      # o teste gera o openapi.yaml, conforme o build
./gradlew --no-daemon :access:flociTest # no fim, com o Floci de pé
```

- Gerar o `openapi.yaml` (`PermissionMatrixTest.coversEveryOperationOfTheOpenApi` e o teste de contrato do BFF dependem dele) e conferir nele o `404` do `PUT`: a classe `MeResource` já declara um `404` com outro texto, e a anotação do método deve prevalecer (**não conferido**). Não conferi como o arquivo é gerado.
- Fora dos meus arquivos: o `apps/backend/access/README.md` pede a rota nova e o item `RECENT_WORKSPACES` na tabela de Dados (perto das linhas 104-106). O OpenAPI do BFF não muda (`/auth/session` fica fora dele).
- devops: nenhuma permissão nova vista; `GetItem` e `PutItem` já estão em `infra/terraform/envs/local/access/main.tf:169-170` (**não conferido** na implantação).
