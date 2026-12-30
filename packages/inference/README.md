# inference

A porta de inferência dos serviços Java, no pacote `dev.processplatform.inference`: voltas com ferramentas, com limites e um relatório que o serviço sabe tratar, sem que ele conheça o fornecedor do modelo ([ADR 0065](../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)). É Java puro, com o Mutiny: nenhum fornecedor nem biblioteca de modelo entra aqui.

O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## O que tem

| Peça                         | Papel                                                                                                                  |
| ---------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `OutputShape`                | A forma da resposta: texto, escolha, sim ou não, lista e objeto, cada campo com a descrição que o modelo lê.           |
| `InferenceUsage`             | A versão do modelo, os tokens de entrada, de saída e de cache e o custo em milionésimos de dólar.                      |
| `TurnInference`              | A porta de uma volta com ferramentas: entrega as chamadas uma a uma e o fim da volta, e informa o teto de custo dela.  |
| `ToolLoop`                   | O laço entre o modelo e as ferramentas, com os limites, as recusas e o relatório (`LoopReport`).                       |
| `InferenceTool`              | A porta de uma ferramenta de leitura ou de parte.                                                                      |
| `TurnContinuation`           | O que o adaptador recebe de volta na volta seguinte, como o raciocínio do modelo.                                      |
| `TurnGate`                   | A porta por onde o serviço admite a volta e a chamada, liquida o gasto e interrompe o laço.                            |
| `TurnInferenceByProvider`    | Entrega a volta ao adaptador do fornecedor e aplica o prazo à volta inteira. Fornecedor sem adaptador fica fora do ar. |
| `DeterministicTurnInference` | O adaptador de voltas roteirizadas (`ScriptedConversation`), para teste e para o ambiente sem chave.                   |

Os adaptadores dos fornecedores ficam em outro projeto, para quem usa só a porta não levar a biblioteca deles.

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':inference')
}
```

A raiz de composição da aplicação monta o adaptador de cada fornecedor:

```java
TurnInference inference = new TurnInferenceByProvider(Map.of(
    InferenceProvider.ANTHROPIC,
    new DeterministicTurnInference(conversations, turnCeilingMicros)));
```

O adaptador determinístico segue a primeira conversa cuja condição a entrada satisfaz, uma volta escrita de cada vez.

## Laço com ferramentas

```java
ToolLoop loop = new ToolLoop(turnInference, tools, gate, limits);
Uni<LoopOutcome> outcome = loop.execute(turnRequest);
```

A reserva de uma volta só é liquidada (`TurnGate.turnEnded`) com o fim que o fornecedor informou. No prazo, na quebra da transmissão, na interrupção e no corte por limite, o teto continua contado. Por isso o adaptador de um fornecedor só emite `TurnEnded` sem consumo quando nada foi gerado.

O `TurnEnded` pode trazer uma `TurnContinuation`, que o laço guarda no `PastTurn` e devolve no pedido da volta seguinte. O conteúdo é opaco e fica só em memória: não vai para o `LoopOutcome`, para a tabela, para a fila, para o log nem para o span, e o `toString` de `PastTurn` e de `TurnEnded` só diz se ela existe. Quem monta um `PastTurn` a partir das trocas do `LoopOutcome` o faz sem continuação.

Em `InferenceUsage`, `inputTokens` é o total da entrada: `cacheReadTokens` e `cacheWriteTokens` já estão nele.

O `LoopOutcome` traz o relatório e as trocas das voltas concluídas, com as chamadas recusadas; as trocas têm texto e não vão para o log.

A lib não registra log: o serviço registra o `LoopReport`, e o adaptador, a causa de uma transmissão quebrada.

## Testes compartilhados

Os test fixtures (`java-test-fixtures`) são o lugar da suíte de contrato da porta, que cada adaptador estende: `testImplementation testFixtures(project(':inference'))`.

## Comandos

```bash
pnpm nx test inference
pnpm nx spotlessCheck inference
./gradlew :inference:test -Pcoverage
```
