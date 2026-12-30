# process-graph

Lib Java compartilhada com o grafo do processo e o interpretador, no pacote `dev.processplatform.process.graph`. Ela tem o grafo (`Graph`, `Node`, `Edge`, `Lane`, `Branch`), os 25 tipos de nó e o catálogo deles (`NodeKind`, `NodeTypes`, `NodeField`, `Ports`), o plano da execução (`RunLevel`, montado pelo compilador `RunCompiler` a partir do grafo e das versões publicadas que os subprocessos chamam), o interpretador puro (`Interpreter`, com o estado `RunState`, que conta as passagens de cada Laço e guarda os itens de cada "para cada" em curso (`RunCollection`), os acontecimentos `RunEvent`, os efeitos `RunEffect` e as recusas `RunRefusal`), a projeção do estado para a tela (`RunOpenSteps` e `RunOpenStep`, as etapas abertas com o formulário de cada uma, `RunStepStates`, o estado de cada etapa no diagrama, e `RunProgress`, o andamento de cada Laço e de cada "para cada" em curso), os campos de um formulário que aparecem com as respostas dadas (`FormVisibility`, pela regra de cada campo, [ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)), a porta `ExpressionEngine`, a linguagem das expressões que o domínio declara e um adaptador implementa (hoje, o [`process-cel`](../process-cel/README.md)), e o que a tarefa automatizada e o envio de mensagem executam a partir da semântica 3 ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)): a versão de atividade do catálogo (`ActivityType`, `ActivityRef`, `ActivityField`, `ActivityCategory`), a porta `ActivityTypes`, que o `process` e o `run-worker` implementam a partir de `packages/contracts`, os campos do resultado que vêm da saída da atividade (`ActivityBlocks`) e as regras que a publicação confere no bloco (`ActivityRules`, que devolve `ActivityProblem` e as conexões usadas, `ConnectionUse`, para quem tem as conexões conferir cada uma).

A lib existe para dois serviços usarem o mesmo interpretador: o `process` o usa na simulação, e o `run` no workflow, com atividades e sinais reais (o teste de equivalência entre os dois fica no `run-worker`) ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O que é só da modelagem fica no `process-core` (rascunho, revisões, publicação, simulação, validação do desenho e o erro `ProcessError`).

É Java puro e não tem dependência de produção: nenhum framework, nenhum SDK e nenhuma biblioteca de terceiros entram no classpath, e o compilador barra o import. O interpretador é uma função pura (sem I/O, sem relógio e sem número aleatório), para rodar igual na simulação e no workflow. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Pacotes

Os mesmos da rule `services-java` de `apps/backend`, sob `dev.processplatform.process.graph`:

- `domain/model`: o grafo, os tipos de nó, o plano e o interpretador, com as classes `Run*` que ele usa;
- `domain/port/out`: as portas `ExpressionEngine` e `ActivityTypes`.

## Atividades do catálogo (semântica 3)

A partir da semântica 3, a tarefa automatizada e o envio de mensagem executam uma atividade do catálogo no worker de atividades, em vez de abrir uma etapa para uma pessoa; a versão publicada antes guarda a semântica dela, e as etapas continuam concluídas por pessoa ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)). A lib não lê arquivo nem esquema: quem a usa traduz `packages/contracts/activities` para a porta `ActivityTypes` (`find(ActivityRef)`, `none()` e `of(...)`, que recusa versão repetida), e prazo, heartbeat e tentativa ficam fora dela, com o `run-worker`.

