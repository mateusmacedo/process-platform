# ADR 0057: Eventos, mensagens, sinais, erros e escalações

- **Status**: Aceito
- **Data**: 2026-12-24

## Contexto

Os eventos do processo eram campos soltos de cada nó: o nome do evento aguardado, o gatilho da exceção e o desfecho do Fim. Não havia como declarar um erro, lançá-lo e capturá-lo: a exceção de erro era acionada por uma pessoa, a falha de uma atividade automática ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)) só abria um incidente, e o sinal ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)) era endereçado a uma ativação.

O BPMN 2.0 (OMG, formal/2011-01-03) declara `Message`, `Signal`, `Error`, `Escalation` e `ItemDefinition` como definições reutilizáveis (seção 8), liga cada evento a uma `EventDefinition` (seção 10.4) e descreve a propagação e a execução de cada gatilho (seções 10.4 e 13.4).

Forças em jogo: a versão publicada é imutável e coberta por um hash do grafo ([ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)); o interpretador é puro; e versões publicadas e execuções abertas não podem mudar de comportamento.

## Decisão

**Onde moram as definições.** No documento do processo, no membro opcional `declarations` do nível de cima, versionado e publicado com ele. A leitura é estrita: membro desconhecido é recusado. Hoje ele tem `typeLanguage`, `itemDefinitions`, `errors`, `escalations`, `signals`, `messages`, `correlationProperties`, `correlationKeys`, `correlationSubscriptions` e `eventDefinitions`.

- `ItemDefinition`: o tipo (`information` ou `physical`), a marca de coleção e a estrutura, no recorte de JSON Schema 2020-12 do [ADR 0035](./0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md). A estrutura aceita objeto dentro de objeto e lista. A carga de um evento não pode ser uma coleção e leva a estrutura inteira, com objeto e lista: cada campo da raiz tem uma expressão, que devolve o valor inteiro. O campo de dentro que não serve sai sozinho do objeto, o item que não serve tira a lista, e o aviso diz o caminho.
- `Error`: nome, `errorCode` e `structureRef`. `Escalation`: nome, `escalationCode` e `structureRef`. `Signal`: nome e `structureRef`. `Message`: nome, único no processo, `itemRef` e, opcional, `retention`, o prazo em que ela fica guardada sem ninguém a esperar.
- `CorrelationProperty`: nome, tipo e uma expressão por mensagem, que tira o valor da carga ([ADR 0019](./0019-dados-entre-etapas-e-expressoes-em-cel.md)). `CorrelationKey`: nome e as propriedades que a formam. `CorrelationSubscription`: a chave e, para cada propriedade dela, um vínculo (`CorrelationPropertyBinding`), a expressão que tira o valor dos dados do processo.
- `EventDefinition`: de erro, de escalação, de sinal ou de mensagem, contida no nó ou declarada no processo e referida por id.

**Onde cada uma vale.** Com esta decisão, o catálogo de nós passou à versão 8, com dois tipos novos: "Lançar evento" (`throw-event`) e "Receber mensagem" (`receive-task`).

| Posição                            | Definições                        |
| ---------------------------------- | --------------------------------- |
| Fim (lança)                        | erro, escalação, sinal e mensagem |
| "Lançar evento" (lança)            | escalação, sinal e mensagem       |
| "Enviar mensagem" (lança)          | mensagem, por `messageRef`        |
| Espera por evento (captura)        | sinal e mensagem                  |
| "Receber mensagem" (captura)       | mensagem, por `messageRef`        |
| Exceção de gatilho `error` (borda) | erro, escalação, sinal e mensagem |

Quem lança preenche cada campo da carga com uma expressão. Quem captura guarda a carga numa chave, lida em `etapas.<chave>.<campo>`. O valor de cada campo é conferido contra o tipo declarado. A tarefa de envio tem dois modos, que não se misturam: a mensagem declarada ou a atividade do catálogo.

