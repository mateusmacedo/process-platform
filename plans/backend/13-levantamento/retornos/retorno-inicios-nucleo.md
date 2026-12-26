# Inícios por evento, gateway de eventos e dados na chamada (issues #198, #199, #200, #201, #162 e #167), núcleo e API do `process`: retorno

Situação: FINAL (escrito, não compilado e não testado)

Base: `9c0b58fd3`. Nada foi compilado, formatado nem testado: o pedido deixa a validação com quem orquestra.

Siglas dos caminhos: `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`; `GT` = o mesmo pacote em `src/test`; `X` = o mesmo pacote em `src/testFixtures`; `CF` = `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`; `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`; `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`; `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`; `W` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `R` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model`. "Desenho 03" é o `plans/backend/13-partes/03-inicio-por-evento.md` e "desenho 07-e-12", o `plans/backend/13-partes/07-e-12-gateway-de-eventos-e-chamada.md`.

## Para decidir ou conferir

1. **Entradas da chamada no plano, e não no estado (decisão 28).** Diverge da seção 3.2 do desenho 07-e-12. A execução filha precisa pô-las no plano toda vez que o carrega (`withInputs`); se esquecer na retomada, `entrada.<dado>` fica vazio sem erro.
2. **Entrada que a chamada não manda é erro (decisão 30).** Diverge do C03-b, que dizia aviso. A base já era assim.
3. **A repetição sem data de começo no Início (`R/PT1H`).** O D07 a aceita, e ela está aceita: conta da ativação do vínculo. O motivo dado para recusar a duração (o processo começaria num instante que ninguém escreveu, de novo a cada versão do vínculo) vale também aqui. Recusá-la pediria uma condição a mais em `C/TimerRules.java` e em `G/RunTimers.java`; não foi feito, porque o desenho a aceita.
4. **O Início do formato antigo com gatilho (decisão 18).** Um processo com `trigger` igual a `message` ou `schedule`, sem definição de evento, publica como hoje e conta como Início sem gatilho: começa por uma pessoa ou pelo vínculo de coluna, e nunca sozinho. Não há aviso.
5. **Fixtures lidas por outros projetos.** `apps/backend/process/src/test/resources/node-types.json` e os arquivos de `validation-parity/` mudaram, e os kits de teste do painel e do e2e citam os nomes delas. O agente do painel precisa pôr o catálogo dele na versão 13.
6. **`switch` no limite.** `A/SimulationEffectResponse.java:568` tem 30 casos, o teto de `java:S1479`. O próximo efeito precisa de um grupo próprio, como os que já existem ali.
7. **Falta uma linha num arquivo que não é meu, e um teste reprova sem ela.** `packages/contracts/conformance/message-flow-table.json` é a fonte única da Table 7.4 e lista cada tipo de nó em `kinds`. `MessageFlowTableTest.theTableHasEveryCellAndEveryKind` (`:process`, linha 140) compara a lista com `NodeKind.values()`. Acrescente, depois de `decision` (linha 54): `{ "kind": "event-gateway", "source": false, "target": false }`, como os outros gateways. A spec do painel `message-flow-rules.spec.ts:33` faz a mesma comparação com o catálogo dele: a linha e o tipo novo no painel entram juntos.
8. **As saídas do Início não se reúnem numa sincronização paralela publicável.** O interpretador as reúne (`InterpreterStartsTest.theLinksOfTheStartMeetInAJoin`), mas a publicação exige que a junção paralela aponte uma abertura paralela (`C/SplitPair.java:35`, `missing-pair` e `invalid-pair`). Hoje os caminhos do Início seguem até o próprio Fim ou chegam à mesma atividade, uma ficha de cada vez. Não mudei a regra do par, que nenhum requisito das seis issues pede.
9. **Formatação.** Sobraram linhas acima de 80 colunas que o Spotless refaz (javadoc e assinaturas). Rode `spotlessApply` em `:process-graph`, `:process-document`, `:process-core` e `:process` antes de qualquer checagem.

## O que já existia no código, requisito a requisito

As linhas citadas são as da base. "Atende" quer dizer que nada precisa ser escrito nesta camada; o caso da suíte aparece quando havia. Nenhum requisito destas seis issues tinha caso na suíte de conformidade da base (busca por cada id em `packages/process-graph/src/test/java`, sem resultado).

### #198, vários Inícios e várias saídas (24 requisitos)

| Requisito                                                             | Estado na base | Prova                                                                                                         | O que falta nesta camada                                            |
| --------------------------------------------------------------------- | -------------- | ------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------- |
| 01:01-108, 109, 110, 321, 322, 323 (Início sem gatilho, `id`, `name`) | atende         | `G/NodeKind.java:11` (`START("start", "Início")`), `G/Node.java:13` e `:28` (id e nome)                       | nada                                                                |
| 01:01-578 (marca onde o processo começa)                              | atende         | `G/Interpreter.java:28` parte do `startId`                                                                    | nada (a coreografia não entra na entrega)                           |
| 01:01-599 (Início só captura)                                         | atende         | `G/NodeTypes.java:147`: o Início não tem campo de lançamento                                                  | nada; os campos novos são só de captura                             |
| 10:10-033, 10:10-071 (sem definição, é o Início simples)              | atende         | `G/NodeTypes.java:147-153`: nenhuma definição de evento é aceita                                              | com a definição entrando, o Início sem ela continua sendo o simples |
| 10:10-057 (recomendação de uso)                                       | atende         | o Início é exigido: `C/GraphValidator.java:147` (`missing-start`)                                             | nada                                                                |
| 10:10-059 (havendo Fim, há Início)                                    | atende         | `C/GraphValidator.java:147`                                                                                   | nada                                                                |
| 10:10-055, 058, 060, 134 (processo sem Início)                        | fora do escopo | corte de 25/12/2026                                                                                           | nada: vai para "BPMN: próximas etapas"                              |
| 10:10-064 (vários Inícios no nível, cada um gera uma instância)       | falta          | `C/GraphValidator.java:154-159`: `multiple-starts` é erro; `G/RunCompiler.java:85` pega o primeiro            | aceitar, e quem inicia escolhe                                      |
| 10:10-066 (usar com parcimônia)                                       | falta          | o recurso não existia                                                                                         | aviso no lugar do erro                                              |
| 10:10-067 (uma ficha por saída do Início)                             | falta          | `C/ConnectionProblem.java:96-98` recusa a segunda ligação da porta; `G/RunCompiler.java:171` lê só a primeira | várias ligações da saída, uma ficha em cada                         |
| 10:10-310, 11:11-087, 088, 089 (Inícios alternativos)                 | falta          | idem 10:10-064                                                                                                | caso da suíte com dois Inícios                                      |
| 10:10-312 (a ficha segue pelas saídas do Início que ocorreu)          | parcial        | `G/Interpreter.java:28-34`, só com um Início e uma saída                                                      | idem                                                                |

### #199, Início por tempo (8 requisitos)

| Requisito                                                 | Estado na base | Prova                                                                                                                        | O que falta nesta camada                              |
| --------------------------------------------------------- | -------------- | ---------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| 01:01-123, 124 (`id`, `name`)                             | atende         | `G/Node.java:13`                                                                                                             | nada                                                  |
| 01:01-122, 125 (Início com `timerEventDefinition`)        | falta          | `G/NodeTypes.java:147-153` só tem `trigger` e `schedule`, texto que ninguém executa: nenhuma leitura em `run` nem em `board` | a definição de tempo no Início e a próxima ocorrência |
| 10:10-076, 11:11-078 (data e hora, ou ciclo)              | parcial        | `G/TimerCycle.java` e `G/IsoTime.java` já calculam data e ciclo para a borda e a espera                                      | ligá-los ao Início, com o fuso                        |
| 10:10-316, 11:11-086 (cada ocorrência cria uma instância) | parcial        | `G/Interpreter.java:27` cria um estado novo a cada chamada                                                                   | o ponto de início com o evento                        |

### #200, Início por sinal (6 requisitos)

| Requisito                                    | Estado na base | Prova                                                                                                                                                     | O que falta nesta camada                                         |
| -------------------------------------------- | -------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| 01:01-177 a 180, 10:10-082                   | falta          | `C/EventRules.java:159` (`event-definition-not-allowed`): o Início não aceita definição; o sinal já existe nas outras posições (`G/RunSignalEvents.java`) | a definição no Início e os valores na saída dele                 |
| 10:10-083 (um sinal inicia vários processos) | falta          | a difusão entre processos é da execução                                                                                                                   | a descrição de cada Início, para a execução montar as inscrições |

### #201, Início por mensagem (13 requisitos)

| Requisito                                                                      | Estado na base | Prova                                                                                                     | O que falta nesta camada                           |
| ------------------------------------------------------------------------------ | -------------- | --------------------------------------------------------------------------------------------------------- | -------------------------------------------------- |
| 01:01-115, 116, 377, 378 (`id`, `name`)                                        | atende         | `G/Node.java:13`                                                                                          | nada                                               |
| 01:01-114, 117, 376, 379, 10:10-073 (Início com `messageEventDefinition`)      | falta          | só o texto `triggerMessage` (`G/NodeField.java:23`), que ninguém executa                                  | a definição com a mensagem declarada               |
| 01:01-380, 381 (saída de dados)                                                | falta          | `G/NodeTypes.java:147-153` sem `eventOutputs`; `G/OfferedStep.java` já ofereceria os dados de qualquer nó | a saída de dados no Início e a gravação na chegada |
| 10:10-303 (cada ocorrência cria uma instância)                                 | falta          | não há ponto de início                                                                                    | idem #198 (a parte da conversa, D13, não entra)    |
| 10:10-304 (a mensagem seguinte da mesma correlação vai à instância que existe) | parcial        | `G/MessageCorrelation.java` já acha a instância pela chave                                                | a decisão entre entregar, abrir e guardar          |

### #162, gateway baseado em eventos (30 requisitos no escopo)

| Requisito                                                                                     | Estado na base | Prova                                                                                                                                 | O que falta nesta camada                        |
| --------------------------------------------------------------------------------------------- | -------------- | ------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------- |
| 12:12-107 a 110, 113, 122, 132, 136, 137, 141, 142; 01:01-169 a 171, 327 a 329, 623, 657, 658 | falta          | `G/NodeKind.java` não tem o tipo. O mais próximo é o prazo do "Aguardar evento", um evento contra um relógio (`G/NodeTypes.java:223`) | o tipo novo, a corrida e os casos               |
| 12:12-114 a 121 (regras do desenho)                                                           | falta          | não há regra em `C`                                                                                                                   | sete códigos novos                              |
| 07:07-215 (atividade retirada pela corrida)                                                   | parcial        | a ficha retirada já fecha a espera e o relógio (`G/RunFlow.java`, `close`)                                                            | dizer que foi retirada pela corrida, e por quem |

Fora do escopo: 01:01-172, 330, 331, 624; 10:10-307, 308, 311, 318, 319 (gateway que inicia processo) e o gateway complexo.

### #167, dados na chamada

| Requisito                                                           | Estado na base | Prova                                                                                                                                                                        | O que falta nesta camada                                                                                                                |
| ------------------------------------------------------------------- | -------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| 08:08-064 (as entradas da chamada batem com as do processo chamado) | parcial        | a chamada declara as entradas (`C/DataRules.java:150`) e o núcleo já as calcula (`G/RunRules.java:80`); no subprocesso desenhado elas são lidas (`G/RunExpressions.java:52`) | a filha não as recebe: `G/RunExpressions.java:52` devolve entradas vazias na raiz, e `C/ExpressionFinding.java:70` recusa `entrada` ali |
| A saída de volta                                                    | atende         | `G/RunRules.java:124` (`leaveChild`)                                                                                                                                         | nada (ver o achado da expressão de saída que lê `entrada`)                                                                              |

### Decisões dos desenhos que o código da base contradiz

1. **Desenho 03, D07: a extensão "calendário" (último dia do mês).** Não é necessária: `G/TimerCycle.java:195` conta cada ocorrência a partir da primeira data, e não da anterior, então `R/2027-01-31T09:00/P1M` cai em 31/01, 28/02, 31/03 (o javadoc da linha 31 diz o mesmo). Nada foi criado para ela.
2. **Desenho 03, D07 contra o pedido: duração no topo.** O desenho recusa `timeDuration` no Início de topo porque a especificação não diz a partir de quando contar; o item 3 do pedido dizia "data, duração e ciclo". Resolvido por quem orquestra: vale o desenho (decisão 10).
3. **Desenho 07-e-12, C03-b: "aviso" para a entrada que a chamada não manda.** O código da base já trata isso como **erro** quando a versão chamada lê `entrada.<dado>`: `C/GraphValidator.java:204-218` valida a cópia da versão com as entradas declaradas pelo bloco, e `C/ExpressionFinding.java:77` recusa a que falta.
4. **Desenho 07-e-12, C02: "a filha lê com o mesmo nome".** A leitura na raiz é recusada pela publicação da base (`C/ExpressionFinding.java:70`). Liberar é parte da #167. É também a prova de que nenhuma versão publicada com esta validação lê `entrada` na raiz.
5. **Desenho 07-e-12, seção 2.4: "um ponto só decide a corrida".** São três os pontos em que a ficha do destino sai: `G/RunActions.java:268` (relógio e pessoa), `G/RunSignalEvents.java:178` (sinal) e `G/RunMessageEvents.java:99` (mensagem).
6. **Desenho 03, 4.3: `multiple-starts` vira aviso.** Vale no topo. No canvas de um subprocesso a especificação pede um Início vazio **único** (13.2.4): ali continua erro.

## Decisões

As decisões dos desenhos foram seguidas pela recomendada (03: D03 a D06, D08, D09, D12, D14, D16, D18 e D22; 07-e-12: G01 a G08, C01, C02, C04 e C05). As exceções estão na seção anterior. Aqui estão as que os desenhos não fechavam.

| #   | Questão                                                                        | Opções                                                                                                                         | Escolhida                                                                                                                                                                                                                | Por quê e fonte                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| --- | ------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1   | A forma do ponto de início                                                     | (a) o id do Início e os valores, soltos; (b) um tipo com dois casos, o Início sem gatilho e o disparado por evento             | (b), `G/StartPoint.java`                                                                                                                                                                                                 | O Início por evento exige a definição que disparou e aceita valores; o sem gatilho não tem nenhum dos dois. Com o tipo, a combinação errada não se escreve                                                                                                                                                                                                                                                                                                                     |
| 2   | O que é `RunLevel.startId()` com vários Inícios                                | (a) o primeiro do desenho; (b) o primeiro sem gatilho; (c) uma lista                                                           | (b), `G/RunStarts.java`                                                                                                                                                                                                  | O subprocesso e a chamada só começam pelo Início sem gatilho (BPMN 10.4.2). Com um Início só, o resultado é o de antes                                                                                                                                                                                                                                                                                                                                                         |
| 3   | Várias saídas do Início                                                        | (a) uma porta por saída; (b) a mesma porta `out` com várias ligações                                                           | (b), `G/NodeType.java` (`leavesByEveryLink`)                                                                                                                                                                             | As versões publicadas têm a porta `out`; uma porta por saída mudaria o documento e o hash. O gateway de eventos usa a mesma regra                                                                                                                                                                                                                                                                                                                                              |
| 4   | O efeito quando ninguém escolhe o Início                                       | (a) `ProcessStarted` com o Início preenchido sempre; (b) só quando o ponto de início o nomeia                                  | (b)                                                                                                                                                                                                                      | A projeção das execuções de hoje não muda, e o campo novo não aparece no JSON quando falta (regra do pedido)                                                                                                                                                                                                                                                                                                                                                                   |
| 5   | Dois Inícios que levam à mesma atividade                                       | (a) a atividade passa a aceitar várias entradas; (b) eles se reúnem numa Convergência                                          | (b)                                                                                                                                                                                                                      | A atividade já aceita uma entrada só (`InputLimit.ONE`), e a Convergência já existe para isso. Mudar o limite muda cada bloco do catálogo                                                                                                                                                                                                                                                                                                                                      |
| 6   | Vários Inícios no canvas de um subprocesso                                     | (a) aviso, como no topo; (b) erro                                                                                              | (b)                                                                                                                                                                                                                      | A especificação pede um só Início vazio no subprocesso embutido (13.2.4)                                                                                                                                                                                                                                                                                                                                                                                                       |
| 7   | Um Início com duas definições de evento                                        | (a) aceitar (Multiple); (b) recusar na publicação                                                                              | (b), `start-with-many-events`                                                                                                                                                                                            | O Início múltiplo ficou fora do escopo (F7)                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 8   | A chamada a um processo com vários Inícios sem gatilho                         | (a) começar pelo primeiro do desenho; (b) recusar na publicação                                                                | (b), `call-start`                                                                                                                                                                                                        | A escolha pelo desenho mudaria ao arrastar um bloco. A chamada não tem onde dizer qual é o Início, e criar o campo não foi pedido                                                                                                                                                                                                                                                                                                                                              |
| 9   | O Início por sinal sem o nome                                                  | (a) aceitar como "qualquer sinal", como na espera; (b) recusar na publicação                                                   | (b), `missing-signal-reference`                                                                                                                                                                                          | Fora de uma execução não há o que assinar sem o nome                                                                                                                                                                                                                                                                                                                                                                                                                           |
| 10  | Duração no Início de topo                                                      | (a) recusar (desenho 03, D07); (b) aceitar, contada da ativação do vínculo                                                     | (a): `timer-duration-not-allowed` na publicação (`C/TimerRules.java`, `durationAtStart`) e o motivo próprio em `G/RunTimers.java` (`START_BY_DURATION`), sem o valor, quando a expressão da definição resulta em duração | **Decisão de quem orquestra, sobre o D07 do desenho 03** (26/12/2026), que trocou a (b) escolhida aqui a partir do item 3 do pedido. Nenhum texto da especificação diz de onde a duração contaria no Início de topo; contada da ativação, o processo começaria num instante que ninguém escreveu, de novo a cada versão do vínculo. `StartSchedule` ficou só com `timeDate`, `timeCycle` e `timeZone`, e a soma da duração no fuso, que só ele usava, saiu de `G/IsoTime.java` |
| 11  | O fuso escrito num tempo que não é do Início                                   | (a) ignorar; (b) recusar                                                                                                       | (b), `timer-zone-not-allowed`                                                                                                                                                                                            | Ignorar em silêncio deixaria a pessoa achar que o prazo segue o fuso                                                                                                                                                                                                                                                                                                                                                                                                           |
| 12  | Quais fusos valem                                                              | (a) o que `ZoneId.of` aceita, inclusive `-03:00`; (b) só os nomes da base IANA                                                 | (b), `StartSchedule.isTimeZone`                                                                                                                                                                                          | D07 pede fuso IANA. O deslocamento fixo erra no horário de verão, e quem o quer escreve na própria data                                                                                                                                                                                                                                                                                                                                                                        |
| 13  | O ciclo todo no passado na ativação                                            | (a) disparar uma vez, como a data; (b) não disparar                                                                            | (b)                                                                                                                                                                                                                      | O ciclo diz as datas dele, e nenhuma está por vir. A data passada dispara uma vez por D09, porque a pessoa pediu aquela ocorrência                                                                                                                                                                                                                                                                                                                                             |
| 14  | O que a expressão do tempo do Início pode ler                                  | (a) os dados do processo; (b) nenhum dado                                                                                      | (b), `timer-expression`                                                                                                                                                                                                  | O tempo é calculado antes de existir a execução. O desenho 03 (4.3) permite só `ambiente.*`, que a linguagem de expressões não tem hoje                                                                                                                                                                                                                                                                                                                                        |
| 15  | A mensagem que chega com alguém esperando sem chave e um Início ativo          | (a) abrir execução nova; (b) entregar a quem espera                                                                            | (b), `G/MessageArrival.java`                                                                                                                                                                                             | D14-A: quem espera e casa recebe primeiro. Sem chave declarada, o nome é a única correlação                                                                                                                                                                                                                                                                                                                                                                                    |
| 16  | A mensagem que casa com duas execuções                                         | (a) abrir uma terceira; (b) não entregar                                                                                       | (b), `UNCLAIMED`                                                                                                                                                                                                         | A correlação ambígua é erro do desenho do processo. Abrir outra execução o esconderia                                                                                                                                                                                                                                                                                                                                                                                          |
| 17  | Onde fica o formato antigo do Início (`trigger`, `schedule`, `triggerMessage`) | (a) converter na leitura; (b) ler como antes, e a conversão fica no editor                                                     | (b), D06-A                                                                                                                                                                                                               | As versões publicadas têm o hash do documento. A conversão na leitura mudaria a versão                                                                                                                                                                                                                                                                                                                                                                                         |
| 18  | O Início do formato antigo com gatilho                                         | (a) avisar na publicação que ele não inicia sozinho; (b) publicar como hoje                                                    | (b)                                                                                                                                                                                                                      | Ele já publica assim hoje, e o aviso não estava no pedido. **Pede conferência**                                                                                                                                                                                                                                                                                                                                                                                                |
| 19  | Como a corrida sabe quais esperas são da mesma passagem                        | (a) guardar no estado o id da corrida em cada ficha; (b) casar as fichas pela posição entre as do mesmo endereço               | (b), `G/RunEventRaces.java`                                                                                                                                                                                              | O gateway abre todas as esperas num passo só, então a ordem das fichas em cada destino é a mesma. Não cria campo novo no `RunState`, e o estado gravado continua legível nos dois sentidos                                                                                                                                                                                                                                                                                     |
| 20  | Onde a corrida é decidida                                                      | (a) um ponto só, em `RunActions.moveOn`; (b) nos três pontos em que a ficha do destino sai (relógio e pessoa, sinal, mensagem) | (b)                                                                                                                                                                                                                      | O desenho 07-e-12 (2.4) supõe um ponto, mas o código tem três: `G/RunActions.java`, `G/RunSignalEvents.java` e `G/RunMessageEvents.java`. Cada um chama `RunEventRaces.decide` antes de tirar a ficha                                                                                                                                                                                                                                                                          |
| 21  | Quando sai o efeito `EventRaceDecided`                                         | (a) depois do `StepResolved` da vencedora; (b) antes dele                                                                      | (b)                                                                                                                                                                                                                      | A linha do tempo diz primeiro que a decisão foi tomada e por quem, e depois o que o evento trouxe                                                                                                                                                                                                                                                                                                                                                                              |
| 22  | O que o efeito diz de quem perdeu                                              | (a) só as etapas; (b) etapa, ficha e nome de cada uma                                                                          | (b), `RunEffect.LostWait`                                                                                                                                                                                                | A execução cancela o relógio de uma ficha, e não o de uma etapa: com duas corridas abertas no mesmo gateway a etapa sozinha não basta                                                                                                                                                                                                                                                                                                                                          |
| 23  | O destino com outra entrada (12:12-121)                                        | (a) código próprio `event-gateway-target-inputs`; (b) a recusa da ligação que já existe                                        | (b)                                                                                                                                                                                                                      | "Aguardar evento", "Temporizador" e "Receber mensagem" aceitam uma entrada só, e a segunda já é erro (`C/ConnectionProblem.java`, `INPUT_TAKEN`). O código próprio diria o mesmo duas vezes                                                                                                                                                                                                                                                                                    |
| 24  | "Qualquer sinal" junto de um sinal com nome no mesmo gateway                   | (a) aceitar; (b) contar como evento repetido                                                                                   | (b), `event-gateway-repeated-event`                                                                                                                                                                                      | O sinal com nome serve às duas esperas, e venceria sempre a primeira do desenho                                                                                                                                                                                                                                                                                                                                                                                                |
| 25  | Dois Temporizadores no mesmo gateway                                           | (a) recusar como repetido; (b) aceitar                                                                                         | (b)                                                                                                                                                                                                                      | A norma não proíbe, e dois tempos diferentes podem ser datas: qual vem antes só se sabe na execução                                                                                                                                                                                                                                                                                                                                                                            |
| 26  | A retomada (`resume`) num destino da decisão por evento                        | (a) reabrir só a etapa escolhida; (b) recusar                                                                                  | (b), `G/RunResume.java`                                                                                                                                                                                                  | Reabrir uma espera sozinha a deixaria fora da corrida: as outras não voltariam. A retomada em qualquer etapa depois da corrida continua aceita                                                                                                                                                                                                                                                                                                                                 |
| 27  | A retomada numa saída do Início com várias saídas                              | (a) reabrir só aquele caminho; (b) recusar                                                                                     | (b), `G/RunResume.java`                                                                                                                                                                                                  | É a regra que já vale para os caminhos de uma abertura paralela: os outros caminhos se perderiam em silêncio                                                                                                                                                                                                                                                                                                                                                                   |
| 28  | Onde ficam as entradas que a chamada mandou                                    | (a) no `RunState`, como diz a seção 3.2 do desenho 07-e-12; (b) no plano (`RunLevel.inputs`)                                   | (b), `G/RunLevel.java` (`withInputs`)                                                                                                                                                                                    | A execução refaz o plano no começo, na retomada e no recomeço, o escopo das expressões já recebe o nível, e as entradas não mudam depois do começo. No estado, elas entrariam em cada projeção gravada. **Pede conferência**, porque diverge do desenho                                                                                                                                                                                                                        |
| 29  | `entrada.<dado>` lido na raiz do processo                                      | (a) erro, como na base; (b) aviso                                                                                              | (b), `C/ExpressionFinding.java:78`                                                                                                                                                                                       | O processo não declara o que recebe, e só a chamada sabe o que manda. Com erro, nenhum processo chamado leria uma entrada                                                                                                                                                                                                                                                                                                                                                      |
| 30  | A entrada que o processo chamado lê e a chamada não manda                      | (a) aviso (C03-b); (b) erro, como na base                                                                                      | (b), `C/ExpressionFinding.java:83`                                                                                                                                                                                       | A base já recusa, com o desenho da versão e as entradas do bloco à mão. Afrouxar deixaria publicar uma chamada que não se calcula                                                                                                                                                                                                                                                                                                                                              |
| 31  | As entradas da chamada e a semântica                                           | (a) só a partir de uma semântica nova (C05); (b) ficar na 6                                                                    | (b)                                                                                                                                                                                                                      | Nenhuma versão publicada lê `entrada.*` na raiz: a publicação da base recusava. Não há comportamento antigo a preservar                                                                                                                                                                                                                                                                                                                                                        |
| 32  | A mensagem ou o sinal do Início por evento, na cópia que a chamada traz        | (a) conferir nas declarações do processo que chama; (b) não conferir                                                           | (b), `C/StartRules.java` (`isIgnoredByCall`)                                                                                                                                                                             | A chamada não passa por esse Início, e a mensagem está declarada no processo chamado. Com a (a), chamar um processo que também começa por mensagem daria `unknown-message` no que chama                                                                                                                                                                                                                                                                                        |
| 33  | A forma do ponto de início no pedido de simulação                              | (a) `{ nodeId, kind, definitionId, values }`, igual ao dos contratos das mensagens; (b) o mesmo, sem `kind`                    | (b), `A/SimulationReader.java` (`start`)                                                                                                                                                                                 | Os nomes são os dos contratos. O `kind` sai da própria definição do desenho simulado, e aceitá-lo pediria recusar o que não combina com ela. Os valores sem `definitionId` são recusados, e não ignorados                                                                                                                                                                                                                                                                      |
| 34  | Entradas de exemplo para simular sozinho um processo que lê `entrada.<dado>`   | (a) campo novo no pedido; (b) não criar                                                                                        | (b)                                                                                                                                                                                                                      | O pedido fala só do subprocesso chamado, que já mostra as entradas calculadas em `subprocess-entered`. Sozinho, o processo simula com o aviso do dado que falta. Fica nos achados                                                                                                                                                                                                                                                                                              |
| 35  | Como o painel sabe quais blocos aceitam várias ligações numa saída             | (a) o painel repete a regra; (b) um campo novo no catálogo                                                                     | (b), `outputLimit` em `A/NodeTypesResponse.java` (0, 1 ou `null`, sem limite)                                                                                                                                            | O catálogo já diz o limite da entrada (`inputLimit`) com o mesmo sentido de `null`. Repetida no painel, a regra divergiria na próxima mudança                                                                                                                                                                                                                                                                                                                                  |

## Os requisitos

Tudo o que segue está **escrito, não compilado e não testado**. "Caso" é o da suíte de conformidade; onde não há caso, a coluna diz o teste.

### #198, vários Inícios e várias saídas (24; 4 fora do escopo)

| Requisito                                    | O que foi feito                                                       | Onde, e o que prova                                                                                                  |
| -------------------------------------------- | --------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| 01:01-108, 109, 110, 321, 322, 323, 578, 599 | nada: a base já atende                                                | tabela da base, acima                                                                                                |
| 10:10-033, 10:10-071                         | o Início sem definição continua sendo o simples (`StartPoint.Plain`)  | `G/StartPoint.java:21`; `InterpreterStartsTest.theOnlyPlainStartIsTakenWhenNobodyChooses`                            |
| 10:10-057, 10:10-059                         | nada: `missing-start` já exige o Início                               | `C/StartRules.java:38`, texto e código da base                                                                       |
| 10:10-055, 058, 060, 134                     | **fora do escopo** (processo sem Início)                              | nada criado                                                                                                          |
| 10:10-064, 10:10-066                         | mais de um Início no processo publica, com aviso; quem inicia escolhe | `C/StartRules.java:61`, `G/RunStarts.java:52`; `StartRulesTest`, `InterpreterStartsTest.onlyTheChosenPlainStartRuns` |
| 10:10-067                                    | uma ficha por ligação da saída do Início, no mesmo passo              | `G/RunForks.java`; caso 10:10-067                                                                                    |
| 10:10-310, 11:11-087, 088, 089               | Inícios alternativos: um não afeta o outro                            | casos 10:10-310, 11:11-087, 11:11-088 e 11:11-089                                                                    |
| 10:10-312                                    | a ficha segue pelas saídas do Início que ocorreu                      | caso 10:10-312                                                                                                       |

### #199, Início por tempo (8)

| Requisito            | O que foi feito                                                                       | Onde, e o que prova                                                                          |
| -------------------- | ------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| 01:01-123, 124       | nada: a base já atende                                                                | tabela da base                                                                               |
| 01:01-122, 125       | o Início aceita a definição de tempo, própria ou reutilizada                          | `G/NodeTypes.java`, `D/TimerDefinitionJson.java`; `StartRulesTest`, `GraphDocumentTimerTest` |
| 10:10-076, 11:11-078 | data ou repetição, no fuso IANA da definição, e a próxima ocorrência como função pura | `G/StartSchedule.java:75`; `StartScheduleTest`                                               |
| 10:10-316, 11:11-086 | cada ocorrência é uma execução nova, começada pelo Início dela                        | `G/RunStarts.java:141`; casos 10:10-316 e 11:11-086                                          |

### #200, Início por sinal (6)

| Requisito                  | O que foi feito                                                          | Onde, e o que prova                                                                       |
| -------------------------- | ------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------- |
| 01:01-177 a 180, 10:10-082 | a definição de sinal no Início, com os dados do sinal na saída dele      | `G/RunStarts.java:155`; `InterpreterStartsTest.theSignalThatStartsTheRunIsKeptInTheStart` |
| 10:10-083                  | o mesmo sinal inicia cada processo que o espera; a difusão é da execução | `G/ProcessStart.java:27` (o nome do sinal de cada Início); caso 10:10-083                 |

### #201, Início por mensagem (13)

| Requisito                           | O que foi feito                                                                   | Onde, e o que prova                                                                                                                                             |
| ----------------------------------- | --------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-115, 116, 377, 378            | nada: a base já atende                                                            | tabela da base                                                                                                                                                  |
| 01:01-114, 117, 376, 379, 10:10-073 | a definição de mensagem no Início, com a mensagem declarada                       | `G/NodeTypes.java`, `C/EventRules.java` (`catchesEvents`); `StartRulesTest`                                                                                     |
| 01:01-380, 381                      | os dados da mensagem ficam na saída do Início e podem dar as chaves de correlação | `G/RunStarts.java:147` (`keepAtStart`); `InterpreterStartsTest.theMessageThatStartsTheRunIsKeptInTheStart` e `theMessageThatStartsTheRunGivesTheFirstKeyValues` |
| 10:10-303                           | cada ocorrência sem execução correlata abre uma nova                              | `G/MessageArrival.java:54`; caso 10:10-303                                                                                                                      |
| 10:10-304                           | a mensagem com a correlação de uma execução aberta vai a ela, e não abre outra    | `G/MessageArrival.java:58`; caso 10:10-304                                                                                                                      |

### #162, decisão por evento (30)

| Requisito                                                  | O que foi feito                                                                                             | Onde, e o que prova                                                                                                                                                                                                      |
| ---------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 12:12-107, 12:12-110, 01:01-169 a 171, 327 a 329, 623, 658 | o tipo `event-gateway`, com id e nome; "Aguardar evento", "Temporizador" e "Receber mensagem" como destinos | `G/NodeKind.java`, `G/NodeTypes.java` (`eventGateway`); `NodeTypesTest`, `EventGatewayRulesTest`, `InterpreterEventRacesTest.theReceiveTaskIsAlsoATarget`. 12:12-107, 12:12-110 e 01:01-658 não estão no índice da suíte |
| 12:12-108, 109, 113, 01:01-657                             | o evento, pela identidade dele, escolhe o caminho                                                           | `G/RunEventRaces.java:28`; casos com os quatro números                                                                                                                                                                   |
| 12:12-114                                                  | menos de duas saídas é erro                                                                                 | `event-gateway-outputs` (`C/EventGatewayRules.java:72`)                                                                                                                                                                  |
| 12:12-115                                                  | nada: a ligação do documento não tem condição, só o ramo da decisão                                         | `NodeTypes`: o tipo não tem ramos                                                                                                                                                                                        |
| 12:12-116, 119, 120                                        | o destino é um dos três blocos; os outros gatilhos não têm como ser escritos neles                          | `event-gateway-target` (`:97`) e `event-definition-not-allowed`, da base                                                                                                                                                 |
| 12:12-117                                                  | mensagem por evento e por tarefa na mesma decisão é erro                                                    | `event-gateway-mixed-messages` (`:80`)                                                                                                                                                                                   |
| 12:12-118                                                  | "Receber mensagem" com borda é erro                                                                         | `event-gateway-target-boundary` (`:103`)                                                                                                                                                                                 |
| 12:12-121                                                  | o destino com outra entrada é erro, pela regra da base                                                      | `C/ConnectionProblem.java`, `INPUT_TAKEN`; `EventGatewayRulesTest`                                                                                                                                                       |
| 12:12-122, 136, 137, 141, 142                              | cada ficha que chega abre uma corrida; o primeiro evento vence e as outras esperas saem no mesmo passo      | `G/RunEventRaces.java`; casos com os cinco números                                                                                                                                                                       |
| 12:12-132                                                  | os atributos comuns de gateway (`label`, `description`)                                                     | `G/NodeTypes.java` (`gateway`)                                                                                                                                                                                           |
| 07:07-215                                                  | a etapa retirada pela corrida sai como `LostWait`, e não como feita                                         | `G/RunEffect.java:450`; caso 07:07-215                                                                                                                                                                                   |

Fora: 01:01-172, 330, 331 e 624; 10:10-307, 308, 311, 318 e 319.

### #167, dados na chamada

| Requisito | O que foi feito                                                                                                                                                                                                                             | Onde, e o que prova                                                                                                                                                |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 08:08-064 | a execução filha lê o que a chamada mandou, em `entrada.<dado>`, no canvas principal. A conferência contra um contrato declarado do processo chamado fica com a parte 14.10; o que existe é a conferência contra o que o desenho chamado lê | `G/RunLevel.java:102`, `G/RunExpressions.java:70`, `C/ExpressionFinding.java`; `InterpreterCallInputsTest` e dois casos de 08:08-055. 08:08-064 não está no índice |

Regras que não são de um requisito só: a chamada exige um único Início sem gatilho na versão chamada (`call-start`, `C/CallRules.java`), e o subprocesso desenhado no bloco continua com um só Início, sem evento (13.2.4).

## O que o quadro e a execução precisam fazer

Conferi os quatro contratos na branch do pacote (`packages/contracts/schemas`). Eles casam com o núcleo; as observações estão marcadas.

### O que ler do grafo

`ProcessStart.of(graph)` (`G/ProcessStart.java:27`), sobre a versão publicada, devolve um item por Início do canvas principal, na ordem do desenho:

| Campo          | Início sem gatilho | Tempo           | Sinal         | Mensagem         |
| -------------- | ------------------ | --------------- | ------------- | ---------------- |
| `node`, `name` | sim                | sim             | sim           | sim              |
| `trigger`      | `null`             | `TIMER`         | `SIGNAL`      | `MESSAGE`        |
| `definition`   | `null`             | id da definição | id            | id               |
| `eventName`    | `null`             | `null`          | nome do sinal | nome da mensagem |
| `timer`        | `null`             | a definição     | `null`        | `null`           |

`trigger.value()` dá `timer`, `signal` ou `message`, os valores de `kind` nos contratos. O Início sem gatilho é o `kind` `none`.

### Quadro (`board`)

- **Vínculo de coluna e início manual**: exigem ao menos um `isPlain()`. Com um só, o pedido vai sem `start`. Com mais de um, a pessoa ou o vínculo escolhe, e o pedido leva `{ "nodeId", "kind": "none" }`; sem a escolha, a execução é recusada com `start-not-chosen`.
- **Vínculo por evento do processo**: exige ao menos um Início com `trigger` (D03). O vínculo fixa a versão (D04).
- **Início do formato antigo com gatilho**: `ProcessStart` o devolve como sem gatilho. Não serve de prova de que a versão tem Início por evento.
- **`card.start-requested.v1`**: `start` traz `nodeId`, `kind`, `definitionId` e `values`, todos obrigatórios. O quadro só os repassa ao `run.start-requested.v1`; `values` não vai para log.

### Execução (`run`)

- **`binding.activated.v1`** leva só o vínculo, o processo, a versão e `trigger` (`column` ou `event`). Com `event`, a execução lê a versão publicada e grava uma inscrição por item de `ProcessStart.of` com `trigger`: por nome no sinal e na mensagem; no tempo, o agendamento.
- **`binding.removed.v1`** traz só o quadro, a chave e a versão do vínculo. A execução precisa achar por eles as inscrições e o agendamento que gravou.
- **Tempo**: `StartSchedule.of(timer, expressions)` uma vez, na ativação, e o resultado guardado. `schedule.next(activatedAt, previous)` dá o instante da ocorrência seguinte às `previous` que já houve, ou vazio no fim. Guardar `activatedAt` e a contagem basta: as ocorrências que venceram durante uma parada saem uma a uma, em ordem (D09). A data já passada dispara uma vez; para a troca de versão do vínculo não a repetir, a contagem precisa ir junto.
- **Tempo que não se calcula**: `Reading.problem()` não é `null` e **não existe execução onde registrar isso**. A execução precisa: não abrir o agendamento; gravar a recusa na inscrição, para o quadro a mostrar no vínculo; e escrever um `WARN` com o vínculo, o processo, a versão e o Início. Os textos do problema são fixos e não trazem o valor calculado.
- **Sinal**: um pedido de início por inscrição com aquele nome, além da entrega às execuções abertas.
- **Mensagem**: `MessageArrival.of(recipients, startsProcess)`, com o mesmo `Recipients` da entrega de hoje e `startsProcess` verdadeiro quando há inscrição ativa com o nome. `STARTED` abre uma execução; `UNCLAIMED` segue a guarda e o vencimento que já existem.
- **`run.start-requested.v1`** para o núcleo:

| `start` do pedido                       | `StartPoint`                                  |
| --------------------------------------- | --------------------------------------------- |
| ausente                                 | `StartPoint.unchosen()`                       |
| `kind` = `none`                         | `new Plain(nodeId)`                           |
| `kind` = `timer`, `signal` ou `message` | `new Triggered(nodeId, definitionId, values)` |

**Atenção**: no esquema, `definitionId` é opcional para qualquer `kind`. `Triggered` não o aceita `null` (`G/StartPoint.java:35`) e lança `NullPointerException`: a execução precisa recusar antes o pedido com evento e sem definição, ou o esquema passar a exigi-lo. O `kind` não é conferido pelo núcleo contra o tipo da definição.

## Contratos para a execução e para o painel

### Semântica: o que muda e o que fica igual

Continua a **6** (`Semantics.CURRENT`), e nenhuma versão publicada muda de comportamento. A prova, por mudança, é que a publicação da base recusava o desenho: o segundo Início (`multiple-starts`, erro), a segunda ligação da mesma saída (`OUTPUT_TAKEN`), a definição de evento no Início (`event-definition-not-allowed`) e `entrada.*` no canvas principal. O tipo `event-gateway` e o membro `timeZone` não existiam. `Interpreter.start(plan)` continua valendo e dá o mesmo resultado: `ProcessStarted` sai sem nenhum campo quando ninguém escolhe o Início.

### Efeitos

| Efeito                    | Campos                                                                                                                                   | Quando                               |
| ------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------ |
| `ProcessStarted` (mudou)  | `step`, `name`, `trigger`, `eventName`, todos `null` quando ninguém escolheu                                                             | primeiro efeito da execução          |
| `EventRaceDecided` (novo) | `step` e `name` do gateway; `winner`, `winnerName` e `token` da vencedora; `lost`, uma `LostWait(step, token, name)` por espera que saiu | antes do `StepResolved` da vencedora |

No mesmo passo da corrida saem também os `SubscriptionClosed` e `MessageWaitClosed` das esperas perdidas, que já existem.

### O que o workflow (`run-worker`) precisa fazer

1. **Ponto de início**: `W/InterpreterWorkflow.java:943` chama `interpreter.start(plan)`; passa a chamar `start(plan, point)`, com o ponto na entrada do workflow (campo novo no fim do `RunInput`, ausente no histórico antigo). `W/RunInterpreter.java:38` ganha o mesmo parâmetro.
2. **Entradas da chamada**: em `loadedPlan()` (`:952`), `plan = plan.withInputs(input.inputs())`, em **toda** carga do plano: começo, retomada e recomeço do histórico. O campo novo vai também na entrada do recomeço.
3. **`startChild`** (`:2459`): manda à filha as entradas da etapa, que estão em `RunState.data()` pelo endereço da etapa, em `RunStepData.inputs()`. Quem as calcula já é o núcleo (`G/RunRules.java:80`).
4. **Casos novos nos `switch` de `RunEffect`**. Compilam sem mudança, porque têm `default`, e o efeito passaria em silêncio:
   - `W/InterpreterWorkflow.java:2325` (`viewsOf`): `EventRaceDecided` vira visão e fato; `ProcessStarted` com `step` dá o Início usado ao fato do começo;
   - `W/Interruption.java:39` e `W/InterpreterWorkflow.java:3016` (`interrupts`): a corrida **não** é interrupção de borda. O motivo das etapas perdidas é próprio, `event-race-lost`.
   - `W/MessageViews.java:39` é exaustivo sobre `MessageEffect` e não muda.
5. **Relógios das esperas perdidas**: para cada `lost.token`, cancelar o timer do Temporal e fechar a etapa. O estado já não tem o relógio (`RunState.stepTimers`).
6. **Evento atrasado**: com a ficha, a recusa é `UNKNOWN_TOKEN`; sem ela, `NOT_ACTIONABLE`. É o esperado de uma corrida, e não um erro.
7. **Recusas do começo**: `start-not-chosen`, `start-by-event` (dois textos), `unknown-start` e `unknown-start-event` saem por `Refused` e já caem no `fail` de `:947`.

### JSON do documento

```json
[
  {
    "id": "inicio-semanal",
    "type": "start",
    "data": {
      "label": "Toda segunda",
      "eventDefinitions": [
        {
          "id": "ed-1",
          "type": "timer",
          "timeCycle": "R/2027-01-04T09:00/P1W",
          "timeZone": "America/Sao_Paulo"
        }
      ]
    }
  },
  {
    "id": "inicio-pedido",
    "type": "start",
    "data": {
      "label": "Pedido recebido",
      "eventDefinitions": [
        { "id": "ed-2", "type": "message", "messageRef": "msg-pedido" }
      ]
    }
  },
  {
    "id": "resposta",
    "type": "event-gateway",
    "data": { "label": "O que chega primeiro?" }
  }
]
```

- `timeZone` é o único membro novo: opcional, nome da base IANA, só no Início. Sem ele, o horário sem deslocamento é lido em UTC.
- O Início também aceita `eventDefinitionRefs` e `eventOutputs`, com o formato dos outros eventos.
- Várias saídas do Início e do `event-gateway` são várias ligações com `sourceHandle` igual a `out`.
- `trigger`, `schedule` e `triggerMessage` continuam lidos. O editor os converte ao abrir (D06).

### Catálogo de nós, versão 13

- 23 tipos: entra `event-gateway` ("Decisão por evento"), depois de `decision`, com uma porta `out` e o campo `description`.
- `start` ganha os três campos de evento e `eventDefinitionTypes`.
- Cada tipo ganha `outputLimit`: `0` sem saída, `1` com uma ligação por saída e `null` sem limite (só `start` e `event-gateway`).

### Códigos da validação

| Código                                   | Nível                                  | Onde                       | Quando                                                                           |
| ---------------------------------------- | -------------------------------------- | -------------------------- | -------------------------------------------------------------------------------- |
| `multiple-starts` (mudou)                | aviso no processo; erro no subprocesso | cada Início                | mais de um no nível                                                              |
| `start-with-many-events`                 | erro                                   | Início                     | mais de uma definição de evento                                                  |
| `conflicting-start-trigger`              | erro                                   | Início                     | definição de evento junto do gatilho `message` ou `schedule` antigo              |
| `missing-signal-reference` (já existia)  | erro                                   | Início                     | sinal sem referência                                                             |
| `missing-message-reference` (já existia) | erro                                   | Início                     | mensagem sem referência (`C/MessageRules.java:146`; `StartRulesTest`, linha 158) |
| `start-event-in-subprocess`              | erro                                   | Início                     | evento no Início de um subprocesso                                               |
| `timer-duration-not-allowed`             | erro                                   | Início                     | duração escrita, ou resultado de expressão                                       |
| `timer-unknown-zone`                     | erro                                   | Início                     | fuso fora da base IANA                                                           |
| `timer-zone-not-allowed`                 | erro                                   | os demais eventos de tempo | fuso fora do Início                                                              |
| `call-start`                             | erro                                   | subprocesso que chama      | a versão não tem um único Início sem gatilho                                     |
| `event-gateway-outputs`                  | erro                                   | decisão por evento         | uma saída só                                                                     |
| `event-gateway-mixed-messages`           | erro                                   | decisão por evento         | evento de mensagem e "Receber mensagem" juntos                                   |
| `event-gateway-target`                   | erro                                   | destino                    | bloco que não espera evento                                                      |
| `event-gateway-target-boundary`          | erro                                   | destino                    | "Receber mensagem" com borda                                                     |
| `event-gateway-target-deadline`          | erro                                   | destino                    | espera com o prazo antigo                                                        |
| `event-gateway-repeated-event`           | erro                                   | destino                    | mesmo evento de outro destino                                                    |

`entrada.<dado>` no canvas principal passou de erro a **aviso**, no código do campo que a lê. No processo chamado, a entrada que falta continua erro.

### Simulação (`POST /v1/workspaces/{workspaceId}/processes/{processId}/simulations`)

- Pedido: `start`, opcional. `{ "nodeId": "s2" }` no Início sem gatilho; `{ "nodeId": "sm", "definitionId": "d1", "values": { "numero": 42 } }` no Início por evento. No tempo, sem `values`. Fora do formato, `400 invalid_input` com o caminho (`start.nodeId`).
- O que não dá para começar volta `200`, com `status` igual a `not-started` e o código da recusa em `issues`.
- `process-started` ganha `step`, `name`, `trigger` e `eventName`, só quando presentes.
- `event-race-decided` é novo: `step`, `name`, `winner`, `winnerName`, `token` e `lost` (`step`, `token`, `name`).
- Quem escolhe qual evento chega primeiro é a resposta: a primeira dada a um dos destinos da decisão (`deadline`, `signal-received`, `message-received` ou `complete`) decide a corrida. A resposta seguinte a um destino perdido volta em `issues`.
- As entradas da chamada já saem em `subprocess-entered`, em `inputs`.

### O que a tela precisa fazer

- **Início**: escolher entre sem gatilho, tempo, sinal e mensagem; no tempo, data ou repetição, com o fuso; nunca oferecer duração.
- **Ligações**: usar `outputLimit` no lugar de uma ligação por saída.
- **Decisão por evento**: bloco novo na paleta; a ligação dele só solta em "Aguardar evento", "Temporizador" e "Receber mensagem".
- **Iniciar e simular**: com mais de um Início sem gatilho, perguntar por qual; na simulação, oferecer também os Inícios por evento, com os campos da mensagem ou do sinal.
- **Linha do tempo**: "Iniciada por tempo", "por sinal" ou "por mensagem", com o Início; "Seguiu por <vencedor>, o primeiro evento a ocorrer", com as esperas que saíram; e, na filha, as entradas que ela recebeu.
- **Subprocesso que chama**: listar as entradas; no processo chamado, `entrada.<dado>` vira sugestão no canvas principal, com o aviso.

## Texto para os ADRs

**ADR novo**, no próximo número livre. O texto descreve também o que o quadro e a execução fazem: confira-o contra o código deles antes de gravar.

> # ADR NNNN: Inícios por evento, decisão por evento e dados na chamada
>
> - **Status**: Aceito
> - **Data**: (a do merge)
>
> ## Contexto
>
> Um processo tinha um só Início, sem gatilho, e toda execução nascia de um cartão. "Por mensagem" e "Por agendamento" eram dados gravados que nenhum serviço lia. Não havia como esperar vários eventos e seguir pelo primeiro, nem como o processo chamado ler o que a chamada mandou. A BPMN 2.0 (10.4.2, 10.5.6, 10.2.6 e 13.3.4) define os três.
>
> ## Decisão
>
> - **Inícios alternativos.** O processo pode ter mais de um Início, e cada execução começa por um só. Quem inicia o escolhe; sem escolha, vale o único Início sem gatilho, e com mais de um a execução é recusada. A publicação avisa, porque a norma recomenda um só. Cada ligação da saída do Início leva uma ficha.
> - **Início por tempo, sinal e mensagem.** Cada ocorrência inicia uma execução, com os dados do evento na saída do Início. O tempo é uma data ou uma repetição, num fuso da base IANA ou em UTC. A duração é recusada: a norma não diz de onde contá-la antes de o processo começar.
> - **Ativação pelo quadro.** O vínculo "por evento do processo" fixa a versão e abre as inscrições; cada ocorrência cria o cartão e a execução. A ocorrência seguinte é calculada por uma função pura do núcleo, a partir da ativação e de quantas já houve; as que venceram numa parada saem todas, em ordem.
> - **Mensagem para quem já espera.** A mensagem com a correlação de uma execução aberta vai a ela, e não inicia outra. Correlação ambígua não inicia nem entrega.
> - **Decisão por evento.** O bloco `event-gateway` abre as esperas ligadas a ele de uma vez; a primeira que termina escolhe o caminho, e as outras saem no mesmo passo. Os destinos são "Aguardar evento", "Temporizador" e "Receber mensagem", sem outra entrada, sem borda e sem prazo próprio.
> - **Dados na chamada.** O processo chamado lê as entradas da chamada em `entrada.<dado>`, no canvas principal. As entradas ficam no plano da execução, porque não mudam depois do começo. Ler uma entrada é aviso no processo e erro na chamada que não a manda. A chamada começa pelo Início sem gatilho, que precisa ser um só.
> - **Sem semântica nova.** A publicação anterior recusava cada um desses desenhos, então nenhuma versão publicada muda de comportamento.
>
> Ficaram de fora: o processo sem Início, a Conversation, a tarefa de recebimento que inicia, o Início condicional, o múltiplo, o gateway que inicia processo e o Início do subprocesso de evento.
>
> ## Consequências
>
> - **Ganhos**: processo que começa sozinho; prazo contra resposta desenhado como a norma manda; subprocesso reutilizável que recebe dados.
> - **Custos e riscos**: uma repetição curta parada por muito tempo volta com uma rajada de execuções; a repetição sem data de começo conta da ativação, e recomeça a cada versão do vínculo; as entradas da chamada precisam ser postas no plano toda vez que a execução o carrega.
> - **Gatilho de revisão**: o primeiro processo que precise iniciar por condição ou por vários eventos; o contrato declarado de entradas do processo chamado.

**ADRs que ganham uma nota apontando para o novo:**

- **0019** (dados entre etapas): `entrada.<dado>` vale também no canvas principal do processo chamado.
- **0039** (modelagem e publicação): o ponto de início na simulação e o aviso no lugar do erro para mais de um Início.
- **0043** (controle da execução): a execução filha recebe as entradas; o motivo `event-race-lost` não é interrupção.
- **0057** (eventos e mensagens): o Início como destino da mensagem e do sinal, e a prioridade de quem já espera.
- **0060** (eventos de borda): a definição de tempo ganha o fuso, só no Início.

## Observabilidade

O núcleo é puro e não escreve log nem medida. O que ele decide sai como resultado, e a base não registra nada disso sozinha: `viewsOf` tem `default -> List.of()` (`W/InterpreterWorkflow.java:2368`). Na API do `process`, a base já cobre a rota de simulação (`request_completed` com status e código da recusa).

| O que aconteceu                             | Como sai do núcleo                                                                           | O que quem executa registra                                                                                                   |
| ------------------------------------------- | -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| Execução começou por um Início              | `ProcessStarted` com `step`, `trigger` e `eventName`                                         | O Início e o gatilho no `run.started.v1` e na linha do tempo; medida `StartOccurrences` (`trigger`, `result`). Sem os valores |
| Começo recusado                             | `Refused` com `start-not-chosen`, `start-by-event`, `unknown-start` ou `unknown-start-event` | `WARN` com a execução e o código; `StartOccurrences` com `result` = `refused`                                                 |
| Tempo do Início não calculado               | `StartSchedule.Reading.problem()`, sem execução                                              | `WARN` com vínculo, processo, versão e Início, e a recusa gravada na inscrição                                                |
| Data já passada na ativação                 | `next(...)` antes do instante da ativação                                                    | `INFO` com o instante previsto                                                                                                |
| Ocorrências perdidas numa parada            | várias chamadas de `next(...)` com instante no passado                                       | Uma linha `WARN` por recuperação, com quantas, a primeira e a última; `TimerFireDelay` com `timerKind` = `start`              |
| Fim das ocorrências                         | `next(...)` vazio                                                                            | `INFO`, agendamento encerrado                                                                                                 |
| Destino da mensagem                         | `MessageArrival.destination().value()`: `delivered`, `started` ou `unclaimed`                | O resultado na linha da entrega e em `MessageDeliveries`; `correlation` no caso ambíguo                                       |
| Sinal que inicia                            | um Início por inscrição                                                                      | `SignalBroadcastReach` conta as execuções criadas                                                                             |
| Dados do evento que não cabem na declaração | `NodeProblem` da captura, no Início                                                          | `WARN` com a etapa e os campos, sem os valores                                                                                |
| Corrida decidida                            | `EventRaceDecided`                                                                           | Fato `run.event-race-decided.v1`, texto na linha do tempo, etapa perdida fechada com `event-race-lost`                        |
| Evento atrasado da corrida                  | recusa `UNKNOWN_TOKEN` ou `NOT_ACTIONABLE`                                                   | `INFO`: é o esperado                                                                                                          |
| Filha começou com entradas                  | `RunLevel.inputs()`                                                                          | `INFO` na filha com a quantidade e o **nome** das entradas, nunca os valores                                                  |
| Entrada não calculada na mãe                | `NodeProblem` `INPUTS_NOT_EVALUATED`, da base                                                | o que já existe                                                                                                               |

Pelo guia (`docs/guides/observabilidade-de-recurso-novo.md`, "Efeito novo do interpretador"), o `EventRaceDecided` só vira fato se cada elo for escrito. O exemplo a copiar é o `ChildStarted`:

1. a visão que viaja no histórico: `W/EffectView.java:48` e `:481`;
2. quem a emite: `viewsOf`, `W/InterpreterWorkflow.java:2325`;
3. a tradução: `W/EffectTranslation.java:166`;
4. o efeito no núcleo da execução: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/InterpreterEffect.java:218`;
5. a aplicação na execução: `ProcessRun.java:411`, na mesma pasta;
6. o fato, o corpo e o texto da linha do tempo no painel;
7. a etapa perdida fecha com o motivo próprio, sem linha de log: não é uma parada.

