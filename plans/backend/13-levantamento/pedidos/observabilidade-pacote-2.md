# Pedido ao agente `observabilidade-pacote-2`

Aberto em 24/12/2026, 19:52. Descrição: terminar a observabilidade do primeiro pacote da entrega 13, no backend, a partir do que o agente `observabilidade-pacote-1` deixou escrito.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-179` do checkout principal (branch `feat/GH-179-bpmn-errors`), no primeiro pacote da entrega 13: erros (#179), escalações (#180) e sinais (#181) do BPMN, do motor à execução. Todo recurso novo nasce com o log, a medida, o rastro e o painel dele (cobrança do mantenedor de 24/12/2026).

## De onde você parte

O agente anterior foi interrompido às 17:44, no meio do trabalho, por uma queda da sessão. O que ele escreveu está na worktree, SEM commit. Leia antes de qualquer edição:

1. O pedido original, que continua valendo inteiro (o que auditar, as decisões M1 a M5, as regras e o formato do retorno): [observabilidade-pacote-1.md](./observabilidade-pacote-1.md). Onde ele cita a worktree `GH-224`, leia no lugar: o guia em `git show origin/main:docs/guides/observabilidade-de-recurso-novo.md` (556 linhas; seções "Inventário do que existe", "Checklist por tipo de mudança", "Três caminhos que enganam", "Conferir no ambiente local" e "Lacunas da base") e a rule em `git show origin/main:.agents/rules/observability-delivery.md`. A análise `retorno-mapa.md` está hoje em `git show origin/main:plans/backend/13-levantamento/retornos/friday-observabilidade-guia.md` (98 linhas; seções "Os três casos novos", "Decisões tomadas" e "Precisa do mantenedor").
2. O retorno parcial dele: [retorno-179-observabilidade.md](../retornos/retorno-179-observabilidade.md). Ele foi gravado antes das últimas edições: o código tem mais do que o retorno diz.
3. O que está escrito, pelo próprio código: `git status --short -- apps/backend packages docs/adr` e `git diff -- apps/backend packages docs/adr`, mais os seis arquivos novos (`InternalCommands.java` no `run-core`; `WorkflowMeasures.java` e `SignalReach.java` no worker, com `CapturedMeasures.java` e `WorkflowMeasuresTest.java` nos testes; `EventMeasures.java` na `run-persistence`). São 30 arquivos alterados e 6 novos em `apps/backend/run`, `packages/outbox` e `packages/run-persistence`, e a linha 18 do ADR 0055.

Conferido por quem orquestra às 19:49: tudo isso COMPILA, código e testes (`testClasses` de `outbox`, `run-core`, `run-persistence`, `run-worker`, `run-consumer`, `run`, `board-consumer`, `access-consumer`, `task-consumer` e `integration-consumer`). NENHUM teste rodou sobre esse trabalho.

## O que fazer

1. Conferir, lendo, o que já está escrito contra o pedido original e as decisões: cada linha de log e cada medida nova com o teste dela; nenhum valor de carga de sinal, de erro ou de escalação em log ou medida; nada que mude o histórico gravado do workflow (log só pelo logger do workflow; nenhuma chamada nova que gere evento). Conserte o que estiver errado ou pela metade, em especial o arquivo em que o agente anterior trabalhava quando caiu (confira os testes do workflow: `InterpreterWorkflowErrorsTest`, `InterpreterWorkflowEscalationsTest`, `InterpreterWorkflowSignalEventsTest`, `WorkflowTracingReplayTest`, `WorkflowMeasuresTest` e o apoio `CapturedMeasures`).
2. Terminar o que o retorno parcial lista como falta:
   - os testes do workflow e do replay com rastro: os históricos `errors`, `escalations` e `signal-broadcast` na lista do `WorkflowTracingReplayTest`, e cada linha e cada medida nova do workflow com teste;
   - os exemplos `valid/with-traceparent.json` de `run.signal-thrown.v1` e `run.signal-publication-requested.v1` em `packages/contracts/examples/`, no padrão dos vizinhos (por exemplo `run.external-signal-requested.v1/valid/with-traceparent.json`);
   - o runbook `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md`: dizer se as duas mensagens novas são seguras de reprocessar, com o porquê tirado do código;
   - a auditoria da integração (`apps/backend/integration/**` e `packages/integration-persistence/**`): a entrada externa `PUBLISH_SIGNAL`, do pedido HTTP à mensagem, contra o checklist do guia, com a correção do que faltar;
   - o painel local "Execução" (M1), decidido às 17:31 e 17:43: arquivo `infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json`, título "Execução", lendo as linhas EMF pelo Loki, sem alarme, com as medidas da execução que este pacote criou (erros, escalações, sinais, alcance da difusão e descartes); mais o que o módulo pede para provisionar um painel novo (a variável e a linha no `main.tf` e o assert no teste do módulo, copiando o padrão dos quatro painéis que existem) e a linha do painel no README do módulo, se ele lista os painéis;
   - os README do `run`, do worker e da integração onde descrevem logs, medidas e rastros;
   - o ADR 0057 com um item de observabilidade (o que cada caminho novo registra), revisado no lugar, e, no item "Inscrições", a frase de que a execução guarda quem escuta cada sinal e a API o devolve em `signalSubscriptions` (`RunResponse`);
   - a tabela final da auditoria.
3. Lacunas da base que NÃO são deste pacote (M3, e as três da entrada de 17:35 do relatório: o `code` da recusa fora do log da requisição, chaves de correlação fora das listas do `LogContext` e a disputa de gravação repetida sem registro em `RunWrites`): não corrigir; listar no retorno o que este pacote herda, com arquivo e linha.

## Regras

Valem todas as do pedido original (seção "Regras"), com estas diferenças e acréscimos:

- Arquivos que você pode alterar: `apps/backend/run/**` (menos `apps/backend/run/scripts/smoke-migration.sh`, que a outra sessão edita), `packages/run-persistence/**`, `apps/backend/integration/**`, `packages/integration-persistence/**`, `packages/contracts/**`, `packages/tracing/**`, `packages/outbox/**`, `docs/adr/0057-*.md`, `docs/adr/0055-*.md` (só a frase da linha 18, já escrita), `docs/runbooks/**` e `infra/terraform/modules/observability-stack/**`. NADA em `apps/frontend`, `apps/backend/task`, `apps/backend/access`, `apps/backend/backoffice-bff`, `packages/task-persistence`, `docs/guides/`, `.agents/` nem em `plans/` (fora o seu retorno).
- As assinaturas públicas de `packages/outbox` que outros serviços usam continuam compilando sem mudança neles (`OutboxSettings` com dois argumentos, `MessageSpan.publish` e `process` com dois): `board`, `access`, `task` e `integration` não são seus.
- NÃO rode gradle, nx, pnpm, terraform, build nem teste: quem orquestra formata, compila e roda. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`): ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, que tem teto de 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp` (fica em memória): só as cópias de segurança dos arquivos fora do git, em `/tmp/claude-backups/<data_hora>/`. Nunca apague arquivo com rm (use trash).
- Nada deduzido: cada afirmação do retorno leva arquivo e linha; o que não conferir, diga.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-179-observabilidade-2.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada etapa concluída, para o trabalho não se perder numa interrupção. O retorno traz: a tabela da auditoria (coisa nova, tipo no checklist, o que vem sozinho, o que faltava, o que foi feito, arquivo), cobrindo também o que o agente anterior fez; cada decisão sua com opções, escolhida, porquê e fonte; as linhas de log e as medidas novas, com o nome, os campos e quando saem; os testes novos; o que mudou em histórico gravado, se mudou; o que o pacote herda das lacunas da base; como conferir cada sinal novo na pilha local; a lista dos arquivos que você alterou ou criou, por projeto; e o que não foi conferido. Devolva um resumo de até 25 linhas com o caminho do retorno.
