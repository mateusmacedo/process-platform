# Pedido ao agente `observabilidade-pacote-1`

Aberto em 24/12/2026, 17:22. Descrição: observabilidade do primeiro pacote da entrega 13, no backend.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-179` do checkout principal (branch `feat/GH-179-bpmn-errors`), no primeiro pacote da entrega 13: erros (#179), escalações (#180) e sinais (#181) do BPMN, do motor à execução. O código do pacote está com commit e com os testes passando. Falta a observabilidade dele, que o mantenedor cobrou em 24/12/2026: "percebi que observabilidade vou deixada de lado, o projeto conta com uma solida base já implementada que já pega alguma coisa, porem com os novos recursos isso devia ter sido considerado". Todo recurso novo nasce com o log, a métrica, o rastro e o painel dele.

## Fontes, para ler inteiras antes de escrever

1. O guia da base, escrito hoje pela outra sessão e ainda sem commit (SOMENTE LEITURA, não edite nada naquela worktree): `.claude/worktrees/GH-224/docs/guides/observabilidade-de-recurso-novo.md`. Seções "Inventário do que existe", "Checklist por tipo de mudança" (cada tipo traz "Vem sozinho", o mecanismo e "Tem de ser escrito", com o exemplo a copiar), "Três caminhos que enganam", "Conferir no ambiente local" e "Lacunas da base".
2. A análise que a outra sessão fez deste pacote, lida no commit `6cef21b2a` (SOMENTE LEITURA): `.claude/worktrees/GH-224/tmp/friday-13/observabilidade/retorno-mapa.md`, seções "Os três casos novos", "Decisões tomadas" e "Precisa do mantenedor".
3. Os ADRs 0051, 0052, 0055, 0056 e 0057 e `docs/guides/observabilidade-local.md`.
4. O que o pacote criou: `git diff --stat origin/main..HEAD -- apps/backend packages infra` e os retornos em `plans/backend/13-levantamento/retornos/` (179-execucao, 180-execucao, 181-execucao, 181-ordem, 179-run-escuta).

## O que fazer

### 1. Auditar o pacote inteiro contra o checklist do guia

Para cada coisa nova do pacote (use o `git diff` como lista), ache o tipo dela no checklist e confira, no código, o que "vem sozinho" e o que "tem de ser escrito". A auditoria cobre, no mínimo:

- os efeitos novos do interpretador projetados pelo worker: erro lançado, capturado, sem captura e propagado; escalação lançada, capturada, sem captura e propagada; sinal lançado, capturado e as inscrições;
- os fatos novos da linha do tempo e da outbox (`run.error-*`, `run.escalation-*`, `run.signal-*`) e o incidente `unhandled-error` com a resolução `fail`;
- os marcadores de versão do workflow `bpmn-errors`, `bpmn-escalations` e `bpmn-signals`;
- o sinal do Temporal de workflow para workflow (`childEscalated`) e o resumo `CaughtByCaller` na entrada da execução filha;
- o sinal do Temporal que nasce de rota de fila (`signalBroadcast`, entregue por `SignalThrownRoute` e `SignalPublicationRequestedRoute`), a difusão (`BroadcastSignal`), as inscrições e a entrega única por sinal (`Interpreter.receive`);
- as mensagens novas (`run.signal-thrown.v1` e `run.signal-publication-requested.v1`) e a entrada externa `PUBLISH_SIGNAL` na integração;
- a leitura nova `signalSubscriptions` e a falha definitiva de atividade tratada como erro BPMN.

### 2. Corrigir tudo o que a auditoria achar, na causa

O que a análise da outra sessão já apontou, para conferir no código e corrigir (não se limite a isso):

- (a) `childEscalated`: os históricos `errors`, `escalations` e `signal-broadcast` fora da lista do `WorkflowTracingReplayTest`; a escalação repetida descartada sem linha de log; a linha da mãe já encerrada sem dizer quantas escalações nem qual código; nenhum teste conferindo as linhas nem o span.
- (b) `signalBroadcast`: a contagem de entregas do `BroadcastSignal` conta também a entrega a execução fechada, que o `TemporalExecutionEngine` engole, contra o que o próprio texto dele diz; a linha de log dessa entrega sem `workspaceId`, `runId` e `operationId` no contexto; três descartes em silêncio no workflow (sinal repetido, execução que não escuta, recusa do interpretador); o `SignalBroadcastRoutesTest` sem conferir o log (o vizinho `ExternalSignalRequestedRouteTest` confere com `CapturedLog.assertCorrelated`).
- (c) mensagens novas: falta o exemplo `valid/with-traceparent.json` dos dois esquemas em `packages/contracts` (os outros eventos têm); o runbook `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md` não diz que as duas são seguras de reprocessar.

O que os retornos deste pacote já apontavam como sem registro: o sinal sem nenhum inscrito, descartado sem linha; a recusa da entrega de um sinal pelo interpretador; a escalação que a mãe encerrada recusa; nenhum fato novo em medida de negócio.

### 3. Decisões já tomadas (valem as recomendadas da análise; registradas no relatório de decisões às 17:22)

- M1, painel e alarme: painel local no Grafana lendo as linhas EMF pelo Loki, sem alarme. Confira no guia e no repositório como os painéis locais são provisionados; se já existe um painel da execução, acrescente a ele as medidas novas; se não existe nenhum mecanismo de painel provisionado, NÃO invente um: descreva no retorno o que existe e o que faltaria.
- M2, span "unknown" dos comandos internos: a lista fechada do `MessageSpan` passa a aceitar os comandos que o próprio serviço declara, para as mensagens novas não saírem como "unknown". Faça só se a mudança ficar dentro dos arquivos desta lista; se ela pedir arquivo que a outra sessão alterou (confira com `git -C .claude/worktrees/GH-224 status --short` e `git -C .claude/worktrees/GH-224 diff --stat origin/main`), não faça e diga no retorno.
- M4, `operationId` nas linhas do workflow: escrever no texto das linhas novas.
- M5, medida do alcance de um sinal difundido (`SignalBroadcastReach`, ou o nome que o padrão das medidas existentes pedir): criar, porque não há proteção contra laço de sinais. Medidas novas também para os fatos de erro, de escalação e de sinal e para os descartes, no padrão das medidas EMF que o `run` já tem (`dev.processplatform.metrics`).
- M3, lacunas da base que não são deste pacote (bloco EMF do `integration-consumer`, chaves nas linhas do cliente do Temporal, incidente sem linha de log, `RequestCapture` de outros serviços): NÃO corrigir aqui; listar no retorno o que este pacote herda.

### 4. Testes e documentação

- Cada linha de log e cada medida nova com teste, no padrão dos testes de log e de medida que o repositório já tem (o guia aponta os exemplos).
- README do `run`, do worker e da integração onde descrevem logs, medidas e rastros; ADR 0057 com um item de observabilidade (o que cada caminho novo registra), revisado no lugar; o runbook da DLQ.

## Regras (definições do mantenedor)

- Nada deduzido, suposto ou pressuposto: leia o código antes de escrever; cada afirmação do retorno leva arquivo e linha; o que não conferir, diga.
- Siga `apps/backend/AGENTS.md`, as rules `services-java`, `services-errors` e `error-handling` (logue uma vez, onde o erro é tratado, em JSON, sem dado sensível; os sete princípios de log), `apps/backend/run/AGENTS.md` e README (determinismo do workflow do Temporal: log dentro do workflow só pelo logger do workflow, que não repete no replay; nenhuma chamada nova que mude o histórico; se algo mudar o histórico gravado, diga). Código e nomes em inglês; comentários, Javadoc e documentação em PT-BR com acentuação correta; nomes de teste em inglês. Comentário só do porquê, acima da declaração, nunca dentro do corpo. Spotless (Eclipse, 2 espaços, 80 colunas). Cobertura acima de 90% em linhas e ramos no que criar ou alterar. Nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Segredo e dado pessoal fora do log: os valores da carga de um sinal, de um erro e de uma escalação NÃO vão para o log nem para a medida; vão o nome, o código, os ids e as contagens.
- Arquivos que você pode alterar: `apps/backend/run/**`, `packages/run-persistence/**`, `apps/backend/integration/**`, `packages/integration-persistence/**`, `packages/contracts/**`, `packages/tracing/**` e `packages/outbox/**` (só se a M2 ou um exemplo existente pedir), `docs/adr/0057-*.md`, `docs/runbooks/**`, e a pasta dos painéis locais, se existir e a M1 pedir. NADA em `apps/frontend` (outro agente edita agora), em `apps/backend/task`, `packages/task-persistence`, `apps/backend/backoffice-bff`, `docs/guides/` nem em `.agents/`.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. NÃO rode gradle, nx, build nem teste: quem orquestra formata, compila e roda os testes. Nunca apague arquivo com rm (use trash). Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`.
- Grave o retorno parcial a cada etapa concluída (o mesmo arquivo, atualizado, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo), para o trabalho não se perder numa interrupção. Encerre o turno só com o retorno final gravado.

## Retorno

Grave em `/tmp/claude-1000/s/802215762291/scratchpad/retorno-179-observabilidade.md`: a tabela da auditoria (coisa nova, tipo no checklist, o que vem sozinho, o que faltava, o que foi feito, arquivo); cada decisão com opções, escolhida, porquê e fonte; as linhas de log e as medidas novas, com o nome, os campos e quando saem; testes novos; o que mudou em histórico gravado, se mudou; o que o pacote herda das lacunas da base; como conferir cada sinal novo na pilha local; o que não foi conferido. Devolva um resumo de até 25 linhas com o caminho.