A partir do fato, a linha do tempo, a outbox, o registro de mudanças e o `traceparent` vêm sozinhos.

Os nomes das medidas são os da seção 4.12 do desenho 03. Os valores do evento, da entrada e da chave de correlação nunca vão para log, medida ou trace.

## Testes

Escritos e **não rodados nem compilados**; cobertura não medida. A rodar primeiro, nesta ordem, porque exercitam mais regras de uma vez:

1. `:process-graph`: `InterpreterEventRacesTest` (20 métodos), `InterpreterStartsTest` (24), `InterpreterCallInputsTest` (8), `StartScheduleTest` (16), `ConformanceSuiteTest` e `ConformanceRegistryTest`.
2. `:process-core`: `StartRulesTest` (24), `EventGatewayRulesTest` (16), `SimulationStartsTest` (9), `GraphValidatorTest` e `DataRulesTest`.
3. `:process`: `ValidationParityTest`, `NodeTypesResourceTest`, `OpenApiContractTest`, `SimulationReaderTest` e `SimulationResourceTest`.
4. `:process-document`: `GraphDocumentTimerTest`.
5. `:run-worker` e `:run-core` inteiros: provam que o `run` ainda compila e que nenhum histórico gravado mudou.

Conformidade, 23 casos novos em quatro grupos: `StartEventCases` (8), `StartOccurrenceCases` (3), `EventGatewayCases` (10) e `CallCases` (2, os dois de 08:08-055).

