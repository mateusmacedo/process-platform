# ADR 0057: Eventos, mensagens, sinais, erros e escalações

- **Status**: Aceito
- **Data**: 2026-12-24

## Contexto

Os eventos do processo eram campos soltos de cada nó: o nome do evento aguardado, o gatilho da exceção e o desfecho do Fim. Não havia como declarar um erro, lançá-lo e capturá-lo: a exceção de erro era acionada por uma pessoa, a falha de uma atividade automática ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)) só abria um incidente, e o sinal ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)) era endereçado a uma ativação.

O BPMN 2.0 (OMG, formal/2011-01-03) declara `Message`, `Signal`, `Error`, `Escalation` e `ItemDefinition` como definições reutilizáveis (seção 8), liga cada evento a uma `EventDefinition` (seção 10.4) e descreve a propagação e a execução de cada gatilho (seções 10.4 e 13.4).

Forças em jogo: a versão publicada é imutável e coberta por um hash do grafo ([ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)); o interpretador é puro; e versões publicadas e execuções abertas não podem mudar de comportamento.

## Decisão

**Onde moram as definições.** No documento do processo, no membro opcional `declarations` do nível de cima, versionado e publicado com ele. A leitura é estrita: membro desconhecido é recusado. Hoje ele tem `typeLanguage`, `itemDefinitions`, `errors`, `escalations`, `signals` e `eventDefinitions`.

- `ItemDefinition`: o tipo (`information` ou `physical`), a marca de coleção e a estrutura, no recorte de JSON Schema 2020-12 do [ADR 0035](./0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md). A carga de um evento não pode ser uma coleção.
- `Error`: nome, `errorCode` e `structureRef`. `Escalation`: nome, `escalationCode` e `structureRef`. `Signal`: nome e `structureRef`.
- `EventDefinition`: de erro, de escalação ou de sinal, contida no nó ou declarada no processo e referida por id.

**Onde cada uma vale.** O catálogo de nós é a versão 6, com 21 tipos, um deles novo: "Lançar evento" (`throw-event`).

| Posição                            | Definições              |
| ---------------------------------- | ----------------------- |
| Fim (lança)                        | erro, escalação e sinal |
| "Lançar evento" (lança)            | escalação e sinal       |
| Espera por evento (captura)        | sinal                   |
| Exceção de gatilho `error` (borda) | erro, escalação e sinal |

Quem lança preenche cada campo da carga com uma expressão. Quem captura guarda a carga numa chave, lida em `etapas.<chave>.<campo>`. O valor de cada campo é conferido contra o tipo declarado.

**Como lançamento e captura se casam.** O erro pelo `errorCode`, a escalação pelo `escalationCode` e o sinal pelo nome, porque os documentos são independentes e só o código ou o nome é comum. Captura sem referência, ou que refere definição sem código, pega qualquer um. Lançar exige a referência e, no erro e na escalação, o código.

**Propagação de erro e escalação.** A busca pela captura vai do escopo mais interno para o de fora; no mesmo nível, o código igual vale antes da captura sem código.

- **Erro**: a captura sempre interrompe a atividade inteira, com o que está dentro dela. O Fim de erro termina primeiro as fichas do escopo em que está.
- **Erro sem captura**: a ficha fica `failed` no lugar do lançamento e o `run` abre o incidente `unhandled-error`, cuja resolução `confirm` encerra o caminho.
- **Falha de atividade**: a falha definitiva vira um erro com o código dela antes de virar incidente. Sem captura, abre o incidente `activity-failed`, como antes. O efeito incerto continua incidente, e a resolução `fail` o registra como falha, com o código `effect_uncertain` ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)).
- **Borda de erro sem definição**: captura qualquer erro e continua acionável por pessoa. A borda com definição não se aciona à mão (`thrown-only`). A borda que não interrompe não captura erro.
- **Escalação**: não para o caminho que a lançou. A borda pode interromper a atividade ou abrir um caminho a mais. Sem captura, só é registrada.
- **Fim com mais de um tipo**: primeiro o sinal, depois a escalação e por fim o erro. Havendo erro, a captura de escalação que interromperia é descartada.
- **Execução filha**: o erro sem captura encerra a filha e sobe pela etapa que a chamou; isso vale também para a falha de atividade, que na filha não abre incidente. A escalação sem captura chega à execução mãe no momento do lançamento, pelo sinal `childEscalated` do Temporal, e a filha segue; o resultado da filha repete as escalações, para a mãe aplicar a que o sinal não trouxe. A borda que interrompe retira a filha pela política `cancelPropagation` do bloco.

