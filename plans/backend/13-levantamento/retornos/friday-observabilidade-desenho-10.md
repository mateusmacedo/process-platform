# Retorno: observabilidade no desenho da parte 10 (#165)

Arquivo alterado, o único da lista: `plans/backend/13-partes/10-lacos-e-multi-instancia.md` (de 1.162 para 1.461 linhas). Nada foi removido. As linhas que já existiam e mudaram são: a contagem de decisões, a frase de abertura da seção 5, as 12 linhas "Estimativa" (ganharam a nota da observabilidade) e 4 linhas "Projetos".

Cópia de antes: `/tmp/claude-backups/20261224_172356/` (o arquivo não tem commit).

## O achado que muda o desenho

1. **O worker descarta os efeitos de laço e de problema.** `InterpreterWorkflow.java:1477` (`default -> List.of();`): `LoopPassed`, `NodeProblem` e `DecisionLeftToPerson` só aparecem na simulação. A D06 e a D11 prometiam o motivo e o `stoppedAtMaximum` na linha do tempo, e a lista de arquivos da 10.3 não tinha os elos que faltam. Agora cada fatia os lista.
2. **O motivo da retirada é lista fechada.** O `task.withdrawn.v1` aceita só `interrupted`, `path_ended` e `expired` (`packages/contracts/schemas/task.withdrawn.v1.json:106`), e o publicador recusa o que o esquema não aceita (`OutboxPublisher.java:129`). Sem motivo próprio, a instância cancelada pela condição apareceria como "o caminho dela terminou"; com motivo novo e sem o esquema, a tarefa ficaria aberta na caixa. A 10.7 passa a mudar o esquema, o `run-core` e o `task-core`.
3. **O bloco Laço que já existe tem a mesma falta**: "Limite atingido" não vira fato. Entrou na D37, como pendência da base.

## O que mudou, por seção

| Seção       | Mudança                                                                                                                                                                                                               |
| ----------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Resumo   | linha da observabilidade; 38 decisões, 13 para o mantenedor; oito siglas novas na tabela de caminhos                                                                                                                  |
| 3.2         | D33 a D38                                                                                                                                                                                                             |
| 4.7         | motivo novo `completion_condition` no `task.withdrawn.v1`                                                                                                                                                             |
| 4.11 (nova) | fatos, linhas de log, medidas, traces, `process`, `task`, `activity-worker`, BFF e painel, dashboard com as consultas, quadro "como quem opera vê cada elemento" e o roteiro de 7 passos da conferência no fechamento |
| 5           | o item de cada fatia entra nos critérios de aceite da issue dela                                                                                                                                                      |
| 6           | riscos 12 (volume dos sinais), 13 (fato novo é comando novo no replay) e 14 (motivo num contrato fechado)                                                                                                             |
| 7           | seis itens do que não foi conferido                                                                                                                                                                                   |

## O que mudou, por fatia

| Fatia | Observabilidade                                                                                                                                       | Na conta         |
| ----- | ----------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------- |
| 10.1  | Nenhum sinal novo: só lê estado já projetado; as contagens na tela são o acompanhamento                                                               | 0                |
| 10.2  | Linha `INFO` "Passo projetado em lotes"; história nas duas listas de replay                                                                           | +1 (6, fica 5)   |
| 10.3  | Fatos `run.repetition-started.v1` e `run.repetition-ended.v1`; medida `RepetitionInstances`; linha `WARN` do incidente; dashboard local **Processos** | +3 (16, fica 13) |
| 10.4  | Modo e número da instância nos fatos e nos incidentes; linha `WARN` para entrada recusada e instância vencida                                         | +1 (14, fica 13) |
| 10.5  | Fato `run.repetition-problem.v1` e linha `WARN` quando a saída não se calcula; exemplos do contrato                                                   | +1 (9, fica 8)   |
| 10.6  | Número da volta ou instância nos fatos de dentro do subprocesso e no da filha; linha `WARN` da filha que falha                                        | +1 (14, fica 13) |
| 10.7  | Motivo `completion_condition` do contrato à tela; concluídas e terminadas no fato e na medida; problema da condição                                   | +2 (10, fica 8)  |
| 10.8  | Contadores no fato do lançamento; lançados e capturados no fim; problema da condição da definição                                                     | +1 (14, fica 13) |
| 10.9  | A resposta da pessoa no `run.step-decided.v1`; `HumanWaitTime` com o tipo novo                                                                        | +1 (9, fica 8)   |
| 10.10 | Linha `INFO` a cada troca de histórico, com a volta; quadro "Laços longos"                                                                            | +1 (6, fica 5)   |
| 10.11 | Fatos `run.instance-requested.v1` e `run.instance-rejected.v1`; linha com as chaves reabertas; runbook da DLQ                                         | +1 (9, fica 8)   |
| 10.12 | Nenhum sinal novo: confere os da 10.3 à 10.11 em cada tipo de atividade das outras partes                                                             | 0                |

Projetos acrescentados: `outbox` e `infra-local-observability` na 10.3; `run-persistence` na 10.5; `contracts` e `task-consumer` na 10.7; `infra-local-observability` na 10.10.

Total: 107, sem mudança. A conta crua com a observabilidade é 120.

## Decisões