O `openapi.yaml` foi editado à mão. O build o regrava: se sair diferença depois dele, vale o que o build gerar.

**O `run` compila com esta mudança, pelo que se vê lendo**: nenhum `switch` sobre `NodeKind` sem `default` fora do núcleo, nenhum padrão que abra `ProcessStarted`, `TimerDefinition`, `RunLevel` ou `BoundaryClock`, e os construtores anteriores dos três últimos continuam lá.

**A corrida casa as esperas pela posição** (decisão 19). Conferido por leitura nos três pontos que a decidem (`G/RunActions.java:276`, `G/RunSignalEvents.java:190` e `G/RunMessageEvents.java:105`): a ficha vencedora e as perdidas saem antes da decisão seguinte, inclusive quando um sinal decide duas passagens no mesmo laço. Os testes que provam: `theSameSignalDecidesEachPassageOnce` e `theRacesThatRemainStillPairAfterOneIsDecided`.

Testes da base que mudaram, e por quê: `NodeTypesResourceTest`, `AnalysisTest` e `FieldValuesTest` (22 para 23 tipos); `ConnectionProblemTest`, `GraphValidatorTest` e `rule-multiple-starts.json` (o segundo Início e a segunda ligação dele passaram a valer); `DataRulesTest`, `CorrelationSubscriptionRulesTest` e `rule-data-keys-and-expressions.json` (`entrada.*` na raiz passou a aviso); `GraphDocumentTimerTest` (`timeZone` era membro recusado). `scripts/smoke-local.sh` esperava 20 tipos e já estava defasado; agora espera 23.