- **Catálogo de nós, versão 5**: os dois tipos ganham `activityType` (`<nome>.v<versão>`), `connectionId` e `inputMappings`, uma expressão por campo da entrada (`{ id, key, expression }`, o mesmo formato dos dados de entrada do subprocesso). `fields` continua opcional nos dois, porque as versões das semânticas 1 e 2 ainda abrem o formulário.
- **`ActivityBlocks.runsActivity(node, semantics)`**: a regra única de quem executa a atividade (semântica 3, tipo `automated-task` ou `send-message` e `activityType` preenchido). O desvio do workflow, os campos do resultado e as ações `reopen` e `skip` da etapa usam o mesmo predicado, para não divergirem.
- **`ActivityBlocks.activityResult(node, semantics, declarations, activities)`**: os campos do resultado do bloco que executa a atividade, uma propriedade da saída por campo (na atividade guiada por operação, os simples da operação do bloco); é também o que as etapas seguintes leem em `etapas.<bloco>.<propriedade>`. `OfferedStep.of(graph, semantics, activities)` e `RunLevel.of(..., activities)` (e `withChildRuns`) levam esse catálogo à validação das expressões e ao formulário da etapa; as assinaturas sem o catálogo delegam com `ActivityTypes.none()`.
- **`ActivityBlocks.inputOf(plan, state, ref, expressions)`**: calcula a entrada da atividade de uma etapa (`ActivityInput`: `values` pelo nome do campo, e `problems` com o campo e o motivo do que não se calcula). A expressão em branco não entra, e o endereço que não é de um bloco de atividade dá `ActivityInput.EMPTY`.
- **`ActivityRules.of(level, activities)`**: as regras que a validação e a publicação conferem no bloco (atividade escrita, no catálogo e, no envio de mensagem, de mensagem; conexão escrita; um campo obrigatório da entrada sem expressão; campo que a atividade não tem; campo repetido). Devolve `ActivityProblem`, com o código, o bloco, o campo da entrada em `itemId` e o campo do bloco em `field`; o serviço o traduz para o problema dele.
- **`ActivityRules.connectionUses(graph, activities)`**: as conexões que os blocos usam, também nos canvas internos, em `ConnectionUse`. Quem tem as conexões do workspace chama `use.check(tipoNoWorkspace)` para conferir a existência e o tipo, e a mesma lista dá o índice de uso gravado na publicação.

## Script

O `script-task` (a Script Task do BPMN 2.0) calcula os resultados que declara, sem pessoa e sem atividade ([ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)). Não depende da semântica da versão, porque nenhuma versão anterior tem o tipo.

- **`ScriptBlocks`**: o formato aceito (`text/x-cel`), os tipos de resultado e os campos com que uma pessoa informa os resultados no lugar do script, todos obrigatórios menos a caixa de seleção, que vale desmarcada.
- **Execução** (`RunScripts`): roda na chegada da ficha pelo `ExpressionEngine.evaluateScript`, grava os resultados como dado da etapa e segue, com `StepResolved` por `ENGINE`. Sem script, a etapa conclui como a tarefa abstrata.
- **Falha**: `NodeProblem` com o motivo e o erro `script_error`, que uma borda de erro captura. Sem captura, sai `ScriptStopped`, a ficha espera na etapa, e valem `Reopen`, `Skip` e `Complete` com os resultados, como na atividade que falhou.

## Erros (semântica 4)

A partir da semântica 4, o Error do BPMN 2.0 é declarado, lançado e capturado; a versão publicada antes guarda a semântica dela, e o Fim e a borda se comportam como antes ([ADR 0043](../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)).

- **Declarações** (`Declarations`, no `Graph`): `ItemDeclaration` (a estrutura, com campos simples, `ActivityField`, objeto, `ObjectField`, e lista, `ListField`; `fields()` traz todos, e `properties()`, só os simples da raiz, os que a carga de um evento leva), `ErrorDeclaration` (nome, `errorCode` e `structureRef`) e `EventDefinition` (a definição contida no nó ou referida por id).
- **Nós**: o Fim lança as definições de erro dele, na ordem; a borda com gatilho `error` que interrompe captura os erros das definições dela ou, sem definição, qualquer um. Os dados lançados são uma expressão por campo (`eventInputs`), e a carga capturada fica na chave de `eventOutputs`, lida em `etapas.<chave>.<campo>`.
- **Propagação**: o erro sobe do escopo mais interno para o de fora e, no mesmo escopo, o código igual vale antes da captura sem código. A captura interrompe a atividade inteira, inclusive o subprocesso e os itens do "para cada", e segue pela borda (`ErrorThrown` e `ErrorCaught`).
- **Falha de atividade**: `RunEvent.ActivityFailed` lança o erro com o código recebido; sem captura, o estado não muda (`ErrorUnresolved`), e quem executa abre o incidente.
- **Sem captura**: a ficha fica `FAILED` no lugar do lançamento até uma pessoa confirmar (`RunEvent.Complete`), o que encerra o caminho. Na execução filha (`RunLevel.asCalled(CaughtByCaller)`), o erro lançado por um evento de Fim, ou recebido de uma filha dela, encerra a execução e sobe (`ErrorPropagated`, e depois `ChildFinished` com o `RunError`). A falha de atividade sem captura na filha só sobe quando a cadeia de chamada captura o código (`CaughtByCaller.around`, calculado no plano de quem chama); nos outros casos, sai `ErrorUnresolved` na atividade, sem mudar o estado, como na execução comum.
- Na semântica 4, a borda com definição de erro não se aciona à mão (`thrown-only`); a partir da 5, a pessoa também a registra (seção "Eventos de borda").

## Escalações (semântica 4)

A Escalation do BPMN 2.0 entra na mesma semântica: sinaliza uma situação sem parar o caminho que a lançou.

