# Retorno: observabilidade nos desenhos das partes 1 a 5 da entrega 13

Situação: FINAL

Os cinco desenhos têm a seção "Observabilidade" (4.11; na parte 3, 4.12), e as 44 fatias têm a linha "Observabilidade" nos arquivos por camada e o item "Critério de aceite de observabilidade". Nada do que os desenhos já tinham saiu: contra a versão anterior ao trabalho, são só inserções (211, 149, 174, 137 e 126 linhas).

**Atenção ao commit**: os desenhos 01 e 02 entraram no `fc47d8b81` numa versão intermediária. Depois dele, os dois mudaram de novo, para seguir a decisão das 17:31 (painel "Execução") e os nomes de medida do pacote 1. Os cinco arquivos estão com alteração sem commit.

## O que entrou, por desenho

| Desenho | Coisas novas mapeadas | Casos com linha de log | Medidas novas (propostas)                                                                                                            | Pontos em aberto |
| ------- | --------------------- | ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------ | ---------------- |
| 01      | 23                    | 21                     | `MessageDeliveries`, `MessageRetentionTime`; `SignalBroadcastReach` é da M5; as contagens por fato e por descarte são as do pacote 1 | 7                |
| 02      | 12                    | 11                     | `TimerFireDelay`, `BoundaryTriggered`                                                                                                | 6                |
| 03      | 16                    | 21                     | `StartOccurrences`; reusa `TimerFireDelay`                                                                                           | 7                |
| 04      | 12                    | 8                      | nenhuma; reusa `TimerFireDelay`                                                                                                      | 4                |
| 05      | 11                    | 7                      | `ScopeTerminated`                                                                                                                    | 5                |

"Casos com linha" conta também os que usam uma linha que já existe, como a do prazo recusado e a da filha já encerrada.

## Pontos em aberto que precisam de decisão antes do código

Os 29 estão nas seções. Estes mudam o que a fatia constrói:

