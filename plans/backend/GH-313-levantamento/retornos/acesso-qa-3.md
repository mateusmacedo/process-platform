# Retorno do qa: passo 3, os cinco serviços dizem o que o acesso respondeu

Nada foi compilado nem rodado: nem Gradle, nem `spotlessApply`. As falhas previstas abaixo saem da leitura do código.

## Arquivos

Todos sob `apps/backend/`, só em `src/test`.

| Arquivo                                                                                                           | Situação |
| ----------------------------------------------------------------------------------------------------------------- | -------- |
| `{board,process,run,integration}/…/adapters/in/rest/AccessFailureRoutesTest.java`                                 | novo     |
| `task/…/adapters/in/rest/AccessFailureRoutesTest.java`                                                            | novo     |
| `task/…/adapters/in/rest/{AccessRefusedConnectionTest,FailingAccessServer,FailingAccessProfile,AccessLines}.java` | novos    |
| `{board,integration,process,run,task}/…/adapters/out/rest/AccessGrantsTest.java`                                  | alterado |

Não há arquivo novo em `packages/rest-errors/src/test` nem em `packages/outbox/src/test` (ver "O que ficou sem teste").

## Testes e o que dão hoje

### `board`, `process`, `run` e `integration`: `AccessFailureRoutesTest`

O `access` falso é o `AccessClient` do Mockito.

| Teste                                                     | Hoje     | Por quê                                              |
| --------------------------------------------------------- | -------- | ---------------------------------------------------- |
| `answers401WhenTheSessionNoLongerHoldsAtTheAccess`        | vermelho | sai `500 internal` no lugar de `401 unauthenticated` |
| `answers403WithTheCodeOfTheAccessForADeactivatedPerson`   | vermelho | sai `500` no lugar de `403 person_inactive`          |
| `answers503AfterAskingAgainWhenTheAccessStaysUnavailable` | vermelho | sai `500` no lugar de `503 access_unavailable`       |

Forma da falha simulada:

- `401` e `503`: `new WebApplicationException(status)`, sem corpo.
- `403`: `WebApplicationException` sobre um `Response` do Mockito, com `getStatus`, `getStatusInfo`, `hasEntity`, `bufferEntity`, `getEntity` (texto JSON) e `readEntity(Class)` (texto, ou o tipo pedido, lido pelo Jackson). `readEntity(GenericType)` não está simulado.

No `integration`, o perfil `RealGrants` tira o `InMemoryGrants` (`quarkus.arc.exclude-types`), no molde do `TracedProfile` de `integration/…/adapters/in/rest/TracingTest.java`.

### `task`: cliente REST de verdade, contra um `access` falso por HTTP

| Teste (cenários)                                                   | Hoje             | Status e `code` esperados                                     | Perguntas    |
| ------------------------------------------------------------------ | ---------------- | ------------------------------------------------------------- | ------------ |
| `passesTheRefusalOnAndAsksOnce` (`401`, `inactive`, `404`)         | vermelho (`500`) | `401 unauthenticated`, `403 person_inactive`, `403 forbidden` | 1            |
| `answersUnavailableForAServerFailure` (`500`, `502`, `503`, `504`) | vermelho (`500`) | `503 access_unavailable`                                      | 1, 2, 2, 2   |
| `answersUnavailableWhenNoAnswerArrives` (`dropped`, `slow`)        | vermelho (`500`) | `503 access_unavailable`                                      | 2, 1         |
| `answersUnavailableForAnUnreadableAnswer`                          | vermelho (`500`) | `503 access_unavailable`                                      | não afirmado |
| `AccessRefusedConnectionTest`                                      | vermelho (`500`) | `503 access_unavailable`                                      | não medido   |

Nos testes de rota dos cinco também se confere:

- `error.requestId` igual ao `X-Request-Id` enviado ao serviço;
- corpo sem a mensagem do `access` (`segredo-do-access`) e, no `404`, sem `identity_not_found`;
- em `503`: uma só linha WARN `Access unavailable`, com `service=`, `reason=` e o `requestId` (no texto ou no MDC), sem `Bearer`, sem `request_failed`, e uma medida `AccessUnavailable`;
- em `401`, `403` e `404`: uma medida `RequestRefusals`, nenhuma `AccessUnavailable` e nenhuma linha.

