# Retorno do qa: último espaço por pessoa (#365, `access`)

Testes vermelhos escritos. **Nada foi compilado nem executado** (Gradle é de quem orquestra). Até as assinaturas abaixo existirem, o `src/test` de `access` e de `access-core` não compila, inclusive os testes da #325.

## Arquivos

Caminho base: `apps/backend/access/`.

- Novos no núcleo (`core/src/test/java/dev/processplatform/access/core/`): `domain/model/RecentWorkspaceListTest.java`, `application/service/{InMemoryRecentWorkspaces,SaveRecentWorkspaceTest,ListRecentWorkspacesTest}.java`.
- Novos na aplicação (`src/test/java/dev/processplatform/access/adapters/`): `in/rest/RecentWorkspacesResourceTest.java`, `out/persistence/{InMemoryRecentWorkspaces,DynamoRecentWorkspacesTest,FlociRecentWorkspacesTest}.java`.
- Alterados: `in/rest/PermissionMatrixTest.java` (linha da rota nova e troca de `{workspaceId}` no caminho) e `in/rest/MeResourceTest.java` (`401` sem token).

## Assinaturas que o backend precisa criar

Pacote base `dev.processplatform.access`.

```java
// core.domain.model
public record RecentWorkspaceList(List<WorkspaceId> ids) {
  public static RecentWorkspaceList none();
  public RecentWorkspaceList opened(WorkspaceId workspace);      // na frente, sem repetir, até 5
  public List<WorkspaceId> among(Set<WorkspaceId> reachable);    // mesma ordem
}

// core.domain.port.out
public interface RecentWorkspaces {
  Uni<RecentWorkspaceList> of(PersonId person);                  // none() quando não há item
  Uni<Void> open(PersonId person, WorkspaceId workspace, NewReceipt receipt);
}

// core.application.service
public final class SaveRecentWorkspace {
  public record Command(Actor actor, WorkspaceId workspace) {}
  public SaveRecentWorkspace(ResolveGrants resolveGrants, RecentWorkspaces recents, Receipts receipts);
  public Uni<Replayable<Void>> execute(Command command, CommandKey key);
}
public final class ListRecentWorkspaces {
  public ListRecentWorkspaces(RecentWorkspaces recents);
  public Uni<List<WorkspaceId>> execute(PersonId person, List<WorkspaceAccess> reachable);
}

// adapters.out.persistence
@ApplicationScoped
public class DynamoRecentWorkspaces implements RecentWorkspaces {
  DynamoRecentWorkspaces(DynamoDbEnhancedAsyncClient client, AccessConfig config);
}
```

Fora das assinaturas, o backend precisa de:

- `MeResponse.recentWorkspaceIds` (`List<String>`, sempre presente) e `PUT /me/recent-workspaces/{workspaceId}` (`204`) no `MeResource`;
- os dois casos de uso em `config/UseCases`;
- o `openapi.yaml`, sem o qual `PermissionMatrixTest.coversEveryOperationOfTheOpenApi` falha;
- a linha INFO `Recent workspace saved workspaceId=<id>` e a medida `WorkspaceSwitches`, só na primeira execução.

## Contrato do adaptador que os testes fixam

- `open`: leitura forte; `TransactWriteItems` com 2 ações, a **lista na posição 0** (`Put` condicional, `pk = PERSON#<id>`, `sk` diferente de `PROFILE`) e o **recibo na 1**.
- Recusa ou disputa no item da lista: relê e regrava. Desiste com `AccessError` `CONFLICT` em no máximo 10 transações.
- Recusa no recibo (sozinha ou junto com a da lista): `ReceiptContended`, sem nova tentativa.
- O formato do item (`sk`, atributos) é livre: os testes leem o gravado de volta com `of`.

## Falha esperada

Com as assinaturas existindo e sem comportamento (`opened` devolve a lista igual, `among` vazio, `open` e `execute` vazios, sem rota):

