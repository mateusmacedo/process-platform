# Retorno: eventos intermediários e eventos de fim, painel e e2e

Situação: FINAL

Issues: #208, #209, #210, #211, #215, #216, #217, #218, #220 e #221. Base: `957b9980`. Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `E2E` = `apps/frontend/backoffice-e2e/src`.

**Nada foi compilado nem testado.** Rodou só o Biome (`check --write`) nos arquivos alterados. Tudo o que esta página diz que a tela faz foi conferido lendo o código, e não vendo a tela.

## Andamento por item do pedido

| Item                 | Código                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   | Teste                            |
| -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------- |
| 0. O que já existia  | tabela abaixo                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | não se aplica                    |
| 1. Não perder dado   | escrito: `P/model/{flow-timer,draft,draft-event-definitions,conversion,declarations}.ts`                                                                                                                                                                                                                                                                                                                                                                                                 | escrito, não rodado              |
| 2. Paleta e notação  | escrito: `P/model/{library-blocks,event-notation,event-types,block-notation,ports}.ts`, `P/{block-symbol,block-palette,block-picker,block-catalog-entry}.tsx`, `P/block-catalog.ts`, `P/nodes/node-details.ts`                                                                                                                                                                                                                                                                           | escrito, não rodado              |
| 3. Propriedades      | escrito: `P/properties/{event-definitions,event-definition-row,timer-definition-fields,end-effect,outcome-fields,wait-deadline-field}.tsx` e `timer-texts.ts`                                                                                                                                                                                                                                                                                                                            | escrito, não rodado              |
| 4. Validação         | escrito: junto do campo e na lista do processo                                                                                                                                                                                                                                                                                                                                                                                                                                           | escrito, não rodado              |
| 5. Simulação         | escrito: `BO/shared/api/process-simulation-flow-{contract,readers}.ts`, `BO/shared/process/termination-text.ts`, `P/simulation-flow-time.tsx`, `P/simulation-{trail-text.ts,step-details.ts,step.tsx}`                                                                                                                                                                                                                                                                                   | escrito, não rodado              |
| 6. Execução          | escrito: `BO/shared/process/{termination-timeline-text,timeline-text,wait-withdrawals,activity-text,boundary-timeline-text,step-marks}.ts`, `BO/shared/api/run-contract{,-readers}.ts`, `P/execucao/{run-closing-records,run-event-records,run-decisions,run-step-states,run-wait-marks,run-texts}.ts`, `P/execucao/run-situation.tsx`, `P/viewer/{run-step-records.tsx,run-step-timers.tsx,run-step-panel.tsx,step-details.ts}`, `BO/app/(painel)/quadro/details/card-run-situation.ts` | escrito, não rodado              |
| 7. E2E               | escrito: 2 specs novos, com 10 testes                                                                                                                                                                                                                                                                                                                                                                                                                                                    | não rodado                       |
| 8. Testes de unidade | com cada item                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | não rodado; cobertura não medida |

## O que já existia na tela (base `957b9980`)

As linhas desta tabela são as da base; as das seções seguintes são as da worktree.

| Evento                                         | Onde já existia                                                                                                                 | O que faltava                                                                                                                                            |
| ---------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Mensagem, sinal e escalação no "Lançar evento" | `P/properties/event-definitions.tsx:115`, `P/model/event-notation.ts:60` (marcador cheio)                                       | nada nas propriedades; o marco sem gatilho não aparecia no cartão nem tinha texto próprio                                                                |
| Marco (None) no "Lançar evento"                | campo "Marco do quadro", `P/properties/milestone-field.tsx:8`                                                                   | dizer, no bloco sem gatilho, que ele só registra o marco; mostrar o marco no cartão                                                                      |
| Mensagem e sinal no "Aguardar evento"          | `P/properties/event-definitions.tsx:115`, `P/model/event-notation.ts:158`                                                       | o erro de publicação do bloco sem evento; a espera com prazo marcada como adaptação (4.D07)                                                              |
| Tempo no "Aguardar evento"                     | nada: o tipo era desenhado como sinal (`P/model/event-notation.ts:174`)                                                         | o símbolo, o editor, o prazo e os outros gatilhos que saem com ele                                                                                       |
| Temporizador                                   | só o formato antigo: `P/properties/event-fields.tsx:70` e `:116`, `P/nodes/node-details.ts:129`, `P/model/block-factory.ts:100` | a definição de tempo com data, duração ou repetição, com o editor da borda (`P/properties/timer-definition-fields.tsx:311`); a leitura do formato antigo |
| O bloco Temporizador no catálogo               | `P/block-catalog.ts:47` só reconhecia quem tem `eventInputs` ou `eventOutputs`, e o `timer` não tem nenhum dos dois             | dar ao bloco o papel de captura                                                                                                                          |
| Mensagem, sinal, erro e escalação no Fim       | `P/properties/event-definitions.tsx:115`, `P/model/event-notation.ts:50`                                                        | o raio do erro estava vazado no Fim, e o lançamento é cheio (D19)                                                                                        |
| Término no Fim                                 | nada: a definição era descartada na leitura (`P/model/draft-event-definitions.ts:44`)                                           | tudo                                                                                                                                                     |
| Desfecho do Fim                                | `P/properties/block-fields.tsx` (campo `outcome`)                                                                               | dizer que vale o do último Fim alcançado e que o de término decide na hora                                                                               |
| Simulação do tempo e do sinal                  | `P/simulation-step-answers.tsx:58` e `:84`                                                                                      | o tempo da definição (`times.timer`), o tempo não calculado e o término                                                                                  |
| Efeitos da simulação                           | `BO/shared/api/process-simulation-contract.ts:239` e o leitor, que descarta tipo desconhecido                                   | `scope-terminated`                                                                                                                                       |
| Encerramento da execução                       | `BO/shared/process/timeline-text.ts:79`, `BO/shared/api/run-contract.ts:96`                                                     | o término: quem encerrou, o que saiu e o aviso do efeito possível                                                                                        |
| Retirada da tarefa e da espera                 | `BO/shared/process/activity-text.ts:74`, `BO/shared/process/wait-withdrawals.ts:3`                                              | o motivo `terminated`                                                                                                                                    |