- **Declarações**: `EscalationDeclaration` (nome, `escalationCode` e `structureRef`) e `EventDefinition.EscalationDefinition`.
- **Nós**: o Fim e o evento "Lançar evento" (`throw-event`) lançam as definições de escalação, na ordem; a borda com gatilho `error` captura as das definições dela, interrompendo ou não.
- **Captura**: do escopo mais interno para o de fora, o código igual antes da captura sem código. As capturas que não interrompem abrem um caminho a mais; a que interrompe tira a atividade. No mesmo Fim com erro, o erro prevalece sobre a captura que interromperia.
- **Sem captura**: fica registrada (`EscalationUnresolved`) e o caminho segue. Na execução filha, sai `EscalationPropagated` no momento do lançamento, e quem executa a entrega à etapa que chamou com `RunEvent.ChildEscalated`.
- Na semântica 4, a borda com definição de escalação não se aciona à mão (`thrown-only`); a partir da 5, a pessoa também a registra (seção "Eventos de borda").

## Sinais (semântica 4)

O Signal do BPMN 2.0 é difundido pelo nome, sem alvo: recebe quem estiver escutando no momento, e sem ouvinte ele é descartado.

- **Declarações**: `SignalDeclaration` (nome e `structureRef`) e `EventDefinition.SignalDefinition`; sem `signalRef`, a captura pega qualquer sinal.
- **Nós**: o Fim e o "Lançar evento" lançam; a espera por evento e a borda com gatilho `error` capturam, a borda interrompendo ou não.
- **Entrega na execução**: `SignalThrown` leva o nome e a carga, e o interpretador entrega às capturas da própria execução depois das chegadas que já estavam a caminho.
- **Entrega do que vem de fora**: quem executa a versão entrega o sinal lançado por outra execução, ou publicado de fora, com `Interpreter.receive`, uma vez por sinal. Todas as ativações à escuta naquele momento o recebem num passo só; sem nenhuma, a recusa é `NOT_ACTIONABLE` e o estado não muda. `RunEvent.SignalReceived` é a resposta de uma etapa na simulação do `process`: a ativação precisa estar à escuta, e a entrega vale para a execução inteira, pela mesma regra.
- **Inscrições**: `RunSubscriptions.of` diz o que a execução escuta num estado, e `SubscriptionOpened` e `SubscriptionClosed` dizem o que mudou em cada passo. No "para cada", as bordas escutam uma vez, pela ficha do item aberto mais antigo.
- **Ordem**: uma regra só, qualquer que seja a origem do sinal: primeiro as bordas que não interrompem, depois as que interrompem, da atividade de fora para a de dentro e, na mesma, a do nome antes da de qualquer sinal, e por fim as esperas que sobraram. O que a entrega abre não recebe o mesmo sinal.

## Mensagens (semântica 4)

A Message do BPMN 2.0 é uma comunicação entre participantes, com um destinatário: ao contrário do sinal, uma mensagem é entregue a uma ativação e consumida uma vez.

- **Declarações**: `MessageDeclaration` (nome e `itemRef`, a estrutura da carga) e `EventDefinition.MessageDefinition`. A definição sem `messageRef` só vale no rascunho: não envia nem espera.
- **Envio**: o Fim e o "Lançar evento", pelas definições deles, e a tarefa de envio (`send-message`) que refere a mensagem em `messageRef`, com uma expressão por campo em `inputMappings`. O caminho segue sem esperar resposta. `MessageSent` leva o nome e a carga, e quem executa a versão a publica; o interpretador não a entrega às esperas da própria execução. A tarefa de envio sem `messageRef` continua executando a atividade do catálogo (`MessageTasks.publishes` diz qual dos dois vale).
- **Recebimento**: a espera por evento e a borda com gatilho `error`, pelas definições delas, e a tarefa "Receber mensagem" (`receive-task`), por `messageRef`. A carga capturada fica na chave de `eventOutputs` ou, na tarefa, na de `outputKey`, lida em `etapas.<chave>.<campo>`; sem a chave, ela não entra na execução.
- **Esperas**: `RunMessageWaits.of` diz o que cada ativação espera num estado, e `MessageWaitOpened` e `MessageWaitClosed` dizem o que mudou em cada passo. A espera da própria etapa vem sem `exception`; a de uma borda traz o id dela.
- **Entrega**: `RunEvent.MessageReceived` com o nome e os valores, na ficha que espera. A ativação que não espera aquela mensagem a recusa com `message-not-awaited`. Com mais de uma borda à espera da mesma mensagem na atividade, recebe a primeira do desenho. Sem nome, o acontecimento é a resolução direta da espera por evento que não refere mensagem ([ADR 0043](../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)).
- **Borda que interrompe**: `MessageCaught` traz em `cancelledActivities` as fichas das atividades do catálogo em curso que ela tirou, porque o efeito delas fora da plataforma pode já ter ocorrido.
- **Carga fora da estrutura**: o valor que não é do tipo do campo fica de fora, a etapa segue e `MessageMismatched` diz quais campos foram, sem o valor.
- **Retenção**: `MessageDeclaration.retention` é o prazo, em ISO 8601 (`PT24H`, `P2D`), em que a mensagem que chega antes da espera fica guardada. `MessageSent` o leva, `RunLevel.retentionOf` o dá pelo nome da mensagem, e `MessageRetention.expiresAt` diz o instante em que ela vence, a partir do instante da chegada, que vem de quem chama.

