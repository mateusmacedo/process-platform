# Eventos de borda (issues #189 a #193), painel e e2e: retorno

Situação: FINAL

Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `Q` = `BO/app/(painel)/quadro/details`, `E2E` = `apps/frontend/backoffice-e2e/src`.

## Andamento por item do pedido

| Item                       | Código | Teste                                |
| -------------------------- | ------ | ------------------------------------ |
| 1. Não perder dado         | feito  | passa                                |
| 2. A borda no canvas       | feito  | passa                                |
| 3. Propriedades            | feito  | passa                                |
| 4. O que a pessoa registra | feito  | passa                                |
| 5. Validação               | feito  | passa                                |
| 6. Simulação               | feito  | passa                                |
| 7. Execução                | feito  | passa                                |
| 8. E2E                     | feito  | não rodou: o e2e é de quem orquestra |

## Decisões

### D1. O tipo do gatilho, sem confundir com o tipo que tem declaração

- **Opções**: (a) acrescentar `timer` a `EventDefinitionType`; (b) manter `EventDefinitionType` com os quatro tipos que têm declaração e criar `EventTriggerType`, que inclui `timer`.
- **Escolhida**: (b).
- **Por quê**: o tempo não referencia declaração nem tem código. Com (a), toda tabela por tipo (`EVENT_TYPE_SPECS`, os campos do código, o diálogo de definições) ganharia uma entrada falsa. As palavras do tempo saem de `triggerWords`.
- **Fonte**: `P/model/declarations.ts`, `P/model/event-types.ts` (`EVENT_TRIGGER_TYPES`, `triggerWords`).

### D2. Campos ou expressão

- **Opções**: (a) um botão que muda o modo e fica gravado no documento; (b) o modo sai do texto: o que os campos dizem sem perda abre nos campos, e o resto abre escrito.
- **Escolhida**: (b), com a troca guardada só no componente.
- **Por quê**: o documento não tem lugar para o modo, e um texto como `P1DT12H` ou uma data com segundos seria arredondado pelos campos. A tela nunca aproxima o que leu.
- **Fonte**: `P/model/timer-definition.ts` (`fitsFields`), `P/properties/timer-definition-fields.tsx`.

### D3. O formato antigo (`timeout`) é convertido na leitura

- **Opções**: (a) converter só quando a pessoa edita o bloco; (b) converter ao abrir o documento, em memória.
- **Escolhida**: (b), com o identificador `<bloco>-timer`, sempre o mesmo para o mesmo bloco.
- **Por quê**: é o padrão da leitura do formato antigo que já existe (`P/model/draft-legacy.ts:38-41,61-71`), citado pelo E26 do desenho. Com (a), a tela teria dois formatos para mostrar, validar e simular. A conversão não conta como ajuste do documento, então abrir não grava nada; o próximo salvamento grava a definição.
- **Fonte**: `P/model/boundary.ts` (`currentBoundary`), `P/model/draft.ts` (fim de `readNode`).

### D4. A borda sem definição continua com `exceptionTrigger: 'error'`

- **Opções**: (a) nunca mais gravar `exceptionTrigger`; (b) gravá-lo só na borda sem definição, tirá-lo quando ela ganha uma e devolvê-lo quando perde a última.
- **Escolhida**: (b).
- **Por quê**: o núcleo acusa `boundary-without-definition`, um erro, na borda sem definição, sem referência e sem `exceptionTrigger`, e a borda com `exceptionTrigger: 'error'` captura qualquer erro e pode ser acionada pela pessoa. As fontes divergem: o desenho 4.10 pede "Nenhum gatilho: escolha o tipo do evento", e o `retorno-borda-nucleo.md`, em "O que a tela precisa fazer", diz para não tirar o campo ainda. Segui o que o núcleo aceita, como o pedido manda.
- **Fonte**: `plans/backend/13-levantamento/retornos/retorno-borda-nucleo.md` ("O que a tela precisa fazer"), `retorno-ciclo-nucleo.md:23-36`, `packages/process-graph` (`RunCompiler.java:230-240`).

### D5. O gatilho se escolhe pelos botões das definições, e o campo "Gatilho da exceção" sai

- **Opções**: (a) manter o seletor antigo ao lado das definições; (b) só os botões "Adicionar erro", "Adicionar escalação", "Adicionar sinal", "Adicionar mensagem" e "Adicionar tempo".
- **Escolhida**: (b). Com um tempo na borda, "Adicionar tempo" deixa de aparecer.
- **Por quê**: dois lugares para a mesma escolha deixavam gravar o par que o núcleo recusa (`conflicting-exception-trigger`), e dois tempos na mesma borda são `repeated-timer-definition`.
- **Fonte**: `P/properties/event-definitions.tsx`, `P/properties/event-fields.tsx`.

### D6. "Interrompe a atividade" muda sozinho só ao ganhar erro ou escalação

- **Opções**: (a) só o aviso; (b) gravar `false` ao adicionar a escalação e `true`, travado, ao adicionar o erro, sem mexer ao remover.
- **Escolhida**: (b). A escalação somada a uma borda que já captura erro não muda nada, porque o erro sempre interrompe.
- **Por quê**: é o que o pedido manda. Remover a definição não devolve o valor anterior: ele não foi guardado, e adivinhar mudaria o desenho sem a pessoa pedir.
- **Fonte**: `P/properties/event-definitions.tsx`, `P/properties/interrupting-field.tsx`.

### D7. A definição de tempo reutilizável é preservada, e a tela não a cria

- **Opções**: (a) aba nova no diálogo de definições; (b) preservar a que o documento traz, oferecê-la em "Usar uma definição reutilizável" e mostrá-la no bloco, sem criar nem editar.
- **Escolhida**: (b).
- **Por quê**: nenhum item do pedido pede a edição da reutilizável de tempo, e o diálogo de definições é arquivo comum com a outra sessão. O dado não se perde.
- **Fonte**: `P/definitions/reusable-definitions.tsx`, `P/model/draft-event-definitions.ts`.

### D8. A expressão do tempo mostra os dados de antes da atividade

- **Opções**: (a) os dados que chegam à própria borda; (b) os que chegam à atividade dona.
- **Escolhida**: (b).
- **Por quê**: a borda não recebe conexão, e o núcleo calcula o tempo quando a atividade começa, com os blocos anteriores a ela.
- **Fonte**: `P/properties/block-properties.tsx`, `retorno-borda-nucleo.md` ("JSON do documento").

### D9. Quem aceita a borda é a categoria "atividades"

- **Opções**: (a) listar os oito tipos; (b) usar a categoria do bloco.
- **Escolhida**: (b).
- **Por quê**: é a regra do núcleo (`NodeTypes.java:346`), e uma atividade nova passa a aceitar a borda sem lista para manter.
- **Fonte**: `P/model/block-specs.ts`.

### D10. A definição de tempo nasce com uma hora

- **Opções**: (a) nascer vazia, com o erro `timer-without-time` até a pessoa preencher; (b) nascer com a duração de uma hora.
- **Escolhida**: (b).
- **Por quê**: a borda recém-criada já vale e mostra o campo pronto para mudar.
- **Fonte**: `P/model/timer-definition.ts` (`newTimerDefinition`).

### D11. A borda se move pelos quatro lados, e o lado sai da posição

- **Opções**: (a) manter a borda só no lado de baixo; (b) os quatro lados, com um campo novo para o lado; (c) os quatro lados, com o lado tirado da posição.
- **Escolhida**: (c). Ao mover, o evento vai para o ponto mais próximo da borda, e a posição gravada já é a da borda. A ligação sai para fora da atividade, pelo lado em que o evento está.
- **Por quê**: o desenho pede "em qualquer ponto da borda e com saída em qualquer direção" e diz que "o lado da borda, que decide de onde a ligação sai, é derivado" da posição (4.1). Os desenhos que existem têm o evento embaixo, com a altura padrão da atividade; por isso a posição com `y` a partir de 48 continua embaixo quando a atividade é mais alta.
- **Fonte**: `plans/backend/13-partes/02-eventos-de-borda.md` (B1 e 4.1), `P/model/boundary-place.ts`.