## Decisões

### D1. O tempo antigo do Temporizador vira definição na leitura

- **Opções**: (a) converter na leitura, como a borda; (b) deixar o formato antigo na tela até a pessoa trocar.
- **Escolhida**: (a), em `P/model/flow-timer.ts:44`, chamada por `P/model/draft.ts:199`.
- **Por quê**: o desenho e a issue pedem a conversão, e a borda já faz assim. O comportamento não muda: a duração vira a mesma duração, e a data passa como está, porque o `process` lê em UTC a data sem fuso nos dois formatos. Com os dois formatos juntos vale a definição, que é a que o `process` executa. O id sai do bloco (`<bloco>-timer`), para o mesmo desenho dar sempre o mesmo texto, e a conversão não conta como ajuste do rascunho.
- **Fonte**: `plans/backend/13-partes/04-eventos-intermediarios.md:295`, issue #211, D3 de `retorno-borda-painel.md`, `FieldRules.java` (`timerModeIssues`, `untilIssues`), `IsoTime.java:24,51,61`, `CalendarText.java:88-92`.
- **A conferir**: o aviso `until-without-offset` só existe no formato antigo; depois da conversão ele não aparece mais.

### D2. O prazo da espera não vira definição

- **Opções**: (a) manter o campo `deadline`; (b) converter numa definição de tempo.
- **Escolhida**: (a).
- **Por quê**: o prazo abre a saída "Prazo expirado", que a definição de tempo não tem. A notação marca a espera com prazo como própria da plataforma.
- **Fonte**: 4.D07 do desenho e do pedido.

### D3. "Fim com término" é um bloco pronto, e não um tipo novo

- **Opções**: (a) um tipo novo de bloco; (b) uma entrada da biblioteca que insere o tipo `end` já com a definição `terminate`; (c) só a opção nas propriedades do Fim.
- **Escolhida**: (b), e a opção nas propriedades.
- **Por quê**: o desenho pede o bloco pronto na biblioteca, e o catálogo do serviço não tem tipo novo. A entrada só aparece quando o serviço aceita `terminate` no Fim.
- **Fonte**: `plans/backend/13-partes/05-eventos-de-fim.md:334`, `apps/backend/process/src/test/resources/node-types.json`.

### D4. O raio do Fim de erro passou a cheio

- **Opções**: (a) manter vazado; (b) cheio, com desenho próprio.
- **Escolhida**: (b).
- **Por quê**: no BPMN o lançamento é cheio e a captura é vazada; os outros marcadores do Fim já seguiam.
- **Fonte**: 4.D19.

### D5. O editor de tempo da borda serve também ao fluxo

- **Opções**: (a) um editor próprio para o Temporizador e a espera; (b) o mesmo editor, com os textos de cada lugar.
- **Escolhida**: (b), com os textos em `P/properties/timer-texts.ts`.
- **Por quê**: o problema é o mesmo (uma data, uma duração ou uma repetição); muda só o que a contagem começa a contar e o fato de a repetição vencer uma vez só no meio do fluxo. Os campos antigos saíram da tela, porque a leitura já os converte (D1). "Parar depois de um número de vezes" continua no ciclo do fluxo, com a explicação de que ali ele vence uma vez.
- **Fonte**: `P/properties/timer-definition-fields.tsx`, `packages/process-graph/README.md`.

### D6. O tempo na espera apaga o prazo no mesmo passo e não divide o bloco com outro gatilho

- **Opções**: (a) apagar os outros gatilhos ao escolher o tempo; (b) só oferecer o tempo quando não há outro gatilho, com o aviso do que fazer; (c) deixar escolher e mostrar o erro.
- **Escolhida**: (b) para os gatilhos; o prazo sai junto com a escolha do tempo, num passo só do desfazer.
- **Por quê**: apagar um gatilho em silêncio perderia a mensagem ou o sinal e a chave dos dados dele. O prazo é outro tempo, trocado por este. Um desenho que chega com os dois mostra o problema junto do campo, que fica na tela para ser apagado.
- **Fonte**: `FlowCatchRules.java:66-87`.