| Teste                                                      | Falha esperada                                                                                                    |
| ---------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| `RecentWorkspaceListTest` (4)                              | lista vazia ou igual à entrada                                                                                    |
| `SaveRecentWorkspaceTest` (11)                             | lista não gravada, sem recibo, sem `NOT_FOUND`, sem `KEY_REUSED`, sem `ReceiptContended`                          |
| `ListRecentWorkspacesTest`                                 | `leavesOutWhatThePersonNoLongerReaches` falha; `listsNothingBeforeTheFirstChoice` pode **passar** com o esqueleto |
| `DynamoRecentWorkspacesTest`                               | nenhuma transação enviada; `listsNothingForWhoNeverChose` pode **passar**                                         |
| `RecentWorkspacesResourceTest`                             | `404` da rota ausente no lugar de `204`, `400`, `409`; `recentWorkspaceIds` ausente                               |
| `MeResourceTest.rejectsTheChoiceOfAWorkspaceWithoutAToken` | `404` no lugar de `401` (**não conferido** como o Quarkus responde rota ausente sem token)                        |
| `PermissionMatrixTest.coversEveryOperationOfTheOpenApi`    | linha sem operação no OpenAPI                                                                                     |
| `FlociRecentWorkspacesTest` (tag `floci`)                  | lista vazia no lugar de 5                                                                                         |

## Decisões

1. **Onde o teto e a ordem moram.** Opções: no adaptador; num modelo do domínio. Escolhida: `RecentWorkspaceList`, porque a regra é de negócio e o substituto e o Dynamo a reaproveitam (`services-java`, "a regra de negócio fica no `domain/model`").
2. **Forma da porta.** Opções: `of` + `save(lista, versão)` com a retentativa no caso de uso; `open(pessoa, espaço, recibo)` com a retentativa no adaptador. Escolhida: a segunda, porque a porta fala a língua do domínio e a condição de versão é detalhe do DynamoDB.
3. **O que é "alcança".** Escolhida: o mesmo critério do `GET /me`: vínculo não pendente em espaço não excluído, ou administrador da plataforma em espaço existente (`Grants.java:50-57`, `ListJoinedWorkspaces`, `ResolveGrants`). O `403` do `ResolveGrants` vira `404 not_found` nesta rota (pedido).
4. **Repetição depois de perder o acesso.** Escolhida: `204` sem efeito, pela entrada 53 ("o recibo sem resposta sai direto"). A entrada 53 cita as exclusões; apliquei à rota porque ela também não tem resposta nem passo externo.
5. **Filtro da leitura.** Opções: o caso de uso reler os espaços; receber os que o `/me` já calculou. Escolhida: receber `List<WorkspaceAccess>`, sem leitura repetida.
6. **Concorrência.** Opções: só o substituto em memória; adaptador com `MockedDynamo` e um teste `floci`. Escolhida: a segunda, porque o substituto só prova a si mesmo. A limitação de 10 tentativas é teto de teste; o número exato é do backend.

## Para quem orquestra

- **Conflito de convenção:** o `access/AGENTS.md` pede `{id}` em "toda rota de um workspace", e o pedido diz `/me/recent-workspaces/{workspaceId}`. Segui o pedido. Nenhum teste depende do `workspaceId` no contexto do log (o teste confere a mensagem). Se o nome mudar, mudam a linha da matriz e o `openapi.yaml`. O `RequestCapture` leva `{id}` ao log; o backend precisa conferir o que leva nesta rota.
- **Em aberto, sem teste:** limpeza do item da pessoa (nenhuma fonte pede; o espaço excluído só some na leitura).
- **BFF:** os testes já existem (`cmd/backoffice-bff/recent_workspaces_test.go`); não escrevi outros.
- **devops:** nada novo visto. A política já tem `GetItem` e `PutItem` (`infra/terraform/envs/local/access/main.tf:169-170`), que cobrem o `Put` dentro da transação (**não conferido** na implantação).

## O que não rodou e o que rodar

Nada rodou. Um por vez, com `heavy-run` e a trava:

```bash
./gradlew --no-daemon :access:spotlessApply :access-core:spotlessApply
./gradlew --no-daemon :access-core:test
./gradlew --no-daemon :access:test
./gradlew --no-daemon :access:flociTest   # no fim, com o Floci de pé
```

O nome do projeto `:access-core` segue o `access/AGENTS.md`; se o caminho Gradle for `:access:core`, **não conferi**.
