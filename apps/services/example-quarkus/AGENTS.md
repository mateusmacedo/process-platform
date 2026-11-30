# example-quarkus: instruções para agentes

Serviço HTTP de exemplo em Java com Quarkus. São dois projetos do Nx: `example-quarkus` (esta pasta, a aplicação Quarkus) e `example-quarkus-core` (`core/`, o núcleo em Java puro). Este arquivo vale para os dois e também para os arquivos Gradle da raiz (`settings.gradle`, `build.gradle`, `gradle.properties` e o wrapper). As convenções comuns de serviço estão no [`AGENTS.md`](../AGENTS.md) de `apps/services`; estrutura, modos de runtime, build nativo e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- As regras de Java, Gradle, Quarkus, dependências e Spotless valem para todo serviço Java e estão na rule `services-java` de `apps/services`. Este arquivo vale também para os arquivos Gradle da raiz (`settings.gradle`, `build.gradle`, `gradle.properties` e o wrapper).
- O `example-quarkus` tem cerca de 93 targets do Gradle, e o `example-quarkus-core`, cerca de 40 (ele não tem as tasks do Quarkus). O `@nx/gradle` só declara `ciTestTargetName: "test-ci"`: a opção `buildTargetName` foi removida porque **não tinha efeito** com o plugin de grafo atual.
- Os targets do Gradle têm como entradas o `settings.gradle`, o `build.gradle` da raiz e o do projeto (via `targetDefaults` com `filter.plugin: "@nx/gradle"`); o `sharedGlobals` **não** alcança esses targets, e o input `production` exclui `src/test/**`. O projeto `playground` do Nx é só a raiz do Gradle: em commit que mexe só nela, use o scope `workspace`.
- Testes: `pnpm nx run-many -t test -p example-quarkus example-quarkus-core` (ou `./gradlew :example-quarkus:test`); Spotless nos dois: `pnpm nx run-many -t spotlessCheck -p example-quarkus example-quarkus-core`.