**Como lançamento e captura se casam.** O erro pelo `errorCode`, a escalação pelo `escalationCode`, e o sinal e a mensagem pelo nome, porque os documentos são independentes e só o código ou o nome é comum. A mensagem casa também pelas chaves de correlação que o processo que a espera declara. Captura sem referência, ou que refere definição sem código, pega qualquer um; na mensagem, a referência é sempre exigida. Lançar exige a referência e, no erro e na escalação, o código.

**Propagação de erro e escalação.** A busca pela captura vai do escopo mais interno para o de fora; no mesmo nível, o código igual vale antes da captura sem código.

- **Erro**: a captura sempre interrompe a atividade inteira, com o que está dentro dela. O Fim de erro termina primeiro as fichas do escopo em que está.
- **Erro sem captura**: a ficha fica `failed` no lugar do lançamento e o `run` abre o incidente `unhandled-error`, cuja resolução `confirm` encerra o caminho.
- **Falha de atividade**: a falha definitiva vira um erro com o código dela antes de virar incidente. Sem captura, abre o incidente `activity-failed`, como antes. O efeito incerto continua incidente, e a resolução `fail` o registra como falha, com o código `effect_uncertain` ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)).
- **Borda de erro sem definição**: captura qualquer erro e continua acionável por pessoa. A borda com definição não se aciona à mão (`thrown-only`). A borda que não interrompe não captura erro. Na semântica 5, a pessoa também registra a borda de erro e a de escalação com definição; a de sinal e a de mensagem continuam só do gatilho ([ADR 0060](./0060-eventos-de-borda.md)).
- **Escalação**: não para o caminho que a lançou. A borda pode interromper a atividade ou abrir um caminho a mais. Sem captura, só é registrada.
- **O que a captura registra**: `run.error-caught.v1` e `run.escalation-caught.v1` dizem em `anyCode` se a borda aceita qualquer código, e não só o que chegou.
- **Fim com mais de um tipo**: primeiro a mensagem, depois o sinal, a escalação, o término e, por último, o erro. Havendo erro, a captura de escalação que interromperia é descartada.
- **Erro na execução filha**: o erro sem captura lançado por um Fim da filha, ou recebido de uma filha dela, sempre a encerra e sobe pela etapa que a chamou.
- **Falha de atividade na execução filha**: sem captura na filha, só sobe quando a cadeia de chamada captura o código dela. Nos outros casos, abre o `activity-failed` na atividade da filha, com nova tentativa, como numa execução comum. Para isso, a mãe informa à filha, ao iniciá-la, o que a cadeia captura (`CaughtByCaller`, na entrada `RunInput`): qualquer erro ou uma lista de códigos. O resumo é calculado no plano da mãe e reúne as bordas de erro da etapa de chamada, as dos subprocessos que a envolvem e o que a mãe recebeu de quem a chamou.
- **Escalação na execução filha**: sem captura, chega à execução mãe no momento do lançamento, pelo sinal `childEscalated` do Temporal, e a filha segue; o resultado da filha repete as escalações, para a mãe aplicar a que o sinal não trouxe. A borda que interrompe retira a filha pela política `cancelPropagation` do bloco.

**A entrega do sinal.** O sinal é difundido pelo nome, sem alvo, e a regra de entrega é uma só, no interpretador, qualquer que seja a origem: a própria execução, outra execução ou um sistema de fora. Todas as ativações que o escutam naquele momento o recebem no mesmo passo.

- **Ordem**: primeiro as bordas que não interrompem; depois as que interrompem, da atividade de fora para a de dentro; e por fim as esperas que sobraram. Na mesma atividade, a captura do nome vale antes da captura de qualquer sinal.
- **Efeito**: a borda de fora que interrompe vale antes da espera de dentro, que não segue. O que a própria entrega abre não recebe o mesmo sinal.
- **Momento**: o sinal que a execução lança chega às capturas dela depois das chegadas que já estavam a caminho.

**Sinais entre execuções.** O mesmo lançamento é difundido às outras execuções do workspace.

