# Conferência da parte 10 (#165): Laço padrão e multi-instância em qualquer atividade

Conferida em 24/12/2026 no checkout principal, branch `main`, commit `8adf06af9`. O levantamento foi feito em `b1bde5205`.
Detalhe por requisito (texto, seção e linha, o que falta por camada, citações): `conferencia-10/conferencia.json`.

## Contagens

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 11           | 9           |
| parcial  | 55           | 57          |
| ausente  | 49           | 49          |
| total    | 115          | 115         |

- O conjunto de ids do JSON é igual ao conjunto de ids da lista da parte (script `conferencia-10/confere_ids.py`): nenhum de fora, nenhum faltando, nenhum repetido.
- Citações de código do JSON: **454 conferidas, 0 não batem** (448 nas linhas dos requisitos e 6 nos pré-requisitos), pelo `check_citations.py`.
- Trechos da especificação dos 115 requisitos: 277 conferidos, 0 não batem, e a linha citada em cada item da lista está entre eles.
- As 441 citações de código do levantamento para a parte continuam batendo na `main`.
- Desde o levantamento, nenhum código de produção que toca a parte mudou (`git diff --stat b1bde5205..8adf06af9`): o `apps/backend` e o `src/main` das libs estão iguais, e no painel mudaram o arranjo automático, a normalização de texto e o quadro. Entrou a suíte de conformidade em `packages/process-graph/src/test`.

## Requisitos que mudaram desde o levantamento

### Estado

| Requisito                                     | Antes    | Depois  | Motivo                                                                                                                                                                                                                                                                           | Citação                                                                                                                                          |
| --------------------------------------------- | -------- | ------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| 01:01-422 `loopDataInput` (Common Executable) | atendido | parcial | Nenhum código mudou; é correção de julgamento. O mesmo atributo está parcial em 08:08-124. A origem é o caminho de um campo de lista de outra etapa, só no Para cada. Saída de atividade automática, resultado de outro Para cada e entrada de subprocesso não servem de origem. | `PG/model/NodeField.java:93`, `PROC/DataRules.java:103`, `PG/model/OfferedStep.java:102`, `PROCESSOS/model/list-sources.ts:27`                   |
| 07:07-071 marcador da Task multi-instância    | atendido | parcial | Nenhum código mudou; é correção de julgamento. A própria lista registra o que falta, e o mesmo marcador está parcial em 08:08-114 (parte 19). As três linhas verticais só aparecem no Para cada, inclusive quando ele é sequencial, e o símbolo guarda um marcador só.           | `PROCESSOS/block-symbol.tsx:24`, `PROCESSOS/model/block-notation.ts:120`, `PROCESSOS/model/block-notation.ts:43`, `PROCESSOS/model/fields.ts:56` |

As duas reclassificações são julgamento desta conferência. Se a sessão que orquestra preferir o critério "o comportamento basta", os dois voltam a atendido e as contagens ficam 11, 55 e 49.

### Mesmo estado, com evidência ou "o que falta" diferente

