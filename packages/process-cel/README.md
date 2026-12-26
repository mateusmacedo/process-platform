# process-cel

Lib Java compartilhada com o adaptador do CEL, no pacote `dev.processplatform.process.cel`: o `CelExpressionEngine` implementa a porta `ExpressionEngine` da [`process-graph`](../process-graph/README.md) com a biblioteca `dev.cel:cel`, no dialeto do [ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md) (os grupos `etapas` e `entrada` e, só na regra que mostra um campo, o grupo `formulario`, e, só na extração do valor de uma chave de correlação, a `mensagem`, avaliada com `Scope.ofMessage`, e, só no candidato de uma tarefa, a `execucao`, com quem iniciou, cada inteiro escrito e cada tamanho devolvido pelo `size` tratados como decimal e a data como texto). O dado de um campo de lista chega como lista de números ou de textos, que a expressão lê com `size()`, `in` e as macros `all`, `exists`, `exists_one`, `map` e `filter`; o número dentro de uma lista resultado também sai decimal, e o acesso por posição (`itens[0]`) não faz parte do dialeto ([ADR 0041](../../docs/adr/0041-listas-laco-declarado-e-para-cada.md)). `DataReferences`, `DecimalLiterals`, `DecimalSizes` e `FailureMessages` são auxiliares dele.

A lib existe para os dois serviços avaliarem a expressão com o mesmo adaptador: o `process` valida e simula com ele, e o `run` o usará dentro do workflow ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O adaptador não é um bean de CDI: quem o usa o cria com `new CelExpressionEngine()` (no `process`, o produtor do `UseCases`). A versão do `dev.cel:cel` é a 0.13.1, porque a 0.14 e a 0.15 falham na carga contra o protobuf 4.35.0 da plataforma do Quarkus 3.40; ao subir o Quarkus, confira se a versão nova carrega antes de trocá-la.

O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Limites

- `new CelExpressionEngine()` não tem limite; `new CelExpressionEngine(maxIterations)` limita as iterações e recusa a expressão com mais de 500 caracteres (o `board` usa este).
- A regra que mostra um campo, avaliada com `Scope.ofForm`, tem sempre o mesmo teto, em qualquer instância: `MAX_FORM_RULE_LENGTH` (500 caracteres) e `MAX_FORM_RULE_ITERATIONS` (10.000 iterações), da porta `ExpressionEngine`. Com tetos diferentes, um serviço mostraria o campo que o outro oculta. Ela também aceita só as funções de `FormRuleFunctions`, a mesma lista do `cel-form-rules.ts` do painel, e o `checkFormRule` aponta o que fica fora dela. Passado o teto, a regra inteira é recusada, mesmo que outra parte dela (num `||`) já baste, como o painel faz.
- O script de uma etapa (`evaluateScript` e `checkScript`) tem sempre os tetos da porta, em qualquer instância: `MAX_SCRIPT_LENGTH` (4.000 caracteres) e `MAX_SCRIPT_ITERATIONS` (10.000 iterações). O adaptador acrescenta o tamanho de cada valor no meio do cálculo, 100.000 caracteres ou itens (`ScriptLimits`), porque o `cel.bind` repetido dobra um texto sem iterar. Só o script aceita o `cel.bind`, e só ele aponta a linha do erro de escrita, além da posição.

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':process-cel')
}
```

## Conformidade do dialeto

O `CelExpressionEngineConformanceTest` roda os casos do dialeto (`expression-cases.json`) contra o `CelExpressionEngine`, pelo JUnit. O `FormVisibilityConformanceTest` roda os da regra que mostra um campo (`form-visibility-cases.json`), do valor que a tela guarda até o que a execução mantém, cobra e recusa; são os únicos que o painel também roda, porque só essa regra ele avalia. Os dois arquivos moram em [`packages/contracts/conformance`](../contracts/README.md), e o `build.gradle` da lib os copia para o classpath de teste.

## Comandos

```bash
pnpm nx test process-cel
pnpm nx spotlessCheck process-cel
./gradlew -Pcoverage :process-cel:test :process-cel:jacocoTestCoverageVerification
```