| #   | Questão                                | Opções (ganha; perde)                                                                                                                                                                                                                                                                                                     | Escolhida                | Por quê e fonte                                                                                                 |
| --- | -------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------ | --------------------------------------------------------------------------------------------------------------- |
| D33 | O que vira fato                        | A. começo, fim e problema, com o número nos fatos que já existem (conta a repetição inteira sem dobrar a gravação; a volta de subprocesso não tem fato próprio). B. um fato por volta e instância (registro próprio; dobra gravação e linha do tempo). C. só contadores no estado (nada novo; ninguém sabe por que parou) | A                        | A D06 e a D11 pedem o motivo; projeção sem fato não é gravada. `RunWrites.java:37`, `CommandRecords.java:118`   |
| D34 | A medida                               | A. uma linha por repetição encerrada, com modo, fim e contagens (uma linha responde tudo; modo não vira dimensão, execução cancelada não conta). B. mais a duração (tempo pronto; o começo teria de morar no estado). C. nenhuma (nada a escrever; ninguém vê o conjunto)                                                 | A                        | Padrão da `RunTransitions`. `DynamoRuns.java:158`, `MetricLines.java:120`                                       |
| D35 | Painel e alerta                        | A. dashboard local pelo Loki, sem alarme (visão sem ferramenta nova; 24 h, consulta não executada, revisão do ADR 0051). B. painel e alarme (avisa; contraria os ADRs 0011, 0014 e 0051). C. nenhum (nada a manter; busca à mão)                                                                                          | A, **pede o mantenedor** | Usa a exceção da pilha local. Nome e arquivo alinhados com a D22 da parte 8                                     |
| D36 | Do `requestId` à linha do workflow     | A. `operação={}` nas linhas novas (a busca acha; as antigas continuam sem). B. propagador do SDK (vale para todas; muda o cabeçalho do histórico). C. só `run={}` (nada muda; quem parte do pedido não chega)                                                                                                             | A                        | O `correlationId` já está na entrada. `InterpreterWorkflow.java:1536`                                           |
| D37 | Sete lacunas da base que a parte herda | A. uma issue só da base, antes da 10.3 (um conserto para tudo; uma issue a mais antes). B. cada fatia conserta o que toca (nada espera; conflito entre as partes). C. aceitar (nada a fazer; contraria a rule)                                                                                                            | A, **pede o mantenedor** | As lacunas estão em libs comuns. `MessageSpan.java:75`, `TemporalExecutionEngine.java:410`, `RunRules.java:226` |
| D38 | Peso na estimativa                     | A. mostrar na conta e ficar no degrau mais próximo (escala intacta; 13 pontos no arredondamento). B. subir o degrau (folga; 165 pontos). C. fatia própria (conta separada; a rule proíbe)                                                                                                                                 | A                        | Nenhuma conta passa do meio até o degrau seguinte                                                               |

Escolhas menores, dentro da seção 4.11:

- **Evento lançado sem captura não tem linha de log.** Opções: uma linha por evento (à vista, até 100 por repetição); só a conta no fato do fim. Escolhida: a conta. Por quê: volume, e a rule pede que não seja silencioso, o que o fato resolve.
- **O corte do avanço do laço sem teto não tem linha; a troca de histórico tem.** Opções: linha a cada 500 passos; linha por `continueAsNew`. Escolhida: a segunda. Por quê: a primeira se repetiria sem fim justamente no laço errado.
- **Ordem na D37 da parte 9.** A parte 9 (D37 dela) decidiu não esperar a issue da base nas rotas novas do `access`; aqui a recomendada é a issue única, e as linhas novas nascem certas sem ela. Não há conflito de arquivo, mas a resposta do mantenedor deve cobrir as duas.

## Precisa mudar fora da minha lista

1. `plans/backend/13-relatorio-de-decisoes.md`: entradas D33 a D38 da parte 10.
2. Issue #165 e as sub-issues, quando abertas: critérios de aceite com o item "Observabilidade" de cada fatia.
3. `plans/backend/13-catalogo-de-nos-bpmn.md`, linha 131: os 107 pontos continuam certos; se a D38 for respondida com B, muda.
4. As decisões 8/D22, 9/D39 e 10/D35 fazem a mesma pergunta (dashboard local sem alarme); 8/D26, 9/D36 e 10/D36, a mesma escolha (`operação={}`). Vale juntar numa pergunta só ao mantenedor. A 9/D39 não dá nome ao dashboard; a 8 e a 10 usam "Processos" (`grafana-dashboard-processes.json`).

## Conferências mecânicas

Script `desenho10_confere.py`, nesta pasta (`python3 -I desenho10_confere.py <arquivo> desenho10_antes.md`), sobre o arquivo final:

- as 12 fatias têm o item, com a prova e a conferência no fechamento;
- 56 citações novas `arquivo:linha` com trecho, todas batem com o arquivo;
- pontos da tabela, dos itens e do total: 107; cada "Conta" soma o ponto da fatia; a conta com a observabilidade dá 120;
- 38 decisões, todas com questão, opções, escolhida, porquê e fonte; as 13 marcadas batem com a lista do resumo;
- os caminhos citados com sigla existem, menos os três marcados como novos;
- pontuação ASCII, cercas com linguagem e links relativos certos.

## Não testado

Nada foi executado: teste, build, Biome (as tabelas da seção 4.11 não estão alinhadas, como as que já existiam no arquivo) nem a pilha local.

## Não conferido

- As consultas ao Loki: sintaxe tirada da documentação, sem execução.
- Se o `CapturedLog` pega a linha do `Workflow.getLogger`: nenhum teste do workflow confere log hoje.
- O span `StartContinueAsNewWorkflow` no trace do `run-worker`: o nome foi visto só dentro do `temporal-opentracing` 1.42.0.
- O `traceparent` no item gravado por uma atividade do workflow (também está no guia).
- Os nomes dos fatos de lançamento e captura da parte 1: não estão nesta worktree, e o desenho os cita pelo papel.
- Como a tentativa cancelada aparece no log do `activity-worker`: o cancelamento é da F4 da parte 1 ou da B1 da parte 2.
- Os desenhos 08 e 09 foram lidos só por busca, nas decisões de observabilidade; eles ainda podem mudar.
