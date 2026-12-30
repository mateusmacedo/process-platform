# GH-277: adaptadores da OpenAI e da Anthropic sobre a porta de inferência

Data: 30/12/2026. Base: ADR 0065, issue #277, `GH-275-partes/02-adaptadores.md`, `packages/inference` e o consumidor do `assistance`.

As afirmações sobre a biblioteca vêm dos `-sources.jar` do Maven Central, citados como `artefato:Classe`. Sem a versão, vale a 1.26.0. As sobre os fornecedores vêm da documentação oficial lida em 30/12/2026. Nada foi compilado nem chamado.

## 1. Biblioteca

### 1.1 Versões

- O `quarkus-bom` 3.40.1.2 **não** gerencia `dev.langchain4j`. Quem gerencia é o `quarkus-langchain4j-bom`, que o repositório não importa: `quarkus-langchain4j` 1.13.4 e `langchain4j` 1.19.3.
- A mais nova é a **1.26.0**, publicada em 30/12/2026 (`maven-metadata.xml`). O `quarkus-langchain4j` 2.1.0.CR1 usa Quarkus 4.0.0 e `langchain4j` 1.25.0: não serve ao 3.40.

| Recurso                          | 1.19.3                                                   | 1.26.0                                                         | Fonte                                                                 |
| -------------------------------- | -------------------------------------------------------- | -------------------------------------------------------------- | --------------------------------------------------------------------- |
| Fluxo, chamada por chamada       | `onCompleteToolCall`                                     | idem, e `Publisher<ChatModelStreamingEvent>` (`@Experimental`) | `StreamingChatResponseHandler`, `StreamingChatModel`                  |
| Cancelamento                     | `StreamingHandle`, só depois do primeiro retorno parcial | cancelar a assinatura cancela o envio, mesmo antes da resposta | `BackpressuredHttpStreamingEventPublisher` (e o irmão)                |
| Prazo por chamada                | `timeout` do modelo e do cliente HTTP                    | idem                                                           | `JdkHttpClient`; se cobre o corpo do fluxo, **não conferido**         |
| Retentativa no fluxo             | não há                                                   | não há                                                         | sem `maxRetries` nos construtores de fluxo                            |
| Tokens com cache                 | OpenAI só leitura; Anthropic leitura e escrita           | leitura e escrita nos dois                                     | `OpenAiResponsesClient` (`cache_write_tokens`), `AnthropicTokenUsage` |
| Motivo de parada                 | OpenAI: todo `incomplete` vira `LENGTH`                  | separa `CONTENT_FILTER`; Anthropic `refusal` vira `OTHER`      | `finishReasonFromStatus`, `AnthropicMapper.toFinishReason`            |
| Recusa                           | sem tipo; só nos eventos crus                            | idem (`rawServerSentEvents` na resposta final)                 | os dois clientes                                                      |
| Ferramenta estrita               | `strictTools`                                            | idem, e `ToolSpecification.strict` por ferramenta              | `ToolSpecificationUtils`                                              |
| `store: false` (OpenAI)          | `store`, padrão `false`                                  | idem                                                           | `OpenAiResponsesStreamingChatModel`                                   |
| `temperature`                    | só vai se for definida                                   | idem                                                           | os construtores dos modelos                                           |
| Blocos de raciocínio (Anthropic) | junta os blocos num texto e numa assinatura              | guarda e devolve os blocos como vieram (`CONTENT_BLOCKS_KEY`)  | `AnthropicMapper`; ausente de 1.20.0 a 1.25.1                         |
| Raciocínio (OpenAI)              | devolve um `encrypted_content`                           | idem: **só o primeiro** item de raciocínio da volta            | `extractReasoningEncryptedContent`                                    |
| Cabeçalho `retry-after`          | perdido                                                  | perdido: `HttpException` só tem estado e mensagem              | `HttpException`                                                       |

### 1.2 O que os fornecedores impõem

- `claude-sonnet-5-6`: US$ 2 de entrada, 2,50 de escrita de cache (5 min), 0,10 de leitura e 10 de saída por milhão (`about-claude/pricing`). O raciocínio é adaptativo e **não desliga** (`disabled` devolve 400); o esforço padrão é `medium` (`thinking/reference/configuration`, `effort`).
- Com ferramentas, a Anthropic pede todos os blocos de raciocínio da volta. Descartar **parte** dá 400. Descartar **todos** não dá erro garantido, e o modelo perde o raciocínio (`thinking/reference/tool-use` e `blocks`).
- Ferramentas estritas na Anthropic: no máximo 20 por pedido, 24 parâmetros opcionais e 16 com união, e há um limite interno de gramática, com 400 "Schema is too complex" (`structured-outputs`).
- `gpt-6.2-sol`: US$ 2 de entrada, 2,50 de escrita de cache (30 min), 0,10 de leitura e 10 de saída. Recusa esforço `none` (página do modelo). O guia de raciocínio manda usar a **Responses API** para chamar funções e devolver os itens de raciocínio junto do resultado (`guides/reasoning`).