- **Quem recebe**: as execuções inscritas no nome e as inscritas em qualquer sinal, no momento em que o worker difunde. Só a execução que lançou fica de fora, porque o interpretador já entregou o sinal às capturas dela. Sem inscritos, o sinal é descartado, sem retenção.
- **Inscrições**: ficam no agregado `ProcessRun`. O interpretador informa os sinais que cada ativação escuta (`RunSubscriptions.of`); quando esse conjunto muda, o workflow o projeta inteiro, e a gravação cria e apaga só a diferença, na mesma transação da execução. Cada inscrição é um item na tabela do `run`, na partição `WS#<workspaceId>#SUB#signal#<nome>` ou, na captura de qualquer sinal, `WS#<workspaceId>#SUB#any-signal`. A execução que se encerra apaga as dela. Junto de cada inscrição, a execução guarda quem escuta: o nome da etapa e, quando é uma borda, o id, o nome e se ela interrompe, que o worker tira do plano da versão ao projetar (`SignalOrigins`). A leitura da execução devolve essa lista em `signalSubscriptions`, e é por ela que a tela mostra o que cada etapa aberta espera, sem a API consultar o `process`.
- **Caminho**: o lançamento é o fato `run.signal-thrown.v1`, com o nome e os valores, que segue pela outbox e pelo barramento até a `run-inbox` ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)). O `run-worker` lê os inscritos e entrega a cada execução. Se uma entrega falha, a mensagem inteira é reentregue.
- **Entrega**: um sinal do Temporal por execução (`signalBroadcast`), com um identificador de entrega, que no sinal lançado é o `eventId` do fato. A execução ignora o identificador que já recebeu. O workflow entrega o sinal à execução inteira num passo só, sem escolher quem o recebe nem a ordem; sem ninguém à escuta, o interpretador o recusa e nada muda.
- **Linha do tempo**: o lançamento e a captura pela borda (`run.signal-caught.v1`, sem os valores).
- **De fora**: um sistema externo publica o sinal pela entrada `PUBLISH_SIGNAL` do serviço de integrações ([ADR 0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md)). Ele segue o mesmo caminho, sem execução a excluir.

**Mensagens entre execuções.** A mensagem é uma comunicação entre participantes: vai a esperas de outras execuções do workspace ou à que a pessoa escolhe na tela. Pelo nome e pela chave comum, vai a uma espera só; por predicado, a todas as que servem.

