# Retorno: observabilidade no desenho da parte 8 (#163)

Arquivo alterado: `plans/backend/13-partes/08-tarefas.md` (319 linhas novas, 27 trocadas). Nenhum outro arquivo do repositório foi tocado. Nada foi executado: nem testes, nem Biome, nem consulta do Loki.

Apoio, em `(scratchpad da sessão)/observabilidade/desenho-08/`: `origem.md` (o desenho antes), `secao.py` e `fatias.py` (o texto novo), `aplica.py` (monta) e `confere.py` (confere).

## O achado que mudou o desenho

A projeção do `run-worker` descarta em silêncio quase todo efeito do interpretador: `InterpreterWorkflow.java:1477` (`default -> List.of();`). A etapa atravessada nem gera efeito (`RunSettle.java:164`), e o passo sem efeito não chama a projeção (`RunActivityCalls.java:85`, `if (effects.isEmpty()) {`). Como estavam desenhadas, a Tarefa abstrata (8.3) e a Script Task (8.5) rodariam sem linha do tempo, sem log e sem medida.

Outros quatro pontos que o desenho não via:

1. O painel recusa a origem `engine` na trilha da simulação: a lista é fechada (`process-simulation-trail-readers.ts:41`). A 8.5 criava a origem e não citava esse arquivo.
2. A instrução sem acompanhamento apareceria como "à espera de uma pessoa" (`timeline-text.ts:234`).
3. A avaliação da tabela DMN, com a política das outras atividades Java, repetiria sem limite a tabela com erro (`RunActivityCalls.java:41`): um aviso por tentativa e nenhum incidente.
4. O fato de início de atividade exige um nome de conexão (`InterpreterEffect.java:238`), que a tabela da plataforma não tem.

## O que mudou, por seção

- **Seção 1**: linha da observabilidade; 26 decisões, 16 pedem o mantenedor; soma 87; a 8.2 com 8 pontos; nota do arredondamento; seis siglas novas (OUT, RP, TP, RWT, OBS e GUIA).
- **Seção 3**: D22 a D26, depois da D21. A D20 cita 87 em vez de 84.
- **4.4**: a passagem da Tarefa abstrata ganha o efeito que a registra. **4.9**: o ADR 0051 entra na lista de revisão.
- **4.11 (nova)**: o que hoje passaria em silêncio; por camada, o que vem sozinho e o que se escreve; quatro linhas de log; medidas; traces; painel; consultas; tabela "como quem opera vê cada elemento"; lacunas herdadas da base.
- **5.1**: a 8.3, a 8.7 e talvez a 8.8 também tocam `InterpreterWorkflow.java`.
- **Seção 7**: cinco itens não conferidos.

## Por fatia

| Fatia | O que entrega de sinal                                                                           | Conta    | Pontos    |
| ----- | ------------------------------------------------------------------------------------------------ | -------- | --------- |
| 8.1   | nenhum; só troca o símbolo                                                                       | 1        | 1         |
| 8.2   | `WARN` do retrato cortado, no `task-consumer`; cria o dashboard, com dois quadros                | 5 + 1,5  | 8 (era 5) |
| 8.3   | fato `run.step-decided.v1` da passagem; origem `engine` na simulação                             | 5 + 1    | 5         |
| 8.4   | fato `task.informed.v1`; duas frases; `HumanWaitTime` com `MANUAL_TASK`, e a instrução fora dela | 8 + 1    | 8         |
| 8.5   | `WARN` do script que falha e do erro que segue pela borda; texto de `script_error`; quadro       | 8 + 1    | 8         |
| 8.6   | nenhum; prova o 422 e a linha de partida dos workers                                             | 5        | 5         |
| 8.7   | `INFO` da carga que fica fora do processo                                                        | 5 + 0,5  | 5         |
| 8.8   | a linha da borda com o código do fault, se ainda não existir                                     | 5 + 0,5  | 5         |
| 8.9   | nenhuma linha; toda transição que a tela mostra sai com efeito                                   | 8        | 8         |
| 8.10  | quadro dos conectores por atividade; o resto vem da atividade do catálogo                        | 8 + 0,5  | 8         |
| 8.11  | duas medidas novas, resumo das regras no fato, `decision_error` sem repetição; quadro            | 21 + 1,5 | 21        |
| 8.12  | nenhum; roteiro no ambiente local, elemento por elemento                                         | 5 + 1    | 5         |

A soma das contas vai de 84 para 92,5; na escala, de 84 para 87.

## Decisões

