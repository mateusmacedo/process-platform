# Retorno do devops: pacote 2 (IAM, roteiros de fumaça, observabilidade)

## Situação

Os quatro itens do pedido estão feitos. **Nenhum roteiro de fumaça foi executado** (precisa do Floci) e **nenhuma consulta do Grafana foi rodada contra um Loki**.

## 1. IAM e TTL: nada a corrigir

| Serviço   | Chamada nova                                            | Role                                                                                               | Fonte                                                                                  |
| --------- | ------------------------------------------------------- | -------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| `process` | transação com o recibo, `DeleteItem`, `s3:DeleteObject` | já cobre (`PutItem`, `UpdateItem`, `DeleteItem`, `ConditionCheckItem`, `Query`, `s3:DeleteObject`) | `apps/backend/process/serverless.yml` no `HEAD`; o `s3:DeleteObject` é o da entrada 80 |
| `run`     | transação de dois `Put` (mudança e recibo)              | já cobre (`GetItem`, `PutItem`)                                                                    | `MigrationWrites.withReceipt`                                                          |
| `task`    | `PutItem` condicional, `GetItem`, `DeleteItem`          | já cobre                                                                                           | `DynamoFieldCheckReceipts.java:59-95`                                                  |

TTL em `expiresAt` nas tabelas `process`, `run` e `task`: já existe (`infra/terraform/envs/local/data/main.tf:142`, `163` e `189`), o mesmo nome que os recibos gravam (`IdempotencyRecord.EXPIRES_AT`, `ReceiptItems.EXPIRES_AT`). Nenhum `serverless.yml` nem recurso do Terraform mudou.

## 2. Roteiros de fumaça

- `process/scripts/smoke-local.sh`: chave em toda gravação; volta à revisão 1 (428 sem `If-Match`, revisão 4 com o documento antigo, repetição sem revisão nova, `restoredFrom`); conjunto de exemplo (criar, repetir, listar sem valores, abrir, 428, apagar, 404, lista vazia).
- `run/scripts/smoke-journey.sh`, `run/worker/scripts/prove-start.sh`, `run/worker/scripts/smoke-activities.sh`, `access/scripts/smoke-workspace-deletion.sh`: chave ao criar processo, salvar rascunho, desativar versão e criar conexão.
- `backoffice-bff/scripts/smoke-local.sh`: sem mudança, o `write_panel` já manda a chave.
- `smoke-migration.sh`: já alterado pelo backend; não mexi.
- `bash -n` passou nos cinco que alterei.

## 3. Observabilidade

- Dashboard **Tempo real e BFF**: gráficos novos 7 (LCP e INP, p75 por rota), 8 (CLS, p75), 9 (tela pronta, p75) e 10 (ações abandonadas por ação e motivo); série "sem medida" (`ClientMeasuresUnrecorded`) no gráfico 6.
- Dashboard **Autorização**, gráfico 8: `ReplayedRequests` do `access`, `process`, `run` e `task`, por serviço e `operation`.
- Alertas novos: `tela-lenta` (LCP > 4000 ms) e `interacao-lenta` (INP > 500 ms), p75 de 15 min, `for: 5m`, sem dado fica normal.
- Teste do módulo: medidas novas, uids dos alertas, consulta das repetições e o dashboard `realtime` na lista de destinos dos alertas. `terraform fmt -check`, `validate` e `test` passaram (28 de 28).

## 4. Documentação

`docs/guides/observabilidade-local.md`: linha do **Tempo real e BFF**, parágrafo das medidas do navegador, repetições por serviço e as duas linhas de alerta.

## Decisões

| Questão                                         | Opções                                                                       | Escolhida       | Porquê e fonte                                                                                                                                                                                                                 |
| ----------------------------------------------- | ---------------------------------------------------------------------------- | --------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Onde ficam as medidas do navegador              | dashboard novo "Navegador" (desenho 2, linha 117); o "Tempo real e BFF"      | o que já existe | o pedido aceita "o que já tem", e ele já mostra os erros do navegador; dashboard novo mexe em `main.tf` e em mais uma variável da tarefa. **Diverge do nome do desenho**                                                       |
| `ReplayedRequests` "onde o `access` já aparece" | estender o gráfico 8 da Autorização; um gráfico em cada dashboard de domínio | estender        | leitura literal do pedido; o `process` não tem dashboard próprio                                                                                                                                                               |
| O que alerta                                    | nada; LCP e INP; também tela pronta, abandono e medidas sem registro         | LCP e INP       | são a espera que a pessoa sente e têm limite publicado ([web.dev](https://web.dev/articles/defining-core-web-vitals-thresholds)); a tela pronta não tem limite definido em fonte do repositório, abandonar é escolha da pessoa |
| Amostra mínima no alerta                        | exigir um número de medidas; nenhuma                                         | nenhuma         | padrão das regras existentes. Risco: no ambiente local, uma carga lenta isolada toca o alerta                                                                                                                                  |
| Chave nos roteiros                              | gerar por chamada no auxiliar; escrita em cada chamada                       | em cada chamada | convenção dos roteiros (`smoke-<run_id>-<passo>`); o auxiliar roda em subshell e não guarda contador                                                                                                                           |
| Chave em pedidos que esperam 403, 412 e 428     | sem chave; com chave                                                         | com chave       | sem ela a resposta poderia ser o 400 do cabeçalho                                                                                                                                                                              |
| Lugar da volta à revisão no roteiro             | junto da comparação; depois da cópia                                         | depois da cópia | a cópia confere o rascunho corrente ("Análise")                                                                                                                                                                                |

## Não testado

- Roteiros contra o Floci, inclusive a ordem das recusas (chave antes de permissão e de `If-Match`) e os números de revisão esperados.
- LogQL dos gráficos e alertas contra um Loki.
- Biome nos JSON e no Markdown (fora do que o pedido manda rodar); os dois JSON mantêm a indentação de antes.

## Depende de outro papel

- **orquestrador:** regerar os OpenAPI de `board`, `run` e `task`. Até lá, `node tools/ai/check-idempotency.mjs` acusa 5 rotas (cancelamento de lote, criar e trocar plano, conferência de campo e o ensaio de automação). Os outros três `check-*` passam.
- **orquestrador:** rodar `pnpm format:check`.
- **arquiteto:** `docs/guides/observabilidade-de-recurso-novo.md`, em "Lacunas da base", ainda diz que o painel não relata tempo de tela nem desistência.