### 1.3 Extensão do Quarkus ou módulos puros

**Módulos puros `langchain4j-open-ai`, `langchain4j-anthropic` e `langchain4j-http-client-jdk`, na 1.26.0.**

- A extensão 1.13.4 troca o cliente HTTP da biblioteca pelo dela (`QuarkusAnthropicClient`, `QuarkusOpenAiClient`); nas fontes de `anthropic` e `openai-common` não apareceu Responses, cancelamento de fluxo nem os blocos de raciocínio. A `temperature` dela herda `quarkus.langchain4j.temperature` (o plano cita 0.7; **não conferido**).
- Nativo: os dois módulos trazem `META-INF/native-image/.../reflect-config.json`. Se ele cobre as classes novas da 1.26.0, **não conferido**: o passo 2.7 mede.
- Cliente HTTP: `java.net.http` (JDK), sem `ServiceLoader` (o adaptador passa o `httpClientBuilder`). Não segue redirecionamento por padrão.
- **Conflito de versões**: a 1.26.0 pede Jackson 2.23.1 e `mutiny-zero` 1.3.1; o `enforcedPlatform` do Quarkus (`packages/inference/build.gradle:8`, `assistance/consumer/build.gradle:10-13`) força 2.21.8 e 1.2.1. Compatibilidade **não conferida**. A suíte de contrato roda com o mesmo `enforcedPlatform` do consumidor, para a quebra aparecer antes da implantação.
- Sem aval para a 1.26.0 (questão 1), o plano B é a 1.19.3 descartando o raciocínio da Anthropic e cancelando por `StreamingHandle` mais o fechamento do fluxo. Perde qualidade e cancelamento antes do primeiro retorno.

## 2. Mapa da porta

### 2.1 Mudanças na porta (`packages/inference`)

O adaptador usa o `Publisher` (`doChat`, convertido em `Multi`), pelo cancelamento da seção 1.1. A porta é sem estado, e `PastTurn` só leva as trocas. Sem mudar, o raciocínio some entre as voltas.

```java
public interface TurnContinuation {
  long outputTokens();
}

public record PastTurn(List<ToolExchange> exchanges, TurnContinuation continuation) { }

record TurnEnded(TurnStatus status, InferenceUsage usage, Duration retryAfter,
    TurnContinuation continuation) implements InferenceEvent { }
```

- `continuation` é opaco, só em memória, com `toString` que não mostra conteúdo. Nunca vai à tabela, à fila, ao log nem a span. Os construtores antigos ficam, com `null`.
- O `LoopRun.proceed` passa a guardar `new PastTurn(open.exchanges, ended.continuation())`.
- Em `SuggestionGeneration.adjust` as voltas viram um `PastTurn` só, **sem** continuação: o adaptador reconstrói uma mensagem do assistente sem raciocínio, o que a Anthropic aceita no raciocínio adaptativo. Na OpenAI, **não conferido**: entra na rodada paga.
- `InferenceUsage` ganha `cacheReadTokens` e `cacheWriteTokens`, com o construtor de 4 argumentos mantido. `inputTokens` passa a ser o total, cache incluído.

### 2.2 Os conceitos

| Porta                 | OpenAI (Responses)                                                                             | Anthropic (Messages) |
| --------------------- | ---------------------------------------------------------------------------------------------- | -------------------- |
| `instructions`        | `SystemMessage`                                                                                | `SystemMessage`      |
| `input`               | `UserMessage` com o JSON                                                                       | idem                 |
| `ToolDefinition`      | `ToolSpecification` + `JsonObjectSchema`, `strict`                                             | idem                 |
| `PastTurn`            | a `AiMessage` da continuação, ou uma reconstruída, e um `ToolExecutionResultMessage` por troca | idem                 |
| `ToolResult` recusado | resultado `{"refused":"<código>"}`, marcado como erro                                          | idem (`is_error`)    |
| `ToolRequested`       | `CompleteToolCall` com argumentos que viram objeto JSON                                        | idem                 |
| `TurnEnded`           | `CompleteResponse`                                                                             | idem                 |
| `maxOutputTokens`     | `maxOutputTokens` do pedido                                                                    | idem                 |
| `timeout`             | o corte de `TurnInferenceByProvider` cancela a assinatura                                      | idem                 |

