# Retorno: mapa da base de observabilidade

Arquivos entregues:

- `docs/guides/observabilidade-de-recurso-novo.md` (novo, 556 linhas, 307 citações conferidas por script);
- `docs/README.md`, uma linha nova na tabela, logo depois da linha da observabilidade local.

Nada foi validado com Biome, porque a validação é de quem orquestra. As tabelas saem alinhadas por script, no estilo dos outros guias; se o `format:check` reclamar, `pnpm format` resolve.

Apoio, nesta mesma pasta: `guia-1.src.md` a `guia-3.src.md` (o texto com as citações em macro), `aliases.py` (os caminhos), `gera.py` (monta o guia e falha se um trecho não está na linha) e `confere.py` (confere o arquivo final, os links e as âncoras). Depois de mudança de código que desloque linhas, `python3 -I gera.py <worktree>` aponta cada citação que saiu do lugar e diz onde o trecho está agora.

## Os três casos novos da branch `feat/GH-179-bpmn-errors`

Lidos só pelo git, no commit `6cef21b2a`. Caminhos encurtados: `W/` é `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/` e `WT/` é o equivalente em `src/test`.

### (a) `childEscalated`: a filha avisa a mãe

Já tem:

- A linha da mãe já fechada: `W/in/engine/InterpreterWorkflow.java:1501` (`log.info("Mãe já encerrada; a escalação da filha fica sem destino"`).
- A linha da filha cuja etapa já saiu: `W/in/engine/InterpreterWorkflow.java:1514` (`log.info("Escalação sem filha à espera; nada muda run={}"`).
- O `WARN` da recusa do interpretador: `W/in/engine/InterpreterWorkflow.java:1538` (`log.warn("Escalação da filha recusada pelo interpretador; nada muda"`).
- Os fatos, com corpo e texto no painel, nas duas execuções: `apps/frontend/backoffice/src/shared/process/timeline-text.ts:293` (`'run.escalation-propagated.v1': escalationPropagatedText,`), e os de lançada, capturada e não resolvida nas linhas 290 a 292.
- A história gravada `escalations.json`, na lista do `RecordedHistoriesReplayTest`.
- Sozinho, o span `SignalExternalWorkflow:childEscalated`, pelo interceptor do worker.

Falta:

1. A história na lista do replay com os interceptors. O `WT/in/engine/WorkflowTracingReplayTest.java` é igual ao da main e não tem `errors`, `escalations` nem `signal-broadcast`: `WT/in/engine/WorkflowTracingReplayTest.java:69` (`"activities", "decision-left-queued", "decision-rejections");`).
2. A escalação repetida é descartada sem linha: `W/in/engine/InterpreterWorkflow.java:1518` (`if (escalations.accept(raised)) {`), sem `else`. O vizinho (`childEnded`) loga em `INFO` o que chega e não muda nada.
3. A linha 1501 não diz quantas escalações nem qual código ficaram sem destino. O laço para na primeira recusa: `W/in/engine/InterpreterWorkflow.java:1499` (`unsent.forEach(mother::childEscalated);`).
4. Nenhum teste confere essas linhas, nem o span. No `ChildEscalationsTest` e no `InterpreterWorkflowEscalationsTest` não há `CapturedLog` nem `SpanData`.

### (b) `signalBroadcast`, entregue por `SignalThrownRoute` e `SignalPublicationRequestedRoute`

Já tem:

- A linha do resultado, com o contexto reaberto e a contagem, nas duas rotas: `W/in/queue/SignalThrownRoute.java:45` (`() -> LOG.infof("Sinal difundido: sinal=%s execuções=%d"`) e `W/in/queue/SignalPublicationRequestedRoute.java:53` (`() -> LOG.infof("Sinal externo difundido: sinal=%s execuções=%d"`). Zero execuções também sai.
- A linha da execução que já fechou: `W/out/engine/TemporalExecutionEngine.java:417` (`LOG.infof("Workflow encerrado; o sinal não muda nada run=%s signal=%s",`).
- Sozinho, tudo o que o `InboxPoller` registra (o arquivo é igual ao da main), com o span `process <tipo>` com nome, porque os dois tipos têm esquema, e dentro dele um `SignalWorkflow:signalBroadcast` por execução.
- O fato em quem recebe (`run.signal-caught.v1`), com texto no painel.

Falta:

