# rest-files

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.rest.files`. Reúne o que o envio e o download de arquivos têm em comum entre o `board` e o `task`, sem domínio: `FileDownloads` (a resposta de anexo com `Content-Disposition` da RFC 6266, `nosniff` e `no-store`) e `Base64Content`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':rest-files')
}
```

## Comandos

```bash
pnpm nx test rest-files
pnpm nx spotlessCheck rest-files
./gradlew :rest-files:test -Pcoverage
```
