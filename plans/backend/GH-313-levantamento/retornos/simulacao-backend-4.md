# Retorno: achados da revisão do pacote 2 (backend-4)

Worktree `.claude/worktrees/GH-353` (o `regras-comuns.md` cita a GH-322; valeu o pedido e o team-lead). O pedido manda escrever testes, o que `regras-comuns.md` reserva ao qa; valeu o pedido, o mais específico. Sem commit, sem `nx`, `tsc` ou Gradle.

## O que mudou

| Item | Correção                                                                                                                       | Onde                                                                                                                                                                                              |
| ---- | ------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| M1   | Disputa em pedido sem `If-Match` responde `409 conflict` ("Tente de novo"); com `If-Match`, segue `412`                        | `process`: `DynamoTransactions` (`writeOnceWithoutRevision`, `writeWithReceiptWithoutRevision`), `DynamoSampleSets`, `DynamoConnections`, `DynamoPartners`, `DynamoDefinitions`, `DynamoVersions` |
| M2   | Alertas `tela-lenta` e `interacao-lenta` exigem 10 amostras da rota em 15 min                                                  | `observability-stack/config/grafana-alerts.yaml`, `tftest`                                                                                                                                        |
| B1   | Conferência de campo exige chave de 22 a 128 caracteres, com mensagem própria; `openapi.json` e `.yaml` editados à mão         | `TaskFieldChecksResource`, `task/openapi/*`, `task/README.md`                                                                                                                                     |
| B2   | Falha ao guardar ou soltar não troca o veredito por `500`: `WARN` e medida `UnkeptFieldVerdicts`, com série no painel `access` | `CheckTaskField`, `KeyedFieldChecks`, `MetricLines`, fake `InMemoryFieldCheckReceipts`, `grafana-dashboard-access.json`                                                                           |
| B3   | Limite do `If-Match` no ADR 0032, com o motivo                                                                                 | `docs/adr/0032-...md`                                                                                                                                                                             |
| B4   | Recibo de tipo desconhecido falha nomeando o tipo                                                                              | `ReceiptItems` (process), `MigrationReceiptItem`, `DynamoFieldCheckReceipts`                                                                                                                      |
| B5   | CLS tem teto próprio (10); LCP e INP seguem em 600000                                                                          | `client_event_report.go`                                                                                                                                                                          |

**Item 5 (mesmo defeito em outro lugar)**:

- M1: além dos conjuntos de exemplo, `POST /connections`, `/partners`, `/processes`, `/duplicates` e `/versions/{n}/deactivation` respondiam `412` sem declará-lo no contrato. Todos corrigidos. `task` e `run` já respondiam `conflict`.
- B2: a liberação da chave (`unavailable` e falha da chamada) tinha o mesmo defeito (`500` no lugar do veredito ou do `429`). Corrigida junto.

**Item 4 (exclusão do espaço): nada a corrigir.** A exclusão é lógica; o ADR 0046 (linhas 16, 25 e 42) diz que `process` não consome o evento, que a consulta ao `access` fecha os dados e que eles ficam guardados sem prazo. Conjuntos, reservas de nome e contador ficam como o resto dos dados do processo; os conjuntos e as reservas ainda vencem pelo TTL (`SampleSetItems.java:37,51`), o contador não tem TTL nem dado pessoal. Se quiser expurgo, é política de retenção (gatilho do próprio ADR).

## Decisões

| Questão                                                                             | Opções                                                                          | Escolhida e porquê                                                                                                                                                                                                 |
| ----------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Onde traduzir a disputa (M1)                                                        | a) só no `refusal` do conjunto; b) método próprio para pedido sem revisão       | b: `disputedOr` roda antes do `refusal`, então (a) não alcança o defeito                                                                                                                                           |
| Teste `reportsADisputedTransactionAsAStaleRead` (criação de processo, fixava `412`) | a) manter; b) trocar por `409`                                                  | b: o contrato de `POST /processes` declara `409` e não `412`, e a entrada 88 segue a 74. O `412` segue coberto por `reportsADisputedPublicationAsAStaleRead` e pelo novo `reportsADisputedReplacementAsAStaleRead` |
| Mínimo de amostras (M2)                                                             | 5; 10; 20                                                                       | 10: com 10, o p75 precisa de ao menos três valores lentos; 20 calaria rota pouco usada. Quem está logado ainda consegue mandar 10                                                                                  |
| B2: depois da falha ao guardar                                                      | a) só devolver; b) devolver e tentar soltar a chave                             | a: quem recebeu o veredito não repete; se a resposta se perder, a repetição recebe `409` por até 30 s                                                                                                              |
| Onde ver a falha (B2)                                                               | a) log no adaptador da lib; b) aviso na `CheckTaskField.Key`, como o `replayed` | b: o log sai com o contexto da rota e a medida fica na aplicação; o log leva só o tipo da exceção                                                                                                                  |
| Série no painel (B2)                                                                | painel novo; série no painel "Repetições com a mesma chave"                     | série: menor mudança e mesma área                                                                                                                                                                                  |
| Teto do CLS (B5)                                                                    | 1; 10; 100                                                                      | 10: o CLS é ruim acima de 0,25 e pode passar de 1                                                                                                                                                                  |

