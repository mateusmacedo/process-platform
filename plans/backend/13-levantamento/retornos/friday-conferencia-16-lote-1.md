# Conferência da parte 16, lote 1 de 2: Colaboração (#171)

Entrega 13. Código conferido: `main` em `292dd0fd2`, 24/12/2026. Lista de base: `13-requisitos/colaboracao.md` (levantamento em `b1bde5205`). Detalhe por requisito, com o que falta por camada, as citações e as buscas: `conferencia-16-lote-1/conferencia.json`.

Este lote vai de `01:01-013` a `04:04-071`: 85 requisitos, todos da seção de ausentes. O lote 2, de outro agente, começa em `04:04-072`.

## Contagem

| Estado   | Levantamento | Conferência |
| -------- | ------------ | ----------- |
| atendido | 0            | 0           |
| parcial  | 0            | 2           |
| ausente  | 85           | 83          |
| total    | 85           | 85          |

- Os ids do JSON são exatamente os 85 do lote, conferidos por script contra a lista.
- 341 citações de código conferidas com o `check_citations.py`, nenhuma divergente. São 70 pontos distintos do código nas linhas dos requisitos; muitos sustentam mais de um.
- 218 citações do texto da especificação conferidas por script, nenhuma divergente.
- A lista tem 171 linhas que começam com `- **`: 168 requisitos e 3 pontos que pedem decisão, que repetem ids. A metade das 171 dá 85 para este lote. As 3 repetições ficam no fim do lote 2: quem juntar os lotes conta 168 ids.

## O que mudou desde o levantamento

Nenhum código novo mudou estes requisitos. O catálogo, o interpretador, o documento, o `process`, o `run`, o `integration` e os contratos de mensagem têm o mesmo código de produção do levantamento. Entraram a suíte de conformidade (só testes), a raia na forma do BPMN, o nome da ligação e a barra do caminho padrão, a impressão do diagrama, a prioridade e os candidatos da tarefa e o diretório do espaço no `access`.

As duas mudanças de estado são correção de leitura: o levantamento deu estados diferentes ao mesmo fato.