### D7. A lista do Fim se chama "Resultados do fim" e diz o efeito de cada um

- **Opções**: (a) manter "Eventos lançados"; (b) o nome do desenho, com uma frase por resultado.
- **Escolhida**: (b).
- **Por quê**: é o texto do desenho, e quem monta o processo precisa saber o que o erro, a escalação e o término encerram antes de publicar.
- **Fonte**: `plans/backend/13-partes/05-eventos-de-fim.md:329-339`, ADR 0057, `packages/process-graph/README.md:129`.

### D8. Na execução, a espera de tempo que ficou com uma pessoa é avisada com os dois motivos possíveis

- **Opções**: (a) só a simulação avisa; (b) o painel da etapa avisa, com os dois motivos possíveis; (c) ler a semântica da versão para dizer o motivo exato.
- **Escolhida**: (b): "Esta espera ficou com uma pessoa: não deu para calcular o tempo dela, ou a versão do processo é antiga." (`P/viewer/run-step-timers.tsx:9`).
- **Por quê**: o pedido manda a execução também dizer. O `run` entrega a etapa com `waiting: "person"` sem o motivo, e a versão publicada antes da semântica 2 também deixa a espera com uma pessoa (`BO/shared/process/task-kind-text.ts:20`). Afirmar um motivo só seria falso em um dos casos. O campo `semantics` existe na versão (`apps/backend/process/openapi/openapi.yaml:1811`), mas o painel não o lê hoje.
- **Fonte**: seção "O tempo no fluxo" e D12 de `retorno-fluxo-e-fins-execucao.md`. O valor `person` foi conferido no código: `RunStepClocks.java` (`arm`) devolve `PERSON` quando o tempo não se calcula, e o `timerDueAt` do `InterpreterWorkflow.java` (worktree da execução) abre essa etapa como tarefa de pessoa.

### D9. Na simulação, o aviso sai de quem a etapa espera

- **Opções**: (a) ler o problema `timer-not-evaluated` da resposta; (b) deduzir: `timer` ou `wait-event` com `waiting: "person"`.
- **Escolhida**: (b), em `P/simulation-flow-time.tsx:21`; o problema também aparece na lista "Problemas da simulação", com o texto do serviço.
- **Por quê**: a frase fica junto da etapa que a pessoa vai concluir.
- **Fonte**: seção "Simulação" do retorno do núcleo; `RunStep.java:180-201` (`waiting`): sem relógio, o `wait-event` sai como `message` e o `timer` como `time`, e só `RunStepClocks.java` (`arm`, `leftToPerson`) os entrega a uma pessoa.

### D10. As mesmas palavras do término na simulação, na linha do tempo e no diagrama

- **Opções**: (a) um texto por tela; (b) um módulo só.
- **Escolhida**: (b), em `BO/shared/process/termination-text.ts:46,66,71`.
- **Por quê**: a pessoa lê na execução o que já leu ao simular. O aviso "o efeito dela pode ter ocorrido" só aparece com atividade cancelada.
- **Fonte**: Telas 5.10 do desenho; contrato da execução, item 2.

### D11. "O tempo venceu" e "encerrada por um Fim com término" juntam dois fatos

- **Opções**: (a) dizer só o que o fato traz; (b) casar o fato, pela ativação, com o que a abriu.
- **Escolhida**: (b), em `P/execucao/run-closing-records.ts`.
- **Por quê**: `run.step-decided.v1` não diz que foi o relógio, e o fato da retirada não traz o nome da etapa.
- **Limite**: a etapa que se abriu antes da parte carregada da linha do tempo fica sem o registro no diagrama; a linha do tempo continua dizendo a retirada.
- **Fonte**: contrato da execução, itens 3 e 4.

### D12. A definição reutilizável de tempo ou de término é lida, mostrada e referida, mas não criada em "Definições"

- **Opções**: (a) criar e editar também na janela de definições; (b) só preservar e referir.
- **Escolhida**: (b).
- **Por quê**: nem o tempo nem o término referem uma declaração; escritos no bloco dizem o mesmo. A janela é da outra sessão. O que chega é preservado.
- **Fonte**: `P/model/declarations.ts:156`; lista de arquivos comuns do pedido.

### D13. O Temporizador antigo incompleto não ganha um tempo inventado

- **Opções**: (a) preencher com um padrão; (b) manter a falta visível.
- **Escolhida**: (b): com `timerMode` e sem valor, vira definição sem tempo (`timer-without-time`); sem campo nenhum, fica como está (`missing-duration`).
- **Por quê**: preencher faria publicar um prazo que ninguém escolheu.
- **Fonte**: `P/model/flow-timer.ts:17,31`.

### D14. No e2e, o término é pedido pelo teste e vale só na raiz

