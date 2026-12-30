# Retorno do qa: testes vermelhos dos achados do revisor (M1, M2, M3, L1, L4, L5)

Pedido: `../pedidos/acesso-revisao.md`, parte do qa. Worktree GH-326. Nada em `src/main` foi alterado.

## Arquivos alterados

- **access-core** (`apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/`): `PlatformCommandReplayTest.java`, `InMemoryPeople.java`, `InMemoryIdentityAdministration.java`.
- **access** (`apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/`): `DynamoPeopleTest.java`, `MockedDynamo.java`, `InMemoryPeople.java`.
- **run-worker** (`apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/`): `AccessWaitsTest.java` (novo), `InterpreterWorkflowAccessOutageTest.java`, `EngineActivitiesTest.java`, `InterpreterWorkflowBatchesTest.java`.
- **backoffice**: `apps/frontend/backoffice/src/layout/active-workspace-recent.spec.tsx`.

## O que rodou e o que não rodou

- **Rodou**: só o Vitest de `src/layout/active-workspace-recent.spec.tsx` (pelo `heavy-run`) e o `biome check --write` desse arquivo. Resultado: 2 vermelhos pelo motivo certo e 9 verdes.
- **Não rodou**: nenhum Java (Gradle é de quem orquestra). Não houve compilação, `spotlessApply` nem teste. Toda falha Java abaixo é **esperada por leitura**. `tsc` e `lint` do painel também não rodaram.

## Rodada a pedir

```bash
./gradlew --no-daemon :access-core:test
./gradlew --no-daemon :access:test
./gradlew --no-daemon :run-worker:test
```

Os nomes foram conferidos no `settings.gradle`. Rode o `spotlessApply` dos três antes.

## Assinaturas que o código precisa ganhar

| Onde                               | Assinatura                                                                                                                               | Para quê                                                         |
| ---------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| `People` (porta, `access-core`)    | `Uni<Person> findLatest(PersonId id)`                                                                                                    | leitura forte, usada pelo `reapplied` do `DeactivatePerson` (M1) |
| `DynamoPeople`                     | implementa `findLatest` com `consistentRead(true)`                                                                                       | idem                                                             |
| `DynamoPeople.alreadyLinked`       | sem assinatura nova: o vínculo e a pessoa lidos com leitura forte                                                                        | L4, com e sem recibo                                             |
| `run-worker`, `adapters/in/engine` | `final class AccessWaits` com `AccessWaits(Clock clock)`, `void unanswered(String runId, String reason)` e `void answered(String runId)` | M3                                                               |
| `EngineActivities`                 | 8º parâmetro do construtor: `AccessWaits waits`                                                                                          | M3                                                               |

Os dois `InMemoryPeople` já têm o `findLatest`, sem `@Override`. Depois de a porta ganhar o método, a anotação fica com o qa, na rodada seguinte (é arquivo de teste).

**O que não compila até lá**:

- `access` (testes da aplicação): o `DynamoPeopleTest` chama `people.findLatest`. O conjunto inteiro de testes do módulo para.
- `run-worker`: `AccessWaitsTest`, `InterpreterWorkflowAccessOutageTest`, `EngineActivitiesTest` e `InterpreterWorkflowBatchesTest`.
- `access-core`: compila já; os testes novos falham por asserção.

Para ver o vermelho em execução, o backend entrega primeiro só as assinaturas (regras comuns): `findLatest` chamando `find`, `AccessWaits` vazia e o 8º parâmetro. Com elas, o esperado:

- `readsTheLatestStateOfAPersonWithAStrongRead`: `NullPointerException` (a leitura eventual devolve nada, e o `.active()` cai em nulo);
- `AccessWaitsTest`: `tellsHowManyRunsAreWaiting`, `leavesOutTheRunThatWasAnswered` e `leavesOutTheRunThatStoppedAsking` caem com `NoSuchElementException` (`getFirst()` ou `getLast()` em lista vazia) ou na asserção da quantidade; `repeatsTheLineAtMostOnceEveryFourMinutes` e `startsOverAfterTheLastRunLeaves` caem na asserção; `staysQuietBeforeFourMinutesOfWaiting` **passa** (guarda);
- o teste novo do workflow cai na asserção (`repeated.size() >= 2`).

## Testes e falha esperada

### M1 (`access-core`, `PlatformCommandReplayTest`)