| Requisito                                     | Antes   | Depois  | Motivo                                                                                                                                                                                           | Citação                                                                                                                                                                    |
| --------------------------------------------- | ------- | ------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-716 `Sequence Flow e fronteira de Pool` | ausente | parcial | O fluxo de sequência já fica dentro do processo: a ponta que não está no nível é recusada. O levantamento deu parcial a 04:04-043 e a 04:04-153 por esse mesmo fato.                             | `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:49`: `return Optional.of(UNKNOWN_BLOCK);`                    |
| 01:01-730 `Text Annotation sem Message Flow`  | ausente | parcial | A Anotação já não aceita ligação nenhuma: o tipo não tem entrada nem saída, e o `process` e o painel recusam por isso. O levantamento deu parcial a 02:02-011 e a 02:02-012 por esse mesmo fato. | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:290`: `InputLimit.NONE, OutputMode.NONE, List.of(), List.of(), false,` |

O que falta nos dois continua o mesmo. Se a leitura preferida for a estrita (sem Pool e sem Message Flow, a regra está ausente), os dois voltam a ausente, e 02:02-011 e 02:02-012 precisam ir junto. O lote 2 manteve os quatro gêmeos como parciais.

Das 211 citações que o levantamento deu a estes requisitos, 205 ainda batem, com a tolerância de 3 linhas do script. As outras 6 são uma só, a de `lanes-layer.tsx`, que mudou de linha quando a raia ganhou a forma nova.

Casos de fronteira que ficaram como ausentes:

- **01:01-726** (Lane sem Message Flow): a raia já não é ponta de ligação nenhuma, mas por não ser bloco, e não por uma regra.
- **04:04-037** e **04:04-038** (forma e rótulo do Pool): a raia já é um retângulo de linha simples com o nome dentro. Ela não é o Pool.
- **04:04-058** (processRef): o `run` tem um tipo `ProcessRef`, com o id e a versão do processo de uma execução. Não é atributo de participante.

## Pontos que a lista marca como `pede decisão` (3 da parte, nenhum deste lote)

Os três requisitos estão no lote 2. O texto da lista é este:

- **04:04-073** `ParticipantMultiplicity: quando o marcador aparece`: A Tabela dá maximum com padrão 1, mas a regra do marcador fala em maximum "não definido" ou com valor dois ou maior; com o padrão 1, "não definido" não se distingue de 1. Decidir se ausência de maximum significa 1 (sem marcador) ou sem limite (com marcador). Recomendação: guardar a ausência como sem limite e mostrar o marcador.
- **04:04-076** `ParticipantMultiplicity.maximum`: A Tabela dá maximum com padrão 1, mas a regra do marcador fala em maximum "não definido" ou com valor dois ou maior; com o padrão 1, "não definido" não se distingue de 1. Decidir se ausência de maximum significa 1 (sem marcador) ou sem limite (com marcador). Recomendação: guardar a ausência como sem limite e mostrar o marcador.
- **10:10-157** `EndEvent + MessageEventDefinition: Participant`: O texto diz que o End Message identifica o Participant "do qual a Message é recebida", mas o End envia a Message (10-156, 10-182). Tratar como destinatário.

## Pontos que a lista não marca

Vistos na conferência. Também pedem decisão antes do desenho.

- **P16-A. Onde mora a colaboração.** O texto põe a Collaboration em Definitions, acima dos processos (linha 5769). O desenho da parte 1 põe `collaboration` dentro do documento de um processo, com participantes e fluxos de mensagem em tabela (F9), e diz que a parte 16 desenha os Pools sobre o mesmo modelo. Um diagrama com dois ou mais Pools, cada um com o próprio processo, não é de um processo só. Toca: 01:01-013, 04:04-002, 04:04-006, 04:04-007, 04:04-017, 04:04-018, 04:04-021, 04:04-054.
- **P16-B. O que é executar uma colaboração.** O capítulo 13, de execução, não cita Participant, Pool, Message Flow nem Collaboration (linhas 19796 a 20688). O capítulo 9 não é exigido pela conformidade de execução (linhas 5761 a 5764). O plano registra essa lacuna só para as partes 17 e 18 (P13-02). Toca: 04:04-002, 04:04-018, 04:04-029, 04:04-044, 04:04-053, 04:04-058.
- **P16-C. Que versão do processo o Pool usa.** O processRef aponta para um Process, sem falar em versão (linha 6042). Na plataforma, a chamada a outro processo guarda o id e o número da versão. É a mesma dúvida de `perguntas-em-aberto.md:32`, sobre o calledElement. Toca: 01:01-049, 04:04-045, 04:04-058.
- **P16-D. O que fazer com a mensagem não modelada numa colaboração fechada.** O texto só diz que ela não pode ocorrer (linhas 5858 e 6954). Não diz se a publicação recusa, se a entrega é recusada nem o que acontece com quem enviou. Toca: 04:04-024, 04:04-025, 04:04-026.
- **P16-E. Quem guarda PartnerEntity e PartnerRole.** No metamodelo, os dois são elementos de raiz, ao lado dos processos. No `access`, papel e agrupamento são internos, e o código anota que a organização é o próprio workspace. Não há cadastro de parceiro em serviço nenhum. Toca: 04:04-035, 04:04-053, 04:04-059, 04:04-060, 04:04-064, 04:04-065, 04:04-066, 04:04-067, 04:04-068, 04:04-069, 04:04-070, 04:04-071.
- **P16-F. A matriz da Table 7.4.** A tabela que diz quem se liga a quem por Message Flow é uma figura, e o texto extraído não a traz (linhas 3312 a 3337). O texto da linha 6344 dá quem pode ser ponta, mas não os pares. Falta ler a figura no PDF. Toca: 01:01-723, 01:01-724, 01:01-731.
- **P16-G. O que é um Pool caixa-preta.** A linha 5895 define caixa-preta como o Pool que não contém um Process. As linhas 5921 e 5922 dizem que é o Pool com todos os detalhes escondidos. Não fica dito se um Pool com processo citado pode ser mostrado como caixa-preta. Toca: 01:01-568, 04:04-031, 04:04-036, 04:04-039, 04:04-046, 04:04-047.

## Perguntas em aberto que tocam o lote

A ligação entre pergunta e requisito é desta conferência; o arquivo de perguntas não a traz.

- `perguntas-em-aberto.md:8` (dados-participantes-artefatos#47, sem resposta no texto): Um MessageFlow sem execução do outro lado (caixa preta) exige confirmação de entrega para o fluxo de sequência seguir? O capítulo 13 da especificação não cita Participant, Pool nem Message Flow (linhas 19796 a 20688). O que o texto diz da caixa preta é só desenho: os detalhes ficam ocultos e o Message Flow se liga à borda (linhas 5921 a 5924). Toca: 01:01-568, 01:01-684, 04:04-031, 04:04-036, 04:04-046, 04:04-047.
- `perguntas-em-aberto.md:10` (dados-participantes-artefatos#54, sem resposta no texto): Publicar um Collaboration publica todos os processos participantes juntos? Publicar é conceito da plataforma. Hoje cada processo tem as próprias versões, e a versão guarda um grafo só. Toca: 01:01-013, 01:01-049, 04:04-002, 04:04-003, 04:04-018, 04:04-058.
- `perguntas-em-aberto.md:47` (04-208, resposta parcial): Num Collaboration com mais de um Participant executável, cada um é uma instância independente? O texto diz que cada Process fica inteiro no seu Pool e que a interação é por Message Flow (linhas 5916 a 5919 e 7458 a 7461). Não fala da independência das instâncias. Toca: 04:04-002, 04:04-018, 04:04-044, 04:04-045, 04:04-053, 04:04-058, 04:04-062.
- `perguntas-em-aberto.md:48` (04-209, resposta parcial): Qual é o efeito de participantMultiplicity em execução? O texto dá mínimo, máximo, o número atual (numParticipants) e o marcador (linhas 6059 a 6062 e 6136 a 6163). Não diz como o motor cria, endereça ou encerra as instâncias. Toca: 04:04-050, 04:04-062.
- `perguntas-em-aberto.md:9` (dados-participantes-artefatos#50, sem resposta no texto): Um StartEvent de mensagem cria uma instância nova para cada mensagem, mesmo com instância já ativa? É da parte 3 (#158). Toca este lote porque o processo de outro Pool começa por mensagem. Toca: 04:04-048, 04:04-058.
- `perguntas-em-aberto.md:36` (tarefas-lacos-recursos#10, sem resposta no texto): A Message de uma SendTask precisa ser correlacionada com a de uma ReceiveTask ou evento de captura, e por qual chave? O desenho da parte 1 recomenda (D20): casa por nome e pelas chaves; sem chave, só entrega se houver uma única espera. Toca: 01:01-064, 04:04-044, 04:04-048.
- `perguntas-em-aberto.md:64` (10-406, 11-256, resposta parcial): Mensagem que chega antes de o evento estar esperando deve ser guardada? O desenho da parte 1 recomenda guardar pelo prazo declarado na Message (D18), e marca que precisa da resposta do mantenedor. Toca: 04:04-044.
- `perguntas-em-aberto.md:69` (10-419, resposta parcial): SendTask e IntermediateThrowEvent com MessageEventDefinition têm a mesma semântica de execução? Onde diferem? O desenho da parte 1 recomenda um só caminho de envio (D22). Toca: 04:04-048.
- `perguntas-em-aberto.md:97` (08-294, resposta parcial): Algum artifact de SubProcess tem efeito na execução? Tratada na parte 19 (D31). Vale igual para os artefatos da Collaboration. Toca: 04:04-017.
- `perguntas-em-aberto.md:110` (08-306, resposta parcial): supportedInterfaceRef tem efeito na execução de uma CallActivity, ou só em mensagens? O desenho da parte 1 recomenda que não tenha (D25). A mesma dúvida vale para o interfaceRef do Participant. Toca: 04:04-061.

## O que depende da parte 1

Nenhuma fatia da parte 1 está na `main`. O PR #229 (F1 a F3: erros, escalações e sinais) está em rascunho; as issues #182 a #187 (F4 a F9) estão abertas.

Além das F4 a F6, a F9 pesa mais do que parece: o desenho da parte 1 põe nela o modelo de participantes e de fluxos de mensagem, em tabela, e deixa para a parte 16 o desenho dos Pools sobre o mesmo modelo. Por isso todos os requisitos do lote passam por ela, ou pelo que se decidir no ponto P16-A.

No desenho da parte 1, a F9 vem depois da F4 e da F5, e a F4, depois da F1. Quem precisa só do modelo espera as quatro, a não ser que a parte 16 crie o modelo antes, o que também é o ponto P16-A.

- Precisam só do modelo: 47 requisitos. Três deles pedem também a F7 (04:04-061) ou a F8 (03:03-144 e 04:04-063).
- Precisam também de mensagem em execução (F4, F5 ou F6): 38 requisitos.

| Fatia | O que ela cria                                                                                                                   | Requisitos que a usam direto |
| ----- | -------------------------------------------------------------------------------------------------------------------------------- | ---------------------------: |
| F1    | Base das definições no documento (`declarations`), leitura estrita e forma canônica. Está no PR #229, em rascunho, fora da main. |                           11 |
| F4    | Message, envio e recebimento com dados, entrega à execução e saída para fora (#182).                                             |                           36 |
| F5    | Correlação por chave: acha a execução que recebe a mensagem (#183).                                                              |                           30 |
| F6    | Correlação por contexto e por predicado: a mesma mensagem para mais de uma execução (#184).                                      |                            2 |
| F7    | Interface e Operation (#185).                                                                                                    |                            1 |
| F8    | EndPoint (#186).                                                                                                                 |                            2 |
| F9    | Colaboração definicional: lista de participantes e de fluxos de mensagem com messageRef, em tabela (#187).                       |                           85 |

A F2 e a F3 não têm requisito deste lote que dependa delas.

Requisito a requisito:

| Requisito | Elemento                                                                 | Estado  | Fatias da parte 1 | Outras partes                                            |
| --------- | ------------------------------------------------------------------------ | ------- | ----------------- | -------------------------------------------------------- |
| 01:01-013 | Process Modeling: Collaboration diagrams                                 | ausente | F1, F9, F4, F5    | -                                                        |
| 01:01-028 | Participant                                                              | ausente | F1, F9, F4, F5    | -                                                        |
| 01:01-034 | Message Flow                                                             | ausente | F9, F4, F5        | -                                                        |
| 01:01-046 | participant (pool) [sub-classe Descriptive]                              | ausente | F1, F9            | -                                                        |
| 01:01-047 | participant (pool) [sub-classe Descriptive]                              | ausente | F1, F9            | -                                                        |
| 01:01-048 | participant (pool) [sub-classe Descriptive]                              | ausente | F1, F9            | -                                                        |
| 01:01-049 | participant (pool) [sub-classe Descriptive]                              | ausente | F1, F9            | -                                                        |
| 01:01-060 | messageFlow [sub-classe Descriptive]                                     | ausente | F9, F4, F5        | -                                                        |
| 01:01-061 | messageFlow [sub-classe Descriptive]                                     | ausente | F9, F4            | -                                                        |
| 01:01-062 | messageFlow [sub-classe Descriptive]                                     | ausente | F9, F4            | -                                                        |
| 01:01-063 | messageFlow [sub-classe Descriptive]                                     | ausente | F9, F4            | -                                                        |
| 01:01-064 | messageFlow [sub-classe Descriptive]                                     | ausente | F9, F4, F5        | -                                                        |
| 01:01-550 | Message Flow                                                             | ausente | F9, F4, F5        | -                                                        |
| 01:01-564 | Message Flow                                                             | ausente | F9, F4, F5        | -                                                        |
| 01:01-567 | Pool                                                                     | ausente | F9, F4, F5        | -                                                        |
| 01:01-568 | Pool com ou sem detalhes internos (black box)                            | ausente | F9, F4, F5        | -                                                        |
| 01:01-643 | Message Flow (tabela estendida)                                          | ausente | F9, F4, F5        | -                                                        |
| 01:01-684 | Pool (tabela estendida)                                                  | ausente | F9, F4, F5        | -                                                        |
| 01:01-695 | Exemplo de modelo: Dois ou mais Processes públicos                       | ausente | F9, F4            | parte 15, F6 e F7 (#170)                                 |
| 01:01-711 | Pontos de conexão do Message Flow                                        | ausente | F9                | parte 6, fatia 6.2 (#161)                                |
| 01:01-716 | Sequence Flow e fronteira de Pool                                        | parcial | F9                | -                                                        |
| 01:01-717 | Pool sem Sequence Flow                                                   | ausente | F9                | -                                                        |
| 01:01-723 | Escopo da Table 7.4                                                      | ausente | F9                | -                                                        |
| 01:01-724 | Quantidade de conexões (Message Flow)                                    | ausente | F9, F4            | -                                                        |
| 01:01-725 | Message Flow dentro do mesmo Pool                                        | ausente | F9                | -                                                        |
| 01:01-726 | Lane sem Message Flow                                                    | ausente | F9                | -                                                        |
| 01:01-727 | Gateway sem Message Flow                                                 | ausente | F9                | -                                                        |
| 01:01-728 | Data Object sem Message Flow                                             | ausente | F9                | parte 14, fatia 14.3 (#169)                              |
| 01:01-729 | Group sem Message Flow                                                   | ausente | F9                | parte 19, fatia 19.8 (#174)                              |
| 01:01-730 | Text Annotation sem Message Flow                                         | parcial | F9                | -                                                        |
| 01:01-731 | Pool pode ter Message Flow                                               | ausente | F9                | -                                                        |
| 02:02-039 | Group entre Pools (transação B2B distribuída)                            | ausente | F9                | parte 19, fatia 19.8 (#174)                              |
| 03:03-068 | Message em Collaboration (decorador sobre Message Flow)                  | ausente | F4, F9            | parte 19, fatia 19.4 (#174)                              |
| 03:03-144 | EndPoint e Participant                                                   | ausente | F8, F9            | -                                                        |
| 04:04-002 | Collaboration                                                            | ausente | F1, F9, F4, F5    | -                                                        |
| 04:04-003 | Collaboration (conteúdo opcional)                                        | ausente | F9, F4, F5        | parte 18 (#173)                                          |
| 04:04-006 | Collaboration: herança de BaseElement via RootElement                    | ausente | F1, F9            | -                                                        |
| 04:04-007 | Collaboration.name                                                       | ausente | F1, F9            | -                                                        |
| 04:04-017 | Collaboration.artifacts                                                  | ausente | F9                | parte 19, fatia 19.6 (#174); parte 19, fatia 19.8 (#174) |
| 04:04-018 | Collaboration.participants                                               | ausente | F1, F9, F4, F5    | -                                                        |
| 04:04-019 | Participant em Collaboration (Pool) e em Choreography (Participant Band) | ausente | F9                | parte 18 (#173)                                          |
| 04:04-020 | Collaboration.participantAssociations                                    | ausente | F9                | parte 12 (#167); parte 18 (#173)                         |
| 04:04-021 | Collaboration.messageFlow (Message Flows)                                | ausente | F9, F4, F5        | -                                                        |
| 04:04-022 | Message Flow em Collaboration e em Choreography                          | ausente | F9                | parte 18 (#173); parte 19, fatia 19.1 (#174)             |
| 04:04-023 | Collaboration.messageFlowAssociations                                    | ausente | F9                | parte 18 (#173)                                          |
| 04:04-024 | Collaboration.isClosed                                                   | ausente | F9                | -                                                        |
| 04:04-025 | Collaboration.isClosed=true                                              | ausente | F9, F4, F5        | -                                                        |
| 04:04-026 | Collaboration.isClosed=false (padrão)                                    | ausente | F9, F4, F5        | -                                                        |
| 04:04-029 | Collaboration: quantidade usual de Pools                                 | ausente | F9, F4, F5        | -                                                        |
| 04:04-030 | Message associada ao Message Flow                                        | ausente | F4, F9            | parte 19, fatia 19.4 (#174)                              |
| 04:04-031 | Pool vazio (black box) ou com Process                                    | ausente | F9, F4, F5        | -                                                        |
| 04:04-034 | Pool (representação gráfica de Participant)                              | ausente | F9, F4, F5        | -                                                        |
| 04:04-035 | Participant como PartnerEntity ou PartnerRole                            | ausente | F9, F4            | -                                                        |
| 04:04-036 | Pool e referência a Process                                              | ausente | F9, F4, F5        | -                                                        |
| 04:04-037 | Pool: forma                                                              | ausente | F9                | -                                                        |
| 04:04-038 | Pool: rótulo                                                             | ausente | F9                | -                                                        |
| 04:04-039 | Pool black box: rótulo sem separador                                     | ausente | F9                | -                                                        |
| 04:04-041 | Pool: texto, cor, tamanho e linhas                                       | ausente | F9                | parte 19, fatia 19.1 (#174)                              |
| 04:04-042 | Pool: extensão e orientação                                              | ausente | F9                | parte 15, F4 (#170)                                      |
| 04:04-044 | Interação entre Pools                                                    | ausente | F9, F4, F5        | -                                                        |
| 04:04-045 | Pool White Box (processRef preenchido)                                   | ausente | F9, F4, F5        | parte 14, fatia 14.10 (#169)                             |
| 04:04-046 | Pool Black Box (detalhes ocultos)                                        | ausente | F9, F4, F5        | -                                                        |
| 04:04-047 | Pool Black Box: conexões permitidas                                      | ausente | F9, F4, F5        | -                                                        |
| 04:04-048 | Pool White Box: conexões de Message Flow                                 | ausente | F9, F4, F5        | parte 3 (#158)                                           |
| 04:04-050 | Pool multi-instance (Participant multi-instance)                         | ausente | F9, F5, F6        | parte 3 (#158)                                           |
| 04:04-051 | Pool multi-instance: forma do marcador                                   | ausente | F9                | parte 19, fatia 19.4 (#174)                              |
| 04:04-052 | Pool multi-instance: posição do marcador                                 | ausente | F9                | parte 19, fatia 19.4 (#174)                              |
| 04:04-053 | Participant                                                              | ausente | F9, F4, F5        | -                                                        |
| 04:04-054 | Participant: contenção                                                   | ausente | F9                | parte 17 (#172); parte 18 (#173)                         |
| 04:04-056 | Participant: herança de BaseElement                                      | ausente | F1, F9            | -                                                        |
| 04:04-057 | Participant.name                                                         | ausente | F9                | -                                                        |
| 04:04-058 | Participant.processRef                                                   | ausente | F9, F4, F5        | parte 3 (#158); parte 14, fatia 14.10 (#169)             |
| 04:04-059 | Participant.partnerRoleRef                                               | ausente | F9                | -                                                        |
| 04:04-060 | Participant.partnerEntityRef                                             | ausente | F9                | -                                                        |
| 04:04-061 | Participant.interfaceRef                                                 | ausente | F7, F9            | -                                                        |
| 04:04-062 | Participant.participantMultiplicity                                      | ausente | F9, F5, F6        | parte 3 (#158)                                           |
| 04:04-063 | Participant.endPointRefs                                                 | ausente | F8, F9            | -                                                        |
| 04:04-064 | PartnerEntity                                                            | ausente | F9                | -                                                        |
| 04:04-065 | PartnerEntity: herança de BaseElement                                    | ausente | F9                | -                                                        |
| 04:04-066 | PartnerEntity.name                                                       | ausente | F9                | -                                                        |
| 04:04-067 | PartnerEntity.participantRef                                             | ausente | F9                | parte 18 (#173)                                          |
| 04:04-068 | PartnerRole                                                              | ausente | F9                | -                                                        |
| 04:04-069 | PartnerRole: herança de BaseElement                                      | ausente | F9                | -                                                        |
| 04:04-070 | PartnerRole.name                                                         | ausente | F9                | -                                                        |
| 04:04-071 | PartnerRole.participantRef                                               | ausente | F9                | parte 18 (#173)                                          |

## Requisitos que são a mesma regra

Convém ficarem na mesma fatia e na mesma prova.

- 01:01-028: 04:04-053.
- 01:01-034: 01:01-564, 01:01-643, 04:04-090.
- 01:01-048: 04:04-057.
- 01:01-049: 04:04-058.
- 01:01-062: 04:04-099.
- 01:01-063: 04:04-100.
- 01:01-064: 04:04-101.
- 01:01-567: 04:04-034.
- 01:01-568: 04:04-031, 04:04-036.
- 01:01-684: 01:01-567, 01:01-568.
- 01:01-716: 04:04-043, 04:04-153.
- 01:01-723: 04:04-104, 07:07-037.
- 01:01-725: 04:04-092, 07:07-038, 10:10-135, 10:10-179, 10:10-298.
- 01:01-730: 02:02-011, 02:02-012.
- 03:03-068: 04:04-030, 04:04-095.
- 03:03-144: 04:04-063.
- 04:04-003: 04:04-114.
- 04:04-024: 05:05-082.
- 04:04-025: 05:05-084.
- 04:04-026: 05:05-083.

## O que a plataforma tem hoje para o lote

### Catálogo e modelo (`packages/process-graph`)

- O catálogo tem 20 tipos de nó, nenhum de participante. O desenho guarda nós, ligações e raias.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeKind.java:6`: `* Os 20 tipos de nó do editor de processos, com o nome que o documento grava`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java:18`: `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`
- A única ligação é o fluxo de sequência, entre dois nós.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Edge.java:15`: `public record Edge(String id, String source, String sourcePort,`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Edge.java:16`: `String target, String targetPort, String label) {`
- A Anotação não tem entrada nem saída.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java:290`: `InputLimit.NONE, OutputMode.NONE, List.of(), List.of(), false,`
- A chamada a outro processo guarda o id e a versão. É a única forma de um processo citar outro.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/CalledProcess.java:9`: `public record CalledProcess(String definitionId, String name, int version) {`

### Documento (`packages/process-document`)

- Versão 2, com `version`, `lanes` e `graph`.
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:32`: `static final int VERSION = 2;`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:45`: `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:47`: `return level(graphPath.object(document.get("graph")), graphPath)`

### Validação e publicação (`process`)

- A ligação com ponta fora do nível é recusada. A ponta em tipo sem saída ou sem entrada também.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:49`: `return Optional.of(UNKNOWN_BLOCK);`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:60`: `if (source.type().output() == OutputMode.NONE) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:66`: `if (target.type().input() == InputLimit.NONE) {`
- A definição e a versão são de um processo só, e o resumo e a comparação só conhecem o grafo.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessDefinition.java:24`: `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessVersion.java:15`: `public record ProcessVersion(int number, Graph graph, GraphHash hash,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java:44`: `public static String text(Graph graph) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java:28`: `public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,`
- O endereço externo é o destino da conexão do workspace.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionSettings.java:27`: `public record ConnectionSettings(String name, ConnectionType type,`

### Interpretador, `run` e worker

- A mensagem recebida é um acontecimento sem nome e sem conteúdo.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEvent.java:85`: `record MessageReceived(String step, String token) implements RunEvent {`
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:46`: `"A mensagem recebida não leva conteúdo para o processo",`
- O sinal de fora chega pelo id da execução e vai à única etapa à espera; com mais de uma, é recusado.
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRoute.java:42`: `String runId = body.text("runId");`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/DeliverExternalSignal.java:68`: `List<ActivationId> waiting = run.activationsAwaitingSignal(`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/DeliverExternalSignal.java:74`: `return refused(Refused.Reason.ACTIVATION_AMBIGUOUS);`
- A execução nasce de um cartão ou de uma execução mãe.
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/StartRequest.java:15`: `public record StartRequest(WorkspaceId workspace, RunId run, CardId card,`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ChildStart.java:9`: `public record ChildStart(WorkspaceId workspace, RunId run, ParentRun parent,`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1532`: `RunWorkflow stub = Workflow.newChildWorkflowStub(RunWorkflow.class,`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunInput.java:26`: `public record RunInput(String workspaceId, String runId, String processId,`
- O barramento leva o sinal de fora só ao `run`.
  - `infra/terraform/envs/local/data/main.tf:252`: `"run.external-signal-requested.v1"     = ["run"]`

### `integration` e `access`

- Os webhooks são quatro eventos fixos, nenhum de mensagem de processo. A entrada cria cartão ou sinaliza uma execução.
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WebhookEvent.java:7`: `* Os eventos que uma inscrição pode assinar (ADR 0048). A lista é fechada, e`
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WebhookEvent.java:14`: `RUN_CLOSED("run.closed", 1);`
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundKind.java:9`: `SIGNAL_RUN`
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundPayload.java:35`: `private static final String RUN_ID_FIELD = "runId";`
- Papel e agrupamento são internos, e a organização é o próprio workspace.
  - `apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Role.java:14`: `public record Role(RoleId id, String name, Set<Permission> permissions,`
  - `apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/DirectoryGroup.java:12`: `* as pessoas dele. Ele diz quem responde pelo trabalho e não dá permissão`
  - `apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/GroupKind.java:9`: `* unidade. A organização não é um tipo, porque ela é o workspace inteiro. O`

### Contratos e BFF

- O documento passa como objeto aberto. As rotas do `process` são por processo, e o BFF repassa a lista delas.
  - `apps/backend/process/openapi/openapi.yaml:544`: `additionalProperties: true`
  - `apps/backend/process/openapi/openapi.yaml:1435`: `/v1/workspaces/{workspaceId}/node-types:`
  - `apps/backend/run/openapi/openapi.yaml:1722`: `/v1/workspaces/{workspaceId}/runs/{runId}/signals:`
  - `apps/backend/backoffice-bff/cmd/backoffice-bff/process_routes.go:9`: `var processRoutePatterns = []string{`

### Painel

- O editor abre um documento de um processo. A leitura monta só versão, raias e grafo: um membro novo se perde ao salvar.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:16`: `export interface ProcessDocument<`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/draft.ts:223`: `const document: ProcessDocument = { version: DOCUMENT_VERSION, lanes, graph };`
  - `apps/frontend/backoffice/src/app/(painel)/processos/process-editor.tsx:90`: `/** Coluna da esquerda: busca, biblioteca e, no processo principal, as raias. */`
- A biblioteca tem quatro grupos, sem Pool, e a notação não tem forma de Pool.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-specs.ts:172`: `export const BLOCK_CATEGORIES: readonly CategorySpec[] = [`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:6`: `export type NotationShape =`
- As raias são desenhadas no editor, na execução e na impressão, só na vertical.
  - `apps/frontend/backoffice/src/app/(painel)/processos/lanes-layer.tsx:139`: `const bands = laneBands(lanes);`
  - `apps/frontend/backoffice/src/scss/_custom.scss:558`: `border: 1px solid var(--cui-border-color);`
  - `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-canvas.tsx:150`: `<LanesLayer lanes={lanes} onResizeLane={onResizeLane} />`
  - `apps/frontend/backoffice/src/app/(painel)/processos/print/print-page.tsx:170`: `<SheetLanes lanes={measure.lanes} area={area} />`
- Há um tipo de ligação, com entrada no topo e saída na base do bloco.
  - `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:64`: `export const edgeTypes = { process: ProcessEdgeView };`
  - `apps/frontend/backoffice/src/app/(painel)/processos/nodes/block-node.tsx:83`: `position={Position.Top}`
  - `apps/frontend/backoffice/src/app/(painel)/processos/nodes/block-node.tsx:91`: `position={Position.Bottom}`
- O tracejado, que o BPMN reserva ao Message Flow, está em uso no fluxo de sequência. A fatia 19.1 o tira.
  - `apps/frontend/backoffice/src/scss/_custom.scss:757`: `stroke-dasharray: 6 4;`
  - `apps/frontend/backoffice/src/scss/_process-viewer.scss:184`: `stroke-dasharray: 8 4;`
- O marcador de três traços existe no bloco Para cada.
  - `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.tsx:24`: `'multi-instance': '\|\|\|',`
- O seletor de processo chamado, no subprocesso, é o que há de mais próximo da escolha do processo de um Pool.
  - `apps/frontend/backoffice/src/app/(painel)/processos/properties/subprocess-call-field.tsx:23`: `function isOffered({ callable, called }: Readonly<OfferedParams>): boolean {`

### Suíte de conformidade e e2e

- Quatro requisitos do lote estão no índice da suíte, sem caso: 03:03-068, 04:04-025, 04:04-026 e 04:04-044.
  - `packages/process-graph/src/test/resources/conformance/requirements.tsv:74`: `03:03-068 colaboracao 5196`
  - `packages/process-graph/src/test/resources/conformance/requirements.tsv:87`: `04:04-025 colaboracao 5856`
  - `packages/process-graph/src/test/resources/conformance/requirements.tsv:88`: `04:04-026 colaboracao 5856`
  - `packages/process-graph/src/test/resources/conformance/requirements.tsv:89`: `04:04-044 colaboracao 5918`
- O e2e cobre o catálogo de blocos e o sinal da espera, num processo por vez.
  - `apps/frontend/backoffice-e2e/src/process-node-catalog.spec.ts:30`: `test.describe('editor de processos: catálogo de blocos', () => {`
  - `apps/frontend/backoffice-e2e/src/process-run-signals.spec.ts:35`: `test.describe('processos: sinal da espera por evento', () => {`

## Diferenças entre o texto e o metamodelo

- `isClosed` da Collaboration: o texto dá falso como padrão (linha 5856); o metamodelo não dá padrão.
- `messageFlow`, no texto (linha 5845), é `messageFlows` no metamodelo.
- `partnerRoleRef` e `partnerEntityRef`, derivados no texto (linhas 6046 a 6054), não existem na classe Participant do metamodelo.
- `PartnerEntity` e `PartnerRole` herdam de BaseElement no texto (linhas 6071 e 6090) e de RootElement no metamodelo.

## Buscas da ausência

Feitas em `apps`, `packages`, `infra` e `tools`, sem os `.md` e sem o índice da suíte. Cada leitura é conferida por uma asserção no `buscas.py`.

| Busca             | Ocorrências | O que são                                                                                                                                                                                                                                                                                |
| ----------------- | ----------: | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| colaboracao       |           0 | Nenhuma Collaboration, em inglês nem em português.                                                                                                                                                                                                                                       |
| participante      |          14 | Todas são a variável participants do access: as pessoas que participam do workspace e entram num agrupamento do diretório. Nenhuma é o Participant do BPMN.                                                                                                                              |
| pool_no_dominio   |          11 | Nenhum Pool do BPMN. As ocorrências são as linhas (swimlanes) da visão do quadro de cartões, o conjunto de threads do worker e o user pool do Cognito na configuração dele. No resto do repositório, pool é o user pool do Cognito, o emissor de teste e o conjunto de threads de teste. |
| fluxo_de_mensagem |           0 | Nenhum Message Flow, em inglês nem em português.                                                                                                                                                                                                                                         |
| parceiro          |         114 | Todas estão em teste ou exemplo de contrato: um campo de grupo com sócios (partners) e domínios de e-mail como parceiro.com.br. Nenhuma é PartnerEntity nem PartnerRole.                                                                                                                 |
| multiplicidade    |           0 | Nenhuma multiplicidade de participante.                                                                                                                                                                                                                                                  |
| ref_processo      |         165 | Todas são o tipo ProcessRef do run, do task e das persistências: o id e a versão do processo que uma execução segue. Nenhuma é o processRef de um participante.                                                                                                                          |
| interface         |           0 | Nenhuma Interface nem Operation referenciada.                                                                                                                                                                                                                                            |
| endpoint_ref      |           0 | Nenhum endPointRef. O endereço externo que existe é o destino da conexão do workspace e a URL do webhook.                                                                                                                                                                                |
| fechado           |          50 | Todas são ProcessRun.isClosed e as recusas dele no run: a execução encerrada, e não a proibição de mensagem não modelada.                                                                                                                                                                |
| coreografia       |           0 | Nenhuma Choreography.                                                                                                                                                                                                                                                                    |
| publico           |           0 | Nenhum processo público.                                                                                                                                                                                                                                                                 |
| mensagem          |          95 | Todas são o envelope das mensagens internas entre serviços (ADR 0032). Nenhuma Message, nem chave de correlação.                                                                                                                                                                         |
| categoria         |           0 | Nenhum Group (sem categoria nem valor de categoria).                                                                                                                                                                                                                                     |
| declaracoes       |           0 | Nenhuma definição no documento do processo: a base da parte 1 (declarations) não está na main.                                                                                                                                                                                           |
| raizes            |          61 | Busca pela raiz dos nomes, para achar nome composto em código. As ocorrências são as swimlanes do quadro de cartões, as pessoas (participants) do access, a palavra colaborador em desenho de teste e dois nomes de método alheios. Nenhuma é do BPMN.                                   |

## O que não foi conferido

- Nada foi executado: nem teste, nem build, nem tela, nem Floci. O estado vem da leitura do código e das buscas.
- A Table 7.4 e as figuras 9.1 a 9.9 não estão no texto extraído, e o PDF não está no material. A forma do Pool, o marcador e os pares do Message Flow foram conferidos só pelo texto.
- A especificação 2.0.2 não foi obtida; a base é a 2.0 (formal/2011-01-03).
- O código do PR #229 não foi lido: só a descrição dele no GitHub e o desenho da parte 1. O que a base cria pode mudar até o merge.
- A dependência das outras partes vem dos desenhos na `main` (6, 14, 15 e 19) e do plano (3, 12, 17 e 18, ainda sem desenho).
- O script confere que cada trecho existe na linha citada. O que ele prova é leitura desta conferência.
- Os requisitos do lote 2 não foram conferidos aqui. Dos quatro gêmeos citados em "O que mudou", li só o estado que o outro agente gravou.
