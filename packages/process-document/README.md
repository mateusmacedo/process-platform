# process-document

Lib Java compartilhada com o leitor e o escritor do documento do editor de processos (`ProcessDocument`, versão 2), no pacote `dev.processplatform.process.document`. O `GraphDocument` lê o documento no `Graph` da [`process-graph`](../process-graph/README.md) e escreve o grafo de volta sobre o documento de origem, sem perder o desenho (posição, largura das raias e as chaves que o modelo não conhece). O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

A lib existe para dois serviços lerem o mesmo contrato: o `process` lê e grava o rascunho e a versão publicada, e o worker do `run` lê o grafo da versão que executa ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O documento com estrutura quebrada, ou com um campo conhecido no tipo errado, recusa com `InvalidDocument`, cuja mensagem diz o trecho (`graph.nodes[2].data`); quem lê traduz a recusa no erro da própria fronteira (no `process`, `invalid_input`).

O contrato importado (`declarations.serviceContracts`) tem leitura estrita em todo nível: um membro fora dos conhecidos recusa o documento. Ele guarda só onde cada campo da mensagem vai, e um valor, um exemplo ou um segredo vindo do arquivo importado não tem onde ficar.

A lib também converte um arquivo JSON Schema na estrutura de um item de dados (`JsonSchemaConverter`), só com o Jackson. O que não cabe volta em `omissions`, com o caminho e o motivo, e o arquivo que não dá para converter recusa com `InvalidSchema`. Os `$ref` são seguidos só dentro do documento recebido.

Depende só da `process-graph` e do Jackson (`jackson-databind`, na versão do BOM do Quarkus), os dois na API pública da lib.

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':process-document')
}
```

## Comandos

```bash
pnpm nx test process-document
pnpm nx spotlessCheck process-document
./gradlew :process-document:test -Pcoverage
```