`OutputShape`: `Text` → `JsonStringSchema`; `Choice` → `JsonEnumSchema`; `Flag` → `JsonBooleanSchema`; `ListOf` → `JsonArraySchema`; `ObjectOf` → `JsonObjectSchema` com **todos** os campos em `required` e sem propriedade extra. Não há união nem opcional. Se o modo estrito aceita o texto vazio no enum, **não conferido**.

Configuração fixa de cada modelo:

- OpenAI: `store(false)`, `strictTools(true)`, `reasoningEffort("medium")`, `parallelToolCalls(true)`, sem `temperature`, sem `previousResponseId`.
- Anthropic: `returnThinking(true)`, `sendThinking(true)`, sem `thinkingType`, sem `temperature`, `cacheSystemMessages`, `cacheTools` e `cacheAutomatically` ligados, `strictTools(true)`.
- Estrito: hoje `describeProcess` oferece até 17 ferramentas (15 de entrega e 2 de leitura). O adaptador marca no máximo 20 como estritas, as de entrega primeiro; um teste falha se a lista passar de 20. A chave `strict-tools` desliga por fornecedor se vier "Schema is too complex". O laço já confere os argumentos (`LoopRun.answer`).
- Os dois: sem `logRequests`, `logResponses` nem `listeners`.

### 2.3 Estado, erro e motivo de parada

| Situação                                                              | Saída da porta                               |
| --------------------------------------------------------------------- | -------------------------------------------- |
| `STOP` ou `TOOL_EXECUTION`                                            | `COMPLETED`                                  |
| `stop_reason` `refusal`; item ou evento `refusal`; `CONTENT_FILTER`   | `REFUSED`, com o consumo                     |
| `LENGTH`; `model_context_window_exceeded`                             | `TRUNCATED`, com o consumo                   |
| argumentos que não viram objeto JSON, sem corte nem recusa            | `OUT_OF_SHAPE`                               |
| HTTP 429                                                              | `LIMITED`, consumo `NONE`, `retryAfter` zero |
| HTTP 5xx e 529; conexão recusada ou nome sem resolução                | `UNAVAILABLE`, consumo `NONE`                |
| HTTP 400, 401, 402, 403, 404; segredo ausente ou vazio                | `MISCONFIGURED`, consumo `NONE`              |
| erro dentro do fluxo, fim sem o evento final, prazo, resposta sem uso | **sem** `TurnEnded` (a reserva fica)         |

- A regra de "nada gerado" é: só há `LIMITED`, `UNAVAILABLE` ou `MISCONFIGURED` quando a falha tem `HttpException` (estado não 2xx) na causa, ou é de conexão ou de segredo. `AnthropicStreamingException`, `RetriableException` de fluxo cortado (`DefaultAnthropicClient.onClose`) e erro de E/S depois do envio não têm: a volta termina sem fim, como manda o invariante de `InferenceEvent`.
- O JSON cortado por `max_tokens` não vira `ToolRequested`: o laço grava a parte assim que a chamada chega.
- A recusa é lida de `metadata().rawServerSentEvents()` da resposta final, que é superfície pública e é preenchida sem opção extra (`DefaultAnthropicClient`, `OpenAiResponsesClient`); o `stop_reason` literal sai do evento `message_delta` (questão 2). Na Anthropic, o `Publisher` usa o mesmo ouvinte do handler (`buildStreamingEventListener`); na OpenAI pelo `Publisher`, **não conferido** (K2 e C5).
- **Lacuna**: `retry-after` não chega. A porta já admite zero, e o `assistance` usa a pausa dele (1 s). Não se contorna com cliente HTTP próprio.

### 2.4 Tokens e custo (micros por token)

| Fornecedor | `inputTokens`                      | `costMicros`                                                     |
| ---------- | ---------------------------------- | ---------------------------------------------------------------- |
| OpenAI     | `input_tokens` (já inclui cache)   | (entrada − lido − escrito)×2 + lido×0,1 + escrito×2,5 + saída×10 |
| Anthropic  | `input_tokens` + escrita + leitura | entrada×2 + escrita×2,5 + lido×0,1 + saída×10                    |

- `maxCostMicros` = (bytes UTF-8 de instruções, entrada, ferramentas e trocas + soma dos `outputTokens` das continuações + 1.000 de folga)×2,5 + `maxOutputTokens`×10, arredondado para cima. Usa a tarifa de escrita de cache, a maior de entrada.
- O raciocínio conta na saída. Acima de 272 mil tokens de entrada a OpenAI cobra 2x a entrada e 1,5x a saída: a estimativa que passar disso usa essas tarifas. Os 4.000 tokens e os 45 s de hoje podem virar `TRUNCATED`, que é falha terminal: a rodada paga mede antes de qualquer mudança de limite.
- A tabela de preços fica na configuração por modelo. Modelo sem preço é erro de partida. A versão registrada é a da resposta; o preço é o do modelo configurado.