## Correlação por chave (semântica 4)

A CorrelationKey do BPMN 2.0 diz a que execução uma mensagem pertence, por dados de negócio que ela já leva, como o número do pedido. O processo que não declara chave casa só pelo nome.

- **Declarações**: `CorrelationProperty` (tipo e uma `RetrievalExpression` por mensagem, em CEL sobre `mensagem.<campo>`) e `CorrelationKey` (as propriedades que a compõem). A mensagem leva a chave quando todas as propriedades dela têm expressão para essa mensagem.
- **Valor da chave**: a primeira mensagem enviada ou recebida que leva a chave a preenche (`CorrelationUpdated`), e o valor fica em `RunState.keys`, com o dono (`RunKeyOwner`, por ora a execução). O subprocesso desenhado no processo divide as chaves com ele; a versão chamada, que a simulação percorre por dentro, tem as próprias.
- **Casamento**: `RunMessageWait.keys` traz o que cada espera exige, e basta sozinho para quem entrega. `MessageCorrelation.match` casa a carga com uma espera, e `MessageCorrelation.choose` escolhe entre todas as do nome: a chave preenchida que casa vence a livre, e mais de uma candidata é ambígua. `CorrelationResult` tem o nome estável de cada resultado.
- **Entrega endereçada**: a mensagem com outro valor numa chave preenchida é recusada com `correlation-mismatch`, e a que não traz uma chave que deveria levar, com `correlation-not-extracted`.
- **Envio**: a chave que a mensagem enviada não trouxe fica sem valor e não vale como livre, e a que diverge guarda o que tinha. A mensagem sai nos dois casos, com um `NodeProblem` (`correlation-not-evaluated` ou `correlation-mismatch`) e o efeito com os nomes. A espera que abre com uma chave sem valor só recebe a mensagem endereçada a ela.
- O valor de uma chave não aparece em efeito, problema nem recusa: só os nomes da chave e da propriedade.

## Correlação por contexto e por predicado (semântica 4)

A CorrelationSubscription do BPMN 2.0 liga uma chave aos dados do processo: em vez de aprender o valor com a primeira mensagem, a execução o calcula, e ele muda com os dados. O processo sem assinatura correlaciona só por chave.

- **Declarações**: `CorrelationSubscription` (a chave) e, em cada `CorrelationPropertyBinding`, a propriedade e o `dataPath`, em CEL sobre `etapas.<bloco>.<dado>` do processo principal. A assinatura precisa de um vínculo para cada propriedade da chave.
- **Valor da chave**: calculado quando a execução começa e recalculado no fim de cada passo e antes de conferir uma mensagem enviada (`RunContextKeys`). Fica em `RunState.keys`, como os demais, e só a mudança sai em `CorrelationUpdated`, com a origem `CONTEXT`, sem mensagem nem etapa. A mensagem enviada ou recebida não preenche essa chave.
- **Sem valor**: o dado que ainda não existe, a expressão que falha e o valor de outro tipo deixam a chave sem valor, e não livre. A espera que abre assim, ou que perde o valor depois de aberta, só recebe a mensagem endereçada a ela, com o problema `correlation-not-evaluated` e o nome da propriedade.
- **Critério da espera**: a chave calculada vai em `RunMessageWait.keys` com `Binding.CONTEXT`. Basta sozinho para quem entrega, e muda sem fechar nem reabrir a espera.
- **Quem recebe**: `MessageCorrelation.recipients` devolve todas as esperas em que uma chave calculada casa (`byPredicate`) e, entre as demais, a única que tem o mesmo valor (`byKey`). A espera com a chave livre só entra quando ninguém tem o mesmo valor.

## Interfaces e operações (semântica 4)

A Interface do BPMN 2.0 é um conjunto de operações de um serviço, e a Operation diz a mensagem que o serviço recebe, a que ele devolve e os erros que ele pode responder. O processo sem Interface declarada continua como antes, com o mesmo documento e o mesmo hash.

