# Retorno: observabilidade no desenho da parte 14

Arquivo alterado: `plans/backend/13-partes/14-dados.md` (de 1.695 para 2.055 linhas). Nenhum outro arquivo do repositório foi tocado. Cópia do texto anterior: `work-desenho-14/antes.md`, nesta pasta, e `/tmp/claude-backups/20261224_172614`.

## O que mudou, por seção

- **1. Resumo**: linha da observabilidade; a contagem das decisões (49, com 14 do mantenedor); quatro siglas novas (OB, OBS, RWT e GUIA). A tabela das fatias não mudou.
- **3.4 (nova)**: decisões D42 a D49. A D46 e a D47 precisam do mantenedor.
- **D40**: a questão cita os 204 pontos da conta com a observabilidade.
- **4.9**: o ADR 0051 entra na lista de revisões, se a D46 for aceita.
- **4.11 (nova)**: regras que valem em toda fatia; o que vem sozinho e o que se escreve, em onze camadas; nove fatos; onze linhas de log; três medidas; traces; o dashboard; como quem opera vê cada um dos doze elementos; a conferência no ambiente local; os documentos que mudam junto.
- **5. Fatias**: o item **Observabilidade** nas dezesseis, sempre com as mesmas partes: vem sozinho, escreve, arquivos, prova e no fechamento.
- **6. Riscos**: 13 (volume de sinais) e 14 (espera longa fora do dashboard). **7**: cinco pontos não conferidos.

## Por fatia

| Fatia | Sinal novo                                                                                                                                                              | Estimativa        |
| ----- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------- |
| 14.1  | fato `run.data-store-changed.v1` na outbox, autor e instante no registro, linha dos registros apagados, filtro das chaves no `process`; `run-worker` entra nos projetos | conta 14, fica 13 |
| 14.2  | nenhum fato, medida nem linha, com o motivo; tratador de erro próprio, para o XML não escrever no `System.err`                                                          | não muda          |
| 14.3  | `run.data-changed.v1`, `run.step-noticed.v1`, as duas linhas comuns, `DataValueSize`, dashboard **Execuções**; `outbox` e `infra/terraform` nos projetos                | conta 24, fica 21 |
| 14.4  | nenhum fato, medida nem span; o código `association_failed`; `run-worker` nos projetos, pelo teste                                                                      | não muda          |
| 14.5  | `run.data-wait-started.v1` e `run.data-wait-ended.v1`, `DataWaitsOpened`, `DataWaitTime`, a linha da falha de conjunto; `outbox` e `infra/terraform` nos projetos       | conta 15, fica 13 |
| 14.6  | nenhum tipo novo; o estado nos fatos; `run-core` e `run-worker` nos projetos                                                                                            | não muda          |
| 14.7  | nenhum tipo novo; o tipo e o dono do elemento no fato; `run-core` nos projetos                                                                                          | não muda          |
| 14.8  | fatos de leitura e gravação, esquema do aviso, linha da rota com inscritas, entregues e encerradas, linhas de repetição e atraso                                        | conta 15, fica 13 |
| 14.9  | a origem `event` e o aviso `event_data_unavailable`; `run-persistence` nos projetos                                                                                     | conta 14, fica 13 |
| 14.10 | a origem `call` e a linha da conclusão sem saída                                                                                                                        | conta 14, fica 13 |
| 14.11 | a origem `start` e a espera sem etapa; `run-persistence` nos projetos                                                                                                   | conta 9, fica 8   |
| 14.12 | nenhum, com o motivo; o que a tela, o BFF e o `process` registram                                                                                                       | não muda          |
| 14.13 | o motivo da escolha que fica com uma pessoa, que hoje se perde na execução                                                                                              | conta 14, fica 13 |
| 14.14 | o aviso da função que devolve vazio; o tratador de erro do avaliador                                                                                                    | conta 22, fica 21 |
| 14.15 | os dois fatos com esquema, a linha da recusa, a do `task-consumer` e as da troca entre mãe e filha; `run-persistence` nos projetos                                      | conta 15, fica 13 |
| 14.16 | nenhum; confere todos os sinais na pilha local                                                                                                                          | conta 6, fica 5   |

Total: 188 na escala, 204 na conta. A forma da linha de estimativa é a que as partes 8 e 10 usam ("Dá N; o valor mais próximo da escala é M").

## Decisões do desenho

São as da seção 3.4, copiadas aqui.

