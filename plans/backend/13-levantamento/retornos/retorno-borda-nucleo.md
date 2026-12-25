# Eventos de borda (issues #189, #192, #193 e #190), núcleo e API do `process`: retorno

Situação: FINAL

Base: `346d2781`. Nada foi compilado, formatado nem testado: o pedido deixa a validação com quem orquestra. Cada API usada foi conferida lendo a declaração dela.

Siglas dos caminhos: `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`; `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`; `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters`; `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`. "Desenho" é o `plans/backend/13-partes/02-eventos-de-borda.md`, e E01 a E28 são as escolhas da seção 3 dele.

## Para conferir antes do painel, da execução e do PR

1. **Contradição entre o desenho e a parte 1, que não resolvi**: a E15 diz que a pessoa também registra a borda "com erro e escalação". A parte 1 decidiu o contrário, e está no ar: "A borda com definição não se aciona à mão (`thrown-only`)" (`docs/adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:43`). O pedido manda seguir a E15 recomendada, e ela contraria um ADR aceito, que não posso alterar daqui: mantive a parte 1 e trago a decisão.
   - **O que a pessoa aciona hoje, na semântica 5**: só a borda sem definição nenhuma, do formato antigo, com `exceptionTrigger: "error"`. Toda definição nova é recusada: `thrown-only` para erro, escalação, sinal e mensagem (`RunStep.Boundary.thrownOnly()`), `by-clock-only` para o tempo.
   - **Consequência**: se o editor parar de gravar `exceptionTrigger`, nenhum desenho novo tem borda que a pessoa acione, e a lista de "registrar exceção" da tarefa (4.10 do desenho) fica vazia. Até a decisão, o editor precisa continuar gravando `exceptionTrigger: "error"`, sem definição, na borda que a pessoa registra.
   - **O que muda se a E15 valer**: a recusa de `G/RunBoundaries.java:27`, que só roda na semântica 5, e o filtro de `G/RunOpenSteps.java` (`raisable`), que precisa olhar a semântica, passam a deixar erro e escalação para a pessoa e a manter sinal e mensagem só pelo gatilho. A semântica 4 fica como está. Falta o desenho dizer o que as saídas de dados da borda recebem quando a pessoa a aciona, porque nenhum erro foi lançado. Muda também a linha 43 do ADR 0057.
   - **Recomendação**: seguir a E15 na semântica 5, num acréscimo pequeno a este núcleo, antes de o painel começar.
2. **Núcleo e execução entram na `main` juntos**: com `Semantics.CURRENT` = 5, a borda de tempo de uma versão nova não dispara enquanto o workflow não armar o relógio, e a pessoa não a aciona mais (seção "Semântica 5").
3. **E22 espera o mantenedor**: o desenho a marca com "Precisa da resposta do mantenedor". Segui a recomendada: concluir a atividade não espera o caminho da borda, e depois de concluída ela não aceita disparo novo. É o comportamento que o interpretador já tinha.
4. **Pontos abertos do desenho (4.11)**: se o fato `run.boundary-triggered.v1` convive com os fatos de captura da parte 1, e o que a execução registra quando a expressão do tempo falha. No núcleo, a falha sai como `NodeProblem` `timer-not-evaluated`, e `BoundaryTriggered` só sai para o tempo.
5. **Rótulo do nó**: `NodeKind.EXCEPTION` passou de "Evento de exceção" para "Evento de borda" (`G/NodeKind.java:28`, tabela 4.2 do desenho e E26). Aparece no nome da borda sem título (mensagens, trilha e efeitos), na comparação de revisões (`C/NodeChange.java:29`) e no texto do fluxo de mensagem (`C/MessageFlowRules.java:180`). Não entra no hash. Nenhum teste Java citava o rótulo antigo; o painel e o e2e citam (seção "O que a tela precisa fazer").
6. **Conflitos prováveis com a outra sessão**: `NodeTypes.VERSION` (10 aqui, 9 lá), `Semantics.CURRENT` com o javadoc dele, e o método privado `NodeTypes.activity`, que perdeu o parâmetro booleano, porque toda atividade aceita borda.
7. **Desvio do pedido, para constar**: na primeira etapa, `G/EventDefinition.java`, `G/Declarations.java` e a seção "Contratos" deste arquivo foram escritos por script de shell, e não por edição direta, como o pedido manda. Nenhuma trava recusou nada, e o resultado foi relido. Dali em diante, só edição direta.

## O que já existia no código, requisito a requisito

As linhas são as da base. "Pronto" é o que a parte 1 já tinha feito e que não refiz.

### B1, #189 (27 requisitos)

| Requisito                                                                              | Já existia na base                                                                                                                                                                                                            | O que faltava no núcleo                                                                |
| -------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| 01:01-603, eventos não interruptivos                                                   | Escalação, sinal e mensagem nos dois modos (`G/RunCompiler.java:196`, `G/RunEscalations.java:113`, `G/RunSignalEvents.java:163`, `G/RunMessageEvents.java:135`); erro não interruptivo recusado (`C/EventRules.java:158-187`) | O modo não interruptivo do tempo (o relógio nunca disparava) e as atividades sem borda |
| 01:01-641, Exception Flow                                                              | O caminho sai para o nível de fora (`G/RunActions.java:264`, `G/RunErrors.java:147`) com erro, escalação, sinal, mensagem e o acionamento da pessoa                                                                           | O tempo e as demais atividades                                                         |
| 01:01-642, ocorrência durante a atividade                                              | Pronto para erro, escalação, sinal e mensagem (`G/RunHandlers.java`, `G/RunListening.java:21`)                                                                                                                                | O tempo e as demais atividades                                                         |
| 07:07-016, `Activity.boundaryEventRefs`                                                | Vínculo por `parentId` (`G/RunCompiler.java:183`), aceito em tarefa humana, aprovação, tarefa automatizada e subprocesso (`G/NodeTypes.java:188`, `:329`, `:364`)                                                             | Tarefa simples, envio, recebimento e "para cada" (`C/NodeRules.java:137` recusava)     |
| 10:10-145, subprocesso interrompido antes do fim                                       | Erro, sinal e mensagem interrompem o subprocesso e a etapa que roda como filha (`G/RunFlow.java:185`)                                                                                                                         | O acionamento por tempo e pela pessoa recusava a filha (`G/RunActions.java:220`)       |
| 10:10-190, posição na borda                                                            | Só do painel: a posição do nó já é do documento                                                                                                                                                                               | Nada no núcleo                                                                         |
| 10:10-193, 10:10-266, 10:10-269, 10:10-324, 11:11-063, 11:11-102, 11:11-104, 11:11-105 | Pronto na base antiga                                                                                                                                                                                                         | Nada                                                                                   |
| 10:10-265, `attachedTo`                                                                | Vínculo gravado e compilado                                                                                                                                                                                                   | Demais atividades                                                                      |
| 10:10-267, concorrência sem interromper                                                | Pronto para escalação, sinal e mensagem                                                                                                                                                                                       | Tempo                                                                                  |
| 10:10-279, quantidade por atividade                                                    | Várias bordas por atividade (`G/RunCompiler.java:183`)                                                                                                                                                                        | Demais atividades; duas bordas que interrompem na mesma declaração                     |
| 10:10-322, consumo e cancelamento                                                      | `G/RunFlow.java:185` tira a etapa, o que está dentro e a coleção                                                                                                                                                              | Tempo e pessoa no "para cada" e na filha                                               |
| 10:10-323, sem cancelar                                                                | Erro não interruptivo recusado quando há definição                                                                                                                                                                            | Tempo                                                                                  |
| 11:11-100, tratamento                                                                  | Consumo, cancelamento e caminho a mais por erro, escalação, sinal e mensagem                                                                                                                                                  | Tempo                                                                                  |
| 11:11-101, tipos permitidos                                                            | `non-interrupting-error-boundary` (`C/EventRules.java:158-187`)                                                                                                                                                               | Nada além do tempo, que aceita os dois modos                                           |
| 11:11-103, interruptivo                                                                | Pronto para erro, escalação, sinal e mensagem                                                                                                                                                                                 | Tempo, filha e "para cada"                                                             |
| 11:11-106, não interruptivo                                                            | Pronto para escalação, sinal e mensagem, com repetição                                                                                                                                                                        | Tempo                                                                                  |
| 11:11-107 e 11:11-124, junção com o fluxo principal                                    | Nada                                                                                                                                                                                                                          | O aviso da publicação                                                                  |
| 11:11-109, contexto do tratamento                                                      | O caminho da borda corre no nível de fora (`G/RunFlow.java:282`)                                                                                                                                                              | Caso de conformidade                                                                   |
| 11:11-112, declarações diferentes                                                      | Captura por declaração (`G/RunHandlers.java:61`)                                                                                                                                                                              | A recusa da mesma declaração repetida                                                  |

