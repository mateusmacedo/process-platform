# Entrega 13, parte 17 (#172): conversações

Primeiro passo, só leitura: conferência dos requisitos, decisões, desenho e divisão em fatias, sobre a `main` em `1504c5ede`. Nenhum arquivo versionado foi alterado.

**O código citado é o do `1504c5ede`, que já tem a base da parte 1.** A conferência dos requisitos leu o `292dd0fd2`; refiz as buscas e as citações no commit novo antes de desenhar (seção 2). O desenho da parte 16 (`16-colaboracao.md`) está fechado, e este o usa sem o repetir: participantes, Pools, fluxos de mensagem, pontas, colaboração do espaço, versões e instância de colaboração são de lá.

## Escopo revisto em 25/12/2026

O mantenedor trocou o critério da entrega: em vez da especificação inteira, vale o uso prático em processos internos de empresas. A entrega 13 termina na primeira etapa. A segunda etapa e o que saiu estão na milestone "BPMN: próximas etapas". O desenho abaixo continua valendo como referência; onde ele pede mais do que esta tabela, vale a tabela.

Esta parte inteira (conversações) saiu do escopo. Mensagem com chave resolve a troca entre sistemas.

## 1. Resumo

- Requisitos da parte: 90. Ausentes: 89. Parciais: 1 (05:05-010). Atendidos: 0. Nenhum estado mudou com o PR #229.
- O que existe: nada de conversa. O mais próximo é a execução que envia por uma atividade do catálogo e espera um sinal endereçado pelo id dela.
- **A pendência P13-02 parte de uma premissa que o texto não sustenta por inteiro.** Conversa tem, sim, efeito em execução: seis, nos capítulos 8, 9, 10, 13 e 14. Falta o texto dizer quem a guarda, quando acaba e o que se vê dela. A D01 traz os trechos e a recomendação, e é do mantenedor.
- O diagrama de conversação é uma vista da colaboração da parte 16, e não um recurso novo. A GlobalConversation é um tipo da colaboração do espaço. A conversa em execução é um registro do `run`, dentro da instância de colaboração, e é a mesma classe que a F4 da parte 3 já previa.
- Divisão: 14 fatias, soma de 110 pontos, contra os 13 registrados para a parte (D33).
- **A dependência do plano está errada.** Ele diz que a parte depende só da 16. A medida é 16, 1, 3, 6, 15 e 18, cada uma em fatias diferentes (seção 5.1). As cinco primeiras fatias, com 46 requisitos e 42 pontos, pedem só a 16.2, a 16.3, a 16.6 e a 16.7, que não esperam a mensagem em execução. Catorze requisitos esperam a coreografia e ficam na 17.14.
- Nenhuma fatia pode começar hoje: a primeira espera a 16.2, combinada com a jarvis em 24/12, que ainda não tem código na `main`.
- O 10:10-007, da parte 1, fecha na 17.9: ela entrega o evento publicado que participa de várias conversas, para mensagem e para sinal (D26).
- 34 decisões; quatro pedem o mantenedor: D01, D18, D32 e D33. Cada uma tem a recomendada, que vale enquanto ele não responder. A D10 e a D11 da parte 16, também dele, valem aqui pela recomendada; a seção 5.1 diz o que muda se ele escolher outra.
- **Três pontos para combinar com a sessão jarvis**, todos sobre fatias dela sem código na `main`: a forma da partição da reserva de conversa, antes da F4 da parte 3 (seção 4.6); o dono de cada valor de chave no estado do interpretador, antes da F5 da parte 1 (seção 6, risco 2); e a forma de `correlationKeys` na colaboração, na F9 (seção 7).
- Observabilidade: a seção 4.11 diz, camada por camada, o que a base já registra e o que a parte escreve; cada fatia da seção 5 tem o item dela. Nas contas ela soma um ponto na 17.7 e um na 17.9; nas outras, cabe no trabalho da própria fatia.

| Fatia | Título                                                       | Requisitos | Execução | Pontos | Depende de                                      | Arquivos do pacote da jarvis                |
| ----- | ------------------------------------------------------------ | ---------: | -------: | -----: | ----------------------------------------------- | ------------------------------------------- |
| 17.1  | Conversas na colaboração: modelo, regras e tabela            |          7 |        0 |      8 | 16.2                                            | só o openapi do process                     |
| 17.2  | Hexágono, elo duplo e a vista Conversas nos três desenhos    |         18 |        0 |     13 | 17.1; 16.3 (que traz a 19.1 e a 6.2)            | sim, no painel                              |
| 17.3  | Sub-Conversation: níveis, expandir e abrir                   |          8 |        2 |      8 | 17.2                                            | o openapi do process e properties/          |
| 17.4  | Conversas na colaboração do espaço e GlobalConversation      |          3 |        0 |      5 | 17.3; 16.6 e 16.7                               | só o openapi do process                     |
| 17.5  | Call Conversation: alvo, versão fixa e participantes casados |         10 |        1 |      8 | 17.4; 16.12, ou cria os registros de associação | o openapi do process e properties/          |
| 17.6  | Chaves de correlação da conversa                             |          3 |        1 |      5 | 17.4; F5 e F9 da parte 1                        | o openapi do process e properties/          |
| 17.7  | A conversa em execução: nasce, recebe e aparece na tela      |         11 |        4 |     13 | 17.6; 16.8; F4, F5 e F9 da parte 1              | sim                                         |
| 17.8  | Conversa dentro de conversa: chaves de todos os níveis       |          2 |        2 |      8 | 17.7; 6.3 ou 10.6                               | sim                                         |
| 17.9  | Sobreposição, divisão, junção e refatoração                  |          4 |        4 |     13 | 17.7                                            | sim                                         |
| 17.10 | Conversa chamada em execução                                 |          6 |        2 |      8 | 17.5 e 17.7; 16.12                              | sim                                         |
| 17.11 | Um ou muitos participantes na conversa                       |          2 |        0 |      3 | 17.7; 16.10                                     | o openapi do process e properties/          |
| 17.12 | Inícios da mesma conversa                                    |          1 |        1 |      5 | 17.7; F4 da parte 3                             | properties/ e o openapi do process e do run |
| 17.13 | Raia que representa uma conversa                             |          1 |        0 |      5 | 17.7 e 17.10; F5 da parte 15                    | o openapi do process e properties/          |
| 17.14 | Fecho com a coreografia                                      |         14 |        4 |      8 | 17.10; parte 18                                 | o openapi do process                        |
| Total |                                                              |         90 |       21 |    110 |                                                 |                                             |

Um requisito aparece numa fatia só, a que o fecha. A coluna "Execução" conta os casos da suíte de conformidade.

Abreviações de caminho:

