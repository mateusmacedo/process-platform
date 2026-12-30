# Retorno do qa: permissão das sugestões (#276, passo 1.4.3)

Nada foi compilado nem rodado: o Gradle é de quem orquestra. A releitura foi feita contra o código, sem compilador.

## Arquivos alterados

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/SuggestionPermissionTest.java` (novo)
- `apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/ValueObjectsTest.java` (18 para 20 e um teste novo)
- `apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/PermissionsResourceTest.java`
- `packages/process-document/src/test/java/dev/processplatform/process/document/CandidatesDocumentTest.java` (um teste novo)

## Comandos (um por vez)

```sh
./gradlew --no-daemon :access-core:test --tests '*ValueObjectsTest'
./gradlew --no-daemon :access:test --tests '*PermissionsResourceTest'
./gradlew --no-daemon :assistance-core:test --tests '*SuggestionPermissionTest'
./gradlew --no-daemon :process-document:test --tests '*CandidatesDocumentTest'
```

Nomes dos projetos conferidos no `settings.gradle`.

## Falha esperada antes do código

| Teste                                                                        | Hoje                                           | Depois só das constantes                   |
| ---------------------------------------------------------------------------- | ---------------------------------------------- | ------------------------------------------ |
| `ValueObjectsTest.permissionCodesAreTheContractOfTheCatalog`                 | vermelho: 20 x 18                              | não se aplica (catálogo do `access`)       |
| `ValueObjectsTest.theCatalogAndTheAdministratorHoldTheSuggestionPermissions` | vermelho: `assertTrue`                         | não se aplica                              |
| `PermissionsResourceTest.listsTheWholeCatalog`                               | vermelho: `hasItems`                           | não se aplica                              |
| `SuggestionPermissionTest.whoMaySeeReadsTheSuggestionOfAnotherPerson`        | vermelho: "falta a permissão suggestions:read" | vermelho: `assertDoesNotThrow` (NOT_FOUND) |
| `...whoMaySeeAndManageCancelsTheSuggestionOfAnotherPerson`                   | vermelho: "falta a permissão"                  | vermelho: `assertDoesNotThrow` (NOT_FOUND) |
| `...whoOnlySeesDoesNotCancel...`                                             | vermelho: "falta a permissão"                  | verde (guarda)                             |
| `...whoOnlyManagesNeitherReadsNorCancels...`                                 | vermelho: "falta a permissão"                  | verde (guarda)                             |
| `...bothPermissionsNeverReachTheSuggestionOfAnotherWorkspace`                | vermelho: "falta a permissão"                  | verde (guarda)                             |
| `...bothPermissionsDoNotReplaceThePermissionOfTheIntent`                     | vermelho: "falta a permissão"                  | verde (guarda)                             |
| `CandidatesDocumentTest.theEmptyListIsNotTheMissingFieldInANewDocument`      | verde (guarda de regressão)                    | verde                                      |

Papel sem as duas permissões: já coberto, verde, por `ReadSuggestionTest.hidesTheSuggestionOfAnotherPerson` e `CancelSuggestionTest.hidesTheSuggestionOfAnotherPerson`.

## Assinatura que o backend precisa entregar

No `AssistancePermission` do núcleo do `assistance`, com estes códigos (os testes procuram pelo código, e não pelo nome da constante):

```java
READ_SUGGESTIONS("suggestions:read"),
MANAGE_SUGGESTIONS("suggestions:manage");
```

## Bloco pronto: registro do cancelamento por outra pessoa (não gravado)

O núcleo não tem porta de log, e o adaptador REST das sugestões ainda não existe (`assistance/src/main` só tem `HelloResource` e `UseCases`). Proposta de assinatura, sem texto possível por construção:

```java
package dev.processplatform.assistance.core.domain.port.out;

public interface CancellationLog {
  void cancelledByAnother(WorkspaceId workspace, SuggestionId suggestion,
      PersonId cancelledBy);
}
```

`CancelSuggestion(Grants, SettingsStore, Suggestions, CancellationLog, Clock)`. Entregue a assinatura, o qa atualiza os dois `new CancelSuggestion` dos testes e acrescenta ao `SuggestionPermissionTest`:

```java
  private final List<String> logged = new ArrayList<>();
  private final CancelSuggestion cancel = new CancelSuggestion(scenario.grants,
      scenario.store, scenario.store,
      (workspace, suggestion, person) -> logged.add(
          workspace.value() + " " + suggestion.value() + " " + person.value()),
      scenario.clock);

  @Test
  void recordsWhoCancelledTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    actAsBruno(AssistancePermission.UPDATE_PROCESSES, permission(READ),
        permission(MANAGE));

    awaitResult(cancelling(Scenario.WORKSPACE, pending));

    assertEquals(List.of(Scenario.WORKSPACE.value() + " "
        + pending.id().value() + " " + FakeGrants.BRUNO.value()), logged);
  }

  @Test
  void recordsNothingWhenTheOwnerCancels() {
    awaitResult(cancelling(Scenario.WORKSPACE, scenario.pending()));

    assertEquals(List.of(), logged);
  }
```

O teste da linha de log em si (sem o texto "Acima de R$ 5.000") fica para o passo que criar o adaptador REST. Sem ele, o critério de observabilidade não está provado.

## Decisões

1. **Recusa de quem não é dono** (só ver e tenta cancelar; só cancelar; sem a permissão da intenção). Opções: `NOT_FOUND`; `FORBIDDEN`. Escolhida: `NOT_FOUND`, porque o `backend-276-permissao.md` (item 2) pede "a mesma resposta de hoje, sem revelar que a sugestão existe". Ressalva: quem tem `suggestions:read` já sabe que ela existe.
2. **Constante ausente**. Opções: deixar os testes fora do disco; referenciar a constante (quebra a compilação); procurar pelo código e falhar com `Assertions.fail`. Escolhida: a terceira, que compila hoje e falha em asserção.
3. **Registro do cancelamento**. Opções: porta nova no núcleo; `CancelSuggestion` devolver um relatório, como `AnswerSuggestion` devolve `SuggestionReport` (muda o retorno e os testes atuais); log só no adaptador (o núcleo não diz quem cancelou). Proposta: porta nova. Quem orquestra confirma antes de o backend escrever.
4. **Candidatos**. O `CandidatesDocumentTest` já cobria `read` e `toJson`. O teste novo cobre `newDocument` e `read`, que é o caminho do `SuggestionItems` (linhas 99 e 167).

## Não coberto

- Cancelamento pelo dono não passa a exigir a permissão da intenção: nenhum teste pede isso.
- Cancelamento por outra pessoa com a chave desligada, ou de sugestão já encerrada: as entradas não dizem.
- Papéis padrão: só achei o `Administrador` (`CreateWorkspace.java:42`, com `Permission.all()`). Se o papel já gravado dos espaços existentes recebe as permissões novas não foi conferido nem testado (item 1 do pedido do backend).
- O adaptador que traduz os códigos do `access` para `WorkspaceGrants` ainda não existe.
