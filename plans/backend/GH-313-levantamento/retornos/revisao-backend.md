# Retorno do backend: achados do revisor (M1, M3, L1, L4, L2 e L7 no código)

Pedido: `../pedidos/acesso-revisao.md`, parte do backend, com os dois pontos fechados por quem orquestra (L1 e M3). Worktree GH-326.

## O que rodou e o que não rodou

Nada foi compilado nem testado: Java só roda pelo Gradle, e quem o roda é quem orquestra. Tudo o que está aqui foi conferido só por leitura. A etapa de entregar primeiro as assinaturas para ver o vermelho por asserção foi pulada, porque o pedido era ir até o fim no mesmo turno.

Rodada a pedir:

```bash
./gradlew --no-daemon :access-core:spotlessApply :access:spotlessApply :run-worker:spotlessApply
./gradlew --no-daemon :access-core:test
./gradlew --no-daemon :access:test
./gradlew --no-daemon :run-worker:test
```

Os nomes dos projetos Gradle não foram conferidos no `settings.gradle`. A rodada do `access` regrava o `openapi.yaml`, se o build o fizer: não mudei rota.

## Arquivos alterados

Caminhos a partir de `apps/backend/`.

| Arquivo                                                                                             | Mudança                                                                                                 |
| --------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------- |
| `access/core/.../domain/port/out/People.java`                                                       | `findLatest`; frase falsa do "corpo padrão" retirada (L7)                                               |
| `access/core/.../application/service/DeactivatePerson.java`                                         | M1: `reapplied` lê com `findLatest`. L1: o recibo da própria tentativa não conta como repetição         |
| `access/src/main/.../persistence/DynamoPeople.java`                                                 | `findLatest` com `consistentRead(true)`; `alreadyLinked` lê o vínculo e a pessoa com leitura forte (L4) |
| `access/core/.../service/GrantPlatformAdmin.java`                                                   | `WHY:` do limite L2                                                                                     |
| `access/core/.../service/CreatePerson.java`                                                         | L7: repetir com chave adota a conta                                                                     |
| `access/core/.../domain/port/out/{Groups,Workspaces,Roles,Memberships,IdentityAdministration}.java` | L7: frases falsas retiradas                                                                             |
| `run/worker/.../adapters/in/engine/AccessWaits.java` (novo)                                         | M3: conta das execuções à espera e a linha repetida                                                     |
| `run/worker/.../adapters/in/engine/EngineActivities.java`                                           | 8º parâmetro `AccessWaits`; avisa resposta e falta de resposta                                          |
| `run/worker/.../adapters/in/engine/DirectoryLookup.java`                                            | componente `waiting`, o construtor de 4 argumentos e `whileWaiting()`                                   |
| `run/worker/.../adapters/in/engine/DirectoryConsultation.java`                                      | a espera consulta com `whileWaiting()`; Javadoc                                                         |
| os dois `InMemoryPeople.java`                                                                       | só o `@Override`                                                                                        |

## Decisões

1. **L1, como saber que o recibo é da própria tentativa**. Opções: a) mudar o `KeyedCommand` para todos os comandos; b) um sinal local no `DeactivatePerson` (`changeActive(..., receipt)` emitiu `true`, então a gravação desta tentativa levou o recibo). Escolhida: b. Porquê: é o único comando com `reapplied`, e a perdedora de uma corrida continua contando como repetição. O caminho ainda passa pelo `reapplied`, que refaz o `cutOff`; se o provedor falhar de novo, a falha sai. Fonte: `DeactivatePerson.java`, `KeyedCommand.java`.
2. **`ReactivatePerson` sem mudança**: chama o provedor antes da gravação do recibo (`ReactivatePerson.reactivatable`), então falha do provedor não deixa recibo.
3. **M1, onde a leitura é forte**. Opções: a) em todo `find`; b) só no `reapplied` e no `alreadyLinked`. Escolhida: b (entrada 70). `find` e `findByIdentity` seguem eventuais.
4. **M3, como a atividade sabe que o workflow espera**. Opções: a) validade de 4 min e `answered` para todos (a execução de histórico antigo que desiste ficaria contada, o que foi recusado); b) contar só a partir da segunda tentativa (heurística: duas etapas seguidas da mesma execução antiga contariam); c) a consulta levar `waiting`, marcado só dentro de `awaited`, depois do `getVersion`. Escolhida: c. Porquê: só o workflow sabe se vai esperar. A execução antiga nunca chega a `awaited`.
5. **Compatibilidade do `waiting`**. Entrada antiga sem o campo deve ler `false`, e `@JsonInclude(NON_DEFAULT)` mantém igual a entrada de quem não espera. O campo só é enviado por execução que tem o marcador `access-wait`, que o worker anterior já não reproduz (risco apontado em `acesso-backend-5.md`), então a volta de versão não ganha risco novo. O worker não configura conversor próprio (busca por `DataConverter` em `run/worker/src/main`: só o `GlobalDataConverter` de `HistoryRenewal.java:116`). Não conferido: os padrões do conversor do SDK e a leitura do `record` com um segundo construtor. Os testes de workflow do diretório serializam a consulta e devem provar isso; se a leitura falhar na rodada, o primeiro suspeito é o segundo construtor do `DirectoryLookup`.
6. **Quando a execução sai da conta**: na resposta, na recusa (`AccessAnswered`) e, se parou de tentar (cancelada), depois de 4 min sem tentativa.
7. **Concorrência do `AccessWaits`**: mapa concorrente e troca atômica do instante da próxima linha, sem `synchronized`. Bean `@Singleton`, como o `Clock` que ele recebe (`config/UseCases.java`).
8. **L3 sem comentário no código**: o pedido cita só os `WHY:` de L2; o L3 fica para o ADR 0032 (devops). A entrada 70 diz "fica escrito no código e no ADR" na linha do L2.

