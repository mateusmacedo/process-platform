# Conferência da parte 19, lote 2 de 3: Artefatos e notação (#174)

Entrega 13. Código conferido: `main` em `9bfae854c`, 24/12/2026. Lista de base: `plans/backend/13-requisitos/artefatos-e-notacao.md` (levantamento em `b1bde5205`). Detalhe por requisito, com o que falta por camada, as citações e as buscas: `conferencia-19-lote-2/conferencia.json`.

Este lote são os requisitos 92 a 182 da lista, de `08:08-059` a `07:07-065`: 56 da seção de ausentes e 35 da de parciais. Os lotes 1 e 3 são de outros agentes.

## Contagem

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 0            | 0           |
| parcial  | 35           | 35          |
| ausente  | 56           | 56          |
| total    | 91           | 91          |

Os ids do JSON são exatamente os 91 do lote (conferido por script). 460 citações de código conferidas com o `check_citations.py`, nenhuma divergente. As 234 citações que o levantamento deu a estes requisitos continuam batendo; 10 delas mudaram de linha, todas no `_custom.scss`, e estão no JSON com a linha de hoje.

**Divisão dos lotes.** A lista tem 273 linhas que começam com `- **`: 263 requisitos e os 10 pontos que pedem decisão, que repetem ids. O tamanho da faixa saiu das 273 (91 por lote), como no lote 1. Os três `lote-ids.txt` juntos cobrem os 263, sem repetição: 91, 91 e 81.

## O que mudou desde o levantamento

Nenhum requisito do lote mudou de estado. Depois do levantamento entraram, no código que toca a parte, só a raia como retângulo fechado, o arranjo automático pela largura medida do bloco e a normalização de texto compartilhada. O catálogo de nós, o documento, o serviço `process` e o `run` não mudaram.

A leitura mudou em cinco requisitos, sem mudar o estado:

| Requisito | O que o levantamento dizia                                          | O que a `main` mostra                                                                                       | Citação                                                                                                |
| --------- | ------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| 01:01-558 | Nenhum evento do canvas é o círculo                                 | A exceção presa à borda já é um círculo; os outros quatro são pílula                                        | `apps/frontend/backoffice/src/scss/_custom.scss:496`: `border-radius: 50%;`                            |
| 01:01-495 | Citava o marcador do gateway exclusivo como se fosse o da Aprovação | A Aprovação usa um círculo com visto                                                                        | `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.tsx:19`: `approval: cilCheckCircle,` |
| 01:01-497 | Só o envelope do envio conflita                                     | Conflitam também a borda dupla das reuniões, o contorno pontilhado da exceção acionada e o losango do Laço  | `apps/frontend/backoffice/src/scss/_process-viewer.scss:128`: `outline-style: dotted;`                 |
| 07:07-064 | Citava o fluxo de sequência tracejado                               | O que pesa na Task é a barra de 4px e o contorno tracejado de problema, aviso e espera                      | `apps/frontend/backoffice/src/scss/_custom.scss:407`: `outline: 2px dashed var(--cui-danger);`         |
| 03:03-090 | O tracejado muda o estilo do fluxo de sequência                     | Ele também repete o do fluxo de mensagem, que a especificação manda desenhar tracejado (linhas 6234 e 6235) | `apps/frontend/backoffice/src/scss/_custom.scss:757`: `stroke-dasharray: 6 4;`                         |

## Pontos que a lista marca como `pede decisão` (2 dos 10 da parte)