- **Declarações**: `InterfaceDeclaration` (nome e operações) e `OperationDeclaration` (nome, `inMessageRef`, `outMessageRef` opcional e `errorRefs`), que referem as mensagens e os erros do processo, e `Declarations.supportedInterfaceRefs`, as Interfaces que o próprio processo diz oferecer. Esta última não muda a execução.
- **Interfaces embutidas** (`OperationRefs`): `catalog.activities.v1`, em que cada atividade do catálogo é uma operação com o id dela (`http.request.v1`), e `platform.messages.v1`, com uma operação por mensagem declarada (`platform.message.<id da mensagem>.v1`). A forma `<nome>.v<versão>` é reservada a elas (`OperationRefs.isReserved`).
- **Quem escolhe**: `operationRef`, na tarefa automatizada, na de envio, na "Receber mensagem" e na definição de evento de mensagem. `OperationRefs.inForce` diz a que vale, com ou sem escolha: a da atividade, a da mensagem na plataforma ou a escolhida.
- **O que ela muda**: a operação declarada é o contrato, e a atividade com a conexão é quem a chama. A tarefa de envio com `messageRef` e sem operação declarada é publicada pela plataforma (`MessageTasks.sentByPlatform`); com a operação declarada, ela executa a atividade e não emite `MessageSent`, mas a mensagem continua valendo para a correlação (`MessageTasks.sentBy`). O evento que envia e o que espera usam sempre a plataforma.

## Operação importada

A Interface pode vir do contrato de um serviço externo (OpenAPI ou WSDL). O contrato guarda o vínculo de cada operação com o transporte, e uma atividade guiada por operação a chama. O documento sem contrato importado tem o mesmo formato e o mesmo hash de antes.

- **Declarações**: `EndPointDeclaration` (o ponto de acesso, com a conexão do workspace) e `ServiceContract` (a origem, o `endPointRef` e os vínculos), em `Declarations.endPoints` e `Declarations.serviceContracts`. O `implementationRef` da Interface aponta o contrato, e o da Operation, o vínculo.
- **Vínculo** (`ServiceBinding`): um transporte só, `HttpBinding` (método, caminho, lugar de cada campo da entrada, campo de cada propriedade da saída e o erro de cada estado) ou `SoapBinding` (versão, ação, elementos do envelope e o erro de cada `Fault`). Ele diz só onde cada campo vai: não tem membro para valor, exemplo nem segredo. No HTTP, o objeto e a lista viajam inteiros, no lugar do campo; no SOAP, cada nível tem o seu elemento (`cliente`, `cliente.nome`; `itens`, `itens.sku`), com o de fora logo antes dos de dentro (`placesOf`).
- **Atividade guiada** (`ActivityType.guidedByOperation`): a entrada do catálogo sem campos próprios. `ActivityInForce.of(node, declarations, activities)` devolve a atividade com os campos das mensagens da operação do bloco, inclusive os objetos e as listas, e, nos códigos de falha, os erros do vínculo. A validação, a simulação, a expressão das etapas seguintes e o plano leem os campos por ela; a atividade comum continua a do catálogo.
- **A chamada** (`RunStep.call`, `OperationCall`): a operação, os campos da entrada e da saída, o vínculo do transporte e as falhas com o código do erro já resolvido. É `null` na atividade comum e no bloco cuja operação não tem vínculo do transporte da atividade. A conexão é a do bloco; a do ponto de acesso é só a sugerida.
- **Objeto e lista**: a expressão da entrada entra ajustada à estrutura do campo, e o que não serve sai como problema, com o caminho (`itens[0].quantidade`). Na resposta, `RunStep.structuredResults` diz os objetos e as listas: a atividade que não devolve um obrigatório é recusada, e quem resolve a etapa à mão pode seguir sem ele. As etapas seguintes os leem em `etapas.<bloco>.<campo>`, a tarefa os mostra como os da carga de um evento, e a trilha guarda até 500 caracteres de cada texto. `HttpBinding.carries` diz aonde cada campo pode ir na chamada.

## O que a pessoa lê na tarefa (semântica 4)

- **Catálogo de nós, versão 9**: a tarefa humana e a aprovação ganham `subject` e `priority`, duas expressões CEL opcionais.
- **`TaskBriefs.of(plan, state, ref, expressions)`**: o que a tarefa aberta leva além do formulário (`TaskBrief`): a apresentação (`TaskPresentation`, com um `Problem` por expressão que não serviu) e os dados do escopo da etapa (`TaskData`), os mesmos que as expressões dela leem. Vazio nos outros tipos de bloco e nas versões anteriores à semântica 4.
- O teto do tamanho não é da lib: quem despacha a tarefa corta e conta.

