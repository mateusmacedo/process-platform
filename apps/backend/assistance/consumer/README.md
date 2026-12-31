# assistance-consumer

Responde os pedidos de sugestão do serviço `assistance`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `assistance-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md), [ADR 0065](../../../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

## Funções

O mesmo artefato sobe em duas funções, e cada uma escolhe o handler por `QUARKUS_LAMBDA_HANDLER`.

| Função        | Fila                                  | O que faz                                                                 |
| ------------- | ------------------------------------- | ------------------------------------------------------------------------- |
| `suggestions` | `assistance-suggestions`, uma por vez | Confere chave, permissão e teto, conversa com o modelo e grava cada parte |
| `inbox`       | `assistance-inbox`, uma por vez       | Trata o `workspace.deleted.v1`: encerra as sugestões pendentes do espaço  |

- A mensagem de sugestão fica escondida por 60 s, renovados enquanto a resposta corre; a que falha volta, e a que esgota as entregas vai para a DLQ ([runbook](../../../../docs/runbooks/dlq-da-operacao-assistida.md)).
- As permissões da pessoa vêm do `access`, com o token de máquina do serviço. Sem resposta dele, nada é enviado ao fornecedor.

## Gatilho e recursos

| O quê                                                 | Dono                  |
| ----------------------------------------------------- | --------------------- |
| Filas `assistance-suggestions` e `assistance-inbox`   | Terraform             |
| DLQs das duas filas, depois de 5 entregas             | Terraform             |
| Tabela, a mesma da API (lib `assistance-persistence`) | Terraform             |
| Funções, gatilhos das filas e a role de cada função   | este `serverless.yml` |

`suggestions` tem prazo de 150 s, lote de 1 e até 5 ao mesmo tempo; `inbox` tem prazo de 60 s e lote de 1. Os endereços vêm do SSM. Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Estrutura

- `adapters/in/queue/`: os handlers das duas filas, a visibilidade da mensagem e a linha e as medidas de cada sugestão.
- `adapters/in/tool/`: as ferramentas de leitura e de parte oferecidas ao modelo, com medidas e spans.
- `adapters/out/inference/`: o adaptador determinístico, a leitura da chave de cada fornecedor, o disjuntor e a observação de cada volta. Os adaptadores da OpenAI e da Anthropic são da lib `inference-langchain4j`.
- `adapters/out/rest/`: a consulta das permissões ao `access`.
- `config/`: a raiz de composição e os limites.

## O que observar

| Sinal                                                                         | Onde nasce                                                                                                                                                                                                                                                                                                                                |
| ----------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Linha `Suggestion answered`                                                   | Uma por sugestão respondida, sem o texto da pessoa nem o do modelo: resultado, por que o laço parou (`stopped`, `loopEnd`, `partial`), etapa em que parou (`stage` e, numa consulta, `stageTool`), voltas, leituras, partes, tokens, custo, duração, fornecedor e quantos dados citados podem não existir no caminho (`unguaranteedData`) |
| `SuggestionFirstPartMillis`, `PartsRejected`                                  | Tempo até a primeira parte e partes recusadas, por motivo (como `out_of_dialect`, a regra que a linguagem de expressão não aceita)                                                                                                                                                                                                        |
| `SpendHeldAtMaximum`                                                          | Volta quebrada, interrompida ou cortada no prazo (sem o consumo): a reserva fica contada pelo máximo                                                                                                                                                                                                                                      |
| `suggestion_control_not_read`                                                 | A consulta do pedido de parar falhou; a tentativa segue e a consulta seguinte decide                                                                                                                                                                                                                                                      |
| `suggestion_parts_not_discarded`                                              | As partes de uma encerrada não saíram da tabela; a validade as apaga                                                                                                                                                                                                                                                                      |
| `SpendOverrun`                                                                | A sugestão custou mais do que o máximo reservado: a estimativa do teto está errada                                                                                                                                                                                                                                                        |
| `MessageAge`                                                                  | Idade do fato de exclusão do espaço ao chegar                                                                                                                                                                                                                                                                                             |
| `Suggestion not answered`, `Workspace not closed`                             | A mensagem volta à fila; entram no painel **Mensagens**                                                                                                                                                                                                                                                                                   |
| `ProviderTurns`, `ProviderTurnMillis`, `ProviderTokens`, `ProviderCostMicros` | Cada volta, por fornecedor; os tokens de `input` já incluem os do cache                                                                                                                                                                                                                                                                   |
| `ProviderCircuitOpen`, `Provider circuit opened`, `Provider circuit closed`   | Volta recusada com o disjuntor aberto, e a linha de quando ele abre e fecha ([guia](../../../../docs/guides/fornecedor-de-inferencia.md))                                                                                                                                                                                                 |
| `Provider key unavailable`, `Turn not completed`                              | Chave que não pôde ser lida, sem o valor; volta que não terminou completa, com o motivo                                                                                                                                                                                                                                                   |
| Spans `assistance turn` e `assistance tool <nome>`                            | Cada volta, com fornecedor, modelo, tokens e estado, e cada ferramenta, sem atributo                                                                                                                                                                                                                                                      |
| `SuggestionStageMillis`, `ToolCalls`                                          | Tempo na fila e na resposta, e as ferramentas chamadas                                                                                                                                                                                                                                                                                    |
| `SuggestionRetries`, `SuggestionRefusals`                                     | Retentativas e recusas por permissão retirada ou espaço excluído                                                                                                                                                                                                                                                                          |
| `SpendCommittedPercent`                                                       | Depois de cada sugestão: quanto do teto do mês o espaço já comprometeu                                                                                                                                                                                                                                                                    |
| `AccessUnavailable` e `Access unavailable service=`                           | O `access` não respondeu, com o motivo                                                                                                                                                                                                                                                                                                    |
| Medidas `AWS/SQS` das duas filas                                              | Mensagens visíveis e idade da mais antiga, no painel Operação assistida; a regra de fila parada toca aos 300 s nas sugestões e aos 900 s no inbox                                                                                                                                                                                         |

## Comandos

```bash
pnpm nx test assistance-consumer
pnpm nx spotlessCheck assistance-consumer
pnpm nx build assistance-consumer     # zip JVM, para o Floci
pnpm nx deploy assistance-consumer    # deploy no Floci, depois do Terraform das filas e da tabela
pnpm nx remove assistance-consumer    # tira as duas funções e os gatilhos
```

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :assistance-consumer:resolveAndLockAll --write-locks
```
