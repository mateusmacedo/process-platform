## Resumo

Corrige o defeito da #235: o workflow do `run` falhava ao sinalizar uma execução que já tinha encerrado, em vez de registrar a linha e seguir.

- **Causa**: no SDK do Temporal 1.42.0, a recusa do sinal por um workflow encerrado chega como falha de aplicação com o tipo da causa (`EXTERNAL_WORKFLOW_EXECUTION_NOT_FOUND`), e não como `SignalExternalWorkflowException`. Os `catch` do aviso de pausa da filha à mãe e do sinal de pausa e de retomada da mãe às filhas nunca casavam.
- **Correção**: um envio único (`ExchangedEvents.delivered`) manda o sinal e diz se houve quem o recebesse. Só a causa de workflow não encontrado conta como "já encerrou"; limite de sinais, namespace não encontrado e qualquer outra falha continuam sendo relançadas. O aviso das escalações da filha à mãe, que aceitava qualquer causa, passa a usar a mesma conferência.
- **Sem mudança de histórico**: os mesmos sinais, na mesma ordem; nenhuma atividade, temporizador ou marcador de versão tocado. As linhas de log são as mesmas.
- **Requisito 11:11-009 da entrega 13** (a definição de evento herda de `BaseElement`): teste da documentação e das extensões de uma definição de evento, contida e reutilizável, nos três tipos (erro, escalação e sinal), no documento e no diálogo de definições do painel. A linha do requisito foi para os atendidos na lista da parte 1.
- **Documentação**: citações de linha do `InterpreterWorkflow.java` realinhadas no guia de observabilidade e na lista de requisitos; plano e relatório de decisões.

## Plano de teste

- [x] `spotlessApply` e compilação do código e dos testes de `run-worker` e `process-document`
- [x] Testes de `run-worker` (com os replays dos históricos gravados) e de `process-document` rodados na máquina
- [x] Spec do diálogo de definições do painel
- [x] `pnpm format:check`, `check-instructions`, `check-floci-only` e `check-legacy-name`; `sync:check`, `lint` e `typecheck` dos afetados
- [ ] Esteira do PR: testes, build, e2e e análise do Sonar

Closes #235

## Checklist

- [x] Label de tipo igual à da issue que o PR fecha
- [x] Labels de área pelos caminhos alterados (`area:<área>`)
- [x] Milestone da issue: a entrega do roadmap em que o trabalho nasceu
- [x] Item no Project com o `Status` em `In Progress` (vai para `Done` no merge)