## Quem recebe a tarefa (semântica 4)

- **`Candidate`** é o candidato como o documento o grava, e **`StepCandidate`**, o que a execução usa: o tipo com o `id`, ou com a `expression` que diz quem é, e o `sameUnitAs`, a expressão que dá a pessoa do recorte por unidade.
- **`CandidateLookups.of(plan, state, ref, startedBy, expressions)`**: calcula as expressões dos candidatos da etapa que abriu. Cada `CandidateLookup` traz os textos, a pessoa do recorte e o motivo quando a expressão não serve. Quem acha as pessoas é o motor, no diretório do espaço ([ADR 0058](../../docs/adr/0058-diretorio-do-espaco-e-candidatos-da-tarefa.md)).
- **`ExecutionScope`**: o que essas expressões leem em `execucao`, hoje só `iniciadaPor`. Nenhuma outra expressão tem esse grupo.

## Eventos de borda (semântica 5)

O Boundary Event do BPMN 2.0 fica preso a uma atividade e captura o que acontece enquanto ela está em curso. A partir da semântica 5, a borda de tempo dispara sozinha e a borda que interrompe tira a atividade inteira; a versão publicada antes guarda a semântica dela ([ADR 0060](../../docs/adr/0060-eventos-de-borda.md)).

- **Catálogo de nós, versão 10**: toda atividade aceita borda (`acceptsExceptions` sai da categoria do tipo), e a borda aceita também a definição de tempo.
- **Declaração**: `EventDefinition.TimerDefinition`, com um só entre `timeDate`, `timeDuration` e `timeCycle`, literal em ISO 8601 (`IsoTime` e `TimerCycle`) ou expressão que resulta em ISO 8601. O formato antigo (`exceptionTrigger: "timeout"` com quantidade e unidade) é convertido ao compilar.
- **Relógio**: a expressão é calculada uma vez, quando a atividade começa, com os dados do que veio antes dela. O interpretador não lê a hora: `BoundaryTimerArmed` entrega o `RunTimer`, e quem executa calcula o vencimento com `dueAt`. A expressão que falha não arma o relógio, a atividade segue e sai um `NodeProblem` (`timer-not-evaluated`).
- **Um relógio por ativação**: o "para cada" tem um só, na ficha do item aberto mais antigo. A ficha que troca, pelo item seguinte ou pela etapa reaberta, leva o relógio com `BoundaryTimerCarried`, sem recomeçar.
- **O que está armado**: `RunState.boundaryTimers`, que `RunOpenStep.boundaryTimers` mostra por etapa. O relógio que saiu dali está desarmado; não há efeito de desarme.
- **Vencimento**: `RunEvent.DeadlineReached` com a borda. Aceito, sai `BoundaryTriggered`, com as fichas das atividades em curso que a borda tirou (`cancelledActivities`) e quantos itens ficaram sem terminar (`cancelledItems`). Sem relógio armado, a recusa é `timer-not-armed`.
- **Interromper ou não**: a borda que interrompe tira a ficha, o que está dentro dela, todos os itens do "para cada" e a etapa que espera a execução filha. A que não interrompe abre um caminho a mais; a data e a duração dela disparam uma vez por ativação, e a repetição, a cada ocorrência.
- **Repetição**: `TimerCycle` lê o ciclo do ISO 8601 (`R/PT1H`, `R5/P1D`, com início ou fim opcionais), em que o número depois do `R` é o total de ocorrências e o menor intervalo é de 1 minuto. `TimerCycle.total` diz quantas ele tem, no ciclo escrito ou a partir de um começo, e fica vazio na repetição sem fim. Na borda que não interrompe, cada disparo leva o número da ocorrência (`BoundaryTriggered.occurrence`) e, depois dele, sai o `BoundaryTimerArmed` da seguinte, até o ciclo acabar ou a atividade sair. A borda que interrompe só tem a primeira.
- **Atraso**: cada ocorrência conta do começo da contagem, e não do disparo anterior. Quem executa chama `RunState.clocksStartedAt` a cada passo aceito, e o estado passa a dizer sozinho o vencimento de cada relógio. As ocorrências vencidas com o worker parado disparam todas, em ordem.
- **Pessoa**: registra a borda sem definição e a de erro ou de escalação, com `RunEvent.Raise`; o `ExceptionRaised` diz a origem, e as saídas de dados recebem o código, o nome da declaração e a justificativa. A de tempo só dispara pelo relógio (`by-clock-only`), e a de sinal ou de mensagem, só pelo que chega (`thrown-only`).
- **Migração**: `ResumeEntry.boundaryDues` leva o vencimento de cada borda da etapa de destino, e o relógio arma nele em vez de recomeçar; na repetição, leva também o relógio que já corria, com a ocorrência e o começo.