| Requisito                                              | O que mudou                                                                                                                                                                                                                  | Citação                                                                                                                                                                                                                                             |
| ------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 08:08-137, 243, 244, 250, 258, 261 e 265               | Ganharam caso na suíte de conformidade                                                                                                                                                                                       | `CONF/MultiInstanceCases.java:38`, `CONF/MultiInstanceCases.java:41`, `CONF/MultiInstanceCases.java:44`, `CONF/MultiInstanceCases.java:47`, `CONF/MultiInstanceCases.java:50`, `CONF/MultiInstanceCases.java:53`, `CONF/MultiInstanceCases.java:56` |
| 08:08-123 (e nota em 08:08-261)                        | Fato que o levantamento não registrava: origem ausente ou que não pode ser calculada vira zero instâncias, sem aviso. O ADR 0041 prevê a saída direta para lista vazia ou ausente, e a falha de cálculo cai no mesmo caminho | `PG/model/RunCollections.java:93`                                                                                                                                                                                                                   |
| 08:08-110 e 08:08-240                                  | Camadas serviços e contratos acrescentadas: o núcleo do `run` recusa item em ativação que não seja de pessoa, e o endereço da etapa não distingue instâncias                                                                 | `RUN/Activation.java:60`, `PG/model/RunRefs.java:14`                                                                                                                                                                                                |
| 08:08-131                                              | Camadas worker, serviços e e2e acrescentadas: o núcleo do `run` recusa item que não seja texto nem número                                                                                                                    | `RUN/TaskForm.java:142`, `PG/model/RunExpressions.java:103`                                                                                                                                                                                         |
| 08:08-142 e 08:08-246                                  | Fato útil ao desenho: o worker já retira a etapa despachada cuja ficha some, e o cancelamento das restantes pode usar esse caminho                                                                                           | `WORKER/InterpreterWorkflow.java:1904`, `WORKER/EffectView.java:123`                                                                                                                                                                                |
| 08:08-245                                              | Camada worker acrescentada: despachar todas de uma vez esbarra nos limites citados no ADR 0041                                                                                                                               | `docs/adr/0041-listas-laco-declarado-e-para-cada.md:56`                                                                                                                                                                                             |
| 08:08-099, 145, 146, 147, 148 e 150                    | Camada catálogo acrescentada: o nome do atributo nas expressões é do modelo                                                                                                                                                  | `PG/port/out/ExpressionEngine.java:73`                                                                                                                                                                                                              |
| 08:08-151                                              | Camadas serviços e contratos acrescentadas: o andamento que a tela lê vem do `run`                                                                                                                                           | `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RunResponse.java:67`                                                                                                                                                       |
| 07:07-007, 07:07-008, 07:07-178 e 07:07-179            | Camadas worker e e2e acrescentadas (e validação nas duas últimas)                                                                                                                                                            | `WORKER/InterpreterWorkflow.java:1560`                                                                                                                                                                                                              |
| 07:07-069, 07:07-072, 08:08-097, 08:08-122 e 08:08-133 | Camada e2e acrescentada (e contratos em 08:08-133)                                                                                                                                                                           | `E2E/process-for-each.spec.ts:170`                                                                                                                                                                                                                  |

### Divergências de critério que não mudaram

A lista dá estados diferentes para o mesmo elemento em pontos diferentes. Nenhum estado foi trocado, porque os dois lados estão "a implementar" e o trabalho é o mesmo.

| Ausente                                     | Parcial               | O que é                                      |
| ------------------------------------------- | --------------------- | -------------------------------------------- |
| 01:01-160                                   | 01:01-159 e 07:07-007 | Atributo de laço na atividade                |
| 01:01-416                                   | 08:08-100             | `StandardLoopCharacteristics`                |
| 01:01-418                                   | 08:08-108             | `loopCondition`                              |
| 01:01-417, 01:01-420, 08:08-105 e 08:08-118 | 08:08-097             | Atributos de `BaseElement` na característica |

O critério que a lista parece usar: "parcial" quando o comportamento sai por composição, e "ausente" quando só o atributo conta.

## Pontos "pede decisão" (11, em quatro assuntos)

### A. Forma só documentada: 08:08-109 e 08:08-122

- **08:08-109** `StandardLoopCharacteristics.loopCondition subespecificada` e **08:08-122** `MultiInstanceLoopCharacteristics.loopCardinality subespecificada`. Texto da lista, igual nos dois: "A especificação admite laço ou cardinalidade subespecificados, que não executam formalmente (08-109, 08-122), e o mantenedor exige que nada seja conceitual; é preciso decidir se a plataforma aceita a forma documentada."
- Conferido: linhas 9178 a 9181 (condição) e 9221 a 9223 (cardinalidade). Hoje a decisão sem regra automática para e espera uma pessoa escolher (`PG/model/RunRules.java:53`), e a origem vazia do Para cada é recusada na publicação (`PROC/DataRules.java:97`).

