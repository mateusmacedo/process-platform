# field-check-client

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.field.check.client`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

É o adaptador da conferência de campo por API do `activity-worker` ([ADR 0054](../../docs/adr/0054-conferencia-de-campo-por-api-externa.md)), usado pelo `task` e pelo `run`: o cliente REST (`ActivityWorkerClient`, `configKey` `activity-worker`), a tradução das respostas e as linhas `field_check`, `field_check_batch` e `field_check_failed`, escritas no logger do serviço que chama. O limite de conferências sai como `FieldCheckLimited`, e cada serviço o traduz no erro de domínio dele.

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':field-check-client')
}
```

## Comandos

```bash
pnpm nx test field-check-client
pnpm nx spotlessCheck field-check-client
./gradlew :field-check-client:test -Pcoverage
```