9. **A linha e a medida do L1** saem só de `Replayable.replayed()` (`KeyedRequests.java:46-47`), então a correção no núcleo basta. Os testes do qa que constroem `EngineActivities` já passam o `AccessWaits`, e o cenário de `InterpreterWorkflowDirectoryTest` que compara consultas não passa por `awaited`.

## Sabotagem que prova cada proteção (a executar, não executada)

| Proteção                      | Reverter                                       | Fica vermelho                                                                                                                       |
| ----------------------------- | ---------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| M1, decisão com leitura forte | `findLatest` por `find` em `reapplied`         | `answersUnavailableOnARepeatWhileAReplicaStillSeesThePersonActive`, `endsTheSessionsOnARepeatWhileAReplicaStillSeesThePersonActive` |
| M1, adaptador                 | `consistentRead(true)` de `findLatest`         | `readsTheLatestStateOfAPersonWithAStrongRead`                                                                                       |
| L4                            | `alreadyLinked` de volta para `findByIdentity` | os dois `findsThePersonLinkedAtTheSameInstant...`                                                                                   |
| L1, contagem                  | tirar o `.map` com `markedHere`                | `doesNotCountAsARepeatTheReceiptOfTheSameAttempt`                                                                                   |
| L1, guarda                    | pular o `reapplied` quando `markedHere`        | `neverAnswersSuccessWhileTheSessionsAreStillOpen`                                                                                   |
| M3, ritmo                     | `REPEAT` para zero                             | `staysQuietBeforeFourMinutesOfWaiting`, `repeatsTheLineAtMostOnceEveryFourMinutes`                                                  |
| M3, validade                  | tirar o `removeIf`                             | `leavesOutTheRunThatStoppedAsking`                                                                                                  |
| M3, saída                     | esvaziar `answered`                            | `leavesOutTheRunThatWasAnswered`                                                                                                    |
| M3, ligação                   | tirar `whileWaiting()`                         | `theWaitingLineComesBackEveryFewMinutesAndStopsWhenTheAccessAnswers`                                                                |
| M3, histórico antigo          | tirar o `if (lookup.waiting())`                | **nenhum teste** (ver abaixo)                                                                                                       |

A injeção do `AccessWaits` no CDI não é provada por teste unitário: quem prova é o build do Quarkus do `run-worker` (ou um `@QuarkusTest` dele).

## O que depende de outro papel

- **qa**: falta o teste do ponto fechado em M3. Sugestão em `EngineActivitiesTest` ou no teste de queda do `access`: a consulta com `waiting == false` que falha sem resposta, repetida por mais de 4 min no relógio do `AccessWaits`, não escreve `Access unavailable`; a mesma com `whileWaiting()` escreve.
- **Sem dono no pedido** (L7): a rule `apps/backend/.agents/rules/services-errors.md` ainda não fala do `503 access_unavailable`.
- **devops**: a janela de 10 min do alerta e a documentação (L7, ADR 0032 com L2 e L3). A linha repetida é `Access unavailable service=run-worker reason=<r> action=waiting waitingRuns=<n>`.