## Arquivos da base

Lidos para casar com o que já existe, sem mudança: `G/TimerCycle.java`, `G/IsoTime.java`, `G/MessageCorrelation.java`, `G/RunRules.java`, `G/EventDefinitions.java`, `G/RunStep.java`, `W/InterpreterWorkflow.java`, `W/Interruption.java`, `W/MessageViews.java`, `W/RunInput.java` e `W/RunInterpreter.java`.

## Arquivos alterados ou criados

**`packages/process-graph`** (`:process-graph`)

- Novos em `G`: `MessageArrival`, `ProcessStart`, `RunEventRaces`, `RunForks`, `RunStarts`, `StartPoint` e `StartSchedule`.
- Alterados em `G`: `BoundaryClock`, `EventDefinition`, `FlowEvent`, `Interpreter`, `NodeData`, `NodeKind`, `NodeType`, `NodeTypes`, `RunActions`, `RunCompiler`, `RunEffect`, `RunExpressions`, `RunLevel`, `RunLoops`, `RunMessageCompiler`, `RunMessageEvents`, `RunRefusal`, `RunResume`, `RunSettle`, `RunSignalEvents` e `RunTimers`.
- Testes novos em `GT`: `InterpreterCallInputsTest`, `InterpreterEventRacesTest`, `InterpreterStartsTest`, `MessageArrivalTest`, `ProcessStartTest` e `StartScheduleTest`; em `CF`: `CallCases`, `EventGatewayCases`, `StartEventCases` e `StartOccurrenceCases`. Fixtures novas em `X`: `EventGatewayGraphs` e `StartGraphs`.
- Alterados: `GT/FieldValuesTest`, `GT/NodeTypesTest`, `CF/ConformanceCases`, `X/RunDriver` e `README.md`.