1. **Mensagem guardada (#183) e pendência de início (#204) que vencem**: se o vencimento for só o TTL do DynamoDB, elas somem sem linha, medida nem aviso.
2. **Expressão que falha**, de tempo, de condição ou de extração (#183, #184, #190, #194, #203, #212): nenhum desenho diz se abre incidente, conta como falsa ou é ignorada.
3. **Trace do workflow de tempo (#199)**: pela regra do ADR 0056, meses de ocorrências cairiam no trace da ativação do vínculo.
4. **Mensagem que chega antes de a execução existir (#201)**: a reentrega da fila é uma falha para o `InboxPoller`, com um `WARN` a cada volta e a DLQ no fim.
5. **Passagem pelo None sem marco e pelo link (#208 e #213)**: o desenho promete mostrá-la no diagrama, mas não diz de que registro ela sai.
6. **Mãe que espera uma filha que não encerra (#216)**: não há prazo nem estado na tela.
7. **Fatos sem tipo definido**: borda disparada, espera por condição e escopo terminado. Propus `run.boundary-triggered.v1`, `run.condition-wait-started.v1`, `run.condition-wait-withdrawn.v1` e `run.scope-terminated.v1`.

## Fatias cujo tamanho pode mudar

Não mexi em estimativa nenhuma.

| Fatia              | Motivo                                                                                                                                             |
| ------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| #182 (parte 1, F4) | três esquemas com exemplo e runbook, a rota no BFF, que o desenho não lista, e o quadro no painel                                                  |
| #183 (parte 1, F5) | falta o mecanismo que registra o vencimento da mensagem guardada                                                                                   |
| #186 (parte 1, F8) | o `process` não tem linha de log própria nem as chaves no MDC (lacuna 4 do guia): os ids vão à mão                                                 |
| #191 (parte 2, B3) | teste do trace no `continueAsNew`, que nenhum teste do repositório cobre                                                                           |
| #199 (parte 3, F2) | a maior: três mensagens novas, dois consumidores, o workflow de tempo com as linhas dele, duas medidas e as decisões de trace e de `correlationId` |
| #204 (parte 3, F7) | falta o mecanismo que registra o vencimento da pendência                                                                                           |
| #212 (parte 4, I5) | dois fatos novos com todos os elos, que o desenho não previa                                                                                       |
| #216 (parte 5, T1) | um fato, cinco linhas e uma medida                                                                                                                 |

## Decisões tomadas

1. **Lugar da seção.** Opções: seção `##` nova; subseção no fim de "4. Desenho". Escolhida: a subseção. Por quê: não renumera "5. Fatias" nem "6. Riscos", citadas por outros documentos. Fonte: o índice dos cinco desenhos.
2. **Forma nas fatias.** Opções: uma frase única; subitem nos arquivos por camada e critério em lista. Escolhida: a segunda. Por quê: a lista entra na issue sem reescrever. Fonte: o pedido.
3. **Regras comuns.** Opções: repetir nos cinco; escrever na parte 1 e citar. Escolhida: escrever na parte 1. Por quê: a instrução fica num lugar só. Fonte: `AGENTS.md` da raiz, "Instruções de IA".
4. **Onde a medida é emitida.** Opções: só fora do workflow; fato na gravação, entrega na rota e descarte pelo `Workflow.getLogger`. Escolhida: a segunda. Por quê: é o padrão que o pacote 1 está escrevendo; eu tinha escrito a primeira e corrigi ao ler o código. Fonte: `EventMeasures.java` (`packages/run-persistence`) e `WorkflowMeasures.java` (`run-worker`), ainda sem commit.
5. **Resultado como propriedade, e não dimensão.** Opções: dimensão nova; propriedade. Escolhida: propriedade. Por quê: o `MetricLines` só aceita a dimensão `Service`. Fonte: guia, lacuna 19.
6. **Uma medida de atraso para todo timer.** Opções: uma por parte; `TimerFireDelay` com `timerKind`. Escolhida: a única. Por quê: borda, início e captura respondem à mesma pergunta, e hoje um timer que não dispara não aparece em lugar nenhum. Fonte: desenho 02, seção 2.2, achado 1.
7. **Data já passada ao armar.** Opções: contar o atraso desde a data; contar desde que foi armado. Escolhida: desde que foi armado. Por quê: um prazo antigo viraria um atraso falso. Fonte: E11 da parte 2.
8. **Captura na borda.** Opções: contar tudo em `BoundaryTriggered`; contar nela só tempo, condição, mensagem e múltiplo. Escolhida: a segunda. Por quê: erro, escalação e sinal já contam em `ErrorCaught`, `EscalationCaught` e `SignalCaught`. Fonte: `EventMeasures.java`.
9. **Término na raiz.** Opções: propriedade nova em `RunTransitions`; contagem própria. Escolhida: `ScopeTerminated`, com `level`. Por quê: não muda uma medida que existe e cobre também o término de subprocesso. Fonte: D03 da parte 5 e `DynamoRuns.java`, `measureTransitions`.
10. **Painel.** Opções: painel novo de eventos; o painel "Execução". Escolhida: "Execução". Por quê: já estava decidido às 17:31; eu tinha proposto outro nome e troquei. Fonte: relatório de decisões.
11. **Nível do efeito possível.** Opções: só o fato; fato e `WARN`. Escolhida: fato e `WARN`, para todo gatilho que interrompe atividade automática. Por quê: alguém precisa conferir o sistema externo, como no incidente de atividade. Fonte: D23 da parte 1, E17 da parte 2 e D05 da parte 5.
12. **`traceparent` do item gravado por atividade do workflow.** Opções: supor que funciona; exigir prova. Escolhida: exigir prova ou registrar a lacuna. Por quê: o guia diz que nenhum teste cobre. Fonte: guia, "não conferido".

## O que não foi conferido

- Nenhum teste, build, Gradle ou Nx rodou, e nada foi visto na pilha local. Rodaram só o `biome format` nos cinco arquivos e o `check-legacy-name` (ok).
- Os nomes de medida das F1 a F3 foram lidos no código sem commit do pacote 1, cujo retorno ainda está PARCIAL. Se mudarem, a tabela "Medidas" da parte 1 e o critério de F1 a F3 mudam junto.
- As linhas citadas do `InterpreterWorkflow.java` são as do último commit; o arquivo está em edição.
- O span `StartContinueAsNewWorkflow` foi lido na biblioteca, e não visto numa execução.
- A entrega às Lambdas do `task` e do `integration` e o tratamento do cancelamento no `activity-worker` não foram seguidos no código.
- As consultas em LogQL dos quadros não foram escritas.

## Texto pronto dos critérios, por issue

Cada bloco entra no corpo da issue como está. "Seção 4.11" e "seção 4.12" são as do desenho da parte.

### #182 (parte 1, F4)

**Critério de aceite de observabilidade**

- Cada mensagem consumida escreve uma linha `INFO` com as chaves, o nome da mensagem, o `messageId`, o resultado e quantas esperas receberam, provada por teste em cada rota, inclusive com zero.
- `MessageDeliveries` sai uma vez por mensagem, com `messageType`, `messageName` e `result`, e conta zero, provado por teste.
- A entrega repetida (`messageId#activationId`) e a mensagem para ativação que deixou de esperar têm linha `INFO` com `run`, `operationId`, ativação e `messageId`.
- A mensagem de borda que cancela atividade em curso escreve `WARN` e deixa na linha do tempo que o efeito pode ter ocorrido, com texto.
- `run.message-sent.v1`, `run.message-publication-requested.v1` e `run.message-requested.v1` têm esquema com `traceparent`, exemplo `with-traceparent.json`, destino em `message_destinations`, rota na `run-inbox` e linha no runbook da DLQ.
- Um teste prova o `traceparent` no item que a projeção grava para `run.message-sent.v1`, ou a lacuna fica escrita na issue.
- `POST .../messages` passa pelo BFF com o modelo da rota na `request_completed` dos dois lados; `activation_not_waiting` tem texto no painel.
- `messages.json` está nas duas listas de replay; cada fato novo tem texto na linha do tempo, com teste.
- O painel "Execução" mostra as mensagens por resultado no Grafana local, com a consulta conferida na pilha.
- Nenhum valor da carga da mensagem aparece em linha de log ou em medida, provado por teste.

### #183 (parte 1, F5)

**Critério de aceite de observabilidade**

- O ponto em aberto 1 da seção 4.11 está decidido antes do código, e a mensagem que vence sem ninguém a esperar deixa registro (`WARN` com nome da mensagem, `messageId` e desde quando), provado por teste.
- Guardar e entregar a guardada escrevem cada um uma linha `INFO`; a segunda traz o tempo guardada e sai junto com `MessageRetentionTime`, provado por teste.
- `message_ambiguous` e `correlation_mismatch` escrevem `WARN` com o nome da mensagem, o `messageId`, a contagem de candidatas ou a execução, e o **nome** da chave; os dois contam em `MessageDeliveries`.
- Um teste procura o valor da chave de correlação em todas as linhas e medidas do caminho e não o acha.
- A falha da expressão de extração tem comportamento decidido (ponto em aberto 6) e linha com o nome da propriedade, sem o valor.
- `correlation.json` está nas duas listas de replay; o painel mostra o tempo guardado.

### #184 (parte 1, F6)

**Critério de aceite de observabilidade**

- A mensagem por predicado que chega a várias esperas escreve uma linha só, com a contagem, e conta o mesmo número em `MessageDeliveries`, provado por teste com duas esperas e com nenhuma.
- O recálculo da chave não escreve o valor em log; a falha da expressão do vínculo segue o comportamento decidido na F5 e tem linha com o nome da propriedade.
- `correlation-context.json` está nas duas listas de replay.

### #185 (parte 1, F7)

**Critério de aceite de observabilidade**

- Cada código novo de problema tem texto em PT-BR no painel, com teste.
- A atividade chamada por `operationRef` continua com a linha por tentativa e as medidas do conector, provado pelo teste do `activity-worker` que já existe ou por um novo, se o caminho mudar.
- A resposta das atividades com as operações sai na `request_completed` do `process` e do BFF, sem rota nova fora da lista.

### #186 (parte 1, F8)

**Critério de aceite de observabilidade**

- A importação aceita escreve uma linha `INFO` com o workspace, o processo, o `requestId` e as contagens; o documento externo que falhou ou foi barrado escreve `WARN` com o código e só o host; as duas provadas por teste.
- Cada recusa da importação tem `code` e texto no painel; o corpo do WSDL não aparece em log.
- Toda chamada SOAP escreve `activity_completed` ou `activity_failed` com o `code`, e conta em `ConnectorCallDuration` e `ConnectorFailures` com o valor novo de `Connector`, provado como em `connector_metrics_test.go`.
- O texto do Fault, a credencial e a entrada da atividade não aparecem em log, provado por teste.
- A chamada SOAP sai sem cabeçalho de trace para o terceiro.

### #187 (parte 1, F9)

**Critério de aceite de observabilidade**

- Cada código novo de problema tem texto em PT-BR no painel, com teste.
- A validação e a publicação com colaboração saem na `request_completed` do `process` e do BFF, sem linha nova e sem o conteúdo das definições em log.

### #189 (parte 2, B1)

**Critério de aceite de observabilidade**

- A captura na borda aparece na linha do tempo com o nome da borda e se interrompeu, e o que ela retira (a atividade, o que está dentro, os itens do "para cada" e a filha) aparece pelos fatos de retirada que já existem, provado por teste.
- A borda que interrompe atividade automática em curso escreve `WARN` com `run`, `operationId`, etapa, ativação, borda e atividade, e deixa na linha do tempo que o efeito pode ter ocorrido.
- O gatilho recusado pelo interpretador escreve `WARN` com o motivo, provado por teste.
- `boundaries.json` está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`.
- Cada código novo de validação tem texto no painel.

### #190 (parte 2, B2)

**Critério de aceite de observabilidade**

- Cada disparo por tempo conta uma vez em `TimerFireDelay`, com `timerKind` igual a `boundary`, e a data já passada ao armar não vira atraso falso, provado por teste no molde de `DynamoRunsMetricTest`.
- Cada borda disparada conta uma vez em `BoundaryTriggered`, com `trigger` e `interrupting`, provado por teste.
- O vencimento que chega depois de a atividade sair e a data já passada ao armar escrevem `INFO` com `run`, `operationId`, etapa e borda, provado por teste.
- A borda armada aparece na ativação com o vencimento, e o mesmo instante continua depois de reatribuir, pausar e migrar.
- O disparo da borda grava um fato com borda, gatilho, se interrompeu e o instante previsto, com texto na linha do tempo e, no "para cada", a quantidade de itens cancelados.
- `boundary-timers.json` está nas duas listas de replay; o painel mostra o atraso e a contagem de disparos.
- A expressão de tempo que falha tem comportamento decidido (ponto em aberto 2 da seção 4.11) e linha com a etapa e a borda, sem o valor.

### #191 (parte 2, B3)

**Critério de aceite de observabilidade**

- Cada continuação escreve `INFO` com `run`, `operationId`, os eventos do histórico que se fecha e o número da continuação, provado por teste.
- Um teste prova que as atividades da execução continuada ficam no mesmo trace do início, ou a lacuna fica escrita na issue e no ADR 0056.
- O incidente perto do teto escreve `WARN` com origem e código estáveis e tem texto na tela; a espera por ponto seguro escreve uma linha só, e não uma por passo.
- Cada ocorrência do ciclo grava o fato com o número dela e conta uma vez em `TimerFireDelay`.
- `boundary-cycles.json` está nas duas listas de replay.

### #192 (parte 2, B4)

**Critério de aceite de observabilidade**

- A captura mostra na linha do tempo o código que casou, ou que a borda pega qualquer um, com texto.
- Um teste prova que os dados do erro que saem pela borda não aparecem em linha de log.
- `boundary-errors.json` está nas duas listas de replay.

### #193 (parte 2, B5)

**Critério de aceite de observabilidade**

- Um teste prova que a mensagem e o sinal que chegam à borda contam em `MessageDeliveries` e `SignalBroadcastReach` como as outras esperas, e que a borda de mensagem conta em `BoundaryTriggered`.
- A mensagem ou o sinal que chega com a atividade já concluída cai nas linhas da parte 1 (`not_waiting` e "não escuta mais"), provado por teste.
- O fato do disparo mostra o nome da mensagem ou do sinal, sem a carga.
- `boundary-messages.json` está nas duas listas de replay.

### #194 (parte 2, B6)

**Critério de aceite de observabilidade**

- A condição que se alimenta e passa do limite escreve `WARN` com `run`, `operationId`, etapa, borda e limite, provado por teste.
- A condição que falha ao ser avaliada tem comportamento decidido (ponto em aberto 2 da seção 4.11) e linha com a etapa e a borda, sem os valores lidos nem o texto da condição.
- O disparo pela condição grava o fato da borda (da B2), com o gatilho `conditional` e texto, e conta em `BoundaryTriggered`.
- `boundary-conditions.json` está nas duas listas de replay.

### #195 (parte 2, B7)

**Critério de aceite de observabilidade**

- O gatilho que chega sem completar o conjunto escreve `INFO` com etapa, borda, gatilho e quantos faltam; o repetido escreve `INFO`; os dois provados por teste.
- O erro guardado com a etapa suspensa escreve `WARN` com o código e quantos gatilhos faltam, e a etapa aparece suspensa na tela.
- O fato da borda (da B2) diz qual gatilho completou o conjunto.
- `boundary-multiple.json` está nas duas listas de replay.

### #196 (parte 2, B8)

**Critério de aceite de observabilidade**

- Cada estado novo e cada entrada nova da linha do tempo tem texto, com teste.
- A atividade que espera um handler em `Completing` diz na tela o que ela espera.
- `boundary-event-subprocess.json` está nas duas listas de replay.

### #197 (parte 2, B9)

**Critério de aceite de observabilidade**

- Cada código novo de validação tem texto no painel, com teste.
- O disparo da borda de compensação e da de cancelamento usa o fato da borda (da B2), com o gatilho e texto.

### #198 (parte 3, F1)

**Critério de aceite de observabilidade**

- A linha do tempo diz por qual Início a execução começou, ou que ele é implícito, com teste do texto.
- Cada código novo de validação e de recusa do vínculo tem texto no painel, com teste.
- A história do ponto de início novo está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`.

### #199 (parte 3, F2)

**Critério de aceite de observabilidade**

- Ativar, atualizar e remover o vínculo escrevem cada um uma linha `INFO` com o vínculo, a versão e as contagens de inscrições, inclusive zero, provadas por teste com `CapturedLog.assertCorrelated`.
- Cada ocorrência escreve uma linha com vínculo, nó, gatilho, `occurrenceId`, resultado e `runId`, e conta uma vez em `StartOccurrences` com `trigger` e `result`; o teste cobre `fired`, `repeated` e `refused`.
- A versão desativada na hora do disparo escreve `WARN` e aparece no vínculo com texto.
- Os disparos perdidos escrevem uma linha `WARN` por recuperação, com a quantidade e os instantes, provada por teste com salto de tempo.
- Cada disparo conta em `TimerFireDelay` com `timerKind` igual a `start`.
- O `board` escreve `Inbox message handled` para `card.start-requested.v1` com o resultado certo em cada caso (criado, repetido, à espera de vaga, recusado), provado por teste.
- `binding.activated.v1`, `binding.removed.v1` e `card.start-requested.v1` têm esquema com `traceparent`, exemplo `with-traceparent.json`, destino em `message_destinations` e linha no runbook da DLQ.
- Os pontos em aberto 2 e 3 da seção 4.12 estão decididos, e um teste prova em que trace cai uma ocorrência depois de um `continueAsNew`.
- A história do workflow de tempo está nas duas listas de replay; o painel mostra as ocorrências por resultado e o atraso dos timers de início.

### #200 (parte 3, F3)

**Critério de aceite de observabilidade**

- A linha da difusão traz execuções alcançadas e Inícios disparados, e `SignalBroadcastReach` soma os dois, provado por teste com dois processos inscritos e com nenhum.
- A cadeia acima do máximo escreve `WARN` com a profundidade e o nome do sinal, conta como `refused` e aparece no vínculo com texto, provado por teste.
- Os valores do sinal não aparecem em linha nem em medida, provado por teste.

### #201 (parte 3, F4)

**Critério de aceite de observabilidade**

- A mesma mensagem cai em `started`, `delivered` ou `retained` conforme a D14, com uma linha e uma medida por caso, provado por teste.
- A reserva perdida na corrida escreve `INFO` com a execução que ganhou e o **nome** da chave; um teste procura o valor da chave em todas as linhas e medidas e não o acha.
- `startOccurred` repetido escreve `INFO` e o recusado escreve `WARN`, com `run`, `operationId`, nó e `occurrenceId`.
- A mensagem que chega antes de a execução existir tem comportamento decidido (ponto em aberto 4 da seção 4.12), sem encher o log de `WARN` nem terminar na DLQ no caso esperado.
- A recusa do nome de mensagem em uso (D12) tem texto na tela e diz qual vínculo o usa.
- A execução mostra "Iniciada pela mensagem" com o nome, sem a carga.

### #202 (parte 3, F5)

**Critério de aceite de observabilidade**

- A ocorrência de uma Receive Task instanciadora escreve a linha e conta em `StartOccurrences` com `message`, com o nó dela, provado por teste.
- Cada código novo de validação tem texto no painel, com teste.

### #203 (parte 3, F6)

**Critério de aceite de observabilidade**

- Cada mudança de variável escreve uma linha `INFO` com o nome dela e quantas condições foram avaliadas, dispararam e falharam, inclusive zero, provada por teste.
- O valor da variável e o texto da condição não aparecem em log, em medida nem no corpo de `run.environment-changed.v1`, provado por teste.
- A condição que falha tem comportamento decidido (ponto em aberto 5 da seção 4.12) e linha `WARN` com vínculo, nó e código.
- O disparo conta em `StartOccurrences` com `condition`; a condição que continua verdadeira não conta, provado por teste.
- As rotas de variáveis saem na `request_completed` do BFF e do `run` com o modelo da rota; a recusa tem código e texto.

### #204 (parte 3, F7)

**Critério de aceite de observabilidade**

- O gatilho que não completa o conjunto escreve `INFO` com quantos faltam e quando vence, e conta como `pending`; o que completa conta como `fired`; os dois provados por teste.
- O gatilho repetido escreve `INFO` e não conta de novo como disparo.
- O ponto em aberto 1 da seção 4.12 está decidido antes do código, e a pendência vencida deixa `WARN` e aparece no vínculo, provado por teste.
- O descarte pela tela escreve `INFO`, tem código e texto na recusa, e a rota está em `BFF/run_routes.go`.
- Os dados guardados na pendência não aparecem em log, provado por teste.

### #205 (parte 3, F8)

**Critério de aceite de observabilidade**

- A ocorrência diz o gateway e o alvo que disparou, na linha de log e na linha do tempo, provado por teste.
- A segunda ocorrência da mesma Conversation cai em `delivered`, com o caso dos vários grupos coberto por teste.
- Cada código novo de validação tem texto no painel, com teste.

### #206 (parte 3, F9)

**Critério de aceite de observabilidade**

- A execução iniciada pelo primeiro evento mostra na tela quais eventos ainda espera, provado no e2e.
- As mensagens seguintes caem em `delivered`, com a linha e a medida da F4, provado por teste.
- Cada código novo de validação tem texto no painel, com teste.

### #207 (parte 3, F10)

**Critério de aceite de observabilidade**

- O disparo dentro de uma execução mostra na linha do tempo o gatilho, o subprocesso e se o pai foi interrompido, com texto.
- O timer do escopo conta em `TimerFireDelay` com `timerKind` igual a `event-subprocess`, contado da ativação do escopo.
- O gatilho que chega com o escopo já encerrado escreve a linha `INFO` da parte 1 ou da parte 2, provado por teste.
- A história do caminho novo está nas duas listas de replay.

### #208 (parte 4, I1)

**Critério de aceite de observabilidade**

- O None com marco grava o mesmo fato e conta na mesma medida de hoje, provado por teste do worker.
- A passagem pelo None sem marco aparece na execução, pela fonte que fechar o ponto em aberto 1 da seção 4.11.
- A escalação lançada no fluxo normal grava os fatos da F2 com o nome do evento de lançamento.
- Cada código novo de validação tem texto no painel, com teste.

### #209 (parte 4, I2)

**Critério de aceite de observabilidade**

- A captura e o lançamento no fluxo normal contam em `MessageDeliveries` e escrevem a linha do resultado, provado por teste com o evento intermediário.
- O lançamento dentro de um laço grava um fato e publica uma vez por passagem, provado por teste.
- Os dados de entrada e de saída da mensagem não aparecem em linha de log, provado por teste.
- `intermediate-messages.json` está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`.

### #210 (parte 4, I3)

**Critério de aceite de observabilidade**

- A captura no fluxo normal conta em `SignalBroadcastReach`, e o sinal sem ninguém à escuta conta zero e tem linha, provado por teste com o evento intermediário.
- O lançamento dentro de um laço grava um fato e publica uma vez por passagem, provado por teste.

### #211 (parte 4, I4)

**Critério de aceite de observabilidade**

- Cada captura de tempo que dispara conta uma vez em `TimerFireDelay` com `timerKind` igual a `intermediate`, e a data já passada não vira atraso falso, provado por teste no molde de `DynamoRunsMetricTest`.
- A data já passada e o ciclo sem ocorrência futura escrevem `INFO` com `run`, `operationId` e etapa, provado por teste.
- `run.timer-started.v1` mostra o vencimento calculado, inclusive o da próxima ocorrência do ciclo.
- A versão publicada antes da fatia, com o bloco `timer` antigo, também conta na medida.
- `intermediate-timers.json` está nas duas listas de replay.

### #212 (parte 4, I5)

**Critério de aceite de observabilidade**

- A execução parada numa condição mostra o que espera, na etapa e na linha do tempo, com texto e teste.
- A condição que falha tem comportamento decidido (ponto em aberto 3 da seção 4.11) e escreve `WARN` com `run`, `operationId` e etapa, sem os valores nem o texto da condição.
- A condição em laço que passa do limite de passos automáticos escreve o `WARN` da B6, provado por teste.
- O painel que lê `condition` está implantado antes do `run` que o emite.
- `intermediate-conditions.json` está nas duas listas de replay.

### #213 (parte 4, I6)

**Critério de aceite de observabilidade**

- Os dois eventos do par aparecem como percorridos no diagrama da execução, provado por teste do visor e no e2e.
- O link de volta num bloco Laço respeita o teto de passagens sem o `WARN` do limite de passos, provado por teste.
- Cada código novo de validação (nome, par, conexões, borda e combinação) tem texto no painel, com teste.

### #214 (parte 4, I7)

**Critério de aceite de observabilidade**

- Cada gatilho que chega sem liberar a captura escreve `INFO` com etapa, gatilho e quantos faltam; o repetido e o que chega tarde escrevem `INFO`; os três provados por teste.
- A tela mostra os gatilhos esperados e os já ocorridos, e a linha do tempo diz qual liberou a captura (ponto em aberto 4 da seção 4.11).
- Com dois timers na mesma captura, `TimerFireDelay` conta só o que disparou.
- O lançamento com várias definições grava um fato por definição, na ordem da lista, provado por teste.
- `intermediate-multiple.json` está nas duas listas de replay.

### #215 (parte 4, I8)

**Critério de aceite de observabilidade**

- O processo com todos os eventos intermediários roda na pilha local, e cada linha do roteiro da seção 4.11 é conferida e anotada na issue.
- A busca no Loki pelos valores usados na carga, nos campos e na condição não acha nada.
- As DLQs da `run-inbox` e da `board-inbox` ficam vazias depois da rodada.

### #216 (parte 5, T1)

**Critério de aceite de observabilidade**

- O término grava um fato com o Fim, o nível e as contagens do que saiu, e cada retirada leva o motivo `terminated`; todos com texto na linha do tempo e teste.
- A atividade automática cancelada escreve `WARN` com `run`, `operationId`, etapa, ativação e atividade, e o fato diz que o efeito pode ter ocorrido.
- A mãe escreve uma linha `INFO` com quantas filhas espera e quantas seguem sozinhas; a filha escreve `INFO` com a mãe e quantas compensações deixaram de rodar; as duas provadas por teste.
- O término repetido e o retido na pausa escrevem `INFO`, provado por teste.
- Cada término conta uma vez em `ScopeTerminated`, com `level` igual a `process` ou `subprocess`, provado em `DynamoRunsMetricTest`.
- Os exemplos dos dois contratos passam na validação, e o `task` que aceita `terminated` está implantado antes do worker.
- `terminate.json` está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`; o painel mostra os términos por nível.

### #217 (parte 5, T2)

**Critério de aceite de observabilidade**

- A mensagem do Fim grava o fato com o nome dela e o do Fim, publica com o `traceparent` do item e conta em `MessageDeliveries` em quem recebe, provado por teste.
- Os dados de `inputMappings` não aparecem em linha de log, provado por teste.
- `end-results.json` está nas duas listas de replay.

### #218 (parte 5, T3)

**Critério de aceite de observabilidade**

- Cada um dos três fins grava o fato da parte 1 com o nome do Fim e o código ou o nome da declaração, provado por teste.
- O Fim de erro sem captura abre o incidente e escreve o `WARN` com origem e código, provado por teste.
- O sinal do Fim conta em `SignalBroadcastReach`, inclusive zero, provado por teste.

### #219 (parte 5, T4)

**Critério de aceite de observabilidade**

- A linha do tempo de um Multiple End mostra um fato por definição, na ordem da D08, provado por teste.
- O erro sem captura abre o incidente por último, com o `WARN`, e os outros resultados já aparecem como lançados, provado por teste.
- Cada código novo de validação tem texto no painel, com teste.

### #220 (parte 5, T5)

**Critério de aceite de observabilidade**

- O nível sem Início e sem Fim encerra com o desfecho "Concluído" na linha do tempo, em `run.closed.v1` e na tela, provado por teste.
- A escolha sem saída continua aparecendo como "Caminho sem continuação", provado por teste.
- Cada código novo de validação tem texto no painel, com teste.

### #221 (parte 5, T6)

**Critério de aceite de observabilidade**

- O término num Sub-Process multi-instância mostra qual instância terminou e que as outras seguem, provado por teste.
- A execução que espera os eventos do gateway instanciador paralelo mostra o que falta para concluir, provado por teste ou no e2e.

### #222 (parte 5, T7)

**Critério de aceite de observabilidade**

- Cada um dos nove tipos de Fim grava um fato com texto na linha do tempo, provado por um caso por tipo.
- O roteiro "Como conferir na pilha local" da seção 4.11 é percorrido com os nove tipos e anotado na issue.

### #223 (parte 5, T8)

**Critério de aceite de observabilidade**

- A conferência diz se o Fim da coreografia usa os fatos desta parte ou se a parte 18 criou os próprios.
