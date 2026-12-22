# GH-76: relatório de decisões

Relatório da issue [#76](https://github.com/mateusmacedo/process-platform/issues/76), "Recusar as decisões que ficam na fila quando a execução encerra", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-76-decisoes-na-fila-no-encerramento.md](./GH-76-decisoes-na-fila-no-encerramento.md). Os números de linha das fontes são os da `main` antes desta mudança (`91d4f6ffa`).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                                                 | Escolha                                                                                                                                             |
| ---------------- | --------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                                                             | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                          |
| 21/12/2026 20:42 | A decisão na fila também fica sem resposta no cancelamento (ramo catch TemporalFailure) | Incluir o cancelamento no mesmo rejectPendingDecisions e no mesmo marcador. Opções: 1) incluir (recomendada); 2) só o laço do run                   |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                                                   | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 1, com #75, #77, #93, #87 e #86 |

## Escolhidas pelo caminho recomendado

### Escopo: só o laço do `run`, sem o cancelamento (21/12/2026, 20:38)

- **Questão**: a correção cobre também o encerramento por cancelamento (o ramo `catch TemporalFailure`), ou só o laço do `run` que a issue cita?
- **Opções**: 1) incluir o cancelamento no mesmo `rejectPendingDecisions()` e no mesmo marcador; ganha: fecha a mesma lacuna em todos os encerramentos, sem marcador a mais; perde: um teste de cancelamento a montar por experimento e um escopo maior que o texto da issue; 2) só o laço do `run` (linhas 391-401), como a issue descreve; ganha: escopo mínimo e teste simples; perde: a decisão enfileirada antes de um cancelamento segue sem resposta.
- **Escolhida**: 2, e o cancelamento vira pergunta ao mantenedor (seção "Pendentes do mantenedor"). **Por quê**: a issue cita só o laço (`InterpreterWorkflow.java:389`), o critério de aceite diz "quando a execução encerra", e o mapa marcou a questão como `precisa_decisao`; o `AGENTS.md` da raiz manda reportar a melhoria e não incluí-la. **Fonte**: corpo da issue #76; o retorno do agente crítico do mapeamento, seção 3; as instruções de quem orquestrou a entrega.

### Como provar que as execuções abertas seguem reproduzindo o histórico (21/12/2026, 20:38)

- **Questão**: o critério de aceite 2 pede que as execuções abertas antes da mudança sigam sem erro de não determinismo; que prova o teste dá?
- **Opções**: 1) só o histórico novo, gravado com o código novo (convenção do ADR 0043); ganha: esforço mínimo, igual ao `COMPENSATION`; perde: não prova o caminho sem marcador com decisão sobrando; 2) o histórico novo e o do mesmo cenário gravado no worker sem a correção; ganha: usa o replay real do Temporal sobre um histórico anterior à mudança, que é o que o critério pede; perde: duas gravações, uma antes de editar o workflow; 3) uma subclasse no `WorkflowRig` que responde falso ao marcador, no molde do `PauseBeforeGates`; ganha: sem arquivo gravado; perde: não é replay real.
- **Escolhida**: 2.
- **Por quê**: Usa o replay real do Temporal sobre um histórico anterior à mudança, que é o que o critério pede, enquanto a opção 1 não prova o caminho sem marcador com decisão sobrando e a 3 não é replay real.
- **Fonte**: ADR 0043 ("Estado e política no interpretador"); `RecordedHistoriesReplayTest.java:54-83`; `WorkflowRig.java:171` e `:195`; o mapa da #76 (decisão 2) e as instruções de quem orquestrou a entrega.

### Ordem do trabalho: escrever o teste e gravar o histórico antes de editar o workflow (21/12/2026, 20:38)

