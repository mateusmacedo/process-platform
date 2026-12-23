# machine-client

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.machine.client`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':machine-client')
}
```

O `MachineSecret` responde ao provedor de credenciais `machine-client` do cliente OIDC, com o ARN do segredo em `machine-client.secret-arn`:

```properties
quarkus.oidc-client.credentials.client-secret.provider.name=machine-client
quarkus.oidc-client.credentials.client-secret.provider.key=secret
machine-client.secret-arn=${<SERVICO>_MACHINE_SECRET_ARN}
```

## Comandos

```bash
pnpm nx test machine-client
pnpm nx spotlessCheck machine-client
./gradlew :machine-client:test -Pcoverage
```