### D42. O que o fato de um dado leva

- **Questão:** Cada gravação de dado e de depósito vira um fato da execução. O corpo do fato é o mesmo na outbox e na linha do tempo, que não expira. A D27 diz que a linha do tempo guarda o que a execução gravou no depósito, sem dizer se é o valor.
- **Opções:**
  - A. O fato identifica o que mudou: o dado, o estado, a etapa, a origem e o tamanho; no depósito, a chave e a revisão do registro. O valor fica onde mora: no item do dado (D35) e no registro do depósito. A mensagem que entrega um valor a quem o aplica continua com ele (o conteúdo do sinal, as entradas do início, a saída da tarefa), como a resolução de incidente já faz. Ganha: o valor não se repete em mais dois itens a cada gravação, e o dado descartado não fica na linha do tempo. Perde: o valor que uma gravação posterior trocou não se lê mais.
  - B. O fato leva o valor inteiro. Ganha: a história de cada valor. Perde: até 100 KB por dado, duas vezes, na mesma transação, e um dado que a instância já soltou guardado sem prazo.
- **Escolhida:** A (recomendada).
- **Por quê:** A etapa decidida já segue essa forma: o fato leva as saídas, e não os valores. O "que ela gravou" da D27 é lido como depósito, chave e revisão.
- **Fonte:** `RP/TimelineItem.java:19` `corpo, o mesmo que a outbox leva ({@link EventBodies}). Não expira.`; `RP/EventBodies.java:385` `texts(body.putArray("exits"), decided.exits());`; `RP/EventBodies.java:252` `body.set("values", JsonText.tree(requested.values()));`.

### D43. Um fato por dado ou um por passo

- **Questão:** Uma etapa pode gravar vários dados de uma vez, e cada fato custa dois itens na transação da execução.
- **Opções:**
  - A. Um fato por passo que gravou ou descartou dados, com a lista deles. Ganha: dois itens por passo, qualquer que seja o número de dados, e uma linha por etapa na tela. Perde: o texto da linha do tempo precisa resumir a lista.
  - B. Um fato por dado. Ganha: uma linha para cada dado. Perde: dez dados são vinte itens a mais numa transação que aceita até 100 ações, e a linha do tempo fica longa.
  - C. Nenhum fato, só o item do dado. Ganha: nada a gravar. Perde: ninguém vê quando e por qual etapa o dado mudou, e o painel não se atualiza em tempo real, porque o registro de mudanças vem do fato.
- **Escolhida:** A (recomendada).
- **Por quê:** O passo do interpretador já é a unidade da projeção, e o limite da transação é conhecido no repositório. O descarte entra na lista porque uma projeção sem fato não é gravada: sem ele, o fim de um subprocesso poderia não marcar o dado.
- **Fonte:** `RP/CommandRecords.java:119` `OutboxItem.of(workspace, facts.get(position),`; `RP/CommandRecords.java:126` `TimelineItem.of(workspace, written.run(), facts.get(position),`; `PA/out/persistence/DynamoVersions.java:45` `São duas ações por conexão, dentro do limite de 100 da transação.`; `OB/OutboxItem.java:97` `ChangeLog.write(item, workspaceId, event, recordedAt, change);`; `RC/application/service/RunWrites.java:37` `if (change.isEmpty()) {`.

### D44. O aviso que não para a execução

- **Questão:** O interpretador já avisa, sem parar, que uma entrada de subprocesso não foi calculada e que a regra deixou a escolha com uma pessoa. A simulação mostra o aviso. Na execução, o workflow o descarta, embora o ADR 0019 diga que o motivo vai para a trilha. Esta parte cria mais avisos: a origem que falta no lançamento (D11), a função XPath que devolve vazio e a expressão em linguagem natural.
- **Opções:**
  - A. Todo aviso vira o fato `run.step-noticed.v1` e uma linha `WARN`, atrás do marcador `bpmn-data`. Ganha: quem opera vê o que a execução contornou, inclusive nos dois avisos que já existem, e o ADR 0019 passa a valer. Perde: um tipo de fato a mais, e a execução nova de uma versão antiga mostra um aviso que antes sumia.
  - B. Só a linha de log. Ganha: nada muda na tela. Perde: só quem lê log descobre que um dado faltou, e a D11 pede o registro na linha do tempo.
  - C. Só os avisos desta parte. Ganha: não mexe no que existe. Perde: o mesmo efeito teria dois tratamentos.
