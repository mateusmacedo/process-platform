# tracing

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.tracing`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). Ela liga os traces HTTP das APIs Java ([ADR 0052](../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':tracing')
}
```

A lib traz, sem código no serviço:

- a extensão `quarkus-opentelemetry`, só com `tracecontext`, sem `baggage` e sem métricas, por OTLP sobre HTTP;
- o SDK desligado enquanto `OTEL_EXPORTER_OTLP_ENDPOINT` não tiver o endereço do Collector (`TracingSwitch`); o `quarkus.otel.sdk.disabled` do `application.properties` não vale, só o do ambiente (`QUARKUS_OTEL_SDK_DISABLED`);
- o descarte do `tracestate` recebido (`StatelessTraceContext`);
- a limpeza de cada span antes do exportador (`TraceCleaning`, `CleaningSpanExporter`): só saem os atributos de `packages/contracts/telemetry/span-attributes.json`, o identificador no nome vira modelo, e da exceção fica só o tipo. Span cuja limpeza falha é descartado, com um aviso por lote (`span_cleaning_failed`); a partida registra `trace_cleaning_enabled`;
- o trace novo nas rotas listadas em `processplatform.tracing.untrusted-paths`, com `*` por segmento, para as rotas chamadas de fora da plataforma;
- nos testes, `testImplementation testFixtures(project(':tracing'))` traz o `RecordedSpans`, que guarda em memória os spans encerrados sem desligar o envio, o `FakeAccess`, o `RequestLines`, que lê a linha do pedido com o código da recusa, o `MeasureLines`, que lê as linhas de medida, e o `Traces`, usados nos testes de trace das APIs.

A API que a usa acrescenta `OTEL_EXPORTER_OTLP_ENDPOINT` ao `serverless.yml`.

## Comandos

```bash
pnpm nx test tracing
pnpm nx spotlessCheck tracing
./gradlew :tracing:test -Pcoverage
```