1. **A contagem mente.** A entrega a uma execução fechada é engolida (`W/out/engine/TemporalExecutionEngine.java:416`, `} catch (WorkflowNotFoundException closed) {`) e devolve sucesso, e o caso de uso conta todas: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/BroadcastSignal.java:71` (`.merge(CONCURRENCY).collect().asList().map(List::size);`). O texto dele diz o contrário: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/BroadcastSignal.java:54` (`/** Quantas execuções receberam a entrega. */`). Opções: a porta devolver se entregou, e a linha separar pedidas de entregues (recomendada); ou trocar o texto da linha para "inscritas".
2. A linha 417 sai sem `workspaceId`, `runId` e `operationId` no `mdc`, porque o cliente do Temporal roda em outra thread. O modelo é o `LogContext.during` do início do workflow, no mesmo arquivo. O mesmo defeito já existe na main, nas linhas dos sinais antigos.
3. No workflow, três descartes em silêncio: a entrega repetida (`W/in/engine/InterpreterWorkflow.java:675`, `if (broadcasts.add(broadcast.deliveryId())) {`), a que chega com a execução fora de andamento (`W/in/engine/InterpreterWorkflow.java:1328`, `if (!isRunning() || !signalEventsOn()) {`) e a que ninguém escuta mais (`W/in/engine/InterpreterWorkflow.java:1333`, `if (result instanceof InterpreterResult.Accepted accepted) {`). Sem linha, a rota diz "difundido a 3" e quem investiga não acha por que uma não reagiu. Falta um `log.info` com `run={}` e o nome do sinal, no padrão dos vizinhos.
4. O teste das linhas: o `SignalBroadcastRoutesTest` confere a entrega, e não o log. O vizinho confere, com `CapturedLog.assertCorrelated` (`ExternalSignalRequestedRouteTest`). O `SignalDeliveryTest` também não confere a linha 417.
5. A história `signal-broadcast.json` na lista do replay com os interceptors (item 1 do caso a).
6. **Laço de sinais.** O README do `run` nessa branch diz que não há proteção contra laço de sinais entre processos. O único jeito de ver um laço hoje é o volume de `MessageAge` com `messageType` igual a `run.signal-thrown.v1`. Medida própria do alcance é decisão do mantenedor (abaixo, M5).

### (c) `run.signal-thrown.v1` e `run.signal-publication-requested.v1`: a mensagem

Já tem:

- O esquema dos dois, com o `traceparent`: `packages/contracts/schemas/run.signal-thrown.v1.json:80` (`"traceparent": {`) e `packages/contracts/schemas/run.signal-publication-requested.v1.json:70` (`"traceparent": {`).
- O destino no barramento: `infra/terraform/envs/local/data/main.tf:253` (`"run.signal-thrown.v1"                 = ["run"]`) e a linha 254.
- O fato, o corpo e o texto do lançamento: `apps/frontend/backoffice/src/shared/process/timeline-text.ts:294` (`'run.signal-thrown.v1': signalThrownText,`).
- Sozinho, a gravação com `traceparent`, a publicação, a varredura e os spans com nome.

Falta:

1. O exemplo `valid/with-traceparent.json` dos dois. Os outros 20 eventos do barramento o têm; os exemplos novos não citam `traceparent`.
2. O runbook da DLQ (`docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md`, linha 23) lista quais mensagens da entrada externa são seguras de reprocessar, e a branch não o muda. As duas novas são seguras (a repetição cai no `deliveryId`), e isso precisa estar escrito.
3. A publicação do lado do `integration` herda a lacuna 1 do guia: a `OutboxPending` dele não vira medida.

Nada disso foi editado: está tudo fora da lista de arquivos desta tarefa.

## Decisões tomadas