### D12. Onde a borda nova nasce

- **Opções**: (a) sempre na fila de baixo; (b) onde a pessoa soltou, quando foi perto da borda (16 pontos), e no primeiro lugar livre nos outros casos.
- **Escolhida**: (b). O primeiro lugar livre é a fila de baixo, da direita para a esquerda, e depois a de cima.
- **Por quê**: soltar na borda já é escolher o lugar; soltar no meio da atividade não é, e o evento não pode cobrir o nome dela.
- **Fonte**: `P/model/boundary-place.ts` (`newBoundaryPosition`), `P/process-canvas.tsx`.

### D13. Os nomes na tela

- **Opções**: (a) trocar toda palavra "exceção"; (b) "evento de borda" no desenho e na execução, e "Acionar exceção" no diálogo da tarefa.
- **Escolhida**: (b).
- **Por quê**: quem responde a tarefa não conhece o termo do desenho, e o pedido chama essa ação de "registrar exceção".
- **Fonte**: `P/model/block-specs.ts`, `BO/shared/process/task-decision-dialog.tsx:54,77`.

### D14. O subprocesso aberto por dentro aparece na simulação só quando tem borda para disparar

- **Opções**: (a) continuar escondendo toda ficha `scope`; (b) mostrar sempre; (c) mostrar enquanto ela tem borda acionável, tempo de borda, sinal escutado ou mensagem esperada.
- **Escolhida**: (c), com uma frase que diz que as etapas de dentro seguem na lista.
- **Por quê**: as bordas do subprocesso ficam na ficha `scope` e assinam com o token dela. Com (a), "se o cliente cancelar, pare a análise" não podia ser simulado num subprocesso; com (b), a lista ganharia uma entrada sem nenhuma ação.
- **Fonte**: `packages/process-graph` (`RunOpenStep.java`, `RunListening.java:41`), `P/simulation-run.tsx` (`acceptsAnswer`).

### D15. Os nomes nas linhas do relógio saem da própria trilha

- **Opções**: (a) mostrar o endereço da etapa e o id da borda; (b) tirar os nomes dos efeitos anteriores da mesma trilha.
- **Escolhida**: (b), com o endereço e o id quando a trilha não os disse.
- **Por quê**: `boundary-timer-armed` não traz o nome da etapa e `boundary-timer-carried` não traz nem o da borda.
- **Fonte**: `apps/backend/process/openapi/openapi.yaml` (efeitos da simulação), `P/simulation-boundary-text.ts` (`trailNames`).

### D16. Um botão por relógio de borda, separado do "Prazo vencido" da etapa

- **Opções**: (a) um só "Prazo vencido" com a escolha do relógio; (b) uma lista com o tempo de cada borda e o botão "Vencer o tempo: <nome>".
- **Escolhida**: (b).
- **Por quê**: na semântica 5 a resposta `deadline` sem `exception` só vence o prazo da própria etapa, e a pessoa precisa ver quando cada tempo vence, a ocorrência e se ele interrompe antes de escolher.
- **Fonte**: `packages/process-graph` (`RunSignals.java`, `deadline`), `P/simulation-boundary-timers.tsx`.

### D17. A leitura das bordas armadas aceita o serviço antigo e o gatilho novo

- **Opções**: (a) exigir as listas e os cinco gatilhos; (b) lista ausente vira vazia, gatilho desconhecido fica sem nome, e a borda sem etapa, sem id ou sem `interrupting` recusa a execução.
- **Escolhida**: (b).
- **Por quê**: no contrato nada é obrigatório, e o painel pode subir antes do serviço. Esconder a borda de gatilho novo diria à pessoa que nada está armado. A recusa do resto é a regra das outras leituras do `run`.
- **Fonte**: `apps/backend/run/openapi/openapi.yaml` (`RunBoundary`), `BO/shared/api/run-boundaries-contract.ts`, `BO/shared/api/run-contract-readers.ts`.

### D18. As bordas armadas têm seção própria no painel do bloco

- **Opções**: (a) juntar às seções de sinal e de mensagem, que já citam a borda; (b) seção "Eventos de borda ativos".
- **Escolhida**: (b); as seções de sinal e de mensagem ficam como estavam.
- **Por quê**: o tempo, o erro e a escalação não têm seção onde entrar, e a pessoa precisa ver num lugar só o que pode mudar o caminho. A de sinal e a de mensagem dizem o que falta chegar e oferecem o registro.
- **Fonte**: `P/viewer/run-step-boundaries.tsx`, `P/viewer/run-step-signals.tsx`.

### D19. A captura sempre diz o que aconteceu com a atividade

- **Opções**: (a) manter só "sem interromper a atividade"; (b) dizer também "interrompendo a atividade".
- **Escolhida**: (b); o erro sempre interrompe, e o registro que não informa fica sem a frase.
- **Por quê**: o pedido quer no texto se interrompeu. No silêncio, a pessoa não distinguia "interrompeu" de "não sei".
- **Fonte**: `BO/shared/process/boundary-timeline-text.ts` (`capturedBy`), `RunFact.java` (`ErrorCaught` não tem `interrupting`).

### D20. O previsto e o real só quando diferem

- **Opções**: (a) mostrar sempre os dois instantes; (b) mostrar o previsto e, quando o disparo saiu em outro minuto, o real.
- **Escolhida**: (b).
- **Por quê**: na maioria dos disparos os dois são iguais. O atraso é o que a pessoa precisa notar, e a hora do registro não serve: na execução pausada ele só é gravado na retomada.
- **Fonte**: `retorno-borda-execucao.md` (`firedAt`), `BO/shared/process/boundary-timeline-text.ts` (`clockFacts`).

### D21. A borda que a pessoa acionou sai do desenho

- **Opções**: (a) dizer só "Etapa resolvida"; (b) procurar no desenho da versão a borda com o id da saída que o fato traz.
- **Escolhida**: (b), no diagrama e na linha do tempo da tela da execução.
- **Por quê**: `run.step-decided.v1` traz o id da borda em `exits` só quando a pessoa a aciona (`InterpreterWorkflow.java`, `closedView` e `takenBy`), sem o nome e sem dizer que é borda. O cartão não lê o desenho e continua com "Etapa resolvida".
- **Fonte**: `P/viewer/document-boundaries.ts`, `P/execucao/run-decisions.ts`.

### D22. A intervenção da repetição fala do evento de borda, e não da etapa

- **Opções**: (a) só acrescentar as duas causas novas às tabelas de texto; (b) dar a elas texto próprio também nas resoluções, na linha do tempo e na situação do cartão.
- **Escolhida**: (b). A causa é a mensagem do serviço e, sem ela, a frase do painel. As resoluções são "Tentar repetir de novo" (`history-limit`) e "Seguir sem o evento de borda" (`timer-not-evaluated`), sem o campo "Observação". A linha do tempo e o cartão deixam de dizer que a etapa foi repetida, pulada ou que parou.
- **Por quê**: nestas causas a atividade segue aberta, e "Repetir etapa" ou "Pular etapa" diria o contrário do que acontece. O fato `run.incident-resolved.v1` não traz a causa: a linha do tempo reconhece a intervenção pelo começo do `activationId` (`boundary-`), que as etapas não usam (`token-<n>`, `RunFlow.java:249`).
- **Fonte**: código da execução do ciclo, lido às 22:52 de 25/12/2026 e reconferido às 23:36 na worktree `GH-185`, com o retorno dele FINAL (`retorno-ciclo-execucao.md`, "O que o painel e o BFF precisam saber"): `Incidents.java` (`CLOCK_PREFIX`, `openOnClock`), `BoundaryClocks.java:279-319` (as mensagens), `EventBodies.java:300-303` (o corpo do fato). No painel: `BO/shared/process/boundary-incident-text.ts`.

