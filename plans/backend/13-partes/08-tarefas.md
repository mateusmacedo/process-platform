# Entrega 13, parte 8 (#163): tarefas de serviço, envio, recebimento, usuário, manual, script e regra de negócio

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado. O desenho se apoia na base da parte 1 (declarações do processo no documento e no grafo, definição de evento, catálogo de nós 6 e semântica 4).

## Escopo revisto em 25/12/2026

O mantenedor trocou o critério da entrega: em vez da especificação inteira, vale o uso prático em processos internos de empresas. A entrega 13 termina na primeira etapa. A segunda etapa e o que saiu estão na milestone "BPMN: próximas etapas". O desenho abaixo continua valendo como referência; onde ele pede mais do que esta tabela, vale a tabela.

| Fatia | Nome                                                    | Situação       | Pontos | O que fica, ou por que saiu                                                                                                                                                                                               |
| ----- | ------------------------------------------------------- | -------------- | -----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 8.2   | Dados do processo na tarefa de usuário                  | Primeira etapa |      8 | Quem aprova vê o pedido inteiro sem abrir outra tela. Hoje a pessoa vê só os campos com os valores iniciais; os dados do processo ficam no cartão e na execução (D16 da parte 8). Pedido de compra, admissão, reclamação. |
| 8.5   | Script Task em CEL                                      | Primeira etapa |      8 | Calcular total, prazo ou alçada entre etapas sem chamar serviço.                                                                                                                                                          |
| 8.6   | Implementação, indicadores e canal do envio             | Primeira etapa |      2 | Fica: tirar da tela o canal de envio que nada envia. Sai: `implementation` formal e indicador.                                                                                                                            |
| 8.7   | Send e Receive Task com Message                         | Primeira etapa |      5 | Enviar e receber mensagem com dados: resposta do fornecedor, retorno do cliente.                                                                                                                                          |
| 8.8   | Service Task sobre Operation e fault                    | Primeira etapa |      5 | Tarefa de serviço que usa uma operação de contrato importado, com o erro do serviço tratado no desenho. É o que dá uso aos contratos.                                                                                     |
| 8.1   | Envelope preenchido no Enviar mensagem                  | Segunda etapa  |      1 | Quem lê o desenho distingue enviar de receber.                                                                                                                                                                            |
| 8.10  | Business Rule Task com motor externo                    | Segunda etapa  |      3 | Fica o bloco Regra de negócio, ligado à tabela da 8.11. Sai o motor externo: uma tarefa de serviço já o chama.                                                                                                            |
| 8.11  | Motor de regras da plataforma (DMN) e editor de tabelas | Segunda etapa  |     21 | "Até R$ 5 mil o gestor aprova; acima, a diretoria." Regra que a área de negócio muda sem redesenhar o processo.                                                                                                           |
| 8.3   | Tarefa abstrata                                         | Fora           |      - | A Etapa já cumpre o papel. Na importação, a tarefa sem tipo vira Etapa.                                                                                                                                                   |
| 8.4   | Tarefa manual                                           | Fora           |      - | A tarefa humana sem campos já é "faça isto e marque como feito". Na importação, vira tarefa humana.                                                                                                                       |
| 8.9   | Estado da instância da Activity                         | Fora           |      - | A tela da execução já mostra a situação de cada etapa. Perde-se o ciclo de vida formal da Figura 13.2.                                                                                                                    |
| 8.12  | Fecho com as outras partes                              | Fora           |      - | Fecho dos 100%.                                                                                                                                                                                                           |

## 1. Resumo

- Requisitos da parte: 103. Ausentes: 32. Parciais: 45. Atendidos: 26. A lista de 24/12 dizia 31, 46 e 26: o 08:08-203 passou de parcial a ausente por releitura, sem mudança de código, porque é o mesmo requisito do 07:07-243.
- O que existe: Etapa, Tarefa humana, Aprovação, Tarefa automatizada e Enviar mensagem; atividades de catálogo HTTP e e-mail; caixa de tarefas com assumir, reatribuir e decidir.
- O que não existe: Manual Task, Script Task, Business Rule Task, a Task abstrata (a que conclui na ativação), a Receive Task (nasce na parte 1, F4), o atributo implementation e o state da instância da Activity.
- Divisão: 12 fatias, soma de 87 pontos (84 antes da observabilidade), contra os 13 registrados para a parte (D20).
- Começam já, sem arquivo do primeiro pacote da parte 1: só a 8.1. A 8.2 pode ser escrita já e toca um método em Semantics.java. A 8.12 também não toca, mas é a última.
- O plano diz que a parte 8 depende só da parte 1. Para fechar os 103 requisitos ela depende também das partes 2, 6, 9, 10, 13, 14 e 18 (seção 5.1).
- 26 decisões; 16 pedem o mantenedor e estão marcadas na seção 3.
- Observabilidade: acrescentada em 24/12/2026, depois da cobrança do mantenedor. Está na seção 4.11, num item de cada fatia e nas decisões D22 a D26.

