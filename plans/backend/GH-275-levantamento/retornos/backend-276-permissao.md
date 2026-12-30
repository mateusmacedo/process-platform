# Retorno do backend: permissões sobre sugestões de outras pessoas (#276, passo 1.4.3)

Nada foi compilado nem rodado: o Gradle e o Spotless são de quem orquestra.

## Atenção antes de rodar

O `CancelSuggestion` passou a devolver `Uni<CancellationReport>` (entrada 80). Por isso o `test` do `assistance-core` **não compila** até o qa ajustar dois arquivos, que eu não editei:

| Arquivo (em `assistance/core/src/test/.../application/service/`) | Troca                                                                |
| ---------------------------------------------------------------- | -------------------------------------------------------------------- |
| `CancelSuggestionTest.java:85-88`                                | o auxiliar `cancel` devolve `awaitResult(...).suggestion()`          |
| `CancelSuggestionTest.java:91`                                   | `Uni<Suggestion> refused` vira `Uni<CancellationReport> refused`     |
| `SuggestionPermissionTest.java:68-69`                            | `Suggestion cancelled = assertDoesNotThrow(...).suggestion();`       |
| `SuggestionPermissionTest.java:118`                              | `cancelling` devolve `Uni<CancellationReport>`                       |
| `SuggestionPermissionTest.java:129`                              | `assertHidden(Uni<?> refused)`, porque recebe leitura e cancelamento |

Import: `dev.processplatform.assistance.core.domain.model.CancellationReport`.

## Forma do relatório

```java
public record CancellationReport(Suggestion suggestion, PersonId cancelledBy) {
  static CancellationReport cancelled(Suggestion suggestion, PersonId cancelledBy);
  static CancellationReport unchanged(Suggestion suggestion);
  public boolean cancelledByAnotherPerson();
}
```

(os dois métodos estáticos são `public`.)

| Caso                                     | `cancelledBy`                 | `cancelledByAnotherPerson()` |
| ---------------------------------------- | ----------------------------- | ---------------------------- |
| O dono cancela                           | o dono                        | `false`                      |
| Outra pessoa, com as permissões, cancela | quem cancelou                 | `true`                       |
| Já tinha desfecho                        | `null`                        | `false`                      |
| Perdeu a corrida (`conclude` falso)      | `null`                        | `false`                      |
| Recusa                                   | não há relatório: `NOT_FOUND` |                              |

A sugestão e o espaço saem de `suggestion().id()` e `suggestion().workspace()`. Testes sugeridos: as quatro primeiras linhas da tabela.

## Arquivos alterados (só `src/main`)

`access`:

- `core/.../domain/model/Permission.java`: `SUGGESTIONS_READ("suggestions:read")` e `SUGGESTIONS_MANAGE("suggestions:manage")`, no fim.

`assistance` (núcleo):

- `domain/model/AssistancePermission.java`: `READ_SUGGESTIONS` e `MANAGE_SUGGESTIONS`; Javadoc corrigido.
- `domain/model/WorkspaceGrants.java`: `holds`.
- `domain/model/Suggestion.java`: `requireOwner` deu lugar a `requireReadableBy`, `requireCancellableBy` e `belongsTo`.
- `domain/model/CancellationReport.java` (novo).
- `application/service/ReadSuggestion.java` e `CancelSuggestion.java`.

## Papel de administração dos espaços que já existem

As permissões **não chegam sozinhas** ao papel `Administrador` já gravado, e não há migração:

- o papel grava a lista de códigos (`access/src/main/java/.../adapters/out/persistence/RoleItem.java:37`) e a relê assim (`:44`);
- `Permission.all()` só entra no papel na criação do espaço (`Role.java:38`, chamado por `CreateWorkspace.java:42`);
- quem administra a plataforma tem tudo em qualquer espaço, inclusive nos antigos (`Grants.java`, `Grants.of`);
- precedente: ADR 0049, linha 30 (`executions:migrate`): sem migração; a permissão é acrescentada pela tela de papéis.

## BFF e contratos

- O BFF só repassa: `backoffice-bff/internal/access/client.go:129` copia as permissões, `cmd/backoffice-bff/auth.go:93-97` as devolve e `access_routes.go:10` faz a ponte de `GET /access/permissions`. Nada mudou.
- `access/openapi/openapi.yaml`: as permissões são `string`, sem enum. Nada mudou.

## Fora do meu escopo (não editei)

| Arquivo                                                                                                                                      | Mudança                                                 | Dono e motivo                                |
| -------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------- | -------------------------------------------- |
| `apps/backend/access/scripts/smoke-local.sh:277,288,294`                                                                                     | 18 vira 20                                              | devops: o smoke falha contra o catálogo novo |
| `apps/backend/access/README.md:21`                                                                                                           | "18 permissões" vira 20                                 | o pedido limita a `src/main` e contratos     |
| `apps/frontend/backoffice/src/shared/api/permission-labels.ts` e o e2e (`support/access-service/access-world.ts`, `support/session-test.ts`) | rótulos e dados das duas permissões                     | frontend e qa                                |
| `docs/guides/permissoes-por-rota.md`                                                                                                         | registrar as duas quando as rotas existirem (passo 1.6) | arquiteto                                    |

## Decisões

1. **Onde mora a regra de quem alcança.** Opções: nos dois casos de uso (repete a regra); em `Suggestion`, recebendo o `WorkspaceGrants`. Escolhida: `Suggestion`, onde já estava o `requireOwner`; a regra de negócio fica no `domain/model` (rule `services-java`).
2. **Recusa de quem não é dono.** `NOT_FOUND` em todos os casos, inclusive sem a permissão da intenção (pedido, item 2; `SuggestionPermissionTest`). O dono sem a permissão da intenção continua com `FORBIDDEN` na leitura, e cancela como antes.
3. **Forma do relatório.** Opções: campos soltos com `boolean` de "outra pessoa"; a sugestão mais `cancelledBy` nulo quando nada foi cancelado, com o "outra pessoa" derivado. Escolhida: a segunda, que não admite estado incoerente; o nulo com `NOTE:` segue o `provider` do `SuggestionReport`. A resposta REST precisa da sugestão, por isso ela vai no relatório; como pode trazer texto, o Javadoc diz que o log leva só identificadores.
4. **Mudança do retorno sem adaptar os testes.** Opções: manter `execute` e criar outro método (fere o "um método público `execute`" e a entrada 80); mudar o retorno e pedir o ajuste ao qa. Escolhida: a segunda.
5. **Onde gravar este retorno.** O pedido diz GH-322 e a mensagem de quem orquestra diz GH-276. Escolhida: GH-276, a mais recente.

## Não coberto

- Linha de log do cancelamento e o teste dela: passo 1.6, com a borda REST (entrada 80). Até lá, o critério de observabilidade não está provado.
- Adaptador que traduz os códigos do `access` para `WorkspaceGrants`: ainda não existe.
- O ADR 0065 não foi editado.

## O que rodar

Um por vez; o último só depois do ajuste do qa.

```sh
./gradlew --no-daemon :access-core:spotlessApply
./gradlew --no-daemon :assistance-core:spotlessApply
./gradlew --no-daemon :access-core:test --tests '*ValueObjectsTest'
./gradlew --no-daemon :access:test --tests '*PermissionsResourceTest'
./gradlew --no-daemon :assistance-core:test
```