- **Quem recebe**: as esperas em que casa ao menos uma chave calculada pelos dados do processo recebem todas (correlação por predicado). Entre as outras, a mensagem só é entregue quando uma espera serve, e uma só: com mais de uma, é ambígua, e nenhuma delas a recebe. Os dois modos valem na mesma mensagem. Sem nenhuma espera que sirva, ela inicia o processo que tem um Início por mensagem à escuta dela ([ADR 0063](./0063-inicio-por-evento-decisao-por-evento-e-dados-na-chamada.md)); sem Início, fica guardada pelo prazo, se tiver um. As esperas da execução que enviou não contam. Endereçada a uma ativação, ela vai só àquela.
- **Esperas**: ficam no agregado `ProcessRun`, como as inscrições de sinal, gravadas por diferença na transação da execução, na partição `WS#<workspaceId>#SUB#message#<nome>`, um item por ativação, com o que ela exige das chaves de correlação e o dono de cada valor. O item é regravado quando o valor de uma chave muda. O interpretador as informa (`RunMessageWaits.of`), e a leitura da execução as devolve em `messageSubscriptions`, com a etapa e, quando é uma borda, a borda. A tarefa de recebimento e a espera por evento abrem uma ativação `message`, sem tarefa.
- **Envio**: é o fato `run.message-sent.v1`, gravado com a projeção do passo e levado pela outbox à `run-inbox` e à `integration-inbox` ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)).
- **Pela tela**: `POST /v1/workspaces/{workspaceId}/runs/{runId}/messages`, com `executions:manage`, recebe a ativação, o nome e os valores. A API confere que a ativação espera aquela mensagem, na etapa ou numa borda, grava `run.message-requested.v1` e responde `202` com o recibo; a `Idempotency-Key` identifica a mensagem.
- **De fora**: a entrada `PUBLISH_MESSAGE` do serviço de integrações publica `run.message-publication-requested.v1`, e o webhook `message.sent` leva para fora a mensagem que uma execução enviou ([ADR 0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md)).
- **Entrega**: um update do Temporal (`message`), com validador que recusa a execução encerrada (`run_closed`), a ativação que não espera a mensagem (`activation_not_waiting`), a mensagem com outro valor numa chave que a execução já tem (`correlation_mismatch`) e a que não traz uma chave declarada (`key_not_extracted`). Quem reconhece a repetição é o workflow, pelo identificador da mensagem e pela ativação, e devolve a mesma resposta. As esperas escolhidas pelo nome são gravadas antes da primeira entrega, num item só (`WS#<workspaceId>#MESSAGE#<messageId>`, com o prazo de 30 dias dos recibos), e depois as que já receberam: a reentrega da fila segue só com as que faltam, sem escolher de novo.
- **Entrega a várias**: cada espera responde por si. A que recusa sai da lista, sem desfazer as que receberam, e a mensagem só volta a ser guardada quando nenhuma recebeu. A falha técnica numa delas não interrompe as outras: todas são tentadas, as respostas são gravadas, e a mensagem volta à fila para as que faltam.
- **Carga divergente**: o campo que não é do tipo declarado fica de fora, e a etapa segue. A resposta do update diz quais foram.
- **Borda que interrompe**: cancela a atividade em curso no worker Go. O efeito dela pode ter ocorrido, e o fato `run.activity-cancelled.v1` o diz na linha do tempo.
- **Linha do tempo**: a espera (`run.message-wait-started.v1`, e `run.message-wait-withdrawn.v1` quando sai sem a mensagem), o envio, a captura pela borda (`run.message-caught.v1`), o registro pela tela e a recusa (`run.message-rejected.v1`). Só o envio e o registro levam os valores.
- **Resolução direta**: o sinal endereçado a uma ativação ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)) segue para as versões publicadas antes e para a espera sem mensagem.

**Correlação por chave.** O casamento é uma função pura da `process-graph` (`MessageCorrelation`), a mesma no interpretador e em quem entrega.

- **Valor da chave**: a primeira mensagem que a execução envia ou recebe com a chave a preenche, e as seguintes precisam ter o mesmo valor. A chave com assinatura não aprende com a mensagem (correlação por contexto, abaixo). Cada valor tem um dono, por ora sempre a execução, e a leitura dela os devolve em `correlationKeys`, como a migração os leva à execução nova.
- **Preferência**: a chave preenchida que casa vem antes da que está livre, que serve a qualquer valor. A mensagem que não leva chave nesse processo casa só pelo nome.
- **Divergência**: com uma chave que casa e outra que não, ou com outro valor numa chave que a execução escolhida já tem, a mensagem não é entregue. A que a própria execução envia com outro valor sai, e o valor guardado não muda.
- **Extração que falha**: a mensagem que não traz o valor de uma chave declarada não é entregue nem guardada. Na execução, a chave que não pôde ser calculada fica sem valor e não serve a qualquer um: a espera só recebe a mensagem endereçada pela tela.
- **Mensagem na fila do workflow**: a mensagem é conferida contra o estado que as já aceitas vão deixar, antes de elas serem aplicadas: a espera que uma fecha, a chave que ela preenche e o dado que muda uma chave calculada. A decisão, o sinal e o resultado de atividade que também esperam na fila não entram nessa conta: se mudarem a chave, a recusa sai na hora de aplicar.

**Correlação por contexto e por predicado.** A `CorrelationSubscription` liga a chave aos dados do processo, e a chave passa a dizer quais mensagens servem à execução agora.

