# inference-langchain4j

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.inference.langchain4j`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

Os adaptadores da OpenAI (Responses API) e da Anthropic (Messages API) sobre a porta `TurnInference` de [`inference`](../inference/README.md), com o LangChain4j ([ADR 0065](../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)).

Como o adaptador se comporta:

- cada volta lê a chave na `ProviderKey` e refaz o modelo quando ela muda; um 401 ou 403 chama `invalidate()`;
- não há retentativa nem redirecionamento: uma resposta 3xx termina como `MISCONFIGURED`;
- só há `LIMITED`, `UNAVAILABLE` ou `MISCONFIGURED` quando nada foi gerado; erro dentro do fluxo, fluxo cortado ou resposta sem consumo terminam sem `TurnEnded`;
- o teto de `maxCostMicros` conta um token por byte do pedido, mais o raciocínio das voltas anteriores.

Cada falha do fornecedor gera uma linha `WARN` com `provider`, `status` (o estado da porta, ou `UNKNOWN` quando a volta termina sem fim), `httpStatus` (ou `none`) e `cause` (o nome da falha), sem chave, pedido nem resposta. A aplicação precisa manter a categoria de log `dev.langchain4j` desligada, porque a biblioteca registra a exceção com o corpo da resposta.

A aplicação monta cada adaptador com uma `ProviderKey` dela e os preços do modelo, em milionésimos de dólar por um milhão de tokens:

```java
TurnInference openAi = new OpenAiTurnInference(
    ProviderSettings.openAi(model,
        new TokenPrices(2_000_000, 2_500_000, 100_000, 10_000_000)),
    key);
```

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':inference-langchain4j')
}
```

## Comandos

```bash
pnpm nx test inference-langchain4j
pnpm nx spotlessCheck inference-langchain4j
./gradlew :inference-langchain4j:test -Pcoverage
```