- **Escolhida:** A (recomendada).
- **Por quê:** Aviso descartado em silêncio é o que a rule `observability-delivery` proíbe, e o defeito já existe no ponto que a fatia 14.3 muda. As partes 8 e 10 esbarram no mesmo descarte. Quem chegar primeiro escreve a tradução, com este fato, e as outras a reusam.
- **Fonte:** `RW/adapters/in/engine/InterpreterWorkflow.java:1477` `default -> List.of();`; `PG/RunRules.java:47` `calculada, a ficha para e a escolha fica com uma pessoa, com o motivo na`; `PG/RunRules.java:89` `notice(flow, place, INPUTS_NOT_EVALUATED, "Entradas não calculadas.",`; `ADR/0019-dados-entre-etapas-e-expressoes-em-cel.md:50` `a ficha para na decisão, e o motivo vai para a trilha.`; `PC/domain/model/Simulation.java:152` `} else if (effect instanceof RunEffect.NodeProblem(`; `.agents/rules/observability-delivery.md:12` `descartar em silêncio o que o código recusa, ignora ou repete.`.

### D45. Medidas novas

- **Questão:** A base mede sozinha a rota e a idade da mensagem. Falta medir o que só esta parte faz: a espera por dado (risco 2) e o tamanho do valor, cujo teto de 100 KB é proposta e "precisa de medida" (risco 5).
- **Opções:**
  - A. Três medidas, nas linhas EMF que o serviço já escreve: `DataWaitsOpened` (número), quando a etapa começa a esperar; `DataWaitTime` (ms), quando a espera acaba; e `DataValueSize` (bytes), com o maior valor de cada passo que gravou. Ganha: a diferença entre esperas abertas e encerradas mostra a espera que não acaba, e o teto passa a ter número. Perde: a unidade de bytes entra no `MetricLines`.
  - B. Só o tempo da espera. Ganha: uma medida. Perde: a espera que nunca acaba não gera linha nenhuma, e é ela o risco.
  - C. Medida por depósito, por processo ou por dado. Ganha: gráfico por elemento. Perde: o `MetricLines` só tem a dimensão `Service`, e um id de alta cardinalidade não vira dimensão.
- **Escolhida:** A (recomendada).
- **Por quê:** O par de abertura e duração já existe no tempo real do BFF, e a espera da pessoa já é medida no mesmo ponto da gravação. O depósito cheio não ganha medida: ele sai em fato, linha `WARN` e contagem na tela.
- **Fonte:** `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/DynamoTasks.java:169` `MetricLines.HUMAN_WAIT_TIME,`; `RP/DynamoRuns.java:158` `metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),`; `BFF/realtime_metrics.go:55` `{name: metricConnectionsOpened, unit: unitCount, value: 1},`; `BFF/realtime_metrics.go:66` `{name: metricConnectionDuration, unit: unitMilliseconds,`; `OB/MetricLines.java:120` `dimensions.addArray().add(SERVICE);`; a unidade `Bytes` está entre os valores aceitos da `MetricDatum` na documentação da CloudWatch (`https://docs.aws.amazon.com/AmazonCloudWatch/latest/APIReference/API_MetricDatum.html`).

### D46. Painel e alerta das medidas novas

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder. A pergunta é a mesma nas outras partes da entrega (D22 da parte 8, D39 da 9 e D35 da 10): uma resposta serve a todas.

- **Questão:** A rule pede que o recurso diga o que aparece em painel ou alerta. Hoje nenhum dashboard lê medida de negócio, e não existe alarme. Os ADRs 0011, 0014 e 0051 deixam alarmes para quando houver serviço em produção, e o 0051 traz para o Prometheus só as medidas derivadas dos spans.
- **Opções:**
  - A. Um dashboard local, **Execuções**, no Grafana que já existe, lendo pelo Loki as linhas EMF e os avisos do `run-worker`; nenhum alarme. Ganha: quem opera vê as esperas, o tamanho dos valores e as recusas num lugar só, sem ferramenta nova. Perde: o Loki guarda 24 h, e a consulta de linha EMF pelo Loki não foi testada.
  - B. Dashboard e alarme. Ganha: aviso sem ninguém olhar. Perde: contraria os três ADRs, e não há para onde avisar.
  - C. Nenhum dos dois, só a consulta no Explore. Ganha: nada a manter. Perde: as medidas da D45 ficam sem quem as leia.