### D23. O relógio da borda vem do roteiro do teste

- **Opções**: (a) o falso calcula o vencimento pela duração do desenho; (b) o teste diz o vencimento, a ocorrência e o total em `boundaryClocks`.
- **Escolhida**: (b). A borda de tempo só aparece entre as ativas com o relógio dito no roteiro.
- **Por quê**: o falso não interpreta o desenho nem avalia expressão, e já é o teste que diz o vencimento do temporizador e do prazo (`ScriptWait`). O instante fixo também deixa a tela conferível.
- **Fonte**: `E2E/support/execution/run-scripts.ts`, `E2E/support/execution/boundary-listening.ts:29`.

### D24. O que não passa pela tela, o teste pede em `runs.boundaries`

- **Opções**: (a) o falso dispara sozinho; (b) `fire`, `throwFailure` e `catchSignal`, pedidos pelo teste.
- **Escolhida**: (b), no molde de `runs.elapse` e `runs.activities`. A mensagem continua pela tela, porque é a pessoa que a registra.
- **Por quê**: tempo, falha do worker e sinal vêm de fora do navegador. Um pedido que não vale (relógio parado, código que ninguém captura) é erro do teste, e não silêncio.
- **Fonte**: `E2E/support/execution/run-boundaries.ts:14`.

### D25. A tarefa do falso só oferece as bordas que a pessoa aciona

- **Opções**: (a) manter todas as bordas em `exceptions`; (b) só as sem definição, de erro e de escalação.
- **Escolhida**: (b).
- **Por quê**: é a regra do núcleo (`RunStep.java:624`, `raisedByPerson`). Com (a), o e2e aceitaria uma tela que oferece à pessoa o que é do relógio.
- **Fonte**: `E2E/support/execution/step-forms.ts:98`, `E2E/support/execution/boundary-triggers.ts:43`.

### D26. Uma amostra só para os quatro specs

- **Opções**: (a) um processo por spec; (b) uma amostra com a atividade e as bordas à escolha do teste.
- **Escolhida**: (b), "Pedido com bordas".
- **Por quê**: os quatro specs mudam só a atividade e a borda. O código do exemplo do estoque é `http_client_error`, o que o worker HTTP grava de verdade (`apps/backend/activity-worker/internal/httpcall/outcome.go:19`), e não um inventado.
- **Fonte**: `E2E/support/process-boundaries.ts`.

### D27. O que o e2e não simula

- **Opções**: (a) simular toda combinação de borda e atividade; (b) só o que os quatro specs usam, com erro claro no resto.
- **Escolhida**: (b). Ficam de fora a borda que interrompe uma espera, uma filha ou um marco, o caminho a mais da mensagem, do sinal e da escalação, e a captura de escalação, que o teste grava na linha do tempo.
- **Por quê**: a regra é do núcleo e tem teste lá. No falso ela seria uma segunda implementação para manter.
- **Fonte**: `E2E/support/execution/step-interruption.ts:51`.

### D28. A borda sem gatilho diz duas coisas, conforme interrompe ou não

- **Opções**: (a) um texto só, "captura qualquer erro"; (b) um texto para a que interrompe e outro para a que não interrompe.
- **Escolhida**: (b). A que interrompe captura qualquer erro, e a pessoa também a aciona. A que não interrompe só é acionada por uma pessoa.
- **Por quê**: é a regra do núcleo: `catching` exige `interrupting` (`RunCompiler.java`, `boundaryOf`). Eu tinha escrito o texto da (a), que estava errado na borda que não interrompe; achei e corrigi na conferência final. O falso do e2e tinha o mesmo erro e também foi corrigido.
- **Fonte**: `P/properties/event-definitions.tsx:30`, `E2E/support/execution/boundary-firing.ts:147`.

## Como cada recurso é usado

| Recurso                                      | Tela                                                                                                                            |
| -------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| Prender o evento de borda                    | Editor do processo: arrastar "Evento de borda" da paleta até a atividade, ou "Adicionar evento de borda" no painel da atividade |
| Mover o evento pela borda                    | Editor do processo: arrastar o círculo                                                                                          |
| Escolher o gatilho e o tempo                 | Editor do processo, painel do evento: "Adicionar erro, escalação, sinal, mensagem ou tempo"                                     |
| Interromper ou não a atividade               | Editor do processo, painel do evento: "Interrompe a atividade"                                                                  |
| Ver o que a validação acusa                  | Editor do processo: no campo do evento, no topo do painel do bloco e no aviso sobre o círculo                                   |
| Simular o tempo da borda                     | Editor do processo, "Simular", lista "Tempos dos eventos de borda", botão "Vencer o tempo: <nome>"                              |
| Simular a pessoa que aciona o evento         | Editor do processo, "Simular", botão "Acionar evento de borda: <nome>"                                                          |
| Ver as bordas armadas e quando vencem        | Processos, Execução, painel do bloco: seção "Eventos de borda ativos"                                                           |
| Ver que a borda disparou                     | Processos, Execução: marca "Borda acionada" no diagrama, "Registros" no painel da etapa e do evento, e "Linha do tempo"         |
| Saber que o efeito externo pode ter ocorrido | Processos, Execução: "Linha do tempo" e "Registros" da etapa, no cancelamento da atividade automática                           |
| Acionar a borda de erro ou de escalação      | "Minhas tarefas" e o cartão do quadro: "Decidir a etapa", "Acionar uma exceção"                                                 |
| Registrar a mensagem que a borda espera      | Processos, Execução, painel da etapa, seção "Mensagem": "Registrar mensagem"                                                    |
| Resolver a repetição que parou               | Processos, Intervenções: "Tentar repetir de novo" ou "Seguir sem o evento de borda"                                             |

## Validação: onde cada código aparece

O texto vem do serviço. O painel mostra o problema na lista do bloco e, quando o código é de um campo, junto dele.

| Código                                                                                                                                      | Onde aparece                           | Teste (em `P/properties/`)                                                   |
| ------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------- | ---------------------------------------------------------------------------- |
| `timer-without-time`                                                                                                                        | No campo do tempo da definição acusada | `timer-definition-fields.spec.tsx:244`                                       |
| `timer-with-many-times`, `repeated-timer-definition`, `timer-cycle-without-repetition`, `timer-cycle-too-short`, `timer-cycle-interrupting` | No campo do tempo da definição acusada | `timer-definition-fields.spec.tsx:259-263`, um caso por código               |
| `timer-not-iso`, `timer-expression`                                                                                                         | No campo da expressão                  | `timer-definition-fields.spec.tsx:273`, um caso por código                   |
| `repeated-boundary-declaration`                                                                                                             | Na linha da definição repetida         | `event-definitions.spec.tsx:370`, e `timer-definition-fields.spec.tsx:264`   |
| `boundary-without-definition`                                                                                                               | Na lista de eventos capturados         | `event-definitions.spec.tsx:364`                                             |
| `boundary-path-rejoins`                                                                                                                     | Em "Interrompe a atividade"            | `interrupting-field.spec.tsx:10`                                             |
| `detached-exception`, `conflicting-exception-trigger`                                                                                       | Na lista de problemas do bloco         | `block-properties-flow.spec.tsx:319` e `:323`, escritos na conferência final |

## O que já existia na tela para a borda

As linhas são as do commit `4286bf0f`, antes das minhas mudanças.

