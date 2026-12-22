# rest-errors

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.rest.errors`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':rest-errors')
}
```

## Comandos

```bash
pnpm nx test rest-errors
pnpm nx spotlessCheck rest-errors
./gradlew :rest-errors:test -Pcoverage
```