- **Escolhida:** A (recomendada).
- **Por quê:** Cabe na pilha que os ADRs já liberaram e não muda a regra dos alarmes. É um dashboard só para a entrega, com o nome que a parte 8 usa: a primeira fatia que entrar, de qualquer parte, cria o arquivo e revê a lista de painéis do ADR 0051, e as seguintes acrescentam quadros.
- **Fonte:** `ADR/0011-estrutura-profissional-do-terraform.md:39` `alarmes, retenção e AWS real continuam nele.`; `ADR/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md:27` `alarmes, dashboards, WAF, CloudFront e deletion protection seguem esperando os gatilhos de lá.`; `ADR/0051-pilha-local-de-observabilidade.md:12` `o EMF continua sendo a fonte das medidas de negócio.`; `ADR/0051-pilha-local-de-observabilidade.md:19` `- **Painéis**: serviços, um serviço em detalhe e a pilha`; `OBS/config/loki.yaml:55` `retention_period: 24h`.

### D47. Lacunas da base que a parte atravessa

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder. A parte 10 faz a mesma pergunta (D37 dela).

- **Questão:** O guia lista o que a base não cobre. Esta parte passa por cinco lacunas: o `process` sem `workspaceId` nem `operationId` no `mdc`; as linhas do cliente do Temporal sem chave; as linhas do workflow sem `operationId`; o incidente que abre sem linha de log; e o `code` da recusa fora do log. O conserto toca arquivos que as outras partes também mudam.
- **Opções:**
  - A. Uma issue só para a base, antes da 14.1 ou junto dela. As linhas novas desta parte já nascem certas: `run={}` e `operação={}` no texto do workflow, chaves reabertas nas linhas do cliente do Temporal e `WARN` em toda falha por dado. Se a issue da base não tiver entrado, a fatia que atravessa a lacuna a fecha no trecho que ela muda: o filtro do `process` na 14.1 e as chaves da entrega do aviso na 14.8. Ganha: cada conserto acontece uma vez. Perde: uma issue a mais na entrega.
  - B. Cada fatia conserta a lacuna inteira por onde passa. Ganha: nada fica para depois. Perde: duas sessões mudam as mesmas libs ao mesmo tempo.
  - C. Só as linhas novas, e a base fica como está. Ganha: menor. Perde: a busca pelo workspace não acha as rotas novas do `process`.
- **Escolhida:** A (recomendada).
- **Por quê:** A rule manda tratar o que já existe sem observabilidade como pendência obrigatória, e o conserto comum serve a todas as partes. O `code` da recusa na `request_completed` muda a lib `rest-errors` de todas as APIs, e por isso fica só na issue da base.
- **Fonte:** `GUIA:530` ``**`process`, `access` e `integration` sem `workspaceId` e `operationId` no `mdc`.**``; `GUIA:532` ``**Linhas do workflow e das atividades sem `operationId`.**``; `GUIA:533` `**Linhas do cliente do Temporal sem chave nenhuma**`; `GUIA:534` `**Incidente sem linha de log**`; `GUIA:538` ``**O `code` da recusa não está em log nem em medida**``; `RW/adapters/in/engine/InterpreterWorkflow.java:1536` `childRunId + CHILD_STARTED, input.correlationId(),`; `.agents/rules/observability-delivery.md:23` `trate como pendência obrigatória, e não como melhoria opcional.`.

### D48. O fato da correção de um registro, antes do contrato

- **Questão:** A tela da 14.1 corrige e remove registros do depósito. O evento `run.data-store-changed.v1` só ganha contrato e destino na 14.8. Entre as duas, ninguém saberia quem mudou um registro.
- **Opções:**
  - A. A 14.1 já grava o fato na transação do registro, com o autor, a chave, a revisão e a ação. Sem esquema, ele fica só na outbox. O registro guarda quem o mudou por último e quando, e a tela mostra. A 14.8 acrescenta o esquema e o destino, e o fato passa a ser publicado. Ganha: segue a regra de que toda mudança do `run` grava um fato, e nada é refeito. Perde: o item da outbox vence em 7 dias, e depois disso só resta a última mudança.
  - B. Só a linha da rota. Ganha: nada a gravar. Perde: a linha não diz qual registro nem quem o mudou.
  - C. Trazer o contrato e o destino para a 14.1. Ganha: um caminho só desde o começo. Perde: publica um evento que ninguém consome.