### B. Evento de None e One: 08:08-139, 08:08-143, 08:08-144, 08:08-252 e 08:08-253

- **08:08-139** `behavior=None ou One (evento padrão)`, **08:08-143** `oneBehaviorEventRef`, **08:08-144** `noneBehaviorEventRef`, **08:08-252** `noneEvent e oneEvent (associações)` e **08:08-253** `MI behavior=none/one (dados do evento)`. Texto da lista, igual nos cinco: "08-139 e 08-253 dizem que None e One lançam uma SignalEventDefinition padrão, e 08-143, 08-144 e 08-252 referenciam a EventDefinition; falta decidir se a referência substitui o sinal padrão."
- Conferido: linhas 9270 a 9272 (sinal padrão), 9280 a 9283 (referências, `[0..1]`), 9521 e 9522 (XML Schema, `use="optional"`) e 20153 a 20156 (o evento referenciado carrega os atributos, e o texto o chama de `SignalEventDefinition`). As referências são opcionais, então existe o caso sem referência.

### C. Contadores: 08:08-147 e 08:08-152

- **08:08-147** `numberOfInstances` e **08:08-152** `invariante dos contadores`. Texto da lista, igual nos dois: "08-147 define numberOfInstances como o total de instâncias criadas e 08-152 iguala a ele a soma de terminadas, concluídas e ativas, enquanto 08-243 avalia o total uma única vez; na forma sequencial, com instâncias ainda não geradas, as duas leituras divergem."
- Conferido: linhas 9299 a 9301 (total de instâncias criadas), 9313 a 9316 (a soma é sempre igual ao total) e 20137 (o número é avaliado uma vez). Hoje o total do andamento é o tamanho da lista, inclusive os itens ainda não abertos (`PG/model/RunProgress.java:30`).

### D. Efeito da condição complexa: 08:08-155 e 08:08-156

- **08:08-155** `ComplexBehaviorDefinition.condition` e **08:08-156** `ComplexBehaviorDefinition.event`. Texto da lista, igual nos dois: "08-155 diz que a condição verdadeira cancela as instâncias restantes e produz uma ficha; 08-156 e 08-255 dizem que ela lança o evento, sem falar em cancelamento. Falta decidir o efeito."
- Conferido: linhas 9335 e 9336 (cancela as restantes e produz uma ficha), 9337 e 9338 (lança o evento) e 20161 a 20167 (avalia todas, lança o evento de cada verdadeira, e várias definições servem para estados de progresso diferentes). O texto da `completionCondition` (linhas 9278 e 9279) é igual ao da linha 9335.

## Perguntas em aberto da parte

### Sem resposta no texto da especificação (3)

1. **tarefas-lacos-recursos#27**: "Com testBefore=true, o que vale a loopCondition antes da primeira execução se ela lê a saída da atividade?" Toca 08:08-101, 08:08-106 e 08:08-237. Fato: hoje, condição de decisão que não pode ser calculada passa a escolha a uma pessoa (`PG/model/RunRules.java:58`).
2. **tarefas-lacos-recursos#42**: "Cada instância de uma UserTask multi-instância pode ter responsável e prazo próprios?" Toca 01:01-161, 08:08-110 e 08:08-240. Fato: a tarefa do item não tem responsável nem prazo; só Tarefa humana e Aprovação têm (`PG/model/RunStep.java:58`).
3. **tarefas-lacos-recursos#43**: "Como erros de uma instância de ServiceTask multi-instância afetam as demais?" Toca 08:08-110, 08:08-240 e 08:08-246. Fato: a tarefa de um item não reabre nem segue sem os valores pela resolução de incidente (`PG/model/RunActions.java:190`).

### Com resposta parcial (7)