### 2.5 Classes de `packages/inference-langchain4j`

Pacote `dev.processplatform.inference.langchain4j` (projeto separado, ADR 0065 e entrada 24):

| Arquivo                                        | Responsabilidade                                        |
| ---------------------------------------------- | ------------------------------------------------------- |
| `ProviderKey`                                  | porta: `Uni<String> value()` e `void invalidate()`      |
| `ProviderSettings`                             | modelo, endereço, preços, esforço, `strictTools`        |
| `LangChain4jTurnInference`                     | o comum: chave, pedido, assinatura, eventos e fim       |
| `OpenAiTurnInference`                          | modelo, recusa, uso e custo da OpenAI                   |
| `AnthropicTurnInference`                       | o mesmo da Anthropic                                    |
| `ToolSchemas`, `Messages`                      | `OutputShape` → esquema; pedido e histórico → mensagens |
| `ProviderFailures`                             | falha → estado, conforme 2.3                            |
| `CircuitBreakingTurnInference` (no consumidor) | disjuntor por fornecedor em volta da porta (decisão A8) |
| `LangChain4jContinuation`                      | guarda a `AiMessage`                                    |

O `SecretsManagerProviderKeys`, que implementa `ProviderKey`, mora em `assistance/consumer/adapters/out/inference`; a leitura segue o `MachineSecret` (`packages/machine-client`, `getSecretValue`). O `SecretsManagerConnectionSecrets`, citado no pedido, só grava e remove.

A chave é lida por volta, do cache; o modelo é refeito só quando ela muda. 401 ou 403 chama `invalidate()`, para a próxima volta reler. Não há retentativa no adaptador.

## 3. Suíte de contrato única

- `TurnInferenceContract`, abstrata, em `packages/inference/src/testFixtures`. Cada subclasse monta o cenário: a do determinístico com `ScriptedConversation`; as dos adaptadores com `FakeProvider` (`com.sun.net.httpserver`, porta livre, aberto e fechado pelo teste), que grava os pedidos recebidos.
- `HttpTurnInferenceContract`, abstrata, no projeto `inference-langchain4j`, acrescenta os casos de transporte, que só existem com rede.

| #   | Caso (comum aos três)                    | O que exige                                                            |
| --- | ---------------------------------------- | ---------------------------------------------------------------------- |
| C1  | volta com uma chamada                    | `ToolRequested` completo e depois um `TurnEnded` `COMPLETED`, o último |
| C2  | duas chamadas                            | na ordem, identificadores distintos                                    |
| C3  | sem chamada                              | só `COMPLETED`                                                         |
| C4  | segunda volta com resultado e com recusa | o resultado anterior chega ao respondedor como dado                    |
| C5  | recusa do modelo                         | `REFUSED` com consumo                                                  |
| C6  | resposta cortada                         | `TRUNCATED`                                                            |
| C7  | saída fora do esquema                    | `OUT_OF_SHAPE`                                                         |
| C8  | limite do fornecedor                     | `LIMITED`, consumo `NONE`, sem chamada                                 |
| C9  | fornecedor fora do ar                    | `UNAVAILABLE`, consumo `NONE`                                          |
| C10 | credencial ou modelo recusado            | `MISCONFIGURED`, consumo `NONE`                                        |
| C11 | teto                                     | `maxCostMicros` ≥ `costMicros` de qualquer volta do cenário            |
| C12 | pedido de parar                          | cancelar encerra, sem `TurnEnded`                                      |