| O quê                                                                              | Onde                                                                                         | O que falta                                                                                 |
| ---------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| Definições de erro, escalação, sinal e mensagem no evento, com declaração e carga  | `P/model/declarations.ts:122-152`, `P/model/event-types.ts:62-151`                           | O tipo `timer`                                                                              |
| Leitura das definições do bloco e das reutilizáveis                                | `P/model/draft-event-definitions.ts:20-50`                                                   | A definição `timer` era descartada: `isDefinitionType` (linha 15) só aceita os quatro tipos |
| Leitura do formato antigo (`exceptionTrigger`, `timeout`)                          | `P/model/draft-fields.ts:105-109`                                                            | Gravar a definição nova no lugar do prazo                                                   |
| Símbolo da borda, por tipo, contorno de quem não interrompe e a marca de adaptação | `P/model/event-notation.ts:38-46` e `:106-135`                                               | O relógio saía só de `exceptionTrigger: 'timeout'`                                          |
| Círculo na borda da atividade, contínuo ou tracejado, com nome e gatilho           | `P/nodes/event-node.tsx:28-55`                                                               | O texto do tempo                                                                            |
| Quais atividades aceitam a borda                                                   | `P/model/block-specs.ts:250`                                                                 | Só quatro das oito                                                                          |
| Prender a borda e achar a atividade sob o ponto                                    | `P/model/composite.ts:153-175`, `P/process-graph.ts:75-91`                                   | As outras quatro atividades vêm de `acceptsExceptions`                                      |
| "Adicionar evento de exceção", a lista das bordas da etapa e a etapa dona          | `P/properties/block-actions.tsx:157-238`                                                     | O nome novo e o tempo                                                                       |
| Escolher o que a borda captura, com a escolha da declaração, a ordem e a remoção   | `P/properties/event-definitions.tsx:54-172`, `P/properties/event-definition-row.tsx:151-235` | O tempo; `exceptionTrigger` continuava gravado ao lado da definição                         |
| "Interrompe a atividade", travado na captura de erro                               | `P/properties/event-fields.tsx:129-155`                                                      | `false` ao criar a borda de escalação                                                       |
| Gatilho antigo (erro técnico ou tempo esgotado) e o tempo limite                   | `P/properties/event-fields.tsx:55-105` e `:206-229`                                          | Sai: a escolha passa a ser a das definições                                                 |
| Quantidade e unidade, data e hora                                                  | `P/properties/time-inputs.tsx:69-138`, `P/model/timer-until.ts:22-48`                        | Montar o ISO 8601 a partir deles                                                            |
| Dados que uma expressão pode ler                                                   | `P/properties/available-data.tsx:60`, `P/model/data-catalog.ts:267-308`                      | A borda não recebe conexão: os dados são os da atividade dona                               |

Na simulação, na execução e no e2e, o que já existia era o sinal, a mensagem, o erro e a escalação capturados por uma borda, o botão de acionar exceção na simulação e o diálogo da tarefa. Faltavam o tempo, a lista das bordas ativas, o disparo por tempo, o cancelamento por outro gatilho que não a mensagem e, no e2e, a borda que interrompe a tarefa de uma pessoa.

## Requisitos das cinco fatias na camada do painel

Os 99 requisitos vêm do anexo do desenho, e a coluna "O que falta" de cada um foi lida. Aqui está só o que é da tela: a execução de cada requisito é do núcleo e do `run`, e o que a tela não faz está marcado "só do motor".

| Requisitos                                                                                                          | O que a tela faz                                                                                                                                         | Arquivo                                                                                                                                        |
| ------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| B1: 07:07-016, 10:10-190, 10:10-265, 10:10-279                                                                      | prende um ou mais eventos a qualquer das oito atividades, em qualquer lugar da borda, e diz a que atividade cada um está preso                           | `P/model/block-specs.ts:250`, `P/model/boundary-place.ts:86,166,191`, `P/process-canvas.tsx:107`, `P/properties/block-actions.tsx:164,187,237` |
| B1: 01:01-603, 10:10-266, 11:11-102, 11:11-105                                                                      | "Interrompe a atividade", com contorno sólido ou tracejado                                                                                               | `P/properties/interrupting-field.tsx:27`, `P/nodes/event-node.tsx:40`                                                                          |
| B1: 01:01-641, 10:10-324, 11:11-104                                                                                 | uma saída, que parte do lado em que o evento está                                                                                                        | `P/process-graph.ts:220`, `P/nodes/block-ports.tsx:97`                                                                                         |
| B1: 10:10-193                                                                                                       | a borda só oferece gatilhos de captura, os cinco desta entrega                                                                                           | `P/properties/event-definitions.tsx:115`                                                                                                       |
| B1: 10:10-269, 11:11-063                                                                                            | diz o que a borda sem gatilho faz, conforme interrompe ou não (D28)                                                                                      | `P/properties/event-definitions.tsx:30`, `P/model/boundary.ts:19`                                                                              |
| B1: 11:11-101                                                                                                       | o erro trava "Interrompe a atividade"; os outros quatro gatilhos deixam escolher                                                                         | `P/properties/interrupting-field.tsx:27`, `P/properties/event-definitions.tsx:68`                                                              |
| B1: 01:01-642, 10:10-267, 10:10-322, 10:10-323, 11:11-100, 11:11-103, 11:11-106                                     | mostra as bordas ativas, o disparo, se interrompeu e o que saiu                                                                                          | `P/viewer/run-step-boundaries.tsx:52`, `BO/shared/process/boundary-timeline-text.ts:85,106`, `BO/shared/process/wait-withdrawals.ts:9`         |
| B1: 10:10-145                                                                                                       | retirar o que está dentro do subprocesso é só do motor; a tela mostra as bordas ativas dele, no painel do bloco, e cada etapa retirada                   | `P/execucao/run-wait-marks.ts:163`, `BO/shared/process/wait-withdrawals.ts:9`                                                                  |
| B1: 11:11-107, 11:11-124                                                                                            | o aviso de que o caminho a mais volta ao fluxo da atividade (`boundary-path-rejoins`) aparece no campo "Interrompe a atividade"; a junção é só do motor  | `P/properties/interrupting-field.tsx:15`                                                                                                       |
| B1: 11:11-109                                                                                                       | só do motor: o caminho da borda não lê os dados de dentro da atividade                                                                                   | nada na tela                                                                                                                                   |
| B1: 11:11-112                                                                                                       | várias bordas na mesma atividade, cada uma com a sua declaração; a declaração repetida aparece na linha dela                                             | `P/properties/event-definition-row.tsx:71`                                                                                                     |
| B2: 07:07-220                                                                                                       | só do motor: não aceitar evento novo quando a atividade está terminando                                                                                  | nada na tela                                                                                                                                   |
| B2: 01:01-208 a 01:01-218, 10:10-271                                                                                | data, duração ou expressão, interrompendo ou não; vencer cada tempo na simulação; vencimento e disparo na execução                                       | `P/properties/timer-definition-fields.tsx:311`, `P/simulation-boundary-timers.tsx:23`, `P/viewer/run-step-boundaries.tsx:33`                   |
| B3: 10:10-235                                                                                                       | "A cada intervalo", com ou sem número de vezes; a ocorrência e quantas faltam; as intervenções da repetição                                              | `P/properties/timer-definition-fields.tsx:165`, `P/viewer/run-step-boundaries.tsx:22`, `BO/shared/process/boundary-incident-text.ts:17`        |
| B4: 01:01-219 a 01:01-223, 01:01-405 a 01:01-411, 01:01-586, 02:02-144 a 02:02-146, 10:10-242, 10:10-244, 10:10-273 | erro na borda, por código ou qualquer um, sempre interrompendo; os dados do erro vão ao campo que a pessoa escolhe; o código que casou na linha do tempo | `P/properties/event-definitions.tsx:68`, `P/properties/event-payload-fields.tsx:93`, `BO/shared/process/error-timeline-text.ts:39`             |
| B4: 01:01-228 a 01:01-233, 02:02-155 a 02:02-157, 10:10-238, 10:10-239, 10:10-272                                   | escalação na borda, que nasce sem interromper e aceita os dois modos                                                                                     | `P/properties/event-definitions.tsx:68`, `BO/shared/process/event-timeline-text.ts:43`                                                         |
| B5: 01:01-193 a 01:01-203, 10:10-231, 10:10-270                                                                     | mensagem na borda, nos dois modos; registro pelo painel da etapa; o nome dela no fato, sem a carga                                                       | `P/properties/event-definitions.tsx:184`, `P/viewer/run-step-messages.tsx:29`, `BO/shared/process/message-timeline-text.ts:50`                 |
| B5: 01:01-250 a 01:01-260, 10:10-254, 10:10-255, 10:10-277                                                          | sinal na borda, nos dois modos; o que se escuta no painel da etapa; o nome dele no fato, sem a carga                                                     | `P/properties/event-definitions.tsx:184`, `P/viewer/run-step-signals.tsx:46`, `BO/shared/process/event-timeline-text.ts:61`                    |