### `AccessGrantsTest` dos cinco

Estes testes fixavam o comportamento antigo (`IllegalStateException`, que vira `500`). Troquei só a asserção de tipo: a falha não pode ser `IllegalStateException`. A causa continua exigida (`getCause()`), e as contagens da #332 não mudaram. Três testes mudaram de nome, porque o nome antigo dizia "erro interno".

| Serviço                           | Teste                                                                                                                                                                                                                                          | Hoje     |
| --------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------- |
| `board`                           | `keepsTheFailureOfTheQueryAsTheCause`                                                                                                                                                                                                          | vermelho |
| `board`, `process`, `run`, `task` | `givesUpWhenTheAccessStaysWithoutAnswering`                                                                                                                                                                                                    | vermelho |
| `board`, `process`, `run`, `task` | `doesNotRepeatWhatTheAccessRefused`                                                                                                                                                                                                            | vermelho |
| `process`, `run`, `task`          | `keepsTheFailureOfTheAccessAsTheCause`                                                                                                                                                                                                         | vermelho |
| `integration`                     | `aFailureOfAccessIsNotAnInternalFailure`                                                                                                                                                                                                       | vermelho |
| `integration`                     | `aFailureIsRepeatedOnlyWhenAccessDidNotAnswer` (503, 401, 403, 404)                                                                                                                                                                            | vermelho |
| `board`                           | `keepsOnlyTheBoardPermissionsOfTheWorkspaceAsked`, `asksWithTheBearerOfThePersonWhoCalled`, `givesNoPermissionInAWorkspaceThePersonDoesNotJoin`, `asksTheAccessOnlyOncePerRequest`, `asksAgainWhenTheAccessDoesNotAnswer`                      | verde    |
| `integration`                     | `grantsTheManagePermissionOfTheWorkspaceOnly`, `aPersonWithoutTheWorkspaceHasNoPermission`, `theSameRequestAsksAccessOnce`, `asksAgainWhenAccessDoesNotAnswer`                                                                                 | verde    |
| `process`                         | `givesTheMachineClientOnlyTheReadingItsScopeAllowsWithoutTheAccess`, `translatesThePermissionsOfThePersonInTheWorkspace`, `givesNoPermissionToAWorkspaceTheyDoNotJoined`, `asksTheAccessOncePerRequest`, `asksAgainWhenTheAccessDoesNotAnswer` | verde    |
| `run`, `task`                     | `translatesThePermissionsOfThePersonInTheWorkspace`, `givesNoPermissionToAWorkspaceTheyDoNotJoin`, `asksTheAccessOncePerRequest`, `asksAgainWhenTheAccessDoesNotAnswer`                                                                        | verde    |

`board/…/AccessGrantsSignedOutTest.java` já estava na worktree e não mudou.

## Comando para rodar

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon --continue \
  :board:test --tests "*AccessFailureRoutesTest" --tests "*AccessGrants*Test" \
  :integration:test --tests "*AccessFailureRoutesTest" --tests "*AccessGrantsTest" \
  :process:test --tests "*AccessFailureRoutesTest" --tests "*AccessGrantsTest" \
  :run:test --tests "*AccessFailureRoutesTest" --tests "*AccessGrantsTest" \
  :task:test --tests "*AccessFailureRoutesTest" --tests "*AccessRefusedConnectionTest" --tests "*AccessGrantsTest"'