## Testes novos e sabotagem de cada um

| Teste                                                                                        | Sabotagem que o derruba                                                      |
| -------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| `answersConflictWhenTheCreationOf{TheConnection,ThePartner,TheSet}IsDisputed`                | voltar `writeOnceWithoutRevision` para `writeOnce` na criação correspondente |
| `answersConflictWhenTheCreationIsDisputed`, `...CopyIsDisputed`, `...DeactivationIsDisputed` | o mesmo em `create`, `duplicate` e `deactivate`                              |
| `reportsADisputedReplacementAsAStaleRead`                                                    | `writeOnce` usar `DynamoTransactions::busy`                                  |
| `letsTheSetWriteItsOwnNameReservationAgain` (sabotagem 18)                                   | tirar `OR #id = :id`                                                         |
| `refusesAKeyShortEnoughToBeGuessedWithoutAsking`                                             | voltar a `Commands.KEY_FORMAT`                                               |
| `acceptsAKeyOfTheMinimumLength`                                                              | `{23,128}`                                                                   |
| `answersTheVerdictWhenItCannotBeKept`                                                        | tirar o `bestEffort` do `complete`                                           |
| `answersUnavailableWhenTheReservationCannotBeReleased`                                       | tirar o `bestEffort` do `release` de `UNAVAILABLE`                           |
| `keepsTheFailureOfTheCallWhenTheReleaseAlsoFails`                                            | tirar o `bestEffort` do `onFailure`                                          |
| `logsAndMeasuresTheVerdictItCouldNotKeepWithoutKeyOrValue`                                   | esvaziar `recordUnkept`                                                      |
| `asksAgainWhenAnotherPersonSendsTheSameKey` (sabotagem 7)                                    | trocar a pessoa pela tarefa no `ReceiptScope`                                |
| `namesTheUnknownKindOfAReceipt` (3, um por adaptador)                                        | tirar o `+ kind` ou o `+ outcome`, ou o `if` novo                            |
| Go `web vital acima do teto` e `CLS acima do teto próprio` (sabotagem 31)                    | **rodada**: tirar o teto derrubou os dois; restaurado e verde                |
| `tftest`: expressão exata dos dois alertas e `UnkeptFieldVerdicts` no painel                 | **rodada**: vermelho antes (26/2), verde depois (28/0)                       |

## Rodado

`gofmt -l`, `go vet ./...` e `go test -p 2 ./...` do BFF; `terraform test` (28/28), `fmt -check` e `validate` do módulo, com `TF_DATA_DIR` no scratchpad; `check-instructions` ok.

## Não testado

- **Nada de Java foi compilado nem rodado** (vermelho e verde por conta de quem orquestra).
- A expressão LogQL não rodou num Loki real; a sintaxe (`and` entre vetores com os mesmos rótulos, `sum by` sobre `count_over_time`) foi conferida na documentação (Context7 `/grafana/loki`, versão corrente, não a 3.7.7). Conferir no Floci.
- O OpenAPI editado à mão precisa bater com o gerado pelo build do `task`.

## Comandos para quem orquestra

```bash
./gradlew --no-daemon spotlessApply
./gradlew --no-daemon :process:test --tests '*Dynamo*Test'
./gradlew --no-daemon :task-core:test --tests '*FieldCheckUseCasesTest'
./gradlew --no-daemon :task:test --tests '*TaskFieldChecksResourceTest' --tests '*FieldCheckOverHttpTest'
./gradlew --no-daemon :task-persistence:test :run-persistence:test
git diff --stat apps/backend/task/openapi
```

`MetricLines` (lib `outbox`) ganhou uma constante: o `testClasses` dos afetados cobre os consumidores.

## Para outros papéis e observações (não alterei)

- Painel: `web-vitals-reporter.tsx` limita o valor a 600000 também no CLS; um CLS acima de 10 (praticamente impossível) faria o BFF recusar o envio inteiro.
- O painel manda `crypto.randomUUID()` na conferência (`shared/hooks/use-intent-key.ts:28`): 36 caracteres, passa.
- Fora deste pacote: o `CommandRecords` do `board` também responde `412` em disputa; não conferi se há `POST` sem `If-Match` por esse caminho.
- `docs/guides` não lista a medida nova (fora do meu escopo).