| Teste                                                              | Falha esperada hoje                                           |
| ------------------------------------------------------------------ | ------------------------------------------------------------- |
| `answersUnavailableOnARepeatWhileAReplicaStillSeesThePersonActive` | a repetição responde sucesso em vez de `IDENTITY_UNAVAILABLE` |
| `endsTheSessionsOnARepeatWhileAReplicaStillSeesThePersonActive`    | `signedOut` não contém Caio                                   |

O cenário do revisor numa tentativa só (falha no meio e leitura atrasada em seguida) fica coberto por composição: estes dois, na repetição, mais a guarda `neverAnswersSuccessWhileTheSessionsAreStillOpen`. Os dois ficam na repetição, e não na primeira tentativa, para a correção do L1 não os fazer passar sozinha. No falso, `InMemoryPeople.replicaStillSees(...)` atrasa só o `find`.

`access`: `DynamoPeopleTest.readsTheLatestStateOfAPersonWithAStrongRead` (falha de compilação hoje).

### L1 (`access-core`, mesmo arquivo)

| Teste                                             | Falha esperada hoje                                                 |
| ------------------------------------------------- | ------------------------------------------------------------------- |
| `doesNotCountAsARepeatTheReceiptOfTheSameAttempt` | `countedAsRepeat` vem `true`                                        |
| `neverAnswersSuccessWhileTheSessionsAreStillOpen` | **passa hoje**: é guarda contra corrigir o L1 pulando o `reapplied` |

`InMemoryIdentityAdministration` ganhou `failingOnce` (falha uma vez só).

Quem perde a corrida continua contando como repetição: os testes com `missNext` e `contendNext` do `WorkspaceCommandReplayTest` e vizinhos exigem `replayed(...)`, e têm de seguir verdes com a correção do L1.

### L4 (`access`, `DynamoPeopleTest`)

| Teste                                                      | Falha esperada hoje     |
| ---------------------------------------------------------- | ----------------------- |
| `findsThePersonLinkedAtTheSameInstantByAnotherPath`        | `IllegalStateException` |
| `findsThePersonLinkedAtTheSameInstantAsAKeyedRegistration` | `IllegalStateException` |

`MockedDynamo.readsOnlyStrongly(...)` devolve vazio para a leitura eventual. O `failsWhenARaceLeavesTheIdentityUnlinked` não mudou e continua válido (vazio nas duas leituras).

### M2 e L5 (painel, `active-workspace-recent.spec.tsx`)

| Teste                                                  | Falha observada                                     |
| ------------------------------------------------------ | --------------------------------------------------- |
| `as telas remontam e o que a anterior digitou some`    | `expected 'rascunho da Ana' to be ''`               |
| `grava o último espaço da pessoa que entrou`           | `expected ['w-v'] to deeply equal ['w-v', 'w-v']`   |
| `a releitura da mesma pessoa mantém o que ela digitou` | **passa** (guarda contra remontar a cada releitura) |

### M3 (`run-worker`)

`AccessWaitsTest` (6 casos, novo): quieto antes de 4 min; no máximo uma linha a cada 4 min; `waitingRuns=<n>`; sai quem foi respondido; sai quem parou de tentar (cancelada); recomeça depois que a última sai.

`InterpreterWorkflowAccessOutageTest.theWaitingLineComesBackEveryFewMinutesAndStopsWhenTheAccessAnswers`: com o relógio virtual, a linha volta com `waitingRuns=1` durante a espera e para quando o `access` responde.

Falha esperada hoje: compilação (`AccessWaits` não existe).

## Decisões

1. **Falso atrasado só no `find`**. Opções: a) atrasar uma leitura; b) atrasar todo `find` depois de armado, com `findLatest` correto. Escolhida: b, armado depois da primeira tentativa. Porquê: não depende de quantas vezes o caso de uso lê. Fonte: `DeactivatePerson.java` (`deactivable` e `reapplied` chamam `find`).
2. **L1 não fixa o desfecho**. Opções: a) exigir `204`; b) exigir a falha; c) afirmar só que não conta como repetição. Escolhida: c. Porquê: a entrada 70 não diz se a primeira chamada falha ou responde `204` quando o provedor falha uma vez. **Em aberto para o backend.**
3. **A linha repetida sai do adaptador da atividade, e não do workflow**. Opções: a) temporizador no workflow (cresce o histórico, contra o `WHY:` do `DirectoryConsultation`); b) estado por instância do worker, alimentado a cada tentativa da atividade. Escolhida: b.
4. **Primeira repetição 4 min depois da primeira tentativa vista pela instância**. Opções: a) logo na segunda tentativa; b) depois de 4 min. Escolhida: b. Porquê: o começo da espera já tem a linha do workflow, e 4 e 8 min cabem na janela de 10 min do alerta.
5. **Quem conta como à espera**: execução com tentativa sem resposta nos últimos 4 min. Opções: a) só entra e sai por aviso (a cancelada ficaria contada para sempre); b) validade de 4 min mais `answered`. Escolhida: b. O teto entre tentativas é de cerca de 61 s (`InterpreterWorkflowAccessOutageTest.CEILING`).
6. **A linha repetida começa com `Access unavailable`**, para o alerta atual contá-la.
7. **M2 e L5 no `active-workspace-recent.spec.tsx`**. Opções: a) `workspace-gate.spec.tsx` (394 linhas); b) o arquivo que já monta o painel inteiro e conta os `PUT`. Escolhida: b. Ficou com 320 linhas, pouco acima da referência de 300.