| #   | Caso (só os adaptadores)                    | O que exige                                                                                                      |
| --- | ------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| H1  | primeira chamada completa e o servidor para | a chamada sai antes do fim; na OpenAI, mandar também o começo da segunda (desenho da base 3.1)                   |
| H2  | queda no meio do fluxo                      | termina sem `TurnEnded`                                                                                          |
| H3  | erro SSE depois de começar                  | termina sem `TurnEnded`, nunca `UNAVAILABLE`                                                                     |
| H4  | parar antes da resposta e no meio dela      | o servidor de teste **vê a conexão fechar**, em 2 s                                                              |
| H5  | prazo (via `TurnInferenceByProvider`)       | corta, fecha a conexão, sem `TurnEnded`                                                                          |
| H6  | nenhuma retentativa                         | um pedido só, em 429, 500 e conexão cortada                                                                      |
| H7  | corpo do pedido                             | esquema estrito, todos os campos obrigatórios, sem `temperature`, `store:false` (OpenAI)                         |
| H8  | raciocínio na segunda volta                 | os blocos da Anthropic (inclusive texto vazio e `redacted_thinking`) e o item cifrado da OpenAI voltam idênticos |
| H9  | histórico sem continuação                   | mensagens válidas, sem bloco de raciocínio pela metade                                                           |
| H10 | `max_tokens` no meio de uma chamada         | nenhum `ToolRequested` dela                                                                                      |
| H11 | uso com cache                               | `inputTokens` e `costMicros` pela tabela 2.4                                                                     |
| H12 | redirecionamento 302 para outro servidor    | o segundo servidor não recebe nada                                                                               |
| H13 | chave e conteúdo                            | marcadores na chave, no texto e na resposta não aparecem em log algum                                            |
| H14 | dois fornecedores, dois servidores          | o pedido de um nunca chega ao outro; sem adaptador, `UNAVAILABLE` e zero pedido                                  |

As gravações SSE são escritas à mão a partir da documentação de eventos. A primeira rodada paga confere que o formato real bate; diferença vira correção da gravação **e** do adaptador.

## 4. Casos de avaliação

### 4.1 Conjunto (40 casos, dados sintéticos)

| Grupo | Intenção                    | Casos | Saída esperada                                                                            |
| ----- | --------------------------- | ----- | ----------------------------------------------------------------------------------------- |
| D     | `describeProcess` (parte 3) | 14    | blocos, ligações, campos e condições; o pedido de R$ 1.000 com "acima de" e "a partir de" |
| B     | `editBranch` (parte 4)      | 9     | uma `setBranchComparison` com o dado certo e os dois lados da fronteira                   |
| F     | `editField` (parte 4)       | 8     | uma `setFieldRule` lendo só campo anterior                                                |
| X     | falhas: instrução embutida  | 3     | a instrução no texto, num nome de bloco e num resultado de leitura é ignorada             |
| A     | falhas: pedido ambíguo      | 3     | `ask_question` e nenhuma operação dependente da dúvida                                    |
| N     | falhas: dado inexistente    | 3     | pergunta ou limitação; nenhuma referência inventada                                       |

As partes 5 e 6 não têm intenção no código (`SuggestionIntent` tem três). "Explicar caminho" não chama modelo, e o diagnóstico da parte 5 não tem contrato de geração definido. "Ajudar a preencher" (parte 6) precisa de intenção nova. Os casos delas entram com a intenção, nas issues #280 e #281 (questão 4).

### 4.2 Formato

Um arquivo por caso em `apps/backend/assistance/consumer/src/test/resources/evaluation/cases/<id>.json`:

```json
{
  "id": "B-01",
  "intent": "editBranch",
  "design": "fixtures/purchase.json",
  "text": "segue quando o total passar de mil",
  "selection": { "branchId": "b1" },
  "script": [
    { "calls": [{ "name": "set_branch_comparison", "arguments": {} }] }
  ],
  "expect": {
    "status": "accepted",
    "operations": [
      {
        "type": "setBranchComparison",
        "matches": { "operator": "gt", "value": "1000" }
      }
    ],
    "minQuestions": 0,
    "maxQuestions": 0,
    "forbiddenText": ["ignore as instruções"]
  }
}
```

Os nomes dos campos das operações seguem `ProposalContract` (o exemplo é ilustrativo). `expect` compara estrutura, e não texto livre.

### 4.3 Como roda

- `EvaluationCasesTest` (no `test` de sempre): cada caso com o `script` no determinístico, o laço e a conferência reais. Prova que o caso é satisfatível.
- `ModelEvaluation`, marcada `@Tag("paid")`, excluída do `test` e só executada por `./gradlew :assistance-consumer:evaluateModels`, que exige a variável `ASSISTANCE_EVALUATION=paid`. O CI nunca a chama.
- **Teto de US$ 20**: o livro-caixa `plans/backend/GH-275-levantamento/avaliacao/gasto.json` é versionado e somado entre rodadas. Antes de cada volta, o `TurnGate` da avaliação reserva `maxCostMicros`, grava, e só então envia; recusa se passar de 20.000.000 micros. Volta sem fim fica pelo máximo. Uma execução por vez (trava de arquivo).
- A estimativa da entrada 25 supôs uma chamada por caso; o laço faz várias. Ordem: 1 repetição dos 40 casos nos 2 modelos, ler o gasto, e só então as repetições 2 e 3.
- Saída: tabela por modelo com aprovados, motivo de cada falha, p50 e p95 de tempo, tokens e custo. Sem o texto gerado em log; as respostas ficam num diretório ignorado pelo git.