- **Questão**: o histórico "sem a correção" só existe se for gravado com o workflow ainda sem ela.
- **Opções**: 1) escrever o teste primeiro, gravar com o workflow intocado e só depois editar o workflow; ganha: o teste falha antes da correção (prova que reproduz a corrida) e a gravação sai do código real da `main`; perde: a primeira execução do teste reprova (estoura o prazo de 10 s do `nextRejection`) de propósito; 2) editar o workflow e desfazer a mudança só para gravar (`git stash`); perde: mais passos e risco de gravar com o código errado.
- **Escolhida**: 1, com o `recordHistory` entre o `getResult` e o `nextRejection`, para a gravação sair mesmo com o teste reprovando, e o arquivo da primeira gravação renomeado para `decision-left-queued.json`.
- **Por quê**: O teste falha antes da correção, o que prova que reproduz a corrida, e a gravação sai do código real da `main`, sem o risco de gravar com o código errado que o `git stash` traria.
- **Fonte**: as instruções de quem orquestrou a entrega; o mapa da #76 (risco 4).

### Quando consultar o marcador (21/12/2026, 20:38)

- **Questão**: em que ponto do `rejectPendingDecisions()` chamar `Workflow.getVersion`.
- **Opções**: 1) sempre, ao fim do laço; ganha: uma linha a menos; perde: toda execução, mesmo sem decisão na fila, passa a gravar o marcador no histórico; 2) só com decisão na fila, depois de sair cedo quando não há; ganha: o histórico que não passa pelo caminho novo não ganha comando nem marcador, como no `compensate` e no `pauseGatesOn`; perde: uma saída antecipada a mais no método.
- **Escolhida**: 2.
- **Por quê**: O histórico que não passa pelo caminho novo não ganha comando nem marcador, como no `compensate` e no `pauseGatesOn`, ao custo de uma saída antecipada a mais no método.
- **Fonte**: `InterpreterWorkflow.java:1199-1202` (`compensate` sai antes de consultar `compensationOn`) e `:1105-1107` (o `pauseGatesOn` só é consultado com a pausa pedida).

### Forma do marcador: constante e método privado (21/12/2026, 20:38)

- **Questão**: nome do marcador e se o método que o consulta é privado ou de pacote.
- **Opções**: 1) `DECISION_REJECTIONS = "decision-rejections"` com `WITH_DECISION_REJECTIONS = 1` e um método `private static`, como o `compensationOn`; ganha: o padrão do arquivo, sem superfície nova; perde: o teste não consegue fazê-lo responder falso; 2) método de pacote e de instância, como o `pauseGatesOn`, para o `WorkflowRig` sobrescrever; ganha: o teste simula o histórico sem marcador; perde: superfície só para o teste, desnecessária porque a prova do replay é o histórico gravado (decisão anterior).
- **Escolhida**: 1, com o `// WHY:` acima das constantes.
- **Por quê**: Segue o padrão do arquivo sem superfície nova, já que a prova do replay é o histórico gravado e não exige um método que o teste possa sobrescrever.
- **Fonte**: `InterpreterWorkflow.java:234-239` e `:1220-1223`.

### Onde chamar e como recusar (21/12/2026, 20:38)

- **Questão**: onde, no laço do `run`, recusar as decisões da fila, e com que granularidade.
- **Opções**: 1) logo depois do `rejectPendingResolutions()`, antes do `Workflow.await(isEveryHandlerFinished)`, uma atividade `rejectDecision` por decisão, na ordem da fila, pelo `calls.rejectDecision(decision, Decisions.RUN_CLOSED, null)` que já existe; ganha: espelha o sinal e a resolução, e a gravação é idempotente pela chave do contexto (o `eventId` da decisão); perde: uma atividade por decisão; 2) uma atividade nova que recusa o lote; perde: contrato novo entre o workflow e o motor para um caso raro.
- **Escolhida**: 1. A decisão que o `Workflow.await` deixa passar depois (um update que ainda roda) não entra: o validador já a recusa, porque o estado está encerrado.
- **Por quê**: Espelha o sinal e a resolução e reusa o `calls.rejectDecision` que já existe, com a gravação idempotente pela chave do contexto, sem um contrato novo entre o workflow e o motor para um caso raro.
- **Fonte**: `InterpreterWorkflow.java:400-402` e `:931-942` (`rejectPendingResolutions`); `RunActivityCalls.java:85-89`; `DeliverDecision.java:87-95` (a recusa `run_closed` de uma reentrega só é gravada se a linha do tempo ainda não tem fato causado pela mesma entrega, então a reentrega depois desta recusa não duplica).