- **Opções**: (a) o e2e interpreta o desenho até o Fim; (b) o teste pede `runs.terminate(...)`, ou o roteiro acaba com `termination`.
- **Escolhida**: (b).
- **Por quê**: o `run` do e2e segue roteiros, e não o desenho. O término que encontra marco, filha ou incidente abertos falha com um erro que diz que o e2e não o simula. O término de subprocesso é provado só nos testes de unidade.
- **Fonte**: `apps/frontend/backoffice-e2e/.agents/rules/simulated-run.md` (tópico novo "Fim com término").

### D15. O tempo da simulação é um campo opcional no contrato do painel

- **Opções**: (a) `times.timer` obrigatório, com `null` quando falta; (b) opcional.
- **Escolhida**: (b), em `BO/shared/api/process-simulation-contract.ts:296`.
- **Por quê**: a resposta que não traz o campo continua lida como antes, e as amostras dos testes que já existiam não mudam.
- **Fonte**: seção "Simulação" do retorno do núcleo.

### D16. "Temporizador retirado" só diz o motivo no término

- **Opções**: (a) dizer o motivo em toda retirada; (b) só no término.
- **Escolhida**: (b), em `BO/shared/process/timeline-text.ts:133`.
- **Por quê**: nos outros motivos, o fato da borda ou da etapa já diz o que houve, e o texto que a tela mostra hoje continua igual.
- **Fonte**: `BO/shared/process/timeline-text.spec.ts:200`, que já prova o texto curto.

### D17. O papel de captura do Temporizador sai dos tipos de evento que ele aceita

- **Opções**: (a) uma exceção pelo nome `timer`; (b) deduzir: quem só aceita tempo captura.
- **Escolhida**: (b), em `P/block-catalog.ts:62`.
- **Por quê**: o catálogo do serviço não tem um campo com o sentido do evento, e o tempo nunca é lançado. O tipo de bloco sem nenhum evento conhecido continua sem papel (`P/block-catalog.ts:71`).
- **Fonte**: `apps/backend/process/src/test/resources/node-types.json`; `P/block-catalog.spec.ts:99`.

## Como cada recurso é usado

| Recurso                            | Tela                                                                                                                                                                                                         |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Marco                              | "Lançar evento" sem gatilho, campo "Marco do quadro"; o cartão mostra "Marco: ..." (`P/nodes/node-details.ts:139`), e as propriedades dizem que o bloco é um marco (`P/properties/event-definitions.tsx:69`) |
| Tempo no fluxo                     | Temporizador, ou "Aguardar evento" com "Adicionar tempo": data, duração ou repetição, sem ISO 8601 digitado; o cartão mostra "Espera 2 dias" (`P/nodes/node-details.ts:155`)                                 |
| Mensagem e sinal no fluxo e no Fim | a lista de definições que já existia, com a declaração e os dados                                                                                                                                            |
| Fim com término                    | biblioteca, "Fim com término" (`P/model/library-blocks.ts:42`), ou "Encerrar tudo" nas propriedades do Fim                                                                                                   |
| O que cada Fim faz                 | uma frase por resultado em `P/properties/end-effect.tsx:5-13`; a do término diz o que ele encerra e o que ele não desfaz                                                                                     |
| Qual desfecho vale                 | "vale o desfecho do último que chegar" e, com término, que o dele vale na hora (`P/properties/outcome-fields.tsx`)                                                                                           |
| Simular                            | "Prazo vencido" na etapa de tempo; a trilha diz o término e o que ele encerrou (`P/simulation-trail-text.ts:151,220`)                                                                                        |
| Acompanhar                         | página da execução: "Encerrada por término" (`P/execucao/run-texts.ts:58`), linha do tempo e painel da etapa; no cartão do quadro, "Um Fim com término encerrou o processo" (`card-run-situation.ts:103`)    |

## Validação: onde cada código aparece

| Código                                                                                                   | Onde aparece                                                           | Teste                                                                                           |
| -------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| `missing-end`                                                                                            | problemas do processo inteiro, com o texto do serviço; impede publicar | `P/validation-issues.spec.ts:188`, `E2E/process-flow-events.spec.ts:144`                        |
| `missing-event-definition`                                                                               | na lista de eventos do bloco (`P/properties/event-definitions.tsx:39`) | `P/properties/block-properties-flow-events.spec.tsx:229`, `E2E/process-flow-events.spec.ts:174` |
| `missing-duration`                                                                                       | na lista de eventos do Temporizador (`event-definitions.tsx:40`)       | `block-properties-flow-events.spec.tsx:210`                                                     |
| `conflicting-deadline`                                                                                   | no campo do prazo (`P/properties/wait-deadline-field.tsx:10`)          | `block-properties-flow-events.spec.tsx:303`                                                     |
| `conflicting-timer-field`, `timer-with-other-events`, `repeated-timer-definition` e `timer-without-time` | no campo do tempo (`P/properties/timer-definition-fields.tsx:40-44`)   | `P/properties/timer-definition-fields.spec.tsx:334,352,368`                                     |
| `timer-not-evaluated` (simulação)                                                                        | "Problemas da simulação" e o aviso na etapa                            | `P/simulation-flow-time.spec.tsx`, `E2E/process-flow-events.spec.ts:235`                        |

