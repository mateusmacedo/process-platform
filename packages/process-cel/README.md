# process-cel

Lib Java compartilhada com o adaptador do CEL, no pacote `dev.processplatform.process.cel`: o `CelExpressionEngine` implementa a porta `ExpressionEngine` da [`process-graph`](../process-graph/README.md) com a biblioteca `dev.cel:cel`, no dialeto do [ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md) (os grupos `etapas` e `entrada`, cada inteiro escrito e cada tamanho devolvido pelo `size` tratados como decimal e a data como texto). O dado de um campo de lista chega como lista de números ou de textos, que a expressão lê com `size()`, `in` e as macros `all`, `exists`, `exists_one`, `map` e `filter`; o número dentro de uma lista resultado também sai decimal, e o acesso por posição (`itens[0]`) não faz parte do dialeto ([ADR 0041](../../docs/adr/0041-listas-laco-declarado-e-para-cada.md)). `DataReferences`, `DecimalLiterals`, `DecimalSizes` e `FailureMessages` são auxiliares dele.

A lib existe para os dois serviços avaliarem a expressão com o mesmo adaptador: o `process` valida e simula com ele, e o `run` o usará dentro do workflow ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O adaptador não é um bean de CDI: quem o usa o cria com `new CelExpressionEngine()` (no `process`, o produtor do `UseCases`). A versão do `dev.cel:cel` é a 0.13.1, porque a 0.14 e a 0.15 falham na carga contra o protobuf 4.35.0 da plataforma do Quarkus 3.40; ao subir o Quarkus, confira se a versão nova carrega antes de trocá-la.

O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':process-cel')
}
```

## Conformidade do dialeto

O `CelExpressionEngineConformanceTest` roda os casos de conformidade contra o `CelExpressionEngine`, pelo JUnit; o painel só avalia a regra de exibição de um campo, com os casos de `form-visibility-cases.json`. O arquivo `expression-cases.json` mora em [`packages/contracts/conformance`](../contracts/README.md), e o `build.gradle` da lib o copia para o classpath de teste.

## Comandos

```bash
pnpm nx test process-cel
pnpm nx spotlessCheck process-cel
./gradlew -Pcoverage :process-cel:test :process-cel:jacocoTestCoverageVerification
```