## Critérios de aceite do painel

"Vitest" é o teste do painel, que rodou e passou. "E2E" é o spec escrito, que não rodou.

| Critério                                                               | Prova                                                                                                                                                                                                                                                                                                                                                                              |
| ---------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Cada elemento é montado pela tela, validado, simulado e publicado      | Vitest: `P/properties/event-definitions.spec.tsx`, `P/properties/timer-definition-fields.spec.tsx`, `P/properties/block-events.spec.tsx`, `P/simulation-boundary-timers.spec.tsx`. E2E: `E2E/process-boundary-timer.spec.ts` e `E2E/process-boundary-messages.spec.ts` publicam; o erro e a escalação publicam em `E2E/process-errors.spec.ts` e `E2E/process-escalations.spec.ts` |
| A captura na linha do tempo com o nome da borda e se interrompeu       | Vitest: `BO/shared/process/boundary-timeline-text.spec.ts`, `BO/shared/process/timeline-text.spec.ts`. E2E: os quatro specs                                                                                                                                                                                                                                                        |
| O que a borda retira aparece, com a quantidade de itens do "para cada" | Vitest: `BO/shared/process/boundary-timeline-text.spec.ts`. E2E: `E2E/process-boundary-timer.spec.ts`                                                                                                                                                                                                                                                                              |
| O efeito da atividade automática pode ter ocorrido                     | Vitest: `BO/shared/process/boundary-timeline-text.spec.ts`. E2E: `E2E/process-boundary-timer.spec.ts`                                                                                                                                                                                                                                                                              |
| Cada código novo de validação tem texto no painel                      | seção "Validação: onde cada código aparece"                                                                                                                                                                                                                                                                                                                                        |
| A borda armada aparece na ativação com o vencimento                    | Vitest: `P/viewer/run-step-boundaries.spec.tsx`, `P/execucao/run-boundary.spec.tsx`. E2E: `E2E/process-boundary-timer.spec.ts`                                                                                                                                                                                                                                                     |
| O disparo com borda, gatilho, se interrompeu e o instante previsto     | Vitest: `BO/shared/process/boundary-timeline-text.spec.ts`. E2E: `E2E/process-boundary-timer.spec.ts`                                                                                                                                                                                                                                                                              |
| O incidente perto do teto do histórico tem texto na tela               | Vitest: `BO/shared/process/boundary-incident-text.spec.ts`, `P/intervencoes/incident-resolution-activity.spec.tsx`, `Q/card-run-situation.spec.ts` (`Q` = `BO/app/(painel)/quadro/details`)                                                                                                                                                                                        |
| A captura mostra o código que casou, ou que a borda aceita qualquer um | Vitest: `BO/shared/process/timeline-text.spec.ts`. E2E: `E2E/process-boundary-errors.spec.ts`                                                                                                                                                                                                                                                                                      |
| O fato mostra o nome da mensagem ou do sinal, sem a carga              | Vitest: `BO/shared/process/message-timeline-text.spec.ts`, `BO/shared/process/event-timeline-text.spec.ts`. E2E: `E2E/process-boundary-messages.spec.ts`                                                                                                                                                                                                                           |