**Sinais dentro da execução.** O sinal é difundido pelo nome, sem alvo. O interpretador o entrega às capturas da própria execução depois das chegadas que já estavam a caminho: primeiro as bordas que não interrompem, depois as que interrompem, da atividade de fora para a de dentro, e por fim as esperas. O interpretador também informa quais sinais cada ativação escuta (`RunSubscriptions`).

**Semântica 4.** A publicação grava a semântica 4, que liga o lançamento e a captura descritos acima ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). Versão publicada antes não muda: o documento dela não tem `declarations`, o hash é o mesmo e o comportamento depende do número gravado. No workflow, os caminhos de erro e de escalação ficam atrás dos marcadores `bpmn-errors` e `bpmn-escalations` do `Workflow.getVersion`.

### Decidido e ainda não implementado

O que segue está decidido e não existe no código.

**Sinal entre execuções.** Todas as capturas inscritas no workspace no momento do lançamento recebem o sinal; sem inscritos, ele é descartado, sem retenção. Cada ativação à escuta vira um item de inscrição na tabela do `run` (partição `WS#<workspaceId>#SUB#signal#<nome>`), e o sinal segue por outbox, barramento, `run-inbox` e `run-worker` ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)). Sistema externo publica sinal pela entrada da integração ([ADR 0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md)).

**Mensagens.**

- `Message` declarada no processo, com nome, `itemRef` e prazo de retenção; envio e recebimento por tarefa e por evento, inclusive na borda, com a mesma regra de casamento.
- Casam pelo nome e pelas chaves de correlação. Sem chave, a entrega só acontece se houver exatamente uma espera; havendo várias, é recusada como ambígua.
- A mensagem que chega antes da espera fica guardada pelo prazo declarado e é entregue quando a inscrição aparece.
- O sinal endereçado a uma ativação continua como resolução direta, para versões publicadas e esperas sem `messageRef`.
- Para fora, o webhook `message.sent` e os conectores; de fora, a entrada da integração.

**Correlação.** `CorrelationProperty`, `CorrelationKey` e `CorrelationSubscription` declaradas no processo, com expressões em CEL. A chave ligada a dados do processo é calculada na criação e recalculada quando eles mudam; a chave sem vínculo é preenchida pelo primeiro envio ou recebimento; a chave preenchida que casa tem preferência sobre a vazia. Chave sem propriedade é aceita no rascunho e recusada na publicação quando usada.

**Interfaces e colaboração.** `Interface` e `Operation` declaradas no processo, com as atividades do catálogo apresentadas como operações embutidas; importação de WSDL 1.1 e conector SOAP; e a colaboração definicional, com participantes, fluxos de mensagem e chaves. A convivência de `operationRef` com `messageRef` será revista antes da implementação das mensagens.

Alternativas que ficaram de fora:

- Catálogo de definições por workspace: pede agregado, permissões, rotas e regra de cópia, e a versão deixaria de ser autossuficiente.
- Identificador global gerado para casar lançamento e captura: um processo teria de copiar o id do outro.
- Erro sem captura encerrando a execução: derrubaria caminhos paralelos sem uma pessoa decidir. Ignorá-lo esconderia um erro crítico.
- Entregar a escalação da filha só no fim dela: a borda que não interrompe perderia o sentido.
- Guardar o sinal para quem se inscrever depois: o sinal é um aviso do momento.
- Um workflow sinalizar o outro direto para difundir o sinal: não há como achar os inscritos.

## Consequências

- **Ganhos**: o processo lança e captura erro e escalação sem pessoa no meio; a falha de atividade pode ter caminho próprio no desenho; a versão publicada leva as próprias definições; e a simulação percorre os mesmos caminhos da execução.
- **Custos e riscos**: a mesma definição se repete entre processos, casada por nome ou código, e nomes iguais por engano se cruzam; o efeito incerto ainda pede uma pessoa; um ramo com vários passos automáticos pode ainda não estar escutando quando o sinal da própria execução é entregue; a borda que interrompe num bloco com `let-finish` deixa a filha seguir até o fim; cada mudança do workflow pede marcador e histórico de replay.
- **Gatilho de revisão**: a troca do recorte de JSON Schema por XSD ou de CEL por XPath, para o intercâmbio com XML.