```

Antes, `spotlessApply` nos cinco: a formatação foi escrita à mão.

## Troca de código que derruba cada proteção

Vale para o código que ainda será escrito. Nenhuma sabotagem foi aplicada.

| Troca                                                        | Quem cai                                                     |
| ------------------------------------------------------------ | ------------------------------------------------------------ |
| `AccessGrants` voltar a lançar `IllegalStateException`       | rotas do serviço e `AccessGrantsTest`                        |
| `403` sair sempre como `forbidden`                           | `…ForADeactivatedPerson`, cenário `inactive`                 |
| `404` sair como `404` ou com `identity_not_found`            | cenário `404`                                                |
| `401` virar `503`                                            | testes de `401`                                              |
| tirar o `askedAgain`, ou traduzir antes dele                 | contagem 2 (`503`, `502`, `504`, `dropped`)                  |
| repetir `500` ou prazo estourado                             | contagem 1 (`500`, `slow`)                                   |
| tratar só `WebApplicationException`                          | `dropped`, `slow`, `unreadable`, conexão recusada            |
| não contar a medida, ou um serviço sem o contador            | testes de `503`                                              |
| contar `AccessUnavailable` ou registrar a linha numa recusa  | testes de `401`, `403`, `404`                                |
| registrar a linha em dois pontos, ou também `request_failed` | testes de `503`                                              |
| repassar a mensagem ou o `requestId` do `access`             | corpo sem `segredo-do-access` e `requestId` igual ao enviado |

## O que ficou sem teste

### `packages/rest-errors`: assinatura proposta

Não há gancho existente: `CommonErrorMapper.unexpected` devolve a `WebApplicationException` como veio (`CommonErrorMapper.java:41-43`), e a tradução nasce em tipos que não existem. Um teste que os citasse derrubaria o `compileTestJava` do módulo. Assinatura proposta, a partir da seção 4.1 do desenho:

```java
public final class AccessFailures {
  public static Throwable translated(Throwable failure);
}

public class AccessRefused extends RuntimeException;

public interface AccessFailureCounter {
  void countUnavailable(String reason);
}