"O painel mostra o atraso e a contagem de disparos" (#190) fala do painel "Execução" da pilha de observabilidade (`02-eventos-de-borda.md`, 4.11, "Painel local"), que fica fora de `apps/frontend`: não fiz nada para ele. Na tela, o atraso de um disparo aparece na linha do tempo (D20). O painel não ganhou medida, linha de log nem trace, e nenhuma chamada nova ao BFF: tudo vem nas leituras que a tela já fazia.

## Specs do e2e

| Spec                                    | O que prova                                                                                                                                                                                                          | Só fecha depois da junção                                   |
| --------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| `E2E/process-boundary-events.spec.ts`   | mover o evento pela borda; a tarefa só oferece o que a pessoa aciona; acionar leva ao caminho e fica na linha do tempo; as bordas ativas da etapa e do subprocesso                                                   | a conferência de `boundaries` e `blockBoundaries`           |
| `E2E/process-boundary-timer.spec.ts`    | dois dias sem interromper; repetir cinco vezes; vencer o tempo na simulação; o caminho a mais; a ocorrência 2 de 3; a tarefa retirada com a janela aberta; os itens do "para cada"; o efeito da atividade automática | a de `boundaries`, com `occurrence` e `occurrences` (ciclo) |
| `E2E/process-boundary-errors.spec.ts`   | a captura de erro travada; o código apontado vence a borda de qualquer erro; o código sem dono cai nela; a escalação com o código e "qualquer escalação"                                                             | nada                                                        |
| `E2E/process-boundary-messages.spec.ts` | montar e publicar; a mensagem que interrompe a pessoa; a que não interrompe e continua esperada; o sinal                                                                                                             | nada                                                        |

**Nenhum spec só passa depois da junção**, até onde dá para dizer sem os ter executado. Conferi no OpenAPI do `run` e do `task` da minha base:

- nenhum esquema proíbe membro a mais, então o Ajv aceita `boundaries`, `blockBoundaries`, `occurrence` e `occurrences` sem os conferir; depois da junção ele os confere;
- nenhuma enumeração barra um valor que o falso manda: o `type` do item da linha do tempo é texto livre, e o estado `superseded` da tarefa já existe;
- o corpo dos fatos é `JsonObject`, livre também no contrato novo. **O e2e não confere o corpo de `run.boundary-triggered.v1` nem depois da junção**: quem confere é o teste do `run`, e aqui foi o roteiro da seção "O que rodou".

Os dois specs com "nada" na coluna também recebem `boundaries` nas respostas simuladas, mas não olham para eles.

### Specs antigos do e2e alterados, e por quê

| Spec                                | O que mudou                                                                                                                               | Por quê  |
| ----------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------- | -------- |
| `process-diagram-lines.spec.ts`     | a marca "Exceção acionada" virou "Borda acionada"                                                                                         | D13      |
| `process-editor-acceptance.spec.ts` | "Evento de exceção", "Exceções desta etapa" e "Presa à etapa" viraram "Evento de borda", "Eventos de borda desta etapa" e "Preso à etapa" | D13      |
| `process-editor-operations.spec.ts` | o botão "Adicionar evento de borda"                                                                                                       | D13      |
| `process-editor-reference.spec.ts`  | o botão "Adicionar evento de borda"                                                                                                       | D13      |
| `process-errors.spec.ts`            | o botão "Adicionar evento de borda"                                                                                                       | D13      |
| `process-escalations.spec.ts`       | o botão, e o teste que desmarcava "Interrompe a atividade" agora confere que ela já nasce desmarcada                                      | D13 e D6 |
| `process-run-messages.spec.ts`      | a captura diz ", interrompendo a atividade", e o cancelamento diz a borda                                                                 | D19      |

De `process-boundary-errors.spec.ts`, que é novo, tirei antes de fechar um teste de que o erro capturado não abre intervenção: ele só provava o falso, que não abre nenhuma sozinho. Adiantei essa conferência fora do repositório (seção "O que rodou").

## Testes antigos do painel alterados, e por quê

39 specs antigos mudaram. Os que não estão na tabela só ganharam casos novos.

| Spec                                                                                                                                                                                                                          | O que mudou no que já existia                                                                                                  | Por quê      |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ | ------------ |
| `P/block-picker`, `P/model/block-factory`, `P/properties/block-properties-tasks`, `P/properties/block-actions`, `P/viewer/process-run-viewer`, `P/viewer/run-graph`, `P/viewer/run-step-panel`, `P/simulation-person-answers` | "Evento de exceção" e "Exceção acionada" viraram "Evento de borda" e "Borda acionada"                                          | D13          |
| `P/model/conversion`, `P/model/block-specs`, `P/process-graph`                                                                                                                                                                | quem aceita a borda passou a ser as oito atividades; a posição vale nos quatro lados; o nome do bloco                          | D9, D11, D13 |
| `P/model/exceptions`, `P/model/event-notation`, `P/model/ports`, `P/nodes/element-shape`, `P/nodes/event-node`, `P/viewer/step-details`                                                                                       | o prazo é uma definição `timer`, e não mais `exceptionTrigger: 'timeout'`                                                      | D1 e D3      |
| `P/properties/event-fields`                                                                                                                                                                                                   | **saíram nove casos** dos campos "Gatilho da exceção" e "Tempo limite", que não existem mais, e os de "Interrompe a atividade" | D5           |
| `P/properties/block-properties-errors`, `P/properties/event-definitions`, `P/properties/block-properties-flow`                                                                                                                | saíram os casos de que a borda de prazo não oferece erro e do tempo limite: a borda agora oferece os cinco gatilhos            | D5           |
| `P/model/event-types`, `P/execucao/run-step-states`, `BO/shared/process/incident-wait`                                                                                                                                        | só `import` e amostras reorganizados                                                                                           | casos novos  |
| `P/model/draft-declarations`                                                                                                                                                                                                  | o exemplo do tipo não lido                                                                                                     | item 1       |
| `P/simulation-trail-text`                                                                                                                                                                                                     | "evento de borda" no lugar de "exceção", e a trilha diz quando foi uma pessoa que acionou                                      | D13          |
| `BO/shared/process/timeline-text`, `BO/shared/process/message-timeline-text`                                                                                                                                                  | a captura diz ", interrompendo a atividade"; os dois casos do cancelamento mudaram de spec                                     | D19          |

Onde o que saiu ficou provado: "Interrompe a atividade" em `P/properties/interrupting-field.spec.tsx:47-88`; o formato antigo em `P/model/boundary.spec.ts:72-170`; o cancelamento da atividade em `BO/shared/process/boundary-timeline-text.spec.ts`.

## O que entrou nos arquivos comuns com a outra sessão

As linhas são as dos arquivos como ficaram. **O pedido mandava só acréscimo, e nos três há linha trocada**: nenhum foi reordenado nem reformatado. `P/model/draft-declarations.spec.ts` também teve uma linha trocada (seção "O que rodou").

**Junção simulada às 23:36 de 25/12/2026**, com `git merge-file` em cópias na pasta temporária, contra os arquivos das worktrees como estavam, com o que ainda não tinha commit:

- **`GH-185`** (a branch da entrega): nenhum arquivo do frontend mudou lá desde a minha base. Entra sem conflito.
- **`GH-165`**: 63 arquivos mudaram dos dois lados, e 19 conflitam.
- **`GH-234`** (branch `feat/GH-169-item-structures`): 66 mudaram dos dois lados, e 22 conflitam.
- `declarations.ts`, `draft.ts` e `composite.ts` juntam sem conflito com as duas.

Conflitam com as duas: `E2E/support/execution/run-flow.ts`, `E2E/support/execution/run-scripts.ts`, `E2E/support/run-service/run-handlers.ts`, o `README.md` do painel, `P/execucao/run-situation.tsx`, `P/execucao/run-step-states.spec.ts`, `P/intervencoes/incident-resolution-dialog.tsx`, `P/model/shape-geometry.ts`, `P/nodes/block-ports.tsx`, `P/process-graph.ts`, `P/properties/block-fields.tsx`, `P/properties/block-properties.tsx`, `P/simulation-step.tsx`, `P/viewer/step-details.ts`, `BO/shared/api/run-contract-readers.ts`, `BO/shared/api/run-contract.ts`, `BO/shared/api/run-incident-contract.ts`, `BO/shared/process/incident-text.ts` e `BO/shared/process/timeline-text.ts`. Só com a `GH-234`: `P/model/block-specs.ts`, `P/model/block-specs.spec.ts` e `P/viewer/run-step-panel.tsx`.

Em `P/model/block-specs.ts`, a `GH-234` põe `script-task` na lista de quem aceita a borda. O meu `acceptsExceptions` usa a categoria "atividades" (D9), que já inclui o bloco novo: na junção basta ficar com o meu, e o spec passa de oito para nove atividades. Os outros conflitos não analisei um a um. Junção sem conflito de texto também não prova que compila.

- `P/model/declarations.ts`: novos, `TimerEventDefinition` (`:149`) e `EventTriggerType` (`:169`). Trocadas: a união que se chamava `EventDefinition` agora é `DeclaredEventDefinition` (`:157`), `EventDefinition` é ela mais o tempo (`:163`), `EventDefinitionType` sai da união sem o tempo (`:166`), e `EventCapability.types` é `EventTriggerType[]` (`:177`).
- `P/model/draft.ts`: novo, o `import` de `currentBoundary` (`:8`). Trocada: o `return` do fim de `readNode` passa por ela (`:198`).
- `P/model/composite.ts`: novos, o `import` de `newBoundaryPosition` (`:10`) e `droppedAt?` em `AttachExceptionParams` (`:149`). Trocadas: a posição vem de `newBoundaryPosition` (`:165`), e por isso saíram `EXCEPTION_SPACING` e o `import` de `EXCEPTION_OVERLAP`; `hasTask` virou `owner`; dois comentários dizem "evento de borda".
- Sem mudança: `P/model/draft-declarations.ts`, `P/model/declaration-edits.ts`, `P/definitions/definitions-dialog.tsx`, `P/process-editor.tsx`, `P/editor-dialogs.tsx`, `P/process-workspace.tsx`, `P/model/blocks.ts`, `P/properties/panel-commands.ts` e `P/edit-commands.ts`.

## O que rodou

- **Vitest**: um arquivo por vez, pelo `heavy-run`. Rodaram 170 dos 715 arquivos de teste do painel, e a última rodada de cada um passou. Entre eles estão os 56 novos ou alterados, cada um rodado depois da última edição dele.
- **Um teste antigo falhou e foi ajustado**: `P/model/draft-declarations.spec.ts:317` usava `timer` como exemplo do tipo que o motor não executa e que a leitura descarta. Com o item 1, `timer` passou a ser lido. Troquei só o exemplo, por `outro`; o que o teste protege continua igual. Esse spec nunca tinha rodado neste trabalho, e a falha só apareceu na conferência final.
- **Biome** (`check --write`) nos arquivos de código do frontend novos e alterados, no `README.md` do painel e no `AGENTS.md` do e2e: sem erro, sem aviso e sem ciclo de import.
- **Checagens de texto**: `check-instructions`, `check-floci-only` e `check-legacy-name`, as três `ok`.
- **Conferência do motor simulado, além do que o pedido lista**: um roteiro de Node na pasta temporária da sessão, fora do repositório e do `heavy-run`, de poucos segundos. Ele monta as mesmas execuções dos specs e confere a resposta do `run` simulado contra três contratos (o da minha base, o da branch da entrega e o da worktree do ciclo), os corpos de `run.boundary-triggered.v1` e `task.withdrawn.v1` contra os esquemas de evento, e a simulação contra o contrato do `process`. Passou, e passou de novo às 23:36 com a execução do ciclo já na worktree `GH-185`, depois de o falso deixar de capturar erro na borda que não interrompe (D28). Não abre navegador e não prova a tela.

## O que não rodou

- `typecheck`, `build`, a suíte inteira e o e2e, como o pedido manda. **Os quatro specs novos e os sete alterados nunca foram executados**, e as telas não foram vistas no navegador.
- A cobertura não foi medida: digo quais testes existem, e não a porcentagem.
- 15 arquivos alterados não têm spec com o próprio nome, e nenhum spec os importa direto; só passam pelos specs de quem os usa, e quanto deles é exercitado não foi medido: `P/definitions/reusable-definitions.tsx`; `P/execucao/run-situation.tsx` e `run-wait-marks.ts`; `P/model/block-notation-keywords.ts`; `P/properties/block-fields.tsx`, `block-properties.tsx`, `event-block.ts`, `event-definition-row.tsx` e `event-payload-fields.tsx`; `P/structure-commands.ts`; `P/viewer/run-step-links.tsx`; `Q/step-waiting-text.ts`; `BO/shared/api/process-simulation-values.ts`; `BO/shared/process/error-timeline-text.ts` e `wait-withdrawals.ts`. O novo `BO/shared/api/process-simulation-boundary-contract.ts` é só tipos. Todos já existiam sem spec próprio; soltar o evento da paleta pelo componente do canvas também não: a regra está em `P/use-process-editor.spec.ts`.
- 545 arquivos de teste do painel não rodaram. Neles procurei, por texto, os nomes e os valores que mudaram (o tipo `timer`, `exceptionTrigger`, "exceção", os textos da linha do tempo) e rodei os que pareciam depender deles. Uma falha igual à de cima ainda pode aparecer na suíte. Parte dos 170 passou antes de uma dependência indireta mudar; rodei de novo os mais próximos da borda, e não todos.

## Bloqueios

Nenhum. Nenhuma dependência nova.

## Pontos para quem orquestra

1. Rodar primeiro o `typecheck` do painel e do e2e, depois a suíte do painel, e então os quatro specs novos e os sete alterados do e2e. **Três arquivos comuns com a outra sessão tiveram linha trocada**, e não só acréscimo: `declarations.ts`, `draft.ts` e `composite.ts`. Esses três juntam sem conflito, mas **outros 22 arquivos conflitam com as worktrees da outra sessão** (seção "O que entrou nos arquivos comuns").
2. **A execução do ciclo** está FINAL, mas o retorno dela diz que nada foi compilado nem testado. O que ela pede ao painel está feito (D22). As duas intervenções novas têm teste no painel, e o e2e não as simula. A linha do tempo reconhece a intervenção da repetição pelo começo do id da ativação: hoje ele é `boundary-incident-<n>`, e o painel compara `boundary-` (`CLOCK_ACTIVATION_PREFIX`, `BO/shared/process/boundary-incident-text.ts:9`). Se o serviço mudar esse começo, a constante muda junto.
3. **Edições por script, contra a regra do pedido**: numa sessão anterior deste trabalho, `event-fields.tsx`, `timer-definition-fields.tsx`, `event-definition-row.tsx`, `event-payload-fields.tsx`, `event-block.ts`, `block-events.tsx`, `event-definitions.tsx`, `block-fields.tsx` e `block-properties.tsx` (em `P/properties/`), `P/model/conversion.ts`, `P/model/timer-until.ts`, `P/definitions/reusable-definitions.tsx` e `P/block-catalog-test-kit.ts` foram alterados por script, e não com Edit e Write. Os testes deles passam. Dali em diante, só Edit e Write; o Biome reformata sozinho.
4. **Lacunas do serviço que a tela não resolve**: a borda sem gatilho e que não interrompe só é acionada por uma pessoa, mas vem com `trigger: error`, e a execução mostra "Dispara por um erro"; `RunBoundary` não traz o nome da etapa; a borda não interruptiva que a pessoa aciona não gera fato próprio; o tempo com expressão que falhou não aparece na lista, e a única pista é o `WARN`.
5. **O cartão do quadro não lê o desenho**: diz "Etapa resolvida" quando a pessoa aciona uma borda. O nome dela está na tela da execução (D21).
6. **Arquivos de código acima de 300 linhas**: novo, `P/properties/timer-definition-fields.tsx` 364 (os três modos do tempo e a expressão; dá para separar o ciclo). Já acima e cresceram: `P/model/event-types.ts` 392 (351 antes), `BO/shared/api/process-simulation-contract.ts` 358 (349), `P/model/declarations.ts` 346 (331), `P/properties/block-fields.tsx` 337 (324), `P/intervencoes/incident-resolution-dialog.tsx` 326 (319), `P/process-graph.ts` 324 (317), `P/model/draft.ts` 307 (304), `E2E/support/execution/records.ts` 475 (460) e `E2E/support/execution/process-runs.ts` 407 (403). Passou agora: `BO/shared/api/run-contract-readers.ts` 301 (294).
7. **Avisos de higiene que já existiam**, sem correção: blocos de comentário longos ou densos em `P/viewer/step-details.ts`, `P/execucao/run-step-states.ts`, `P/execucao/run-situation.tsx`, `E2E/support/execution/records.ts` e `E2E/support/execution/run-scripts.ts`.
8. **O nome antigo, "Evento de exceção"**, ficou num comentário de `P/model/blocks.ts:258`, que é arquivo comum, e nos títulos de `P/viewer/run-marks.spec.ts`. Não aparece na tela.

## Arquivos

### Painel (`apps/frontend/backoffice`)

Novos, cada um com o spec ao lado, menos o contrato da simulação, que é só tipos:

- `P/model/`: `iso-time.ts`, `timer-definition.ts`, `boundary.ts`, `boundary-place.ts`
- `P/properties/`: `interrupting-field.tsx`, `timer-definition-fields.tsx`
- `P/`: `simulation-boundary-text.ts`, `simulation-boundary-timers.tsx`
- `P/viewer/`: `document-boundaries.ts`, `run-step-boundaries.tsx`
- `P/execucao/`: `run-decisions.ts`, e o spec `run-boundary.spec.tsx`
- `BO/shared/api/`: `process-simulation-boundary-contract.ts`, `process-simulation-boundary-readers.ts`, `run-boundaries-contract.ts`
- `BO/shared/process/`: `boundary-text.ts`, `boundary-timeline-text.ts`, `boundary-incident-text.ts`

Alterados, com os specs deles:

- `P/`: `block-catalog.ts`, `block-catalog-test-kit.ts`, `process-canvas.tsx`, `process-graph.ts`, `structure-commands.ts`, `use-document-history.ts`, `simulation-run.tsx`, `simulation-step.tsx`, `simulation-step-answers.tsx`, `simulation-step-details.ts`, `simulation-test-kit.ts`, `simulation-trail-text.ts`; só o spec: `block-picker.spec.tsx`, `simulation-person-answers.spec.tsx`, `use-process-editor.spec.ts`
- `P/model/`: `block-notation-keywords.ts`, `block-specs.ts`, `composite.ts`, `conversion.ts`, `declarations.ts`, `draft.ts`, `draft-event-definitions.ts`, `event-data.ts`, `event-notation.ts`, `event-types.ts`, `exceptions.ts`, `ports.ts`, `shape-geometry.ts`, `timer-until.ts`; só o spec: `block-factory.spec.ts`, `draft-declarations.spec.ts`
- `P/nodes/`: `block-ports.tsx`, `element-shape.tsx`, `event-node.tsx`, `exception-links-context.tsx`, `node-details.ts`
- `P/properties/`: `block-actions.tsx`, `block-events.tsx`, `block-fields.tsx`, `block-properties.tsx`, `event-block.ts`, `event-definition-row.tsx`, `event-definitions.tsx`, `event-fields.tsx`, `event-payload-fields.tsx`; só o spec: `block-properties-errors.spec.tsx`, `block-properties-flow.spec.tsx`, `block-properties-tasks.spec.tsx`
- `P/definitions/reusable-definitions.tsx`, `P/intervencoes/incident-resolution-dialog.tsx`; só o spec: `P/intervencoes/incident-resolution-activity.spec.tsx`
- `P/viewer/`: `run-legend.tsx`, `run-marks.ts`, `run-step-links.tsx`, `run-step-panel.tsx`, `run-step-records.tsx`, `step-details.ts`; só o spec: `process-run-viewer.spec.tsx`, `run-graph.spec.ts`
- `P/execucao/`: `run-event-records.ts`, `run-situation.tsx`, `run-step-states.ts`, `run-wait-marks.ts`
- `BO/app/(painel)/quadro/details/`: `step-waiting-text.ts`; só o spec: `card-run-situation.spec.ts`
- `BO/shared/api/`: `process-simulation-contract.ts`, `process-simulation-event-readers.ts`, `process-simulation-readers.ts`, `process-simulation-trail-readers.ts`, `process-simulation-values.ts`, `run-contract.ts`, `run-contract-readers.ts`, `run-incident-contract.ts`
- `BO/shared/process/`: `error-timeline-text.ts`, `event-timeline-text.ts`, `incident-text.ts`, `incident-wait.tsx`, `message-timeline-text.ts`, `process-timeline.tsx`, `step-marks.ts`, `timeline-text.ts`, `wait-withdrawals.ts`
- `BO/scss/_process-editor.scss`, `BO/scss/_process-viewer.scss` e o `README.md` do painel

### E2E (`apps/frontend/backoffice-e2e`)

Novos:

- `E2E/`: `process-boundary-events.spec.ts`, `process-boundary-timer.spec.ts`, `process-boundary-errors.spec.ts`, `process-boundary-messages.spec.ts`
- `E2E/support/`: `process-boundaries.ts`, `run-boundaries-screen.ts`
- `E2E/support/execution/`: `boundary-triggers.ts`, `boundary-listening.ts`, `boundary-firing.ts`, `boundary-signals.ts`, `step-interruption.ts`, `run-boundaries.ts`

Alterados:

- `E2E/`: `process-diagram-lines.spec.ts`, `process-editor-acceptance.spec.ts`, `process-editor-operations.spec.ts`, `process-editor-reference.spec.ts`, `process-errors.spec.ts`, `process-escalations.spec.ts`, `process-run-messages.spec.ts` (o nome "Evento de borda" e o que ele mudou na tela)
- `E2E/support/`: `process-events.ts`, `process-lines-sample.ts`, `process-shapes-sample.ts`, `run-service/run-handlers.ts`, `process-service/node-types.json` (cópia do golden do `process`)
- `E2E/support/execution/`: `collections.ts`, `message-delivery.ts`, `process-runs.ts`, `records.ts`, `run-flow.ts`, `run-scripts.ts`, `step-forms.ts`
- `AGENTS.md` e `.agents/rules/simulated-run.md`

## Contrato da execução

Lido em 25/12/2026, às 21:43 (OpenAPI e esquema) e às 22:05 (retorno), na worktree da execução. O OpenAPI lido nas duas vezes é igual.

### Leitura da execução (`RunResponse`, `apps/backend/run/openapi/openapi.yaml`)

- Esquema novo `RunBoundary`, sem membro obrigatório: `step` (texto), `id` (texto), `name` (texto), `trigger` (`timer`, `message`, `signal`, `error` ou `escalation`), `interrupting` (booleano) e `dueAt` (data e hora ou nulo).
- `RunActivation.boundaries`: lista de `RunBoundary`, não obrigatória.
- `RunResponse.blockBoundaries`: lista de `RunBoundary`, não obrigatória: as bordas do subprocesso desenhado por dentro, que não é etapa em curso e não tem ativação. O `step` é o endereço do bloco.
- `dueAt` só tem valor na borda de tempo. A de tempo cuja expressão falhou não aparece na lista: ela só entra com o relógio correndo (`apps/backend/run/worker/.../in/engine/BoundaryClocks.java`, `armedOn`). A única pista é a linha `WARN` do serviço.
- `trigger` da borda sem definição vem como `error` (`BoundaryClocks.java`, `triggerOf`), então a tela diz "Dispara por um erro" também na borda que só a pessoa aciona.
- No "para cada", as bordas vêm só na ativação do item aberto mais antigo: a falta delas nos outros itens não quer dizer que não há borda.
- A borda de tempo sai da lista quando dispara. A de mensagem, a de sinal e a de escalação que não interrompem continuam.
- As listas são vazias na execução encerrada, na de semântica anterior à 5 e na gravada antes desta entrega.
- Do ciclo, reconferido às 23:36 de 25/12/2026 na worktree `GH-185` e ainda fora da minha base: em `RunBoundary`, `occurrence` (inteiro ou nulo: a ocorrência que o relógio espera) e `occurrences` (inteiro ou nulo: o total, quando o ciclo tem fim); no fato do disparo e no item da linha do tempo, `occurrence` (inteiro, ausente sem ciclo). A borda que interrompe tem `occurrences` igual a 1.
- Incidentes do ciclo, no mesmo contrato: a enumeração `cause` ganhou `timer-not-evaluated` (só aceita `skip`) e `history-limit` (só aceita `retry`). Os dois vêm com `detail`, numa ativação própria (`boundary-incident-<n>`), e a atividade segue aberta. As duas causas já estão em `BO/shared/api/run-incident-contract.ts` e nos textos (D22).

### Linha do tempo

| Fato                                            | O que muda                            | Corpo                                                                                                                                                                             |
| ----------------------------------------------- | ------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `run.boundary-triggered.v1`                     | novo, só no disparo por tempo         | `runId`, `step`, `stepName`, `exception`, `exceptionName`, `trigger` (`timer`), `interrupting`, `dueAt`, `firedAt`, `cancelledItems`: todos obrigatórios, e nenhum outro é aceito |
| `run.activity-cancelled.v1`                     | sai por qualquer borda que interrompe | `runId`, `activationId`, `step`, `stepName`, `activityTitle`, `exception`, `exceptionName`, `trigger`, e `messageName` só quando foi mensagem                                     |
| `run.error-caught.v1`                           | campo novo                            | `anyCode`: a borda aceita qualquer código                                                                                                                                         |
| `run.escalation-caught.v1`                      | campo novo                            | `anyCode`, junto de `interrupting`                                                                                                                                                |
| `run.signal-caught.v1`, `run.message-caught.v1` | nada                                  | já levam o nome, a borda e `interrupting`                                                                                                                                         |

- `dueAt` pode ser anterior à ativação; `firedAt` é anterior ao registro quando a execução estava pausada.
- O registro antigo não tem `anyCode` nem, no cancelamento, `exception`, `exceptionName` e `trigger`.
- A borda que interrompe uma atividade automática pede o cancelamento e segue sem esperar: a chamada pode já ter saído.
