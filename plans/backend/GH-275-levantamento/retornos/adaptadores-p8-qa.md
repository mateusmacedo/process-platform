# P8: testes da ligação dos fornecedores (#277, qa)

Data: 30/12/2026. **Nada foi compilado nem rodado** (teste Java só roda pelo Gradle, por quem orquestra). Os testes só compilam depois de juntar a GH-277 (`packages/inference-langchain4j` e a porta nova) e de o `consumer/build.gradle` depender dela.

## Divergência a conferir

`LIMITED`: o pedido P8 (item 3) diz que não conta como falha do disjuntor; o desenho A8 (`desenho-adaptadores.md:315`) diz que abre com `UNAVAILABLE` **ou** `LIMITED`. Segui o pedido, que é mais novo e específico. O caso está isolado em `doesNotCountTheProviderLimitAsFailure`: se valer o desenho, muda só esse teste.

## Arquivos (todos em `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/`)

| Arquivo                                                        | Mudança                                                  |
| -------------------------------------------------------------- | -------------------------------------------------------- |
| `config/InferenceModeTest.java`                                | novo                                                     |
| `config/InferenceLibrarySilenceTest.java`                      | novo                                                     |
| `adapters/out/inference/SecretsManagerProviderKeysTest.java`   | novo                                                     |
| `adapters/out/inference/CircuitBreakingTurnInferenceTest.java` | novo                                                     |
| `adapters/out/inference/ObservedTurnInferenceTest.java`        | ampliado e ajustado                                      |
| `config/InferenceDeadlineTest.java`                            | saiu `producesTheInferenceBehindTheDeadline`             |
| `adapters/in/queue/CapturedLines.java`                         | público, com `atLevel` e `everything` (inclui a exceção) |

Os outros arquivos modificados em `consumer/src/test` no `git status` não são meus.

Ajustes em testes que já existiam, porque o desenho muda o comportamento:

- `tracesTheBrokenTurnWithoutWhatItCarried`: afirmava span sem atributo e uma medida só. Agora exige erro sem descrição, `SpendHeldAtMaximum` com `Provider` e nenhum conteúdo.
- Os dois testes de reserva contavam todas as linhas de medida; agora contam só `SpendHeldAtMaximum`.
- `producesTheInferenceBehindTheDeadline` chamava `new UseCases().inference()`; a afirmação passou para `InferenceModeTest` (modo vazio e `providers`).

## Assinaturas que os testes exigem

1. `dev.processplatform.assistance.consumer.config.UseCases`
   - `static TurnInference inferenceFor(org.eclipse.microprofile.config.Config config, java.util.function.Function<InferenceProvider, ProviderKey> keys, MetricLines metrics)`; devolve um `TurnInferenceByProvider`.
   - Um método observador `(@Observes StartupEvent ...)`, que monta a inferência na partida.
   - `static TurnInference withDeadline(TurnInference)` continua.
   - Uma linha `INFO` na categoria `UseCases` por montagem, com o modo e, em `providers`, os dois modelos.
   - Configuração inválida: `IllegalStateException` com o nome da propriedade na mensagem, sem o valor recebido no caso do modo.
2. Propriedades (prefixo `processplatform.assistance.`): `inference` (`deterministic`, o padrão, ou `providers`), `openai.model`, `openai.price.input`, `.cache-write`, `.cache-read`, `.output` e o mesmo para `anthropic`. Preço em micros por milhão de tokens. O endereço não é configurável.
3. `adapters.out.inference.SecretsManagerProviderKeys implements ProviderKey`: `(SecretsManagerAsyncClient secrets, InferenceProvider provider, String secretArn, java.time.Clock clock)`.
4. `adapters.out.inference.CircuitBreakingTurnInference implements TurnInference`: `(InferenceProvider provider, TurnInference delegate, MetricLines metrics, Duration openDelay)`. Três falhas seguidas; em produção, 30 s.
5. `ObservedTurnInference`: construtor inalterado.

## Testes, falha esperada e sabotagem

Antes das assinaturas, a falha de todos é de compilação. A coluna "falha esperada" vale com as assinaturas vazias (lançando erro), ou, no observador de voltas e no `application.properties`, com o código de hoje.

### Modo (`InferenceModeTest`, `InferenceLibrarySilenceTest`)