### Montagem do teste da corrida (21/12/2026, 20:39)

- **Questão**: que grafo e que roteiro reproduzem uma decisão aceita que sobra na fila quando outro passo encerra a execução.
- **Opções**: 1) um grafo novo e privado no `InterpreterWorkflowTest`: o `split` com a tarefa `t` e o subprocesso `sp` (tarefa `h` dentro) preso à exceção interruptiva `x` que leva ao Fim; o roteiro segura a projeção da decisão de `t`, manda a exceção `x` e a conclusão de `h` (as duas passam no validador, porque `sp` e `h` ainda estão abertos no estado) e solta a projeção; ganha: sem prazo nem incidente, o mínimo para a corrida, e o teste fica ao lado do `aDecisionThatArrivesAfterAnotherResolvedTheStepIsRejected`; 2) reaproveitar o `interruptibleIncident(true)` do `InterpreterWorkflowIncidentsTest`; perde: é privado de outra classe e traz prazo e incidente que a corrida não precisa; 3) mover um grafo comum para um arquivo de apoio; perde: mexe em testes que a issue não toca.
- **Escolhida**: 1, com o `recordHistory` do cenário entre o `getResult` e o `nextRejection`.
- **Por quê**: Um grafo privado no próprio `InterpreterWorkflowTest` é o mínimo para a corrida, sem prazo nem incidente, e evita mexer em testes que a issue não toca.
- **Fonte**: `InterpreterWorkflowSignalsTest.java:330-353` e `InterpreterWorkflowIncidentsTest.java:525-551` (o molde de `holdProjections`, `awaitProjectionHeld` e `releaseProjections`); `FakeActivities.java:158-174` e `:274`.

### Gravação dos dois históricos (21/12/2026, 20:42)

- **Questão**: a gravação com o workflow intocado reprova o teste de propósito; vale usar esse histórico, e como gravar o segundo.
- **Opções**: 1) usar o histórico da primeira execução como o "sem a correção" e gravar o segundo depois da edição, só com o teste novo e `RECORD_HISTORIES`; ganha: o teste reprovou no `nextRejection` com "o workflow não chamou a atividade a tempo" (a corrida está reproduzida) e o histórico saiu completo (44 eventos, 3 atividades `Project` e nenhuma `RejectDecision`, nenhum marcador); perde: nada; 2) gravar o segundo junto com os outros testes da classe; perde: o `InterpreterWorkflowTest` grava mais dois históricos (`milestone-parking`, `real-timers`) e os sobrescreveria.
- **Escolhida**: 1. O segundo histórico, gravado com a correção, tem 51 eventos, a atividade `RejectDecision` e o marcador `Version`.
- **Por quê**: O teste reprovou no `nextRejection`, o que reproduz a corrida, e o histórico saiu completo, e gravar o segundo à parte, só com o teste novo, evita sobrescrever o `milestone-parking` e o `real-timers`.
- **Fonte**: a saída das duas execuções (`:run-worker:test` com `--tests` do cenário, `RECORD_HISTORIES` apontando para `src/test/resources/histories`); a leitura dos dois JSON.

### Quais históricos entram no `CURRENT_SHAPE` (21/12/2026, 20:42)

- **Questão**: o `RecordedHistoriesReplayTest` confere que o JSON das projeções gravadas não muda (a chave de idempotência da projeção que a execução aberta pede de novo); os dois históricos novos entram nessa conferência?
- **Opções**: 1) os dois; ganha: ambos foram gravados com a forma de hoje da projeção e guardam o hash das projeções da execução aberta; 2) só o `decision-rejections`; perde: o `decision-left-queued` é a única prova de uma execução aberta com esta forma, e deixaria de ser protegido contra uma mudança futura do JSON.
- **Escolhida**: 1.
- **Por quê**: Os dois foram gravados com a forma de hoje da projeção, e o `decision-left-queued` é a única prova de uma execução aberta com esta forma, então precisa ficar protegido contra uma mudança futura do JSON.
- **Fonte**: `RecordedHistoriesReplayTest.java:63-73` (o `WHY:` do `CURRENT_SHAPE`).

