# Retorno do backend: pacote 1, passo 1.6 (limpeza do trace na origem, #334)

> Nota de quem orquestra (30/12/2026): o "Java 11/11" da linha dos casos de conformidade saiu de `javac`, fora do Gradle, e não vale como prova. Os mesmos casos contam só pela rodada do Gradle.

Sem commit, sem container, sem Gradle. Nenhum `_test.go`, `src/test` ou `testFixtures` tocado.

## Arquivos

- Lib Go (novos): `packages/go-tracing/{attributes.go,exporter.go,span.go}`. API: `Cleaned(exporter)` e `Attributes()`.
- Lib Java (novos): `packages/tracing/src/main/java/dev/processplatform/tracing/{SpanCleaning,CleaningSpanExporter,TraceCleaning}.java` e `src/main/resources/META-INF/native-image/dev.processplatform/tracing/resource-config.json`.
- Casos (novo): `packages/contracts/conformance/span-cleaning-cases.json` (11 casos; formato no campo `description`).
- Serviços: `apps/backend/{activity-worker,backoffice-bff}/cmd/*/tracing.go` (`cleanedBatcher`, log `trace_cleaning_enabled`) e `apps/backend/activity-worker/cmd/activity-worker/runtime.go` (chave `total` em `safeKeys`).

## Observabilidade

| O que acontece               | Java                                                              | Go                                                                                                 |
| ---------------------------- | ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- |
| Partida com a limpeza ligada | info `trace_cleaning_enabled attributes=26`                       | info `trace_cleaning_enabled total=26`                                                             |
| Span descartado              | warn `span_cleaning_failed dropped=N cause=<classe>`, um por lote | erro do `ExportSpans`, que o tratador já existente escreve como `trace_export_failed`, um por lote |

## Fiação Java: conferida só nas fontes, não executada

- O OTLP é um bean sintético `SpanExporter` (`OtlpExporterProcessor.java:139-169` do deployment **3.40.1.1**, do `~/.m2`; `OTelExporterRecorder.java:83-105` do runtime 3.40.1.2), ligado quando o exportador é `cdi`, o padrão (`TracesBuildConfig.java:39`).
- `SpanExporterCDIProvider` entrega o composto desses beans; `SpanExporterConfiguration.java:62-68` (autoconfigure 1.62.0) aplica o customizador a ele; `TracerProviderConfiguration.java:102-105` o põe no `BatchSpanProcessor`.
- `OpenTelemetryRecorder` chama `customize` de cada bean `AutoConfiguredOpenTelemetrySdkBuilderCustomizer`; `addSpanExporterCustomizer` em `AutoConfiguredOpenTelemetrySdkBuilder.java:210`.
- **A prova é o teste de fiação do qa com o OTLP falso.** Se ele falhar, a limpeza Java não está valendo.

## Decisões

| Questão                                  | Opções                                                              | Escolhida                                                   | Por quê e fonte                                                                                               |
| ---------------------------------------- | ------------------------------------------------------------------- | ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| Span cuja limpeza falha                  | descartar o span; mandar um span mínimo; descartar o lote           | descartar o span, enviar os demais, avisar uma vez por lote | cumpre "não derruba o pedido nem sai sem limpeza"; o span mínimo seria um segundo caminho de limpeza a testar |
| Lista ausente, ilegível ou vazia         | falhar na partida; descartar todo atributo; descartar todo span     | falhar na partida                                           | erro de build, visível na hora; nenhum span sai                                                               |
| Onde calcular                            | nos getters; na criação                                             | na criação, sob `try` ou `recover` por span                 | um `panic` na serialização derrubaria a goroutine do envio em lote                                            |
| Leitura do JSON no Java                  | `JsonObject` do Vert.x; `jackson-databind`; parser próprio          | `JsonObject`                                                | já no `compileClasspath` (`packages/tracing/gradle.lockfile`), sem mudar o `build.gradle`                     |
| Recurso no build nativo                  | `application.properties` de cada app; `resource-config.json` na lib | na lib                                                      | um lugar só; o `quarkus.native.resources.includes` das apps sobrescreveria um padrão da lib                   |
| Query com quebra de linha                | copiar `[?].*$` do coletor; `(?s)` / `DOTALL`                       | `DOTALL`                                                    | mais estrito que o coletor: nada depois do `?` sobra                                                          |
| Escopo da instrumentação                 | filtrar só atributos; mudar nome, versão e schema                   | só atributos                                                | o desenho 4.2 pede atributos; são nomes de biblioteca                                                         |
| Valor de `http.route`                    | reescrever UUID e número no atributo; manter                        | manter                                                      | o desenho 4.2 repete o `transform/scrub`, que só reescreve o nome; a rota é modelo da instrumentação          |
| Chave do log de partida no Go            | `total`; chave nova                                                 | `total`                                                     | já é segura no BFF; acrescentada no worker                                                                    |
| Ponto testável nos serviços              | envolver dentro de `startTracing`; função `cleanedBatcher`          | função                                                      | o qa testa sem mudar a assinatura de `newTracing`                                                             |
| `equals`/`hashCode` em `CleanedSpanData` | herdar; sobrescrever delegando                                      | sobrescrever                                                | para evitar o Sonar S2160 (campos em subclasse); não conferido no Sonar                                       |

## Conferido

- `go vet` nas três pastas e `go test` do `activity-worker` e do `backoffice-bff` pelo `heavy-run`: passaram, sem `go mod tidy`.
- Casos de conformidade por programa de rascunho no scratchpad: Go 11/11 (e um span que dá `panic` é descartado, o outro sai); Java 11/11, compilando as três classes com `javac` contra os jars instalados.
- `recordException` real no SDK Java: sobra `exception.type`, com o evento `exception`.

## Não testado

- Gradle: nada (compilação pelo Gradle, Spotless, testes, cobertura). O Java não passou pelo formatador.
- Fiação no Quarkus, `CleaningSpanExporter` com falha e o build nativo.
- `golangci-lint` e os `lint` do Nx. A lib `go-tracing` não tem `_test.go`: o mínimo de 90% de cobertura reprova até o qa escrever.

## Comandos para quem orquestra

```bash
./gradlew --no-daemon :tracing:spotlessApply
./gradlew --no-daemon :tracing:testClasses :tracing:test
```

Depois, `testClasses` e `test` dos 12 projetos que levam a lib (6 APIs, 5 consumidores e `run-worker`), e o `pnpm nx lint` de `go-tracing`, `activity-worker` e `backoffice-bff`.

## Depende de outro papel

- **qa**:
  - `packages/tracing/src/testFixtures/.../RecordedSpans.java:42`: guardar `SpanCleaning.clean(span.toSpanData())`; depois, revisar os testes que afirmam nome, atributo ou mensagem que agora sai.
  - JUnit na lib: casos de `conformance/span-cleaning-cases.json` (no classpath, em `conformance/`), `SpanCleaning.attributes()` contra o JSON e o descarte no `CleaningSpanExporter` (mesmo pacote).
  - Um teste de fiação com OTLP falso por aplicação (desenho, D12).
  - `packages/go-tracing/*_test.go`: casos, lista contra o JSON e descarte; nos serviços, `cleanedBatcher` com `tracetest.InMemoryExporter`.
- **arquiteto**: `packages/tracing/README.md` sem a limpeza; `apps/backend/activity-worker/AGENTS.md` diz que não há lib Go; o parágrafo de trace do `apps/backend/AGENTS.md` diz que o span sai com o caminho e a query crus; ADR 0052 e 0056 e o guia de observabilidade.