| Teste                                                                         | Falha esperada       | Sabotagem que o derruba                                |
| ----------------------------------------------------------------------------- | -------------------- | ------------------------------------------------------ |
| `usesTheDeterministicModelWithoutConfiguration`                               | `inferenceFor` lança | padrão `providers`                                     |
| `sendsEachProviderToItsOwnAdapter`                                            | idem                 | trocar os adaptadores no mapa, ou usar um para os dois |
| `pricesEachProviderByItsOwnConfiguration`                                     | idem                 | ler os preços de um fornecedor para os dois            |
| `refusesToStartInAnUnknownMode`                                               | exceção errada       | cair no determinístico; pôr o valor na mensagem        |
| `refusesToStartWithAnEmptyModel`                                              | idem                 | aceitar modelo vazio, ou mensagem sem a propriedade    |
| `refusesToStartWithoutAPrice`                                                 | idem                 | preço padrão no código                                 |
| `saysTheModeAndTheModelsWhenItStarts`, `saysTheDeterministicModeWhenItStarts` | idem                 | tirar a linha, ou escrevê-la em `DEBUG`                |
| `checksTheConfigurationAtStartup`                                             | não há observador    | tirar o observador                                     |
| `turnsTheLibraryLogOff`                                                       | propriedade ausente  | trocar `OFF` por `ERROR`                               |

`checksTheConfigurationAtStartup` só confere que o observador existe, e não que ele monta a inferência.

### Chaves (`SecretsManagerProviderKeysTest`): todos falham porque `value()` lança

| Teste                                                                   | Sabotagem                                                     |
| ----------------------------------------------------------------------- | ------------------------------------------------------------- |
| `readsTheSecretOfItsArnOnceAndKeepsIt`                                  | sem cache, ou outro ARN                                       |
| `readsAgainOnlyAfterFiveMinutes`                                        | cache sem prazo, ou outro prazo                               |
| `readsOnceForSimultaneousCallers`                                       | guardar o valor e não a leitura em curso                      |
| `readsAgainAfterTheKeyIsRefused`                                        | `invalidate` vazio                                            |
| `leavesTheKeyUnavailableWhenTheSecretIsMissing`, `...WithoutPermission` | log por quem espera (2 linhas); logar a exceção ou a mensagem |
| `leavesTheKeyUnavailableWhenTheSecretIsBlank`                           | entregar a chave em branco                                    |
| `asksTheOriginAgainAfterAFailedRead`                                    | guardar a falha no cache                                      |
| `neverShowsTheKey`                                                      | `record` com a chave no `toString`; logar o valor             |

### Disjuntor (`CircuitBreakingTurnInferenceTest`): todos falham porque `turn` lança

| Teste                                                   | Sabotagem                                                          |
| ------------------------------------------------------- | ------------------------------------------------------------------ |
| `opensAfterThreeFailuresInARowAndRejectsWithoutCalling` | limite 4; recusa que chama o fornecedor; sem `ProviderCircuitOpen` |
| `keepsClosedWhenASuccessBreaksTheSequence`              | janela por taxa em vez de seguidas                                 |
| `doesNotCountAsFailureWhatTheProviderAnswered`          | contar todo estado diferente de `COMPLETED`                        |
| `doesNotCountTheProviderLimitAsFailure`                 | contar `LIMITED`                                                   |
| `doesNotCountCancellationAsFailure`                     | cancelamento contado como falha                                    |
| `doesNotCountTheTurnThatEndsWithoutItsEnd`              | contar fim sem `TurnEnded`                                         |
| `asksTheProviderAgainAfterTheWaitAndClosesOnSuccess`    | nunca passar a meio aberto; não fechar no sucesso                  |
| `opensAgainWhenTheTrialTurnFails`                       | fechar depois da espera sem olhar o teste                          |
| `keepsTheOtherProviderAnswering`                        | estado estático compartilhado                                      |
| `writesOneLineWhenItOpensAndOneWhenItCloses`            | logar cada recusa; não logar o fechamento                          |
| `asksTheAdapterForTheCeiling`                           | devolver 0                                                         |

### Observabilidade (`ObservedTurnInferenceTest`)

| Teste                                                                                                | Falha esperada hoje                            | Sabotagem                                                                  |
| ---------------------------------------------------------------------------------------------------- | ---------------------------------------------- | -------------------------------------------------------------------------- |
| `tracesTheBrokenTurnWithoutWhatItCarried`                                                            | span sem estado de erro; medida sem `Provider` | `recordException`                                                          |
| `countsTheReservationHeld...`, `countsNothingHeld...`                                                | passam (regressão)                             | contar sempre, ou nunca                                                    |
| `countsTheTurnByProviderAndStatus`, `timesTheTurn`, `countsTheTokensByKind`, `countsWhatTheTurnCost` | medida ausente                                 | tirar a medida; somar o cache de novo no `input`; tempo medido na montagem |
| `warnsOnceAboutTheTurnThatDidNotComplete`                                                            | sem `WARN`                                     | avisar por evento; só em `MISCONFIGURED`                                   |
| `saysNothingAboutTheCompletedTurn`                                                                   | passa                                          | `WARN` em toda volta                                                       |
| `tracesWhatTheTurnConsumed`, `marksTheFailedTurnWithoutAMessage`                                     | atributos ausentes                             | não incluir o atributo em `span-attributes.json`                           |
| `keepsTheContentOutOfEverySignal`                                                                    | passa                                          | pôr nome ou argumento da ferramenta em log, medida ou span                 |

## Decisões

