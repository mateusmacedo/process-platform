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
- o código de cada recusa em `mdc.code` dessa linha, tirado do corpo que implementa `CodedReply` (o `ErrorResponse` da lib já implementa);
- o repasse do id à API chamada, no cliente REST anotado com `@RegisterClientHeaders`.

Com um bean de `RefusalCounter`, o serviço recebe cada recusa (código, status e rota como modelo) para contá-la na medida `RequestRefusals`. Sem o bean, só a linha sai. O corpo de erro próprio do serviço implementa `CodedReply`, ou a recusa dele fica sem código e sem conta.

A consulta de leitura a outro serviço pode ser repetida uma vez, sem pausa, quando ele não chega a responder (conexão recusada ou encerrada, `502`, `503` ou `504`):

```java
UnansweredQueries.askedAgain("access", () -> access.me(caller))
```

A repetição sai na linha `Read query asked again`, com o serviço e o motivo, e os dois pedidos ficam no mesmo trace. Só vale para leitura.

A configuração está em `src/main/resources/META-INF/microprofile-config.properties`, e o `application.properties` do serviço vence o valor daqui.

## Comandos

```bash
pnpm nx test rest-errors
pnpm nx spotlessCheck rest-errors
./gradlew :rest-errors:test -Pcoverage
```