8. **A linha única deixa de ser única** (a entrada 70 revê a 62). O `theWaitLeavesOneLineAndOneMeasureAndNotOnePerAttempt` não mudou de asserção, mas agora roda com o relógio do worker **parado** (`Clock.fixed`, o padrão do `accessFails`): com o relógio do ambiente, a linha repetida apareceria. Opções: a) reescrever esse teste para a nova regra; b) mantê-lo cobrindo só a linha do começo e pôr a repetição num teste novo. Escolhida: b. **Em aberto:** se a medida `accessUnavailable` também se repete; a entrada 70 só fala da linha, e o teste exige uma medida por espera.

O teste do workflow depende da política de repetição do `RunActivityCalls` (1 s, coeficiente 2, teto de 1 min): 20 falhas duram cerca de 14 min, o que dá 2 ou 3 linhas repetidas.

## O que depende de outro papel

- **backend**: as assinaturas acima. No M3, chamar `answered` também na recusa (`AccessAnswered`), e não só no sucesso.
- **backend, ponto de atenção**: a execução de histórico antigo passa pela mesma atividade e desiste sem esperar. Ela ficaria contada por até 4 min se outra execução estiver esperando. Não há teste para isso.
- **frontend**: a `key` das telas passa a levar a pessoa, e o último espaço anotado é esquecido quando a pessoa muda.
- **devops**: a janela de 10 min do alerta.
- As `regras-comuns.md` citam a worktree GH-322; segui o pedido do team-lead (GH-326).

## Lacunas

Pedido: `../pedidos/acesso-lacunas.md`. Os três testes cobrem código que já existe: devem dar verde hoje e cair com a sabotagem. **Não rodaram** (Java).

| Lacuna                         | Teste                                                                                             | Falha esperada com a sabotagem                                                                    |
| ------------------------------ | ------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| marcador `access-wait`         | `RecordedAccessOutageReplayTest.theRunThatGaveUpOnAnUnavailableAccessDoesNotStartWaitingOnReplay` | erro de não determinismo no replay (o workflow pede a atividade onde o histórico tem o `Project`) |
| recusa durante a espera        | `InterpreterWorkflowAccessOutageTest.aRefusalThatArrivesDuringTheWaitEndsItAndOpensTheTask`       | `assertFalse(nothingOpened)`: a etapa não abre em 30 min                                          |
| recibo do `GrantPlatformAdmin` | `PlatformCommandReplayTest.keepsNoReceiptWhenTheProviderFailsOnGrantingTheAdministration`         | `receipts.written()` não vazio, ou a falha do provedor some                                       |

**Editado à mão**: `run/worker/src/test/resources/histories/candidate-directory-unavailable-before-wait.json` (novo) é cópia do `candidate-directory-unreachable.json` com duas trocas no evento 13: `message` de `sem diretório` para `503`, e `applicationFailureInfo.type` de `java.lang.IllegalStateException` para `AccessUnavailable`. O `stackTrace` e o `retryState` ficaram como estavam. Não sai do `RECORD_HISTORIES`: se o README do worker lista os históricos, falta a linha (devops).

Arquivos destas lacunas: o histórico novo, `RecordedAccessOutageReplayTest.java`, `InterpreterWorkflowAccessOutageTest.java` e `PlatformCommandReplayTest.java`. Os três testes entram nas classes que dependem das assinaturas do `run-worker` descritas acima.

Para o `run-worker` compilar e as sabotagens rodarem, o `AccessWaits` precisa existir antes. As duas primeiras lacunas só podem ser provadas depois disso.
