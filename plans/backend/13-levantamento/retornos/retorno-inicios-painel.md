# Retorno: painel e e2e dos inícios por evento, da decisão por evento e da chamada com dados

Situação: FINAL.

Pacote D (#162, #167, #198, #199, #200 e #201). Base: `1496929e2`. Abreviações: `P` = `apps/frontend/backoffice/src/app/(painel)/processos`, `Q` = `apps/frontend/backoffice/src/app/(painel)/quadro`, `F` = `apps/frontend/backoffice/src`, `E` = `apps/frontend/backoffice-e2e/src`.

O código está escrito e formatado, com os testes de unidade passando, um arquivo por vez. **Não rodei** `tsc`, build, e2e, a suíte inteira nem a conferência no Floci, como o pedido manda.

## Andamento por item do pedido

| Item                       | Situação                                                                                                  |
| -------------------------- | --------------------------------------------------------------------------------------------------------- |
| 0. Tabela do que já existe | pronta, abaixo                                                                                            |
| 1. Não perder dado         | pronto, com testes de ida e volta                                                                         |
| 2. Editor do processo      | pronto, com testes                                                                                        |
| 3. Vínculo no quadro       | pronto, com testes; os cinco pontos da seção 6 do `retorno-inicios-quadro.md` corrigidos                  |
| 4. Simulação               | pronta, com testes                                                                                        |
| 5. Execução                | pronta, com testes, no contrato que a execução já escreveu (seção "Contrato da execução")                 |
| 6. E2E                     | escrito, não rodado; quatro testes, dos três `process-start-*`, só passam depois da junção com a execução |
| 7. Testes de unidade       | prontos e passando                                                                                        |

## O que já existia na tela

| Assunto                                   | O que a tela já faz                                                     | Onde                                                                                                             | O que falta                                                                        |
| ----------------------------------------- | ----------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| Gatilho do Início                         | escolhe manual, mensagem (texto solto) ou agenda                        | `P/properties/event-fields.tsx:26,38`; campos em `P/model/conversion.ts:19`                                      | trocar pela definição de evento: tempo com fuso, sinal e mensagem declarados       |
| Definições de evento num bloco            | acrescenta, reaproveita e tira definições; captura os dados             | `P/properties/block-events.tsx:42`, `event-definitions.tsx`                                                      | textos e regras do Início: uma definição só, sem "qualquer sinal"                  |
| Leitura e gravação da definição de tempo  | `timeDate`, `timeDuration` e `timeCycle`                                | `P/model/declarations.ts:172`, `P/model/draft-event-definitions.ts:25,40`                                        | `timeZone` se perdia ao abrir                                                      |
| Editor de tempo                           | data, duração e repetição, com textos por lugar                         | `P/properties/timer-definition-fields.tsx:54,292`; `timer-texts.ts:55,83`                                        | lugar "Início": sem duração e com o fuso                                           |
| Símbolo do Início                         | mensagem e relógio, só pelo campo antigo                                | `P/model/event-notation.ts:14-23,200`                                                                            | ler a definição e ter o sinal                                                      |
| Detalhe do Início no diagrama             | agenda ou "Ao receber" do campo antigo                                  | `P/nodes/node-details.ts:43,96`                                                                                  | o mesmo pela definição                                                             |
| Dados do Início para as etapas seguintes  | `eventOutputs` de qualquer bloco já entra como `etapas.<chave>.<campo>` | `P/model/data-catalog.ts:85,217`; `P/model/data-links.ts:19`                                                     | nada                                                                               |
| Saída que aceita uma ligação só           | recusa a segunda com "o ponto de saída já está ligado a outro bloco"    | `P/model/connections.ts:45,98`                                                                                   | o limite do catálogo (`outputLimit`), sem limite no Início e na decisão por evento |
| Organização automática com vários Inícios | todos os Inícios são raízes                                             | `P/model/auto-layout.ts:130`                                                                                     | nada                                                                               |
| Catálogo de blocos do serviço             | entrada, modo de saída e eventos de cada tipo                           | `P/block-catalog.ts:57,71,89`                                                                                    | `outputLimit`                                                                      |
| Entradas e saídas do Subprocesso          | tabela de dados que entram e saem                                       | `P/properties/data-mappings-editor.tsx:124`                                                                      | dizer quais entradas a versão chamada lê e mostrar `call-start`                    |
| Simulação                                 | desenho, dados e respostas; "não iniciada" com os problemas             | `P/use-simulation.ts:44-58`; `P/simulation-dialog.tsx:31,64,112`                                                 | escolher o Início e mandar o evento                                                |
| Trilha da simulação                       | "Processo iniciado." e as entradas do Subprocesso                       | `P/simulation-trail-text.ts:166,204`; `F/shared/api/process-simulation-trail-readers.ts:268`                     | por qual Início; a corrida da decisão por evento                                   |
| Bloco de decisão por evento               | não existe                                                              | -                                                                                                                | tipo, símbolo, propriedades, regras de ligação                                     |
| Campos do vínculo                         | tipo de cartão, coluna de início, processo e versão                     | `Q/bindings/binding-choice-fields.tsx:110,129`                                                                   | o que começa o processo, por qual Início e a coluna em que o cartão nasce          |
| Frase do vínculo                          | só "Começa quando uma pessoa põe ... em ..."                            | `Q/bindings/binding-text.ts:124`                                                                                 | a frase por evento, a próxima vez e os eventos recusados                           |
| Pedido e leitura do vínculo               | sem o tipo do gatilho                                                   | `F/shared/api/binding-api.ts:70`; `binding-contract.ts:43,73`                                                    | `trigger`, `startNodeId`, `starts` e `occurrences`                                 |
| Leitura do desenho da versão vinculada    | só os marcos                                                            | `Q/bindings/use-version-milestones.ts:56`                                                                        | os Inícios, do mesmo documento                                                     |
| Recusas do vínculo                        | cada campo do `422` no lugar dele                                       | `Q/bindings/binding-refusals.ts:32,35`                                                                           | `startNodeId`                                                                      |
| Início à mão no cartão                    | escolhe entre os vínculos que valem para o tipo                         | `Q/details/process-start.tsx:18,86`                                                                              | deixar de fora os por evento e dizer por quê                                       |
| Ação "iniciar processo" da automação      | lista todos os vínculos                                                 | `Q/automacoes/automation-action-row.tsx:263`                                                                     | deixar de fora os por evento                                                       |
| Como a execução começou                   | à mão ou, em todo outro caso, "pela coluna do vínculo"                  | `P/execucao/run-situation.tsx:108`; `Q/details/process-situation.tsx:32`; `F/shared/process/timeline-text.ts:63` | o evento e o Início                                                                |
| Leitura da execução                       | recusa a execução inteira com um gatilho que não conhece                | `F/shared/api/run-contract-readers.ts:59,204`                                                                    | aceitar `event`                                                                    |
| Motivos da espera retirada                | borda, caminho, término e condição de conclusão                         | `F/shared/process/wait-withdrawals.ts:6`                                                                         | `event_race_lost`                                                                  |
| Registros da etapa no diagrama            | erros, escalações, sinais, mensagens, bordas e términos                 | `P/execucao/run-event-records.ts:48`                                                                             | o começo e a corrida                                                               |
| Dados da chamada na execução              | "Entrada: <dado>" e os valores que voltaram, na lista de dados          | `F/shared/process/process-data.ts:136`                                                                           | nada; faltava o teste da chamada                                                   |

## Decisões

- **D1. O limite de saídas vem do catálogo.** Opções: (a) repetir a regra por tipo no painel; (b) ler `outputLimit` do catálogo do serviço, com o mesmo valor no spec do painel enquanto o catálogo não chega. Escolhida: (b). Por quê: a instrução "Depois da junção" do pedido manda usar o `outputLimit`; o spec cobre o catálogo em falta. `P/model/connections.ts`, `P/model/block-specs.ts`, `P/block-catalog.ts`.
- **D2. O gatilho do formato antigo não é convertido em silêncio.** Opções: (a) converter ao ler o documento; (b) a tela dizer que ele não começa o processo sozinho e oferecer "Converter para começar sozinho" ou "Tirar o gatilho antigo". Escolhida: (b). Por quê: a conversão depende de hoje e do fuso de quem edita, tira o início manual e por coluna, e a leitura do documento serve também ao visualizador, à comparação, à migração e à publicação. O pedido admite "converte ou diz o que falta". `P/model/start-trigger.ts`, `P/properties/start-trigger-fields.tsx`.
- **D3. Um seletor só no Início.** Opções: (a) manter o campo antigo e somar o de eventos; (b) um seletor "Gatilho" (sem gatilho, tempo, sinal, mensagem). Escolhida: (b); o campo antigo saiu (`event-fields.tsx`). Por quê: dois lugares para o mesmo assunto dariam `conflicting-start-trigger`.
- **D4. O destino da Decisão por evento vive num arquivo só.** `P/model/event-gateway.ts`, usado pela ligação e pela escolha do próximo bloco. A alternativa era repetir a lista nos dois lugares.
- **D5. O tempo do Início tem editor próprio sobre as peças do que já existia.** Opções: (a) um modo a mais em `timer-definition-fields.tsx`; (b) `start-timer-fields.tsx`, com `time-editor.tsx` e `repetition-limit.tsx` extraídos e comuns. Escolhida: (b). Por quê: no Início não há duração, a data não leva deslocamento e há o fuso e a repetição mensal.
- **D6. Os gatilhos oferecidos são os que o catálogo do serviço aceita.** Sem catálogo, a tela espera ou mostra o erro; no subprocesso não oferece gatilho e diz por quê.
- **D7. A linha da definição de evento é a mesma dos outros blocos**, inclusive com mais de uma definição importada, que se tira uma a uma.
- **D8. O gatilho antigo segue com o marcador no canvas**, e o cartão do bloco diz "(não começa sozinho)". Opções: (a) tirar o marcador; (b) manter e avisar no texto. Escolhida: (b). Por quê: tirar o marcador mudaria o desenho de versões publicadas no visualizador. `P/model/event-notation.ts`, `P/nodes/node-details.ts`.
- **D9. As entradas da versão chamada saem do desenho copiado no bloco.** Opções: (a) pedir ao serviço; (b) ler `entrada.<dado>` do desenho que já está em `process`. Escolhida: (b). Por quê: nenhum contrato traz a lista, e o núcleo confere contra o mesmo desenho (`retorno-inicios-nucleo.md:201`). `P/model/read-inputs.ts`, `P/properties/called-inputs.tsx`.
- **D10. No canvas do processo, as sugestões de `entrada.<dado>` são as que os blocos dele já leem**, com a frase que diz que elas só chegam quando outro processo o chama. Por quê: o processo não declara as entradas (`retorno-inicios-nucleo.md:394`), então não há outra fonte.
- **D11. A simulação pergunta por onde começar só quando há escolha.** Com um Início sem gatilho e nenhum por evento, começa sozinha e o pedido sai sem `start`, como antes. Com mais de um, ou com qualquer Início por evento, a escolha vem do desenho antes de chamar o serviço. A alternativa, chamar e tratar `start-not-chosen`, gastaria um pedido para saber o que o desenho já diz. `P/model/simulation-choices.ts`, `P/simulation-start-form.tsx`, `P/use-simulation.ts`.
- **D12. Os Inícios de um desenho são lidos em `F/shared/process/process-starts.ts`**, porque o quadro e a simulação precisam deles e um não importa o outro (convenção do `AGENTS.md` do backoffice).
- **D13. As palavras são as mesmas na simulação e na execução**: `F/shared/process/start-text.ts` e `event-race-text.ts`.
- **D14. A próxima vez de um Início por tempo é calculada no painel.** Opções: (a) deixar como bloqueio, porque nenhuma rota a devolve (procurado nos `openapi.yaml` dos serviços); (b) mostrar só o tempo desenhado; (c) calcular no painel, com os mesmos casos do `StartScheduleTest`. Escolhida: (c). Por quê: o desenho diz que a tela do vínculo a mostra (`plans/backend/13-partes/03-inicio-por-evento.md:524`), e a conta só precisa do desenho e do `activatedAt`. O texto diz "prevista": quem dispara é o serviço. `F/shared/process/next-start.ts`, `Q/bindings/binding-start-lines.ts`, `Q/bindings/binding-starts-note.tsx`.
- **D15. O gatilho do vínculo nunca é trocado em silêncio.** Opções: (a) recalcular pela versão a cada mudança; (b) partir do que a versão aceita só enquanto a pessoa não escolheu e, depois, dizer por que a versão não serve e travar o botão. Escolhida: (b). Por quê: (a) é o defeito apontado na linha 10 do `retorno-inicios-quadro.md`. `Q/bindings/binding-trigger-choice.ts`, `binding-start-fields.tsx`.
- **D16. No início à mão, a pessoa escolhe o Início pelo vínculo.** Opções: (a) um seletor de Início no cartão; (b) um vínculo por Início, com o nome do Início ao lado da escolha. Escolhida: (b). Por quê: o pedido do cartão só leva `bindingKey`, e o vínculo já fixa o `startNodeId`. O segundo vínculo do mesmo processo ganha a chave com sufixo (`Q/bindings/binding-draft.ts`, `bindingKeyFor`). `Q/details/process-start.tsx`.
- **D17. O vínculo sem `kind` é lido como por coluna**, porque é o que o serviço gravava antes e o `openapi.yaml` não obriga o campo. `F/shared/api/binding-trigger-contract.ts`.
- **D18. A versão desativada é avisada pela lista de processos publicados.** O quadro não a informa (`retorno-inicios-quadro.md:205`); a tela já lê `active` de cada versão. `Q/bindings/bindings-list.tsx`.
- **D19. A automação não oferece o vínculo por evento.** O quadro recusa a ação com a mesma regra do início à mão (`AutomationActions.java`, `reserveRun`, chama `BoardBindings.requireFor`). O vínculo que uma regra gravada já cita continua na lista, para não sumir. `Q/automacoes/automation-action-row.tsx`.
- **D20. O nome do Início e o do evento vêm da execução.** Opções: (a) ler o nome no desenho da versão; (b) usar `stepName` e `eventName` de `start` na resposta e do fato `run.start-taken.v1`. Escolhida: (b). Por quê: a primeira versão desta parte supunha que a execução não traria os nomes; o contrato escrito depois os traz (`RunStart` no `openapi.yaml` do `run`). Com isso o cartão do quadro, que não lê o desenho, diz a mesma frase. Sem `stepName`, a tela mostra o endereço da etapa. `F/shared/api/run-start-contract.ts:25`, `F/shared/process/run-start-text.ts:25`.
- **D21. A execução começada por automação deixa de dizer "pela coluna do vínculo"** e diz "por uma automação do quadro". Opções: (a) manter o texto errado na tabela nova; (b) corrigir. Escolhida: (b), porque as três telas passaram a ler a mesma tabela. É a única mudança de texto fora dos inícios por evento.
- **D22. A corrida é um registro de cada etapa, além da frase na linha do tempo.** A decisão diz o que ocorreu primeiro, e cada etapa perdida diz por que saiu da espera. O estado e as saídas percorridas continuam vindo de `stepStates`. `P/execucao/start-race-records.ts`, `F/shared/process/event-race-timeline-text.ts`.
- **D23. Sem Início citado, a frase é a de hoje.** A resposta traz `start: null` quando a execução entrou no único Início sem gatilho, que ninguém escolheu. Opções: (a) escrever "Início implícito"; (b) dizer só quem começou ("à mão no cartão", "pela coluna do vínculo"). Escolhida: (b). Por quê: o Início implícito da especificação é o do processo sem Início, que o escopo reduzido de 25/12/2026 tirou da #198 (corpo da issue). `F/shared/process/run-start-text.ts:25`.
- **D24. A recusa do nome de mensagem em uso aparece com o texto do serviço, no campo da versão.** Opções: (a) um texto próprio da tela; (b) o do serviço. Escolhida: (b). Por quê: o quadro já diz o vínculo e o quadro que usam a mensagem (`retorno-inicios-quadro.md`, "As recusas do `PUT`"). Teste: `Q/bindings/event-binding.spec.tsx:195`.
- **D25. O `outputLimit` é lido com o leitor do limite de entrada.** Os dois têm os mesmos valores no catálogo. `F/shared/api/process-contract-readers.ts:178`.
- **D26. O e2e usa `trigger: "event"` antes de o contrato do `run` da base o aceitar.** Opções: (a) simular outro valor até a junção; (b) escrever contra o contrato da execução. Escolhida: (b). Por quê: (a) provaria um contrato que não vai existir. Custo: os specs que abrem uma execução começada por evento falham na conferência do OpenAPI até as duas partes estarem juntas (seção "Bloqueios").
- **D27. Na corrida simulada, quem concorre vem do desenho publicado.** Opções: (a) o roteiro do teste dizer o grupo; (b) o falso ler as saídas do `event-gateway`. Escolhida: (b), para o teste não provar o próprio roteiro. `E/support/execution/event-race.ts`.
- **D28. O apoio que monta blocos pela tela saiu de um spec para um arquivo comum.** `E/support/process-assembly-screen.ts`; o `process-editor-reference.spec.ts` tinha as cópias de `makeRoom` e do seletor de ligação e passou a importá-las.
- **D29. Quatro specs do e2e além dos três do pedido.** O do sinal (a #200 cita `start-signal.spec.ts`), o de mais de um Início (a #198 cita `start-multiple.spec.ts`), o da chamada com dados (`plans/backend/13-partes/07-e-12-gateway-de-eventos-e-chamada.md`, seção 3.3) e o do vínculo por evento no quadro. Todos na pasta e no padrão de nome dos vizinhos.
- **D30. Dois Inícios que levam à mesma etapa se reúnem numa Convergência.** Opções: (a) a etapa aceitar várias entradas; (b) a tela manter a entrada única e a pessoa usar a Convergência. Escolhida: (b). Por quê: é a decisão 5 do núcleo (`retorno-inicios-nucleo.md:104`), e o catálogo do serviço dá uma entrada à etapa. A tela já recusava a segunda entrada com "para reunir caminhos, use uma Convergência" (`P/model/connections.ts:50`). Teste: `P/model/connections.spec.ts:360`.

## Contrato da execução

Li o `retorno-inicios-execucao.md`, o `openapi.yaml` do `run` e o código Java na worktree da execução em 26/12, às 06:24, 06:38, 06:52, 08:26 e 08:31. O retorno dela estava **PARCIAL** em todas. Às 06:24 e às 06:38 ainda não havia contrato, e o que eu supunha foi trocado pelo que ela escreveu:

| Onde                                  | O que o painel lê                                                               | Lugar único                                       |
| ------------------------------------- | ------------------------------------------------------------------------------- | ------------------------------------------------- |
| `RunResponse.trigger`                 | o valor novo `event`                                                            | `F/shared/api/run-contract-readers.ts:64`         |
| `RunResponse.start`                   | `null` ou `{step, stepName, kind: none, timer, signal ou message, eventName}`   | `F/shared/api/run-start-contract.ts:25`           |
| `run.start-taken.v1`                  | `{step, stepName, trigger, eventName}`; sem `trigger` é o Início sem gatilho    | `F/shared/process/run-start-text.ts:49`           |
| `run.inputs-received.v1`              | `{inputs: [nomes]}`                                                             | `F/shared/process/run-start-text.ts:70`           |
| `run.event-race-decided.v1`           | `{step, stepName, winner: {step, stepName, trigger}, lost: [{step, stepName}]}` | `F/shared/process/event-race-timeline-text.ts:37` |
| Etapa ou espera retirada pela corrida | motivo `event_race_lost`                                                        | `F/shared/process/wait-withdrawals.ts:5`          |

Pelo retorno dela às 08:31, #198, #162 e #167 têm o código escrito, e **#199, #200 e #201 não tinham começado**. Um fato novo que nasça delas (por exemplo, o de um início recusado) não tem texto no painel: a linha do tempo mostraria o nome técnico do fato (`F/shared/process/timeline-text.ts:343`), e é preciso conferir na junção.

## Como cada recurso é usado

| Recurso                                                       | Tela                                                                                                                                                   |
| ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Gatilho do Início (tempo com fuso, sinal, mensagem com dados) | Processos, no editor: Início selecionado, "Gatilho"                                                                                                    |
| Gatilho do formato antigo                                     | a mesma tela: o aviso com "Converter para começar sozinho" ou "Tirar o gatilho antigo"                                                                 |
| Mais de um Início e várias saídas                             | Processos: "Inserir Início" na biblioteca e a ligação a partir da saída dele; os que levam à mesma etapa passam por uma "Convergência de alternativas" |
| Decisão por evento                                            | Processos: biblioteca, "Inserir bloco na conexão" e "Criar bloco ligado à saída"                                                                       |
| Dados na chamada                                              | Processos: Subprocesso com uma versão chamada, "Entradas que ... lê da chamada" e "Dados de entrada"                                                   |
| Simular por um Início, com o evento                           | Processos, "Simular": "Por onde começar"                                                                                                               |
| Vínculo por evento e Início escolhido                         | Quadro, configurações, "Vincular processo": "O que começa o processo" e "Por qual Início começa"                                                       |
| Próxima vez, eventos recusados e versão desativada            | Quadro, configurações, lista de vínculos                                                                                                               |
| Início à mão com mais de um Início                            | Quadro, cartão, seção do processo: um vínculo por Início                                                                                               |
| Como a execução começou e o que a corrida decidiu             | Execução (situação, linha do tempo e bloco do diagrama) e cartão do quadro                                                                             |

## Validação: onde cada código aparece

O texto é sempre o do serviço. O problema aparece nas propriedades do bloco, no selo do canvas e no total da barra; quando há um campo dono, também junto dele.

| Código                                                                                                                                               | Junto de                                          | Teste                                               |
| ---------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------- | --------------------------------------------------- |
| `start-with-many-events`, `conflicting-start-trigger`, `start-event-in-subprocess`                                                                   | "Gatilho"                                         | `P/properties/start-trigger-fields.spec.tsx:212`    |
| `missing-signal-reference`, `missing-message-reference`                                                                                              | a escolha do sinal ou da mensagem                 | `P/properties/start-trigger-fields.spec.tsx:225`    |
| `timer-duration-not-allowed`, `timer-without-time` e os demais do tempo                                                                              | o campo do tempo                                  | `P/properties/start-trigger-fields.spec.tsx:430`    |
| `timer-unknown-zone`                                                                                                                                 | "Fuso horário"                                    | `P/properties/start-trigger-fields.spec.tsx:450`    |
| `timer-zone-not-allowed` (fora do Início)                                                                                                            | o campo do tempo                                  | `P/properties/timer-definition-fields.spec.tsx:152` |
| `call-start`                                                                                                                                         | "Desenho do subprocesso"                          | `P/properties/subprocess-call-field.spec.tsx`       |
| `multiple-starts` (aviso)                                                                                                                            | a lista de problemas do Início                    | `P/properties/event-gateway-issues.spec.tsx`        |
| `event-gateway-outputs`, `event-gateway-mixed-messages`                                                                                              | a lista de problemas da Decisão por evento        | `P/properties/event-gateway-issues.spec.tsx`        |
| `event-gateway-target`, `-target-boundary`, `-target-deadline`, `event-gateway-repeated-event`                                                       | a lista de problemas do bloco de destino          | `P/properties/event-gateway-issues.spec.tsx`        |
| destino com outra entrada (o desenho o chama de `event-gateway-target-inputs`; o serviço o trata como ligação inválida, `EventGatewayRules.java:26`) | a recusa da ligação, no canvas, nos três destinos | `P/model/connections.spec.ts:365`                   |

Recusas do vínculo: `startNodeId` no campo do Início e `processVersion` e `processId` nos campos deles (`Q/bindings/binding-refusals.ts:31`; `Q/bindings/binding-refusals.spec.ts`, `Q/bindings/event-binding.spec.tsx:195` e `:210`). Eventos que não viraram cartão: os seis códigos do quadro têm texto (`Q/bindings/binding-occurrence-text.ts:7`), e o desconhecido mostra o código (`Q/bindings/binding-occurrence-text.spec.ts`).

## Requisitos das fatias na camada do painel

"Só do motor" é o requisito que não pede nada da tela.

| Requisitos                                                                    | O que a tela faz                                                                                                                                                                                                                     | Arquivo                                                                                                                    |
| ----------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------- |
| **#198** 01:01-578, 10:10-033, 10:10-067                                      | o Início sem gatilho continua à mão ou pela coluna; várias saídas pelo mesmo ponto                                                                                                                                                   | `P/model/connections.ts:75`, `P/model/block-specs.ts`                                                                      |
| 10:10-064, 10:10-066, 10:10-310, 11:11-087, 11:11-088, 11:11-089              | mais de um Início; os que levam à mesma etapa se reúnem numa Convergência, porque a etapa aceita uma entrada só, e a recusa da ligação direta diz isso (D30); o aviso do serviço; o vínculo e a simulação perguntam por qual começar | `P/model/connections.ts`, `Q/bindings/binding-start-fields.tsx:51`, `P/simulation-start-form.tsx:48`                       |
| 10:10-312                                                                     | a execução diz por qual Início entrou                                                                                                                                                                                                | `F/shared/process/run-start-text.ts:59`, `P/execucao/start-race-records.ts:14`                                             |
| 01:01-108 a 110, 321 a 323 e 599; 10:10-057, 059 e 071                        | nada: já atendidos                                                                                                                                                                                                                   | -                                                                                                                          |
| 10:10-055, 058, 060 e 134                                                     | fora do escopo (processo sem Início)                                                                                                                                                                                                 | -                                                                                                                          |
| **#199** 01:01-122, 01:01-125, 11:11-078                                      | data única ou repetição (minutos a meses), com fuso e número de vezes, como `timeDate` ou `timeCycle`                                                                                                                                | `P/properties/start-timer-fields.tsx`, `P/model/start-timer.ts:109`                                                        |
| 10:10-316, 11:11-086                                                          | o vínculo por evento, com a coluna em que o cartão nasce                                                                                                                                                                             | `Q/bindings/binding-start-fields.tsx:51`, `Q/bindings/binding-trigger-choice.ts:18`                                        |
| 01:01-123, 01:01-124, 10:10-076                                               | só do motor                                                                                                                                                                                                                          | -                                                                                                                          |
| **#200** 01:01-177 a 180, 10:10-082, 10:10-083                                | o Início escolhe um sinal declarado, nunca "qualquer sinal", e captura os dados                                                                                                                                                      | `P/properties/start-trigger-fields.tsx:119`, `P/properties/event-definition-row.tsx`                                       |
| **#201** 01:01-114, 117, 376 a 379; 10:10-073, 10:10-303                      | o Início escolhe a mensagem declarada; o vínculo e a execução dizem o nome dela                                                                                                                                                      | `P/properties/start-trigger-fields.tsx`, `Q/bindings/binding-text.ts:118`                                                  |
| 01:01-380, 01:01-381                                                          | a chave dos dados capturados, lidos pelas etapas como `etapas.<chave>.<campo>`                                                                                                                                                       | `P/properties/event-definition-row.tsx`, `P/model/data-catalog.ts:85`                                                      |
| 10:10-304                                                                     | a tela diz que a mensagem com a chave de uma execução aberta vai para ela                                                                                                                                                            | `P/properties/start-message-note.tsx:16`                                                                                   |
| 01:01-115, 01:01-116                                                          | nada: já atendidos                                                                                                                                                                                                                   | -                                                                                                                          |
| **#162** 12:12-107, 108, 109, 113, 132; 01:01-169 a 171, 327 a 329, 623 e 657 | o bloco "Decisão por evento", com o símbolo da especificação, o nome e a descrição                                                                                                                                                   | `P/model/block-specs.ts:109`, `P/model/block-notation.ts:166`, `P/block-symbol.tsx:132`                                    |
| 12:12-110, 116, 119, 120; 01:01-658                                           | a saída só leva a Aguardar evento, Temporizador e Receber mensagem; a recusa diz o motivo                                                                                                                                            | `P/model/event-gateway.ts:21`, `P/model/connections.ts:97`                                                                 |
| 12:12-114, 117, 118                                                           | o texto da validação do serviço no bloco                                                                                                                                                                                             | seção "Validação"                                                                                                          |
| 12:12-121                                                                     | o destino aceita uma entrada só; a segunda é recusada com o motivo                                                                                                                                                                   | `P/model/connections.ts:50`                                                                                                |
| 12:12-115                                                                     | a saída não tem campo de condição                                                                                                                                                                                                    | `P/model/block-specs.ts:109`                                                                                               |
| 12:12-122, 136, 137, 142; 07:07-215                                           | a linha do tempo e o diagrama dizem o que ocorreu primeiro e o que saiu da espera; a simulação também                                                                                                                                | `F/shared/process/event-race-timeline-text.ts:52`, `P/execucao/start-race-records.ts:36`, `P/simulation-trail-text.ts:176` |
| 12:12-141                                                                     | só do motor                                                                                                                                                                                                                          | -                                                                                                                          |
| **#167** 08:08-064                                                            | as entradas que a versão chamada lê, com o botão que põe a que falta na lista; os nomes recebidos na linha do tempo da filha                                                                                                         | `P/properties/called-inputs.tsx`, `P/model/read-inputs.ts:29`, `F/shared/process/run-start-text.ts:70`                     |

## Critérios de aceite do painel

"Vitest" rodou e passou. "E2E" está escrito e **não rodou**.

| Critério                                                                     | Prova                                                                                                                                                                                                     |
| ---------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Cada elemento é montado pela tela, validado, simulado e publicado            | E2E: `E/process-start-timer.spec.ts`, `process-start-signal`, `process-start-message`, `process-multiple-starts`, `process-event-gateway` e `process-called-data` (o da chamada não passa pela simulação) |
| A decisão por evento aparece no diagrama da execução                         | Vitest: `P/execucao/run-event-start.spec.tsx:120`, `P/execucao/start-race-records.spec.ts:65`. E2E: `E/process-event-gateway.spec.ts`                                                                     |
| Versões publicadas antes continuam iguais                                    | o painel não altera o documento ao abrir: `P/model/conversion.spec.ts`, `P/nodes/saved-drawing.spec.tsx`                                                                                                  |
| #198: a linha do tempo diz por qual Início começou                           | Vitest: `F/shared/process/run-start-text.spec.ts:47` e `:63`; o implícito, na D23. E2E: `E/board-event-bindings.spec.ts:150`                                                                              |
| #198: cada código de validação e de recusa do vínculo tem texto              | seção "Validação"                                                                                                                                                                                         |
| #199: a versão desativada aparece no vínculo com texto                       | Vitest: `Q/bindings/event-binding.spec.tsx:152`. E2E: `E/board-event-bindings.spec.ts:37`                                                                                                                 |
| #200: a cadeia acima do máximo aparece no vínculo com texto                  | Vitest: `Q/bindings/binding-occurrence-text.spec.ts:33`. E2E: `E/board-event-bindings.spec.ts:37`                                                                                                         |
| #201: a recusa do nome em uso diz o vínculo que o usa                        | Vitest: `Q/bindings/event-binding.spec.tsx:195`                                                                                                                                                           |
| #201: a execução mostra "Iniciada ... pela mensagem" com o nome, sem a carga | Vitest: `P/execucao/run-event-start.spec.tsx:108`, `F/shared/process/run-start-text.spec.ts:63`. E2E: `E/process-start-message.spec.ts`                                                                   |
| #167: a filha diz quantas entradas recebeu, pelo nome, sem os valores        | Vitest: `F/shared/process/run-start-text.spec.ts:92`. E2E: `E/process-called-data.spec.ts`                                                                                                                |

Os demais critérios de observabilidade (linhas de log, medidas, traces, alertas e replay) são dos serviços: nada deles foi feito ou conferido aqui.

## Pontos da seção 6 do `retorno-inicios-quadro.md`

| Ponto                                                       | Correção                                                                                                                             | Teste                                                                            |
| ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------- |
| Salvar um vínculo por evento o trocava por um de coluna     | o vínculo é lido com o tipo, e o `PUT` leva `trigger` (`F/shared/api/binding-trigger-contract.ts`, `F/shared/api/binding-api.ts:78`) | `Q/bindings/event-binding.spec.tsx:137`, `F/shared/api/binding-api.spec.ts`      |
| O vínculo por evento aparecia como "cartão entra na coluna" | frase própria (`Q/bindings/binding-text.ts:126`)                                                                                     | `Q/bindings/event-binding.spec.tsx:152`                                          |
| O Início escolhido se perdia ao salvar                      | `startNodeId` volta para o formulário e para o `PUT` (`Q/bindings/binding-draft.ts:71` e `:169`)                                     | `Q/bindings/binding-draft.spec.ts`                                               |
| A execução por evento não abria                             | o leitor aceita `event` (`F/shared/api/run-contract-readers.ts:64`)                                                                  | `F/shared/api/run-start-contract.spec.ts`, `P/execucao/run-event-start.spec.tsx` |
| Histórico do cartão e respostas sem `kind` (não quebravam)  | o histórico diz o tipo do evento; o vínculo sem `kind` é por coluna (D17)                                                            | `Q/model/fact-text.spec.ts`, `F/shared/api/binding-trigger-contract.spec.ts`     |

## Specs do e2e

| Spec                              | Testes | O que percorre                                                                                                                                     |
| --------------------------------- | ------ | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| `process-start-timer.spec.ts`     | 2      | todo dia, e uma data só: monta, simula, publica, vincula e acompanha                                                                               |
| `process-start-message.spec.ts`   | 1      | o mesmo caminho com a mensagem, os valores na simulação e o erro da mensagem que falta                                                             |
| `process-start-signal.spec.ts`    | 1      | o mesmo caminho com o sinal                                                                                                                        |
| `process-multiple-starts.spec.ts` | 1      | segundo Início reunido ao primeiro por uma Convergência, os dois avisos, a simulação por ele e a publicação                                        |
| `process-event-gateway.spec.ts`   | 2      | resposta que ganha, montada pela tela; prazo que ganha, na amostra                                                                                 |
| `process-called-data.spec.ts`     | 1      | a entrada que a versão chamada lê, mandada, e a filha que diz o que recebeu                                                                        |
| `board-event-bindings.spec.ts`    | 4      | eventos que não viraram cartão e versão desativada; alterar mantém por evento; à mão indisponível com o motivo; dois Inícios pedem por qual começa |

O falso não calcula o próximo horário, não casa filtro nem chave da mensagem, não aplica o teto da cadeia e não calcula as expressões da chamada (`.agents/rules/simulated-run.md` do projeto do e2e).

Spec antigo alterado: `process-editor-reference.spec.ts`, por dois motivos, sem mudar nenhuma asserção:

- passou a importar dois apoios em vez de ter as cópias (D28);
- escolhe o Fim por "Fim Encerra o caminho", e não por "Fim". A biblioteca ganhou o "Fim com término" (`P/model/library-blocks.ts:25`), e o prefixo "Fim" acha dois botões, o que o Playwright recusa. O problema já estava na base; o `process-approval-fields.spec.ts` já tinha a mesma correção.

## Testes antigos do painel alterados e por quê

- `block-palette`, `block-specs`, `block-notation` e `element-shape`: a contagem de tipos subiu em um, com a Decisão por evento.
- `connections`: o exemplo da saída ocupada trocou o Início por outro bloco, porque o Início agora leva a vários.
- `block-properties-flow` e `time-inputs`: saíram os casos do agendamento antigo, cujos campos deixaram de existir (D3). `event-fields.spec.tsx` saiu com o componente. O que eles cobriam está em `start-trigger-fields.spec.tsx`.
- `binding-draft` e `binding-text`: o vínculo de exemplo ganhou o tipo do gatilho.
- Os demais só ganharam casos.

## O que entrou nos arquivos comuns com a outra sessão

Não foi tudo acréscimo: onde o campo novo passa por uma linha que já existia, a linha foi trocada. Nada foi reordenado nem reformatado. Dos arquivos da lista recebida, só `P/execucao/run-situation.tsx` mudou. As linhas são as somadas e as tiradas em relação à base.

| Arquivo                             | Linhas | O que entrou                                                                                   | O que foi trocado                                                                                                                    |
| ----------------------------------- | ------ | ---------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| `P/execucao/run-situation.tsx`      | +2 −5  | o import de `runStartedText`                                                                   | a frase "Iniciada em ..., ...", que escolhia entre "à mão no cartão" e "pela coluna do vínculo", e agora lê a mesma tabela do cartão |
| `P/model/data-mappings.ts`          | +5 −3  | a chave opcional ao acrescentar um dado                                                        | a criação do dado, que usa essa chave, e o comentário dela                                                                           |
| `P/mapping-commands.ts`             | +2 −2  | nada                                                                                           | a função `add`, que repassa a chave                                                                                                  |
| `P/properties/panel-commands.ts`    | +8 −3  | `MappingChange`, só do arquivo, e a chave em `AddMappingChange`                                | `UpdateMappingChange` e `RemoveMappingChange` estendem `MappingChange`, para não herdarem a chave                                    |
| `P/properties/available-data.tsx`   | +14 −2 | a opção `fromCall` e a frase das entradas da chamada                                           | o título "Entradas do subprocesso", que no canvas do processo é "Entradas da chamada"                                                |
| `P/properties/block-fields.tsx`     | +5 −6  | `trigger`, `schedule` e `triggerMessage` na lista dos campos que o painel genérico não desenha | saiu o desenho desses campos pelo `EventField` (D3)                                                                                  |
| `P/properties/block-properties.tsx` | +12 −2 | as entradas da versão chamada e as que o processo lê                                           | o cálculo das entradas do canvas do processo e a chamada de `SubprocessCallField`, que recebe os problemas                           |

Não toquei em `ad-hoc-activities.tsx`, `process-graph.ts`, `process-canvas.tsx`, `viewer/run-graph.ts`, `viewer/run-canvas.tsx`, `model/node-notation.ts`, `nodes/data-object-node.tsx`, `properties/data-object-fields.tsx` nem em `process-diagram-lines.ts` do e2e.

## O que rodou

- **Vitest**, um arquivo por vez pelo `heavy-run`: passaram todos os specs novos e alterados da lista abaixo e os vizinhos que dependem do que mudou, como `run-diagram`, `run-step-states`, `process-editor`, `properties-panel`, `simulation-dialog`, `process-bindings-field` e `timeline-text`. Nenhum teste reprova.
- **Conferência dos falsos do e2e**, em testes descartáveis já removidos: as simulações batem com o OpenAPI do `process`, o `PUT` e o `GET` do vínculo com o do `board`, e a execução com o do `run` escrito pela execução; contra o da base, falta só o valor `event`.
- **Biome** nos arquivos alterados, `check-instructions`, `check-floci-only` e `check-legacy-name`: sem problema. Os nomes importados no e2e foram conferidos por um script, porque o `tsc` não rodou.

## O que não rodou e o que rodar, em ordem

1. `pnpm nx typecheck backoffice` e `pnpm nx typecheck backoffice-e2e`: nenhum arquivo passou pelo `tsc`.
2. `pnpm lint` e `pnpm format:check`.
3. Vitest do `backoffice`, começando pelos arquivos da lista abaixo.
4. `pnpm nx build backoffice`.
5. Depois da junção com a execução, o e2e inteiro: os falsos do `board`, do `run` e do catálogo de blocos mudaram, e quase 40 specs passam por eles. Primeiro os sete novos, `process-editor-reference`, `process-node-catalog`, `process-element-shapes`, `process-subprocess-run`, `board-bindings`, `board-process` e `board-rules`.

A cobertura não foi medida. A conferência no Floci fica para o fim da entrega.

Specs do painel, novos e alterados:

- `F/shared/process`: `start-text`, `event-race-text`, `process-starts`, `next-start`, `run-start-text`, `event-race-timeline-text`.
- `F/shared/api`: `binding-trigger-contract`, `binding-api`, `process-simulation-start-readers`, `process-api-simulation`, `process-api`, `run-start-contract`.
- `P/model`: `start-timer`, `start-trigger`, `event-gateway`, `connections`, `block-specs`, `block-notation`, `event-notation`, `draft-event-definitions`, `data-mappings`, `read-inputs`, `simulation-choices`.
- `P`: `block-catalog`, `block-palette`, `block-picker`, `block-symbol`, `declaration-commands`, `simulation-start`, `simulation-step-details`, `simulation-trail-text`; `P/nodes`: `element-shape`, `node-details`.
- `P/properties`: `start-trigger-fields`, `event-gateway-issues`, `called-inputs`, `subprocess-call-field`, `data-flow-mappings`, `block-properties-flow`, `time-inputs`, `timer-definition-fields`.
- `P/execucao`: `run-event-start`, `start-race-records`, `run-data`.
- `Q`: `bindings/event-binding`, `binding-trigger-choice`, `binding-start-lines`, `binding-occurrence-text`, `binding-draft`, `binding-refusals`, `binding-text`; `details/process-section`; `automacoes/automation-editor`; `model/fact-text`.

## Bloqueios

- **O e2e com execução começada por evento depende da junção com a execução.** O OpenAPI do `run` da base (`1496929e2`) não aceita `trigger: "event"`, e o falso confere cada resposta. Afeta os quatro testes dos três `process-start-*` e nenhum do Vitest. Não há o que corrigir no painel.
- Nenhuma dependência nova foi necessária.

## Pontos para quem orquestra

1. **#199, #200 e #201 na execução.** Quando ficarem prontas, comparar os fatos e o OpenAPI delas com a tabela do contrato: um fato novo precisa de texto no painel.
2. **Próxima vez calculada no painel (D14).** Nenhuma rota a devolve. Se o serviço passar a devolver, `F/shared/process/next-start.ts` sai.
3. **Autor do cartão que nasce de evento.** O histórico diz "Regra do quadro", porque o painel dá esse nome ao autor `system` (`Q/store/board-reading-views.ts:19`). Não mudei: vale também para o que as automações fazem.
4. **Leitor de lista repetido no e2e.** `recordsOf` tem cópia em outros arquivos do falso, de antes desta parte. Exportei um em `E/support/execution/step-graph.ts`, usado pelo código novo, e não toquei nas cópias.

## Arquivos

**Painel (`backoffice`)**: 102 alterados, 52 novos e 2 removidos (caminhos a partir de `F`).

Novos:

- `P`: `simulation-start-form.tsx`, `simulation-start.spec.tsx`.
- `P/execucao`: `run-event-start.spec.tsx`, `start-race-records.spec.ts`, `start-race-records.ts`.
- `P/model`: `event-gateway.spec.ts`, `event-gateway.ts`, `read-inputs.spec.ts`, `read-inputs.ts`, `simulation-choices.spec.ts`, `simulation-choices.ts`, `start-timer.spec.ts`, `start-timer.ts`, `start-trigger.spec.ts`, `start-trigger.ts`.
- `P/properties`: `called-inputs.spec.tsx`, `called-inputs.tsx`, `event-gateway-issues.spec.tsx`, `repetition-limit.tsx`, `start-message-note.tsx`, `start-timer-fields.tsx`, `start-trigger-fields.spec.tsx`, `start-trigger-fields.tsx`, `time-editor.tsx`.
- `Q/bindings`: `binding-occurrence-text.spec.ts`, `binding-occurrence-text.ts`, `binding-start-fields.tsx`, `binding-start-lines.spec.ts`, `binding-start-lines.ts`, `binding-starts-note.tsx`, `binding-trigger-choice.spec.ts`, `binding-trigger-choice.ts`, `event-binding.spec.tsx`.
- `shared/api`: `binding-trigger-contract.spec.ts`, `binding-trigger-contract.ts`, `process-simulation-start-contract.ts`, `process-simulation-start-readers.spec.ts`, `process-simulation-start-readers.ts`, `run-start-contract.spec.ts`, `run-start-contract.ts`.
- `shared/process`: `event-race-text.spec.ts`, `event-race-text.ts`, `event-race-timeline-text.spec.ts`, `event-race-timeline-text.ts`, `next-start.spec.ts`, `next-start.ts`, `process-starts.spec.ts`, `process-starts.ts`, `run-start-text.spec.ts`, `run-start-text.ts`, `start-text.spec.ts`, `start-text.ts`.

Alterados:

- `P`: `block-catalog-test-kit.ts`, `block-catalog.spec.ts`, `block-catalog.ts`, `block-palette.spec.tsx`, `block-picker.spec.tsx`, `block-picker.tsx`, `block-symbol.spec.tsx`, `block-symbol.tsx`, `declaration-commands.spec.ts`, `declaration-commands.ts`, `editor-dialogs.tsx`, `mapping-commands.ts`, `simulation-dialog.tsx`, `simulation-step-details.spec.ts`, `simulation-step-details.ts`, `simulation-trail-text.spec.ts`, `simulation-trail-text.ts`, `use-simulation.ts`.
- `P/execucao`: `run-data.spec.tsx`, `run-situation.tsx`, `run-step-states.ts`.
- `P/model`: `block-notation-keywords.ts`, `block-notation.spec.ts`, `block-notation.ts`, `block-specs.spec.ts`, `block-specs.ts`, `blocks.ts`, `collaboration-test-kit.ts`, `connections.spec.ts`, `connections.ts`, `conversion.ts`, `data-mappings.spec.ts`, `data-mappings.ts`, `declarations.ts`, `draft-event-definitions.spec.ts`, `draft-event-definitions.ts`, `event-notation.spec.ts`, `event-notation.ts`, `fields.ts`, `iso-time.ts`, `timer-definition.ts`, `timer-until.ts`.
- `P/nodes`: `element-shape.spec.tsx`, `node-details.spec.ts`, `node-details.ts`, `node-types.ts`.
- `P/properties`: `available-data.tsx`, `block-events.tsx`, `block-fields.tsx`, `block-properties-flow.spec.tsx`, `block-properties.tsx`, `data-flow-mappings.spec.tsx`, `event-definition-row.tsx`, `panel-commands.ts`, `subprocess-call-field.spec.tsx`, `subprocess-call-field.tsx`, `time-inputs.spec.tsx`, `time-inputs.tsx`, `timer-definition-fields.spec.tsx`, `timer-definition-fields.tsx`, `timer-texts.ts`.
- `P/viewer`: `run-step-records.tsx`.
- `Q/automacoes`: `automation-action-row.tsx`, `automation-editor.spec.tsx`.
- `Q/bindings`: `binding-choice-fields.tsx`, `binding-draft.spec.ts`, `binding-draft.ts`, `binding-form.tsx`, `binding-item.tsx`, `binding-refusals.spec.ts`, `binding-refusals.ts`, `binding-removal.tsx`, `binding-text.spec.ts`, `binding-text.ts`, `bindings-list.tsx`, `process-bindings-field.tsx`, `process-bindings-test-kit.tsx`, `use-binding-activation.ts`, `use-version-milestones.ts`.
- `Q/details`: `process-section-test-kit.tsx`, `process-section.spec.tsx`, `process-situation.tsx`, `process-start.tsx`.
- `Q/model`: `fact-text-cases.ts`, `fact-text.ts`.
- `scss`: `_process-editor.scss`.
- `shared/api`: `binding-api-fake.ts`, `binding-api.spec.ts`, `binding-api.ts`, `binding-contract.ts`, `process-api-simulation.spec.ts`, `process-api.spec.ts`, `process-api.ts`, `process-contract-readers.ts`, `process-contract.ts`, `process-simulation-contract.ts`, `process-simulation-trail-readers.ts`, `run-contract-readers.ts`, `run-contract.ts`.
- `shared/process`: `step-marks.ts`, `timeline-text.ts`, `wait-withdrawals.ts`.

Removidos:

- `P/properties`: `event-fields.spec.tsx`, `event-fields.tsx`.

**E2E (`backoffice-e2e`)**: 26 alterados e 18 novos.

Novos:

- `src`: `board-event-bindings.spec.ts`, `process-called-data.spec.ts`, `process-event-gateway.spec.ts`, `process-multiple-starts.spec.ts`, `process-start-message.spec.ts`, `process-start-signal.spec.ts`, `process-start-timer.spec.ts`.
- `src/support`: `process-assembly-screen.ts`, `process-called-data.ts`, `process-event-gateway.ts`, `process-event-simulation.ts`, `process-start-samples.ts`, `process-start-screen.ts`.
- `src/support/board-service`: `binding-trigger.ts`.
- `src/support/execution`: `event-race.ts`, `process-starts.ts`, `run-starts.ts`, `wait-withdrawal.ts`.

Alterados:

- `.`: `AGENTS.md`.
- `.agents/rules`: `simulated-run.md`.
- `src`: `process-editor-reference.spec.ts`.
- `src/support`: `binding-screen.ts`, `board-setup.ts`, `process-delivery-screen.ts`, `process-shapes-sample.ts`.
- `src/support/board-service`: `binding-handlers.ts`, `card-placement.ts`, `card-process-handlers.ts`, `card-runs.ts`, `execution-port.ts`, `records.ts`, `views.ts`, `world.ts`.
- `src/support/execution`: `child-opening.ts`, `process-runs.ts`, `records.ts`, `run-entries.ts`, `run-termination.ts`, `step-graph.ts`, `step-settings.ts`, `waits.ts`.
- `src/support/process-service`: `node-types.json`, `records.ts`.
- `src/support/run-service`: `run-handlers.ts`.