O texto de cada código é o do serviço. Nenhum texto novo por código de erro HTTP foi escrito, e por isso o código do atendimento de `supportedText` não é tocado.

## Requisitos das fatias na camada do painel

A coluna de requisitos vem das fatias do desenho. A cobertura de cada requisito pelo motor não foi conferida aqui.

| Requisitos                                                                                             | O que a tela faz                                                                                                                    | Arquivo                                                                                             |
| ------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| I1: 01:01-234 a 237, 583, 587, 601; 02:02-143, 154; 10:10-192, 194, 197, 198, 206; 11:11-003, 059, 062 | marco e escalação no "Lançar evento"; o bloco sem evento com o erro                                                                 | `P/properties/event-definitions.tsx`, `P/nodes/node-details.ts`                                     |
| I2: 01:01-185 a 192, 389 a 400; 10:10-195, 320                                                         | mensagem capturada e lançada, com dados; o símbolo vazado ou cheio                                                                  | `P/model/event-notation.ts`, `P/properties/event-definition-row.tsx`                                |
| I3: 01:01-242 a 249, 592                                                                               | sinal capturado e lançado                                                                                                           | os mesmos                                                                                           |
| I4: 01:01-204 a 207, 401 a 404, 472 a 474, 585, 671, 672; 10:10-204; 11:11-074 a 077, 079 a 083        | tempo por data, duração ou repetição, com um valor só; leitura do formato antigo; vencimento e tempo não calculado                  | `P/model/flow-timer.ts`, `P/properties/timer-definition-fields.tsx`, `P/viewer/run-step-timers.tsx` |
| T1: 01:01-126 a 129, 470, 471, 593; 08:08-211; 10:10-016, 171, 315; 11:11-073, 126, 198                | Fim com término: biblioteca, símbolo, efeito, simulação, linha do tempo, diagrama, cartão                                           | `P/model/library-blocks.ts`, `BO/shared/process/termination-{text,timeline-text}.ts`                |
| T2: 01:01-118 a 121, 382 a 387; 10:10-004, 040, 156                                                    | mensagem no Fim, com dados; com dois resultados, a ordem e a entrada vazia do término (`block-properties-flow-events.spec.tsx:114`) | `P/properties/event-definitions.tsx`, `P/model/event-types.ts`                                      |
| T3: 01:01-181 a 184, 224 a 227, 238 a 241; 02:02-142, 153; 10:10-170                                   | erro, escalação e sinal no Fim, com o efeito de cada um e o raio cheio                                                              | `P/properties/end-effect.tsx`, `P/block-symbol.tsx`                                                 |
| T5: 01:01-111 a 113, 324 a 326, 600; 10:10-043, 143, 144, 146, 147, 150 a 152, 154, 176                | Fim sem resultado e o código `missing-end`; **10:10-148 e 149 não são construídos**, como o pedido manda                            | `P/properties/outcome-fields.tsx`                                                                   |
| T6: 10:10-313; 11:11-200, 201                                                                          | o nível que o término encerrou, na raiz ou no subprocesso                                                                           | `BO/shared/process/termination-text.ts:71`                                                          |

## Critérios de aceite do painel

| Critério                                                                                                 | Prova (escrita, não rodada)                                                                                                                                                                                               |
| -------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| I1: a passagem pelo evento sem gatilho e sem marco aparece na execução                                   | o diagrama a marca por `stepStates`, sem campo novo (contrato da execução, item 5): `P/execucao/run-closing-records.spec.ts:169`                                                                                          |
| Cada código novo com texto na tela e teste                                                               | tabela de validação acima                                                                                                                                                                                                 |
| T1: o fato com o Fim, o nível e as contagens, e cada retirada com `terminated`, com texto e teste        | `BO/shared/process/termination-timeline-text.spec.ts:30,36,64,81,130`, `P/execucao/run-closing-records.spec.ts:78,133`, `E2E/process-terminate.spec.ts:43`                                                                |
| T1: a retirada por término em cada espera (tarefa, tempo, sinal, mensagem, filha, atividade e incidente) | `BO/shared/process/termination-timeline-text.spec.ts:99,130`; na caixa de tarefas, `E2E/process-terminate.spec.ts:88`. A API do `task` não devolve o motivo da retirada: a tarefa só fica `superseded`, que a tela já lia |
| T5: o nível sem Início e sem Fim encerra com "Concluído", e "Caminho sem continuação" não muda           | nenhum código novo: a tela mostra o rótulo que o serviço dá. `P/execucao/run-texts.spec.ts:154` prova os dois na situação da execução, e `BO/shared/process/termination-timeline-text.spec.ts:160`, na linha do tempo     |
| Formato antigo abre e grava sem mudar de comportamento (D07)                                             | `P/model/flow-timer.spec.ts`                                                                                                                                                                                              |
| O tempo que não se calcula é dito na simulação e na execução                                             | `P/simulation-flow-time.spec.tsx`, `P/viewer/run-step-panel.spec.tsx` (bloco "temporizador"), `P/execucao/run-wait-marks.spec.ts`                                                                                         |