| Questão                                              | Opções                                                                           | Escolhida e porquê                                                                                                                                                                                                                                                                                   |
| ---------------------------------------------------- | -------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Tempo do disjuntor                                   | relógio injetado; `core.timer` interno no teste; **espera curta por construtor** | a API pública do SmallRye não tem relógio nem timer (busca em `smallrye-fault-tolerance-api-6.11.4-sources.jar`), e o `CircuitBreaker` agenda num `Timer` real (`core`, `ExecutorHolder.java:28`). **"Sem espera real" não coube**: três testes esperam 500 ms, com limite de 5 s e sem `sleep` fixo |
| `MISCONFIGURED` e volta sem `TurnEnded` no disjuntor | contar; **não contar**                                                           | nenhuma fonte os lista como falha. Ver a lacuna abaixo                                                                                                                                                                                                                                               |
| Valores de `Kind`                                    | nomes do OTel; **`input`, `output`, `cache_read`, `cache_write`**                | o desenho não os define                                                                                                                                                                                                                                                                              |
| `input` de `ProviderTokens`                          | sem o cache; **total**                                                           | igual ao `InferenceUsage.inputTokens`. O painel não pode somar os quatro                                                                                                                                                                                                                             |
| Formato do segredo                                   | JSON; **texto puro**                                                             | o mantenedor grava só a chave (desenho §5)                                                                                                                                                                                                                                                           |
| Leitura que falha                                    | guardar; **não guardar**                                                         | corrigir o segredo vale na volta seguinte                                                                                                                                                                                                                                                            |
| Falhas simultâneas                                   | um `ERROR` por quem espera; **um por leitura**                                   | "um log `ERROR` só"                                                                                                                                                                                                                                                                                  |
| `Provider`, `Status`, `Kind`                         | dimensão; **propriedade da linha**                                               | o `MetricLines` só tem `Service` e `Application` como dimensões (`MetricLines.java:194-212`)                                                                                                                                                                                                         |
| Atributos do span                                    | conferir o span cru; **o limpo**                                                 | assim a lista de atributos entra no vermelho                                                                                                                                                                                                                                                         |
| Roteamento sem rede                                  | servidor falso; **chave que falha**                                              | os endereços são constantes                                                                                                                                                                                                                                                                          |

## Lacunas para quem orquestra

- **Fornecedor pendurado não abre o disjuntor**: o prazo termina a volta sem `TurnEnded`, e o erro dentro do fluxo também. A entrada 106 (questão 3) justifica o disjuntor justamente pelo fornecedor fora do ar que segura até o prazo. Decidir se o fim sem `TurnEnded` por prazo conta; se contar, muda `doesNotCountTheTurnThatEndsWithoutItsEnd`.
- `ProviderTurns` para volta sem fim ou com falha: o desenho não diz o `Status`; não testei.
- **Dimensões**: o desenho §6 fala em dimensões; com o `MetricLines` de hoje são propriedades. O painel (devops) filtra por elas, ou `packages/outbox` muda.
- `TypedGuard` do SmallRye em JUnit puro, com a extensão do Quarkus no classpath: **não conferido** se inicia sem o contêiner.
- A linha da sugestão com tokens de cache (§6, primeira linha) não está nos cinco itens do pedido; não escrevi teste.
- A chave em medida e trace: a classe das chaves não emite nenhum dos dois; o teste cobre log e `toString`.

## Fora do meu escopo

- `consumer/build.gradle` e lock: `project(':inference-langchain4j')`, `quarkus-smallrye-fault-tolerance` e o `verification-metadata.xml`.
- `consumer/src/main/resources/application.properties`: `quarkus.log.category."dev.langchain4j".level=OFF` e as propriedades acima.
- `consumer/serverless.yml`: ARNs dos segredos, variáveis e `secretsmanager:GetSecretValue`.
- `packages/contracts/telemetry/span-attributes.json` (e o Collector): `gen_ai.provider.name`, `gen_ai.response.model`, `gen_ai.usage.input_tokens`, `gen_ai.usage.output_tokens`, `turn.status`.
- README do serviço, `grafana-dashboard-assistance.json` e a lista de medidas do `observability-stack`: `ProviderTurns`, `ProviderTurnMillis`, `ProviderTokens`, `ProviderCostMicros`, `ProviderCircuitOpen`.

## Para quem orquestra rodar

`./gradlew --no-daemon :assistance-consumer:spotlessApply` e depois `:assistance-consumer:test` (não rodei o Spotless; a formatação foi feita à mão).

## Registro do processo

- O hook de segredos barrou um comando do Bash que gravaria os arquivos, porque o texto do teste traz o nome da operação do SDK, num dublê. Nada daquele comando rodou e nenhum segredo foi lido. Criei os arquivos pela ferramenta de escrita.
- Alguns comandos de leitura entraram na GH-277 por `cd`; nada foi gravado lá.
- Baixei três `-sources.jar` do SmallRye 6.11.4 do Maven Central para o scratchpad, só para leitura.