### Documentação junto da mudança (21/12/2026, 20:42)

- **Questão**: que documento cita o que mudou e precisa mudar na mesma entrega (rule `process-enforcement`).
- **Opções**: 1) o Javadoc da classe (um `NOTE:` novo), o Javadoc do teste de replay e o README do worker (a lista dos históricos e o comando de gravação), sem ADR: o ADR 0043 só fixa a convenção do marcador, que a mudança segue, e não descreve o que fica na fila; 2) também o ADR 0043; perde: acrescentaria ao ADR um detalhe de implementação que ele não traz para o sinal nem para a resolução.
- **Escolhida**: 1. O `decision-left-queued.json` não ganha comando de gravação, porque só o worker de antes da recusa o produz.
- **Por quê**: O ADR 0043 só fixa a convenção do marcador, que a mudança segue, e não traz esse detalhe de implementação nem para o sinal nem para a resolução, então ele não muda.
- **Fonte**: `InterpreterWorkflow.java:94-135` (o Javadoc da classe); `apps/backend/run/worker/README.md:69-81`; ADR 0043 ("Estado e política no interpretador").

### Como validar (21/12/2026, 20:43)

- **Questão**: que testes rodar, e quantas vezes, sobre uma mudança no workflow que todos os testes de workflow exercitam.
- **Opções**: 1) uma rodada, no fim, com o `spotlessApply` do `run-worker` e as duas classes que mudaram (`InterpreterWorkflowTest` e `RecordedHistoriesReplayTest`), num comando só; ganha: cobre o teste novo, os dois replays e o resto da classe do teste, com o custo de uma rodada; perde: as outras classes de workflow (`Signals`, `Incidents`, `Compensation`, `Pause`, `Children`, `Activities`) ficam para quem orquestra, com o `nx affected`; 2) também essas classes; perde: a rule `agent-orchestration` dá a suíte afetada a quem orquestra, uma vez por lote; 3) a suíte inteira; perde: proibida pela rule `resource-safety`.
- **Escolhida**: 1. O replay de todos os históricos antigos, que protege as outras classes contra mudança de comandos, entra pela `RecordedHistoriesReplayTest`.
- **Por quê**: Uma rodada cobre o teste novo, os dois replays e o resto da classe do teste ao custo de uma só, e a suíte afetada fica com quem orquestra, porque a rule `agent-orchestration` a dá a ele e a `resource-safety` proíbe a suíte inteira.
- **Fonte**: rule `agent-orchestration` (seção "Validação"); as instruções de quem orquestrou a entrega.

### O `commit-msg` reprovou por tempo (21/12/2026, 21:01)

- **Questão**: o `commitlint` do primeiro commit do `run-worker` falhou depois de 202 s com "Gradle project graph generation timed out after 120 seconds" (o `commitlint.config.mjs` lê o grafo do Nx, e o plugin do Gradle montou o grafo a frio); o que fazer.
- **Opções**: 1) montar o grafo antes, com `NX_DAEMON=false` e `GRADLE_OPTS=-Dorg.gradle.daemon=false` pelo `heavy-run` (`pnpm nx show project run-worker --json`, 5 s), e repetir o commit com as mesmas variáveis; ganha: a causa é a partida a frio, e o hook roda inteiro, sem daemon deixado no ar; 2) `--no-verify`; perde: proibido pela rule `git` e pelo `AGENTS.md` da raiz; 3) repetir o commit sem preparar; perde: o mesmo estouro, se o Gradle estiver frio de novo.
- **Escolhida**: 1; o segundo commit passou (`commitlint` em 3,9 s) com o hook inteiro.
- **Por quê**: A causa é a partida a frio do grafo do Gradle, então montar o grafo antes, sem daemon, deixa o hook rodar inteiro, e o `--no-verify` é proibido pela rule `git` e pelo `AGENTS.md` da raiz.
- **Fonte**: a saída do primeiro commit; rule `agent-orchestration` (daemon do Gradle e do Nx).

