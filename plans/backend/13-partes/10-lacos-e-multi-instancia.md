# Entrega 13, parte 10 (#165): laço padrão e multi-instância em qualquer atividade

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado. O desenho se apoia na base da parte 1 (declarações do processo no documento e no grafo, definição de evento, catálogo de nós 6 e semântica 4) e nos desenhos das partes 8, 9 e 15 desta sessão.

## Escopo revisto em 25/12/2026

O mantenedor trocou o critério da entrega: em vez da especificação inteira, vale o uso prático em processos internos de empresas. A entrega 13 termina na primeira etapa. A segunda etapa e o que saiu estão na milestone "BPMN: próximas etapas". O desenho abaixo continua valendo como referência; onde ele pede mais do que esta tabela, vale a tabela.

| Fatia | Nome                                                                | Situação       | Pontos | O que fica, ou por que saiu                                                                                                                                                                                                                 |
| ----- | ------------------------------------------------------------------- | -------------- | -----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 10.1  | Atributos da multi-instância nas expressões e na tela, no Para cada | Primeira etapa |      5 | "Item 3 de 12" na tela, e o número do item nos campos.                                                                                                                                                                                      |
| 10.2  | Paralelo pleno e gravação em lotes                                  | Primeira etapa |      5 | Hoje abrem no máximo 10 por vez (desenho da parte 10, linha 281). Doze fornecedores cotam ao mesmo tempo.                                                                                                                                   |
| 10.4  | Multi-instância em qualquer tarefa, por cardinalidade ou coleção    | Primeira etapa |     13 | "Três diretores aprovam, em paralelo ou em sequência." Fica: tarefa humana e aprovação repetidas por uma lista. Sai: serviço, envio e a conversão do Para cada. **Os pontos não caem:** o que sai de um lado volta com o mecanismo da 10.3. |
| 10.5  | Dados da multi-instância: item, saída e coleções                    | Primeira etapa |      5 | A lista das respostas segue para a próxima etapa (cotações, pareceres). Sai: tipo formal do item e transformações.                                                                                                                          |
| 10.7  | Condição de conclusão e instâncias terminadas                       | Primeira etapa |      5 | "Basta a primeira resposta", "dois de três aprovam". Sai: cancelar subprocesso e processo chamado.                                                                                                                                          |
| 10.3  | Laço padrão em qualquer tarefa                                      | Fora           |      - | Camunda e UiPath não executam. O bloco Laço já faz isso aqui. Perde-se o marcador na própria tarefa.                                                                                                                                        |
| 10.6  | Laço e multi-instância em subprocesso embutido e em chamada         | Fora           |      - | O Para cada já repete um trecho inteiro do fluxo. Perde-se repetir por laço o subprocesso.                                                                                                                                                  |
| 10.8  | Eventos lançados pela multi-instância: None, One, All e Complex     | Fora           |      - | Evento a cada conclusão: sem caso nos processos de demonstração.                                                                                                                                                                            |
| 10.9  | Condição e cardinalidade documentadas, decididas por uma pessoa     | Fora           |      - | Pessoa decidindo a repetição: a decisão já existe como bloco.                                                                                                                                                                               |
| 10.10 | Laço sem teto                                                       | Fora           |      - | Laço sem teto é risco de custo, e não recurso.                                                                                                                                                                                              |
| 10.11 | Novas instâncias durante a execução e padrões de workflow           | Fora           |      - | Acrescentar item em andamento: a tarefa avulsa (F10) resolve o caso comum.                                                                                                                                                                  |
| 10.12 | Fecho com as outras partes                                          | Fora           |      - | Fecho dos 100%.                                                                                                                                                                                                                             |

## 1. Resumo

