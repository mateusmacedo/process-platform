# Inícios por evento no quadro (issues #198, #199, #200, #201, #162 e #167), vínculo e `board`: retorno

**Situação: FINAL.** O código, os testes, o OpenAPI e os READMEs do `board` estão escritos. **Nada foi compilado, formatado nem testado**: o pedido deixa a validação com quem orquestra. Sem commit.

Base: `811ef7d1c`.

**O que pede atenção antes do merge**:

1. A profundidade da cadeia se perde quando a ocorrência passa pelo quadro (bloqueio B1, seção 10). O limite de 5 da D24 não corta um laço entre dois processos enquanto a lib `outbox` recusar profundidade sem automação.
2. O painel de hoje, ao editar e salvar um vínculo por evento, pode gravá-lo como vínculo por coluna (seção 6, "O que fica errado na tela"). O painel novo precisa entrar no mesmo PR.

Siglas dos caminhos:

- `C` = `apps/backend/board/core/src/main/java/dev/processplatform/board/core`
- `P` = `packages/board-persistence/src/main/java/dev/processplatform/board/persistence`
- `R` = `apps/backend/board/src/main/java/dev/processplatform/board`
- `W` = `apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer`
- `KT`, `PT`, `RT`, `WT` = os mesmos pacotes em `src/test/java`; `KF` = o pacote do núcleo em `src/testFixtures/java`

"Desenho 03" é o `plans/backend/13-partes/03-inicio-por-evento.md`. Na seção 1, as linhas são as da base; da seção 2 em diante, as do código como está na worktree (o `spotlessApply` pode mudá-las).

## 1. O que já existia no vínculo do quadro com o processo

As linhas são as da base.