**Observabilidade**: o painel não tem rota nem chamada nova. O que a pessoa vê é a linha do tempo, com um texto para cada fato e cada motivo novos. Os logs, as medidas e os traces são do `run` e do `process`.

## Specs do e2e

**Novos**

- `E2E/process-flow-events.spec.ts`: o processo com marco, tempo, mensagem e término é montado pela tela, validado, simulado, publicado e acompanhado até acabar (`:56`); o cartão e o rascunho de cada bloco (`:116`); `missing-end` (`:144`); espera sem evento (`:174`); término na simulação (`:215`); tempo não calculado (`:235`).
- `E2E/process-terminate.spec.ts`: a linha do tempo do término com três caminhos abertos (`:43`); a etapa retirada no diagrama (`:71`); a tarefa que sai da caixa de tarefas (`:88`); o aviso no cartão (`:106`).

**Antigos alterados, e por quê**

- `process-editor-toolbar.spec.ts` e `process-activities.spec.ts`: `exact: true` em "Inserir Fim" e em `Inserir <tipo>`, porque agora existe "Inserir Fim com término".
- `process-approval-fields.spec.ts`: `/^Fim/` virou `/^Fim Encerra o caminho/`, porque o seletor também oferece o Fim com término.

## Testes antigos do painel alterados, e por quê

| Spec                                            | O que mudou                                                                                                                                                                                                                                                                        |
| ----------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `P/properties/event-fields.spec.tsx`            | saíram os casos dos campos antigos do Temporizador e do prazo (tipo de espera, duração, data e horário), que não existem mais (D5). O tempo e o prazo são provados em `timer-definition-fields.spec.tsx` (a data sem fuso, em `:311`) e em `block-properties-flow-events.spec.tsx` |
| `P/properties/block-properties-flow.spec.tsx`   | saiu "mostra só o campo do modo escolhido no temporizador", pelo mesmo motivo                                                                                                                                                                                                      |
| `P/properties/block-properties-errors.spec.tsx` | "Eventos lançados" virou "Resultados do fim" no Fim (D7)                                                                                                                                                                                                                           |
| `P/properties/block-events.spec.tsx`            | a busca dos botões "Adicionar", porque há gatilho novo                                                                                                                                                                                                                             |
| `P/nodes/node-details.spec.ts`                  | "Até 01/12/2026 às 09:00" virou o texto da definição de tempo                                                                                                                                                                                                                      |
| `P/model/block-factory.spec.ts`                 | o padrão do Temporizador é uma definição de tempo                                                                                                                                                                                                                                  |
| os demais specs da lista "alterados"            | só casos novos                                                                                                                                                                                                                                                                     |

## O que entrou nos arquivos comuns com a outra sessão

Nem tudo é só acréscimo: algumas linhas foram trocadas, porque o tipo que elas usam mudou.

| Arquivo                                                                | O que entrou                                                        | Linhas trocadas                                                                               |
| ---------------------------------------------------------------------- | ------------------------------------------------------------------- | --------------------------------------------------------------------------------------------- |
| `P/model/declarations.ts`                                              | `TerminateEventDefinition` (`:164`)                                 | a união `EventDefinition` e o comentário do tipo de gatilho                                   |
| `P/model/draft.ts`                                                     | o import de `currentTimer`                                          | o `return` de `readNode`, embrulhado em `currentTimer(...)` (`:199`)                          |
| `P/process-editor.tsx`                                                 | o import de `LibraryChoice`                                         | `BlockKind` virou `LibraryChoice` em 2 assinaturas, e saiu do import                          |
| `P/editor-dialogs.tsx`                                                 | o import de `LibraryChoice`                                         | `BlockKind` virou `LibraryChoice` em 1 campo, e o import dele saiu                            |
| `P/edit-commands.ts`                                                   | o import de `LibraryChoice`                                         | `BlockKind` virou `LibraryChoice` em 1 campo, e saiu do import                                |
| `P/model/block-specs.ts`                                               | nada                                                                | a frase de ajuda (`hint`) de 4 blocos: "Aguardar evento", "Lançar evento", Temporizador e Fim |
| `P/execucao/run-situation.tsx`                                         | `timers` e o import                                                 | a chamada de `runTimelineText`                                                                |
| `E2E/support/execution/run-flow.ts`                                    | `termination` no fechamento                                         | a leitura do roteiro e a desestruturação em `closeRun`                                        |
| `E2E/support/execution/run-scripts.ts` e `run-service/run-handlers.ts` | `termination`, opcional no roteiro e `null` na resposta sem término | nenhuma                                                                                       |

Não foram tocados: `composite.ts`, `draft-declarations.ts`, `declaration-edits.ts`, `definitions-dialog.tsx`, `process-workspace.tsx`, `blocks.ts`, `panel-commands.ts`, `run-step-states.spec.ts` e o README do painel.