- **Escolhida:** A (recomendada).
- **Por quê:** O ADR 0045 descreve essa regra para o `board`, o `run` e o `task`, e a lib só publica o tipo que tem esquema.
- **Fonte:** `ADR/0045-tempo-real-do-painel-por-sse-no-bff.md:25` `` - Toda mudança do `board`, do `run` e do `task` grava um fato na outbox na mesma `TransactWriteItems` ``; `OB/Messages.java:32` `return commands.contains(type) || ContractSchemas.exists(type);`; `RP/OutboxItem.java:49` `static final Duration LIFETIME = Duration.ofDays(7);`.

### D49. Estimativa com a observabilidade

- **Questão:** A observabilidade acrescenta trabalho a onze das dezesseis fatias, e a estimativa do Project usa a escala de Fibonacci estendida.
- **Opções:**
  - A. Mostrar o acréscimo na conta de cada fatia e ficar no degrau mais próximo da escala. Ganha: a escala vale, e o acréscimo fica à vista. Perde: 16 pontos ficam dentro do arredondamento (204 na conta, 188 na escala).
  - B. Subir cada fatia para o degrau seguinte. Ganha: folga. Perde: a parte passaria muito do que a conta mede.
  - C. Uma fatia só de observabilidade. Ganha: conta separada. Perde: a rule proíbe deixá-la para outra fatia.
- **Escolhida:** A (recomendada).
- **Por quê:** Nenhuma conta passa do meio do caminho até o degrau seguinte. Para rever o total da entrega (D40), o tamanho sem arredondar é 204.
- **Fonte:** `.agents/rules/github-tracking.md:64` `escala Fibonacci estendida`; a conta da tabela.

| Fatia                          | Pontos | Acréscimo | Soma | O que acrescenta                                                      |    Degrau |
| ------------------------------ | -----: | --------: | ---: | --------------------------------------------------------------------- | --------: |
| 14.1                           |     13 |         1 |   14 | fato do registro, filtro das chaves no `process`, contagem do apagado |        13 |
| 14.3                           |     21 |         3 |   24 | os dois fatos comuns, os avisos, a medida de tamanho e o dashboard    |        21 |
| 14.5                           |     13 |         2 |   15 | os fatos e as duas medidas da espera, as linhas da falha por dado     |        13 |
| 14.8                           |     13 |         2 |   15 | fatos de leitura e gravação, linhas da rota e do aviso, runbook       |        13 |
| 14.9                           |     13 |         1 |   14 | a origem do evento e o aviso do dado que falta                        |        13 |
| 14.10                          |     13 |         1 |   14 | a origem da chamada e a falha na conclusão da filha                   |        13 |
| 14.11                          |      8 |         1 |    9 | a origem do início e a recusa sem valor                               |         8 |
| 14.13                          |     13 |         1 |   14 | o motivo da escolha que fica com uma pessoa                           |        13 |
| 14.14                          |     21 |         1 |   22 | o aviso da função que devolve vazio e o tratador de erro do XML       |        21 |
| 14.15                          |     13 |         2 |   15 | duas mensagens, os avisos entre mãe e filha e a recusa da saída       |        13 |
| 14.16                          |      5 |         1 |    6 | a conferência de todos os sinais na pilha local                       |         5 |
| 14.2, 14.4, 14.6, 14.7 e 14.12 |     42 |         0 |   42 | usam os sinais das outras fatias                                      | os mesmos |
| Total                          |    188 |        16 |  204 |                                                                       |       188 |

## Decisões de método

1. **Forma do item na fatia.** Opções: um parágrafo só (curto, mas não se confere por programa); cinco subitens fixos (mais linhas, e nenhuma parte some). Escolhida: a segunda. Fonte: a tarefa pede os arquivos e a prova de cada fatia, e o checklist do guia separa o que vem sozinho do que se escreve (`docs/guides/observabilidade-de-recurso-novo.md:154`).
2. **Onde ficam as decisões.** Opções: no fim da 3.2 (junto das outras escolhas de desenho, mas antes da tabela da 3.3); numa 3.4 (separadas, com a data). Escolhida: a segunda. A numeração segue de D42 a D49.
3. **Nomes dos fatos, das linhas e das medidas.** Opções: descrever sem nomear (menos a revisar, mas o quadro não se confere contra as fatias); propor o nome no padrão do vizinho. Escolhida: a segunda, marcados como propostos. Fonte: `RunFact.java:345` (`return "run.timer-started.v1";`) e `MetricLines.java:41` (`HUMAN_WAIT_TIME`).
4. **Nome do dashboard.** As partes 8, 9 e 10 propõem nomes diferentes. Escolhido o da parte 8 (**Execuções**, `grafana-dashboard-runs.json`), porque a D46 pede um só. Precisa ser unificado (abaixo).