- **Cálculo**: a chave é calculada quando a execução é criada e a cada passo, com os dados que ele deixa. O valor vem só dos dados: nenhuma mensagem, enviada ou recebida, a preenche.
- **Mudança**: o dado que muda a chave troca o critério das esperas já abertas. A execução, a chave e as inscrições são gravadas na mesma transação, e a procura das guardadas se repete para as esperas que mudaram.
- **Sem valor**: a chave cuja expressão não dá um valor que sirva fica sem valor, e não livre. Ela aparece em `correlationKeys` desde o início, com os nomes das propriedades em `missing`. A espera que abre sem o valor, ou que o perde, só recebe a mensagem endereçada, e o aviso sai nesse momento.
- **Predicado**: a chave calculada que casa é o predicado da espera, e a mensagem vai a todas as esperas em que uma delas casa. Todas as chaves que a mensagem leva precisam servir.
- **Guardada**: a mensagem que ninguém esperava vai à primeira espera que abrir e casar, também por predicado, e sai da guarda. A entrega a várias vale para as esperas abertas quando a mensagem chega.

**Interfaces e operações.** A `Interface` do BPMN 2.0 é declarada no processo, com as `Operation` dela: a mensagem de entrada, a de saída, opcional, e os erros.

- **Embutidas**: as atividades do catálogo são operações da interface `catalog.activities.v1`, e cada mensagem declarada tem uma operação na `platform.messages.v1`. A forma de id `<nome>.v<versão>` é reservada a elas.
- **Quem escolhe**: `operationRef`, na tarefa automatizada, na de envio, na de recebimento e na definição de mensagem. Sem a escolha vale a embutida, e a leitura da versão publicada diz qual, em `operations`, fora do hash.
- **Com `messageRef`**: os dois convivem quando a mensagem é a da operação: no envio, a de entrada; no recebimento, a de saída ou a de entrada.
- **Envio**: com uma operação declarada, a tarefa de envio chama a atividade do bloco em vez de publicar a mensagem, que ainda assim preenche as chaves de correlação. O evento que lança a mensagem usa sempre a plataforma.
- **Oferecidas**: `supportedInterfaceRefs` diz as interfaces que o próprio processo oferece. É gravado, conferido e exibido, e não muda a execução.

**Retenção.** A mensagem que chega antes da espera fica guardada, num item por mensagem na partição `WS#<workspaceId>#RETAINED#<nome>`.

- **Prazo**: o de `retention`, na declaração de quem envia, que vai em `run.message-sent.v1`; sem ele, a mensagem não é guardada. A que vem de fora não tem declaração de quem envia: fica guardada pelo teto de 30 dias, e a espera só a aceita dentro do prazo que o processo dela declara. O teto é o tempo em que a escolha da espera fica gravada.
- **Entrega**: depois de gravar a espera, o workflow procura a guardada (atividade `deliverRetained`): primeiro a que tem o mesmo valor das chaves e depois a mais antiga. A que serve chega pelo mesmo update. A procura se repete quando o valor de uma chave muda.
- **Corrida**: quem entrega guarda a mensagem e lê as esperas de novo; quem abre a espera grava a inscrição e lê as guardadas. Um dos dois vê o outro, e a escolha gravada decide quando os dois se veem.
- **Vencimento**: a agenda `run-message-expiry` do Temporal ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)) lê as vencidas pelo índice `gsi4`, na partição `MESSAGES#RETAINED`, registra cada uma e a apaga; só quem apaga registra. O TTL da tabela, 7 dias depois, é a rede de segurança.

**Semântica 4.** A publicação grava a semântica 4, que liga o lançamento e a captura descritos acima ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). Versão publicada antes não muda: o documento dela não tem `declarations`, o hash é o mesmo e o comportamento depende do número gravado. No workflow, os caminhos de erro, de escalação, de sinal, de mensagem e de correlação ficam atrás dos marcadores `bpmn-errors`, `bpmn-escalations`, `bpmn-signals`, `bpmn-messages` e `bpmn-correlation` do `Workflow.getVersion`.

**Observabilidade.** Cada caminho novo deixa o fato na linha do tempo e uma medida; o que para uma etapa, ou chega e não muda nada, deixa também uma linha de log. Os valores da carga não vão para log, medida nem span.