4. **08-316**: "loopMaximum conta iterações da atividade? Ao atingi-lo, o fluxo segue pela saída normal da atividade?" Resposta parcial. Sim, é o teto do número de iterações. A faixa não diz o que acontece com o fluxo quando o teto é atingido. Toca 08:08-102, 08:08-107 e 08:08-238. Fato: hoje o teto tem saída própria, "Limite atingido" (`PG/model/RunSettle.java:123`).
5. **08-318**: "Na multi-instância paralela, todas as instâncias precisam ser criadas de uma vez ou um teto de concorrência é admissível?" Resposta parcial. O número é avaliado uma vez e, no modo não sequencial, são geradas várias instâncias para executar em paralelo; a faixa não menciona teto de concorrência nem diz que ele é permitido (só limita os ativos a no máximo numberOfInstances). Toca 01:01-421, 01:01-668, 08:08-111, 08:08-241 e 08:08-245. Fato: o teto de hoje é 10 abertas (`PG/model/ConcurrentItems.java:11`).
6. **08-320**: "loopCardinality e loopDataInputRef podem coexistir? Quando a cardinalidade é avaliada?" Resposta parcial. Para inicializar uma multi-instância válida, loopCardinality ou o loopDataInput tem de ser especificado (o texto não proíbe nem autoriza os dois juntos). O número de instâncias é avaliado uma única vez, antes da geração. Toca 08:08-112, 08:08-120, 08:08-123 e 08:08-242.
7. **08-321**: "Que tipos de coleção loopDataInputRef precisa aceitar (itens estruturados, dados de saída de serviço)?" Resposta parcial. loopDataInputRef é um ItemAwareElement com uma coleção (em Task, um Data Input do InputOutputSpecification; em Sub-Process, um Data Object de coleção visível), que pode ser produzido por uma Data Association de entrada; a faixa não lista tipos de item e deixa a extração subespecificada. Toca 01:01-422, 08:08-124, 08:08-125, 08:08-126 e 08:08-263. Fato: hoje só campo de lista de texto, número ou data, com até 100 itens (`PROC/DataRules.java:120`, `PG/model/StepField.java:48`).
8. **08-322**: "A coleção de saída precisa ser uma só coleção de itens estruturados? Quando ela fica visível?" Resposta parcial. loopDataOutput é uma coleção, atualizada item a item, passada ao processo por um Data Object; não deveria ficar acessível até que todos os itens tenham sido escritos. A faixa não diz se os itens precisam ser estruturados (só que outputDataItem é o escalar do tipo da coleção). Toca 08:08-127, 08:08-128, 08:08-129 e 08:08-266. Fato: hoje há uma lista por campo, visível só no fim (`PG/model/RunCollections.java:113`, `PG/model/RunCollections.java:78`).
9. **08-324**: "outputDataItem precisa ser um único dado nomeado? Pode ser estruturado?" Resposta parcial. É um único Data Output ([0..1]) por instância, do tipo escalar do tipo definido para o loopDataOutput; a faixa não fala se esse escalar pode ser estruturado. Toca 08:08-132, 08:08-133 e 08:08-264.
10. **08-330**: "Cada instância de subprocesso multi-instância tem escopo de dados próprio?" Resposta parcial. A faixa não usa a expressão "escopo de dados próprio"; diz que cada instância tem a própria instância do Compensation Event Sub-Process, com o retrato de dados da sua conclusão, e que cada instância processa o valor do seu DataInput. Toca 08:08-126, 08:08-129, 08:08-240 e 09:09-057. Texto que a resposta não cita: a lista de elementos com escopo inclui "Multi-instances body" (linha 13044), e o escopo define a visibilidade de Data Objects, inclusive entradas e saídas (linha 13048).

### De outra parte, mas que tocam esta (5)