### B4, #192 (31 requisitos)

| Requisito                                        | Já existia na base                                                                                                                      | O que faltava no núcleo                                               |
| ------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- |
| 01:01-219 a 223, 405 a 409, 586, 02:02-144       | Borda de erro com `errorRef`, disparada pelo erro lançado (`G/RunCompiler.java:233`, `G/RunErrors.java:147`)                            | Demais atividades                                                     |
| 02:02-145 e 02:02-146, com e sem código          | `G/RunHandlers.java:61` procura o código e depois a genérica                                                                            | Casos de conformidade próprios da borda                               |
| 01:01-410 e 411, dados do erro                   | Saída de dados da borda (`G/RunCompiler.java:357`, `G/RunPayloads.java:61`, `G/NodeTypes.java:318`)                                     | Nada                                                                  |
| 01:01-228 a 233, 02:02-155, 10:10-238, 10:10-272 | Borda de escalação nos dois modos (`G/RunCompiler.java:260`, `G/RunEscalations.java:113`)                                               | Demais atividades                                                     |
| 02:02-156 e 02:02-157, com e sem código          | `G/RunEscalations.java:97`                                                                                                              | Casos de conformidade próprios da borda                               |
| 10:10-239, padrão de interrupção da escalação    | Os dois modos existem; o campo ausente é lido como "interrompe" (`G/RunCompiler.java:196`), que é o padrão do atributo na especificação | O painel grava o valor "não interrompe" ao criar a borda de escalação |
| 10:10-242, erro só na borda                      | Pronto na base antiga                                                                                                                   | Nada                                                                  |
| 10:10-244 e 10:10-273, erro sempre interrompe    | `C/EventRules.java:158-187` recusa a borda de erro que não interrompe                                                                   | Caso de conformidade                                                  |

### B5, #193 (27 requisitos)

| Requisito                               | Já existia na base                                                                                                                                                          | O que faltava no núcleo |
| --------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------- |
| 01:01-193 a 203, 10:10-231, 10:10-270   | Borda de mensagem nos dois modos (`G/RunMessageEvents.java:123`, `:135`), com a espera aberta e fechada com a atividade (`G/RunMessageWaits.java:21`, `G/RunFlow.java:337`) | Demais atividades       |
| 01:01-250 a 260, 10:10-254, 10:10-277   | Borda de sinal nos dois modos (`G/RunSignalEvents.java:91`, `:163`), com a inscrição aberta e fechada com a atividade (`G/RunSubscriptions.java:18`, `G/RunFlow.java:317`)  | Demais atividades       |
| 10:10-255, diferença entre sinal e erro | O sinal chega a todos os interessados; o erro sobe até a primeira captura                                                                                                   | Caso de conformidade    |

### B2, #190 (13 requisitos)

| Requisito                                | Já existia na base                                                                                                                                                   | O que faltava no núcleo                                                    |
| ---------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| 01:01-209, 210, 214, 215                 | `id` e nome do nó                                                                                                                                                    | Nada                                                                       |
| 01:01-208, 211, 213, 216, 217, 10:10-271 | A borda guarda o prazo e a pessoa podia acioná-la (`G/RunActions.java:215`); `DeadlineReached` com a borda existia (`G/RunSignals.java:35`), mas nada armava o prazo | Armar, levar, vencer e desarmar                                            |
| 01:01-212, 218, `timerEventDefinition`   | Só `timeout` com quantidade e unidade (`G/Duration.java`); não havia definição de evento de tempo (`G/EventDefinition.java:22`)                                      | A definição, com `timeDate`, `timeDuration`, literal ISO 8601 ou expressão |
| 07:07-220, fase de conclusão             | Concluída a etapa, a ficha sai e a borda não é mais achada (`G/RunListening.java:21`)                                                                                | O mesmo para o tempo, com a borda desarmada                                |

## Decisões

As escolhas E01 a E28 do desenho que cabem nestas quatro fatias foram seguidas pela recomendada (a A de cada uma), com uma exceção: a E15, seguida só para o tempo, o sinal e a mensagem (decisão 1). Aqui estão essa e as que o desenho não fechava.