### Sem tela nova (21/12/2026, 20:38, corrigida às 21:05)

- **Questão**: a rule `frontend-delivery` pede a tela de todo recurso que uma pessoa opera; esta mudança pede alguma?
- **Opções**: 1) nenhuma tela: é correção de backend de um fluxo que já existe; ganha: sem código de painel a manter; 2) um aviso novo no painel para a decisão recusada; perde: a linha do tempo da execução já mostra a entrada `run.decision-rejected.v1`.
- **Escolhida**: 1. A resposta passa a aparecer na linha do tempo da execução como "O processo recusou a decisão" (sem o motivo, porque o `rejectedText` só mostra a `message`, que o `run_closed` não traz).
- **Por quê**: É correção de backend de um fluxo que já existe, sem código de painel a manter, e a linha do tempo da execução já mostra a entrada `run.decision-rejected.v1`.
- **Fonte**: `timeline-text.ts:96-98` e `:253`; `apps/backend/task/consumer/README.md:14-15`.
- **Correção**: a primeira versão desta entrada dizia que a pessoa passaria a ver a tarefa como "Superada". Não se sustenta: o `run.closed.v1` fecha a tarefa não final antes de a recusa chegar (`CloseRunTasks`), e a retirada da etapa a deixa superada pela exceção; a recusa só muda a tarefa que ainda está decidida (`HumanTask.rejectDecision`, `ApplyDecisionRejection`). A frase saiu do plano, desta entrada e do Javadoc do workflow.

### Correção do trabalho: a tarefa "superada" (21/12/2026, 21:05)

- **Questão**: a revisão do meu próprio trabalho achou três textos (o plano, esta entrada e o Javadoc do workflow) que afirmavam um efeito na tarefa que o código não garante.
- **Opções**: 1) reescrever os três textos para o que a fonte mostra (o fato na linha do tempo; a tarefa já final) e refazer os dois commits locais; ganha: o texto durável não promete o que não existe; perde: refazer os commits e a formatação do Java; 2) manter a frase; perde: afirma sem verificar.
- **Escolhida**: 1, com `git reset --soft` dos dois commits locais (nada foi enviado) e novo commit por projeto.
- **Por quê**: O texto durável não pode prometer um efeito que a fonte não mostra, e manter a frase seria afirmar sem verificar, ao custo de refazer os commits e a formatação do Java.
- **Fonte**: `ApplyDecisionRejection.java:1-62`, `HumanTask.java:387-446`, `apps/backend/task/consumer/README.md:14-15`.

### Daemons deixados pelo primeiro commit (21/12/2026, 21:05)

- **Questão**: o primeiro `git commit` rodou o `commit-msg` sem `NX_DAEMON=false` nem `GRADLE_OPTS=-Dorg.gradle.daemon=false` e deixou um daemon do Nx e um do Gradle no ar, contra a rule `agent-orchestration`.
- **Opções**: 1) encerrar só os dois que pertencem a esta worktree (o do Nx, pelo `cwd`; o do Gradle, porque o log dele cita só esta worktree), com `kill` de cada pid; ganha: não derruba o que outros agentes usam; 2) `./gradlew --stop`; perde: encerra todos os daemons da versão, inclusive os das outras worktrees.
- **Escolhida**: 1.
- **Por quê**: Encerrar só os dois que pertencem a esta worktree não derruba o que outros agentes usam, ao contrário do `./gradlew --stop`, que encerra todos os daemons da versão.
- **Fonte**: `/proc/<pid>/cwd` do daemon do Nx e o log do daemon do Gradle.

### A prova do replay depois da formatação (21/12/2026, 21:05)

- **Questão**: o Biome reformatou os dois JSON depois da rodada final de testes; os arquivos commitados não são os que a rodada leu.
- **Opções**: 1) rodar de novo só o `RecordedHistoriesReplayTest` sobre o que está commitado, uma vez; ganha: a prova do critério de aceite 2 vale para os arquivos que entram na `main`; 2) confiar que o Biome só muda espaço em branco; perde: não é prova.
- **Escolhida**: 1; passou (2 testes, 0 falhas). O Biome roda também no `pre-commit`, então o formato commitado é o que o hook deixa.
- **Por quê**: Os arquivos commitados não são os que a rodada leu, e confiar que o Biome só muda espaço em branco não é prova, então rodar de novo sobre o commitado faz a prova do critério 2 valer para o que entra na `main`.
- **Fonte**: a saída da execução e o relatório do Gradle do `RecordedHistoriesReplayTest`.