## Eventos do fluxo e de fim (semântica 6)

O evento intermediário fica no fluxo normal, e o de fim encerra um caminho (BPMN 10.4.3 e 10.4.4). A partir da semântica 6 (`Semantics.CURRENT`), o tempo escrito numa definição de evento vale também no meio do fluxo, e o fim de término encerra o nível inteiro; a versão publicada antes guarda a semântica dela.

- **Catálogo de nós, versão 12**: o `timer` e o `wait-event` aceitam a definição de tempo, e o `end`, a de término (`EventDefinition.TerminateDefinition`, sem nenhum campo próprio).
- **Lançamento sem gatilho**: o `throw-event` sem definição só registra o marco do quadro, com `MilestoneReached`, e a ficha segue no mesmo passo. Sem o marco preenchido, ele não gera efeito próprio; a passagem fica em `RunState.takenExits`.
- **Tempo no meio do fluxo**: `FlowEvent` diz o relógio da etapa. A data, a duração e a repetição são calculadas uma vez, na chegada da ficha, e o `RunStepTimer` fica em `RunState.stepTimers`; `RunOpenStep.times().timer()` o mostra, e quem executa calcula o vencimento com `RunTimer.dueAt`. A repetição dispara uma vez, na próxima ocorrência depois da chegada; a data já passada vence na hora.
- **Vencimento da etapa**: `RunEvent.DeadlineReached` sem borda; a ficha segue pela saída do bloco (`out` no temporizador, `received` na espera).
- **Tempo que não se calcula**: sai um `NodeProblem` (`timer-not-evaluated`), e a etapa abre à espera de uma pessoa, que a conclui; o vencimento dela é recusado com `timer-not-armed`.
- **Formato antigo**: o temporizador com `timerMode` e o prazo embutido da espera (`deadline`, com a saída `expired`) continuam lidos e executados, em qualquer semântica.
- **Término**: tira na hora as fichas, as chegadas a caminho e os itens dos "para cada" do nível do Fim, sem compensar nem acionar borda. `ScopeTerminated` traz as fichas das atividades em curso (`cancelledActivities`) e quantas etapas, itens e chegadas saíram; `scope` é o subprocesso, ou `null` no processo. No subprocesso, o nível de fora segue pela saída normal dele; na raiz, a execução acaba com o desfecho do Fim.
- **Ordem num mesmo Fim**: mensagem, sinal, escalação, término e, por último, o erro.
- **Mais de um Fim**: a execução acaba quando não sobra ficha, com o desfecho do último Fim alcançado na raiz; o término decide na hora.
- **Recomeço do histórico**: `RunState.stepTimers` pode faltar no estado gravado antes dele, e vale vazio.

## Inícios, decisão por evento e dados na chamada (semântica 6)

O processo tem um ou mais Inícios alternativos, e cada execução começa por um só (BPMN 10.4.2). Nada disso muda uma versão já publicada: a publicação recusava o segundo Início, a segunda saída do Início, o evento no Início e a leitura de `entrada` no canvas principal, e o `event-gateway` é um tipo novo.

- **Catálogo de nós, versão 13**: o `start` aceita a definição de tempo, de sinal e de mensagem e várias ligações na mesma saída, e nasce o `event-gateway`.
- **Ponto de início**: `Interpreter.start(plan, point)` recebe um `StartPoint`: `Plain`, o Início sem gatilho (sem o bloco, vale o único), ou `Triggered`, o Início cujo evento ocorreu, com a definição e os dados. Recusa com `start-not-chosen`, `start-by-event`, `unknown-start` e `unknown-start-event`.
- **O que espera fora da execução**: `ProcessStart.of(graph)` lista os Inícios da versão com o gatilho e o nome do evento, para quem inscreve o processo. `MessageArrival` diz se a mensagem vai a quem já espera, inicia um processo ou fica sem destino.
- **Início por tempo**: `StartSchedule` lê a data ou a repetição, no fuso da definição ou em UTC, e `next(activatedAt, previous)` dá a ocorrência seguinte, sem relógio nem agenda. A duração não serve: nada diz de onde contá-la antes de o processo começar.
- **Várias saídas do Início**: uma ficha por saída, no mesmo passo.
- **Decisão por evento**: `event-gateway` abre cada destino de uma vez, e o primeiro evento decide. `EventRaceDecided` traz quem venceu e as esperas que saíram (`LostWait`, com a ficha), antes de a etapa vencedora se resolver; o evento atrasado é recusado como em qualquer etapa fechada.
- **Entradas da chamada**: `RunLevel.withInputs` põe no plano o que a chamada mandou, e o canvas principal as lê em `entrada.<dado>`; o canvas de um subprocesso continua lendo as do bloco dele. A execução que ninguém chamou tem entradas vazias.
- **Saídas da chamada**: a expressão de saída do bloco lê também as entradas que ele recebeu (`Semantics.childOutputsReadInputs`), como a validação oferece e como já era no subprocesso embutido. Antes da semântica 6, essa saída não era calculada.