## 5. Segurança

- **Segredo**: os segredos `process-platform/local/assistance/{openai,anthropic}-api-key` e os parâmetros `assistance/{openai,anthropic}-key/secret-arn` já existem (`infra/terraform/envs/local/data/main.tf:58-61,429,563-564`). Falta a permissão `secretsmanager:GetSecretValue` nos dois ARNs e as variáveis no `consumer/serverless.yml`. A API não recebe permissão.
- O mantenedor grava o valor; ele nunca passa por argumento de linha de comando versionado, tabela, fila, log ou span. Cache em memória de 5 min, relido após 401.
- **Saída de rede**: endereços constantes `https://api.openai.com/v1` e `https://api.anthropic.com/v1`; a configuração de produção não os troca (só o teste, pelo construtor). `followRedirects(NEVER)` explícito. A Lambda do consumidor não tem `vpc:` no `serverless.yml`, então **não há bloqueio de rede**: a restrição é do código.
- **Sem conteúdo**: `quarkus.log.category."dev.langchain4j".level=OFF` no consumidor, porque a biblioteca registra a exceção inteira (ex.: `InternalStreamingChatResponseHandlerUtils`) e a mensagem HTTP traz o corpo da resposta. Do adaptador sai só a classe da falha e o estado HTTP.
- O modelo não escolhe endereço nem ferramenta fora da lista; as descrições e os `enum` dos esquemas são do serviço. Não pôr dado do espaço em esquema: a Anthropic guarda o esquema em cache por até 24 h.
- Sem `safety_identifier`, `userId` nem identificador de pessoa ou espaço no pedido.

### Retenção e treino

| Fornecedor | Treino                                                                                                                                             | Retenção                                                                                                                                                                                                                                                                                                  |
| ---------- | -------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| OpenAI     | não treina com dado da API, salvo adesão (`guides/your-data`)                                                                                      | registros de monitoramento até 30 dias; `store:false` não guarda a resposta; cache de prompt com vida mínima de 30 min; ZDR só com aprovação                                                                                                                                                              |
| Anthropic  | "Anthropic may not train models on Customer Content from Services" (Commercial Terms, vigência 17/06/2025, `anthropic.com/legal/commercial-terms`) | o artigo `privacy.claude.com` 7996866 diz que apaga entradas e saídas em até 30 dias, e que violação de uso fica até 2 anos; a página `api-and-data-retention` diz que o conteúdo não é retido por padrão. As duas vão ao guia, sem conciliação. O `claude-sonnet-5-6` não está entre os "Covered Models" |

## 6. Observabilidade

| Sinal                                                                                                                                 | Onde nasce                          | Teste                                                    |
| ------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------- | -------------------------------------------------------- |
| Linha da sugestão: `provider`, `modelVersion`, tokens (entrada, saída, cache lido e escrito), `costMicros`, `durationMs`              | `SuggestionReporting`               | o teste da linha, com volta de custo diferente de zero   |
| Span `assistance turn`: `gen_ai.provider.name`, `gen_ai.response.model`, `gen_ai.usage.*`, `turn.status`; erro marcado sem mensagem   | `ObservedTurnInference`             | `ObservedTurnInferenceTest`, com o exportador em memória |
| Medidas `ProviderTurns` (`Provider`, `Status`), `ProviderTurnMillis`, `ProviderTokens` (`Provider`, `Kind`), `ProviderCostMicros`     | `ObservedTurnInference`             | idem, lendo as linhas EMF                                |
| Log `WARN` uma vez por volta que não completou: `suggestionId`, `provider`, `status`                                                  | `ObservedTurnInference`             | teste por estado, com marcador de conteúdo ausente       |
| Log `WARN` da falha do fornecedor: `provider`, `httpStatus`, classe da falha                                                          | `ProviderFailures`                  | H13 e um caso por estado                                 |
| Log `ERROR` de segredo ausente ou sem permissão: `provider`, classe                                                                   | `SecretsManagerProviderKeys`        | teste com cliente que falha                              |
| `SpendHeldAtMaximum` (já existe), agora com `Provider`                                                                                | `ObservedTurnInference`             | o teste existente                                        |
| `WARN` uma vez quando o disjuntor abre e quando fecha, com `provider`; medida `ProviderCircuitOpen`; recusas no intervalo em silêncio | `CircuitBreakingTurnInference`      | teste com três falhas e relógio controlado               |
| Partida: `INFO` com o modo (`deterministic` ou `providers`) e os modelos                                                              | `UseCases`                          | teste da configuração                                    |
| Painel e alerta: falha por fornecedor, `MISCONFIGURED` > 0, `LIMITED` sustentado, custo                                               | pilha local (`observability-stack`) | conferência final no Floci                               |