- **01:01-670** `Multi-Instance: três linhas verticais (contradição no texto)` (linha 3081): A frase repete "sequential" para as linhas verticais, mas a figura rotula Sequential e Parallel. Tratadas aqui como o marcador do paralelo. Fato conferido: a D09 da parte 10 já decidiu a mesma frase, para 01:01-668: horizontal em sequência e vertical em paralelo (`plans/backend/13-partes/10-lacos-e-multi-instancia.md:208`). As linhas 9192 a 9195 dizem o mesmo; a frase geral da linha 9191, que pede três linhas verticais, é o ponto 08:08-114, de outro lote.
- **11:11-097** `Event synchronization (Figura 10.99)` (linha 12751): O requisito remete à notação da Figura 10.99, que o texto extraído não descreve; é preciso conferir a figura no PDF antes de desenhar e validar a sincronização de Início. Fato conferido: o PDF não está no material. O texto depois da figura (linha 12762) diz que o Parallel Start Event agrupa vários Inícios separados, o que sugere o Início Parallel Multiple, sem provar o desenho. A validação de hoje recusa o segundo Início: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java:137`: `start.name() + ": o processo deve ter um só Início."));`

## Pontos a decidir que a lista não marca

Vistos na conferência. Os três primeiros mudam o tamanho da parte.

1. **Forma do elemento no canvas** (01:01-476, 01:01-483, 01:01-558, 01:01-612, 01:01-620, 01:01-670, 07:07-063, 07:07-065). A decisão de 24/12 03:18 pôs o símbolo dentro do bloco e manteve o cartão (`plans/backend/13-relatorio-de-decisoes.md:76`). Ela é anterior à reabertura da entrega, e a especificação proíbe mudar a forma (linha 1591). Recomendo que o elemento passe a ter a forma do BPMN: o nome pode ficar fora dela (linha 3216) e o tamanho é livre (linha 3232). O custo está no tamanho único do bloco: `apps/frontend/backoffice/src/app/(painel)/processos/model/geometry.ts:2`: `export const BLOCK_SIZE = { width: 180, height: 64 } as const;`, usado no arranjo, na posição da exceção e nos rascunhos gravados. O arranjo automático passou a ler a largura medida de cada bloco depois do levantamento (`model/auto-layout.ts:143`).
2. **Onde moram Association e Group** (02:02-003, 02:02-008, 04:04-135). Ligação com tipo na lista `edges`, lista própria de artefatos ou nó do nível. A D15 da parte 14 pôs as formas de dados como nós, a exemplo da Anotação; as duas partes e a DataAssociation (D16 da 14) precisam da mesma forma.
3. **Quem entrega o desenho dos elementos novos.** 56 dos 91 requisitos desenham algo que ainda não existe e que outra parte cria. Recomendo que a parte 19 entregue primeiro a base (forma do elemento, vários marcadores por bloco, marcador vazado e preenchido, contorno por tipo) e que cada parte use essa base na fatia do elemento.
4. **Realce sem linha tracejada** (03:03-089, 03:03-090, 01:01-497, 07:07-064). Conexão com problema, conexão que chega ao bloco selecionado, contorno de problema e de espera, exceção acionada e reunião de gateways usam traço que o BPMN dá a outro elemento. O realce novo não pode depender só da cor, como o de hoje já cuida.
5. **Aprovação** (01:01-495). É uma Tarefa de usuário com marcador próprio. Ou usa a figura de pessoa, ou deixa de ser nomeada como o elemento do BPMN.
6. **Nome do registro de documentation** (01:01-130, 01:01-131, 01:01-139, 02:02-068). A D30 da parte 15 já escolheu a forma comum, e ela entra primeiro nas raias (F3 da 15).

## Perguntas em aberto que tocam o lote

Texto de `plans/backend/13-requisitos/perguntas-em-aberto.md`. As de comportamento são decididas na parte do elemento; aqui importa só o efeito no desenho.

- A Association de compensação é a única forma de ligar o evento de borda ao handler? (dados-participantes-artefatos#61, linha 11). Toca 08:08-171.
- Quais definições podem ser combinadas num StartEvent e o que parallelMultiple exige para disparar? (10-341, 10-342, 11-211, 11-212, linha 54). Toca 10:10-086, 10:10-088, 10:10-120, 10:10-121, 10:10-123, 10:10-124 e mais 1.
- Quais definições podem ser combinadas num EndEvent e em que ordem são lançadas? (10-404, 11-254, linha 63). Toca 10:10-173.
- O sinal endereçado a uma ativação (execução e activationId), sem messageRef nem correlação, atende ao que a especificação pede de um catch de mensagem? (10-407, 11-257, linha 65). Toca 10:10-223.
- O mecanismo atual, endereçado a uma ativação, corresponde a mensagem e não a sinal na especificação? (10-410, linha 67). Toca 10:10-223.
- O tratador de compensação é ligado por associação e pode ser qualquer atividade? (10-443, 10-445, 11-279, 11-280, linha 73). Toca 08:08-170, 08:08-171.
- Algum artifact de SubProcess tem efeito na execução? (08-294, linha 97). Toca 02:02-002, 02:02-008, 04:04-135.
- Quais definições são válidas em BoundaryEvent de SubProcess e de CallActivity, e quais podem ser não interruptivas? (11-294, linha 101). Toca 10:10-232, 10:10-233, 10:10-240, 10:10-241, 10:10-252, 10:10-253 e mais 6.
- Quais definições de evento são válidas no StartEvent de um event SubProcess? (11-295, linha 102). Toca 10:10-095, 10:10-096, 10:10-099, 10:10-100, 10:10-103, 10:10-104 e mais 11.
- Na multi-instância paralela, todas as instâncias precisam ser criadas de uma vez ou um teto de concorrência é admissível? (08-318, linha 119). Toca 08:08-116, 01:01-670.

## O que a plataforma tem hoje para a parte

| Camada               | O que há                                                               | Citação                                                                                                                                                                        |
| -------------------- | ---------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Catálogo             | Um artefato só, a Anotação, fora do fluxo e sem campos                 | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:290`: `InputLimit.NONE, OutputMode.NONE, List.of(), List.of(), false,`     |
| Catálogo             | A ligação não tem tipo nem descrição                                   | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Edge.java:16`: `String target, String targetPort, String label) {`                        |
| Catálogo             | Início com três gatilhos                                               | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:21`: `"manual", "message", "schedule"),`                                   |
| Catálogo             | Borda com dois gatilhos                                                | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:60`: `"Gatilho da exceção", "gatilho da exceção", "error", "timeout"),`    |
| Validação            | Recusa ligação que sai de um tipo sem saída                            | `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:60`: `if (source.type().output() == OutputMode.NONE) {`          |
| Validação            | Tira a Anotação das regras do fluxo                                    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java:109`: `if (node.kind() != NodeKind.ANNOTATION) {`                   |
| Interpretador        | Tira a Anotação do plano                                               | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java:82`: `&& node.kind() != NodeKind.ANNOTATION;`                            |
| Interpretador        | Caso na suíte de conformidade, registrado em 02:02-066                 | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ProcessCases.java:59`: `private static void leavesTheAnnotationOutOfTheFlow() {`           |
| Documento e contrato | O documento guarda a Anotação como nó do nível                         | `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:87`: `return new Node(id, NodeKind.of(textOrNull(node.get("type"))), label,` |
| Documento e contrato | O OpenAPI trata o documento como objeto aberto                         | `apps/backend/process/openapi/openapi.yaml:544`: `additionalProperties: true`                                                                                                  |
| Painel: símbolo      | 9 formas                                                               | `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:6`: `export type NotationShape =`                                                                 |
| Painel: símbolo      | 13 marcadores e o "sem marcador"                                       | `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:18`: `export type NotationMarker =`                                                               |
| Painel: símbolo      | Ícones de contorno, sem versão preenchida                              | `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.tsx:13`: `const MARKER_ICON: Readonly<Partial<Record<NotationMarker, string[]>>> = {`                        |
| Painel: símbolo      | Contorno tracejado de quem não interrompe                              | `apps/frontend/backoffice/src/scss/_process-notation.scss:40`: `.process-symbol--non-interrupting {`                                                                           |
| Painel: símbolo      | Losango sem linha, só o fundo recortado                                | `apps/frontend/backoffice/src/scss/_process-notation.scss:72`: `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);`                                                         |
| Painel: canvas       | O bloco é um cartão com barra esquerda de 4px                          | `apps/frontend/backoffice/src/scss/_custom.scss:354`: `border-left-width: 4px;`                                                                                                |
| Painel: canvas       | O símbolo vai à esquerda do nome                                       | `apps/frontend/backoffice/src/app/(painel)/processos/nodes/block-body.tsx:23`: `<BlockSymbol notation={nodeNotation(node)} />`                                                 |
| Painel: canvas       | O evento é uma pílula                                                  | `apps/frontend/backoffice/src/scss/_custom.scss:479`: `border-radius: 2rem;`                                                                                                   |
| Painel: canvas       | A Anotação é uma caixa tracejada                                       | `apps/frontend/backoffice/src/scss/_custom.scss:717`: `border: 1px dashed var(--cui-warning-border-subtle);`                                                                   |
| Painel: canvas       | Um tipo de conexão                                                     | `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:58`: `export const edgeTypes = { process: ProcessEdgeView };`                                      |
| Painel: canvas       | O diagrama da execução reusa os nós do editor                          | `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-node-types.tsx:56`: `export const runNodeTypes: NodeTypes = markedTypes(nodeTypes);`                           |
| E2E                  | Três símbolos conferidos: gateway exclusivo, timer e tarefa de serviço | `apps/frontend/backoffice-e2e/src/process-node-catalog.spec.ts:8`: `const EXCLUSIVE_GATEWAY_SYMBOL =`                                                                          |

`worker` e serviços `run` e `task`: nada próprio da parte. As buscas de cada ausência, com o comando e o total de ocorrências, estão em `searches` no JSON.

## De qual parte vem cada elemento

Leitura minha da tabela de partes do plano, para apoiar a divisão em fatias.

| Parte                                                                              | Requisitos do lote                                                                                                                                                                                       |
| ---------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| parte 12 (#167)                                                                    | 2: 08:08-059, 08:08-061                                                                                                                                                                                  |
| parte 10 (#165)                                                                    | 2: 08:08-103, 08:08-116                                                                                                                                                                                  |
| partes 10 e 13 (#165 e #168)                                                       | 2: 08:08-104, 08:08-117                                                                                                                                                                                  |
| parte 13 (#168)                                                                    | 2: 08:08-170, 08:08-171                                                                                                                                                                                  |
| partes 3 e 11 (#158 e #166)                                                        | 17: 08:08-173, 10:10-095, 10:10-096, 10:10-099, 10:10-100, 10:10-103, 10:10-104, 10:10-105, 10:10-107, 10:10-114, 10:10-115, 10:10-117, 10:10-118, 10:10-120, 10:10-121, 10:10-123, 10:10-124            |
| parte 14 (#169)                                                                    | 1: 08:08-260                                                                                                                                                                                             |
| parte 3 (#158)                                                                     | 4: 10:10-081, 10:10-086, 10:10-088, 11:11-097                                                                                                                                                            |
| parte 3 (#158), com o sinal da parte 1 (#181)                                      | 1: 10:10-084                                                                                                                                                                                             |
| partes 3, 11 e 13 (#158, #166 e #168)                                              | 1: 10:10-111                                                                                                                                                                                             |
| parte 5 (#160)                                                                     | 1: 10:10-173                                                                                                                                                                                             |
| parte 4 (#159)                                                                     | 5: 10:10-199, 10:10-218, 10:10-227, 10:10-230, 11:11-041                                                                                                                                                 |
| parte 4 (#159), com o sinal da parte 1 (#181)                                      | 1: 10:10-223                                                                                                                                                                                             |
| parte 2 (#157)                                                                     | 12: 10:10-232, 10:10-233, 10:10-240, 10:10-241, 10:10-252, 10:10-253, 10:10-256, 10:10-257, 10:10-259, 10:10-260, 10:10-262, 10:10-263                                                                   |
| parte 7 (#162)                                                                     | 5: 12:12-079, 12:12-111, 12:12-112, 12:12-125, 12:12-128                                                                                                                                                 |
| parte 19 (#174)                                                                    | 18: 01:01-130, 01:01-131, 01:01-139, 01:01-476, 01:01-483, 01:01-554, 01:01-558, 01:01-575, 01:01-683, 02:02-002, 02:02-003, 02:02-063, 02:02-064, 02:02-067, 02:02-068, 04:04-135, 07:07-063, 07:07-064 |
| parte 19 (#174) e a parte de cada elemento                                         | 2: 01:01-493, 01:01-502                                                                                                                                                                                  |
| parte 19 (#174); o envio é da parte 8, fatia 8.1                                   | 2: 01:01-495, 01:01-497                                                                                                                                                                                  |
| partes 14 (dados), 16 (pool e mensagem) e 19 (grupo e associação)                  | 1: 01:01-541                                                                                                                                                                                             |
| partes 14 (dados), 16 (mensagem) e 19 (Association)                                | 1: 01:01-548                                                                                                                                                                                             |
| partes 3, 4 e 5 (#158 a #160), com o desenho desta parte                           | 1: 01:01-596                                                                                                                                                                                             |
| partes 4 e 5 (#159 e #160), com o desenho desta parte                              | 1: 01:01-602                                                                                                                                                                                             |
| parte 19 (#174), com o subprocesso da parte 11 (#166)                              | 1: 01:01-612                                                                                                                                                                                             |
| parte 19 (#174), com a parte 7 (#162)                                              | 1: 01:01-620                                                                                                                                                                                             |
| parte 19 (#174), com as fatias 10.4 e 10.6 da parte 10 (#165)                      | 1: 01:01-670                                                                                                                                                                                             |
| parte 19 (#174); o fluxo de mensagem é da parte 16 (#171)                          | 1: 02:02-006                                                                                                                                                                                             |
| parte 19 (#174); Collaboration e Choreography são das partes 16 e 18 (#171 e #173) | 1: 02:02-008                                                                                                                                                                                             |
| parte 19 (#174), com a parte 6 (#161)                                              | 2: 03:03-089, 03:03-090                                                                                                                                                                                  |
| parte 19 (#174); os outros diagramas são das partes 16 a 18 (#171 a #173)          | 1: 05:05-135                                                                                                                                                                                             |
| parte 19 (#174), com a parte 12 (#167)                                             | 1: 07:07-065                                                                                                                                                                                             |

Já desenhado em outra parte, para não fazer duas vezes: 08:08-103 (fatias 10.3 e 10.6), 08:08-116 e 01:01-670 (10.4 e 10.6), 08:08-260 (14.3) e o envelope preenchido de 01:01-495 e 01:01-497 (8.1).

## O que não foi conferido

- As figuras da especificação (10.99, 10.84, 10.113, 10.115, 10.118, 10.119, 10.121, 8.16, 8.32 e outras): o material só tem o texto extraído. O traço exato de cada marcador precisa do PDF.
- A aparência no navegador. A leitura foi do código e da folha de estilo; o painel não foi aberto.
- Os testes: nenhuma suíte foi executada, inclusive a de conformidade.
- As diferenças entre a especificação 2.0 e a 2.0.2 (pendência P13-06 do plano).
- O trabalho das partes 1 a 5 e das outras worktrees que ainda não entrou na `main`: não li essas pastas.

O contorno dos ícones do CoreUI foi conferido fora do repositório, no pacote público `@coreui/icons` 3.1.0, a versão do `pnpm-lock.yaml`.