- **Erro**: o lançamento, a captura e a subida para a mãe são medidos (`ErrorThrown`, `ErrorCaught` e `ErrorPropagated`). O erro sem captura leva a linha em `WARN`, com a ativação e o código, e a medida `ErrorUnhandled`.
- **Escalação**: `EscalationThrown`, `EscalationCaught`, `EscalationUnresolved` e `EscalationPropagated`. A que a mãe não aplica, ou que encontra a mãe encerrada, leva a linha e a medida `EscalationDiscarded`, com o código e o motivo.
- **Sinal**: `SignalThrown` e `SignalCaught`. Cada difusão registra, também sem ninguém à escuta, quantas execuções estavam inscritas, quantas receberam e quais já tinham terminado, na linha e na medida `SignalBroadcastReach`. O sinal que a execução não aplica leva a linha e a medida `SignalDiscarded`, com o motivo.
- **Mensagem**: `MessageSent` e `MessageCaught`. Cada mensagem consumida, também sem ninguém à espera, leva a linha e a medida `MessageDeliveries`, por tipo, nome e resultado: `delivered`, `mismatched`, `started`, `repeated`, `retained`, `ambiguous`, `correlation_mismatch`, `key_not_extracted` ou `not_waiting`. É uma linha só por mensagem, com quantas esperas havia, quantas receberam, até 5 destinos e os nomes das chaves que serviram de predicado, e a medida leva a mesma contagem. A repetida e a que encontra a espera fechada levam a linha e a medida `MessageDiscarded`, com o motivo. A carga divergente e a atividade cancelada pela borda levam uma linha em `WARN`, com os nomes dos campos e nunca os valores.
- **Correlação**: a mensagem ambígua, a divergente e a que não traz a chave levam a linha em `WARN`, com a contagem, as execuções candidatas e os nomes das chaves ou das propriedades. A chave comum ambígua ao lado de esperas que receberam por predicado sai na linha da mensagem, em `WARN`. A chave que fica sem valor na execução também leva a linha dela, com os nomes das propriedades. O valor de uma chave nunca vai para log nem para medida.
- **Retenção**: a linha da mensagem guardada diz quando ela vence. A entregue depois leva a linha e a medida `MessageRetentionTime`, com o tempo guardada; a que vence sem ninguém a esperar, a linha em `WARN` e a medida `MessageExpired`. A espera que abre e segue sem mensagem, embora uma guardada de fora casasse com ela, leva uma linha em `WARN` com o prazo que o processo declara, ou `nenhum`: é o caso do processo publicado sem `retention`.
- **De fora**: o pedido fica nas recepções da integração. A repetição da mesma chave, que não grava nada, leva uma linha com o `eventId` do primeiro pedido.
- **Traces**: a publicação e o consumo levam o tipo da mensagem ([ADR 0055](./0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)), a difusão tem um span por execução, e a escalação da filha aparece no trace da mãe ([ADR 0056](./0056-traces-no-temporal.md)).
- **No workflow**: a linha e a medida saem pelo logger do Temporal, que cala no replay, e não mudam o histórico.
- **Painel**: o "Execução", na pilha local ([ADR 0051](./0051-pilha-local-de-observabilidade.md)), soma as medidas. Não há alarme, que espera o gatilho do [ADR 0011](./0011-estrutura-profissional-do-terraform.md).

### O que está em outros ADRs

A importação do contrato de um serviço e a chamada por HTTP ou SOAP estão no [ADR 0064](./0064-importacao-de-contratos-e-operacao-guiada.md), e a colaboração, com participantes e fluxos de mensagem, no [ADR 0059](./0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md).

Alternativas que ficaram de fora:

- Catálogo de definições por workspace: pede agregado, permissões, rotas e regra de cópia, e a versão deixaria de ser autossuficiente.
- Identificador global gerado para casar lançamento e captura: um processo teria de copiar o id do outro.
- Erro sem captura encerrando a execução: derrubaria caminhos paralelos sem uma pessoa decidir. Ignorá-lo esconderia um erro crítico.
- Falha de atividade da filha subindo sempre: encerraria a filha e tiraria a nova tentativa mesmo sem ninguém para capturá-la. Nunca subindo: a borda da etapa de chamada não a capturaria.
- Entregar a escalação da filha só no fim dela: a borda que não interrompe perderia o sentido.
- Guardar o sinal para quem se inscrever depois: o sinal é um aviso do momento.
- Um workflow sinalizar o outro direto para difundir o sinal: não há como achar os inscritos.
- Inscrições gravadas à parte da execução: a gravação deixaria de ser atômica com ela.
- Entregar o sinal que vem de fora ativação por ativação, da mais interna para a mais externa: a espera de dentro seguiria, e dispararia trabalho, antes de a borda de fora interrompê-la, e o mesmo desenho daria resultados diferentes conforme quem lançou o sinal. Inverter a ordem não igualaria as origens: a borda de dentro que não interrompe deixaria de capturar.
- Entregar a mensagem a todas as esperas do nome: seria o sinal com outro nome, e cada execução agiria sobre uma mensagem que era de uma delas.
- Entregar a mensagem à espera mais antiga: a escolha dependeria da ordem de abertura, que ninguém desenhou.
- Escolher a espera de novo a cada entrega da fila: a reentrega acharia outra espera, e a mesma mensagem agiria em duas execuções.
- Prazo de retenção no pedido da integração: mais um campo no contrato para dizer o que a declaração de quem recebe já diz.
- Deixar o TTL da tabela apagar a mensagem vencida: ela sumiria sem linha nem medida. Um workflow por mensagem guardada daria o instante exato, ao custo de um histórico por mensagem só para limpeza.
- Tratar a chave que não pôde ser calculada como livre: a execução receberia a mensagem de outra.
- Manter a mensagem guardada depois de entregá-la por predicado, para as esperas que ainda vão abrir: a mesma mensagem agiria em execuções criadas dias depois, e ninguém saberia quando ela acabou.
- Um item por espera escolhida: a gravação da escolha deixaria de ser uma só, e passaria do limite de 100 ações da transação com muitas esperas.
- Parar na primeira espera que falha: uma execução com defeito seguraria a mensagem das outras a cada volta da fila.
- Identificador fixo no update da mensagem: o Temporal responderia à repetição sem o workflow vê-la, e ela não deixaria linha nem medida.
- Entregar o sinal difundido por um update do Temporal em cada ativação: na reentrega, o mesmo sinal alcançaria uma espera aberta depois da primeira.

## Consequências

- **Ganhos**: o processo lança e captura erro e escalação sem pessoa no meio; duas execuções, ou uma execução e um sistema de fora, trocam mensagens com a carga conferida; a falha de atividade pode ter caminho próprio no desenho; a versão publicada leva as próprias definições; e a simulação percorre os mesmos caminhos da execução.
- **Custos e riscos**: a mesma definição se repete entre processos, casada por nome ou código, e nomes iguais por engano se cruzam; o efeito incerto ainda pede uma pessoa; um ramo com vários passos automáticos pode ainda não estar escutando quando o sinal da própria execução é entregue; o laço de processos que se iniciam uns aos outros para no quinto salto ([ADR 0063](./0063-inicio-por-evento-decisao-por-evento-e-dados-na-chamada.md)), mas não há proteção contra o laço de sinais entre execuções já abertas, que só aparece na medida das difusões por nome; o sinal lançado com a pausa pedida só é difundido na retomada, e se perde se a execução for cancelada antes dela; a borda que interrompe num bloco com `let-finish` deixa a filha seguir até o fim; a mensagem sem chave de correlação fica ambígua assim que duas execuções esperam o mesmo nome; a chave calculada pelos dados leva a mensagem a toda execução com o mesmo valor, e o vínculo a um dado que se repete entre execuções as aciona juntas; a que chega antes da espera se perde quando não tem prazo de retenção, e a publicada de fora que ninguém espera só é registrada como vencida em 30 dias; a mensagem aceita que encontra a espera fechada por um passo anterior sai como recusa, e não volta a ser guardada; a atividade cancelada por uma mensagem pode ter tido efeito fora da plataforma, que uma pessoa precisa conferir; cada mudança do workflow pede marcador e histórico de replay.
- **Gatilho de revisão**: a troca do recorte de JSON Schema por XSD ou de CEL por XPath, para o intercâmbio com XML.