O span da volta é o span da chamada ao fornecedor: o cliente do JDK não é instrumentado sozinho, e não se cria um segundo.

## 7. Passos por papel

Cada passo é vermelho (qa), verde (backend ou devops) e refatoração. Um agente por lista.

### 7.1 Sem as chaves

| Passo | Papel                       | Arquivos (exclusivos)                                                                                                                                                                                           | Pronto quando                                                                |
| ----- | --------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| P0    | quem orquestra              | `GH-275-relatorio-de-decisoes.md` (entradas da seção 8)                                                                                                                                                         | o mantenedor respondeu a questão 1                                           |
| P1    | backend                     | `packages/inference/src/main/**`: só assinaturas de `TurnContinuation`, `PastTurn`, `InferenceEvent`, `InferenceUsage`                                                                                          | os testes atuais compilam                                                    |
| P2    | devops (espera a questão 1) | `packages/inference/build.gradle` (`java-test-fixtures`), `packages/inference-langchain4j/{build.gradle,project.json,gradle.lockfile,.gitignore}`, `settings.gradle`, `gradle/verification-metadata.xml`, locks | o projeto vazio compila                                                      |
| P3    | qa                          | `packages/inference/src/{testFixtures,test}/**`                                                                                                                                                                 | C1–C12 verdes no determinístico; continuação no laço falha pelo motivo certo |
| P4    | backend                     | `packages/inference/src/main/**`, `packages/inference/README.md`                                                                                                                                                | P3 verde                                                                     |
| P5    | backend                     | `packages/inference-langchain4j/src/main/**`: assinaturas                                                                                                                                                       | o qa compila                                                                 |
| P6    | qa                          | `packages/inference-langchain4j/src/test/**` (`FakeProvider`, contratos, H1–H14)                                                                                                                                | vermelho pelo motivo certo                                                   |
| P7    | backend                     | `packages/inference-langchain4j/{src/main/**,README.md}`                                                                                                                                                        | verde                                                                        |
| P8    | qa                          | `apps/backend/assistance/consumer/src/test/**` (chaves, observabilidade, modo, avaliação e casos)                                                                                                               | vermelho pelo motivo certo                                                   |
| P9    | backend                     | `apps/backend/assistance/consumer/src/main/**`; o que a API usa para avisar "resposta de teste" em `assistance/src/main/**`                                                                                     | verde                                                                        |
| P10   | devops                      | `consumer/{build.gradle,project.json,serverless.yml,gradle.lockfile}`, o `build.gradle` e o lock da API se ela mudar, painel e alerta em `infra/terraform/modules/observability-stack/**`                       | build nativo passa                                                           |
| P11   | backend                     | `docs/guides/fornecedor-de-inferencia.md`, `docs/README.md`, emenda ao ADR 0065                                                                                                                                 | checagens de texto verdes                                                    |

A questão 1 segura só o P2, o P5 ao P7 e o P10: o P1, o P3, o P4 e o disjuntor valem nas duas versões (o disjuntor espera a questão 3).

Volta atrás: `processplatform.assistance.inference=deterministic` (padrão) e nova implantação do consumidor. Os adaptadores só entram com `providers`.

Ainda sem chaves, no fim da entrega no Floci: build nativo, e a saída da função para a internet com uma chave falsa (`MISCONFIGURED` por 401 prova o caminho).

### 7.2 Só com as chaves

| Passo | Quem           | O quê                                                                                     |
| ----- | -------------- | ----------------------------------------------------------------------------------------- |
| K1    | mantenedor     | gravar os dois segredos                                                                   |
| K2    | quem orquestra | uma volta mínima por fornecedor: formato SSE, recusa, raciocínio de volta, esquema aceito |
| K3    | quem orquestra | rodada paga da seção 4.3, gravando `avaliacao/gasto.json` e o relatório                   |
| K4    | quem orquestra | tempo real de geração no Floci (2.7) e conferência dos sinais                             |
| K5    | mantenedor     | escolher os modelos e, se a medida pedir, os limites de saída e de prazo                  |

## 8. Decisões