1. **Forma do checklist.** Opções: tabela de duas colunas com tudo (fica como pedido, mas a citação longa deixa a linha ilegível no fonte e na tela); um quadro curto mais uma seção por tipo com "Vem sozinho" e "Tem de ser escrito". Escolhida: a segunda. Por quê: o quadro dá as duas colunas, e a seção tem espaço para o mecanismo e o exemplo. Fonte: pedido da tarefa, itens 4 e 4b.
2. **Forma da citação.** Opções: caminho inteiro no texto (exato, mas os caminhos Java passam de 100 caracteres); só o nome do arquivo (curto, ambíguo: há quatro `CommandsHandler`); link com o nome e a linha, o caminho inteiro no endereço, e o trecho ao lado. Escolhida: a terceira. Por quê: é curta, clicável e conferível por script.
3. **Número de linha num guia durável.** Opções: só o símbolo (não envelhece, mas não prova); linha e trecho (prova, e desloca com o código). Escolhida: linha e trecho, com o aviso no começo do guia e o `gera.py` para reconferir.
4. **O `docs/architecture/overview.md` diz que mensagens, Temporal e métricas não são instrumentados**, o que contradiz os ADRs 0055 e 0056 e o guia de desempenho. Opções: calar; corrigir; registrar. Escolhida: registrar na seção de lacunas do guia, porque o arquivo está fora da lista. Correção pedida: linha 212 do `overview.md`, trocar a última frase por "as mensagens e o Temporal também, e as medidas de negócio saem em EMF".
5. **Incidente sem linha de log.** O código da main loga só o de atividade. Opções: descrever como padrão ("incidente não se loga"); tratar como lacuna. Escolhida: lacuna, e o checklist pede a linha `WARN`. Por quê: a atividade já é o padrão do vizinho mais novo, e a rule `observability-delivery` proíbe parada em silêncio.
6. **O que vale como "vem sozinho".** Só o que uma biblioteca ou o driver faz sem código do recurso. Fila em Lambda ficou de fora, porque cada handler repete o código.
7. **Citação da rule nova.** O guia não cita a `observability-delivery`, que ainda não está commitada; cita a `error-handling`. A rule já aponta para o guia.
8. **Fatos de biblioteca.** O log de falha da atividade, as chaves do SDK no `mdc` e o `telemetry.enabled` desligado foram lidos nos jars que o Gradle já tinha na máquina (`temporal-sdk` 1.42.0, `temporal-opentracing` 1.42.0 e as extensões `quarkus-amazon` 3.22.1). O guia diz a biblioteca e o arquivo, e não link.

## Precisa do mantenedor

- **M1. Painel e alarme de medida de negócio.** A rule `observability-delivery` fala em "painel ou alerta" como parte do recurso; os ADRs 0011, 0014 e 0051 seguram alarmes e dashboards até haver serviço em produção. Opções: (a) painel local no Grafana que já existe, lendo as linhas EMF pelo Loki, sem alarme (ganha a visão sem ferramenta nova; a consulta não foi testada); (b) painel e alarme já (contraria os ADRs, pede revisão); (c) nenhum dos dois (fica como está). Recomendada: (a).
- **M2. Span `unknown` dos comandos internos.** Opções: (a) dar esquema a eles (nome e conferência; contraria o ADR 0040, que os quer sem esquema); (b) a lista fechada do `MessageSpan` aceitar também os comandos que o próprio serviço declara (nome sem abrir para texto livre; muda a lib e uma frase do ADR 0055); (c) deixar. Recomendada: (b).
- **M3. As lacunas da base que os recursos novos herdam.** São pequenas e independentes: o bloco EMF do `integration-consumer` (cinco linhas), as chaves nas linhas do cliente do Temporal, a linha dos incidentes sem log e o `RequestCapture` do `process`, do `access` e do `integration`. Opções: uma issue só para a base, antes ou junto da próxima fatia; ou cada fatia conserta a que toca. Recomendada: uma issue só, porque as duas sessões mexem nos mesmos arquivos.
- **M4. `operationId` nas linhas do workflow.** Opções: escrever `operação={}` no texto das linhas novas, porque o `correlationId` já está na entrada do workflow; levar as chaves por um propagador de contexto do SDK do Temporal (vale para todas as linhas e não pede biblioteca, mas entra no cabeçalho do histórico e pede prova de replay); deixar só `run={}`. Recomendada: a primeira agora, e a segunda como estudo.
- **M5. Medida do alcance de um sinal difundido.** Opções: medida nova (`SignalBroadcastReach`, número de execuções, com o tipo como propriedade), que mostra laço e difusão grande; ou só a linha de log. Recomendada: a medida, porque a branch declara que não há proteção contra laço.

## O que os outros ADRs dizem

- 0014: access logs do ALB em bucket próprio (linha 24) e alarmes e dashboards à espera do gatilho (linha 27).
- 0043: a recusa do sinal externo sai em log estruturado, sem repetir e sem DLQ (linha 71).
- 0044: o valor do segredo nunca entra no log nem no histórico (linha 18).
- 0045: o canal de tempo real é acompanhado por log JSON e métricas EMF (linha 45).
- 0040 e 0048: nada sobre log, métrica ou trace, além da topologia.

## Não conferido

O que o guia lista na última seção e, da outra branch, se os testes dela passam: nenhum foi rodado.