| #   | Questão                                                                                   | Opções                                                                                                   | Escolhida | Por quê e fonte                                                                                                                                                                                                                                        |
| --- | ----------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1   | O que a pessoa aciona, com E15 e ADR 0057 em contradição                                  | (a) seguir a E15 na semântica 5; (b) manter a parte 1 e relatar                                          | (b)       | O ADR 0057:43 está em vigor, é posterior ao desenho e fica fora do que este pacote escreve; e o desenho não diz que dados a borda recebe da pessoa. A (a) não mexe na semântica 4 e é a recomendação levada ao mantenedor, no item 1 da seção anterior |
| 2   | Um método de `Semantics` para tudo, ou um por comportamento                               | (a) um só; (b) `boundaryTimersFire()` e `boundaryEndsWholeActivity()`                                    | (b)       | O pedido manda um método por comportamento novo; os dois mudam coisas diferentes                                                                                                                                                                       |
| 3   | `timeCycle` antes da #191                                                                 | (a) recusar na leitura; (b) ler e gravar, e recusar na publicação                                        | (b)       | Quem desenha não perde o campo, e a #191 só tira a regra `timer-cycle-unsupported` (`C/TimerRules.java:40`)                                                                                                                                            |
| 4   | Expressão de tempo que falha ao armar (ponto aberto 2 do desenho)                         | (a) falhar a etapa; (b) não armar, seguir e deixar o motivo na trilha                                    | (b)       | É o que as entradas que faltam já fazem ([ADR 0019](../../../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)): `NodeProblem`, e a atividade segue (`G/RunClocks.java:120`)                                                                 |
| 5   | Quando sai `BoundaryTriggered`                                                            | (a) em toda captura de borda; (b) só no tempo                                                            | (b)       | Erro, escalação, sinal e mensagem já têm `*Caught`; repetir daria dois fatos do mesmo disparo. O campo `trigger` deixa a (a) possível (ponto aberto 1 do desenho)                                                                                      |
| 6   | Efeito de desarme                                                                         | (a) `BoundaryTimerDisarmed`; (b) sem efeito, com `RunState.boundaryTimers()` como fonte                  | (b)       | A atividade sai por muitos caminhos, e a lista os cobre todos com uma regra só no workflow                                                                                                                                                             |
| 7   | Quantos relógios no "para cada"                                                           | (a) um por item; (b) um por ativação do bloco, levado de ficha em ficha                                  | (b)       | E18: a borda vale para o conjunto. Mesmo critério das inscrições de sinal (`G/RunSubscriptions.java`)                                                                                                                                                  |
| 8   | De onde sai o instante                                                                    | (a) o núcleo recebe a hora; (b) o núcleo entrega o tempo em ISO 8601, e quem executa calcula com `dueAt` | (b)       | O interpretador é puro e sem relógio (`packages/process-graph/README.md:7`)                                                                                                                                                                            |
| 9   | Formato antigo `timeout` na semântica 5                                                   | (a) não dispara; (b) convertido em ISO 8601 ao armar                                                     | (b)       | E26: o formato antigo continua lido; versão nova com desenho antigo se comporta como o desenho novo                                                                                                                                                    |
| 10  | Borda com o formato antigo, sem definição, nas regras novas                               | (a) recusar; (b) `exceptionTrigger` preenchido passa e fica fora da recusa de repetição                  | (b)       | E26, e o painel atual grava `exceptionTrigger: 'error'`: a (a) bloquearia a publicação de todo desenho até a tela mudar                                                                                                                                |
| 11  | `interrupting` ausente na borda de escalação (10:10-239)                                  | (a) ler como "não interrompe"; (b) ler como "interrompe", e o painel grava `false`                       | (b)       | O XSD tem `cancelActivity` com padrão `true` para toda borda; a leitura por tipo mudaria versões publicadas                                                                                                                                            |
| 12  | Duas definições de tempo na mesma borda                                                   | (a) vale a que vencer antes; (b) recusar na publicação, e o interpretador usa a primeira                 | (b)       | Uma borda com vários gatilhos é das fatias da milestone 32; `repeated-timer-definition`                                                                                                                                                                |
| 13  | Borda com tempo e outra definição                                                         | (a) recusar; (b) qualquer uma dispara                                                                    | (b)       | Já é o comportamento de erro com mensagem ou sinal na mesma borda                                                                                                                                                                                      |
| 14  | `timer-not-iso`                                                                           | (a) só conferir o texto literal; (b) calcular também a expressão que não lê dado nenhum                  | (b)       | `2026-12-25`, sem horário, é uma conta válida na linguagem das expressões e passaria como expressão (`C/BoundaryTimeRules.java:88`)                                                                                                                    |
| 15  | O que a expressão do tempo pode ler                                                       | (a) tudo o que o nível oferece; (b) só o que veio antes da atividade                                     | (b)       | O relógio arma no começo da atividade. Ler a própria atividade dá aviso, na gravidade que as demais regras de dados já usam                                                                                                                            |
| 16  | Onde o caminho não interruptivo "volta ao fluxo" (E23)                                    | (a) só numa junção; (b) em qualquer nó alcançado pelos dois, inclusive o Fim comum                       | (b)       | O que está depois do encontro executa de novo nos dois casos; o texto do aviso manda terminar num Fim próprio, que é o que 10.4.6 recomenda                                                                                                            |
| 17  | Ordem das recusas em `G/RunBoundaries.java`                                               | (a) conferir a borda antes da ficha; (b) a ficha antes da borda                                          | (b)       | Achado ao escrever os testes: na ficha parada numa junção, a resposta certa é `not-actionable`, como já era em `RunActions.raise`                                                                                                                      |
| 18  | Records que ganharam campo (`RunState`, `RunStep.Boundary`, `RunOpenStep`, `ResumeEntry`) | (a) mudar o construtor; (b) o campo no fim e o construtor anterior mantido                               | (b)       | O pedido exige mudança aditiva para `run` e `run-persistence`                                                                                                                                                                                          |
| 19  | Rótulo do nó                                                                              | (a) deixar para o painel; (b) trocar em `NodeKind`                                                       | (b)       | A tabela 4.2 do desenho manda; o rótulo é do catálogo, no núcleo                                                                                                                                                                                       |
| 20  | Testes que cobriam o comportamento antigo                                                 | (a) reescrever para a semântica 5; (b) fixá-los na 4 e criar o par na 5                                  | (b)       | Provam que a versão publicada antes não mudou (lista na seção "Testes")                                                                                                                                                                                |

`RunCollections`: nenhum método mudou. `RunCollection` ganhou `unfinished()` (`G/RunCollection.java:46`), que conta os itens sem resposta.

## Os 98 requisitos

"Pronto" é o que a base já fazia nas quatro atividades com borda; em todos esses, esta camada acrescentou as outras quatro (`task`, `send-message`, `receive-task` e `for-each`).

### B1, #189 (27)

| Requisito                                                        | Nesta camada                                                                                                                                          | Fica para                                                                                      |
| ---------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| 01:01-603, 10:10-267, 11:11-106                                  | O modo não interruptivo do tempo e da borda da pessoa em toda atividade (`G/RunBoundaries.java:106`)                                                  | Execução: fato, etapa a mais. Painel: contorno tracejado                                       |
| 01:01-641, 01:01-642, 11:11-100                                  | O tempo entre os disparos, consumido uma vez (`G/RunClocks.java:51`)                                                                                  | Execução: armar e vencer                                                                       |
| 07:07-016, 10:10-265                                             | `acceptsExceptions` pela categoria (`G/NodeTypes.java:346`); `detached-exception` com o texto novo (`C/NodeRules.java:148`)                           | Painel: soltar a borda em toda atividade                                                       |
| 10:10-145, 10:10-322, 11:11-103                                  | Interromper tira a ficha, o que está dentro, os itens e a coleção do "para cada" (E18) e a etapa que espera a filha (E16) (`G/RunBoundaries.java:96`) | Execução: cancelar as atividades em curso, encerrar a filha pela política e retirar as tarefas |
| 10:10-190                                                        | Nada: a posição do nó já é do documento, e a saída em qualquer direção não pede campo novo no grafo                                                   | Painel, inteiro                                                                                |
| 10:10-193, 10:10-266, 10:10-324, 11:11-102, 11:11-104, 11:11-105 | Prontos                                                                                                                                               | Nada                                                                                           |
| 10:10-269, 11:11-063                                             | `boundary-without-definition` (`C/BoundaryRules.java:49`): sem definição, a borda só vale no formato antigo                                           | Painel: gravar a definição ao criar a borda                                                    |
| 10:10-279, 11:11-112                                             | Várias bordas por atividade; `repeated-boundary-declaration` quando uma das duas interrompe (E24)                                                     | Painel: mostrar o código                                                                       |
| 10:10-323, 11:11-101                                             | Erro só interrompe (pronto); tempo nos dois modos                                                                                                     | Painel: travar "interrompe" no erro                                                            |
| 11:11-107, 11:11-124                                             | Aviso `boundary-path-rejoins` (E23, `C/BoundaryPathRule.java:28`)                                                                                     | Painel: mostrar o aviso                                                                        |
| 11:11-109                                                        | Caso de conformidade: o caminho da borda não vê os dados de dentro do subprocesso                                                                     | Nada                                                                                           |

### B4, #192 (31)

| Requisito                                              | Nesta camada                                                                          | Fica para                                   |
| ------------------------------------------------------ | ------------------------------------------------------------------------------------- | ------------------------------------------- |
| 01:01-219 a 223, 01:01-405 a 409, 01:01-586, 02:02-144 | Prontos, agora também no "para cada" e no envio que executam atividade                | Painel: criar a borda nas outras atividades |
| 02:02-145, 02:02-146                                   | Prontos; caso de conformidade de cada um                                              | Nada                                        |
| 01:01-410, 01:01-411                                   | Prontos: a carga do erro na saída de dados da borda                                   | Nada                                        |
| 01:01-228 a 233, 02:02-155, 10:10-238, 10:10-272       | Prontos nos dois modos                                                                | Painel: criar a borda nas outras atividades |
| 02:02-156, 02:02-157                                   | Prontos; caso de conformidade de cada um                                              | Nada                                        |
| 10:10-239                                              | Os dois modos executam; o padrão "não interrompe" é de quem cria a borda (decisão 11) | Painel: gravar `interrupting: false`        |
| 10:10-242, 10:10-244, 10:10-273                        | Prontos; caso de conformidade para a 244                                              | Nada                                        |

