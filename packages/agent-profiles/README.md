# agent-profiles

Lib Java com o catálogo de perfis de agente operador ([ADR 0067](../../docs/adr/0067-agentes-operadores.md)), no pacote `dev.processplatform.agent.profiles`: os tipos do perfil (`domain/model`), a porta `AgentProfiles` (`domain/port/out`) e o `ClasspathAgentProfiles`, que lê o catálogo de `packages/contracts/agent-profiles` copiado para o classpath pelo build, com o índice das entradas. O catálogo é lido uma vez, na construção, e uma entrada quebrada impede a partida de quem o usa. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':agent-profiles')
}
```

## Comandos

```bash
pnpm nx test agent-profiles
pnpm nx spotlessCheck agent-profiles
./gradlew :agent-profiles:test -Pcoverage
```