- **tarefas-lacos-recursos#57** (parte 14): "Que estruturas uma coleção de dados precisa suportar?" Toca 01:01-422, 08:08-124 e 08:08-131.
- **10-462** (parte 2): "O evento de borda numa atividade multi-instância vale para o conjunto ou por instância?" Resposta parcial. No caso interruptivo, vale para o conjunto: todas as instâncias do multi-instance são canceladas. Para o não interruptivo a faixa não detalha o alcance por instância. Toca 08:08-140 e 08:08-256.
- **08-290** (parte 12): "Na multi-instância de CallActivity, cada item cria uma instância do processo chamado?" Resposta parcial. A faixa diz que há uma instância de atividade por item da coleção e que a ativação de uma Call Activity transfere o controle ao processo chamado; não há frase que diga literalmente que cada instância da multi-instância cria uma instância do processo chamado. Toca 08:08-110 e 08:08-240.
- **07-262** (parte 8): "Como startQuantity>1 se combina com vários fluxos de entrada e com laço ou multi-instância?" Resposta parcial. A Activity fica Ready só quando há o número de fichas de StartQuantity, e com vários fluxos de entrada há um Exclusive Gateway implícito (cada ficha chega por qualquer fluxo). A faixa não descreve a combinação com laço ou multi-instância. Toca 07:07-007.
- **gateways-fluxos#51** (parte 6): "A especificação impõe algum limite ou elemento obrigatório para ciclos formados por ligações?" Toca 01:01-664. Fato: a publicação recusa o ciclo sem Laço (`PROC/UndeclaredLoopRule.java:28`).

A divisão entre "da parte" e "de outra parte" é desta conferência: o arquivo de perguntas não traz a parte de cada uma.

## Pontos do texto que a lista não marca como decisão

1. **Destino do inputDataItem** (08:08-262 e 08:08-130): as linhas 20182 e 20183 passam o item ao `loopDataInput` de cada instância interna; as linhas 9244 e 9245 o passam a um data input do `InputOutputSpecification` da atividade.
2. **Momento do lançamento** (08:08-134, 143, 144, 247, 248 e 249): o evento sai de uma instância "about to complete" (linhas 9257 e 20145), e as referências dizem "has completed" (linhas 9281 e 9283). Muda o valor dos contadores que o evento leva.
3. **Ordem na mesma conclusão** (08:08-246 e 08:08-255): a `completionCondition` e as condições complexas são avaliadas a cada conclusão, e o texto não diz qual vem primeiro nem se o evento ainda sai quando a condição de conclusão encerra a atividade.
4. **Padrões de workflow** (08:08-239 e 08:08-269): o texto cita WCP-21, 13, 14, 34 e 36 só pelo número. Para dar o requisito por provado, falta a descrição de cada um em outra fonte.

## Dependências que a conferência encontrou