| Parte                | O que já existia                                                                                       | Arquivo e linha                                                                                                         | O que falta                                                    |
| -------------------- | ------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------- |
| Gatilho              | Só a entrada de um cartão numa coluna, por uma pessoa: coluna e filtro de tipo                         | `C/domain/model/BindingTrigger.java:10`                                                                                 | O gatilho por evento e o Início escolhido (#198, #199)         |
| Termos               | Gatilho, versão do processo, marcos, colunas protegidas, política manual e coluna cheia                | `C/domain/model/BindingTerms.java:19`                                                                                   | Nada além do gatilho                                           |
| Remoção de coluna    | A coluna de início, a do marco e a protegida seguram a remoção                                         | `C/domain/model/BindingTerms.java:80`, `C/domain/model/BoardBindings.java` (`requireUnused`)                            | Vale também para a coluna em que o cartão da ocorrência nasce  |
| Ativação             | Confere coluna, tipo, versão, marcos e colunas protegidas; cada recusa é um campo de `binding_invalid` | `C/domain/model/BindingActivation.java:80`, `:104`, `:120`; `C/application/service/ActivateBinding.java:90`             | Os Inícios da versão, a D22 e a unicidade (D04, D12)           |
| Versão do processo   | Número, situação e marcos                                                                              | `C/domain/model/PublishedVersion.java:11`; `R/adapters/out/rest/DocumentMilestones.java:19` lê o documento inteiro      | Os Inícios do nível de cima do documento                       |
| Fatos do vínculo     | `binding.activated.v1` e `binding.removed.v1`, com `version` no corpo                                  | `C/domain/model/BindingFact.java:13`, `:28`                                                                             | O corpo do esquema: `bindingVersion` e `trigger`               |
| Publicação           | O tipo com esquema em `packages/contracts` sai pela outbox                                             | `P/CommandRecords.java:72` (`Messages.withSchemas()`)                                                                   | Nada: com os esquemas novos, os dois fatos já saem             |
| Início por coluna    | O movimento e a criação por uma pessoa reservam a execução e gravam o pedido                           | `C/domain/model/BoardBindings.java:80`, `:104`; `C/domain/model/CardRunning.java:56`                                    | O ponto de início no pedido                                    |
| Início manual        | A chave do vínculo, com o tipo do cartão                                                               | `C/domain/model/BoardBindings.java:39`                                                                                  | Recusar o vínculo por evento e levar o Início escolhido        |
| Pedido de início     | `run.start-requested.v1`, sem Início e sem ocorrência                                                  | `C/domain/model/CardFact.java:375`                                                                                      | `occurrenceId`, `start` e o gatilho `event`                    |
| Como começou         | `column`, `manual` e `automation`                                                                      | `C/domain/model/RunTrigger.java:13`                                                                                     | `event`                                                        |
| Gravação do vínculo  | Transação com a versão em uso, a versão guardada, o recibo e a outbox                                  | `P/DynamoBindings.java:119`, `:120`                                                                                     | As reservas por processo e por nome de mensagem                |
| Exclusão do quadro   | Apaga a partição do quadro e o nome reservado, sem ler os vínculos                                     | `P/DynamoBoards.java:198`                                                                                               | Soltar as reservas e avisar o `run` de cada vínculo por evento |
| Espera por vaga      | Fila por coluna, com um item por **cartão**, admitida pelo stream e pelo reconciliador                 | `C/domain/port/out/CapacityWaits.java`; `C/application/service/ApplyMilestone.java:71`; `P/DynamoCapacityWaits.java:51` | A ocorrência ainda não tem cartão: não cabe no item de hoje    |
| Fila de entrada      | Marco, criação pela integração, encerramento, decisão de tarefa e troca de reserva                     | `W/adapters/in/queue/InboxCommands.java:41` a `:45`                                                                     | `card.start-requested.v1`                                      |
| Linha do resultado   | `Inbox message handled`, com `result` e `detail`                                                       | `W/adapters/in/queue/CommandsHandler.java:131`                                                                          | Nada: o comando novo devolve um `Handling`                     |
| Criação pelo sistema | O cartão pedido pela integração, com recusa reconhecida sem DLQ                                        | `C/application/service/CreateCardFromIntegration.java:34`                                                               | O caso da ocorrência, com a reserva e o ponto de início        |
| API                  | `GET`, `PUT` e `DELETE` do vínculo, só com gatilho por coluna                                          | `R/adapters/in/rest/BoardBindingsResource.java:72`, `:111`, `:157`; `BindingRequest.java:31`; `BindingResponse.java:26` | O gatilho por evento, o Início escolhido e as ocorrências      |

## 2. Decisões

Cada uma com as opções, a escolhida, o porquê e a fonte. As minhas são Q1 a Q23; D04, D12, D22, D23 e D24 são as do desenho 03.

### Vínculo (#198 e #199 a #201)

**Q1. Forma do gatilho no núcleo.**

- Opções: (a) interface selada, `ByColumn` e `ByEvent`; (b) um record só, com um tipo e campos opcionais.
- Escolhida: (a), em `C/domain/model/BindingTrigger.java:10`.
- Por quê: o `switch` do compilador cobra os dois casos onde o gatilho decide algo, e o por evento não carrega Início escolhido nem filtro de tipo que não valem para ele. A issue #199 já cita a interface selada.

**Q2. De onde vêm os Inícios da versão.**

- Opções: (a) ler os Inícios do documento publicado, já buscado pelo `ProcessClient`, num leitor pequeno da API do `board`; (b) usar o `ProcessStart.of(graph)` do `process-graph`, que o núcleo do `board` já tem como dependência (`apps/backend/board/core/build.gradle`), e montar o grafo com a lib `process-document`.
- Escolhida: (a), em `R/adapters/out/rest/DocumentStarts.java:30`, com o tipo próprio `C/domain/model/ProcessStart.java:12`.
- Por quê: a (b) pede uma dependência nova (`process-document`), que o pedido manda evitar, e uma classe que só existe na branch do núcleo. O que o quadro usa são cinco campos. O preço é a forma do documento lida em dois lugares. Conferi por leitura que ela é a mesma do `retorno-inicios-nucleo.md` (seção "JSON do documento": `eventDefinitions`, `eventDefinitionRefs`, `messageRef`, `signalRef`).
- Com as duas branches juntas, vale reavaliar a (b).

**Q3. Um campo de coluna para os dois gatilhos.**

- Opções: (a) `triggerColumnId` nos dois; (b) um campo próprio, como `birthColumnId`, no por evento.
- Escolhida: (a). No por evento, é a coluna em que o cartão nasce.
- Por quê: a remoção da coluna, a coluna de conclusão e a coluna protegida seguem as mesmas regras nos dois, e o corpo do `PUT` continua compatível: `trigger` ausente vale `column`.

**Q4. Qual Início o vínculo por coluna usa.**

- Opções: (a) sempre gravar o Início no vínculo; (b) gravar só o que a pessoa escolheu.
- Escolhida: (b). Com um Início sem gatilho, o pedido segue sem `start`; com mais de um, a ativação recusa em `startNodeId` até a pessoa escolher (`C/domain/model/BindingActivation.java:162`); o escolhido vai no pedido como `{nodeId, kind: "none"}`.
- Por quê: o vínculo gravado antes não muda, e o caso comum não ganha campo. O documento sem nenhum Início descrito não recusa o vínculo por coluna: o `run` confere de novo no pedido.

**Q5. Garantia da unicidade (D04 e D12).**

- Opções: (a) uma leitura dos vínculos do workspace antes de gravar; (b) um item de reserva por processo e por nome de mensagem, gravado com condição na transação do vínculo.
- Escolhida: (b), em `P/EventStartItem.java:21`. A leitura de antes (`P/DynamoBindings.java:103`) existe só para a recusa dizer qual vínculo, de qual quadro, já usa o nome.
- Por quê: o pedido exige que a garantia seja da gravação. Quem perde a corrida recebe a disputa, lê de novo e responde com o dono. O sinal não reserva nada (D12).

**Q6. Quadro excluído com vínculo por evento em uso.**

- Opções: (a) apagar as reservas e publicar um `binding.removed.v1` por vínculo na mesma transação; (b) recusar a exclusão até a pessoa remover o vínculo.
- Escolhida: (b), `409 conflict`, em `C/application/service/DeleteBoard.java:69`.
- Por quê: a exclusão do quadro já usa até o teto de 100 ações da transação, e a inscrição que sobrasse no `run` dispararia para um quadro que não existe. O preço é um passo a mais para a pessoa.

**Q7. Tipo do cartão que nasce de um evento.**

- Opções: (a) tipo padrão; (b) a pessoa escolhe o tipo no vínculo, como a seção 4.10 do desenho 03 sugere.
- Escolhida: (a). `cardTypeId`, `cardTypeMatch` diferente de `default` e `startNodeId` com `trigger: event` respondem `400 invalid_input`.
- Por quê: um tipo do catálogo pode ter campos obrigatórios, e o comando do `run` não traz valores para eles. **Diverge do desenho 03, seção 4.10**: se o mantenedor quiser o tipo, falta decidir de onde vêm os campos.

**Q8. Fatos do vínculo no formato do esquema.**

- Opções: (a) mapear `version` para `bindingVersion` só na publicação; (b) mudar o corpo do fato.
- Escolhida: (b), em `C/domain/model/BindingFact.java:16`.
- Por quê: um corpo só na outbox. O corpo dos dois fatos é conferido contra o esquema em `PT/PublishedFactsContractTest`.
- **Efeito**: com os esquemas em `packages/contracts`, ativar e remover **qualquer** vínculo, inclusive por coluna, publica os dois fatos. O `run` precisa ignorar `trigger: column`.

### O comando `card.start-requested.v1`

**Q9. O que identifica a repetição.**

- Opções: (a) o `eventId` da mensagem, como nos outros comandos; (b) o `occurrenceId`.
- Escolhida: (b), como resumo SHA-256 (`C/domain/model/EventOccurrence.java:25`), sob a chave `event-start:<resumo>`.
- Por quê: o `run` pode mandar a mesma ocorrência em outra mensagem, com outro `eventId`. O resumo existe porque o id passa do tamanho de uma chave de idempotência (128). O recibo é gravado nos três desfechos (cartão, espera e recusa) e vale 30 dias.

**Q10. Ordem das recusas.**

- Escolhida: vínculo ou quadro que não existe (`binding_not_found`, só no resultado, porque não há onde contar), `binding_removed`, `binding_version_replaced`, `start_not_in_binding`, `automation_chain_limit`, `column_removed`, `column_locked` (`C/application/service/CreateCardForEventStart.java:109`).
- Opções: não havia ordem na fonte. A escolhida vai do que invalida o pedido inteiro ao que é estado da coluna.
- Por quê: um código só por ocorrência, sempre o mais geral.

**Q11. Onde a ocorrência espera e onde a recusa é contada.**

- Opções: (a) na partição do quadro, como a espera dos marcos; (b) numa partição própria do quadro, `WS#<ws>#BOARD#<id>#OCCURRENCES`; (c) reusar o item de espera dos cartões.
- Escolhida: (b), pela porta `C/domain/port/out/StartOccurrences.java:38` e o adaptador `P/DynamoStartOccurrences.java:60`.
- Por quê: em (c), o item é do cartão, que ainda não existe; em (a), a fila sem teto estouraria a exclusão do quadro. A recusa é um contador por vínculo e código, com o instante da última e TTL de 30 dias.

**Q12. Coluna cheia (D23).**

- Escolhida: `exceed` cria acima do limite, com o `card.wip-limit-exceeded.v1`; `wait` segura o pedido na fila da coluna, também quando há vaga mas outra espera chegou antes (`C/application/service/CreateCardForEventStart.java:162`).
- Opções para a prioridade: (a) uma fila só, por chegada; (b) os marcos antes das ocorrências.
- Escolhida: (b). Por quê: o cartão do marco já está no quadro, com execução parada; a ocorrência ainda não abriu nada.
- **Sem prazo**: a D23 não dá um à ocorrência. Ela sai com a vaga, a recusa ou a exclusão do quadro.

**Q13. Com qual versão a ocorrência que esperou vira cartão.**

- Opções: (a) a versão que a aceitou, enquanto o vínculo estiver em uso; (b) recusar se outra versão entrou em uso.
- Escolhida: (a) (`C/application/service/OccurrenceAdmission.java:121`). O vínculo removido a recusa.
- Por quê: ela foi aceita antes da troca, como o cartão em execução, que segue a versão fixada.

**Q14. Quem tira da fila.**

- Opções: (a) estender `AdmitCapacityWaits` e `ReconcileCapacityWaits`; (b) casos de uso próprios, chamados pelos mesmos avisos.
- Escolhida: (b): `AdmitWaitingOccurrences` no `stream` e `ReconcileWaitingOccurrences` no `reconciler`, até 10 por passagem e 100 colunas por execução.
- Por quê: o resultado de um é a resposta ao `run`, e o do outro, um cartão novo; juntar daria um caso de uso com duas metades.
- **Custo**: o `reconciler` passa a fazer um segundo `Scan` do `gsi2` por minuto. As duas filas dividem os 50 s da execução.

**Q15. Cadeia (D24).** Com `automationId`, a profundidade segue adiante no pedido de início; sem ele, recomeça em 0 (`OccurrenceContexts.chainOf`). Não houve escolha: a lib `outbox` recusa profundidade sem automação. Ver o bloqueio B1.

**Q16. Dados do evento.**

- Opções: (a) gravar o pedido de início inteiro também no histórico do cartão; (b) tirar os valores do histórico.
- Escolhida: (b) (`P/CommandRecords.java:290`). Os valores vão só na mensagem ao `run` e no item que espera vaga.
- Por quê: o histórico é lido por qualquer pessoa do quadro. `toString` do ponto de início mostra só a contagem.

**Q17. Mensagem fora do esquema.**

- Opções: (a) recusar e reconhecer; (b) falhar, voltar à fila e ir para a DLQ.
- Escolhida: (b), como os outros comandos, dizendo só o nome do campo (`W/adapters/in/queue/CardCreations.java:93`).

### Resposta da API

**Q18. Como a rota mostra as ocorrências sem cartão.**

- Opções: (a) uma rota nova, `GET .../bindings/{key}/occurrences`; (b) um campo em cada item da lista que a tela já lê.
- Escolhida: (b), `occurrences`, omitido quando não há nada (`R/adapters/in/rest/BindingResponse.java:96`).
- Por quê: a tela mostra isso junto do vínculo, e uma rota nova custaria um pedido por vínculo. O preço é uma `Query` a mais por listagem. **O vínculo removido não está na lista**: a contagem `binding_removed` só aparece se a mesma chave voltar a ser usada.

**Q19. Sem rota nova no `board`, o BFF não muda.** As três rotas de vínculo já estão em `apps/backend/backoffice-bff/cmd/backoffice-bff/board_routes.go:26` a `:28`, e o BFF não lê o corpo.

### Estrutura

**Q20. `CardCreations` no consumidor.** O construtor do `InboxCommands` já tinha 7 parâmetros. Opções: um oitavo; ou um bean que junta as duas criações de cartão. Escolhida: o bean (`W/adapters/in/queue/CardCreations.java:35`).

**Q21. Sem medida nova.** Opções: nenhuma; uma contagem por resultado. Escolhida: nenhuma: a `MessageAge` cobre o tipo novo sozinha; a admissão dos marcos, que é a vizinha, também não mede nada; e a contagem das ocorrências, `StartOccurrences`, é do `run` (desenho 03, seção de observabilidade).

**Q22. Fixtures do núcleo nos testes do consumidor.** `apps/backend/board/consumer/build.gradle` ganhou `testImplementation testFixtures(project(':board-core'))`, como a API já tem (`apps/backend/board/build.gradle:51`). Opções: isso, ou copiar os quatro dublês para o consumidor. Escolhida: a dependência entre projetos, para não ter dois dublês da mesma porta. Não é biblioteca nova: os quatro artefatos do `testFixtures` já estão no `gradle.lockfile` do consumidor.

**Q23. O teste do Floci não deixa a ocorrência virar cartão.** Opções: (a) o caminho inteiro na tabela real; (b) a espera, a repetição e a recusa. Escolhida: (b), em `WT/adapters/in/stream/FlociWaitingOccurrencesTest`. Por quê: o cartão gravaria um `run.start-requested.v1` na outbox, e o `run` implantado abriria uma execução de verdade. O caminho do cartão está no `CreateCardForEventStartTest` e no `PT/DynamoStartOccurrencesTest`.

## 3. Folha de assinaturas

| O quê                 | Assinatura                                                                                                                                                 | Onde                                                        |
| --------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| Gatilho               | `BindingTrigger.ByColumn(column, cardType, start)` e `ByEvent(column)`; `value()` é `column` ou `event`                                                    | `C/domain/model/BindingTrigger.java:33`                     |
| Início da versão      | `ProcessStart(nodeId, name, kind, definitionId, eventName)`, com `Kind` `none`, `timer`, `signal` e `message`                                              | `C/domain/model/ProcessStart.java:12`                       |
| Reserva do workspace  | `EventStartClaim(subject, name, board, key)`, `Held(claim, boardName)` e `Changes(taken, left)`                                                            | `C/domain/model/EventStartClaim.java:16`                    |
| Versão do vínculo     | `BoardBindingVersion(..., active, eventStarts)`, `startsByEvent()`, `waitsFor(nodeId)`                                                                     | `C/domain/model/BoardBindingVersion.java:69`                |
| Ponto de início       | `RunStartPoint.plain(nodeId)` e `byEvent(nodeId, kind, definitionId, values)`                                                                              | `C/domain/model/RunStartPoint.java:36`                      |
| Ocorrência            | `EventOccurrence(id, start)`, `digest()`; `EventStartRequest(board, key, bindingVersion, run, title, occurrence)`                                          | `C/domain/model/EventStartRequest.java:10`                  |
| Espera e recusa       | `OccurrenceWait(request, column, since, cause, chain)`; `OccurrenceRefusal`; `BindingOccurrences(waiting, refused)`                                        | `C/domain/model/OccurrenceRefusal.java:8`                   |
| Porta das ocorrências | `create`, `hold` e `refuse` (verdadeiro na primeira vez), `oldest`, `all`, `drop`, `of`                                                                    | `C/domain/port/out/StartOccurrences.java:38`                |
| Criação               | `CreateCardForEventStart.execute(Command(delivery, request, chainDepth, automationId))` devolve o `Handling`                                               | `C/application/service/CreateCardForEventStart.java:84`     |
| Admissão              | `AdmitWaitingOccurrences.execute(AdmitCapacityWaits.Command)`; `ReconcileWaitingOccurrences.execute()` devolve `Report(found, outcomes, failed, deferred)` | `C/application/service/ReconcileWaitingOccurrences.java:40` |
| Lista dos vínculos    | `ListBindings.execute` devolve `BindingsOverview(bindings, occurrences)`                                                                                   | `C/application/service/BindingsOverview.java:15`            |
| Pedido de início      | `CardFact.RunStartRequested` com `occurrenceId` e `start` opcionais                                                                                        | `C/domain/model/CardFact.java:378`                          |

## 4. Cada requisito das issues, na camada do quadro

| Issue       | O que ela pede do quadro                                                                                                                                                                                       | Onde ficou                                                                                                                                                     | Situação                                                                                                                    |
| ----------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- |
| #198        | O vínculo por coluna ou manual começa pelo Início sem gatilho; com mais de um, a pessoa escolhe e o vínculo guarda                                                                                             | `C/domain/model/BindingActivation.java:162`; `C/domain/model/CardRunning.java:25`; provas em `KT/domain/model/BindingStartsTest` e `CardRunningTest`           | feito                                                                                                                       |
| #198        | Recusa com código e texto                                                                                                                                                                                      | `binding_invalid`, com o campo `startNodeId` ou `processVersion` e o texto em `fields`; `RT/adapters/in/rest/BoardBindingsResourceTest`                        | feito; o texto no painel é do agente do painel                                                                              |
| #199        | Vínculo por evento, com a versão que recebe o gatilho e a coluna do cartão                                                                                                                                     | `R/adapters/in/rest/BindingRequest.java:72`; `C/application/service/ActivateBinding.java:130`                                                                  | feito                                                                                                                       |
| #199        | Versão antiga recusada, com o texto para publicar uma nova (D22)                                                                                                                                               | `C/domain/model/BindingActivation.java:193`                                                                                                                    | feito                                                                                                                       |
| #199        | Um vínculo por evento por processo (D04)                                                                                                                                                                       | `P/EventStartItem.java:40`; `PT/DynamoEventBindingsTest`                                                                                                       | feito                                                                                                                       |
| #199        | `binding.activated.v1` e `binding.removed.v1` no formato do esquema                                                                                                                                            | `C/domain/model/BindingFact.java:30`; `PT/PublishedFactsContractTest`                                                                                          | feito                                                                                                                       |
| #199        | Cartão da ocorrência uma vez só, com a execução reservada (`runId` do comando) e o pedido de início                                                                                                            | `C/application/service/CreateCardForEventStart.java:45`; `C/application/service/OccurrenceBirth.java:61`; `KT/application/service/CreateCardForEventStartTest` | feito                                                                                                                       |
| #199        | Coluna cheia: exceder ou esperar (D23)                                                                                                                                                                         | `C/application/service/OccurrenceAdmission.java:40`; `AdmitWaitingOccurrencesTest`, `ReconcileWaitingOccurrencesTest`                                          | feito, sem a "nova tentativa pela tela" que o desenho 03 cita (linhas 313 a 320): sem prazo, não há espera vencida a tentar |
| #199        | Versão do processo desativada na hora do disparo aparece no vínculo                                                                                                                                            | Nada no quadro: o comando não diz a situação da versão, e o item do vínculo com as recusas do disparo é do `run` (desenho 03, `StartSubscriptionsResource`)    | do agente da execução                                                                                                       |
| #200        | Vínculo por sinal, sem dono do nome (D12)                                                                                                                                                                      | `C/domain/model/EventStartClaim.java:32` não reserva o sinal                                                                                                   | feito                                                                                                                       |
| #200        | Cadeia acima do máximo aparece no vínculo (D24)                                                                                                                                                                | `C/domain/model/ChainGuard.java:31`, contada como `automation_chain_limit`                                                                                     | feito para a profundidade que chega; **ver B1**                                                                             |
| #201        | Um nome de mensagem, um vínculo no workspace (D12), e a recusa diz qual o usa                                                                                                                                  | `C/domain/model/BindingActivation.java:213`                                                                                                                    | feito                                                                                                                       |
| #162 e #167 | Nada: o desenho das partes 7 e 12 (`plans/backend/13-partes/07-e-12-gateway-de-eventos-e-chamada.md`) só cita o cartão para dizer que uma versão chamada também começa por ele (C04, linha 105), o que já vale | nenhum arquivo                                                                                                                                                 | nada a fazer                                                                                                                |

## 5. Observabilidade

O que a base já dá sozinha: `request_completed`, trace e medidas por rota nas três rotas do vínculo; `MessageAge` por tipo de mensagem, o span `process card.start-requested.v1` e as chaves do MDC no `CommandsHandler`; o span `process <tipo>` no `stream` e o `process reconciler`.

O que foi escrito:

| Caso                     | Linha                                                                                                                                                                    | Prova                                                                    |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------ |
| Ocorrência chega         | `Inbox message handled ... type=card.start-requested.v1 result=APPLIED detail=card created cardId=<id>`                                                                  | `WT/adapters/in/queue/CardStartObservabilityTest.writesTheCreatedCard`   |
| Repetida                 | `result=IGNORED detail=occurrence already handled`                                                                                                                       | `writesTheRepeatedOccurrence`                                            |
| À espera de vaga         | `result=APPLIED detail=waiting for a slot`                                                                                                                               | `writesTheOccurrenceThatWaitsForASlot`                                   |
| Recusada                 | `result=REFUSED detail=<código>`                                                                                                                                         | `writesTheReasonOfTheRefusal`                                            |
| Sai da fila de espera    | `Waiting occurrence handled occurrenceId=... bindingKey=... result=... detail=... waitingSince=...`, com `workspaceId`, `operationId`, `runId` e `boardId` da ocorrência | `WT/adapters/in/stream/OccurrenceLinesTest`, `OutboxFactsLogContextTest` |
| Reconciliador            | `Waiting occurrences reconciled found=... created=... refused=... dropped=... failed=... deferred=...`, em `WARN` com falha ou adiada                                    | `ReconcilerHandlerTest`                                                  |
| Mensagem fora do esquema | `Inbox message failed; SQS delivers it again`, em `WARN`, com a exceção que diz só o campo                                                                               | `givesTheMalformedMessageBackToTheQueue`, `InboxCommandsCardStartTest`   |

Nenhum título nem valor do evento em log, MDC, exceção ou medida: `CardStartObservabilityTest.neverShowsTheTitleOrTheValuesOfTheEvent` e `OccurrenceLinesTest.neverWritesTheTitleOrTheValuesOfTheEvent` procuram um valor conhecido. A recusa registrada no vínculo guarda só o código (`PT/DynamoStartOccurrencesTest`).

A linha `Inbox message handled` sai em `INFO` nos quatro casos, como nos outros comandos.

O que falta ou ficou fora:

- **#200, "a cadeia acima do máximo escreve `WARN` com a profundidade e o nome do sinal"**: essa linha é da rota do `run` (desenho 03, linha 508). No quadro, a recusa sai em `INFO`, só com o código, e aparece no vínculo. O comando não traz o nome do sinal.
- O critério da #199 "o `board` escreve `Inbox message handled` com o resultado certo em cada caso" está coberto por teste, ainda não rodado.
- A falha numa coluna do reconciliador só soma em `failed`, sem a causa no log. É o que o vizinho `ReconcileCapacityWaits` já faz; mudar pede os dois juntos.
- As recusas do `PUT` (`422`) não têm linha própria, como as demais rotas (lacuna 12 do guia).
- Painel do Grafana, guia e runbook da DLQ (a linha do `card.start-requested.v1`): fora da minha lista.

## 6. O que o painel precisa saber

Nenhuma rota nova: as três rotas de vínculo ganharam campos.

### Gravar o vínculo por evento

`PUT /panel-api/v1/workspaces/{ws}/boards/{boardId}/bindings/compras`

```json
{
  "trigger": "event",
  "triggerColumnId": "c-pedidos",
  "processId": "6d5c4b3a-2918-4706-9f5e-4d3c2b1a0f9e",
  "processVersion": 5,
  "milestones": [{ "milestone": "Aprovado", "columnId": "c-aprovados" }],
  "guardedColumnIds": [],
  "manualColumnChangesDuringRun": "allowed",
  "onAutomatedMoveAtCapacity": "wait"
}
```

`trigger` ausente vale `column`. `onAutomatedMoveAtCapacity` vale também para o cartão que nasce: `exceed` (o padrão) cria acima do limite, `wait` segura até a vaga.

### Gravar o vínculo por coluna com o Início escolhido

```json
{
  "trigger": "column",
  "triggerColumnId": "c-todo",
  "startNodeId": "balcao",
  "cardTypeMatch": "any",
  "processId": "6d5c4b3a-2918-4706-9f5e-4d3c2b1a0f9e",
  "processVersion": 5
}
```

`startNodeId` só é preciso quando a versão tem mais de um Início sem gatilho.

### Resposta do `PUT` por evento

```json
{
  "bindingKey": "compras",
  "version": 2,
  "trigger": {
    "kind": "event",
    "event": "process.startOccurred",
    "origin": "system",
    "columnId": "c-pedidos",
    "cardTypeMatch": "default",
    "cardTypeId": null,
    "starts": [
      { "nodeId": "todo-mes", "name": "Todo mês", "kind": "timer" },
      {
        "nodeId": "pedido-recebido",
        "name": "Pedido recebido",
        "kind": "message",
        "eventName": "pedido-recebido"
      }
    ]
  },
  "processId": "6d5c4b3a-2918-4706-9f5e-4d3c2b1a0f9e",
  "processVersion": 5,
  "milestones": [{ "milestone": "Aprovado", "columnId": "c-aprovados" }],
  "guardedColumnIds": [],
  "manualColumnChangesDuringRun": "allowed",
  "onAutomatedMoveAtCapacity": "wait",
  "activatedBy": "p-ana",
  "activatedAt": "2026-12-26T14:00:00Z",
  "active": true
}
```

No por coluna, `trigger` é `{"kind": "column", "event": "card.enteredColumn", "origin": "human", "columnId", "cardTypeMatch", "cardTypeId"}`, mais `startNodeId` quando a pessoa escolheu. `starts`, `startNodeId`, `eventName` e `occurrences` faltam quando não se aplicam.

### A lista, com as ocorrências que não viraram cartão

`GET /panel-api/v1/workspaces/{ws}/boards/{boardId}/bindings`: cada item é o corpo acima, mais, quando há alguma:

```json
{
  "occurrences": {
    "waiting": 3,
    "refused": [
      {
        "code": "binding_version_replaced",
        "count": 2,
        "lastAt": "2026-12-26T14:05:32Z"
      }
    ]
  }
}
```

| Código                     | O que aconteceu, para o texto da tela                  |
| -------------------------- | ------------------------------------------------------ |
| `binding_removed`          | O vínculo saiu do quadro depois do evento              |
| `binding_version_replaced` | Outra versão do vínculo entrou em uso depois do evento |
| `start_not_in_binding`     | A versão do vínculo não espera esse Início             |
| `automation_chain_limit`   | Um processo disparou o outro além de 5 vezes seguidas  |
| `column_removed`           | A coluna em que o cartão nasceria saiu do quadro       |
| `column_locked`            | A coluna em que o cartão nasceria está travada         |

A contagem some 30 dias depois da última recusa com o mesmo código (o TTL do DynamoDB pode levar mais algumas horas).

### As recusas do `PUT`

`422`, `error.code` `binding_invalid`, com o texto pronto em `error.fields`:

```json
{
  "error": {
    "code": "binding_invalid",
    "message": "O vínculo não pode ser ativado: confira os campos recusados.",
    "requestId": "…",
    "fields": [
      {
        "name": "processVersion",
        "message": "A mensagem pedido-recebido já inicia outro processo: o vínculo compras do quadro Suprimentos a recebe."
      }
    ]
  }
}
```

| Campo            | Texto                                                                                          |
| ---------------- | ---------------------------------------------------------------------------------------------- |
| `startNodeId`    | A versão 5 do processo tem 2 inícios sem gatilho: escolha por qual deles o vínculo começa.     |
| `startNodeId`    | O início escolhido não existe na versão 5 do processo.                                         |
| `startNodeId`    | O início escolhido começa por evento: escolha um sem gatilho.                                  |
| `processVersion` | A versão 5 do processo só começa por evento: use um vínculo por evento.                        |
| `processVersion` | A versão 5 do processo não tem início por evento: publique uma versão nova com ele.            |
| `processVersion` | A mensagem `<nome>` já inicia outro processo: o vínculo `<chave>` do quadro `<nome>` a recebe. |
| `processId`      | O processo já inicia por evento: o vínculo `<chave>` do quadro `<nome>` está ativo.            |

`400 invalid_input`: `trigger` fora de `column` e `event`, e, com `event`, `startNodeId`, `cardTypeId` ou `cardTypeMatch` diferente de `default`. `409 conflict` ao excluir o quadro: "O vínculo `<chave>` inicia o processo por evento: remova-o antes de excluir o quadro." O início manual por um vínculo por evento responde `422 binding_invalid` no campo `bindingKey`: "O vínculo `<chave>` só inicia por evento: escolha um vínculo por coluna."

### O histórico do cartão

O item `run.start-requested.v1` ganha `trigger: "event"`, `occurrenceId` e `start` (`nodeId`, `kind`, `definitionId`), sem os valores. O autor do cartão que nasce de evento é `system`.

### O que fica errado na tela até o painel mudar

Conferido por leitura; `F` = `apps/frontend/backoffice/src`.

- **Salvar um vínculo por evento pode trocá-lo por um de coluna.** `F/shared/api/binding-contract.ts:73` lê só a coluna e o tipo, sem o `kind`, e `F/shared/api/binding-api.ts:68` monta o `PUT` sem `trigger`, que vale `column`. Se a versão também tem um Início sem gatilho, a gravação passa, e o processo deixa de iniciar por evento sem aviso. Se só tem Inícios por evento, o `board` recusa com `422`.
- **O vínculo por evento aparece como "cartão entra na coluna"**, porque `F/app/(painel)/quadro/bindings/binding-text.ts:117` só conhece esse gatilho.
- **O Início escolhido se perde ao salvar** um vínculo por coluna: o `PUT` sai sem `startNodeId`, e o `board` recusa com `422` na versão com mais de um Início sem gatilho.
- **A execução por evento não abre no painel**: `F/shared/api/run-contract-readers.ts:58` aceita só `column`, `manual` e `automation`, e recusa a leitura inteira. É da rota do `run`, mas o valor nasce aqui.
- **Não quebra**: o histórico do cartão (`F/app/(painel)/quadro/model/fact-text.ts:282` não lê o gatilho) e as respostas simuladas do e2e, que não trazem `kind`: nenhum campo do `TriggerResponse` é obrigatório no `openapi.yaml`.

## 7. O que muda em relação aos ADRs

Nenhum ADR foi alterado. O texto abaixo é o material para o ADR 0063 e as notas dos outros.

- **ADR 0030 (fronteira dos serviços)**: a fronteira fica igual: o cartão, o vínculo e a reserva são do `board`, e a execução é do `run`. O que muda é quem começa: na linha 25, o início vinha sempre de um movimento ou de uma pessoa no `board`; agora o `run` também o pede, pelo `card.start-requested.v1`, e o `board` responde com o mesmo `run.start-requested.v1`, na transação que cria o cartão.
- **ADR 0037 (modelo do `board`)**:
  - `BindingActivated` e `BindingRemoved` (linha 92) deixam de ser só do histórico: têm esquema e vão ao barramento, com `bindingVersion` e `trigger`;
  - o vínculo ganha o gatilho por evento, o Início escolhido no por coluna e duas regras do workspace: um vínculo por evento por processo e um por nome de mensagem;
  - o quadro com vínculo por evento em uso não é excluído;
  - o quadro ganha a fila das ocorrências que esperam vaga e a contagem das recusadas.
- **ADR 0040 (topologia de mensagens)**:
  - entram na tabela `binding.activated.v1` e `binding.removed.v1` (`board` → `run`) e `card.start-requested.v1` (`run` → `board`);
  - "O `board` inicia" (linha 17) ganha o terceiro caminho, sem pessoa: a ocorrência cria o cartão, reserva a execução com o `runId` do comando e pede o início;
  - o `run.start-requested.v1` leva `trigger: "event"`, `occurrenceId` e `start`.

O `apps/backend/board/README.md`, o do consumidor e o do `board-persistence` descrevem tudo isso sem citar o ADR 0063, que ainda não existe na base: o link entra quando ele entrar.

## 8. Permissões e infraestrutura

Conferido por leitura; **nenhuma mudança é necessária**.

- `apps/backend/board/consumer/serverless.yml`: a função de comandos já grava, lê, consulta e confere itens na tabela, e já tem `Scan` no `gsi2`, que a fila das ocorrências usa.
- `apps/backend/board/serverless.yml`: a API já lê e grava com condição. As rotas são as mesmas.
- O TTL das recusas usa o atributo `expiresAt`, já configurado em `infra/terraform/envs/local/data/main.tf:65`.
- A exclusão do workspace: o `workspace.deleted.v1` só vai ao `run` (`infra/terraform/envs/local/data/main.tf:285`). As reservas e as filas do `board` ficam, como os quadros já ficam hoje.

## 9. O que falta testar ou completar

- **Nada foi compilado, formatado nem testado.** Conferi por roteiro os imports, o balanceamento e a quantidade de argumentos de cada chamada. Tipos, nulidade e o CDI do Quarkus não.
- Também conferi por roteiro: a visibilidade dos membros usados de outro pacote, as declarações removidas que ainda tivessem uso, os `switch` sobre os tipos que mudaram e as bibliotecas de cada módulo contra o `gradle.lockfile`. Nada sobrou.
- Cobertura acima de 90%: não conferida.
- `FlociWaitingOccurrencesTest` grava na tabela que o `board-consumer` implantado também lê: se o reconciliador do minuto passar entre a gravação e a leitura, ele recusa a ocorrência antes do teste, e o teste falha. Rode de novo só ele.
- Há linhas acima de 80 colunas: o `spotlessApply` as refaz e pode mudar os números de linha citados aqui.
- O `openapi.yaml` foi escrito à mão, na forma que o gerador do Quarkus produz. O build pode regravá-lo: se houver diferença, vale a do build.
- O caminho de ponta a ponta (ativar, disparar, criar o cartão, abrir a execução) depende do `run` e fica para a conferência final no Floci.
- A imagem do vínculo, da espera e da recusa na tabela real só é provada pelos testes `@Tag("floci")`.

## 10. Bloqueios e divergências

**B1. A profundidade da cadeia se perde no caminho (D24). Pede decisão.**

O exemplo `packages/contracts/examples/card.start-requested.v1/valid/started-by-message.json` traz `chainDepth: 1` sem `automationId`, e o esquema aceita. O código não: três classes recusam uma sem a outra.

- `packages/outbox/src/main/java/dev/processplatform/outbox/OutboxEvent.java:53`
- `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/CausalChain.java:17`
- `C/domain/model/ChainLink.java:24`

Efeito hoje: o `run` não consegue gravar na outbox uma ocorrência causada por outro processo com a profundidade dela; e, se ela chegar, o `board` cria o cartão e recomeça a cadeia em 0. Dois processos que se disparam por sinal nunca chegam ao limite de 5. A recusa `automation_chain_limit` está pronta, com teste escrito, para a profundidade que o comando trouxer, com ou sem automação.

- Opções: (a) as três classes passam a aceitar profundidade sem automação (automação continua exigindo profundidade); (b) o `run` preenche `automationId` com algo que não é automação, como a chave do vínculo; (c) ficar sem o limite entre processos.
- Recomendada: (a). A (b) faria o histórico do cartão mostrar uma automação que não existe. Na (a), a terceira classe e o `OccurrenceContexts` são do `board`; as outras duas estão fora da minha lista. Não conferido: os outros leitores da profundidade na outbox e no `run`.

**B2. Tipo do cartão no vínculo por evento.** A tabela da seção 4.10 do desenho 03 (linha 443) põe "tipo de cartão" na tela do vínculo. O cartão nasce no tipo padrão (decisão Q7). O agente do painel não deve mostrar a escolha.

**B3. "Nova tentativa pela tela" (D23 do desenho 03).** Não foi construída: o pedido não a cita, e a recusa guarda só código, contagem e instante, sem o que seria preciso para tentar de novo.

**B4. `binding.activated.v1` de vínculo por coluna.** Passa a ser publicado também. O `run` tem de reconhecê-lo sem abrir inscrição.

**B5. Ordem de implantação.** O painel novo entra junto com o `board` (seção 6). O `run` que entende `trigger: "event"` entra antes do `board` (regra em `packages/contracts/README.md:129`).

**B6. Vínculos gravados antes não têm evento de ativação publicado.** Todos são por coluna, e a inscrição não depende deles: nada a refazer.

## 11. Testes a rodar, em ordem

Nada foi rodado. Sugestão, do núcleo para fora:

1. `:board-core:spotlessApply`, `:board-persistence:spotlessApply`, `:board:spotlessApply` e `:board-consumer:spotlessApply`.
2. `:board-core:testClasses`, `:board-persistence:testClasses`, `:board:testClasses` e `:board-consumer:testClasses`.
3. `:board-core:test`, começando por `BindingStartsTest`, `BindingActivationTest`, `CreateCardForEventStartTest`, `AdmitWaitingOccurrencesTest` e `ReconcileWaitingOccurrencesTest`.
4. `:board-persistence:test`, começando por `DynamoEventBindingsTest`, `DynamoStartOccurrencesTest` e `PublishedFactsContractTest`.
5. `:board:test`, começando por `DocumentStartsTest`, `ProcessPublishedVersionsTest` e `BoardBindingsResourceTest`; e a diferença do `openapi.yaml` depois do build.
6. `:board-consumer:test`, começando por `UseCasesTest`, `InboxCommandsCardStartTest`, `CardStartObservabilityTest`, `OccurrenceLinesTest` e `ReconcilerHandlerTest`.
7. No fim da entrega, com o Floci: `:board-consumer:flociTest`, com `FlociWaitingOccurrencesTest` novo.

O maior risco de quebra está nas assinaturas que mudaram: `BindingTrigger`, `BoardBindingVersion`, a porta `Bindings` e `CardFact.RunStartRequested`.

## 12. Arquivos por projeto

Fora destes, nada foi tocado. O `backoffice-bff` não tem mudança.

### board-core (`apps/backend/board/core`)

- Novos, código (19): `AdmitWaitingOccurrences`, `BindingsOverview`, `CreateCardForEventStart`, `OccurrenceAdmission`, `OccurrenceBirth`, `OccurrenceContexts`, `OccurrenceOutcome`, `OccurrencePorts`, `ReconcileWaitingOccurrences`, `BindingOccurrences`, `EventOccurrence`, `EventStartClaim`, `EventStartRequest`, `OccurrenceRefusal`, `OccurrenceWait`, `ProcessStart`, `RunStartPoint`, `Sha256`, `StartOccurrences`.
- Novos, testes (8): `AdmitWaitingOccurrencesTest`, `CreateCardForEventStartTest`, `OccurrenceSamples`, `ReconcileWaitingOccurrencesTest`, `BindingStartsTest`, `ProcessStartTest`, `Sha256Test`, `InMemoryStartOccurrences`.
- Alterados, código (19): `ActivateBinding`, `CardBirth`, `CreateCardFromIntegration`, `DeleteBoard`, `ListBindings`, `RemoveBinding`, `BindingActivation`, `BindingFact`, `BindingTrigger`, `BoardBindingVersion`, `BoardBindings`, `CardFact`, `CardMove`, `CardRunning`, `ChainGuard`, `Column`, `PublishedVersion`, `RunTrigger`, `Bindings`.
- Alterados, testes (19): `BindingCommandsTest`, `CardTreeCommandsTest`, `CreateCardStartTest`, `DeleteBoardTest`, `FixedProcessVersions`, `GuardedColumnsTest`, `PurchasesBoard`, `RemoveBindingTest`, `RunProtectionsTest`, `BindingActivationTest`, `BindingModelTest`, `BoardBindingsTest`, `CapacityWaitTest`, `CardRunningTest`, `ChainGuardTest`, `ColumnTest`, `ExecutionModelTest`, `BindingSamples`, `InMemoryBindings`.

### board-consumer (`apps/backend/board/consumer`)

- Novos, código (2): `CardCreations`, `OccurrenceLines`.
- Novos, testes (7): `CapturedLines`, `WaitingOccurrencesStub`, `CardStartMessages`, `CardStartObservabilityTest`, `InboxCommandsCardStartTest`, `FlociWaitingOccurrencesTest`, `OccurrenceLinesTest`.
- Alterados, código (6): `README.md`, `build.gradle`, `InboxCommands`, `OutboxFacts`, `ReconcilerHandler`, `UseCases`.
- Alterados, testes (13): `StreamTracingTest`, `FlociCommandsTest`, `FlociProcessEndAutomationTest`, `InboxCommandsCreateCardTest`, `FlociAutomationScenario`, `FlociAutomationsTest`, `FlociCapacityTest`, `FlociPublisherTest`, `OutboxFactsAutomationTest`, `OutboxFactsLogContextTest`, `OutboxFactsTest`, `ReconcilerHandlerTest`, `UseCasesTest`.

### board (`apps/backend/board`)

- Novos, código (1): `DocumentStarts`.
- Novos, testes (2): `InMemoryStartOccurrences`, `DocumentStartsTest`.
- Alterados, código (10): `README.md`, `openapi/openapi.yaml`, `BindingRequest`, `BindingResponse`, `BindingsResponse`, `BoardBindingsResource`, `BoardsResource`, `ProcessPublishedVersions`, `BindingUseCases`, `UseCases`.
- Alterados, testes (4): `BoardBindingsResourceTest`, `CardDelegationsResourceTest`, `FlociProfile`, `ProcessPublishedVersionsTest`.

### board-persistence (`packages/board-persistence`)

- Novos, código (4): `DynamoStartOccurrences`, `EventStartItem`, `OccurrenceWaitItem`, `OccurrenceWaitJson`.
- Novos, testes (3): `DynamoEventBindingsTest`, `DynamoStartOccurrencesTest`, `PublishedFactsContractTest`.
- Alterados, código (5): `README.md`, `BindingItem`, `BoardTable`, `CommandRecords`, `DynamoBindings`.
- Alterados, testes (6): `BindingItemCapacityTest`, `ChangeEntriesTest`, `DynamoBindingRemovalsTest`, `DynamoBindingVersionsTest`, `DynamoBindingsTest`, `DynamoCardRunsTest`.

### Plano

- Novos, código (1): `backend/13-levantamento/retornos/retorno-inicios-quadro.md`.

## 13. Avisos que não são desta mudança

- **Recibo da troca de reserva**: `P/DynamoRunSwapAnswers.java:36` grava `Map.of()` como imagem do recibo, e `P/ReceiptItem.java:75` lê `image.get("sk").s()`. Pela leitura, repetir a mesma troca daria `NullPointerException`, e não a resposta anterior. Não reproduzi nem corrigi.
- **Reconciliador**: a falha de uma coluna só soma em `failed`, sem a causa no log, em `ReconcileCapacityWaits` e, por consistência, no novo.