## Formulário e grupo

- **As linhas** (`GroupRows`, com `RowRules`): o grupo que se repete é lido num lugar só, usado pelo `task`, pelo interpretador e pela simulação. A regra de exibição de um subcampo é avaliada linha a linha, o erro aponta a linha e a célula (`CellAddress`, `<grupo>/<linha>/<subcampo>`), e a linha em que nada visível foi preenchido é recusada.
- **Tetos**: 50 linhas, 10 subcampos, 200 caracteres no texto de uma linha e 100 KiB no grupo como JSON em UTF-8 (`GroupSize`).
- **Conferência por API** (`DistinctChecks`): cada valor distinto é perguntado uma vez, até 50.
- **Opção citada**: o `ExpressionEngine` devolve, além das referências, as comparações com texto escrito (`comparisons`), que o `process` usa para recusar a opção que o campo não tem.

## Colaboração

- **Catálogo de nós, versão 7**: cada tipo diz de que lado de um fluxo de mensagem pode ficar (`messageFlowSide`), pela Table 7.4 do BPMN ([ADR 0059](../../docs/adr/0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md)).
- **`Collaboration`**, o último componente das declarações: os participantes (`Participant`) e os fluxos de mensagem (`MessageFlow`) do processo, que ficam fora das conexões do grafo.
## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':process-graph')
  testImplementation testFixtures(project(':process-graph'))
}
```

Os test fixtures têm os montadores de grafo (`TestGraphs`, `RunGraphs`), o condutor de execução (`RunDriver`), o falso da linguagem de expressão (`ScriptedExpressions`), os erros declarados com o Fim que os lança e a borda que os captura (`ErrorGraphs`), as mensagens declaradas com quem as envia e recebe (`MessageGraphs`), as chaves de correlação e as assinaturas delas (`CorrelationGraphs` e `SubscriptionGraphs`), as interfaces com os blocos que chamam as operações delas (`OperationGraphs`), as bordas de tempo e o vencimento delas (`BoundaryGraphs`), o tempo, o marco e o término no próprio fluxo (`FlowEventGraphs`), os Inícios (`StartGraphs`), a decisão por evento (`EventGatewayGraphs`) e as duas atividades iniciais do catálogo com os blocos que as executam (`TestActivities`), que os testes do `process-core` e do `run` reaproveitam.

## Conformidade BPMN 2.0

A suíte em `src/test/java/dev/processplatform/process/graph/conformance` prova, no interpretador puro, requisitos de execução da especificação BPMN 2.0 (formal/2011-01-03). O índice dos requisitos é o `src/test/resources/conformance/requirements.tsv`, um por linha. O `ConformanceSuiteTest` roda cada caso como um teste dinâmico, com o identificador do requisito no nome, e o `ConformanceRegistryTest` confere que todo caso aponta para um identificador do índice e que nenhum identificador tem dois casos com o mesmo título.

Para acrescentar um caso:

1. Ache o identificador do requisito no índice.
2. No grupo do assunto (`FlowCases`, `EventCases` e os demais `*Cases`), escreva um método com um só comportamento, com os montadores dos test fixtures, e registre-o no `all()` do grupo: `new ConformanceCase(id, título em PT-BR, Grupo::método)`. Grupo novo entra em `ConformanceCases.all()`.
3. Requisito que a plataforma atende e que o interpretador sozinho não prova fica em `ConformanceCases.withoutCase()`, com o motivo.

Quando a suíte roda, o relatório de cobertura sai em `build/reports/conformance/coverage.md`, na pasta da lib: quantos requisitos de cada parte têm caso e quantos não têm, a lista dos que têm e a dos registrados sem caso. Requisito sem caso não reprova a suíte. O arquivo só é escrito quando os testes de fato executam: um resultado reaproveitado do cache não o recria.

## Comandos

```bash
pnpm nx test process-graph
pnpm nx spotlessCheck process-graph
./gradlew -Pcoverage :process-graph:test :process-graph:jacocoTestCoverageVerification
```