- **Parte 14 (#169), dados**: 21 requisitos desta parte usam `InputOutputSpecification`, Data Object, DataInput, DataOutput, associações ou tipos, que não existem na `main`. O plano põe a parte 14 depois da 10 e registra só a parte 8 em "Depende de".
- **Partes 1, 2 e 4 (#156, #157 e #159), eventos**: 24 requisitos dependem de sinal, evento lançado ou borda disparada pelo motor. O "Depende de" da parte 10 também não as cita.
- **Parte 8 (#163), tarefas**: os tipos novos também recebem a característica.
- **Partes 11 e 12 (#166 e #167), subprocesso e chamada**: 07:07-178, 07:07-179, 08:08-126, 08:08-129 e 09:09-057 pedem repetição de subprocesso. O ADR 0041 deixou isso de fora porque exige endereço de etapa por item no interpretador, na projeção, no diagrama e no painel (`docs/adr/0041-listas-laco-declarado-e-para-cada.md:44`).
- **Parte 19 (#174), marcadores**: 08:08-103, 08:08-104, 08:08-114, 08:08-116 e 08:08-117 pedem os mesmos marcadores e a combinação com o de compensação.
- **Parte 13 (#168), compensação**: 08:08-268 (só compensa a multi-instância que concluiu inteira) está lá.
- **Parte 15 (#170), processo**: 07:07-008 depende de `isExecutable`.
- **Versões publicadas**: Laço e Para cada estão no catálogo e em versões imutáveis. O que fazer com os dois blocos quando a característica existir é ponto de desenho, e não está na lista.

## O que a plataforma tem hoje para a parte

Caminhos abreviados: `PG` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain`; `PROC` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`; `WORKER` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `RUN` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model`; `TASK` = `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model`; `PROCESSOS` = `apps/frontend/backoffice/src/app/(painel)/processos`; `SHARED` = `apps/frontend/backoffice/src/shared/process`; `CONF` = `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`; `E2E` = `apps/frontend/backoffice-e2e/src`.

### Catálogo e documento

- **Laço** (`loop`): desvio com entrada múltipla, máximo de passagens obrigatório de 1 a 100 e as saídas Repetir e Limite atingido (`PG/model/NodeTypes.java:245`, `PG/model/NodeTypes.java:247`, `PG/model/LoopPasses.java:10`).
- **Para cada** (`for-each`): atividade com lista de origem, itens ao mesmo tempo (1 a 10) e campos do resultado de cada item; não aceita exceção presa (`PG/model/NodeTypes.java:257`, `PG/model/NodeTypes.java:258`, `PG/model/NodeTypes.java:259`, `PG/model/NodeTypes.java:260`, `PG/model/ConcurrentItems.java:11`).
- Nenhuma outra atividade tem repetição (`PG/model/NodeTypes.java:133`, `PG/model/NodeTypes.java:140`, `PG/model/NodeTypes.java:167`, `PG/model/NodeTypes.java:276`).
- Campo de lista e grupo ficam fora do resultado do Para cada (`PG/model/RunCompiler.java:215`).

### Validação (`process`)

- A origem é obrigatória e precisa ser campo de lista de uma etapa anterior (`PROC/DataRules.java:97`, `PROC/DataRules.java:103`, `PROC/DataRules.java:120`).
- Máximo de passagens e itens ao mesmo tempo dentro da faixa (`PROC/FieldRules.java:210`, `PROC/FieldRules.java:228`); lista no resultado é recusada (`PROC/StepFieldRules.java:122`); ciclo sem Laço não publica (`PROC/UndeclaredLoopRule.java:28`); exceção só em atividade que a aceita (`PROC/NodeRules.java:145`).

### Execução (interpretador, `run` e worker)

- **Laço**: cada chegada conta uma passagem; passou do máximo, sai pelo limite (`PG/model/RunSettle.java:111`, `PG/model/RunSettle.java:112`, `PG/model/RunSettle.java:123`). A condição é a da Decisão automática (`PG/model/RunSettle.java:155`, `PG/model/RunRules.java:154`). Um avanço só de passos automáticos para em 1.000 (`PG/model/RunSettle.java:17`).
- **Para cada**: lê a lista uma vez (`PG/model/RunCollections.java:25`), abre até o teto (`PG/model/RunCollections.java:70`, `PG/model/RunCollections.java:71`), abre o seguinte a cada conclusão (`PG/model/RunCollections.java:61`), termina com todos (`PG/model/RunCollections.java:57`, `PG/model/RunCollection.java:42`) e deixa uma lista por campo na ordem da origem (`PG/model/RunCollections.java:113`, `PG/model/RunCollections.java:78`).
- Estado: lista, próximo item, fichas abertas com o índice, resultados e concluídos (`PG/model/RunCollection.java:20`, `PG/model/RunCollection.java:21`, `PG/model/RunCollection.java:22`).
- As expressões não leem item, índice nem contagem (`PG/model/RunExpressions.java:52`, `PG/port/out/ExpressionEngine.java:73`, `PG/model/RunOpenSteps.java:116`).
- Cada item vira tarefa de pessoa: o worker só executa sozinho as atividades da Tarefa automatizada e do Enviar mensagem (`WORKER/InterpreterWorkflow.java:1560`, `PG/model/ActivityBlocks.java:21`).
- O `run` projeta o andamento, feito e total (`WORKER/StepStatesView.java:98`, `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RunResponse.java:67`).

### Tarefas (`task`) e contratos

- A tarefa do item leva a posição, a partir de zero, e o valor, texto ou número (`WORKER/EffectViews.java:229`, `TASK/TaskForm.java:147`, `packages/contracts/schemas/task.dispatched.v1.json:162`, `packages/contracts/schemas/task.dispatched.v1.json:495`).
- O OpenAPI do `run` tem o item e o andamento (`apps/backend/run/openapi/openapi.yaml:498`, `apps/backend/run/openapi/openapi.yaml:535`); a simulação do `process` tem a passagem pelo Laço (`apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationEffectResponse.java:184`).

### Painel e e2e

- Notação: Para cada com três linhas verticais em qualquer configuração (`PROCESSOS/model/block-notation.ts:120`, `PROCESSOS/block-symbol.tsx:24`, `PROCESSOS/model/block-notation.ts:246`); Laço como losango com ↻, marcado como adaptação (`PROCESSOS/model/block-notation.ts:167`, `PROCESSOS/model/block-notation.ts:168`, `PROCESSOS/model/block-notation.ts:169`).
- Propriedades: lista de origem, itens ao mesmo tempo (o bloco nasce com 1) e máximo de passagens (`PROCESSOS/properties/for-each-fields.tsx:89`, `PROCESSOS/properties/for-each-fields.tsx:142`, `PROCESSOS/model/fields.ts:56`, `PROCESSOS/properties/max-passes-field.tsx:37`).
- Execução: itens em curso, andamento em itens ou passagens e o texto do item, a partir de 1 (`PROCESSOS/viewer/run-step-items.tsx:26`, `PROCESSOS/viewer/run-node-types.tsx:18`, `SHARED/collection-item.ts:15`).
- e2e: `E2E/process-for-each.spec.ts:170` e `E2E/process-loop.spec.ts:101`.

### Suíte de conformidade

- Da parte, 40 requisitos estão no índice: 7 com caso (os sete da tabela acima) e 33 sem caso. Os outros 75 não são de execução e ficam fora do índice; entre eles, os atendidos 08:08-149 e 08:08-267, que não têm caso.

## O que não foi conferido

- Nenhum teste, build, e2e ou execução no Floci ou no navegador (fora do escopo: conferência por leitura). "Atendido" é o que o código e os testes existentes mostram, sem rodar.
- A especificação não foi relida inteira: foram conferidos por script os trechos citados de cada requisito e lidas à mão as seções 10.2.8, 13.2.6 e 13.2.7, os marcadores de Task e Sub-Process, o XML Schema das características de laço e as linhas citadas neste resumo. A base é a 2.0 (formal/2011-01-03); a 2.0.2 não foi obtida (P13-06).
- A descrição dos padrões de workflow WCP-13, 14, 21, 34 e 36 não está no texto da especificação e não foi buscada em outra fonte.
- A multiplicidade de `condition` e `event` em `ComplexBehaviorDefinition`: a Tabela 10.31 não a declara, e o texto extraído não traz o XML Schema do elemento, só a referência a ele (linha 9515).
- As ausências foram conferidas por busca textual dos termos registrados em `absenceSearch` (script `conferencia-10/buscas.sh`, saída em `conferencia-10/apoio/buscas.txt`) e pela leitura dos modelos; um conceito equivalente com outro nome, fora dos arquivos lidos, não seria achado pela busca.
- Os contratos OpenAPI não foram lidos por inteiro, só os trechos de item, andamento e efeito do Laço.
- Os limites do Temporal e do DynamoDB vêm do ADR 0041; não foram medidos nem conferidos na documentação deles.
- Nenhuma worktree de `.claude/worktrees/` foi lida: o que a trilha de eventos e as outras partes estão fazendo não entra aqui.
- O texto "o que falta por camada" é proposta desta conferência a partir do código e da lista, e não decisão de desenho.