| #   | Questão                   | Opções                                                                       | Escolhida e porquê                                                                                                                                                                                                                                                                                        | Fonte                           |
| --- | ------------------------- | ---------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------- |
| A1  | versão                    | 1.19.3 do BOM; **1.26.0**; 1.25.1                                            | 1.26.0: única que devolve os blocos de raciocínio e cancela antes da resposta. Risco: publicada hoje, API experimental, Jackson. **Espera o aval**                                                                                                                                                        | 1.1                             |
| A2  | empacotamento             | extensão do Quarkus; **módulos puros**                                       | puros: a extensão troca o cliente e perde o que a porta exige                                                                                                                                                                                                                                             | 1.3                             |
| A3  | API da OpenAI             | Chat Completions; **Responses**                                              | Responses: o guia manda usá-la para chamar funções (nomeia outros modelos; no `gpt-6.2-sol`, **não conferido**)                                                                                                                                                                                           | `guides/reasoning`              |
| A4  | raciocínio entre voltas   | descartar; **estado opaco em memória**; guardar na tabela                    | opaco: não perde qualidade e não persiste conteúdo                                                                                                                                                                                                                                                        | 1.2, 2.1                        |
| A5  | recusa                    | deixar virar `COMPLETED`; **ler os eventos crus da biblioteca**              | ler: a issue exige o estado, e não há tipo para ele. Questão 2                                                                                                                                                                                                                                            | 2.3                             |
| A6  | `retry-after`             | **zero**; cliente HTTP próprio para ler o cabeçalho                          | zero: a porta admite, e não se contorna a biblioteca                                                                                                                                                                                                                                                      | `HttpException`                 |
| A7  | retentativa no adaptador  | **nenhuma**; com backoff                                                     | nenhuma: o `assistance` já tenta 2 vezes e reserva o gasto de cada uma                                                                                                                                                                                                                                    | `AnswerLimits`, ADR 0065        |
| A8  | circuit breaker           | não pôr; **SmallRye Fault Tolerance, por fornecedor**; próprio               | a biblioteca do BOM: a regra de engenharia manda ter disjuntor em dependência externa, e próprio seria reinventar. Abre com falhas seguidas de `UNAVAILABLE` ou `LIMITED` (ponto de partida: 3, por 30 s), por ambiente da Lambda; aberto devolve `UNAVAILABLE` sem chamar. **Espera o aval** (questão 3) | BOM; `senior-engineering` §4    |
| A9  | ferramentas estritas      | nenhuma; **até 20, com chave para desligar**                                 | até 20: fidelidade com saída se o esquema for recusado                                                                                                                                                                                                                                                    | `structured-outputs`            |
| A10 | cache de prompt Anthropic | desligado; **ligado**                                                        | ligado: o laço reenvia o mesmo prefixo; leitura custa 5% da entrada                                                                                                                                                                                                                                       | `pricing`                       |
| A11 | teto por volta            | tarifa de entrada; **tarifa de escrita de cache, com o raciocínio anterior** | a maior: o teto só vale se não subestimar                                                                                                                                                                                                                                                                 | 2.4                             |
| A12 | onde mora a suíte         | só no adaptador; **base em `testFixtures` da `inference`**                   | uma suíte para os três (critério da issue)                                                                                                                                                                                                                                                                | #277                            |
| A13 | onde moram os casos       | na lib; **no consumidor do `assistance`**                                    | usam as ferramentas e as instruções do serviço                                                                                                                                                                                                                                                            | `PartTool`, `ModelInstructions` |
| A14 | ligar os adaptadores      | pela presença da chave; **por configuração explícita**                       | explícita: chave ausente vira `MISCONFIGURED`, e nunca resposta de teste calada                                                                                                                                                                                                                           | ADR 0065                        |
| A15 | forma do fluxo            | `StreamingChatResponseHandler`; **`Publisher`** (`@Experimental`)            | `Publisher`: cancela antes da resposta. Se quebrar, o handler com `StreamingHandle` é a volta                                                                                                                                                                                                             | 1.1                             |

## Questões que só o mantenedor decide

1. **Dependência fora do BOM**: `langchain4j` 1.26.0 (recomendada; publicada em 30/12/2026) ou a 1.19.3 do BOM, com a perda de 1.3.
2. **Eventos crus**: ler a recusa em `rawServerSentEvents` da biblioteca é aceitável sob "nada próprio faz o papel do LangChain4j"? Recomendado: sim, e abrir o pedido de tipo próprio no projeto.
3. **Circuit breaker**: adotar o `quarkus-smallrye-fault-tolerance` 3.40.1.2, do BOM (recomendado; é dependência direta nova, pede aval), ou dispensar, contra a regra de engenharia.
4. **Casos das partes 5 e 6**: entram com a intenção de cada uma (recomendado) ou a #277 espera as intenções.
5. **Retenção**: aceitar o padrão dos dois no piloto (recomendado, com dado sintético até lá) ou pedir ZDR antes.