## O que rodou

- Biome `check --write` nos arquivos alterados, com o binário do checkout principal: 119 arquivos na última rodada, sem erro.

## O que não rodou

- `tsc`, build, Vitest, e2e, `check-instructions` (a rule `simulated-run.md` do e2e mudou) e a medida de cobertura.
- Nenhuma tela foi vista no navegador.

**Rodar primeiro**

1. `typecheck` do painel e do e2e.
2. Vitest: `P/model/{flow-timer,library-blocks,timer-definition}.spec.ts`, `P/properties/block-properties-flow-events.spec.tsx`, `P/viewer/{step-details.spec.ts,run-step-panel.spec.tsx}`, `P/execucao/{run-wait-marks,run-closing-records}.spec.ts`, `BO/shared/api/process-simulation-flow-readers.spec.ts`, `BO/shared/process/termination-*.spec.ts`, `P/process-editor.spec.tsx`.
3. E2E: `process-flow-events`, `process-terminate`, `process-approval-fields`, `process-editor-toolbar`, `process-activities`, `process-node-catalog` e `process-run-timer`.
4. `node tools/ai/check-instructions.mjs`.

O teste mais arriscado é `E2E/process-flow-events.spec.ts:56`: ele insere três blocos pela tela e depende do "Layout automático" e do "Ajustar à tela" para deixar cada conexão clicável. O `:116` prova a mesma montagem sozinha, e ajuda a separar a causa.

## Bloqueios

Nenhum. Nenhuma dependência nova.

## Pontos para quem orquestra

