# Retorno: o que faltou na observabilidade da base da IA (#276)

Os quatro itens estão escritos. Terraform e checagens de texto rodados. **Nada em Java foi compilado, formatado ou testado.** Nada foi ao Floci.

## Comandos para quem orquestra

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:spotlessApply :assistance-consumer:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-consumer:test'
pnpm format:check
```

A porta `SuggestionTools` e o record `SuggestionReport` mudaram de assinatura. Procurei as chamadas com `rg`, sem compilar.

## O que mudou

### 1. Etapa na linha `Suggestion answered`

- A linha ganhou `stage=` e `stageTool=` (a ferramenta só quando `stage=consulting`).
- **Sem leitura nova na tabela.** O `StageTrail` (novo, no núcleo) é o `SuggestionProgress` de uma execução: guarda em memória o que ela manda gravar (`enter`, e `append` aceito vira `assembling`) e repassa. Começa pela etapa do registro que o `find` já lê.
- `SuggestionTools.of(attempted, progress)`: as ferramentas do consumidor gravam por esse `progress`.
- `SuggestionReport` leva `stage` e `tool`.
- Vale em todo desfecho que escreve a linha. Quando a resposta estoura em exceção, a linha é `Suggestion not answered`, **sem** etapa (não há relatório).

### 2. `Spend not measured`

Teste `keepsTheAnswerWhenTheSpendOfTheMonthCannotBeMeasured`, com `ConsumerWorld.breakSpendingOnceConcluded`. O código de produção não mudou.

### 3. Mensagens à espera

- Dois gráficos no painel Operação assistida: **Mensagens à espera** (visíveis) e **Idade da mensagem mais antiga**, das filas `assistance-suggestions` e `assistance-inbox`.
- Uma regra de fila parada por fila, pela **idade**: 300 s nas sugestões (2 x o timeout de 150 s da função) e 900 s no inbox (visibilidade de 360 s). A descrição diz o que fazer.
- Variável `waiting_queues` no módulo (nomes e limites), com padrão do ambiente local, como a `failure_queues`. **Nenhum env precisou mudar.**
- O Floci 2.7.0, a versão fixada no compose, publica a idade: `SqsMetricsPublisher.java` e `docs/services/sqs.md` na tag `2.7.0` de `floci-io/floci`. Diferença declarada lá: fila padrão conta na idade a mensagem recebida três vezes ou mais, que a AWS exclui.

### 4. `AGENTS.md`

O `assistance` entrou na raiz (introdução, "Estrutura" e tabela "Instruções de IA"; 199 linhas) e em `apps/backend/AGENTS.md` (introdução).

Também: README do consumidor, README do módulo, guia `observabilidade-de-recurso-novo.md` (a regra nova e duas referências de linha) e alinhamento de tabelas pelo Biome nos três Markdown que ele pediu.

## Testes: vermelho e sabotagem

**Terraform**: o `run` novo falhou antes da implementação; depois, 30 de 30, com `fmt -check` e `validate` limpos.

| Asserção do `tftest`     | Sabotagem que a derruba                                         |
| ------------------------ | --------------------------------------------------------------- |
| Gráficos das duas filas  | tirar um painel ou um nome de `waiting_queues`                  |
| Limite por fila          | trocar `ApproximateAgeOfOldestMessage` ou o limite              |
| Regra completa           | `noDataState` diferente de `OK`, resumo vazio, `panelId` errado |
| Regra gravada na partida | tirar o `printf` do comando                                     |
| 64 KiB                   | definição da tarefa acima do limite                             |
| Nome curto longo         | tirar a validação da variável                                   |

**Java: não houve rodada, nem do vermelho.** Os testes novos e a produção foram escritos em sequência; o vermelho não foi visto.

| Teste (`AnswerSuggestionTest`)                                 | Sabotagem que o derruba                                    |
| -------------------------------------------------------------- | ---------------------------------------------------------- |
| `reportsReadingWhenTheAttemptStopsBeforeAnyTool`               | tirar `claimed()`                                          |
| `reportsTheReadingThatWasBeingConsultedWhenTheSuggestionFails` | ferramentas com o progresso original, e não o `StageTrail` |
| `reportsAssemblingWithoutAToolAfterAPartIsStored`              | `append` não marcar a etapa                                |
| `keepsTheStageWhenThePartIsRefused`                            | marcar `assembling` sem olhar o resultado                  |
| `reportsCheckingWhenTheProposalIsReady`                        | `enter` não marcar                                         |
| `reportsReadingWhenThePersonStopsBeforeTheFirstPart`           | relatório usar a etapa do registro carregado               |
| `reportsTheStageInWhichTheLeaseWasLost`                        | idem                                                       |
| `reportsTheRecordedStageOfASuggestionThatAlreadyEnded`         | começar sempre em `queued`                                 |
| `reportsQueuedForTheSuggestionThatWasNeverTaken`               | começar sempre em `reading`                                |
| `keepsTheStageOfTheAttemptThatWasRepeated`                     | criar um `StageTrail` por tentativa                        |

| Teste (`SuggestionsFunctionTest`)                      | Sabotagem que o derruba                                                                            |
| ------------------------------------------------------ | -------------------------------------------------------------------------------------------------- |
| `writesTheStageAndTheToolInWhichTheSuggestionStopped`  | passar `""` no lugar de `report.tool()`                                                            |
| `writesOneLineWithWhatTheSuggestionDid` (ampliado)     | tirar `stage=` da linha                                                                            |
| `keepsTheAnswerWhenTheSpendOfTheMonthCannotBeMeasured` | tirar o `recoverWithNull` (a mensagem volta), o `warnf` (sem linha) ou logar a mensagem da exceção |

`FakeTools` passou a gravar `consulting` na leitura, como as ferramentas de verdade; `ObservedSuggestionToolsTest` mudou só a chamada.

## Decisões

| Questão                                                                  | Opções                                                                                         | Escolhida                              | Porquê                                                                                                                               |
| ------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------- | -------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| De onde vem a etapa                                                      | ler a tabela no fim; espelhar nas ferramentas dentro do núcleo; decorar o `SuggestionProgress` | decorar                                | sem leitura; observa o que é escrito, em vez de repetir a regra das ferramentas. Custo: a porta `SuggestionTools` ganha um parâmetro |
| Gravação da etapa que falha ou é recusada                                | a linha diz o gravado; diz o que a execução fazia                                              | o que fazia                            | o pedido é onde parou; a gravação é informativa                                                                                      |
| Desfecho sem laço (já concluída, outra execução, prazo, espaço excluído) | sem etapa; etapa gravada                                                                       | a gravada                              | já está em memória pelo `find`                                                                                                       |
| Condição do alerta                                                       | quantidade visível; idade                                                                      | idade                                  | fila que anda não é problema; uma mensagem presa é                                                                                   |
| Limites                                                                  | um só para as duas; um por fila                                                                | um por fila (300 s e 900 s)            | as visibilidades e os timeouts diferem. Números meus, a confirmar                                                                    |
| Regra de fila parada                                                     | copiar na partida por `sed`, como a de falha; gerar no Terraform                               | Terraform                              | são duas, e o `plan` confere nome e limite já trocados                                                                               |
| Nomes das filas no painel                                                | fixos no JSON; substituição pelo módulo                                                        | substituição (`"WAITING_QUEUE_NAMES"`) | nome vem da variável                                                                                                                 |
| Gráfico fora do Loki no painel de domínio                                | não fazer; exceção no `tftest` para `AWS/SQS`                                                  | exceção                                | o pedido pede a medida da própria fila                                                                                               |

## Não testado

- Java: compilação, Spotless e todos os testes.
- Os dois gráficos e a regra no Grafana e no CloudWatch do Floci (o formato da consulta não foi exercitado), inclusive o rótulo `${PROP('Dim.QueueName')}`.
- O caminho `record_too_large` com etapa (usa o mesmo `StageTrail`, sem teste próprio).
- `pnpm format:check` no repositório inteiro (rodei o Biome só nos arquivos de texto que editei).
