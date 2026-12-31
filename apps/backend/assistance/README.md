# assistance

API da operação assistida: recebe o pedido de sugestão, confere a chave do espaço, as permissões e os limites, grava o que a pessoa pode ler e enfileira só o identificador; quem responde é o [`assistance-consumer`](./consumer/README.md) ([ADR 0065](../../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)). Serviço serverless em Java 21 com Quarkus, HTTP acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

## Estrutura

São dois projetos Gradle, que viram dois projetos do Nx:

- `assistance-core` (`core/`): o domínio e os casos de uso em Java puro, sem Quarkus no classpath. O compilador barra qualquer import do runtime.
- `assistance` (`src/`): a aplicação Quarkus. O recurso JAX-RS traduz a requisição e chama o caso de uso; `UseCases` entrega os casos de uso do núcleo ao CDI.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`. Os traces HTTP vêm da lib `packages/tracing` e ficam desligados enquanto o Collector não publicar o endereço dele no SSM.

## Rotas

Todas sob `/v1/workspaces/{workspaceId}`, com o contrato em [`openapi/openapi.yaml`](./openapi/openapi.yaml). O painel as alcança pelo `backoffice-bff`, em `/panel-api`.

| Rota                                          | O que faz                                                                      |
| --------------------------------------------- | ------------------------------------------------------------------------------ |
| `GET` e `PUT /assistance/settings`            | Lê e troca a chave e o fornecedor do espaço; a troca pede `If-Match` e a chave |
| `POST` e `GET /assistance/suggestions`        | Pede uma sugestão e lista as que esperam a pessoa                              |
| `GET /assistance/suggestions/{suggestionId}`  | Lê a sugestão, as partes dela e, quando pronta, a proposta conferida           |
| `POST .../{suggestionId}/cancel` e `.../stop` | Cancela, ou para e fica com o que já veio                                      |
| `POST .../{suggestionId}/resolution`          | Registra o desfecho informado por quem pediu                                   |
| `GET /changes`                                | Registro de mudanças das sugestões da pessoa, lido pelo canal de tempo real    |

Cada pessoa tem até 3 pedidos abertos por espaço (`429 too_many_suggestions`), e o gasto com o modelo tem teto mensal por espaço. Pedir uma sugestão sobre o desenho exige `processes:read` além da permissão da intenção (`403`); o `fillField` tem as exigências dele, descritas em [Ajudar a preencher](#ajudar-a-preencher). A vaga disputada por outros pedidos responde `503 suggestion_slot_busy`: a repetição com a mesma chave resolve.

A resposta da configuração traz `spendLimitMicrosUsd`, `spendCommittedMicrosUsd` (gasto e reservado em aberto) e `spendMonth` (`aaaa-mm`, em UTC), em milionésimos de dólar. Só vão para quem tem `workspace:manage`: para os demais membros os três faltam, o gasto nem é lido e a configuração continua legível. São só de leitura: o `PUT` ignora o que vier. Quando o gasto não pode ser lido, os três faltam, a configuração continua podendo ser lida e trocada e o serviço registra `Spend not read workspaceId=...`.

A leitura de uma sugestão traz `revision`, `deadline` e, enquanto ela aguarda, `stage`:

| `stage`      | Quando                                                           |
| ------------ | ---------------------------------------------------------------- |
| `queued`     | pedida, sem consumidor                                           |
| `reading`    | o consumidor tomou a posse e prepara o pedido ao modelo          |
| `consulting` | uma ferramenta de leitura foi chamada; o nome vai em `stageTool` |
| `assembling` | uma parte foi gravada                                            |
| `checking`   | o conjunto das partes está sendo conferido                       |

Cada troca sobe a `revision` e aparece em `GET /changes`. Uma nova tentativa começa na etapa em que a anterior parou. Se a gravação de `consulting` ou de `checking` falha, a resposta segue e o consumidor registra `suggestion_stage_not_written`.

## Ajudar a preencher

A intenção `fillField` de `POST /suggestions` sugere o texto de um campo `text` ou `long-text` de uma tarefa. Ela não muda o desenho, segue a fila, as partes, o teto de gasto e a `Idempotency-Key` das outras, e nunca envia nem conclui a tarefa.

- **Pedido**: `intent`, `target { taskId, fieldId }`, `base` sem `processId` e `text` opcional.
- **Permissão**: `tasks:read` e `tasks:complete`, sem `processes:read`. `boards:read` é opcional: sem ele, o cartão não é lido.
- **Recusa** (`400 invalid_input`): tarefa fora de `open`, que a pessoa não pode responder, assumida por outra pessoa, vencida, ou campo que não é de texto. A tarefa que ela não vê responde `404`.
- **Contexto**: o serviço relê a tarefa e o cartão com o token da pessoa. Vão ao modelo, como dado, a etapa, o rótulo do campo, as instruções, o resultado esperado, a descrição, os dados do processo e o título, a descrição e os campos do cartão. Não vão identificadores, arquivos, candidatos, valores digitados no formulário nem comentários. Grupo de dados e fonte que não cabe no contexto viram uma limitação na resposta.
- **Resposta**: os trechos usados (`sourceExcerpt`), que são pedaços das fontes ou do texto da pessoa, e o valor em `explanation.fieldSuggestion`. Valor sem trecho ou de outro campo é recusado; sem base, o valor vem vazio, com a limitação.
- **Leitura**: só quem pediu, com `tasks:read` e `tasks:complete`. `suggestions:manage` pode cancelar, sem ler.
- **Retenção**: as fontes ficam na tabela só até o desfecho.

## Dados

A tabela (sugestões, partes, chamadas, configuração e gasto), as filas e as DLQs são do Terraform, e a função lê os endereços do SSM, em `/process-platform/<stage>/<região>/assistance/`. Os adaptadores da tabela são da lib [`assistance-persistence`](../../../packages/assistance-persistence/README.md). DLQ com mensagem: [runbook](../../../docs/runbooks/dlq-da-operacao-assistida.md).

## Observabilidade

A base registra sozinha a linha `request_completed` com o código da recusa, o `requestId`, o trace e as medidas por rota. O que é deste serviço (o consumidor tem o quadro dele no [README](./consumer/README.md#o-que-observar)):

| Sinal                                                | O que diz                                                                                                                                                                                                                              |
| ---------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `SpendRefusals`                                      | Pedido recusado pelo teto de gasto do mês                                                                                                                                                                                              |
| `SuggestionCancellations`                            | Cancelar ou parar, com a etapa (`Stage`) e a ação (`Action`) como propriedade                                                                                                                                                          |
| `SuggestionResolutions`                              | Desfecho registrado, com `intent` e `resolution` como propriedade                                                                                                                                                                      |
| `FillContextSources` e `FillContextOmittedData`      | Fontes reunidas e dados de fora num pedido `fillField`, com `intent`; a linha `fill_context` traz as contagens (com as do cartão), sem o texto                                                                                         |
| `AccessUnavailable` e `RequestRefusals`              | O `access` sem resposta e as recusas de cada rota, por código (como `advanced_expression`, a regra escrita à mão que a assistência não altera)                                                                                         |
| `WriteDisputes`                                      | Gravação disputada por outro pedido e repetida                                                                                                                                                                                         |
| `Suggestion <id> cancelled\|stopped by`              | Quem cancelou ou parou                                                                                                                                                                                                                 |
| `suggestion_resolved`                                | O desfecho, com as contagens da validação, sem o texto da pessoa                                                                                                                                                                       |
| `Suggestion <id> resolution repeated`                | Mesmo desfecho de novo; o diferente sai como `already has another resolution`                                                                                                                                                          |
| `Spend not read`, `Suggestion queue unavailable`     | O gasto não lido na configuração e a fila que não respondeu                                                                                                                                                                            |
| `suggestion_parts_not_discarded`                     | As partes de uma cancelada não saíram da tabela; a validade as apaga                                                                                                                                                                   |
| `PathExplanations`                                   | "Explicar caminho" por desfecho, com `outcome` (`complete`, `partial`, `refused` ou `unavailable`) como propriedade                                                                                                                    |
| `PathExplanationLimitations`                         | Quantas limitações as explicações declararam, com `code` como propriedade                                                                                                                                                              |
| `path_explained`                                     | Uma linha por pedido: desfecho, quantidade de afirmações, limitações por código, fontes sem permissão (`unreadable`), fontes cuja leitura não se completou (`unavailable`) e duração, sem conteúdo nem identificador                   |
| `Source query failed service=<dono> reason=<motivo>` | Uma fonte de "Explicar caminho" não foi lida (`run`, `task` ou `process`): o motivo é o tipo da falha (também o da resposta que não se entende), `status_<código>`, `unreadable_body` ou `too_many_runs`. `403` e `404` saem em `info` |
| `Source query cut service=<dono> reason=cancelled`   | A consulta foi cortada pelo prazo do pedido, inclusive com a fonte já lida em parte: sai em `info` e não é falha. A fonte que ficou sem leitura aparece em `unavailable` na `path_explained`                                           |
| `Path explanation unavailable source=board`          | O `board` não respondeu e o pedido saiu `503 board_unavailable`; só o tipo da falha vai na linha                                                                                                                                       |

Texto da pessoa, resposta do modelo e conteúdo das ferramentas não vão para log, medida nem trace. No ambiente local: painel **Operação assistida** do Grafana ([observabilidade local](../../../docs/guides/observabilidade-local.md)), com os alertas de falha, de gasto e das duas DLQs.

## Fornecedores do modelo

A OpenAI e a Anthropic entram pelo `assistance-consumer`, por configuração; o padrão é o adaptador determinístico. Como ligar, conferir, trocar a chave e desligar: [guia do fornecedor de inferência](../../../docs/guides/fornecedor-de-inferencia.md). A API lê o mesmo modo (`ASSISTANCE_INFERENCE`) e só com `providers` deixa de marcar a resposta como de teste.

| Sinal do consumidor                                                  | O que diz                                                     |
| -------------------------------------------------------------------- | ------------------------------------------------------------- |
| `ProviderTurns` e `ProviderTurnMillis`                               | As voltas por fornecedor, o estado e o tempo                  |
| `ProviderTokens` e `ProviderCostMicros`                              | Tokens por tipo e custo por fornecedor                        |
| `ProviderCircuitOpen` e `Provider circuit opened\|closed`            | Voltas recusadas pelo disjuntor e as trocas de estado         |
| `Provider failed`, `Provider key unavailable` e `Turn not completed` | A falha do fornecedor, a chave não lida e a volta sem sucesso |

## Adapter de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :assistance:quarkusBuild -Pruntime=container
```

O artefato `container` é o que vai para a imagem. Ele não roda no host ([ADR 0050](../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)): no Floci, o serviço sobe como Lambda pelo deploy (`pnpm nx deploy assistance`).

## Comandos

```bash
pnpm nx run-many -t test -p assistance assistance-core
pnpm nx run-many -t spotlessCheck -p assistance assistance-core
pnpm nx build assistance     # zip JVM, para o Floci
pnpm nx deploy assistance    # deploy no Floci
pnpm nx smoke assistance     # roteiro de fumaça, depois do deploy da API e do consumidor
```

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :assistance:resolveAndLockAll :assistance-core:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :assistance:resolveAndLockAll --write-locks
```