| Sigla | Caminho                                                                               |
| ----- | ------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model` |
| PGT   | `packages/process-graph/src/test/java/dev/processplatform/process/graph`              |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`        |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`            |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`             |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                    |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                     |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                |
| RWT   | `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker`                |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`          |
| OB    | `packages/outbox/src/main/java/dev/processplatform/outbox`                            |
| CT    | `packages/contracts`                                                                  |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                      |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                 |
| SH    | `apps/frontend/backoffice/src/shared`                                                 |
| SCSS  | `apps/frontend/backoffice/src/scss`                                                   |
| NAV   | `apps/frontend/backoffice/src/layout`                                                 |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                    |
| ADR   | `docs/adr`                                                                            |
| GUIA  | `docs/guides`                                                                         |
| OST   | `infra/terraform/modules/observability-stack`                                         |
| P13   | `plans/backend/13-partes`                                                             |
| PLAN  | `plans/backend`                                                                       |
| META  | `tmp/bpmn-13/bpmn-metamodel`                                                          |
| SPEC  | `tmp/bpmn-13/bpmn-spec`                                                               |
| P16   | `16-colaboracao.md`, o desenho da parte 16, ao lado deste                             |

As linhas `L` são do texto da especificação (`SPEC/bpmn-2.0-formal-2011-01-03.txt`). As páginas do PDF são as do arquivo, com a impressa entre parênteses. As partes 1 a 6, 8, 9, 10, 14, 15 e 19 são citadas pelos desenhos em P13; a 16, pelo desenho dela, em P16. "Da base" marca o arquivo que o PR #229 criou ou mudou.

## 2. Conferência do estado na `main`

Como foi feita:

1. A base é a conferência da parte, de 90 requisitos, feita no `292dd0fd2`, com 322 citações nos requisitos e nos pré-requisitos e 82 no mapa da plataforma.
2. Refiz tudo no `1504c5ede`, com cópias dos scripts dela, na pasta de trabalho da sessão, que não é versionada. Das 404 citações, 288 estão na mesma linha (com a tolerância de 3 do script), 46 mudaram de linha e 70 repetem quatro trechos cujo texto mudou. Depois do ajuste, as 404 batem, e nenhum estado mudou.
3. Reli no commit novo os arquivos que sustentam as decisões: o desenho e as declarações (`Graph`, `Declarations`, `NodeKind`), o estado do interpretador e os endereços (`RunState`, `RunRefs`, `SubprocessCalls`, `RunSubscription`, `RunSignalEvents`), as chaves da tabela do `run` (`RunTable`), as medidas e a rota da difusão de sinal, as rotas do BFF, e, no painel, o canvas, o símbolo dos blocos, a linha das ligações e o endereço da página.
4. Li na especificação a seção 9.4 inteira e todos os outros trechos que citam conversa ou correlação de conversa, achados por busca (capítulos 7, 8, 10, 12, 13 e 14), e, no PDF, as páginas 155 a 166, 440, 442 e 450 (125 a 136, 410, 412 e 420 impressas).

O que mudou no código entre os dois commits, dentro do que a parte cita:

| Trecho                        | No `292dd0fd2`             | No `1504c5ede`                                                                                                               |
| ----------------------------- | -------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| Desenho do processo           | nós, ligações e raias      | ganhou as declarações: `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`        |
| Tipos de nó                   | 20                         | 21, com o `throw-event`: `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava` |
| Forma da atividade de chamada | no mapa de formas por tipo | na função que olha o processo chamado: `FE/model/node-notation.ts:14` `shape: 'call-activity',`                              |
| Leitura do rascunho no painel | versão, raias e grafo      | também as declarações: `FE/model/draft.ts:250` `const document: ProcessDocument = {`                                         |

Três das 17 buscas mudaram de total, sem mudar a leitura: a de hexágono passou de 1 a 8, porque os sinais de escalação, de sinal e do evento múltiplo são polígonos em SVG; a de correlação, de 82 a 86, todas no `run`; e a da base da parte 1, de 0 a 930, porque ela entrou. As de conversa, colaboração, fluxo de mensagem, coreografia, multiplicidade e associações continuam sem nenhuma ocorrência com o sentido do BPMN.

O que a plataforma tem perto de cada grupo, e o que falta:

| Grupo                   | O que existe                                                             | Citação                                                                                                                                                                             | O que falta                                                  |
| ----------------------- | ------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------ |
| Agrupar trocas          | a ligação de sequência, com id e rótulo                                  | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                 | o nó que agrupa fluxos de mensagem, e o próprio fluxo (16.2) |
| Definição reutilizável  | a chamada de uma versão publicada de processo, com teto de cinco níveis  | `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {` e `PG/SubprocessCalls.java:16` `public static final int MAX_DEPTH = 5;`    | a definição de conversa e a chamada dela                     |
| Níveis                  | o subprocesso abre num canvas à parte, com trilha                        | `FE/process-canvas.tsx:164` `{editor.path.length === 0 ? (`                                                                                                                         | o conteúdo no lugar do nó                                    |
| Forma                   | nove formas; o losango é recorte por CSS e os sinais dos eventos são SVG | `SCSS/_process-notation.scss:72` `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);` e `FE/block-symbol.tsx:50` `function Polygon({ points, filled }: Readonly<ShapeParams>) {` | o hexágono de linha fina e o de linha grossa                 |
| Linha                   | um traço, com marca no começo e rótulo no meio                           | `FE/edges/sequence-flow-marks.tsx:51` `<BaseEdge`                                                                                                                                   | o elo de linha dupla                                         |
| Quem recebe a mensagem  | a espera casa pelo nome, dentro da execução já identificada              | `RC/domain/model/Activation.java:242` `return eventName.map(event::equals).orElse(true);`                                                                                           | o casamento pela chave da conversa                           |
| Duas esperas iguais     | recusa                                                                   | `RC/application/service/DeliverExternalSignal.java:74` `return refused(Refused.Reason.ACTIVATION_AMBIGUOUS);`                                                                       | a conversa que as separa                                     |
| Várias execuções juntas | só a mãe e a filha                                                       | `RC/domain/model/ParentRun.java:9` `public record ParentRun(RunId run, ActivationId activation) {`                                                                                  | as execuções da mesma conversa                               |
| Início                  | um só por processo, sem mensagem                                         | `PC/domain/model/GraphValidator.java:140` `start.name() + ": o processo deve ter um só Início."));`                                                                                 | a execução que já existe para a conversa                     |
| Difusão                 | o sinal chega a todas as capturas do espaço, pelo nome                   | `RP/RunTable.java:70` `static String signalSubscribers(WorkspaceId workspace, String signalName) {`                                                                                 | a conversa em que o evento publicado está                    |
| Raia                    | id e nome                                                                | `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                     | o que ela representa (parte 15)                              |
| Estado da execução      | dados pelo endereço da etapa                                             | `PG/RunState.java:25` `List<String> takenExits, Map<String, RunStepData> data,`                                                                                                     | os valores das chaves por conversa e por escopo              |

O que sustenta o único parcial, o 05:05-010: um processo de orquestração já executa o envio, por uma atividade (`RW/adapters/in/engine/InterpreterWorkflow.java:1956` `calls.runActivity(node, activation, attempt, connection, values)`), e a espera, por um sinal que traz o id da execução (`RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42` `String runId = body.text("runId");`). As trocas não pertencem a conversa nenhuma, e a mensagem de um processo não chega a outro.

Correções à conferência e fatos novos:

- **Corrigido**: a conferência diz que 43 requisitos dependem do modelo da F9 da parte 1. Pela D09 da parte 16, combinada entre as duas sessões em 24/12, o modelo nasce na 16.2. Onde ela diz F9 para o modelo, vale a 16.2; a F9 fica com o `messageRef` do fluxo e as chaves da colaboração.
- **Corrigido**: ela liga o 05:05-007 à F7 da parte 1 (Operation). O texto diz que a troca simples pode ser descrita por uma operação (L6450 `e.g., a request followed by a response (and can be described as part of a structural interface of a service, e.g., as a WSDL`), e não que precisa. A F7 não é dependência.
- **Novo**: ela conta quatro trechos sobre a conversa em execução. São mais dois: os grupos de gateway por eventos que iniciam o processo na mesma conversa (L20492 `It is possible to have multiple groups of Event-Based Gateways starting a Process, provided they participate in the`) e o fluxo de mensagem que inicia a conversa ou participa dela, no capítulo 14 (L21052 `Flow initiates the associated Conversations, or participates in an already existing Conversation. If there are multiple`). A D01 usa os seis.
- **Novo**: cada tarefa de envio e de recebimento pode participar de várias conversas (L4526 `Receive Task. By the same token, each Send Task and each Receive Task participates in one or many`). É a base da mensagem com uma lista de conversas (17.9).
- **Novo**: a cadeia de chamadas com versão fixa sempre acaba, porque uma versão só cita versões que já existiam. O teto de cinco níveis não precisa ser copiado, e não há ciclo a procurar (D20).
- **Novo**: o estado do interpretador guarda dados pelo endereço da etapa, e o endereço não distingue duas passagens do mesmo subprocesso (`PG/RunRefs.java:21` `static String of(String scope, String id) {`). Duas variações do mesmo pedido precisam da 6.3 ou da 10.6 (D17).

## 3. Decisões

Cada decisão traz a questão, as opções com o que cada uma ganha e perde, a recomendada, o porquê e a fonte. A recomendada vale depois de registrada no relatório de decisões da entrega.

### 3.1 Pontos em que o texto da especificação pede decisão (os 2 da lista e nove achados na leitura)

#### D01. P13-02 e 05:05-001: o que é uma conversa funcionar

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A pendência P13-02 diz que conversação não tem semântica de execução no capítulo 13. A premissa não se sustenta por inteiro. O texto diz seis coisas que a conversa faz em execução: (1) a primeira mensagem enviada ou recebida preenche ao menos uma chave dela, e as seguintes casam por essa chave ou preenchem as que faltam; (2) o Início que divide a conversa com outros Inícios só cria a execução se ela ainda não existe para aquela conversa, e os seguintes vão para a que existe; (3) o mesmo vale para vários grupos de gateway por eventos e para os gatilhos do gateway paralelo por eventos; (4) as conversas em andamento fazem parte do escopo de uma execução; (5) o fluxo de mensagem inicia a conversa ou participa de uma que já existe; (6) na junção, as conversas originais ficam encerradas. Falta dizer três coisas: quem guarda a conversa quando há mais de um processo, quando ela acaba fora da junção e o que a pessoa vê dela.
- **Opções:**
  - A. Funcionar é cumprir os seis efeitos do texto, e a plataforma fecha as três lacunas: a conversa vira um registro da execução, que nasce na primeira mensagem, guarda as chaves e quem participa, mostra as trocas feitas e as que faltam, e encerra (D14). Ganha: nenhum elemento fica só no desenho, e cada efeito tem fonte. Perde: o registro e o fim da conversa são regra da plataforma.
  - B. Só o que o texto escreve: a chave casa a mensagem, e o Início não cria a segunda execução. Ganha: nada além da norma. Perde: divisão, junção e hierarquia não teriam onde aparecer, e ninguém veria uma conversa em andamento.
  - C. Só desenho, porque o capítulo 9 não é exigido da conformidade de execução. Ganha: a parte encolhe. Perde: contraria a definição do mantenedor de que nada fica conceitual, e ignora o que os capítulos 8, 10, 13 e 14 dizem.
- **Escolhida:** A (recomendada).
- **Por quê:** Os seis efeitos estão no texto, e o pedido é que tudo funcione. A dispensa da conformidade vale para o capítulo 9 inteiro, inclusive para o Pool, e a parte 16 já recomenda executá-lo (D11 dela). É a semântica da parte, e a pendência é do mantenedor. A metade da P13-02 que fala da coreografia fica com a parte 18.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:98` `Conversações e coreografia não têm semântica de execução no capítulo 13`; L4613 `At runtime the first Send Task or Receive Task in a Conversation MUST populate at least one of the`; L4618 `initiating Messages derive values for CorrelationKeys, associated with the Conversation but not yet populated,`; L19850 `Process Instance unless the Start Event participates in a Conversation that includes other Start Events. In that`; L19851 `case, a new Process instance is only created if none already exists for the specific Conversation (identified through`; L20481 `created if none already exists for the specific Conversation (identified through its associated correlation information) of`; L20493 `same Conversation and hence share the same correlation information. In that case, one Event out of each group needs`; L20363 `Message triggers that are part of the Gateway configuration MUST be part of a Conversation with the same`; L13006 `Conversations going on in that scope`; L21052 `Flow initiates the associated Conversations, or participates in an already existing Conversation. If there are multiple`; L6618 `Conversation and no further Message exchanges occur in the original Conversations, i.e., these Conversations`; L5762 `Modeling Conformance, or for BPMN Complete Conformance. However, this chapter is NOT REQUIRED for, BPMN`.

#### D02. 05:05-046: o que uma Call Conversation chama

- **Questão:** O texto corrido fala em conversação global ou GlobalConversation. As regras de forma, logo abaixo, e a Table 9.12 falam em Collaboration ou GlobalConversation.
- **Opções:**
  - A. Seguir a tabela: o alvo é uma Collaboration, que pode ser uma GlobalConversation. Ganha: concorda com as duas formas do capítulo 12 e com o metamodelo. Perde: trata a primeira frase como erro de redação.
  - B. Só GlobalConversation. Ganha: segue a primeira frase. Perde: a forma com o quadrado e o sinal de mais, que tem um MUST, nunca apareceria.
- **Escolhida:** A (recomendada).
- **Por quê:** É a recomendação da lista, e a conferência a confirmou. A Table 12.34 (página 440 do PDF) traz os dois casos, cada um com a sua forma.
- **Fonte:** L6703 `A Call Conversation identifies a place in the Conversation (Collaboration) where a global Conversation or a`; L6707 `If the Call Conversation calls a Collaboration, then the shape will be the same as a Sub-Conversation, but`; L6731 `The element to be called, which MAY be either a Collaboration or a`; L19066 `calledCollaborationRef is a`; `META/bpmn.json:1345` `"name": "calledCollaborationRef",`.

#### D03. 05:05-012, 031, 032 e 036: dois participantes, e os dois elos no mesmo Pool

- **Questão:** A Table 9.10 e a Figura 9.22 exigem dois ou mais participantes. A Figura 9.18 (página 156 do PDF) desenha a conversa Arrival/Pickup Confirmation com os dois elos no mesmo Pool, o do Carrier, que é multi-instância. O XSD aceita nenhum.
- **Opções:**
  - A. Dois ou mais na publicação, e o participante multi-instância com dois elos conta como dois. O rascunho aceita qualquer quantidade. Ganha: segue a tabela e aceita a figura do próprio texto, em que as instâncias do Carrier conversam entre si. Perde: a regra tem uma exceção.
  - B. Dois participantes diferentes, sempre. Ganha: regra curta. Perde: recusa um desenho que a especificação traz.
  - C. Sem mínimo, como no XSD. Ganha: importa tudo. Perde: publica uma conversa com um participante só, que não troca nada com ninguém.
- **Escolhida:** A (recomendada).
- **Por quê:** Um participante multi-instância representa vários parceiros, e a conversa é entre eles. O rascunho precisa aceitar o nó recém-criado, que ainda não tem elo.
- **Fonte:** L6647 `from the list provided by the ConversationNode`; L6660 `Flows grouped together based on a concept and/or a CorrelationKey. A Conversation will involve two or more`; L7153 `<xsd:element name="participantRef" type="xsd:QName" minOccurs="0" maxOc-`; L6520 `examples, Retailer and Supplier are involved in a Delivery Negotiations Conversation, and Consignee converses with`; PDF, página 156 (126 impressa), Figure 9.18; página 159 (129 impressa), Figure 9.22.

#### D04. 05:05-013 e 05:05-014: um ou muitos, e o mínimo zero

- **Questão:** Nas conversações, multiplicidade quer dizer um ou mais, e não zero ou mais. O padrão de `minimum` na Table 9.5 é zero. O texto também fala da associação do participante à conversação, mas o marcador é do Pool, e o mesmo Pool pode estar em várias conversas.
- **Opções:**
  - A. Dentro de uma conversa, a falta de `minimum` vale um, e o zero escrito é recusado na publicação (`conversation-participant-zero`). A conversa não tem número próprio: ela lê do participante se é com um ou com muitos, e a execução mostra quantos entraram em cada conversa. Ganha: as duas regras valem, cada uma no seu lugar, e nada é reinterpretado em silêncio. Perde: quem quer um participante opcional o deixa fora da conversa.
  - B. Ler o zero como um, sem avisar. Ganha: nada a corrigir. Perde: o valor que a pessoa escreveu deixa de valer sem ninguém dizer.
  - C. Um número próprio no elo. Ganha: o mesmo Pool pode ser um numa conversa e muitos em outra. Perde: atributo que o metamodelo não tem, e a nota do texto diz que a associação só indica um ou muitos.
- **Escolhida:** A (recomendada).
- **Por quê:** A nota do texto é sobre a leitura dentro do diagrama de conversação, e o padrão da tabela vale para a colaboração. O mínimo e o máximo do participante, e o incidente fora da faixa, são da fatia 16.10.
- **Fonte:** L6526 `The association of Participants to a Conversation are constrained to indicate whether one or many of`; L6529 `Note, multiplicity in constraints of Conversation`; L6530 `diagrams means one or more (not zero or more).`; L6147 `minimum: integer = 0                The minimum attribute defines minimum number of Participants that`.

#### D05. 05:05-034 e 04:04-014: de quem é a chave do nó, e quantas são

- **Questão:** A Table 9.10 e o metamodelo dão ao nó uma lista de chaves, contida nele. O XSD dá uma referência só, `correlationKeyRef`. A D26 da parte 1 guarda as chaves nas definições do processo e deixa para esta parte ligá-las às conversas.
- **Opções:**
  - A. O nó aponta as chaves declaradas, por id, em `correlationKeyRefs`, de zero a muitas. Ganha: uma declaração só, com as propriedades e as extrações dela, serve a vários nós e ao processo; e é o que a D26 da parte 1 combinou. Perde: a forma no JSON não é a contenção do metamodelo.
  - B. O nó contém as próprias chaves. Ganha: igual à tabela. Perde: a mesma chave seria declarada em dois lugares, e a tela de Correlação teria de juntar os dois.
  - C. Uma chave por nó, como no XSD. Ganha: simples. Perde: contraria a lista da tabela e do metamodelo.
- **Escolhida:** A (recomendada).
- **Por quê:** A chave é a mesma informação de negócio, como o número do pedido, em todos os nós que a usam. As chaves da colaboração seguem a mesma forma, a da F9 da parte 1. Na exportação (parte 20), a chave usada por um nó só vai dentro dele, e a usada por vários vai na colaboração com o vínculo em extensão.
- **Fonte:** L6653 `This is a list of the ConversationNode`; L7157 `<xsd:attribute name="correlationKeyRef" type="xsd:QName"/>`; L5805 `This association specifies CorrelationKeys used to associate Messages`; `P13/01-mensagens-sinais-erros.md:332` `a parte 16 desenha os pools e a 17 liga as chaves às conversas.`; `META/bpmn.json:1402` `"name": "correlationKeys",`.

#### D06. 04:04-013, 05:05-075 e 05:05-076: quantas associações, e quantas pontas

- **Questão:** A Table 9.1 e o XSD dão zero ou mais associações por colaboração; a Figura 9.31 e o metamodelo dão uma. A Table 9.14 dá uma ponta de dentro, opcional, e várias de fora; o XSD e a figura dão exatamente uma de cada lado.
- **Opções:**
  - A. A leitura das tabelas: várias associações, cada uma com `innerConversationNodeRef` opcional e `outerConversationNodeRefs` em lista. A associação sem uma das pontas fica no rascunho e gera aviso na publicação (`conversation-association-empty`). Ganha: aceita tudo o que as outras formas aceitam. Perde: na exportação, uma associação com várias pontas de fora vira várias no XML.
  - B. Uma de cada lado, como no XSD. Ganha: igual ao arquivo de intercâmbio. Perde: contraria a tabela, que é o texto do requisito.
- **Escolhida:** A (recomendada).
- **Por quê:** Os dois requisitos copiam a tabela. A importação só traz a forma estreita, que cabe na larga.
- **Fonte:** L5809 `ConversationAssociation [0..*]      referenced Collaboration to the Conversations of another Collaboration.`; L6919 `ConversationNode [0..1]                    element (e.g., a Choreography to be used in a Collaboration) that will`; L6923 `ConversationNode [0..*]                    (e.g., a Collaboration references a Choreography) that will be mapped`; L7104 `<xsd:attribute name="innerConversationNodeRef" type="xsd:QName" use="required"/>`; PDF, página 166 (136 impressa), Figure 9.31; `META/bpmn.json:2024` `"name": "conversationAssociations",`.

#### D07. 05:05-061, 065 e 066: quem pode ser ponta do elo

- **Questão:** A Figura 9.29 (página 164 do PDF) só dá Task e Event como pontas dentro do Pool. O texto fala em Activities e Events, e a Figura 9.28 (página 163) liga uma conversa a uma atividade de chamada.
- **Opções:**
  - A. Qualquer atividade e qualquer evento, além do participante e do próprio nó de conversação. Ganha: segue o texto e o exemplo, e é o mesmo tipo de ponta do fluxo de mensagem. Perde: mais largo do que a figura do metamodelo.
  - B. Só tarefa e evento, como na Figura 9.29. Ganha: literal. Perde: recusa o exemplo da Figura 9.28 e tira o sentido do 05:05-062, que fala da atividade com níveis de dentro.
- **Escolhida:** A (recomendada).
- **Por quê:** A ponta usa a interface `InteractionNode` da D16 da parte 16, que ganha um terceiro caso, o nó de conversação. A forma da ponta dentro do Pool continua a mesma: o participante e o endereço do elemento.
- **Fonte:** L6780 `Processes can appear in the Participants (Pools) of Conversation diagrams, as shown in Figure 9.28. The invoicing`; L6782 `two Conversations do not have their links`; L6345 `Flows. The InteractionNode element is also used to provide a single element for source and target of`; `P16:314` `A ponta guarda dois campos: o participante e, quando o fluxo entra no Pool, o endereço do elemento no processo dele`; PDF, páginas 163 e 164 (133 e 134 impressas), Figures 9.28 e 9.29.

#### D08. 05:05-028, 031 e 059: a lista de participantes e os elos, qual manda

- **Questão:** O texto diz que a referência ao participante é vista por um elo. Guardar a lista e os elos permite que um contradiga o outro. E os dois não são um para um: na Figura 9.28 uma conversa tem três elos para o mesmo Pool.
- **Opções:**
  - A. Guardar os dois, como o metamodelo. O editor muda a lista e os elos no mesmo comando: ligar um Pool inclui o participante, e tirar o último elo dele o retira. A publicação recusa a divergência (`conversation-link-mismatch`), dizendo o participante sem elo ou o elo de quem não participa. Ganha: o XML entra e sai sem perda, e a execução lê a lista. Perde: um dado repetido, que a regra mantém igual.
  - B. Guardar só os elos e deduzir a lista. Ganha: um dado só. Perde: o XML com a lista e sem elos, que o XSD aceita, perderia os participantes.
  - C. Guardar só a lista e desenhar os elos sozinhos. Ganha: nada a ligar. Perde: não há como levar o elo a uma etapa, dar nome a ele nem ter dois para o mesmo Pool.
- **Escolhida:** A (recomendada).
- **Por quê:** É a mesma saída da D16 da parte 15 para as raias: a ferramenta mantém os dois, e a publicação recusa a diferença.
- **Fonte:** L6647 `pant [2..*]                    from the list provided by the ConversationNode`; L6648 `reference is visualized through a Conversation Link (see page 132).`; L6631 `ConversationNodes are linked to and from Participants using Conversation Links (see page 132).`; `P13/15-processo-raias-instancias.md:276` `o editor calcula e mantém flowNodeRefs, e a publicação recusa divergência`.

#### D09. 05:05-041 e 05:05-045: o que a Sub-Conversation compartilha, e em que nível fica cada fluxo

- **Questão:** Um trecho diz que a Sub-Conversation compartilha os participantes da conversação de cima; a Table 9.10 diz que o nó escolhe os dele na lista de cima. E falta dizer se os fluxos de dentro aparecem também na lista do nó de fora.
- **Opções:**
  - A. O nó de dentro escolhe entre os participantes do nó de cima, e nasce com todos. Cada fluxo fica na lista de um nível só, o mais de dentro; o conjunto do nó de fora é a soma dele com os de dentro. Ganha: cabe nos dois trechos, e a chave de cada fluxo sai do caminho dele. Perde: mover um fluxo para dentro o tira da lista de fora.
  - B. O nó de dentro usa todos os de cima, sem escolha. Ganha: literal no primeiro trecho. Perde: contraria a tabela, e uma conversa entre três não poderia ter dentro uma parte entre dois.
  - C. O fluxo aparece em todos os níveis. Ganha: a lista de cada nó já está pronta. Perde: a mesma informação em várias listas, que podem divergir.
- **Escolhida:** A (recomendada).
- **Por quê:** O exemplo do texto fala nos fluxos que ficam no nível de cima e nos do nível de dentro como conjuntos separados. A regra recusa o participante que o de cima não tem (`conversation-participant-outside-parent`) e o fluxo repetido na mesma árvore (`conversation-flow-repeated`).
- **Fonte:** L6677 `Conversations. The Sub-Conversation shares the Participants of its parent Conversation.`; L6647 `pant [2..*]                    from the list provided by the ConversationNode`; L6599 `a hierarchical structure of Conversations can be seen with one set of Message Flows`; L6602 `The remaining Message Flows (keyed on Order Id) are at the parent level. The child`.

#### D10. 05:05-057: associações e artefatos numa GlobalConversation

- **Questão:** O texto diz que ela não exige associações nem artefatos, e que é um conjunto de participantes, fluxos e chaves. Não diz que os outros membros são proibidos, e o XSD os aceita.
- **Opções:**
  - A. A tela oferece só Pools, fluxos, chaves e Anotação. O documento que traz associação é lido e guardado, e a publicação avisa que ela não tem efeito (`global-conversation-unused-member`). Ganha: nada importado se perde, e ninguém cria o que não funciona. Perde: um aviso a mais.
  - B. Recusar. Ganha: o modelo fica limpo. Perde: contraria um XML válido por uma frase que só dispensa.
  - C. Ignorar em silêncio. Ganha: nada a escrever. Perde: a pessoa não sabe que o que gravou não vale.
- **Escolhida:** A (recomendada).
- **Por quê:** A anotação é útil em qualquer diagrama e não muda a execução. As associações ligam um diagrama a outro de dentro, e a GlobalConversation não tem outro dentro.
- **Fonte:** L6753 `Since a GlobalConversation does not have any Flow Elements, it does not require`; L6755 `It is basically a set of Participants, Message Flows, and CorrelationKeys intended for reuse. Also, the`; L7171 `<xsd:extension base="tCollaboration"/>`.

#### D11. 05:05-062: o elo até uma atividade que não troca mensagem

- **Questão:** O elo até uma atividade que não é de envio nem de recebimento indica que ela troca mensagens da conversa em algum nível de dentro. O texto não diz o que acontece quando nenhum nível troca.
- **Opções:**
  - A. Aviso na publicação (`conversation-link-without-exchange`). A conferência desce por todos os níveis, inclusive na versão publicada do processo chamado, e vale também para a tarefa humana que é ponta de um fluxo (D06 da parte 16). Na tela, o elo mostra a etapa de dentro que faz a troca. Ganha: a promessa do elo é conferida sem travar o desenho de cima para baixo. Perde: publica com a promessa por cumprir, à vista.
  - B. Erro. Ganha: nenhuma promessa vazia. Perde: impede publicar o desenho feito de cima para baixo, que é o uso que o texto descreve, e o verbo do texto é indicar.
  - C. Nada. Ganha: nenhuma regra. Perde: o requisito fica sem efeito.
- **Escolhida:** A (recomendada).
- **Por quê:** A frase do texto não tem MUST. O aviso diz a etapa, a conversa e os níveis conferidos, para a pessoa saber o que falta desenhar.
- **Fonte:** L6782 `Conversation Links into Activities that are not Send or`; L6783 `Receive Tasks indicate that the Activity will send or receive Messages of the Conversation at some level of`; L6469 `Since Collaboration provides a top-down, design-time modeling perspective for Message exchanges and their`; `P16:193` `O fluxo tem efeito em qualquer atividade.`.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D12. Onde mora a conversa, e de quem é o diagrama de conversação (P17-A)

- **Questão:** O texto chama o diagrama de conversação de uso particular da colaboração e, logo depois, de visão de todas as conversas de um domínio. A colaboração definicional de um processo também leva conversações.
- **Opções:**
  - A. O diagrama é uma vista da mesma colaboração, nas duas casas da D10 da parte 16. No processo, as conversas ficam na colaboração definicional dele. O domínio, com muitos Pools, é uma colaboração do espaço. Os membros são os mesmos nas duas. Ganha: nenhum recurso novo, e o que se edita numa vista aparece na outra. Perde: uma visão de todas as conversas do espaço, tirada de várias colaborações, não existe sozinha: quem a quer a desenha.
  - B. Um recurso próprio para o diagrama de conversação. Ganha: o domínio tem uma casa dele. Perde: os mesmos participantes e fluxos em dois documentos, contra a frase que mantém todos os recursos da colaboração.
  - C. Montar o domínio sozinho, juntando todas as colaborações publicadas. Ganha: nada a desenhar. Perde: o texto fala em modelar de cima para baixo, antes de existirem os processos, e casar participantes de colaborações diferentes pede as associações que ninguém declarou.
- **Escolhida:** A (recomendada).
- **Por quê:** No intercâmbio, o plano do diagrama de conversação aponta uma Collaboration, e não outro elemento. A Figura 12.14 mostra fluxo de mensagem e nó de conversação no mesmo desenho.
- **Fonte:** L6403 `The Conversation diagram is particular usage of and an informal description of a Collaboration diagram. In general,`; L6404 `it is a simplified version of Collaboration, but Conversation diagrams do maintain all the features of a`; L6470 `Conversations, an abstracted view of the all Conversations pertaining to a domain being modeled is available`; L7415 `Additionally, the definitional Collaboration can be used to include Con-`; L19612 `<bpmndi:BPMNPlane bpmnElement="Collaboration_Conversation">`; `P16:241` `A. Um modelo, duas casas.`; PDF, página 450 (420 impressa), Figure 12.14.

#### D13. A GlobalConversation: recurso próprio ou tipo da colaboração do espaço

- **Questão:** Ela é uma definição reutilizável, chamada de dentro de qualquer colaboração, e por isso não pode morar no documento de um processo.
- **Opções:**
  - A. Um tipo da colaboração do espaço: `type` com `collaboration` ou `global-conversation`, no mesmo agregado, com as mesmas rotas, versões e permissões, e filtro por tipo na lista. As regras de conteúdo dela recusam nó de conversação, processo dentro do Pool e referência a coreografia. Ganha: é o que o metamodelo diz, um subtipo sem atributo próprio, e a parte 18 usa o mesmo campo para os tipos dela. Perde: a tela precisa dizer com qual tipo se está trabalhando.
  - B. Agregado, rotas e tela próprios. Ganha: cada tela oferece só o que vale. Perde: repete rascunho, revisão, versão, comparação e arquivamento para um subtipo sem atributo novo.
- **Escolhida:** A (recomendada).
- **Por quê:** A fatia 16.6 já cria tudo o que ela precisa. O tipo é escolhido na criação e não muda depois, porque quem a chama desenha a forma por ele.
- **Fonte:** L6744 `A GlobalConversation is a reusable, atomic Conversation definition that can be called from within any`; L6748 `but does not have any additional attributes or model associations.`; L6750 `A GlobalConversation is a restricted type of Collaboration, it is an`; L6751 `A GlobalConversation MUST NOT contain any ConversationNodes.`; `META/bpmn.json:1409` `"name": "GlobalConversation",`; `P16:1079` `### 16.6. Colaboração do espaço: rascunho e diagrama com vários Pools`.

#### D14. A conversa em execução: quem guarda, quando nasce, quem entra e quando acaba (P17-B)

- **Questão:** A parte 16 cria a instância de colaboração (D14 dela), e a F4 da parte 3 cria uma classe `Conversation`, que reserva uma execução por processo e valor de chave. Falta o registro que junta as execuções de vários processos numa conversa.
- **Opções:**
  - A. Uma conversa só, do `run`, dentro da instância de colaboração. É a mesma classe da parte 3, ampliada. Nasce na primeira mensagem que passa por um fluxo do nó, na transação do envio ou da entrega, com um id tirado do id da mensagem, para a repetição dar no mesmo registro. Guarda o nó, a conversa mãe, os valores das chaves e um membro por participante. A reserva da parte 3 passa a ser a linha do membro: uma execução ativa por processo em cada conversa. Encerra quando nenhuma execução participa mais dela (a execução sai quando encerra, ou quando acaba o escopo em que a conversa está), quando a mãe encerra ou quando se junta a outra (D18). Ganha: um registro para as três necessidades, sem coordenador. Perde: as duas partes precisam da mesma forma de chave na tabela.
  - B. Nenhum registro: a tela agrupa as mensagens pelo nó e pela chave na hora de ler. Ganha: nada a gravar. Perde: a junção não teria o que encerrar, e a reserva da parte 3 ficaria solta.
  - C. Um workflow por conversa. Ganha: ciclo de vida pronto. Perde: cria um coordenador, contra a D11 da parte 16 e contra o texto, que manda executar as trocas por processos de orquestração.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto usa a palavra instância para a conversa e para o Início, e as duas são identificadas pela mesma informação. O fim por encerramento das execuções é o critério da D14 da parte 16 e da D13 da parte 3. Quem entrar primeiro na `main`, a F4 da parte 3 ou a 17.7, cria a classe com a forma da seção 4.6.
- **Fonte:** L4619 `then the derived value will be associated with the Conversation instance.`; L4516 `Conversation between two particular Process instances. BPMN allows using existing Message data for correlation`; L6467 `through an orchestration Process.`; `P16:289` ``A. O `run` guarda a instância.``; `P13/03-inicio-por-evento.md:215` `a primeira ocorrência reserva, com escrita condicional, o par processo e valor da chave para a execução`; `P13/03-inicio-por-evento.md:659` `RC/domain/model/Conversation.java (novo)`; `RC/domain/model/ProcessRun.java:96` `Revision revision, Optional<ParentRun> parent, CausalChain chain,`.

#### D15. Conversa sem chave de correlação (P17-C)

- **Questão:** A Conversation agrupa por conceito, por chave ou pelos dois, e a correlação é opcional. Sem chave, a mensagem não diz de que conversa é.
- **Opções:**
  - A. Ela também tem registro, um por instância de colaboração: quem a identifica é a instância. A entrega segue a D20 da parte 1, que só entrega sem chave quando há uma espera só. Ganha: toda conversa desenhada aparece na execução. Perde: dois assuntos na mesma instância ficam na mesma conversa.
  - B. Ela só agrupa no desenho. Ganha: nenhuma ambiguidade. Perde: o agrupamento por conceito, que o texto põe ao lado da chave, ficaria sem efeito.
  - C. Exigir chave para publicar. Ganha: uma regra só. Perde: contraria o texto, que diz que a conversa pode ter uma correlação.
- **Escolhida:** A (recomendada).
- **Por quê:** A instância de colaboração já existe a partir da 16.8, com id próprio, e a mensagem o leva. O aviso `conversation-without-key` aparece quando a falta da chave faz diferença: um fluxo da conversa chega a um Início, que pode criar várias execuções, ou o participante é multi-instância.
- **Fonte:** L6416 `A Conversation is a logical grouping of Message exchanges (Message Flows) that can share a Correlation. A`; L6660 `Flows grouped together based on a concept and/or a CorrelationKey. A Conversation will involve two or more`; `P13/01-mensagens-sinais-erros.md:274` `D20. A Message de uma SendTask precisa de chave para chegar a uma ReceiveTask?`.

#### D16. Como as chaves de vários níveis se combinam ao casar a mensagem (05:05-019 e 05:05-034)

- **Questão:** As chaves de um fluxo são as da colaboração, as de cada nó que o contém e as de quem chama. O capítulo 8 diz que a mensagem precisa levar o valor de ao menos uma das chaves da conversa. O capítulo 9 diz que o fluxo do nível de dentro casa pela chave dele e também pela de cima.
- **Opções:**
  - A. Dentro de um nível, basta uma chave; entre níveis, valem todas. Uma chave já preenchida que a mensagem traz tem de ser igual, em qualquer nível, e a que ainda não tem valor é preenchida. O nível sem chave não pede nada. Ganha: cumpre os dois capítulos. Perde: a regra tem duas metades, e a tela precisa mostrar as chaves por nível.
  - B. Basta uma chave, de qualquer nível. Ganha: regra curta. Perde: a resposta de uma variação do pedido chegaria a outra variação do mesmo pedido.
  - C. Todas as chaves, sempre. Ganha: sem dúvida. Perde: contraria a frase que pede ao menos uma.
- **Escolhida:** A (recomendada).
- **Por quê:** É a leitura em que o exemplo das variações do pedido funciona: o número do pedido é igual nas duas, e o da variação as separa. O casamento é uma função pura, usada pela entrega, pela simulação e pela suíte.
- **Fonte:** L4534 `Conversation needs to carry the value of at least one of these CorrelationKey instances within its payload. A`; L4541 `CorrelationKey value in the Message and Conversation MUST match. If the follow-up Message derives`; L6582 `Conversation will be correlated by the CorrelationKey of both the lower-level Conversation (Variation Id) and`; L6583 `the higher-level Sub-Conversations (Order Id).`; L4566 `the Message Flow, such as Collaborations, Choreographies, and Conversation Nodes, and Choreography`.

#### D17. Quantas conversas do mesmo nó cabem numa execução

- **Questão:** Um pedido pode ter duas variações abertas ao mesmo tempo, cada uma com a própria conversa. A F5 da parte 1 guarda os valores das chaves por execução, e então a segunda variação esbarraria no valor da primeira.
- **Opções:**
  - A. Uma por instância de escopo. A conversa pertence ao escopo em que a primeira mensagem dela passou: o processo, ou uma passagem do subprocesso. Os valores das chaves ficam com ela, e não com a execução. A conversa do escopo de fora vale para os de dentro. Ganha: é o que o texto lista no escopo, e as duas variações correm em duas passagens do mesmo subprocesso. Perde: depende do endereço com número da 6.3 ou da 10.6 para haver duas passagens.
  - B. Uma por execução. Ganha: nada muda na F5. Perde: o exemplo do texto não roda.
  - C. Uma por valor de chave, sem escopo. Ganha: dispensa o endereço. Perde: a etapa que envia a primeira mensagem não teria como dizer qual das conversas abertas continua.
- **Escolhida:** A (recomendada).
- **Por quê:** O escopo já diz que dados a etapa vê, e a conversa segue a mesma regra. Sem duas passagens, o comportamento é o de uma por execução, e por isso a 17.7 não espera a 6.3; a 17.8, que prova as duas variações, espera.
- **Fonte:** L13000 `A scope describes the context in which execution of an Activity happens. This consists of the set of:`; L13006 `Conversations going on in that scope`; `P13/06-fluxos-de-sequencia.md:237` `uma instância separada por ficha`; `P13/10-lacos-e-multi-instancia.md:322` `escopo próprio e endereço de cada instância de subprocesso`; `PG/RunRefs.java:21` `static String of(String scope, String id) {`.

#### D18. Sobreposição, divisão, junção e refatoração: o que se deduz e o que se declara (P17-J)

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O texto descreve os quatro como relação entre conversas, sem elemento, atributo nem marca no desenho. A sobreposição cabe no metamodelo, porque um fluxo pode estar em vários nós. As outras três dizem o que acontece no tempo, e o diagrama de conversação não traz a ordem das trocas.
- **Opções:**
  - A. Deduzir três e declarar uma. A sobreposição é o fluxo em comum. A divisão é a mensagem de um fluxo em comum que abre a outra conversa: a nova guarda de qual nasceu. A junção é declarada no nó que fica, em `joinedConversationRefs`, porque só ela encerra as originais, e isso não se deduz do desenho. A refatoração é a divisão seguida de junção. Ganha: só um atributo fora da norma, e as quatro têm efeito na execução. Perde: quem modela precisa declarar a junção.
  - B. Deduzir as quatro. Ganha: nenhum atributo. Perde: divisão e junção têm o mesmo desenho, um fluxo em comum, e a plataforma encerraria uma conversa que deveria seguir aberta.
  - C. Declarar as quatro. Ganha: tudo explícito. Perde: a pessoa repetiria o que o fluxo em comum já diz, com risco de os dois discordarem.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto chama divisão e junção de tipos especiais de sobreposição, e só na junção fala em encerrar. O atributo é extensão da plataforma, e por isso o mantenedor confirma. A publicação recusa a junção sem fluxo em comum (`conversation-join-without-flow`), e a tela classifica cada relação.
- **Fonte:** L6607 `A common dependency between Conversations is overlap. Overlap occurs when two or more Conversations have`; L6613 `Splits and joins are special types of overlap scenarios. A Conversation split arises when, as part of a Conversation, a`; L6614 `message is exchanged between two or more Participants that at the same time spawns a new, distinct Conversation`; L6617 `A Conversation join occurs when several Conversations are merged into one`; L6619 `The generalization of a split and join is a Conversation refactor where Conversations are split into`; PDF, página 159 (129 impressa), Figure 9.22.

#### D19. A mensagem que chega a uma conversa já juntada a outra (05:05-025)

- **Questão:** Depois da junção, não há mais trocas nas conversas originais. A mensagem atrasada pode chegar assim mesmo.
- **Opções:**
  - A. Recusar com o resultado `conversation_finalized`, guardar a recusa na instância, com a conversa que ficou, e escrever a linha no log. Quem enviou segue, porque o envio já concluiu. Ganha: segue o texto, e a pessoa vê o que chegou tarde e para onde a conversa foi. Perde: quem é de fora só sabe pela tela.
  - B. Entregar à conversa que ficou. Ganha: nada se perde. Perde: a mensagem pode não ter a chave dela, e o texto diz que as trocas das originais acabaram.
  - C. Devolver erro a quem enviou. Ganha: quem enviou sabe. Perde: contraria a D22 da parte 1, em que o envio conclui ao enviar.
- **Escolhida:** A (recomendada).
- **Por quê:** É o mesmo mecanismo da recusa na colaboração fechada (D18 da parte 16), com motivo próprio.
- **Fonte:** L6618 `Conversation and no further Message exchanges occur in the original Conversations, i.e., these Conversations`; `P16:334` `fica registrada na instância e no log, e quem enviou segue, porque o envio já concluiu.`; `P13/01-mensagens-sinais-erros.md:293` `D22. SendTask e evento intermediário de lançamento de mensagem`.

#### D20. O alvo da Call Conversation: versão, ciclo, profundidade e falta de alvo (P17-I)

- **Questão:** A tabela dá o alvo como opcional e não fala em versão. A chamada de processo da plataforma fixa a versão e tem um teto de cinco níveis; aqui o texto pede um número arbitrário.
- **Opções:**
  - A. O alvo é uma versão publicada, com número fixo, e a tela avisa quando existe outra mais nova. Sem teto de níveis e sem busca de ciclo: uma versão só cita versões que já existiam, então a cadeia sempre acaba. Sem alvo, o rascunho grava, o nó aparece com linha grossa e marca de problema, e a publicação recusa (`called-collaboration-missing`). Ganha: atende o número arbitrário de níveis, e a versão publicada se basta. Perde: atualizar a definição chamada pede publicar quem a chama.
  - B. A última versão publicada, sempre. Ganha: nada a trocar. Perde: a chave ou o participante muda sem ninguém publicar quem chama, e volta a ser possível um ciclo.
  - C. A mesma regra do processo, com teto de cinco. Ganha: regra que já existe. Perde: o teto de lá limita execuções dentro de execuções; aqui nada é executado por nível.
- **Escolhida:** A (recomendada).
- **Por quê:** É a D12 da parte 16 para o Pool, e a forma que a plataforma usa na chamada de processo. O `process` resolve a cadeia uma vez, ao publicar, e guarda o resultado com a versão, para a execução não ler nível por nível.
- **Fonte:** L6732 `Collaboratioin [0..1]                       GlobalConversation. The called element MUST NOT be a`; L6604 `Nesting can go`; L6605 `to an arbitrary number of levels.`; `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`; `PG/SubprocessCalls.java:16` `public static final int MAX_DEPTH = 5;`; `P16:267` `O Pool cita uma versão já publicada, com o número fixo`.

#### D21. 04:04-109 e 05:05-053: como os fluxos da definição chamada valem em quem chama

- **Questão:** A Call Conversation não tem lista de fluxos. O texto diz que os fluxos da conversa referenciada podem servir de requisito parcial da colaboração e precisam ser mapeados para os dela. Falta dizer quem executa a troca e o que acontece com o fluxo sem par.
- **Opções:**
  - A. Quem executa é o fluxo de fora, ligado às etapas dos processos; a MessageFlowAssociation diz de qual fluxo de dentro ele é, e por ela ele ganha as chaves da definição chamada, somadas às do nó que chama. Sem associação, a plataforma deduz o par quando há um fluxo só, entre os participantes casados, no mesmo sentido e com o mesmo nome de mensagem. O fluxo de dentro sem par gera aviso (`called-flow-not-covered`). Ganha: o requisito parcial é conferido, e as chaves reutilizadas têm efeito. Perde: quem chama desenha os próprios fluxos.
  - B. Trazer os fluxos de dentro como fluxos novos em quem chama. Ganha: nada a desenhar de novo. Perde: um fluxo sem etapa de origem nem de destino não é executado por ninguém.
  - C. Recusar o fluxo sem par. Ganha: o contrato inteiro é cumprido. Perde: o texto fala em requisito parcial, e não em obrigação.
- **Escolhida:** A (recomendada).
- **Por quê:** A troca só existe quando uma etapa envia e outra recebe. As associações usam a lista e o `ownerRef` da D24 da parte 16, com o nó que chama como dono; na exportação, as de participantes vão dentro do nó, como na Table 9.12.
- **Fonte:** L6364 `A Collaboration references a Conversation that contains Message Flows. The Message Flows of the`; L6365 `Conversation can serve as a partial requirement for the Collaboration. Thus, the Message Flows of the`; L6740 `Note - The ConversationNode attribute messageFlowRef`; L4570 `purposes of correlation. The CorrelationKeys specified in the caller apply to Message Flow in a called`; `P16:401` ``As associações ficam na colaboração, com `ownerRef` opcional apontando o elemento dono (a chamada).``.

#### D22. Expandir no lugar e abrir a conversa (P17-K)

- **Questão:** Nas Figuras 9.17, 9.20 e 9.21 o conteúdo toma o lugar do hexágono, entre os mesmos Pools. O painel abre o subprocesso num canvas à parte. A Table 12.34 não dá atributo de expandido para o nó de conversação.
- **Opções:**
  - A. As duas coisas, com a mesma função de desenho. Expandir troca o hexágono pelos fluxos e nós de dentro, no mesmo diagrama. Abrir mostra só os Pools daquela conversa e o conteúdo dela, com a trilha de volta, como na Figura 9.20. O estado e as posições ficam em `diagram`, fora do modelo e do hash. A vista Conversas recolhe todas; a vista Fluxos expande todas. Ganha: o diagrama pequeno se lê inteiro, e o de um domínio não se perde. Perde: a tela guarda duas posições por nó, a dele e a do conteúdo.
  - B. Só expandir no lugar. Ganha: um caminho. Perde: com muitos níveis e muitos Pools, o desenho fica ilegível.
  - C. Só abrir à parte, como o subprocesso. Ganha: o caminho que já existe. Perde: a Figura 9.17 mostra o conteúdo no lugar do nó.
- **Escolhida:** A (recomendada).
- **Por quê:** As duas vistas são a mesma colaboração: o fluxo que não está em conversa nenhuma aparece nas duas, e por isso a Figura 12.14 mistura os dois. Na exportação, o que está expandido vira o que aparece no plano do diagrama.
- **Fonte:** L6436 `Figure 9.17 shows a variation of the example above where the Conversation node has been expanded into its`; L6539 `This expands the Conversation with the`; L6675 `Sub-Conversation is a graphical object within a Collaboration, but it also can be`; L19055 `Sub-Conversation                                                     SubConversation                         None`; `FE/process-canvas.tsx:164` `{editor.path.length === 0 ? (`; PDF, páginas 155, 157 e 158, Figures 9.17, 9.20 e 9.21.

#### D23. Como o hexágono e o elo duplo são desenhados

- **Questão:** O hexágono tem linha fina ou grossa por um MUST, e o elo tem duas linhas finas. O painel recorta o losango por CSS, sem contorno, e desenha cada ligação com um traço.
- **Opções:**
  - A. O nó é um tipo próprio do React Flow, montado a partir da colaboração como o Pool da 16.3, com o contorno em SVG, o rótulo fora da forma e a chave entre parênteses embaixo do nome. O elo é uma ligação de tipo próprio: o mesmo caminho pintado duas vezes, um traço na cor da linha e outro mais fino, por cima, na cor do fundo. Ganha: as duas linhas seguem qualquer curva e a borda do Pool, e o visor e a impressão usam o mesmo componente. Perde: o miolo cobre o que passa embaixo do elo.
  - B. Recorte por CSS e dois caminhos paralelos calculados. Ganha: o fundo aparece entre as linhas. Perde: o recorte corta a borda, que é a regra do elemento, e os caminhos paralelos se cruzam nos cantos.
  - C. Pôr a conversação no catálogo de nós. Ganha: um lugar só. Perde: o tipo que o serviço não conhece vira Etapa, e o motor andaria por ela.
- **Escolhida:** A (recomendada).
- **Por quê:** O painel já desenha polígonos em SVG para os sinais dos eventos. Problema, seleção e troca já feita aparecem na espessura, na cor e numa etiqueta, e nunca no estilo da linha, como a D27 da parte 16 faz com o fluxo de mensagem.
- **Fonte:** L6662 `A Conversation is a hexagon that MUST be drawn with a single thin line (see Figure 9.23).`; L6761 `Conversation Links MUST be drawn with double thin lines.`; `SCSS/_process-notation.scss:72` `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);`; `FE/block-symbol.tsx:50` `function Polygon({ points, filled }: Readonly<ShapeParams>) {`; `FE/edges/sequence-flow-marks.tsx:51` `<BaseEdge`; `PG/NodeKind.java:62` `return fromValue(value).orElse(TASK);`; `P16:414` `A. O Pool é um nó do React Flow, de um tipo próprio, atrás dos blocos`.

#### D24. 04:04-115: a raia que representa uma conversa (P17-L)

- **Questão:** A D16 da parte 15 diz que a raia com elemento de partição contém os nós que referenciam o elemento, e o editor calcula quais são. O texto, aqui, fala dos elementos da raia que trocam mensagens: os outros também podem estar nela.
- **Opções:**
  - A. Para a Conversation, a regra é ao contrário. A pessoa põe na raia o que quiser, e a publicação recusa a etapa da raia que troca mensagem por um fluxo de outra conversa, ou sem conversa (`lane-conversation-mismatch`). A conferência desce pelo subprocesso e pela versão chamada. No editor, o fluxo novo de uma etapa da raia já nasce na conversa dela. Na execução, a filha chamada de dentro da raia recebe a conversa e a usa para as mensagens dela que não têm fluxo. Ganha: segue o MUST inteiro, com as etapas aninhadas e as chamadas. Perde: a parte 15 passa a ter um tipo de elemento com regra própria.
  - B. A regra da D16, sem mudança. Ganha: uma regra só. Perde: a etapa que não troca mensagem não poderia estar na raia, o que o texto não pede.
  - C. Só aviso. Ganha: publica sempre. Perde: o texto usa MUST.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto restringe o que as etapas da raia fazem, e não quais etapas estão nela. A lista de tipos da D16 da parte 15 já prevê que cada um entre quando a parte dele existir.
- **Fonte:** L6966 `When a Lane (in a Process) represents a Conversation, the Flow Elements in the Lane (or elements nested or called`; L6967 `in them) that send or receive Messages MUST do so as part of the Conversation represented by the Lane.`; `P13/15-processo-raias-instancias.md:276` `Cada tipo entra quando a parte dele existir`; `PG/Lane.java:9` `public record Lane(String id, String name) {`.

#### D25. 10:10-317: quando dois Inícios são da mesma conversa

- **Questão:** A D13 da parte 3 diz que são da mesma conversa os Inícios cujas mensagens usam a mesma chave, sem elemento modelado. Agora o elemento existe, e pode dizer outra coisa.
- **Opções:**
  - A. O nó decide, quando há nó: são da mesma conversa os Inícios cujos fluxos estão no mesmo nó. Sem nó, vale a regra da parte 3, pela chave. A reserva é a mesma linha nos dois casos (D14). A publicação recusa os Inícios de um nó que não têm uma chave em comum (`conversation-starts-without-key`), porque sem ela não há como saber se a execução já existe. Ganha: a parte 3 não espera esta, e o desenho passa a mandar quando existe. Perde: duas formas de dizer o mesmo.
  - B. Só o nó. Ganha: uma forma. Perde: reabre a D13 da parte 3 e a faz esperar esta parte.
  - C. Só a chave. Ganha: nada a fazer. Perde: o requisito fala em participar de uma Conversation, e dois nós com a mesma chave seriam confundidos.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto diz que a conversa é identificada pela informação de correlação associada a ela, e quem associa é o nó.
- **Fonte:** L20480 `If the Start Event participates in a Conversation that includes other Start Events, a new Process instance is only`; L19852 `its associated correlation information) of the Event occurrence. Subsequent Start Events that share the same correlation`; `P13/03-inicio-por-evento.md:216` `B. Exigir o elemento Conversation modelado (parte de colaboração).`; `P13/03-inicio-por-evento.md:212` `D13. Conversation: identificação e uma instância por conversa`.

#### D26. 10:10-007, da parte 1: como o evento publicado entra numa conversa

- **Questão:** O texto diz que os eventos com publicação são agrupados em conversas e que um evento pode participar de várias. A publicação vale para mensagem e para sinal, mas o nó de conversação só agrupa fluxos de mensagem, e o sinal não tem fluxo.
- **Opções:**
  - A. O evento de mensagem entra pela conversa do fluxo dele, e em várias quando o fluxo está em várias. O evento de sinal entra pelo Conversation Link, que aceita qualquer evento como ponta. O sinal continua difundido a todos: a conversa aparece no fato do lançamento e no da captura, e não restringe quem ouve. Ganha: os dois tipos de publicação são agrupados sem elemento novo. Perde: para o sinal, a conversa informa, mas não endereça.
  - B. Só a mensagem. Ganha: nada a dizer do sinal. Perde: o texto fala em eventos com publicação, e o sinal é um deles.
  - C. Restringir o sinal à conversa. Ganha: o agrupamento teria efeito na entrega. Perde: o sinal deixaria de ser difusão, contra o mesmo parágrafo.
- **Escolhida:** A (recomendada).
- **Por quê:** O parágrafo trata mensagem e sinal como publicação e só dá correlação à mensagem. O requisito fecha na fatia 17.9, que entrega o evento em várias conversas; o alcance já foi provado na F3 da parte 1. A regra do elo sem troca (D11) não avisa quando a ponta é um evento de sinal.
- **Fonte:** L10894 `With publication a trigger MAY be received by any catching Events in any scope of the system where the trigger is`; L10895 `published. Events for which publication is used are grouped to Conversations. Published Events MAY participate in`; L10898 `a specific Process instance, correlation is used to identify the particular instance. Signals are triggers generated in the`; L6781 `and ordering Conversations have links into Activities and Events of the Process in the Order Processor. The other`; `P13/01-mensagens-sinais-erros.md:396` `D33. Requisitos que só fecham com outra parte (10:10-006, 10:10-007`; `PG/RunSignalEvents.java:91` `static void deliver(RunFlow flow, RunSignal signal, List<RunToken> tokens) {`.

#### D27. 05:05-015 e 05:05-016: como a conversa aponta a coreografia que a detalha

- **Questão:** O texto diz que o comportamento de cada conversa é modelado por coreografias separadas, uma por conversa ou uma para várias. Não há atributo para essa ligação no nó.
- **Opções:**
  - A. O caminho do metamodelo: a colaboração cita a coreografia (`choreographyRef`, da parte 18), e as ConversationAssociations dizem que conversa dela corresponde a qual desta. A tela mostra, no nó, "Detalhada por" com a coreografia, e o caminho de volta. Ganha: nenhum atributo novo, e uma coreografia serve a várias conversas. Perde: a ligação só aparece quando a associação existe.
  - B. Uma referência direta do nó à coreografia. Ganha: mais curto. Perde: extensão para algo que a norma já resolve.
- **Escolhida:** A (recomendada).
- **Por quê:** A associação existe exatamente para este caso: é o único uso que o texto dá a ela.
- **Fonte:** L6532 `The behavior of different Conversations is modeled through separate Choreographies, detailing the Message`; L6900 `A Collaboration references a Choreography for inclusion between the Collaboration`; L6901 `The ConversationNodes of the Choreography (the inner diagram) need to be mapped to the`; L5798 `The conversationAssociations (see below) are used to map the`.

#### D28. Hash, comparação, número de semântica e versões publicadas

- **Questão:** A conversa muda a quem a mensagem chega e quando a execução nasce. O número de semântica que a publicação grava hoje é o 4.
- **Opções:**
  - A. O critério da D29 da parte 16: nós, elos, chaves e associações entram na forma canônica só quando existem, com `FORMAT` 1, e na comparação de versões. Nenhum número novo de semântica, porque nenhuma versão publicada antes tem conversa. O que muda os comandos do workflow entra com `Workflow.getVersion` próprio (`conversations`). A posição, a vista e o que está expandido ficam fora. Ganha: nada muda no que está no ar. Perde: a fronteira não aparece num número.
  - B. Semântica nova. Ganha: fronteira explícita. Perde: um número sem comportamento que uma versão antiga pudesse ter.
- **Escolhida:** A (recomendada).
- **Por quê:** A colaboração já segue essa regra, e a conversa é parte dela. O resultado resolvido das definições chamadas (D20) fica ao lado da versão, fora do hash: ele sai das versões citadas, que não mudam.
- **Fonte:** `P16:454` ``A. A colaboração do documento entra na forma canônica só quando tem conteúdo, com `FORMAT` 1``; `PC/domain/model/CanonicalGraph.java:43` `public static final int FORMAT = 1;`; `PG/Semantics.java:29` `public static final Semantics CURRENT = new Semantics(FOURTH_NUMBER);`; `PC/domain/model/ProcessVersion.java:42` `sourceRevision, author, at, VersionState.ACTIVE, Semantics.CURRENT);`.

#### D29. Telas, rotas e permissões

- **Questão:** A pessoa desenha conversas, cria GlobalConversations e acompanha conversas em andamento.
- **Opções:**
  - A. Nenhuma página nova. O desenho e a tabela ficam no editor do processo e em `/processos/colaboracoes`, que ganha o filtro por tipo. As conversas em andamento ficam na aba Em execução dela, com atalho no detalhe da execução. Valem as permissões da D30 da parte 16: `processes:read`, `processes:create`, `processes:update`, `processes:publish` e `executions:read`. Ganha: a conversa fica onde a colaboração já está. Perde: a página de colaborações junta três tipos de definição quando a parte 18 entrar.
  - B. Uma página de conversas, com item de menu. Ganha: mais fácil de achar. Perde: abre o mesmo documento por dois caminhos.
- **Escolhida:** A (recomendada).
- **Por quê:** O diagrama de conversação é uma vista da colaboração (D12).
- **Fonte:** `P16:464` `/processos/colaboracoes`; `NAV/nav.ts:95` `permission: 'processes:read',`; `FE/process-address.ts:2` `export const PROCESS_PARAM = 'processo';`.

#### D30. Observabilidade: o que a parte escreve

- **Questão:** A base registra o pedido, a mensagem e o trace; a parte 16 registra a entrada na colaboração. Falta dizer o que se registra da conversa.
- **Opções:**
  - A. Dois fatos na linha do tempo (a execução abriu ou entrou numa conversa; a conversa se juntou a outra), cada um com a medida dele; os fatos de envio e de recebimento passam a dizer em que conversas a mensagem passou; linha de log para a disputa perdida e para a recusa; a recusa como resultado novo da `MessageDeliveries`; dois quadros no painel "Execução". O valor da chave nunca vai para log, medida nem chave de tabela: vai o nome dela, e na tabela, o resumo do valor. Ganha: segue a base e a parte 16, e a tela responde o que está em andamento. Perde: dois tipos de fato a mais.
  - B. Só a tela, sem fato nem medida. Ganha: menos código. Perde: a linha do tempo não diria por que a mensagem foi para aquela execução.
  - C. Um fato por mensagem de cada conversa. Ganha: história completa. Perde: repete o fato do envio e o do recebimento.
- **Escolhida:** A (recomendada).
- **Por quê:** Vale o que já foi decidido para a entrega inteira: painel local pelo Loki, sem alarme, `operação={}` nas linhas novas do workflow e as lacunas da base numa issue única.
- **Fonte:** `PLAN/13-relatorio-de-decisoes.md:1802` `painel local pelo Loki, sem alarme`; `GUIA/observabilidade-de-recurso-novo.md:230` `O fato já é o registro durável: não escreva também uma linha de log para dizer que ele foi gravado.`; `P13/01-mensagens-sinais-erros.md:763` `os **valores** das chaves de correlação (risco 7)`; `P13/03-inicio-por-evento.md:546` `o valor da chave da Conversation, inclusive dentro de uma chave de tabela citada em mensagem de erro`; `RP/EventMeasures.java:58` `void count(List<RunFact> facts) {`; `OST/config/grafana-dashboard-runs.json:255` `"title": "Descartes por motivo",`.

#### D31. Como provar os seis requisitos de execução sem interpretador na lista

- **Questão:** 05:05-015, 017, 018, 040, 062 e 071 estão no índice da suíte de conformidade, mas a lista não lhes dá a camada do interpretador. O critério de aceite da issue pede um caso para cada um.
- **Opções:**
  - A. Um caso de cada, sobre as funções puras da conversa em `process-graph`: abrir o nó não muda as conversas nem as chaves de nenhum fluxo (017 e 040); as chaves que valem para cada fluxo (018); a atividade que troca em algum nível de dentro, com a mensagem entregue a ela (062); o par de participantes que a associação dá (071); a conversa e a coreografia mapeadas (015). Ganha: o índice fecha, e o caso prova o efeito que o texto descreve. Perde: três dos casos provam estrutura, e não fichas.
  - B. Tirar os seis do índice. Ganha: a suíte fica só com execução. Perde: muda uma contagem confirmada.
- **Escolhida:** A (recomendada).
- **Por quê:** A suíte já roda funções puras da mesma biblioteca. A regra da raia (04:04-115) tem efeito na execução e está fora do índice; ela ganha um caso a mais, contado à parte.
- **Fonte:** `PGT/conformance/SignalCases.java:44` `"10:10-007"`; `PLAN/13-catalogo-de-nos-bpmn.md:89` `cada requisito de execução ganha um caso na suíte de conformidade`; L6540 `Message Flows, providing a structural view of a Conversation without the`.

#### D32. Requisitos que só fecham com outra parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Catorze requisitos precisam da coreografia, da parte 18, para existir ou para ser provados. Outros dois dependem de fatias das partes 3 e 15 que já têm desenho. No sentido contrário, o 10:10-007 da parte 1 e parte da 16.13 esperam esta.
- **Opções:**
  - A. Ficam aqui. Os catorze vão para a fatia de fecho 17.14, depois da 18, e o que é desta parte em cada um é feito antes. O 10:10-317 e o 04:04-115 têm fatia própria, que espera só a fatia vizinha. Ganha: a lista confirmada não muda, e nada do que é desta parte espera. Perde: a issue #172 só fecha depois da 18.
  - B. Mover os catorze para a parte 18. Ganha: a #172 fecha antes. Perde: muda a lista e as contagens confirmadas.
- **Escolhida:** A (recomendada).
- **Por quê:** É a escolha das partes 1, 6, 14, 15, 16 e 19 para o mesmo caso. Mover requisito é mudança de escopo, que é do mantenedor.
- **Fonte:** `P13/01-mensagens-sinais-erros.md:396` `D33. Requisitos que só fecham com outra parte`; `P16:491` `D33. Requisitos que só fecham com outra parte`; `PLAN/13-catalogo-de-nos-bpmn.md:67` `[Conversações](./13-requisitos/conversacoes.md)`.

#### D33. Estimativa da parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O plano registra 13 pontos. São 90 requisitos, nenhum atendido, em catorze fatias.
- **Opções:**
  - A. Registrar a soma das fatias, 110 pontos. Ganha: o tamanho medido. Perde: muda o total da entrega.
  - B. Manter 13. Ganha: o total não muda. Perde: número sem conta.
- **Escolhida:** A (recomendada).
- **Por quê:** A conta de cada fatia está na seção 5, na régua das outras partes, com a observabilidade dentro. Metade dos pontos é a conversa em execução (da 17.7 à 17.13), que o plano não previa, porque a P13-02 estava em aberto.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:67` `| 90         | 90            | 2                | 13         | 16         | não iniciada |`.

#### D34. Ordem da parte e a dependência do plano

- **Questão:** O plano diz que a parte depende só da 16. A dependência medida é outra: 16, 1, 3, 6, 15 e 18, cada uma em fatias diferentes.
- **Opções:**
  - A. Seguir a dependência medida, fatia a fatia, e corrigir a linha do plano para `16, 1, 3, 6, 15 e 18`. As cinco primeiras fatias, com 42 pontos e 46 requisitos, pedem só fatias da 16 que não esperam a mensagem em execução. Ganha: metade dos requisitos anda antes da F4 e da F5. Perde: a parte fica aberta por mais tempo.
  - B. Esperar a parte 16 inteira. Ganha: ordem simples. Perde: a 16 só fecha depois da 17 e da 18, e as duas esperariam uma pela outra.
- **Escolhida:** A (recomendada).
- **Por quê:** A 16.13 depende desta parte para fechar, então a dependência entre partes inteiras é um círculo. Entre fatias, não é. A seção 5.1 traz a conta.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:67` `| 16         | não iniciada |`; `P16:1317` `partes 11, 17 e 18 (#166, #172 e #173)`; `P13/15-processo-raias-instancias.md:1223` `partes 14, 16, 17 e 18 para o conteúdo do escopo.`.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

Nenhuma das 122 perguntas cita conversação; estas tocam a parte pela mensagem, pela correlação ou pela colaboração.

| Pergunta (resumo)                                                                                    | Resposta                                                                                                                             |
| ---------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| Um MessageFlow para uma caixa-preta exige confirmação de entrega? (dados-participantes-artefatos#47) | parte 1 (D22 dela) e parte 16 (D22 dela): não. A conversa com quem é de fora registra as trocas que passaram por aqui                |
| Um Início por mensagem cria sempre uma instância nova? (dados-participantes-artefatos#50)            | a lista a dá como sem resposta, e o texto responde: não, quando divide a conversa com outros Inícios. Parte 3 (D13 e D14 dela) e D25 |
| Publicar uma Collaboration publica os processos juntos? (dados-participantes-artefatos#54)           | parte 16 (D12 dela): não. Vale igual para a GlobalConversation e para a colaboração chamada (D20)                                    |
| calledElement sem versão é a última ou a fixada? (subprocessos-chamadas-transacoes#28)               | para a conversa chamada, a versão é fixa (D20); para o processo, a parte 12                                                          |
| Por qual chave a mensagem do envio casa com a do recebimento? (tarefas-lacos-recursos#10)            | parte 1 (D20 dela); as chaves do nó e dos níveis entram pela D05 e pela D16                                                          |
| Com mais de um participante executável, cada um é uma instância independente? (04-208)               | parte 16 (D11 dela): sim; a conversa junta as que trocam mensagens (D14)                                                             |
| Qual é o efeito de participantMultiplicity em execução? (04-209)                                     | parte 16 (D19 a D21 dela); dentro da conversa, a D04                                                                                 |
| Como a mensagem é correlacionada ao criar a instância? (10-327, 11-206)                              | parte 1 (D03) e parte 3 (D13); com nó de conversação, a D25                                                                          |
| Mensagem que chega antes da espera fica guardada? (10-406, 11-256)                                   | parte 1 (D18 dela); a guardada leva as conversas do fluxo por onde veio                                                              |
| O sinal endereçado a uma ativação atende à captura de mensagem? (10-407, 11-257)                     | parte 1 (D19 dela): é resolução direta, e por isso não entra em conversa nenhuma                                                     |
| O mecanismo atual corresponde a mensagem, e não a sinal? (10-410)                                    | parte 1 (D19 dela)                                                                                                                   |

## 4. Desenho

Modelos seguidos, todos do repositório: a colaboração e a instância dela (parte 16), as declarações da parte 1, a chamada de processo com versão fixa, o uso gravado na publicação (ADR 0044), o atributo da versão fora do grafo (ADR 0043), o interpretador puro (ADR 0039), a mensagem pela outbox (ADR 0032) e a arquitetura hexagonal de `apps/backend` (skill `skill-architecture-patterns`, skill `skill-ddd` e rule `services-java`).

### 4.1 Documento e grafo

Três listas novas dentro de `collaboration`, o membro que a 16.2 cria, com a mesma forma nas duas casas (D12): a colaboração do processo e a do espaço.

```json
{
  "collaboration": {
    "id": "col-entrega",
    "name": "Entrega",
    "participants": [
      { "id": "p-varejo", "name": "Retailer", "processRef": { "self": true } },
      { "id": "p-fornecedor", "name": "Supplier" }
    ],
    "messageFlows": [
      {
        "id": "mf-conferencia",
        "name": "Delivery Checkpoint Request",
        "sourceRef": {
          "participantRef": "p-varejo",
          "elementRef": "pedir-conferencia"
        },
        "targetRef": { "participantRef": "p-fornecedor" },
        "messageRef": "msg-conferencia"
      },
      {
        "id": "mf-variacao",
        "name": "Retailer Order and Delivery Variations",
        "sourceRef": {
          "participantRef": "p-varejo",
          "elementRef": "variacoes/enviar-variacao"
        },
        "targetRef": { "participantRef": "p-fornecedor" },
        "messageRef": "msg-variacao"
      }
    ],
    "conversations": [
      {
        "id": "cv-negociacao",
        "type": "sub-conversation",
        "name": "Delivery Negotiations",
        "participantRefs": ["p-varejo", "p-fornecedor"],
        "messageFlowRefs": ["mf-conferencia"],
        "correlationKeyRefs": ["key-pedido"],
        "conversationNodes": [
          {
            "id": "cv-variacoes",
            "type": "conversation",
            "name": "Variations",
            "participantRefs": ["p-varejo", "p-fornecedor"],
            "messageFlowRefs": ["mf-variacao"],
            "correlationKeyRefs": ["key-variacao"]
          }
        ]
      },
      {
        "id": "cv-credito",
        "type": "call-conversation",
        "name": "Credit Score Purchase",
        "participantRefs": ["p-varejo", "p-fornecedor"],
        "calledCollaborationRef": {
          "collaborationId": "collaboration-9",
          "name": "Consulta de crédito",
          "type": "global-conversation",
          "version": 2
        }
      }
    ],
    "conversationLinks": [
      {
        "id": "cl-1",
        "sourceRef": {
          "participantRef": "p-varejo",
          "elementRef": "pedir-conferencia"
        },
        "targetRef": { "conversationRef": "cv-negociacao" }
      },
      {
        "id": "cl-2",
        "sourceRef": { "conversationRef": "cv-negociacao" },
        "targetRef": { "participantRef": "p-fornecedor" }
      }
    ],
    "participantAssociations": [
      {
        "id": "pa-1",
        "ownerRef": "cv-credito",
        "innerParticipantRef": "p-agencia",
        "outerParticipantRef": "p-fornecedor"
      }
    ],
    "messageFlowAssociations": [],
    "conversationAssociations": []
  },
  "diagram": {
    "collaborationView": "conversations",
    "conversations": {
      "cv-negociacao": { "x": 480, "y": 160, "expanded": false }
    }
  }
}
```

Os valores são ilustrativos, e o exemplo mostra o fim da parte: faltam nele elos que a publicação pediria.

- O nó tem três variantes, pelo campo `type`, e uma interface selada, `PG/ConversationNode.java`, com um registro por variante. Cada uma aceita só os membros dela: `conversationNodes` é da Sub-Conversation; `calledCollaborationRef`, da Call Conversation; `messageFlowRefs`, das outras duas. O membro fora do lugar recusa o documento com o caminho, como a leitura estrita da base já faz (`PD/DeclarationReader.java:89` `JsonNode declarations = closed(json, path, MEMBERS);`).
- As pontas do elo são as da D16 da parte 16, o participante e o elemento, mais o nó de conversação. `conversationRef` aponta um nó de qualquer nível (D07).
- O fluxo de mensagem não sabe em que conversa está: quem o cita é o nó (D09). A mesma referência em dois nós que não são um dentro do outro é a sobreposição (D18).
- `joinedConversationRefs` (17.9) é o único atributo fora da norma. Fica no nó, ao lado dos outros, e vai como extensão no XML.
- As associações de participantes e de fluxos usam as listas que a 16.12 cria, com o nó que chama em `ownerRef`.
- Os elos nunca entram em `graph.edges`, nem os nós em `graph.nodes`: o compilador e a validação andam por todos os nós e ligações do nível (`PG/RunCompiler.java:154` `for (Edge edge : graph.edges()) {`), e um nó de tipo desconhecido viraria Etapa (`PG/NodeKind.java:62` `return fromValue(value).orElse(TASK);`).
- `diagram` guarda a vista escolhida, a posição de cada nó e se ele está expandido. É apresentação: fica na raiz do documento, fora do modelo e do hash, como os Pools da 16.3.
- `CanonicalDeclarations` inclui nós, elos e associações só quando existem, na ordem do documento, com `FORMAT` 1; um teste fixa o hash de um documento de referência com e sem conversa. A comparação ganha os textos "Conversa" e "Elo de conversa".
- O painel lê e grava cada membro na mesma fatia que o cria, porque descarta o que não conhece (`FE/model/draft.ts:99` `lanes: document.lanes,`).

**A versão resolvida.** Ao publicar um processo ou uma colaboração com Call Conversation, o `process` lê a cadeia de versões chamadas e guarda, ao lado da versão, o resultado: por fluxo, os níveis em que ele está (nó, colaboração e versão), as chaves de cada um com as propriedades e as extrações, e o mapa de participantes. A execução recebe isso pronto, junto do vínculo que a 16.7 cria, e não lê nível por nível (D20).

### 4.2 Catálogo de nós

A conversação não é tipo de nó do processo, e o catálogo não muda de versão por ela. A tabela de quem pode ser ponta de um elo é mais curta que a do fluxo de mensagem:

| Ponta                         | Pode?                          | Observação                                        |
| ----------------------------- | ------------------------------ | ------------------------------------------------- |
| participante                  | sim                            | o elo para na borda do Pool                       |
| qualquer atividade            | sim                            | sem troca em nenhum nível, aviso (D11)            |
| qualquer evento               | sim                            | de mensagem ou de sinal; outro, aviso (D11 e D26) |
| nó de conversação             | sim, numa das pontas e só nela | os três casos de `conversation-link-ends`         |
| gateway, artefato, raia, dado | não                            | não são InteractionNode                           |

A regra é pela categoria do tipo, que o catálogo já publica, então o tipo novo que as outras partes criarem entra sem mudança aqui.

### 4.3 Validação e publicação

Classes novas ao lado das regras de `PC/domain/model`, com texto em português como as atuais. `GraphValidator` as chama para a colaboração do documento, junto das regras da base (`PC/domain/model/GraphValidator.java:69` `issues.addAll(DeclarationRules.of(graph));`), e `PublishCollaboration` (16.7), para a do espaço. A publicação recusa só erro.

| Classe                                              | Código                                                                  | Quando                                                                                                      | Gravidade   | Fatia |
| --------------------------------------------------- | ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ----------- | ----- |
| `DeclarationRules` (da base)                        | `duplicate-declaration-id` (já existe)                                  | id de nó, elo ou associação igual ao de qualquer outra declaração, em qualquer nível                        | erro        | 17.1  |
| `ConversationRules`                                 | `conversation-participant-unknown`, `conversation-flow-unknown`         | participante ou fluxo que não é da colaboração                                                              | erro        | 17.1  |
| `ConversationRules`                                 | `conversation-participants-missing`                                     | menos de dois participantes, com a exceção do multi-instância (D03)                                         | erro        | 17.1  |
| `ConversationRules`                                 | `conversation-flow-participant`                                         | fluxo entre participantes que não são do nó                                                                 | erro        | 17.1  |
| `ConversationRules`                                 | `conversation-link-ends`                                                | elo sem nó de conversação, ou entre dois                                                                    | erro        | 17.1  |
| `ConversationRules`                                 | `conversation-link-mismatch`                                            | participante sem elo, ou elo de quem não participa (D08)                                                    | erro        | 17.1  |
| `ConversationRules`                                 | `conversation-participant-outside-parent`, `conversation-flow-repeated` | nível de dentro que não cabe no de fora (D09)                                                               | erro        | 17.3  |
| `GlobalConversationRules`                           | `global-conversation-has-nodes`, `global-conversation-has-process`      | conteúdo que o tipo não aceita                                                                              | erro        | 17.4  |
| `GlobalConversationRules`                           | `global-conversation-unused-member`                                     | associação sem efeito (D10)                                                                                 | aviso       | 17.4  |
| `CallConversationRules`                             | `called-collaboration-missing`, `called-collaboration-unknown`          | sem alvo, ou versão que não existe no espaço (D20)                                                          | erro        | 17.5  |
| `CallConversationRules`                             | `call-conversation-has-flows`                                           | fluxo próprio numa chamada                                                                                  | erro        | 17.5  |
| `ConversationKeyRules`                              | `conversation-key-unknown`, `conversation-key-without-extraction`       | chave não declarada, ou mensagem de um fluxo que não a pode dar                                             | erro        | 17.6  |
| `ConversationKeyRules`                              | `conversation-without-key`                                              | conversa sem chave com um fluxo que chega a um Início, ou com participante multi-instância (D15)            | aviso       | 17.6  |
| `ConversationExchangeRules`                         | `conversation-link-without-exchange`                                    | elo até etapa ou evento que não troca nada em nível nenhum (D11)                                            | aviso       | 17.7  |
| `ConversationExchangeRules`                         | `conversation-flow-not-executed`                                        | fluxo da conversa que nenhuma etapa de processo envia nem recebe                                            | aviso       | 17.7  |
| `ConversationRules`                                 | `conversation-join-without-flow`, `conversation-join-cycle`             | junção sem fluxo em comum com a original; duas conversas que juntam uma à outra, direto ou por outras (D18) | erro        | 17.9  |
| `CallConversationRules`                             | `called-flow-not-covered`                                               | fluxo da definição chamada sem par (D21)                                                                    | aviso       | 17.10 |
| `ConversationRules`                                 | `conversation-participant-zero`                                         | mínimo zero escrito num participante de conversa (D04)                                                      | erro        | 17.11 |
| `ConversationRules`                                 | `conversation-starts-without-key`                                       | Inícios do mesmo nó sem chave em comum (D25)                                                                | erro        | 17.12 |
| `LaneConversationRules`                             | `lane-conversation-mismatch`                                            | troca da raia fora da conversa dela, em qualquer nível (D24)                                                | erro        | 17.13 |
| `ConversationAssociationRules`                      | `conversation-association-unknown`; `conversation-association-empty`    | ponta que não é do diagrama certo; associação sem uma das pontas (D06)                                      | erro; aviso | 17.14 |
| `CallConversationRules` e `GlobalConversationRules` | `called-collaboration-is-choreography`, `choreography-not-allowed`      | alvo ou referência a coreografia onde não vale                                                              | erro        | 17.14 |

O fluxo sem conversa, a conversa sem nome e o nome repetido são válidos: o texto usa MAY no primeiro, e a Figura 9.18 tem os outros dois.

### 4.4 Interpretador puro

Funções puras em `process-graph`, sem relógio, id aleatório nem I/O, usadas pela publicação, pela execução, pela simulação e pela suíte:

| Função                  | Dá                                                                                                                            | Fatia        |
| ----------------------- | ----------------------------------------------------------------------------------------------------------------------------- | ------------ |
| `ConversationNodes`     | os nós de todos os níveis, o caminho de cada um e os fluxos de cada nível                                                     | 17.1 e 17.3  |
| `ConversationKeys`      | por fluxo, as chaves de cada nível (colaboração, nós e quem chama), com a origem                                              | 17.6 e 17.10 |
| `ConversationMatch`     | se a mensagem casa com uma conversa: ao menos uma chave por nível, nenhuma preenchida que divirja, e o que ela preenche (D16) | 17.7 e 17.8  |
| `ConversationRelations` | a relação entre dois nós: sobreposição, divisão possível, junção ou refatoração                                               | 17.9         |
| `CalledFlowMapping`     | o par de cada fluxo da definição chamada, declarado, deduzido ou ausente                                                      | 17.10        |

- **Plano:** `RunCompiler` põe em cada etapa que envia ou recebe, por fluxo, a lista de caminhos de conversa. São vários quando o fluxo está em vários nós.
- **Envio:** o efeito `MessageSent`, um por fluxo (16.4), leva as conversas do fluxo e os valores de chave que a mensagem dá.
- **Chegada:** `MessageReceived` leva as conversas em que a mensagem entrou. O estado guarda, por conversa, os valores já preenchidos e o escopo em que ela nasceu (`PG/RunState.java:25` `List<String> takenExits, Map<String, RunStepData> data,` mostra a forma de hoje, por endereço).
- **Escopo (17.8):** a conversa aberta dentro de uma passagem de subprocesso vale só para ela e para o que está dentro dela; quando a passagem acaba, a execução sai da conversa, que segue aberta se outra execução ainda participa (D17).
- **Simulação:** o rastro mostra em que conversa a mensagem foi e veio; ao responder uma espera, a pessoa escolhe a conversa quando há mais de uma.

### 4.5 Worker e entrega

1. O worker lê a versão, o vínculo com a colaboração e a versão resolvida, na atividade que já existe. O que leu fica no histórico, e a execução o segue até o fim (D13 da parte 16).
2. **Envio.** Na transação que grava o fato do envio, o item da outbox e, se preciso, a instância de colaboração (16.8), entra a conversa: se nenhuma está aberta para aquele nó e aqueles valores, ela nasce; se está, a execução entra nela. O id sai do id da mensagem e do nó, e a repetição dá no mesmo registro.
3. **Entrega.** A rota da mensagem (F5 da parte 1) já restringe o destino pelo participante (16.4). A mensagem de outro processo traz o id da conversa. A de fora não traz: a rota extrai as chaves do fluxo e procura a conversa pelo resumo do valor. Achada, a mensagem vai à execução que participa dela; sem conversa, vale a D14 da parte 3: a espera que casa, depois o Início, depois a guarda pelo prazo.
4. **Disputa.** Duas mensagens que abririam a mesma conversa ao mesmo tempo encontram a escrita condicional: uma abre, a outra entra na que ficou, com linha no log.
5. **Várias conversas (17.9).** A mensagem do fluxo em comum entra em cada uma; a que ainda não existe nasce com a origem gravada. A que declara junção encerra as originais na mesma transação. Mensagem que chega depois a uma encerrada é recusada (D19).
6. **Fim.** A execução sai da conversa quando encerra, ou quando acaba o escopo em que a conversa está. A saída da última encerra a conversa, na mesma gravação. O fim da mãe encerra as de dentro.
7. **Instâncias que se juntam.** Quando a 16.8 junta duas instâncias de colaboração, as conversas da absorvida continuam onde estão e são lidas pelo apelido dela. A conversa com chave já era uma só, porque é achada pela chave. A sem chave, que existia nas duas, fica com a mais antiga, e a outra vira apelido também. Isso não é a junção do texto: nada encerra.
8. **Execução filha.** Recebe da mãe a instância, o participante e, quando a chamada está numa raia de conversa, a conversa (17.13).

O que muda os comandos do workflow entra atrás de `Workflow.getVersion` (`conversations`, na 17.7), no molde dos marcadores da base (`RW/adapters/in/engine/InterpreterWorkflow.java:314` `static final String BPMN_SIGNALS = "bpmn-signals";`), com história de replay nova nas duas listas.

### 4.6 Serviços e dono de cada dado

| Dado ou operação                                              | Dono      | Como os outros chegam a ele                                         |
| ------------------------------------------------------------- | --------- | ------------------------------------------------------------------- |
| nós, elos, chaves citadas, associações, GlobalConversation    | `process` | na versão publicada do processo ou da colaboração                   |
| cadeia resolvida das definições chamadas                      | `process` | ao lado da versão, na leitura que o `run` e o `run-worker` já fazem |
| quem chama uma definição                                      | `process` | no detalhe da colaboração                                           |
| conversa em andamento: situação, mãe, origem, chaves, membros | `run`     | rotas novas do `run`                                                |
| trocas de cada conversa                                       | `run`     | as mensagens da instância (16.8), que ganham a lista de conversas   |
| vista, posição e o que está expandido                         | painel    | só a apresentação é gravada, em `diagram`                           |

`access`, `board`, `task`, `integration` e `activity-worker` não mudam. Não há ciclo de consulta: o `run` consulta o `process`, e o `process` não consulta o `run` (`apps/backend/AGENTS.md:32` `Serviço pode consultar serviço; operação entre eles, só por mensagem`).

Itens novos na tabela do `run`, no formato das chaves que existem (`RP/RunTable.java:63` `return "WS#" + workspace.value() + "#RUN#" + id.value();` e `RP/RunTable.java:70` `static String signalSubscribers(WorkspaceId workspace, String signalName) {`):

| Item                | `pk`                                                 | `sk`                                             | Fatia                  |
| ------------------- | ---------------------------------------------------- | ------------------------------------------------ | ---------------------- |
| Conversa            | `WS#<ws>#COLLABORATION#<instância>`                  | `CONVERSATION#<id>`                              | 17.7                   |
| Membro, para a tela | `WS#<ws>#COLLABORATION#<instância>`                  | `CONVERSATION#<id>#MEMBER#<participante>#<quem>` | 17.7                   |
| Conversa por chave  | `WS#<ws>#CONV#<dono>#<nó>#<chave>#<resumo do valor>` | `CONVERSATION`                                   | 17.7                   |
| Reserva da execução | a mesma partição da linha de cima                    | `MEMBER#<processo>`                              | F4 da parte 3, ou 17.7 |

O `<dono>` é a colaboração ou, sem ela, o processo. O `<nó>` é o nó de conversação ou `-`, quando a conversa é só a da chave, como na D13 da parte 3. Assim a reserva da parte 3 e a conversa desta são a mesma partição, com a mesma condição de escrita. Com mais de uma chave, há uma linha por chave que a mensagem preenche, todas na mesma transação. No participante multi-instância, a reserva é por membro (17.11). O valor da chave entra só como resumo (SHA-256): chave de tabela aparece em mensagem de erro. O valor legível fica no item da conversa, que a tela lê com `executions:read`. Nenhum índice, tabela ou bucket novo.

No `process`, a colaboração ganha o atributo `type`, a versão ganha a cadeia resolvida, e a definição chamada ganha a linha de uso (`USAGE#`), no molde do uso das conexões (`PA/out/persistence/ProcessTable.java:42` `private static final String USAGE_PREFIX = "USAGE#";`).

Rotas novas, só no `run`:

| Rota                                                                                                   | Permissão         | Fatia |
| ------------------------------------------------------------------------------------------------------ | ----------------- | ----- |
| `GET /v1/workspaces/{workspaceId}/collaboration-instances/{instanceId}/conversations`                  | `executions:read` | 17.7  |
| `GET /v1/workspaces/{workspaceId}/collaboration-instances/{instanceId}/conversations/{conversationId}` | `executions:read` | 17.7  |

As duas entram na lista fechada do BFF (`BFF/run_routes.go:11` `var runRoutePatterns = []string{`). No `process`, as rotas são as da 16.6 e da 16.7: o tipo vai no corpo da criação e no filtro da lista, e "usada por" sai no detalhe.

### 4.7 Contratos e infraestrutura

- `packages/contracts`: nenhuma mensagem nova. A `run.message-sent.v1` da F4, que a 16.4 já estende, ganha a lista de conversas, opcional (`CT/README.md:117` `Acrescentar campo opcional é compatível e fica na mesma versão.`). A mensagem publicada de fora não leva conversa: quem é de fora não a conhece.
- OpenAPI: `process` (códigos de validação, `type`, "usada por" e a cadeia resolvida na versão) e `run` (as duas rotas, e a conversa no detalhe da execução).
- Terraform e Serverless: nada. Nenhuma fila, tabela, índice, parâmetro ou permissão nova; os itens novos ficam em partições da tabela que as funções já alcançam.
- Bibliotecas: nenhuma. O React Flow já tem nó e ligação de tipo próprio (ADR 0016), e o resumo do valor é da biblioteca padrão do Java.
- Intercâmbio (parte 20): o nó vira `conversation`, `subConversation` ou `callConversation`; a chave citada por um nó só vai dentro dele (D05); a associação com várias pontas de fora vira várias (D06); as de participantes vão dentro da chamada (D21); a junção e a versão do alvo vão como extensão. O XSD repete `tConversation` com duas formas (L7091 `<xsd:element name="conversation" type="tConversation" substitutionGroup="conversationNode"/>` e L7128 `<xsd:element name="conversation" type="tConversation" substitutionGroup="rootElement"/>`): a parte 20 escolhe a primeira, que é a do texto e a do metamodelo.

### 4.8 Semântica e versões publicadas

- Nenhum número novo de semântica (D28): a publicação grava a 4 (`PG/Semantics.java:29` `public static final Semantics CURRENT = new Semantics(FOURTH_NUMBER);`).
- Versão publicada antes continua igual: não tem conversa, e o hash não muda.
- A conversa vale para execuções novas da versão que a tem. A execução já aberta segue o que leu no início, como na D13 da parte 16.
- Ordem de implantação: `process`, `run` e `run-worker` antes do painel, em toda fatia que cria membro em `collaboration` (17.1, 17.3, 17.5, 17.6, 17.9 e 17.14), porque os três leem o documento com a leitura estrita. Na 17.7, o `run` e o `run-worker` vêm juntos, porque os dois gravam e leem a conversa.
- Voltar atrás: o serviço anterior recusa a versão publicada com um membro que não conhece. Antes de voltar, a versão é desativada; o rascunho continua legível no painel antigo depois de tirar as conversas.

### 4.9 ADRs

- **ADR novo**, no próximo número livre na hora, com a 17.7: a conversa em execução. O que o texto diz e o que é da plataforma (D01), o registro e a reserva numa partição só, o casamento por nível, o escopo, o fim, a junção declarada e o resumo do valor.
- Revisão no mesmo PR da fatia que muda o que dizem: o ADR novo da parte 16 (os membros de conversa, na 17.1, e o tipo da colaboração, na 17.4), 0016 (o hexágono e o elo, na 17.2), 0039 (a conversa na forma canônica, na 17.1), 0040 (a mensagem com as conversas, na 17.7) e 0043 (a cadeia resolvida ao lado da versão, na 17.5).

### 4.10 Telas

Nenhuma página nova (D29).

| Tela                                                                                              | Rota e menu                                                                 | Permissão                                                                      | Carregando                                | Vazio                                                                           | Erro                                                       | Fatia       |
| ------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- | ------------------------------------------------------------------------------ | ----------------------------------------- | ------------------------------------------------------------------------------- | ---------------------------------------------------------- | ----------- |
| Definições, aba Colaboração, seção Conversas: nome, participantes e fluxos em tabela              | `/processos`, diálogo da parte 1                                            | `processes:read`; `processes:update` para editar                               | junto do processo                         | "Nenhuma conversa. Agrupe aqui as trocas do mesmo assunto", com a ação de criar | problema na linha                                          | 17.1        |
| Conversas no canvas, com a escolha entre Fluxos e Conversas; propriedades do nó e do elo          | `/processos`; e `/processos/colaboracoes`, a partir da 17.4                 | as mesmas                                                                      | junto do processo                         | sem conversa, a vista Conversas mostra os Pools e a frase que ensina a criar    | aviso do elo recusado; marca no nó e no elo                | 17.2        |
| Conversa aberta, com a trilha                                                                     | a mesma, com o nó no endereço                                               | as mesmas                                                                      | não há pedido                             | "Esta conversa ainda não tem trocas"                                            | o nó que não existe mais volta ao nível de cima, com aviso | 17.3        |
| Lista de colaborações com filtro por tipo; criar GlobalConversation                               | `/processos/colaboracoes`, item "Colaborações", da 16.6                     | `processes:read`; `processes:create`, `processes:update` e `processes:publish` | esqueleto da lista                        | "Nenhuma conversa reutilizável", com a ação de criar                            | `ErrorState`; revisão velha avisa                          | 17.4        |
| Alvo, versão e pares de participantes da chamada                                                  | propriedades do nó                                                          | `processes:update`                                                             | a lista de definições carregando no campo | "Nenhuma definição publicada", com o caminho para criar                         | definição que não pôde ser lida diz o motivo               | 17.5        |
| Chaves da conversa e do fluxo, com a origem de cada uma                                           | propriedades do nó e do fluxo                                               | `processes:read`; `processes:update`                                           | não há pedido                             | "Sem chave: a conversa é uma só por colaboração em execução"                    | marca de problema com o nome da mensagem                   | 17.6        |
| Conversas em andamento: lista em árvore, situação, membros, chaves, trocas feitas e as que faltam | `/processos/colaboracoes`, aba Em execução; atalho em `/processos/execucao` | `executions:read`                                                              | esqueleto                                 | "Nenhuma conversa ainda"                                                        | `ErrorState`                                               | 17.7 e 17.8 |
| Relações da conversa: tem em comum, nasce de, junta                                               | propriedades do nó                                                          | `processes:update`                                                             | não há pedido                             | "Sem relação com outra conversa"                                                | junção sem fluxo em comum, no campo                        | 17.9        |
| Origem, junção e recusas                                                                          | detalhe da conversa                                                         | `executions:read`                                                              | a da aba                                  | "Nenhuma mensagem recusada"                                                     | texto de `conversation_finalized`                          | 17.9        |
| Fluxos da definição e o fluxo que cumpre cada um                                                  | propriedades da chamada                                                     | `processes:update`                                                             | a da definição                            | "Nada a casar"                                                                  | fluxo sem par, como aviso                                  | 17.10       |
| Quantos participam de cada conversa                                                               | elo e detalhe da conversa                                                   | `executions:read`                                                              | a da aba                                  | "Ninguém entrou ainda"                                                          | mínimo zero, no campo do Pool                              | 17.11       |
| Inícios da mesma conversa                                                                         | propriedades do Início; detalhe da execução                                 | `processes:read`; `executions:read`                                            | não há pedido                             | "Este Início não divide a conversa com outro"                                   | Inícios sem chave em comum, na lista de problemas          | 17.12       |
| Conversa da raia                                                                                  | editor de raias                                                             | `processes:update`                                                             | não há pedido                             | "A raia não representa uma conversa"                                            | problema na raia                                           | 17.13       |
| Conversas da coreografia em lista; "Detalhada por"                                                | tela da parte 18 e propriedades do nó                                       | `processes:read`; `processes:update`                                           | a da tela                                 | "Esta coreografia não agrupa as trocas"                                         | ponta que sumiu, na linha                                  | 17.14       |

Cada campo tem rótulo em português, erro esperado é estado de tela, e o e2e simula o BFF no navegador, conferido contra o OpenAPI do serviço dono (rule `login-required`). A conversa aberta fica no endereço, ao lado do processo (`FE/process-address.ts:2` `export const PROCESS_PARAM = 'processo';`).

Comportamento do canvas que a tabela não diz:

- **As duas vistas.** Conversas recolhe todos os nós; Fluxos expande todos. A pessoa pode expandir ou recolher um só em qualquer das duas. O fluxo que não está em conversa nenhuma aparece sempre.
- **Lugar do nó.** O hexágono nasce no meio do caminho entre os Pools que liga e pode ser movido. Expandido, os fluxos e os nós de dentro ocupam a mesma faixa entre os Pools.
- **Rótulo.** O nome fica fora da forma, acima dela; quando a pessoa o arrasta para baixo, a posição é guardada. As figuras usam os dois lugares. As chaves vêm entre parênteses, na linha de baixo do nome.
- **Elo.** Termina na borda do Pool ou, com o processo à mostra, na borda da etapa. Com o Pool fechado, o que vai a uma etapa também para na borda, como o fluxo de mensagem da 16.3. Não tem seta.
- **Criar.** Pela biblioteca; por "Agrupar numa conversa", com fluxos selecionados; ou puxando do Pool. Pelo teclado, "Ligar à conversa..." nas ações do Pool, da etapa e do nó.
- **Remover.** Tirar a conversa tira os elos dela e deixa os fluxos. Tirar um Pool tira o participante de cada conversa e diz quais ficaram com menos de dois.
- **Anotação.** Liga-se ao nó e ao elo pela Association da 19.6, quando ela existir: a Figura 9.27 (página 162) mostra uma anotação presa a um elo. Nenhum requisito daqui espera por isso.
- **Desfazer.** Nó, elo, agrupamento e posição entram no histórico do editor.

### 4.11 Observabilidade

A régua é a rule `observability-delivery` (`.agents/rules/observability-delivery.md:9` `todo recurso novo ou alterado (rota, comando, fato, evento, mensagem, workflow, atividade, sinal, efeito do worker, tela, recurso de infraestrutura) é planejado e entregue`) e o guia `GUIA/observabilidade-de-recurso-novo.md`. Valem as decisões da entrega inteira: painel local pelo Loki, sem alarme; `operação={}` no texto das linhas novas do workflow; e as lacunas da base numa issue única, fora destas fatias.

**O que a base registra sozinha, por camada:**

| Camada                      | O que já sai                                                                                        | Fonte                                                                                                                                                                                        |
| --------------------------- | --------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| BFF                         | uma linha por pedido, com os ids do caminho; a falha do repasse                                     | `BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`; `BFF/run_routes.go:50` `logEvent: "run_relay_failed",`                      |
| API do `process` e do `run` | a rota, o status, a duração, o trace e as medidas; o erro inesperado, uma vez                       | `packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java:45` `LOG.errorf(failure, "request_failed requestId=%s", requestId);`                              |
| Gravação do `run`           | cada fato vira entrada na linha do tempo e evento na outbox, na mesma transação                     | `RP/CommandRecords.java:119` `OutboxItem.of(workspace, facts.get(position),`; `RP/CommandRecords.java:126` `TimelineItem.of(workspace, written.run(), facts.get(position),`                  |
| Mensagem entre execuções    | o `traceparent`, o span de quem publica e o de quem recebe, ligados; a idade; a falha e a repetição | `RW/adapters/in/queue/InboxPoller.java:262` `try (MessageSpan span = MessageSpan.process(parsed.type(), origin,`; `RW/adapters/in/queue/InboxPoller.java:236` `measureAge(parsed, message);` |
| Difusão de sinal            | a linha com inscritas e entregues, e a medida do alcance                                            | `RW/adapters/in/queue/SignalThrownRoute.java:62` `() -> LOG.infof("Sinal difundido: sinal=%s inscritas=%d entregues=%d"`                                                                     |
| Descarte no workflow        | uma medida por descarte, com o motivo, que não repete no replay                                     | `RW/adapters/in/engine/WorkflowMeasures.java:39` `void signalDiscarded(String signalName, String reason) {`                                                                                  |
| Workflow                    | o span da mensagem que move a execução; o workflow não abre span                                    | `apps/backend/run/AGENTS.md:7` `o workflow não abre span e nada novo nele pode abrir um`                                                                                                     |

**O que as partes 1, 3 e 16 vão registrar, e esta usa:** a linha do resultado da entrega e a medida `MessageDeliveries` (F4 da parte 1), a mensagem guardada e a que diverge (F5), a reserva perdida (F4 da parte 3), e a entrada na colaboração e as recusas da instância (16.8 e 16.9).

**O que esta parte escreve:**

- **Fatos:**

| Fato                                            | Leva                                                                                  | Quando                        | Fatia                    |
| ----------------------------------------------- | ------------------------------------------------------------------------------------- | ----------------------------- | ------------------------ |
| envio e recebimento da mensagem (F4 da parte 1) | mais as conversas, com o nome de cada nó                                              | a cada troca                  | 17.7                     |
| `run.conversation-entered.v1`                   | conversa, nó, participante, se abriu ou entrou, a mãe, a origem e a definição chamada | a execução passa a participar | 17.7, 17.8, 17.9 e 17.10 |
| `run.conversation-finalized.v1`                 | a encerrada e a que ficou                                                             | junção                        | 17.9                     |
| lançamento e captura de sinal (da base)         | mais a conversa ligada pelo elo                                                       | a cada sinal                  | 17.9                     |

Os dois tipos novos ficam sem esquema, porque ninguém de fora os consome, e por isso não vão ao barramento (`OB/Messages.java:29` `return commands.contains(type) || ContractSchemas.exists(type);`). Cada um tem corpo na projeção e texto na linha do tempo; sem o texto, a tela mostraria o tipo (`SH/process/timeline-text.ts:301` `return text === undefined ? entry.type : text(entry);`).

- **O fim pela saída da última execução não é fato**: ele já se vê no encerramento dela, e a tela mostra a situação da conversa. O workflow diz em quais conversas estava, na linha da saída.
- **Log na rota da fila**, com o contexto reaberto como o vizinho faz (`RW/adapters/in/queue/ExternalSignalRequestedRoute.java:49` `.invoke(verdict -> LogContext.during(message.logFields(),`): `Conversa já aberta por outra mensagem; esta seguiu para ela` (`INFO`), `Conversas juntadas` (`INFO`) e `Mensagem recusada: a conversa já se juntou a outra` (`WARN`).
- **Linha do resultado da entrega**: continua uma só por mensagem, a da F4. Ela ganha os ids das conversas e, quando a chave diverge, o nível e o nome dela.
- **Log do workflow**, com `run={}` e `operação={}`: `Execução encerrada sai das conversas`, `Passagem encerrada sai das conversas dela`, `Conversa chamada em uso` e `Execução filha recebe a conversa da raia` (todas `INFO`).
- **Medidas**, com nomes propostos, no padrão da base: `ConversationEntered`, com `mode`, e `ConversationFinalized`, uma por fato gravado, em `EventMeasures`. A recusa é resultado novo da `MessageDeliveries`: `conversation_finalized`. O nó, a conversa e o espaço vão como propriedade; a única dimensão é `Service`.
- **Painel local**: dois quadros no painel "Execução" (`OST/config/grafana-dashboard-runs.json`, da base), que lê as medidas pelo Loki, sem alarme: `Conversas abertas` (17.7) e `Conversas juntadas e recusas` (17.9).
- **Nunca em log, medida, trace ou chave de tabela**: o valor da chave de correlação e o conteúdo da mensagem. Vão o nome da chave, os ids e as contagens; na chave da tabela, o resumo. Um teste procura o valor em tudo o que a parte escreve.
- **Trace**: nenhum span novo. Cada história de replay entra nas duas listas, a do replay e a do trace.
- **Tela**: a conversa é o lugar em que quem opera responde "o que falta neste pedido": quem participa, o que já foi trocado e o que ainda não.
- **O que não tem sinal próprio**: modelar, desenhar, imprimir e publicar. O pedido já tem a linha, e a recusa sai na resposta, sem log, por decisão da base (`apps/backend/.agents/skills/skill-error-handling/SKILL.md:104` `erro esperado, sem log`).
- **Lacunas da base que a parte atravessa**: as linhas do `process` saem sem `workspaceId` e `operationId`; a consulta do `run-worker` ao `process` perde o `requestId`; e as linhas do workflow não têm a chave da operação no contexto. As três estão na issue única.

## 5. Fatias

Cada fatia cabe num PR e é sub-issue da #172. O item "Toca arquivos do primeiro pacote da jarvis" compara a fatia com a lista do pedido e com os arquivos que o PR #229 mudou ("do PR #229"); a marca continua útil, porque os pacotes seguintes dela (F4 a F9) voltam aos mesmos arquivos. O `validation-issues.ts`, também do PR #229, recebe o texto de cada código novo em toda fatia que cria um. As conferências pesadas e o Floci seguem a rule `local-ci-first`.

### 5.1 Dependência do plano: o que precisa de outra parte e o que pode começar antes

O plano diz que a parte 17 depende da 16. A conta por requisito:

| Do que precisa                                                                      | Requisitos | Pontos | Quais fatias |
| ----------------------------------------------------------------------------------- | ---------: | -----: | ------------ |
| Só de fatias da 16 que não esperam a mensagem em execução (16.2, 16.3, 16.6 e 16.7) |         46 |     42 | 17.1 a 17.5  |
| Também das chaves declaradas (F5 e F9 da parte 1)                                   |          3 |      5 | 17.6         |
| Também da mensagem em execução e da instância (F4 da parte 1 e 16.8)                |         23 |     42 | 17.7 a 17.10 |
| Também da multiplicidade (16.10, que espera a F6 da parte 1)                        |          2 |      3 | 17.11        |
| Também do Início por mensagem (F4 da parte 3)                                       |          1 |      5 | 17.12        |
| Também do elemento de partição da raia (F5 da parte 15)                             |          1 |      5 | 17.13        |
| Também da coreografia (parte 18)                                                    |         14 |      8 | 17.14        |

**Fatia a fatia:**

| Fatia | Da parte 16                                                    | Da parte 1                      | De outra parte                                                       |
| ----- | -------------------------------------------------------------- | ------------------------------- | -------------------------------------------------------------------- |
| 17.1  | 16.2                                                           | a base (#229), já na `main`     | nada                                                                 |
| 17.2  | 16.3                                                           | a base                          | 19.1 e 6.2, que a 16.3 já espera                                     |
| 17.3  | a 16.3, pela 17.2                                              | a base                          | nada; o quadrado do marcador usa a função da 19.4, se ela já existir |
| 17.4  | 16.6 e 16.7                                                    | a base                          | nada                                                                 |
| 17.5  | 16.7; a 16.12 cria os registros de associação, ou esta os cria | a base                          | nada                                                                 |
| 17.6  | a 16.7, pela 17.4                                              | F5 (#183) e F9 (#187)           | nada                                                                 |
| 17.7  | 16.8, e por ela a 16.4 e a 16.5                                | F4 (#182), F5 e F9              | o que a 16.4 e a 16.5 esperam: partes 2 a 5, 8.7 e 19.4              |
| 17.8  | a 16.8, pela 17.7                                              | as mesmas                       | 6.3 ou 10.6                                                          |
| 17.9  | a 16.8, pela 17.7                                              | as mesmas, e a F3, já na `main` | nada                                                                 |
| 17.10 | 16.12                                                          | as mesmas                       | nada                                                                 |
| 17.11 | 16.10                                                          | a F6 (#184), pela 16.10         | nada                                                                 |
| 17.12 | a 16.5, pela 17.7                                              | as mesmas                       | F4 da parte 3 (#201)                                                 |
| 17.13 | a 16.12, pela 17.10                                            | as mesmas                       | F5 da parte 15                                                       |
| 17.14 | a 16.12, pela 17.10                                            | as mesmas                       | parte 18 (#173)                                                      |

**O que pode começar antes.** Nada hoje. Assim que a 16.2 entrar na `main`, a 17.1 começa; a 17.2 e a 17.3 vêm com a 16.3; a 17.4 e a 17.5, com a 16.7. As cinco não tocam o interpretador nem o `run`, e podem andar enquanto a jarvis faz a F4 a F9.

**Linha do plano.** Na tabela de partes, "Depende de" da 17 passa de `16` para `16, 1, 3, 6, 15 e 18` (D34). Entre partes inteiras há um círculo com a 16 e a 18; entre fatias, não: a 16.13 e a 17.14 são as últimas das duas.

**No sentido contrário**, usam o que esta parte entrega:

| Parte                                                 | O que usa                                                                                                                                                                        | Fatia daqui              |
| ----------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------ |
| 1                                                     | 10:10-007 (eventos publicados em conversas), 02:02-095 (chaves de todas as camadas) e 02:02-096 (chaves de quem chama), que ela marca como atendidos quando a fatia daqui entrar | 17.9, 17.8 e 17.10       |
| 3 (F4, e as dos vários grupos de gateway por eventos) | a classe `Conversation` e a partição da reserva; o nó que diz quais Inícios são da mesma conversa                                                                                | 17.7 e 17.12             |
| 7                                                     | o gateway paralelo por eventos no Início pede gatilhos da mesma conversa: a regra é a da D25                                                                                     | 17.12                    |
| 15 (F5 e F13)                                         | Conversation como elemento de partição; as conversas em andamento no conteúdo do escopo                                                                                          | 17.13 e 17.8             |
| 16 (16.13)                                            | o Conversation Link sobre o InteractionNode, o uso 2 da ParticipantAssociation, a MessageFlowAssociation e o subtipo GlobalConversation                                          | 17.2, 17.5, 17.10 e 17.4 |
| 18                                                    | conversas de uma coreografia, chaves por fluxo e a ConversationAssociation                                                                                                       | 17.6, 17.7 e 17.14       |
| 19 (19.13)                                            | artefatos num diagrama com conversas                                                                                                                                             | 17.2                     |
| 20                                                    | o modelo inteiro, para o XML                                                                                                                                                     | todas                    |

**O que muda se o mantenedor responder outra coisa à parte 16.** Com a opção B da D10 dela (só no documento do processo), saem a colaboração do espaço e, com ela, a casa da GlobalConversation: a 17.4 e a 17.5 teriam de criar o recurso que hoje é da 16.6 e da 16.7, e crescem 21 pontos. Com a opção B da D11 dela (um coordenador da colaboração), a conversa ficaria com o coordenador, e a 17.7 e a 17.9 mudam de desenho. As fatias 17.1, 17.2, 17.3 e 17.6 não mudam em nenhum dos casos.

**Ordem recomendada.** 17.1; 17.2; 17.3; 17.4; 17.5; 17.6; 17.7; 17.9; 17.10; 17.8; 17.12; 17.13; 17.11; 17.14. As primeiras são as que menos tocam os arquivos da jarvis: até a 17.6, da lista dela, só o `openapi.yaml` do `process` e, no painel, `model/document.ts` e `properties/`. Da 17.8 à 17.13, a ordem segue a chegada da fatia vizinha que cada uma espera.

### 17.1. Conversas na colaboração: modelo, regras e tabela

- **Objetivo:** Quem modela cria conversas na colaboração do processo, escolhe quem participa e agrupa os fluxos de mensagem em cada uma, numa seção da aba Colaboração, que cria sozinha o elo de cada participante até a borda do Pool; o serviço guarda, compara, versiona e recusa o que as regras não aceitam.
- **Depende de:** 16.2 (o modelo de participantes e de fluxos, com `Collaboration.java`), que por sua vez espera só a base da parte 1 (#229), já na `main`; nada da F4 à F9; D03, D05, D08, D12 e D28.
- **Estimativa:** 8. Conta: registros, leitura estrita e ida e volta (2), forma canônica e comparação (1), regras do nó e do elo (2), seção Conversas da aba (2), testes e e2e (1). A observabilidade não soma: são só códigos de validação.
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process`, com códigos de validação; e, do PR #229, `CanonicalDeclarations.java`, `RevisionDiff.java` e `comparison-view.ts`, poucas linhas em cada um. Os registros novos ficam em arquivos próprios.
- **Nos três desenhos (editor, execução e impressão):** nada ainda: a conversa aparece na tabela da aba, que diz que o desenho dela vem na 17.2. Os três desenhos ficam como a 16.3 os deixou.
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e; `run` e `run-worker` só são implantados de novo, antes do painel, porque leem o documento com a mesma lib estrita.
- **Requisitos (7):** 04:04-027, 05:05-029, 05:05-032, 05:05-033, 05:05-036, 05:05-038, 05:05-063.
- **Casos da suíte de conformidade (0):** nenhum id do índice; a prova é a da tabela abaixo.
- **Ordem dentro da fatia:** Registros e ida e volta; hash e comparação; regras; aba; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ConversationNode.java (novo: interface selada, com o caso `Conversation`), PG/ConversationLink.java e ConversationNodes.java (novos: o elo, e as buscas por nível), PG/InteractionNode.java (novo na 16.2; o nó de conversação como terceiro caso), PG/Collaboration.java (novo na 16.2; as duas listas).
  - Documento: PD/ConversationReader.java e ConversationWriter.java (novos), chamados por PD/CollaborationReader.java e CollaborationWriter.java (novos na 16.2).
  - Validação: PC/domain/model/ConversationRules.java (novo), chamado ao lado de CollaborationRules.java (novo na 16.2), PC/domain/model/CanonicalDeclarations.java e RevisionDiff.java (da base).
  - Contrato: apps/backend/process/openapi/openapi.yaml (códigos).
  - Painel: FE/definitions/conversation-section.tsx e conversation-row.tsx (novos), FE/definitions/collaboration-tab.tsx (novo na 16.2), FE/model/conversations.ts (novo), FE/model/collaboration.ts (novo na 16.2), FE/comparison-view.ts, FE/validation-issues.ts.
  - Testes, ao lado dos da base: packages/process-document/src/test/java/dev/processplatform/process/document/GraphDocumentConversationTest.java (novo), apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/ConversationRulesTest.java (novo), casos novos em GraphHashTest.java e RevisionDiffTest.java.
  - E2E: E2E/process-conversations.spec.ts (novo), E2E/support/process-service/validation-answers.ts.
- **Observabilidade:** a fatia só muda o documento e a validação.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota para gravar o rascunho, validar e publicar.
  - Escreve: os códigos da seção 4.3, com a conversa ou o elo e o texto em português na lista de problemas; na comparação de versões, a conversa que entrou, saiu ou mudou. Nada no log: a recusa da validação é resposta, e não falha.
  - Arquivos: PC/domain/model/ConversationRules.java (novo), FE/validation-issues.ts, FE/comparison-view.ts.
  - Prova: teste de cada código; teste de que o hash do documento de referência não muda sem conversa e muda com ela.
  - No fechamento: publicar uma conversa com um participante só e achar o `422` da rota no dashboard **Serviço** do `process`.

| Requisito            | Prova                                                                                                                                                                                                                                                                                        |
| -------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-027, 05:05-033 | teste e e2e: de três fluxos, dois entram na conversa pela tabela, o terceiro continua válido fora dela, o fluxo que não é da colaboração é recusado (`conversation-flow-unknown`), e o que liga quem não está na conversa também (`conversation-flow-participant`); pôr e tirar um fluxo     |
| 05:05-029, 05:05-038 | teste de ida e volta: id, nome, descrição e valores de extensão da conversa; id repetido com qualquer outra declaração sai como `duplicate-declaration-id`; membro que é de outra variante recusa com o caminho no documento                                                                 |
| 05:05-032, 05:05-036 | teste: um participante recusa na publicação (`conversation-participants-missing`) e grava no rascunho; dois e três passam; quem não é da colaboração recusa (`conversation-participant-unknown`); o multi-instância com dois elos passa a contar quando a 16.10 criar a multiplicidade (D03) |
| 05:05-063            | teste de ida e volta: id, nome, descrição, extensões e as duas pontas do elo; e2e: escolher um participante na tabela cria o elo dele, e tirá-lo o remove                                                                                                                                    |

### 17.2. Hexágono, elo duplo e a vista Conversas nos três desenhos

- **Objetivo:** A conversa aparece no diagrama: o hexágono entre os Pools, com o elo de linha dupla até o participante, a atividade ou o evento. A pessoa cria, liga, agrupa fluxos, alterna entre a vista Conversas e a vista Fluxos e expande uma conversa no lugar. O diagrama da execução e a impressão mostram o mesmo.
- **Depende de:** 17.1; 16.3, que põe o Pool e o fluxo no canvas e já espera a 19.1 (#174) e a 6.2 (#161); D07, D08, D12, D22 e D23.
- **Estimativa:** 13. Conta: hexágono em SVG com o rótulo de fora (2), elo duplo preso à borda e à etapa (3), as duas vistas e o expandir, com as posições (3), criar, ligar, agrupar e propriedades, com teclado (3), execução e impressão (2), testes e e2e nos dois temas (2). Dá 15; o valor mais próximo da escala é 13. A observabilidade não soma: nada sai do navegador.
- **Toca arquivos do primeiro pacote da jarvis:** `model/document.ts` (a posição, em `diagram`) e `properties/` (dois arquivos novos e o `properties-panel.tsx`). E, do PR #229, `node-types.ts` e `use-process-editor.ts`. Os arquivos de `edges/`, `print/`, `viewer/` e estilos não estão na lista.
- **Nos três desenhos (editor, execução e impressão):** os três são o objeto da fatia. O hexágono e o elo usam os mesmos componentes no editor, no visor da execução (que a simulação também usa) e nas folhas impressas, e o e2e compara os três. Na impressão, o elo cortado leva o Off-Page Connector, com um hexágono pequeno ao lado da letra, no molde da D28 da parte 16.
- **Projetos:** backoffice, backoffice-e2e.
- **Requisitos (18):** 04:04-016, 05:05-001, 05:05-002, 05:05-006, 05:05-012, 05:05-028, 05:05-030, 05:05-031, 05:05-037, 05:05-059, 05:05-060, 05:05-061, 05:05-064, 05:05-065, 05:05-066, 05:05-067, 05:05-068, 05:05-069.
- **Casos da suíte de conformidade (0):** nenhum id do índice; a prova é a da tabela abaixo.
- **Ordem dentro da fatia:** Função pura da vista; hexágono; elo; edição; execução; impressão; e2e.
- **Arquivos por camada:**
  - Modelo: FE/model/conversation-view.ts (novo: função pura que recebe a colaboração, a vista e o que está expandido, e devolve nós, elos e fluxos a desenhar), FE/model/conversation-layout.ts (novo: posição em `diagram.conversations`), FE/model/conversations.ts (novo na 17.1), FE/model/document.ts, FE/model/auto-layout.ts.
  - Desenho: FE/nodes/conversation-node.tsx (novo), FE/nodes/node-types.ts, FE/edges/conversation-link-edge.tsx (novo), FE/edges/process-edge.tsx (registro do tipo), FE/collaboration-graph.ts (novo na 16.3), SCSS/_process-notation.scss e _custom.scss.
  - Edição: FE/conversation-commands.ts (novo), FE/use-process-editor.ts, FE/block-palette.tsx (a Conversa no grupo Colaboração, da 16.3), FE/editor-toolbar.tsx (Fluxos ou Conversas), FE/properties/conversation-properties.tsx e conversation-link-properties.tsx (novos), FE/properties/properties-panel.tsx.
  - Diagrama da execução: FE/viewer/run-canvas.tsx, run-node-types.tsx, run-edge.tsx e run-legend.tsx.
  - Impressão: FE/print/measure-level.ts, print-levels.ts, print-pages.ts, line-area.ts e off-page-connector.tsx.
  - Documentação: ADR/0016-react-flow-no-editor-de-processos.md, apps/frontend/backoffice/README.md.
  - E2E: E2E/process-conversation-diagram.spec.ts (novo), E2E/process-print.spec.ts, E2E/support/flow-geometry.ts.
- **Observabilidade:** nenhum sinal novo: muda só o que o navegador desenha.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota do rascunho.
  - Escreve: na tela, o motivo do elo recusado, no mesmo aviso do canvas (`FE/process-canvas.tsx:114` `editor.reportRefusal(state);`), e o que saiu junto quando uma conversa é removida (os elos dela; os fluxos ficam).
  - Arquivos: FE/conversation-commands.ts (novo).
  - Prova: teste: remover a conversa remove os elos, mantém os fluxos e diz quantos; teste do hash: mover, expandir e trocar a vista não mudam a versão.
  - No fechamento: abrir no Floci o desenho da Figura 9.28 no editor, na execução e na impressão, e comparar os três.

| Requisito                       | Prova                                                                                                                                                                                            |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 04:04-016, 05:05-059            | e2e: criar dois elos arrastando, salvar, reabrir, desfazer e apagar; teste: os elos ficam fora de `graph.edges`                                                                                  |
| 05:05-001                       | e2e: criar a conversa numa vista e conferir participantes, fluxos e anotação na outra, sem perda                                                                                                 |
| 05:05-002, 05:05-061            | e2e da Figura 9.28: uma conversa ligada a três etapas do processo aberto, outra ligada só à borda do Pool, e um Pool fechado ao lado                                                             |
| 05:05-006                       | e2e das Figuras 9.16 e 9.17: expandir a conversa mostra os quatro fluxos no lugar do hexágono, e recolher volta                                                                                  |
| 05:05-012                       | e2e: três Pools ligados ao mesmo hexágono                                                                                                                                                        |
| 05:05-028, 05:05-065, 05:05-066 | e2e: o elo nasce do Pool, da etapa e do hexágono, nos dois sentidos; a etapa que sai do processo solta a ponta para a borda do Pool                                                              |
| 05:05-030                       | teste do componente e e2e: nome vazio, nome repetido em dois nós e nome longo, sempre fora da forma                                                                                              |
| 05:05-031                       | e2e: ligar um Pool inclui o participante, tirar o último elo o retira, e a divergência gravada fora da tela é recusada (`conversation-link-mismatch`)                                            |
| 05:05-037, 05:05-060            | teste do componente e e2e, pelo estilo calculado, nos dois temas: hexágono de linha única e fina; elo com dois traços finos, sem seta, também com problema, com seleção e na folha impressa      |
| 05:05-064                       | e2e: o nome do elo no meio da linha, editável e mantido ao reabrir                                                                                                                               |
| 05:05-067, 05:05-068, 05:05-069 | teste da regra `conversation-link-ends` no serviço e no painel, com a mesma lista de exemplos; e2e: Pool a Pool, hexágono a hexágono e a origem reconectada a um Pool são recusados com o motivo |

### 17.3. Sub-Conversation: níveis, expandir e abrir

- **Objetivo:** Uma conversa pode conter fluxos, conversas e outras Sub-Conversations, em qualquer número de níveis; a pessoa expande no lugar, abre só aquele pedaço e volta pela trilha.
- **Depende de:** 17.2; D09, D22 e D31.
- **Estimativa:** 8. Conta: variante recursiva, com leitura, hash e regras por nível (2), expandir no lugar e abrir com trilha (3), mover para dentro e para fora (1), marcador nos três desenhos (1), casos, testes e e2e (1).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process` (códigos com o caminho do nível); em `properties/`, só um arquivo novo da 17.2; e, do PR #229, `CanonicalDeclarations.java`.
- **Nos três desenhos (editor, execução e impressão):** o quadrado com o sinal de mais, no centro da base do hexágono, sai nos três. Na impressão, a Sub-Conversation fechada sai como nó, e a expandida, como o conteúdo dela.
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e.
- **Requisitos (8):** 05:05-017, 05:05-022, 05:05-039, 05:05-040, 05:05-041, 05:05-042, 05:05-043, 05:05-044.
- **Casos da suíte de conformidade (2):** 05:05-017, 05:05-040.
- **Ordem dentro da fatia:** Variante e funções por nível; casos; regras; expandir; abrir; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ConversationNode.java e ConversationNodes.java (novos na 17.1; a variante `SubConversation` e o caminho de cada nó), PD/ConversationReader.java e ConversationWriter.java (novos na 17.1).
  - Validação: PC/domain/model/ConversationRules.java (novo na 17.1), PC/domain/model/CanonicalDeclarations.java (da base).
  - Contrato: apps/backend/process/openapi/openapi.yaml (códigos).
  - Painel: FE/model/conversation-view.ts (novo na 17.2), FE/conversation-breadcrumb.tsx (novo, no molde de subprocess-breadcrumb.tsx), FE/nodes/conversation-node.tsx (novo na 17.2; o marcador), FE/conversation-commands.ts (novo na 17.2), FE/properties/conversation-properties.tsx (novo na 17.2).
  - E2E e suíte: E2E/process-sub-conversations.spec.ts (novo), PGT/conformance/ConversationCases.java (novo) e ConformanceCases.java (registro).
- **Observabilidade:** a fatia muda documento, validação e desenho.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota do rascunho e da publicação.
  - Escreve: os códigos `conversation-participant-outside-parent` e `conversation-flow-repeated`, com o caminho até o nível; na tela, o nó fechado mostra a marca de problema quando o problema está dentro dele.
  - Arquivos: PC/domain/model/ConversationRules.java (novo na 17.1), FE/validation-issues.ts.
  - Prova: teste de cada código com três níveis; e2e: o problema de dentro aparece no nó fechado, e o clique abre o nível certo.
  - No fechamento: publicar um diagrama de três níveis com um participante a mais no último e achar o `422` da rota no dashboard **Serviço** do `process`.

| Requisito            | Prova                                                                                                                                                                                                        |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 05:05-017            | caso da suíte: os fluxos do nó são os dele mais os de todos os níveis de dentro, e nenhum traz ordem; e2e das Figuras 9.19 a 9.21: abrir Delivery Negotiations mostra a conversa Variations e os três fluxos |
| 05:05-022            | e2e com três níveis e volta a qualquer um pela trilha; teste com vinte níveis, sem teto                                                                                                                      |
| 05:05-039, 05:05-044 | teste de ida e volta da variante, com os nós de dentro; e2e: criar pela biblioteca e a partir de nós e fluxos já desenhados                                                                                  |
| 05:05-040            | caso da suíte: com o nó aberto ou fechado, as conversas de cada fluxo são as mesmas; e2e: abrir dois níveis e voltar                                                                                         |
| 05:05-041            | teste: o participante que o nó de cima não tem é recusado; e2e: o nível aberto mostra só os Pools do nó, sem criar outro                                                                                     |
| 05:05-042, 05:05-043 | teste do componente e e2e, pelo estilo calculado: linha única e fina, quadrado pequeno com o sinal de mais, no centro da base, dentro da forma                                                               |

### 17.4. Conversas na colaboração do espaço e GlobalConversation

- **Objetivo:** A colaboração do espaço, com muitos Pools, mostra as conversas de um domínio numa vista só; e quem modela cria, publica e arquiva uma GlobalConversation, a definição de conversa para reutilizar.
- **Depende de:** 17.3; 16.6 (a colaboração do espaço) e 16.7 (as versões dela); D10, D12, D13 e D29.
- **Estimativa:** 5. Conta: tipo no agregado, regras de conteúdo e filtro (2), criação e editor por tipo (2), conversas no canvas de vários Pools (1), testes e e2e (1). Dá 6; o valor mais próximo da escala é 5.
- **Toca arquivos do primeiro pacote da jarvis:** só o `openapi.yaml` do `process`: o campo `type` nas rotas da 16.6 e o filtro da lista.
- **Nos três desenhos (editor, execução e impressão):** o canvas da colaboração do espaço usa os mesmos componentes, e a impressão em folhas vale para ele. A colaboração em execução é da 17.7.
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e.
- **Requisitos (3):** 05:05-011, 05:05-055, 05:05-056.
- **Casos da suíte de conformidade (0):** nenhum id do índice; a prova é a da tabela abaixo.
- **Ordem dentro da fatia:** Tipo e regras; rotas; criação e lista; editor por tipo; canvas do domínio; e2e.
- **Arquivos por camada:**
  - Modelo e núcleo: PG/CollaborationType.java (novo), PG/Collaboration.java (novo na 16.2; o tipo), PC/domain/model/GlobalConversationRules.java (novo), PC/domain/model/CollaborationDefinition.java (novo na 16.6), PC/application/service/ (criar e listar colaborações, novos na 16.6; o tipo e o filtro).
  - Aplicação: PA/in/rest/CollaborationsResource.java e PA/out/persistence/DynamoCollaborations.java (novos na 16.6), PA/out/persistence/ProcessTable.java, apps/backend/process/openapi/openapi.yaml.
  - BFF: nenhuma rota nova: o tipo vai no corpo e no filtro da lista, nas rotas da 16.6.
  - Painel: FE/colaboracoes/ (nova na 16.6; filtro por tipo, diálogo de criação e editor por tipo), FE/block-palette.tsx (o que cada tipo oferece), SH/api/collaboration-api.ts (novo na 16.6).
  - E2E: E2E/global-conversations.spec.ts (novo), E2E/support/process-service/collaboration-handlers.ts (novo na 16.6).
- **Observabilidade:** as rotas são as da 16.6 e da 16.7, com um campo a mais.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota; o autor e o instante, gravados na versão.
  - Escreve: os códigos `global-conversation-has-nodes`, `global-conversation-has-process` e `global-conversation-unused-member` (aviso), com o texto no painel. A linha do `process` sai sem o `workspaceId`, que é a lacuna 4 da base e está na issue única da entrega.
  - Arquivos: FE/validation-issues.ts, SH/api/process-errors.ts.
  - Prova: teste de cada código, com um documento importado que traz associação; e2e: a tela do tipo não oferece o hexágono.
  - No fechamento: criar, publicar e arquivar uma GlobalConversation pela tela, e achar as rotas no dashboard **Serviço** do `process`.

| Requisito | Prova                                                                                                                                                                                          |
| --------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 05:05-011 | e2e da Figura 9.18: dez Pools e quinze hexágonos na mesma colaboração do espaço, com um sem nome e dois de nome igual, lidos inteiros na tela e na impressão; posição guardada                 |
| 05:05-055 | teste de ida e volta: os mesmos membros da colaboração, sem nenhum próprio; o `isClosed` e as chaves valem para os dois tipos na fatia que os cria (16.9 e 17.6); e2e: editar com a mesma tela |
| 05:05-056 | teste: qualquer variante do nó, em qualquer nível, recusa com `global-conversation-has-nodes`; e2e: a biblioteca sem os nós de conversação                                                     |

### 17.5. Call Conversation: alvo, versão fixa e participantes casados

- **Objetivo:** Uma colaboração usa uma GlobalConversation, ou outra colaboração, por um nó de chamada: a pessoa escolhe a versão, casa os participantes, e cada elo mostra o nome do participante da definição chamada.
- **Depende de:** 17.4; a 16.12, que cria `ParticipantAssociation.java` e `ParticipantMapping.java`: se ela ainda não entrou, esta fatia os cria com a forma da D24 da parte 16; D02, D20 e D21.
- **Estimativa:** 8. Conta: variante, alvo e resolução da cadeia na publicação (2), associações, dedução e regras (2), as duas formas e o nome no elo (1), seletor e tabela de pares (2), quem chama (1), caso, testes e e2e (2). Dá 10; o valor mais próximo da escala é 8.
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process` e `properties/`.
- **Nos três desenhos (editor, execução e impressão):** as duas formas de linha grossa, com e sem o quadrado, e o nome do participante no elo saem nos três. Expandir a chamada mostra os fluxos da definição, só para leitura.
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e.
- **Requisitos (10):** 05:05-003, 05:05-021, 05:05-027, 05:05-047, 05:05-048, 05:05-049, 05:05-053, 05:05-054, 05:05-070, 05:05-071.
- **Casos da suíte de conformidade (1):** 05:05-071.
- **Ordem dentro da fatia:** Variante e resolução; associações e dedução; caso; regras; formas; seletor e tabela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ConversationNode.java (novo na 17.1; a variante `CallConversation`), PG/CalledCollaboration.java (novo, no molde de CalledProcess.java), PG/ParticipantAssociation.java e ParticipantMapping.java (novos na 16.12, ou aqui), PD/ConversationReader.java e ConversationWriter.java (novos na 17.1).
  - Núcleo: PC/domain/model/CallConversationRules.java (novo), PC/domain/model/ResolvedConversations.java (novo: a cadeia resolvida, guardada com a versão), PC/application/service/PublishVersion.java e PublishCollaboration.java (novo na 16.7).
  - Aplicação: PA/out/persistence/ProcessTable.java (uso da definição chamada, no molde do uso das conexões), PA/out/persistence/DynamoVersions.java, PA/in/rest/VersionResponse.java, apps/backend/process/openapi/openapi.yaml.
  - Painel: FE/properties/call-conversation-fields.tsx (novo), FE/properties/participant-associations.tsx (novo na 16.12, ou aqui), FE/nodes/conversation-node.tsx e FE/edges/conversation-link-edge.tsx (novos na 17.2), FE/colaboracoes/ (nova na 16.6; "Usada por").
  - E2E e suíte: E2E/call-conversations.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** a resolução acontece na publicação, e a pessoa vê o que foi deduzido.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota.
  - Escreve: os códigos `called-collaboration-missing`, `called-collaboration-unknown`, `call-conversation-has-flows`, `participant-not-associated` (aviso, da 16.12) e `association-end-unknown` (da 16.12). A tabela de pares diz quais foram declarados e quais a plataforma deduziu pelo mesmo parceiro. Nenhuma linha nova no log: a dedução sai na resposta da validação.
  - Arquivos: PC/domain/model/CallConversationRules.java (novo), FE/validation-issues.ts, SH/api/process-errors.ts.
  - Prova: teste de cada código; teste da resposta com o par deduzido marcado; e2e: a tabela mostra a origem de cada par.
  - No fechamento: publicar uma chamada com um participante sem par e ver o aviso na lista de problemas.

| Requisito                       | Prova                                                                                                                                                                                   |
| ------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 05:05-003, 05:05-027            | e2e: incluir pela biblioteca as três variantes do nó e o elo; teste: as regras comuns aplicadas às três por um caminho só                                                               |
| 05:05-021, 05:05-047, 05:05-048 | teste do componente e e2e das quatro formas da Table 12.34: linha fina ou grossa, com ou sem o quadrado; trocar o alvo de GlobalConversation para Collaboration faz o quadrado aparecer |
| 05:05-049, 05:05-053            | teste de ida e volta da variante; o fluxo gravado nela é recusado (`call-conversation-has-flows`); e2e: os fluxos da definição aparecem só para leitura                                 |
| 05:05-054                       | e2e: criar uma GlobalConversation, publicar e chamá-la de duas colaborações; a tela dela diz quem a usa                                                                                 |
| 05:05-070                       | e2e da Figura 9.30: Credit Agency no elo da Financial Company e Buyer no do Retailer; com nome próprio no elo, os dois aparecem                                                         |
| 05:05-071                       | caso da suíte: a função do par devolve o participante de fora para cada um de dentro, com par declarado, deduzido e ausente; e2e: trocar o par muda o nome no elo                       |

### 17.6. Chaves de correlação da conversa

- **Objetivo:** A conversa diz por que chave as trocas dela são reconhecidas; a tela mostra a chave embaixo do nome e, em cada fluxo, todas as chaves que valem para ele e de onde vem cada uma.
- **Depende de:** 17.4; F5 (#183), que cria a chave, a propriedade e a extração, e F9 (#187), que liga a mensagem ao fluxo e as chaves à colaboração; D05, D16 e D31.
- **Estimativa:** 5. Conta: referência às chaves e função das chaves de cada fluxo (2), regra da extração (1), chave no nó e lista por fluxo na tela (1), caso, testes e e2e (1).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process` e `properties/`.
- **Nos três desenhos (editor, execução e impressão):** o nome da chave, entre parênteses, embaixo do nome da conversa, sai nos três.
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e.
- **Requisitos (3):** 05:05-018, 05:05-045, 05:05-057.
- **Casos da suíte de conformidade (1):** 05:05-018.
- **Ordem dentro da fatia:** Referência e função pura; caso; regra; tela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ConversationKeys.java (novo: função pura que dá, por fluxo, as chaves da colaboração e de cada nó do caminho, com a origem), PG/ConversationNode.java (novo na 17.1), PD/ConversationReader.java e ConversationWriter.java (novos na 17.1).
  - Validação: PC/domain/model/ConversationKeyRules.java (novo), ao lado de CorrelationRules.java (novo na F5 da parte 1).
  - Contrato: apps/backend/process/openapi/openapi.yaml (códigos).
  - Painel: FE/model/conversation-keys.ts (novo), FE/properties/conversation-properties.tsx (novo na 17.2), FE/properties/message-flow-properties.tsx (novo na 16.3; as chaves do fluxo), FE/nodes/conversation-node.tsx (novo na 17.2).
  - E2E e suíte: E2E/process-conversation-keys.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** a fatia só muda o documento, a validação e a tela.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota.
  - Escreve: os códigos `conversation-key-unknown` e `conversation-key-without-extraction`, com a conversa, o fluxo e o nome da mensagem que não tem como dar a chave, e o aviso `conversation-without-key` (D15).
  - Arquivos: PC/domain/model/ConversationKeyRules.java (novo), FE/validation-issues.ts.
  - Prova: teste de cada código com dois níveis; e2e: o aviso diz qual conversa.
  - No fechamento: publicar uma conversa cuja chave uma das mensagens não traz e ver o problema com o nome da mensagem.

| Requisito | Prova                                                                                                                                                                                                         |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 05:05-018 | caso da suíte: o fluxo de dentro tem a chave do pedido e a da variação, e o de fora, só a do pedido; e2e das Figuras 9.19 e 9.20: "Delivery Negotiations (Order ID)" e "Variations (Variation ID)" no desenho |
| 05:05-045 | teste: cada nó de dentro com os próprios fluxos e chaves; lista vazia no rascunho; e2e: mover um nó para dentro e para fora muda as chaves dos fluxos dele                                                    |
| 05:05-057 | e2e: publicar uma GlobalConversation com dois participantes, dois fluxos e uma chave, sem associação nem artefato                                                                                             |

### 17.7. A conversa em execução: nasce, recebe e aparece na tela

- **Objetivo:** A primeira mensagem de uma conversa a abre; as seguintes chegam às execuções que participam dela; e a pessoa vê, na colaboração em execução, cada conversa com quem participa, as chaves, as trocas feitas e as que faltam.
- **Depende de:** 17.6; 16.8 (#171), que cria a instância de colaboração, e por ela a 16.4 e a 16.5; F4, F5 e F9 da parte 1 (#182, #183 e #187); D01, D11, D14, D15 e D16. A F7 (#185) não é precisa: o texto diz que a troca simples pode ser descrita por uma operação, e não que precisa.
- **Estimativa:** 13. Conta: registro da conversa, com abertura, entrada e fim por gravação condicional (3), conversas no plano, no envio e na chegada (3), conversa sem chave e disputa (1), rotas e contrato (1), lista, detalhe e atalho na tela (3), história, casos e e2e (2), observabilidade (1). Dá 14; o valor mais próximo da escala é 13.
- **Toca arquivos do primeiro pacote da jarvis:** `RunStep.java`, `RunCompiler.java`, `RunEvent.java`, `RunEffect.java`, `Interpreter.java` e o `openapi.yaml` do `run`; e, do PR #229, o workflow, os fatos e a projeção.
- **Nos três desenhos (editor, execução e impressão):** na execução e na impressão dela, o hexágono mostra o número de trocas feitas e a situação (em andamento ou encerrada), numa etiqueta. O editor não muda.
- **Projetos:** process-graph, run-core, run-persistence, run-worker, run, contracts, process-core, process, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos (11):** 01:01-014, 01:01-035, 04:04-014, 04:04-028, 04:04-146, 05:05-004, 05:05-007, 05:05-010, 05:05-034, 05:05-035, 05:05-062.
- **Casos da suíte de conformidade (4):** 04:04-146, 05:05-007, 05:05-010, 05:05-062.
- **Ordem dentro da fatia:** Função pura e casos; registro; envio e entrega; rotas; tela; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/ConversationMatch.java (novo: o casamento por nível, da D16), PG/RunCompiler.java e RunStep.java (as conversas de cada fluxo da etapa), RunEvent.java e RunEffect.java (a mensagem com as conversas), Interpreter.java, RunState.java (os valores das chaves por conversa).
  - Núcleo do run: RC/domain/model/Conversation.java (novo na F4 da parte 3, ou aqui, com a forma da seção 4.6), RC/domain/model/ConversationId.java e ConversationMember.java (novos), RC/domain/port/out/Conversations.java (novo), RC/application/service/EnterConversation.java, ListConversations.java e ViewConversation.java (novos), RC/domain/model/ProcessRun.java e RunFact.java.
  - Persistência: RP/DynamoConversations.java (novo), RP/RunTable.java, RP/EventBodies.java e EventMeasures.java.
  - Worker: a rota da mensagem da F5 em RW/adapters/in/queue/, RW/adapters/in/engine/InterpreterWorkflow.java (marcador `conversations`), RunInput.java, EffectView.java, EffectTranslation.java, apps/backend/run/worker/src/test/resources/histories/conversations.json (novo).
  - API e contratos: RA/in/rest/ConversationsResource.java (novo), apps/backend/run/openapi/openapi.yaml, CT/schemas/ (o `run.message-sent.v1` da F4 leva as conversas, opcional).
  - BFF: BFF/run_routes.go.
  - Validação no process: PC/domain/model/ConversationExchangeRules.java (novo: o elo sem troca e o fluxo que nenhuma etapa executa).
  - Painel: FE/colaboracoes/ (nova na 16.6; conversas na aba Em execução), FE/execucao/run-situation.tsx, FE/viewer/run-step-records.tsx, SH/api/run-api.ts, SH/process/timeline-text.ts.
  - E2E e suíte: E2E/conversation-runs.spec.ts (novo), E2E/support/run-service/, PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** a pessoa vê em que conversa cada mensagem passou, e a disputa nunca é silenciosa.
  - Vem sozinho: a linha do tempo, a outbox e o registro de mudanças de cada fato (`RP/CommandRecords.java:126` `TimelineItem.of(workspace, written.run(), facts.get(position),`); o trace que liga o envio à entrega; a idade e as chaves da mensagem (`RW/adapters/in/queue/InboxPoller.java:236` `measureAge(parsed, message);`); a `request_completed` das rotas novas, com `workspaceId`.
  - Escreve: **Fato:** `run.conversation-entered.v1`, com a conversa, o nome do nó, o participante e se a execução a abriu ou entrou numa que já existia; sem esquema, porque ninguém de fora o consome. **Fatos da F4:** o envio e o recebimento passam a levar as conversas. **Medida:** `ConversationEntered`, uma por fato, com `mode` (`opened` ou `entered`). **Log na rota:** `INFO` `Conversa já aberta por outra mensagem; esta seguiu para ela`, quando duas chegam juntas, com a conversa e o **nome** da chave. A chave que falta ou diverge já sai como `mismatched`, em `WARN`, pela F5. **Log no workflow:** `INFO` `Execução encerrada sai das conversas run={} operação={} conversas={}`. **Painel:** quadro `Conversas abertas`.
  - Arquivos: RC/domain/model/RunFact.java, RP/EventBodies.java, RP/EventMeasures.java, OB/MetricLines.java, a rota da F5 em RW/adapters/in/queue/, RW/adapters/in/engine/InterpreterWorkflow.java, SH/process/timeline-text.ts, OST/config/grafana-dashboard-runs.json.
  - Prova: teste do corpo, do texto e da medida do fato; teste da rota com duas mensagens ao mesmo tempo: uma abre, a outra entra, com a linha e as chaves; teste que procura o valor da chave em todas as linhas, medidas e chaves de tabela e não o acha; a história nas duas listas de replay (`RWT/adapters/in/engine/RecordedHistoriesReplayTest.java:72` `private static final List<String> HISTORIES = List.of("person-steps",` e `RWT/adapters/in/engine/WorkflowTracingReplayTest.java:68` `private static final List<String> HISTORIES = List.of("person-steps",`).
  - No fechamento: no Floci, comprador e fornecedor trocando pedido e resposta de dois pedidos ao mesmo tempo: abrir as duas conversas, seguir o trace e ver os fatos nas duas linhas do tempo.

| Requisito                       | Prova                                                                                                                                                                                                                             |
| ------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-014                       | e2e: montar pela tela o diagrama da Figura 9.16, com dois Pools, uma conversa e dois elos, publicar, executar e abrir a conversa                                                                                                  |
| 01:01-035, 04:04-014, 05:05-034 | e2e: a conversa com dois fluxos e duas chaves; a segunda mensagem acha a execução por qualquer uma delas                                                                                                                          |
| 04:04-028, 05:05-004, 05:05-035 | e2e do exemplo do texto: as trocas de um pedido, entre dois processos, ficam numa conversa com a chave dele; a mesma troca sem chave, numa conversa só de conceito                                                                |
| 04:04-146                       | caso da suíte: a conversa definida só na colaboração do processo, sem ser mostrada, dá as chaves do envio e da espera; e2e com a colaboração escondida                                                                            |
| 05:05-007                       | casos da suíte: pedido e resposta; e uma troca entre três participantes, com dias entre as mensagens e a conversa aberta o tempo todo                                                                                             |
| 05:05-010                       | caso da suíte: o efeito de envio de um processo vira acontecimento no outro pela conversa; teste do aviso `conversation-flow-not-executed`; e2e: a conversa mostra as trocas feitas, as que faltam e o caminho para cada execução |
| 05:05-062                       | caso da suíte: a mensagem da conversa chega à espera dentro do subprocesso ligado pelo elo; teste do aviso `conversation-link-without-exchange` com três níveis e com a versão chamada                                            |

### 17.8. Conversa dentro de conversa: chaves de todos os níveis

- **Objetivo:** Um pedido com duas variações abertas ao mesmo tempo funciona: cada variação tem a própria conversa, filha da conversa do pedido, e a resposta chega à variação certa.
- **Depende de:** 17.7; a 6.3 (#161) ou a 10.6 (#165), a que criar primeiro o endereço com número, para haver duas passagens do mesmo subprocesso; D09, D16 e D17.
- **Estimativa:** 8. Conta: conversa por escopo no estado do interpretador (3), abertura e fim da filha com a mãe aberta (2), árvore na tela (1), história, casos e e2e (2).
- **Toca arquivos do primeiro pacote da jarvis:** `Interpreter.java` e o `openapi.yaml` do `run`; e, do PR #229, o workflow.
- **Nos três desenhos (editor, execução e impressão):** na execução, a Sub-Conversation mostra quantas conversas de dentro estão abertas, e abri-la mostra cada uma. A impressão da execução leva o mesmo número.
- **Projetos:** process-graph, run-core, run-persistence, run-worker, run, backoffice, backoffice-e2e.
- **Requisitos (2):** 05:05-019, 05:05-020.
- **Requisito de outra parte que esta fatia destrava:** 02:02-095, da parte 1, no que toca o nó de conversação: as chaves de todas as camadas valem para o fluxo. A coreografia, que o requisito também cita, é da parte 18.
- **Casos da suíte de conformidade (2):** 05:05-019, 05:05-020.
- **Ordem dentro da fatia:** Estado por escopo e casos; filha e mãe no run; tela; e2e.
- **Arquivos por camada:**
  - Interpretador: PG/RunState.java e ConversationMatch.java (novo na 17.7; valores por conversa e por escopo), PG/Interpreter.java, PG/RunRefs.java (só leitura do escopo).
  - Execução: RC/domain/model/Conversation.java (novo na 17.7; a mãe), RC/application/service/EnterConversation.java (novo na 17.7), RP/DynamoConversations.java (novo na 17.7), RW/adapters/in/engine/InterpreterWorkflow.java, apps/backend/run/worker/src/test/resources/histories/sub-conversations.json (novo).
  - API: apps/backend/run/openapi/openapi.yaml (a conversa mãe e as chaves por nível).
  - Painel: FE/colaboracoes/ (nova na 16.6; a árvore de conversas), FE/viewer/run-step-records.tsx.
  - E2E e suíte: E2E/sub-conversation-runs.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** a filha é uma conversa como as outras, com a mãe no registro.
  - Vem sozinho: o fato `run.conversation-entered.v1`, a medida dele e as linhas da rota, que a 17.7 escreve.
  - Escreve: no fato, a conversa mãe; na linha do resultado da entrega, a que diverge diz em que nível a chave não bateu, com o nome dela e sem o valor. **Log no workflow:** `INFO` `Passagem encerrada sai das conversas dela run={} operação={} conversas={}`.
  - Arquivos: RP/EventBodies.java, a rota da F5 em RW/adapters/in/queue/, RW/adapters/in/engine/InterpreterWorkflow.java, SH/process/timeline-text.ts.
  - Prova: teste da rota com a chave de cima igual e a de dentro diferente, com o nível na linha; a história nas duas listas de replay.
  - No fechamento: no Floci, um pedido com duas variações respondidas fora de ordem: conferir a árvore e a linha do tempo.

| Requisito | Prova                                                                                                                                                                          |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 05:05-019 | caso da suíte: a mensagem com o pedido certo e a variação de outra passagem não casa; com os dois certos, casa; e2e: duas variações do mesmo pedido, respondidas fora de ordem |
| 05:05-020 | caso da suíte: troca na mãe, trocas na filha e volta à mãe, que continua aberta; e2e da árvore de conversas                                                                    |

### 17.9. Sobreposição, divisão, junção e refatoração

- **Objetivo:** Uma mensagem pode ser de duas conversas, abrir uma conversa nova a partir de outra ou juntar várias numa só, que encerra as originais; o editor diz a relação entre duas conversas, e a tela da execução mostra de onde cada uma veio e para onde foi.
- **Depende de:** 17.7; D18, D19 e D26.
- **Estimativa:** 13. Conta: mensagem em várias conversas e origem da nova (3), junção, encerramento e recusa da atrasada (3), atributo e relações no editor (2), sinal ligado à conversa (1), tela (1), história, casos e e2e (2), observabilidade (1).
- **Toca arquivos do primeiro pacote da jarvis:** `RunEffect.java` e `RunEvent.java`, o `openapi.yaml` do `process` e o do `run`, e `properties/`; e, do PR #229, `CanonicalDeclarations.java`, o workflow, a rota da difusão e os fatos de sinal.
- **Nos três desenhos (editor, execução e impressão):** nenhuma forma nova: o BPMN não tem marca para as relações. No editor, escolher uma conversa realça as que têm fluxo em comum com ela. Na execução, a conversa encerrada pela junção leva a etiqueta com o nome da que ficou, também na impressão.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run-persistence, run-worker, run, backoffice, backoffice-e2e.
- **Requisitos (4):** 05:05-023, 05:05-024, 05:05-025, 05:05-026.
- **Requisito de outra parte que esta fatia destrava:** 10:10-007, da parte 1: os eventos publicados são agrupados em conversas e podem participar de várias. A fatia entrega para ele a mensagem com a lista de conversas, o evento em mais de uma, e o sinal ligado a uma conversa pelo elo (D26). O alcance em qualquer escopo já está provado na F3 da parte 1. A prova são dois casos novos da suíte com o id dele: a mensagem publicada que conta em duas conversas, e o sinal ligado a uma, com a captura fora dela que também o recebe.
- **Casos da suíte de conformidade (4):** 05:05-023, 05:05-024, 05:05-025, 05:05-026.
- **Ordem dentro da fatia:** Função das relações; casos; várias conversas por mensagem; junção e recusa; sinal; editor; tela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ConversationRelations.java (novo: função pura que classifica sobreposição, divisão possível, junção e refatoração), PG/ConversationNode.java (novo na 17.1; `joinedConversationRefs`), PG/RunEffect.java e RunEvent.java, PD/ConversationReader.java e ConversationWriter.java (novos na 17.1).
  - Validação: PC/domain/model/ConversationRules.java (novo na 17.1), PC/domain/model/CanonicalDeclarations.java (da base).
  - Execução: RC/domain/model/Conversation.java (novo na 17.7; origem e conversa que ficou), RC/application/service/EnterConversation.java (novo na 17.7) e JoinConversations.java (novo), RC/domain/model/RunFact.java, RP/DynamoConversations.java (novo na 17.7), RP/EventBodies.java, a rota da mensagem da F5 e RW/adapters/in/queue/SignalThrownRoute.java, RW/adapters/in/engine/InterpreterWorkflow.java, apps/backend/run/worker/src/test/resources/histories/conversation-relations.json (novo).
  - Contratos: apps/backend/process/openapi/openapi.yaml (códigos), apps/backend/run/openapi/openapi.yaml (origem, situação e recusas).
  - Painel: FE/model/conversation-relations.ts (novo), FE/properties/conversation-relations-field.tsx (novo), FE/colaboracoes/ (nova na 16.6), SH/api/run-errors.ts, SH/process/timeline-text.ts.
  - E2E e suíte: E2E/conversation-relations.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3) e SignalCases.java.
- **Observabilidade:** é a fatia em que uma conversa acaba por decisão do desenho, e cada fim e cada recusa tem lugar na tela.
  - Vem sozinho: o fato, a medida e as linhas da 17.7; a idade, as chaves e o span da mensagem recusada.
  - Escreve: **Fato:** `run.conversation-finalized.v1`, com a conversa encerrada e a que ficou, na linha do tempo de cada execução que participava. **Medida:** `ConversationFinalized`, uma por fato. **Log na rota:** `WARN` `Mensagem recusada: a conversa já se juntou a outra`, com a conversa, a que ficou e o nome da mensagem; `INFO` `Conversas juntadas`, com as duas. **Medida da F4:** `MessageDeliveries`, com o resultado `conversation_finalized`. **Tela:** a lista de recusas da instância ganha esse motivo. **Fatos de sinal da base:** o lançamento e a captura passam a dizer a conversa ligada. **Painel:** quadro `Conversas juntadas e recusas`.
  - Arquivos: RC/domain/model/RunFact.java, RP/EventBodies.java, RP/EventMeasures.java, OB/MetricLines.java, a rota da F5 em RW/adapters/in/queue/, SH/process/timeline-text.ts, OST/config/grafana-dashboard-runs.json.
  - Prova: teste da rota com a mensagem atrasada (a linha, o item e a medida); teste de duas junções ao mesmo tempo, que convergem; a história nas duas listas de replay; e2e da lista de recusas.
  - No fechamento: no Floci, duas conversas que se juntam numa terceira, com uma mensagem atrasada: ver o fato nas execuções, a recusa na tela e a linha no Loki.

| Requisito | Prova                                                                                                                                                                                                                                 |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 05:05-023 | caso da suíte: a mensagem do fluxo em comum conta nas duas conversas e casa pelas chaves das duas; e2e do exemplo do texto: a mensagem de Detailed Shipment Schedule abre Delivery Monitoring, e o pedido de mudança volta à primeira |
| 05:05-024 | caso da suíte: a mensagem de Delivery Planning abre Carrier Planning, que guarda a origem, e as duas seguem sem outra troca em comum; e2e com a execução do outro participante                                                        |
| 05:05-025 | caso da suíte: a mensagem que junta encerra as originais, e a atrasada não muda a execução; teste de `conversation-join-without-flow` e de `conversation-join-cycle`; e2e da recusa                                                   |
| 05:05-026 | caso da suíte: uma conversa dividida em duas, que correm em paralelo e se juntam no fim; e2e: o caminho inteiro na tela                                                                                                               |

### 17.10. Conversa chamada em execução

- **Objetivo:** As chaves e os participantes de uma GlobalConversation, ou de uma colaboração chamada, valem na execução de quem a chama: a mensagem do fluxo de fora casa pelas chaves da definição chamada e chega ao participante de fora que faz o papel do de dentro.
- **Depende de:** 17.5 e 17.7; 16.12 (#171), pela MessageFlowAssociation; D20 e D21.
- **Estimativa:** 8. Conta: chaves e fluxos da definição no plano da execução (2), participante traduzido na entrega e no registro (2), associação de fluxos, com dedução e aviso (2), tabela e tela (1), história, casos e e2e (2). Dá 9; o valor mais próximo da escala é 8.
- **Toca arquivos do primeiro pacote da jarvis:** `RunCompiler.java`, os `openapi.yaml` do `process` e do `run`, e `properties/`; e, do PR #229, o workflow.
- **Nos três desenhos (editor, execução e impressão):** a chamada expandida mostra, em cada fluxo de dentro, o fluxo de fora que o cumpre, ou a marca de que falta um. Na execução, a troca feita aparece nos dois.
- **Projetos:** process-graph, process-core, process, run-core, run-worker, run, backoffice, backoffice-e2e.
- **Requisitos (6):** 04:04-011, 04:04-082, 04:04-109, 05:05-046, 05:05-050, 05:05-052.
- **Requisito de outra parte que esta fatia destrava:** 02:02-096, da parte 1, no que toca a Call Conversation: as chaves de quem chama valem para os fluxos chamados. A Call Choreography é da parte 18.
- **Casos da suíte de conformidade (2):** 04:04-082, 04:04-109.
- **Ordem dentro da fatia:** Associação de fluxos e casos; plano; entrega; regras; tela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/MessageFlowAssociation.java (novo na 16.12), PG/CalledFlowMapping.java (novo: o mapa puro, com a dedução), PG/ConversationKeys.java (novo na 17.6; as chaves de quem chama), PG/RunCompiler.java.
  - Validação: PC/domain/model/CallConversationRules.java e ResolvedConversations.java (novos na 17.5).
  - Execução: RC/domain/model/Conversation.java e ConversationMember.java (novos na 17.7; o participante de dentro), RW/adapters/out/rest/VersionDocument.java (lê a cadeia resolvida), RW/adapters/in/engine/InterpreterWorkflow.java, apps/backend/run/worker/src/test/resources/histories/called-conversation.json (novo).
  - Contratos: apps/backend/process/openapi/openapi.yaml (códigos), apps/backend/run/openapi/openapi.yaml.
  - Painel: FE/properties/message-flow-associations.tsx (novo), FE/properties/call-conversation-fields.tsx (novo na 17.5), FE/colaboracoes/ (nova na 16.6).
  - E2E e suíte: E2E/called-conversation-runs.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** a execução diz de que definição veio a chave e em que papel o participante entrou.
  - Vem sozinho: o fato, a medida e as linhas da 17.7.
  - Escreve: no fato `run.conversation-entered.v1`, a definição chamada, a versão e o papel de dentro; os códigos `called-flow-not-covered` (aviso) e `association-end-unknown`. **Log no workflow:** `INFO` `Conversa chamada em uso run={} operação={} definição={} versão={} fluxos={} deduzidos={}`, uma linha por chamada, no início da execução.
  - Arquivos: RP/EventBodies.java, RW/adapters/in/engine/InterpreterWorkflow.java, FE/validation-issues.ts, SH/process/timeline-text.ts.
  - Prova: teste do workflow com a contagem dos deduzidos; teste do corpo do fato; a história nas duas listas de replay.
  - No fechamento: no Floci, duas colaborações que usam a mesma GlobalConversation, com papéis trocados, e conferir o papel de cada execução.

| Requisito            | Prova                                                                                                                                                                                                      |
| -------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-011, 05:05-046 | e2e: a mesma GlobalConversation chamada de duas colaborações, e uma Collaboration chamada de outra; em cada uma, a mensagem casa pela chave da definição                                                   |
| 04:04-082, 05:05-052 | caso da suíte da Figura 9.30: a mensagem ao Credit Agency vai ao processo da Financial Company; teste: par repetido ou inexistente, em qualquer ponta, é recusado; e2e: cada chamada com os próprios pares |
| 04:04-109            | caso da suíte: o fluxo de fora, declarado ou deduzido, ganha as chaves do de dentro; teste do aviso `called-flow-not-covered`                                                                              |
| 05:05-050            | e2e: escolher o alvo entre os dois tipos, publicar, ver o aviso de versão mais nova e trocar; teste: sem alvo, grava e não publica                                                                         |

### 17.11. Um ou muitos participantes na conversa

- **Objetivo:** A conversa mostra, pelo Pool, se é com um ou com muitos; vários membros do participante multi-instância entram na mesma conversa, e a pessoa vê quantos e quais.
- **Depende de:** 17.7; 16.10 (#171), que cria a multiplicidade, o marcador e a contagem; D03 e D04.
- **Estimativa:** 3. Conta: mínimo de um e regra do zero (1), vários membros do mesmo participante (1), tela, testes e e2e (1).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process` (um código) e `properties/`; na 16.10 estão as mudanças do motor.
- **Nos três desenhos (editor, execução e impressão):** o marcador de três linhas já sai no Pool dos três desenhos, pela 16.10; esta fatia o prova também na vista Conversas. Na execução, o elo leva o número de membros que entraram.
- **Projetos:** process-core, process, run-core, run-persistence, run, backoffice, backoffice-e2e.
- **Requisitos (2):** 05:05-013, 05:05-014.
- **Casos da suíte de conformidade (0):** nenhum id do índice; a prova é a da tabela abaixo.
- **Ordem dentro da fatia:** Regra; membros; tela; e2e.
- **Arquivos por camada:**
  - Validação: PC/domain/model/ConversationRules.java (novo na 17.1), apps/backend/process/openapi/openapi.yaml.
  - Execução: RC/domain/model/Conversation.java e ConversationMember.java (novos na 17.7; mais de um membro por participante, quando ele é multi-instância), RP/DynamoConversations.java (novo na 17.7).
  - Painel: FE/properties/pool-properties.tsx (novo na 16.3), FE/edges/conversation-link-edge.tsx (novo na 17.2), FE/colaboracoes/ (nova na 16.6).
  - E2E: E2E/conversation-participants.spec.ts (novo).
- **Observabilidade:** cada membro que entra já é um fato da 17.7, e a faixa de participantes já é da 16.10.
  - Vem sozinho: o fato `run.conversation-entered.v1` por membro, com a medida; os incidentes e as recusas da 16.10.
  - Escreve: o código `conversation-participant-zero`, com o texto no painel; nenhuma linha nova.
  - Arquivos: PC/domain/model/ConversationRules.java (novo na 17.1), FE/validation-issues.ts.
  - Prova: teste do código com o zero escrito e com o mínimo ausente; e2e: três membros na mesma conversa.
  - No fechamento: pedir preço a três transportadoras numa conversa e conferir os três fatos.

| Requisito | Prova                                                                                                                                                     |
| --------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 05:05-013 | e2e do exemplo do texto: um Shipper e vários Carriers em Carrier Planning, com o marcador no Pool e os membros na conversa; e um Retailer com um Supplier |
| 05:05-014 | teste: o mínimo ausente vale um, e o zero escrito recusa com `conversation-participant-zero`; e2e: a tela explica o motivo                                |

### 17.12. Inícios da mesma conversa

- **Objetivo:** Dois Inícios por mensagem da mesma conversa criam uma execução só: a primeira mensagem a cria, a segunda entra nela, e outra chave cria outra.
- **Depende de:** 17.7; F4 da parte 3 (#201), que cria o Início por mensagem e a reserva, e a F1 dela, com os vários Inícios; D14 e D25.
- **Estimativa:** 5. Conta: a conversa do nó na decisão de criar ou entrar (2), regra da chave comum (1), tela (1), caso e e2e (1).
- **Toca arquivos do primeiro pacote da jarvis:** `properties/`, o `openapi.yaml` do `process` (um código) e o do `run`; a rota e o workflow são da F4 da parte 3.
- **Nos três desenhos (editor, execução e impressão):** na execução, cada Início que já ocorreu fica marcado, e a conversa mostra os Inícios que a dividem. O editor diz, nas propriedades do Início, os outros da mesma conversa.
- **Projetos:** process-graph, process-core, process, run-core, run-worker, run, backoffice, backoffice-e2e.
- **Requisitos (1):** 10:10-317.
- **Casos da suíte de conformidade (1):** 10:10-317.
- **Ordem dentro da fatia:** Casos; decisão no run; regra; tela; e2e.
- **Arquivos por camada:**
  - Execução: RC/domain/model/Conversation.java (novo na F4 da parte 3 ou na 17.7), RC/application/service/FireStartOccurrence.java (novo na F2 da parte 3; pergunta pela conversa do nó antes da chave), a rota da mensagem da F5 em RW/adapters/in/queue/.
  - Validação: PC/domain/model/ConversationRules.java (novo na 17.1), apps/backend/process/openapi/openapi.yaml.
  - Contrato: apps/backend/run/openapi/openapi.yaml (a conversa no início da execução).
  - Painel: FE/properties/event-fields.tsx, FE/execucao/run-situation.tsx.
  - E2E e suíte: E2E/conversation-starts.spec.ts (novo), PGT/conformance/EventCases.java.
- **Observabilidade:** criar ou entrar é uma decisão do código, e a F4 da parte 3 já a registra.
  - Vem sozinho: o resultado `started` ou `delivered` na linha da mensagem e na `MessageDeliveries`, e a linha da reserva perdida, da F4 da parte 3; o fato da 17.7.
  - Escreve: na linha da reserva perdida, o nome da conversa, quando há nó; o código `conversation-starts-without-key`, com os Inícios que não têm chave em comum.
  - Arquivos: a rota da F5 em RW/adapters/in/queue/, FE/validation-issues.ts.
  - Prova: teste da rota com duas mensagens ao mesmo tempo: uma execução só, com a linha; teste do código.
  - No fechamento: no Floci, mandar as duas mensagens de um pedido juntas e conferir uma execução com os dois Inícios.

| Requisito | Prova                                                                                                                                                            |
| --------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 10:10-317 | caso da suíte: a primeira mensagem cria a execução, a segunda, do outro Início, entra nela, e outra chave cria outra; o mesmo com a ordem trocada; e2e pela tela |

### 17.13. Raia que representa uma conversa

- **Objetivo:** A raia pode representar uma conversa: as etapas dela, as de dentro dos subprocessos e as dos processos chamados só trocam mensagens daquela conversa, e a publicação recusa a que não segue.
- **Depende de:** 17.7; 17.10, para o processo chamado; F5 da parte 15 (#170), que cria o elemento de partição; D24.
- **Estimativa:** 5. Conta: tipo novo no elemento de partição e regra por todos os níveis (2), conversa passada à execução filha (1), escolha e rótulo na raia (1), caso, teste e e2e (1).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process` (um código) e `properties/`; e, do PR #229, `RunInput.java` e o workflow.
- **Nos três desenhos (editor, execução e impressão):** o rótulo da raia ganha o nome da conversa e um hexágono pequeno, nos três.
- **Projetos:** process-graph, process-core, process, run-worker, backoffice, backoffice-e2e.
- **Requisitos (1):** 04:04-115.
- **Casos da suíte de conformidade (0):** nenhum id do índice; a prova é a da tabela abaixo.
- **Ordem dentro da fatia:** Tipo e regra; execução filha; tela; e2e.
- **Arquivos por camada:**
  - Modelo e validação: PG/PartitionElement.java (novo na F5 da parte 15; o tipo Conversation), PC/domain/model/LaneConversationRules.java (novo), apps/backend/process/openapi/openapi.yaml.
  - Execução: RW/adapters/in/engine/RunInput.java e InterpreterWorkflow.java (a conversa da raia para a filha), apps/backend/run/worker/src/test/resources/histories/lane-conversation.json (novo).
  - Painel: FE/properties/lanes-editor.tsx, FE/lanes-layer.tsx, FE/viewer/run-canvas.tsx, FE/conversation-commands.ts (novo na 17.2; o fluxo novo nasce na conversa da raia).
  - E2E e suíte: E2E/lane-conversations.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** a regra vale na publicação, e a herança pela filha fica na linha do tempo dela.
  - Vem sozinho: o span da execução filha, no trace da mãe; o fato `run.child-started.v1`; o fato da 17.7 na filha.
  - Escreve: o código `lane-conversation-mismatch`, com a raia, a etapa, o caminho até ela e a conversa em que o fluxo está. **Log no workflow:** `INFO` `Execução filha recebe a conversa da raia run={} operação={} conversa={}`.
  - Arquivos: RW/adapters/in/engine/InterpreterWorkflow.java, FE/validation-issues.ts.
  - Prova: teste do código com a etapa da raia, a de dentro de um subprocesso e a da versão chamada; teste do workflow com a linha; a história nas duas listas de replay.
  - No fechamento: publicar uma raia com um envio fora da conversa e ver o problema; corrigir, executar e conferir a filha.

| Requisito | Prova                                                                                                                                                                                                  |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 04:04-115 | teste de publicação nos três casos (etapa, aninhada e chamada); caso a mais na suíte: a mensagem sem fluxo da execução filha fica na conversa da raia; e2e: escolher a conversa na raia e ver o rótulo |

### 17.14. Fecho com a coreografia

- **Objetivo:** A coreografia guarda as próprias conversas sem desenhá-las; a colaboração que a cita casa as conversas das duas, e a chave que a coreografia declara vale na mensagem trocada pelos processos dos participantes.
- **Depende de:** 17.10; a parte 18 (#173), que cria a Choreography, a GlobalChoreographyTask e o `choreographyRef`; D06, D27 e D32.
- **Estimativa:** 8. Conta: associação de conversas, com leitura, hash e regras (2), conversas da coreografia fora do desenho (1), chave pelo mapa na execução (2), tabela de mapeamento e caminho entre as duas telas (1), casos, testes e e2e (2).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process`; e, do PR #229, `CanonicalDeclarations.java` e o workflow.
- **Nos três desenhos (editor, execução e impressão):** na coreografia, nenhum: as conversas dela aparecem numa lista, com a frase que diz por quê. Na colaboração que cita a coreografia, os hexágonos seguem nos três desenhos.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run-worker, run, backoffice, backoffice-e2e.
- **Requisitos (14):** 04:04-013, 04:04-015, 04:04-110, 05:05-008, 05:05-009, 05:05-015, 05:05-016, 05:05-051, 05:05-058, 05:05-072, 05:05-073, 05:05-074, 05:05-075, 05:05-076.
- **Requisito de outra parte que esta fatia destrava:** da parte 16, na 16.13: 04:04-020, 04:04-023, 04:04-054, 04:04-080, 04:04-106, 04:04-107, 04:04-112 e 04:04-113 usam o que esta parte entrega na 17.2, na 17.5 e na 17.10, e fecham com a 18.
- **Casos da suíte de conformidade (4):** 04:04-110, 05:05-009, 05:05-015, 05:05-073.
- **Ordem dentro da fatia:** Associação e regras; coreografia sem desenho; chave pelo mapa; tela; e2e; revisão final da lista.
- **Arquivos por camada:**
  - Modelo e documento: PG/ConversationAssociation.java (novo), PG/Collaboration.java (novo na 16.2), PG/ConversationKeys.java (novo na 17.6), PD/ConversationReader.java e ConversationWriter.java (novos na 17.1).
  - Validação: PC/domain/model/ConversationAssociationRules.java (novo), PC/domain/model/CallConversationRules.java (novo na 17.5), GlobalConversationRules.java (novo na 17.4), PC/domain/model/CanonicalDeclarations.java (da base).
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java, apps/backend/run/worker/src/test/resources/histories/choreography-conversation.json (novo).
  - Contrato: apps/backend/process/openapi/openapi.yaml.
  - Painel: FE/colaboracoes/ (nova na 16.6; tabela de mapeamento, "Detalhada por" e as conversas da coreografia em lista), FE/model/conversation-view.ts (novo na 17.2).
  - E2E e suíte: E2E/choreography-conversations.spec.ts (novo), PGT/conformance/ConversationCases.java (novo na 17.3).
- **Observabilidade:** o mapa decide por que chave a mensagem casa, e por isso aparece no fato.
  - Vem sozinho: o fato, a medida e as linhas da 17.7 e da 17.10; o que a parte 18 registrar da coreografia.
  - Escreve: no fato `run.conversation-entered.v1`, a conversa da coreografia que deu a chave; os códigos `conversation-association-empty` (aviso), `conversation-association-unknown`, `called-collaboration-is-choreography` e `choreography-not-allowed`.
  - Arquivos: RP/EventBodies.java, FE/validation-issues.ts, SH/process/timeline-text.ts.
  - Prova: teste de cada código; teste do corpo do fato; a história nas duas listas de replay.
  - No fechamento: percorrer a lista da parte item a item, com a prova de cada um na issue #172, como manda a rule `scope-confirmation`.

| Requisito                       | Prova                                                                                                                                                                         |
| ------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-013, 05:05-072            | e2e: a colaboração que cita uma coreografia aplica a conversa dela a dois fluxos já desenhados                                                                                |
| 04:04-015, 05:05-008            | e2e: a mesma conversa, com hexágono na colaboração e só na lista da coreografia, editável nos dois lugares                                                                    |
| 04:04-110                       | caso da suíte: a coreografia que usa uma conversa com dois fluxos, com o fluxo sem par avisado                                                                                |
| 05:05-009                       | caso da suíte: a mesma conversa vista de um processo, com um participante, e da coreografia, com três                                                                         |
| 05:05-015, 05:05-016            | caso da suíte: a conversa leva à coreografia que dá a ordem das trocas; e2e: uma coreografia que detalha duas conversas e outra que detalha uma, com o caminho de ida e volta |
| 05:05-051                       | teste: Choreography e GlobalChoreographyTask como alvo recusam com `called-collaboration-is-choreography`; e2e: as duas publicadas não aparecem no seletor                    |
| 05:05-058                       | teste: o `choreographyRef` numa GlobalConversation recusa com `choreography-not-allowed`; a tela não o oferece                                                                |
| 05:05-073                       | caso da suíte: a mensagem do processo do Pool casa pela chave que a coreografia declarou                                                                                      |
| 05:05-074, 05:05-075, 05:05-076 | teste de ida e volta: id, descrição, extensões, uma ponta de dentro e várias de fora; ponta que não é do diagrama certo é recusada                                            |

## 6. Riscos

1. **Duas conversas.** A F4 da parte 3 é da sessão jarvis e cria a classe `Conversation` antes desta parte, talvez. Se a forma da chave na tabela não for combinada, a reserva dela e a conversa daqui não se encontram, e um pedido teria duas execuções. A forma da seção 4.6 precisa ir para a F4 da parte 3 antes de ela começar.
2. **Valores das chaves por execução.** A F5 da parte 1 guarda os valores na execução; a D17 os quer por conversa. Se a F5 gravar o mapa sem o dono, a 17.7 migra o estado do interpretador de execuções abertas. Basta a F5 guardar cada valor com um dono, que por ora é a execução.
3. **Tamanho.** São 110 pontos contra 13. A D01 decide metade: com a opção C dela, saem as fatias de execução.
4. **Partição quente.** Uma conversa com muitos membros e muitas mensagens concentra escritas na partição da instância. Cada mensagem já grava ali (16.8); esta parte soma um item por conversa nova e um por membro novo, e não por mensagem.
5. **Tamanho da transação.** O envio grava o fato, a outbox, a instância, a conversa, o membro e um item por chave de cada nível. A mensagem em várias conversas multiplica. Quando passa do limite da transação, as conversas são gravadas antes, em lotes, e o fato por último: os ids saem da mensagem, e a repetição dá no mesmo registro. Assim o desenho não precisa de teto (D20).
6. **Junção cruzada.** Duas conversas que declaram juntar uma à outra, ou duas mensagens que juntam ao mesmo tempo. A publicação recusa a primeira, porque a junção forma um ciclo; na segunda, a escrita condicional faz valer a que chega primeiro. É o ponto da 17.9 que mais pede teste, junto com a mensagem que chega enquanto a 16.8 junta duas instâncias.
7. **Determinismo.** As conversas e os valores das chaves chegam ao workflow por atividade e por mensagem, nunca por consulta dentro dele. Cada mudança tem marcador e história nas duas listas.
8. **Privacidade do valor da chave.** O número de um pedido ou de um documento identifica alguém. Ele aparece na tela da conversa, com `executions:read`, e em nenhum log. O resumo do valor na chave da tabela não protege um valor de poucas possibilidades contra quem já lê a tabela; ele só evita que o valor apareça em mensagem de erro.
9. **Desenho de um domínio.** Dez Pools e quinze conversas, como na Figura 9.18, com os processos abertos, passam do que cabe na tela. A vista Conversas nasce com os Pools fechados, e abrir uma conversa mostra só os Pools dela.
10. **O miolo do elo.** O traço do meio pinta a cor do fundo e cobre o que passa embaixo. Sobre um Pool com cor própria, a cor do miolo precisa ser a do Pool; o e2e confere nos dois temas.
11. **Fecho longo.** A issue #172 só fecha depois da parte 18, que ainda não tem desenho e tem 381 requisitos. Tudo o que não é da coreografia fecha antes, na 17.13.

## 7. O que não foi conferido

- **Nada foi executado**: nenhum teste, build, tela ou Floci. O estado vem da leitura e das buscas.
- **A leitura inteira dos 90 requisitos é da conferência**, no `292dd0fd2`. No `1504c5ede`, a releitura das citações foi por script, e li de novo só os arquivos da lista da seção 2.
- **As fatias da parte 16, da parte 1 (F4 a F9), da F4 da parte 3 e da F5 da parte 15** são desenhos, sem código na `main`. Os nomes de classes, fatos, rotas, chaves de tabela e marcadores delas saem dos desenhos, e a forma de `correlationKeys` na colaboração, da F9, não está escrita em nenhum: supus a lista de ids das chaves declaradas (D05).
- **A 16.1 está em implementação em outra worktree**, que não li.
- **As partes 7, 11, 12, 13, 18 e 20** não têm desenho. O que a 17.14 espera da 18 vem da lista de requisitos e da especificação.
- **O texto e as figuras discordam num exemplo.** A linha 6600 põe a mensagem Planned Order Variations no nível de cima, só com a chave do pedido; as Figuras 9.20 e 9.21 a põem dentro de Variations. O desenho aceita os dois arranjos, e o e2e segue as figuras.
- **O elo de linha dupla pintado duas vezes** não foi montado no React Flow, nem na impressão.
- **O limite de itens e de tamanho da transação do DynamoDB** não foi conferido contra o caso com mais níveis e mais conversas. O tamanho do lote da 17.7 depende dessa conta.
- **A quantidade de leituras para resolver uma cadeia longa** de definições chamadas, na publicação, não foi medida.
- **A migração de execuções** (ADR 0049) com conversa aberta: a 16.8 diz que a migrada toma o lugar da antiga na instância; o mesmo para a conversa foi suposto, e não desenhado linha a linha. O desenho da parte 3 registra a mesma dúvida para a reserva dela.
- **A especificação 2.0.2** não está no material. Tudo aqui é da 2.0 (formal/2011-01-03).
- **A Figura 7.5**, que repete o exemplo da 9.18 no capítulo 7, não foi aberta no PDF; li o texto dela.

## Anexo: os 90 requisitos, com estado, citação e fatia

Nos ausentes, a citação é o ponto do código mais próximo do requisito; a ausência vem das buscas e da leitura. A coluna "Fecha com" diz a outra parte sem a qual o requisito não fica atendido, e o que ele precisa dela. A parte 16 e a base da parte 1 valem para todos e não aparecem nela; a fatia da 16 que cada um espera está na seção 5.1.

| Requisito | Estado  | Tipo      | Elemento                                                                     | Citação                                                                                                                                                                                                                                                                                        | O que falta                                                                                                                                                                                     | Fatia | Fecha com                                                                                                      |
| --------- | ------- | --------- | ---------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----- | -------------------------------------------------------------------------------------------------------------- |
| 01:01-014 | ausente | regra     | Process Modeling: Conversation diagrams                                      | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                            | Não há diagrama de conversa: nem conversação, nem conversation link                                                                                                                             | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 01:01-035 | ausente | elemento  | Conversation (limitada a agrupar Message Flow e associar correlações)        | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                            | Não há conversação nem associação de correlação                                                                                                                                                 | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 04:04-011 | ausente | elemento  | GlobalConversation (subtipo de Collaboration)                                | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`; `PC/domain/model/ProcessVersion.java:15` `public record ProcessVersion(int number, Graph graph, GraphHash hash,`                                                           | Criar GlobalConversation como subtipo de Collaboration, reutilizável por Call Conversation                                                                                                      | 17.10 | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 04:04-013 | ausente | atributo  | Collaboration.conversationAssociations                                       | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`                                                                                                 | ConversationAssociation [0.._] mapeando as Conversations de uma Collaboration referenciada para as da Collaboration que a referencia                                                            | 17.14 | parte 18: a coreografia                                                                                        |
| 04:04-014 | ausente | atributo  | Collaboration.conversations                                                  | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`                                                                                                 | A Collaboration (inclusive a definicional de um Process) precisa conter ConversationNodes que agrupem Message Flows e carreguem a correlação, desenhados na tela e usados na execução           | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 04:04-015 | ausente | notacao   | Conversation dentro de Collaboration e de Choreography                       | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Desenhar os elementos de Conversation no diagrama de Collaboration e não desenhá-los na Choreography                                                                                            | 17.14 | parte 18: a coreografia                                                                                        |
| 04:04-016 | ausente | atributo  | Collaboration.conversationLinks                                              | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`                                                                                                            | ConversationLink [0.._] na Collaboration, ligando ConversationNodes a participantes, com desenho e validação                                                                                    | 17.2  | -                                                                                                              |
| 04:04-027 | ausente | regra     | Conversation: conjunto de Message Flows                                      | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                            | Permitir agrupar um conjunto de Message Flows numa Conversation, na tela e no modelo                                                                                                            | 17.1  | -                                                                                                              |
| 04:04-028 | ausente | elemento  | Conversation                                                                 | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `RC/domain/model/ParentRun.java:9` `public record ParentRun(RunId run, ActivationId activation) {`                                                                                             | Criar o elemento Conversation (conjunto de Message Flows com um propósito), desenhado, validado e usado na correlação em execução                                                               | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 04:04-082 | ausente | semantica | ParticipantAssociation, uso 2: Call Conversation                             | `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`; `RW/adapters/in/engine/InterpreterWorkflow.java:1889` `RunWorkflow stub = Workflow.newChildWorkflowStub(RunWorkflow.class,`                                                          | Call Conversation com o próprio conjunto de ParticipantAssociations para a Collaboration ou GlobalConversation chamada                                                                          | 17.10 | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 04:04-109 | ausente | semantica | MessageFlowAssociation, uso: Collaboration referencia Conversation           | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                                            | Mapear os Message Flows de uma Conversation referenciada para os da Collaboration                                                                                                               | 17.10 | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 04:04-110 | ausente | semantica | MessageFlowAssociation, uso: Choreography referencia Conversation            | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                                            | Mapear os Message Flows de uma Conversation referenciada para os da Choreography                                                                                                                | 17.14 | parte 18: a coreografia                                                                                        |
| 04:04-115 | ausente | regra     | Lane que representa uma Conversation                                         | `PG/Lane.java:9` `public record Lane(String id, String name) {`; `PD/DocumentReader.java:76` `lanes.add(new Lane(at.member("id").text(lane.get("id")),`                                                                                                                                        | Permitir que uma Lane represente uma Conversation e fazer os elementos da raia (inclusive aninhados e chamados) enviarem e receberem mensagens como parte dela                                  | 17.13 | parte 1 (F4, F5 e F9): mensagem e chave em execução; parte 15 (F5): elemento de partição da raia               |
| 04:04-146 | ausente | semantica | definitionalCollaborationRef: informação de Conversation                     | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`; `PC/domain/model/ProcessVersion.java:15` `public record ProcessVersion(int number, Graph graph, GraphHash hash,`                                                           | Levar informação de Conversation para dentro do processo pela Collaboration definicional                                                                                                        | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-001 | ausente | elemento  | Conversation diagram (visão de Collaboration)                                | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                            | Criar o diagrama de conversação como visão de uma Collaboration (pools, nós de conversação e elos), com tela, documento gravado, validação e os recursos de Collaboration                       | 17.2  | -                                                                                                              |
| 05:05-002 | ausente | regra     | Participant (Pool) com Process em Conversation diagram                       | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                | Não há pool nem diagrama de conversação: falta desenhar participantes com o processo dentro, ligado às conversações. A definição publicada é um único grafo com raias                           | 17.2  | -                                                                                                              |
| 05:05-003 | ausente | notacao   | ConversationNode e ConversationLink                                          | `FE/model/block-notation.ts:5` `export type NotationShape =`; `FE/nodes/node-types.ts:10` `export const nodeTypes: NodeTypes = {`                                                                                                                                                              | Faltam os dois elementos gráficos: o nó de conversação (Conversation, Sub-Conversation, Call Conversation) e o Conversation Link; só existe a ligação de fluxo de sequência                     | 17.5  | -                                                                                                              |
| 05:05-004 | ausente | elemento  | Conversation (conceito)                                                      | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                       | Falta o conceito de conversação: agrupar Message Flows de uma mesma troca de negócio e associar a eles a correlação                                                                             | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-006 | ausente | notacao   | Conversation expandida em Message Flows                                      | `FE/model/block-notation.ts:5` `export type NotationShape =`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                                                              | Falta expandir um nó de conversação nos Message Flows que o compõem, num diagrama com pools e fluxo de mensagem                                                                                 | 17.2  | -                                                                                                              |
| 05:05-007 | ausente | semantica | Conversation (complexidade das trocas)                                       | `CT/activities/http.request.v1.json:4` `"title": "Requisição HTTP",`; `RW/adapters/in/engine/InterpreterWorkflow.java:1956` `calls.runActivity(node, activation, attempt, connection, values)`                                                                                                 | Não há conversação que agrupe trocas simples (pedido e resposta) ou longas e multilaterais. O pedido e resposta isolado existe só como atividade http.request, sem vínculo a uma conversa ou... | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-008 | ausente | notacao   | Conversation em Choreography                                                 | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-notation.ts:5` `export type NotationShape =`                                                                                                                              | Sem coreografia: falta a visão multipartes, em que a conversação vale mas não é desenhada                                                                                                       | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-009 | ausente | semantica | Conversation: perspectiva de Choreography x orquestração                     | `PG/NodeKind.java:15` `SEND_MESSAGE("send-message", "Enviar mensagem"),`; `PG/NodeField.java:40` `RECIPIENT("recipient", FieldType.TEXT, "Destinatário", "destinatário"),`                                                                                                                     | Faltam a conversação e a coreografia: hoje envio e espera pertencem a um só processo, sem a perspectiva de vários participantes                                                                 | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-011 | ausente | notacao   | Conversation (hexágono)                                                      | `FE/model/block-notation.ts:5` `export type NotationShape =`; `SCSS/_process-notation.scss:72` `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);`                                                                                                                                         | Falta desenhar a conversação como hexágono entre os participantes e a visão geral do domínio; não há forma hexagonal no canvas                                                                  | 17.4  | -                                                                                                              |
| 05:05-012 | ausente | regra     | Conversation com mais de dois Participant                                    | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                | Falta a conversação com dois ou mais participantes; não há participante no modelo (a raia não é participante)                                                                                   | 17.2  | -                                                                                                              |
| 05:05-013 | ausente | regra     | Conversation: multiplicidade dos Participant                                 | `FE/block-symbol.tsx:24` `'multi-instance': '\|\|\|',`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                                                                         | Falta marcar na conversação se há um ou muitos participantes (marcador de multi-instância no pool)                                                                                              | 17.11 | parte 1 (F4, F5 e F9): mensagem e chave em execução; e a F6, pela 16.10                                        |
| 05:05-014 | ausente | regra     | Conversation diagram: restrição de multiplicidade                            | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a restrição de multiplicidade (um ou mais, nunca zero) nos participantes do diagrama de conversação                                                                                       | 17.11 | parte 1 (F4, F5 e F9): mensagem e chave em execução; e a F6, pela 16.10                                        |
| 05:05-015 | ausente | semantica | Conversation + Choreography (comportamento)                                  | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta ligar cada conversação a uma coreografia que detalhe a sequência das trocas; não há nem uma nem outra                                                                                     | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-016 | ausente | regra     | Conversation + Choreography (agrupamento de modelos)                         | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`                                                                                            | Falta permitir juntar várias conversações numa coreografia ou separá-las em modelos; o documento grava um só grafo de processo                                                                  | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-017 | ausente | semantica | Sub-Conversation (detalhamento)                                              | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta o drill down de uma Sub-Conversation para os Message Flows e conversações de nível inferior. O canvas interno que existe é só o do Subprocesso                                            | 17.3  | -                                                                                                              |
| 05:05-018 | ausente | semantica | CorrelationKey nos Message Flows de uma Conversation                         | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `PG/NodeField.java:50` `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                                                                      | Falta exibir no diagrama a CorrelationKey (e as chaves adicionais por fluxo) exigida pelos Message Flows da conversação                                                                         | 17.6  | parte 1 (F5 e F9): a chave declarada e a mensagem do fluxo                                                     |
| 05:05-019 | ausente | semantica | Sub-Conversation com Conversation filha (correlação hierárquica)             | `RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42` `String runId = body.text("runId");`; `RC/application/service/DeliverExternalSignal.java:68` `List<ActivationId> waiting = run.activationsAwaitingSignal(`                                                                         | Falta a correlação hierárquica: mensagens da conversação filha correlacionadas pela chave dela e pela dos níveis superiores                                                                     | 17.8  | parte 1 (F4, F5 e F9): mensagem e chave em execução; parte 6 (6.3) ou 10 (10.6): duas passagens do subprocesso |
| 05:05-020 | ausente | semantica | Conversation: relação pai-filho                                              | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `RC/domain/model/ParentRun.java:9` `public record ParentRun(RunId run, ActivationId activation) {`                                                                                             | Falta a hierarquia pai e filho de conversações (um conjunto de Message Flows dentro de outro, com retorno ao nível do pai)                                                                      | 17.8  | parte 1 (F4, F5 e F9): mensagem e chave em execução; parte 6 (6.3) ou 10 (10.6): duas passagens do subprocesso |
| 05:05-021 | ausente | notacao   | Sub-Conversation / CallConversation (marcador de aninhamento)                | `FE/block-symbol.tsx:25` `collapsed: '+',`; `FE/model/block-notation.ts:17` `export type NotationMarker =`                                                                                                                                                                                     | Falta o sinal '+' no símbolo de conversação para Sub-Conversation e Call Conversation. O marcador '+' de recolhido desenhado hoje é o do subprocesso                                            | 17.5  | -                                                                                                              |
| 05:05-022 | ausente | regra     | Conversation: níveis de aninhamento                                          | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta o aninhamento de conversações em qualquer número de níveis                                                                                                                                | 17.3  | -                                                                                                              |
| 05:05-023 | ausente | semantica | Conversation: sobreposição (overlap)                                         | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                       | Falta representar e executar conversações sobrepostas (trocas em comum, mensagem de uma disparando outra)                                                                                       | 17.9  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-024 | ausente | semantica | Conversation: divisão (split)                                                | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                       | Falta a divisão de conversação: uma mensagem que abre uma conversação nova e distinta, sem novas trocas em comum                                                                                | 17.9  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-025 | ausente | semantica | Conversation: junção (join)                                                  | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                       | Falta a junção de conversações numa só, encerrando as originais                                                                                                                                 | 17.9  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-026 | ausente | semantica | Conversation: refatoração (refactor)                                         | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                       | Falta a refatoração de conversação (dividir em paralelas e fundir depois)                                                                                                                       | 17.9  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-027 | ausente | elemento  | ConversationNode (abstrato)                                                  | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta o tipo abstrato ConversationNode com Conversation, Sub-Conversation e Call Conversation no catálogo                                                                                       | 17.5  | -                                                                                                              |
| 05:05-028 | ausente | regra     | ConversationNode + ConversationLink                                          | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `PC/domain/model/ConnectionProblem.java:49` `return Optional.of(UNKNOWN_BLOCK);`                                                                                                                          | Falta o Conversation Link entre participantes e nós de conversação; a única ligação é o fluxo de sequência                                                                                      | 17.2  | -                                                                                                              |
| 05:05-029 | ausente | atributo  | ConversationNode (herança)                                                   | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                            | Falta o ConversationNode com os atributos herdados de BaseElement (id, documentação, extensões) e os da Tabela 9.10                                                                             | 17.1  | -                                                                                                              |
| 05:05-030 | ausente | atributo  | ConversationNode.name                                                        | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta o nome opcional do ConversationNode, editável pela tela                                                                                                                                   | 17.2  | -                                                                                                              |
| 05:05-031 | ausente | atributo  | ConversationNode.participantRefs                                             | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                | Falta participantRefs do ConversationNode, escolhido entre os participantes da conversação pai e desenhado por Conversation Link                                                                | 17.2  | -                                                                                                              |
| 05:05-032 | ausente | regra     | ConversationNode: participantes                                              | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                | Falta a validação de no mínimo dois participantes por ConversationNode                                                                                                                          | 17.1  | -                                                                                                              |
| 05:05-033 | ausente | atributo  | ConversationNode.messageFlowRefs                                             | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                                      | Falta messageFlowRefs: os Message Flows (e mensagens) agrupados pelo nó de conversação                                                                                                          | 17.1  | -                                                                                                              |
| 05:05-034 | ausente | atributo  | ConversationNode.correlationKeys                                             | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundPayload.java:45` `private static final Set<String> SIGNAL_FIELDS = Set.of(RUN_ID_FIELD,` | Falta correlationKeys no ConversationNode para agrupar os Message Flows                                                                                                                         | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-035 | ausente | elemento  | Conversation                                                                 | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta o elemento Conversation (conjunto de Message Flows agrupados por conceito ou CorrelationKey), na tela, no documento e na execução                                                         | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-036 | ausente | regra     | Conversation: participantes                                                  | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                | Falta a Conversation com dois ou mais participantes                                                                                                                                             | 17.1  | -                                                                                                              |
| 05:05-037 | ausente | notacao   | Conversation                                                                 | `FE/model/block-notation.ts:5` `export type NotationShape =`; `SCSS/_process-notation.scss:72` `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);`                                                                                                                                         | Falta o hexágono de linha única fina para a Conversation                                                                                                                                        | 17.2  | -                                                                                                              |
| 05:05-038 | ausente | atributo  | Conversation (herança)                                                       | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta a Conversation como especialização de ConversationNode, sem atributos próprios                                                                                                            | 17.1  | -                                                                                                              |
| 05:05-039 | ausente | elemento  | SubConversation                                                              | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`                                                                                                        | Falta a Sub-Conversation como divisão hierárquica da Collaboration pai                                                                                                                          | 17.3  | -                                                                                                              |
| 05:05-040 | ausente | semantica | SubConversation (abrir)                                                      | `FE/model/block-specs.ts:188` `export const BLOCK_SPECS: readonly BlockSpec[] = [`; `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`                                                                                                             | Falta abrir a Sub-Conversation para ver Message Flows, Conversations e outras Sub-Conversations                                                                                                 | 17.3  | -                                                                                                              |
| 05:05-041 | ausente | regra     | SubConversation: participantes                                               | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                | Falta a regra de a Sub-Conversation usar os participantes da conversação pai                                                                                                                    | 17.3  | -                                                                                                              |
| 05:05-042 | ausente | notacao   | SubConversation (forma)                                                      | `FE/model/block-notation.ts:5` `export type NotationShape =`; `SCSS/_process-notation.scss:72` `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);`                                                                                                                                         | Falta o hexágono de linha única fina para a Sub-Conversation                                                                                                                                    | 17.3  | -                                                                                                              |
| 05:05-043 | ausente | notacao   | SubConversation (marcador)                                                   | `FE/block-symbol.tsx:25` `collapsed: '+',`; `FE/model/block-notation.ts:17` `export type NotationMarker =`                                                                                                                                                                                     | Falta o quadrado com '+' na base central do hexágono. O marcador '+' de recolhido atual é o do subprocesso, num retângulo                                                                       | 17.3  | -                                                                                                              |
| 05:05-044 | ausente | atributo  | SubConversation (herança)                                                    | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                            | Falta a Sub-Conversation com a herança de ConversationNode e as associações da Tabela 9.11                                                                                                      | 17.3  | -                                                                                                              |
| 05:05-045 | ausente | atributo  | SubConversation.conversationNodes                                            | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a agregação conversationNodes, com informação de correlação por nó contido                                                                                                                | 17.6  | parte 1 (F5 e F9): a chave declarada e a mensagem do fluxo                                                     |
| 05:05-046 | ausente | elemento  | CallConversation                                                             | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`                                                                                  | Falta a Call Conversation, que usa uma conversação global ou uma Collaboration reutilizável                                                                                                     | 17.10 | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-047 | ausente | notacao   | CallConversation chamando GlobalConversation                                 | `SCSS/_process-notation.scss:53` `border-width: 3px;`; `FE/model/node-notation.ts:14` `shape: 'call-activity',`                                                                                                                                                                                | Falta a Call Conversation de GlobalConversation: hexágono de borda grossa. Em atividade, o traço grosso existe só no símbolo da atividade de chamada                                            | 17.5  | -                                                                                                              |
| 05:05-048 | ausente | notacao   | CallConversation chamando Collaboration                                      | `SCSS/_process-notation.scss:53` `border-width: 3px;`; `FE/block-symbol.tsx:25` `collapsed: '+',`                                                                                                                                                                                              | Falta a Call Conversation de Collaboration: hexágono com '+' e borda grossa                                                                                                                     | 17.5  | -                                                                                                              |
| 05:05-049 | ausente | atributo  | CallConversation (herança)                                                   | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`                                                                                  | Falta a Call Conversation com a herança de ConversationNode e as associações da Tabela 9.12. A chamada que existe é a de processo (Subprocesso com versão chamada)                              | 17.5  | -                                                                                                              |
| 05:05-050 | ausente | atributo  | CallConversation.calledCollaborationRef                                      | `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`; `FE/properties/subprocess-call-field.tsx:23` `function isOffered({ callable, called }: Readonly<OfferedParams>): boolean {`                                                          | Falta calledCollaborationRef apontando para uma Collaboration ou GlobalConversation publicada, escolhida pela tela                                                                              | 17.10 | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-051 | ausente | regra     | CallConversation: alvo proibido                                              | `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`; `FE/properties/subprocess-call-field.tsx:23` `function isOffered({ callable, called }: Readonly<OfferedParams>): boolean {`                                                          | Falta a Call Conversation e, nela, a validação que recusa Choreography e GlobalChoreographyTask como alvo                                                                                       | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-052 | ausente | atributo  | CallConversation.participantAssociations                                     | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta participantAssociations mapeando os participantes da conversação chamada para os da conversação pai                                                                                       | 17.10 | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-053 | ausente | regra     | CallConversation: messageFlowRef                                             | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                            | Falta a Call Conversation e a regra de que messageFlowRefs não se aplica a ela (a tela não oferece e a validação recusa)                                                                        | 17.5  | -                                                                                                              |
| 05:05-054 | ausente | elemento  | GlobalConversation                                                           | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`; `PC/application/service/PublishVersion.java:132` `read.draftRevision(), document.graph(),`                                                                                 | Falta a GlobalConversation como definição reutilizável do workspace, chamável por Call Conversation                                                                                             | 17.5  | -                                                                                                              |
| 05:05-055 | ausente | atributo  | GlobalConversation (herança)                                                 | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a GlobalConversation com os atributos de Collaboration                                                                                                                                    | 17.4  | -                                                                                                              |
| 05:05-056 | ausente | regra     | GlobalConversation: conteúdo                                                 | `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                      | Falta a GlobalConversation e a validação que recusa qualquer ConversationNode dentro dela                                                                                                       | 17.4  | -                                                                                                              |
| 05:05-057 | ausente | regra     | GlobalConversation: associações dispensadas                                  | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a GlobalConversation como conjunto reutilizável de participantes, Message Flows e CorrelationKeys, sem exigir associações nem artefatos                                                   | 17.6  | parte 1 (F5 e F9): a chave declarada e a mensagem do fluxo                                                     |
| 05:05-058 | ausente | regra     | GlobalConversation: choreographyRef                                          | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a GlobalConversation e a ausência de choreographyRef nela                                                                                                                                 | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-059 | ausente | elemento  | ConversationLink                                                             | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `FE/edges/process-edge.tsx:64` `export const edgeTypes = { process: ProcessEdgeView };`                                                                                                                   | Falta o Conversation Link ligando nós de conversação a participantes                                                                                                                            | 17.2  | -                                                                                                              |
| 05:05-060 | ausente | notacao   | ConversationLink                                                             | `FE/edges/sequence-flow-marks.tsx:51` `<BaseEdge`; `FE/edges/process-edge.tsx:22` `const [path, labelX, labelY] = getSmoothStepPath(props);`                                                                                                                                                   | Falta desenhar o Conversation Link com linha dupla fina; o canvas só desenha a ligação de fluxo                                                                                                 | 17.2  | -                                                                                                              |
| 05:05-061 | ausente | regra     | ConversationLink para Activity e Event de um Process no Pool                 | `PC/domain/model/ConnectionProblem.java:60` `if (source.type().output() == OutputMode.NONE) {`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                            | Falta o elo entre a conversação e atividades e eventos do processo dentro do pool, e a forma sem expansão                                                                                       | 17.2  | -                                                                                                              |
| 05:05-062 | ausente | semantica | ConversationLink até Activity que não é Send nem Receive Task                | `PG/ActivityBlocks.java:21` `private static final Set<NodeKind> KINDS = Set.of(NodeKind.AUTOMATED_TASK,`; `PG/NodeKind.java:15` `SEND_MESSAGE("send-message", "Enviar mensagem"),`                                                                                                             | Falta o elo até atividade que não é de envio nem de recebimento e o significado dele (envia ou recebe em algum nível interno), com a conferência disso                                          | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
| 05:05-063 | ausente | atributo  | ConversationLink (herança)                                                   | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                                                                                                                            | Falta o Conversation Link como elemento próprio, com os atributos de BaseElement e os da Tabela 9.13                                                                                            | 17.1  | -                                                                                                              |
| 05:05-064 | ausente | atributo  | ConversationLink.name                                                        | `PG/Edge.java:16` `String target, String targetPort, String label) {`; `FE/edges/process-edge.tsx:47` `<span className="process-edge-label__text">{display.text}</span>`                                                                                                                       | Falta o nome do Conversation Link; o rótulo que existe é o da ligação de fluxo                                                                                                                  | 17.2  | -                                                                                                              |
| 05:05-065 | ausente | atributo  | ConversationLink.sourceRef                                                   | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `FE/model/connections.ts:70` `if (specOf(kindOf(source)).output === 'none') {`                                                                                                                            | Falta sourceRef como InteractionNode (participante ou nó de conversação)                                                                                                                        | 17.2  | -                                                                                                              |
| 05:05-066 | ausente | atributo  | ConversationLink.targetRef                                                   | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `FE/model/connections.ts:70` `if (specOf(kindOf(source)).output === 'none') {`                                                                                                                            | Falta targetRef como InteractionNode (participante ou nó de conversação)                                                                                                                        | 17.2  | -                                                                                                              |
| 05:05-067 | ausente | regra     | ConversationLink: exatamente um ConversationNode                             | `PC/domain/model/ConnectionProblem.java:49` `return Optional.of(UNKNOWN_BLOCK);`; `FE/model/connections.ts:65` `return 'unknown-block';`                                                                                                                                                       | Falta a validação de que o elo toca exatamente um ConversationNode                                                                                                                              | 17.2  | -                                                                                                              |
| 05:05-068 | ausente | regra     | ConversationLink: sourceRef que não é ConversationNode                       | `PC/domain/model/ConnectionProblem.java:60` `if (source.type().output() == OutputMode.NONE) {`; `FE/model/connections.ts:65` `return 'unknown-block';`                                                                                                                                         | Falta a validação: origem que não é ConversationNode exige destino ConversationNode                                                                                                             | 17.2  | -                                                                                                              |
| 05:05-069 | ausente | regra     | ConversationLink: targetRef que não é ConversationNode                       | `PC/domain/model/ConnectionProblem.java:60` `if (source.type().output() == OutputMode.NONE) {`; `FE/model/connections.ts:65` `return 'unknown-block';`                                                                                                                                         | Falta a validação: destino que não é ConversationNode exige origem ConversationNode                                                                                                             | 17.2  | -                                                                                                              |
| 05:05-070 | ausente | notacao   | ConversationLink de CallConversation                                         | `PG/Edge.java:16` `String target, String targetPort, String label) {`; `FE/edges/process-edge.tsx:47` `<span className="process-edge-label__text">{display.text}</span>`                                                                                                                       | Falta exibir nos elos da Call Conversation os nomes dos participantes da Collaboration chamada                                                                                                  | 17.5  | -                                                                                                              |
| 05:05-071 | ausente | semantica | CallConversation + ParticipantAssociation (correspondência de participantes) | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a ParticipantAssociation ligando cada participante da chamadora a um da chamada, e os elos que mostram a correspondência                                                                  | 17.5  | -                                                                                                              |
| 05:05-072 | ausente | elemento  | ConversationAssociation                                                      | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                      | Falta a ConversationAssociation, que aplica uma conversação reutilizável aos Message Flows de Collaboration e Choreography                                                                      | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-073 | ausente | semantica | ConversationAssociation (quando é usada)                                     | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta referenciar uma Conversation para correlacionar e agrupar Message Flows e mapear os nós da coreografia interna para os da colaboração externa                                             | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-074 | ausente | atributo  | ConversationAssociation (herança)                                            | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta a ConversationAssociation com os atributos de BaseElement e as associações da Tabela 9.14                                                                                                 | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-075 | ausente | atributo  | ConversationAssociation.innerConversationNodeRef                             | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta innerConversationNodeRef (nó do elemento referenciado mapeado para o pai)                                                                                                                 | 17.14 | parte 18: a coreografia                                                                                        |
| 05:05-076 | ausente | atributo  | ConversationAssociation.outerConversationNodeRef                             | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                           | Falta outerConversationNodeRef (nós do elemento pai mapeados para o referenciado)                                                                                                               | 17.14 | parte 18: a coreografia                                                                                        |
| 10:10-317 | ausente | semantica | StartEvent em Conversation com outros StartEvents                            | `RC/domain/model/Trigger.java:10` `AUTOMATION("automation");`; `PG/NodeField.java:23` `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensagem que inicia",`                                                                                                                               | Criar CorrelationKey/CorrelationProperty e o roteamento de mensagens por correlação para instâncias. Criar Conversations                                                                        | 17.12 | parte 1 (F4, F5 e F9): mensagem e chave em execução; parte 3 (F4): Início por mensagem                         |
| 05:05-010 | parcial | semantica | Conversation: execução das trocas de mensagem                                | `PG/ActivityBlocks.java:21` `private static final Set<NodeKind> KINDS = Set.of(NodeKind.AUTOMATED_TASK,`; `RW/adapters/in/engine/InterpreterWorkflow.java:1956` `calls.runActivity(node, activation, attempt, connection, values)`                                                             | O processo de orquestração executa o envio (bloco Enviar mensagem) e a espera do sinal (Aguardar evento), mas as trocas não pertencem a nenhuma conversação nem coreografia e não se ligam...   | 17.7  | parte 1 (F4, F5 e F9): mensagem e chave em execução                                                            |
