# Partes 7 e 12 no escopo reduzido: gateway baseado em eventos e dados na chamada

Desenho das issues [#162](https://github.com/mateusmacedo/process-platform/issues/162) (13 pontos) e [#167](https://github.com/mateusmacedo/process-platform/issues/167) (5 pontos), no escopo que o mantenedor confirmou em 25/12/2026 ([proposta](../13-levantamento/proposta-de-escopo.md)). As duas são pequenas, tocam as mesmas camadas e saem no pacote D, com os eventos de fim.

O que fica: o gateway que espera vários eventos e segue pelo primeiro que ocorrer; a entrada que o processo que chama manda à execução filha. O que sai, com o destino na milestone "BPMN: próximas etapas": o gateway complexo, o gateway de eventos que inicia o processo (com a variante paralela) e as tarefas globais.

## 1. O que existe hoje

| Ponto                                           | Hoje                                                                                                           | Fonte                                                                    |
| ----------------------------------------------- | -------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ |
| Esperar um evento ou um prazo                   | Um bloco só, "Aguardar evento", com as saídas "Evento recebido" e "Prazo expirado"                             | `NodeTypes.java`, linhas 96 a 100 e 219                                  |
| Esperar um de vários eventos, cada um com saída | Não existe: duas esperas em paralelo ficam as duas abertas, e a segunda nunca é retirada                       | `RunSettle.java`, `passThrough`                                          |
| Abrir várias fichas de uma vez                  | A abertura paralela, que põe uma ficha em cada saída                                                           | `RunSettle.java`, `passThrough`                                          |
| Retirar uma etapa aberta                        | O evento de borda que interrompe usa `RunFlow.interrupt`                                                       | `RunFlow.java`, linha 185; `RunMessageEvents.java`, linha 142            |
| Entrada do Subprocesso desenhado no bloco       | Calculada com os dados de fora e lida dentro dele                                                              | `RunRules.java`, `enterWithInputs`; `RunExpressions.java`, linha 67      |
| Entrada da execução filha                       | Calculada na mãe e gravada na linha do tempo dela, mas a filha não a recebe: `RunInput` não tem campo para ela | `RunSettle.java`, `awaitChild`; `InterpreterWorkflow.java`, `startChild` |
| Saída da execução filha                         | A mãe recebe os dados que a filha oferece e calcula as saídas do bloco                                         | `RunEvent.java`, `ChildFinished`                                         |

## 2. Gateway baseado em eventos

### 2.1 Decisões

**G01. Um bloco novo ou uma forma do "Aguardar evento".** Opções: (a) bloco `event-gateway`, ligado a blocos de espera; (b) várias definições no "Aguardar evento", com uma saída por definição. Recomendada: (a). Ganha: é o elemento da especificação (o comportamento é o da configuração, o gateway e os destinos dele), e cada espera continua sendo o bloco que a pessoa já conhece, com nome, dados e saída próprios. Perde: três blocos no desenho onde (b) teria um. Fonte: requisito 12:12-113.

**G02. Que blocos podem vir depois dele.** Opções: (a) "Aguardar evento", "Temporizador" e "Receber mensagem"; (b) só os dois primeiros. Recomendada: (a), que é o que a regra permite (12:12-116). O "Aguardar evento" de mensagem e o "Receber mensagem" não se misturam no mesmo gateway (12:12-117).

**G03. Como a corrida é representada na execução.** Opções: (a) uma ficha em cada destino, como na abertura paralela, e a saída de uma retira a ficha correspondente das outras; (b) uma ficha parada no gateway, que escuta por todos os destinos; (c) a opção (a) com um identificador de corrida gravado no estado. Recomendada: (a). Ganha: toda espera que já existe (mensagem, sinal, relógio, incidente, retomada depois da migração) funciona sem mudança, porque cada destino é uma etapa aberta comum. Perde: precisa ligar as fichas da mesma corrida. A ligação não pede estado novo: os destinos só têm a entrada que vem do gateway (12:12-121), as fichas nascem e saem sempre juntas, e por isso a enésima ficha de um destino é da mesma corrida que a enésima de cada outro. A (b) exigiria refazer escuta, relógio e projeção para uma ficha que está num bloco e espera por outros. A (c) grava o que se calcula.

**G04. O que conta como "ocorreu".** Opções: (a) qualquer saída da ficha do destino: o evento, a resolução de um incidente que segue adiante e a conclusão por uma pessoa; (b) só o evento. Recomendada: (a). Com (b), a espera resolvida por uma pessoa deixaria as outras abertas para sempre.

**G05. Dois destinos com o mesmo evento.** Opções: (a) vence o primeiro na ordem das ligações, com aviso na publicação; (b) a publicação recusa. Recomendada: (b), porque o segundo caminho nunca seria escolhido. Duas mensagens diferentes que chegam no mesmo lote são aplicadas em ordem, e a segunda encontra a espera fechada.

**G06. O prazo.** Opções: (a) o "Temporizador" como destino; (b) o campo de prazo do "Aguardar evento", que já existe. Recomendada: (a), e a publicação recusa o prazo dentro de um destino, para não haver dois relógios na mesma corrida. O texto do problema diz o que fazer: ligar um Temporizador ao gateway.

**G07. O gateway de um destino só.** A regra pede dois ou mais (12:12-114). Erro de publicação.

**G08. O tipo do gateway.** `eventGatewayType` só tem valor diferente de `Exclusive` no gateway que inicia o processo, que saiu do escopo. Opções: (a) não gravar o atributo; (b) gravar com um valor só. Recomendada: (a). A leitura recusa atributo desconhecido, como nos outros blocos.

### 2.2 Catálogo e documento

- `NodeKind.EVENT_GATEWAY("event-gateway", "Decisão por evento")`, categoria de gateway, uma ou várias entradas (12:12-136 junta as entradas como a convergência exclusiva), saídas livres sem condição, campo de descrição.
- Entra na biblioteca do painel ao lado da "Decisão exclusiva". Marcador da especificação: losango com o círculo duplo e o pentágono.
- Sobe a versão do catálogo de nós, no número combinado com a outra frente na hora.

### 2.3 Validação

Todos são erro de publicação.

| Código                          | Quando                                                                    | Texto                                                                                   |
| ------------------------------- | ------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `event-gateway-outputs`         | menos de dois destinos                                                    | a decisão por evento precisa de duas ou mais saídas                                     |
| `event-gateway-target`          | destino que não é "Aguardar evento", "Temporizador" ou "Receber mensagem" | depois da decisão por evento só entram Aguardar evento, Temporizador e Receber mensagem |
| `event-gateway-mixed-messages`  | "Aguardar evento" de mensagem e "Receber mensagem" no mesmo gateway       | use Aguardar evento ou Receber mensagem para as mensagens desta decisão, e não os dois  |
| `event-gateway-target-boundary` | "Receber mensagem" com evento de borda                                    | a etapa que recebe a mensagem de uma decisão por evento não aceita evento de borda      |
| `event-gateway-target-inputs`   | destino com outra entrada                                                 | a etapa depois da decisão por evento só pode ter a entrada que vem dela                 |
| `event-gateway-target-deadline` | destino com prazo próprio                                                 | o prazo desta decisão é um Temporizador ligado a ela                                    |
| `event-gateway-repeated-event`  | dois destinos com a mesma mensagem ou o mesmo sinal                       | dois caminhos esperam o mesmo evento; só o primeiro seria escolhido                     |

Condição na saída não é possível: a saída do bloco não tem o campo (12:12-115).

### 2.4 Interpretador

1. `RunSettle.passThrough` abre todas as saídas quando o bloco é a abertura paralela ou a decisão por evento.
2. Um arquivo novo, `RunEventRaces`, diz de um destino quais são os irmãos dele (os outros destinos do gateway da única entrada) e retira a ficha correspondente de cada um, pela ordem de chegada.
3. A chamada fica no ponto único em que a ficha deixa a etapa resolvida, antes de seguir. A retirada fecha as esperas e os relógios de cada irmão pelos efeitos que já existem (`MessageWaitClosed`, `SubscriptionClosed`) e emite `EventRaceDecided(gateway, vencedor, retirados)`.
4. Atrás de `Semantics.runsEventGateways()`, no próximo número livre. Versão publicada antes não tem o bloco, e o histórico dela não muda.

A borda que interrompe o Subprocesso com o gateway dentro retira todas as fichas dele, como hoje. A conferir no código, antes de escrever: se há mesmo um ponto único de saída da etapa resolvida ou se são vários (decisão, mensagem, sinal, vencimento, incidente).

### 2.5 Execução, projeção e simulação

- Nenhum temporizador, sinal ou atualização nova no workflow: cada destino é a etapa que ele já sabe abrir. O que muda é fechar as irmãs no mesmo passo: a etapa retirada sai da projeção como as que a borda interrompe, com o motivo `event-race-lost`.
- A mensagem que chega depois da decisão encontra a espera fechada e segue o caminho que já existe: é guardada, se tem prazo de guarda, ou recusada com registro.
- A simulação mostra os destinos abertos, deixa a pessoa acionar um e fecha os outros, no mesmo caso do `SimulationEquivalenceTest`.

### 2.6 Painel

- Biblioteca, forma e propriedades (nome e descrição). A ligação que sai do gateway só aceita soltar num bloco permitido, com o motivo em texto quando recusa.
- Execução: no diagrama, o caminho escolhido fica marcado e os outros destinos aparecem como retirados; a linha do tempo diz "Seguiu por <vencedor>, o primeiro evento a ocorrer".

### 2.7 Observabilidade

| Camada            | O que a base registra                                              | O que se escreve                                                                                 |
| ----------------- | ------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------ |
| Interpretador     | nada, é puro                                                       | o efeito `EventRaceDecided`, com o vencedor e os retirados                                       |
| Worker            | as chaves da execução em cada linha; a medida por fato do processo | o fato `run.event-race-decided.v1`, na linha do tempo e na medida, com o tipo do evento vencedor |
| Painel do Grafana | os fatos por tipo no painel "Execução"                             | nada novo                                                                                        |

### 2.8 Provas

- Conformidade: um caso por requisito de execução (12:12-107, 109, 110, 113, 122, 136, 137, 141 e 142; 07:07-215; 01:01-657 e 658): mensagem vence o relógio, relógio vence a mensagem, sinal vence mensagem, entrada repetida (duas corridas ao mesmo tempo, sem misturar as fichas), gateway dentro de Subprocesso interrompido por borda.
- Histórico gravado `event-gateway.json` nas duas listas de replay.
- E2e: o processo que espera a resposta do cliente por dois dias e segue pelo prazo.

## 3. Dados na chamada

### 3.1 Decisões

**C01. Por onde a entrada chega à filha.** Opções: (a) campo novo no fim de `RunInput`, com os valores que a mãe já calculou; (b) a filha lê a mãe por uma atividade. Recomendada: (a). Ganha: o valor fica no histórico da filha, sem leitura nova nem corrida com a mãe. Perde: o tamanho da entrada conta no histórico das duas.

**C02. Com que nome a filha lê.** Opções: (a) o mesmo que o Subprocesso desenhado no bloco usa (`RunExpressions.java`, linha 67); (b) um nome próprio da chamada. Recomendada: (a). O mesmo processo pode ser desenhado dentro ou chamado sem trocar expressão.

**C03. O que o processo chamado declara.** Opções: (a) o processo diz que entradas espera (nome, tipo e obrigatoriedade), e a chamada confere; (b) nenhum contrato do lado do processo: a chamada manda os dados de entrada que o bloco Subprocesso já declara, e a publicação avisa quando a filha lê uma entrada que a chamada não manda. Escolhida: (b). Por quê: a declaração das entradas do processo (fatia 14.10) ficou fora da primeira etapa, pela tabela "Escopo revisto em 25/12/2026" de [`14-dados.md`](./14-dados.md), e criar aqui uma segunda forma de declarar dados duplicaria a dela quando ela vier. Confirmado com a sessão friday em 25/12 às 19:14.

**C04. Execução iniciada sem chamada.** Uma versão chamada também pode começar por cartão. As entradas ficam vazias, e a expressão que as lê segue a regra do dado ausente que já vale.

**C05. Versões publicadas antes.** O campo é lido só a partir da semântica nova; na antiga, a filha não o lê e o resultado é o de hoje.

### 3.2 Mudanças

- **Núcleo**: `Interpreter.start` com uma forma que recebe os dados de partida (a mesma que o início por mensagem e por sinal, da parte 3, precisa); os dados ficam no nível de fora da execução.
- **Execução**: `RunInput` ganha `inputs` no fim, com o construtor de hoje mantido; `startChild` o preenche; a migração e a retomada levam os dados de partida no estado.
- **Simulação**: o subprocesso chamado mostra as entradas calculadas.
- **Painel**: nas propriedades do Subprocesso que chama outro processo, o quadro de dados de entrada passa a valer e lista as entradas do processo escolhido; na execução filha, a linha do tempo mostra o que ela recebeu.
- **Observabilidade**: a linha do começo da filha passa a dizer quantas entradas recebeu e o nome delas, sem os valores; o que não pôde ser calculado já vira aviso na mãe (`INPUTS_NOT_EVALUATED`).

### 3.3 Provas

Conformidade: entrada lida na filha, entrada ausente, saída de volta com a entrada mantida, e versão antiga sem mudança. Histórico gravado `child-inputs.json`. E2e: o processo de compra chama o de pagamento com o valor e recebe a data.

## 4. Requisitos

- **#162, ficam**: os do gateway exclusivo no meio do processo (12:12-107 a 110, 113 a 122, 132, 136, 137, 141 e 142; 01:01-169 a 171, 327 a 329, 623, 657 e 658; 07:07-215).
- **#162, saem**: 01:01-172 e 331 (`eventGatewayType`, G08), 01:01-330 (direção gravada), 01:01-624 e 10:10-307, 308, 311, 318 e 319 (gateway que inicia o processo), e todos os do gateway complexo. Destino: "BPMN: próximas etapas".
- **#167, ficam**: a passagem de dados na chamada (08:08-064, sem a conferência contra o processo chamado, que depende da 14.10) e os que a lista da parte já dá por atendidos.
- **#167, saem**: `InputOutputBinding`, `ioBinding` e a exposição do processo como serviço (08:08-079 a 084; 03:03-128) e as tarefas globais. Destino: "BPMN: próximas etapas".

A lista de requisitos de cada parte é realinhada no fim da fatia, com a citação do código.

## 5. Ordem

1. Núcleo das duas, junto com o dos eventos de fim (`packages/process-graph`, `process`).
2. Execução (`run`), com os históricos.
3. Painel e e2e.