**Limite que já existia**: `RunEvent.ActivityFailed` só é aceito na tarefa automatizada, no envio e no "para cada" (`RunStep.isActivity`). Na tarefa de pessoa e na de recebimento, a borda de erro é aceita e gravada, mas nada lança um erro de dentro delas; ela só dispara no formato antigo, pela pessoa.

### B5, #193 (27)

| Requisito                             | Nesta camada                                                                                                                                                 | Fica para                                                                                 |
| ------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------- |
| 01:01-193 a 203, 10:10-231, 10:10-270 | A espera da mensagem abre e fecha com a atividade em todas elas; sem interromper, repete a cada mensagem. Prova por atividade no `InterpreterBoundariesTest` | Execução: nada novo, a espera já é projetada. Painel: criar a borda nas outras atividades |
| 01:01-250 a 260, 10:10-254, 10:10-277 | O mesmo para o sinal                                                                                                                                         | O mesmo                                                                                   |
| 10:10-255                             | Caso de conformidade: o sinal interrompe toda atividade que o escuta e não é um erro                                                                         | Nada                                                                                      |

**Limite que já existia**: o envio que refere uma mensagem declarada não para a ficha (`MessageTasks.publishes`), e a borda dele não tem o que escutar. Ela vale no envio que executa uma atividade do catálogo ou espera uma pessoa.

### B2, #190 (13)

| Requisito                                | Nesta camada                                                                                                       | Fica para                                                                               |
| ---------------------------------------- | ------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------- |
| 01:01-209, 210, 214, 215                 | Prontos                                                                                                            | Nada                                                                                    |
| 01:01-208, 211, 213, 216, 217, 10:10-271 | Armar no começo, levar à ficha seguinte, vencer e desarmar (`G/RunClocks.java`, `G/RunBoundaries.java:44`)         | Execução: o temporizador do Temporal, o fato, a medida. Painel: a visão da borda armada |
| 01:01-212, 218                           | `EventDefinition.TimerDefinition` (`G/EventDefinition.java:159`), com leitura, escrita, forma canônica e validação | Painel: editar data ou duração, literal ou expressão                                    |
| 07:07-220                                | Concluída a atividade, o relógio sai da lista e o vencimento é recusado (E22)                                      | Execução: o vencimento tardio, com a linha `INFO`                                       |

## Contratos para a execução e para o painel

### Semântica 5: o que muda e o que fica igual

| Método de `G/Semantics.java`  | Na 5                                                                                                                    | Da 1 à 4                                                                   |
| ----------------------------- | ----------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| `boundaryTimersFire()`        | O relógio da borda arma quando a atividade começa e o vencimento é da borda; a pessoa não aciona a borda de tempo       | A borda de tempo só dispara por fora: pela pessoa ou por `DeadlineReached` |
| `boundaryEndsWholeActivity()` | A borda acionada pela pessoa ou pelo relógio tira a atividade inteira: todos os itens do "para cada" e a execução filha | Tira só a ficha do item, e é recusada na etapa que espera a filha          |

**Risco que decide a ordem dos pacotes**: com `Semantics.CURRENT` = 5, `RunOpenStep.exceptions()` deixa de trazer as bordas de tempo, e `DeadlineReached` sem borda responde `NO_DEADLINE` em vez de disparar a exceção que vence primeiro. Sem a parte da execução no mesmo pacote, a borda de tempo de uma versão publicada com a semântica 5 não dispara e a pessoa não a aciona. Núcleo e execução entram na `main` juntos.

### O que a pessoa aciona, por tipo de borda

| Borda                                                      | Semânticas 1 a 3                                              | Semântica 4          | Semântica 5            |
| ---------------------------------------------------------- | ------------------------------------------------------------- | -------------------- | ---------------------- |
| Formato antigo, `exceptionTrigger: "error"`, sem definição | Aceita                                                        | Aceita               | Aceita                 |
| Formato antigo, `exceptionTrigger: "timeout"`              | Aceita                                                        | Aceita               | Recusa `by-clock-only` |
| Definição de erro, escalação, sinal ou mensagem            | Aceita (a semântica não captura)                              | Recusa `thrown-only` | Recusa `thrown-only`   |
| Definição de tempo                                         | Aceita (a definição não existia, e a semântica não a compila) | Igual                | Recusa `by-clock-only` |

### Efeitos novos (`RunEffect.BoundaryEffect`, `G/RunEffect.java`)

| Efeito                                                                                                                       | Quando                                                                               | O que o workflow faz                                                                                              |
| ---------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------- |
| `BoundaryTimerArmed(step, token, exception, exceptionName, timer)`                                                           | A atividade começou, no mesmo passo do `StepOpened`                                  | Calcula `timer.dueAt(agora)` uma vez e guarda o vencimento por (ficha, borda), ao lado do `dispatched`            |
| `BoundaryTimerCarried(step, token, exception, previousToken)`                                                                | A mesma ativação trocou de ficha: a etapa reaberta ou o item seguinte do "para cada" | Troca a ficha da chave, sem mudar o vencimento                                                                    |
| `BoundaryTriggered(step, token, name, exception, exceptionName, trigger, interrupting, cancelledActivities, cancelledItems)` | O vencimento foi aceito; hoje só com `trigger` = `TIMER`                             | Projeta o fato, cancela as atividades de `cancelledActivities` e retira as etapas e a filha quando `interrupting` |

Não há efeito de desarme. A lista do que está armado é `RunState.boundaryTimers()` (`G/RunState.java`): depois de cada passo aceito, o relógio que não está nela sai do mapa do workflow. Isso cobre a atividade concluída, a interrompida, a que falhou e a execução encerrada.

`RunTimer` (`G/RunTimer.java`) traz `timeDate` ou `timeDuration` em ISO 8601, com a expressão já calculada; `dueAt(Instant)` dá o vencimento. Data que já passou dá um instante no passado, que `awaitWork` já trata como vencido (E11).

### Acontecimento

O vencimento volta como `RunEvent.DeadlineReached(step, token, exception)`, que já existia; na semântica 5, com `exception` preenchido. As respostas que não são `Accepted`:

| Recusa (`G/RunRefusal.java`) | Código            | Motivo                                                                                                     |
| ---------------------------- | ----------------- | ---------------------------------------------------------------------------------------------------------- |
| `CLOCK_ONLY` (nova)          | `by-clock-only`   | "Este evento de borda dispara sozinho, quando o tempo dele vence." (a pessoa tentou acionar)               |
| `TIMER_NOT_ARMED` (nova)     | `timer-not-armed` | "O relógio deste evento de borda não está armado nesta ativação." (já venceu ou o tempo não foi calculado) |
| `NOT_BY_TIME`                | já existia        | O vencimento veio para uma borda sem relógio                                                               |
| `THROWN_ONLY`                | `thrown-only`     | A borda é de erro, escalação, sinal ou mensagem                                                            |
| `UNKNOWN_EVENT`              | já existia        | A borda não é da etapa                                                                                     |
| `NOT_ACTIONABLE`             | já existia        | A ficha espera numa junção ou falhou                                                                       |
| `UNKNOWN_TOKEN`              | já existia        | A ativação já saiu: vencimento tardio                                                                      |
| `NO_DEADLINE`                | já existia        | `DeadlineReached` sem borda numa etapa sem prazo próprio                                                   |

