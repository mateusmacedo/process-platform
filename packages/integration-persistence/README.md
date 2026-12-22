# integration-persistence

Os adaptadores do serviço `integration` no DynamoDB e no Secrets Manager, no pacote `dev.processplatform.integration.persistence`: as implementações das portas de dados do `integration-core` (`WebhookSubscriptions`, `WebhookDeliveries`, `Receipts` e `WebhookSecrets`), a tabela própria com as chaves que começam pelo workspace e a leitura das inscrições, das entregas e dos recibos de idempotência.

A lib existe porque o serviço tem duas aplicações Quarkus sobre o mesmo núcleo, a API (`integration`) e o consumidor de gatilhos (`integration-consumer`), e as duas gravam e leem a tabela e os segredos pelos mesmos adaptadores ([ADR 0048](../../docs/adr/0048-servico-de-integracoes-webhooks-e-entrada-externa.md)). Ela é do `integration` (tag `scope:integration`): nenhum outro serviço a usa, porque a tabela e os segredos são só dele.

O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` da aplicação:

```groovy
dependencies {
  implementation project(':integration-persistence')
  implementation 'software.amazon.awssdk:netty-nio-client'
}
```

Os adaptadores são beans de CDI (`META-INF/beans.xml`). O nome da tabela (`TableName`) e o prefixo dos segredos (`WebhookSecretPrefix`) vêm da configuração de cada aplicação, na raiz de composição. O cliente HTTP do SDK e os prazos do DynamoDB e do Secrets Manager (`quarkus.dynamodb.*`, `quarkus.secretsmanager.*`) ficam com cada aplicação.

## Comandos

```bash
pnpm nx test integration-persistence
pnpm nx spotlessCheck integration-persistence
./gradlew -Pcoverage :integration-persistence:test :integration-persistence:jacocoTestCoverageVerification
```

Os testes simulam o cliente do DynamoDB (`MockedDynamo`). Os testes contra o Floci ficam na API (`FlociWebhooksTest`), que exercita a lib pelo caminho HTTP.