1. **Qual item do "para cada" terminou (#221)**: `run.scope-terminated.v1` traz o subprocesso e as contagens, e não a posição do item. O desenho deixa o índice para a parte 10 (`05-eventos-de-fim.md:424`). A tela não diz qual foi.
2. **Motivo da espera entregue a uma pessoa (D8)**: se o `run` mandar o motivo, ou o painel passar a ler a `semantics` da versão, a frase pode dizer um motivo só.
3. **Aviso `until-without-offset` (D1)**: deixa de aparecer no rascunho aberto pelo painel, porque o formato antigo é convertido.
4. **Contrato da execução**: conferido às 03:41 de 26/12, com o retorno dela ainda PARCIAL (gravado às 03:34). Se `termination`, `run.scope-terminated.v1` ou o motivo `terminated` mudarem, os pontos a rever são `BO/shared/api/run-contract-readers.ts:139`, `BO/shared/process/termination-timeline-text.ts` e `BO/shared/process/wait-withdrawals.ts:6`. O OpenAPI do `run` desta base não tem `closing.termination`; o esquema gerado não fecha campo extra, e o e2e aceita o membro mesmo antes de a execução entrar, mas só o confere de fato depois dela.
5. **Forma de editar**: o pedido manda editar com Edit e Write. Parte dos arquivos dos itens 1 a 7 foi alterada por script Python, em sessões anteriores e no começo desta.
6. **Tamanho de arquivo**: passam da referência de 300 linhas `P/model/event-types.ts` (429), `P/model/event-data.ts` (391), `P/model/conversion.ts` (362), `P/model/declarations.ts` (354), `P/properties/timer-definition-fields.tsx` (348), `P/process-editor.tsx` (328), `P/properties/block-fields.tsx` (310) e `P/model/draft.ts` (310), além de `BO/shared/api/process-simulation-contract.ts` (365), `BO/shared/process/timeline-text.ts` (317) e `BO/shared/api/run-contract-readers.ts` (310). No e2e, `support/execution/records.ts` (484), `process-runs.ts` (416) e `run-flow.ts` (305). Não os dividi.
7. **Avisos do gancho de comentários**, em trechos anteriores a este trabalho e não alterados: `P/execucao/run-step-states.ts:198` (bloco de 7 linhas) e `P/viewer/step-details.ts:32` (densidade).
8. **Término durante a espera de tempo**: não tem e2e. O texto da retirada é provado em `BO/shared/process/termination-timeline-text.spec.ts:105`, e a etapa no diagrama, em `P/execucao/run-closing-records.spec.ts:151`.

## Arquivos

**Painel, novos**

- `P/model/`: `flow-timer.ts`, `flow-timer.spec.ts`, `library-blocks.ts`, `library-blocks.spec.ts`
- `P/properties/`: `end-effect.tsx`, `outcome-fields.tsx`, `timer-texts.ts`, `wait-deadline-field.tsx`, `block-properties-flow-events.spec.tsx`
- `P/`: `simulation-flow-time.tsx`, `simulation-flow-time.spec.tsx`
- `P/execucao/`: `run-closing-records.ts`, `run-closing-records.spec.ts`, `run-wait-marks.spec.ts`
- `BO/shared/api/`: `process-simulation-flow-contract.ts`, `process-simulation-flow-readers.ts`, `process-simulation-flow-readers.spec.ts`
- `BO/shared/process/`: `termination-text.ts`, `termination-text.spec.ts`, `termination-timeline-text.ts`, `termination-timeline-text.spec.ts`

**Painel, alterados**

- `P/`: `block-catalog-entry.tsx`, `block-catalog-test-kit.ts`, `block-catalog.ts`, `block-catalog.spec.ts`, `block-palette.tsx`, `block-palette.spec.tsx`, `block-picker.tsx`, `block-symbol.tsx`, `block-symbol.spec.tsx`, `edit-commands.ts`, `editor-dialogs.tsx`, `process-canvas.tsx`, `process-editor.tsx`, `process-editor.spec.tsx`, `simulation-step-details.ts`, `simulation-step-details.spec.ts`, `simulation-step.tsx`, `simulation-trail-text.ts`, `simulation-trail-text.spec.ts`, `structure-commands.ts`, `validation-issues.spec.ts`
- `P/model/`: `block-factory.ts`, `block-factory.spec.ts`, `block-notation-keywords.ts`, `block-notation.ts`, `block-search.ts`, `block-specs.ts`, `conversion.ts`, `declarations.ts`, `draft-event-definitions.ts`, `draft-event-definitions.spec.ts`, `draft.ts`, `event-data.ts`, `event-notation.ts`, `event-notation.spec.ts`, `event-types.ts`, `event-types.spec.ts`, `ports.ts`, `timer-definition.ts`, `timer-definition.spec.ts`
- `P/nodes/`: `event-node.spec.tsx`, `node-details.ts`, `node-details.spec.ts`
- `P/properties/`: `block-events.spec.tsx`, `block-fields.tsx`, `block-properties-errors.spec.tsx`, `block-properties-flow.spec.tsx`, `event-definition-row.tsx`, `event-definitions.tsx`, `event-definitions.spec.tsx`, `event-fields.tsx`, `event-fields.spec.tsx`, `field-controls.tsx`, `timer-definition-fields.tsx`, `timer-definition-fields.spec.tsx`
- `P/viewer/`: `run-step-panel.tsx`, `run-step-panel.spec.tsx`, `run-step-records.tsx`, `run-step-timers.tsx`, `step-details.ts`, `step-details.spec.ts`
- `P/execucao/`: `run-decisions.ts`, `run-event-records.ts`, `run-event-records.spec.ts`, `run-situation.tsx`, `run-step-states.ts`, `run-texts.ts`, `run-texts.spec.ts`, `run-wait-marks.ts`
- `BO/shared/api/`: `process-simulation-contract.ts`, `process-simulation-readers.ts`, `process-simulation-trail-readers.ts`, `run-contract.ts`, `run-contract-readers.ts`, `run-contract-readers.spec.ts`
- `BO/shared/process/`: `activity-text.ts`, `boundary-timeline-text.ts`, `step-marks.ts`, `task-kind-text.ts` (só o comentário), `timeline-text.ts`, `wait-withdrawals.ts`
- `BO/app/(painel)/quadro/details/`: `card-run-situation.ts`, `card-run-situation.spec.ts`

**E2E**

- Novos: `process-flow-events.spec.ts`, `process-terminate.spec.ts`, `support/process-flow-events.ts`, `support/process-flow-simulation.ts`, `support/process-delivery-screen.ts`, `support/execution/run-termination.ts`, `support/execution/terminated-scope.ts`
- Alterados: `process-activities.spec.ts`, `process-approval-fields.spec.ts`, `process-editor-toolbar.spec.ts`, `support/execution/{process-runs,records,run-flow,run-scripts}.ts`, `support/run-service/run-handlers.ts` e a rule `apps/frontend/backoffice-e2e/.agents/rules/simulated-run.md`

## Contrato da execução

Lido em `retorno-fluxo-e-fins-execucao.md`, na worktree da execução, e usado assim:

| O que o `run` manda                                                              | Onde a tela lê                                                                                                                                 |
| -------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `closing.termination: { step, name }`, `null` sem término                        | `BO/shared/api/run-contract-readers.ts:139`                                                                                                    |
| `run.closed.v1` com `termination`, omitido sem término                           | `BO/shared/process/timeline-text.ts:95`                                                                                                        |
| `run.scope-terminated.v1` com nível, subprocesso, Fim e contagens                | `BO/shared/process/termination-timeline-text.ts:37`                                                                                            |
| motivo `terminated` nas retiradas                                                | `BO/shared/process/wait-withdrawals.ts:6`, `activity-text.ts:77`                                                                               |
| `run.activity-cancelled.v1` com `termination`                                    | `BO/shared/process/boundary-timeline-text.ts:98`                                                                                               |
| `waiting: "time"` e `dueAt`; `waiting: "person"` quando o tempo não se calcula   | `P/execucao/run-wait-marks.ts:153`, `P/viewer/run-step-timers.tsx`                                                                             |
| execução filha encerrada pelo término da mãe: `cancelled`, com o motivo em texto | o texto do cancelamento que já existia: "Processo cancelado", com o motivo (`BO/shared/process/timeline-text.ts:85`); sem teste com essa frase |
