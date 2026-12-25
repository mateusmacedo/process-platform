# Pedido ao agente `defeito-235`

Aberto em 24/12/2026, 23:32. Descrição: corrigir o defeito da issue #235 (o workflow do `run` falha ao sinalizar a mãe ou a filha já encerrada) e escrever o teste que falta para o requisito 11:11-009 da entrega 13.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-235` do checkout principal (branch `fix/GH-235-refused-signal-to-closed-run`, criada da `main` depois do PR #229).

## Tarefa 1: issue #235

Leia a issue inteira antes: `gh issue view 235 -R mateusmacedo/process-platform`.

O que se sabe, conferido em 24/12/2026:

- Em `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java`, os métodos `tellMotherPaused` e `signalChildren` tratam a recusa do sinal por um workflow já encerrado com `catch (SignalExternalWorkflowException ...)`.
- No SDK do Temporal 1.42.0 (`apps/backend/run/worker/build.gradle`), essa recusa chega como `io.temporal.failure.ApplicationFailure`, com o tipo `SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_EXTERNAL_WORKFLOW_EXECUTION_NOT_FOUND`. Foi visto no teste `theChildTellsHowManyEscalationsTheClosedMotherLost` (`InterpreterWorkflowEscalationsTest`), cujo caso foi corrigido em `ExchangedEvents.java` (`tellMother` e `isSignalRefusal`), no mesmo pacote.
- Os dois `catch` do `InterpreterWorkflow` não têm teste.

O que fazer:

1. Confira no jar da API do Temporal que está no cache do Gradle (`~/.gradle/caches/modules-2/files-2.1/io.temporal/`) os valores do enum da causa da falha do sinal externo (`SignalExternalWorkflowExecutionFailedCause`). Hoje `ExchangedEvents.isSignalRefusal` aceita qualquer tipo que comece por `SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_`. Se houver causa que NÃO signifique "o outro workflow já encerrou ou não existe" (por exemplo, limite de sinais ou namespace), a conferência passa a aceitar só a causa de workflow não encontrado, e as outras continuam derrubando a tarefa do workflow. Registre no retorno os valores lidos e a decisão.
2. `tellMotherPaused` e `signalChildren` passam a tratar a recusa como o SDK a entrega, reaproveitando a mesma conferência (um lugar só no pacote). As linhas de log continuam as mesmas, caractere por caractere: "Mãe já encerrada; o aviso da pausa da filha fica sem destino run={} mãe={}" e "Filha já encerrada; o sinal fica sem destino run={} filha={}". Qualquer outra falha continua sendo relançada.
3. Um teste para cada caso, no padrão dos testes do workflow que já existem (`InterpreterWorkflowEscalationsTest.theChildTellsHowManyEscalationsTheClosedMotherLost` é o modelo de como encerrar a mãe antes do sinal; procure nos testes de pausa e de execução filha o modelo de como pausar e de como ter uma filha em curso): a filha que chega ao ponto seguro da pausa com a mãe já encerrada registra a linha e não falha; a mãe que manda pausa (ou retomada, ou cancelamento) a uma filha já encerrada registra a linha, segue para as outras filhas e não falha. E um teste de que outra falha de aplicação no envio do sinal continua sendo relançada (pode ser de unidade, sobre a conferência).
4. O `InterpreterWorkflow` está exatamente no máximo de 20 dependências da regra `java:S6539` do Sonar, que conta os tipos do mesmo pacote usados em declarações (campo, variável, parâmetro, retorno, genérico). NÃO acrescente a ele declaração de tipo novo do pacote. Se for mais limpo, leve os dois avisos para `ExchangedEvents` (ou para outro colaborador que já exista), sem mudar a ordem nem o conteúdo de nenhum comando do workflow.
5. Nada pode mudar o histórico gravado: a mesma ordem de atividades, de temporizadores, de `getVersion` e de sinais; log só pelo logger do workflow. Os testes de replay (`RecordedHistoriesReplayTest`, `WorkflowTracingReplayTest`, `WorkflowMeasuresTest`) têm de continuar passando sem alteração nos históricos.
6. Confira se alguma documentação afirma o tipo da exceção (README do `run` e do worker, ADR 0043 e ADR 0057): se afirmar, corrija a frase; se não, não mexa.

## Tarefa 2: o teste do requisito 11:11-009

O requisito ("EventDefinition herda os atributos e associações de BaseElement") está em "parcial" em `plans/backend/13-requisitos/mensagens-sinais-erros.md`: o código existe, e falta "o teste que confere a documentação e as extensões de uma definição de evento, contida e reutilizável". Leia a linha dele na lista, que cita onde o código está.

1. Escreva o teste que falta, onde os vizinhos estão: a leitura e a gravação do documento em `packages/process-document/src/test` (ida e volta de `documentation` e de `extensionElements` numa definição de evento contida num bloco e numa reutilizável, em `declarations.eventDefinitions`), e, se a tela preenche a documentação sem conferi-la (`apps/frontend/backoffice/src/app/(painel)/processos/definitions/`, spec do diálogo de definições), a conferência que falta nesse spec.
2. Se o teste mostrar que o código NÃO faz o que o requisito pede, pare: não mude o teste para passar; descreva no retorno o que falta no código.
3. Com o teste escrito, mova a linha do 11:11-009 para a seção dos atendidos da lista, na forma que as outras linhas atendidas na fatia F1 usam ("Falta: nada. Atendido na fatia F1 (#179): ..."), com a citação do teste (`arquivo:linha` e o trecho da linha), e acerte as contagens do cabeçalho e dos títulos (hoje 103 ausentes, 58 parciais e 38 atendidos).

## Regras

- Arquivos que você pode alterar: `apps/backend/run/worker/**`; `packages/process-document/src/test/**`; `packages/process-graph/src/test/**`, só se o teste do requisito pedir; os specs de `apps/frontend/backoffice/src/app/(painel)/processos/definitions/`; a linha do 11:11-009 e as contagens em `plans/backend/13-requisitos/mensagens-sinais-erros.md`; e o seu retorno. NADA em `apps/frontend/backoffice-e2e`, `apps/frontend/backoffice/src/scss`, `docs/adr/0040-*`, `docs/adr/0017-*`, `infra/`, `apps/backend/task`, `apps/backend/access` nem em `apps/backend/backoffice-bff`: outra sessão edita.
- Siga `apps/backend/AGENTS.md`, `apps/backend/run/AGENTS.md`, as rules `services-java`, `services-errors` e `error-handling` e o `AGENTS.md` do backoffice. Código e nomes em inglês; comentários, Javadoc e documentação em PT-BR com acentuação correta; nomes de teste em inglês. Comentário só do porquê, acima da declaração, nunca dentro do corpo. Spotless (Eclipse, 2 espaços, 80 colunas) no Java; Biome no TypeScript. Nenhuma supressão de achado (`@SuppressWarnings`, `NOSONAR`, `biome-ignore`). Nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e roda os testes. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`.
- Nada deduzido: leia o código antes de mudar; cada afirmação do retorno leva arquivo e linha; o que não conferir, diga.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-235-defeito.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada tarefa concluída. O retorno traz: os valores do enum lidos e de onde; o que mudou em cada método; cada decisão com opções, escolhida, porquê e fonte; os testes novos, com o que cada um prova; se o histórico gravado mudou; a conta das dependências do `InterpreterWorkflow` pela regra `java:S6539`; o que o teste do requisito mostrou; a lista dos arquivos alterados ou criados, por projeto; e o que não foi conferido. Devolva um resumo de até 20 linhas com o caminho do retorno.
