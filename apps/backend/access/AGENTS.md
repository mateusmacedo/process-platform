# access: instruções para agentes

API de autorização em Java com Quarkus. São três projetos do Nx: `access` (esta pasta, a aplicação Quarkus), `access-core` (`core/`, o núcleo em Java puro) e `access-consumer` (`consumer/`, o publicador da outbox, [ADR 0046](../../../docs/adr/0046-exclusao-de-workspace-e-evento-do-access.md)). Este arquivo vale para os dois e também para os arquivos Gradle da raiz (`settings.gradle`, `build.gradle`, `gradle.properties` e o wrapper). As convenções comuns de serviço estão no [`AGENTS.md`](../AGENTS.md) de `apps/backend`; rotas, estrutura, dados e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- As regras de Java, Gradle, Quarkus, dependências e Spotless valem para todo serviço Java e estão na rule `services-java` de `apps/backend`.
- O `access` tem cerca de 124 targets (os do Gradle e os do plugin serverless, inclusive o `smoke`), e o `access-core`, cerca de 55 (ele não tem as tasks do Quarkus). O `@nx/gradle` só declara `ciTestTargetName: "test-ci"`: a opção `buildTargetName` foi removida porque **não tinha efeito** com o plugin de grafo atual.
- Os targets do Gradle têm como entradas o `settings.gradle`, o `build.gradle` da raiz e o do projeto (via `targetDefaults` com `filter.plugin: "@nx/gradle"`); o `sharedGlobals` **não** alcança esses targets, e o input `production` exclui `src/test/**`. O projeto `process-platform` do Nx é só a raiz do Gradle: em commit que mexe só nela, use o scope `workspace`.
- Testes: `pnpm nx run-many -t test -p access access-core` (ou `./gradlew :access:test`); Spotless nos dois: `pnpm nx run-many -t spotlessCheck -p access access-core`.
