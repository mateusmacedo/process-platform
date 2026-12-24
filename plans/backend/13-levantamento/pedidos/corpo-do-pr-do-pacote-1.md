## Resumo

Primeiro pacote da parte 1 da entrega 13 (paleta BPMN completa e executável): erros, escalações e sinais, do desenho do processo à execução.

- **Definições do processo**: o documento ganha `declarations` (itens de dados, erros, escalações e sinais) e as definições de evento nos blocos; o hash das versões já publicadas não muda. Catálogo de nós na versão 6 e semântica 4.
- **Erros (F1)**: Fim de erro, captura na borda da atividade e do subprocesso, propagação entre escopos e para a execução mãe, erro sem captura como incidente `unhandled-error`, falha definitiva de atividade automática como erro BPMN e a resolução "registrar como falha" do efeito incerto. A falha de atividade numa execução filha só sobe quando a cadeia de chamada captura o código; nos outros casos abre o incidente na atividade, com nova tentativa.
- **Escalações (F2)**: declaração, tipo de nó "lançar evento", lançamento no fim e no meio do caminho, captura na borda que interrompe ou não, propagação entre escopos e entrega da filha à mãe na hora do lançamento.
- **Sinais (F3)**: declaração, lançamento, espera e borda; difusão às outras execuções do workspace pela outbox e pela `run-inbox`, sem repetição na reentrega; entrada externa pelo serviço de integrações (`PUBLISH_SIGNAL`).
- **Telas**: diálogo Definições no editor de processos, escolha da definição no evento, notação, simulação, linha do tempo e diagrama da execução, intervenções e o tipo novo de integração de entrada.
- **Conformidade**: casos novos na suíte de conformidade do `process-graph` e históricos gravados do worker (`errors`, `escalations` e `signal-broadcast`) no teste de replay.
- **Observabilidade**: cada fato de erro, de escalação e de sinal conta numa medida na gravação (`EventMeasures`); a difusão de um sinal registra as execuções inscritas, as que receberam e as já encerradas, em linha de log e na medida `SignalBroadcastReach`; os descartes de sinal e de escalação e o erro sem captura têm linha e medida no workflow, sem repetir no replay; o span das mensagens passa a ter o nome dos comandos internos que o serviço declara (ADR 0055); a entrada externa repetida com a mesma chave deixa linha; as duas mensagens novas têm o exemplo `with-traceparent` e entram no runbook da DLQ; o painel local "Execução" mostra as medidas no Grafana. Nenhum valor de carga vai para log ou medida.
- **Documentação**: ADR 0057 novo e ADRs 0039, 0040, 0043, 0044, 0048, 0051 e 0055 revisados; guia da observabilidade local e runbook da DLQ; desenhos das partes 1 a 5, com a observabilidade e o critério de aceite de cada fatia; levantamento com todas as citações, plano e relatório de decisões.
- **Processo de trabalho (#226)**: nota de continuidade com um bloco por sessão (`tools/ai/session-note.mjs`) e a rule `session-continuity`; rules `agent-orchestration` e `local-ci-first` com as definições de 24/12/2026.

## Plano de teste

- [x] `spotlessApply` e `testClasses` dos projetos Java alterados
- [x] `tsc --noEmit` do painel e do e2e
- [x] Testes Java do pacote rodados na máquina antes da camada de observabilidade (motor, `process`, `run`, worker e integração; replay dos históricos e os cenários de erros, escalações e sinais)
- [x] Camada de observabilidade compilada com os testes (`testClasses`) e o build do Quarkus de `process`, `run` e `integration`, com os três OpenAPI gerados iguais aos gravados; os testes dela rodam na esteira
- [x] Specs do painel que cobrem ou importam o que mudou (138), teste do `contracts` (38) e teste do módulo `observability-stack` (15)
- [x] `pnpm format:check`, `check-instructions`, `check-floci-only` e `check-legacy-name`
- [ ] Esteira do PR: testes, build, e2e e análise do Sonar
- [ ] Conferência no Floci e roteiro no navegador, no fim da entrega

Closes #179
Closes #180
Closes #181
Closes #226

## Checklist

- [x] Label de tipo igual à da issue que o PR fecha
- [x] Labels de área pelos caminhos alterados (`area:<área>`)
- [x] Milestone da issue: a entrega do roadmap em que o trabalho nasceu
- [x] Item no Project com o `Status` em `In Progress` (vai para `Done` no merge)