## Precisa do mantenedor

- **D46**: dashboard local sem alarme (recomendada), dashboard com alarme, ou nenhum. É a mesma pergunta da D22 da parte 8, da D39 da 9 e da D35 da 10.
- **D47**: uma issue só para as lacunas da base, antes da 14.1 ou junto dela (recomendada), conserto em cada fatia, ou nada. É a mesma pergunta da D37 da parte 10.

A D42 lê a frase "guarda o que ela gravou" da D27 como depósito, chave e revisão, sem o valor. Não a marquei como do mantenedor, porque segue o fato da etapa decidida; se ele quiser o valor na linha do tempo, a opção B está escrita.

## Fora da minha lista: mudanças necessárias

1. `plans/backend/13-relatorio-de-decisoes.md`: registrar D42 a D49.
2. `docs/guides/observabilidade-de-recurso-novo.md`, seção "Lacunas da base": falta uma. O workflow descarta `NodeProblem` e `DecisionLeftToPerson` (`InterpreterWorkflow.java:1477`, `default -> List.of();`), e o ADR 0019 diz que o motivo vai para a trilha (linha 50). É defeito de hoje, em execução de verdade: quem opera não vê por que a escolha ficou com uma pessoa.
3. O mesmo guia, lacuna 8 e linha 377: o incidente de atividade também abre sem linha num caso, a saída que o formulário recusa (`InterpreterWorkflow.java:1645`, `ActivityFailures.invalidOutput(refused.message()), cause);`).
4. Nome do dashboard: a parte 8 e esta usam **Execuções** (`grafana-dashboard-runs.json`); a parte 10, **Processos** (`grafana-dashboard-processes.json`); a parte 9, `grafana-dashboard-business.json`. É um arquivo só: unificar.
5. O fato do aviso: a D23 da parte 8 e a D33 e a D37 da 10 tratam o mesmo descarte do item 2. Proponho `run.step-noticed.v1` para todas, escrito por quem chegar primeiro.

## Notei no desenho, sem mudar

- A seção 4.5 pede uma história de replay por fatia que mexe no workflow, mas a 14.5 e a 14.9 não dizem o nome do arquivo. O item de observabilidade cita "a história da fatia".
- `run.start-requested.v1` com várias entradas de até 100 KB pode passar do limite de um evento do barramento. Entrou na seção 7 como não conferido.

## Conferências

`python3 -I conferir_desenho_14_observabilidade.py`, nesta pasta: 0 problemas.

```text
fatias com o item 16 de 16
citacoes novas 95 distintas 89
pontos 188 tabela 188 total 188 declarado 188 conta 204
decisoes 49 mantenedor 14
linhas novas ou trocadas 383 trocadas 23
problemas 0
```

- O gerador (`work-desenho-14/aplica.py`) acha a linha de cada trecho citado e para se ele não existe ou se a linha difere entre a `main` (`8adf06af9`) e a worktree.
- O conferidor antigo (`conferir_desenho_14.py`), apontado para a worktree, acusa só o esperado: as citações novas, que não estão no JSON dele, e a conta das onze fatias, que agora inclui a observabilidade.
- As tabelas não estão alinhadas, como no resto do arquivo: falta o `pnpm format`.

## Não testado

- Nada foi executado: nem teste, nem formatação, nem a pilha local. As consultas em LogQL e TraceQL não rodaram.

## Não conferido

- O `traceparent` no item gravado por uma atividade do workflow.
- Se a `CapturedLog` captura o logger que o SDK do Temporal entrega ao workflow.
- Quando o avaliador de XPath e o validador de XML Schema do JDK chamam o tratador padrão, e se o texto de erro deles traz o valor. Conferi com `javap` só que as duas classes `DefaultErrorHandler` escrevem no `System.err` e que o `XPathContext` nasce com uma delas.
- O limite de tamanho de um evento do barramento.
- O código da branch da #179: li só a lista de nomes dos arquivos que ela muda, pelo git.
- As partes 8, 9 e 10 estavam sendo editadas por outros agentes: os números D22, D23, D33, D35, D37 e D39 delas são os de agora.