- Requisitos da parte: 115. Ausentes: 49. Parciais: 57. Atendidos: 9. A lista de 24/12 dizia 49, 55 e 11: a conferência passou 01:01-422 e 07:07-071 de atendido a parcial por releitura, sem mudança de código.
- O que existe: o bloco Laço, que conta as voltas de um ciclo desenhado, e o bloco Para cada, uma tarefa de pessoa por item de uma lista, com até 10 abertas.
- O que não existe: a repetição como característica da atividade, a condição e o teto por atividade, o número de instâncias por expressão, a condição de conclusão, as instâncias terminadas, os eventos do comportamento, os dados nomeados do item e da saída, e qualquer repetição de subprocesso.
- Divisão: 12 fatias, soma de 107 pontos, contra os 13 registrados para a parte (D31).
- Começam já, sem tocar a lista de arquivos do primeiro pacote da parte 1: a 10.1 e a 10.2. Da 10.3 em diante, depois que a F1 (#179) entrar na `main`.
- A dependência do plano (parte 8) só vale para os tipos de tarefa novos, na 10.12. A parte depende de verdade da trilha de eventos (partes 1 e 2) na 10.8 e na 10.10, e da parte 14 (dados) para fechar 11 requisitos (seção 5.1).
- 38 decisões; 13 pedem o mantenedor: D01, D04, D08, D12, D14, D15, D20, D23, D28, D29, D31, D35 e D37. Cada uma tem a recomendada, que vale enquanto ele não responder.
- Observabilidade: acrescentada em 24/12/2026, depois que o mantenedor cobrou que ela tinha ficado fora do planejamento. A seção 4.11 diz, camada por camada, o que a base já registra e o que a parte escreve; cada fatia da seção 5 tem o item dela; as escolhas são D33 a D38. Nas contas ela soma 13 pontos, e nenhuma fatia muda de degrau na escala (D38).

| Fatia | Título                                                              |    Requisitos | Execução (suíte) | Pontos | Depende de                                                                                                                                                               | Arquivos da parte 1 |
| ----- | ------------------------------------------------------------------- | ------------: | ---------------: | -----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------- |
| 10.1  | Atributos da multi-instância nas expressões e na tela, no Para cada |             6 |                1 |      5 | nada; mexe nos mesmos arquivos de expressão da F2 da parte 15 e da 9.5 da parte 9: uma depois da outra                                                                   | não                 |
| 10.2  | Paralelo pleno e gravação em lotes                                  |             2 |                2 |      5 | nada; D15 e D24. O InterpreterWorkflow.java também é alterado pela F1 da parte 1 (`P1/01-mensagens-sinais-erros.md:601`): entra antes ou depois dela, e não junto        | não                 |
| 10.3  | Laço padrão em qualquer tarefa                                      |            21 |                5 |     13 | F1 da parte 1 (#179) na main; 10.1 (raiz de expressão); D10, D11, D20 e D21                                                                                              | sim                 |
| 10.4  | Multi-instância em qualquer tarefa, por cardinalidade ou coleção    |            21 |                9 |     13 | 10.2 e 10.3; D14, D16, D20 e D23. A F1 dá o Error capturável; a borda nos tipos que hoje não a aceitam vem com a B1 da parte 2 (#189), e sem ela o erro abre incidente   | sim                 |
| 10.5  | Dados da multi-instância: item, saída e coleções                    |            14 |                4 |      8 | 10.4; F1 da parte 1 (ItemDefinition); D17, D18, D05 e D28                                                                                                                | sim                 |
| 10.6  | Laço e multi-instância em subprocesso embutido e em chamada         |             8 |                0 |     13 | 10.4 (e 10.5 para a coleção de saída); D19                                                                                                                               | sim                 |
| 10.7  | Condição de conclusão e instâncias terminadas                       |             4 |                1 |      8 | 10.4 e 10.6 (cancelar subprocesso e filha); a fatia F4 da parte 1 (D23) ou a B1 da parte 2 cria o cancelamento de atividade em andamento, e a que entrar primeiro o cria | sim                 |
| 10.8  | Eventos lançados pela multi-instância: None, One, All e Complex     |            25 |               14 |     13 | 10.7 (contadores); F1, F2 e F3 da parte 1 (#179, #180 e #181); B1, B4 e B5 da parte 2 (#189, #192 e #193); D02, D04, D06 e D07                                           | sim                 |
| 10.9  | Condição e cardinalidade documentadas, decididas por uma pessoa     |             2 |                0 |      8 | 10.3 e 10.4; D01                                                                                                                                                         | sim                 |
| 10.10 | Laço sem teto                                                       |             1 |                1 |      5 | 10.3; B3 da parte 2 (#191), que cria o `continueAsNew`; D12                                                                                                              | sim                 |
| 10.11 | Novas instâncias durante a execução e padrões de workflow           |             1 |                1 |      8 | 10.7 e 10.8; D08                                                                                                                                                         | sim                 |
| 10.12 | Fecho com as outras partes                                          |            14 |                3 |      8 | 10.5 e 10.6; partes 8 (fatias 8.3 a 8.10, #163), 14 (#169), 11 (#166), 12 (#167), 15 (F6, #170) e 6 (#161)                                                               | sim                 |
| Total |                                                                     | 115 distintos |               40 |    107 |                                                                                                                                                                          |                     |

Um requisito que aparece em duas fatias conta nas duas linhas; o total é de requisitos distintos.

Abreviações de caminho:

| Sigla | Caminho                                                                                  |
| ----- | ---------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`    |
| PGP   | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out` |
| PGT   | `packages/process-graph/src/test/java/dev/processplatform/process/graph`                 |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`           |
| PCEL  | `packages/process-cel/src/main/java/dev/processplatform/process/cel`                     |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`               |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process`                         |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                       |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run`                                 |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                   |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`             |
| TC    | `apps/backend/task/core/src/main/java/dev/processplatform/task/core`                     |
| TA    | `apps/backend/task/src/main/java/dev/processplatform/task`                               |
| TQ    | `apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer`             |
| CT    | `packages/contracts`                                                                     |
| TF    | `infra/terraform/envs/local/data`                                                        |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                         |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                    |
| SH    | `apps/frontend/backoffice/src/shared`                                                    |
| SCSS  | `apps/frontend/backoffice/src/scss`                                                      |
| NAV   | `apps/frontend/backoffice/src/layout`                                                    |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                       |
| ADR   | `docs/adr`                                                                               |
| PLAN  | `plans/backend`                                                                          |
| OB    | `packages/outbox/src/main/java/dev/processplatform/outbox`                               |
| RWT   | `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker`                   |
| RCT   | `apps/backend/run/core/src/test/java/dev/processplatform/run/core`                       |
| RPT   | `packages/run-persistence/src/test/java/dev/processplatform/run/persistence`             |
| TP    | `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`           |
| AW    | `apps/backend/activity-worker/cmd/activity-worker`                                       |
| OST   | `infra/terraform/modules/observability-stack`                                            |
| GUIA  | `docs/guides`                                                                            |
| P1    | `tmp/bpmn-13/partes`                                                                     |
| META  | `tmp/bpmn-13/bpmn-metamodel`                                                             |
| SPEC  | `tmp/bpmn-13/bpmn-spec`                                                                  |

As linhas `L` são do texto da especificação (`SPEC/bpmn-2.0-formal-2011-01-03.txt`). As partes 8, 9 e 15 são citadas pelo número da decisão ou da fatia (`08-tarefas.md`, `09-recursos-e-interacao-humana.md` e `15-processo-raias-instancias.md`, na mesma pasta deste arquivo).

## 2. Conferência do estado na `main`

Como foi feita:

1. A base é a conferência desta parte (`conferencia-10/conferencia.json`): os 115 requisitos, com 454 citações, todas conferidas por script, sem divergência.
2. Para o desenho reli o interpretador (RunCollections, RunCollection, RunSettle, RunCompiler, RunStep, RunState, RunFlow, RunRefs, RunPlace, RunJoins, RunStepStates, RunOpenSteps, RunExpressions, RunRules, RunActions, RunResume, RunMigrationData), a porta de expressão, o leitor do documento, as regras do `process` (DataRules, ExpressionFinding, NodeRules, UndeclaredLoopRule), o despacho e a projeção do worker, a gravação da execução e a notação do painel.
3. Na especificação reli 10.2.8, 13.2.6 e 13.2.7 inteiras, os marcadores de Task e de Sub-Process, as Tables 7.2, 10.40 e 10.41, o ciclo de vida da atividade (13.2) e as listas de estados e de elementos com escopo (10.4.7), e conferi os tipos no metamodelo.

Ajustes à conferência:

- Ela deixou sem resposta a multiplicidade de `condition` e `event` em ComplexBehaviorDefinition. O metamodelo traz um de cada, sem outro atributo (`META/bpmn.json`).
- Ela não tinha a descrição dos padrões WCP-13, 14, 21, 34 e 36. As cinco páginas de workflowpatterns.com foram lidas (D08). O WCP-36 pede criar instâncias durante a execução, o que o texto do BPMN não oferece.
- Ela citou os limites do Temporal e do DynamoDB pelo ADR 0041. Foram conferidos na documentação deles (D12 e D15).
- Os estados e as citações dela se confirmaram no que foi relido, inclusive as duas reclassificações.

Fato novo, que muda a divisão: **abrir muitas etapas num passo só não cabe na gravação de hoje**. Cada projeção é uma transação só, com o item da execução, o recibo e, por fato, um evento de outbox e um registro da linha do tempo (`RP/CommandRecords.java:96`; `RP/CommandRecords.java:117`; `RP/CommandRecords.java:124`). O limite é de 100 ações (`RC/domain/model/MigrationBatch.java:27`), e 100 itens abertos de uma vez pediriam 202. O encerramento regrava também o item de cada incidente (`RP/IncidentItems.java:67`). O teto de 10 itens abertos escondia isso. A 10.2 resolve antes de qualquer paralelo pleno.

O que sustenta os parciais, por grupo:

| Grupo                | O que existe                                                 | Citação                                                                                     | O que falta                                       |
| -------------------- | ------------------------------------------------------------ | ------------------------------------------------------------------------------------------- | ------------------------------------------------- |
| Laço                 | bloco que conta passagens e sai pelo limite                  | `PG/RunSettle.java:111`; `PG/RunSettle.java:123`; `PG/LoopPasses.java:10`                   | condição, antes ou depois, teto por atividade     |
| Multi-instância      | Para cada: uma tarefa de pessoa por item                     | `PG/NodeTypes.java:257`; `PG/RunCollections.java:25`; `PG/RunCollections.java:70`           | qualquer atividade, cardinalidade, paralelo pleno |
| Fim                  | uma ficha depois de todos os itens                           | `PG/RunCollections.java:57`; `PG/RunCollections.java:79`                                    | condição de conclusão, terminadas, eventos        |
| Estado               | lista, próximo item, fichas abertas, resultados e concluídos | `PG/RunCollection.java:20`; `PG/RunCollection.java:21`                                      | atributos legíveis e terminadas                   |
| Saída                | uma lista por campo, na ordem da origem                      | `PG/RunCollections.java:113`; `PG/RunCollections.java:78`                                   | item de saída e coleção com nome                  |
| Expressões           | etapas do nível, entradas e formulário                       | `PG/RunExpressions.java:63`; `PGP/ExpressionEngine.java:73`                                 | atributos de instância, item e coleções           |
| Subprocesso          | embutido ou execução filha, uma vez por chegada              | `PG/RunSettle.java:137`; `RW/adapters/in/engine/InterpreterWorkflow.java:1525`              | endereço por instância                            |
| Atividade automática | uma por etapa, no worker Go                                  | `RW/adapters/in/engine/InterpreterWorkflow.java:1597`; `RC/domain/model/Activation.java:60` | instância fora de tarefa de pessoa                |
| Origem               | campo de lista de etapa anterior                             | `PC/domain/model/DataRules.java:103`; `PC/domain/model/DataRules.java:120`                  | outras coleções e transformação                   |
| Tela                 | três linhas verticais no Para cada; ↻ no Laço                | `FE/block-symbol.tsx:24`; `FE/block-symbol.tsx:29`; `FE/model/block-notation.ts:43`         | marcador na base da atividade, um por modo        |
| Suíte                | 7 dos 40 requisitos de execução da parte têm caso            | `PGT/conformance/MultiInstanceCases.java:38`                                                | 33 casos                                          |

## 3. Decisões

As citações de código estão no formato sigla/arquivo:linha. `P1` é a pasta dos desenhos das partes 1 a 5.

### 3.1 Pontos em que o texto da especificação pede decisão (11 pontos da lista, em quatro assuntos, e outros cinco achados na leitura)

D01 a D04 são os pontos que a lista marca; D05 a D09 são contradições e lacunas do texto que a lista não marcava.

#### D01. 08:08-109 e 08:08-122: condição e cardinalidade só documentadas

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O texto deixa o modelador só documentar a condição do laço ou o número de instâncias e diz que, nesse caso, a repetição não pode ser executada formalmente. A definição de 24/12 não aceita elemento só conceitual.
- **Opções:**
  - A. Aceitar no rascunho e recusar na publicação. Ganha: nada novo no motor. Perde: a forma documentada fica conceitual, contra a definição de 24/12.
  - B. Aceitar e executar com uma pessoa: a cada volta, uma tarefa mostra a condição documentada e pergunta se repete; na multi-instância, a tarefa pede o número de instâncias. Ganha: a forma documentada funciona do painel ao motor, pela mesma regra da decisão que ninguém calcula. Perde: um tipo novo de tarefa e uma espera a mais por volta.
  - C. Aceitar só em processo não executável (`isExecutable` falso, parte 15). Ganha: segue a frase ao pé da letra. Perde: continua sem executar, e depende da fatia F6 da parte 15.
- **Escolhida:** B (recomendada).
- **Por quê:** O repositório já tem a regra "quando uma regra não decide, a escolha fica com uma pessoa", e ela vira comportamento de verdade. Quem não quer a pergunta escreve a expressão. No processo não executável a forma documentada continua sendo só documentação.
- **Fonte:** L9179; L9181; L9221; `ADR/0019-dados-entre-etapas-e-expressoes-em-cel.md:50`; `PG/RunRules.java:46`; `PC/domain/model/DataRules.java:97`.

#### D02. 08:08-139, 143, 144, 252 e 253: o sinal padrão e o evento referenciado em None e One

- **Questão:** A Table 10.29 diz que None e One lançam uma SignalEventDefinition padrão, e também que a EventDefinition referenciada por `noneBehaviorEventRef` ou `oneBehaviorEventRef` é a lançada. As duas referências são opcionais no XSD.
- **Opções:**
  - A. A referência substitui o sinal padrão; sem ela, sai o sinal padrão, sem nome, que só a borda da própria atividade captura. Os dois levam sozinhos os atributos de execução. Ganha: as cinco linhas valem, e o caso sem referência tem comportamento. Perde: há dois formatos de lançamento.
  - B. Lançar os dois quando há referência. Ganha: nenhuma linha é preterida. Perde: uma conclusão dispara duas bordas para o mesmo fato.
  - C. Exigir a referência na publicação. Ganha: um formato só. Perde: o sinal padrão some, e um XML válido deixa de publicar.
- **Escolhida:** A (recomendada).
- **Por quê:** "Default" é o valor de quem não escolheu outro, e o XSD marca as referências como opcionais. O sinal padrão não tem nome para casar fora da atividade, e o texto diz que quem o captura é a borda dela.
- **Fonte:** L9270; L9273; L9280; L9282; L9521; L9522; L20152; L20154; `P1/01-mensagens-sinais-erros.md:160`.

#### D03. 08:08-147 e 08:08-152: o que numberOfInstances conta

- **Questão:** O atributo é "o total de instâncias criadas", e a soma de terminadas, concluídas e ativas é sempre igual a ele. O número a gerar, porém, é avaliado uma vez só, antes. Em sequência, os dois só coincidem na última instância.
- **Opções:**
  - A. `numberOfInstances` conta as criadas até agora, e a soma vale sempre; o número avaliado no começo fica num atributo da plataforma, `instancesToGenerate`. Ganha: as duas frases valem ao pé da letra, e quem quer a proporção tem o total. Perde: um atributo que o BPMN não tem.
  - B. `numberOfInstances` é o número avaliado no começo. Ganha: a proporção sai com um atributo só. Perde: a soma não fecha em sequência, contra "always sums up".
  - C. `numberOfInstances` é o número avaliado, e as não criadas contam como ativas. Ganha: a soma fecha. Perde: contraria "não pode ser maior que 1" em sequência.
- **Escolhida:** A (recomendada).
- **Por quê:** É a única em que as linhas 9300, 9305 e 9316 valem juntas. Em paralelo sem teto os dois números são iguais.
- **Fonte:** L9300; L9305; L9316; L20137; `PG/RunProgress.java:30`.

#### D04. 08:08-155 e 08:08-156: a condição de ComplexBehaviorDefinition cancela as restantes?

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A Table 10.31 diz que a condição verdadeira cancela as instâncias restantes e produz uma ficha. A linha do evento e a seção 13.2.7 dizem que ela lança o evento, e que várias definições servem a estados de progresso diferentes.
- **Opções:**
  - A. Só lança o evento; quem cancela é a `completionCondition` ou a borda que interrompe. Ganha: vários marcos de progresso numa atividade. Perde: a frase da Table 10.31 fica sem efeito.
  - B. Cancela sempre, produz a ficha e lança o evento. Ganha: a tabela ao pé da letra. Perde: a primeira condição verdadeira encerra tudo, e a segunda definição nunca é alcançada.
  - C. As duas, por definição: `endsActivity`, falso por padrão. Verdadeiro cancela as restantes e produz a ficha, e o evento sai nos dois casos. Ganha: nenhuma das duas passagens é podada. Perde: um atributo que o BPMN não tem, e um XML importado chega sempre com falso.
- **Escolhida:** C (recomendada).
- **Por quê:** O texto da coluna é cópia da `completionCondition`, mas o requisito está na lista e nada sai do escopo. O padrão falso segue a 13.2.7, que é a semântica de execução.
- **Fonte:** L9335; L9337; L20163; L20166; L9278; `META/bpmn.json`, tipo ComplexBehaviorDefinition: `condition` e `event`, um de cada, sem outro atributo.

#### D05. 08:08-262 e 08:08-130: a quem o inputDataItem entrega o valor

- **Questão:** A 13.2.7 manda o valor do `inputDataItem` para o `loopDataInput` de cada instância interna. A Table 10.29 o manda para um data input do InputOutputSpecification da atividade.
- **Opções:**
  - A. Seguir a Table 10.29: o item alimenta os data inputs da atividade interna. Ganha: é o que o XSD permite ligar, e a instância interna não tem `loopDataInput`. Perde: trata a frase da 13.2.7 como erro de redação.
  - B. Dar a cada instância interna um `loopDataInput`. Ganha: a frase ao pé da letra. Perde: a instância interna passaria a ser uma multi-instância.
- **Escolhida:** A (recomendada).
- **Por quê:** A própria 13.2.7 continua com "cada instância processa o valor do seu DataInput".
- **Fonte:** L9243; L20183; L20187.

#### D06. 08:08-134, 143, 247 a 249, 246 e 255: ordem do que acontece numa conclusão

- **Questão:** O evento sai de uma instância "about to complete", e as referências dizem "has completed". O texto não diz o que vem primeiro entre os eventos e a condição de conclusão, nem se o evento ainda sai quando ela encerra a atividade.
- **Opções:**
  - A. Ordem fixa: a saída da instância entra na coleção; os contadores já a contam como concluída; os eventos do comportamento saem, na ordem do desenho; por fim a `completionCondition` decide se encerra. Ganha: o evento da instância que encerra não se perde, e os contadores dele batem com a condição. Perde: é leitura do texto.
  - B. Condição de conclusão primeiro, e nenhum evento se ela encerrar. Ganha: menos eventos. Perde: contraria "é lançada para todas as instâncias que concluem".
- **Escolhida:** A (recomendada).
- **Por quê:** "About to complete" diz de onde o evento sai, e "has completed" diz o que ele conta. Se a borda interrompe, ela encerra a atividade e a condição de conclusão não é mais avaliada. Condição de conclusão ou de definição que não se calcula vale falso, com o motivo na linha do tempo: a atividade ainda termina com todas as instâncias.
- **Fonte:** L9257; L9281; L20142; L20147; L20162.

#### D07. 08:08-137: quando a atividade conclui em None, One e Complex

- **Questão:** Só o comportamento All diz que a ficha sai depois de todas as instâncias. Para os outros três o texto fala dos eventos e não da ficha.
- **Opções:**
  - A. Nos quatro, a atividade conclui quando todas as instâncias terminam ou quando a `completionCondition` vale, e sai uma ficha. Ganha: um só fim, e o caminho durante a execução vem pela borda. Perde: a regra é escrita por nós para três valores.
  - B. Em None e One a ficha sai a cada conclusão ou na primeira. Ganha: controle direto das fichas. Perde: o texto lança evento, e não ficha, e a atividade teria várias fichas de saída.
- **Escolhida:** A (recomendada).
- **Por quê:** A `completionCondition` produz "uma ficha", e o evento é capturado na borda. É o mesmo fim que o motor já dá ao Para cada.
- **Fonte:** L9265; L9273; L9278; L20143; `PG/RunCollections.java:57`.

#### D08. 08:08-239 e 08:08-269: os padrões de workflow WCP-21, 13, 14, 34 e 36

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A especificação só cita os números. As descrições vêm de workflowpatterns.com. O WCP-34 segue adiante com n de m concluídas e deixa as outras terminarem. O WCP-36 permite acrescentar instâncias durante a execução, e o número de instâncias do BPMN é avaliado uma vez.
- **Opções:**
  - A. Provar os cinco: 21 pelo laço; 13 e 14 pela cardinalidade fixa e calculada; 34 pela definição complexa com borda que não interrompe; 36 com uma opção da plataforma, "Permitir novas instâncias", em que uma pessoa ou um sistema acrescenta instância enquanto a condição de conclusão não valeu. Ganha: o requisito fica provado inteiro. Perde: rota, comando e botão novos, que o metamodelo não tem.
  - B. Provar 21, 13, 14 e 34 e registrar que o BPMN não oferece o 36. Ganha: nada além do metamodelo. Perde: o requisito 08:08-269 cita o 36 e ficaria aberto.
  - C. Aceitar como 36 a cardinalidade calculada em execução. Ganha: nada novo. Perde: é o 14 com outro nome: o 36 exige criar instâncias depois de começar.
- **Escolhida:** A (recomendada).
- **Por quê:** O requisito está na lista e nenhum sai do escopo. A avaliação do número continua única; o acréscimo é um ato explícito, que só existe quando o desenho o permite, e o WCP-36 exige que dê para desligá-lo.
- **Fonte:** L20125; L20200; L20137; workflowpatterns.com, páginas de WCP-13, 14, 21, 34 e 36, lidas em 24/12/2026 (a do 36 traz "There is no ability to dynamically add instances" na avaliação do BPMN 1.0).

#### D09. 01:01-668: a Table 7.2 chama de sequencial as três linhas verticais

- **Questão:** A tabela dá três linhas horizontais à sequencial e, na frase seguinte, três verticais também "for sequential"; o rótulo da figura ao lado é Parallel.
- **Opções:**
  - A. Horizontal em sequência e vertical em paralelo. Ganha: coincide com 10.2.3 e 10.2.8. Perde: trata a segunda frase como erro de redação.
  - B. As duas formas para a sequencial. Ganha: nada é corrigido. Perde: o marcador deixa de distinguir os dois modos.
- **Escolhida:** A (recomendada).
- **Por quê:** As seções 10.2.3 e 10.2.8 dizem o mesmo sem ambiguidade.
- **Fonte:** L3079; L3083; L7769; L9193; L9195.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D10. tarefas-lacos-recursos#27: testBefore verdadeiro com condição que lê a saída da atividade

- **Questão:** Antes da primeira volta a atividade ainda não tem saída, e a expressão não se calcula.
- **Opções:**
  - A. A condição que não se calcula vira o Error `repetition_input_error`, como a entrada da D16: a borda captura ou, sem captura, abre incidente, e a pessoa escolhe entre mais uma volta e encerrar. A publicação avisa quando a pré-condição lê a saída da própria atividade sem conferir antes com `has(...)` ou com `repeticao.loopCounter`. Ganha: a escolha fica com uma pessoa, como nas decisões, e o autor é avisado antes de publicar. Perde: quem ignora o aviso recebe um incidente antes da primeira volta.
  - B. Tratar como verdadeira na primeira volta. Ganha: nenhuma pergunta. Perde: esconde o erro e roda uma volta que a condição não autorizou.
  - C. Recusar a publicação. Ganha: nunca acontece. Perde: recusa a condição que trata a ausência.
- **Escolhida:** A (recomendada).
- **Por quê:** O ADR 0019 manda a escolha para uma pessoa quando a regra não se calcula, e o incidente é a forma disso numa atividade. A condição só documentada (D01) é outro caso: ali a pergunta é o caminho desenhado.
- **Fonte:** L20121; `PG/RunRules.java:46`; `PG/RunRules.java:58`; `ADR/0019-dados-entre-etapas-e-expressoes-em-cel.md:50`.

#### D11. 08-316: o que loopMaximum conta e por onde a ficha sai no teto

- **Questão:** O atributo é o teto do número de iterações. O texto não diz o que acontece com o fluxo quando ele é atingido.
- **Opções:**
  - A. Conta execuções da atividade interna; no teto, a atividade conclui e a ficha segue pela saída normal, com o fato registrado (`stoppedAtMaximum`) na linha do tempo e legível em expressão. Ganha: a atividade em laço tem uma entrada e uma saída, como o WCP-21 pede. Perde: quem quer um caminho próprio do esgotamento põe uma decisão depois.
  - B. Saída própria "Limite atingido", como a do bloco Laço. Ganha: o esgotamento aparece no desenho. Perde: saída que o BPMN não tem, e um XML importado chegaria sem ela.
- **Escolhida:** A (recomendada).
- **Por quê:** O bloco Laço continua existindo para quem quer a saída desenhada (D23).
- **Fonte:** L9177; L20122; `PG/RunSettle.java:123`; workflowpatterns.com, WCP-21 ("single entry and exit point").

#### D12. 08:08-238 e 08:08-108: laço sem condição e laço sem teto

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** `loopCondition` e `loopMaximum` são opcionais, e sem teto o número de voltas é ilimitado. Hoje um avanço para em 1.000 passos automáticos, e a execução não troca de histórico.
- **Opções:**
  - A. Sem condição, repete até o teto. Sem teto, repete enquanto a condição valer, sem limite: o avanço automático é cortado em partes e o histórico longo usa o `continueAsNew` da fatia B3 da parte 2. Sem os dois, a publicação recusa. Laço sem teto publica com aviso. Ganha: o "unbounded" do texto vale também para laço de script e de tarefa abstrata. Perde: um laço errado roda até alguém cancelar, e depende da B3 para o histórico.
  - B. Sem teto, valer 1.000. Ganha: nada novo no worker. Perde: poda o requisito 08:08-238.
  - C. Exigir o teto, como o bloco Laço faz. Ganha: nunca há laço sem fim. Perde: contraria "optionally specified".
- **Escolhida:** A (recomendada).
- **Por quê:** É o texto. O aviso na publicação, a contagem na tela e o cancelamento da execução cobrem o laço errado.
- **Fonte:** L9147; L20123; `PG/RunSettle.java:17`; `P1/02-eventos-de-borda.md:462`; docs.temporal.io/workflow-execution/limits, lida em 24/12/2026 (51.200 eventos ou 50 MB por histórico).

#### D13. tarefas-lacos-recursos#42: responsável e prazo por instância

- **Questão:** Responsável e prazo são da atividade interna, e cada instância é uma execução dela. Falta dizer o que acontece com a instância vencida.
- **Opções:**
  - A. Cada instância resolve o próprio responsável (a expressão da fatia 9.5 lê `repeticao.inputDataItem`) e conta o prazo da própria abertura. Vencida com a política de incidente ou de reatribuição, segue a política; vencida com a saída do prazo, a instância conta como terminada e as outras continuam. Ganha: "um parecer por sócio, cada um do seu avaliador" se desenha num bloco só. Perde: a saída "Prazo expirado" some na atividade que repete (D20).
  - B. Um responsável e um prazo para o conjunto. Ganha: menos regras. Perde: o prazo do conjunto já é a borda de tempo da parte 2, e a atividade interna perde os atributos dela.
- **Escolhida:** A (recomendada).
- **Por quê:** O invólucro gera instâncias da atividade, e a parte 9 já deixou a expressão ser avaliada no escopo de cada uma.
- **Fonte:** L20129; `PG/RunStep.java:332`; `PG/RunStep.java:305`; `RW/adapters/in/engine/InterpreterWorkflow.java:1504`; `09-recursos-e-interacao-humana.md`, D32; `P1/02-eventos-de-borda.md:264`.

#### D14. tarefas-lacos-recursos#43: erro numa instância e as demais

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O texto diz que a atividade interrompida por erro cancela o que está dentro, e não fala da falha de uma instância só.
- **Opções:**
  - A. O erro da instância sobe para a borda de erro da atividade. Havendo captura, as demais são canceladas e a ficha sai pela borda. Sem captura, só aquela instância para num incidente e as outras seguem; a pessoa repete, conclui com valores, pula (a instância conta como terminada) ou registra como falha. Ganha: segue a borda do conjunto (E18) e o incidente da parte 1 (D14 e D15), e uma falha não derruba 99 trabalhos. Perde: a atividade fica aberta até o incidente ser resolvido.
  - B. Qualquer falha cancela todas, com ou sem borda. Ganha: termina logo. Perde: perde trabalho concluído sem ninguém decidir.
  - C. A falha só marca a instância como terminada, e a atividade segue. Ganha: nunca para. Perde: o erro some da tela.
- **Escolhida:** A (recomendada).
- **Por quê:** É a regra que as partes 1 e 2 já escolheram, aplicada à instância. Hoje a resolução de incidente recusa item, e essa trava sai para a multi-instância.
- **Fonte:** L19988; L20022; `P1/01-mensagens-sinais-erros.md:215`; `P1/01-mensagens-sinais-erros.md:227`; `P1/02-eventos-de-borda.md:264`; `PG/RunActions.java:190`.

#### D15. 08-318: criar todas de uma vez, teto de abertas e máximo de instâncias

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Sem `isSequential`, várias instâncias são geradas para executar em paralelo. Hoje abrem no máximo 10 por vez e a lista tem até 100 itens. Uma gravação da execução é uma transação do DynamoDB, com até 100 ações, e cada etapa aberta usa duas.
- **Opções:**
  - A. Paralelo gera todas de uma vez, até 100 instâncias por atividade. `maxConcurrency` fica como opção da plataforma ("Instâncias ao mesmo tempo", vazio é todas). A projeção do passo sai em lotes. Acima de 100, a entrada da atividade falha com o motivo. Ganha: cumpre o texto dentro do tamanho que as listas já têm. Perde: 100 é um limite que o BPMN não tem.
  - B. O mesmo, com máximo de 1.000. Ganha: mais folga. Perde: as ativações abertas moram no item da execução, de até 400 KB, e 1.000 delas chegam perto disso (estimativa, sem medida); o item teria de ser dividido.
  - C. Manter o teto de 10 abertas. Ganha: nada muda. Perde: não gera todas em paralelo, e 08:08-245 continua parcial.
- **Escolhida:** A (recomendada).
- **Por quê:** O número mora numa constante só e sobe quando houver medida. Os limites do Temporal (2.000 atividades e 2.000 filhas pendentes) ficam longe de 100.
- **Fonte:** L20138; `PG/ConcurrentItems.java:11`; `PG/StepField.java:48`; `ADR/0041-listas-laco-declarado-e-para-cada.md:56`; `RC/domain/model/MigrationBatch.java:27`; `RP/CommandRecords.java:117`; `RP/CommandRecords.java:124`; docs.aws.amazon.com, API_TransactWriteItems ("up to 100 action requests") e docs.temporal.io/workflow-execution/limits, lidas em 24/12/2026.

#### D16. 08-320 e 08:08-123: cardinalidade e coleção juntas, e valor que não serve

- **Questão:** O texto exige uma das duas e não proíbe as duas. Hoje a coleção ausente ou que não se calcula vira zero instâncias, sem aviso.
- **Opções:**
  - A. Aceitar as duas: a cardinalidade diz o número e a coleção dá o item de cada posição, com aviso na publicação; instância sem item fica com `inputDataItem` ausente. Avaliação única, na chegada. Lista vazia, campo em branco ou zero conclui na hora. Número que não é inteiro, negativo ou acima do máximo, e expressão que falha, viram o Error `repetition_input_error`, que a borda captura e que sem captura abre incidente. Ganha: nenhum documento válido pelo XSD é recusado, e o erro deixa de sumir. Perde: o caso com as duas pede uma regra nossa.
  - B. Recusar as duas juntas na publicação. Ganha: regra simples. Perde: recusa o que o XSD aceita.
- **Escolhida:** A (recomendada).
- **Por quê:** "MUST evaluate to an integer" é conferido na avaliação, porque todo número da expressão é decimal. O campo de lista em branco continua valendo lista vazia, como no ADR 0041.
- **Fonte:** L9220; L9224; L9506; L20133; `PG/RunCollections.java:93`; `PG/RunExpressions.java:124`; `ADR/0041-listas-laco-declarado-e-para-cada.md:33`; `P1/01-mensagens-sinais-erros.md:215`.

#### D17. 08-321: que coleções o loopDataInput aceita

- **Questão:** Hoje só o campo de lista de uma etapa anterior, com texto ou número.
- **Opções:**
  - A. Toda expressão que resulte em lista: campo de lista, linhas de um grupo, saída de outra multi-instância, entrada de subprocesso e lista montada com `map` ou `filter`. O item é simples (texto, número, data ou verdadeiro/falso) ou estruturado (uma linha de campos simples), com o tipo declarado no `inputDataItem`. Ganha: a transformação de dados que a 13.2.7 cita sai da própria expressão. Perde: o contrato da tarefa ganha item estruturado.
  - B. Continuar só com caminho de campo de lista. Ganha: nada novo. Perde: 08:08-131 e 08:08-263 ficam parciais.
  - C. Aceitar também JSON livre. Ganha: cobre qualquer estrutura. Perde: nenhum lugar da plataforma confere objeto livre, e a parte 14 é quem decide isso.
- **Escolhida:** A (recomendada).
- **Por quê:** O grupo já é uma lista de linhas nas expressões. Listas na saída de atividade do catálogo e estruturas aninhadas são da parte 14 (pergunta #57); quando existirem, a expressão já as lê.
- **Fonte:** L9227; L9245; L20185; `PG/RunExpressions.java:103`; `PG/OfferedStep.java:102`; `PC/domain/model/DataRules.java:103`; `ADR/0041-listas-laco-declarado-e-para-cada.md:23`.

#### D18. 08-322 e 08-324: a coleção de saída e o outputDataItem

- **Questão:** Hoje a saída é uma lista por campo. O BPMN tem um dado por instância e uma coleção.
- **Opções:**
  - A. Os dois: a lista por campo continua (`etapas.<chave>.<campo>`), e quem declara `outputDataItem` e `loopDataOutput` ganha uma coleção com nome, de itens simples ou estruturados, na posição de cada instância. As duas só aparecem no nível de fora quando a atividade conclui. Ganha: expressão e versão publicada não mudam, e a forma do BPMN existe. Perde: duas formas de ler o mesmo resultado.
  - B. Só a coleção do BPMN. Ganha: uma forma só. Perde: quebra os rascunhos e as expressões do Para cada.
  - C. Só as listas por campo. Ganha: nada novo. Perde: não há `loopDataOutput`.
- **Escolhida:** A (recomendada).
- **Por quê:** A 13.2.7 pede que a coleção não seja lida antes de completa, e é o que o motor já faz. Instância terminada ou sem valor deixa a posição vazia.
- **Fonte:** L9237; L9247; L20190; L20194; `PG/RunCollections.java:113`; `PG/RunCollections.java:78`; `ADR/0041-listas-laco-declarado-e-para-cada.md:35`.

#### D19. 08-330 e 08:08-240: escopo próprio e endereço de cada instância de subprocesso

- **Questão:** O endereço da etapa é o caminho dos ids no desenho, e duas instâncias do mesmo subprocesso teriam as mesmas etapas. O ADR 0041 deixou o subprocesso por item de fora por isso.
- **Opções:**
  - A. O trecho do subprocesso ganha o número da instância (`sub[2]/aprovar`), só na multi-instância de subprocesso embutido. Cada instância tem as próprias entradas, dados, laços e junções; ao concluir, a saída vai para a coleção e o resto é apagado, e as marcas do diagrama vão para o endereço sem número. Ganha: junção, dado e exceção já são por endereço e funcionam sem código próprio; o estado só cresce com as instâncias abertas. Perde: quem lê o endereço precisa tirar o número para achar o bloco.
  - B. O número em todas as atividades, também nas tarefas. Ganha: um formato só. Perde: muda o `step` de contratos que já distinguem o item pela ativação.
  - C. Cada instância como execução filha. Ganha: o motor já tem filhas. Perde: o subprocesso embutido lê os dados do nível de fora, e a simulação deixaria de repetir a execução.
- **Escolhida:** A (recomendada).
- **Por quê:** A lista de elementos com escopo do BPMN inclui o corpo da multi-instância. A F13 da parte 15 cria a instância de escopo sobre esse endereço. No laço padrão não há número: a volta nova substitui a anterior, como já acontece ao reentrar num subprocesso.
- **Fonte:** L13044; L13048; `PG/RunRefs.java:14`; `PG/RunRules.java:84`; `ADR/0041-listas-laco-declarado-e-para-cada.md:44`; `15-processo-raias-instancias.md`, D27.

#### D20. Saídas com nome (Aprovado, Rejeitado e Prazo expirado) numa atividade que repete

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A Aprovação sai por Aprovado ou Rejeitado, e a tarefa com prazo pode sair por Prazo expirado. São saídas da plataforma. Com várias instâncias, cada uma pode dar um parecer diferente, e só uma ficha sai.
- **Opções:**
  - A. Com `loopCharacteristics`, a atividade tem uma saída só. O parecer de cada instância vira dado (`saida` e `parecer`, em lista na multi-instância), e a decisão vem num desvio depois. Ligar a repetição pergunta para onde vai a ligação que sobra. Ganha: igual ao BPMN, em que a atividade não escolhe caminho, e serve ao laço com zero voltas. Perde: a aprovação com repetição pede um desvio a mais.
  - B. Manter as saídas e escolher por uma regra (todos, maioria ou o primeiro). Ganha: a votação sai pronta. Perde: regra que o BPMN não tem, e que a `completionCondition` já escreve.
  - C. Não oferecer repetição na Aprovação. Ganha: nada muda nela. Perde: contraria "em qualquer atividade".
- **Escolhida:** A (recomendada).
- **Por quê:** O WCP-21 pede uma entrada e uma saída, e a conclusão da multi-instância produz uma ficha.
- **Fonte:** L9265; L20143; `PG/NodeTypes.java:149`; `PG/Ports.java:89`; `PG/OfferedStep.java:173`; workflowpatterns.com, WCP-21.

#### D21. Forma no documento e no catálogo

- **Questão:** LoopCharacteristics é uma associação 0..1 de Activity, com duas formas concretas que não coexistem.
- **Opções:**
  - A. Um campo do nó, `loopCharacteristics`, com `type` igual a `standard` ou `multi-instance`, `id`, documentação e os atributos de cada forma. O catálogo o dá a toda atividade pela categoria. Ganha: um objeto com identidade, como no XSD; as duas formas não coexistem por construção; tipo novo herda. Perde: um tipo de campo composto no catálogo.
  - B. Um campo solto por atributo. Ganha: cabe nos tipos de campo de hoje. Perde: mais de dez campos por tipo, e o id não tem onde morar.
  - C. Blocos novos, um por forma. Ganha: o motor separa os casos. Perde: não é característica da atividade: é o que existe hoje.
- **Escolhida:** A (recomendada).
- **Por quê:** O leitor do documento já aceita campo novo pelo enum e ignora o que não conhece. A documentação e as extensões usam o registro comum da D30 da parte 15.
- **Fonte:** L7556; L9487; L9500; `PD/DocumentReader.java:94`; `PD/DocumentValues.java:38`; `PG/NodeTypes.java:294`; `15-processo-raias-instancias.md`, D30.

#### D22. Como as expressões leem os atributos de instância

- **Questão:** Os atributos das Tables 10.27 e 10.30, os itens e as coleções precisam ser lidos, e só existem enquanto a atividade executa. As partes 9 e 15 propõem as raízes `atividades` e `processo`.
- **Opções:**
  - A. Raiz `repeticao`, que existe só nas expressões da própria atividade que repete e nas de dentro do subprocesso dela, com os nomes do BPMN (`repeticao.loopCounter`, `repeticao.numberOfCompletedInstances`, `repeticao.inputDataItem`). De fora, os contadores saem em `atividades.<chave>.<atributo>`, da fatia 9.5, enquanto a atividade executa. Ganha: não colide com chave de campo, e o aninhamento é claro: vale a repetição mais interna. Perde: mais uma raiz.
  - B. Só `atividades.<chave>`. Ganha: nenhuma raiz nova. Perde: não diz de qual instância é o `loopCounter`, e a própria atividade teria de citar a própria chave.
  - C. Variáveis soltas (`loopCounter`). Ganha: texto igual ao do BPMN. Perde: a porta de expressão só tem raízes, e um campo com o mesmo nome confundiria.
- **Escolhida:** A (recomendada).
- **Por quê:** A completionCondition, a condição complexa e os dados do evento leem os atributos e os itens, e o loopCounter é da instância interna. `getActivityInstanceAttribute` é da parte 14 e lê o mesmo dado.
- **Fonte:** L9118; L9140; L9295; L20169; L10645; `PGP/ExpressionEngine.java:25`; `PC/domain/model/ExpressionFinding.java:62`; `09-recursos-e-interacao-humana.md`, D22; `15-processo-raias-instancias.md`, D26.

#### D23. O que acontece com os blocos Laço e Para cada

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Os dois estão no catálogo, em rascunhos e em versões publicadas. Com a característica, o Para cada vira a mesma coisa que uma Etapa com multi-instância.
- **Opções:**
  - A. O Laço fica como está: é o que declara o ciclo por ligação. O Para cada continua válido e passa a rodar no mesmo mecanismo da multi-instância; sai da biblioteca, e o bloco já desenhado ganha "Converter em tarefa com multi-instância". Ganha: rascunho e versão publicada não mudam, e quem desenha vê um jeito só. Perde: um tipo que só existe para o que já foi desenhado.
  - B. Manter o Para cada na biblioteca. Ganha: ninguém estranha. Perde: dois jeitos de fazer o mesmo, e um deles com menos atributos.
  - C. Converter sozinho ao abrir o rascunho. Ganha: some o tipo antigo dos rascunhos. Perde: muda o desenho sem a pessoa pedir.
- **Escolhida:** A (recomendada).
- **Por quê:** Segue a D30 da parte 1 (tipos atuais continuam) e a D04 da parte 8. O ciclo por ligação e a obrigação do bloco Laço são da parte 6.
- **Fonte:** `PG/NodeTypes.java:257`; `PC/domain/model/UndeclaredLoopRule.java:28`; `P1/01-mensagens-sinais-erros.md:367`; `P1/04-eventos-intermediarios.md:157`; `FE/model/conversion.ts:64`; `08-tarefas.md`, D04.

#### D24. Contrato da tarefa e da execução, e a gravação em lotes

- **Questão:** O `item` do `task.dispatched.v1` é só do Para cada, com índice e valor de texto ou número. A API da execução mostra feito e total.
- **Opções:**
  - A. Campo opcional novo, `repetition` (modo, `loopCounter`, número a gerar e o item simples ou estruturado), na tarefa e na ativação, e contadores no andamento da etapa. `item` fica para o Para cada já publicado. O passo que abre ou fecha muitas etapas é projetado em lotes de até 30 fatos, cada um com a própria causa. Ganha: compatível na mesma versão, e a gravação cabe na transação. Perde: dois campos parecidos enquanto houver Para cada publicado.
  - B. Alargar `item`. Ganha: um campo só. Perde: muda o significado de campo publicado, com índice a partir de zero.
  - C. Versão nova do contrato. Ganha: limpo. Perde: duas versões vivas para um campo opcional.
- **Escolhida:** A (recomendada).
- **Por quê:** Campo opcional na mesma versão é compatível. 30 fatos são no máximo 90 ações (o evento, a linha do tempo e, no incidente, o item dele), mais a execução, o recibo e o item da filha; o número é proposta e fica numa constante.
- **Fonte:** `ADR/0031-contratos-entre-linguagens.md:16`; `CT/schemas/task.dispatched.v1.json:484`; `RC/domain/model/Activation.java:60`; `RP/CommandRecords.java:96`; `RP/IncidentItems.java:67`; `RW/adapters/in/engine/InterpreterWorkflow.java:1309`.

#### D25. Número de semântica e marcadores do workflow

- **Questão:** Nenhuma versão publicada pode ter `loopCharacteristics`. O Para cada publicado precisa rodar igual.
- **Opções:**
  - A. Nenhum número novo; cada mudança de comandos leva o próprio `getVersion` (`bpmn-loops`, `bpmn-multi-instance`, `bpmn-projection-batches`), com história de replay, e o Para cada é provado pelas histórias que já existem. Ganha: nada publicado muda. Perde: o número da versão não marca a característica.
  - B. Um número novo. Ganha: fronteira explícita. Perde: número sem comportamento que versão antiga pudesse ter.
- **Escolhida:** A (recomendada).
- **Por quê:** É o critério da D29 da parte 1, da D28 da parte 15 e da D19 da parte 8.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:357`; `PG/Semantics.java:27`; `RW/adapters/in/engine/InterpreterWorkflow.java:1566`; `ADR/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md:43`.

#### D26. Migração de execução parada numa atividade que repete

- **Questão:** A migração aceita uma ficha só, fora de Para cada e de ramo paralelo, e já leva as passagens do Laço.
- **Opções:**
  - A. O laço padrão migra e leva o `loopCounter`; a multi-instância em curso é recusada com motivo próprio, como o Para cada; a já concluída leva os dados. Ganha: o que é seguro hoje continua migrando. Perde: quem está no meio de uma multi-instância espera ela acabar.
  - B. Migrar também a multi-instância, com todas as fichas. Ganha: cobre tudo. Perde: a retomada foi desenhada para uma ficha, e a troca seria do ADR 0049.
- **Escolhida:** A (recomendada).
- **Por quê:** O laço padrão tem uma ficha por vez.
- **Fonte:** `PG/RunResume.java:68`; `PG/ResumeEntry.java:30`; `RC/domain/model/RunMigrationAnalyzer.java:247`; `ADR/0049-migracao-de-execucoes-entre-versoes.md:23`.

#### D27. O que desfazer numa atividade que repete, até a parte 13

- **Questão:** O texto "O que desfazer" abre uma tarefa por etapa concluída quando a execução é cancelada. A especificação só compensa a multi-instância que concluiu inteira com sucesso.
- **Opções:**
  - A. No laço, cada volta concluída entra na lista, como no Laço de hoje. Na multi-instância, as instâncias entram juntas quando a atividade conclui sem instância terminada. Ganha: a regra da 13.2.7 vale desde já. Perde: a execução cancelada no meio não oferece desfazer as instâncias já concluídas.
  - B. Cada instância entra ao concluir. Ganha: tudo o que foi feito pode ser desfeito. Perde: contraria a 13.2.7, e a parte 13 teria de mudar o que já foi publicado.
- **Escolhida:** A (recomendada).
- **Por quê:** O requisito é o 08:08-268, da parte 13, e o comportamento daqui não pode contrariá-lo.
- **Fonte:** L20198; `RW/adapters/in/engine/InterpreterWorkflow.java:1231`; `ADR/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md:39`.

#### D28. Data Input, Data Output e Data Object que as referências apontam

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** `loopDataInputRef` e `loopDataOutputRef` apontam um dado do ioSpecification (tarefa) ou um Data Object de coleção (subprocesso). Os dois são da parte 14, que no plano vem depois desta.
- **Opções:**
  - A. Esta parte declara os dados dentro da característica: `loopDataInput` (nome e expressão de origem), `inputDataItem`, `outputDataItem` e `loopDataOutput`. Quando a parte 14 criar ioSpecification e Data Object, o campo passa a aceitar a referência, e os requisitos que a pedem fecham na 10.12. Ganha: a multi-instância funciona agora, e o modelo de dados continua sendo um só. Perde: a issue #165 não fecha antes da parte 14.
  - B. Criar ioSpecification e Data Object aqui. Ganha: a parte 10 fecha antes. Perde: a parte 14, de 314 requisitos, herda um modelo decidido sem os requisitos dela.
- **Escolhida:** A (recomendada).
- **Por quê:** É a mesma saída da D13 da parte 8. No XSD, o `inputDataItem` e o `outputDataItem` já são DataInput e DataOutput próprios da característica, e não referências.
- **Fonte:** L9230; L9232; L9512; L9513; L10001; `PLAN/13-catalogo-de-nos-bpmn.md:64`; `08-tarefas.md`, D13.

#### D29. Requisitos que só fecham com outra parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Parte da lista pede ioSpecification, Data Object, ciclo por ligação, `isExecutable` e os tipos de atividade das partes 8, 11 e 12.
- **Opções:**
  - A. Ficam na parte 10; o mecanismo é construído nas fatias 10.1 a 10.11, e a 10.12 marca "atendido" quando a outra parte entregar. Ganha: a lista confirmada não muda. Perde: a issue #165 não fecha sozinha.
  - B. Mover os requisitos para as partes donas. Ganha: cada parte fecha inteira. Perde: mudam as listas e as contagens confirmadas.
- **Escolhida:** A (recomendada).
- **Por quê:** Mover requisito é mudança de escopo, que é do mantenedor. É a mesma saída da D33 da parte 1, da E27 da parte 2 e da D14 da parte 8.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:396`; `P1/02-eventos-de-borda.md:346`; `08-tarefas.md`, D14; `PLAN/13-catalogo-de-nos-bpmn.md:60`.

#### D30. Ordem em relação à trilha de eventos e às outras partes desta sessão

- **Questão:** A maior parte das fatias muda o catálogo, o editor e os OpenAPI, que o primeiro pacote da parte 1 também muda.
- **Opções:**
  - A. A 10.1 e a 10.2 começam já, porque não tocam a lista de arquivos dele. A 10.3 em diante espera a F1 (#179) na `main`. A 10.8 espera sinais e bordas (#181, #189, #192 e #193), e a 10.10 espera a B3 (#191). Ganha: nenhum conflito no catálogo, e o que não depende anda. Perde: a maior parte espera a F1.
  - B. Fazer a 10.3 em paralelo e resolver no rebase. Ganha: adianta o laço. Perde: conflito certo em NodeTypes, NodeField, RunCompiler, nas duas cópias do node-types.json e no editor.
- **Escolhida:** A (recomendada).
- **Por quê:** A regra de orquestração pede lista exclusiva por frente. A 10.1 muda a porta de expressão, que a F2 da parte 15 e a 9.5 também mudam: uma depois da outra, na mesma sessão.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:598`; `PGP/ExpressionEngine.java:25`; `15-processo-raias-instancias.md`, F2; `09-recursos-e-interacao-humana.md`, 9.5; rule `agent-orchestration`.

#### D31. Estimativa da parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A parte está registrada com 13 pontos, e as fatias somam 107.
- **Opções:**
  - A. Registrar a soma das fatias e rever o total da entrega. Ganha: tamanho medido. Perde: muda o total.
  - B. Comprimir as fatias para 13. Ganha: o total não muda. Perde: número sem base.
- **Escolhida:** A (recomendada).
- **Por quê:** São 115 requisitos, 106 a implementar, em até oito camadas, com endereço de etapa novo e eventos lançados pela atividade.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:60`.

#### D32. Onde ficam as telas

- **Questão:** A característica se edita no bloco, e a execução precisa mostrar cada instância.
- **Opções:**
  - A. Tudo em telas que já existem: seção "Repetição" nas propriedades do bloco, diagrama e painel da execução, caixa de tarefas, simulação e intervenções. Ganha: sem rota, menu nem permissão nova. Perde: o painel de propriedades fica mais longo.
  - B. Diálogo próprio para a multi-instância. Ganha: mais espaço. Perde: separa a repetição da atividade que ela governa.
- **Escolhida:** A (recomendada).
- **Por quê:** Origem dos itens e máximo de passagens já são campos do bloco. O comportamento complexo, que é uma lista de definições, abre num diálogo a partir da seção.
- **Fonte:** `FE/properties/for-each-fields.tsx:89`; `FE/properties/max-passes-field.tsx:37`; `NAV/nav.ts:94`; `P1/01-mensagens-sinais-erros.md:376`.

#### D33. O que da repetição vira fato na linha do tempo

- **Questão:** Os efeitos de laço e de problema que o interpretador emite só aparecem na simulação. Na execução de verdade o worker descarta todo efeito que não traduz: `RW/adapters/in/engine/InterpreterWorkflow.java:1477` (`default -> List.of();`). A D06 e a D11 prometem o motivo e o `stoppedAtMaximum` na linha do tempo, e cada fato custa duas ações da transação (D24).
- **Opções:**
  - A. Três fatos por atividade que repete: o começo, o fim (criadas, concluídas, terminadas e como acabou) e o problema (a expressão que não se calculou, uma vez por expressão, com o total no fim). O número da volta ou da instância entra nos fatos que já existem. Ganha: a linha do tempo conta a repetição inteira, e 100 instâncias continuam com um fato de abertura cada. Perde: a volta de um subprocesso não tem fato próprio; ela aparece pelo número nos fatos das etapas de dentro.
  - B. Um fato por volta e por instância, além dos de hoje. Ganha: cada volta tem registro próprio. Perde: dobra a gravação e a linha do tempo, que a tela lê de 20 em 20.
  - C. Só os contadores no estado da execução. Ganha: nenhum fato novo. Perde: acabada a repetição, ninguém sabe por que ela parou, contra a D06 e a D11.
- **Escolhida:** A (recomendada).
- **Por quê:** O fato é o registro durável que o guia pede. Além disso, a projeção sem fato não é gravada, nem com o estado das etapas: a repetição que acaba com zero instâncias não deixaria rastro próprio.
- **Fonte:** `PG/RunSettle.java:121` (`flow.addEffect(new RunEffect.LoopPassed(place.ref(), step.name(), pass,`); `RC/application/service/RunWrites.java:37` (`if (change.isEmpty()) {`); `RP/CommandRecords.java:118` (`actions.add(TransactionActions.putIfAbsent(table,`); `apps/backend/run/README.md:16` (`Página de 20 registros da linha do tempo`); `GUIA/observabilidade-de-recurso-novo.md:224` (`O fato já é o registro durável`).

#### D34. A medida de negócio da repetição

- **Questão:** Nenhuma medida diz quantas repetições acabam no teto, quantas instâncias são canceladas nem o tamanho delas. O `MetricLines` só tem a dimensão do serviço: `OB/MetricLines.java:120` (`dimensions.addArray().add(SERVICE);`).
- **Opções:**
  - A. Uma linha por repetição encerrada, `RepetitionInstances`: o valor é o número de voltas ou instâncias criadas, e `mode`, `ending`, `completed` e `terminated` são propriedades. Ela sai na gravação do fato do fim, como a `RunTransitions` sai no encerramento. Ganha: uma linha responde quantas, de que tamanho e como acabaram; a lib só ganha uma constante. Perde: o modo e o fim não viram dimensão na CloudWatch, e a execução cancelada no meio não grava o fim nem é contada.
  - B. A mesma, mais a duração do conjunto (`RepetitionDuration`). Ganha: o tempo sai pronto. Perde: o começo teria de morar no estado da execução, e os dois instantes já estão nos fatos.
  - C. Nenhuma medida. Ganha: nada a escrever. Perde: o fato mora em cada execução, e ninguém vê o conjunto.
- **Escolhida:** A (recomendada).
- **Por quê:** É o padrão do vizinho mais próximo: medida contada na gravação do fato que fecha o intervalo, com a causa como propriedade.
- **Fonte:** `RP/DynamoRuns.java:158` (`metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),`); `RP/DynamoRuns.java:147` (`.invoke(() -> measureTransitions(change, stored));`); `RPT/DynamoRunsMetricTest.java:36` (`void countsTheRevisionsOfTheRunWhenItCloses() throws Exception {`).

#### D35. Painel e alerta das medidas de negócio

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder. A pergunta é a mesma nas outras partes da entrega: uma resposta serve a todas.

- **Questão:** A rule `observability-delivery` pede o painel ou o alerta no planejamento do recurso. Os ADRs 0011 e 0014 seguram alarmes e dashboards até haver serviço em produção, e o guia de desempenho repete isso. O ADR 0051 libera só a pilha local. Hoje nenhum dashboard lê medida de negócio.
- **Opções:**
  - A. Um dashboard só na pilha local, **Processos**, que lê do Loki as linhas das medidas e os avisos do `run-worker`, sem alarme. Ganha: quem opera vê a repetição com a ferramenta que já existe. Perde: guarda 24 h, as consultas ainda não foram executadas, e o ADR 0051 pede revisão, porque a lista de painéis dele não tem este.
  - B. Dashboard e alarme já. Ganha: alguém é avisado. Perde: contraria os ADRs 0011, 0014 e 0051, que teriam de ser revistos, e não há a quem avisar no ambiente local.
  - C. Nenhum dos dois: só as consultas escritas no guia. Ganha: nada a manter. Perde: cada conferência é uma busca à mão.
- **Escolhida:** A (recomendada).
- **Por quê:** Usa a exceção que o ADR 0051 já abriu para a pilha local e não cria alarme. É o mesmo dashboard da parte 8 (D22 dela): o arquivo nasce na primeira fatia que entrar, de qualquer parte, e as outras acrescentam quadros.
- **Fonte:** `ADR/0011-estrutura-profissional-do-terraform.md:37` (`| Serviço em produção   | Alarmes e observabilidade`); `ADR/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md:27` (`alarmes, dashboards, WAF, CloudFront e deletion protection seguem esperando os gatilhos de lá`); `ADR/0051-pilha-local-de-observabilidade.md:12` (`Alarmes, retenção longa e AWS real seguem no gatilho do ADR 0011`); `ADR/0051-pilha-local-de-observabilidade.md:19` (`serviços, um serviço em detalhe e a pilha, em JSON no módulo`); `08-tarefas.md`, D22; `GUIA/desempenho-e-recursos.md:153` (`Painéis e alarmes esperam o gatilho do`).

#### D36. Como chegar do `requestId` à linha do workflow

- **Questão:** As linhas do workflow têm só `run={}` no texto. A busca pelo `requestId` para no início do workflow.
- **Opções:**
  - A. As linhas novas levam `run={}` e `operação={}`, com o `correlationId` que a entrada do workflow já traz. Ganha: a busca pelo `requestId` acha também essas linhas, e as da execução filha, que recebe o mesmo valor. Perde: as linhas antigas continuam sem ele.
  - B. Um propagador de contexto do SDK do Temporal, que põe as chaves em toda linha. Ganha: vale para as antigas. Perde: muda o cabeçalho do histórico, pede prova de replay e é da base, e não desta parte.
  - C. Só `run={}`, como os vizinhos. Ganha: nada muda. Perde: quem parte do pedido precisa achar a execução antes.
- **Escolhida:** A (recomendada).
- **Por quê:** O valor já está na mão, e a linha continua no formato dos vizinhos.
- **Fonte:** `RW/adapters/in/engine/InterpreterWorkflow.java:1536` (`childRunId + CHILD_STARTED, input.correlationId(),`); `RW/adapters/in/engine/InterpreterWorkflow.java:1366` (`log.warn("Resposta de marco sem espera; o processo não muda run={}"`); `GUIA/observabilidade-de-recurso-novo.md:532` (``A busca pelo `requestId` para no início do workflow``).

#### D37. As lacunas da base que esta parte herda

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder. A pergunta é a mesma nas outras partes da entrega.

- **Questão:** Sete lacunas da base aparecem nos recursos desta parte: o comando interno sem esquema sai no trace como `publish unknown` e `process unknown` (10.11); a linha do cliente do Temporal sai sem as chaves de correlação (10.11); o motivo da recusa de um `409` não está em log (10.11); o `process` não põe o `workspaceId` no log (publicação e simulação); o valor inicial que não se calcula fica em branco, sem registro (10.1); a gravação que perde a disputa repete até três vezes sem registro (lotes da 10.2 e pedido da 10.11); e o worker descarta os avisos que o interpretador já emite hoje: o "Limite atingido" do bloco Laço, que continua existindo (D23), e a entrada ou saída de subprocesso que não se calcula (10.6).
- **Opções:**
  - A. Uma issue só para a base, antes da 10.3. Ganha: as partes não mexem nos mesmos arquivos, e o conserto vale para tudo o que já existe. Perde: uma issue a mais antes da fatia.
  - B. Cada fatia conserta o que toca. Ganha: nada espera. Perde: conserto repetido e conflito entre as partes.
  - C. Aceitar as lacunas. Ganha: nada a fazer. Perde: contraria a rule `observability-delivery`.
- **Escolhida:** A (recomendada).
- **Por quê:** As lacunas estão em libs e adaptadores que todas as partes usam. As fatias daqui não dependem da issue: o que elas escrevem já nasce certo (as chaves reabertas na linha nova, o motivo no fato).
- **Fonte:** `PG/RunRules.java:226` (`flow.addEffect(new RunEffect.NodeProblem(place.ref(), place.step().name(),`); `OB/MessageSpan.java:75` (`return ContractSchemas.exists(type) ? type : UNKNOWN_TYPE;`); `RW/adapters/out/engine/TemporalExecutionEngine.java:410` (`LOG.infof("Workflow encerrado; o pedido não muda nada run=%s",`); `apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` (`erro esperado, sem log`); `PG/RunOpenSteps.java:110` (`expressão, o que não pôde ser calculado e o valor que não serve ao tipo`); `GUIA/observabilidade-de-recurso-novo.md:530` (`` Só o `board`, o `run` e o `task` têm o `RequestCapture` ``); `RC/application/service/RunWrites.java:31` (`.retry().atMost(ATTEMPTS - 1L);`).

#### D38. O peso da observabilidade na estimativa

- **Questão:** O item de observabilidade acrescenta trabalho a dez das doze fatias. As estimativas usam os degraus 1, 2, 3, 5, 8, 13 e 21.
- **Opções:**
  - A. Mostrar na conta o que ela soma e ficar no degrau mais próximo. Ganha: a escala continua a mesma, e o número está à vista. Perde: 13 pontos medidos ficam dentro do arredondamento (120 na conta, 107 na escala).
  - B. Subir cada fatia para o degrau seguinte. Ganha: folga. Perde: a parte passaria a 165 pontos, muito acima do que a conta mede.
  - C. Uma fatia própria de observabilidade. Ganha: conta separada. Perde: a rule `observability-delivery` proíbe deixá-la para outra fatia.
- **Escolhida:** A (recomendada).
- **Por quê:** Nenhuma conta passa do meio do caminho até o degrau seguinte: 5 mais 1 é 6; 8 mais 1 ou 2 é 9 ou 10; 13 mais 1 ou 3 é 14 ou 16.
- **Fonte:** as linhas "Estimativa" da seção 5; rule `github-tracking` (o Project usa a escala Fibonacci estendida); D31.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta                                                                                 | Resposta                                                                                                                                                                              |
| ---------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| tarefas-lacos-recursos#27: testBefore verdadeiro lendo a saída da atividade              | D10                                                                                                                                                                                   |
| tarefas-lacos-recursos#42: responsável e prazo por instância                             | D13; a expressão de responsável é da fatia 9.5 da parte 9                                                                                                                             |
| tarefas-lacos-recursos#43: erro numa instância de Service Task                           | D14                                                                                                                                                                                   |
| 08-316: loopMaximum conta iterações? por onde a ficha sai?                               | D11                                                                                                                                                                                   |
| 08-318: criar todas de uma vez ou com teto?                                              | D15                                                                                                                                                                                   |
| 08-320: cardinalidade e coleção juntas; quando avaliar                                   | D16                                                                                                                                                                                   |
| 08-321: que coleções o loopDataInputRef aceita                                           | D17                                                                                                                                                                                   |
| 08-322: a coleção de saída e quando fica visível                                         | D18                                                                                                                                                                                   |
| 08-324: outputDataItem é um dado nomeado? estruturado?                                   | D18                                                                                                                                                                                   |
| 08-330: cada instância de subprocesso tem escopo próprio?                                | D19: tem                                                                                                                                                                              |
| 08-290 (parte 12): cada item de uma CallActivity cria uma instância do processo chamado? | cria: a execução filha já nasce da ativação (`RC/domain/model/RunId.java:16`), e cada instância tem a sua; provado na 10.6 com o subprocesso que chama uma versão, e a parte 12 herda |
| 10-462 (parte 2): a borda vale para o conjunto ou por instância?                         | para o conjunto: parte 2, E18 (`P1/02-eventos-de-borda.md:264`); a borda que não interrompe segue a mesma regra e pode disparar a cada evento lançado (10.8)                          |
| 07-262 (parte 8): startQuantity com laço ou multi-instância                              | as fichas de StartQuantity ativam a atividade de fora uma vez, e as instâncias não consomem ficha; o atributo é da parte 6, e o caso entra na 10.12                                   |
| tarefas-lacos-recursos#57 (parte 14): que estruturas uma coleção suporta?                | D17 fecha listas de itens simples e de linhas; estrutura aninhada e lista na saída do catálogo ficam com a parte 14                                                                   |
| gateways-fluxos#51 (parte 6): elemento obrigatório para ciclos por ligação?              | parte 6; D23 mantém o bloco Laço, e 01:01-664 fecha na 10.12 com a decisão de lá                                                                                                      |

## 4. Desenho

Modelos seguidos: o interpretador puro (ADR 0039), a repetição no estado puro e não em primitivas do Temporal (ADR 0041), a porta de expressão (ADR 0019), o número de semântica e os marcadores (ADR 0043), a consulta e a operação entre serviços (ADR 0024) e a arquitetura hexagonal de `apps/backend` (skill `skill-architecture-patterns` e rule `services-java`).

### 4.1 Documento e grafo

A característica mora no dado do nó. As definições de evento são as da parte 1.

```json
{
  "id": "parecer",
  "type": "human-task",
  "data": {
    "label": "Avaliar sócio",
    "key": "parecer",
    "loopCharacteristics": {
      "id": "lc-1",
      "type": "multi-instance",
      "documentation": "Um parecer por sócio",
      "isSequential": false,
      "maxConcurrency": 10,
      "loopDataInput": {
        "id": "ldi-1",
        "name": "socios",
        "expression": "etapas.cadastro.socios"
      },
      "inputDataItem": { "id": "idi-1", "name": "socio" },
      "outputDataItem": {
        "id": "odi-1",
        "name": "nota",
        "expression": "etapas.parecer.nota"
      },
      "loopDataOutput": { "id": "ldo-1", "name": "notas" },
      "completionCondition": {
        "expression": "repeticao.numberOfCompletedInstances >= 3.0"
      },
      "behavior": "Complex",
      "complexBehaviorDefinitions": [
        {
          "id": "cbd-1",
          "condition": {
            "expression": "repeticao.numberOfCompletedInstances == 2.0"
          },
          "endsActivity": false,
          "event": {
            "id": "ite-1",
            "eventDefinitionRefs": ["ed-metade"],
            "inputMappings": []
          }
        }
      ]
    }
  }
}
```

```json
{
  "loopCharacteristics": {
    "id": "lc-2",
    "type": "standard",
    "testBefore": false,
    "loopMaximum": 5,
    "loopCondition": { "expression": "etapas.revisao.saida == \"Rejeitado\"" }
  }
}
```

Os valores são ilustrativos.

- `loopCondition` e `loopCardinality` têm `expression` (executada) ou `description` (só documentada, D01). `loopCardinality` fica ao lado de `loopDataInput`; `noneBehaviorEventRef` e `oneBehaviorEventRef` apontam definições da parte 1; `allowsNewInstances` é a opção da D08.
- Um campo novo do catálogo, `LOOP_CHARACTERISTICS`, com tipo de valor próprio. O leitor já percorre o enum (`PD/DocumentReader.java:94`), e o valor é lido em `DocumentValues`, como os outros campos compostos (`PD/DocumentValues.java:38`).
- `CanonicalGraph` só escreve o campo quando ele existe. O hash das versões publicadas não muda; um teste fixa o hash de um documento de referência, como na F1 da parte 1.
- `id`, documentação e extensões valem para a característica e para cada ComplexBehaviorDefinition, com o registro comum da D30 da parte 15.

### 4.2 Catálogo de nós

| Tipo                                                                                                                            | Passa a ter                                                                                          |
| ------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| toda atividade (`task`, `human-task`, `approval`, `automated-task`, `send-message`, `subprocess` e as das partes 1, 8, 11 e 12) | `loopCharacteristics`, dado pela categoria (`PG/NodeTypes.java:294`), como a parte 2 faz com a borda |
| `for-each`                                                                                                                      | nada; vira a multi-instância com teto na compilação e sai da biblioteca (D23)                        |
| `loop`                                                                                                                          | nada: declara o ciclo por ligação                                                                    |

Com a característica, a atividade tem uma saída só (D20): `Ports` troca os pareceres e o prazo expirado por `out` (`PG/Ports.java:38`). A versão do catálogo é o próximo número livre depois do 6 da parte 1 (hoje `PG/NodeTypes.java:75`).

### 4.3 Validação e publicação (`process`)

`RepetitionRules`, ao lado das regras de `PC/domain/model` e composta pelo `GraphValidator`, com texto em PT-BR:

- laço: condição ou teto (D12); teto inteiro e positivo; aviso no laço sem teto e na pré-condição que lê a própria saída (D10);
- multi-instância: cardinalidade ou coleção (D16); expressão que resulte em lista; tipo do item igual ao da coleção, na entrada e na saída; nomes únicos;
- condição de conclusão, comportamento e definições: expressão que compila e lê só `etapas`, `entrada`, a própria atividade e `repeticao`; `noneBehaviorEventRef` só em None e `oneBehaviorEventRef` só em One; em Complex, ao menos uma definição;
- borda que captura o que a atividade lança, com a mesma definição ou com o sinal padrão (D02);
- `repeticao` fora de atividade que repete é erro, no lugar da mensagem genérica de raiz desconhecida (`PC/domain/model/ExpressionFinding.java:62`).

A simulação usa o mesmo interpretador, e as respostas dela ganham o número da instância, os contadores e os eventos lançados.

### 4.4 Interpretador puro

- **Um mecanismo**: `RunRepetition` guarda, pelo endereço da atividade, a forma, o número a gerar, as fichas abertas com o `loopCounter`, os resultados e os três contadores. O Para cada compila para a multi-instância com teto, e as histórias dele provam que nada muda. A coleção de hoje (`PG/RunCollection.java:20`) vira parte desse estado.
- **Chegada**: marco uma vez; depois a repetição decide. O laço pré-testado avalia a condição com `loopCounter` 0; a multi-instância avalia o número uma vez. Zero voltas ou zero instâncias conclui na hora.
- **Cada volta ou instância** é uma ativação nova da atividade interna, com ficha própria (`PG/RunFlow.java:155`): tarefa, atividade, filha ou subprocesso. Responsável, prazo, entrada da atividade e valor inicial são calculados no escopo dela.
- **Conclusão da instância**, na ordem da D06: saída na coleção, contadores, eventos, condição de conclusão, próxima instância ou fim.
- **Fim**: grava as listas por campo e a coleção nomeada de uma vez, e sai uma ficha (D07). Só então o nível de fora lê a saída. No laço padrão não há coleção: os dados da etapa são os da última volta.
- **Terminada**: cancelada pela condição, pela borda ou por definição que encerra, vencida (D13) ou pulada (D14). Deixa a posição vazia na coleção.
- **Endereço** (D19): `RunRefs` ganha o trecho com número; `RunPlace.locate` o tira para achar a etapa no plano; dados, laços internos e junções continuam por endereço (`PG/RunJoins.java:92`). Concluída a instância, `forgetWithin` apaga o que ficou nela, como ao reentrar num subprocesso (`PG/RunFlow.java:90`).
- **Eventos**: o ImplicitThrowEvent não é um nó. O interpretador emite o lançamento da parte 1 com os atributos de execução como dados, e procura captura primeiro na borda da própria atividade. O sinal padrão para ali (D02); o de definição referenciada segue a regra dela (erro e escalação sobem; sinal vai aos inscritos; mensagem sai pela outbox).
- **Laço sem teto** (D12): ao fim de uma volta, se o avanço já passou da metade do limite de passos (`PG/RunSettle.java:17`), o interpretador para e pede para continuar; o workflow e a simulação aplicam o pedido.
- Nada de relógio nem de identificador aleatório na lib (ADR 0039).

### 4.5 Worker

- Cada abertura vira um despacho, como hoje: tarefa, atividade do catálogo com a entrada da instância, prazo ou filha. O fim da atividade cuja etapa já saiu continua sem efeito (`RW/adapters/in/engine/InterpreterWorkflow.java:1634`).
- **Lotes** (D24): `projectEffects` corta o passo em projeções de até 30 fatos, com causas derivadas da causa do passo. Repetir o passo produz as mesmas causas, e a gravação já é idempotente por recibo.
- **Cancelar as restantes**: a tarefa sai como retirada; a atividade em andamento tem o cancelamento pedido e fica registrado que o efeito pode ter ocorrido (D23 da parte 1 e E17 da parte 2); a filha segue a política do bloco (`RW/adapters/in/engine/InterpreterWorkflow.java:1823`).
- **Pausa**: as instâncias que o passo abriria ficam no portão, como qualquer etapa.
- Marcadores próprios (D25), com histórias de replay. O workflow não abre span (rule do `run`, ADR 0056).

### 4.6 Serviços e donos

| Serviço                          | É dono de                                                              | Mudança                                                                                                                              | Portas e adaptadores                      |
| -------------------------------- | ---------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------- |
| `process`                        | definição, validação, simulação e catálogo                             | `RepetitionRules`, raiz de expressão, respostas da simulação                                                                         | porta `ExpressionEngine`, com a raiz nova |
| `run`                            | estado da repetição, contadores, incidentes e pedido de nova instância | instância na ativação e no incidente, contadores no andamento, rota da 10.11, lotes                                                  | `ExecutionEngine`; outbox                 |
| `task`                           | a tarefa de cada instância                                             | campo `repetition`; tipo `repetition-decision` (10.9)                                                                                | sem porta nova                            |
| `activity-worker`                | conectores                                                             | nada: cada instância é uma atividade com chave de efeito própria (`ADR/0044-atividades-automaticas-e-conectores-no-worker-go.md:19`) |                                           |
| `backoffice-bff`                 | nada                                                                   | repassa os campos novos e a rota da 10.11                                                                                            | sem regra de negócio                      |
| `board`, `access`, `integration` | nada                                                                   | nada                                                                                                                                 |                                           |

Rota nova, na 10.11, no modelo de `RA/adapters/in/rest/RunSignalsResource.java:39`:

| Rota                                                                               | Serviço | Permissão                                                           |
| ---------------------------------------------------------------------------------- | ------- | ------------------------------------------------------------------- |
| `POST /v1/workspaces/{workspaceId}/runs/{runId}/instances` (etapa e item opcional) | `run`   | `executions:manage`, `Idempotency-Key`, resposta `202` com o recibo |

Nenhuma operação síncrona nova entre serviços: a API grava o pedido e manda um comando interno ao worker (ADR 0024 e ADR 0040).

### 4.7 Contratos e infraestrutura

- `CT/schemas/task.dispatched.v1.json`: campo opcional `repetition` (`mode`, `loopCounter`, `instancesToGenerate`, `item`), compatível na mesma versão (`ADR/0031-contratos-entre-linguagens.md:16`). `item` (`CT/schemas/task.dispatched.v1.json:484`) continua só no Para cada. O valor `repetition-decision` em `nodeKind` é enum novo: produtor e consumidor sobem juntos.
- `CT/schemas/task.withdrawn.v1.json`: motivo novo `completion_condition`, na 10.7 (seção 4.11). Também é valor novo de lista fechada: o `task` e o esquema sobem antes do worker.
- OpenAPI: `process` (catálogo, problemas, simulação), `run` (instância na ativação, contadores no andamento de `apps/backend/run/openapi/openapi.yaml:535`, rota da 10.11) e `task` (campo `repetition`).
- Infraestrutura: nenhuma tabela, fila ou parâmetro SSM novo. Na 10.11, uma linha em `message_destinations`, ao lado da do sinal (`TF/main.tf:251`), que é do Terraform.

### 4.8 Semântica e versões publicadas

- Nenhum número novo (D25). Uma versão publicada antes não tem `loopCharacteristics`, e o documento dela é imutável.
- Laço e Para cada continuam no catálogo e executam igual; `loops.json` e `for-each.json`, em `apps/backend/run/worker/src/test/resources/histories/`, seguem passando sem alteração.
- A execução em andamento é protegida pelos marcadores: o corte em lotes muda comandos também do Para cada publicado, e só vale em histórico novo.

### 4.9 ADRs

- **ADR novo**, no próximo número livre: repetição de atividades (forma no documento, um mecanismo, contadores, endereço por instância, eventos lançados, limites, lotes e o que é extensão da plataforma).
- Revisão no PR da fatia que muda o que dizem: 0041 (Para cada sobre a multi-instância, teto, item estruturado e o subprocesso por item, que deixa de ser alternativa recusada), 0019 (raiz `repeticao`), 0031 (campo novo da tarefa), 0040 (comando da 10.11), 0043 (incidente e prazo por instância, desfazer), 0044 (atividades em paralelo na mesma etapa), 0049 (laço padrão migra) e 0016 (marcadores da atividade).

### 4.10 Telas

| Tela                                                                                                                                      | Rota e menu                                  | Permissão                                                                        | Carregando                    | Vazio                                                                          | Erro                                            |
| ----------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------- | -------------------------------------------------------------------------------- | ----------------------------- | ------------------------------------------------------------------------------ | ----------------------------------------------- |
| Propriedades do bloco, seção "Repetição": nenhuma, laço ou multi-instância, com os campos de cada uma                                     | `/processos` (`NAV/nav.ts:94`)               | `processes:read`; `processes:update` para editar (`FE/process-permissions.ts:4`) | junto da abertura do processo | "Esta atividade executa uma vez"; sem coleção anterior, explica como criar uma | problema da validação no campo, como nos outros |
| Diálogo do comportamento: definições, condição e evento de cada uma                                                                       | a mesma                                      | a mesma                                                                          | sem pedido                    | "Nenhum evento configurado", com a ação de criar                               | problema na linha da definição                  |
| Canvas, biblioteca e legenda: marcador na base, um por modo; conversão do Para cada                                                       | a mesma                                      | a mesma                                                                          | o do canvas                   | não se aplica                                                                  | marca de problema no bloco                      |
| Simulação: número da instância, item, contadores e eventos lançados                                                                       | a mesma                                      | `processes:read`                                                                 | o da simulação                | sem instância, diz que a atividade concluiu na hora                            | motivo do `process`                             |
| Execução: volta atual, instâncias criadas, ativas, concluídas e terminadas, seletor de instância no subprocesso e "Acrescentar instância" | `/processos/execucao` (`NAV/nav.ts:100`)     | `executions:read`; `executions:manage` para acrescentar                          | o da tela atual               | "Nenhuma instância em curso"                                                   | recusa do `run` com o texto do código           |
| Caixa: "Volta 2" ou "Instância 3 de 10" e o item; pergunta da repetição documentada                                                       | `/processos/tarefas` (`NAV/nav.ts:106`)      | `tasks:read`; `tasks:complete` para responder                                    | o da caixa                    | o da caixa                                                                     | recusa do `task` com o texto do código          |
| Intervenções: a instância e o item do incidente                                                                                           | `/processos/intervencoes` (`NAV/nav.ts:112`) | `executions:read`; `executions:manage` para resolver                             | o da tela atual               | o da tela atual                                                                | o da tela atual                                 |

Todo campo tem rótulo acessível e texto em PT-BR. O marcador é decorativo, e o modo da repetição entra no nome do bloco para o leitor de tela. O e2e simula o BFF no navegador, conferido contra o OpenAPI do serviço dono.

### 4.11 Observabilidade

A régua é o [guia da observabilidade de recurso novo](../../../docs/guides/observabilidade-de-recurso-novo.md), e a obrigação vem da rule `observability-delivery`. O ADR novo da 4.9 registra também os fatos e a medida. Três regras da base valem para tudo aqui:

- o núcleo não loga: devolve o que decidiu, e o adaptador registra;
- o workflow não abre span: `apps/backend/run/AGENTS.md:7` (`o workflow não abre span e nada novo nele pode abrir um`);
- o fato gravado já é o registro durável: nenhuma linha de log repete que ele foi gravado.

#### Fatos da execução (`run`)

**A base registra sozinha**, para todo fato: a linha do tempo, a outbox com a correlação e o `traceparent`, e o registro de mudanças que atualiza a tela, na mesma transação: `RP/CommandRecords.java:119` (`OutboxItem.of(workspace, facts.get(position),`) e `RP/CommandRecords.java:126` (`TimelineItem.of(workspace, written.run(), facts.get(position),`).

**A parte escreve** (D33):

| Fato                                                     | Leva                                                                                                                                                                                                                              | Quando                                                                                                                                          | Fatia                                                                        |
| -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| `run.repetition-started.v1`                              | `step`, `stepName`, `mode` (`standard`, `sequential` ou `parallel`), `instancesToGenerate` ou `loopMaximum`                                                                                                                       | a ficha chega, também com zero voltas ou instâncias                                                                                             | 10.3 e 10.4                                                                  |
| `run.repetition-ended.v1`                                | `step`, `stepName`, `mode`, `created`, `completed`, `terminated`, `ending` e `problems`                                                                                                                                           | a repetição acaba                                                                                                                               | 10.3 e 10.4; `terminated`, na 10.7; `eventsThrown` e `eventsCaught`, na 10.8 |
| `run.repetition-problem.v1`                              | `step`, `stepName`, `expression` (qual delas) e `message`                                                                                                                                                                         | uma expressão não se calcula e a atividade não para: a saída da instância, a condição de conclusão ou a de uma definição; uma vez por expressão | 10.5, 10.7 e 10.8                                                            |
| campo `repetition` nos fatos que já existem              | `mode`, `loopCounter` e `instancesToGenerate`, em `task.dispatched.v1`, `run.activity-started.v1`, `run.child-started.v1`, `run.timer-started.v1`, `run.signal-wait-started.v1`, `run.step-decided.v1` e `run.incident-opened.v1` | a etapa repete, ou está dentro de um subprocesso que repete (vale a repetição mais interna, como na D22)                                        | 10.3, 10.4 e 10.6                                                            |
| `run.instance-requested.v1` e `run.instance-rejected.v1` | a etapa, quem pediu, o item, se veio, e, na recusa, o motivo                                                                                                                                                                      | uma pessoa pede mais uma instância                                                                                                              | 10.11                                                                        |

- `ending` é um destes: `condition_false` (a condição do laço deu falso), `maximum` (o `stoppedAtMaximum` da D11), `all_instances`, `completion_condition`, `behavior_definition` (a definição com `endsActivity`, D04), `interrupted` ou `path_ended`. Os dois últimos são palavras que o `run` já usa.
- Cada elo é escrito, na ordem do guia (o exemplo é a execução filha): `EffectView.java`, a tradução em `EffectTranslation.java`, `InterpreterEffect.java`, `ProcessRun.java`, `RunFact.java`, `EventBodies.java` e o texto em `SH/process/timeline-text.ts`. Sem o texto, a tela mostra o nome do tipo: `SH/process/timeline-text.ts:279` (`return text === undefined ? entry.type : text(entry);`).
- Os fatos `run.repetition-*` ficam no serviço: só sai o tipo com esquema ou da lista de comandos, `OB/Messages.java:32` (`return commands.contains(type) || ContractSchemas.exists(type);`).
- O passo sem efeito não chama atividade: `RW/adapters/in/engine/RunActivityCalls.java:85` (`if (effects.isEmpty()) {`). Um fato novo num passo desses é um comando novo no histórico. Por isso os fatos só saem atrás do marcador da fatia (D25), inclusive no Para cada publicado.
- O simulador do e2e (`E2E/support/execution`) grava os mesmos fatos, com os mesmos campos, para a tela ser provada na esteira.
- A execução cancelada não grava o fim da repetição: o interpretador não avança mais, e o `run.closed.v1` fecha o conjunto.

**O motivo da instância retirada** precisa de valor próprio, e isso muda um contrato. Hoje a retirada sem exceção sai como `path_ended` (`RW/adapters/in/engine/InterpreterWorkflow.java:2016` (`return PATH_ENDED;`)), e a tela diria que o caminho terminou. O esquema da mensagem aceita só três valores: `CT/schemas/task.withdrawn.v1.json:106` (`"enum": ["interrupted", "path_ended", "expired"]`). O que o esquema recusa não é publicado, e a tarefa ficaria aberta na caixa: `OB/OutboxPublisher.java:129` (`LOG.errorf("Outbox event rejected and not published eventId=%s type=%s"`). A 10.7 acrescenta `completion_condition` ao esquema, aos dois núcleos e ao texto, na mesma fatia.

#### Linhas de log do `run-worker`

**A base registra sozinha**: a falha de cada tentativa de uma atividade Java, em `WARN`, pelo SDK do Temporal; o fim de uma atividade ou filha cuja etapa já saiu, `RW/adapters/in/engine/InterpreterWorkflow.java:1685` (`log.info("Atividade encerrada depois de a etapa sair; nada muda run={}"`) e `RW/adapters/in/engine/InterpreterWorkflow.java:1732` (`log.info("Filha encerrada depois de a etapa sair; nada muda run={}"`); e o incidente de atividade, `RW/adapters/in/engine/InterpreterWorkflow.java:1670` (`log.warn("Atividade parou num incidente run={} ativação={} origem={}"`). As duas linhas de fim tardio ficam comuns com a condição de conclusão: até 99 por repetição, pelo limite da D15.

**A parte escreve**, sempre pelo `Workflow.getLogger`, com `run={}` e `operação={}` (D36):

| Linha                                                       | Nível  | Outros campos                                        | Quando                                                                                                                                                       | Fatia             |
| ----------------------------------------------------------- | ------ | ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------- |
| "Passo projetado em lotes"                                  | `INFO` | `causa`, `fatos`, `lotes`                            | só quando o passo passa de um lote                                                                                                                           | 10.2              |
| "Repetição parou num incidente"                             | `WARN` | `ativação`, `etapa`, `instância`, `origem`, `código` | todo incidente de quem repete que não vem de atividade: condição ou entrada que não se calcula (`repetition_input_error`), tarefa vencida e filha que falhou | 10.3, 10.4 e 10.6 |
| "Expressão da repetição não se calculou; a repetição segue" | `WARN` | `etapa`, `expressão`                                 | junto do fato `run.repetition-problem.v1`, uma vez por expressão                                                                                             | 10.5, 10.7 e 10.8 |
| "Laço segue num histórico novo"                             | `INFO` | `etapa`, `volta`                                     | a cada `continueAsNew`                                                                                                                                       | 10.10             |

- `WARN` é o que alguém precisa olhar; `INFO`, o que explica o que se vê e não muda nada. Nenhuma linha por volta ou por instância que segue o caminho normal: a contagem é do fato do fim e da medida.
- A linha do incidente de atividade, que já existe, ganha `instância={}`; a nova não a repete.
- **Fora de toda linha**: o item, a saída, o valor de uma expressão, o texto documentado e a mensagem do problema. O log leva a chave da etapa, o número e o código; a mensagem fica no fato, que pede `executions:read`.

#### Medidas

**A base registra sozinha**, para cada volta ou instância: a `MessageAge` de cada despacho, a `HumanWaitTime` por tipo de tarefa (`TP/DynamoTasks.java:171` (`Map.of("stepKind", task.form().kind().name())));`)), a `ConnectorCallDuration` e a `ConnectorFailures` com a ativação (`AW/connector_metrics.go:56` (`"activationId": request.ActivationID,`)), a `OutboxPending`, que mostra se a publicação acompanha 100 aberturas de uma vez, e a `RunTransitions` no encerramento.

**A parte escreve** a `RepetitionInstances` (D34), na 10.3: a constante em `OB/MetricLines.java` e a contagem em `RP/DynamoRuns.java`, ao lado da `RunTransitions`. O `run-worker` já tem o bloco que faz a linha sair crua: `apps/backend/run/worker/src/main/resources/application.properties:22` (`quarkus.log.handler.console."emf".format=%s%n`). Como a `RunTransitions`, ela sai de novo se a atividade repete depois de gravar, porque a gravação repetida responde pelo recibo. A medida entra nas tabelas de `GUIA/desempenho-e-recursos.md` e de `GUIA/observabilidade-de-recurso-novo.md`.

#### Traces

**A base registra sozinha**, no trace do início da execução: uma `StartActivity:` e uma `RunActivity:` por atividade e por lote da projeção, uma `StartChildWorkflow:` por execução filha e, em trace próprio com link, um `publish task.dispatched.v1` e um `process task.dispatched.v1` por tarefa. O `continueAsNew` tem um span no interceptor da biblioteca (`StartContinueAsNewWorkflow`, no `temporal-opentracing` 1.42.0); nenhum teste do repositório o cobre.

- O span não leva o número da instância: `RW/adapters/out/engine/AnonymousTracerProvider.java:17` (`Spans que só levam nome, pai e resultado`). Quem liga o span, o log e a tela é o `activationId`: está no log do `activity-worker` (`AW/activities.go:98` (`"activationId", request.ActivationID,`)), nas chaves da mensagem e no corpo do fato de abertura, que diz o número.
- **A parte escreve**: nenhum span. Cada história nova entra nas **duas** listas de replay, `RWT/adapters/in/engine/RecordedHistoriesReplayTest.java:63` (`private static final List<String> HISTORIES = List.of("person-steps",`) e `RWT/adapters/in/engine/WorkflowTracingReplayTest.java:65` (`private static final List<String> HISTORIES = List.of("person-steps",`): a segunda prova que nenhum span se repete, e esquecê-la não quebra teste nenhum.
- A mensagem `task.dispatched.v1` mantém o `traceparent` opcional do envelope. O campo novo entra com um exemplo válido e um inválido em `CT/examples/task.dispatched.v1`.

#### `process`, `task`, `activity-worker`, BFF e painel

- **`process`**: a publicação e a simulação são rotas que já existem, com a `request_completed`, o span e as medidas por rota. O problema de validação vai na resposta, para quem desenha, e não no log. A parte não escreve sinal nele; falta o `workspaceId` na linha, que é da base (D37).
- **`task`**: a mensagem recebida já tem span, idade e linha de falha no `task-consumer`. A parte só muda o motivo da retirada, na 10.7.
- **`activity-worker`**: cada instância é uma tentativa com linha e medida próprias (`AW/activities.go:105` (`logger.InfoContext(ctx, "activity_completed", "durationMs", durationMs)`)). Como a tentativa cancelada aparece no log é de quem cria o cancelamento (a F4 da parte 1 ou a B1 da parte 2); a 10.7 confere que ela não sai como erro inesperado.
- **BFF**: a única rota nova é a da 10.11, com os nomes que o log procura: `BFF/router.go:87` (`var correlationPathValues = []string{"workspaceId", "cardId", "runId"}`).
- **Painel**: o navegador não registra nada. O que a pessoa vê é a tela: o texto do fato, o texto da recusa e as contagens. A conversão do Para cada e a edição das propriedades aparecem no BFF como o pedido de gravação do rascunho.

#### Painel e alerta

O dashboard local **Processos** (D35) é um só para a entrega: nasce na 10.3 ou na fatia de outra parte que entrar antes, com a revisão do ADR 0051 no mesmo PR. São `OST/config/grafana-dashboard-processes.json` (novo) e, em `OST/main.tf`, a variável e o `printf` que gravam o arquivo, como os quatro de hoje (`OST/main.tf:222` (`STACK_DASHBOARD                       = file("${path.module}/config/grafana-dashboard-stack.json")`)). Quadros desta parte:

| Quadro                 | Mostra                                      | Consulta ao Loki  |
| ---------------------- | ------------------------------------------- | ----------------- |
| Repetições encerradas  | quantas, por `ending`                       | a primeira abaixo |
| Tamanho das repetições | o maior número de instâncias, por `mode`    | a segunda         |
| Avisos da repetição    | incidentes e expressões que não se calculam | a terceira        |
| Laços longos           | as trocas de histórico, com a volta         | a quarta          |

```logql
sum by (ending) (count_over_time({service_name="run-worker"} |= `CloudWatchMetrics` |= `RepetitionInstances` | json ending="ending" [$__range]))
max_over_time({service_name="run-worker"} |= `CloudWatchMetrics` |= `RepetitionInstances` | json mode="mode", instances="RepetitionInstances" | unwrap instances [$__range]) by (mode)
{service_name="run-worker", level="WARN"} |~ `Repetição parou|Expressão da repetição`
{service_name="run-worker"} |= `Laço segue num histórico novo`
```

Nenhum alarme: esperam o gatilho do ADR 0011. Repetição parada num incidente aparece na tela de intervenções, que é onde alguém age.

#### Como quem opera vê cada elemento

| Elemento                                      | Funcionou                                                                                                        | Foi recusado, ficou de fora ou parou                                                                                    |
| --------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Laço padrão (10.3)                            | tela: volta atual; linha do tempo: começo, etapas com a volta e fim; `RepetitionInstances` com `mode` `standard` | teto: fim com `maximum`; condição que não se calcula: incidente, linha `WARN` e fato                                    |
| Laço sem teto (10.10)                         | volta na tela; "Laço segue num histórico novo"                                                                   | laço errado: a volta que não para de subir na tela e no quadro "Laços longos"; sai pelo cancelamento da execução        |
| Multi-instância, por número ou coleção (10.4) | contagens na tela; começo com o número, cada abertura com o `loopCounter` e fim                                  | entrada inválida: incidente com `repetition_input_error`; instância que falha ou vence: incidente com o número          |
| Item, saída e coleção (10.5)                  | o item na tarefa e na tela da execução                                                                           | saída que não se calcula: `run.repetition-problem.v1` e a posição vazia; item fora do esquema: `ERROR` do publicador    |
| Subprocesso e chamada (10.6)                  | seletor de instância; fatos de dentro com o número; uma `StartChildWorkflow:` por filha                          | filha que falha: incidente e linha `WARN` com a instância                                                               |
| Condição de conclusão (10.7)                  | fim com `completion_condition` e o total de terminadas                                                           | cada instância cancelada: retirada com o motivo; condição que não se calcula: problema, e a atividade termina com todas |
| Eventos None, One e Complex (10.8)            | o fato do lançamento e o da captura, da parte 1, com os contadores                                               | evento que ninguém captura: `eventsThrown` maior que `eventsCaught` no fim                                              |
| Condição ou número documentado (10.9)         | a tarefa na caixa; a resposta na linha do tempo; `HumanWaitTime` com o tipo novo                                 | pergunta parada: a espera na caixa e na tela da execução                                                                |
| Nova instância (10.11)                        | pedido, abertura com o número e `created` maior no fim                                                           | `run.instance-rejected.v1` com o motivo; `409` com o texto na tela                                                      |
| Gravação em lotes (10.2)                      | "Passo projetado em lotes" e uma `RunActivity:` por lote                                                         | lote que falha: `WARN` do SDK a cada tentativa, sem limite                                                              |

#### Roteiro da conferência no fechamento

Uma vez, no fim da entrega, com a pilha local no ar e o que mudou implantado de novo, como manda o guia:

1. Publicar um processo com laço, multi-instância em paralelo, subprocesso que repete e condição de conclusão, e executar pela tela.
2. Copiar o `X-Request-Id` do início e buscar no dashboard **Logs**: aparecem o BFF, as APIs, os consumidores e as linhas novas do workflow (D36).
3. Ler a linha do tempo: começo, número em cada abertura e fim, com texto, e não com o nome do tipo.
4. Achar a `RepetitionInstances` no log do `run-worker`, com o `_aws` na raiz do JSON, e os quadros do dashboard **Processos**.
5. Abrir o trace do início: uma `RunActivity:` por atividade e por lote, e uma `StartChildWorkflow:` por filha.
6. Provocar o que falha: teto do laço, cardinalidade 2,5, saída que não se calcula, condição de conclusão com atividade em andamento e pedido de instância recusado. Conferir a linha, o fato e a tela de cada um.
7. Conferir que nada ficou nas DLQs.

O que fica fora: as lacunas da base (D37); a duração do workflow, que não está no trace; e a repetição que dura mais que 24 h, em que o Loki já não tem o começo. Nesse caso a linha do tempo é o registro.

## 5. Fatias

Cada uma é sub-issue da #165 e cabe num PR (`PLAN/13-catalogo-de-nos-bpmn.md:86`). A 10.1 e a 10.2 vêm primeiro porque não tocam o catálogo que a parte 1 altera. Todo requisito da parte aparece em pelo menos uma fatia (conferido por programa). O item "Observabilidade" de cada fatia entra nos critérios de aceite da issue dela, e o roteiro citado nele é o do fim da seção 4.11.

### 5.1 Dependências: o que precisa mesmo de outra parte e o que pode começar antes

O plano registra só a parte 8 (`PLAN/13-catalogo-de-nos-bpmn.md:60`). A leitura do código e do texto mostra outra coisa:

| Parte                              | O que a 10 usa dela                                                                                       | Fatia                                                                                 | É dependência de lógica ou de arquivo                                                  |
| ---------------------------------- | --------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| 8 (#163)                           | os tipos novos (abstrata, manual, script, recebimento e regra de negócio) para receberem a característica | 10.12                                                                                 | de lógica, só na prova; o campo vem da categoria, e o tipo novo herda sem código daqui |
| 1, F1 (#179)                       | catálogo 6, declarações, editor; Error capturável (D14 e D16); ItemDefinition (10.5)                      | 10.3 em diante                                                                        | de arquivo na 10.3; de lógica na 10.4 e na 10.5                                        |
| 1, F2 e F3 (#180 e #181)           | lançamento, escalação e sinal                                                                             | 10.8                                                                                  | de lógica                                                                              |
| 2, B1, B4 e B5 (#189, #192 e #193) | borda em toda atividade, e captura de erro, escalação e sinal                                             | 10.8                                                                                  | de lógica                                                                              |
| 2, B3 (#191)                       | `continueAsNew` (`P1/02-eventos-de-borda.md:462`)                                                         | 10.10                                                                                 | de lógica                                                                              |
| 14 (#169)                          | ioSpecification, Data Object e associações                                                                | 10.12                                                                                 | de lógica, em 11 requisitos                                                            |
| 11 e 12 (#166 e #167)              | subprocessos ad hoc, de evento e transacional, e chamada de tarefa global                                 | 10.12                                                                                 | de lógica, só na prova                                                                 |
| 15, F6 (#170)                      | `isExecutable`, para 07:07-008                                                                            | 10.12                                                                                 | de lógica                                                                              |
| 6 (#161)                           | ciclo por ligação e StartQuantity                                                                         | 10.12                                                                                 | de lógica                                                                              |
| 9, 9.5 (#164)                      | responsável por expressão e a raiz `atividades`                                                           | 10.4 usa o que houver; o item na expressão de responsável entra com a que vier depois | de lógica, sem bloquear                                                                |

Conclusões:

- **A parte 8 não precisa vir antes.** O que ela já entrega hoje (tarefa de pessoa, aprovação, serviço e envio) basta para as fatias 10.1 a 10.11.
- **No sentido contrário**, a fatia 8.12 da parte 8 fecha 01:01-332, 341, 343 e 351 com a multi-instância e o laço daqui. As duas partes se cruzam nos fechos (8.12 e 10.12), e não nas fatias que constroem.
- **A parte 5 espera a 10.6**: a fatia T6 encerra uma instância só do subprocesso multi-instância (`P1/05-eventos-de-fim.md:414`), e a contagem dela como terminada vem na 10.7.
- **A parte 13** herda a multi-instância que só compensa inteira (D27), e a **parte 15** constrói a instância de escopo (F13) sobre o endereço da D19.
- **Pode começar agora**: a 10.1 inteira e a 10.2 inteira. Na lógica, a 10.3 e a 10.4 também não esperam ninguém, mas dividem arquivos com a F1.
- O InterpreterWorkflow.java não está na lista combinada do primeiro pacote, mas o desenho da F1 o altera (`P1/01-mensagens-sinais-erros.md:601`). A 10.2 mexe nele: a ordem com a F1 precisa ser combinada com a sessão jarvis.

### 10.1. Atributos da multi-instância nas expressões e na tela, no Para cada

- **Objetivo:** Quem desenha um Para cada usa, no valor inicial dos campos de cada item, o item, o número da instância e as contagens; quem acompanha a execução vê criadas, ativas, concluídas e o total.
- **Depende de:** nada; mexe nos mesmos arquivos de expressão da F2 da parte 15 e da 9.5 da parte 9: uma depois da outra.
- **Estimativa:** 5. Conta: raiz na porta e no adaptador CEL (1), interpretador (1), validação (1), painel (1), casos e e2e (1). Observabilidade: nada a somar (D38).
- **Toca arquivos do primeiro pacote da parte 1:** não: nenhum arquivo da lista (a lista de dados do construtor de formulário fica em FE/form-builder/, fora de properties/).
- **Projetos:** process-graph, process-cel, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Requisitos (6):** 08:08-145, 08:08-146, 08:08-147, 08:08-148, 08:08-149, 08:08-150.
- **Casos da suíte de conformidade (1):** 08:08-145.
- **Ordem dentro da fatia:** Raiz e casos; validação; painel; e2e.
- **Arquivos por camada:**
  - Interpretador: PGP/ExpressionEngine.java (raiz `repeticao` no Scope), PG/RunExpressions.java, PG/RunOpenSteps.java (valor inicial com o escopo da instância), PG/RunCollection.java (contadores), PG/RepetitionScope.java (novo).
  - Adaptador: PCEL/CelExpressionEngine.java.
  - Validação: PC/domain/model/ExpressionFinding.java, DataContext.java e DataRules.java: a raiz só existe em bloco que repete, com os atributos conhecidos.
  - Simulação: PA/adapters/in/rest/SimulationOpenStepResponse.java não muda: os valores iniciais já saem nela.
  - Painel: FE/model/expression-roots.ts, FE/form-builder/field-settings.tsx (dados da repetição ao lado do valor inicial), FE/viewer/run-step-items.tsx (contagens da instância externa).
  - Suíte e e2e: PGT/conformance/MultiInstanceCases.java, PGT/domain/model/InterpreterForEachTest.java, E2E/process-for-each.spec.ts, E2E/support/execution/collections.ts.
- **Observabilidade:** nenhum sinal novo (4.11). A fatia só lê o estado que o worker já projeta e calcula a raiz `repeticao` no núcleo, que não tem logger.
  - O que já aparece: o pedido da tela, na `request_completed` do BFF e do `run` e no trace da rota da execução; a abertura de cada item, em `task.dispatched.v1`.
  - Tela: as contagens (criadas, ativas, concluídas e o total) são o acompanhamento de quem opera.
  - O que continua sem registro: o valor inicial que não se calcula fica em branco para a pessoa preencher, como hoje (`PG/RunOpenSteps.java:111` (`ficam de fora: a pessoa preenche.`)). A lacuna é da base e está na D37.
  - Prova: o teste do componente e o e2e das contagens, que a fatia já tem. No fechamento, a consulta da execução aparece no dashboard **Logs** pelo `requestId`.
- **Prova por requisito:**
  - 08:08-145: caso novo: a instância de fora e as de dentro leem os próprios atributos; e2e: a execução mostra as contagens.
  - 08:08-146: teste do interpretador: a terceira instância lê `repeticao.loopCounter` igual a 3; e2e: o valor inicial do item traz o número.
  - 08:08-147: teste: em sequência conta as criadas; em paralelo, todas (D03).
  - 08:08-148: teste: ativas sobe e desce a cada abertura e conclusão.
  - 08:08-149: teste que já existe do teto de abertas, agora sobre o atributo: no máximo 1 em sequência e no máximo o total em paralelo.
  - 08:08-150: teste: concluídas lidas no valor inicial da instância seguinte.

### 10.2. Paralelo pleno e gravação em lotes

- **Objetivo:** O Para cada abre todos os itens de uma vez, até 100, e a execução que abre, fecha ou cancela muitas etapas num passo só continua gravando.
- **Depende de:** nada; D15 e D24. O InterpreterWorkflow.java também é alterado pela F1 da parte 1 (`P1/01-mensagens-sinais-erros.md:601`): entra antes ou depois dela, e não junto.
- **Estimativa:** 5. Conta: lotes no worker, com marcador e replay (2), incidentes e encerramento na gravação (1), teto e tela (1), casos e e2e (1). Observabilidade: mais 1 na conta (6); o degrau continua 5 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** não: nenhum arquivo da lista. O teto vem de constantes (PG/ConcurrentItems.java e FE/model/fields.ts), e a tela em properties/ as lê sem mudar.
- **Projetos:** process-graph, process-core, run-core, run-worker, run-persistence, backoffice, backoffice-e2e.
- **Requisitos (2):** 08:08-111, 08:08-245.
- **Casos da suíte de conformidade (2):** 08:08-111, 08:08-245.
- **Ordem dentro da fatia:** Lotes na projeção, com 100 itens num teste contra o Floci; teto; tela; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/ConcurrentItems.java (máximo de 10 para 100).
  - Validação: PC/domain/model/FieldRules.java já lê o teto da constante; muda só o teste.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (corte da projeção em lotes, marcador bpmn-projection-batches); apps/backend/run/worker/src/test/resources/histories/projection-batches.json (novo).
  - Persistência: RP/IncidentItems.java e RP/CommandRecords.java: os incidentes abertos fecham em lotes antes do encerramento; teste que conta as ações da transação.
  - Painel e e2e: FE/model/fields.ts, E2E/process-for-each.spec.ts, E2E/support/execution/collections.ts.
- **Observabilidade:** a decisão de cortar o passo em lotes fica visível.
  - Log: "Passo projetado em lotes", em `INFO`, com a causa, o número de fatos e o de lotes; só quando há mais de um. O lote que falha já sai em `WARN` pelo SDK a cada tentativa, e a atividade repete sem limite (`RW/adapters/in/engine/RunActivityCalls.java:41` (`WHY: a atividade tenta de novo sem limite`)).
  - Medida: nenhuma nova. A `OutboxPending` e a `MessageAge`, que já existem, mostram se a publicação e o `task` acompanham 100 aberturas.
  - Trace: uma `RunActivity:` por lote, sem código.
  - Tela: nada além do teto; entre um lote e outro, as contagens da 10.1 mostram o que já foi gravado.
  - Arquivos: RW/adapters/in/engine/InterpreterWorkflow.java; RWT/adapters/in/engine/RecordedHistoriesReplayTest.java e WorkflowTracingReplayTest.java (a história `projection-batches` nas duas listas).
  - Prova: teste do workflow com o `CapturedLog`: 100 itens escrevem uma linha com o número de lotes, e 3 itens, nenhuma; o replay com os interceptors não repete span. No fechamento, passo 2 e passo 5 do roteiro da 4.11 com 100 itens.
- **Prova por requisito:**
  - 08:08-111: caso novo: com o teto igual ao total abrem todas; com 1, uma por vez.
  - 08:08-245: caso novo: 100 itens abertos no mesmo passo; teste do worker com o TestWorkflowEnvironment; teste no Floci (flociTest) da transação com 100 tarefas.

### 10.3. Laço padrão em qualquer tarefa

- **Objetivo:** A pessoa marca uma tarefa como laço, escreve a condição, escolhe se testa antes ou depois e o máximo de voltas; a tarefa repete, a tela mostra o marcador e o número da volta, e a condição lê `repeticao.loopCounter` e a saída da volta que acabou.
- **Depende de:** F1 da parte 1 (#179) na main; 10.1 (raiz de expressão); D10, D11, D20 e D21.
- **Estimativa:** 13. Conta: catálogo, documento e forma canônica (2), validação (1), interpretador e casos (3), worker com marcador e replay (2), run, task e contrato (2), painel (2), e2e (1). Observabilidade: mais 3 na conta (16); o degrau continua 13 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, NodeField.java, RunCompiler.java, RunStep.java, RunEffect.java, as duas cópias de node-types.json, os openapi.yaml de process e de run, FE/model/document.ts, block-specs.ts, block-notation.ts e properties/.
- **Projetos:** process-graph, process-document, process-core, process, contracts, run-core, run, run-worker, run-persistence, task-core, task, task-consumer, task-persistence, outbox, infra-local-observability, backoffice, backoffice-e2e.
- **Requisitos (21):** 01:01-159, 01:01-160, 01:01-416, 01:01-417, 01:01-418, 07:07-069, 08:08-095, 08:08-097, 08:08-098, 08:08-099, 08:08-100, 08:08-101, 08:08-102, 08:08-105, 08:08-106, 08:08-107, 08:08-108, 08:08-235, 08:08-236, 08:08-237, 08:08-239.
- **Casos da suíte de conformidade (5):** 08:08-098, 08:08-101, 08:08-236, 08:08-237, 08:08-239.
- **Ordem dentro da fatia:** Modelo, documento e hash; validação; interpretador e casos; worker; run e task; painel; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/LoopCharacteristics.java e PG/StandardLoop.java (novos), PG/RunRepetition.java (novo, estado da atividade que repete), PG/NodeField.java, FieldType.java, NodeTypes.java, NodeData.java, Ports.java (saída única, D20), RunCompiler.java, RunStep.java, RunSettle.java, RunActions.java, RunState.java, RunFlow.java, RunEffect.java (volta iniciada e laço encerrado, com `stoppedAtMaximum`), RunProgress.java, OfferedStep.java, RunResume.java.
  - Documento: PD/DocumentValues.java e DocumentValueWriter.java; o leitor do nó não muda, porque percorre o enum de campos (seção 4.1).
  - Validação: PC/domain/model/RepetitionRules.java (novo), DataRules.java (a condição enxerga a própria atividade), CanonicalGraph.java (só com conteúdo), GraphValidator.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-loops), EffectViews.java, StepStatesView.java, Incidents.java (condição que não se calcula, D10); histories/standard-loops.json (novo); RC/domain/model/Activation.java, TaskForm.java e StepStates.java; RP/RunParts.java e EventBodies.java; RC/domain/model/RunMigrationAnalyzer.java (leva o loopCounter).
  - Contratos: CT/schemas/task.dispatched.v1.json (campo opcional repetition), os openapi.yaml de process, run e task, apps/backend/process/src/test/resources/node-types.json e E2E/support/process-service/node-types.json.
  - task: TC/domain/model/TaskForm.java, TQ/adapters/in/queue/Dispatches.java, TA/adapters/in/rest/TaskResponse.java, packages/task-persistence.
  - Painel: FE/properties/repetition-fields.tsx (novo) e block-properties.tsx, FE/model/repetition.ts (novo), document.ts, block-specs.ts, block-notation.ts, conversion.ts, ports.ts, FE/block-symbol.tsx e nodes/block-body.tsx (marcadores na base), SCSS/_process-notation.scss, FE/simulation-step.tsx, FE/viewer/run-node-types.tsx, FE/tarefas/task-table.tsx, SH/process/collection-item.ts e task-decision-dialog.tsx.
  - Suíte e e2e: PGT/conformance/LoopCases.java (novo), E2E/process-standard-loop.spec.ts (novo), E2E/support/execution/run-flow.ts.
- **Observabilidade:** a fatia cria a cadeia dos fatos, a medida e o dashboard que as outras usam (4.11, D33 a D36).
  - Fatos: `run.repetition-started.v1` e `run.repetition-ended.v1`, com `mode` igual a `standard` e `ending` igual a `condition_false`, `maximum`, `interrupted` ou `path_ended`; o número da volta em `repetition`, nos fatos da etapa que repete. Os textos dizem a etapa, o teto, quantas voltas rodaram e por que parou.
  - Log: "Repetição parou num incidente", em `WARN`, quando a condição não se calcula e nenhuma borda a captura (D10).
  - Medida: `RepetitionInstances`, uma linha por laço encerrado. A `HumanWaitTime`, a `ConnectorCallDuration` e a `MessageAge` já saem a cada volta.
  - Trace: nada a escrever; cada volta é uma atividade ou uma mensagem, com o span dela.
  - Painel: o dashboard local **Processos** (D35), criado aqui se outra parte ainda não o criou, com os quadros "Repetições encerradas", "Tamanho das repetições" e "Avisos da repetição".
  - Arquivos: RW/adapters/in/engine/EffectView.java, EffectTranslation.java e InterpreterWorkflow.java; RC/domain/model/InterpreterEffect.java, ProcessRun.java e RunFact.java; RP/EventBodies.java e DynamoRuns.java; OB/MetricLines.java; SH/process/timeline-text.ts; CT/examples/task.dispatched.v1 (um exemplo válido e um inválido com `repetition`); OST/config/grafana-dashboard-processes.json (novo), OST/main.tf e OST/README.md; ADR/0051-pilha-local-de-observabilidade.md (a lista de painéis); GUIA/desempenho-e-recursos.md, observabilidade-de-recurso-novo.md e observabilidade-local.md (a medida e o dashboard); apps/backend/run/README.md.
  - Prova: RCT/domain/model/ProcessRunEffectsTest.java (os dois fatos, também com zero voltas); RPT/EventBodiesTest.java; RPT/DynamoRunsMetricTest.java (uma linha com `mode`, `ending` e as contagens, e nenhuma no passo que não encerra); teste do workflow com o `CapturedLog` para a linha `WARN`; `standard-loops` nas duas listas de replay; SH/process/timeline-text.spec.ts; e2e: a linha do tempo mostra o começo, a volta e o fim; OST/tests/observability_stack.tftest.hcl: o dashboard chega ao container do Grafana. No fechamento, passos 1 a 6 do roteiro com um laço que para no teto.
- **Prova por requisito:**
  - 01:01-159: e2e: montar, publicar e executar uma tarefa em laço.
  - 01:01-160: teste de ida e volta do documento com `standardLoopCharacteristics` na tarefa.
  - 01:01-416: teste do catálogo e do documento com o elemento inteiro.
  - 01:01-417: teste de ida e volta: o id da característica se mantém.
  - 01:01-418: teste do documento e e2e: a condição escrita na tela controla o laço.
  - 07:07-069: teste do componente e e2e: a seta curva na base da tarefa, junto do ícone do tipo.
  - 08:08-095: teste do catálogo: toda atividade aceita a característica, e a presença dela liga a repetição.
  - 08:08-097: teste de ida e volta de id, documentação e extensões da característica.
  - 08:08-098: caso novo: a condição lê `repeticao.loopCounter`; depois da conclusão, a raiz não existe.
  - 08:08-099: teste: o contador sobe a cada volta sem ninguém o escrever; a tela mostra a volta.
  - 08:08-100: caso de 08:08-236, com o elemento montado pela tela no e2e.
  - 08:08-101: caso novo: a condição é avaliada uma vez por volta, no começo ou no fim.
  - 08:08-102: teste: com teto 3 e condição sempre verdadeira, a atividade roda 3 vezes.
  - 08:08-105: teste de ida e volta dos atributos herdados e próprios.
  - 08:08-106: teste: ausente vale falso; verdadeiro testa antes da primeira volta.
  - 08:08-107: teste: opcional, inteiro positivo; recusa fora disso; a ficha segue pela saída normal (D11).
  - 08:08-108: teste: opcional; sem ela, repete até o teto (D12); a que não se calcula abre incidente (D10).
  - 08:08-235: caso de 08:08-236 com tarefa de pessoa, de serviço e de envio dentro do invólucro.
  - 08:08-236: caso novo: repete enquanto a condição é verdadeira.
  - 08:08-237: caso novo: pré-testado pode rodar zero vezes; pós-testado roda ao menos uma.
  - 08:08-239: caso novo: WCP-21, com uma entrada e uma saída, nas duas formas.

### 10.4. Multi-instância em qualquer tarefa, por cardinalidade ou coleção

- **Objetivo:** Tarefa de pessoa, aprovação, serviço e envio viram multi-instância, em sequência ou em paralelo, com o número de instâncias de uma expressão ou de uma coleção; o Para cada passa a rodar no mesmo mecanismo e pode ser convertido.
- **Depende de:** 10.2 e 10.3; D14, D16, D20 e D23. A F1 dá o Error capturável; a borda nos tipos que hoje não a aceitam vem com a B1 da parte 2 (#189), e sem ela o erro abre incidente.
- **Estimativa:** 13. Conta: modelo e documento (1), validação (2), interpretador com um mecanismo só (3), worker com atividades em paralelo (2), run, task e contrato (2), painel com conversão (2), casos e e2e (1). Observabilidade: mais 1 na conta (14); o degrau continua 13 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, RunCompiler.java, RunStep.java, RunEffect.java, as duas cópias de node-types.json, os openapi.yaml de process e de run, block-specs.ts, block-notation.ts e properties/.
- **Projetos:** process-graph, process-document, process-core, process, contracts, run-core, run, run-worker, run-persistence, task-core, task, task-consumer, backoffice, backoffice-e2e.
- **Requisitos (21):** 01:01-161, 01:01-162, 01:01-420, 01:01-421, 07:07-071, 07:07-072, 08:08-096, 08:08-112, 08:08-118, 08:08-119, 08:08-120, 08:08-121, 08:08-123, 08:08-137, 08:08-241, 08:08-242, 08:08-243, 08:08-244, 08:08-250, 08:08-258, 08:08-261.
- **Casos da suíte de conformidade (9):** 08:08-112, 08:08-137, 08:08-241, 08:08-242, 08:08-243, 08:08-244, 08:08-250, 08:08-258, 08:08-261. Já têm caso: 08:08-137, 08:08-243, 08:08-244, 08:08-250, 08:08-258, 08:08-261.
- **Ordem dentro da fatia:** Modelo e validação; interpretador, com as histórias do Para cada intactas; worker; run e task; painel e conversão; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/MultiInstance.java (novo), RunCollections.java e RunCollection.java (o Para cada vira a multi-instância com teto; a instância pulada ou vencida deixa a posição vazia), RunCompiler.java, RunStep.java, RunRepetition.java, RunActions.java (repetir e pular valem para a instância), RunOpenStep.java, RunEffect.java, RunStepStates.java, ActivityBlocks.java (entrada calculada no escopo da instância).
  - Validação: PC/domain/model/RepetitionRules.java: cardinalidade ou coleção obrigatória, inteiro, coleção que é lista, aviso com as duas.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-multi-instance; atividade, prazo e incidente por instância), Incidents.java; histories/multi-instance.json (novo); RC/domain/model/Activation.java (instância em ativação de atividade), Incident.java.
  - Contratos: CT/schemas/task.dispatched.v1.json (modo e número a gerar), os openapi.yaml de process, run e task.
  - Painel: FE/properties/repetition-fields.tsx, for-each-fields.tsx (aviso e conversão), FE/model/repetition.ts, conversion.ts, list-sources.ts, block-catalog.ts, block-notation.ts, FE/block-symbol.tsx, FE/viewer/run-step-items.tsx, FE/intervencoes/incident-list.tsx, FE/simulation-step.tsx.
  - Suíte e e2e: PGT/conformance/MultiInstanceCases.java, E2E/process-multi-instance.spec.ts (novo), E2E/process-for-each.spec.ts.
- **Observabilidade:** a multi-instância e o Para cada passam pela mesma cadeia da 10.3.
  - Fatos: começo com `mode` `sequential` ou `parallel` e `instancesToGenerate`; fim com `all_instances`, também com zero; o `loopCounter` em cada abertura e em cada incidente. O Para cada publicado só os grava em histórico novo, atrás do marcador.
  - Log: "Repetição parou num incidente", em `WARN`, para a entrada recusada (`repetition_input_error`) e para a instância vencida, que hoje abre incidente sem linha (`RW/adapters/in/engine/InterpreterWorkflow.java:786` (`views.add(EffectViews.taskIncident(step, id));`)); a linha do incidente de atividade ganha `instância={}`.
  - Medida: a `RepetitionInstances` com o modo. As chamadas em paralelo ao mesmo conector aparecem na `ConnectorCallDuration` e na `ConnectorFailures`, uma por instância, com a ativação.
  - Trace: nada a escrever; 100 instâncias são 100 atividades no trace do início, e o `activationId` diz qual é qual.
  - Tela: o número da instância e o item na lista de intervenções, que a fatia já tem.
  - Arquivos: os da cadeia da 10.3; RW/adapters/in/engine/Incidents.java; SH/process/timeline-text.ts e incident-text.ts.
  - Prova: RCT/domain/model/ProcessRunEffectsTest.java e ProcessRunIncidentsTest.java (o número no fato); RPT/DynamoRunsMetricTest.java por modo; teste do workflow com o `CapturedLog`: 2,5 instâncias e instância vencida escrevem a linha, uma vez cada; `multi-instance` nas duas listas, com `for-each` e `loops` intactas; e2e: a linha do tempo mostra "instância 3 de 10". No fechamento, passos 3, 4 e 6 do roteiro.
- **Prova por requisito:**
  - 01:01-161: e2e: uma tarefa de usuário e uma de serviço multi-instância, da tela à execução.
  - 01:01-162: teste de ida e volta do documento com `multiInstanceLoopCharacteristics`.
  - 01:01-420: teste de ida e volta: id próprio da característica.
  - 01:01-421: teste: `isSequential` gravado e lido; e2e troca o modo na tela.
  - 07:07-071: teste do componente: três linhas verticais na base, junto do ícone do tipo.
  - 07:07-072: teste do componente: em sequência, três linhas horizontais.
  - 08:08-096: teste do modelo: LoopCharacteristics só existe numa das duas formas.
  - 08:08-112: caso novo: número por expressão e por coleção. A coleção vinda de uma Data Association fecha na 10.12.
  - 08:08-118: teste de ida e volta dos atributos herdados e próprios.
  - 08:08-119: teste: ausente vale falso (paralelo).
  - 08:08-120: teste: a expressão dá o número de instâncias.
  - 08:08-121: teste: 2,5, negativo e texto viram `repetition_input_error` (D16).
  - 08:08-123: teste da validação: sem cardinalidade e sem coleção não publica.
  - 08:08-137: caso que já existe, agora também na tarefa comum.
  - 08:08-241: caso novo: sequência abre uma por vez; paralelo abre todas.
  - 08:08-242: caso novo: `loopCardinality` inteira ou tamanho da coleção.
  - 08:08-243: caso que já existe, também com a cardinalidade: avaliada uma vez.
  - 08:08-244: caso que já existe, na tarefa comum.
  - 08:08-250: caso que já existe, com `behavior` All escrito.
  - 08:08-258: caso que já existe, na tarefa comum.
  - 08:08-261: caso que já existe, em sequência e em paralelo.

### 10.5. Dados da multi-instância: item, saída e coleções

- **Objetivo:** Quem desenha dá nome e tipo ao item de entrada, transforma o que cada instância recebe, escolhe o que cada uma devolve e lê a coleção de saída, de valores simples ou de linhas, quando a atividade conclui.
- **Depende de:** 10.4; F1 da parte 1 (ItemDefinition); D17, D18, D05 e D28.
- **Estimativa:** 8. Conta: modelo e validação de tipos (2), interpretador (2), contrato, run e task com item estruturado (1), painel (2), casos e e2e (1). Observabilidade: mais 1 na conta (9); o degrau continua 8 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: RunCompiler.java, os openapi.yaml de process e de run, FE/model/document.ts e properties/.
- **Projetos:** process-graph, process-document, process-core, process, contracts, run-core, run, run-worker, run-persistence, task-core, task, backoffice, backoffice-e2e.
- **Requisitos (14):** 01:01-419, 01:01-422, 01:01-423, 08:08-124, 08:08-127, 08:08-130, 08:08-131, 08:08-132, 08:08-133, 08:08-262, 08:08-263, 08:08-264, 08:08-265, 08:08-267.
- **Casos da suíte de conformidade (4):** 08:08-262, 08:08-263, 08:08-264, 08:08-265. Já têm caso: 08:08-265.
- **Ordem dentro da fatia:** Modelo e tipos; interpretador e casos; contrato; painel; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/MultiInstance.java (loopDataInput, inputDataItem, outputDataItem e loopDataOutput), RunCollections.java, RunExpressions.java (item verdadeiro/falso e estruturado), OfferedStep.java (a coleção oferecida), RunCompiler.java, ActivityBlocks.java, RunMigrationData.java (coleção de linhas).
  - Validação: PC/domain/model/RepetitionRules.java: nome único, tipo do item igual ao da coleção, expressão de saída; DataRules.java.
  - Contratos e serviços: CT/schemas/task.dispatched.v1.json (item estruturado em repetition), RC/domain/model/TaskForm.java, TC/domain/model/TaskForm.java, os openapi.yaml de run e task.
  - Painel: FE/properties/repetition-data-fields.tsx (novo), FE/model/repetition.ts, data-catalog.ts, document.ts, SH/process/collection-item.ts (item em linhas), FE/viewer/run-step-items.tsx.
  - Suíte e e2e: PGT/conformance/MultiInstanceCases.java, E2E/process-multi-instance-data.spec.ts (novo).
- **Observabilidade:** a saída que não se calcula deixa de sumir.
  - Fatos: `run.repetition-problem.v1`, com `expression` igual a `outputDataItem`, quando a expressão de saída falha e a posição fica vazia; uma vez por repetição, com o total em `problems` no fim. A falha da coleção ou da entrada da instância é o incidente da 10.4.
  - Log: "Expressão da repetição não se calculou; a repetição segue", em `WARN`, uma vez por expressão. O item e a saída não entram em linha nenhuma.
  - Medida: nenhuma nova; o total de problemas vai no fato do fim.
  - Trace: nada a escrever.
  - Contrato: o item estruturado que o esquema não aceita não é publicado, e o publicador já o acusa em `ERROR` (`OB/OutboxPublisher.java:129` (`LOG.errorf("Outbox event rejected and not published eventId=%s type=%s"`)); a fatia prova que nenhum tipo de item da D17 cai nesse caso.
  - Arquivos: RW/adapters/in/engine/EffectView.java, EffectTranslation.java e InterpreterWorkflow.java; RC/domain/model/InterpreterEffect.java, ProcessRun.java e RunFact.java; RP/EventBodies.java; SH/process/timeline-text.ts; CT/examples/task.dispatched.v1 (item estruturado, válido e inválido).
  - Prova: teste do interpretador: dez instâncias com a saída que falha geram um problema e o total dez; RPT/EventBodiesTest.java; `CapturedLog`: uma linha, sem o valor do item; os exemplos do contrato; e2e: a linha do tempo diz que a saída ficou vazia e por quê. No fechamento, passo 6 do roteiro.
- **Prova por requisito:**
  - 01:01-419: teste de ida e volta com id, `isSequential`, `loopDataInput` e `inputDataItem`.
  - 01:01-422: e2e: a coleção vem do resultado de outra multi-instância. A referência a Data Object fecha na 10.12.
  - 01:01-423: e2e: o item nomeado aparece na entrada da atividade e no valor inicial.
  - 08:08-124: teste: uma instância por item, para cada tipo de coleção da D17. A referência a ItemAwareElement fecha na 10.12.
  - 08:08-127: teste: a coleção nomeada tem um valor por instância. A referência fecha na 10.12.
  - 08:08-130: teste: o `inputDataItem` alimenta `inputMappings`, valor inicial e, com a 9.5 da parte 9 na main, o responsável por expressão.
  - 08:08-131: teste da validação: tipo do item diferente do da coleção não publica; item estruturado aceito.
  - 08:08-132: teste: o `outputDataItem` recebe a expressão sobre o resultado da instância.
  - 08:08-133: teste da validação: tipo do item de saída diferente do da coleção não publica.
  - 08:08-262: caso novo: o item vai da coleção ao `inputDataItem` e dele ao data input da instância (D05).
  - 08:08-263: caso novo: a expressão de entrada transforma cada item antes da instância.
  - 08:08-264: caso novo: a saída de cada instância chega ao `outputDataItem`; a terminada deixa a posição vazia.
  - 08:08-265: caso que já existe, também com a coleção nomeada.
  - 08:08-267: teste: uma etapa em paralelo não lê a coleção enquanto falta instância.

### 10.6. Laço e multi-instância em subprocesso embutido e em chamada

- **Objetivo:** O subprocesso inteiro repete: em laço, uma volta de cada vez; em multi-instância, cada instância com as próprias etapas, dados e entradas; o diagrama da execução deixa escolher a instância.
- **Depende de:** 10.4 (e 10.5 para a coleção de saída); D19.
- **Estimativa:** 13. Conta: endereço e escopo da instância no interpretador (4), filhas no worker (2), projeção, API e migração (2), diagrama por instância (3), casos e e2e (2). Observabilidade: mais 1 na conta (14); o degrau continua 13 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, RunStep.java, RunCompiler.java, as duas cópias de node-types.json, os openapi.yaml de process e de run, block-notation.ts e properties/.
- **Projetos:** process-graph, process-core, process, run-core, run, run-worker, run-persistence, backoffice, backoffice-e2e.
- **Requisitos (8):** 01:01-038, 01:01-039, 01:01-665, 01:01-668, 07:07-178, 07:07-179, 08:08-110, 08:08-240.
- **Casos da suíte de conformidade (0):** nenhum do índice; os casos entram com título próprio.
- **Ordem dentro da fatia:** Endereço e testes de junção, exceção e laço por instância; worker e filhas; projeção e API; diagrama; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/RunRefs.java (trecho com o número), RunPlace.java, RunLevel.java, RunSettle.java, RunCollections.java, RunFlow.java, RunJoins.java, RunStepStates.java, RunOpenSteps.java, RunRules.java, NodeTypes.java, RunStep.java.
  - Validação: PC/domain/model/RepetitionRules.java e CallRules.java (níveis de chamada contam uma vez).
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (uma filha por instância, marcador bpmn-multi-instance), StepStatesView.java; histories/multi-instance-subprocess.json (novo); RC/domain/model/StepStates.java, RP/RunParts.java.
  - Contratos: apps/backend/run/openapi/openapi.yaml (endereço com instância) e apps/backend/process/openapi/openapi.yaml (simulação).
  - Painel: SH/process/step-marks.ts (ler o endereço), FE/viewer/use-run-levels.ts e run-levels.tsx (seletor de instância), FE/viewer/run-marks.ts, FE/subprocess-breadcrumb.tsx, FE/simulation-step.tsx, FE/model/block-notation.ts, FE/properties/repetition-fields.tsx.
  - Suíte e e2e: PGT/conformance/SubprocessCases.java e LoopCases.java, E2E/process-subprocess-repetition.spec.ts (novo), E2E/support/execution/run-flow.ts e child-runs.ts.
- **Observabilidade:** cada fato de dentro do subprocesso diz de que volta ou instância é.
  - Fatos: `repetition` nos fatos das etapas de dentro, com a repetição mais interna, como na D22; `run.child-started.v1` com o `loopCounter`. O endereço com o número (`sub[2]/aprovar`) já distingue a etapa na multi-instância; no laço, só o `loopCounter` a distingue.
  - Log: "Repetição parou num incidente", em `WARN`, para a filha que falha, que hoje abre incidente sem linha (`RW/adapters/in/engine/InterpreterWorkflow.java:1762` (`project(List.of(closed, EffectViews.childIncident(child.step(), id)),`)). As linhas que trazem a etapa mostram o endereço com o número. Cada filha tem as próprias linhas, com o `run={}` dela e a mesma `operação={}` da mãe.
  - Medida: a `RepetitionInstances`, uma por subprocesso que repete.
  - Trace: uma `StartChildWorkflow:` por instância, no trace da mãe, sem código.
  - Tela: o seletor de instância do diagrama e a lista de filhas.
  - Arquivos: RC/domain/model/RunFact.java e ProcessRun.java; RP/EventBodies.java; RW/adapters/in/engine/EffectView.java e InterpreterWorkflow.java; SH/process/timeline-text.ts.
  - Prova: RCT/domain/model/ProcessRunChildrenTest.java (o número no fato da filha); teste do workflow com o `CapturedLog` para a filha que falha; `multi-instance-subprocess` nas duas listas, com uma `StartChildWorkflow:` por instância no replay com os interceptors; SH/process/timeline-text.spec.ts; e2e: duas instâncias da mesma etapa se distinguem na linha do tempo. No fechamento, passos 3 e 5 do roteiro.
- **Prova por requisito:**
  - 01:01-038: teste do componente e e2e: marcador de laço na tarefa (10.3) e no subprocesso.
  - 01:01-039: teste do componente e e2e: marcador de multi-instância na tarefa (10.4) e no subprocesso.
  - 01:01-665: e2e: tarefa e subprocesso com os dois tipos de repetição.
  - 01:01-668: e2e: subprocesso em sequência e em paralelo, com o marcador de cada modo (D09).
  - 07:07-178: teste do componente: a seta curva ao lado do sinal de recolhido, e recusa das duas repetições juntas.
  - 07:07-179: teste do componente: as três linhas ao lado do sinal de recolhido.
  - 08:08-110: caso com título próprio sob 08:08-241: três instâncias de um subprocesso com desvio e junção dentro, cada uma no próprio ritmo; e2e.
  - 08:08-240: o mesmo caso, com subprocesso embutido e com chamada; uma execução filha por instância.

### 10.7. Condição de conclusão e instâncias terminadas

- **Objetivo:** A atividade termina antes, quando a condição vale: as instâncias restantes são canceladas, a tela diz quantas terminaram assim, e a ficha segue.
- **Depende de:** 10.4 e 10.6 (cancelar subprocesso e filha); a fatia F4 da parte 1 (D23) ou a B1 da parte 2 cria o cancelamento de atividade em andamento, e a que entrar primeiro o cria.
- **Estimativa:** 8. Conta: interpretador e contadores (2), validação (1), cancelamento no worker de tarefa, atividade, filha e subprocesso (3), tela (1), casos e e2e (1). Observabilidade: mais 2 na conta (10); o degrau continua 8 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: RunEffect.java, os openapi.yaml de process e de run e properties/.
- **Projetos:** process-graph, process-core, process, contracts, run-core, run, run-worker, run-persistence, task-core, task-consumer, backoffice, backoffice-e2e.
- **Requisitos (4):** 08:08-142, 08:08-151, 08:08-152, 08:08-246.
- **Casos da suíte de conformidade (1):** 08:08-246.
- **Ordem dentro da fatia:** Contadores e condição, com casos; worker; tela; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/MultiInstance.java (completionCondition), RunCollections.java, RunCollection.java (contagem de terminadas, também das puladas e vencidas da 10.4), RunEffect.java (instância terminada, com o motivo), RunProgress.java.
  - Validação: PC/domain/model/RepetitionRules.java: condição que compila e lê só o que existe.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (retirada em lotes, cancelamento da atividade do worker Go e da filha), EffectView.java; histories/multi-instance-completion.json (novo).
  - Contratos: os openapi.yaml de process (validação e simulação) e de run (contadores no andamento).
  - Painel: FE/properties/repetition-fields.tsx, FE/viewer/run-step-items.tsx, FE/simulation-trail-text.ts, SH/process/timeline-text.ts.
  - Suíte e e2e: PGT/conformance/MultiInstanceCases.java, E2E/process-multi-instance-completion.spec.ts (novo).
- **Observabilidade:** a instância cancelada pela condição diz que foi por ela.
  - Fatos: `ending` igual a `completion_condition`, com `completed` e `terminated`; motivo `completion_condition` na retirada da tarefa, da atividade, da filha, do temporizador e da espera; `run.repetition-problem.v1` com `expression` igual a `completionCondition` quando ela não se calcula e vale falso (D06).
  - Contrato: `completion_condition` no `reason` do `task.withdrawn.v1`, com exemplo válido, no `run` e no `task`. Com o esquema de hoje, a mensagem com esse motivo seria recusada na publicação, e a tarefa ficaria aberta. Por isso o `task` e o esquema sobem antes do worker.
  - Log: a linha do problema, em `WARN`, uma vez por repetição. O fim tardio da atividade ou da filha cancelada já tem linha em `INFO`.
  - Medida: `completed` e `terminated` na `RepetitionInstances`.
  - Trace: nada a escrever.
  - Tela: quantas terminaram pela condição, no painel da execução; o motivo, na linha do tempo; a recusa da decisão que chega depois, com o texto na tarefa (risco 5).
  - Arquivos: CT/schemas/task.withdrawn.v1.json e CT/examples/task.withdrawn.v1/valid; RC/domain/model/InterpreterEffect.java e RunFact.java; TC/domain/model/WithdrawalReason.java; RW/adapters/in/engine/InterpreterWorkflow.java (`withdrawalOf`); RP/EventBodies.java e DynamoRuns.java; SH/process/timeline-text.ts e activity-text.ts; apps/backend/task/consumer/README.md.
  - Prova: os exemplos do contrato; apps/backend/task/consumer/src/test/java/dev/processplatform/task/consumer/adapters/in/queue/CommandsHandlerTest.java com o motivo novo; RPT/DynamoRunsMetricTest.java com 3 concluídas e 2 terminadas; teste do workflow com atividade e filha em andamento: o motivo de cada retirada e a linha do problema; `multi-instance-completion` nas duas listas; SH/process/timeline-text.spec.ts; e2e do "3 de 5". No fechamento, passo 6 do roteiro, conferindo também a linha da tentativa cancelada no `activity-worker`.
- **Prova por requisito:**
  - 08:08-142: teste do documento e e2e: "3 de 5" encerra e segue.
  - 08:08-151: teste: canceladas, vencidas e puladas contam como terminadas; e2e mostra o número.
  - 08:08-152: teste de propriedade: em toda conclusão, terminadas mais concluídas mais ativas é igual a `numberOfInstances` (D03).
  - 08:08-246: caso novo: a condição é avaliada a cada conclusão; verdadeira, cancela as restantes e sai uma ficha; teste do worker com atividade e filha em andamento.

### 10.8. Eventos lançados pela multi-instância: None, One, All e Complex

- **Objetivo:** Quem desenha escolhe quando a multi-instância lança eventos: a cada conclusão, na primeira, ou por condições de progresso; a borda da atividade captura cada um e abre o caminho dele.
- **Depende de:** 10.7 (contadores); F1, F2 e F3 da parte 1 (#179, #180 e #181); B1, B4 e B5 da parte 2 (#189, #192 e #193); D02, D04, D06 e D07.
- **Estimativa:** 13. Conta: modelo e validação (2), lançamento implícito com dados no interpretador (3), captura na borda (2), worker e replay (2), painel (3), e2e (1). Observabilidade: mais 1 na conta (14); o degrau continua 13 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: RunEffect.java, RunCompiler.java, Interpreter.java, os openapi.yaml de process e de run, FE/model/document.ts, block-specs.ts e properties/.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run, run-worker, run-persistence, backoffice, backoffice-e2e.
- **Requisitos (25):** 08:08-113, 08:08-134, 08:08-135, 08:08-136, 08:08-138, 08:08-139, 08:08-140, 08:08-141, 08:08-143, 08:08-144, 08:08-153, 08:08-154, 08:08-155, 08:08-156, 08:08-247, 08:08-248, 08:08-249, 08:08-251, 08:08-252, 08:08-253, 08:08-254, 08:08-255, 08:08-256, 08:08-257, 10:10-048.
- **Casos da suíte de conformidade (14):** 08:08-113, 08:08-135, 08:08-136, 08:08-138, 08:08-139, 08:08-140, 08:08-247, 08:08-248, 08:08-249, 08:08-251, 08:08-253, 08:08-255, 08:08-256, 08:08-257.
- **Ordem dentro da fatia:** Modelo e validação; lançamento e casos; borda; worker; painel; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/MultiInstance.java (behavior e referências), PG/ComplexBehavior.java e PG/ImplicitThrowEvent.java (novos, sobre o EventDefinition da F1), RunCollections.java, RunCompiler.java, RunEffect.java, Interpreter.java, RunActions.java (borda).
  - Validação: PC/domain/model/RepetitionRules.java e EventRules.java (da F1): definição que o lançamento aceita, dados compatíveis, borda que captura o que a atividade lança.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-multi-instance-events), RP/EventBodies.java; histories/multi-instance-events.json (novo).
  - Contratos: os openapi.yaml de process e de run.
  - Painel: FE/properties/repetition-behavior-dialog.tsx (novo), FE/properties/event-fields.tsx (borda: "sinal padrão da multi-instância"), FE/model/repetition.ts, document.ts, exceptions.ts, FE/viewer/step-details.ts, FE/simulation-trail-text.ts.
  - Suíte e e2e: PGT/conformance/MultiInstanceEventCases.java (novo), E2E/process-multi-instance-events.spec.ts (novo).
- **Observabilidade:** cada evento lançado aparece, e o que ninguém capturou também.
  - Fatos: o do lançamento e o da captura, que a parte 1 cria, com o comportamento, o `loopCounter` e os contadores no corpo; `eventsThrown` e `eventsCaught` no fim da repetição; `behavior_definition` em `ending` quando a definição encerra a atividade (D04); `run.repetition-problem.v1` para a condição de uma definição que não se calcula, com o id da definição.
  - Log: a linha do problema, em `WARN`, uma vez por definição. O evento sem captura não tem linha: o sinal padrão de None sem borda pode sair 100 vezes, e a conta está no fato do fim.
  - Medida: nenhuma nova. O sinal com referência segue o que a F3 da parte 1 medir da difusão.
  - Trace: nada a escrever; a mensagem que sai pela outbox leva o `traceparent` sozinha.
  - Tela: o caminho da borda no diagrama, e na linha do tempo a definição que disparou, pelo nome.
  - Arquivos: RC/domain/model/RunFact.java e ProcessRun.java; RP/EventBodies.java; RW/adapters/in/engine/EffectView.java, EffectTranslation.java e InterpreterWorkflow.java; SH/process/timeline-text.ts.
  - Prova: teste do interpretador: None com cinco instâncias e sem borda conta cinco lançados e nenhum capturado; RPT/EventBodiesTest.java com os contadores; `CapturedLog` para a definição que não se calcula; `multi-instance-events` nas duas listas; SH/process/timeline-text.spec.ts; e2e: as duas bordas, 50% e 90%, na linha do tempo. No fechamento, passo 3 do roteiro.
- **Prova por requisito:**
  - 08:08-113: caso novo: com comportamento e condição de conclusão, o desenho controla as fichas que saem pela borda e pela saída.
  - 08:08-134: teste: ausente vale All; os quatro valores na ida e volta.
  - 08:08-135: caso novo: None lança a cada conclusão.
  - 08:08-136: caso novo: One lança só na primeira.
  - 08:08-138: caso novo: Complex consulta as definições.
  - 08:08-139: caso novo: sem referência, sai o sinal padrão com os contadores (D02).
  - 08:08-140: caso novo: a borda da atividade captura o evento; e2e com o caminho da borda.
  - 08:08-141: teste de ida e volta de zero, uma e várias definições.
  - 08:08-143: teste: a referência de One é a lançada.
  - 08:08-144: teste: a referência de None é a lançada.
  - 08:08-153: teste do documento e e2e: criar a definição no diálogo.
  - 08:08-154: teste de ida e volta de id, documentação e extensões da definição.
  - 08:08-155: caso com título próprio sob 08:08-251: com `endsActivity`, cancela as restantes e sai uma ficha; sem ele, só lança (D04).
  - 08:08-156: teste: o evento da definição é lançado e a borda o captura.
  - 08:08-247: caso novo: um por valor de `behavior`.
  - 08:08-248: caso novo: None em paralelo e em sequência.
  - 08:08-249: caso novo: One com duas conclusões no mesmo passo lança uma vez.
  - 08:08-251: caso novo: Complex na execução.
  - 08:08-252: teste da validação: a referência aponta uma definição que existe.
  - 08:08-253: caso novo: os dados do evento trazem os atributos sem ninguém mapear.
  - 08:08-254: teste: várias definições, cada uma com condição e evento.
  - 08:08-255: caso novo: uma conclusão com duas condições verdadeiras lança dois eventos.
  - 08:08-256: caso novo: duas bordas, 50% e 90%, abrem caminhos diferentes; e2e.
  - 08:08-257: caso novo: as condições e os dados do evento leem atributos, coleções e itens.
  - 10:10-048: teste do modelo: ThrowEvent sem símbolo, com data inputs; não aparece na biblioteca.

### 10.9. Condição e cardinalidade documentadas, decididas por uma pessoa

- **Objetivo:** Quem desenha só descreve o critério; na execução, uma pessoa responde se repete ou informa quantas instâncias, pela caixa de tarefas.
- **Depende de:** 10.3 e 10.4; D01.
- **Estimativa:** 8. Conta: espera da decisão no interpretador (2), worker, contrato e task com o tipo novo (3), painel, caixa e simulação (2), casos e e2e (1). Observabilidade: mais 1 na conta (9); o degrau continua 8 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: RunEffect.java, RunEvent.java, Interpreter.java, os openapi.yaml de process e de run e properties/.
- **Projetos:** process-graph, process-core, process, contracts, run-core, run, run-worker, task-core, task, task-consumer, task-persistence, backoffice, backoffice-e2e.
- **Requisitos (2):** 08:08-109, 08:08-122.
- **Casos da suíte de conformidade (0):** nenhum do índice; os casos entram com título próprio.
- **Ordem dentro da fatia:** Interpretador e casos; contrato, run e task; painel; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/RunRepetition.java (ficha da decisão), RunSettle.java, RunCollections.java, RunEvent.java, RunEffect.java, Interpreter.java, RunOpenStep.java.
  - Validação: PC/domain/model/RepetitionRules.java: expressão ou texto, e aviso quando só há texto.
  - Execução e contratos: CT/schemas/task.dispatched.v1.json (nodeKind repetition-decision), RC/domain/model/TaskForm.java, RW/adapters/in/engine/EffectViews.java e InterpreterWorkflow.java, os openapi.yaml de process, run e task.
  - task: TC/domain/model/TaskForm.java, TQ/adapters/in/queue/Dispatches.java, packages/task-persistence.
  - Painel: FE/properties/repetition-fields.tsx ("Só documentar"), SH/process/task-kind-text.ts e task-decision-dialog.tsx, FE/simulation-step.tsx.
  - Suíte e e2e: PGT/conformance/LoopCases.java e MultiInstanceCases.java (títulos próprios), E2E/process-documented-repetition.spec.ts (novo).
- **Observabilidade:** a pergunta e a resposta da pessoa ficam no registro.
  - Fatos: a tarefa da pergunta em `task.dispatched.v1`, com o tipo `repetition-decision`; a resposta em `run.step-decided.v1`, com a saída escolhida (repetir ou encerrar); o número informado, em `instancesToGenerate` do começo da repetição. O texto diz a resposta; o de hoje diria só que a etapa foi resolvida (`SH/process/timeline-text.ts:44` (`resolvida${path}`)).
  - Log: nenhuma linha nova. O número recusado (fora do inteiro ou do limite) é o `run.decision-rejected.v1`, com o motivo, como em toda decisão.
  - Medida: a `HumanWaitTime` sai sozinha com o `stepKind` do tipo novo, e mostra quanto a repetição espera uma pessoa.
  - Trace: nada a escrever; a mensagem de cada pergunta tem o span dela.
  - Tela: a pergunta parada na caixa e na etapa da execução.
  - Arquivos: RC/domain/model/ProcessRun.java; SH/process/timeline-text.ts; CT/examples/task.dispatched.v1 (um exemplo válido com o tipo novo).
  - Prova: packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTasksMetricTest.java com o tipo novo; RCT/domain/model/ProcessRunEffectsTest.java com a resposta; SH/process/timeline-text.spec.ts; as histórias das duas perguntas nas duas listas de replay; e2e: "Repetir" e "Encerrar" na linha do tempo. No fechamento, passo 3 do roteiro.
- **Prova por requisito:**
  - 08:08-109: teste do interpretador e e2e: a condição só documentada pergunta "Repetir?" a cada volta, com o texto do autor.
  - 08:08-122: teste do interpretador e e2e: a cardinalidade só documentada pede o número, conferido como inteiro.

### 10.10. Laço sem teto

- **Objetivo:** Um laço sem máximo repete enquanto a condição valer, também quando o que está dentro roda sozinho, sem prender a execução nem estourar o histórico.
- **Depende de:** 10.3; B3 da parte 2 (#191), que cria o `continueAsNew`; D12.
- **Estimativa:** 5. Conta: avanço em partes no interpretador (2), worker (2), caso e teste longo (1). Observabilidade: mais 1 na conta (6); o degrau continua 5 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: Interpreter.java, RunEvent.java e RunEffect.java.
- **Projetos:** process-graph, process-core, process, run-worker, infra-local-observability, backoffice, backoffice-e2e.
- **Requisitos (1):** 08:08-238.
- **Casos da suíte de conformidade (1):** 08:08-238.
- **Ordem dentro da fatia:** Interpretador; worker; simulação; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/RunSettle.java (corte no fim de uma volta), PG/RunEvent.java e RunEffect.java (continuar), Interpreter.java, RunState.java.
  - Validação: PC/domain/model/RepetitionRules.java: aviso no laço sem teto; recusa sem condição e sem teto.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java e RunInput.java (o estado da repetição atravessa o `continueAsNew`); histories/unbounded-loops.json (novo).
  - Simulação e painel: PA/adapters/in/rest/SimulationReader.java (teto só da simulação, dito na resposta), FE/simulation-run.tsx, E2E/process-standard-loop.spec.ts.
- **Observabilidade:** o laço que roda sem parar aparece antes de alguém procurar.
  - Log: "Laço segue num histórico novo", em `INFO`, com a etapa e a volta, a cada `continueAsNew`. Se a B3 da parte 2 já escrever a linha da troca, a fatia só acrescenta a etapa e a volta a ela. O corte do avanço em partes não tem linha: ele se repete a cada 500 passos, e a volta na tela já o mostra.
  - Fatos: nenhum novo. O fim da 10.3 traz o total de voltas, inclusive o que atravessou a troca.
  - Medida: a `RepetitionInstances`, com o total de voltas, quando o laço acaba.
  - Trace: o interceptor abre um `StartContinueAsNewWorkflow` na troca, sem código; a fatia confere o nome no replay com os interceptors.
  - Painel: o quadro "Laços longos" no dashboard **Processos**.
  - Tela: a volta atual, que não para de subir, e o cancelamento da execução.
  - Arquivos: RW/adapters/in/engine/InterpreterWorkflow.java; OST/config/grafana-dashboard-processes.json; RWT/adapters/in/engine/WorkflowTracingReplayTest.java e RecordedHistoriesReplayTest.java.
  - Prova: teste do worker que atravessa a troca: uma linha com a volta, o contador inteiro no fato do fim e nenhum span repetido; `unbounded-loops` nas duas listas. No fechamento, o quadro mostra a troca de um laço sem teto com atividade que conclui sozinha.
- **Prova por requisito:**
  - 08:08-238: caso novo: 5.000 voltas de uma atividade que conclui sozinha; teste do worker que atravessa o `continueAsNew` sem perder o contador; aviso na publicação.

### 10.11. Novas instâncias durante a execução e padrões de workflow

- **Objetivo:** Com a opção ligada no desenho, quem administra a execução acrescenta uma instância enquanto a condição de conclusão não valeu; os cinco padrões citados pela especificação ficam provados.
- **Depende de:** 10.7 e 10.8; D08.
- **Estimativa:** 8. Conta: acontecimento no interpretador (1), rota, comando e worker (3), BFF (1), painel (2), casos e e2e (1). Observabilidade: mais 1 na conta (9); o degrau continua 8 (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: RunEvent.java, Interpreter.java, o openapi.yaml do run e properties/.
- **Projetos:** process-graph, process-core, process, run-core, run, run-worker, run-persistence, infra-local-data, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos (1):** 08:08-269.
- **Casos da suíte de conformidade (1):** 08:08-269.
- **Ordem dentro da fatia:** Interpretador e casos; rota e comando; worker; BFF; painel; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/RunEvent.java (InstanceRequested), Interpreter.java, RunCollections.java, RunRefusal.java.
  - run: RC/application/service/RequestInstance.java (novo, modelo RequestSignal.java), RC/domain/model/RunFact.java, RA/adapters/in/rest/RunInstancesResource.java (novo, modelo RunSignalsResource.java), apps/backend/run/openapi/openapi.yaml, RP/OutboxItem.java.
  - Execução: RW/adapters/in/queue/InstanceRequestedRoute.java (novo, modelo SignalRequestedRoute.java), RW/adapters/in/engine/InterpreterWorkflow.java e RunWorkflow.java; histories/added-instances.json (novo).
  - Infraestrutura: infra/terraform/envs/local/data/main.tf (linha nova em message_destinations).
  - BFF e painel: BFF/run_routes.go, FE/viewer/run-step-items.tsx ("Acrescentar instância"), FE/properties/repetition-fields.tsx, apps/frontend/backoffice/src/shared/api/run-api.ts.
  - Suíte e e2e: PGT/conformance/WorkflowPatternCases.java (novo), E2E/process-added-instances.spec.ts (novo), E2E/support/run-service/run-handlers.ts.
- **Observabilidade:** o pedido, a aceitação e a recusa se seguem do botão até a instância.
  - Fatos: `run.instance-requested.v1`, que é também o comando interno, com a etapa, quem pediu e o item, se veio (o texto da linha do tempo diz só se ele veio); `run.instance-rejected.v1`, com o motivo (`run_closed`, `activation_not_waiting`, `not_allowed`, `completion_condition` ou `maximum`), no modelo do sinal (`RC/domain/model/RunFact.java:416` (`return "run.signal-rejected.v1";`)). A aceita aparece na abertura, com o `loopCounter` e a causa igual ao pedido.
  - Log: a rota do `run` e a do BFF já têm a `request_completed`; a rota da `run-inbox` tem, sozinha, as chaves, a idade, o span e a falha. A fatia escreve a linha do pedido que chega à execução já fechada, em `INFO`, com as chaves reabertas, como a do início do workflow (`RW/adapters/out/engine/TemporalExecutionEngine.java:194` (`LogContext.during(logFieldsOf(run, cause),`)).
  - Medida: nenhuma nova; a `MessageAge` traz o tipo do comando.
  - Trace: a rota, a publicação, o consumo e o sinal, sozinhos. O span da mensagem sai com o nome `unknown`, como o dos outros comandos internos (D37).
  - Tela: o recibo do pedido, o texto do `409` e o motivo da recusa na linha do tempo.
  - Arquivos: RC/domain/model/RunFact.java e ProcessRun.java; RP/EventBodies.java e OutboxItem.java (a lista dos comandos, `RP/OutboxItem.java:40` (`Set.of("run.cancel-requested.v1", "run.pause-requested.v1",`)); RW/adapters/out/engine/TemporalExecutionEngine.java; SH/process/timeline-text.ts e SH/api/run-errors.ts; docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md (o comando é seguro de reprocessar, porque o pedido repetido leva a mesma chave).
  - Prova: RCT/application/service/RunInterventionRequestsTest.java (o pedido e a recusa como fato); RWT/adapters/out/engine/TemporalExecutionEngineTest.java com o `CapturedLog` e as chaves; o teste da rota da fila; o teste do contrato do BFF, que compara a lista de rotas com o OpenAPI; `added-instances` nas duas listas; SH/process/timeline-text.spec.ts; e2e: pedido aceito e pedido recusado na linha do tempo. No fechamento, passos 2 e 6 do roteiro.
- **Prova por requisito:**
  - 08:08-269: cinco casos, um por padrão: WCP-21 (10.3), WCP-13 (cardinalidade fixa), WCP-14 (calculada), WCP-34 (n de m com borda que não interrompe) e WCP-36 (instância acrescentada; recusada depois que a condição valeu ou com a opção desligada).

### 10.12. Fecho com as outras partes

- **Objetivo:** As referências de dados apontam os elementos da parte 14, a repetição é provada em todos os tipos de atividade das partes 8, 11 e 12, e as linhas passam a "atendido".
- **Depende de:** 10.5 e 10.6; partes 8 (fatias 8.3 a 8.10, #163), 14 (#169), 11 (#166), 12 (#167), 15 (F6, #170) e 6 (#161).
- **Estimativa:** 8. Conta: referências a Data Input, Data Output e Data Object (4), provas nos tipos das outras partes (3), listas e documentação (1). Observabilidade: nada a somar (D38).
- **Toca arquivos do primeiro pacote da parte 1:** sim: RunCompiler.java, FE/model/document.ts e properties/; a essa altura o primeiro pacote já está na main.
- **Projetos:** process-graph, process-document, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Requisitos (14):** 01:01-422, 01:01-664, 07:07-007, 07:07-008, 08:08-112, 08:08-124, 08:08-125, 08:08-126, 08:08-127, 08:08-128, 08:08-129, 08:08-259, 08:08-266, 09:09-057.
- **Casos da suíte de conformidade (3):** 08:08-112, 08:08-259, 08:08-266.
- **Ordem dentro da fatia:** Um bloco de provas por parte que entrar; as referências de dados depois da parte 14; a lista no fim.
- **Arquivos por camada:**
  - Interpretador e validação: PG/MultiInstance.java (loopDataInputRef e loopDataOutputRef), RunCompiler.java, RunCollections.java; PC/domain/model/RepetitionRules.java.
  - Painel: FE/properties/repetition-data-fields.tsx (escolher o Data Input, o Data Output ou o Data Object), FE/model/document.ts.
  - Suíte e e2e: PGT/conformance/MultiInstanceCases.java e LoopCases.java, E2E/process-repetition-types.spec.ts (novo), PLAN/13-requisitos/lacos-e-multi-instancia.md.
- **Observabilidade:** nenhum sinal novo (4.11). A fatia liga referências de dados e prova a repetição nos tipos das outras partes; o que cada tipo registra é de quem o cria.
  - O que se confere: em cada tipo de atividade das partes 8, 11 e 12, o `loopCounter` chega ao fato de abertura desse tipo, e o começo e o fim da repetição saem com os mesmos campos. Tipo que abre com um fato próprio da outra parte leva o campo `repetition` nele.
  - Log e medida: os da 10.3 à 10.11. A referência que aponta um dado ausente segue o incidente da 10.4 (entrada) ou o problema da 10.5 (saída).
  - Arquivos: SH/process/timeline-text.ts, só se um fato novo das outras partes não disser a instância; GUIA/observabilidade-de-recurso-novo.md, com o que mudou na base.
  - Prova: E2E/process-repetition-types.spec.ts confere, por tipo, o começo, o número e o fim na linha do tempo; no replay com os interceptors, a história de cada tipo novo. No fechamento da entrega, o roteiro inteiro da 4.11, com a prova de cada passo no relatório.
- **Prova por requisito:**
  - 01:01-422: e2e: `loopDataInput` ligado a um Data Input e a um Data Object.
  - 01:01-664: e2e: os dois mecanismos num processo só, a atividade que repete e o ciclo por ligação (parte 6).
  - 07:07-007: teste do catálogo: todo tipo de Activity das partes 8, 11 e 12 aceita a característica, com StartQuantity da parte 6.
  - 07:07-008: teste da validação: em processo executável, atividade que repete sem critério não publica; no não executável, publica (parte 15, F6).
  - 08:08-112: caso: a coleção chega ao data input por uma Data Association.
  - 08:08-124: teste: `loopDataInputRef` aponta um ItemAwareElement.
  - 08:08-125: teste da validação: em tarefa, a referência é de um Data Input do ioSpecification dela.
  - 08:08-126: teste da validação e caso: em subprocesso, a referência é de um Data Object de coleção visível.
  - 08:08-127: teste: `loopDataOutputRef` aponta um ItemAwareElement.
  - 08:08-128: teste da validação: em tarefa, a referência é de um Data Output do ioSpecification dela.
  - 08:08-129: teste da validação e caso: em subprocesso, a saída vai para um Data Object de coleção.
  - 08:08-259: caso novo: Data Object do processo ligado ao `loopDataInput` por DataInputAssociation.
  - 08:08-266: caso novo: `loopDataOutput` ligado a um Data Object por DataOutputAssociation.
  - 09:09-057: teste da validação: o subprocesso embutido recusa ioSpecification próprio e aceita os dados da característica.

## 6. Riscos

1. **Arquivos divididos com a parte 1**: catálogo, `NodeField.java`, `RunCompiler.java`, `RunStep.java`, as duas cópias de `node-types.json`, `block-specs.ts`, `block-notation.ts`, `properties/` e os OpenAPI. A ordem da D30 reduz o conflito.
2. **Um mecanismo para dois mundos**: passar o Para cada para a multi-instância não pode mudar um comando do workflow. As histórias `for-each.json` e `loops.json` são a prova, e entram antes da troca.
3. **Gravação em lotes**: entre um lote e outro a execução aparece com parte das instâncias. A tela relê por evento, e a decisão sobre uma instância ainda não projetada é recusada como hoje. Um teste precisa parar o worker no meio dos lotes.
4. **Tamanho do item da execução**: 100 ativações e 100 incidentes com formulário moram no mesmo item de 400 KB. A 10.4 mede com o maior formulário aceito e, se passar, o formulário do incidente fica só no item próprio dele, que já existe (`RP/IncidentItems.java:67`).
5. **Conclusões que chegam juntas**: duas instâncias que terminam ao mesmo tempo entram na fila do workflow uma depois da outra; a condição de conclusão pode cancelar a segunda, que uma pessoa já tinha concluído. A recusa precisa dizer isso na tela da tarefa.
6. **Efeito externo já iniciado**: a condição de conclusão cancela atividades automáticas em andamento, e o efeito pode ter saído. Fica registrado na linha do tempo.
7. **Laço sem teto**: um erro de condição roda até alguém cancelar. Aviso na publicação, contagem na tela e o custo de cada volta visível; sem a B3 da parte 2 a fatia 10.10 não entra.
8. **Endereço com número da instância**: quem usa o endereço para achar o bloco (diagrama, migração, linha do tempo, linhas gravadas) precisa tirar o número. Um id de nó com `[` deixaria de ser endereçável, como já acontece com `/`.
9. **Item nulo**: a saída de uma multi-instância pode ter posição vazia. Usada como origem de outra, a instância fica sem item, e a expressão precisa conferir com `has(...)`.
10. **e2e com motor simulado**: cada comportamento novo é escrito também no simulador do e2e, que pode divergir do `run`. A conferência no Floci, no fim da parte, é a prova final.
11. **Tamanho das fatias**: a 10.3, a 10.4, a 10.6 e a 10.8 têm 13 pontos. Se alguma passar de 100 commits, divide-se por tipo de atividade, cada parte com a própria tela, porque o recurso não sai sem ela.
12. **Volume dos sinais**: 100 instâncias em paralelo geram 100 aberturas na linha do tempo, 100 publicações com span e 100 linhas de atividade. A parte não acrescenta linha por instância (D33), e a linha do tempo lê de 20 em 20. O Floci guarda poucos eventos de log: a conferência usa um caso de 100 por vez.
13. **Fato novo é comando novo**: um passo que não projetava nada passa a chamar a atividade de projeção. Sem o marcador da fatia, a execução em andamento quebra no replay (D25 e 4.11).
14. **Motivo da retirada num contrato fechado**: o `task.withdrawn.v1` com um motivo que o esquema não conhece não é publicado, e a tarefa cancelada continua aberta na caixa. O esquema e o `task` sobem antes do worker (10.7).

## 7. O que não foi conferido

- Nenhum teste, build, e2e, Floci ou navegador rodou; tudo vem de leitura de código e do texto.
- Os limites do Temporal são os da documentação pública, lidos em 24/12/2026; a configuração do servidor local não foi conferida.
- O tamanho do item da execução com 100 ativações e incidentes é estimativa; ninguém mediu.
- O número de fatos por lote (30) sai da conta das ações da transação. Os fatos que geram item extra foram conferidos só para incidente e filha.
- O comportamento da CEL com item nulo e com linhas dentro de `repeticao` não foi testado; o adaptador foi lido só nas raízes.
- Se `Async.function` e `getVersion` permitem mudar o corte da projeção sem quebrar as histórias atuais: é o que o teste de replay da 10.2 prova.
- A especificação 2.0.2 não foi obtida (P13-06); tudo aqui é da 2.0 (formal/2011-01-03).
- Os desenhos 02, 03, 04 e 05 foram lidos só nos trechos que tocam esta parte; o 01, nas seções 1 a 7 e no começo do anexo; o 08, o 09 e o 15, no resumo, nas decisões e nas fatias que tocam esta parte.
- O conteúdo do trabalho em andamento da parte 1 e da parte 9 não foi lido; os arquivos deles vêm dos desenhos e da lista combinada entre as sessões.
- A parte 14 ainda não tem desenho: a forma da referência a Data Input e Data Object na 10.12 é proposta.
- As citações das partes 8, 9 e 15 são pelo número da decisão ou da fatia, e não pela linha, porque os arquivos ainda mudam na branch.
- Os nomes de arquivos, classes, campos, marcadores, rota e comando novos são propostos; os existentes foram conferidos no repositório.
- Da observabilidade (4.11), nada foi visto rodando: a pilha local está parada. As consultas ao Loki seguem a documentação dele (o `json` com campos nomeados e o `unwrap`) e não foram executadas.
- Nenhum teste do workflow confere linha de log hoje: o `CapturedLog` é usado só nas rotas da fila e no cliente do Temporal. Se ele pega a linha do `Workflow.getLogger` é o que o primeiro teste da 10.2 prova.
- O span do `continueAsNew` foi visto só no nome, dentro da biblioteca; se ele aparece no trace do `run-worker` não foi conferido.
- O `traceparent` do item da outbox gravado por uma atividade do workflow não tem teste no repositório, como diz o guia.
- Os nomes dos fatos de lançamento e captura (10.8) são os da parte 1, que ainda não está na `main`; aqui eles são citados pelo papel, e não pelo nome.
- Os nomes dos fatos, das linhas de log, da medida, dos valores de `ending` e do dashboard novos são propostos.

## Anexo: os 115 requisitos, com estado, citação e fatia

Citação: arquivo, linha e trecho da `main` (`8adf06af9`), da conferência desta parte (até duas por requisito). Nos ausentes, a citação é o ponto do código mais próximo; a ausência vem da busca e da leitura. Requisito com duas fatias fecha na última.

| Requisito | Estado   | Elemento                                                                                  | Citação                                                                                                                                                                                               | O que falta                                                                                                                                                                                                                                                  | Fatia       |
| --------- | -------- | ----------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------- |
| 01:01-038 | ausente  | Marcador Loop em Task e Sub-Process embutido (L1276)                                      | FE/model/block-notation.ts:167 `shape: 'gateway',`; FE/model/block-notation.ts:168 `marker: 'loop',`                                                                                                  | O sinal de laço existe só no desvio Laço (losango). Tarefa e subprocesso não têm laço nem o marcador, e o símbolo aceita um marcador só.                                                                                                                     | 10.6        |
| 01:01-039 | parcial  | Marcador Multi-Instance em Task e Sub-Process embutido (L1276)                            | FE/model/block-notation.ts:120 `marker: 'multi-instance',`; FE/block-symbol.tsx:24 `'multi-instance': '\|\|\|',`                                                                                      | O marcador de três linhas aparece só no Para cada, igual com um item por vez e com vários, e não existe em outra tarefa nem no subprocesso.                                                                                                                  | 10.6        |
| 01:01-159 | parcial  | Looping Activity [sub-classe Analytic] (L1376)                                            | PG/NodeKind.java:24 `LOOP("loop", "Laço"),`; PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`                                                                   | A repetição por condição é composta com Decisão e Laço, com máximo de passagens; não há atividade em laço.                                                                                                                                                   | 10.3        |
| 01:01-160 | ausente  | Looping Activity [sub-classe Analytic] (L1376)                                            | PG/NodeKind.java:24 `LOOP("loop", "Laço"),`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                                                                      | Nenhuma atividade tem standardLoopCharacteristics. A repetição é composta com Decisão e Laço; faltam loopCondition, testBefore e loopMaximum na atividade.                                                                                                   | 10.3        |
| 01:01-161 | parcial  | MultiInstance Activity [sub-classe Analytic] (L1378)                                      | PG/NodeKind.java:25 `FOR_EACH("for-each", "Para cada"),`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                                               | A multi-instância é só o Para cada, uma tarefa de pessoa por item de uma lista, com até 10 abertas. Não vale para serviço, envio, aprovação, subprocesso nem chamada.                                                                                        | 10.4        |
| 01:01-162 | parcial  | MultiInstance Activity [sub-classe Analytic] (L1378)                                      | PG/NodeKind.java:25 `FOR_EACH("for-each", "Para cada"),`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                                               | Não há o atributo multiInstanceLoopCharacteristics na atividade; o que ele descreve existe só dentro do bloco Para cada.                                                                                                                                     | 10.4        |
| 01:01-416 | ausente  | StandardLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1534)      | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | Não há o elemento StandardLoopCharacteristics: o Laço é um desvio com máximo de passagens, e a condição fica numa decisão à parte.                                                                                                                           | 10.3        |
| 01:01-417 | ausente  | StandardLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1534)      | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeKind.java:24 `LOOP("loop", "Laço"),`                                                                   | Sem StandardLoopCharacteristics, não há o id dele: o único id é o do nó Laço.                                                                                                                                                                                | 10.3        |
| 01:01-418 | ausente  | StandardLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1534)      | PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`; PG/RunSettle.java:155 `if (!RunRules.decideByRule(flow, place)) {`                                               | A atividade não tem loopCondition: a condição é a de um ramo da Decisão no ciclo.                                                                                                                                                                            | 10.3        |
| 01:01-419 | parcial  | MultiInstanceLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1536) | PG/NodeKind.java:25 `FOR_EACH("for-each", "Para cada"),`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                                               | Dos atributos listados (id, isSequential, loopDataInput e inputDataItem), há o equivalente a loopDataInput (lista de origem) e a escolha sequencial pelo teto 1, dentro do Para cada.                                                                        | 10.5        |
| 01:01-420 | ausente  | MultiInstanceLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1536) | PG/NodeKind.java:25 `FOR_EACH("for-each", "Para cada"),`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                                               | A multi-instância é o próprio bloco Para cada; não há MultiInstanceLoopCharacteristics com id próprio.                                                                                                                                                       | 10.4        |
| 01:01-421 | parcial  | MultiInstanceLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1536) | PG/NodeField.java:94 `MAX_CONCURRENCY("maxConcurrency", FieldType.NUMBER,`; PG/ConcurrentItems.java:10 `public static final int MIN = 1;`                                                             | O sequencial funciona com o teto 1. O paralelo vai até 10 abertas, e o valor é um número, e não isSequential.                                                                                                                                                | 10.4        |
| 01:01-422 | parcial  | MultiInstanceLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1536) | PG/NodeField.java:93 `SOURCE("source", FieldType.TEXT, "Lista de origem", "lista...`; PC/domain/model/DataRules.java:103 `return List.of(sourceIssue("for-each-source-not-list", node,`               | A lista de origem do Para cada determina as instâncias, mas não é um loopDataInput: é o caminho de um campo de lista de outra etapa, só no Para cada. A saída de atividade automática, a de outro Para cada e a entrada de subprocesso não servem de origem. | 10.5, 10.12 |
| 01:01-423 | parcial  | MultiInstanceLoopCharacteristics [sub-classe Common Executable, classes de apoio] (L1536) | PG/RunOpenSteps.java:93 `return new RunOpenStep.Item(index, collection.items().get(i...`; RW/adapters/in/engine/EffectViews.java:229 `item == null ? null : new ItemView(item.index(), item.value...` | A instância recebe a posição e o valor do item, mostrados na tarefa. Não há inputDataItem declarado e nomeado, e nem o valor inicial de um campo do próprio bloco lê o item.                                                                                 | 10.5        |
| 01:01-664 | parcial  | Looping (L3052)                                                                           | PG/NodeKind.java:24 `LOOP("loop", "Laço"),`; PG/NodeKind.java:25 `FOR_EACH("for-each", "Para cada"),`                                                                                                 | Dos dois mecanismos do BPMN, a repetição pela atividade não existe, e a repetição pelo fluxo só publica quando o ciclo passa por um Laço.                                                                                                                    | 10.12       |
| 01:01-665 | parcial  | Activity Looping (Standard e Multi-Instance) (L3056)                                      | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                 | Tarefa e subprocesso não têm atributo que diga se repetem; laço e multi-instância são blocos à parte.                                                                                                                                                        | 10.6        |
| 01:01-668 | parcial  | Multiple Instances (Sequential e Parallel) (L3076)                                        | PG/NodeKind.java:25 `FOR_EACH("for-each", "Para cada"),`; PG/ConcurrentItems.java:11 `public static final int MAX = 10;`                                                                              | Sequencial e paralela existem só no Para cada, com teto de 10, sem marcador que as distinga, e não na tarefa nem no subprocesso.                                                                                                                             | 10.6        |
| 07:07-007 | parcial  | Activity.loopCharacteristics (L7556)                                                      | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                 | Etapa, Tarefa humana, Aprovação, Tarefa automatizada, Enviar mensagem e Subprocesso não têm loopCharacteristics; só há os blocos Laço e Para cada.                                                                                                           | 10.12       |
| 07:07-008 | parcial  | Activity.loopCharacteristics (L7556)                                                      | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | O critério de repetição é desenhado como ciclo (Decisão e Laço) ou como a lista do Para cada, e não como característica da atividade.                                                                                                                        | 10.12       |
| 07:07-069 | ausente  | Task + StandardLoopCharacteristics (marcador de loop) (L7763)                             | FE/model/block-notation.ts:167 `shape: 'gateway',`; FE/model/block-notation.ts:168 `marker: 'loop',`                                                                                                  | Não há Task com laço padrão nem o marcador nela; o sinal ↻ existe só no desvio Laço.                                                                                                                                                                         | 10.3        |
| 07:07-071 | parcial  | Task + MultiInstanceLoopCharacteristics, isSequential=false (marcador) (L7766)            | FE/block-symbol.tsx:24 `'multi-instance': '\|\|\|',`; FE/model/block-notation.ts:120 `marker: 'multi-instance',`                                                                                      | As três linhas verticais aparecem só no Para cada, e também quando ele é sequencial. Nenhuma outra Task tem multi-instância nem o marcador, e o símbolo só guarda um marcador, então o da multi-instância tomaria o lugar do ícone do tipo.                  | 10.4        |
| 07:07-072 | ausente  | Task + MultiInstanceLoopCharacteristics, isSequential=true (marcador) (L7768)             | FE/model/block-notation.ts:246 `return notationOf(kind);`; FE/block-symbol.tsx:24 `'multi-instance': '\|\|\|',`                                                                                       | O símbolo do Para cada não lê a configuração: com um item por vez, que é o valor com que o bloco nasce, o marcador continua com três linhas verticais.                                                                                                       | 10.4        |
| 07:07-178 | ausente  | SubProcess + loop (marcador) (L8497)                                                      | PG/NodeTypes.java:272 `return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                          | O subprocesso não tem laço nem o marcador dele: o símbolo só mostra o +.                                                                                                                                                                                     | 10.6        |
| 07:07-179 | ausente  | SubProcess + multi-instância (marcador) (L8499)                                           | PG/NodeTypes.java:272 `return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                          | O subprocesso não tem multi-instância nem o marcador dela.                                                                                                                                                                                                   | 10.6        |
| 08:08-095 | parcial  | Activity + LoopCharacteristics (L9111)                                                    | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | A repetição em sequência existe por composição (Laço) ou no Para cada; nenhuma atividade carrega LoopCharacteristics.                                                                                                                                        | 10.3        |
| 08:08-096 | ausente  | LoopCharacteristics (abstrata) (L9112)                                                    | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | Não há característica de laço na atividade, nem as duas formas dela (laço padrão e multi-instância).                                                                                                                                                         | 10.4        |
| 08:08-097 | parcial  | LoopCharacteristics (L9115)                                                               | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | Laço e Para cada têm id e descrição como nós. Falta LoopCharacteristics como objeto da atividade, com os atributos de BaseElement.                                                                                                                           | 10.3        |
| 08:08-098 | ausente  | Loop Activity (atributos de instância em expressões) (L9118)                              | PG/RunExpressions.java:52 `static Scope scopeOf(RunLevel level, String scope,`; PG/RunExpressions.java:63 `return new Scope(steps, input);`                                                           | As expressões enxergam só as etapas do nível, as entradas do subprocesso e, na regra de exibição, o formulário. Nenhum atributo da atividade em laço é legível.                                                                                              | 10.3        |
| 08:08-099 | parcial  | Loop Activity.loopCounter (L9130)                                                         | PG/RunSettle.java:111 `int pass = flow.passes(place.ref()) + 1;`; PG/RunSettle.java:112 `boolean exhausted = pass > step.maxPasses();`                                                                | O motor conta as passagens pelo Laço e as mostra no andamento, mas nenhuma expressão lê a contagem.                                                                                                                                                          | 10.3        |
| 08:08-100 | parcial  | StandardLoopCharacteristics (L9145)                                                       | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | O laço por condição sai da composição de Decisão automática e Laço; falta a atividade que repete enquanto a condição for verdadeira.                                                                                                                         | 10.3        |
| 08:08-101 | parcial  | StandardLoopCharacteristics (avaliação da condição) (L9146)                               | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/RunSettle.java:155 `if (!RunRules.decideByRule(flow, place)) {`                                            | Avaliar no início ou no fim depende de pôr a decisão antes ou depois da atividade no desenho.                                                                                                                                                                | 10.3        |
| 08:08-102 | parcial  | StandardLoopCharacteristics (teto de iterações) (L9147)                                   | PG/RunSettle.java:111 `int pass = flow.passes(place.ref()) + 1;`; PG/RunSettle.java:112 `boolean exhausted = pass > step.maxPasses();`                                                                | O máximo é obrigatório, vai de 1 a 100 e conta passagens pelo desvio: com a atividade antes do Laço, ela executa até maxPasses mais uma vez.                                                                                                                 | 10.3        |
| 08:08-105 | ausente  | StandardLoopCharacteristics (L9163)                                                       | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | Não há StandardLoopCharacteristics com os atributos de BaseElement (id, documentação e extensões) e os dele.                                                                                                                                                 | 10.3        |
| 08:08-106 | parcial  | StandardLoopCharacteristics.testBefore (L9174)                                            | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | Só a posição da decisão no desenho diz se a condição vale antes ou depois; não há testBefore.                                                                                                                                                                | 10.3        |
| 08:08-107 | parcial  | StandardLoopCharacteristics.loopMaximum (L9177)                                           | PG/NodeField.java:91 `MAX_PASSES("maxPasses", FieldType.NUMBER, "Máximo de passag...`; PG/LoopPasses.java:10 `public static final int MAX = 100;`                                                     | maxPasses é obrigatório, limitado a 100 e conta voltas; falta loopMaximum opcional sobre iterações.                                                                                                                                                          | 10.3        |
| 08:08-108 | parcial  | StandardLoopCharacteristics.loopCondition (L9178)                                         | PG/RunSettle.java:155 `if (!RunRules.decideByRule(flow, place)) {`; PG/RunRules.java:154 `if (Boolean.TRUE.equals(result.value())) {`                                                                 | A condição booleana é a de um ramo da Decisão; falta loopCondition na própria atividade.                                                                                                                                                                     | 10.3        |
| 08:08-109 | parcial  | StandardLoopCharacteristics.loopCondition subespecificada (L9179)                         | PG/RunSettle.java:155 `if (!RunRules.decideByRule(flow, place)) {`; PG/RunRules.java:53 `if (!step.automatic() \|\| !RULE_KINDS.contains(step.kind())) {`                                             | Na composição, a decisão sem regra automática vira escolha de uma pessoa; falta o laço da atividade com a condição só documentada.                                                                                                                           | 10.9        |
| 08:08-110 | parcial  | MultiInstanceLoopCharacteristics (L9185)                                                  | PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`; PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`                                                 | O Para cada cria uma instância por item, só como tarefa de pessoa. Falta em qualquer outra atividade; o run recusa item em ativação que não seja de pessoa.                                                                                                  | 10.6        |
| 08:08-111 | parcial  | MultiInstanceLoopCharacteristics (paralela ou sequencial) (L9186)                         | PG/ConcurrentItems.java:10 `public static final int MIN = 1;`; PG/ConcurrentItems.java:11 `public static final int MAX = 10;`                                                                         | Sequencial com teto 1; paralela com até 10 abertas. Falta a paralela com todas as instâncias criadas.                                                                                                                                                        | 10.2        |
| 08:08-112 | parcial  | MultiInstanceLoopCharacteristics (origem do número de instâncias) (L9186)                 | PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`; PG/NodeTypes.java:258 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQUIRED,`                                 | O número vem só da coleção de uma etapa anterior; faltam a expressão numérica e a entrada ligada por Data Association.                                                                                                                                       | 10.4, 10.12 |
| 08:08-113 | ausente  | MultiInstanceLoopCharacteristics (controle das fichas) (L9189)                            | PG/RunCollections.java:57 `if (collection.finished()) {`; PG/RunCollections.java:59 `finish(flow, place, resultOf(place.step(), collection));`                                                        | Quem modela não configura as fichas da multi-instância: sai sempre uma, depois de todos os itens.                                                                                                                                                            | 10.8        |
| 08:08-118 | ausente  | MultiInstanceLoopCharacteristics (L9210)                                                  | PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`; PG/NodeTypes.java:258 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQUIRED,`                                 | Não há MultiInstanceLoopCharacteristics com os atributos de BaseElement e os dele.                                                                                                                                                                           | 10.4        |
| 08:08-119 | parcial  | MultiInstanceLoopCharacteristics.isSequential (L9217)                                     | PG/ConcurrentItems.java:10 `public static final int MIN = 1;`; PG/ConcurrentItems.java:11 `public static final int MAX = 10;`                                                                         | Não há isSequential. O bloco nasce com um item por vez (sequencial), e o padrão do BPMN é paralelo.                                                                                                                                                          | 10.4        |
| 08:08-120 | ausente  | MultiInstanceLoopCharacteristics.loopCardinality (L9219)                                  | PG/NodeTypes.java:258 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQUIRED,`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                         | Não há expressão com o número de instâncias: a validação exige a lista de origem.                                                                                                                                                                            | 10.4        |
| 08:08-121 | ausente  | MultiInstanceLoopCharacteristics.loopCardinality (tipo) (L9220)                           | PC/domain/model/DataRules.java:97 `return List.of(sourceIssue("missing-for-each-source", node,`; PG/RunExpressions.java:124 `return Computed.of(number.doubleValue());`                               | Sem loopCardinality, não há a exigência de inteiro. Todo número das expressões chega como decimal, então a conferência é na avaliação.                                                                                                                       | 10.4        |
| 08:08-122 | ausente  | MultiInstanceLoopCharacteristics.loopCardinality subespecificada (L9221)                  | PC/domain/model/DataRules.java:97 `return List.of(sourceIssue("missing-for-each-source", node,`; PC/domain/model/FieldRules.java:228 `.ofNode("invalid-max-concurrency", node.id(),`                  | Não há loopCardinality, nem na forma só documentada. A validação hoje recusa o Para cada sem lista de origem.                                                                                                                                                | 10.9        |
| 08:08-123 | parcial  | MultiInstanceLoopCharacteristics (inicialização válida) (L9224)                           | PG/NodeTypes.java:258 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQUIRED,`; PC/domain/model/DataRules.java:97 `return List.of(sourceIssue("missing-for-each-source", node,`               | A validação exige a lista de origem; falta aceitar loopCardinality no lugar. Na execução, origem ausente ou que não pode ser calculada vira zero instâncias, sem aviso.                                                                                      | 10.4        |
| 08:08-124 | parcial  | MultiInstanceLoopCharacteristics.loopDataInputRef (L9227)                                 | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunCollections.java:31 `openNext(flow, place, RunCollection.of(items)));`                                                  | Cada item da lista gera uma instância, mas a origem é um caminho para campo de lista de outra etapa, e não um ItemAwareElement, e só no Para cada.                                                                                                           | 10.5, 10.12 |
| 08:08-125 | ausente  | Task multi-instância + loopDataInputRef (L9230)                                           | PG/NodeTypes.java:258 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQUIRED,`; PG/NodeTypes.java:169 `CONNECTION_ID, REQUIRED, INPUT_MAPPINGS, CONDITIONAL, SYSTEM,`                         | A tarefa não tem InputOutputSpecification nem Data Input que o loopDataInputRef possa referenciar; a origem é o caminho de um campo de lista de outra etapa.                                                                                                 | 10.12       |
| 08:08-126 | ausente  | SubProcess multi-instância + loopDataInputRef (L9232)                                     | PG/NodeTypes.java:274 `OPTIONAL, OUTPUTS, OPTIONAL, DATA_INPUTS, OPTIONAL, DATA_OU...`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                   | O subprocesso não tem multi-instância, não há Data Object, e a entrada do subprocesso só aceita valor simples.                                                                                                                                               | 10.12       |
| 08:08-127 | parcial  | MultiInstanceLoopCharacteristics.loopDataOutputRef (L9236)                                | PG/RunCollections.java:107 `for (StepField field : step.fields()) {`; PG/RunCollections.java:113 `column.add(value);`                                                                                 | A saída é uma lista por campo, guardada como dado do bloco, e não serve de origem para outro Para cada; falta loopDataOutputRef.                                                                                                                             | 10.5, 10.12 |
| 08:08-128 | ausente  | Task multi-instância + loopDataOutputRef (L9238)                                          | PG/RunCollections.java:107 `for (StepField field : step.fields()) {`; PG/RunCollections.java:113 `column.add(value);`                                                                                 | Não há Data Output de coleção na tarefa: a saída é uma lista por campo, guardada como dado do bloco.                                                                                                                                                         | 10.12       |
| 08:08-129 | ausente  | SubProcess multi-instância + loopDataOutputRef (L9240)                                    | PG/NodeTypes.java:274 `OPTIONAL, OUTPUTS, OPTIONAL, DATA_INPUTS, OPTIONAL, DATA_OU...`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                   | O subprocesso não tem multi-instância nem Data Object de coleção que receba a saída.                                                                                                                                                                         | 10.12       |
| 08:08-130 | parcial  | MultiInstanceLoopCharacteristics.inputDataItem (L9242)                                    | PG/RunOpenSteps.java:93 `return new RunOpenStep.Item(index, collection.items().get(i...`; PG/RunOpenSteps.java:116 `Scope scope = RunExpressions.scopeOf(place.level(), place.s...`                   | Cada instância recebe o item, mostrado na tela, sem inputDataItem nomeado que alimente entradas, valores iniciais ou expressões.                                                                                                                             | 10.5        |
| 08:08-131 | parcial  | MultiInstanceLoopCharacteristics.inputDataItem (tipo) (L9245)                             | PG/RunExpressions.java:103 `if (!one.ok() \|\| one.value() instanceof Boolean) {`; PG/RunExpressions.java:104 `return Computed.failed(NOT_A_LIST);`                                                   | O item é texto ou número. Verdadeiro ou falso e item estruturado são recusados, e o tipo do item não é declarado nem conferido com o da coleção.                                                                                                             | 10.5        |
| 08:08-132 | parcial  | MultiInstanceLoopCharacteristics.outputDataItem (L9247)                                   | PG/RunCollections.java:107 `for (StepField field : step.fields()) {`; PG/RunCollections.java:113 `column.add(value);`                                                                                 | Os campos preenchidos formam a saída do item; falta outputDataItem como Data Output nomeado, ligável por DataOutputAssociation. Campo de lista e grupo não entram.                                                                                           | 10.5        |
| 08:08-133 | parcial  | MultiInstanceLoopCharacteristics.outputDataItem (tipo) (L9250)                            | PG/RunCollections.java:107 `for (StepField field : step.fields()) {`; PG/RunCollections.java:113 `column.add(value);`                                                                                 | A lista de cada campo segue o tipo do campo do item; não há tipo declarado do outputDataItem conferido com o do loopDataOutput.                                                                                                                              | 10.5        |
| 08:08-134 | parcial  | MultiInstanceLoopCharacteristics.behavior (L9256)                                         | PG/RunCollections.java:57 `if (collection.finished()) {`; PG/RunCollections.java:59 `finish(flow, place, resultOf(place.step(), collection));`                                                        | Só existe o comportamento de All, sem o atributo behavior; faltam None, One e Complex e o lançamento de eventos.                                                                                                                                             | 10.8        |
| 08:08-135 | ausente  | MultiInstanceLoopCharacteristics.behavior=None (L9260)                                    | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                          | A conclusão de um item só registra StepResolved; não há behavior None nem evento lançado.                                                                                                                                                                    | 10.8        |
| 08:08-136 | ausente  | MultiInstanceLoopCharacteristics.behavior=One (L9263)                                     | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                          | A primeira conclusão não se distingue das demais; não há behavior One nem evento lançado.                                                                                                                                                                    | 10.8        |
| 08:08-137 | atendido | MultiInstanceLoopCharacteristics.behavior=All (L9265)                                     | PG/RunCollections.java:57 `if (collection.finished()) {`; PG/RunCollections.java:59 `finish(flow, place, resultOf(place.step(), collection));`                                                        | nada                                                                                                                                                                                                                                                         | 10.4        |
| 08:08-138 | ausente  | MultiInstanceLoopCharacteristics.behavior=Complex (L9267)                                 | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                          | Não há behavior Complex nem as complexBehaviorDefinitions.                                                                                                                                                                                                   | 10.8        |
| 08:08-139 | ausente  | MultiInstanceLoopCharacteristics.behavior=None ou One (evento padrão) (L9270)             | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollection.java:20 `public record RunCollection(List<Object> items, int nextIndex,`                         | Não há sinal padrão lançado em None e One, nem dado de execução que ele carregue.                                                                                                                                                                            | 10.8        |
| 08:08-140 | ausente  | BoundaryEvent em atividade multi-instância (L9273)                                        | PG/NodeTypes.java:260 `false);`; PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExcept...`                                                                  | O Para cada não aceita evento de borda e não lança evento. As bordas de hoje são só erro e tempo.                                                                                                                                                            | 10.8        |
| 08:08-141 | ausente  | MultiInstanceLoopCharacteristics.complexBehaviorDefinition (L9276)                        | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                             | Não há a lista complexBehaviorDefinition.                                                                                                                                                                                                                    | 10.8        |
| 08:08-142 | ausente  | MultiInstanceLoopCharacteristics.completionCondition (L9278)                              | PG/RunCollection.java:42 `return done == items.size();`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                                                     | O bloco só termina com todos os itens concluídos; não há condição que encerre antes e cancele os restantes.                                                                                                                                                  | 10.7        |
| 08:08-143 | ausente  | MultiInstanceLoopCharacteristics.oneBehaviorEventRef (L9280)                              | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                             | Não há oneBehaviorEventRef.                                                                                                                                                                                                                                  | 10.8        |
| 08:08-144 | ausente  | MultiInstanceLoopCharacteristics.noneBehaviorEventRef (L9282)                             | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                             | Não há noneBehaviorEventRef.                                                                                                                                                                                                                                 | 10.8        |
| 08:08-145 | parcial  | MultiInstanceActivity (instância externa e internas) (L9285)                              | PG/RunCollection.java:20 `public record RunCollection(List<Object> items, int nextIndex,`; PG/RunCollection.java:21 `Map<String, Integer> openItems, List<Map<String, Object>> r...`                  | O motor guarda a instância externa (a coleção) e as internas (fichas abertas). Faltam os atributos da Tabela 10.30 nas expressões e na tela, que só mostra concluídos e total.                                                                               | 10.1        |
| 08:08-146 | parcial  | MultiInstanceActivity.loopCounter (instância interna) (L9295)                             | PG/RunCollection.java:53 `open.put(tokenId, nextIndex);`; PG/RunOpenSteps.java:93 `return new RunOpenStep.Item(index, collection.items().get(i...`                                                    | Cada instância tem a posição do item, a partir de zero, que a tela mostra a partir de 1. Não há loopCounter legível pela instância.                                                                                                                          | 10.1        |
| 08:08-147 | parcial  | MultiInstanceActivity.numberOfInstances (instância externa) (L9299)                       | PG/RunProgress.java:30 `new RunProgress(collection.done(), collection.items().size(...`; PG/RunCollection.java:20 `public record RunCollection(List<Object> items, int nextIndex,`                    | O total de itens aparece no andamento, mas nenhuma expressão o lê.                                                                                                                                                                                           | 10.1        |
| 08:08-148 | parcial  | MultiInstanceActivity.numberOfActiveInstances (instância externa) (L9302)                 | PG/RunCollection.java:21 `Map<String, Integer> openItems, List<Map<String, Object>> r...`; PG/RunCollections.java:70 `while (opening.hasNext() && opening.openItems().size() < li...`                 | O motor guarda as fichas abertas, e a tela lista os itens em curso; falta numberOfActiveInstances como número legível.                                                                                                                                       | 10.1        |
| 08:08-149 | atendido | MultiInstanceActivity.numberOfActiveInstances (limites) (L9305)                           | PG/RunCollections.java:70 `while (opening.hasNext() && opening.openItems().size() < li...`; PG/RunCollections.java:71 `opening = opening.opened(flow.open(place).id());`                              | nada                                                                                                                                                                                                                                                         | 10.1        |
| 08:08-150 | parcial  | MultiInstanceActivity.numberOfCompletedInstances (instância externa) (L9308)              | PG/RunCollection.java:22 `int done) {`; PG/RunProgress.java:30 `new RunProgress(collection.done(), collection.items().size(...`                                                                       | A contagem de concluídos existe e aparece no andamento; nenhuma expressão a lê.                                                                                                                                                                              | 10.1        |
| 08:08-151 | ausente  | MultiInstanceActivity.numberOfTerminatedInstances (instância externa) (L9311)             | PG/RunCollection.java:20 `public record RunCollection(List<Object> items, int nextIndex,`; PG/RunCollection.java:21 `Map<String, Integer> openItems, List<Map<String, Object>> r...`                  | Não há instância terminada (cancelada) nem a contagem dela.                                                                                                                                                                                                  | 10.7        |
| 08:08-152 | ausente  | MultiInstanceActivity (invariante dos contadores) (L9313)                                 | PG/RunCollection.java:20 `public record RunCollection(List<Object> items, int nextIndex,`; PG/RunCollection.java:21 `Map<String, Integer> openItems, List<Map<String, Object>> r...`                  | Não há contagem de terminadas, e os itens ainda não abertos ficam fora da soma: concluídos mais abertos é menor que o total até o último abrir.                                                                                                              | 10.7        |
| 08:08-153 | ausente  | ComplexBehaviorDefinition (L9321)                                                         | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                          | Não há ComplexBehaviorDefinition.                                                                                                                                                                                                                            | 10.8        |
| 08:08-154 | ausente  | ComplexBehaviorDefinition (L9324)                                                         | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                             | Não há ComplexBehaviorDefinition com os atributos de BaseElement e os dele.                                                                                                                                                                                  | 10.8        |
| 08:08-155 | ausente  | ComplexBehaviorDefinition.condition (L9335)                                               | PG/RunCollections.java:57 `if (collection.finished()) {`; PG/RunExpressions.java:52 `static Scope scopeOf(RunLevel level, String scope,`                                                              | Não há a condição do comportamento complexo.                                                                                                                                                                                                                 | 10.8        |
| 08:08-156 | ausente  | ComplexBehaviorDefinition.event (L9337)                                                   | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:260 `false);`                                                                                   | Não há o ImplicitThrowEvent do comportamento complexo, nem borda que o capture.                                                                                                                                                                              | 10.8        |
| 08:08-235 | parcial  | Loop Activity (StandardLoopCharacteristics) (L20117)                                      | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`                           | A repetição em sequência é desenhada com o Laço em volta das atividades; não há invólucro de uma atividade interna.                                                                                                                                          | 10.3        |
| 08:08-236 | parcial  | Loop Activity (condição) (L20120)                                                         | PG/RunSettle.java:155 `if (!RunRules.decideByRule(flow, place)) {`; PG/RunRules.java:154 `if (Boolean.TRUE.equals(result.value())) {`                                                                 | A condição que faz repetir é a de uma Decisão no ciclo; a atividade não a tem.                                                                                                                                                                               | 10.3        |
| 08:08-237 | parcial  | Loop Activity (testBefore) (L20121)                                                       | PG/RunSettle.java:155 `if (!RunRules.decideByRule(flow, place)) {`; PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`                                            | Laço testado antes ou depois sai só da posição da decisão no desenho; falta testBefore.                                                                                                                                                                      | 10.3        |
| 08:08-238 | parcial  | Loop Activity (loopMaximum) (L20122)                                                      | PG/NodeTypes.java:247 `fields(DESCRIPTION, OPTIONAL, MAX_PASSES, REQUIRED), false,`; PG/LoopPasses.java:10 `public static final int MAX = 100;`                                                       | O máximo é obrigatório e vai até 100. O ciclo sem Laço não publica, e um avanço só de passos automáticos para em 1.000: falta o laço sem teto.                                                                                                               | 10.10       |
| 08:08-239 | parcial  | Loop Activity (padrão de workflow) (L20125)                                               | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/RunSettle.java:111 `int pass = flow.passes(place.ref()) + 1;`                                              | O laço estruturado só sai da composição de Decisão e Laço, sem garantia de entrada e saída únicas.                                                                                                                                                           | 10.3        |
| 08:08-240 | parcial  | Multiple Instances Activity (L20129)                                                      | PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`; PG/RunCollections.java:70 `while (opening.hasNext() && opening.openItems().size() < li...`                             | O Para cada gera instâncias de uma tarefa de pessoa. Falta envolver qualquer atividade, inclusive subprocesso e chamada; o endereço da etapa não distingue instâncias.                                                                                       | 10.6        |
| 08:08-241 | parcial  | MI (isSequential) (L20132)                                                                | PG/ConcurrentItems.java:10 `public static final int MIN = 1;`; PG/ConcurrentItems.java:11 `public static final int MAX = 10;`                                                                         | Sequencial é o teto 1, e a paralela vai até 10 abertas; falta isSequential com a paralela plena.                                                                                                                                                             | 10.4        |
| 08:08-242 | parcial  | MI (origem do número de instâncias) (L20133)                                              | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunCollections.java:31 `openNext(flow, place, RunCollection.of(items)));`                                                  | Só a cardinalidade da coleção vale; falta a expressão inteira loopCardinality.                                                                                                                                                                               | 10.4        |
| 08:08-243 | atendido | MI (avaliação do número) (L20137)                                                         | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunCollections.java:31 `openNext(flow, place, RunCollection.of(items)));`                                                  | nada                                                                                                                                                                                                                                                         | 10.4        |
| 08:08-244 | atendido | MI, isSequential=true (L20137)                                                            | PG/RunCollections.java:70 `while (opening.hasNext() && opening.openItems().size() < li...`; PG/RunCollections.java:71 `opening = opening.opened(flow.open(place).id());`                              | nada                                                                                                                                                                                                                                                         | 10.4        |
| 08:08-245 | parcial  | MI, isSequential=false (L20138)                                                           | PG/RunCollections.java:70 `while (opening.hasNext() && opening.openItems().size() < li...`; PG/RunCollections.java:71 `opening = opening.opened(flow.open(place).id());`                              | Na paralela abrem no máximo 10 por vez, e as demais esperam vaga; falta gerar todas. A lista de origem aceita até 100 itens.                                                                                                                                 | 10.2        |
| 08:08-246 | ausente  | MI completionCondition (L20141)                                                           | PG/RunCollection.java:42 `return done == items.size();`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                                                     | A cada conclusão o motor só confere se todos terminaram; não avalia condição nem cancela instâncias.                                                                                                                                                         | 10.7        |
| 08:08-247 | parcial  | MI behavior (L20145)                                                                      | PG/RunCollections.java:57 `if (collection.finished()) {`; PG/RunCollections.java:59 `finish(flow, place, resultOf(place.step(), collection));`                                                        | Só o equivalente a all; faltam none, one e complex.                                                                                                                                                                                                          | 10.8        |
| 08:08-248 | ausente  | MI behavior=none (execução) (L20147)                                                      | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:61 `flow.keepCollection(place.ref(), openNext(flow, place, coll...`                        | Nenhuma conclusão lança evento.                                                                                                                                                                                                                              | 10.8        |
| 08:08-249 | ausente  | MI behavior=one (execução) (L20148)                                                       | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:61 `flow.keepCollection(place.ref(), openNext(flow, place, coll...`                        | A primeira conclusão não lança evento.                                                                                                                                                                                                                       | 10.8        |
| 08:08-250 | atendido | MI behavior=all (execução) (L20149)                                                       | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                          | nada                                                                                                                                                                                                                                                         | 10.4        |
| 08:08-251 | ausente  | MI behavior=complex (execução) (L20150)                                                   | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:57 `if (collection.finished()) {`                                                          | Nenhuma definição é consultada na conclusão.                                                                                                                                                                                                                 | 10.8        |
| 08:08-252 | ausente  | MultiInstanceLoopCharacteristics.noneEvent e oneEvent (associações) (L20152)              | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                             | Não há as referências noneEvent e oneEvent.                                                                                                                                                                                                                  | 10.8        |
| 08:08-253 | ausente  | MI behavior=none/one (dados do evento) (L20154)                                           | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollection.java:20 `public record RunCollection(List<Object> items, int nextIndex,`                         | Não há evento que carregue os atributos de execução da multi-instância.                                                                                                                                                                                      | 10.8        |
| 08:08-254 | ausente  | MultiInstanceLoopCharacteristics.complexBehaviorDefinition (13.2.7) (L20160)              | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/NodeTypes.java:259 `MAX_CONCURRENCY, REQUIRED, FIELDS, OPTIONAL),`                                             | Não há a associação com várias definições, cada uma com condição e ImplicitThrowEvent.                                                                                                                                                                       | 10.8        |
| 08:08-255 | ausente  | MI behavior=complex (avaliação) (L20162)                                                  | PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`; PG/RunCollections.java:61 `flow.keepCollection(place.ref(), openNext(flow, place, coll...`                        | Nenhuma condição é avaliada na conclusão, e nenhuma conclusão lança eventos.                                                                                                                                                                                 | 10.8        |
| 08:08-256 | ausente  | MI behavior=complex (captura na borda) (L20165)                                           | PG/NodeTypes.java:260 `false);`; PC/domain/model/NodeRules.java:145 `if (parent.isPresent() && parent.get().type().acceptsExcept...`                                                                  | O Para cada não aceita borda, e não há captura do que a multi-instância lança.                                                                                                                                                                               | 10.8        |
| 08:08-257 | ausente  | MI (contexto das expressões) (L20169)                                                     | PG/RunExpressions.java:52 `static Scope scopeOf(RunLevel level, String scope,`; PG/RunExpressions.java:63 `return new Scope(steps, input);`                                                           | Não há contexto com os atributos de instância, as coleções e os itens da multi-instância.                                                                                                                                                                    | 10.8        |
| 08:08-258 | atendido | MI orientada a coleção (L20174)                                                           | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunCollections.java:31 `openNext(flow, place, RunCollection.of(items)));`                                                  | nada                                                                                                                                                                                                                                                         | 10.4        |
| 08:08-259 | parcial  | MI: DataObject de entrada -> loopDataInput (L20175)                                       | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunCollections.java:31 `openNext(flow, place, RunCollection.of(items)));`                                                  | A coleção vem do dado de uma etapa anterior por caminho; não há Data Object no escopo ligado por DataInputAssociation.                                                                                                                                       | 10.12       |
| 08:08-261 | atendido | MI: número de instâncias pela coleção (L20178)                                            | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunCollections.java:31 `openNext(flow, place, RunCollection.of(items)));`                                                  | nada                                                                                                                                                                                                                                                         | 10.4        |
| 08:08-262 | parcial  | MI: loopDataInput -> inputDataItem -> instância (L20181)                                  | PG/RunOpenSteps.java:93 `return new RunOpenStep.Item(index, collection.items().get(i...`; PG/RunCollection.java:53 `open.put(tokenId, nextIndex);`                                                    | O item chega à instância como informação mostrada; falta o inputDataItem no escopo da atividade externa, passado à instância por DataInputAssociation.                                                                                                       | 10.5        |
| 08:08-263 | parcial  | MI: extração e transformação (L20183)                                                     | PG/RunCollections.java:25 `List<Object> items = itemsOf(flow, place);`; PG/RunExpressions.java:103 `if (!one.ok() \|\| one.value() instanceof Boolean) {`                                             | A extração é fixa: cada item simples da lista. Não há atribuição nem transformação de dado por instância.                                                                                                                                                    | 10.5        |
| 08:08-264 | parcial  | MI: saída de cada instância (L20187)                                                      | PG/RunCollections.java:107 `for (StepField field : step.fields()) {`; PG/RunCollections.java:113 `column.add(value);`                                                                                 | O que cada instância concluída preenche vira o valor do item na saída; falta o outputDataItem alimentado por DataOutputAssociation.                                                                                                                          | 10.5        |
| 08:08-265 | atendido | MI: agregação em loopDataOutput (L20189)                                                  | PG/RunCollection.java:62 `filled.set(index, Collections.unmodifiableMap(new LinkedHas...`; PG/RunCollections.java:107 `for (StepField field : step.fields()) {`                                       | nada                                                                                                                                                                                                                                                         | 10.5        |
| 08:08-266 | parcial  | MI: loopDataOutput -> DataObject do processo (L20191)                                     | PG/RunCollections.java:78 `flow.keep(place.ref(), RunStepData.of(values, null, null));`; PG/RunCollections.java:79 `flow.depart(place, place.step().firstExit());`                                    | A coleção de saída fica como dado do bloco no nível; falta o Data Object no escopo do processo ligado por DataOutputAssociation.                                                                                                                             | 10.12       |
| 08:08-267 | atendido | MI: visibilidade da coleção de saída (L20194)                                             | PG/RunCollections.java:57 `if (collection.finished()) {`; PG/RunCollections.java:59 `finish(flow, place, resultOf(place.step(), collection));`                                                        | nada                                                                                                                                                                                                                                                         | 10.5        |
| 08:08-269 | parcial  | MI (padrões de workflow) (L20200)                                                         | PG/NodeTypes.java:245 `return new NodeType(NodeKind.LOOP, NodeCategory.GATEWAYS, I...`; PG/RunSettle.java:111 `int pass = flow.passes(place.ref()) + 1;`                                              | O laço é só composto, e o Para cada espera todos os itens, sem condição de conclusão nem cancelamento das restantes, e só como tarefa de pessoa.                                                                                                             | 10.11       |
| 09:09-057 | ausente  | SubProcess embutido + MultiInstanceLoopCharacteristics (L10000)                           | PG/NodeTypes.java:274 `OPTIONAL, OUTPUTS, OPTIONAL, DATA_INPUTS, OPTIONAL, DATA_OU...`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                   | O subprocesso não aceita MultiInstanceLoopCharacteristics, então não declara Data Input e Data Output por meio dela. Hoje ele declara entradas e saídas direto (dataInputs e dataOutputs).                                                                   | 10.12       |
| 10:10-048 | ausente  | ImplicitThrowEvent (L11050)                                                               | PG/RunEffect.java:20 `public sealed interface RunEffect {`; PG/RunCollections.java:53 `flow.addEffect(new RunEffect.StepResolved(place.ref(),`                                                        | Não há ThrowEvent nem o ImplicitThrowEvent, o evento sem símbolo das atividades multi-instância.                                                                                                                                                             | 10.8        |