1. **D22, painel (pede o mantenedor).** A: dashboard **Execuções** no Grafana local, sem alarme (vê sem saber a consulta; revisa o ADR 0051, e as consultas não foram testadas). B: painel e alarme (avisa; contraria os ADRs 0011 e 0014). C: só consultas no guia (nada a manter; depende de quem procura). Escolhida: A. Por quê: atende a rule dentro da pilha que já existe. Fonte: `docs/adr/0014-...md:27`, `docs/adr/0051-...md:12` e `:19`, `docs/guides/desempenho-e-recursos.md:153`.
2. **D23, registro da etapa que conclui sozinha.** A: reusar `run.step-decided.v1` (tudo já existe; a frase não diz que foi o motor). B: fato novo (frase própria; mais um tipo). C: só o estado (nada a escrever; a linha do tempo pula a etapa). Escolhida: A. Por quê: é o que a decisão automática já faz. Fonte: `InterpreterWorkflow.java:1472`.
3. **D24, instrução entregue.** A: `task.opened.v1` seguido de `task.informed.v1` (segue o serviço; um tipo novo). B: uma marca no `task.opened.v1` (sem tipo novo; quem conta abertas conta avisos). Escolhida: A. Por quê: cada estado da tarefa tem o seu fato. Fonte: `HumanTask.java:191`, `TaskState.java:17`.
4. **D25, medidas novas.** A: `DecisionEvaluationDuration` e `DecisionEvaluationFailures` (mede o motor novo; duas constantes). B: também contagem por tipo e duração do script (volume; a medida se repetiria no replay). C: nenhuma (a lentidão do DMN não aparece). Escolhida: A. Fonte: `connector_metrics.go:29`, `MetricLines.java:49` e `:120`.
5. **D26, `operação={}` nas linhas novas do workflow (pede o mantenedor).** A: escrever o id no texto (a busca acha a linha; vale só para as novas, e o id é o do pedido que iniciou a execução). B: propagador de contexto (vale para todas; muda o histórico). C: só `run={}`. Escolhida: A. Fonte: `RunActivityCalls.java:89`.
6. **Linha do corte dos dados no `task-consumer`, e não no workflow.** No workflow, ficaria onde o corte é decidido, mas sem as chaves e com mais um arquivo da F1 na 8.2. No consumidor, sai com workspace, execução, ativação e operação no `mdc`. Escolhida: o consumidor. Fonte: `InboxMessages.java:123`.
7. **Uma linha só para o erro que segue pela borda** (`origem` separa script de atividade), em vez de uma por elemento. Por quê: uma busca acha todas.
8. **Arredondamento no degrau mais próximo**, com a conta à vista; no empate da 8.2 (6,5), o maior. Subir tudo um degrau não teria base. A parte 10 usou o mesmo critério (D38 dela).
9. **Nome do dashboard**: adotei o da parte 10 (`grafana-dashboard-runs.json`, **Execuções**), para diminuir a divergência.

## Precisa do mantenedor

- **D22**: painel local sem alarme. É a mesma pergunta da D39 da parte 9 e da D35 da parte 10.
- **D26**: `operação={}` nas linhas novas do workflow. É a D36 da parte 10, que ela não marcou como pergunta.
- **D20** já pedia a resposta da estimativa: o número agora é 87.

## Fora da lista (descrito, não editado)

1. `plans/backend/13-catalogo-de-nos-bpmn.md:58` (coluna Estimativa, `84`) e `:128` (`em doze fatias (84 pontos)`): trocar por 87 e refazer o total da entrega que os soma.
2. `plans/backend/13-relatorio-de-decisoes.md`: registrar D22 a D26 e a revisão da estimativa; a linha 699 diz 21 decisões.
3. Issue #163: `Estimate` 87. As sub-issues das fatias, quando abertas, levam o item de observabilidade nos critérios de aceite.
4. `plans/backend/13-partes/09-recursos-e-interacao-humana.md` (D39): propõe `grafana-dashboard-business.json`. As partes 8 e 10 usam `grafana-dashboard-runs.json`. Vale um nome só.
5. As citações antigas do `08-tarefas.md` ao desenho da parte 9 (linhas 322, 342, 353, 414, 820 e 846) já não valem: no commit, as quatro primeiras caem em linha em branco, e a edição de hoje deslocou todas. Não corrigi, porque o arquivo da parte 9 ainda podia mudar. As duas ao da parte 15 (362 e 828) continuavam no lugar.
6. Lacuna da base que não está no guia: o worker também descarta o `DecisionLeftToPerson` (`RunEffect.java`, emitido em `RunRules.java:199`), com o motivo de a decisão automática ter ficado com a pessoa. O ADR 0019 o quer na trilha, e na execução real ele não aparece em lugar nenhum. A D37 da parte 10 já cita o `NodeProblem`.
7. Lacuna do próprio desenho: o que a etapa faz quando nenhuma regra da tabela DMN casa não está definido. Anotei na seção 7, sem decidir.

## Conferência mecânica

- 12 fatias, todas com o item de observabilidade e com a conferência no ambiente local.
- 92 citações novas com trecho, nenhuma errada, conferidas na árvore de trabalho.
- Soma 87 nas fatias, na tabela e no total; contas somam 92,5.
- 26 decisões, as cinco novas com todos os campos; 16 marcadas para o mantenedor.
- Tabelas alinhadas, blocos com linguagem e pontuação ASCII.

Três citações dependem de arquivo ainda não commitado: a rule `observability-delivery.md:19`, o guia `:532` e `task-activity-text.ts:12` (no commit, linha 11; outro agente o alterou hoje).

## Não conferido

- Nenhum sinal foi visto rodando, e as consultas do Loki não foram executadas.
- O que as fatias F1, F4, F5 e F7 da parte 1 já registram. A linha da borda pode já existir na F1.
- Se o `CapturedLog` pega a linha do logger do workflow: hoje nenhum teste do workflow o usa.
- Se a task definition do Grafana aceita mais um JSON no ambiente dela.
- Os nomes dos spans da atividade `EvaluateDecision`, deduzidos do padrão das atividades de hoje (`Project`).