A ordem da conferência na semântica 5 (`G/RunBoundaries.java:17-71`): a ficha (`UNKNOWN_TOKEN`, depois `NOT_ACTIONABLE`), a borda (`UNKNOWN_EVENT`) e só então o motivo próprio, que é `CLOCK_ONLY` ou `THROWN_ONLY` para a pessoa e `NOT_BY_TIME` ou `TIMER_NOT_ARMED` para o vencimento.

Aviso novo na trilha: `RunEffect.NodeProblem` com o código `timer-not-evaluated` e o texto "Tempo da borda "X" não calculado.", seguido do motivo. A borda não arma e a atividade segue.

### O que o workflow (`run-worker`) precisa fazer

Nenhum `switch` de `apps/backend/run` nem de `packages/run-persistence` é exaustivo sobre `RunEffect` nem sobre `EventDefinition`, então os dois projetos seguem compilando. Os que precisam ganhar caso, todos com `default` hoje:

| Lugar                                                                                                                                                       | O que falta                                                                                                                                  |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1961` (`viewsOf`, `default -> List.of()`) | `BoundaryTriggered`: a visão e o fato da borda disparada                                                                                     |
| `InterpreterWorkflow.java:2641` (`interrupts`, `default -> false`)                                                                                          | `BoundaryTriggered triggered -> triggered.interrupting()`; sem ele, a etapa retirada pela borda sai com `PATH_ENDED` em vez de `INTERRUPTED` |
| `InterpreterWorkflow.java:920-951` (`awaitWork` e `nearestDue`)                                                                                             | Somar os vencimentos das bordas ao mais próximo; `:734` devolve hoje `DeadlineReached(..., null)`, e o da borda leva o id dela               |
| `Incidents`, quando a borda interrompe a etapa com incidente aberto                                                                                         | Encerrar o incidente                                                                                                                         |
| `EffectTranslation.java:91` e, em `run/core`, `ProcessRun.java:372`                                                                                         | Só se a visão ou o efeito novo for criado: os dois são `switch` sobre tipos do próprio `run`                                                 |

Nos demais projetos, os `switch` exaustivos já foram completados aqui: `G/Declarations.java`, `D/DeclarationReader.java`, `D/DeclarationWriter.java`, `C/EventRules.java`, `C/DeclarationRules.java`, `C/CanonicalDeclarations.java` e `A/in/rest/SimulationEffectResponse.java`.

Regras que a execução herda do núcleo:

1. **Atividade em curso**: `cancelledActivities` são as fichas cuja atividade precisa do pedido de cancelamento. O efeito externo pode ter acontecido, e é isso que o aviso da execução registra (E17).
2. **Execução filha**: a borda que interrompe tira a ficha da etapa mãe; a filha segue o `cancelPropagation` pelo caminho que já existe para a captura de sinal e de mensagem.
3. **"Para cada"**: há um relógio por ativação do bloco, e não por item. Ele fica na ficha do item aberto mais antigo e troca de ficha com `BoundaryTimerCarried`.
4. **Pausa**: o núcleo não conhece a pausa. O relógio continua correndo e o que ele abre fica no portão (E09).
5. **Incidente que reabre a etapa**: a ficha nova traz `BoundaryTimerCarried`, e o vencimento é o mesmo (E09). A borda que já disparou nessa ativação não arma de novo.
6. **Reatribuição da tarefa**: não passa pelo núcleo e não mexe no relógio.
7. **Migração**: `ResumeEntry.boundaryDues` (`G/ResumeEntry.java`) leva um `BoundaryDue(exception, dueAt)` por borda da etapa de destino. Com o instante, o relógio arma nele; com `dueAt` nulo, a borda já disparou e não arma; ausente, arma do começo. A entrada gravada antes do campo lê `null` como lista vazia. Quem preenche é `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunMigrationAnalyzer.java:264` (`entryFor`), e falta gravar na ativação o vencimento de cada borda.
8. **Etapa aberta**: `RunOpenStep.boundaryTimers()` traz a borda, o nome, se interrompe e o tempo, para a visão da etapa na execução e na tarefa.

### JSON do documento

A borda continua sendo o nó `exception` com `parentId`:

```json
{
  "id": "b1",
  "type": "exception",
  "parentId": "analise",
  "data": {
    "label": "Prazo da análise",
    "interrupting": false,
    "eventDefinitions": [
      { "id": "def-1", "type": "timer", "timeDuration": "P2D" }
    ]
  }
}
```

- `timeDate`: ISO 8601 com horário (`2026-12-25T10:00`, `2026-12-25T10:00:00-03:00`); sem o fuso, vale UTC.
- `timeDuration`: ISO 8601 (`PT30M`, `P1DT2H`, `P2W`, `P1M`); meses e anos no calendário em UTC.
- `timeCycle`: o documento lê e grava; a publicação recusa com `timer-cycle-unsupported` até a #191.
- Nos três campos, o texto que não é ISO 8601 é expressão, calculada quando a atividade começa, com os dados do que veio antes da atividade.
- `interrupting` ausente é lido como "interrompe", que é o valor padrão de `cancelActivity` na especificação.

### Catálogo de nós, versão 10

- `acceptsExceptions` verdadeiro em todas as atividades: `task`, `human-task`, `approval`, `automated-task`, `send-message`, `receive-task`, `for-each` e `subprocess`.
- `eventDefinitionTypes` de `exception`: `error`, `escalation`, `signal`, `message` e `timer`.
- Na resposta de `GET /node-types`, só muda a lista de tipos do `exception`: a versão, o rótulo e o `acceptsExceptions` não saem nela (`A/in/rest/NodeTypesResponse.java`). A tela não descobre por essa rota quais atividades aceitam borda: hoje a regra está escrita no painel.
- Com duas definições ou mais, e alguma com dados, a regra que já existia (`missing-event-output`) exige uma saída de dados também para a definição de tempo, que não leva dado nenhum. Não mudei: é o caso de vários gatilhos, da milestone 32.

### Códigos novos da validação

O texto chega com o nome do nó na frente ("Prazo da análise: …").

| Código                          | Gravidade                        | Campo              | Texto                                                                                                                                                                   |
| ------------------------------- | -------------------------------- | ------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `boundary-without-definition`   | Erro                             | `eventDefinitions` | escolha o evento que a borda da atividade captura                                                                                                                       |
| `repeated-boundary-declaration` | Erro                             | `eventDefinitions` | o evento de borda "X" já captura a mesma declaração de erro (escalação, sinal, mensagem) nesta atividade, e um dos dois a interrompe; deixe só um                       |
| `boundary-path-rejoins`         | Aviso                            | `interrupting`     | o caminho deste evento volta ao fluxo principal em "X" sem interromper a atividade, e o que vem depois pode executar mais de uma vez; termine o caminho num Fim próprio |
| `timer-without-time`            | Erro                             | `eventDefinitions` | indique a data ou a duração do evento de tempo                                                                                                                          |
| `timer-with-many-times`         | Erro                             | `eventDefinitions` | o evento de tempo aceita só um entre a data, a duração e a repetição                                                                                                    |
| `timer-cycle-unsupported`       | Erro                             | `eventDefinitions` | a repetição do evento de tempo ainda não é executada; use a data ou a duração                                                                                           |
| `repeated-timer-definition`     | Erro                             | `eventDefinitions` | uma borda tem um só tempo; use outro evento de borda para o segundo                                                                                                     |
| `timer-not-iso`                 | Erro                             | `eventDefinitions` | a data precisa estar em ISO 8601, como 2026-12-25T10:00 (ou: a duração precisa estar em ISO 8601, como PT30M ou P2D)                                                    |
| `timer-expression`              | Erro ou aviso, conforme o achado | `eventDefinitions` | a data (ou a duração) não está em ISO 8601 e é lida como expressão: e o problema da expressão                                                                           |

Código que já existia, com texto novo: `detached-exception`, "X precisa estar preso a uma atividade: tarefa, aprovação, envio, recebimento, subprocesso ou para cada."

### Simulação (`POST /v1/workspaces/{workspaceId}/processes/{processId}/simulations`)

- Variantes novas da trilha: `boundary-timer-armed`, `boundary-timer-carried` e `boundary-triggered`.
- Campo novo da etapa aberta: `boundaryTimers`, com `id`, `name`, `interrupting`, `timeDate` e `timeDuration`.
- A borda de tempo saiu de `exceptions`. Para fazê-la vencer, a resposta é a que já existia: `{ "type": "deadline", "step": "...", "token": "...", "exception": "b1" }`.
- Nenhuma rota nova.

### O que a tela precisa fazer

1. Trocar o rótulo do nó por "Evento de borda", que o catálogo do núcleo já usa (`G/NodeKind.java:28`), inclusive nos testes que citam "Evento de exceção". Gravar a definição nova no lugar de `timeout` (E26). **Não tirar ainda o `exceptionTrigger: 'error'`** da borda que a pessoa registra: `block-factory.ts:103` o grava hoje, é ele que faz a borda sem definição passar na validação, e é a única que a pessoa aciona na semântica 5. Ele só sai depois da decisão do item 1 de "Para conferir". Na borda que ganha uma definição, ele sai já.
2. Ao abrir um desenho no formato antigo, mostrar o prazo como `timeDuration` e gravar a definição nova na edição.
3. Aceitar borda em toda atividade: a função `acceptsExceptions` do painel (`model/block-specs.ts:250`), usada em `process-graph.ts:80`, `model/conversion.ts:308` e `properties/block-actions.tsx:227`.
4. Editar a definição de tempo: data ou duração, em ISO 8601 ou expressão, uma só.
5. Gravar `interrupting: false` ao criar a borda de escalação, que é o padrão da especificação para ela, e travar em "interrompe" a de erro.
6. Desenhar a borda tracejada quando não interrompe e deixar escolher o lado da atividade; a posição do nó já é do documento, e o núcleo não precisou de campo novo.
7. Na simulação, ler `boundaryTimers`, oferecer o vencimento de cada relógio e mostrar as três variantes novas da trilha.
8. Mostrar os códigos novos da validação.

## Texto para os ADRs

**ADR novo**, no próximo número livre (em `docs/adr/` da base, o último é o 0059). O texto descreve também o que a execução precisa fazer; confira-o contra o código dela antes de gravar. Dois trechos dependem do mantenedor e estão marcados com "(pendente)": quem aciona cada borda (E15) e a conclusão que não espera o caminho da borda (E22). Tire a marca, ou reescreva o trecho, depois da resposta.

> # ADR NNNN: Eventos de borda
>
> - **Status**: Aceito
> - **Data**: (a do merge)
>
> ## Contexto
>
> O evento de borda já existia, com quatro limites. O prazo desenhado nele nunca vencia: nada armava o relógio, e só uma pessoa o acionava. Só quatro das oito atividades o aceitavam. Num "para cada", a borda acionada pela pessoa tirava só o item dela, e não a atividade. E a etapa que espera uma execução filha recusava a borda.
>
> O erro, a escalação, o sinal e a mensagem já disparam a borda pelo [ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md). Faltavam o tempo, as demais atividades e uma regra só para o que a interrupção tira.
>
> ## Decisão
>
> **Toda atividade aceita borda.** A regra sai da categoria do tipo no catálogo de nós, e não de uma lista: tarefa simples, humana, automatizada, aprovação, envio, recebimento, subprocesso e "para cada".
>
> **Interromper vale para a atividade inteira.** Saem a ficha, o que está dentro dela, todos os itens do "para cada" e a etapa que espera a execução filha, que segue o `cancelPropagation` do bloco ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). Sem interromper, a atividade continua e um caminho a mais se abre. (pendente, E22) Concluir a atividade não espera esse caminho, e depois de concluída ela não aceita disparo novo.
>
> **O tempo dispara sozinho.**
>
> - **O que se escreve**: uma data (`timeDate`) ou uma duração (`timeDuration`) em ISO 8601, literal ou por expressão que resulta em ISO 8601. Data sem fuso vale em UTC, e meses e anos contam no calendário em UTC. A repetição (`timeCycle`) é gravada e recusada na publicação enquanto não executa.
> - **Quando conta**: a partir do começo da ativação. A expressão é calculada uma vez, com os dados do que veio antes da atividade. Reatribuição, incidente que reabre a etapa e pausa não reiniciam a contagem. Na pausa, o relógio corre, e o que ele abre fica no portão.
> - **Data que já passou**: dispara em seguida.
> - **"Para cada"**: um relógio por ativação do bloco, e não por item.
> - **Expressão que falha**: o relógio não arma, a atividade segue e o motivo fica na trilha.
> - **Migração**: a execução migrada leva o vencimento de cada borda; o que já corria não recomeça, e o que já disparou não dispara de novo ([ADR 0049](./0049-migracao-de-execucoes-entre-versoes.md)).
>
> **O interpretador não lê a hora.** Ele diz o que está armado e entrega o tempo já calculado; o workflow transforma em instante, espera e devolve o vencimento. A simulação usa o mesmo interpretador, e quem simula faz o relógio vencer.
>
> (pendente, E15) **A pessoa** aciona só a borda de erro do formato antigo, sem definição. A de tempo é do relógio, e a de erro, escalação, sinal ou mensagem é do gatilho dela.
>
> **A publicação confere.** Recusa a borda sem evento, a definição de tempo sem data nem duração ou fora do ISO 8601, e duas bordas da mesma atividade para a mesma declaração quando uma das duas interrompe: quem dispararia dependeria da ordem do desenho. Avisa, sem bloquear, quando o caminho de uma borda que não interrompe volta ao fluxo principal.
>
> **Semântica 5.** O relógio e a interrupção da atividade inteira valem para a versão publicada a partir dela. A publicada antes mantém o comportamento e o hash: a borda de tempo dela continua oferecida à pessoa.
>
> Alternativas que ficaram de fora:
>
> - Borda por item do "para cada": o prazo de cada item é o da atividade que o item executa.
> - Relógio que recomeça a cada nova tentativa: um incidente reaberto várias vezes nunca venceria.
> - Recusar o caminho não interruptivo que volta ao fluxo principal: a especificação o permite, e repetir pode ser o que o desenho quer.
> - Efeito próprio de desarme: a atividade termina por muitos caminhos, e a lista do que está armado cobre todos.
>
> ## Consequências
>
> - **Ganhos**: o prazo desenhado acontece; a mesma regra de interrupção para qualquer gatilho; simulação e execução com o mesmo relógio.
> - **Custos e riscos**: mais uma semântica viva no interpretador; um temporizador por borda armada no histórico do workflow; o efeito externo de uma atividade interrompida pode já ter ocorrido, e a execução só registra isso.
> - **Gatilho de revisão**: a repetição (`timeCycle`), que traz o histórico longo do workflow; a borda com vários gatilhos; o primeiro processo que precise de prazo por item no "para cada".

**ADR 0043**, adendo novo no fim, com a data do merge:

> ## Adendo: relógio da borda e etapa com execução filha
>
> A borda de tempo tem relógio próprio, separado do vencimento da tarefa (`onExpiry`): os dois podem correr na mesma etapa, e cada um responde por si. O incidente que reabre a etapa leva o relógio na contagem em que está. A pausa não o suspende: o vencimento abre o caminho, que fica no portão até a retomada. A borda que interrompe passou a valer na etapa que espera a execução filha, com o `cancelPropagation` do bloco (ADR NNNN).

**ADR 0044**, adendo novo no fim:

> ## Adendo: atividade interrompida por uma borda
>
> A borda que interrompe pede o cancelamento da atividade em curso e segue sem esperar a resposta. A chamada pode já ter saído: a execução registra a atividade cancelada com o efeito possível, e a chave de efeito continua sendo o que evita repetir a chamada (ADR NNNN).

**ADR 0049**, em "Escopo da primeira versão", depois da frase sobre as execuções não migráveis:

> A execução que espera numa etapa com borda de tempo leva o instante de vencimento de cada relógio: o que corre arma no mesmo instante, e o que já disparou não arma. A borda que só existe na versão de destino arma do começo.

**ADR 0039**, em "Interpretador puro do grafo": acrescentar à lista de acontecimentos o vencimento de uma borda, e dizer que o interpretador entrega o relógio armado (a data ou a duração calculada), sem ler a hora.

**ADR 0057:43**: não muda com a decisão 1. Se o mantenedor escolher a E15, é esta linha que muda.

Os READMEs de `packages/process-graph` e de `apps/backend/process` têm a seção "Eventos de borda" sem link para o ADR novo, que ainda não existe: acrescentar o link quando ele tiver número.

## Observabilidade

O núcleo é puro e não escreve log nem medida. O que ele decide sai como resultado, para quem executa registrar:

| O que aconteceu                  | Como sai do núcleo                                                  | O que a execução registra (desenho, 4.11)                                           |
| -------------------------------- | ------------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| Relógio armou ou trocou de ficha | `BoundaryTimerArmed`, `BoundaryTimerCarried`                        | Nada em log; o vencimento fica visível na ativação                                  |
| Borda de tempo disparou          | `BoundaryTriggered`, com `cancelledActivities` e `cancelledItems`   | O fato, a medida do atraso e a do disparo                                           |
| Atividade em curso interrompida  | `cancelledActivities` não vazio                                     | `WARN`, com o efeito possível                                                       |
| Tempo não calculado              | `NodeProblem` `timer-not-evaluated`, com o nome da borda e o motivo | `WARN` com a etapa e a borda                                                        |
| Disparo recusado                 | As recusas da seção "Acontecimento"                                 | `INFO` no vencimento tardio (`UNKNOWN_TOKEN`, `TIMER_NOT_ARMED`); `WARN` nas demais |

O motivo do `NodeProblem` vem do motor de expressões e pode citar a expressão: ele é da trilha, e não do log. Na simulação, as três variantes novas e o problema saem na resposta da rota que já existe, coberta pela `request_completed` (lido no código, não visto em execução).

## Testes

Escritos e não rodados. Cobertura não medida.

- **`process-graph`**, novos: `IsoTimeTest`, `InterpreterBoundaryTimersTest`, `InterpreterBoundariesTest` e, na conformidade, `BoundaryCases` (11 casos: 01:01-603, 01:01-642, 10:10-145, 10:10-255, 10:10-267, 10:10-322, 10:10-323, 11:11-100, 11:11-103, 11:11-106, 11:11-109) e `BoundaryTriggerCases` (9 casos: 02:02-145, 02:02-146, 02:02-156, 02:02-157, 10:10-239, 10:10-244, 07:07-220, 11:11-103 e 11:11-106 com o relógio). Conferi por script que cada identificador está no índice, que nenhum título se repete e que nenhum está em `withoutCase()`. Fixture nova: `BoundaryGraphs`.
- **`process-document`**, novo: `GraphDocumentTimerTest`.
- **`process-core`**, novos: `BoundaryRulesTest`, `TimerRulesTest`, `BoundaryPathRuleTest`, `BoundaryTimeRulesTest`.
- **`process`**: casos novos em `SimulationResponseTest`, `SimulationResourceTest` (a rota inteira, com o relógio armado, a pessoa recusada e o vencimento) e `ValidationParityTest`.

**Versão publicada antes, provada por teste** (item 6 do pedido): `GraphHashTest.keepsTheTextAndTheHashOfTheBoundariesPublishedBeforeTheClock` fixa o texto canônico e o hash de um desenho com as bordas do formato antigo. O valor esperado saiu de um cálculo à parte sobre o texto escrito à mão; o mesmo cálculo reproduz o hash do grafo vazio que o teste já fixava. O comportamento da semântica 4 está em `InterpreterBoundaryTimersTest.anEarlierSemanticsNeverArmsAndLeavesTheTimeoutToAPerson` e `InterpreterBoundariesTest.anEarlierSemanticsLeavesOnlyTheItemThePersonChose`.

**Testes que existiam e mudaram**, e por quê:

| Teste                                                                                              | O que mudou                                                                                  | Por quê                                                                                                                              |
| -------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| `SemanticsTest`, `VersionsResourceTest` (3 asserções) e `ActivityBlocksResourceTest` (1)           | O número corrente, também na resposta da publicação, é 5                                     | Semântica nova                                                                                                                       |
| `InterpreterSignalsTest` (2 casos), `InterpreterIncidentsTest` (1), `InterpreterChildRunsTest` (1) | Rodam na semântica 4; o par na 5 está no mesmo arquivo ou no `InterpreterBoundaryTimersTest` | Cobriam o que só vale até a 4: `DeadlineReached` sem borda disparando a exceção, e a recusa na etapa com filha                       |
| `NodeTypesTest`, `DeclarationsTest`                                                                | Versão 10, borda em toda atividade, tipo `timer` conhecido                                   | Catálogo e definição novos                                                                                                           |
| `EventRulesTest.warnsOfAnOldErrorExceptionThatDoesNotInterrupt`                                    | A borda ganhou `exceptionTrigger: "error"`                                                   | Sem gatilho nem definição, ela passou a ser recusada (10:10-269)                                                                     |
| `NodeRulesTest` (2 casos)                                                                          | Uma definição de erro na borda; a borda solta presa ao Início, com o texto novo              | A mesma recusa, e a tarefa simples passou a aceitar borda                                                                            |
| `validation-parity/rule-node-ports-and-operation.json`                                             | `x2`, presa a uma tarefa simples, saiu da lista; texto novo em `x1`                          | A tarefa simples aceita borda. `boundary-without-definition` e `boundary-path-rejoins` são só do Java, como as demais de `JAVA_ONLY` |
| `node-types.json` (golden)                                                                         | `timer` na lista do `exception`                                                              | Catálogo                                                                                                                             |

**`SimulationEquivalenceTest`** (`apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/`), fora da minha escrita. Falta nele uma resposta nova, `Answer.expire(etapa, borda)`: na simulação, `RunEvent.DeadlineReached(etapa, null, borda)`; no workflow, avançar o relógio do ambiente de teste. Casos a escrever, comparando etapas abertas, dados, estados e desfecho, além de `boundaryTimers`:

1. borda de tempo que interrompe uma tarefa humana, e a mesma sem interromper, com a atividade concluída depois;
2. duas bordas de tempo na mesma atividade: a que não interrompe vence antes, e a outra interrompe;
3. "para cada" com borda de tempo: um item concluído (o relógio troca de ficha), e o vencimento tira os demais;
4. subprocesso desenhado e subprocesso que chama uma versão, com a borda de tempo no bloco de fora;
5. data que já passou: dispara sem resposta nenhuma no workflow, e na simulação espera o vencimento. É a única diferença esperada entre os dois;
6. tempo por expressão, e expressão que falha: os dois lados seguem sem relógio, com o `timer-not-evaluated`;
7. formato antigo `timeout` na semântica 5;
8. pessoa que aciona a borda do formato antigo num "para cada", interrompendo: saem todos os itens.

**Testes de `apps/backend/run` que já existem**: a busca pelo número da semântica em `apps/backend/run`, `packages/run-persistence` e `apps/backend/task` não achou nenhum que o fixe em 4. Os que usam `Semantics.CURRENT` passam a rodar na 5. Li os que acionam borda (`InterpreterWorkflowTest`, `InterpreterWorkflowChildrenTest`, `InterpreterWorkflowIncidentsTest`, `InterpreterWorkflowSignalsTest`, `UncheckedFieldsWorkflowTest`, `SimulationEquivalenceTest`). Todos usam a borda sem gatilho nem definição, que a pessoa continua acionando na semântica 5, e nenhum desenha borda de tempo. Não espero quebra, mas não rodei.

Para validar: `./gradlew --no-daemon :process-graph:spotlessApply :process-document:spotlessApply :process-core:spotlessApply :process:spotlessApply`, depois `testClasses` dos quatro. `pnpm nx build process` regrava o `openapi.yaml`, que escrevi à mão no formato dele. O golden do catálogo não tem comando que o regrave: editei a lista do `exception`, e o `NodeTypesResponseTest` o confere. A cópia do e2e, do pacote do painel, é `cp apps/backend/process/src/test/resources/node-types.json apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`.

## Arquivos da base

O mínimo de linhas em cada um, sem reordenar. Os que a outra sessão disse que vai mudar estão marcados.

| Arquivo                                                                                                                                   | Linhas (+/-)                  | O que entrou                                                                             | Cruza                                                     |
| ----------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------- | ---------------------------------------------------------------------------------------- | --------------------------------------------------------- |
| `G/NodeTypes.java`                                                                                                                        | 21/19                         | Versão 10, `BOUNDARY_DEFINITIONS` e a borda pela categoria                               | sim: `VERSION` e o parâmetro que saiu de `activity`       |
| `G/Semantics.java`                                                                                                                        | 25/7                          | Semântica 5 e dois métodos; javadoc de `CURRENT`                                         | sim: `CURRENT` e métodos vizinhos                         |
| `G/RunStep.java`                                                                                                                          | 21/2                          | `clock` no fim de `Boundary`, com o construtor anterior                                  | vizinho: o campo dela é do `RunStep`, e não da `Boundary` |
| `G/RunCompiler.java`                                                                                                                      | 2/1                           | Uma chamada                                                                              | vizinho                                                   |
| `G/RunEffect.java`                                                                                                                        | 40/0                          | `BoundaryEffect` e três efeitos                                                          | vizinho: o efeito dela vai no fim                         |
| `G/RunFlow.java`                                                                                                                          | 16/4                          | O campo dos relógios e a chamada no fechamento                                           | vizinho                                                   |
| `G/RunActions.java`                                                                                                                       | 6/2                           | Uma linha em `reopen` e o desvio em `raise`                                              | sim: `reopen`                                             |
| `G/Declarations.java`, `D/DeclarationReader.java`, `D/DeclarationWriter.java`                                                             | 4/0, 1/0, 2/0                 | Um caso em cada `switch`                                                                 | vizinho                                                   |
| `G/RunSignals.java`, `G/RunState.java`, `G/RunOpenStep.java`, `G/RunOpenSteps.java`, `G/ResumeEntry.java`                                 | 9/2, 15/2, 27/1, 28/9, 28/2   | O vencimento da borda, a lista armada, a etapa aberta e a retomada                       | não previsto                                              |
| `G/EventDefinition.java`, `G/RunRefusal.java`, `G/RunCollection.java`, `G/RunMessageEvents.java`, `G/Interpreter.java`, `G/NodeKind.java` | 36/2, 5/0, 5/0, 1/1, 1/0, 1/1 | A definição, duas recusas, uma contagem, um método sem `private`, uma chamada e o rótulo | não previsto                                              |
| `C/EventRules.java`, `C/NodeRules.java`, `C/DataRules.java`, `C/DeclarationRules.java`, `C/CanonicalDeclarations.java`                    | 23/11, 2/2, 3/0, 1/0, 5/0     | A chamada das regras novas, os casos do `switch` e o texto                               | `GraphValidator` não mudou                                |

O que não dá erro de compilação se o rebase perder: a chamada `flow.clocks()` de `G/RunActions.java` (a etapa reaberta recomeçaria a contagem) e a de `G/Interpreter.java:57` (a execução migrada também). Quem acusa são `theReopenedStepKeepsTheClockOfTheActivation` e `theMigratedRunArmsTheClockAtTheInstantItAlreadyHad`, no `InterpreterBoundaryTimersTest`.

## Arquivos alterados ou criados

- **process-graph** (`packages/process-graph`), criados: `IsoTime`, `RunTimer`, `RunBoundaryTimer`, `BoundaryClock`, `RunTimers`, `RunClocks`, `RunBoundaries`; fixture `BoundaryGraphs`; testes `IsoTimeTest`, `InterpreterBoundaryTimersTest`, `InterpreterBoundariesTest`, `BoundaryCases`, `BoundaryTriggerCases`. Alterados: `Declarations`, `EventDefinition`, `Interpreter`, `NodeKind`, `NodeTypes`, `ResumeEntry`, `RunActions`, `RunCollection`, `RunCompiler`, `RunEffect`, `RunFlow`, `RunMessageEvents`, `RunOpenStep`, `RunOpenSteps`, `RunRefusal`, `RunSignals`, `RunState`, `RunStep`, `Semantics`, `README.md`; testes `ConformanceCases`, `DeclarationsTest`, `InterpreterChildRunsTest`, `InterpreterIncidentsTest`, `InterpreterSignalsTest`, `NodeTypesTest`, `SemanticsTest`.
- **process-document** (`packages/process-document`), criados: `TimerDefinitionJson`, teste `GraphDocumentTimerTest`. Alterados: `DeclarationReader`, `DeclarationWriter`.
- **process-core** (`apps/backend/process/core`), criados: `BoundaryRules`, `BoundaryPathRule`, `BoundaryTimeRules`, `TimerRules`; testes `BoundaryRulesTest`, `BoundaryPathRuleTest`, `BoundaryTimeRulesTest`, `TimerRulesTest`. Alterados: `CanonicalDeclarations`, `DataRules`, `DeclarationRules`, `EventRules`, `NodeRules`; testes `EventRulesTest`, `GraphHashTest`, `NodeRulesTest`, `SimulationTest`.
- **process** (`apps/backend/process`), nenhum criado. Alterados: `SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationOpenStepResponse`, `openapi/openapi.yaml`, `README.md`; testes `ActivityBlocksResourceTest`, `SimulationResourceTest`, `SimulationResponseTest`, `ValidationParityTest`, `VersionsResourceTest`, `node-types.json`, `validation-parity/rule-node-ports-and-operation.json`.
- **Retorno**: este arquivo.
- `packages/process-cel`: nada mudou.

## Achados fora do escopo

- `apps/backend/process/README.md` dizia "versão 8" do catálogo, a mesma da base; passou a 10, porque a linha é a da versão. Se a outra sessão entrar antes com a 9, não há conflito de sentido.
- O javadoc longo de `Field`, em `A/in/rest/SimulationOpenStepResponse.java`, já existia e passa do tamanho que a regra de comentários recomenda. Não mexi.
- `C/RevisionDiff.java:280` tem `default` no `switch`: toda definição de evento reutilizável aparece na comparação de revisões como "Definição de evento", com o id no lugar do nome. A de tempo cai no mesmo caso. Não mudei.
- As tabelas deste retorno não estão alinhadas como o Biome as deixa: o `pnpm format` as muda.
