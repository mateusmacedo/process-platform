# rest-errors

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.rest.errors`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':rest-errors')
}
```

A lib traz, sem código no serviço:

- o corpo de erro comum, com o `requestId` do pedido;
- o id de cada pedido, no cabeçalho `X-Request-Id` e em `mdc.requestId` no log: o recebido, com até 64 letras, números, pontos, hífens ou sublinhados, ou um gerado;
- uma linha `request_completed` por pedido, com método, rota como modelo, status e `durationMs`, sem query, token nem valor do caminho. O `/health` fica de fora;
- o repasse do id à API chamada, no cliente REST anotado com `@RegisterClientHeaders`.

A configuração está em `src/main/resources/META-INF/microprofile-config.properties`, e o `application.properties` do serviço vence o valor daqui.

## Comandos

```bash
pnpm nx test rest-errors
pnpm nx spotlessCheck rest-errors
./gradlew :rest-errors:test -Pcoverage
```