## Pendentes do mantenedor

### O encerramento por cancelamento também recusa a decisão na fila?

- **Questão**: o ramo `catch TemporalFailure` do `run` (`InterpreterWorkflow.java:404-417`) chama `rejectPendingSignals()` e `rejectPendingResolutions()`, mas não trata os `Decided`; a decisão enfileirada antes de um cancelamento segue sem resposta. A issue só cita o laço, e o critério de aceite diz "quando a execução encerra".
- **Opções**: 1) incluir o cancelamento na mesma issue, com o mesmo `rejectPendingDecisions()` no escopo desanexado, depois do `calls.close(CANCELLED)` e atrás do mesmo marcador, e um teste no molde do `aSignalHeldInThePauseWhenTheRunIsCancelledIsRejectedAsClosed`; ganha: fecha a lacuna em todos os encerramentos, sem marcador novo; perde: um teste de cancelamento a montar por experimento e um histórico a mais; 2) uma issue própria do Escoteiro, depois desta; ganha: esta entrega fica só no que a issue pede; perde: a lacuna do cancelamento fica aberta até lá; 3) não tratar: o `awaitCompensation` e o `validateDuringCancellation` já recusam o que chega depois do início do cancelamento.
- **Recomendação**: 1, na própria #76, porque é o mesmo bug no mesmo método e o critério de aceite fala em "quando a execução encerra". Se o mantenedor preferir escopo estrito, 2.
- **Estado**: não implementado nesta entrega; o `InterpreterWorkflow` não muda no ramo do cancelamento.
- **Efeito no critério de aceite**: o critério 1 da issue ("quando a execução encerra") só se cumpre em todos os encerramentos com a opção 1; com a 2 ou a 3, a #76 fecha só o encerramento pelo laço do `run`, que é o que o texto da issue descreve.

### O cancelamento com decisão na fila (21/12/2026, 23:10)

- **Questão**: o mantenedor mandou incluir o cancelamento (tabela acima). O ramo `catch TemporalFailure` do `run` já recusa os sinais e as resoluções no escopo desanexado.
- **Opções**: 1) chamar o mesmo `rejectPendingDecisions()` depois do `calls.close(CANCELLED)`, atrás do mesmo marcador `decision-rejections`; ganha: uma regra para os dois encerramentos, e o histórico antigo de cancelamento segue sem o marcador no replay, porque o marcador só é consultado com decisão na fila; 2) um marcador próprio para o cancelamento; perde: dois marcadores para a mesma mudança.
- **Escolhida**: 1, com o teste `aDecisionOnItsWayWhenTheRunIsCancelledIsRejectedAsClosed` (a decisão da tarefa "h" na fila enquanto a projeção da "t" está presa, e o cancelamento a recusa com `run_closed`).
- **Por quê**: o cancelamento deixava a mesma decisão sem resposta, e um marcador só cobre os dois encerramentos sem mudar o replay dos históricos antigos.
- **Fonte**: `InterpreterWorkflowTest` (48 testes) e `RecordedHistoriesReplayTest` (2) verdes, e o ramo do cancelamento do `InterpreterWorkflow.run`.

### Pós-merge (22/12/2026, 01:20)

- A issue entrou no PR #99, o lote 1, com a #75, a #76, a #77, a #93, a #87 e a #86. A esteira, o smoke do `access` (104 verificações) e o e2e (322 verdes) rodaram na máquina; a análise do Sonar do PR ficou com o gate OK, cobertura nova de 100%, duplicação 0% e nenhum achado.
- O PR entrou na `main` por rebase às 01:20 (`2dcc6565e`), com 27 commits e os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `minimatch` (#32, #34 e #38) e do `terser` (#35) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