| Fatia | Título                                                  |    Requisitos | Execução (suíte) | Pontos | Depende de                                                                                                                | Arquivos da parte 1 |
| ----- | ------------------------------------------------------- | ------------: | ---------------: | -----: | ------------------------------------------------------------------------------------------------------------------------- | ------------------- |
| 8.1   | Envelope preenchido no Enviar mensagem                  |             3 |                0 |      1 | nada                                                                                                                      | não                 |
| 8.2   | Dados do processo na tarefa de usuário                  |             7 |                2 |      8 | D16 e D19; a F1 (#179) entrar, só para o número de semântica                                                              | sim                 |
| 8.3   | Tarefa abstrata                                         |             9 |                2 |      5 | D04; a F1 na main                                                                                                         | sim                 |
| 8.4   | Tarefa manual                                           |             6 |                4 |      8 | D02; a F1 na main                                                                                                         | sim                 |
| 8.5   | Script Task em CEL                                      |             9 |                5 |      8 | D07 e D08; a F1 na main (o Error capturável)                                                                              | sim                 |
| 8.6   | Implementação, indicadores e canal do envio             |            10 |                2 |      5 | D05, D06 e D18; a F4 (#182), pelo receive-task; a fatia 9.8 da parte 9, pelo implementation da User Task                  | sim                 |
| 8.7   | Send e Receive Task com Message                         |            16 |                6 |      5 | a F4 (#182) e a F5 (#183); D13                                                                                            | sim                 |
| 8.8   | Service Task sobre Operation e fault                    |            14 |                4 |      5 | a F7 (#185), a F4 e a F1; D15                                                                                             | sim                 |
| 8.9   | Estado da instância da Activity                         |             6 |                4 |      8 | D17; a F1; as fatias 9.1 e 9.5 da parte 9 (raiz atividades); a fatia F13 da parte 15, se entrar antes                     | sim                 |
| 8.10  | Business Rule Task com motor externo                    |             5 |                2 |      8 | D09; a F1 (erro); o implementation da 8.6                                                                                 | sim                 |
| 8.11  | Motor de regras da plataforma (DMN) e editor de tabelas |             5 |                0 |     21 | D09 a D12; a F1 (declarações e diálogo Definições); a 8.10                                                                | sim                 |
| 8.12  | Fecho com as outras partes                              |            22 |                0 |      5 | partes 2 (#189 e #190), 6 (#161), 9 (fatias 9.4 e 9.8), 10 (#165), 13 (#168), 14 (#169) e 18 (#173); as fatias 8.3 a 8.11 | não                 |
| Total |                                                         | 103 distintos |               31 |     87 |                                                                                                                           |                     |

Um requisito que aparece em duas fatias conta nas duas linhas; o total é de requisitos distintos.

A observabilidade soma 8,5 pontos às contas das fatias (de 84 para 92,5). A escala do Project é a de Fibonacci (rule `github-tracking`), e cada fatia fica no valor mais próximo da conta dela: só a 8.2 muda, de 5 para 8.

Abreviações de caminho:

| Sigla | Caminho                                                                                       |
| ----- | --------------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`         |
| PGP   | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out`      |
| PGT   | `packages/process-graph/src/test/java/dev/processplatform/process/graph`                      |
| PGF   | `packages/process-graph/src/testFixtures/java/dev/processplatform/process/graph/domain/model` |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`                |
| PCEL  | `packages/process-cel/src/main/java/dev/processplatform/process/cel`                          |
| PCELB | `packages/process-cel`                                                                        |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`                    |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`                     |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                            |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                             |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                        |
| TC    | `apps/backend/task/core/src/main/java/dev/processplatform/task/core`                          |
| TA    | `apps/backend/task/src/main/java/dev/processplatform/task/adapters`                           |
| TQ    | `apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer`                  |
| CT    | `packages/contracts`                                                                          |
| AW    | `apps/backend/activity-worker`                                                                |
| OUT   | `packages/outbox/src/main/java/dev/processplatform/outbox`                                    |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`                  |
| TP    | `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`                |
| RWT   | `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker`                        |
| OBS   | `infra/terraform/modules/observability-stack`                                                 |
| GUIA  | `docs/guides/observabilidade-de-recurso-novo.md`                                              |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                              |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                         |
| QD    | `apps/frontend/backoffice/src/app/(painel)/quadro`                                            |
| SH    | `apps/frontend/backoffice/src/shared`                                                         |
| SCSS  | `apps/frontend/backoffice/src/scss`                                                           |
| NAV   | `apps/frontend/backoffice/src/layout`                                                         |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                            |
| ADR   | `docs/adr`                                                                                    |
| PLAN  | `plans/backend`                                                                               |
| P1    | `tmp/bpmn-13/partes`                                                                          |
| SPEC  | `tmp/bpmn-13/bpmn-spec`                                                                       |

As linhas `L` são do texto da especificação (`SPEC/bpmn-2.0-formal-2011-01-03.txt`). `D9` e `D15` são os desenhos das partes 9 e 15 desta sessão (`09-recursos-e-interacao-humana.md` e `15-processo-raias-instancias.md`, na mesma pasta deste arquivo).

## 2. Conferência do estado na `main`

Como foi feita:

1. A base é a conferência desta parte (`conferencia-08/conferencia.json`): os 103 requisitos, com 360 citações, todas conferidas por script, sem divergência.
2. Para o desenho reli o catálogo e o interpretador (NodeKind, NodeTypes, NodeField, RunStep, RunSettle, RunRules, RunSignals, RunOpenStep, RunExpressions), o documento, o adaptador CEL, o worker do run (despacho, atividade, EffectViews), o task (estado, formulário, contrato), o catálogo de atividades e o painel (notação, símbolo, campos).
3. Na especificação reli os trechos de 10.2.3 (tipos de Task), 10.2.4 (interação humana), 10.3.1 (mapeamentos), 13.2 (ciclo de vida e execução) e o XSD das tarefas.

Ajustes à conferência:

- Ela lista as dependências das partes 2, 9, 10, 14, 15 e 18. Faltam a parte 6, porque o StartQuantity do 07:07-209 é dela (`PLAN/13-requisitos/fluxos-de-sequencia.md:86`), e a parte 13, porque a compensação está nos atributos comuns de 07:07-003 e 07:07-077.
- No texto de 01:01-022 ela chama a Etapa de tarefa abstrata. É o nome do elemento: na execução ela não conclui na ativação (07:07-243).
- Os demais estados e citações dela se confirmaram no que foi relido.

O que sustenta os parciais, por grupo:

| Grupo                 | O que existe                                                            | Citação                                                                                                           | O que falta                                              |
| --------------------- | ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------- |
| Tipos de tarefa       | Etapa, Tarefa humana, Aprovação, automatizada e envio                   | `PG/NodeKind.java:11`; `PG/NodeTypes.java:132`; `PG/NodeTypes.java:176`                                           | abstrata, manual, script, regra de negócio e recebimento |
| Quem resolve          | a Etapa conclui por ação de uma pessoa                                  | `PG/RunStep.java:50`; `PG/RunStep.java:131`                                                                       | concluir na ativação                                     |
| Passagem automática   | etapa sem resolução é atravessada                                       | `PG/RunSettle.java:96`; `PG/RunSettle.java:164`                                                                   | já serve à Tarefa abstrata                               |
| Atividade do catálogo | a tarefa automatizada e o envio rodam no worker Go                      | `PG/ActivityBlocks.java:21`; `RW/adapters/in/engine/InterpreterWorkflow.java:1583`                                | implementation, Operation e fault como Error             |
| Documento             | leitor e gravador percorrem o enum de campos                            | `PD/DocumentReader.java:94`; `PD/DocumentWriter.java:116`                                                         | campo novo de tipo já existente não muda o leitor        |
| Expressões            | CEL dentro do interpretador, sem teto no run                            | `RW/adapters/in/engine/RunInterpreter.java:33`; `PG/RunExpressions.java:76`; `PCEL/CelExpressionEngine.java:64`   | script que devolve um mapa, com teto próprio             |
| Tarefa de pessoa      | estados do task e nodeKind fechado no contrato                          | `TC/domain/model/TaskState.java:13`; `CT/schemas/task.dispatched.v1.json:149`; `RC/domain/model/TaskForm.java:58` | tipo manual-task e dados do escopo                       |
| Tela                  | mesmo envelope para envio e captura; dados só no card e na execução     | `FE/block-symbol.tsx:14`; `FE/block-symbol.tsx:15`; `QD/details/process-data-section.tsx:18`                      | envelope preenchido e dados na tarefa                    |
| Borda                 | envio, Etapa e "para cada" não aceitam; a da automatizada nunca dispara | `PC/domain/model/NodeRules.java:149`; `P1/02-eventos-de-borda.md:74`                                              | parte 2                                                  |
| Suíte                 | 5 dos 31 requisitos de execução da parte têm caso                       | `PGT/conformance/TaskCases.java:36`                                                                               | 26 casos                                                 |

## 3. Decisões

As citações de código estão no formato sigla/arquivo:linha. `P1` é a pasta dos desenhos das partes 1 a 5.

### 3.1 Pontos em que o texto da especificação pede decisão (9 pontos, 4 decisões)

#### D01. 07:07-088, 07:07-103 e 07:07-122: grafia de ##webService

- **Questão:** As tabelas escrevem o padrão como ##webService e a lista de valores válidos como ##WebService; o XSD usa ##WebService.
- **Opções:**
  - A. Gravar ##WebService, como o XSD, e aceitar ##webService na leitura. Ganha: um valor só no documento, igual ao do XSD que a importação (parte 20) lê. Perde: diverge da grafia das três tabelas.
  - B. Gravar ##webService, como as tabelas. Ganha: segue o texto das tabelas. Perde: um XML exportado não passa no XSD.
  - C. Aceitar só ##WebService e recusar a outra. Ganha: uma regra só. Perde: recusa um documento que segue a tabela.
- **Escolhida:** A (recomendada).
- **Por quê:** O XSD é a forma de intercâmbio, e a diferença é só de maiúscula.
- **Fonte:** L7844; L7904; L9542; L9602; L9616.

#### D02. 07:07-143, 07:07-240 e 08:08-200: como a Manual Task executa

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O capítulo 10 diz que o motor não acompanha o início nem a conclusão. O capítulo 13 diz que a tarefa é distribuída à pessoa ou ao grupo e conclui quando o trabalho é feito. A definição de 24/12 não aceita elemento só conceitual.
- **Opções:**
  - A. Sempre com confirmação: a instrução vira uma tarefa na caixa da pessoa ou do grupo, sem assumir, prazo, prioridade nem campos, e o fluxo segue quando alguém marca "Concluído". Ganha: um caminho só; cumpre 07:07-240 e 08:08-200. Perde: o motor acompanha a conclusão, o que o 07:07-143 nega.
  - B. Sempre sem acompanhamento: a instrução é entregue como aviso e o fluxo segue na ativação. Ganha: cumpre 07:07-141 e 07:07-143. Perde: contraria "quando o trabalho é feito, ela conclui", e o passo seguinte pode rodar antes do trabalho.
  - C. Os dois, escolhidos no bloco ("Acompanhar a conclusão", ligado por padrão): ligado é a opção A, desligado é a B. Ganha: as duas passagens da especificação têm comportamento que executa. Perde: um atributo que o BPMN não tem (extensão da plataforma) e dois caminhos para testar.
- **Escolhida:** C (recomendada).
- **Por quê:** Nenhum dos dois comportamentos sozinho atende os três requisitos, e nenhum requisito sai do escopo. O padrão com confirmação não deixa o fluxo andar sem o trabalho.
- **Fonte:** L8095; L20034; L8084; lista da parte, 07:07-143 e 07:07-240.

#### D03. 07:07-144: "The User Task" no texto da Manual Task

- **Questão:** O parágrafo do diagrama da Manual Task fala em "The User Task" e diz que ela não tem atributos a mais, o que briga com a Table 10.13.
- **Opções:**
  - A. Tratar como erro de redação: a Manual Task não ganha atributos BPMN além dos de Activity; o "Acompanhar a conclusão" da D02 é extensão da plataforma. Ganha: coincide com o XSD, que estende tTask sem conteúdo. Perde: nada.
  - B. Dar à Manual Task os atributos da User Task (implementation e renderings). Ganha: segue a figura que o texto parece citar. Perde: contradiz "neither executed by nor managed by".
- **Escolhida:** A (recomendada).
- **Por quê:** O XSD de manualTask estende tTask sem acrescentar nada.
- **Fonte:** L8106; L8084.

#### D04. 07:07-243 e 08:08-203: a Etapa e a Abstract Task

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A Abstract Task conclui na ativação. Hoje a Etapa, que o painel apresenta como "Tarefa", espera uma pessoa e é o tipo padrão do editor.
- **Opções:**
  - A. Tipo novo "Tarefa abstrata" (abstract-task), que conclui na ativação. A Etapa continua esperando uma pessoa e passa a ser mostrada como adaptação de Tarefa de usuário sem responsável. Ganha: rascunhos, versões publicadas e testes não mudam; o task de um XML importado tem destino fiel. Perde: dois blocos parecidos, e a Etapa muda de marcador na notação.
  - B. A Etapa passa a concluir sozinha nas versões publicadas depois (número de semântica novo), com aviso na publicação e botão para converter em Tarefa de usuário. Ganha: um bloco por elemento. Perde: um rascunho republicado muda de comportamento; 37 arquivos de teste e fixtures da process-graph montam a Etapa como espera de pessoa (busca por task( e NodeKind.TASK).
  - C. Um campo no bloco ("espera uma pessoa"). Ganha: sem tipo novo. Perde: o tipo do elemento passa a depender de um atributo que o BPMN não tem.
- **Escolhida:** A (recomendada).
- **Por quê:** Segue a parte 1, que mantém os tipos atuais e acrescenta os novos, e não muda o que as pessoas já desenharam.
- **Fonte:** L20041; `PG/NodeKind.java:11`; `PG/NodeKind.java:58`; `FE/model/block-notation.ts:91`; `PG/RunStep.java:50`; `PGF/RunGraphs.java:13`; `P1/01-mensagens-sinais-erros.md:367`.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D05. O que o implementation faz (01:01-346, 07:07-083, 088, 103, 122, 131)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O atributo diz a tecnologia usada para enviar e receber as Messages ou para implementar a tarefa. Hoje a tecnologia vem do tipo de conexão da atividade do catálogo.
- **Opções:**
  - A. Conferido: cada versão de atividade do catálogo declara a sua tecnologia (http.request: ##WebService; email.send: um URI da plataforma para e-mail), o editor preenche o bloco, e a publicação recusa o bloco cujo implementation não combina com a atividade ou com a Operation. Ganha: o atributo escolhe e confere a tecnologia, e a versão publicada não declara o que não roda. Perde: campo novo no contrato de atividade.
  - B. Só gravado e exibido. Ganha: nada novo. Perde: fica conceitual.
  - C. O motor escolhe o conector pelo URI na hora de executar. Ganha: o atributo passa a mandar na execução. Perde: duas formas de escolher a mesma coisa, porque a atividade já escolhe o conector.
- **Escolhida:** A (recomendada).
- **Por quê:** É o único que dá efeito ao atributo sem duplicar o catálogo de atividades. ##unspecified aceita qualquer atividade; ##WebService só atividade de serviço web; outro URI só o que a atividade declara. No documento sem o atributo vale o que o editor preencheria, e o salvamento grava o valor.
- **Fonte:** L7844; `ADR/0044-atividades-automaticas-e-conectores-no-worker-go.md:15`; `CT/activities/email.send.v1.json:6`; `CT/activities/http.request.v1.json:6`; `PG/ActivityType.java:20`.

#### D06. Canais sem atividade no Enviar mensagem (01:01-153)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Sem atividade escolhida, o editor oferece Canal (e-mail, SMS, mensageria e aviso), Destinatário e Conteúdo. A publicação exige atividade, e só a de e-mail existe.
- **Opções:**
  - A. O editor deixa de oferecer Canal, Destinatário e Conteúdo nos rascunhos; o canal passa a ser o da atividade ou da Message; as versões antigas continuam lendo os campos. Ganha: a tela não oferece o que não roda. Perde: quem queria SMS não vê a opção.
  - B. Criar atividades de SMS, mensageria e aviso no aplicativo. Ganha: mais canais de verdade. Perde: três conectores e o custo deles, que o BPMN não pede.
  - C. Manter os campos como descrição. Ganha: nada muda. Perde: a tela continua oferecendo canal que nada envia.
- **Escolhida:** A (recomendada).
- **Por quê:** O requisito é o do elemento sendTask, e não de canais; o que a tela oferece precisa executar.
- **Fonte:** `PG/ActivityRules.java:88`; `FE/properties/block-fields.tsx:74`; `FE/properties/block-fields.tsx:203`; `FE/model/fields.ts:70`.

#### D07. Linguagem do Script Task (07:07-132, 136, 137, 242, 08:08-202; subprocessos-chamadas-transacoes#47 e 07-258)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O texto não fixa linguagem: pede um mime-type em scriptFormat e um script que o motor saiba interpretar. Não há motor de script no repositório além da CEL.
- **Opções:**
  - A. CEL, que o repositório já executa, com cel.bind: o script é uma expressão que devolve um mapa com os campos do resultado; scriptFormat text/x-cel. Ganha: nenhuma dependência nova, determinística, sem ambiente isolado para operar e a mesma linguagem das condições. Perde: não é imperativa (sem laço nem atribuição), e não há MIME registrado conferido para a CEL.
  - B. JavaScript (text/javascript) com GraalJS (org.graalvm.polyglot:js-community 25.6.5.1) ou Rhino (1.9.3), numa atividade do worker. Ganha: linguagem conhecida. Perde: dependência nova, limite de CPU e de memória e isolamento para operar.
  - C. Starlark (google/starlark-go) ou JavaScript em Go (dop251/goja) no activity-worker. Ganha: o Starlark é isolado por desenho. Perde: a regra sai do Java e vira atividade remota.
- **Escolhida:** A (recomendada).
- **Por quê:** Atende o texto sem dependência nova. O script lê etapas e entrada (e os Data Inputs quando a parte 14 os criar) e escreve os campos do resultado do bloco. Outro scriptFormat: o rascunho aceita e a publicação recusa com o motivo.
- **Fonte:** L8043; L8069; `ADR/0019-dados-entre-etapas-e-expressoes-em-cel.md:20`; `RW/adapters/in/engine/RunInterpreter.java:33`; `PCELB/build.gradle:17`; `PCELB/build.gradle:10`; `ADR/0027-linguagens-do-backend-de-processos.md:15`; o jar dev.cel:cel 0.13.1 do cache do Gradle traz o CelBindingsExtensions (cel.bind); maven-metadata.xml de repo1.maven.org e api.github.com, conferidos em 24/12/2026.

#### D08. Onde o script roda e o que acontece quando ele falha

- **Questão:** O interpretador já avalia a CEL das condições dentro do workflow. O motor de expressão do run não tem teto de tamanho nem de iterações, e a CEL em uso não limita o custo de uma avaliação.
- **Opções:**
  - A. No interpretador puro, como as condições, com teto próprio (proposta: 4.000 caracteres e 10.000 iterações). A falha vira o Error script_error, que a borda de erro captura e que, sem captura, abre incidente. Ganha: sem chamada remota, e a simulação roda o mesmo código. Perde: um script pesado ocupa a tarefa do workflow até o teto.
  - B. Numa atividade do worker. Ganha: fora do workflow. Perde: uma ida ao Temporal por script, e a simulação precisa de outro caminho.
- **Escolhida:** A (recomendada).
- **Por quê:** É o mesmo lugar e a mesma linguagem das condições, e o erro segue o caminho que a parte 1 dá à falha de atividade.
- **Fonte:** `PG/RunRules.java:51`; `ADR/0039-modelagem-simulacao-e-publicacao-de-processos.md:18`; `RW/adapters/in/engine/RunInterpreter.java:33`; `PCEL/CelExpressionEngine.java:64`; `PCEL/CelExpressionEngine.java:137`; `P1/01-mensagens-sinais-erros.md:210`; `P1/01-mensagens-sinais-erros.md:222`.

#### D09. Quem executa a Business Rule Task (07:07-127, 241, 08:08-201)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O texto pede um meio de mandar entrada a um Business Rules Engine e receber o resultado, com implementation ##unspecified por padrão. A plataforma não tem motor de regras.
- **Opções:**
  - A. Dois caminhos pelo implementation: ##unspecified usa o motor de regras da plataforma (tabelas de decisão DMN); ##WebService chama um motor externo por atividade do catálogo ou Operation. Ganha: funciona sem terceiro e aceita o motor que a empresa já tenha. Perde: dependência nova e editor de tabela.
  - B. Só o motor externo. Ganha: nenhuma dependência. Perde: sem motor externo nada executa com o padrão ##unspecified, e o Floci não tem um.
  - C. Tabelas próprias avaliadas em CEL. Ganha: sem dependência. Perde: reimplementa um motor de regras, contra a rule reuse-before-build.
- **Escolhida:** A (recomendada).
- **Por quê:** Entrega o elemento em duas fatias: a 8.10 com o motor externo, sem biblioteca nova, e a 8.11 com o da plataforma.
- **Fonte:** L8008; L8035; L20037; `ADR/0027-linguagens-do-backend-de-processos.md:15`.

#### D10. Biblioteca do motor DMN

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Vale se a D09 ficar na opção A. Biblioteca nova é apresentada antes de ser adotada.
- **Opções:**
  - A. Apache KIE, org.kie:kie-dmn-core 10.2.0 (Apache-2.0; metadata do Maven Central de 26/04/2026; repositório apache/incubator-kie com push em 23/12/2026). Ganha: Java puro e motor da norma DMN da OMG. Perde: não está no BOM do Quarkus 3.40.1.2, e o tamanho do classpath não foi medido.
  - B. Camunda dmn-scala, org.camunda.bpm.extension.dmn.scala:dmn-engine 1.12.7 (Apache-2.0; 27/11/2026). Ganha: motor DMN mantido. Perde: traz Scala para o classpath.
  - C. camunda-engine-dmn 7.24.0. Ganha: API Java direta. Perde: o repositório camunda-bpm-platform está arquivado.
  - D. gorules/zen (MIT). Ganha: motor em Rust com ligação Java. Perde: formato próprio em JSON, e não DMN.
- **Escolhida:** A (recomendada).
- **Por quê:** É a opção mantida, em Java, que segue a norma DMN.
- **Fonte:** repo1.maven.org (maven-metadata.xml e quarkus-bom 3.40.1.2), api.github.com e a documentação do KIE 10.1.x pelo Context7, conferidos em 24/12/2026.

#### D11. Onde mora a tabela de decisão

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A tabela precisa ser versionada com o que a usa e editada numa tela.
- **Opções:**
  - A. Nas declarações do processo (declarations.decisions), versionada com o processo, editada no diálogo Definições, aba Decisões. Ganha: a versão publicada é autossuficiente, como na parte 1. Perde: a mesma regra se repete entre processos.
  - B. Catálogo do workspace no process, copiado na publicação. Ganha: reuso entre processos. Perde: agregado, rotas, permissões e tela de administração novos.
- **Escolhida:** A (recomendada).
- **Por quê:** Segue a D08 e a D31 da parte 1.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:145`; `P1/01-mensagens-sinais-erros.md:376`; `ADR/0039-modelagem-simulacao-e-publicacao-de-processos.md:18`.

#### D12. Editor da tabela de decisão

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Há um editor DMN maduro, o dmn-js, e o repositório já recusou a biblioteca irmã pela licença.
- **Opções:**
  - A. Editor próprio com os componentes do CoreUI: entradas, saídas, regras e política de acerto. Ganha: sem marca d'água e no padrão do painel. Perde: código de editor para manter.
  - B. dmn-js 18.2.0. Ganha: editor DMN completo e mantido. Perde: a licença do bpmn.io exige a marca d'água visível, motivo pelo qual o ADR 0016 descartou o bpmn-js.
- **Escolhida:** A (recomendada).
- **Por quê:** Mantém a decisão que o ADR 0016 já tomou para a notação.
- **Fonte:** `ADR/0016-react-flow-no-editor-de-processos.md:21`; registry.npmjs.org (dmn-js 18.2.0, 17/12/2026) e o LICENSE do repositório bpmn-io/dmn-js, conferidos em 24/12/2026.

#### D13. Quem cria o ioSpecification das tarefas (01:01-338 a 340, 348 a 350; 07-272)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Os requisitos pedem DataInput, DataOutput, conjuntos e associações. A parte 14 (dados) depende da parte 8 no plano, e não há desenho dela no material desta sessão.
- **Opções:**
  - A. A parte 14 cria ioSpecification, Data Objects e associações desenhadas nos atributos comuns de Activity; a parte 8 fecha os seis requisitos depois dela. Até lá, o Data Input e o Data Output são o que os mapeamentos já entregam. Ganha: um modelo só de dados. Perde: a issue #163 não fecha antes da parte 14.
  - B. Criar o ioSpecification nesta parte. Ganha: a parte 8 fecha mais cedo. Perde: a parte 14 (55 pontos) herda um modelo decidido sem os requisitos dela.
- **Escolhida:** A (recomendada).
- **Por quê:** ioSpecification é [0..1] em Activity; para Service Task com Operation e Send Task com Message o conjunto único sai dos mapeamentos.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:64`; L7569; L7821; L7882.

#### D14. Requisitos que só fecham com outra parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Parte dos requisitos da lista pede borda, recurso, laço, compensação, dados, quantidade de fichas ou coreografia, que têm parte própria.
- **Opções:**
  - A. Mantê-los na parte 8, construir aqui o que é da tarefa e marcar "atendido" na fatia 8.12, quando as partes 2, 6, 9, 10, 13, 14 e 18 entregarem. Ganha: a lista confirmada não muda. Perde: a issue #163 não fecha sozinha.
  - B. Mover os requisitos para as partes donas. Ganha: cada parte fecha inteira. Perde: mudam as listas e as contagens confirmadas.
- **Escolhida:** A (recomendada).
- **Por quê:** Mover requisito é mudança de escopo, que é do mantenedor. É a mesma saída da D33 da parte 1.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:396`; `PLAN/13-catalogo-de-nos-bpmn.md:58`; `PLAN/13-requisitos/fluxos-de-sequencia.md:86`.

#### D15. A atividade do catálogo vale como Operation e Message (07:07-231, 232, 234 e 08:08-192, 194)

- **Questão:** Os requisitos 07:07-231, 232 e 234 constam como atendidos e dizem o mesmo que 08:08-192 e 194, que constam como parciais.
- **Opções:**
  - A. A atividade vale como Operation e a entrada dela como Message (D13 da parte 1): os três continuam atendidos, e 192 e 194 fecham quando a F7 mostrar a Operation. Ganha: não duplica o modelo. Perde: o fechamento depende da F7.
  - B. Rebaixar os três para parcial. Ganha: critério igual nos cinco. Perde: desfaz um estado conferido sem falta nova no código.
- **Escolhida:** A (recomendada).
- **Por quê:** A parte 1 já trata cada atividade do catálogo como uma Operation.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:201`; `PG/ActivityType.java:20`.

#### D16. O que a tarefa mostra dos dados do processo (09:09-101)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A User Task acessa o Data Input, o Data Output e os dados do escopo. Hoje a pessoa vê só os campos com os valores iniciais; os dados do processo ficam no card e na execução.
- **Opções:**
  - A. Toda tarefa aberta depois da mudança mostra os dados do escopo, também de versão já publicada. Ganha: vale para o que já roda, e não toca Semantics.java. Perde: processo publicado passa a expor dados que quem o desenhou não esperava.
  - B. Só as versões publicadas depois, por número de semântica novo. Ganha: processo no ar não muda, como o plano manda para comportamento novo. Perde: quem já publicou precisa publicar de novo.
  - C. Só os Data Inputs declarados (parte 14). Ganha: o modelador escolhe o que aparece. Perde: fica aquém de "data aware elements available in the scope".
- **Escolhida:** B (recomendada).
- **Por quê:** Segue a regra do plano e evita expor dados de processo já publicado. A tela mostra os dados só para leitura; arquivo aparece pelo nome; o retrato tem teto de 100 KB por tarefa (proposta).
- **Fonte:** L10194; `PLAN/13-catalogo-de-nos-bpmn.md:87`; `QD/details/process-data-section.tsx:18`; `RW/adapters/in/engine/EffectViews.java:237`.

#### D17. Estado da instância da Activity (07:07-027, 028, 208, 209, 217, 218)

- **Questão:** A plataforma tem ACTIVE, WAITING e DONE por etapa. A especificação pede o ciclo de vida da Figura 13.2 e o atributo state legível por expressão. As partes 9 e 15 tratam o mesmo ciclo.
- **Opções:**
  - A. Um tipo só na process-graph para Activity, User Task e instância de processo, calculado pelo interpretador e lido em atividades.<chave>.state. Quem entrar primeiro cria o tipo. Ganha: um vocabulário para as três partes. Perde: três partes dividem um arquivo.
  - B. Um estado por parte. Ganha: sem dependência entre elas. Perde: três listas para a mesma figura.
- **Escolhida:** A (recomendada).
- **Por quê:** A parte 9 (D22 e D23) e a parte 15 (D26) já propõem a mesma raiz e os mesmos valores.
- **Fonte:** L7598; L19961; `PG/RunStepStates.java:18`; `09-recursos-e-interacao-humana.md:342`; `09-recursos-e-interacao-humana.md:353`; `15-processo-raias-instancias.md:362`; `15-processo-raias-instancias.md:828`.

#### D18. Tipos de tarefa extensíveis e indicadores (07:07-078)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O texto diz que a lista de tipos de Task pode ser estendida, com os indicadores correspondentes. Hoje a lista é um enum fechado.
- **Opções:**
  - A. A extensão é a atividade do catálogo: cada versão pode declarar um indicador, que o bloco mostra; tipo com execução própria nasce no catálogo de nós, em código. Ganha: nada de semântica inventada, e o catálogo já é o ponto de extensão. Perde: a pessoa não cria tipo pela tela.
  - B. Tipos definidos pela pessoa numa tela. Ganha: extensão sem código. Perde: um tipo sem execução própria é só um rótulo.
  - C. Manter a lista fechada. Ganha: nada novo. Perde: o requisito fica sem entrega.
- **Escolhida:** A (recomendada).
- **Por quê:** O ADR 0044 já faz de cada atividade uma entrada versionada do catálogo.
- **Fonte:** L7800; `ADR/0044-atividades-automaticas-e-conectores-no-worker-go.md:15`; `CT/activities/activity-type.schema.json:7`.

#### D19. Número de semântica e marcadores do workflow

- **Questão:** Os elementos novos não existem em versão já publicada. Só os dados na tarefa (D16) mudam o que já é publicável.
- **Opções:**
  - A. Um número novo, o próximo livre depois dos das partes 1 e 2, só para os dados na tarefa; cada caminho novo do workflow leva o próprio getVersion. Ganha: nada publicado muda. Perde: o número da versão não marca os elementos novos.
  - B. Um número por fatia. Ganha: fronteira exata. Perde: números para construções que versão antiga não consegue ter.
- **Escolhida:** A (recomendada).
- **Por quê:** É o critério da D29 da parte 1: o número sobe só quando muda o que já é publicável. A parte 2 também pede um número (E25): quem entrar depois pega o seguinte.
- **Fonte:** `P1/01-mensagens-sinais-erros.md:357`; `PG/Semantics.java:27`; `RW/adapters/in/engine/InterpreterWorkflow.java:1566`; `ADR/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md:21`.

#### D20. Estimativa da parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A parte está registrada com 13 pontos; as fatias somam 87 (84 antes da observabilidade, seção 4.11).
- **Opções:**
  - A. Registrar a soma das fatias e rever o total da entrega. Ganha: tamanho medido. Perde: muda o total.
  - B. Comprimir as fatias para 13. Ganha: o total não muda. Perde: número sem base.
- **Escolhida:** A (recomendada).
- **Por quê:** São 103 requisitos em até oito camadas, com quatro elementos novos e um motor de regras.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:58`.

#### D21. Ordem em relação à parte 1

- **Questão:** O catálogo de nós, o interpretador e o editor são alterados pelo primeiro pacote da parte 1, em andamento.
- **Opções:**
  - A. A 8.1 começa já; a 8.2 é escrita já e entra depois da F1; da 8.3 em diante depois que a F1 entrar na main; a 8.6 e a 8.7 depois da F4; a 8.8 depois da F7. Ganha: sem conflito de arquivo nem de número de catálogo. Perde: a maior parte espera a F1.
  - B. Começar a 8.3, a 8.4 e a 8.5 junto da F1 e resolver o conflito no rebase. Ganha: adianta a 8.3 e a 8.4, que não dependem dela na lógica. Perde: conflito em NodeTypes.java, nas duas cópias do node-types.json e no editor.
- **Escolhida:** A (recomendada).
- **Por quê:** As duas sessões dividem os mesmos arquivos do catálogo, e a regra de orquestração pede lista exclusiva por frente.
- **Fonte:** `PG/NodeTypes.java:75`; `P1/01-mensagens-sinais-erros.md:601`.

#### D22. Painel das medidas e dos avisos da parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder. A pergunta é a mesma nas outras partes da entrega (D39 da parte 9 e D35 da parte 10): uma resposta serve a todas.

- **Questão:** A rule de observabilidade pede painel ou alerta junto do recurso. Os ADRs 0011 e 0014 seguram alarmes e dashboards até haver serviço em produção. O ADR 0051 liberou a pilha local, mas só com painéis de serviço e da pilha.
- **Opções:**
  - A. Um dashboard **Execuções** no Grafana local, com o que já chega ao Loki: os avisos das execuções e as linhas de medida (EMF). Sem alarme. Ganha: quem opera vê o elemento novo sem saber a consulta, e nenhuma ferramenta entra. Perde: revisão do ADR 0051, e as consultas de medida pelo Loki ainda não foram testadas.
  - B. O painel e também alarmes. Ganha: a falha avisa alguém. Perde: contraria os ADRs 0011 e 0014.
  - C. Nenhum painel; as consultas ficam no guia. Ganha: nada a manter. Perde: quem opera precisa saber o que procurar.
- **Escolhida:** A (recomendada).
- **Por quê:** Atende a rule dentro da pilha que já existe e não cria alarme. É um arquivo só para todas as partes, com o nome que a parte 10 propõe: a fatia que entrar primeiro o cria, e as outras acrescentam quadros. Se a resposta for C, as consultas da seção 4.11 vão para o guia, e a 8.2 volta a 5 pontos.
- **Fonte:** `ADR/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md:27` `alarmes, dashboards, WAF, CloudFront e deletion protection seguem esperando os gatilhos de lá`; `.agents/rules/observability-delivery.md:19` `o que o recurso escreve (log, medida, trace, painel ou alerta)`; `ADR/0051-pilha-local-de-observabilidade.md:12` `Alarmes, retenção longa e AWS real seguem no gatilho do ADR 0011`; `ADR/0051-pilha-local-de-observabilidade.md:19` `serviços, um serviço em detalhe e a pilha, em JSON no módulo`; `docs/guides/desempenho-e-recursos.md:153` `Painéis e alarmes esperam o gatilho`.

#### D23. Que registro fica da etapa que conclui sozinha

- **Questão:** A Tarefa abstrata e a Script Task concluem na ativação, sem abrir tarefa nem espera. A projeção do worker só registra a etapa aberta, a decisão automática, o marco do quadro e o fim; o resto é descartado sem linha de log.
- **Opções:**
  - A. Reusar o fato `run.step-decided.v1`, sem ativação, como a decisão automática já faz, a partir de um efeito `StepResolved` de origem ENGINE. Ganha: fato, corpo, frase da linha do tempo e marca no diagrama já existem. Perde: a frase ("Etapa X resolvida") não diz que foi o motor; quem diz é o autor `system`.
  - B. Fato novo, `run.step-completed.v1`. Ganha: frase e filtro próprios. Perde: efeito, tradução, corpo e texto novos para dizer a mesma coisa.
  - C. Só o estado no diagrama. Ganha: nada a escrever. Perde: o passo sem outro efeito nem chama a projeção, e a linha do tempo pula a etapa.
- **Escolhida:** A (recomendada).
- **Por quê:** É o caminho que o código já usa para o que o motor resolve sem pessoa. Vale só para os tipos novos: a passagem dos tipos de hoje não muda, porque a projeção deles está nos históricos gravados.
- **Fonte:** `RW/adapters/in/engine/InterpreterWorkflow.java:1472` `new EffectView.DecisionTaken(null, taken.step(),`; `RW/adapters/in/engine/InterpreterWorkflow.java:1477` `default -> List.of();`; `RW/adapters/in/engine/RunActivityCalls.java:85` `if (effects.isEmpty()) {`; `PG/RunSettle.java:164` `private static void passThrough(RunFlow flow, RunPlace place) {`; `RC/domain/model/RunFact.java:429` `return "run.step-decided.v1";`; `RW/adapters/in/engine/EngineActivities.java:273` `return new CommandContext(Actor.system(), new IdempotencyKey(key),`.

#### D24. Que fato registra a instrução entregue sem acompanhamento

- **Questão:** Sem acompanhamento, a tarefa nasce no estado final `informed` (seção 4.6). O histórico dela precisa dizer isso.
- **Opções:**
  - A. O fato `task.opened.v1`, como em toda abertura, seguido de `task.informed.v1`. Ganha: segue o serviço, em que a abertura num estado diferente de aberta leva também o fato desse estado. Perde: um tipo novo, com corpo e texto.
  - B. Só `task.opened.v1`, com a marca `informational` no corpo. Ganha: nenhum tipo novo. Perde: quem conta tarefas abertas conta também os avisos.
- **Escolhida:** A (recomendada).
- **Por quê:** Cada estado da tarefa já tem o seu fato, e a abertura bloqueada, fechada ou superada já grava os dois. Sem esquema nem destino no barramento, o fato novo fica no serviço, como o `task.opened.v1`.
- **Fonte:** `TC/domain/model/HumanTask.java:191` `List.of(opened, new TaskClosed(task.occurrence(by))));`; `TC/domain/model/TaskState.java:17` `CLOSED("closed"),`.

#### D25. Que medidas novas a parte cria

- **Questão:** A base já mede a idade da mensagem, a espera da tarefa humana e a chamada de cada conector. O motor de regras da plataforma é o único executor novo sem medida.
- **Opções:**
  - A. Duas medidas só para a tabela de decisão, `DecisionEvaluationDuration` (ms) e `DecisionEvaluationFailures` (0 no sucesso e 1 na falha), no molde das do conector. Ganha: a duração e a taxa de falha do motor novo, cuja memória e tempo ainda não foram medidos. Perde: duas constantes a manter.
  - B. Também uma contagem de etapas por tipo de tarefa e a duração do script. Ganha: volume por elemento. Perde: a linha de medida não se cala no replay do workflow, então a duração do script sairia repetida; e o monitoramento por elemento é decisão da parte 15 (D08 dela).
  - C. Nenhuma. Ganha: nada a escrever. Perde: a lentidão do motor DMN só aparece somada na execução.
- **Escolhida:** A (recomendada).
- **Por quê:** Mede só o que é novo e roda numa atividade, fora do workflow. As propriedades ficam na linha e não viram dimensão, como nos conectores.
- **Fonte:** `AW/cmd/activity-worker/connector_metrics.go:29` `WHY: o ConnectorFailures sai com 0 no sucesso e 1 na falha`; `OUT/MetricLines.java:49` `private static final Logger LOG = Logger.getLogger(CATEGORY);`; `OUT/MetricLines.java:120` `dimensions.addArray().add(SERVICE);`; D08 de `15-processo-raias-instancias.md` (atributos de Monitoring).

#### D26. Como achar as linhas novas do workflow pelo pedido que iniciou a execução

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A linha escrita dentro do workflow não leva o `operationId`, que é o `requestId` do pedido. A busca pelo id no dashboard Logs para no início da execução (guia, lacuna 6).
- **Opções:**
  - A. Escrever `operação={}` no texto das linhas novas, com o `correlationId` que já está na entrada do workflow. Ganha: a busca pelo id acha a linha, sem mexer no motor. Perde: as linhas antigas continuam sem ele, e o id é o do pedido que iniciou a execução, e não o da decisão que a fez andar.
  - B. Um propagador de contexto do SDK do Temporal, que põe as chaves em toda linha. Ganha: vale também para as antigas. Perde: entra no cabeçalho do histórico e pede prova de replay; não é trabalho desta parte.
  - C. Só `run={}`, como hoje. Ganha: linhas iguais às vizinhas. Perde: a investigação precisa descobrir a execução antes.
- **Escolhida:** A (recomendada).
- **Por quê:** Resolve para o que a parte escreve, sem risco para o replay. A B fica como estudo da base.
- **Fonte:** `RW/adapters/in/engine/RunActivityCalls.java:89` `effects, cause, input.correlationId(),`; `RW/adapters/in/engine/InterpreterWorkflow.java:1670` `log.warn("Atividade parou num incidente run={} ativação={} origem={}"`; `GUIA:532` `Linhas do workflow e das atividades sem`.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta                                                                                   | Resposta                                                                                                                     |
| ------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------- |
| subprocessos-chamadas-transacoes#47: que linguagens de script a especificação exige?       | o texto não fixa; D07                                                                                                        |
| 07-258: que scriptFormat e o que o script lê e escreve?                                    | D07                                                                                                                          |
| tarefas-lacos-recursos#10: a Message da SendTask casa com a da ReceiveTask por qual chave? | parte 1, D20 (`P1/01-mensagens-sinais-erros.md:274`)                                                                         |
| tarefas-lacos-recursos#11: o que a Operation determina em relação à messageRef?            | parte 1, D21 (`P1/01-mensagens-sinais-erros.md:284`)                                                                         |
| 10-419: SendTask e evento de lançamento têm a mesma semântica?                             | parte 1, D22 (`P1/01-mensagens-sinais-erros.md:293`)                                                                         |
| 07-254: o que distingue a ReceiveTask do evento de captura?                                | parte 1, D22: mesma correlação; a diferença é que a tarefa é Activity (borda, laço, dados)                                   |
| 10-459: o que acontece com o efeito externo já iniciado?                                   | parte 1, D23 (`P1/01-mensagens-sinais-erros.md:302`): o worker pede o cancelamento e registra que o efeito pode ter ocorrido |
| 10-460, 10-465 a 10-468: que bordas cada tarefa admite?                                    | parte 2, E19 (`P1/02-eventos-de-borda.md:270`): todas as da Table 10.92                                                      |
| 07-245: que ciclo de vida a UserTask pede além de assumir?                                 | parte 9, D20 (`09-recursos-e-interacao-humana.md:322`)                                                                       |
| 07-251: como os errorRef entram no fluxo de erro?                                          | parte 1, D13 e D14 (`P1/01-mensagens-sinais-erros.md:210`)                                                                   |
| 07-272: ioSpecification é obrigatória para quais tarefas?                                  | D13                                                                                                                          |
| gateways-fluxos#21 e 07-261 a 07-263                                                       | partes 6, 7 e 10, donas das perguntas                                                                                        |
| tarefas-lacos-recursos#42, #43, #48 e #50; 07-265, 07-268, 07-270, 07-271 e 08-331         | partes 9 e 10                                                                                                                |
| subprocessos-chamadas-transacoes#45; 08-304                                                | parte 12                                                                                                                     |
| 10-431 e 07-273                                                                            | partes 2 e 14                                                                                                                |

## 4. Desenho

Modelos seguidos: o documento e as declarações da parte 1, o interpretador puro (ADR 0039), o número de semântica (ADR 0043), o catálogo de atividades (ADR 0044) e a arquitetura hexagonal de `apps/backend` (skill `skill-architecture-patterns` e rule `services-java`).

### 4.1 Documento e grafo

Os tipos novos gravam os dados no próprio nó, com os formatos que o documento já usa (campos de resultado, mapeamentos de entrada e responsável). A tabela de decisão entra em `declarations`, que a parte 1 cria.

```json
{
  "version": 2,
  "declarations": {
    "decisions": [
      {
        "id": "dec-limite",
        "name": "Limite de crédito",
        "hitPolicy": "UNIQUE",
        "inputs": [{ "id": "in-valor", "label": "Valor", "type": "number" }],
        "outputs": [
          { "id": "out-aprovado", "name": "aprovado", "type": "checkbox" }
        ],
        "rules": [{ "id": "r1", "when": ["<= 1000"], "then": ["true"] }]
      }
    ]
  },
  "graph": {
    "nodes": [
      {
        "id": "s1",
        "kind": "script-task",
        "data": {
          "scriptFormat": "text/x-cel",
          "script": "{\"total\": etapas.pedido.valor * 1.1}",
          "fields": [
            { "id": "f1", "label": "Total", "type": "number", "key": "total" }
          ]
        }
      },
      {
        "id": "b1",
        "kind": "business-rule-task",
        "data": {
          "implementation": "##unspecified",
          "decisionRef": "dec-limite",
          "inputMappings": [
            { "id": "im1", "key": "in-valor", "expression": "etapas.s1.total" }
          ]
        }
      },
      {
        "id": "m1",
        "kind": "manual-task",
        "data": {
          "instructions": "Instalar o aparelho",
          "assignee": { "kind": "role", "id": "<id do papel>" },
          "trackCompletion": true
        }
      }
    ]
  }
}
```

Os valores são ilustrativos. O hash canônico das versões publicadas não muda: os campos só aparecem nos tipos novos, e `declarations` só entra quando tem conteúdo (parte 1).

### 4.2 Catálogo de nós

| Tipo                             | Campos próprios                                                                          | Como se resolve                                                          |
| -------------------------------- | ---------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ |
| `abstract-task` (novo)           | descrição, chave, marco                                                                  | sem resolução: atravessa                                                 |
| `manual-task` (novo)             | descrição, chave, instruções, responsável, `trackCompletion`, marco                      | com acompanhamento, espera a confirmação; sem, emite o aviso e atravessa |
| `script-task` (novo)             | descrição, chave, `scriptFormat`, `script`, campos do resultado, marco                   | o interpretador avalia na ativação                                       |
| `business-rule-task` (novo)      | descrição, chave, `implementation`, atividade e conexão ou `decisionRef`, entrada, marco | espera a atividade                                                       |
| `receive-task` (parte 1, F4)     | "Receber dados", `implementation`                                                        | espera a mensagem                                                        |
| `automated-task`, `send-message` | `implementation`; no envio, "Enviar dados"                                               | como hoje                                                                |
| `human-task`, `approval`         | `implementation` e renderings, da parte 9                                                | como hoje                                                                |

A versão do catálogo sobe para o próximo número livre depois do 6 da parte 1 (`PG/NodeTypes.java:75` é a de hoje). Os tipos novos usam o helper de atividade (`PG/NodeTypes.java:294`); a parte 2 passa a tirar o "aceita borda" da categoria (`P1/02-eventos-de-borda.md:431`), e os tipos novos herdam. A Script Task e a Business Rule Task, que podem falhar, aceitam a borda de erro já na própria fatia.

### 4.3 Validação e publicação (`process`)

Classes novas ao lado das regras atuais de `PC/domain/model`, compostas pelo `GraphValidator`, com texto em PT-BR:

- `ScriptRules`: script exige `scriptFormat` no formato de MIME; só `text/x-cel` publica; o script precisa compilar no dialeto do script; quando o topo é um mapa literal, as chaves são conferidas contra os campos.
- `MessageTaskRules`: um só Data Input no envio e um só Data Output no recebimento, do tipo do ItemDefinition da Message.
- `BusinessRuleRules` e `DecisionRules`: decisão que existe e compila; entradas com expressão; `##WebService` com atividade e conexão; `##unspecified` sem tabela é recusado.
- Regra de implementation (D05) junto de `ActivityIssues`.
- Tarefa abstrata e Manual Task: sem campos a preencher, prazo nem compensação de pessoa.

A simulação segue o interpretador (ADR 0039): a abstrata atravessa, o script roda, a regra externa pede o resultado, a tabela é avaliada e a Manual Task pede a confirmação.

### 4.4 Interpretador puro

- Tarefa abstrata: não entra em `COMPLETE_KINDS` (`PG/RunStep.java:50`); a chegada cai na passagem direta que já existe (`PG/RunSettle.java:96`), e a passagem ganha o efeito que a registra (D23).
- Manual Task com acompanhamento: resolução COMPLETE, esperando pessoa, sem campos, prazo nem exceção de decisão. Sem acompanhamento: efeito novo `InstructionIssued` e passagem direta.
- Script Task: porta `ExpressionEngine` ganha avaliar e conferir script; o resultado (mapa) passa pela mesma conferência dos campos do resultado; a etapa resolve com origem ENGINE (`PG/RunEffect.java:23`). Sem script, atravessa. Erro vira `script_error` no caminho de erro da parte 1.
- Business Rule Task: mesma espera de atividade da tarefa automatizada (`PG/RunStep.java:55`); o resultado chega como `ActivityResult`.
- State: função pura que dá o ciclo de vida de cada atividade a partir das fichas e dos efeitos (`PG/RunStepStates.java:18`), lida em `atividades.<chave>.state`.
- Nada de relógio nem de identificador aleatório na lib (ADR 0039).

### 4.5 Worker

- Cada caminho novo do workflow leva o próprio `Workflow.getVersion`, como o das atividades (`RW/adapters/in/engine/InterpreterWorkflow.java:1566`), com história de replay.
- Manual Task: o despacho leva `nodeKind` `manual-task`; sem acompanhamento, leva `informational` e o workflow não espera.
- Dados na tarefa: o retrato sai do interpretador só nas versões com o número novo (D16); a projeção das demais não muda, como pede a nota de `RW/adapters/in/engine/EffectViews.java:237`.
- Script: nada de atividade; o incidente abre pelo caminho das falhas.
- Business Rule Task externa: a atividade do catálogo que já existe. Da plataforma: atividade Java `EvaluateDecision` no `run-worker`, pela porta `DecisionEngine`, com o resultado gravado no histórico.
- O workflow não abre span (rule do `run`, ADR 0056).

### 4.6 Serviços e donos

| Serviço                          | É dono de                                  | Mudança                                                                | Portas e adaptadores                                              |
| -------------------------------- | ------------------------------------------ | ---------------------------------------------------------------------- | ----------------------------------------------------------------- |
| `process`                        | definição, validação, simulação e catálogo | regras novas, catálogo, atividades com implementation                  | porta de expressão e porta nova de decisão                        |
| `run`                            | execução, state das atividades, incidentes | state na API; incidente de script; atividade de decisão                | `ExecutionEngine`; `DecisionEngine`                               |
| `task`                           | a tarefa da pessoa                         | tipo `manual-task`, estado `informed`, dados do escopo                 | o que já existe; sem rota nova, a conclusão usa a rota de decisão |
| `activity-worker`                | conectores                                 | aceita `implementation` e `indicator` no catálogo de atividades        | sem mudança de porta                                              |
| `backoffice-bff`                 | nada                                       | repassa os campos novos das rotas que já tem (`BFF/task_routes.go:15`) | sem regra de negócio                                              |
| `board`, `access`, `integration` | nada                                       | nada                                                                   |                                                                   |

Nenhuma operação síncrona nova entre serviços: o que muda estado segue por comando e evento (ADR 0024). A lib nova `process-dmn` é lib de adaptador de biblioteca, plana, como a `process-cel`, e nasce do gerador `lib-java` (rule `services-java`).

### 4.7 Contratos e infraestrutura

- `CT/schemas/task.dispatched.v1.json`: campos opcionais `data` e `informational`, que são compatíveis (`ADR/0031-contratos-entre-linguagens.md:16`), e o valor novo `manual-task` em `nodeKind` (`CT/schemas/task.dispatched.v1.json:149`). Valor novo de enum não é campo opcional: produtor e consumidor mudam na mesma entrega (hoje só há o Floci).
- `CT/activities/activity-type.schema.json`: `implementation` obrigatório e `indicator` opcional; o schema é fechado (`CT/activities/activity-type.schema.json:7`), então o `activity-worker` muda junto.
- OpenAPI: `process` (catálogo, problemas, simulação), `run` (state), `task` (tipo, estado, dados).
- Infraestrutura: nenhuma tabela, fila nem tópico novo; o dono de cada recurso não muda. A memória do container do `run-worker` com o motor DMN precisa ser medida.

### 4.8 Semântica e versões publicadas

- Os tipos novos não existem em versão publicada: não pedem número.
- A Etapa continua como está (D04).
- Os dados na tarefa (D16) pedem o próximo número livre depois dos das partes 1 e 2 (`PG/Semantics.java:27` é o de hoje), com um método nomeado em `Semantics`.
- Versão publicada continua igual: o documento é imutável, o hash não muda e o despacho dela não ganha campo.

### 4.9 ADRs

- ADR novo, no próximo número livre: tarefas BPMN (abstrata, manual, script, regra de negócio, state da Activity e implementation).
- Revisão no PR da fatia que muda o que dizem: 0019 (CEL também no script), 0030 (tarefa manual e aviso no `task`), 0031 e 0040 (campos do `task.dispatched.v1`), 0039 (formas novas no grafo e porta de decisão), 0043 (número novo e origem ENGINE), 0044 (implementation e indicador) e 0051 (o painel de medidas de negócio, se a D22 ficar na A).

### 4.10 Telas

| Tela                                                                                           | Rota e menu                                                             | Permissão                                                                        | Carregando                                             | Vazio                                                      | Erro                                                            |
| ---------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------- | -------------------------------------------------------------------------------- | ------------------------------------------------------ | ---------------------------------------------------------- | --------------------------------------------------------------- |
| Caixa: instrução da Manual Task com "Concluído", filtro Instruções e seção "Dados do processo" | `/processos/tarefas` (`NAV/nav.ts:106`)                                 | `tasks:read` para ver, `tasks:complete` para concluir                            | o da caixa (`SH/process/task-decision-dialog.tsx:307`) | "Nenhuma tarefa"; sem dados no escopo, a seção não aparece | recusa do `task` com o texto do código; dados cortados avisados |
| Biblioteca, canvas e propriedades dos tipos novos                                              | `/processos` (`NAV/nav.ts:95`)                                          | `processes:read`; `processes:update` para editar (`FE/process-permissions.ts:4`) | junto da abertura do processo                          | sem atividade ou sem tabela, o campo oferece criar         | marca de problema no bloco, como hoje                           |
| Editor de script (nas propriedades)                                                            | a mesma                                                                 | `processes:update`                                                               | sem pedido                                             | campo vazio explica que a tarefa só conclui                | erro de sintaxe com a coluna, vindo da validação                |
| Definições, aba Decisões: lista e editor da tabela                                             | diálogo do editor (parte 1, D31: `P1/01-mensagens-sinais-erros.md:376`) | `processes:read` e `processes:update`                                            | junto do processo                                      | "Nenhuma tabela de decisão", com a ação de criar           | problema na célula; remover tabela em uso diz onde              |
| State da atividade, falha de script e resultado da decisão                                     | `/processos/execucao` (`NAV/nav.ts:100`)                                | `executions:read`                                                                | o da tela atual                                        | o da tela atual                                            | texto do incidente; resolver pede `executions:manage`           |

Todo campo tem rótulo acessível, texto em PT-BR, e o e2e simula o BFF no navegador, conferido contra o OpenAPI do serviço dono.

### 4.11 Observabilidade

Acrescentada em 24/12/2026, depois da cobrança do mantenedor: o desenho não dizia o que cada elemento registra. A régua é o checklist do [guia da observabilidade de recurso novo](../../../docs/guides/observabilidade-de-recurso-novo.md) (`GUIA`). Aqui e nos itens das fatias, cada citação traz o trecho, conferido nesta branch em 24/12/2026.

#### O que o código de hoje deixaria passar em silêncio

- A projeção do worker só transforma quatro efeitos do interpretador em registro: a etapa aberta, a decisão automática, o marco do quadro e o fim. A etapa resolvida só aparece quando antes foi aberta. Os outros caem em `RW/adapters/in/engine/InterpreterWorkflow.java:1477` `default -> List.of();`, sem linha de log.
- A etapa atravessada não gera efeito nenhum (`PG/RunSettle.java:164` `private static void passThrough(RunFlow flow, RunPlace place) {`), e o passo sem efeito nem chama a projeção (`RW/adapters/in/engine/RunActivityCalls.java:85` `if (effects.isEmpty()) {`).
- Resultado: a Tarefa abstrata e a Script Task rodariam sem linha do tempo, sem log e sem medida. A D23 resolve.
- Na simulação, o painel só aceita quatro origens de resolução (`SH/api/process-simulation-trail-readers.ts:41` `const RESOLVERS: readonly ResolvedBy[] = [`). A origem `engine` seria recusada na leitura até entrar na lista.
- A instrução sem acompanhamento apareceria na linha do tempo como espera, porque a frase do despacho é uma só (`SH/process/timeline-text.ts:234` `à espera de uma pessoa`).

#### Por camada

- **Interpretador (`process-graph`).**
  - Sozinho: nada. O núcleo não tem logger nem importa OpenTelemetry (`apps/backend/AGENTS.md:28` `Nenhum núcleo importa OpenTelemetry`).
  - A escrever: o resultado como valor, para quem chama registrar: o `StepResolved` de origem ENGINE da abstrata e do script, o `InstructionIssued` da instrução, a marca de dados cortados no retrato e o `script_error` com o motivo.
- **`run-worker` (workflow e atividades).**
  - Sozinho: os spans do Temporal, a falha de cada atividade Java em `WARN` pelo SDK (GUIA, seção do workflow) e a linha com o incidente da atividade que para (`RW/adapters/in/engine/InterpreterWorkflow.java:1670` `log.warn("Atividade parou num incidente run={} ativação={} origem={}"`).
  - A escrever: a vista de cada efeito novo, as linhas da tabela abaixo e a história gravada de cada caminho novo nas duas listas de replay (`RWT/adapters/in/engine/RecordedHistoriesReplayTest.java:63` `private static final List<String> HISTORIES = List.of("person-steps",` e `RWT/adapters/in/engine/WorkflowTracingReplayTest.java:65` `private static final List<String> HISTORIES = List.of("person-steps",`).
- **`run` (fatos e API).**
  - Sozinho: depois do fato, a outbox e a linha do tempo, com a correlação e o `traceparent` (`RP/CommandRecords.java:119` `OutboxItem.of(workspace, facts.get(position),` e `RP/CommandRecords.java:126` `TimelineItem.of(workspace, written.run(), facts.get(position),`); em toda projeção, o estado e os dados de cada etapa (`RW/adapters/in/engine/RunActivityCalls.java:90` `StepStatesView.of(plan, state, unchecked)));`).
  - A escrever: nenhum fato novo (D23).
- **`task`.**
  - Sozinho: a `request_completed` das rotas, a idade da mensagem (`TQ/adapters/in/queue/CommandsHandler.java:146` `MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),`), a linha da mensagem que falha (`TQ/adapters/in/queue/CommandsHandler.java:137` `"Inbox message failed; it returns to the queue messageId=%s"`) e a espera da tarefa decidida (`TP/DynamoTasks.java:169` `MetricLines.HUMAN_WAIT_TIME,`).
  - A escrever: o fato `task.informed.v1` (D24) e a linha dos dados cortados.
- **`process` (catálogo, validação, publicação e simulação).**
  - Sozinho: a `request_completed` com o status; a publicação recusada é 422 (`PA/in/rest/ErrorMapper.java:64` `case INVALID_GRAPH, INVALID_DESTINATION -> UNPROCESSABLE;`).
  - A escrever: nada. A recusa de regra não vai para o log, por decisão (`apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `erro esperado, sem log`); o motivo aparece no bloco, para quem publica.
- **`activity-worker`.**
  - Sozinho: uma linha por tentativa (`AW/cmd/activity-worker/activities.go:105` `logger.InfoContext(ctx, "activity_completed", "durationMs", durationMs)` e `AW/cmd/activity-worker/activities.go:110` `logger.WarnContext(ctx, "activity_failed", "durationMs", durationMs, "kind", activityErr.Kind,`), a duração e a falha por conector e o span.
  - A escrever: nada. A parte não cria atividade nem conector em Go.
- **`backoffice-bff`.**
  - Sozinho: a `request_completed`, com o workspace e a execução do caminho, e o repasse do id e do trace.
  - A escrever: nada. As rotas são as que já existem (`BFF/task_routes.go:20` `"POST /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/decisions",` e `BFF/process_routes.go:25` `"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/versions",`).
- **Painel.**
  - Sozinho: nada; o navegador não envia log, medida nem trace (GUIA, lacuna 16).
  - A escrever: a frase de cada fato, o texto de cada código de falha e a origem `engine` na trilha da simulação.
- **Contratos e infraestrutura.**
  - Sozinho: o `task.dispatched.v1` já tem esquema e destino, então o span sai com o nome do tipo e o `traceparent` vai no envelope (`OUT/PublisherHandler.java:84` `MessageSpan span = MessageSpan.publish(OutboxItem.typeOf(item),`).
  - A escrever: os exemplos válidos e inválidos dos campos novos, ao lado do `with-traceparent.json`. Não há Lambda, serviço ECS nem fila nova: nenhuma variável de trace, prefixo de log ou DLQ entra.

#### Linhas de log novas

| Linha                                                              | Nível  | Onde                                             | Campos                                                                                                   | Fatia                 |
| ------------------------------------------------------------------ | ------ | ------------------------------------------------ | -------------------------------------------------------------------------------------------------------- | --------------------- |
| `Task opened with process data cut`                                | `WARN` | `TQ/adapters/in/queue/InboxMessages.java`        | `taskId` e quantos campos ficaram de fora; o workspace, a execução, a ativação e a operação vêm do `mdc` | 8.2                   |
| `Script parou num incidente`                                       | `WARN` | `RW/adapters/in/engine/InterpreterWorkflow.java` | `run`, `operação`, `ativação`, `código` (`script_error`) e `motivo`                                      | 8.5                   |
| `Erro da etapa seguiu pela borda`                                  | `WARN` | a mesma                                          | `run`, `operação`, `ativação`, `origem` (`script` ou `activity`), `código` e `borda`                     | 8.5, 8.8, 8.10 e 8.11 |
| `Carga da mensagem fora do processo: a tarefa não tem Data Output` | `INFO` | a mesma                                          | `run`, `operação` e `ativação`                                                                           | 8.7                   |

- O nível segue a tabela do guia: recusa e caminho alternativo são `WARN`, como a linha do incidente de hoje; o que não muda nada é `INFO`. O texto segue a língua do vizinho: inglês no `task-consumer`, português no `run-worker`.
- As linhas do workflow saem pelo logger do SDK, que se cala no replay (`RW/adapters/in/engine/InterpreterWorkflow.java:265` `private final Logger log = Workflow.getLogger(InterpreterWorkflow.class);`).
- A linha da borda é uma só para as fatias que têm erro capturável. A fatia F1 da parte 1, que cria o caminho, pode já trazê-la; o que ela escreve não foi conferido. Se trouxer, a parte 8 só confere os campos.
- Nenhuma linha leva valor: nem o resultado do script, nem a entrada da regra, nem o corpo da mensagem. O motivo da falha do script cita a chave do dado, e não o valor (`PCEL/FailureMessages.java:66` `return "O dado \"" + missing.group(1)`).
- O nome de um estado só passa ao Loki em minúsculas: o Collector corta o valor de `state` que tem outra forma (`OBS/config/collector.yaml:143` `(?i:\\b(?:code|state)`). Vale para `informed` e para os estados da 8.9.
- O que já é fato não ganha linha. A conclusão da etapa, a instrução entregue e a tabela avaliada ficam na linha do tempo.

#### Medidas

| Medida                                        | Situação                             | Além de `Service` | Propriedades                                                                                       | Onde                                                                   | Fatia      |
| --------------------------------------------- | ------------------------------------ | ----------------- | -------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------- | ---------- |
| `MessageAge`                                  | existe                               |                   | `messageType` (`task.dispatched.v1`)                                                               | `TQ/adapters/in/queue/CommandsHandler.java`                            | 8.2 e 8.4  |
| `HumanWaitTime`                               | existe; ganha um valor em `stepKind` |                   | `stepKind` (`MANUAL_TASK`)                                                                         | `TP/DynamoTasks.java`                                                  | 8.4        |
| `ConnectorCallDuration` e `ConnectorFailures` | existem                              | `Connector`       | `activity`, `runId`, `activationId` e `outcome`                                                    | `AW/cmd/activity-worker/connector_metrics.go`                          | 8.8 e 8.10 |
| `DecisionEvaluationDuration` (ms)             | nova (D25)                           |                   | `decision`, `outcome` (`matched`, `no_match` ou `failed`), `workspaceId`, `runId` e `activationId` | `OUT/MetricLines.java` e `RW/adapters/in/engine/EngineActivities.java` | 8.11       |
| `DecisionEvaluationFailures` (0 ou 1)         | nova (D25)                           |                   | as mesmas                                                                                          | as mesmas                                                              | 8.11       |

A instrução sem acompanhamento não entra na `HumanWaitTime`, porque só a tarefa decidida é medida (`TP/DynamoTasks.java:176` `if (fact instanceof TaskFact.TaskDecided) {`): um zero falso baixaria a média.

#### Traces

- Nada novo é aberto à mão: o workflow não pode abrir span (`apps/backend/run/AGENTS.md:7` `nada novo nele pode abrir um`), e nenhum atributo novo entra na lista do Collector.
- Do despacho à tarefa, os spans `publish task.dispatched.v1` e `process task.dispatched.v1`, ligados por link ao da gravação.
- A tabela de decisão aparece como `StartActivity:EvaluateDecision` e `RunActivity:EvaluateDecision`, no trace do início da execução; a regra externa, com o nome da atividade do catálogo.
- O script e a Tarefa abstrata não têm span: rodam dentro do workflow. O que se vê é a atividade `Project` que grava o fato.

#### Painel e alerta

Vale a D22. O dashboard **Execuções** é o arquivo novo `OBS/config/grafana-dashboard-runs.json`, provisionado como os outros (`OBS/main.tf:222` `STACK_DASHBOARD` e `OBS/main.tf:243` `/tmp/provisioning/dashboards-json/stack.json`):

| Quadro                      | O que mostra                                          | De onde lê                                                                              | Fatia                        |
| --------------------------- | ----------------------------------------------------- | --------------------------------------------------------------------------------------- | ---------------------------- |
| Avisos das execuções        | as linhas `WARN` do `run-worker` e do `task-consumer` | linhas de log no Loki                                                                   | 8.2                          |
| Espera das tarefas por tipo | da abertura à decisão, por `stepKind`                 | `HumanWaitTime`, nas linhas do `task` e do `task-consumer`                              | 8.2; a 8.4 acrescenta o tipo |
| Scripts que falharam        | quantas falhas no período e a lista delas             | as linhas com `script_error`                                                            | 8.5                          |
| Conectores por atividade    | duração e taxa de falha por `activity`                | `ConnectorCallDuration` e `ConnectorFailures`, nas linhas do `activity-worker`          | 8.10                         |
| Tabelas de decisão          | duração, falhas e avaliações sem regra                | `DecisionEvaluationDuration` e `DecisionEvaluationFailures`, nas linhas do `run-worker` | 8.11                         |

Alerta: nenhum, pelos ADRs 0011 e 0014.

As consultas, para o Explore do Grafana enquanto o painel não existe (não executadas):

```logql
{service_name="run-worker", level="WARN"} |= `<runId>`
{service_name="run-worker", level="WARN"} |= `script_error`
{service_name="task-consumer", level="WARN"} |= `process data cut`
{service_name=~"task|task-consumer"} |= `HumanWaitTime` | json | unwrap HumanWaitTime
{service_name="run-worker"} |= `DecisionEvaluationDuration` | json | unwrap DecisionEvaluationDuration
```

#### Como quem opera vê cada elemento

| Elemento                                   | Funcionou                                                                                      | Recusado ou ignorado                                                      | Falhou                                                                               |
| ------------------------------------------ | ---------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ |
| Tarefa de usuário com os dados do processo | a tarefa na caixa, com a seção "Dados do processo"                                             | aviso na tarefa e linha `Task opened with process data cut`               | `Inbox message failed` no `task-consumer` e, depois de 5 entregas, a DLQ             |
| Tarefa abstrata                            | "Etapa X resolvida" na linha do tempo e a etapa concluída no diagrama                          | marca no bloco e 422 na publicação                                        | não chama nada: não tem como falhar sozinha                                          |
| Tarefa manual com acompanhamento           | a tarefa na caixa, o histórico dela e a espera medida                                          | assumir e reatribuir devolvem recusa: o status sai na `request_completed` | como na tarefa de usuário                                                            |
| Tarefa manual sem acompanhamento           | "Instrução entregue" na linha do tempo da execução e no histórico da tarefa                    | marca no bloco e 422 na publicação                                        | como na tarefa de usuário; o fluxo já seguiu                                         |
| Script Task                                | "Etapa X resolvida" e o resultado nos dados da execução                                        | marca no bloco e 422 na publicação                                        | incidente com o motivo e linha `Script parou num incidente`, ou a linha da borda     |
| Serviço e envio                            | "Atividade iniciada" e "Atividade concluída", com o resumo do efeito                           | marca no bloco e 422 na publicação                                        | incidente com o motivo, `activity_failed` e a linha do workflow, ou a linha da borda |
| Recebimento com Message                    | os fatos da espera e da chegada (fatia F4 da parte 1, não conferidos)                          | linha `Carga da mensagem fora do processo`, quando não há Data Output     | a espera continua aberta na tela da execução                                         |
| Regra com motor externo                    | como no serviço, com o nome da conexão                                                         | marca no bloco e 422 na publicação                                        | como no serviço                                                                      |
| Regra com a tabela da plataforma           | "Atividade iniciada", com o nome da tabela, e "Atividade concluída", com as regras que casaram | `outcome` `no_match` na medida e o resumo no fato                         | incidente com `decision_error`, a linha do workflow e a medida de falha              |
| State da Activity                          | o estado no diagrama e nos detalhes da etapa                                                   | não se aplica: ninguém o altera por pedido                                | o estado de falha, com o incidente ou o fim da execução na linha do tempo            |

#### Lacunas da base que a parte herda

A numeração é a do guia. A correção delas não é desta parte; a parte 10 propõe uma issue só para a base (D37 dela).

- 3: nenhum alarme, e nenhum painel de medida de negócio até a resposta da D22.
- 4: o `process` não põe o `workspaceId` no `mdc`. A publicação recusada se acha pela linha do BFF, que o tem, com o mesmo `requestId`.
- 5: na consulta do `run-worker` ao `process`, o `requestId` se perde; o elo é o trace.
- 12: o motivo de um 422 ou de um 409 não está em log nem em medida.
- 17: os logs da pilha local duram 24 h; a execução longa se acompanha pela linha do tempo.

## 5. Fatias

Cada uma é sub-issue da #163 e cabe num PR (`PLAN/13-catalogo-de-nos-bpmn.md:86`). A 8.1 e a 8.2 vêm primeiro porque não esperam o catálogo da parte 1. Todo requisito da parte aparece em pelo menos uma fatia (conferido por programa).

### 5.1 Dependência do plano: o que precisa da parte 1 e o que pode começar antes

O plano marca a parte 8 como dependente só da parte 1 (`PLAN/13-catalogo-de-nos-bpmn.md:58`). O primeiro pacote da parte 1 está em andamento na branch `feat/GH-179-bpmn-errors` (lida só pelo nome; o conteúdo não foi aberto).

| O que a parte 8 usa da parte 1                                                        | Fatia da parte 1 | Fatias daqui           | É dependência de lógica ou de arquivo                     |
| ------------------------------------------------------------------------------------- | ---------------- | ---------------------- | --------------------------------------------------------- |
| catálogo 6, documento com declarações e editor                                        | F1 (#179)        | 8.3 a 8.5, 8.10 e 8.11 | de arquivo nas 8.3 e 8.4; de lógica na 8.11 (declarações) |
| falha de atividade como Error capturável                                              | F1               | 8.5, 8.8 e 8.10        | de lógica                                                 |
| número de semântica                                                                   | F1               | 8.2                    | de arquivo                                                |
| Message, `receive-task`, `messageRef` e dados (`P1/01-mensagens-sinais-erros.md:640`) | F4 (#182)        | 8.6 e 8.7              | de lógica                                                 |
| correlação por chave (uma só espera por chave)                                        | F5 (#183)        | 8.7                    | de lógica                                                 |
| Interface, Operation e `operationRef` (`P1/01-mensagens-sinais-erros.md:689`)         | F7 (#185)        | 8.8                    | de lógica                                                 |

Podem começar antes: a 8.1 inteira; da 8.2, o retrato, o contrato, o task e a tela, ficando para depois da F1 só o método em `Semantics.java`; e, na lógica, a 8.3 e a 8.4, que só esperam pela divisão de arquivos (D21). A F1 também altera `InterpreterWorkflow.java` (`P1/01-mensagens-sinais-erros.md:601`), que as 8.4, 8.5, 8.9 e 8.11 tocam; pela observabilidade, tocam também a 8.3, a 8.7 e, se a linha da borda ainda não existir, a 8.8.

Outras partes:

| Parte          | O que a 8 precisa dela                                                                                                                         | Fatia                |
| -------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | -------------------- |
| 2 (#189, #190) | bordas em toda atividade e timer que dispara                                                                                                   | 8.12                 |
| 6 (#161)       | StartQuantity                                                                                                                                  | 8.12                 |
| 9 (#164)       | implementation, renderings, resources e a raiz `atividades` (`09-recursos-e-interacao-humana.md:820`; `09-recursos-e-interacao-humana.md:342`) | 8.6, 8.9 e 8.12      |
| 10 (#165)      | laço e multi-instância                                                                                                                         | 8.12                 |
| 13 (#168)      | compensação como atributo comum                                                                                                                | 8.12                 |
| 14 (#169)      | ioSpecification, dados e associações                                                                                                           | 8.12                 |
| 15 (#170)      | instâncias de escopo com o mesmo ciclo de vida (`15-processo-raias-instancias.md:828`)                                                         | 8.9, se entrar antes |
| 18 (#173)      | Activity em coreografia                                                                                                                        | 8.12                 |

No sentido contrário, o plano faz a 9, a 10 e a 14 dependerem da 8 (`PLAN/13-catalogo-de-nos-bpmn.md:59`; `PLAN/13-catalogo-de-nos-bpmn.md:60`; `PLAN/13-catalogo-de-nos-bpmn.md:64`). O desenho da parte 9 mostra que só o 07:07-139 dela precisa da Manual Task daqui (fatia 8.4), e a 9 pode andar antes (`09-recursos-e-interacao-humana.md:414`; `09-recursos-e-interacao-humana.md:846`). A parte 3 cuida do `instantiate` da Receive Task (`P1/03-inicio-por-evento.md:532`), que não está na lista da parte 8.

### 8.1. Envelope preenchido no Enviar mensagem

- **Objetivo:** O envio passa a ter o envelope preenchido no editor, na biblioteca, no seletor e no diagrama da execução; a captura continua com o envelope vazado.
- **Depende de:** nada.
- **Estimativa:** 1. Conta: símbolo e estilo (0,5) e e2e (0,5).
- **Toca arquivos do primeiro pacote da parte 1:** não.
- **Projetos:** backoffice, backoffice-e2e.
- **Requisitos (3):** 01:01-153, 01:01-154, 01:01-155.
- **Casos da suíte de conformidade (0):** nenhum caso novo.
- **Ordem dentro da fatia:** Símbolo e estilo; teste do componente; e2e.
- **Arquivos por camada:**
  - Painel: FE/block-symbol.tsx, FE/block-symbol.spec.tsx, SCSS/_process-notation.scss (desenho próprio do envelope preenchido, porque o conjunto livre do CoreUI só tem o vazado).
  - E2E: E2E/process-node-catalog.spec.ts.
- **Observabilidade:** nenhum sinal novo. A fatia só troca o desenho do símbolo: nenhum pedido, fato, mensagem ou atividade muda, e o navegador não registra nada (GUIA, lacuna 16). O envio que o símbolo representa já se vê:
  - Linha do tempo: "Atividade iniciada" e "Atividade concluída" (`SH/process/timeline-text.ts:271` `'run.activity-started.v1': activityStartedText,` e `SH/process/timeline-text.ts:272` `'run.activity-completed.v1': activityCompletedText,`).
  - Log: uma linha por tentativa no `activity-worker` (`AW/cmd/activity-worker/activities.go:105` `logger.InfoContext(ctx, "activity_completed", "durationMs", durationMs)`).
  - Prova: só o e2e da fatia; não há sinal novo a conferir no ambiente local.
- **Prova por requisito:**
  - 01:01-153: e2e: o símbolo do envio é o preenchido e o da captura é o vazado. O canal fecha na 8.6.
  - 01:01-154: e2e que já insere o envio pela biblioteca; o id do nó sai no documento salvo.
  - 01:01-155: e2e: o nome digitado no envio aparece no bloco e no diagrama.

### 8.2. Dados do processo na tarefa de usuário

- **Objetivo:** Quem decide uma Tarefa humana ou Aprovação vê, só para leitura, os dados das etapas anteriores e as entradas do subprocesso que estavam no escopo quando a tarefa abriu.
- **Depende de:** D16 e D19; a F1 (#179) entrar, só para o número de semântica.
- **Estimativa:** 8 (era 5). Conta: retrato no interpretador e despacho (1), contrato e task (2), tela (1), caso e e2e (1), linha do corte com teste (0,5), painel novo com teste do módulo, ADR e guia (1). Dá 6,5, à mesma distância de 5 e de 8; vale o maior.
- **Toca arquivos do primeiro pacote da parte 1:** sim, só Semantics.java (um método nomeado e o número); o resto da fatia não toca arquivo da lista.
- **Projetos:** process-graph, run-worker, contracts, task-core, task, task-consumer, task-persistence, infra-local-observability, backoffice, backoffice-e2e.
- **Requisitos (7):** 09:09-101, 01:01-074, 01:01-075, 01:01-076, 01:01-333, 01:01-334, 08:08-199.
- **Casos da suíte de conformidade (2):** 09:09-101, 08:08-199.
- **Ordem dentro da fatia:** Retrato no interpretador e caso da suíte; contrato; task; tela; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/Semantics.java, PG/RunOpenStep.java, PG/RunOpenSteps.java.
  - Execução: RW/adapters/in/engine/EffectViews.java.
  - Contratos: CT/schemas/task.dispatched.v1.json (campo opcional data), apps/backend/task/openapi/openapi.yaml.
  - task: TQ/adapters/in/queue/Dispatches.java, TC/domain/model/TaskForm.java, TA/adapters/in/rest/TaskResponse.java, packages/task-persistence (TaskItem.java).
  - Painel e e2e: SH/process/task-decision-dialog.tsx, E2E/support/task-service/, E2E/process-tasks.spec.ts.
- **Observabilidade:**
  - Sozinho: o `task.dispatched.v1` com os dados sai pela outbox, com span, link e `traceparent`; o `task-consumer` mede a idade dele (`TQ/adapters/in/queue/CommandsHandler.java:146` `MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),`) e registra a falha (`TQ/adapters/in/queue/CommandsHandler.java:137` `"Inbox message failed; it returns to the queue messageId=%s"`).
  - Log: `WARN` `Task opened with process data cut`, com o `taskId` e quantos campos ficaram fora do teto, no `task-consumer`, que já tem as chaves da mensagem no `mdc`. O vizinho é a linha da conclusão pedida pelo cartão filho (`TQ/adapters/in/queue/InboxMessages.java:123` `LOG.infof("Completion requested by the child card handled taskId=%s"`). O corte é decidido no interpretador e viaja como marca no despacho; nenhum valor vai para o log.
  - Medida: nenhuma nova. A mensagem maior aparece na `MessageAge`, por `messageType`.
  - Trace: nada a escrever.
  - Painel (D22): cria o dashboard **Execuções** com os quadros "Avisos das execuções" e "Espera das tarefas por tipo".
  - Arquivos: `TQ/adapters/in/queue/InboxMessages.java`; `CT/schemas/task.dispatched.v1.json` (a marca do corte) e `CT/examples/task.dispatched.v1/` (com dados, com a marca e o exemplo inválido); `OBS/config/grafana-dashboard-runs.json` (novo), `OBS/main.tf` e `OBS/tests/observability_stack.tftest.hcl`; `ADR/0051-pilha-local-de-observabilidade.md`, `docs/guides/observabilidade-local.md` e `docs/guides/observabilidade-de-recurso-novo.md`, que hoje só preveem painel de serviço e da pilha.
  - Prova: teste da linha com as chaves, no molde de `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/OutboxFactsLogContextTest.java:66` `assertCorrelated("Automations ran ");`, e que a tarefa sem corte não a escreve; teste de contrato dos exemplos; teste do módulo Terraform, no molde de `OBS/tests/observability_stack.tftest.hcl:226` `run "grafana_links_logs_and_traces" {`, que confere o painel provisionado e o JSON válido. No fechamento, no ambiente local: a tarefa com dados acima do teto mostra o aviso na tela e a linha no quadro de avisos.
- **Prova por requisito:**
  - 09:09-101: caso em HumanTaskCases: o despacho leva os dados do escopo; teste do task; e2e: a tarefa mostra os dados. Fecha na 8.12, com os Data Objects da parte 14.
  - 01:01-074: e2e: tarefa de usuário montada, publicada e decidida (process-tasks).
  - 01:01-075: o mesmo e2e; id do nó no documento e na tarefa.
  - 01:01-076: o mesmo e2e; o nome do bloco aparece na caixa.
  - 01:01-333: o mesmo e2e, sobre o id.
  - 01:01-334: o mesmo e2e, sobre o nome.
  - 08:08-199: caso que já existe na suíte (TaskCases).

### 8.3. Tarefa abstrata

- **Objetivo:** Quem modela escolhe a Tarefa (abstrata), que conclui na própria ativação; a Etapa continua como está, mostrada como adaptação de Tarefa de usuário.
- **Depende de:** D04; a F1 na main.
- **Estimativa:** 5. Conta: catálogo e interpretador (1), validação (1), biblioteca, canvas e legenda (2), casos e e2e (1), efeito da passagem até o fato e a simulação (1). Dá 6; o valor mais próximo da escala é 5.
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, as duas cópias de node-types.json, block-specs.ts e block-notation.ts; pela observabilidade, também RunEffect.java e InterpreterWorkflow.java.
- **Projetos:** process-graph, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Requisitos (9):** 07:07-001, 07:07-062, 07:07-079, 07:07-243, 08:08-203, 01:01-071, 01:01-072, 01:01-073, 01:01-606.
- **Casos da suíte de conformidade (2):** 07:07-243, 08:08-203.
- **Ordem dentro da fatia:** Catálogo e casos; validação; painel; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeKind.java, PG/NodeTypes.java. O PG/RunSettle.java já atravessa a etapa sem resolução.
  - Validação: PC/domain/model/NodeRules.java (recusa campos a preencher na Tarefa abstrata).
  - Contratos: apps/backend/process/src/test/resources/node-types.json e E2E/support/process-service/node-types.json.
  - Painel: FE/model/blocks.ts, block-specs.ts, block-notation.ts, block-notation-keywords.ts, block-factory.ts, FE/nodes/node-types.ts.
  - Suíte e e2e: PGT/conformance/TaskCases.java, E2E/process-abstract-task.spec.ts (novo).
- **Observabilidade:**
  - Sozinho: só o estado `done` no diagrama, e só quando outro efeito do mesmo passo chama a projeção (`RW/adapters/in/engine/RunActivityCalls.java:85` `if (effects.isEmpty()) {`). Na linha do tempo, nada.
  - A escrever (D23): a passagem pela Tarefa abstrata emite o `StepResolved` de origem ENGINE, com a saída seguida, e o workflow o projeta como a decisão automática (`RW/adapters/in/engine/InterpreterWorkflow.java:1472` `new EffectView.DecisionTaken(null, taken.step(),`). Dali em diante tudo existe: o fato, a frase (`SH/process/timeline-text.ts:235` `'run.step-decided.v1': decidedText,`) e a marca no diagrama (`FE/execucao/run-step-states.ts:21` `const DECIDED = 'run.step-decided.v1';`).
  - Simulação: a origem `engine` entra na lista do leitor (`SH/api/process-simulation-trail-readers.ts:41` `const RESOLVERS: readonly ResolvedBy[] = [`) e na frase da trilha (`FE/simulation-trail-text.ts:25` `const RESOLVED_BY_TEXT: Readonly<Record<ResolvedBy, string>> = {`). Sem isso, o painel recusa o efeito.
  - Log e medida: nenhum. O fato já é o registro durável, e a passagem é frequente demais para uma linha.
  - Trace: sozinho, a atividade `Project` que grava o fato.
  - Painel: nenhum quadro. A tarefa não chama nada e não falha sozinha; a tela da execução mostra que ela passou.
  - Arquivos: `PG/RunEffect.java` (a origem ENGINE, que a 8.5 também usa: quem entrar primeiro cria), `PG/RunSettle.java`, `RW/adapters/in/engine/InterpreterWorkflow.java`, `SH/api/process-simulation-contract.ts`, `SH/api/process-simulation-trail-readers.ts`, `FE/simulation-trail-text.ts` e `E2E/support/execution/`.
  - Prova: caso do interpretador que confere o efeito; teste do workflow que confere o fato projetado, também quando a passagem é o único efeito do passo; história gravada nas duas listas de replay; testes do leitor e da trilha da simulação; e2e com "Etapa X resolvida" na linha do tempo. No fechamento, no ambiente local: o fato na linha do tempo, com o autor do sistema.
- **Prova por requisito:**
  - 07:07-001: teste do catálogo: a Tarefa abstrata é Activity; e2e.
  - 07:07-062: teste do catálogo e e2e.
  - 07:07-079: e2e: a Task sem especificação é montada e executada.
  - 07:07-243: caso em TaskCases: a ficha passa pela tarefa na ativação.
  - 08:08-203: caso em TaskCases: nenhuma espera é aberta, nem tarefa.
  - 01:01-071: e2e: a Tarefa abstrata existe na biblioteca.
  - 01:01-072: teste de ida e volta do documento, sobre o id.
  - 01:01-073: e2e: o nome aparece no bloco.
  - 01:01-606: teste do catálogo: Activity atômica.

### 8.4. Tarefa manual

- **Objetivo:** A pessoa desenha a Manual Task com instruções e responsável; com acompanhamento, a caixa mostra a instrução e um botão "Concluído"; sem acompanhamento, a instrução chega como aviso e o fluxo segue.
- **Depende de:** D02; a F1 na main.
- **Estimativa:** 8. Conta: catálogo e validação (1), interpretador e worker (2), task sem ciclo de gestão (2), caixa e propriedades (2), casos e e2e (1), fato da instrução entregue e as frases (1). Dá 9; o valor mais próximo da escala é 8.
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, NodeField.java, RunStep.java, RunEffect.java, as duas cópias de node-types.json, block-specs.ts, block-notation.ts, properties/ e o openapi do process.
- **Projetos:** process-graph, process-core, process, run-core, run-worker, contracts, task-core, task, task-consumer, task-persistence, backoffice, backoffice-e2e.
- **Requisitos (6):** 07:07-125, 07:07-141, 07:07-143, 07:07-144, 07:07-240, 08:08-200.
- **Casos da suíte de conformidade (4):** 07:07-141, 07:07-143, 07:07-240, 08:08-200.
- **Ordem dentro da fatia:** Catálogo e validação; interpretador e casos; worker; task; painel; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeKind.java, NodeTypes.java, NodeField.java (trackCompletion), RunStep.java, RunSettle.java, RunEffect.java (InstructionIssued).
  - Validação: PC/domain/model/NodeRules.java (sem campos, prazo, borda própria de decisão nem compensação de pessoa).
  - Execução: RC/domain/model/TaskForm.java, RW/adapters/in/engine/EffectViews.java e InterpreterWorkflow.java.
  - Contratos: CT/schemas/task.dispatched.v1.json (nodeKind manual-task e campo informational), apps/backend/task/openapi/openapi.yaml.
  - task: TC/domain/model/TaskForm.java, TaskState.java (informed), HumanTask.java (sem assumir, reatribuir nem vencer), TQ/adapters/in/queue/Dispatches.java, packages/task-persistence.
  - Painel e e2e: FE/properties/block-fields.tsx, FE/model/block-specs.ts e block-notation.ts, FE/tarefas/ (filtro Instruções), SH/process/task-decision-dialog.tsx e task-kind-text.ts, E2E/process-manual-task.spec.ts (novo).
- **Observabilidade:**
  - Sozinho, com acompanhamento: o despacho com span e link, a idade da mensagem, a tarefa aberta no histórico, a `request_completed` da conclusão e a espera medida, com `stepKind` `MANUAL_TASK`, porque o valor é o nome do tipo (`TP/DynamoTasks.java:171` `Map.of("stepKind", task.form().kind().name())));`).
  - A escrever, sem acompanhamento: o fato `task.informed.v1`, depois do `task.opened.v1` (D24), com o texto no histórico da tarefa (`SH/process/task-activity-text.ts:12` `const TEXT_BY_TYPE: Readonly<Record<string, string>> = {`) e a frase "Instrução entregue" na linha do tempo da execução, porque a de hoje diz que a etapa espera uma pessoa (`SH/process/timeline-text.ts:234` `à espera de uma pessoa`).
  - Log: nenhuma linha nova. A entrega é fato, e a recusa de assumir ou reatribuir é regra: fica o status na `request_completed` (`apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `erro esperado, sem log`).
  - Medida: nenhuma nova. A instrução sem acompanhamento fica fora da `HumanWaitTime` (`TP/DynamoTasks.java:176` `if (fact instanceof TaskFact.TaskDecided) {`).
  - Trace: nada a escrever; a história gravada dos dois caminhos entra nas duas listas de replay.
  - Painel (D22): o quadro "Espera das tarefas por tipo", da 8.2, passa a mostrar a Tarefa manual.
  - Arquivos: `TC/domain/model/TaskFact.java` e `HumanTask.java`, `TP/EventBodies.java`, `SH/process/task-activity-text.ts`, `SH/process/timeline-text.ts`, `CT/examples/task.dispatched.v1/`, `RWT/adapters/in/engine/` e `E2E/support/task-service/task-activity.ts`.
  - Prova: teste da abertura no `task-core`, que confere os dois fatos; `EventBodiesTest` da `task-persistence`; teste da medida, no molde de `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTasksMetricTest.java:43` `void measuresTheHumanWaitFromTheOpeningToTheDecision() throws Exception {`, com o tipo novo e com a instrução que não mede; `timeline-text.spec.ts` e `task-activity-text.spec.ts`; e2e com a frase da entrega. No fechamento, no ambiente local: as duas formas na linha do tempo e a medida com `MANUAL_TASK`.
- **Prova por requisito:**
  - 07:07-125: e2e: montar, publicar, executar e concluir a Manual Task pela caixa.
  - 07:07-141: caso em TaskCases: nenhum prazo, decisão de caminho nem campo; teste do task: assumir e reatribuir são recusados.
  - 07:07-143: caso em TaskCases: sem acompanhamento, o fluxo segue na ativação.
  - 07:07-144: teste do catálogo: nenhum atributo BPMN além dos de Activity.
  - 07:07-240: caso em TaskCases e e2e: a instrução chega à pessoa ou ao papel e a conclusão segue o fluxo.
  - 08:08-200: o mesmo e2e, na execução.

### 8.5. Script Task em CEL

- **Objetivo:** A pessoa escreve o script e declara os campos do resultado; o motor executa na ativação, grava o resultado e conclui; sem script, a tarefa conclui como a abstrata.
- **Depende de:** D07 e D08; a F1 na main (o Error capturável).
- **Estimativa:** 8. Conta: dialeto CEL (2), catálogo e validação (2), execução, saída e erro (2), editor e simulação (1), casos e e2e (1), linhas da falha com teste, texto do código e quadro (1). Dá 9; o valor mais próximo da escala é 8.
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, NodeField.java, RunEffect.java, as duas cópias de node-types.json, block-specs.ts, block-notation.ts, properties/ e o openapi do process.
- **Projetos:** process-graph, process-cel, process-core, process, run-worker, infra-local-observability, backoffice, backoffice-e2e.
- **Requisitos (9):** 07:07-132, 07:07-133, 07:07-135, 07:07-136, 07:07-137, 07:07-138, 07:07-242, 08:08-202, 09:09-103.
- **Casos da suíte de conformidade (5):** 07:07-133, 07:07-138, 07:07-242, 08:08-202, 09:09-103.
- **Ordem dentro da fatia:** Dialeto e testes; catálogo e validação; interpretador e casos; incidente; editor e simulação; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeKind.java, NodeTypes.java (o tipo já aceita borda de erro, antes da B1 da parte 2), NodeField.java (script, scriptFormat), RunSettle.java, RunRules.java, RunEffect.java (ResolvedBy.ENGINE); PGP/ExpressionEngine.java (avaliar e conferir script).
  - Adaptador: PCEL/CelExpressionEngine.java (dialeto do script com CelExtensions.bindings e tetos).
  - Validação: PC/domain/model/ScriptRules.java (novo); PA/in/rest/SimulationReader.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (incidente script_error).
  - Painel e e2e: FE/properties/script-fields.tsx (novo), FE/model/block-specs.ts e block-notation.ts, E2E/process-script-task.spec.ts (novo), PGT/conformance/TaskCases.java.
- **Observabilidade:**
  - Sozinho: nada da avaliação, que roda dentro do workflow. Depois do fato, a linha do tempo e os dados da etapa (`RW/adapters/in/engine/RunActivityCalls.java:90` `StepStatesView.of(plan, state, unchecked)));`).
  - Sucesso: o `StepResolved` de origem ENGINE vira `run.step-decided.v1` (D23, com o que a 8.3 descreve). O resultado aparece nos dados da execução, e não na linha do tempo nem no log.
  - Falha: `WARN` `Script parou num incidente`, com `run`, `operação`, `ativação`, `código` e `motivo`, ao lado da linha da atividade (`RW/adapters/in/engine/InterpreterWorkflow.java:1670` `log.warn("Atividade parou num incidente run={} ativação={} origem={}"`). Se a borda captura, `WARN` `Erro da etapa seguiu pela borda`, com a origem `script`. O teto de iterações e o de tamanho saem no motivo (`PCEL/FailureMessages.java:25` `static final String ITERATION_LIMIT = "A expressão excedeu o limite de cálculo.";`).
  - Tela: o código `script_error` ganha texto no incidente (`SH/process/incident-text.ts:20` `const ACTIVITY_FAILURE_TEXT: Readonly<Record<string, string>> = {`).
  - Medida: nenhuma. A linha de medida não se cala no replay (D25); a contagem das falhas sai da linha de log.
  - Trace: nada a escrever; o script não tem span. A história gravada do sucesso e da falha entra nas duas listas de replay.
  - Painel (D22): quadro "Scripts que falharam".
  - Arquivos: `RW/adapters/in/engine/InterpreterWorkflow.java`, `SH/process/incident-text.ts`, os três arquivos da origem `engine` na simulação (se a 8.3 não tiver entrado) e `OBS/config/grafana-dashboard-runs.json`.
  - Prova: teste do workflow que lê a linha com o `CapturedLog` (`RWT/CapturedLog.java:39` `public ExtLogRecord lineStartingWith(String start) {`), na falha com incidente e na falha capturada; teste que põe um valor conhecido na entrada e confere que ele não aparece em linha nenhuma; `incident-text.spec.ts`; e2e da falha com o motivo na tela. No fechamento, no ambiente local: um script que divide por zero, o incidente na lista e a linha achada pelo `requestId` do pedido que iniciou a execução (D26).
- **Prova por requisito:**
  - 07:07-132: e2e: montar, publicar e executar o Script Task.
  - 07:07-133: caso: o script roda na ativação e a tarefa conclui quando ele termina.
  - 07:07-135: teste do catálogo: os atributos de Activity mais scriptFormat e script.
  - 07:07-136: teste de validação: script sem MIME é recusado; formato desconhecido é recusado na publicação.
  - 07:07-137: teste de validação e e2e: o script é opcional e gravado.
  - 07:07-138: caso: sem script, a ficha passa na ativação.
  - 07:07-242: caso: a saída do script vira o dado da etapa.
  - 08:08-202: caso e e2e na execução, com a falha capturada pela borda de erro.
  - 09:09-103: caso: o script lê etapas e entrada e escreve os campos do resultado. Fecha na 8.12, com os Data Objects da parte 14.

### 8.6. Implementação, indicadores e canal do envio

- **Objetivo:** Cada tarefa de serviço, envio e recebimento mostra e grava o implementation conferido contra a atividade; a atividade pode declarar um indicador; o envio para de oferecer canal que nada envia.
- **Depende de:** D05, D06 e D18; a F4 (#182), pelo receive-task; a fatia 9.8 da parte 9, pelo implementation da User Task.
- **Estimativa:** 5. Conta: contrato de atividade e catálogo (1), validação (1), propriedades e indicador (2), e2e (1).
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, NodeField.java, as duas cópias de node-types.json, properties/ e o openapi do process.
- **Projetos:** process-graph, contracts, activity-worker, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Requisitos (10):** 01:01-153, 01:01-336, 01:01-346, 07:07-078, 07:07-088, 07:07-090, 07:07-091, 07:07-103, 07:07-122, 07:07-234.
- **Casos da suíte de conformidade (2):** 07:07-091, 07:07-234.
- **Ordem dentro da fatia:** Contrato de atividade; catálogo e validação; propriedades; e2e.
- **Arquivos por camada:**
  - Catálogo: PG/NodeField.java (implementation), NodeTypes.java, ActivityType.java.
  - Contratos: CT/activities/activity-type.schema.json, http.request.v1.json e email.send.v1.json; apps/backend/process/openapi/openapi.yaml.
  - Worker de atividades: AW/internal/catalog/ (aceitar os campos novos).
  - process e run: PC/application/service/ListActivityTypes.java, PC/domain/model/ActivityIssues.java, RW/adapters/in/engine/ActivityCatalog.java.
  - Painel e e2e: FE/properties/block-fields.tsx e activity-fields.tsx, FE/block-symbol.tsx (indicador), FE/activity-choices.ts, E2E/process-activities.spec.ts.
- **Observabilidade:** nenhum sinal novo; a fatia prova os que já existem. O implementation é conferido na publicação e não muda o que executa: a atividade continua escolhendo o conector.
  - Publicação recusada: 422 na `request_completed` do `process` e do BFF e nas medidas da rota (`PA/in/rest/ErrorMapper.java:64` `case INVALID_GRAPH, INVALID_DESTINATION -> UNPROCESSABLE;`). O motivo aparece no bloco, e não no log: é recusa de regra (`apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `erro esperado, sem log`).
  - Catálogo com os campos novos: a partida do `run-worker` já escreve as versões carregadas (`RW/adapters/in/engine/EngineWorker.java:73` `"Worker do Temporal ouvindo a fila de tarefas %s no namespace %s, versão %s, atividades %s",`), e um catálogo quebrado impede os dois workers de subir (`AW/internal/catalog/catalog.go:46` `para o worker não subir com o catálogo quebrado`).
  - Medida: a duração e a falha continuam por `Connector` e `activity`. O `implementation` não vira propriedade, porque a versão da atividade já o determina.
  - Trace e painel: nada a escrever.
  - Arquivos: nenhum além dos da fatia.
  - Prova: teste do `process` que confere o 422 com o problema do bloco; `ActivityCatalogTest` no `run-worker` e `catalog_test.go` no `activity-worker`, com os campos novos e com a entrada inválida; e2e com o problema no bloco. No fechamento, no ambiente local: a linha de partida dos dois workers e a publicação recusada no dashboard **Serviço**, na rota das versões.
- **Prova por requisito:**
  - 01:01-153: e2e: o envio não mostra canal, destinatário nem conteúdo soltos; o marcador vem da 8.1.
  - 01:01-336: teste e e2e do implementation da User Task criado pela fatia 9.8.
  - 01:01-346: teste de validação: implementation que não combina é recusado.
  - 07:07-078: e2e: uma atividade com indicador aparece com ele no bloco.
  - 07:07-088: teste: ##unspecified, ##WebService e URI, com a grafia da D01.
  - 07:07-090: e2e: o envio a um destinatário externo, como hoje.
  - 07:07-091: caso que já existe na suíte.
  - 07:07-103: o mesmo teste do 07:07-088, no envio.
  - 07:07-122: o mesmo teste, no recebimento.
  - 07:07-234: caso que já existe na suíte.

### 8.7. Send e Receive Task com Message

- **Objetivo:** Envio e recebimento com Message têm um só Data Input ou Data Output, do tipo da Message; sem Data Input a mensagem segue vazia; sem Data Output a carga não entra no processo.
- **Depende de:** a F4 (#182) e a F5 (#183); D13.
- **Estimativa:** 5. Conta: regras de Data Input e Data Output (2), marcador do recebimento e painel (1), casos (1), e2e (1), linha da carga descartada com teste (0,5). Dá 5,5; o valor mais próximo da escala é 5.
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java (receive-task, criado pela F4), as duas cópias de node-types.json, block-notation.ts, properties/ e o openapi do process; pela observabilidade, também InterpreterWorkflow.java.
- **Projetos:** process-graph, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Objeto e lista (25/12/2026):** a fatia 14.2 aceita os dois na estrutura e recusa publicar a carga que os leva (`nested-payload-structure`). Esta fatia leva os dois até a execução: plano compilado, ajuste dos valores, expressões, entrada pela API e pela fila, e versão nova dos contratos `run.message-requested`, `run.message-publication-requested` e `run.signal-publication-requested`, com o consumidor antes. A recusa sai por último. O contrato está no [retorno da 14.2](../13-levantamento/retornos/retorno-14-2-servico.md).
- **Requisitos (16):** 01:01-156, 01:01-157, 01:01-158, 07:07-094, 07:07-104, 07:07-105, 07:07-111, 07:07-235, 08:08-194, 08:08-195, 09:09-095, 09:09-096, 09:09-097, 09:09-098, 09:09-099, 09:09-100.
- **Casos da suíte de conformidade (6):** 07:07-105, 07:07-235, 08:08-194, 08:08-195, 09:09-097, 09:09-100.
- **Ordem dentro da fatia:** Regras e testes; casos; painel; e2e.
- **Arquivos por camada:**
  - Catálogo: PG/NodeTypes.java ("Enviar dados" e "Receber dados").
  - Validação: PC/domain/model/ActivityIssues.java e MessageTaskRules.java (novo).
  - Painel: FE/model/block-notation.ts (envelope vazado do recebimento), FE/properties/block-fields.tsx e data-mappings-editor.tsx.
  - Suíte e e2e: PGT/conformance/TaskCases.java, E2E/process-message-tasks.spec.ts (novo).
- **Observabilidade:**
  - Sozinho: no envio, os fatos e a linha da atividade, como hoje. No recebimento, os fatos da espera e da chegada são da F4 (#182) e não foram conferidos.
  - Log: `INFO` `Carga da mensagem fora do processo: a tarefa não tem Data Output`, com `run`, `operação` e `ativação`. O código recebe um dado e o deixa de fora: sem a linha, quem procura o dado não acha o motivo. O nível é o do vizinho que não muda nada (`RW/adapters/in/engine/InterpreterWorkflow.java:1685` `log.info("Atividade encerrada depois de a etapa sair; nada muda run={}"`). A carga não vai para o log.
  - A mensagem que sai vazia, sem Data Input, não ganha linha: nenhum dado se perde, e o envio já tem o fato e a linha da tentativa.
  - Medida, trace e painel: nada a escrever. A recusa das regras de Data Input e Data Output é o 422 da publicação.
  - Arquivos: `RW/adapters/in/engine/InterpreterWorkflow.java`.
  - Prova: teste do workflow que confere a linha com o `CapturedLog` na tarefa sem Data Output e a ausência dela na tarefa com Data Output, e que o corpo não aparece; história gravada nas duas listas de replay, se a F4 não trouxer a dela. No fechamento, no ambiente local: a mesma mensagem nas duas tarefas, e a linha só numa.
- **Prova por requisito:**
  - 01:01-156: e2e: a Receive Task montada, publicada e concluída pela mensagem.
  - 01:01-157: teste de ida e volta, sobre o id.
  - 01:01-158: e2e: o nome aparece no bloco e na execução.
  - 07:07-094: teste de validação das restrições com Message.
  - 07:07-104: e2e: a mensagem chega de fora pela tela da execução ou pela integração da F4.
  - 07:07-105: caso: a tarefa conclui quando a mensagem chega.
  - 07:07-111: teste do catálogo: atributos de Activity, outputSet e Data Output.
  - 07:07-235: caso: a tarefa espera e o Data Output recebe os dados.
  - 08:08-194: caso: o Data Input preenche a Message e o envio conclui.
  - 08:08-195: caso: a espera abre e conclui com o Data Output preenchido.
  - 09:09-095: teste de validação: no máximo um InputSet e um Data Input.
  - 09:09-096: teste de validação: tipo equivalente ao ItemDefinition da Message.
  - 09:09-097: caso: sem Data Input, a mensagem sai vazia.
  - 09:09-098: teste de validação: no máximo um OutputSet e um Data Output.
  - 09:09-099: teste de validação: tipo do Data Output.
  - 09:09-100: caso: sem Data Output, a carga não vira dado.

### 8.8. Service Task sobre Operation e fault

- **Objetivo:** A tarefa de serviço aponta uma Operation, tem um só Data Input e um só Data Output do tipo das Messages dela, e o fault do serviço vira erro interruptivo.
- **Depende de:** a F7 (#185), a F4 e a F1; D15.
- **Estimativa:** 5. Conta: regras de Operation (2), painel (1), casos e e2e (2), linha do erro na borda com teste (0,5). Dá 5,5; o valor mais próximo da escala é 5.
- **Toca arquivos do primeiro pacote da parte 1:** sim: properties/ e o openapi do process; pela observabilidade, também InterpreterWorkflow.java, se a linha da borda ainda não existir.
- **Projetos:** process-graph, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Objeto e lista (25/12/2026):** a entrada e a saída da Operation usam o ajuste de valores da 8.7. O `activity-worker` fica de fora: o conector HTTP lê e devolve o corpo como texto (`internal/httpcall/call.go`, `connector.go`), e levar objeto e lista até ele é da fatia I10 da #186.
- **Requisitos (14):** 01:01-077, 01:01-078, 01:01-079, 01:01-344, 01:01-345, 01:01-347, 07:07-081, 07:07-083, 07:07-231, 07:07-232, 08:08-192, 08:08-193, 09:09-093, 09:09-094.
- **Casos da suíte de conformidade (4):** 07:07-231, 07:07-232, 08:08-192, 08:08-193.
- **Ordem dentro da fatia:** Regras; casos; painel; e2e.
- **Arquivos por camada:**
  - Validação: PC/domain/model/InterfaceRules.java (da F7) e ActivityIssues.java.
  - Painel: FE/properties/activity-fields.tsx.
  - Suíte e e2e: PGT/conformance/TaskCases.java, E2E/process-activities.spec.ts e process-run-activity.spec.ts.
- **Observabilidade:**
  - Sozinho: os fatos da atividade, a linha por tentativa com `kind` e `code` (`AW/cmd/activity-worker/activities.go:110` `logger.WarnContext(ctx, "activity_failed", "durationMs", durationMs, "kind", activityErr.Kind,`), a duração e a falha por conector (`AW/cmd/activity-worker/connector_metrics.go:63` `{name: metricCallDuration, unit: unitMilliseconds, value: elapsed.Milliseconds()},`) e o span da atividade.
  - Log: o fault que a borda captura escreve `WARN` `Erro da etapa seguiu pela borda`, com a origem `activity`, o código do fault e a borda; sem captura, vale a linha do incidente, que já existe. Quem entrar primeiro, esta fatia ou a 8.5, escreve a linha, se a F1 não a trouxer.
  - Medida, trace e painel: nada novo. O fault conta como falha do conector, com `outcome` `refused`, `unanswered` ou `not_sent`.
  - Tela: a Operation escolhida aparece no bloco; na linha do tempo, "Atividade iniciada" segue com o título e a conexão.
  - Arquivos: `RW/adapters/in/engine/InterpreterWorkflow.java`, só se a linha ainda não existir.
  - Prova: teste do workflow com o fault capturado e o não capturado, conferindo a linha de cada caso e que ela não traz o corpo da resposta; e2e com a borda de erro. No fechamento, no ambiente local: um destino que devolve erro, a linha com o código e o caminho da borda na linha do tempo.
- **Prova por requisito:**
  - 01:01-077: e2e que já monta e executa a tarefa de serviço.
  - 01:01-078: o mesmo e2e, sobre o id.
  - 01:01-079: o mesmo e2e, sobre o nome.
  - 01:01-344: o mesmo e2e, sobre o id.
  - 01:01-345: o mesmo e2e, sobre o nome.
  - 01:01-347: teste de validação: operationRef de uma Operation que existe.
  - 07:07-081: e2e: serviço web (HTTP) e aplicação automatizada (e-mail).
  - 07:07-083: teste de validação das restrições de inputSet e outputSet.
  - 07:07-231: caso que já existe na suíte.
  - 07:07-232: caso que já existe na suíte.
  - 08:08-192: caso: os dados da inMessage saem do Data Input e o Data Output vem da outMessage.
  - 08:08-193: caso: o fault devolvido vira Error e interrompe a tarefa; e2e com a borda de erro da F1.
  - 09:09-093: teste de validação: um só Message Data Input, do tipo da inMessageRef.
  - 09:09-094: teste de validação: um só Data Output, do tipo da outMessageRef.

### 8.9. Estado da instância da Activity

- **Objetivo:** A execução mostra o state de cada atividade, com o ciclo de vida da Figura 13.2, e as expressões o leem.
- **Depende de:** D17; a F1; as fatias 9.1 e 9.5 da parte 9 (raiz atividades); a fatia F13 da parte 15, se entrar antes.
- **Estimativa:** 8. Conta: interpretador (3), projeção e contrato do run (2), telas (2), casos e e2e (1).
- **Toca arquivos do primeiro pacote da parte 1:** sim: Interpreter.java, RunEffect.java e o openapi do run.
- **Projetos:** process-graph, process-cel, run-core, run-worker, run-persistence, run, backoffice, backoffice-e2e.
- **Requisitos (6):** 07:07-027, 07:07-028, 07:07-208, 07:07-209, 07:07-217, 07:07-218.
- **Casos da suíte de conformidade (4):** 07:07-208, 07:07-209, 07:07-217, 07:07-218.
- **Ordem dentro da fatia:** Tipo e transições com casos; projeção e API; telas; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/LifecycleState.java (novo, se ninguém o tiver criado), RunStepStates.java, RunState.java, Interpreter.java, RunEffect.java, RunExpressions.java; PGP/ExpressionEngine.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java, packages/run-persistence, apps/backend/run/openapi/openapi.yaml.
  - Painel e e2e: FE/execucao/run-step-states.ts e run-diagram.tsx, E2E/support/run-service/, E2E/process-runs.spec.ts.
- **Observabilidade:**
  - Sozinho: o estado de cada etapa vai em toda projeção (`RW/adapters/in/engine/RunActivityCalls.java:90` `StepStatesView.of(plan, state, unchecked)));`), e o painel o lê em tempo real pelo registro de mudanças do fato.
  - A escrever: a transição sem efeito não chama a projeção (`RW/adapters/in/engine/RunActivityCalls.java:85` `if (effects.isEmpty()) {`) e não chegaria à tela. Cada transição da Figura 13.2 que a tela mostra sai com um efeito, do mesmo `RunEffect.java` que a fatia já altera.
  - Log: nenhuma linha por transição. O fato que a causou (tarefa, decisão, incidente ou fim) já é o registro, e uma linha por etapa seria ruído. A falha que leva a Terminated já tem o fato do incidente ou o `run.closed.v1`, com o motivo.
  - Medida: nenhuma. O tempo em cada estado é monitoramento por elemento, decisão da parte 15 (D08 de `15-processo-raias-instancias.md`).
  - Trace e painel: nada a escrever; quem opera vê o estado no diagrama e nos detalhes da etapa.
  - Cuidado: na projeção e em qualquer linha, o valor vai em minúsculas, como os de hoje (`RW/adapters/in/engine/StepStatesView.java:90` `.toLowerCase(Locale.ROOT));`); com maiúscula, o Collector o corta no Loki (`OBS/config/collector.yaml:143` `(?i:\\b(?:code|state)`).
  - Arquivos: os da fatia, mais `RW/adapters/in/engine/StepStatesView.java`.
  - Prova: teste do workflow com um passo em que a única mudança é a transição, conferindo que ela é projetada; teste do valor em minúsculas; `run-step-states.spec.ts`; e2e com o estado no diagrama. No fechamento, no ambiente local: uma execução do começo ao fim, com o estado mudando na tela sem recarregar.
- **Prova por requisito:**
  - 07:07-027: caso e teste: expressão lê atividades.<chave>.state.
  - 07:07-028: teste: state nasce None e segue os valores da Figura 13.2.
  - 07:07-208: caso: as transições de uma atividade do começo ao fim.
  - 07:07-209: caso: Ready com a ficha que chegou. Fecha na 8.12, com o StartQuantity da parte 6.
  - 07:07-217: caso: falha no ambiente leva a Terminated.
  - 07:07-218: caso: fim sem anomalia passa por Completing antes de Completed.

### 8.10. Business Rule Task com motor externo

- **Objetivo:** A pessoa desenha a Business Rule Task, escolhe a atividade ou Operation do motor de regras e mapeia a entrada; o resultado vira o dado da etapa. Até a 8.11, a publicação recusa ##unspecified com o motivo.
- **Depende de:** D09; a F1 (erro); o implementation da 8.6.
- **Estimativa:** 8. Conta: catálogo e validação (2), execução pela atividade (2), painel (2), casos e e2e (2), quadro dos conectores (0,5). Dá 8,5; o valor mais próximo da escala é 8.
- **Toca arquivos do primeiro pacote da parte 1:** sim: NodeTypes.java, RunStep.java, as duas cópias de node-types.json, block-specs.ts, block-notation.ts, properties/ e o openapi do process.
- **Projetos:** process-graph, process-core, process, run-worker, infra-local-observability, backoffice, backoffice-e2e.
- **Requisitos (5):** 07:07-127, 07:07-130, 07:07-131, 07:07-241, 08:08-201.
- **Casos da suíte de conformidade (2):** 07:07-241, 08:08-201.
- **Ordem dentro da fatia:** Catálogo e validação; casos; execução; painel; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeKind.java, NodeTypes.java (aceita borda de erro), RunStep.java, ActivityBlocks.java.
  - Validação: PC/domain/model/BusinessRuleRules.java (novo).
  - Painel e e2e: FE/model/block-specs.ts e block-notation.ts, FE/properties/block-fields.tsx, E2E/process-business-rule-task.spec.ts (novo), PGT/conformance/TaskCases.java.
- **Observabilidade:**
  - Sozinho: a regra externa é uma atividade do catálogo e traz tudo o que ela tem: os fatos com o título e a conexão, a linha por tentativa com `activity`, `runId` e `activationId`, a duração e a falha do conector, o span e, na falha, a linha e o incidente (`RW/adapters/in/engine/InterpreterWorkflow.java:1670` `log.warn("Atividade parou num incidente run={} ativação={} origem={}"`).
  - Log: nenhuma linha nova; o erro capturado usa a linha da borda, da 8.5 ou da 8.8. A publicação que recusa `##unspecified` é 422, com o motivo no bloco.
  - Medida: nenhuma nova. A chamada ao motor se separa das outras por `activity` e, na execução, por `activationId` (`AW/cmd/activity-worker/connector_metrics.go:53` `"activity":     request.Activity.TaskName(),`).
  - Trace: nada a escrever; a história gravada da tarefa entra nas duas listas de replay.
  - Painel (D22): quadro "Conectores por atividade".
  - Arquivos: `OBS/config/grafana-dashboard-runs.json`.
  - Prova: teste do workflow que confere os fatos de início e fim no tipo novo e o incidente na falha; o teste do conector que já existe (`AW/cmd/activity-worker/connector_metrics_test.go:150` `func TestConnectorsMedemCadaConectorComOTipoDaConexao(t *testing.T) {`) não muda; e2e com a frase da atividade na linha do tempo. No fechamento, no ambiente local: a regra num receptor de teste, a medida no quadro e o trace do pedido até a chamada.
- **Prova por requisito:**
  - 07:07-127: e2e: montar, publicar e executar com o motor externo simulado.
  - 07:07-130: teste do catálogo: atributos de Activity mais implementation.
  - 07:07-131: teste de validação dos valores e do padrão ##unspecified.
  - 07:07-241: caso: a regra é chamada na ativação e a tarefa conclui quando ela termina.
  - 08:08-201: caso e e2e, com o resultado como dado.

### 8.11. Motor de regras da plataforma (DMN) e editor de tabelas

- **Objetivo:** Com ##unspecified, a Business Rule Task usa uma tabela de decisão escrita na tela, guardada na versão do processo e avaliada pela plataforma.
- **Depende de:** D09 a D12; a F1 (declarações e diálogo Definições); a 8.10.
- **Estimativa:** 21. Conta: porta, lib e adaptador (3), declarações, documento e validação (3), execução no worker (3), editor de tabela (8), simulação (1), casos e e2e (3), medidas, fatos, falha sem repetição e quadro (1,5). Dá 22,5; o valor mais próximo da escala é 21.
- **Toca arquivos do primeiro pacote da parte 1:** sim: Graph.java (declarações da F1), DocumentReader.java, DocumentWriter.java, NodeField.java, RunCompiler.java, RunStep.java e o openapi do process.
- **Projetos:** process-graph, process-dmn (novo), process-document, process-core, process, outbox, run-worker, infra-local-observability, backoffice, backoffice-e2e.
- **Requisitos (5):** 07:07-127, 07:07-130, 07:07-131, 07:07-241, 08:08-201.
- **Casos da suíte de conformidade (0):** nenhum caso novo.
- **Ordem dentro da fatia:** Porta, lib e testes; declarações e validação; worker; editor; simulação; e2e.
- **Arquivos por camada:**
  - Interpretador e porta: PG/DecisionTable.java (novo), PG/Declarations.java (da F1), PGP/DecisionEngine.java (novo).
  - Adaptador: packages/process-dmn (gerado por lib-java), com os locks e o verification-metadata.xml do Gradle.
  - Documento e validação: PD/DocumentReader.java e DocumentWriter.java; PC/domain/model/DecisionRules.java (novo).
  - Execução: RW/adapters/in/engine/ (atividade EvaluateDecision e marcador bpmn-decisions em InterpreterWorkflow.java).
  - Painel e e2e: FE/definitions/ (aba Decisões e o editor), E2E/process-decision-tables.spec.ts (novo).
- **Observabilidade:**
  - Sozinho: os spans da atividade `EvaluateDecision`, no trace do início da execução, e a falha de cada tentativa em `WARN`, pelo SDK.
  - Fatos: os da atividade, sem tipo novo. O início leva o nome da tabela como título e "Motor de regras da plataforma" como conexão, porque o núcleo exige um nome (`RC/domain/model/InterpreterEffect.java:238` `Texts.require(connectionName, "o nome da conexão");`). O fim leva no resumo as regras que casaram, ou que nenhuma casou; nenhum valor de entrada ou de saída entra no fato.
  - Falha: código `decision_error`, sem repetição, com texto no painel e a linha do incidente que já existe. As atividades Java do workflow tentam de novo sem limite (`RW/adapters/in/engine/RunActivityCalls.java:41` `WHY: a atividade tenta de novo sem limite`): a tabela com erro repetiria o aviso para sempre, sem incidente. A atividade nova tem política própria, e a falha da tabela sai como `ActivityFailed` (`RW/adapters/in/engine/ActivityFailures.java:32` `static final String FAILED = "ActivityFailed";`).
  - Log: nenhuma linha de sucesso; o fato e a medida já dizem o resultado.
  - Medida (D25): `DecisionEvaluationDuration` e `DecisionEvaluationFailures`, escritas pela atividade. O bloco de log que as separa já existe no `run-worker` (`apps/backend/run/worker/src/main/resources/application.properties:22` `quarkus.log.handler.console."emf".format=%s%n`).
  - Trace: nada a escrever; a história gravada entra nas duas listas de replay.
  - Painel (D22): quadro "Tabelas de decisão".
  - Arquivos: `OUT/MetricLines.java`, `RW/adapters/in/engine/EngineActivities.java`, `RunActivityCalls.java` e `ActivityFailures.java`, `SH/process/incident-text.ts`, `OBS/config/grafana-dashboard-runs.json`, `docs/guides/desempenho-e-recursos.md` (a tabela de medidas) e `docs/guides/observabilidade-de-recurso-novo.md` (o inventário).
  - Prova: teste da atividade que recebe as linhas numa lista, no molde de `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoRunsMetricTest.java:36` `void countsTheRevisionsOfTheRunWhenItCloses() throws Exception {`, com regra que casou, nenhuma regra e falha; teste do workflow com a falha que abre o incidente na primeira tentativa; teste que confere que a entrada não aparece no fato, na linha nem na medida; `incident-text.spec.ts`; e2e com as regras na linha do tempo. No fechamento, no ambiente local: a linha com o `_aws` na raiz do JSON, o quadro preenchido e a memória do container do `run-worker` sob carga.
- **Prova por requisito:**
  - 07:07-127: e2e: escrever a tabela, publicar e executar.
  - 07:07-130: teste do catálogo, com decisionRef.
  - 07:07-131: teste: ##unspecified publica com tabela e é recusado sem ela.
  - 07:07-241: o caso da 8.10, agora também com a tabela.
  - 08:08-201: e2e na execução e teste da atividade com histórico de replay.

### 8.12. Fecho com as outras partes

- **Objetivo:** Os atributos que as tarefas herdam das outras partes são provados em cada tipo de tarefa, e as linhas passam a "atendido".
- **Depende de:** partes 2 (#189 e #190), 6 (#161), 9 (fatias 9.4 e 9.8), 10 (#165), 13 (#168), 14 (#169) e 18 (#173); as fatias 8.3 a 8.11.
- **Estimativa:** 5. Conta: casos e e2e (4), listas e documentação (1), conferência dos sinais no ambiente local (1). Dá 6; o valor mais próximo da escala é 5.
- **Toca arquivos do primeiro pacote da parte 1:** não (só testes, suíte e documentação).
- **Projetos:** process-graph, backoffice-e2e.
- **Requisitos (22):** 01:01-022, 01:01-332, 01:01-335, 01:01-337, 01:01-338, 01:01-339, 01:01-340, 01:01-341, 01:01-342, 01:01-343, 01:01-348, 01:01-349, 01:01-350, 01:01-351, 01:01-352, 01:01-560, 01:01-605, 07:07-003, 07:07-077, 07:07-209, 09:09-101, 09:09-103.
- **Casos da suíte de conformidade (0):** nenhum caso novo.
- **Ordem dentro da fatia:** Um bloco de provas por parte que entrar; atualização da lista.
- **Arquivos por camada:**
  - Suíte e e2e: PGT/conformance/TaskCases.java, E2E/process-task-types.spec.ts (novo) e a lista de requisitos da parte (tarefas.md).
- **Observabilidade:** nenhum sinal novo; a fatia só tem casos, e2e e documentação, e confere os sinais das outras no ambiente local.
  - Roteiro, com a pilha no ar e os serviços implantados de novo (GUIA, seção "Conferir no ambiente local"): uma execução com todos os tipos de tarefa, e uma linha para cada elemento da tabela "Como quem opera vê cada elemento", da seção 4.11, com o funcionamento, a recusa e a falha.
  - Para cada elemento: o `X-Request-Id` do pedido, a linha achada no dashboard **Logs**, o trace, o fato na linha do tempo e o quadro do dashboard **Execuções**.
  - Falhas provocadas: script que divide por zero, destino que devolve erro, tabela com erro, dados acima do teto e mensagem sem Data Output. Depois, a DLQ da `task-inbox` e a da `run-inbox` vazias, pelo passo 1 do runbook de reprocessamento.
  - Arquivos: `docs/guides/observabilidade-de-recurso-novo.md`, com as consultas que esta parte acrescenta e já executadas.
  - Prova: o resultado de cada linha registrado na issue #163, com o id do trace; o que não aparecer volta para a fatia dona antes de a parte ser dada por concluída.
- **Prova por requisito:**
  - 01:01-022: e2e: um processo com todos os tipos de Task, do editor à execução.
  - 01:01-332: e2e: User Task com implementation, renderings, resources, dados, laço e borda (partes 2, 9, 10 e 14).
  - 01:01-335: e2e das renderings da fatia 9.8.
  - 01:01-337: e2e dos resources da fatia 9.4.
  - 01:01-338: ioSpecification da parte 14 numa User Task.
  - 01:01-339: associação de entrada da parte 14 numa User Task.
  - 01:01-340: associação de saída da parte 14 numa User Task.
  - 01:01-341: laço e multi-instância da parte 10 numa User Task.
  - 01:01-342: borda da parte 2 numa User Task.
  - 01:01-343: e2e: Service Task com todos os atributos listados.
  - 01:01-348: ioSpecification da parte 14 numa Service Task.
  - 01:01-349: associação de entrada da parte 14, com coleção.
  - 01:01-350: associação de saída da parte 14 numa Service Task.
  - 01:01-351: laço e multi-instância da parte 10 numa Service Task.
  - 01:01-352: borda da parte 2 numa Service Task: erro e timer disparam.
  - 01:01-560: Activity usada numa coreografia (parte 18).
  - 01:01-605: o mesmo, pela tabela estendida.
  - 07:07-003: teste do catálogo: todo tipo de Activity tem os atributos comuns (partes 2, 9, 10, 13 e 14).
  - 07:07-077: o mesmo teste, sobre Task.
  - 07:07-209: caso: StartQuantity maior que 1 (parte 6) mantém a atividade sem começar até as fichas chegarem.
  - 09:09-101: e2e: a tarefa lê também os Data Objects da parte 14.
  - 09:09-103: caso: o script lê também os Data Objects da parte 14.

## 6. Riscos

1. **Arquivos divididos com a parte 1**: número do catálogo, `NodeTypes.java`, as duas cópias de `node-types.json`, `block-specs.ts`, `block-notation.ts` e os OpenAPI. A ordem da D21 reduz o conflito.
2. **Script e tabela de decisão executam o que o modelador escreve**: teto de tamanho e de iterações no script; na tabela, só literais e testes unários, sem XML DMN vindo de fora e sem definição de função (o KIE aceita função Java externa numa boxed function, segundo a documentação 10.1.x); nenhum valor nos logs.
3. **Dados na tarefa**: quem decide passa a ver dados do processo sem `executions:read`; arquivo só pelo nome; retrato com teto, porque o item do DynamoDB vai até 400 KB.
4. **Enum novo no contrato**: consumidor antigo recusa `manual-task`; produtor e consumidor sobem juntos.
5. **Determinismo**: o script roda dentro do workflow, então atualizar a biblioteca CEL pode mudar o resultado no replay, o mesmo risco das condições de hoje; o motor DMN roda em atividade.
6. **Motor DMN**: dependência nova, fora do BOM do Quarkus, com classpath e memória não medidos; locks e `verification-metadata.xml` entram no mesmo PR.
7. **Etapa e Tarefa abstrata**: dois blocos parecidos; a legenda e a busca precisam deixar claro qual espera uma pessoa.
8. **Migração de execuções** (ADR 0049) entre versões com os tipos novos não foi analisada.
9. **e2e com motor simulado**: cada comportamento novo precisa ser escrito também no simulador do e2e, que pode divergir do `run`; a conferência no Floci no fim da parte é a prova final.
10. **Tamanho**: a 8.11 tem 21 pontos; se passar de 100 commits, divide-se em motor e editor.

## 7. O que não foi conferido

- Nenhum teste, build, e2e, Floci ou navegador rodou; tudo vem de leitura de código e do texto.
- `kie-dmn-core` 10.2.0 com Java 21 e Quarkus 3.40.1.2, o tamanho do classpath e a memória não foram testados; o uso programático foi visto só na documentação (KIE 10.1.x pelo Context7).
- GraalJS, Rhino, goja, Starlark, dmn-scala e gorules/zen: conferidos só versão, data, licença ou situação do repositório, sem teste. As datas do Maven são as do `maven-metadata.xml`.
- Não há registro de MIME conferido para a CEL; `text/x-cel` é proposta.
- As Tables 2.1 a 2.3 (subclasses de conformidade) não foram relidas por inteiro.
- As respostas parciais das perguntas em aberto não foram reconferidas no texto, salvo 07-258 e #47.
- Os desenhos 02, 03, 04, 05, 09 e 15 foram lidos só nos trechos citados; o 01, por inteiro.
- O conteúdo do trabalho em andamento da parte 1 não foi lido (o worktree é de outra sessão); os nomes de arquivo dela vêm do desenho.
- Os nomes de arquivos, classes e campos novos são propostos; os existentes foram conferidos no repositório.
- Observabilidade (seção 4.11): nenhum sinal foi visto rodando, porque a pilha local estava desligada; as consultas do Loki, inclusive as que leem as linhas de medida, não foram executadas.
- O que as fatias F1, F4, F5 e F7 da parte 1 já registram (linhas, fatos e histórias) não foi conferido; os itens das fatias dizem onde isso importa.
- Se o `CapturedLog` pega a linha do logger do workflow: hoje ele só é usado no cliente do Temporal e nas rotas da fila.
- Se a task definition do Grafana aceita mais um JSON de painel no ambiente dela.
- O que a etapa faz quando nenhuma regra da tabela casa não está definido neste desenho; a seção 4.11 só diz como isso aparece.

## Anexo: os 103 requisitos, com estado, citação e fatia

Citação: arquivo, linha e trecho da `main` (`8adf06af9`), da conferência desta parte (até duas por requisito). Nos ausentes, a citação é o ponto do código mais próximo; a ausência vem da busca e da leitura. Requisito com duas fatias fecha na última.

| Requisito | Estado   | Elemento                                             | Citação                                                                                                                                                                                                                      | O que falta                                                                                                                                                                                                                    | Fatia      |
| --------- | -------- | ---------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------- |
| 01:01-022 | parcial  | Todos os tipos de Task                               | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; PG/NodeKind.java:12 `HUMAN_TASK("human-task", "Tarefa humana"),`                                                                                                               | Há tarefa abstrata, de usuário, de serviço e de envio (só atividade de mensagem); faltam recebimento como tarefa, manual, script e regra de negócio.                                                                           | 8.12       |
| 01:01-071 | atendido | task (None) [sub-classe Descriptive]                 | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; FE/model/block-notation.ts:91 `bpmnName: 'Tarefa',`                                                                                                                            | nada                                                                                                                                                                                                                           | 8.3        |
| 01:01-072 | atendido | task (None) [sub-classe Descriptive]                 | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; FE/model/block-notation.ts:91 `bpmnName: 'Tarefa',`                                                                                                                            | nada                                                                                                                                                                                                                           | 8.3        |
| 01:01-073 | atendido | task (None) [sub-classe Descriptive]                 | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; FE/model/block-notation.ts:91 `bpmnName: 'Tarefa',`                                                                                                                            | nada                                                                                                                                                                                                                           | 8.3        |
| 01:01-074 | atendido | userTask [sub-classe Descriptive]                    | PG/NodeKind.java:12 `HUMAN_TASK("human-task", "Tarefa humana"),`; FE/model/block-notation.ts:97 `bpmnName: 'Tarefa de usuário',`                                                                                             | nada                                                                                                                                                                                                                           | 8.2        |
| 01:01-075 | atendido | userTask [sub-classe Descriptive]                    | PG/NodeKind.java:12 `HUMAN_TASK("human-task", "Tarefa humana"),`; FE/model/block-notation.ts:97 `bpmnName: 'Tarefa de usuário',`                                                                                             | nada                                                                                                                                                                                                                           | 8.2        |
| 01:01-076 | atendido | userTask [sub-classe Descriptive]                    | PG/NodeKind.java:12 `HUMAN_TASK("human-task", "Tarefa humana"),`; FE/model/block-notation.ts:97 `bpmnName: 'Tarefa de usuário',`                                                                                             | nada                                                                                                                                                                                                                           | 8.2        |
| 01:01-077 | atendido | serviceTask [sub-classe Descriptive]                 | PG/NodeKind.java:14 `AUTOMATED_TASK("automated-task", "Tarefa automatizada"),`; FE/model/block-notation.ts:109 `bpmnName: 'Tarefa de serviço',`                                                                              | nada                                                                                                                                                                                                                           | 8.8        |
| 01:01-078 | atendido | serviceTask [sub-classe Descriptive]                 | PG/NodeKind.java:14 `AUTOMATED_TASK("automated-task", "Tarefa automatizada"),`; FE/model/block-notation.ts:109 `bpmnName: 'Tarefa de serviço',`                                                                              | nada                                                                                                                                                                                                                           | 8.8        |
| 01:01-079 | atendido | serviceTask [sub-classe Descriptive]                 | PG/NodeKind.java:14 `AUTOMATED_TASK("automated-task", "Tarefa automatizada"),`; FE/model/block-notation.ts:109 `bpmnName: 'Tarefa de serviço',`                                                                              | nada                                                                                                                                                                                                                           | 8.8        |
| 01:01-153 | parcial  | sendTask [sub-classe Analytic]                       | PG/NodeKind.java:15 `SEND_MESSAGE("send-message", "Enviar mensagem"),`; PG/ActivityRules.java:104 `"o envio de mensagem só aceita uma atividade de mensagem"));`                                                             | O envio executa só por e-mail; sem atividade escolhida, a tela oferece canais sem atividade; o marcador é o mesmo envelope do evento de captura, e não o envelope preenchido.                                                  | 8.1, 8.6   |
| 01:01-154 | atendido | sendTask [sub-classe Analytic]                       | PG/NodeKind.java:15 `SEND_MESSAGE("send-message", "Enviar mensagem"),`; FE/model/block-notation.ts:115 `bpmnName: 'Tarefa de envio',`                                                                                        | nada                                                                                                                                                                                                                           | 8.1        |
| 01:01-155 | atendido | sendTask [sub-classe Analytic]                       | PG/NodeKind.java:15 `SEND_MESSAGE("send-message", "Enviar mensagem"),`; FE/model/block-notation.ts:115 `bpmnName: 'Tarefa de envio',`                                                                                        | nada                                                                                                                                                                                                                           | 8.1        |
| 01:01-156 | parcial  | receiveTask [sub-classe Analytic]                    | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`; PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`                                                                     | Não há tarefa de recebimento: o bloco "Aguardar evento" espera a mensagem, mas é desenhado como evento intermediário, sem Message, operação nem instantiate.                                                                   | 8.7        |
| 01:01-157 | parcial  | receiveTask [sub-classe Analytic]                    | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`; PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`                                                                     | Não há tarefa de recebimento: o bloco "Aguardar evento" espera a mensagem, mas é desenhado como evento intermediário, sem Message, operação nem instantiate.                                                                   | 8.7        |
| 01:01-158 | parcial  | receiveTask [sub-classe Analytic]                    | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`; PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`                                                                     | Não há tarefa de recebimento: o bloco "Aguardar evento" espera a mensagem, mas é desenhado como evento intermediário, sem Message, operação nem instantiate.                                                                   | 8.7        |
| 01:01-332 | parcial  | userTask [sub-classe Common Executable]              | PG/NodeTypes.java:140 `return attended(NodeKind.HUMAN_TASK, OutputMode.SINGLE,`; FE/model/conversion.ts:21 `'human-task': [`                                                                                                 | A tarefa de pessoa executa, mas faltam atributos da sub-classe: implementation, ioSpecification completa, vários recursos, laço e multi-instância no próprio bloco.                                                            | 8.12       |
| 01:01-333 | atendido | userTask [sub-classe Common Executable]              | PG/NodeKind.java:12 `HUMAN_TASK("human-task", "Tarefa humana"),`; FE/model/block-notation.ts:97 `bpmnName: 'Tarefa de usuário',`                                                                                             | nada                                                                                                                                                                                                                           | 8.2        |
| 01:01-334 | atendido | userTask [sub-classe Common Executable]              | PG/NodeKind.java:12 `HUMAN_TASK("human-task", "Tarefa humana"),`; FE/model/block-notation.ts:97 `bpmnName: 'Tarefa de usuário',`                                                                                             | nada                                                                                                                                                                                                                           | 8.2        |
| 01:01-335 | parcial  | userTask [sub-classe Common Executable]              | FE/model/conversion.ts:21 `'human-task': [`; PG/RunStep.java:149 `public List<StepField> formFields() {`                                                                                                                     | Há um formulário montado dos campos da etapa; não há o elemento Rendering nem escolha de outra forma de exibição.                                                                                                              | 8.12       |
| 01:01-336 | ausente  | userTask [sub-classe Common Executable]              | PG/NodeField.java:15 `public enum NodeField {`; PG/NodeTypes.java:141 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ROLE, EXPECTED,`                                                                                         | O atributo não existe no catálogo nem no documento.                                                                                                                                                                            | 8.6        |
| 01:01-337 | parcial  | userTask [sub-classe Common Executable]              | PG/Assignee.java:17 `public record Assignee(String kind, String id) {`; FE/properties/assignee-field.tsx:22 `{ value: 'role', label: 'Um papel do espaço' },`                                                                | Há um responsável único (papel, pessoa ou responsável do cartão); não há lista de recursos, performers, donos potenciais, expressão nem parâmetros.                                                                            | 8.12       |
| 01:01-338 | parcial  | userTask [sub-classe Common Executable]              | PG/NodeField.java:15 `public enum NodeField {`; PG/RunOpenSteps.java:119 `if (field.initial() == null) {`                                                                                                                    | Não há ioSpecification com DataInput, DataOutput e conjuntos; há valores iniciais e campos do formulário.                                                                                                                      | 8.12       |
| 01:01-339 | parcial  | userTask [sub-classe Common Executable]              | PG/RunOpenSteps.java:119 `if (field.initial() == null) {`; PG/RunCompiler.java:249 `String initial = startsEmpty ? null : RunStep.filled(fiel...`                                                                            | Só o valor inicial de um campo por expressão; não há associação desenhada nem destino livre.                                                                                                                                   | 8.12       |
| 01:01-340 | parcial  | userTask [sub-classe Common Executable]              | PG/RunActions.java:44 `return moveOn(target, effect, ways, true, new RunStepData...`; PG/RunExpressions.java:58 `steps.put(step.dataKey(), stepData.offered());`                                                             | Os campos preenchidos ficam sempre na própria etapa; não há destino escolhido pelo modelo.                                                                                                                                     | 8.12       |
| 01:01-341 | parcial  | userTask [sub-classe Common Executable]              | PG/NodeTypes.java:244 `private static NodeType loop() {`; PG/NodeTypes.java:257 `return activity(NodeKind.FOR_EACH, OutputMode.SINGLE,`                                                                                      | Não é um atributo da tarefa: o laço é um bloco à parte e a multi-instância é o bloco "Para cada", que não é uma tarefa de usuário com os demais atributos.                                                                     | 8.12       |
| 01:01-342 | parcial  | userTask [sub-classe Common Executable]              | PC/domain/model/NodeRules.java:150 `+ "tarefa automatizada ou subprocesso."));`; RW/adapters/in/engine/Decisions.java:39 `case DecisionInput.RAISE -> new RunEvent.Raise(decision.s...`                                      | Aceita evento de exceção preso, mas só de erro (acionado à mão) e de tempo, que nunca dispara sozinho; faltam os demais tipos de borda.                                                                                        | 8.12       |
| 01:01-343 | parcial  | serviceTask [sub-classe Common Executable]           | PG/NodeKind.java:14 `AUTOMATED_TASK("automated-task", "Tarefa automatizada"),`; PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                          | A tarefa automatizada executa atividades do catálogo, mas faltam implementation, operationRef de uma Operation, ioSpecification completa, laço e multi-instância.                                                              | 8.12       |
| 01:01-344 | atendido | serviceTask [sub-classe Common Executable]           | PG/NodeKind.java:14 `AUTOMATED_TASK("automated-task", "Tarefa automatizada"),`; FE/model/block-notation.ts:109 `bpmnName: 'Tarefa de serviço',`                                                                              | nada                                                                                                                                                                                                                           | 8.8        |
| 01:01-345 | atendido | serviceTask [sub-classe Common Executable]           | PG/NodeKind.java:14 `AUTOMATED_TASK("automated-task", "Tarefa automatizada"),`; FE/model/block-notation.ts:109 `bpmnName: 'Tarefa de serviço',`                                                                              | nada                                                                                                                                                                                                                           | 8.8        |
| 01:01-346 | ausente  | serviceTask [sub-classe Common Executable]           | PG/NodeField.java:15 `public enum NodeField {`; PG/NodeTypes.java:168 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`                                                                                         | O atributo não existe; a tecnologia vem do tipo de conexão da atividade.                                                                                                                                                       | 8.6        |
| 01:01-347 | parcial  | serviceTask [sub-classe Common Executable]           | PG/NodeField.java:44 `ACTIVITY_TYPE("activityType", FieldType.ACTIVITY_REFERENC...`; PG/NodeField.java:37 `OPERATION("operation", FieldType.TEXT, "Operação", "opera...`                                                     | A referência é "nome@versão" de uma atividade do catálogo; não há Interface nem Operation com mensagens e erros, e o campo "operation" é texto livre.                                                                          | 8.8        |
| 01:01-348 | parcial  | serviceTask [sub-classe Common Executable]           | PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`; PG/ActivityBlocks.java:52 `public static Optional<List<StepField>> activityResult(No...`                                                 | A entrada e a saída vêm do esquema da atividade; não há DataInput, DataOutput, InputSet e OutputSet modelados.                                                                                                                 | 8.12       |
| 01:01-349 | parcial  | serviceTask [sub-classe Common Executable]           | PG/ActivityBlocks.java:81 `for (DataMapping mapping : place.step().node().data().inp...`; PG/ActivityBlocks.java:85 `RunExpressions.Computed result = RunExpressions.value(exp...`                                           | Há expressão por campo de entrada (só valor escalar); coleção não é entregue e não há associação desenhada.                                                                                                                    | 8.12       |
| 01:01-350 | parcial  | serviceTask [sub-classe Common Executable]           | PG/ActivityBlocks.java:52 `public static Optional<List<StepField>> activityResult(No...`; PG/ActivityType.java:53 `fields.add(field.asResultField());`                                                                       | A saída fica sempre na própria etapa; não há associação de saída com destino escolhido.                                                                                                                                        | 8.12       |
| 01:01-351 | parcial  | serviceTask [sub-classe Common Executable]           | PG/NodeTypes.java:244 `private static NodeType loop() {`; PG/NodeTypes.java:258 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, SOURCE, REQU...`                                                                               | Só há laço composto com o bloco "Laço"; não há multi-instância de tarefa de serviço.                                                                                                                                           | 8.12       |
| 01:01-352 | parcial  | serviceTask [sub-classe Common Executable]           | PC/domain/model/NodeRules.java:150 `+ "tarefa automatizada ou subprocesso."));`; PA/in/rest/SimulationReader.java:73 `case "raise" -> new RunEvent.Raise(step, token,`                                                       | Aceita evento de exceção preso, mas na semântica atual ele não dispara na execução: a atividade não abre tarefa para acionar o erro, o tempo limite não é armado e a falha abre incidente; faltam os demais tipos.             | 8.12       |
| 01:01-560 | parcial  | Activity (Task e Sub-Process)                        | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; PG/NodeKind.java:27 `SUBPROCESS("subprocess", "Subprocesso"),`                                                                                                                 | Tarefa e subprocesso existem em processo; não há coreografia.                                                                                                                                                                  | 8.12       |
| 01:01-605 | parcial  | Activity (tabela estendida)                          | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; PG/NodeKind.java:27 `SUBPROCESS("subprocess", "Subprocesso"),`                                                                                                                 | Em processo há tarefa e subprocesso; não há coreografia.                                                                                                                                                                       | 8.12       |
| 01:01-606 | atendido | Task (atômica)                                       | PG/NodeKind.java:11 `TASK("task", "Etapa"),`; PG/NodeTypes.java:133 `return activity(NodeKind.TASK, OutputMode.SINGLE,`                                                                                                      | nada                                                                                                                                                                                                                           | 8.3        |
| 07:07-001 | atendido | Activity                                             | PG/NodeTypes.java:294 `private static NodeType activity(NodeKind kind, OutputMod...`; PG/NodeTypes.java:133 `return activity(NodeKind.TASK, OutputMode.SINGLE,`                                                              | nada                                                                                                                                                                                                                           | 8.3        |
| 07:07-003 | parcial  | Activity (classe abstrata)                           | PG/NodeTypes.java:294 `private static NodeType activity(NodeKind kind, OutputMod...`; PG/RunStep.java:59 `private static final Set<NodeKind> COMPENSATED_KINDS = Se...`                                                      | Não existe uma Activity abstrata com os atributos comuns (loop, compensação, exceções, dados, recursos); cada tipo de nó tem a sua lista de campos, e parte dos tipos não aceita exceção, compensação nem dados.               | 8.12       |
| 07:07-027 | ausente  | Activity (atributos de instância)                    | PGP/ExpressionEngine.java:25 `String STEPS_ROOT = "etapas";`; PGP/ExpressionEngine.java:28 `String INPUT_ROOT = "entrada";`                                                                                                  | As expressões não leem atributos de instância da Activity (o state da Table 10.4 e os das subclasses).                                                                                                                         | 8.9        |
| 07:07-028 | parcial  | Activity instância: state                            | PG/RunStepStates.java:18 `public enum State {`; PG/RunStepStates.java:31 `states.put(ref, State.DONE);`                                                                                                                      | Há estados próprios de etapa (ACTIVE, WAITING, DONE) e de tarefa, mas não o ciclo de vida da Figura 13.2 nem o atributo state referenciável.                                                                                   | 8.9        |
| 07:07-062 | atendido | Task                                                 | PG/NodeTypes.java:133 `return activity(NodeKind.TASK, OutputMode.SINGLE,`; PG/NodeTypes.java:134 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, MILESTONE, O...`                                                              | nada                                                                                                                                                                                                                           | 8.3        |
| 07:07-077 | parcial  | Task (herança)                                       | PG/NodeTypes.java:133 `return activity(NodeKind.TASK, OutputMode.SINGLE,`; PG/NodeTypes.java:134 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, MILESTONE, O...`                                                              | A Etapa não herda todos os atributos de Activity (loop, compensação, recursos, propriedades, default, quantidades).                                                                                                            | 8.12       |
| 07:07-078 | parcial  | Task (tipos extensíveis)                             | PG/NodeKind.java:9 `public enum NodeKind {`; PG/ActivityCategory.java:11 `REQUEST("request"),`                                                                                                                               | Tipos de tarefa são uma enumeração fechada no código; faltam Manual, Script, Business Rule e Receive, e a extensão é só por nova atividade do catálogo, sem indicador próprio.                                                 | 8.6        |
| 07:07-079 | atendido | Task (Abstract Task)                                 | PG/NodeTypes.java:133 `return activity(NodeKind.TASK, OutputMode.SINGLE,`; FE/model/block-specs.ts:15 `hint: 'Uma atividade do processo, ainda sem responsável d...`                                                         | nada                                                                                                                                                                                                                           | 8.3        |
| 07:07-081 | atendido | ServiceTask                                          | PG/NodeTypes.java:167 `return activity(NodeKind.AUTOMATED_TASK, OutputMode.SINGLE,`; RW/adapters/in/engine/InterpreterWorkflow.java:1598 `calls.runActivity(node, activation, attempt, connection, ...`                      | nada                                                                                                                                                                                                                           | 8.8        |
| 07:07-083 | parcial  | ServiceTask (herança)                                | PG/NodeTypes.java:167 `return activity(NodeKind.AUTOMATED_TASK, OutputMode.SINGLE,`; PG/NodeTypes.java:168 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`                                                    | Não há Operation; a atividade do catálogo define entrada e saída, sem os demais atributos herdados de Activity.                                                                                                                | 8.8        |
| 07:07-088 | ausente  | ServiceTask.implementation                           | PG/NodeField.java:15 `public enum NodeField {`; PG/NodeTypes.java:168 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`                                                                                         | Não há o atributo implementation (##unspecified, ##WebService ou URI).                                                                                                                                                         | 8.6        |
| 07:07-090 | atendido | SendTask                                             | PG/NodeTypes.java:177 `return activity(NodeKind.SEND_MESSAGE, OutputMode.SINGLE,`; CT/activities/email.send.v1.json:6 `"category": "message",`                                                                               | nada                                                                                                                                                                                                                           | 8.6        |
| 07:07-091 | atendido | SendTask (conclusão)                                 | PGT/conformance/TaskCases.java:36 `new ConformanceCase("07:07-091",`; RW/adapters/in/engine/InterpreterWorkflow.java:1485 `if (runsActivity(step)) {`                                                                        | nada                                                                                                                                                                                                                           | 8.6        |
| 07:07-094 | parcial  | SendTask (herança)                                   | PG/NodeTypes.java:177 `return activity(NodeKind.SEND_MESSAGE, OutputMode.SINGLE,`; PG/NodeTypes.java:178 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`                                                      | Não há Message referenciada nem as restrições de inputSet e Data Input.                                                                                                                                                        | 8.7        |
| 07:07-103 | ausente  | SendTask.implementation                              | PG/NodeField.java:15 `public enum NodeField {`; PG/NodeTypes.java:178 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`                                                                                         | Não há o atributo implementation.                                                                                                                                                                                              | 8.6        |
| 07:07-104 | parcial  | ReceiveTask                                          | PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`; PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                                   | A espera de mensagem existe como "Aguardar evento" (evento intermediário), não como Receive Task com Participant remetente.                                                                                                    | 8.7        |
| 07:07-105 | parcial  | ReceiveTask (conclusão)                              | PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                             | O comportamento de concluir ao receber existe no Aguardar evento; não há o elemento Receive Task.                                                                                                                              | 8.7        |
| 07:07-111 | ausente  | ReceiveTask (herança)                                | PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`; PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                                   | O Aguardar evento é um evento, sem atributos de Activity, outputSet ou Data Output.                                                                                                                                            | 8.7        |
| 07:07-122 | ausente  | ReceiveTask.implementation                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há o atributo implementation.                                                                                                                                                                                              | 8.6        |
| 07:07-125 | ausente  | ManualTask                                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há Manual Task.                                                                                                                                                                                                            | 8.4        |
| 07:07-127 | ausente  | BusinessRuleTask                                     | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há Business Rule Task nem motor de regras; só decisão por expressão em gateway.                                                                                                                                            | 8.10, 8.11 |
| 07:07-130 | ausente  | BusinessRuleTask (herança)                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há o elemento nem os seus atributos herdados.                                                                                                                                                                              | 8.10, 8.11 |
| 07:07-131 | ausente  | BusinessRuleTask.implementation                      | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há implementation de Business Rule Task.                                                                                                                                                                                   | 8.10, 8.11 |
| 07:07-132 | ausente  | ScriptTask                                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há Script Task.                                                                                                                                                                                                            | 8.5        |
| 07:07-133 | ausente  | ScriptTask                                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há execução de script pelo motor.                                                                                                                                                                                          | 8.5        |
| 07:07-135 | ausente  | ScriptTask (herança)                                 | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há scriptFormat nem script.                                                                                                                                                                                                | 8.5        |
| 07:07-136 | ausente  | ScriptTask.scriptFormat                              | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há scriptFormat nem a validação de mime-type obrigatório.                                                                                                                                                                  | 8.5        |
| 07:07-137 | ausente  | ScriptTask.script                                    | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há campo script.                                                                                                                                                                                                           | 8.5        |
| 07:07-138 | ausente  | ScriptTask sem script                                | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Sem Script Task, não há o caso de script ausente.                                                                                                                                                                              | 8.5        |
| 07:07-141 | ausente  | ManualTask (execução e gestão)                       | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há Manual Task; toda Etapa e tarefa de pessoa é gerida pelo motor.                                                                                                                                                         | 8.4        |
| 07:07-143 | ausente  | ManualTask (não gerenciada)                          | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há tarefa não gerenciada: toda atividade de pessoa abre tarefa e é rastreada.                                                                                                                                              | 8.4        |
| 07:07-144 | ausente  | ManualTask (texto sobre atributos, redação literal)  | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há Manual Task; a linha registra inconsistência textual sem comportamento próprio.                                                                                                                                         | 8.4        |
| 07:07-208 | parcial  | Activity (ciclo de vida)                             | PG/RunStepStates.java:18 `public enum State {`; PG/RunStepStates.java:31 `states.put(ref, State.DONE);`                                                                                                                      | Há estados próprios simplificados (ativa, esperando, concluída), sem o ciclo de vida da Figura 13.2.                                                                                                                           | 8.9        |
| 07:07-209 | parcial  | Activity: estado Ready                               | PG/RunSettle.java:45 `arrive(flow, place);`; PG/RunFlow.java:156 `RunToken token = rest(place, RunToken.State.PENDING);`                                                                                                     | A atividade ativa com uma ficha; não há estado Ready nem StartQuantity maior que 1.                                                                                                                                            | 8.9, 8.12  |
| 07:07-217 | parcial  | Activity: estado Terminated (falha do ambiente)      | PG/RunActions.java:256 `\|\| RunRefs.isWithin(item.ref(), token.ref()));`; TC/domain/model/TaskState.java:16 `SUPERSEDED("superseded"),`                                                                                     | Atividades são removidas quando o escopo é interrompido ou a execução cancelada; não há estado Terminated nem falha do ambiente modelada.                                                                                      | 8.9        |
| 07:07-218 | ausente  | Activity: estado Completing                          | PG/RunStepStates.java:18 `public enum State {`; PG/RunStepStates.java:31 `states.put(ref, State.DONE);`                                                                                                                      | Não há estado Completing.                                                                                                                                                                                                      | 8.9        |
| 07:07-231 | atendido | ServiceTask (execução)                               | PGT/conformance/TaskCases.java:39 `new ConformanceCase("07:07-231",`; PG/ActivityBlocks.java:81 `for (DataMapping mapping : place.step().node().data().inp...`                                                               | nada                                                                                                                                                                                                                           | 8.8        |
| 07:07-232 | atendido | ServiceTask (conclusão)                              | PGT/conformance/TaskCases.java:42 `new ConformanceCase("07:07-232",`; PG/RunActions.java:44 `return moveOn(target, effect, ways, true, new RunStepData...`                                                                   | nada                                                                                                                                                                                                                           | 8.8        |
| 07:07-234 | atendido | SendTask (execução)                                  | PGT/conformance/TaskCases.java:45 `new ConformanceCase("07:07-234",`; PG/ActivityBlocks.java:81 `for (DataMapping mapping : place.step().node().data().inp...`                                                               | nada                                                                                                                                                                                                                           | 8.6        |
| 07:07-235 | parcial  | ReceiveTask (execução)                               | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                   | Espera e conclui no Aguardar evento, sem dados da mensagem na saída e sem Receive Task.                                                                                                                                        | 8.7        |
| 07:07-240 | ausente  | ManualTask (execução)                                | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há Manual Task nem a sua distribuição.                                                                                                                                                                                     | 8.4        |
| 07:07-241 | ausente  | BusinessRuleTask (execução)                          | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há execução de regra de negócio em Task.                                                                                                                                                                                   | 8.10, 8.11 |
| 07:07-242 | ausente  | ScriptTask (execução)                                | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Não há execução de script.                                                                                                                                                                                                     | 8.5        |
| 07:07-243 | ausente  | Task (Abstract Task, execução)                       | PG/RunStep.java:50 `private static final Set<NodeKind> COMPLETE_KINDS = Set.o...`; PG/RunStep.java:131 `return kind() == NodeKind.TIMER ? Waiting.TIME : Waiting....`                                                        | A Etapa abre tarefa para pessoa em vez de concluir na ativação.                                                                                                                                                                | 8.3        |
| 08:08-192 | parcial  | ServiceTask                                          | PG/ActivityBlocks.java:81 `for (DataMapping mapping : place.step().node().data().inp...`; RW/adapters/in/engine/InterpreterWorkflow.java:1598 `calls.runActivity(node, activation, attempt, connection, ...`                 | A tarefa automatizada mapeia entradas para a atividade do catálogo e recebe a saída dela; faltam Operation, inMessage e outMessage do BPMN.                                                                                    | 8.8        |
| 08:08-193 | parcial  | ServiceTask (fault)                                  | RW/adapters/in/engine/InterpreterWorkflow.java:1614 `private EffectView activityRefused(RunOpenStep step,`; RW/adapters/in/engine/InterpreterWorkflow.java:1644 `openActivityIncident(step, Incident.Cause.ACTIVITY_FAILED,` | A falha vira incidente na mesma ativação; falta tratá-la como erro interruptivo capturável pelo evento de erro de borda, com a atividade em falha.                                                                             | 8.8        |
| 08:08-194 | parcial  | SendTask                                             | PG/NodeTypes.java:178 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`; PG/ActivityBlocks.java:81 `for (DataMapping mapping : place.step().node().data().inp...`                                               | O envio usa a atividade de e-mail do catálogo com campos do bloco; faltam a Message associada (de qualquer canal) e o Data Input que a preenche.                                                                               | 8.7        |
| 08:08-195 | parcial  | ReceiveTask                                          | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                   | Aguardar evento espera um nome de evento e não recebe dados da mensagem; faltam a Message e o Data Output preenchido dela.                                                                                                     | 8.7        |
| 08:08-199 | atendido | UserTask                                             | PGT/conformance/TaskCases.java:48 `new ConformanceCase("08:08-199",`; PG/NodeTypes.java:140 `return attended(NodeKind.HUMAN_TASK, OutputMode.SINGLE,`                                                                        | nada                                                                                                                                                                                                                           | 8.2        |
| 08:08-200 | ausente  | ManualTask                                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Falta a tarefa manual.                                                                                                                                                                                                         | 8.4        |
| 08:08-201 | ausente  | BusinessRuleTask                                     | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Falta a tarefa de regra de negócio, que chama a regra e conclui com o resultado.                                                                                                                                               | 8.10, 8.11 |
| 08:08-202 | ausente  | ScriptTask                                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Falta a tarefa de script.                                                                                                                                                                                                      | 8.5        |
| 08:08-203 | ausente  | Task abstrata (sem especialização)                   | PG/NodeTypes.java:133 `return activity(NodeKind.TASK, OutputMode.SINGLE,`; PG/RunStep.java:50 `private static final Set<NodeKind> COMPLETE_KINDS = Set.o...`                                                                 | A Etapa sem especialização espera uma pessoa concluir; a tarefa abstrata do BPMN conclui na própria ativação.                                                                                                                  | 8.3        |
| 09:09-093 | parcial  | ServiceTask associada a Operation (entrada)          | PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`; PG/ActivityRules.java:148 `if (field.required() && !written.contains(field.name())) {`                                                   | A tarefa de serviço referencia uma atividade do catálogo (esquema de entrada), e não uma Operation com inMessageRef e Message Data Input; o tipo do resultado de cada expressão não é conferido na publicação, só na execução. | 8.8        |
| 09:09-094 | parcial  | ServiceTask associada a Operation (saída)            | PG/ActivityType.java:53 `fields.add(field.asResultField());`; PG/ActivityBlocks.java:52 `public static Optional<List<StepField>> activityResult(No...`                                                                       | A saída vem do esquema da atividade como vários campos de resultado, e não de um único Data Output tipado pela outMessageRef de uma Operation.                                                                                 | 8.8        |
| 09:09-095 | parcial  | SendTask associada a Message (cardinalidade)         | PG/NodeTypes.java:178 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, ACTIVITY_TYP...`; CT/activities/email.send.v1.json:36 `"required": ["to", "subject", "body"]`                                                            | O envio não se associa a uma Message: há um conjunto de entrada implícito com vários campos (to, subject, body), e não no máximo um InputSet e um Data Input declarados.                                                       | 8.7        |
| 09:09-096 | parcial  | SendTask associada a Message (tipo do DataInput)     | CT/activities/email.send.v1.json:36 `"required": ["to", "subject", "body"]`; AW/internal/core/runner.go:128 `if fields := activity.Input.Validate(request.Input); len(...`                                                   | A entrada é tipada pelo esquema da atividade e conferida no worker, sem Message nem ItemDefinition a que o Data Input seja equivalente.                                                                                        | 8.7        |
| 09:09-097 | parcial  | SendTask sem DataInput                               | PG/ActivityBlocks.java:82 `if (mapping.expression().isBlank()) {`; PG/ActivityRules.java:148 `if (field.required() && !written.contains(field.name())) {`                                                                    | Campo opcional sem expressão é omitido do envio, mas os obrigatórios impedem publicar sem entrada; não há Data Input único nem Message que possa seguir vazia.                                                                 | 8.7        |
| 09:09-098 | ausente  | ReceiveTask associada a Message (cardinalidade)      | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                   | Falta a Receive Task com Message associada, OutputSet e Data Output; o Aguardar evento tem só o nome do evento e o prazo.                                                                                                      | 8.7        |
| 09:09-099 | ausente  | ReceiveTask associada a Message (tipo do DataOutput) | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                   | Falta o Data Output da Receive Task tipado pelo itemDefinition da Message.                                                                                                                                                     | 8.7        |
| 09:09-100 | parcial  | ReceiveTask sem DataOutput                           | PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`; apps/backend/run/openapi/openapi.yaml:684 `SignalBody:`                                                                                | O sinal não tem carga, então nada sai da espera para o processo; falta a Receive Task com Data Output e a carga da Message, que precisa sair para o processo quando o Data Output é declarado.                                 | 8.7        |
| 09:09-101 | parcial  | UserTask: acesso a dados                             | PG/RunOpenSteps.java:119 `if (field.initial() == null) {`; apps/backend/task/openapi/openapi.yaml:431 `initialValues:`                                                                                                       | A pessoa só recebe os campos do formulário com os valores iniciais calculados; não há Data Input separado (só leitura), e a tarefa não traz os demais dados do escopo.                                                         | 8.2, 8.12  |
| 09:09-103 | ausente  | ScriptTask: acesso a dados                           | PG/NodeKind.java:9 `public enum NodeKind {`; PG/NodeKind.java:29 `ANNOTATION("annotation", "Anotação");`                                                                                                                     | Falta a Script Task, com o script e o acesso a Data Input, Data Output e dados do escopo, executada pelo motor.                                                                                                                | 8.5, 8.12  |
