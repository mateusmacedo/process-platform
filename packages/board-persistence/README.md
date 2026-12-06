# board-persistence

Os adaptadores da tabela do serviço `board` no DynamoDB, no pacote `dev.playground.board.persistence`: as implementações das portas de dados do `board-core` (`Boards`, `Columns`, `Cards`, `CardTypes`, `Comments`, `Attachments` e `CardActivities`, a leitura do histórico do cartão), o ponto único que completa a transação de um comando (`CommandRecords`: recibo da chave de idempotência, outbox e histórico, ADR 0032 e ADR 0037) e os itens da tabela. O desenho da tabela está na seção "Dados" do [README do `board`](../../apps/backend/board/README.md#dados).

A lib existe porque o serviço tem duas aplicações Quarkus sobre o mesmo núcleo, a API (`board`) e o consumidor do stream (`board-consumer`), e as duas gravam a tabela pelos mesmos adaptadores. Ela é do `board` (tag `scope:board`): nenhum outro serviço a usa, porque a tabela é só dele ([ADR 0030](../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)). O adaptador do S3 dos anexos fica na API, a única que lê e grava os arquivos.

O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` da aplicação:

```groovy
dependencies {
  implementation project(':board-persistence')
  implementation 'software.amazon.awssdk:netty-nio-client'
}
```

Os adaptadores são beans de CDI (`META-INF/beans.xml`), e a raiz de composição da aplicação produz o `TableName`, com o nome da tabela lido da própria configuração, e o `Clock`. O cliente HTTP do SDK e os prazos do DynamoDB (`quarkus.dynamodb.*`) ficam com cada aplicação.

## Comandos

```bash
pnpm nx test board-persistence
pnpm nx spotlessCheck board-persistence
./gradlew -Pcoverage :board-persistence:test :board-persistence:jacocoTestCoverageVerification
```

Os testes simulam o cliente do DynamoDB (`MockedDynamo`). O teste contra o Floci fica nas aplicações: o `flociTest` do `board` e o do `board-consumer`.