**`packages/process-document`** (`:process-document`): `D/TimerDefinitionJson` e o teste `GraphDocumentTimerTest`.

**`packages/process-cel`**: nada.

**`apps/backend/process/core`** (`:process-core`)

- Novos em `C`: `EventGatewayRules` e `StartRules`, com os testes `EventGatewayRulesTest`, `StartRulesTest` e `SimulationStartsTest`.
- Alterados em `C`: `BoundaryTimeRules`, `CallRules`, `CanonicalDeclarations`, `ConnectionProblem`, `CorrelationSubscriptionRules`, `DataContext`, `EventRules`, `ExpressionFinding`, `FieldRules`, `GraphValidator`, `Simulation` e `TimerRules`; e o caso de uso `SimulateProcess`.
- Testes alterados: `AnalysisTest`, `SimulateProcessTest`, `ConnectionProblemTest`, `CorrelationSubscriptionRulesTest`, `DataRulesTest`, `FieldRulesTest`, `GraphHashTest` e `GraphValidatorTest`.

**`apps/backend/process`** (`:process`)

- Alterados em `A`: `NodeTypesResponse`, `SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationReader`, `SimulationRequest` e `SimulationResource`.
- Testes alterados: `NodeTypesResourceTest`, `SimulationReaderTest`, `SimulationResourceTest`, `SimulationResponseTest` e `ValidationParityTest`; recursos `node-types.json` e, em `validation-parity/`, `rule-data-keys-and-expressions.json`, `rule-field-formats-and-modes.json`, `rule-invalid-edges.json` e `rule-multiple-starts.json`.
- `openapi/openapi.yaml`, `scripts/smoke-local.sh` e `README.md`.

**Juntar com a outra sessão**: `RunCompiler`, `RunLevel`, `NodeTypes` e `ConformanceCases` são os que ela também muda. Em `NodeTypes`, o número da versão do catálogo pode precisar subir de novo.

## Achados fora do escopo

1. **`G/RunRules.java:128`**: a expressão de saída de uma chamada (`leaveChild`) é calculada com `new Scope(offered, Map.of())`, e por isso não lê `entrada.<dado>`, embora as entradas da etapa estejam ali, duas linhas abaixo. No subprocesso desenhado no bloco ela lê. A correção é passar as entradas ao `Scope`; não foi feita porque muda o que versões publicadas fazem.
2. **Simular sozinho um processo que lê `entrada.<dado>`** não tem como informar exemplos dessas entradas (decisão 34).
3. **Comentários da base acima de 6 linhas**, apontados pela checagem de higiene e não alterados: `G/RunActions.java:208`, `G/RunEffect.java:225` e o javadoc da classe `C/Simulation.java`.