@ServerExceptionMapper
public Response refused(AccessRefused refused, HttpHeaders headers);
```

O nome do método do contador e o da classe do mapper são proposta minha; o desenho só dá `AccessFailures.translated`, `AccessRefused` e `AccessFailureCounter` (`desenho-acesso.md`, seções 4.1 e 6). `translated(Throwable)` não recebe o nome de quem chama, que a linha `service=` pede: ele vem de `quarkus.application.name` (os testes esperam `board`, `integration`, `process`, `run` e `task`) ou entra na assinatura; o backend escolhe.

`translated` preserva a falha original em `getCause()` (os `AccessGrantsTest` exigem). Com a assinatura entregue sem comportamento, o qa escreve a tabela: `401`, `403` com `code`, `404`, `500`, `502`, `503`, `504`, `ConnectException`, `IOException`, `TimeoutException`, `ProcessingException`, corpo com `requestId`, e a linha de log.

### Outros

- `packages/outbox`: a constante `AccessUnavailable` é provada pela linha EMF nos serviços, e não por teste próprio.
- "Sem token no log": checagem fraca. O teste só recusa a palavra `Bearer` na linha; sob `@TestSecurity`, não conferi que valor `getRawToken()` devolve.
- "Sem corpo do pedido no log": sem prova, porque os pedidos dos testes são `GET`, sem corpo. O que se prova é que a mensagem do corpo de resposta do `access` não entra na linha (só no `task`) nem na resposta.
- Mensagem do `403`: o desenho não diz qual é, e nenhum teste afirma o texto.
- `403` com corpo ilegível: a tabela não diz se é `403` ou `503` (a linha "corpo ilegível" está no grupo do `503`, mas o status é `403`). Sem teste; o backend ou o arquiteto decide.

## Pontos que o desenho deixou como "não conferido"

- **Registro do `CommonErrorMapper`:** nenhum serviço o registra à mão. Os cinco só declaram `implementation project(':rest-errors')` (`board/build.gradle:31`, `integration/build.gradle:32`, `process/build.gradle:45`, `run/build.gradle:32`, `task/build.gradle:32`), e a lib traz `packages/rest-errors/src/main/resources/META-INF/beans.xml`, que a faz ser indexada. Os `ErrorMapper` dos serviços pegam só os tipos do próprio domínio (e `InvalidContract` no `process`), sem supertipo que roube o `AccessRefused`.
- **O `/me` chega ao `404`?** Sim, só para quem ainda não está na tabela. `MeResource.me()` chama `Caller.refreshedPerson()` (`Caller.java:48-50`), que chama `RefreshProfile.execute` e `IdentifyPerson.identify`. Sem registro, `register` chama `profileOf`; `CognitoIdentityAdministration.java:98-108` passa a falha por `translated`, que troca `UserNotFoundException` por `identityNotFound` (`:264-274`), e o `access/…/ErrorMapper.java:52` devolve `404`. Para quem já está na tabela, `RefreshProfile.java:54-57` engole o `IDENTITY_NOT_FOUND` e responde com o cadastro guardado.

## Para o backend e quem orquestra

- **`AccessPeople` fica de fora do desenho** (`board/…/adapters/out/rest/AccessPeople.java` e o do `task`): faz a mesma troca por `IllegalStateException`. Atribuir um cartão ou uma tarefa com o `access` fora continua em `500`. Recomendo incluir no passo 3, com a mesma `translated`. Sem teste novo.
- **Consumidores de fila (4.2):** não escrevi teste. Nenhum usa `AccessGrants`; os do pacote 1 não mudam neste passo, e o `run/worker` depende da Q5.

## Decisões

| Questão                                                                                         | Opções                                                                                                   | Escolhida | Por quê                                                                                                                 | Fonte                                                             |
| ----------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- | --------- | ----------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------- |
| Testes em `rest-errors` sem os tipos                                                            | (a) reflexão; (b) citar os tipos; (c) propor a assinatura                                                | c         | é o que o pedido manda; (a) amarra o teste a detalhe do mapper, (b) não compila                                         | `pedidos/acesso-qa-3.md`, "Limites"                               |
| Onde provar a tabela inteira                                                                    | (a) nos cinco; (b) três casos nos cinco e a tabela no `task`                                             | b         | a tradução mora na lib; o `task` já tem `access` por HTTP e cliente de verdade                                          | `UnansweredQueries.java:52-57`; `FakeAccessServer.java` do `task` |
| Falso do `board`, `process`, `run` e `integration`                                              | (a) Mockito, como hoje; (b) HTTP em todos                                                                | a         | o pedido manda usar o falso do serviço                                                                                  | `pedidos/acesso-qa-3.md`, "O que entregar"                        |
| Falso do `task`                                                                                 | (a) estender o `FakeAccessServer`; (b) um servidor de falhas à parte                                     | b         | o atual serve a correlação de pedidos e ficaria com cenários que ela não usa                                            | `task/…/FakeAccessServer.java`                                    |
| `integration` sem `access` falso na REST                                                        | (a) falhar o `InMemoryGrants`; (b) perfil que o tira                                                     | b         | (a) não passa pelo `AccessGrants`                                                                                       | `integration/…/TracingTest.java`, `TracedProfile`                 |
| `AccessGrantsTest` antigos                                                                      | (a) deixar quebrar no verde; (b) ajustar já                                                              | b         | fixavam o `500` que o passo remove; a refatoração não muda teste                                                        | `desenho-acesso.md`, 4.1                                          |
| Contagem de perguntas com corpo ilegível                                                        | (a) 1; (b) 2; (c) não afirmar                                                                            | c         | o `UnansweredQueries` repete `IOException`, e não conferi que exceção o cliente entrega nesse caso                      | `UnansweredQueries.java:56`                                       |
| `requestId` na linha                                                                            | (a) exigir no texto; (b) texto ou MDC                                                                    | b         | o desenho lista o campo sem dizer onde                                                                                  | `desenho-acesso.md`, seção 6                                      |
| Causa na falha traduzida (`AccessGrantsTest`)                                                   | (a) exigir `getCause()`; (b) só o tipo                                                                   | a         | os testes já exigiam, e o motivo do log sai da falha original                                                           | `AccessGrantsTest` dos cinco                                      |
| Exceção qualquer (`IllegalArgumentException` no `integration`, `RuntimeException` no `process`) | (a) sai como indisponível, nunca `IllegalStateException`; (b) passa adiante como `500`; (c) tirar o caso | a         | a 4.1 lista "exceção" como motivo, mas não tem linha para falha desconhecida; é leitura minha, a confirmar pelo backend | `desenho-acesso.md`, 4.1 e 6                                      |
