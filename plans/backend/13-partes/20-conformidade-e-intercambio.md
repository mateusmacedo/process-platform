# Entrega 13, parte 20 (#175): conformidade e intercâmbio de diagramas

Situação: FINAL

Primeiro passo, só leitura: conferência dos requisitos, decisões, desenho e divisão em fatias, sobre a `main` em `1504c5ede`. Nenhum arquivo versionado foi alterado.

As fatias 6.2, 16.1, 16.2, 19.1 e 19.3 são tratadas como feitas, pela descrição que cada uma deixou. As partes 7, 11, 12 e 13 ainda não têm desenho: aqui aparecem pelo elemento, e não pela fatia.

## Escopo revisto em 25/12/2026

O mantenedor trocou o critério da entrega: em vez da especificação inteira, vale o uso prático em processos internos de empresas. A entrega 13 termina na primeira etapa. A segunda etapa e o que saiu estão na milestone "BPMN: próximas etapas". O desenho abaixo continua valendo como referência; onde ele pede mais do que esta tabela, vale a tabela.

| Fatia | Nome                                                                       | Situação      | Pontos | O que fica, ou por que saiu                                                                                                                                                                                                  |
| ----- | -------------------------------------------------------------------------- | ------------- | -----: | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 20.1  | A matriz de conformidade, a tela dela e a frase que a plataforma declara   | Segunda etapa |      3 | Uma página honesta: o que a plataforma aceita e executa do BPMN, como a do Camunda e a da UiPath. Sai: matriz e frase de conformidade.                                                                                       |
| 20.2  | Exportar o processo em BPMN: a lib, o Definitions e os tipos de hoje       | Segunda etapa |     13 | O cliente leva o processo dele embora quando quiser. Tira o medo de ficar preso.                                                                                                                                             |
| 20.3  | O desenho no arquivo exportado: BPMNDiagram, Shape, Edge e Label           | Segunda etapa |      8 | O arquivo abre igual em outra ferramenta.                                                                                                                                                                                    |
| 20.4  | Importar BPMN: página, leitura segura, relatório e rascunho novo           | Segunda etapa |     21 | O cliente chega com os processos que já desenhou em outra ferramenta. **Cresce 8 pontos:** passa a converter o que saiu (gateway e Fim inseridos, tarefa sem tipo, tarefa manual), com aviso. A conta do desenho já dava 16. |
| 20.5  | O desenho do arquivo na tela: posições, pontos, rótulos e vários diagramas | Segunda etapa |      8 | O desenho importado fica no lugar. Sai: vários diagramas por arquivo e o traçado preservado trecho a trecho.                                                                                                                 |
| 20.6  | Extensões, documentação e relações: o que não é da plataforma vai e volta  | Segunda etapa |      8 | O que é de outra ferramenta, e os elementos do BPMN que saíram, voltam intactos na exportação. Sai: relações e extensão obrigatória editável.                                                                                |
| 20.7  | Itens, erros, escalações e sinais: as definições que já existem            | Segunda etapa |      5 | Erros, sinais e itens que já existem vão no arquivo.                                                                                                                                                                         |
| 20.9  | O conjunto de arquivos da esteira e o esquema oficial                      | Segunda etapa |      5 | A esteira prova que importar e exportar não quebra. Sai: cobrir os elementos que saem e o modelo em vários arquivos (20.8).                                                                                                  |
| 20.10 | Ligações: condição, padrão, imediata e várias por elemento                 | Segunda etapa |      5 | A condição e o caminho padrão dos gateways saem onde a norma manda. Sem 6.4, 6.5, 6.9 e 14.13, só cobre o que os gateways de hoje fazem; a conta quase não muda.                                                             |
| 20.11 | Artefatos: associação, grupo, categoria e anotação                         | Segunda etapa |      3 | Anotação, associação e moldura, sem categoria (19.7) nem artefato próprio (19.9).                                                                                                                                            |
| 20.12 | Mensagens, interfaces, operações e WSDL 1.1 e 2.0                          | Segunda etapa |      5 | Mensagem, operação e chave de correlação no arquivo. O WSDL sai daqui e vai para os contratos (seção 4). Tudo num arquivo só, sem a 20.8.                                                                                    |
| 20.15 | Recursos, papéis, rendering, auditoria e monitoramento                     | Segunda etapa |      3 | Candidatos da tarefa e prioridade. Sem 9.3, 9.6, 20.14 e F11, o candidato vai na extensão.                                                                                                                                   |
| 20.16 | Eventos: posição, gatilhos, interrupção, dados e link                      | Segunda etapa |      5 | Os eventos que a proposta conjunta mantiver.                                                                                                                                                                                 |
| 20.17 | Processo, raias, gateways, laços, subprocessos e compensação               | Segunda etapa |      8 | Raia, gateway, repetição e subprocesso dos que ficam. Raia dentro de raia entra achatada, com aviso. Sai: compensação, transação, laço e processo fechado.                                                                   |
| 20.18 | Chamada, tarefas globais e processo usado em outras definições             | Segunda etapa |      5 | Processo que chama outro; o chamado que não veio no arquivo vira aviso, porque a 20.8 sai. Sai: tarefas globais e interfaces do chamável.                                                                                    |
| 20.19 | Colaboração: participantes, Pools e fluxos de mensagem                     | Segunda etapa |      3 | Pool e fluxo de mensagem do desenho, sem colaboração que executa.                                                                                                                                                            |
| 20.8  | Vários arquivos: import de BPMN e de XML Schema                            | Fora          |      - | Modelo dividido em vários arquivos: raro no público provável.                                                                                                                                                                |
| 20.13 | Correlação: chave, propriedade, extração, vínculo e assinatura             | Fora          |      - | O que serve entra na 20.12.                                                                                                                                                                                                  |
| 20.14 | Dados e expressões: itens, objetos, depósitos, associações e linguagem     | Fora          |      - | Sai com a parte 14; o elemento de dado do arquivo é guardado e devolvido pela 20.6.                                                                                                                                          |
| 20.20 | Conversações: os três nós, as ligações e as chaves                         | Fora          |      - | Sai com a parte 17.                                                                                                                                                                                                          |
| 20.21 | Coreografia: atividades, faixas de participante e envelopes                | Fora          |      - | Sai com a parte 18.                                                                                                                                                                                                          |
| 20.22 | WS-BPEL: o processo, os parceiros, as variáveis e os WSDL                  | Fora          |      - | WS-BPEL 2.0 é de 2007, e a página de cobertura do Camunda nem o cita. São 68 pontos nas cinco fatias.                                                                                                                        |
| 20.23 | WS-BPEL: as tarefas, a correlação e o subprocesso                          | Fora          |      - | Idem.                                                                                                                                                                                                                        |
| 20.24 | WS-BPEL: laços, eventos, bordas e tratadores                               | Fora          |      - | Idem.                                                                                                                                                                                                                        |
| 20.25 | WS-BPEL: gateways e blocos estruturados                                    | Fora          |      - | Idem.                                                                                                                                                                                                                        |
| 20.26 | WS-BPEL: os cinco padrões estendidos da 14.2                               | Fora          |      - | Idem.                                                                                                                                                                                                                        |
| 20.27 | A notação do 12.3, elemento por elemento                                   | Fora          |      - | Prova da notação completa: só existe com os 100%.                                                                                                                                                                            |
| 20.28 | As três sub-classes: Descriptive, Analytic e Common Executable             | Fora          |      - | Declarar conformidade: só existe com a sub-classe inteira.                                                                                                                                                                   |
| 20.29 | Conformidade de modelagem de processo                                      | Fora          |      - | Idem.                                                                                                                                                                                                                        |
| 20.30 | Conformidade de execução e de WS-BPEL                                      | Fora          |      - | Idem.                                                                                                                                                                                                                        |
| 20.31 | Conformidade de coreografia, a completa e a declaração final               | Fora          |      - | Idem.                                                                                                                                                                                                                        |

## 1. Resumo

- Requisitos da lista: 82. Ausentes: 28. Parciais: 51. Atendidos: 3. A lista dizia 28, 35 e 19: dos 19, só três têm o código e o teste no commit, e os outros 16 passam a parcial (D21).
- **Requisitos que nenhuma lista tem: 138**, dos capítulos 12, 14 e 15 e das seções 7.6, 8.1 e 8.2, com a linha e a página de cada um (Anexo B). Entram só com o aval do mantenedor (D01).
- O que existe: nada de XML. O serviço guarda o documento inteiro, com o que não conhece, e isso é a base da ida e volta. O painel descarta o que não conhece, e isso precisa mudar.
- **O que se faz:** exportar e importar BPMN em XML, com o desenho; guardar e devolver o que veio de outra ferramenta; gerar WS-BPEL; e uma matriz de conformidade, gerada das listas e da suíte, de onde sai a frase que a plataforma pode declarar.
- **Onde mora o que só existe no arquivo:** num membro novo do documento, `interchange`. O `Definitions` não vira recurso (D08).
- Divisão: 31 fatias, soma de 306 pontos, contra os 13 registrados para a parte. A conta do plano não tinha os capítulos 12, 14 e 15.
- **As 9 primeiras fatias, com 89 pontos, não esperam nenhuma outra parte** (20.1, 20.2, 20.3, 20.4, 20.5, 20.6, 20.7, 20.8 e 20.9). A dependência "1 a 19" do plano vale só para o fecho (seção 5.1).
- As outras partes esperam daqui 25 requisitos, e a tabela da seção 5.1 diz qual fatia entrega cada um. O 03:03-122 e o 03:03-123 saem na 20.7, que é do segundo pacote.
- **Entrega em seis pacotes**, cada um com cinco fatias ou mais, todos dentro da #175 (seção 5.2).
- 30 decisões; 6 pedem o mantenedor: D01, D02, D03, D04, D05 e D06. A recomendada vale enquanto ele não responder. As que mudam o tamanho são a D01 e a D04, que juntas decidem o WS-BPEL (cinco fatias, 68 pontos).
- **Dois pontos combinados com a sessão jarvis em 25/12:** o leitor de WSDL da F8 (#186) precisa nascer para as versões 1.1 e 2.0 (D14); e todo tipo de nó novo entra na lista de pendentes ou ganha a forma XML no mesmo PR (D15).
- Duas libs novas do repositório (`process-bpmn` e `process-bpel`), só com o `java.xml` do JDK. Nenhuma tabela, fila ou permissão nova, e nenhuma biblioteca de terceiros, a não ser que o mantenedor escolha uma para ler WSDL (D14).
- Observabilidade: a seção 4.11 diz, camada por camada, o que a base já registra e o que a parte escreve; cada fatia da seção 5 tem o item dela.

| Fatia | Título                                                                     | Da lista | Novos | Pontos | Depende de                                  | Arquivos do pacote da jarvis           |
| ----- | -------------------------------------------------------------------------- | -------: | ----: | -----: | ------------------------------------------- | -------------------------------------- |
| 20.1  | A matriz de conformidade, a tela dela e a frase que a plataforma declara   |       19 |     2 |      8 | nada                                        | não                                    |
| 20.2  | Exportar o processo em BPMN: a lib, o Definitions e os tipos de hoje       |        1 |     7 |     13 | nada                                        | só o openapi do process                |
| 20.3  | O desenho no arquivo exportado: BPMNDiagram, Shape, Edge e Label           |        0 |    15 |      8 | 20.2                                        | não                                    |
| 20.4  | Importar BPMN: página, leitura segura, relatório e rascunho novo           |        0 |     2 |     13 | 20.2                                        | openapi do process e model/document.ts |
| 20.5  | O desenho do arquivo na tela: posições, pontos, rótulos e vários diagramas |        0 |     1 |     13 | 20.3 e 20.4                                 | model/document.ts                      |
| 20.6  | Extensões, documentação e relações: o que não é da plataforma vai e volta  |        0 |    17 |     13 | 20.4                                        | openapi do process                     |
| 20.7  | Itens, erros, escalações e sinais: as definições que já existem            |        0 |     1 |      5 | 20.4                                        | não                                    |
| 20.8  | Vários arquivos: import de BPMN e de XML Schema                            |        0 |     8 |      8 | 20.7                                        | openapi do process                     |
| 20.9  | O conjunto de arquivos da esteira e o esquema oficial                      |        0 |     4 |      8 | 20.5 a 20.8; o pacote da OMG                | não                                    |
| 20.10 | Ligações: condição, padrão, imediata e várias por elemento                 |        0 |     0 |      5 | 20.7; 6.4, 6.5, 6.9 e 14.13                 | não                                    |
| 20.11 | Artefatos: associação, grupo, categoria e anotação                         |        8 |     0 |      8 | 20.7; 19.5 a 19.9                           | não                                    |
| 20.12 | Mensagens, interfaces, operações e WSDL 1.1 e 2.0                          |        0 |     1 |     13 | 20.8; F4, F7 e F8 da parte 1; 8.6 a 8.8     | não                                    |
| 20.13 | Correlação: chave, propriedade, extração, vínculo e assinatura             |        5 |     0 |      8 | 20.12; F5, F6 e F9; 14.2; 16.2; 17.6        | não                                    |
| 20.14 | Dados e expressões: itens, objetos, depósitos, associações e linguagem     |        2 |     2 |     13 | 20.7; 14.1 a 14.10, 14.13 e 14.14           | não                                    |
| 20.15 | Recursos, papéis, rendering, auditoria e monitoramento                     |        2 |     0 |      8 | 20.14; 9.3, 9.4, 9.6 e 9.8; F11 da parte 15 | não                                    |
| 20.16 | Eventos: posição, gatilhos, interrupção, dados e link                      |        0 |     0 |      8 | 20.7 e 20.12; partes 2 a 5                  | não                                    |
| 20.17 | Processo, raias, gateways, laços, subprocessos e compensação               |        0 |     4 |     13 | 20.14 e 20.16; partes 7, 10, 11, 13 e 15    | não                                    |
| 20.18 | Chamada, tarefas globais e processo usado em outras definições             |        1 |     0 |      8 | 20.8 e 20.15; parte 12                      | não                                    |
| 20.19 | Colaboração: participantes, Pools e fluxos de mensagem                     |        1 |     2 |      8 | 20.17; 16.3, 16.6, 16.7 e 16.9 a 16.12      | openapi do process                     |
| 20.20 | Conversações: os três nós, as ligações e as chaves                         |        0 |     1 |      8 | 20.13 e 20.19; 17.1 a 17.6 e 17.9           | não                                    |
| 20.21 | Coreografia: atividades, faixas de participante e envelopes                |        0 |     5 |     13 | 20.19; 18.1 a 18.7, 18.9, 18.14 e 18.16     | não                                    |
| 20.22 | WS-BPEL: o processo, os parceiros, as variáveis e os WSDL                  |        0 |    11 |     13 | 20.12, 20.13 e 20.14; D01, D04              | openapi do process                     |
| 20.23 | WS-BPEL: as tarefas, a correlação e o subprocesso                          |        0 |     7 |      8 | 20.22; 8.3, 8.7 e 8.8                       | não                                    |
| 20.24 | WS-BPEL: laços, eventos, bordas e tratadores                               |        0 |    19 |     21 | 20.23; partes 2 a 5, 10, 11 e 13            | não                                    |
| 20.25 | WS-BPEL: gateways e blocos estruturados                                    |        0 |     6 |     13 | 20.23; parte 7                              | não                                    |
| 20.26 | WS-BPEL: os cinco padrões estendidos da 14.2                               |        1 |     7 |     13 | 20.24 e 20.25                               | não                                    |
| 20.27 | A notação do 12.3, elemento por elemento                                   |        0 |    15 |     13 | P4; 19.4 e 19.11 a 19.13                    | block-notation.ts                      |
| 20.28 | As três sub-classes: Descriptive, Analytic e Common Executable             |       11 |     0 |      5 | P4; os elementos das Tabelas 2.1 a 2.4      | não                                    |
| 20.29 | Conformidade de modelagem de processo                                      |       14 |     0 |      8 | 20.27 e 20.28                               | properties/ do painel                  |
| 20.30 | Conformidade de execução e de WS-BPEL                                      |        8 |     1 |      5 | 20.26 e 20.28; o capítulo 13 inteiro        | não                                    |
| 20.31 | Conformidade de coreografia, a completa e a declaração final               |        9 |     0 |      5 | 20.21, 20.29 e 20.30                        | não                                    |
| Total |                                                                            |       82 |   138 |    306 |                                             |                                        |

Um requisito aparece numa fatia só, a que o fecha. As fatias sem requisito próprio (20.10 e 20.16) existem pelo que entregam a outras partes.

Abreviações de caminho (`PB` é a lib nova da 20.2):

| Sigla | Caminho                                                                                  |
| ----- | ---------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`    |
| PGP   | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out` |
| PGT   | `packages/process-graph/src/test/java/dev/processplatform/process/graph`                 |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`           |
| PB    | `packages/process-bpmn/src/main/java/dev/processplatform/process/bpmn`                   |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`               |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`                |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                   |
| OB    | `packages/outbox/src/main/java/dev/processplatform/outbox`                               |
| CT    | `packages/contracts`                                                                     |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                         |
| RELAY | `apps/backend/backoffice-bff/internal/relay`                                             |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                    |
| SH    | `apps/frontend/backoffice/src/shared`                                                    |
| NAV   | `apps/frontend/backoffice/src/layout`                                                    |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                       |
| ADR   | `docs/adr`                                                                               |
| GUIA  | `docs/guides`                                                                            |
| OST   | `infra/terraform/modules/observability-stack`                                            |
| REQ   | `plans/backend/13-requisitos`                                                            |
| P13   | `plans/backend/13-partes`                                                                |
| PLAN  | `plans/backend`                                                                          |
| SPEC  | `tmp/bpmn-13/bpmn-spec`                                                                  |

`P16`, `P17` e `P18` são os desenhos das partes 16, 17 e 18; `R62` e `R162` são os retornos das fatias 6.2 e 16.2; `GH` é o plano da entrega na worktree `GH-234`. `L` é a linha do texto da especificação 2.0.

## 2. Conferência do estado na main

| Assunto             | O que existe                                            | Citação                                                                                                                         | O que falta                                        |
| ------------------- | ------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------- |
| Catálogo            | 21 tipos de nó, com nome da plataforma                  | `PG/NodeKind.java:6` `Os 21 tipos de nó do editor de processos`                                                                 | a correspondência com o elemento do XML            |
| Tipo desconhecido   | é lido como Etapa, sem aviso                            | `PG/NodeKind.java:62` `return fromValue(value).orElse(TASK);`                                                                   | na importação, nunca trocar o tipo sem dizer (D09) |
| Definições          | itens, erros, escalações, sinais e definições de evento | `PG/Declarations.java:7` `o que o {@code Definitions} do BPMN contém além`                                                      | o arquivo que as contém, com namespace e imports   |
| Linguagem dos tipos | recorte de JSON Schema                                  | `PG/Declarations.java:20` `public static final String TYPE_LANGUAGE`                                                            | XML Schema, o padrão da norma (14.2)               |
| Extensões           | objeto livre em JSON                                    | `PG/BaseElement.java:11` `NOTE: as extensões são um objeto livre`                                                               | elemento e atributo XML de outro namespace         |
| Documento           | o serviço guarda o que não conhece                      | `PD/GraphDocument.java:15` `NOTE: o modelo não guarda apresentação (posição, largura das raias, chave`                          | um lugar com nome para o que veio do arquivo       |
| Painel              | grava só os membros que conhece                         | `FE/model/draft.ts:79` `const { itemDefinitions, errors, escalations, signals, eventDefinitions } =`                            | carregar `interchange` e `diagram`                 |
| Tamanho do bloco    | fixo                                                    | `FE/model/geometry.ts:2` `export const BLOCK_SIZE = { width: 180, height: 64 } as const;`                                       | tamanho por bloco                                  |
| Linha               | recalculada a cada desenho                              | `FE/edges/process-edge.tsx:22` `const [path, labelX, labelY] = getSmoothStepPath(props);`                                       | pontos guardados                                   |
| Arranjo sem desenho | existe                                                  | `FE/model/auto-layout.ts:304` `export function autoLayout<N extends GraphNode, E extends GraphEdge>(`                           | nada: a importação o usa                           |
| Baixar arquivo      | existe                                                  | `SH/process/save-file.ts:15` `const url = URL.createObjectURL(file.blob);`                                                      | nada: a exportação o usa                           |
| Criar processo      | rota com o documento da plataforma                      | `PA/in/rest/CreateProcessRequest.java:9` `@NotNull JsonNode document) {`                                                        | a rota de importar                                 |
| Teto do pedido      | 5 MiB                                                   | `BFF/process_routes.go:40` `const processMaxRequestBytes = 5 << 20`                                                             | nada                                               |
| Chamada             | por id e versão, no mesmo espaço                        | `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`                        | QName e namespace                                  |
| Suíte               | índice com 07:07-157, sem caso                          | `packages/process-graph/src/test/resources/conformance/requirements.tsv:280` `UserTask (implantação independente do rendering)` | o caso, na 20.15                                   |

**Busca de XML.** Em `1504c5ede`, nenhum `.java` nem `.gradle` usa `javax.xml`, `org.w3c.dom`, `XMLStream` ou `DocumentBuilderFactory`, e nenhum arquivo de trava tem biblioteca de BPMN, de WSDL ou o Xerces. O material da entrega não tem nenhum `.xsd`, `.bpmn` nem `.wsdl`.

**Os três desvios que travam a conformidade de execução** (01:01-488) são de outras partes: o prazo da borda não vence sozinho (`RW/adapters/in/engine/InterpreterWorkflow.java:856` `new RunEvent.DeadlineReached(step.step(), step.token(), null));`), o desvio sem a marca de automático espera uma pessoa (`PG/RunStep.java:283` `return Boolean.TRUE.equals(node.data().flag(NodeField.AUTOMATIC));`) e as junções exigem um par (`PC/domain/model/SplitPair.java:45` `join.name() + " não indica a abertura correspondente."));`).

**Regras de hoje que recusam BPMN válido**, e que a importação só avisa: uma entrada por bloco (`PC/domain/model/ConnectionProblem.java:28` `INPUT_TAKEN("o bloco de destino aceita uma só entrada; para reunir "`), ligação para o próprio bloco (`PC/domain/model/ConnectionProblem.java:21` `SELF("o bloco não pode ligar a ele mesmo."),`) e mais de um Início (`PC/domain/model/GraphValidator.java:140` `start.name() + ": o processo deve ter um só Início."));`). As partes 3 e 6 as tiram; até lá, o rascunho entra e a validação mostra.

**Fatos novos, que nenhuma lista registrava**

- O capítulo 14 escreve WSDL 1.1 (L20929 `mapping to WS-BPEL, using WSDL 1.1.`) e a Tabela 8.2 obriga a importar o 2.0 (L3632 `Importing Xml Schema 1.0, WSDL 2.0 and BPMN 2.0 types MUST be supported.`). Os dois são precisos (D14).
- O XSD impresso tem defeitos que impedem o uso como arquivo: tipo `xsd:String` (L4724 `<xsd:attribute name="name" type="xsd:String" use="optional"/>`), `anyAttribute` com nome (L3659 `<xsd:anyAttribute name="exporter" type="xsd:ID"/>`), `use` em elemento (L4782 `<xsd:element name="process" type="xsd:QName" use="required"/>`) e referência mal escrita (L14340 `<xsd:element ref="correlationSubcription" minOccurs="0" maxOccurs="unbounded"/>`).
- O exemplo da Tabela 12.43 cita uma forma que não existe nele: L19746 `choreographyActivityShape="DI_SubChoreography_SC" isMessageVisible="false"`, e o Shape da L19741 `<bpmndi:BPMNShape bpmnElement="SubChoreography_SC" isExpanded="false">` não declara `id`.
- As Tabelas 12.25 e 12.26 falam em `isVertical`, que o esquema não tem; o atributo é `isHorizontal` (L17129 `• + isHorizontal : Boolean [0..1]`).
- O capítulo 14 não mapeia sinal, escalação, condição, link, cancelamento, ad hoc, gateway complexo nem chamada (busca por nome nas linhas 20688 a 22296).

## 3. Decisões

São 30. As marcadas pedem a resposta do mantenedor, e a recomendada vale enquanto ela não vem.

### 3.1 Os pontos da lista e os que ela não registra

#### D01. O que entra no escopo dos capítulos que nenhuma lista cobre

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** As 20 listas não têm requisito dos capítulos 12, 14 e 15 nem das seções 7.6, 8.1 e 8.2, e o intercâmbio inteiro mora neles. O escopo só vale com a confirmação do mantenedor.
- **Opções:**
  - A. Entram os 138 requisitos do Anexo B, com a linha da especificação de cada um. Ganha: o desenho, as extensões, os arquivos e o WS-BPEL têm lista e prova, e a conformidade completa vira conta fechada. Perde: a parte cresce, e a maior fatia do crescimento é o WS-BPEL.
  - B. Entram só os capítulos 12 e 15 e as seções 7.6, 8.1 e 8.2. Ganha: a parte termina sem o WS-BPEL. Perde: 01:01-008, 01:01-010, 01:01-511 e 01:01-512, que já estão na lista, não fecham.
  - C. Ficar só com os 82 da lista. Ganha: nenhum requisito novo. Perde: 01:01-503, 01:01-504, 01:01-510 e 01:01-537 mandam trocar o desenho sem dizer o que ele tem, e a prova fica a critério de quem faz.
- **Escolhida:** A (recomendada).
- **Por quê:** O pedido é a paleta completa, sem item trocado por versão menor, e quatro requisitos da lista já exigem esses capítulos por referência. O Anexo B só escreve o que eles pedem.
- **Pontos respondidos:** P20-A.
- **Fonte:** L20690 `Note – The contents of this chapter is REQUIRED for BPMN BPEL Process Execution Conformance or for BPMN`; L1653 `One of the main goals of this specification is to provide an interchange format that can be used to exchange BPMN`; L1681 `The tool claiming Process Execution Conformance type MUST support import of BPMN Process diagram types`; Anexo B.

#### D02. Importar, exportar ou os dois

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** O plano recomendava só importar, porque a seção 2.2.2 fala só em importação. A Tabela 2.5 resume a mesma conformidade e pede as duas direções.
- **Opções:**
  - A. As duas direções, para todo tipo de diagrama. Ganha: cumpre a Tabela 2.5 em todas as colunas, e a prova de ida e volta passa a existir. Perde: o gravador e o leitor precisam dos mesmos elementos.
  - B. Só importar. Ganha: metade do trabalho. Perde: 01:01-537 e 01:01-285 ficam abertos, e as outras partes que esperam a ida e volta também.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto da 2.5 não deixa a exportação de fora em nenhuma coluna, e 01:01-537 está na lista confirmada.
- **Pontos respondidos:** P20-B, P13-01.
- **Fonte:** L1768 `Import/Export of Yes for Process and Yes for Process Yes for Process Yes for Choreography and`; L1681 `The tool claiming Process Execution Conformance type MUST support import of BPMN Process diagram types`; `PLAN/13-catalogo-de-nos-bpmn.md:97` `Importar e exportar XML BPMN.`.

#### D03. O que a plataforma declara, onde e a partir de quando

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** Só declara conformidade quem cumpre todos os pontos do tipo; quem cumpre parte diz que é baseado na especificação. Hoje nenhuma tela declara nada; o código e o ADR 0016 dizem que a notação é inspirada na BPMN.
- **Opções:**
  - A. Matriz de conformidade gerada das listas e da suíte, com página no painel; a frase da tela sai da matriz: "baseado na BPMN 2.0" até um tipo ou uma sub-classe fechar, a começar pela Descriptive. Um teste compara a frase com a matriz. Ganha: nenhuma declaração sem prova. Perde: a matriz vira arquivo a manter, e por isso é gerada, a partir de uma cópia das listas em `packages/contracts`, para o código não depender da pasta de planos.
  - B. Declarar à mão no README quando a entrega acabar. Ganha: nada a construir. Perde: ninguém percebe quando um requisito volta a falhar, e a frase fica errada.
  - C. Não declarar nada. Ganha: nenhum risco de declarar errado. Perde: 01:01-001, 01:01-003 e 01:01-043 pedem que se saiba o que cada tipo tem.
- **Escolhida:** A (recomendada).
- **Por quê:** A regra é de declaração, e a prova dela é um teste sobre o texto exibido.
- **Pontos respondidos:** P20-C.
- **Fonte:** L1213 `Software can claim compliance or conformance with BPMN 2.0 if and only if the software fully matches the applicable`; L1214 `compliance points as stated in the specification. Software developed only partially matching the applicable compliance`; L1282 `For a tool to claim support for a sub-class the following criteria MUST be satisfied:`; `FE/model/block-notation.ts:4` `na notação visual inspirada em BPMN`.

#### D04. O que é cumprir a conformidade BPEL

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A 2.3 pede suporte ao mapeamento para WS-BPEL. O texto não diz se a ferramenta precisa também executar o WS-BPEL.
- **Opções:**
  - A. Gerador de WS-BPEL 2.0 a partir da versão publicada, com os WSDL dele, sem motor de WS-BPEL: quem executa a plataforma é o interpretador de hoje. Ganha: cumpre o mapeamento e não cria um segundo motor. Perde: o comportamento igual se prova pela estrutura do resultado e pelos casos da suíte, e não por uma execução do arquivo.
  - B. Gerador e um motor de WS-BPEL (Apache ODE) para rodar o resultado na esteira. Ganha: prova pela execução. Perde: `org.apache.ode:ode-bpel-compiler` parou na 1.3.8, de 22/03/2018 (repo1.maven.org, `maven-metadata.xml`, lido em 25/12/2026), e seria dependência nova só de teste.
  - C. Deixar a BPEL fora. Ganha: cinco fatias a menos. Perde: 01:01-008, 01:01-010, 01:01-511 e 01:01-512 não fecham.
- **Escolhida:** A (recomendada).
- **Por quê:** A 2.3 fala em suportar o mapeamento da BPMN para WS-BPEL, e a execução já é a da própria plataforma. Fica por último porque depende de quase todos os elementos.
- **Pontos respondidos:** P20-D, 01:01-512.
- **Fonte:** L1686 `Special type of Process Execution Conformance that supports the BPMN mapping to WS-BPEL as specified in Section`; L1689 `Note – The tool claiming BPEL Process Execution Conformance MUST fully support Process Execution Conformance.`; L20736 `for blocks following the patterns described here. Mapping a BPMN block to WS-BPEL includes mapping all of its`.

#### D05. De onde vem o XML Schema oficial

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A norma remete os arquivos XSD a um pacote da OMG que não está no material. O site da OMG recusou o pedido automático (403 em 25/12/2026, nos cinco endereços de `www.omg.org/spec/BPMN/20100501/`). O que está impresso no PDF tem erros e não serve como arquivo.
- **Opções:**
  - A. O mantenedor baixa o pacote DTC/2010-05-04 e o entrega para o repositório, com a licença conferida. Ganha: a fonte é a oficial, e a esteira valida todo arquivo exportado contra ela. Perde: depende de uma pessoa.
  - B. Usar os XSD que vêm dentro de uma biblioteca (`org.camunda.bpm.model:camunda-bpmn-model` 7.24.0, de 14/10/2025, publicada pelo projeto Camunda no Maven Central). Ganha: não espera ninguém. Perde: é cópia de terceiro, e não conferi se ela é igual à da OMG.
  - C. Reescrever o esquema a partir do PDF. Ganha: nenhuma dependência. Perde: o texto tem `xsd:String` com maiúscula, `anyAttribute` com nome e uma lista de defeitos que viraria escolha nossa.
- **Escolhida:** A (recomendada).
- **Por quê:** O esquema é a régua da prova; uma cópia corrigida por nós mediria a nós mesmos. Só a parte de validação da 20.9 espera por isso.
- **Pontos respondidos:** P20-L.
- **Fonte:** L22314 `15.2 Machine Readable Files`; L22315 `BPMN 2.0 machine readable files, including XSD, XMI, and XSLT files can be found in OMG Document`; L3659 `<xsd:anyAttribute name="exporter" type="xsd:ID"/>`; L4724 `<xsd:attribute name="name" type="xsd:String" use="optional"/>`.

#### D06. XMI e XSLT

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão:** A norma descreve a troca em XML e em XMI, e a conversão entre as duas.
- **Opções:**
  - A. Só XML. Ganha: é o formato que o capítulo 15 detalha e o que tem o desenho publicado. Perde: quem só lê XMI precisa converter com as folhas XSLT da OMG.
  - B. XML e XMI, com as folhas XSLT do pacote. Ganha: as duas formas. Perde: o próprio texto diz que o XMI do desenho ainda ia ser publicado, e sem desenho não há troca de diagrama; e o `java.xml` do JDK só roda XSLT 1.0, e não conferi a versão das folhas.
- **Escolhida:** A (recomendada).
- **Por quê:** A L16908 aceita uma ou outra forma, e só a do XML está completa no texto. Como corta uma forma que a norma descreve, a escolha é do mantenedor.
- **Pontos respondidos:** P20-M.
- **Fonte:** L16908 `As such, its instances can be serialized and interchanged using XMI. BPMN DI is also defined by an XML schema. Thus`; L22414 `The BPMN 2.0 XMI for the interchange of diagram information will be published once the OMG Diagram Definition`; L22419 `15.5 XSLT Transformation between XSD and XMI`.

#### D07. Até onde vai o mapeamento para WS-BPEL (01:01-511)

- **Questão:** A 14.1 dá a forma exata de um conjunto de blocos. A 14.2 trata do resto pelo comportamento e mostra cinco padrões, sem fixar a escrita.
- **Opções:**
  - A. A 14.1 inteira e os cinco padrões da 14.2. O processo que o texto manda não mapear (com impasse, sem sincronização) e o elemento que o capítulo não mapeia (User, Manual, Script e Business Rule Task, Call Activity, Ad-Hoc Sub-Process, Complex Gateway, link, sinal, escalação, condição e cancelamento) são recusados, com o bloco e o trecho. Ganha: cobre tudo o que o capítulo mapeia. Perde: a 14.2 exige separar processos derivados.
  - B. Só a 14.1, e recusar o resto. Ganha: uma fatia a menos. Perde: laços entrelaçados, laço sem fim e atividade alcançada por dois caminhos têm padrão no texto e ficariam de fora.
- **Escolhida:** A (recomendada).
- **Por quê:** O que está escrito com padrão entra. A recusa do que sobra segue a própria norma: ela diz que nem todo processo tem mapeamento direto e que a User Task depende de um padrão que ainda não existia. Os outros nomes da lista não aparecem nas linhas 20688 a 22296 do texto (busca por nome). Nada disso deixa de funcionar na plataforma: a recusa é só da geração do WS-BPEL.
- **Pontos respondidos:** 01:01-511.
- **Fonte:** L20702 `Not all BPMN orchestration Processes can be mapped to WS-BPEL in a straight-forward way. That is because BPMN`; L20707 `To map a BPMN orchestration Process to WS-BPEL it MUST be sound, that is it MUST contain neither a deadlock nor`; L22128 `Additional sound BPMN Process models whose block hierarchy contains blocks that have not been addressed in the`; L22132 `such as the upcoming OASIS BPEL4People standard to map BPMN User Tasks, or other WS-BPEL extensions.`; L22135 `mapping of a BPMN Process model to an executable WS-BPEL process: The observable behavior of the target WS-`.

#### D08. O que é o Definitions na plataforma

- **Questão:** Definitions é a raiz do arquivo, com atributos próprios, vários elementos raiz e os desenhos. A plataforma guarda um processo por documento. A parte 1 pôs as definições em `declarations`, e a parte 9 pôs os atributos do Process em `process`.
- **Opções:**
  - A. Só existe no arquivo: montado na exportação e desfeito na importação. Ganha: nada novo no documento. Perde: o que veio junto (exportador, relações, namespaces, extensões da raiz) some na volta.
  - B. Montado na exportação, com o que veio do arquivo guardado num membro novo da raiz do documento, `interchange`. `declarations` continua sendo o conteúdo reutilizável, `process`, os atributos do Process, e `diagram`, a apresentação. Ganha: a volta sai igual, e o dado viaja com a revisão, a versão publicada e a cópia do processo, sem tabela nova. Perde: o painel descarta o que não conhece e precisa carregar o membro.
  - C. Recurso próprio, com tela. Ganha: vários processos no mesmo Definitions. Perde: um agregado acima do processo e da colaboração do espaço, que ninguém pediu e que contraria a D08 da parte 1.
- **Escolhida:** B (recomendada).
- **Por quê:** Não muda nada do construído: a D08 da parte 1 e a D27 da parte 9 seguem valendo, e a colaboração do espaço da parte 16 exporta o Definitions dela pelo mesmo gravador. `interchange` fica fora do hash, como a posição: mudar só ele não muda o hash de nenhuma versão.
- **Pontos respondidos:** P20-E.
- **Fonte:** L3550 `The Definitions class is the outermost containing object for all BPMN elements. It defines the scope of visibility`; `P13/01-mensagens-sinais-erros.md:473` ``Membro opcional `declarations` no nível de cima``; `P13/09-recursos-e-interacao-humana.md:400` `Onde ficam os atributos do Process no documento`; `P16:635` ```diagram.pools` é apresentação``.

#### D09. O que fazer com o que a importação não entende

- **Questão:** Um arquivo de outra ferramenta traz atributos e elementos de outros namespaces, extensões obrigatórias, tipos que a plataforma ainda não tem e referências quebradas.
- **Opções:**
  - A. Recusar o arquivo inteiro só em quatro casos: XML inválido ou perigoso, raiz que não é `definitions`, extensão com `mustUnderstand` que a plataforma não conhece e nenhum processo nem colaboração dentro. O resto entra: o desconhecido fica guardado no elemento e volta na exportação, e cada caso vira uma linha do relatório. Nenhum tipo é trocado por outro sem dizer. Ganha: nada some em silêncio. Perde: o rascunho pode nascer com erros de validação para corrigir.
  - B. Recusar tudo o que não se entende. Ganha: o rascunho nasce limpo. Perde: quase nenhum arquivo de outra ferramenta entra, porque todas gravam extensões.
  - C. Descartar o que não se entende e avisar no fim. Ganha: simples. Perde: a volta não devolve o arquivo, e a 7.6 só deixa ignorar a extensão opcional.
- **Escolhida:** A (recomendada).
- **Por quê:** É o que a 7.6 e a 8.2.3 mandam: entender a obrigatória e poder ignorar a opcional. A publicação continua sendo a barreira: o rascunho importado passa pela mesma validação.
- **Pontos respondidos:** P20-F.
- **Fonte:** L3355 `declare extensions). If a mandatory extension is used, a compliant implementation MUST understand the extension. If an`; L3356 `optional extension is used, a compliant implementation MAY ignore the extension.`; L3808 `mustUnderstand: boolean This flag defines if the semantics defined by the extension definition and its`; `PD/DocumentReader.java:24` `NOTE: estrutura quebrada e campo conhecido`.

#### D10. O desenho do arquivo e o do editor

- **Questão:** O arquivo traz posição, tamanho, pontos da linha e lugar do rótulo. O editor grava só a posição do bloco, usa um tamanho fixo e traça a linha sozinho.
- **Opções:**
  - A. Guardar o desenho do arquivo em `diagram.shapes`, `diagram.edges` e `diagram.planes`, por id de elemento, e desenhar por ele até a pessoa mover o bloco ou a ligação; o que foi mexido passa ao traçado do editor. Sem desenho no arquivo, usa o arranjo automático. Ganha: o diagrama aparece como veio e volta igual. Perde: o canvas passa a ter dois jeitos de traçar a linha.
  - B. Usar só a posição e refazer o resto. Ganha: um traçado só. Perde: a linha e o tamanho mudam na ida e volta, e 01:01-503 pede a troca do desenho.
  - C. Só mostrar o desenho original numa imagem ao lado. Ganha: não mexe no canvas. Perde: a exportação não devolve o desenho.
- **Escolhida:** A (recomendada).
- **Por quê:** O membro `diagram` já é o lugar da apresentação nos desenhos das partes 16 e 18, fora do hash. A posição do bloco continua no nó, com a mesma origem.
- **Pontos respondidos:** P20-G, 01:01-504.
- **Fonte:** L16918 `The focus of BPMN DI is the interchange of laid out shapes and edges that constitute a BPMN diagram. Each shape and`; `FE/model/geometry.ts:2` `export const BLOCK_SIZE`; `FE/edges/process-edge.tsx:22` `getSmoothStepPath(props)`; `P18:806` ```diagram.choreography` é apresentação``.

#### D11. Os blocos da plataforma que não têm elemento próprio na BPMN

- **Questão:** Aprovação, Laço, Para cada, a saída "Prazo expirado", o desvio decidido por pessoa, o marco do quadro, os campos do formulário e a conexão da atividade não têm nome na norma.
- **Opções:**
  - A. Gravar no elemento BPMN mais próximo, com o que é da plataforma em `extensionElements`, no namespace `urn:process-platform:bpmn`. Uma tabela só, usada pelo gravador e pelo leitor. O bloco com saída a mais (Aprovação, prazo) vira os elementos que a norma usa para isso, com uma marca que os junta na volta. A extensão nunca leva `mustUnderstand`. Ganha: outra ferramenta abre e entende o fluxo; a volta reconstrói o bloco. Perde: quem edita fora e apaga a extensão recebe de volta o elemento simples, com aviso.
  - B. Recusar a exportação de processo com esses blocos. Ganha: XML só com a norma. Perde: quase todo processo de hoje tem um deles.
  - C. Converter para os elementos equivalentes, sem marca nem extensão. Ganha: XML só com a norma. Perde: a volta não reconhece o bloco original, e o que a norma não tem se perde.
- **Escolhida:** A (recomendada).
- **Por quê:** A 7.6 prevê esse uso e proíbe só a extensão que contradiz a semântica: por isso o prazo vira evento de borda, e não um atributo solto. A tabela está na seção 4.2.
- **Pontos respondidos:** P20-H.
- **Fonte:** L3348 `attributes. It can be used by modelers and modeling tools to add non-standard elements or Artifacts to satisfy a`; L3349 `specific need, such as the unique requirements of a vertical domain, and still have valid BPMN Core. Extension`; `FE/model/block-notation.ts:199` `Próprio da plataforma; no BPMN, o mais próximo é`.

#### D12. Os ids e o targetNamespace

- **Questão:** O XML exige id único no arquivo e no formato NCName. O id da plataforma é um texto livre, repetido entre a versão e o rascunho, e pode começar com número.
- **Opções:**
  - A. `targetNamespace` por versão (`urn:process-platform:process:<id>:<versão>` ou `:draft`), e prefixo fixo por tipo de elemento, desfeito na volta. O id que vem de fora é mantido; só o repetido ou inválido ganha um novo, com linha no relatório. Ganha: a mesma versão exporta sempre o mesmo arquivo. Perde: o id do arquivo não é igual ao do documento.
  - B. Gerar ids novos a cada exportação, com a correspondência na extensão. Ganha: nunca colide. Perde: dois arquivos da mesma versão saem diferentes.
- **Escolhida:** A (recomendada).
- **Por quê:** O arquivo estável é o que deixa comparar a ida e a volta por texto.
- **Pontos respondidos:** P20-I.
- **Fonte:** L3573 `targetNamespace: string This attribute identifies the namespace associated with the`; L22333 `Each file MUST declare a “targetNamespace” that MAY differ between multiple files of one model.`; L3704 `id: string This attribute is used to uniquely identify BPMN elements. The id is`; L22403 `situations however, the reference is still based on IDs.`.

#### D13. Um arquivo ou vários

- **Questão:** O modelo pode vir em um ou mais arquivos ligados por `import`, e `location` pode ser um endereço da rede.
- **Opções:**
  - A. Exportar um arquivo BPMN só, com tudo dentro, e ao lado dele os XSD e WSDL que ele importa; aceitar vários na importação, enviados juntos; e nunca buscar endereço. A referência ao que não veio vira linha do relatório e fica guardada. Ganha: o conjunto é sempre completo, e o arquivo não faz o servidor chamar ninguém. Perde: quem tem o arquivo na rede precisa baixá-lo e enviá-lo.
  - B. Buscar os `location` com a proteção de destino que as conexões já têm. Ganha: um envio só. Perde: abre uma saída de rede no `process` guiada por conteúdo de terceiro.
- **Escolhida:** A (recomendada).
- **Por quê:** A própria norma pede o conjunto fechado. A regra é a mesma do desenho da parte 14 e da F8 da parte 1.
- **Pontos respondidos:** P20-J.
- **Fonte:** L22329 `A domain-specific set of model elements is interchanged in one or more BPMN files. The root element of each file`; L22330 `MUST be <bpmn:definitions>. The set of files MUST be self-contained, i.e., all definitions that are used in a file`; L3634 `location: string [0..1] Identifies the location of the imported element.`; `P13/01-mensagens-sinais-erros.md:1022` `importação de WSDL sem resolver entidade externa nem buscar`.

#### D14. WSDL 1.1, 2.0 ou os dois

**Combinada com a sessão jarvis em 25/12/2026, 16:20.** A porta do leitor nasce na F8 (#186), sem supor a versão; a F8 traz o leitor de 1.1, e a 20.12, o de 2.0. **A biblioteca precisa da resposta do mantenedor**, na pergunta que a jarvis já fez a ele para a F8.

- **Questão:** A F8 da parte 1 (#186) lê WSDL 1.1. A Tabela 8.2 obriga a importar WSDL 2.0, e o capítulo 14 escreve WSDL 1.1.
- **Opções:**
  - A. Os dois na importação, atrás da mesma porta da F8, e o 1.1 na geração do WS-BPEL. Ganha: cumpre a Tabela 8.2 e o capítulo 14. Perde: um segundo leitor.
  - B. Só o 1.1. Ganha: a F8 fica como está. Perde: um MUST da Tabela 8.2.
  - C. Só o 2.0. Ganha: cumpre a Tabela 8.2. Perde: os serviços SOAP de hoje descrevem-se em 1.1, e o capítulo 14 gera 1.1.
- **Escolhida:** A (recomendada).
- **Por quê:** São duas obrigações de lugares diferentes do texto. O leitor de 2.0 é desta parte (20.12) e usa a porta da F8. Das bibliotecas, duas estão velhas: `wsdl4j` 1.6.3, de 19/06/2017, só lê o 1.1; `woden-core` 1.0M10, de 12/09/2015, lê o 2.0 e nunca saiu de versão prévia (repo1.maven.org, 25/12/2026). Uma é mantida e lê as duas versões: `org.ow2.easywsdl:easywsdl-wsdl` 2.9.0, de 12/02/2026, com 14 versões e licença BSD de três cláusulas; ela traz o JAXB (`jaxb-runtime` e `hisrc-basicjaxb-runtime`), com reflexão, e o efeito no build nativo não foi medido. A alternativa é ler com o `java.xml` do JDK, um leitor próprio. Como a regra é não escrever o que uma biblioteca madura já resolve, a escolha é do mantenedor.
- **Pontos respondidos:** P20-K.
- **Fonte:** L3632 `Importing Xml Schema 1.0, WSDL 2.0 and BPMN 2.0 types MUST be supported.`; L20929 `mapping to WS-BPEL, using WSDL 1.1.`; `P13/01-mensagens-sinais-erros.md:980` `Leitor de WSDL atrás de porta`.

#### D15. Esperar as 19 partes ou começar já, e quem escreve a forma XML de cada elemento

**Precisa ser combinada com a sessão jarvis.** A linha do plano deixa de dizer "1 a 19", e a guarda exige que o tipo novo dela entre na lista de pendentes ou ganhe a forma XML no mesmo PR.

- **Questão:** O plano põe a parte 20 depois das 19. Mas 25 requisitos de outras partes só fecham com a forma XML, e o contêiner, o desenho e os tipos de hoje não esperam ninguém.
- **Opções:**
  - A. Três etapas: a base agora (20.1 a 20.9); as famílias de elementos em fatias daqui, cada uma quando o elemento existir; a matriz, as declarações e o WS-BPEL no fecho. Um teste exaustivo falha quando um tipo ou uma declaração nova não tem forma XML nem está na lista de pendentes. Ganha: ninguém espera a parte 20, e nada é esquecido. Perde: o elemento novo passa um tempo na lista de pendentes, e o relatório da exportação o cita.
  - B. Cada fatia que cria o elemento escreve também a forma XML. Ganha: nasce completo. Perde: muda o tamanho de dezenas de fatias já desenhadas pelas duas sessões.
  - C. Tudo no fim, como no plano. Ganha: não muda a ordem. Perde: 25 requisitos das outras partes ficam abertos até lá.
- **Escolhida:** A (recomendada).
- **Por quê:** É a única que não muda fatia já desenhada e que ainda acusa o esquecimento por teste.
- **Pontos respondidos:** P20-O.
- **Fonte:** `PLAN/13-catalogo-de-nos-bpmn.md:70` `Conformidade e intercâmbio de diagramas`; `PLAN/13-levantamento/retornos/friday-conferencia-20.md`, tabela "O que as outras partes esperam"; `PG/NodeKind.java:6` `Os 21 tipos de nó do editor de processos`.

#### D16. Onde se prova o intercâmbio

- **Questão:** A suíte de conformidade roda o interpretador, e dela só o 07:07-157 é desta parte. A troca de arquivos precisa de outra prova.
- **Opções:**
  - A. Um conjunto de arquivos versionado na lib, com as oito instâncias da seção 12.4, um arquivo por elemento e um por regra de recusa; cada um importado, exportado e comparado pelo grafo, pelo hash e pelo desenho, na esteira. Ganha: a prova é automática. Perde: os arquivos são nossos.
  - B. A mais, os modelos do grupo de intercâmbio da OMG (`bpmn-miwg/bpmn-miwg-test-suite`, no GitHub, com atividade em 07/12/2026). Ganha: arquivos de outras ferramentas. Perde: a licença aparece como "Other", e versionar arquivo de terceiro pede conferência.
- **Escolhida:** A (recomendada).
- **Por quê:** A B entra quando a licença for conferida; até lá, a importação de um arquivo de outra ferramenta é feita à mão na conferência final, e o relato diz qual foi.
- **Pontos respondidos:** P20-N.
- **Fonte:** L19213 `Table 12.36 - Expanded Sub-Process BPMN DI instance`; L19698 `Table 12.43 - Choreography BPMN DI instance`; `api.github.com/repos/bpmn-miwg/bpmn-miwg-test-suite` (lido em 25/12/2026).

#### D17. O formato do texto da anotação (02:02-071)

- **Questão:** O XSD traz `textplain` como padrão, sem barra. A Tabela 8.4 pede o formato MIME, com `text/plain`.
- **Opções:**
  - A. Ler `textplain` como `text/plain` e gravar sempre o `textFormat`, com a barra. Vale também para `documentation`. Ganha: quem lê não depende do padrão do esquema. Perde: um atributo a mais em cada texto.
  - B. Omitir quando for o padrão. Ganha: arquivo menor. Perde: quem seguir o XSD ao pé da letra recebe `textplain`.
- **Escolhida:** A (recomendada).
- **Por quê:** É a D06 da parte 19, aplicada ao arquivo.
- **Pontos respondidos:** 02:02-071.
- **Fonte:** L3739 `textFormat: string This attribute identifies the format of the text. It MUST follow the mime-type`; L4495 `<xsd:attribute name="textFormat" type="xsd:string" default="textplain"/>`; `P13/19-artefatos-e-notacao.md:173` `A leitura do valor do XSD fica com a importação, na parte 20.`.

#### D18. O tipo e a assinatura da correlação (02:02-131 e 02:02-134)

- **Questão:** O XSD diz que `CorrelationProperty.type` é um QName, e a Tabela 8.32, um texto. O mesmo XSD dá a `correlationSubscription` um `process` que nenhuma tabela lista.
- **Opções:**
  - A. Gravar o tipo simples como `xsd:string` e os irmãos dele, e o tipo de item pelo QName do `itemDefinition`; gravar a assinatura como o metamodelo descreve, com a chave e os vínculos contidos e sem `process`; aceitar as duas formas dos dois na leitura. Ganha: o arquivo passa no esquema e no metamodelo. Perde: a leitura tem duas formas a testar.
  - B. Seguir só o XSD impresso. Ganha: uma forma. Perde: `process` é um elemento com `use`, que o XML Schema não aceita em elemento, e nenhum arquivo passaria.
- **Escolhida:** A (recomendada).
- **Por quê:** O texto se contradiz, e a leitura tolerante não perde nada. Quando o pacote oficial chegar (D05), a forma gravada é conferida contra ele.
- **Pontos respondidos:** 02:02-131, 02:02-134.
- **Fonte:** L4731 `<xsd:element name="correlationProperty" type="tCorrelationProperty" substitutionGroup="rootElement"/>`; L4777 `<xsd:element name="correlationSubscription" type="tCorrelationSubscription"/>`; L4782 `<xsd:element name="process" type="xsd:QName" use="required"/>`.

#### D19. O tipo de retorno da expressão (03:03-016)

- **Questão:** O exemplo da Tabela 8.43 usa um filho `evaluatesToType`, e o XSD, o atributo `evaluatesToTypeRef`.
- **Opções:**
  - A. Gravar pelo atributo do XSD e aceitar o filho na leitura. O valor é um tipo do XML Schema ou o QName de um item. Ganha: segue o esquema e lê o exemplo da própria norma. Perde: nada relevante.
  - B. Gravar pelo exemplo. Perde: o arquivo não passa no esquema.
- **Escolhida:** A (recomendada).
- **Por quê:** O esquema é a parte normativa da troca, e o exemplo só ilustra.
- **Pontos respondidos:** 03:03-016.
- **Fonte:** L4963 `<formalExpression id=“ID_2">`; L5527 `<xsd:attribute name="evaluatesToTypeRef" type="xsd:QName"/>`.

#### D20. As referências cruzadas que não batem

- **Questão:** O capítulo 2 cita seções com o número antigo: "seção 13.1" para o desenho, "seção 14" para a semântica de execução e "seção 15.1" para o WS-BPEL. A Tabela 2.5 lista Conversation e Correlation entre os elementos da modelagem.
- **Opções:**
  - A. Ler pela matéria: 01:01-504 é a 12.1, 01:01-505 é a 13.2.2, 01:01-506 é a lista do capítulo 13 e 01:01-511 é a 14.1; e contar Conversation e Correlation em 01:01-535. Ganha: cada requisito aponta para um texto que existe. Perde: nada.
  - B. Ler ao pé da letra. Perde: a 13.1 é a introdução da execução, e o requisito perde o sentido.
- **Escolhida:** A (recomendada).
- **Por quê:** Os títulos dos capítulos confirmam a troca. A lista já traz a observação em cada um.
- **Pontos respondidos:** 01:01-504, 01:01-505, 01:01-535.
- **Fonte:** L1654 `definitions (both domain model and diagram layout) between different tools. The implementation should support the`; L16889 `12.1 BPMN Diagram Interchange (BPMN DI)`; L1668 `The BPMN execution semantics have been fully formalized in this version of the specification. The tool claiming BPMN`; L20733 `14.1 Basic BPMN-BPEL Mapping`; L1756 `BPMN Diagram All Task types, embedded N/A N/A Message, Choreography`.

### 3.2 Escolhas de desenho

#### D21. O que conta como atendido

- **Questão:** A lista dá 19 requisitos como atendidos. O pedido do desenho só aceita atendido com o código e o teste no commit. Só três têm os dois.
- **Opções:**
  - A. Seguir o critério ao pé da letra: ficam atendidos 01:01-689, 01:01-690 e 07:07-198; os outros 16 passam a parcial e fecham na matriz, com um teste que diz o que a plataforma faz com cada regra. Ganha: a conta do desenho não tem atendido sem prova. Perde: a contagem difere da lista, que dizia 28 ausentes, 35 parciais e 19 atendidos.
  - B. Manter os 19 e só anotar a falta do teste. Ganha: a conta bate com a lista. Perde: 01:01-002 é uma regra de declaração sem nenhuma barreira, e a permissão que a plataforma não usa fica sem registro.
- **Escolhida:** A (recomendada).
- **Por quê:** Permissão também se prova: 01:01-506 deixa ignorar elementos não operacionais, e o mantenedor pediu que todos funcionem. A matriz registra "permissão não usada", e o teste cobra a frase.
- **Fonte:** L1214 `compliance points as stated in the specification. Software developed only partially matching the applicable compliance`; L1670 `specified in Section 14.2.2. Non-operational elements listed in Chapter 14 MAY be ignored by implementations claiming`; `PED:69` `Requisito atendido só continua atendido com a prova no commit`.

#### D22. Onde moram o leitor e o gravador, e com que biblioteca

- **Questão:** Nada no repositório lê ou escreve XML. O `process` guarda o documento, e as libs `process-graph` e `process-document` são planas e puras.
- **Opções:**
  - A. Lib nova `packages/process-bpmn`, do gerador `lib-java`, só com o `java.xml` do JDK 21, usada pelos adaptadores do `process` atrás de duas portas do núcleo (`BpmnFiles` e, na 20.22, `BpelFiles`). Ganha: nenhuma dependência, e o desconhecido fica guardado, porque o leitor é nosso. Perde: a tabela de elementos é escrita por nós.
  - B. `org.camunda.bpm.model:camunda-bpmn-model` 7.24.0 (projeto Camunda, 14/10/2025). Ganha: modelo de objetos pronto, com os XSD. Perde: dependência nova, um segundo modelo de grafo para traduzir e o rumo do Camunda 7 a conferir; precisa do mantenedor.
  - C. `org.flowable:flowable-bpmn-converter` 8.0.0 (projeto Flowable, 27/02/2026). Ganha: leitura e escrita prontas. Perde: o modelo é o do motor Flowable, e não conferi se ele guarda o que não conhece; precisa do mantenedor.
  - D. `bpmn-moddle` 10.4.0 (bpmn.io, licença MIT, 02/12/2026), no painel. Ganha: o metamodelo completo em JSON, muito usado. Perde: é JavaScript, e a regra e a permissão moram no `process`, em Java; precisa do mantenedor.
- **Escolhida:** A (recomendada).
- **Por quê:** O trabalho grande é a tradução entre o grafo da plataforma e a BPMN, e nenhuma biblioteca a faz. A parte 14 já decidiu usar o `java.xml` na lib `process-xml`; quem vier primeiro cria a leitura segura, e a outra usa. Versões e datas de repo1.maven.org e registry.npmjs.org, lidas em 25/12/2026.
- **Pontos respondidos:** P20-L, na parte da biblioteca.
- **Fonte:** `P13/14-dados.md:920` ``Libs novas, do gerador `lib-java```; `PD/GraphDocument.java:15` `NOTE: o modelo não guarda apresentação`.

#### D23. Os limites da leitura

- **Questão:** O arquivo vem de fora. XML aceita entidade externa, expansão de entidades e aninhamento sem fim, e a Lambda do `process` tem 256 MB.
- **Opções:**
  - A. Recusar qualquer DTD, não resolver nada de fora, ligar o processamento seguro do JDK e contar elementos, profundidade e tamanho de texto enquanto lê, com teto na configuração. Soma dos arquivos limitada pelos 5 MiB que o BFF já aplica. O trecho guardado em `interchange` passa pela mesma leitura antes de sair num arquivo, porque também chega pela rota de salvar. Ganha: o pior arquivo falha cedo e com código. Perde: um diagrama enorme é recusado.
  - B. Subir o arquivo ao S3 e ler num consumer. Ganha: sem limite de tempo da rota. Perde: fila, estado e tela de espera para arquivos que costumam ter poucos KB.
- **Escolhida:** A (recomendada).
- **Por quê:** O limite de 5 MiB já existe na rota, e os exemplos da norma têm menos de 10 KB. Se um caso real passar do teto, a B é a evolução.
- **Fonte:** `BFF/process_routes.go:40` `const processMaxRequestBytes = 5 << 20`; `apps/backend/process/serverless.yml:63` `memorySize: 256`; `apps/backend/process/serverless.yml:64` `timeout: 29`; classes `XMLInputFactory` e `XMLConstants` do JDK 21, lidas com `javap`.

#### D24. Como os arquivos viajam

- **Questão:** A importação leva de um a vários arquivos, e a exportação devolve o BPMN e os XSD e WSDL importados.
- **Opções:**
  - A. JSON nas duas direções: `{ files: [{ name, content }] }`. Ganha: um contrato só, conferido pelo OpenAPI e pelo e2e, que valida pedido e resposta; o relatório cabe na mesma resposta. Perde: o XML vai escapado dentro do JSON, um pouco maior.
  - B. XML cru num sentido e no outro, com `Content-Disposition`, que o BFF já repassa. Ganha: `curl` grava o arquivo direto. Perde: um arquivo por vez, e o relatório precisa de outra rota.
  - C. Um `.zip`. Ganha: um pacote. Perde: corpo binário na Lambda, que não conferi, e a leitura segura de compactado.
- **Escolhida:** A (recomendada).
- **Por quê:** Quem opera usa a tela, e ela grava os arquivos com o que já existe no painel. O contrato igual nas duas pontas deixa importar o que se exportou sem montar nada.
- **Fonte:** `SH/process/save-file.ts:15` `const url = URL.createObjectURL(file.blob);`; `RELAY/relay.go:113` `request.Header.Set(contentTypeHeader, headerOrDefault(call.Header, contentTypeHeader))`; `RELAY/relay.go:46` `"Content-Disposition",`.

#### D25. As rotas, as páginas e as permissões

- **Questão:** Exportar, importar e ver a conformidade são operação de pessoa.
- **Opções:**
  - A. Exportar: ação "Exportar" na barra do editor e na lista de versões, com `processes:read`. Importar: página `/processos/importar`, item de menu "Importar BPMN", com `processes:create`. Conformidade: página `/processos/conformidade`, item "Conformidade BPMN", com `processes:read`. Ganha: usa as permissões que existem. Perde: dois itens a mais no menu.
  - B. Permissões novas (`processes:import`, `processes:export`). Ganha: controle fino. Perde: quem lê o processo já pode copiá-lo pela API, e quem cria já pode colar o mesmo conteúdo.
- **Escolhida:** A (recomendada).
- **Por quê:** As permissões seguem o que cada caso de uso faz: ler e criar.
- **Fonte:** `PC/application/service/CreateProcess.java:57` `granted.require(ProcessPermission.CREATE)`; `PC/application/service/SimulateProcess.java:62` `granted.require(ProcessPermission.READ)`; `FE/editor-toolbar.tsx:171` `label: 'Imprimir',`; `NAV/nav.ts:94` `href: '/processos',`.

#### D26. O que a importação cria

- **Questão:** O arquivo pode ter vários processos e uma colaboração, e pode ser a volta de um processo que já existe aqui.
- **Opções:**
  - A. Cria sempre rascunhos novos, um por processo, e a colaboração do espaço quando houver, todos ou nenhum, numa transação; `Idempotency-Key` obrigatória; devolve a lista e o relatório. Ganha: nada do que existe muda, e repetir o envio não duplica. Perde: até 30 processos por envio, e atualizar um processo por arquivo pede comparar e copiar.
  - B. A mais, oferecer "substituir o rascunho" do processo aberto. Ganha: a volta de uma edição externa. Perde: a pessoa pode perder a edição em curso.
- **Escolhida:** A (recomendada).
- **Por quê:** É a D12 da parte 16, que trata a colaboração importada como rascunhos. O pedido e a norma falam em importar definições, e não em sincronizar. A B pode vir depois, sobre a comparação de versões que já existe. A chave é obrigatória porque a cópia, que também cria, já a exige; a 4.6 diz o que o recibo guarda e de onde vem o teto.
- **Fonte:** L1681 `The tool claiming Process Execution Conformance type MUST support import of BPMN Process diagram types`; `PC/application/service/DuplicateProcess.java:93` `ProcessDefinition copy = source.definition().duplicate(`; `PA/in/rest/ProcessesResource.java:245` `@RestHeader(IDEMPOTENCY_KEY) @NotNull @Pattern(`.

#### D27. Os defeitos do XSD e dos exemplos impressos

- **Questão:** O texto repete `tConversation` com duas formas, escreve `correlationSubcription`, e o exemplo da Tabela 12.43 cita um Shape que não tem `id`.
- **Opções:**
  - A. Gravar pela forma que concorda com o metamodelo, aceitar a outra na leitura e listar cada defeito num arquivo de teste com a linha do texto. `conversation` entra como nó da colaboração, a primeira forma. O exemplo 12.43 é importado com a referência quebrada no relatório e tem uma cópia corrigida para a ida e volta. Ganha: cada desvio fica escrito e testado. Perde: um exemplo tem duas versões.
  - B. Corrigir os exemplos em silêncio. Ganha: menos arquivos. Perde: esconde que o texto falha.
- **Escolhida:** A (recomendada).
- **Por quê:** A escolha da forma foi deixada para esta parte pelo desenho da parte 17.
- **Fonte:** L7091 `<xsd:element name="conversation" type="tConversation" substitutionGroup="conversationNode"/>`; L7128 `<xsd:element name="conversation" type="tConversation" substitutionGroup="rootElement"/>`; L14340 `<xsd:element ref="correlationSubcription" minOccurs="0" maxOccurs="unbounded"/>`; L19746 `choreographyActivityShape="DI_SubChoreography_SC" isMessageVisible="false"`; L19741 `<bpmndi:BPMNShape bpmnElement="SubChoreography_SC" isExpanded="false">`.

#### D28. O registro das decisões

- **Questão:** A forma XML, a extensão da plataforma e a matriz valem além da entrega, e nenhum ADR trata de XML.
- **Opções:**
  - A. Um ADR novo na 20.2 (o intercâmbio: contêiner, extensão, desenho e o que se guarda) e outro na 20.22 (o WS-BPEL), e uma nota no ADR 0016 quando a frase da notação mudar. Ganha: quem mexer no gravador acha o porquê. Perde: dois documentos.
  - B. Só o relatório de decisões. Perde: ele registra a entrega, e não a regra que fica.
- **Escolhida:** A (recomendada).
- **Por quê:** O número é o próximo livre na hora: o 0059 já foi usado pela 16.2.
- **Fonte:** `ADR/0016-react-flow-no-editor-de-processos.md:18` `Os blocos usam símbolos **inspirados na notação BPMN**`; `R162:32` `0059`.

#### D29. O que fica registrado da importação e da exportação

- **Questão:** O `process` não escreve nenhuma linha própria hoje, e o conteúdo do arquivo é da empresa que o enviou.
- **Opções:**
  - A. Uma linha por operação no adaptador, com o resultado em contagens: `process_exported`, `process_imported` (`INFO`) e `process_import_refused` (`WARN`, com o código). Nunca nome de elemento, texto nem conteúdo. A medida de volume e tempo é a da rota, que já existe, e as contagens saem da linha pelo Loki. Ganha: quem investiga vê o que entrou e o que ficou de fora. Perde: nada por elemento no log; isso está no relatório da tela.
  - B. Medida própria em EMF, como no `run`. Ganha: gráfico direto. Perde: o `process` não tem o `MetricLines`, e a rota já mede a duração.
- **Escolhida:** A (recomendada).
- **Por quê:** O núcleo devolve o relatório como valor, e o adaptador escreve a linha, como o guia manda.
- **Fonte:** `GUIA/observabilidade-de-recurso-novo.md:204` `O resultado como valor (um veredito, uma contagem, um relatório)`; `GUIA/observabilidade-de-recurso-novo.md:200` `Nenhum núcleo tem logger`.

#### D30. Os pacotes de entrega

- **Questão:** As fatias não ganham issue, e cada PR leva pelo menos cinco.
- **Opções:**
  - A. Seis pacotes, cada um com cinco fatias ou mais: a base; o arquivo inteiro; dois de elementos; o WS-BPEL; e o fecho. A matriz é a primeira, porque não toca arquivo de ninguém. Ganha: cada PR entrega algo que se usa. Perde: o pacote de elementos espera a fatia mais lenta dele.
  - B. Um pacote por parte de origem. Perde: vários teriam uma fatia só.
- **Escolhida:** A (recomendada).
- **Por quê:** É a definição do mantenedor para esta entrega, que vale até ela terminar.
- **Fonte:** `GH:25` `Cada PR fecha pelo menos cinco issues, porque a esteira é cara.`; `GH:24` `Não se cria issue`.

### 3.3 Onde cada ponto e cada pergunta é respondida

| Ponto da lista                       | Resposta                                                               |
| ------------------------------------ | ---------------------------------------------------------------------- |
| 01:01-504, a seção citada            | D20: é a 12.1. Nada a decidir além da forma de guardar o desenho (D10) |
| 01:01-505, a seção citada            | D20: é a 13.2.2                                                        |
| 01:01-511, o alcance do mapeamento   | D07                                                                    |
| 01:01-512, a nota do capítulo 13     | D04: vale a 2.3 e a Tabela 2.5, com a execução completa                |
| 01:01-535, conversa e correlação     | D20: entram na conta                                                   |
| 02:02-071, `textplain`               | D17                                                                    |
| 02:02-131, o tipo da propriedade     | D18                                                                    |
| 02:02-134, o `process` da assinatura | D18                                                                    |
| 03:03-016, o tipo de retorno         | D19                                                                    |

| Ponto não registrado                | Resposta             |
| ----------------------------------- | -------------------- |
| P20-A, capítulos sem lista          | D01 e Anexo B        |
| P20-B, direções                     | D02                  |
| P20-C, declaração                   | D03                  |
| P20-D, WS-BPEL                      | D04 e D07            |
| P20-E, o Definitions                | D08                  |
| P20-F, o que não se entende         | D09                  |
| P20-G, os dois desenhos             | D10                  |
| P20-H, blocos sem elemento          | D11                  |
| P20-I, ids e namespace              | D12                  |
| P20-J, um arquivo ou vários         | D13                  |
| P20-K, versão do WSDL               | D14                  |
| P20-L, esquema oficial e biblioteca | D05 e D22            |
| P20-M, XMI e XSLT                   | D06                  |
| P20-N, prova                        | D16                  |
| P20-O, ordem                        | D15, D30 e seção 5.1 |

Nenhuma das 122 perguntas do levantamento é desta parte. Oito a tocam:

| Pergunta                                                      | Resposta aqui                                                                                                              |
| ------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| Publicar uma Collaboration publica os processos dela?         | não: a importação cria rascunhos, e cada um é publicado à parte (D26 e parte 16)                                           |
| A Association de compensação é a única ligação com o handler? | a parte 19 disse que sim; a 20.11 a leva no arquivo                                                                        |
| `calledElement` sem versão é qual versão?                     | aberta na parte 12. A exportação grava a versão na extensão; sem ela, a importação liga à última publicada e avisa (20.18) |
| O que `renderings` determina na GlobalUserTask?               | aberta na parte 12. O arquivo os guarda (20.15)                                                                            |
| Decisão de pessoa pode ser um gateway exclusivo?              | aberta na parte 7. No arquivo é o gateway, com a marca na extensão (4.2)                                                   |
| Condição avaliada por pessoa?                                 | aberta na parte 7. No arquivo é `expression`, e não `formalExpression`                                                     |
| Condição não formal?                                          | a 14.13 a trata; a 20.14 a grava                                                                                           |
| Linguagem padrão sem declaração?                              | D14 da parte 14: XPath na importação, e a exportação declara sempre (20.14)                                                |

## 4. Desenho

### 4.1 Documento e grafo

O grafo não ganha membro. O documento ganha um, na raiz, e usa outro que as partes 16 e 18 já desenharam:

```json
{
  "version": 2,
  "lanes": [],
  "graph": { "nodes": [], "edges": [] },
  "declarations": {},
  "diagram": {
    "shapes": {
      "task-1": {
        "width": 180,
        "height": 64,
        "label": { "x": 0, "y": 0, "width": 0, "height": 0 }
      }
    },
    "edges": {
      "flow-1": { "points": [{ "x": 0, "y": 0 }, { "x": 40, "y": 0 }] }
    },
    "planes": [{ "id": "plane-1", "name": "Visão geral", "level": null }]
  },
  "interchange": {
    "source": {
      "name": "Pedido",
      "targetNamespace": "http://exemplo",
      "exporter": "Ferramenta",
      "exporterVersion": "1.0"
    },
    "namespaces": { "ext": "http://exemplo/ext" },
    "extensions": [{ "definition": "ext:regra", "mustUnderstand": false }],
    "foreign": {
      "task-1": {
        "attributes": { "ext:cor": "azul" },
        "elements": ["<ext:nota>...</ext:nota>"]
      }
    },
    "relationships": [],
    "imports": [],
    "unresolved": [
      { "element": "task-1", "attribute": "operationRef", "name": "ns:op" }
    ]
  }
}
```

- `interchange` é opcional e nasce só da importação. O serviço o guarda sem o interpretar, porque a leitura da raiz não é estrita e a gravação parte do documento original (`PD/GraphDocument.java:15` `NOTE: o modelo não guarda apresentação`). O painel o carrega e o devolve.
- Os dois membros ficam fora do hash. Mudar só o desenho ou só uma extensão guardada não muda o hash; quem publica essa revisão ganha uma versão com o mesmo hash, como já acontece hoje com a posição dos blocos: o resumo é o mesmo (`PC/domain/model/GraphHash.java:15` `mesmo resumo, mesmo com o desenho arrumado de outro jeito.`), e a recusa de publicar sem alteração é por revisão (`PC/domain/model/ProcessDefinition.java:142` `.map(version -> version.sourceRevision() == draft.number())`). A versão publicada aponta para a revisão do rascunho, com o documento inteiro (`PC/application/service/PublishVersion.java:160` `return versions.publish(read, published, read.draftRevision().id(),`), e por isso leva os dois.
- `foreign` é por id. Apagar o elemento apaga a entrada; duplicar e colar a copiam com o id novo (20.6). Quando a 19.5 der a cada elemento as extensões dele, o que couber passa para lá, e `foreign` fica com o que é só XML.
- `imports` cita os XSD e WSDL que vieram; o conteúdo de um item usado fica em `declarations.imports`, da D12 da parte 14.
- O documento antigo não muda: os dois membros ausentes são o caso de hoje.

**O que o Definitions vira.** `name`, `exporter` e `targetNamespace` de origem ficam em `interchange.source`; os elementos raiz são `declarations`; os atributos do Process são o membro `process`, da D27 da parte 9; e os diagramas são `diagram`. Para os outros desenhos: a D08 da parte 1 fica como está; a D27 da parte 9 também; a 16.6 usa o mesmo gravador para a colaboração do espaço, que não tem `declarations` de processo.

### 4.2 Catálogo de nós e a tabela de correspondência

Nenhum tipo novo e nenhum campo novo no catálogo. A tabela mora na lib (`PB/ElementCatalog.java`, novo) e é uma só para gravar e ler:

| Tipo da plataforma                   | Elemento no arquivo                                                                                                    | O que vai em `extensionElements`                                                        |
| ------------------------------------ | ---------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `start`                              | `startEvent`, com `timerEventDefinition` quando é agendado                                                             | o agendamento e o texto da mensagem esperada, até as fatias da parte 3                  |
| `task`                               | `userTask`, sem papel                                                                                                  | a marca de Etapa, para voltar como Etapa                                                |
| `human-task`                         | `userTask`; a saída "Prazo expirado", quando ligada, vira um `boundaryEvent` de tempo que interrompe                   | os campos, o que fazer no vencimento e a instrução                                      |
| `approval`                           | `userTask` e um `exclusiveGateway` com os caminhos "Aprovado" e "Rejeitado"; o prazo, como na linha de cima            | a marca que junta os dois na volta                                                      |
| `automated-task`                     | `serviceTask`                                                                                                          | a atividade do catálogo, o mapeamento das entradas e a conexão pelo nome                |
| `send-message`                       | `sendTask`                                                                                                             | a atividade, o canal, o destinatário, o conteúdo e a conexão pelo nome                  |
| `wait-event`                         | `intermediateCatchEvent`; com a saída de prazo ligada, `eventBasedGateway` com duas capturas, a do evento e a de tempo | o texto do evento esperado, até ele ter definição, e a marca que junta os três na volta |
| `throw-event`                        | `intermediateThrowEvent`                                                                                               | nada                                                                                    |
| `timer`                              | `intermediateCatchEvent` com `timerEventDefinition` (`timeDuration` ou `timeDate`, em ISO 8601)                        | nada; o valor calculado espera a I4                                                     |
| `decision`                           | `exclusiveGateway` divergente                                                                                          | a marca de decisão por pessoa                                                           |
| `merge`                              | `exclusiveGateway` convergente                                                                                         | nada                                                                                    |
| `inclusive-split` e `inclusive-join` | `inclusiveGateway`                                                                                                     | o par da junção e a marca de decisão por pessoa                                         |
| `parallel-split` e `parallel-join`   | `parallelGateway`                                                                                                      | o par da junção                                                                         |
| `loop`                               | `exclusiveGateway` com duas saídas: a volta é a ligação já desenhada                                                   | o máximo de passagens e qual saída é a do limite                                        |
| `for-each`                           | `userTask` com `multiInstanceLoopCharacteristics`                                                                      | a origem da lista, o teto de itens abertos e os campos                                  |
| `exception`                          | `boundaryEvent`, com `attachedToRef` na atividade, a definição do gatilho e `cancelActivity`                           | o gatilho acionado por pessoa                                                           |
| `subprocess`                         | `subProcess`, ou `callActivity` quando chama uma versão                                                                | a versão chamada                                                                        |
| `end`                                | `endEvent` com as definições dele                                                                                      | o desfecho                                                                              |
| `annotation`                         | `textAnnotation`                                                                                                       | nada                                                                                    |

- Em todos os tipos que os têm, vão também na extensão a chave da etapa, o marco do quadro e a compensação em texto.
- **Por que alguns blocos viram mais de um elemento.** São três: a tarefa com a saída de prazo ligada, a Aprovação e o Aguardar evento com prazo. A saída a mais precisa ter, no arquivo, a semântica que a norma dá a ela: duas ligações saindo de um evento seriam dois caminhos ao mesmo tempo, e não uma escolha.
  - **Na ida (20.2).** O elemento principal leva o id do bloco, pela regra da D12; cada elemento criado leva esse id com um sufixo fixo do papel (`-expired`, `-verdict`, `-received`), e por isso o mesmo processo exporta sempre os mesmos ids. Todos levam na extensão a marca com o id do bloco e o papel.
  - **No desenho (20.3).** Os elementos criados ficam dentro dos limites do bloco de origem, e o evento de borda, na borda dele, no ponto da saída de prazo. Assim nenhum cai sobre outro bloco, e as ligações continuam a sair do mesmo ponto.
  - **Na volta (20.4 e 20.5).** O leitor junta o grupo só quando todas as partes da marca estão no arquivo e as ligações entre elas são as que o gravador escreveu; o bloco ocupa a união dos limites. Se faltar uma parte, ou se alguém mudou o miolo em outra ferramenta, os elementos entram separados, com linha no relatório.
- **A saída de prazo interrompe.** Vencido o prazo, a ficha segue só pela saída "Prazo expirado" e a tarefa sai (`RW/adapters/in/engine/InterpreterWorkflow.java:104` `e a tarefa sai como vencida`). O evento de borda é, por isso, o que interrompe. A política de abrir incidente ou reatribuir não tem saída: vai só na extensão.
- **A Exceção já é um evento de borda.** `parentId` é o `attachedToRef`, e `interrupting`, o `cancelActivity` (`P13/02-eventos-de-borda.md:424` ``continua sendo o `attachedToRef`, e `interrupting` o `cancelActivity```). No rascunho, a Exceção solta não tem forma na norma, que exige a atividade: fica fora do arquivo, com linha no resumo. Em versão publicada ela não existe, porque a validação a recusa (`PC/domain/model/NodeRules.java:148` `"detached-exception"`).
- **O Temporizador.** A duração é uma quantidade em minutos, horas, dias ou semanas (`PG/Duration.java:20` `public static final List<String> UNITS = List.of("minutes", "hours",`), e a data sem deslocamento é lida em UTC (`PG/CalendarText.java:88` `o instante exato; sem ele, a data e o horário lidos em UTC.`). O gravador as escreve em ISO 8601, e o leitor desfaz. Duração importada que não cabe numa unidade só fica guardada, com aviso. O 11:11-083, que é o valor calculado, espera a I4 e fecha na 20.16.
- **O que veio dos outros desenhos.** A Etapa é tarefa de usuário sem responsável (`P13/08-tarefas.md:152` `passa a ser mostrada como adaptação de Tarefa de usuário sem responsável`); o prazo do Aguardar evento continua como extensão (`P13/04-eventos-intermediarios.md:142` `A. Manter como extensão da plataforma`), e o gateway por eventos é a forma que a norma tem para ele (L13717 `Event-Based Gateways are configured by having outgoing Sequence Flows target an Intermediate Event`); o Laço declara o ciclo por ligação e o Para cada continua válido (`P13/10-lacos-e-multi-instancia.md:374` `O Laço fica como está: é o que declara o ciclo por ligação.`).
- O segredo de uma conexão nunca vai no arquivo: vai o nome dela. Na importação, a conexão que não existe no espaço fica por escolher, e a validação que já existe a cobra.
- O elemento da BPMN que ainda não tem tipo na plataforma entra guardado em `interchange.foreign` e vira uma linha do relatório ("não entrou no fluxo"). As ligações dele são guardadas como não resolvidas. Nada vira Etapa sem dizer.
- A guarda exaustiva percorre `NodeKind` e os membros de `Declarations`: cada um tem linha na tabela ou está na lista de pendentes, com a fatia que o resolve.

### 4.3 Validação e publicação

| Código                        | Onde                                                                                     | Fatia |
| ----------------------------- | ---------------------------------------------------------------------------------------- | ----- |
| `bpmn_not_xml`                | importação: o texto não é XML                                                            | 20.4  |
| `bpmn_unsafe_xml`             | importação: DTD ou entidade                                                              | 20.4  |
| `bpmn_too_large`              | importação: elementos, profundidade, texto ou processos acima do teto                    | 20.4  |
| `bpmn_not_definitions`        | importação: a raiz não é `definitions` do namespace da BPMN                              | 20.4  |
| `bpmn_nothing_to_import`      | importação: nenhum processo nem colaboração                                              | 20.4  |
| `bpmn_extension_required`     | importação: `mustUnderstand` que a plataforma não conhece                                | 20.6  |
| `bpmn_duplicate_namespace_id` | importação: o mesmo id no mesmo namespace em dois arquivos                               | 20.8  |
| `bpmn_import_cycle`           | importação: arquivos que se importam em círculo com definições que dependem uma da outra | 20.8  |
| `bpel_unsound`                | exportação em WS-BPEL: impasse ou falta de sincronização                                 | 20.22 |
| `bpel_no_mapping`             | exportação em WS-BPEL: elemento sem forma no capítulo 14                                 | 20.22 |

- Os códigos têm a forma dos que o `process` já devolve (`PC/ProcessError.java:26` `INVALID_GRAPH("invalid_graph"),`) e entram no mesmo `ProcessError.Code`. Respondem 422, como o grafo inválido (`PA/in/rest/ErrorMapper.java:64` `case INVALID_GRAPH, INVALID_DESTINATION -> UNPROCESSABLE;`), com mensagem em português e, quando houver, arquivo e linha. A mensagem não repete o conteúdo.
- O corpo fora do contrato (sem `files`, nome vazio) continua 400 `invalid_input`, e a chave repetida com outro arquivo, 409 `idempotency_key_reused`.
- O que entra passa pela validação do editor de sempre. A publicação não ganha regra: o rascunho importado publica quando ficar válido.
- A referência não resolvida (`interchange.unresolved`) reprova a publicação só quando o campo correspondente da plataforma ficou vazio e é obrigatório. Isso já é regra da validação de hoje.

### 4.4 Interpretador puro

Não muda. A 20.30 acrescenta à suíte casos que partem de um arquivo BPMN, lido pela lib, e rodam no mesmo interpretador.

### 4.5 Worker e entrega

Nada muda. Importar e exportar são pedidos síncronos, sem fila. Uma versão publicada a partir de um arquivo é igual a qualquer outra.

### 4.6 Serviços, dono de cada dado e rotas

| Dado                        | Dono           | Onde                                               |
| --------------------------- | -------------- | -------------------------------------------------- |
| `interchange` e `diagram`   | `process`      | no documento, no objeto da revisão no S3           |
| a tabela de correspondência | `process-bpmn` | código, com a guarda                               |
| a matriz de conformidade    | `contracts`    | arquivo gerado, versionado                         |
| o arquivo enviado           | ninguém        | não é guardado: o que importa vai para o documento |

| Rota                                                                             | Permissão          | Resposta                                     | Fatia |
| -------------------------------------------------------------------------------- | ------------------ | -------------------------------------------- | ----- |
| `GET /v1/workspaces/{workspaceId}/processes/{processId}/bpmn`                    | `processes:read`   | `{ files, report }` do rascunho              | 20.2  |
| `GET /v1/workspaces/{workspaceId}/processes/{processId}/versions/{version}/bpmn` | `processes:read`   | `{ files, report }` da versão                | 20.2  |
| `POST /v1/workspaces/{workspaceId}/process-imports`                              | `processes:create` | 201 com os processos criados e o relatório   | 20.4  |
| `GET /v1/workspaces/{workspaceId}/collaborations/{collaborationId}/bpmn`         | `processes:read`   | `{ files, report }` da colaboração do espaço | 20.19 |
| `GET /v1/workspaces/{workspaceId}/processes/{processId}/versions/{version}/bpel` | `processes:read`   | `{ files, report }`, ou 422                  | 20.22 |

- Toda rota entra na lista fechada do BFF (`BFF/process_routes.go:9` `var processRoutePatterns = []string{`) e é chamada pelo painel em `/panel-api`. O navegador não fala com o `process`.
- O `POST` exige `Idempotency-Key`, como a cópia de hoje (`PA/in/rest/ProcessesResource.java:245` `@RestHeader(IDEMPOTENCY_KEY) @NotNull @Pattern(`). Repetir o envio devolve os mesmos processos e o mesmo relatório, sem rascunho a mais:
  - o resumo do pedido passa a incluir o corpo, porque o de hoje é só do método e do caminho (`PA/in/rest/RequestHash.java:10` `Os comandos com chave não têm corpo, e o caminho já traz o processo`); a mesma chave com outro arquivo recebe `idempotency_key_reused`;
  - o recibo guarda os ids e os nomes dos processos criados, e não o relatório. O relatório sai de novo da leitura do arquivo, que veio no envio repetido e é o mesmo, pelo resumo; a linha do nome trocado sai dos nomes do recibo;
  - o recibo vale 24 horas, como os de hoje (`PA/out/persistence/ReceiptItems.java:22` `static final Duration LIFETIME = Duration.ofHours(24);`).
- **Tudo ou nada.** Os documentos vão ao S3 primeiro e, depois, uma transação só grava os processos e o recibo, como a cópia faz com um (`PC/application/service/DuplicateProcess.java:103` `.chain(() -> definitions.duplicate(created, context));`). Se um documento falhar, nenhum processo aparece; o objeto que sobra no S3 não é citado por ninguém, como já acontece quando a cópia falha nesse ponto.
- **O teto de processos por envio é 30.** Cada processo grava três itens (`PA/out/persistence/DynamoDefinitions.java:202` `private List<TransactWriteItem> creation(ProcessSummary stored) {`), e a transação do DynamoDB aceita até 100 ações (docs.aws.amazon.com/amazondynamodb/latest/developerguide/transaction-apis.html, lido em 25/12/2026). Sobram ações para o recibo e para a colaboração do espaço, na 20.19.
- O nome vem do arquivo. O que já existe no espaço recebe o sufixo da cópia (`PC/domain/model/ProcessNames.java:59` `String candidate = name + " (cópia)";`), com linha no relatório.
- A autorização é conferida no servidor, no caso de uso (`PC/application/service/CreateProcess.java:57` `granted.require(ProcessPermission.CREATE)`).

### 4.7 Contratos e infraestrutura, e o que o XML pede das partes sem desenho

- `openapi.yaml` do `process`: cinco rotas e os códigos da 4.3. Os esquemas novos são `ProcessFiles`, `ExchangeReport` e `ImportProcessesRequest`. O do documento não muda com `interchange` e `diagram`, porque é aberto (`apps/backend/process/openapi/openapi.yaml:732` `additionalProperties: true`).
- `packages/contracts/conformance`: a matriz, os casos de traçado e os casos de notação.
- `serverless.yml` do `process`: as rotas. Nenhum parâmetro SSM, tabela, fila, bucket ou permissão de IAM nova: o documento usa o S3 e o DynamoDB que já existem. Memória e tempo da Lambda ficam como estão até a medição da 20.4.
- A leitura segura recusa DTD, não resolve entidade, não busca `schemaLocation`, `import` nem folha de estilo, e não segue endereço. Nada no caminho abre conexão de rede.
- O que está em `interchange` também é entrada de fora: a rota de salvar aceita o documento inteiro. Por isso o gravador lê cada trecho guardado com a mesma leitura segura antes de o escrever no arquivo, e o que não abre fica fora, com linha no resumo.

| Parte sem desenho | Elemento                | O que o arquivo pede dele                                                                                                                                                                                                                                                                                                                                                                                                                      |
| ----------------- | ----------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 7                 | gateways                | `gatewayDirection` (L13898 `<xsd:attribute name="gatewayDirection" type="tGatewayDirection" default="Unspecified"/>`); `default` no exclusivo, no inclusivo e no complexo; `activationCondition` (L13852 `<xsd:element name="activationCondition" type="tExpression" minOccurs="0" maxOccurs="1"/>`); `instantiate` e `eventGatewayType` (L13867 `<xsd:attribute name="eventGatewayType" type="tEventBasedGatewayType" default="Exclusive"/>`) |
| 11                | subprocessos            | `triggeredByEvent` (L9657 `<xsd:attribute name="triggeredByEvent" type="xsd:boolean" default="false"/>`); no ad hoc, `ordering` (L9382 `<xsd:attribute name="ordering" type="tAdHocOrdering" default="Parallel"/>`), `cancelRemainingInstances` (L9381 `<xsd:attribute name="cancelRemainingInstances" type="xsd:boolean" default="true"/>`) e a condição de conclusão                                                                         |
| 12                | chamada e globais       | `calledElement` por QName (L9434 `<xsd:attribute name="calledElement" type="xsd:QName" use="optional"/>`); `ioBinding` (L9420 `<xsd:element ref="ioBinding" minOccurs="0" maxOccurs="unbounded"/>`) e as interfaces do chamável; cada tarefa global como elemento raiz (L14373 `<xsd:complexType name="tGlobalTask">`)                                                                                                                         |
| 13                | compensação e transação | `isForCompensation` (L9359 `<xsd:attribute name="isForCompensation" type="xsd:boolean" default="false"/>`); `waitForCompletion` (L13122 `<xsd:attribute name="waitForCompletion" type="xsd:boolean"/>`) e a atividade citada; `method` da transação (L9682 `<xsd:attribute name="method" type="tTransactionMethod" default="Compensate"/>`); a definição de cancelamento                                                                       |

O desenho de cada um é da parte dona. A tabela só lista os atributos que ela precisa guardar para o arquivo voltar igual.

### 4.8 Semântica e versões publicadas

- Nenhum número novo de semântica (ADR 0043): a parte não muda como uma versão executa.
- A versão publicada antes desta parte exporta como as outras: a tabela da 4.2 cobre todos os tipos de hoje. O número da semântica vai na extensão, e o rascunho importado nasce sem ele, porque quem o grava é a publicação.
- O hash não muda para nenhum documento existente, com teste sobre o documento de referência.
- **Como voltar atrás.** Tudo é aditivo: sem as rotas e os itens de menu, o que existe continua igual. O rascunho importado é um processo comum, com um membro a mais que o serviço anterior guarda sem ler. Só não volta sozinho o `interchange` de um rascunho salvo por um painel anterior à 20.4 (risco 3).

### 4.9 ADRs

- **Novo, na 20.2**: o intercâmbio em BPMN. Contêiner só no arquivo, `interchange`, o desenho em `diagram`, a extensão da plataforma, o que se recusa e o que se guarda, e o JSON com os arquivos.
- **Novo, na 20.22**: a geração do WS-BPEL, sem motor, e a lista do que não tem mapeamento.
- **Alterado**: o [ADR 0016](docs/adr/0016-react-flow-no-editor-de-processos.md), sobre a frase da notação (20.1 e 20.27); e o gatilho de revisão do ADR 0057 sobre o intercâmbio com XML (`ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:107` `para o intercâmbio com XML.`), que a 20.14 cumpre junto com a parte 14.
- O número é o próximo livre na hora do PR.

### 4.10 Telas

| Tela                    | Rota e menu                                                     | Permissão          | Carregando                                       | Vazio                                           | Erro                                                                      |
| ----------------------- | --------------------------------------------------------------- | ------------------ | ------------------------------------------------ | ----------------------------------------------- | ------------------------------------------------------------------------- |
| Exportar                | ação na barra do editor e na lista de versões; sem item de menu | `processes:read`   | o botão espera, com o texto "Preparando arquivo" | processo sem blocos: ação desabilitada          | aviso com o texto do `code`; no WS-BPEL, a lista de blocos sem mapeamento |
| Importar BPMN           | `/processos/importar`, grupo Processos                          | `processes:create` | envio com progresso indeterminado                | sem arquivo: a explicação e os formatos aceitos | a recusa com o motivo e o arquivo; o formulário mantém a escolha          |
| Relatório da importação | a mesma página, depois do envio                                 | `processes:create` | não se aplica                                    | sem avisos: "Tudo entrou no fluxo"              | não se aplica                                                             |
| Conformidade BPMN       | `/processos/conformidade`, grupo Processos                      | `processes:read`   | não chama serviço                                | filtro sem resultado                            | não se aplica                                                             |

- O relatório tem três grupos: entrou no fluxo, ficou guardado e não entrou, com o elemento, o arquivo e o motivo. Cada processo criado tem o link que abre o rascunho.
- Quem não tem a permissão não vê o item de menu, e a rota mostra a tela de sem acesso, como as outras (`apps/frontend/backoffice/src/layout/default-layout.tsx:48` `Leva para a página sem acesso quem não tem workspace, em qualquer rota do painel`).
- Texto vindo do arquivo é mostrado sempre como texto. A documentação com marcação não é interpretada.

### 4.11 Observabilidade por camada

| Camada                               | O que a base registra sozinha                                                                                                                                                                                                                               | O que a parte escreve                                                                                                          |
| ------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| BFF                                  | `request_completed` com rota, status e duração (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`); a indisponibilidade do `process` (`BFF/process_routes.go:55` `"process_relay_failed",`)   | as cinco rotas na lista                                                                                                        |
| `process`, rota                      | a linha do pedido, o `requestId`, o span e as medidas por rota; o erro inesperado uma vez (`packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java:45` `LOG.errorf(failure, "request_failed requestId=%s", requestId);`) | `process_exported`, `process_imported`, `process_import_refused`, `process_bpel_exported` e `process_bpel_refused`             |
| Núcleo                               | o trace                                                                                                                                                                                                                                                     | o relatório como valor; nenhum logger (`GUIA/observabilidade-de-recurso-novo.md:200` `Nenhum núcleo tem logger`)               |
| Libs `process-bpmn` e `process-bpel` | nada                                                                                                                                                                                                                                                        | nada: devolvem o relatório. O tratador de erro do analisador é próprio, para nada sair no `System.err`                         |
| Painel                               | o pedido, a partir do BFF                                                                                                                                                                                                                                   | o texto de cada `code` (`SH/api/process-errors.ts:23` `export const PROCESS_ERROR_MESSAGES`), o relatório e o motivo da recusa |
| Dashboards                           | volume, erro e p95 por rota                                                                                                                                                                                                                                 | nada: as contagens das linhas se leem no dashboard **Logs**, pelo Loki, sem alarme                                             |

- **Nada em silêncio.** O que a importação recusa tem código; o que guarda ou ignora tem linha no relatório; o envio repetido devolve o mesmo resultado pela `Idempotency-Key`.
- **Fora do log**: conteúdo do arquivo, nome de elemento, nome de pessoa, endereço de serviço e nome da conexão. Só contagens, códigos e ids da plataforma.
- **Lacunas da base que tocam a parte**: o `code` da recusa não está em log nem em medida (item 12 do guia), que as linhas `*_refused` cobrem só para estas rotas; e o navegador não registra nada (item 16). As duas ficam na issue única das lacunas, fora das fatias.

## 5. Fatias

São 31, com 306 pontos, todas dentro da #175 e sem issue própria. Isso vale nesta entrega, pelo plano dela (`GH:24` `Não se cria issue`).

### 5.1 Dependência do plano: o que precisa de outra parte e o que pode começar antes

O plano diz "1 a 19". A conta por requisito e por fatia mostra três casos:

- **Não esperam ninguém: 9 fatias, 89 pontos** (20.1, 20.2, 20.3, 20.4, 20.5, 20.6, 20.7, 20.8 e 20.9), com 20 requisitos da lista e 57 novos. Só a validação pelo esquema oficial, na 20.9, espera o pacote que o mantenedor precisa baixar (D05).
- **Esperam elementos de outras partes: 17 fatias, 181 pontos**, com 20 requisitos da lista e 65 novos. Da 20.10 à 20.21, cada uma espera só a fatia que cria o elemento. Da 20.22 à 20.26, esperam as respostas à D01 e à D04 e as famílias que elas traduzem.
- **Esperam o fecho das outras partes: 5 fatias, 36 pontos**, com 42 requisitos da lista e 16 novos: da 20.27 à 20.31, porque os requisitos delas são a soma dos outros. Aqui o "1 a 19" vale.

A segunda coluna conta os requisitos da lista que a conferência ligou à parte. A terceira soma as fatias daqui que usam algo dela, inclusive o que já está feito; uma fatia aparece em mais de uma linha.

| Parte                            | Requisitos da lista que usam um elemento dela | Pontos das fatias que usam algo dela | Quais fatias, e o que esperam                                                                                                                                                                                                                                                                                                                                                       |
| -------------------------------- | --------------------------------------------: | -----------------------------------: | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1, Mensagens, sinais e erros     |                                             7 |                                   86 | 20.7 (a F1 e a F2, já na `main`); 20.12 (a F4, a F7 e a F8); 20.13 (a F5, a F6 e a F9); 20.16 (a F3 e a F4); 20.20 (as chaves da F5 e da F9, pela 20.13); 20.22 (pelas 20.12 e 20.13); 20.23 (pela 20.13); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela) |
| 2, Eventos de borda              |                                             3 |                                   52 | 20.16 (da B1 à B7); 20.24 (da B1 à B5, a B8 e a B9); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                       |
| 3, Eventos de início             |                                             2 |                                   52 | 20.16 (da F1 à F10); 20.24 (a F4 e a F10); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                                 |
| 4, Eventos intermediários        |                                             1 |                                   52 | 20.16 (da I1 à I7); 20.24 (a I2 e a I4); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                                   |
| 5, Eventos de fim                |                                             1 |                                   52 | 20.16 (da T1 à T7); 20.24 (a T1, a T2, a T3 e a T7); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                       |
| 6, Fluxos de sequência           |                                             6 |                                   62 | 20.3 (a 6.2, já feita); 20.5 (a 6.2, já feita); 20.10 (a 6.4, a 6.5 e a 6.9); 20.25 (a 6.5); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                               |
| 7, Gateways                      |                                             3 |                                   49 | 20.17 (os gateways por eventos, inclusivo, paralelo e complexo); 20.25 (os gateways inclusivo, paralelo e por eventos); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                    |
| 8, Tarefas                       |                                             3 |                                   44 | 20.12 (a 8.6, a 8.7 e a 8.8); 20.23 (a 8.3, a 8.7 e a 8.8); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                |
| 9, Recursos e interação humana   |                                             2 |                                   39 | 20.15 (a 9.3, a 9.4, a 9.6 e a 9.8); 20.18 (os papéis da tarefa global, pela 20.15); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                       |
| 10, Laços e multi-instância      |                                             1 |                                   57 | 20.17 (da 10.1 à 10.8); 20.24 (da 10.3 à 10.7); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                            |
| 11, Subprocessos                 |                                             3 |                                   57 | 20.17 (subprocesso de evento, ad hoc e recolhido); 20.24 (o subprocesso de evento); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                        |
| 12, Chamada e globais            |                                             2 |                                   31 | 20.18 (o elemento chamável e as tarefas globais); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                          |
| 13, Compensação e transação      |                                             2 |                                   52 | 20.17 (compensação e transação); 20.24 (a compensação); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                                                                     |
| 14, Dados                        |                                             8 |                                   83 | 20.10 (a 14.13); 20.13 (a 14.2); 20.14 (da 14.1 à 14.10, a 14.13 e a 14.14); 20.15 (a 14.13, pela 20.14); 20.17 (a 14.3 à 14.7, pela 20.14); 20.22 (pela 20.14); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                           |
| 15, Processo, raias e instâncias |                                             5 |                                   44 | 20.15 (a F11); 20.17 (da F3 à F9); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                                         |
| 16, Colaboração                  |                                             8 |                                   65 | 20.13 (a 16.2, já feita); 20.19 (a 16.2, já feita, a 16.3, a 16.6, a 16.7 e da 16.9 à 16.12); 20.22 (a 16.2, já feita); 20.27 (a 16.3, pela 20.19); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                        |
| 17, Conversações                 |                                             4 |                                   47 | 20.13 (a 17.6); 20.20 (da 17.1 à 17.6 e a 17.9); 20.27 (a 17.2, pela 20.20); 20.29 (todos os requisitos de modelagem dela); 20.30 (os requisitos de execução dela); 20.31 (todos os requisitos dela)                                                                                                                                                                                |
| 18, Coreografia                  |                                             3 |                                   31 | 20.21 (da 18.1 à 18.7, a 18.9, a 18.14 e a 18.16); 20.27 (a 18.2, pela 20.21); 20.31 (todos os requisitos dela)                                                                                                                                                                                                                                                                     |
| 19, Artefatos e notação          |                                            12 |                                   52 | 20.5 (a 19.1, já feita); 20.11 (a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9); 20.27 (a 19.4 e da 19.11 à 19.13); 20.28 (os elementos dela nas Tabelas 2.1 a 2.4); 20.29 (todos os requisitos de modelagem dela); 20.31 (todos os requisitos dela)                                                                                                                                       |

**A linha do plano** (`GH:77` `| 20 | [Conformidade e intercâmbio de diagramas]`) passa a dizer, em "A implementar", 79, pela D21; e em "Depende de": "nada para as nove primeiras fatias; depois, a fatia que cria cada elemento (seção 5.1 do desenho); 1 a 19 só para o fecho". E a estimativa, 306.

**O que as outras partes esperam daqui**

| Parte | Fatia dela  | Requisitos                                             | Fatia desta parte         |
| ----- | ----------- | ------------------------------------------------------ | ------------------------- |
| 1     | F1          | 03:03-122                                              | 20.7; fecha com a F7 dela |
| 1     | F2          | 03:03-123                                              | 20.7                      |
| 1     | F4          | 03:03-131                                              | 20.12                     |
| 1     | F7          | 03:03-152 e 03:03-153                                  | 20.12                     |
| 1     | F8          | 03:03-154                                              | 20.12                     |
| 4     | I4          | 11:11-083                                              | 20.16                     |
| 6     | 6.10        | 03:03-100, 03:03-119, 03:03-120, 03:03-126 e 03:03-134 | 20.10                     |
| 9     | 9.3         | 03:03-132                                              | 20.15                     |
| 12    | sem desenho | 08:08-074                                              | 20.18                     |
| 14    | 14.2        | 03:03-056, 03:03-129 e 03:03-130                       | 20.14                     |
| 14    | 14.3        | 01:01-135                                              | 20.14                     |
| 14    | 14.13       | 03:03-004, 03:03-005, 03:03-012, 03:03-124 e 03:03-127 | 20.14                     |
| 15    | F11         | 03:03-125                                              | 20.15                     |
| 18    | 18.30       | 01:01-533                                              | 20.21                     |

São 25 requisitos em 14 linhas. O que falta para o 03:03-122 e o 03:03-123, em particular: `error` e `escalation` como raiz, com `id`, `name`, código e `structureRef` por QName (L5449 `<xsd:complexType name="tError">`, L5463 `<xsd:complexType name="tEscalation">`); a referência do evento por QName; o nome dado quando o arquivo não o tem; documentação e extensões; e a prova com o mesmo hash. A estrutura da carga vai na extensão da plataforma até a 14.2 dar o XML Schema.

**O que muda se o mantenedor responder outra coisa**

| Decisão | Se a resposta for outra                                                                                                                                                                          |
| ------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| D01     | com a B, saem da 20.22 à 20.26 (68 pontos), e 01:01-008, 01:01-010, 01:01-511 e 01:01-512 ficam sem como fechar; com a C, sai o Anexo B inteiro, e as fatias da base ficam sem critério de prova |
| D02     | só importar: a 20.2 encolhe para a lib e a 20.3 sai; 01:01-537 e 25 requisitos de outras partes ficam abertos                                                                                    |
| D03     | sem a matriz, a 20.1 sai, e da 20.28 à 20.31 a prova passa a ser manual                                                                                                                          |
| D04     | com um motor na esteira, a 20.26 ganha uma dependência de teste e uns 5 pontos; sem BPEL, o mesmo da D01 com a B                                                                                 |
| D05     | sem o pacote, a 20.9 fecha sem o N15-03, e a forma gravada fica conferida só contra o texto                                                                                                      |
| D06     | com o XMI, entra uma fatia a mais, a estimar quando o pacote chegar                                                                                                                              |

### 5.2 Ordem e pacotes de entrega

Cada pacote é um PR. A ordem dentro dele é a das fatias.

| Pacote                      | Fatias        | Pontos | O que se usa no fim                                                        | Espera                                                        |
| --------------------------- | ------------- | -----: | -------------------------------------------------------------------------- | ------------------------------------------------------------- |
| P1. Exportar e importar     | 20.1 a 20.5   |     55 | levar um processo para outra ferramenta e trazê-lo de volta, com o desenho | nada                                                          |
| P2. O arquivo inteiro       | 20.6 a 20.10  |     39 | extensões, definições, vários arquivos e a prova na esteira                | nada até a 20.9; a 20.10 espera a 6.4, a 6.5, a 6.9 e a 14.13 |
| P3. Elementos do processo   | 20.11 a 20.16 |     58 | artefatos, mensagens, correlação, dados, recursos e eventos no arquivo     | as fatias citadas em cada uma                                 |
| P4. Estrutura e colaboração | 20.17 a 20.21 |     50 | o processo inteiro, a chamada e os outros três diagramas                   | partes 7, 10 a 13 e 15 a 18                                   |
| P5. WS-BPEL                 | 20.22 a 20.26 |     68 | o processo publicado em WS-BPEL                                            | D01 e D04; P3; partes 2 a 5, 7, 10, 11 e 13                   |
| P6. Fecho                   | 20.27 a 20.31 |     36 | a declaração de conformidade, tipo por tipo                                | tudo                                                          |

- **Se a 20.10 atrasar o P2**, ela troca de lugar com a 20.11 ou vai para o P3, e o P2 leva a primeira fatia do P3 que estiver livre, para ficar com cinco.
- O plano pede também cinco issues por PR (`GH:25` `Cada PR fecha pelo menos cinco issues, porque a esteira é cara.`), e a #175 só fecha no P6. Cada pacote entra num PR junto das issues abertas que ficarem prontas na mesma hora, ou o mantenedor aceita o pacote de cinco fatias no lugar.
- **Arquivos do primeiro pacote da sessão jarvis.** No P1, a 20.1 e a 20.3 não tocam nenhum; a 20.2 e a 20.4 tocam o `openapi.yaml` do `process`, e a 20.4 e a 20.5, o `model/document.ts`. No P2, a 20.6 e a 20.8 tocam só o `openapi.yaml`, com códigos novos. Depois, a 20.19 e a 20.22 tocam o `openapi.yaml`, a 20.27, o `model/block-notation.ts`, e a 20.29, a pasta `properties/`. As que não tocam nenhum no começo (20.1, 20.3, 20.7 e 20.9) dependem das outras, menos a 20.1. Se o pacote dela ainda estiver aberto, a ordem é 20.1, 20.2, 20.3 e só então 20.4.

### 5.3 As fatias

Em cada uma, "Arquivos por camada" diz o que é novo e em qual fatia nasceu.

### 20.1. A matriz de conformidade, a tela dela e a frase que a plataforma declara

- **Objetivo:** Quem usa ou avalia a plataforma abre "Conformidade BPMN" e vê, por tipo e por sub-classe, quantos requisitos têm prova e quais faltam. A frase exibida ("baseado na BPMN 2.0") sai da matriz, e nenhuma tela declara mais do que ela prova.
- **Depende de:** nada; D03, D20, D21 e D28. O recorte por sub-classe usa as Tabelas 2.1 a 2.5, que já estão nas listas.
- **Estimativa:** 8. Conta: gerador da matriz a partir das listas e dos casos da suíte (3), registro das permissões e das regras informativas com teste (2), página com filtro, menu e estados (2), teste da frase e e2e (1).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** contracts, process-graph (só testes), backoffice, backoffice-e2e.
- **Requisitos da lista (19):** 01:01-002, 01:01-004, 01:01-005, 01:01-045, 01:01-486, 01:01-490, 01:01-491, 01:01-498, 01:01-499, 01:01-500, 01:01-506, 01:01-508, 01:01-509, 01:01-513, 01:01-540, 01:01-689, 01:01-690, 01:01-698, 07:07-198.
- **Requisitos novos (2):** N15-10, N15-11.
- **Ordem dentro da fatia:** Formato e gerador; registro das permissões; frase e teste; página; e2e.
- **Arquivos por camada:**
  - Matriz: `packages/contracts/conformance/bpmn-conformance.json` (novo, gerado) e `packages/contracts/schemas/bpmn-conformance.v1.schema.json` (novo); o gerador em `packages/contracts/src/bpmn-conformance.ts` (novo), que lê a cópia das listas em `packages/contracts/conformance/requirements/` (nova: o código não depende da pasta de planos) e o índice `packages/process-graph/src/test/resources/conformance/requirements.tsv`.
  - Suíte: PGT/conformance/ConformanceCases.java (o registro sem caso) e ConformanceRegistryTest.java (a matriz não pode dar por provado o que a suíte não conhece).
  - Painel: FE/conformidade/page.tsx, conformance-table.tsx e conformance-text.ts (novos), NAV/nav.ts e NAV/routes.ts. Os comentários do código que dizem "inspirada" mudam na 20.27, junto com a notação.
  - E2E: E2E/process-conformance.spec.ts (novo).
  - Documentação: ADR/0016-react-flow-no-editor-de-processos.md (nota sobre a frase), apps/frontend/backoffice/README.md.
- **Observabilidade:** a página lê um arquivo do próprio painel e não chama serviço.
  - Vem sozinho: a entrega da página, na `request_completed` do BFF (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`).
  - Escreve: nada no log. O que a pessoa vê é a própria matriz: o requisito sem prova aparece como falta, com o texto dele.
  - Arquivos: FE/conformidade/conformance-text.ts (novo).
  - Prova: teste que gera a matriz de novo e a compara com a versionada; teste que falha se uma frase do painel disser "conforme" sem o tipo fechado.
  - No fechamento: abrir a página no Floci e conferir as contagens com o comando do gerador.

| Requisito                                             | Prova                                                                                                                                                                                            |
| ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 01:01-002                                             | teste: com um requisito aberto no tipo, a frase é "baseado na BPMN 2.0"; o teste muda um requisito para atendido e confere que a frase só troca com todos fechados; e2e: a página mostra a frase |
| 01:01-004, 01:01-005, 01:01-508, 01:01-509, 01:01-513 | teste: cada tipo é avaliado sozinho, e um tipo aberto não impede o outro; a matriz diz que a plataforma não usa a dispensa, porque tem modelagem, execução e coreografia                         |
| 01:01-490, 01:01-498, 01:01-500, 01:01-506            | teste do registro: cada permissão tem a marca "não usada" e aponta para o requisito que a plataforma implementa no lugar                                                                         |
| 01:01-045, 01:01-486, 01:01-491, 01:01-499, 01:01-540 | teste do gerador: convenção de leitura entra como informativa, com o que ela muda na conta, e nunca como falta nem como prova                                                                    |
| 01:01-698                                             | teste do registro: a escolha da plataforma para combinar processo, colaboração e coreografia está escrita, com o caminho das regras que a aplicam                                                |
| 01:01-689, 01:01-690, 07:07-198                       | já têm código e teste; o teste da matriz confere que o caso apontado existe na suíte ou nos testes                                                                                               |
| N15-10, N15-11                                        | registro na matriz: a troca é em XML (D06), e a conversão para XMI é a da OMG; se o mantenedor pedir XMI, entra uma fatia a mais no pacote P2                                                    |

### 20.2. Exportar o processo em BPMN: a lib, o Definitions e os tipos de hoje

- **Objetivo:** Quem abre um processo escolhe "Exportar", vê o que vai para o arquivo como elemento da norma e o que vai como extensão, e baixa o `.bpmn` do rascunho ou de uma versão publicada.
- **Depende de:** nada; D02, D08, D11, D12, D15, D22, D24, D25, D28 e D29.
- **Estimativa:** 13. Conta: lib nova com o gravador e o Definitions (3), tabela dos 21 tipos e das ligações, com a extensão da plataforma e os três blocos que viram mais de um elemento (5), ids e namespace (1), caso de uso, porta, rotas e OpenAPI (2), BFF e tela com o resumo (2), guarda exaustiva e e2e (1). Dá 14; o valor mais próximo da escala é 13.
- **Toca arquivos do primeiro pacote da jarvis:** só o `openapi.yaml` do `process`, com duas rotas novas. A guarda lê `NodeKind` sem mudar o arquivo.
- **Projetos:** process-bpmn (novo, do gerador `lib-java`), process-core, process, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos da lista (1):** 04:04-120.
- **Requisitos novos (7):** N15-05, N15-07, N8-01, N8-02, N8-03, N8-11, N8-16.
- **O que esta fatia entrega a outra parte:** a guarda exaustiva: um tipo de nó ou uma declaração sem forma XML precisa estar na lista de pendentes, com a fatia que o resolve. É o que a sessão jarvis vê falhar quando cria um tipo.
- **Ordem dentro da fatia:** Lib e Definitions; tabela dos tipos e guarda; porta e caso de uso; rotas; BFF; tela; e2e; ADR.
- **Arquivos por camada:**
  - Lib: settings.gradle; `packages/process-bpmn` (nova; `build.gradle`, `gradle.lockfile`, `project.json` e `README.md`, no molde de `packages/process-document`), PB/DefinitionsWriter.java, ElementCatalog.java, CompositeBlocks.java, PlatformExtension.java, QualifiedIds.java e ExportReport.java (novos).
  - Núcleo: PC/domain/port/out/BpmnFiles.java (novo), PC/application/service/ExportProcess.java (novo; `processes:read`).
  - Aplicação: PA/out/bpmn/XmlBpmnFiles.java (novo), PA/in/rest/ProcessFilesResource.java (novo: `GET .../processes/{processId}/bpmn` e `GET .../processes/{processId}/versions/{version}/bpmn`), apps/backend/process/build.gradle, apps/backend/process/openapi/openapi.yaml, apps/backend/process/serverless.yml (as rotas).
  - BFF: BFF/process_routes.go e o teste dele.
  - Painel: FE/editor-toolbar.tsx (a ação), FE/export-dialog.tsx (novo), SH/api/process-files-api.ts e process-files-contract.ts (novos), SH/api/process-errors.ts.
  - E2E: E2E/process-bpmn-export.spec.ts (novo), E2E/support/process-service/ (o handler).
  - Documentação: ADR novo do intercâmbio (D28), `docs/guides/backoffice-api.md`.
- **Observabilidade:** nasce a primeira linha própria do `process`, e o que não coube no arquivo aparece na tela.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``).
  - Escreve: a linha `process_exported` (`INFO`), com `processId`, versão ou rascunho, elementos, extensões e pendentes, em contagens; o resumo na tela, elemento por elemento, antes de baixar. Falha do gravador é erro da plataforma e sai uma vez, na `request_failed` (`packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java:45` `LOG.errorf(failure, "request_failed requestId=%s", requestId);`).
  - Arquivos: PA/in/rest/ProcessFilesResource.java (novo), FE/export-dialog.tsx (novo).
  - Prova: teste da linha, com as contagens e sem nome de elemento; teste de que o pendente citado na guarda aparece no resumo.
  - No fechamento: exportar e importar pela tela, no Floci, e achar as duas linhas no dashboard **Logs** pelo `X-Request-Id`.

| Requisito                   | Prova                                                                                                                                                                                                                                                           |
| --------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 04:04-120                   | teste: o arquivo tem `definitions` na raiz e o `process` dentro dele, com as definições citadas como elementos raiz irmãos; exportar duas vezes a mesma versão dá o mesmo texto                                                                                 |
| N8-01, N15-05               | teste: a raiz é `definitions`, no namespace do modelo, e todo elemento citado está no escopo dela                                                                                                                                                               |
| N8-02, N8-03, N8-11, N15-07 | teste: `name`, `targetNamespace` por versão, `exporter` e `exporterVersion` gravados; o rascunho e a versão têm namespaces diferentes                                                                                                                           |
| N8-16                       | teste: todo elemento sai com `id` único e NCName, a partir de ids com espaço, com número na frente e repetidos entre níveis, e também os elementos criados para a Aprovação, a tarefa com prazo e o Aguardar evento com prazo, com o mesmo id a cada exportação |

### 20.3. O desenho no arquivo exportado: BPMNDiagram, Shape, Edge e Label

- **Objetivo:** O arquivo exportado abre em outra ferramenta com o mesmo desenho: blocos no lugar, linhas com os mesmos pontos, rótulos legíveis e o subprocesso aberto ou fechado como está na tela.
- **Depende de:** 20.2; a 6.2, já feita, dá a ponta da ligação (`R62:15` `data.anchors`). D10.
- **Estimativa:** 8. Conta: plano por nível e Shape com limites (2), pontos da ligação calculados no serviço com a mesma regra do canvas (3), rótulos e estilo (1), marcadores e ordem das camadas (1), os elementos criados dentro dos limites do bloco (1), testes com o desenho da tela (1). Dá 9; o valor mais próximo da escala é 8.
- **Toca arquivos do primeiro pacote da jarvis:** nenhum: o gravador lê a posição do documento que já existe.
- **Projetos:** process-bpmn, process; contracts (os casos de traçado, lidos por Java e TypeScript); backoffice (só o teste que compara).
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (15):** N12-01, N12-02, N12-04, N12-05, N12-06, N12-07, N12-08, N12-09, N12-11, N12-12, N12-17, N12-20, N12-21, N12-22, N8-07.
- **Ordem dentro da fatia:** Limites; pontos; rótulos; subprocesso; comparação com o canvas.
- **Arquivos por camada:**
  - Lib: PB/DiagramWriter.java, DiagramGeometry.java e LabelStyles.java (novos).
  - Casos comuns: `packages/contracts/conformance/diagram-geometry-cases.json` (novo), lidos também por FE/edges/use-edge-line.ts (da 6.2), para o traçado do serviço e o da tela não divergirem.
  - Aplicação: PA/in/rest/ProcessFilesResource.java (novo na 20.2) não muda de contrato.
  - E2E: E2E/process-bpmn-export.spec.ts (novo na 20.2; confere que o arquivo tem o desenho).
- **Observabilidade:** nenhum sinal novo: o desenho entra na mesma exportação.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``); e a linha `process_exported` da 20.2.
  - Escreve: as contagens de formas e de linhas na `process_exported`; o elemento sem posição, no resumo da tela.
  - Arquivos: PB/ExportReport.java (novo na 20.2).
  - Prova: teste da contagem com um bloco sem posição.
  - No fechamento: abrir o arquivo exportado numa ferramenta de outro fornecedor e comparar com a tela; o relato diz qual ferramenta.

| Requisito              | Prova                                                                                                                                                                                                                                     |
| ---------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N8-07, N12-07, N12-22  | teste: `BPMNDiagram` com nome, resolução e um plano, nos namespaces do DI e do DC; quando o pacote oficial chegar, o arquivo passa no esquema (20.9)                                                                                      |
| N12-01, N12-02         | teste: nenhuma cor nem estilo no desenho, só fonte de rótulo; o formato é o XML                                                                                                                                                           |
| N12-04, N12-05, N12-08 | teste: cada Shape e cada Edge cita um elemento que existe, nenhum elemento aparece duas vezes no plano, e o plano cita o processo ou o subprocesso; os elementos criados para um bloco têm Shape e Edge próprios, dentro dos limites dele |
| N12-06                 | teste: subprocesso antes do conteúdo e raia antes do bloco, na ordem do arquivo                                                                                                                                                           |
| N12-09, N12-11, N12-12 | teste: limites absolutos, inclusive dentro do subprocesso; `isExpanded` e `isMarkerVisible` como estão na tela                                                                                                                            |
| N12-17                 | teste com os casos comuns: os mesmos pontos no serviço e no canvas, para ligação reta, com dobra e com a ponta em qualquer lugar da borda                                                                                                 |
| N12-20, N12-21         | teste: rótulo com limites próprios fora da forma e sem limites dentro dela, e um estilo só, citado por todos                                                                                                                              |

### 20.4. Importar BPMN: página, leitura segura, relatório e rascunho novo

- **Objetivo:** Quem modela abre "Importar BPMN", escolhe um arquivo, vê o relatório do que entrou, do que ficou guardado e do que não entrou, e abre o rascunho criado.
- **Depende de:** 20.2; D08, D09, D12, D13, D23, D24, D25 e D26.
- **Estimativa:** 13. Conta: leitura segura com limites (2), leitor do Definitions e dos tipos de hoje, com os grupos que voltam a ser um bloco (5), membro `interchange` no serviço e no painel (2), caso de uso com a gravação de vários processos e o recibo, rota e OpenAPI (3), BFF, página, menu e estados (2), e2e e casos de recusa (2). Dá 16; o valor mais próximo da escala é 13.
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process` e, no painel, `model/document.ts` (o membro opcional `interchange`). O `draft.ts`, que também muda, não está na lista dela.
- **Projetos:** process-bpmn, process-core, process, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (2):** N15-01, N15-02.
- **O que esta fatia entrega a outra parte:** o começo do 01:01-510, que fecha na 20.30, e a base da prova de ida e volta que as outras partes esperam.
- **Prova do que entrega a outra parte:** teste de ida e volta de um processo com os 21 tipos, com o mesmo hash, inclusive os três blocos que viram mais de um elemento; e o arquivo em que alguém apagou uma parte do grupo entra com os elementos separados e o aviso.
- **Ordem dentro da fatia:** Leitura segura; leitor; `interchange` nas duas pontas; caso de uso e rota; BFF; página; e2e.
- **Arquivos por camada:**
  - Lib: PB/SafeXml.java, DefinitionsReader.java, ImportReport.java e Interchange.java (novos).
  - Núcleo: PC/application/service/ImportProcesses.java (novo; `processes:create`; a repetição passa pelo PC/application/service/IdempotentReplay.java, como na cópia), PC/domain/port/out/BpmnFiles.java (novo na 20.2), PC/domain/port/out/Definitions.java (gravar vários com um recibo), PC/domain/port/out/Receipt.java, PC/ProcessError.java (os códigos).
  - Aplicação: PA/in/rest/ProcessImportsResource.java e ImportProcessesRequest.java (novos: `POST .../process-imports`), PA/in/rest/ErrorMapper.java, PA/in/rest/RequestHash.java (o corpo entra no resumo), PA/out/persistence/DynamoDefinitions.java, PA/out/persistence/ReceiptItems.java (o recibo com a lista de ids), apps/backend/process/openapi/openapi.yaml, apps/backend/process/serverless.yml, `application.properties` (os limites).
  - BFF: BFF/process_routes.go e o teste dele.
  - Painel: FE/importar/page.tsx, import-form.tsx, import-report.tsx (novos), FE/model/document.ts, FE/model/draft.ts, NAV/nav.ts, NAV/routes.ts, SH/api/process-files-api.ts (novo na 20.2), SH/api/process-errors.ts.
  - E2E: E2E/process-bpmn-import.spec.ts (novo), E2E/support/process-service/ (o handler).
- **Observabilidade:** toda recusa tem código, e tudo o que não entrou tem linha no relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``). O tempo da leitura aparece no span da rota.
  - Escreve: `process_imported` (`INFO`: processos criados, elementos lidos, guardados e avisos) e `process_import_refused` (`WARN`: o código e o motivo da categoria), sem nome nem conteúdo; os códigos `bpmn_not_xml`, `bpmn_unsafe_xml`, `bpmn_too_large`, `bpmn_not_definitions` e `bpmn_nothing_to_import`, com texto em português; o relatório na tela. O tratador de erro do analisador é próprio, porque o padrão do JDK escreve no `System.err` (`P13/14-dados.md:1177` ``o tratador de erro próprio no `process-xml```).
  - Arquivos: PA/in/rest/ProcessImportsResource.java (novo), SH/api/process-errors.ts, FE/importar/import-report.tsx (novo).
  - Prova: teste das duas linhas, com uma busca de que o conteúdo do arquivo não aparece; teste de cada código de recusa; teste de que o envio repetido com a mesma `Idempotency-Key` devolve os mesmos processos e o mesmo relatório, e com outro arquivo recusa; teste de que a falha num dos documentos não cria processo nenhum; e2e do relatório e da recusa.
  - No fechamento: exportar e importar pela tela, no Floci, e achar as duas linhas no dashboard **Logs** pelo `X-Request-Id`.

| Requisito      | Prova                                                                                                                                                           |
| -------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N15-01, N15-02 | teste: arquivo sem um atributo obrigatório pelo esquema entra como rascunho, com a falta no relatório e na validação do editor; a publicação continua recusando |

### 20.5. O desenho do arquivo na tela: posições, pontos, rótulos e vários diagramas

- **Objetivo:** O processo importado aparece como foi desenhado na outra ferramenta. Quem move um bloco passa a ver o traçado do editor só naquele trecho, e a exportação devolve o resto igual.
- **Depende de:** 20.3 e 20.4; 6.2 e 19.1, já feitas, por mexerem na linha. Se a 16.3 ainda não entrou, esta fatia cria o membro `diagram`, com a forma dela. D10.
- **Estimativa:** 13. Conta: leitor do desenho e o membro `diagram` (3), linha com pontos do arquivo no canvas (3), tamanho próprio do bloco (3), troca para o traçado do editor ao mover (2), vários planos (1), impressão, testes e e2e (2). Dá 14; o valor mais próximo da escala é 13.
- **Toca arquivos do primeiro pacote da jarvis:** `model/document.ts` (o membro `diagram`); nada mais da lista.
- **Projetos:** process-bpmn, process, backoffice, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (1):** N12-03.
- **O que esta fatia entrega a outra parte:** o começo do 01:01-503 e do 01:01-504, que fecham na 20.31.
- **Ordem dentro da fatia:** Leitor; membro; canvas; edição; impressão; e2e.
- **Arquivos por camada:**
  - Lib: PB/DiagramReader.java (novo), PB/DiagramWriter.java (novo na 20.3).
  - Painel: FE/model/document.ts, FE/model/draft.ts, FE/model/diagram-shapes.ts (novo), FE/model/geometry.ts, FE/edges/use-edge-line.ts (da 6.2), FE/edges/process-edge.tsx, FE/nodes/, FE/model/auto-layout.ts (só quando não há desenho), FE/model/clipboard.ts (o bloco colado leva o tamanho).
  - Impressão: FE/print/.
  - E2E: E2E/process-bpmn-import.spec.ts (novo na 20.4).
- **Observabilidade:** nenhum sinal novo: muda só o que o navegador desenha.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``); e a linha `process_imported` da 20.4.
  - Escreve: no relatório, o elemento sem desenho, o desenho sem elemento e o elemento repetido no mesmo diagrama.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste de cada um dos três avisos; teste de que o grupo volta como um bloco na união dos limites.
  - No fechamento: importar um arquivo de outra ferramenta e comparar a tela com a dela; mover um bloco, exportar e conferir o que mudou.

| Requisito | Prova                                                                                                                      |
| --------- | -------------------------------------------------------------------------------------------------------------------------- |
| N12-03    | teste: arquivo com dois diagramas do mesmo processo guarda os dois, mostra o do nível aberto e devolve ambos na exportação |

### 20.6. Extensões, documentação e relações: o que não é da plataforma vai e volta

- **Objetivo:** Quem importa um arquivo de outra ferramenta, edita e exporta recebe de volta as extensões dela. A extensão obrigatória que a plataforma não conhece recusa o arquivo, com o nome dela.
- **Depende de:** 20.4; D08, D09, D11 e D17. O registro comum de documentação e extensões em todo elemento é da 19.5; aqui o que ainda não tem lugar no elemento fica em `interchange`.
- **Estimativa:** 13. Conta: atributos e elementos de outros namespaces por id (4), `extension` e `mustUnderstand` (2), documentação com formato (2), `relationship` (2), edição que preserva: apagar, duplicar e colar (2), testes (2). Dá 14; o valor mais próximo da escala é 13.
- **Toca arquivos do primeiro pacote da jarvis:** só o `openapi.yaml` do `process`, com um código novo; o membro `interchange` já existe desde a 20.4.
- **Projetos:** process-bpmn, process, backoffice, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (17):** N7-01, N7-03, N7-04, N8-09, N8-10, N8-17, N8-18, N8-19, N8-20, N8-21, N8-22, N8-23, N8-24, N8-25, N8-26, N8-27, N8-28.
- **Ordem dentro da fatia:** Guarda por id; `extension`; documentação; relações; edição; e2e.
- **Arquivos por camada:**
  - Lib: PB/ForeignContent.java, ExtensionRules.java, DocumentationText.java e Relationships.java (novos), PB/DefinitionsReader.java (novo na 20.4) e DefinitionsWriter.java (novo na 20.2).
  - Núcleo e aplicação: PC/ProcessError.java, PA/in/rest/ErrorMapper.java, apps/backend/process/openapi/openapi.yaml (o código novo).
  - Painel: FE/model/interchange.ts (novo: o conteúdo guardado acompanha o bloco ao apagar, duplicar e colar), FE/model/clipboard.ts.
  - E2E: E2E/process-bpmn-import.spec.ts (novo na 20.4).
- **Observabilidade:** o desconhecido deixa de ser aviso e passa a ser contagem.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``); e as linhas da 20.2 e da 20.4.
  - Escreve: o código `bpmn_extension_required`, com o namespace e o nome da extensão na resposta; no log, só o código. No relatório, os namespaces guardados e quantos elementos têm cada um.
  - Arquivos: PB/ExtensionRules.java (novo), SH/api/process-errors.ts.
  - Prova: teste da recusa; teste de que a extensão guardada não aparece no log nem muda o hash.
  - No fechamento: ida e volta de um arquivo com extensões de outra ferramenta, no Floci.

| Requisito                                | Prova                                                                                                                                                                            |
| ---------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N7-01                                    | teste: a extensão da plataforma nunca repete nem contradiz um atributo da norma; a tabela da 4.2 é percorrida pelo teste, item por item                                          |
| N7-03, N8-21                             | teste: `mustUnderstand="true"` desconhecida recusa com `bpmn_extension_required`; a da própria plataforma é aceita                                                               |
| N7-04                                    | teste: a extensão opcional desconhecida não impede a importação, a validação nem a execução                                                                                      |
| N8-09, N8-18, N8-22, N8-23, N8-24, N8-25 | teste de ida e volta: `extension` da raiz, atributo de outro namespace e `extensionElements` em nó, ligação, raia e definição voltam iguais, com o prefixo declarado             |
| N8-17, N8-19, N8-20                      | teste: várias `documentation` no mesmo elemento, com `textFormat` gravado sempre, e o texto com marcação mantido como texto, sem ser interpretado na tela                        |
| N8-10, N8-26, N8-27, N8-28               | teste de ida e volta com o exemplo da seção 8.2.4 (L4021 `<?xml version="1.0" encoding="UTF-8"?>` em diante): tipo, direção, origens e destinos, inclusive para artefato de fora |

### 20.7. Itens, erros, escalações e sinais: as definições que já existem

- **Objetivo:** O processo com definições exporta cada uma como elemento raiz do arquivo, e a importação as traz de volta para "Definições", com os eventos apontando para elas.
- **Depende de:** 20.4. As definições de item, erro, escalação e sinal já estão na `main` (`PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`).
- **Estimativa:** 5. Conta: quatro elementos raiz e a referência por QName (2), definições de evento contidas e citadas (2), casos sem nome e repetidos, e testes (1).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn, process.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (1):** N8-06.
- **O que esta fatia entrega a outra parte:** 03:03-122 e 03:03-123, das partes 1 (F1 e F2): `error` e `escalation` com `id`, `name`, código e `structureRef` por QName. A plataforma exige o nome (`PG/ErrorDeclaration.java:22` `Objects.requireNonNull(name, "name");`) e o esquema, não (L5452 `<xsd:attribute name="name" type="xsd:string"/>`): sem nome no arquivo, entra um e o relatório diz. A 03:03-122 espera ainda a F7 da parte 1.
- **Prova do que entrega a outra parte:** teste de ida e volta de um processo que lança e captura um erro e uma escalação com carga, com o mesmo hash; o `structureRef` aponta para um `itemDefinition` do arquivo, e o JSON Schema dele vai na extensão da plataforma até a 14.2 dar o XML Schema.
- **Ordem dentro da fatia:** Itens; erro e escalação; sinal; definições de evento.
- **Arquivos por camada:**
  - Lib: PB/RootElements.java e EventDefinitions.java (novos), PB/ElementCatalog.java (novo na 20.2).
  - Prova do hash: apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/bpmn/DeclarationsRoundTripTest.java (novo).
- **Observabilidade:** nenhum sinal novo.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``); e as linhas da 20.2 e da 20.4.
  - Escreve: no relatório, a definição sem nome, que recebe um, e a definição que ninguém cita.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos.
  - No fechamento: importar o processo exportado e comparar o hash na tela de versões.

| Requisito | Prova                                                                                                                                            |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| N8-06     | teste: item, erro, escalação, sinal e definição de evento reutilizável saem como elementos raiz e são citados por QName; a volta dá o mesmo hash |

### 20.8. Vários arquivos: import de BPMN e de XML Schema

- **Objetivo:** Quem tem o modelo dividido envia todos os arquivos juntos. O que um cita do outro é ligado, e o que não veio aparece no relatório, sem que o servidor busque nada.
- **Depende de:** 20.7; D13 e D23.
- **Estimativa:** 8. Conta: grafo dos arquivos e referência por QName entre eles (3), `import` guardado e devolvido, com os três tipos (2), envio de vários arquivos na tela (1), casos de recusa e e2e (2).
- **Toca arquivos do primeiro pacote da jarvis:** só o `openapi.yaml` do `process`, com dois códigos novos.
- **Projetos:** process-bpmn, process, backoffice, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (8):** N15-04, N15-06, N15-08, N15-09, N8-08, N8-12, N8-14, N8-15.
- **Ordem dentro da fatia:** Referências; imports; tela; recusas.
- **Arquivos por camada:**
  - Lib: PB/FileSet.java, QualifiedNames.java e Imports.java (novos).
  - Núcleo e aplicação: PC/ProcessError.java e PA/in/rest/ErrorMapper.java (os códigos), PA/in/rest/ProcessImportsResource.java (novo na 20.4), apps/backend/process/openapi/openapi.yaml.
  - Painel: FE/importar/import-form.tsx (novo na 20.4).
  - E2E: E2E/process-bpmn-import.spec.ts (novo na 20.4).
- **Observabilidade:** o endereço de fora nunca é chamado, e isso fica visível.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``); e as linhas da 20.4.
  - Escreve: os códigos `bpmn_duplicate_namespace_id` e `bpmn_import_cycle`; no relatório, o `location` que não foi buscado e a referência sem alvo. No log, só a contagem de arquivos e de referências sem alvo.
  - Arquivos: PB/FileSet.java (novo), SH/api/process-errors.ts.
  - Prova: teste com um `location` de rede e um cliente HTTP que falha se for chamado; teste dos dois códigos.
  - No fechamento: importar o conjunto de três arquivos do exemplo do capítulo 15.

| Requisito                  | Prova                                                                                                                                                                                      |
| -------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| N8-08, N8-12, N8-14, N8-15 | teste de ida e volta de `import` com tipo, `location` e namespace; o `import` sem namespace, que o esquema exige, vira aviso e não liga nada                                               |
| N15-04, N15-09             | teste com o exemplo de três arquivos do capítulo 15 (L22339 `main.bpmn` em diante): processo, diagrama e definições separados, ligados por QName entre arquivos e por id dentro de cada um |
| N15-06                     | teste: com um arquivo a menos, a referência fica guardada, o relatório diz qual arquivo falta, e a validação do rascunho acusa o campo obrigatório que ficou vazio                         |
| N15-08                     | teste: XSD enviado junto entra guardado e volta ao lado do `.bpmn`, com o mesmo `location` relativo                                                                                        |

### 20.9. O conjunto de arquivos da esteira e o esquema oficial

- **Objetivo:** Cada mudança no repositório é conferida contra um conjunto de arquivos BPMN: importar, exportar e comparar. Todo arquivo exportado passa no XML Schema da norma.
- **Depende de:** 20.5, 20.6, 20.7 e 20.8. A validação pelo esquema espera o mantenedor entregar o pacote DTC/2010-05-04 (D05); o resto não. D16 e D27.
- **Estimativa:** 8. Conta: conjunto e corredor de ida e volta (3), instâncias do subprocesso (2), lista dos defeitos do texto (1), validação pelo esquema (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn (testes), process-graph (o registro da matriz).
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (4):** N12-37, N12-39, N12-40, N15-03.
- **Ordem dentro da fatia:** Corredor; arquivos por tipo; instâncias da 12.4; esquema.
- **Arquivos por camada:**
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo: um arquivo por tipo, as instâncias e as recusas), `packages/process-bpmn/src/test/java/dev/processplatform/process/bpmn/RoundTripTest.java`, `SchemaTest.java` e `TextDefectsTest.java` (novos).
  - Esquema: `packages/process-bpmn/src/test/resources/xsd/` (novo; os arquivos da OMG, com a licença ao lado).
  - Matriz: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1).
- **Observabilidade:** nenhum sinal em execução: é prova da esteira.
  - Vem sozinho: o relatório de testes da esteira.
  - Escreve: a mensagem do teste com o arquivo, o elemento e a diferença.
  - Arquivos: RoundTripTest.java (novo).
  - Prova: o próprio teste, com um arquivo alterado de propósito que tem de falhar.
  - No fechamento: conferir na esteira que o conjunto rodou e quantos arquivos tem.

| Requisito              | Prova                                                                                                                                                      |
| ---------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N12-37, N12-39, N12-40 | as instâncias das Tabelas 12.36, 12.38 e 12.39 entram, desenham o subprocesso aberto, fechado e em outro diagrama, e voltam com os mesmos limites e pontos |
| N15-03                 | teste: todo arquivo que o conjunto exporta passa no `BPMN20.xsd` do pacote, com o analisador do JDK                                                        |

### 20.10. Ligações: condição, padrão, imediata e várias por elemento

- **Objetivo:** A condição e o caminho padrão saem no lugar que a norma manda, na ligação e no elemento de origem, mesmo quando a plataforma os guarda no ramo do desvio.
- **Depende de:** 20.7; 6.4, 6.5 e 6.9 (várias ligações, condição na atividade e `isImmediate`) e 14.13 (a expressão com linguagem); D11 e D19.
- **Estimativa:** 5. Conta: condição e padrão a partir da vista única (2), `incoming`, `outgoing` e `isImmediate` (1), desvio decidido por pessoa como extensão, e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (0):** nenhum.
- **O que esta fatia entrega a outra parte:** 03:03-100, 03:03-119, 03:03-120, 03:03-126 e 03:03-134, que a 6.10 fecha com a ida e volta (`P13/06-fluxos-de-sequencia.md:1005` `teste de ida e volta do XML (parte 20)`).
- **Prova do que entrega a outra parte:** teste de ida e volta, com o mesmo hash, da condição numa atividade e no ramo do desvio, do `default` no elemento de origem e do `isImmediate`; `incoming` e `outgoing` batem com as ligações em todo elemento do fluxo.
- **Ordem dentro da fatia:** Condição; padrão; atributos; testes.
- **Arquivos por camada:**
  - Lib: PB/SequenceFlowXml.java (novo), que lê a vista única (`P13/06-fluxos-de-sequencia.md:532` ``**Vista única**: `SequenceFlows.of(graph)```).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9).
- **Observabilidade:** nenhum sinal novo.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. O `workspaceId` chega ao `mdc` do `process` pelo `RequestCapture` da 16.2 (`R162:33` ``**`RequestCapture`** do `process`, com teste``); e as linhas da 20.2 e da 20.4.
  - Escreve: no relatório, a condição em linguagem que a plataforma não executa, que fica guardada.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste do aviso.
  - No fechamento: ida e volta de um processo com condição numa atividade.

### 20.11. Artefatos: associação, grupo, categoria e anotação

- **Objetivo:** Anotações, associações, grupos e categorias vão no arquivo como a norma os escreve, e a categoria acompanha cada elemento.
- **Depende de:** 20.7 e 20.3; 19.5 (documentação, extensões e formato do texto), 19.6 (associação), 19.7 (categoria), 19.8 (grupo) e 19.9 (artefatos de quem modela); D17.
- **Estimativa:** 8. Conta: elemento abstrato, anotação e texto misto (2), associação com direção (2), categoria, valor e grupo (2), extensões da plataforma e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (8):** 02:02-013, 02:02-030, 02:02-031, 02:02-047, 02:02-056, 02:02-061, 02:02-071, 02:02-072.
- **Requisitos novos (0):** nenhum.
- **Ordem dentro da fatia:** Anotação; associação; categoria e grupo; artefato próprio.
- **Arquivos por camada:**
  - Lib: PB/ArtifactsXml.java e CategoriesXml.java (novos), PB/ElementCatalog.java (novo na 20.2), PB/DiagramWriter.java (novo na 20.3; o grupo e a anotação).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: a associação com ponta que não existe e o `textplain` lido como `text/plain`.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos.
  - No fechamento: ida e volta de um processo com grupo, categoria e anotação, comparando a tela.

| Requisito                       | Prova                                                                                                                                                                                                  |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 02:02-013                       | teste: `artifact` nunca sai como elemento, e cada artefato sai pelo nome próprio dele no lugar que aceita artefatos; um `artifact` cru no arquivo recusa a leitura do elemento, com linha no relatório |
| 02:02-030, 02:02-031            | teste de ida e volta: `association` com `sourceRef` e `targetRef` obrigatórios e `associationDirection` em `None`, `One` e `Both`; sem o atributo, `None`; valor de fora da lista vira aviso           |
| 02:02-047, 02:02-056, 02:02-061 | teste de ida e volta: `category` como elemento raiz com vários `categoryValue`, e `group` com `categoryValueRef` opcional; a categoria do grupo é escrita no `categoryValueRef` de cada elemento       |
| 02:02-071, 02:02-072            | teste: `textAnnotation` com `text` e `textFormat` sempre gravado; `textplain` lido como `text/plain`; o conteúdo com elemento de outro namespace volta igual                                           |

### 20.12. Mensagens, interfaces, operações e WSDL 1.1 e 2.0

- **Objetivo:** A mensagem, a interface e a operação que a tarefa usa vão no arquivo e voltam. Quem importa um conjunto com WSDL recebe as interfaces prontas, da versão 1.1 ou da 2.0.
- **Depende de:** 20.8; F4 (mensagem), F7 (interface e operação) e F8 (porta do leitor de WSDL) da parte 1; 8.6, 8.7 e 8.8 (as tarefas que as usam); D14.
- **Estimativa:** 13. Conta: mensagem, interface, operação e endPoint (3), referências das tarefas e `implementation` (2), leitor de WSDL 2.0 na porta da F8 (4), `importType` dos três e testes (2), conector na extensão (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum da lista; usa a porta que a F8 dela cria.
- **Projetos:** process-bpmn, process.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (1):** N8-13.
- **O que esta fatia entrega a outra parte:** 03:03-131 (F4), 03:03-152 e 03:03-153 (F7) e 03:03-154 (F8), da parte 1.
- **Prova do que entrega a outra parte:** teste de ida e volta de `message` com `itemRef`, de `interface` com as operações, as mensagens e os erros delas, e de `endPoint` sem conteúdo próprio; a tarefa volta ligada à mesma operação.
- **Ordem dentro da fatia:** Mensagem; interface; tarefas; WSDL 2.0; conector.
- **Arquivos por camada:**
  - Lib: PB/ServicesXml.java e TaskXml.java (novos).
  - Núcleo: PC/application/service/ImportWsdl.java (novo na F8 da parte 1), sem mudança de regra.
  - Aplicação: PA/out/wsdl/Wsdl20Reader.java (novo; a pasta e a porta são da F8).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: o WSDL enviado junto que não abre, com a versão dele; e a operação sem interface.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos; teste de que o endereço do serviço não aparece no log.
  - No fechamento: importar um conjunto com WSDL 2.0 e executar a tarefa contra o serviço de teste da F8.

| Requisito | Prova                                                                                                              |
| --------- | ------------------------------------------------------------------------------------------------------------------ |
| N8-13     | teste: `import` de XML Schema 1.0, WSDL 2.0 e BPMN 2.0, cada um com o `importType` da norma; WSDL 1.1 também entra |

### 20.13. Correlação: chave, propriedade, extração, vínculo e assinatura

- **Objetivo:** As chaves que ligam a mensagem à execução certa vão no arquivo com a expressão de extração, e a importação as devolve ao mesmo lugar.
- **Depende de:** 20.12; F5 (chave), F6 (contexto e predicado) e F9 (chaves da colaboração) da parte 1; 14.2 (o tipo da propriedade); 16.2; 17.6 (a chave dentro da conversa); D18.
- **Estimativa:** 8. Conta: propriedade e extração (2), chave na colaboração e na conversa (2), assinatura e vínculo no processo, com as duas formas de leitura (3), testes (1).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (5):** 02:02-130, 02:02-131, 02:02-132, 02:02-133, 02:02-134.
- **Requisitos novos (0):** nenhum.
- **Ordem dentro da fatia:** Propriedade; chave; assinatura; leituras.
- **Arquivos por camada:**
  - Lib: PB/CorrelationXml.java (novo).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: a chave citada por `process`, que é lida e não é gravada, e a propriedade sem extração.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos.
  - No fechamento: ida e volta de um processo com correlação, e uma mensagem entregue à execução certa depois da volta.

| Requisito            | Prova                                                                                                                                                                                            |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 02:02-130            | teste de ida e volta: `correlationKey` com `name` opcional e nenhuma, uma e várias `correlationPropertyRef`                                                                                      |
| 02:02-131, 02:02-133 | teste: `correlationProperty` como raiz, com uma ou mais extrações, cada uma com `messageRef` e `messagePath`; tipo simples gravado como `xsd:string` e lido nas duas formas; sem extração, aviso |
| 02:02-132, 02:02-134 | teste: `correlationSubscription` com a chave e os vínculos contidos, cada vínculo com `dataPath`; a forma do XSD impresso, com `process`, também é lida                                          |

### 20.14. Dados e expressões: itens, objetos, depósitos, associações e linguagem

- **Objetivo:** Dados do processo, entradas, saídas e associações vão no arquivo, com a linguagem de cada expressão. O arquivo que usa XPath, o padrão da norma, entra e executa.
- **Depende de:** 20.7; 14.1 a 14.10 (os elementos de dados), 14.13 (Expression e FormalExpression) e 14.14 (XPath); D19.
- **Estimativa:** 13. Conta: expressão com corpo, linguagem e tipo de retorno (3), objeto, referência, depósito e estado (3), `ioSpecification`, conjuntos e propriedades (3), associação com transformação e atribuições (2), linguagem padrão do arquivo e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (2):** 03:03-015, 03:03-016.
- **Requisitos novos (2):** N8-04, N8-05.
- **O que esta fatia entrega a outra parte:** 01:01-135 (14.3), 03:03-056, 03:03-129 e 03:03-130 (14.2) e 03:03-004, 03:03-005, 03:03-012, 03:03-124 e 03:03-127 (14.13), da parte 14.
- **Prova do que entrega a outra parte:** teste de ida e volta: a associação sai só como entrada ou saída, com origem e destino; `itemDefinition` como raiz, com estrutura, coleção e tipo de item; `expression` com `documentation` e texto, e `formalExpression` com linguagem e tipo de retorno.
- **Ordem dentro da fatia:** Expressão; itens; objetos e depósitos; entradas e saídas; associações.
- **Arquivos por camada:**
  - Lib: PB/ExpressionXml.java, DataXml.java, IoSpecificationXml.java e DataAssociationXml.java (novos), PB/DiagramWriter.java (novo na 20.3; objeto, depósito e associação).
  - Usa a leitura segura de XML com a lib `process-xml` da parte 14: quem vier primeiro a cria, e a outra passa a usá-la (D22).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: a linguagem que a plataforma não executa, que fica guardada e reprova a publicação, e o depósito que não existe no espaço.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos; teste de que nenhum valor de dado aparece no log.
  - No fechamento: importar um arquivo com XPath de outra ferramenta e executar o desvio dele.

| Requisito    | Prova                                                                                                                                                                                                               |
| ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 03:03-015    | teste: o corpo da expressão sai como conteúdo do elemento, com texto e marcação, e nunca como atributo `body`                                                                                                       |
| 03:03-016    | teste: `evaluatesToTypeRef` gravado, com tipo do XML Schema e com item declarado; o filho do exemplo da Tabela 8.43 é lido                                                                                          |
| N8-04, N8-05 | teste: o arquivo da plataforma declara a linguagem dela em `expressionLanguage` e o tipo em `typeLanguage`; o arquivo sem declaração é lido como XPath e XML Schema; a troca numa expressão e num item é respeitada |

### 20.15. Recursos, papéis, rendering, auditoria e monitoramento

- **Objetivo:** Quem executa cada tarefa, com que consulta e com que formulário, vai no arquivo e volta. A User Task que traz um `rendering` de outra ferramenta entra e funciona com o formulário da plataforma.
- **Depende de:** 20.14 (a expressão da atribuição); 9.3, 9.4, 9.6 e 9.8; F11 da parte 15 (auditoria e monitoramento).
- **Estimativa:** 8. Conta: recurso com parâmetros (1), papéis com expressão, consulta e vínculos (3), `rendering` da plataforma e de fora (2), auditoria, monitoramento e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn, run-worker (só o teste da execução).
- **Requisitos da lista (2):** 07:07-157, 07:07-165.
- **Requisitos novos (0):** nenhum.
- **O que esta fatia entrega a outra parte:** 03:03-132 (9.3), da parte 9, e 03:03-125 (F11), da parte 15.
- **Prova do que entrega a outra parte:** teste de ida e volta de `resource` com nome e parâmetros, e de `auditing`, `monitoring` e `categoryValueRef` em cada elemento do fluxo.
- **Casos da suíte de conformidade (1):** 07:07-157.
- **Ordem dentro da fatia:** Recurso; papéis; rendering; auditoria.
- **Arquivos por camada:**
  - Lib: PB/ResourcesXml.java e RenderingsXml.java (novos), PB/PlatformExtension.java (novo na 20.2; os campos do formulário).
  - Suíte: PGT/conformance/ (o caso do 07:07-157, num grupo de tarefas).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: o `rendering` guardado que a plataforma não usa, e o recurso sem pessoa nem papel correspondente no espaço.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos; teste de que nenhum nome de pessoa aparece no log.
  - No fechamento: importar uma User Task com `rendering` de fora, publicar, executar e concluir a tarefa pela tela.

| Requisito | Prova                                                                                                                                         |
| --------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| 07:07-157 | caso da suíte: a tarefa com um `rendering` desconhecido abre, atribui e conclui como as outras; teste de ida e volta do `rendering` guardado  |
| 07:07-165 | teste com o exemplo da norma: `resource`, `potentialOwner` e as atribuições só no XML; nenhum deles vira forma nem texto no desenho exportado |

### 20.16. Eventos: posição, gatilhos, interrupção, dados e link

- **Objetivo:** Cada evento sai com a posição e as definições dele, contidas ou citadas, e volta com o mesmo gatilho, o mesmo prazo e a mesma regra de interrupção.
- **Depende de:** 20.7 e 20.12; F1 a F10 da parte 3, B1 a B7 da parte 2, I1 a I7 da parte 4 e T1 a T7 da parte 5. Cada tipo entra quando a fatia dele estiver na `main`; a fatia fecha com o último.
- **Estimativa:** 8. Conta: tabela de posição por definição, com contida e citada (3), tempo por data, duração e ciclo (1), borda e `cancelActivity`, início e `isInterrupting` (2), link com o par, múltiplos e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (0):** nenhum.
- **O que esta fatia entrega a outra parte:** 11:11-083 (I4), da parte 4. O link sai com `source` e `target` derivados do par pelo nome, como a parte 4 decidiu.
- **Prova do que entrega a outra parte:** teste de ida e volta de um temporizador com intervalo fixo e com intervalo calculado, os dois em ISO 8601, e a execução dele depois da volta.
- **Ordem dentro da fatia:** Tempo; borda; início; intermediários; fim; múltiplos.
- **Arquivos por camada:**
  - Lib: PB/EventsXml.java (novo) e PB/EventDefinitions.java (novo na 20.7).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: o gatilho que a plataforma não aceita naquela posição, com a regra citada.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste do aviso para cada posição.
  - No fechamento: ida e volta de um processo com um evento de cada tipo, e a execução dele depois da volta.

### 20.17. Processo, raias, gateways, laços, subprocessos e compensação

- **Objetivo:** A estrutura inteira do processo vai no arquivo: tipo, raias dentro de raias, na horizontal ou na vertical, gateways com a condição de ativação, laços, instâncias, subprocesso de evento, ad hoc, transação e compensação.
- **Depende de:** 20.14 e 20.16; F3 a F9 da parte 15; 10.1 a 10.8; e os elementos das partes 7 (gateways), 11 (subprocessos) e 13 (compensação e transação), que ainda não têm desenho: o que a forma XML pede de cada um está na tabela da 4.7.
- **Estimativa:** 13. Conta: processo com tipo, executável, `supports` e fechado (2), conjuntos de raias, partição e sentido (3), gateways (2), laço e multi-instância (3), subprocessos, transação e compensação (3).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (4):** N12-10, N12-18, N12-38, N12-41.
- **Ordem dentro da fatia:** Processo; raias; gateways; laços; subprocessos; compensação.
- **Arquivos por camada:**
  - Lib: PB/ProcessXml.java, LaneSetsXml.java, GatewaysXml.java, LoopsXml.java e SubProcessesXml.java (novos), PB/DiagramWriter.java (novo na 20.3; raia e evento na borda).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: a raia que cita um elemento de outro nível, e o atributo de instância que vier no arquivo.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos.
  - No fechamento: ida e volta das instâncias das Tabelas 12.37 e 12.40, comparando a tela.

| Requisito      | Prova                                                                                                                                                     |
| -------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N12-10, N12-41 | a instância da Tabela 12.40 entra com raias dentro de raias na horizontal e volta igual; a mesma com `isHorizontal="false"`                               |
| N12-18, N12-38 | a instância da Tabela 12.37 entra com o início e o fim na borda do subprocesso, com `sourceElement` e `targetElement` só na ponta que difere da do modelo |

### 20.18. Chamada, tarefas globais e processo usado em outras definições

- **Objetivo:** Um processo publicado sai com quem ele chama, e o arquivo de um espaço entra em outro com as chamadas ligadas. A tarefa global é um elemento raiz, citado por QName.
- **Depende de:** 20.8 e 20.15; o elemento chamável e as tarefas globais da parte 12, que ainda não tem desenho.
- **Estimativa:** 8. Conta: `callActivity` e `calledElement` por QName, com a versão na extensão (2), `ioBinding` e interfaces do chamável (2), as tarefas globais (2), chamado que não veio e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn, process, backoffice (a escolha do chamado no relatório).
- **Requisitos da lista (1):** 04:04-123.
- **Requisitos novos (0):** nenhum.
- **O que esta fatia entrega a outra parte:** 08:08-074, da parte 12.
- **Prova do que entrega a outra parte:** teste: o processo e cada tarefa global saem como elementos raiz e são usados por outro arquivo, enviado junto ou já no espaço.
- **Ordem dentro da fatia:** Chamada; chamável; globais; ligação na importação.
- **Arquivos por camada:**
  - Lib: PB/CallableXml.java (novo).
  - Núcleo: PC/application/service/ImportProcesses.java (novo na 20.4; liga o chamado que já existe no espaço).
  - Painel: FE/importar/import-report.tsx (novo na 20.4).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: o processo chamado que não veio nem existe no espaço, com o nome no relatório e só a contagem no log.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste do aviso.
  - No fechamento: exportar um processo com chamada, importar em outro espaço e executar a chamada.

| Requisito | Prova                                                                                                                                                                          |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 04:04-123 | teste: um processo é citado por QName de outro arquivo e de outro espaço, e o mesmo processo é usado por dois chamadores; e2e: importar os dois arquivos juntos liga a chamada |

### 20.19. Colaboração: participantes, Pools e fluxos de mensagem

- **Objetivo:** A colaboração do processo e a do espaço exportam e importam com os Pools, os fluxos de mensagem e o desenho. A importada vira rascunhos ligados.
- **Depende de:** 20.17 (raias e Pools dividem a regra do sentido); 16.2, já feita, 16.3 (Pool no desenho), 16.6 (colaboração do espaço), 16.7 (versões citadas) e 16.9 a 16.12 (fechada, participante múltiplo, serviço e associações); D08 e D26.
- **Estimativa:** 8. Conta: colaboração, participante, multiplicidade e parceiro (2), fluxo de mensagem com ponta em Pool e em elemento (2), desenho e envelope (2), exportação e importação da colaboração do espaço, com testes e e2e (2).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process`, com a rota de exportar a colaboração do espaço.
- **Projetos:** process-bpmn, process-core, process, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos da lista (1):** 04:04-005.
- **Requisitos novos (2):** N12-19, N12-42.
- **Ordem dentro da fatia:** Definicional; fluxos; desenho; espaço.
- **Arquivos por camada:**
  - Lib: PB/CollaborationXml.java (novo), PB/DiagramWriter.java (novo na 20.3).
  - Núcleo e aplicação: PC/application/service/ExportCollaboration.java (novo), PA/in/rest/ProcessFilesResource.java (novo na 20.2), apps/backend/process/openapi/openapi.yaml.
  - BFF: BFF/process_routes.go.
  - Painel: FE/colaboracoes/ (nova na 16.6; a ação de exportar), FE/export-dialog.tsx (novo na 20.2).
  - E2E: E2E/collaboration-bpmn.spec.ts (novo).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: o participante sem `maximum`, que continua sem ele, e o parceiro que não existe no espaço.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos dois avisos; teste da linha com a contagem de Pools e de fluxos.
  - No fechamento: ida e volta de uma colaboração com um Pool fechado e dois processos.

| Requisito      | Prova                                                                                                                     |
| -------------- | ------------------------------------------------------------------------------------------------------------------------- |
| 04:04-005      | teste: a `collaboration` é elemento raiz de `definitions`, ao lado dos processos que ela cita, nas duas casas da parte 16 |
| N12-19, N12-42 | a instância da Tabela 12.41 entra com Pools na vertical e o envelope de quem inicia e de quem responde, e volta igual     |

### 20.20. Conversações: os três nós, as ligações e as chaves

- **Objetivo:** O diagrama de conversação vai no arquivo com os hexágonos, as ligações duplas e as chaves de cada conversa, e volta com a mesma aparência.
- **Depende de:** 20.13 e 20.19; 17.1 a 17.4 (nós, ligações, níveis e a conversa do espaço), 17.5 (chamada), 17.6 (chaves) e 17.9 (junção); D27.
- **Estimativa:** 8. Conta: os três nós e as duas ligações (3), chave contida ou da colaboração (1), chamada com associações (2), desenho e a instância da norma, com testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (1):** N12-43.
- **Ordem dentro da fatia:** Nós; ligações; chaves; chamada; desenho.
- **Arquivos por camada:**
  - Lib: PB/ConversationsXml.java (novo), PB/DiagramWriter.java (novo na 20.3).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: a associação com várias pontas, que a exportação divide e a importação junta.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste do aviso.
  - No fechamento: ida e volta da instância da Tabela 12.42, comparando a tela.

| Requisito | Prova                                                                                                                              |
| --------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| N12-43    | a instância da Tabela 12.42 entra com três participantes, duas conversas e a anotação ligada a um fluxo de mensagem, e volta igual |

### 20.21. Coreografia: atividades, faixas de participante e envelopes

- **Objetivo:** A coreografia vai no arquivo com as faixas na ordem e no lado em que estão na tela, o iniciador, os envelopes e as sub-coreografias, e volta igual.
- **Depende de:** 20.19; 18.1 a 18.5 (atividades, faixas, níveis, chamada e marcadores), 18.6 e 18.7 (eventos), 18.9 (gateways), 18.14 (envelopes) e 18.16 (bordas).
- **Estimativa:** 13. Conta: coreografia, tarefa, sub-coreografia e chamada (4), eventos, gateways e laço (2), faixas como formas, com lado, ordem e envelope (4), a instância da norma com o defeito dela (1), testes e e2e (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpmn, process, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (5):** N12-13, N12-14, N12-15, N12-16, N12-44.
- **O que esta fatia entrega a outra parte:** 01:01-533 (18.30), da parte 18.
- **Prova do que entrega a outra parte:** a cópia corrigida da instância da Tabela 12.43 e uma coreografia feita na tela vão e voltam iguais, no modelo e no desenho.
- **Ordem dentro da fatia:** Atividades; fluxo; faixas; instância; e2e.
- **Arquivos por camada:**
  - Lib: PB/ChoreographyXml.java e ParticipantBands.java (novos), PB/DiagramWriter.java (novo na 20.3) e DiagramReader.java (novo na 20.5).
  - E2E: E2E/choreography-bpmn.spec.ts (novo).
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; um arquivo por elemento e um por recusa).
- **Observabilidade:** nenhuma linha nova: mudam as contagens e os avisos do relatório.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace, as medidas por rota, e as linhas `process_exported` e `process_imported` da 20.2 e da 20.4.
  - Escreve: tira os tipos da lista de pendentes da guarda (20.2), e por isso eles somem do resumo da exportação como "não vai no arquivo". No relatório da importação: a tarefa global com fluxo e a coreografia que cita outra, recusadas com as regras da parte 18; e a forma que cita uma faixa sem `id`.
  - Arquivos: PB/ImportReport.java (novo na 20.4).
  - Prova: teste dos três avisos.
  - No fechamento: ida e volta da instância da Tabela 12.43 e de uma coreografia feita na tela.

| Requisito                      | Prova                                                                                                                |
| ------------------------------ | -------------------------------------------------------------------------------------------------------------------- |
| N12-13, N12-14, N12-15, N12-16 | teste: cada faixa é um `BPMNShape` do participante, com a atividade, um dos seis lugares e o envelope visível ou não |
| N12-44                         | a instância da Tabela 12.43 entra com a referência quebrada no relatório (D27); a cópia corrigida volta igual        |

### 20.22. WS-BPEL: o processo, os parceiros, as variáveis e os WSDL

- **Objetivo:** Quem abre uma versão publicada escolhe "Exportar WS-BPEL" e baixa o processo e os WSDL dele, ou vê, bloco por bloco, por que ele não tem mapeamento.
- **Depende de:** 20.12, 20.13 e 20.14, pelos dados, pelas mensagens e pelas chaves; 16.2, já feita (os parceiros); as respostas do mantenedor à D01 e à D04; D07 e D28.
- **Estimativa:** 13. Conta: lib nova, processo, parceiros e nomes (3), árvore de blocos e conferência de impasse e de sincronização (4), variáveis, mensagens e portas em WSDL 1.1 (3), rota, BFF, tela, ADR e e2e (3).
- **Toca arquivos do primeiro pacote da jarvis:** o `openapi.yaml` do `process`, com uma rota nova.
- **Projetos:** process-bpel (novo, do gerador `lib-java`), process-core, process, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (11):** N14-02, N14-03, N14-05, N14-06, N14-11, N14-12, N14-41, N14-42, N14-43, N14-44, N14-45.
- **Ordem dentro da fatia:** Blocos e recusa; processo; variáveis e WSDL; rota; tela; ADR.
- **Arquivos por camada:**
  - Lib: `packages/process-bpel` (nova, no molde da 20.2), com BlockTree.java, BpelWriter.java, WsdlWriter.java, BpelNames.java e BpelRefusal.java.
  - Núcleo: PC/domain/port/out/BpelFiles.java e PC/application/service/ExportBpel.java (novos), PC/ProcessError.java (os códigos).
  - Aplicação: PA/in/rest/ProcessFilesResource.java (novo na 20.2: `GET .../versions/{version}/bpel`), PA/in/rest/ErrorMapper.java, apps/backend/process/openapi/openapi.yaml, apps/backend/process/serverless.yml.
  - BFF: BFF/process_routes.go.
  - Painel: FE/export-dialog.tsx (novo na 20.2), SH/api/process-files-api.ts (novo na 20.2), SH/api/process-errors.ts.
  - E2E: E2E/process-bpel-export.spec.ts (novo).
  - Testes: `packages/process-bpel/src/test/resources/bpel/` (novo na 20.22; o processo e o WS-BPEL esperado, lado a lado).
- **Observabilidade:** a exportação que não tem mapeamento é uma recusa com motivo, e não um arquivo pela metade.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota.
  - Escreve: `process_bpel_exported` (`INFO`, com as contagens) e `process_bpel_refused` (`WARN`, com os códigos e a contagem); os códigos `bpel_unsound` e `bpel_no_mapping`, com o bloco, o texto e a seção da norma, na tela.
  - Arquivos: PA/in/rest/ProcessFilesResource.java (novo na 20.2), SH/api/process-errors.ts.
  - Prova: teste das duas linhas; teste de cada código com o bloco; e2e da recusa.
  - No fechamento: exportar um processo com mapeamento e um sem, pela tela, no Floci.

| Requisito                      | Prova                                                                                                                                                                                                       |
| ------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N14-02, N14-05, N14-06         | teste: cada processo da colaboração vira um `process`, com nome, namespace, linguagem, `suppressJoinFailure`, `partnerLinks` dos dois papéis; nomes repetidos viram NCName únicos                           |
| N14-03                         | teste: processo com impasse e processo sem sincronização são recusados com `bpel_unsound` e o bloco                                                                                                         |
| N14-11, N14-12, N14-42         | teste: mensagem, conjunto de entrada e de saída viram `wsdl:message`, e interface e operação, `wsdl:portType`, em WSDL 1.1                                                                                  |
| N14-41, N14-43, N14-44, N14-45 | teste: objeto e propriedade viram `variable`; associações viram `toParts` e `fromParts`; atribuição vira `assign`; as funções da Tabela 14.2 viram variáveis, e o argumento que não é texto fixo é recusado |

### 20.23. WS-BPEL: as tarefas, a correlação e o subprocesso

- **Objetivo:** As tarefas de serviço, de envio e de recebimento e a tarefa abstrata saem como a atividade certa do WS-BPEL, com a correlação que o texto manda.
- **Depende de:** 20.22; 8.3 (abstrata), 8.7 (envio e recebimento com mensagem) e 8.8 (serviço com operação).
- **Estimativa:** 8. Conta: quatro tarefas (3), propriedades, apelidos e conjuntos de correlação (3), `scope` do subprocesso e testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpel.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (7):** N14-07, N14-08, N14-09, N14-10, N14-13, N14-14, N14-15.
- **Ordem dentro da fatia:** Tarefas; correlação; escopo.
- **Arquivos por camada:**
  - Lib: `packages/process-bpel/.../ActivityMapping.java` e `CorrelationMapping.java` (novos).
  - Testes: `packages/process-bpel/src/test/resources/bpel/` (novo na 20.22; o processo e o WS-BPEL esperado, lado a lado).
- **Observabilidade:** a recusa diz o bloco e o trecho da norma.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. E a linha `process_bpel_exported` da 20.22.
  - Escreve: o `bpel_no_mapping` para as tarefas que o capítulo não mapeia, com a seção.
  - Arquivos: `packages/process-bpel/src/main/java/dev/processplatform/process/bpel/BpelRefusal.java` (novo na 20.22), SH/api/process-errors.ts.
  - Prova: teste de cada tarefa sem mapeamento.
  - No fechamento: exportar um processo com serviço, envio e recebimento.

| Requisito                      | Prova                                                                                                                                                                                      |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| N14-07, N14-08, N14-09, N14-10 | teste por tarefa, comparando com o resultado esperado da seção 14.1.2; o `receive` do começo tem `createInstance="yes"`                                                                    |
| N14-13, N14-14                 | teste: chave e propriedade viram `property`, `propertyAlias` e `correlationSet`; `initiate` é `join` quando o fluxo de mensagem inicia a conversa e `no` quando participa de uma já aberta |
| N14-15                         | teste: subprocesso vira `scope` com o fluxo dentro                                                                                                                                         |

### 20.24. WS-BPEL: laços, eventos, bordas e tratadores

- **Objetivo:** Laços, repetições, eventos e bordas saem com o tratador certo do WS-BPEL, e a exceção segue o caminho que o desenho mostra.
- **Depende de:** 20.23; 10.3 a 10.7 (laço e multi-instância); B1 a B5, B8 e B9; F4 e F10 da parte 3; I2 e I4; T1, T2, T3 e T7; os subprocessos de evento da parte 11 e a compensação da parte 13, sem desenho ainda.
- **Estimativa:** 21. Conta: laço, contador e multi-instância (4), tratadores do subprocesso de evento (4), eventos do fluxo (4), bordas, com os desvios por `link` (6), casos esperados e testes (3).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpel.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (19):** N14-16, N14-17, N14-18, N14-19, N14-20, N14-21, N14-22, N14-23, N14-24, N14-25, N14-26, N14-27, N14-28, N14-29, N14-30, N14-31, N14-32, N14-33, N14-34.
- **Ordem dentro da fatia:** Laços; tratadores; eventos; bordas.
- **Arquivos por camada:**
  - Lib: `packages/process-bpel/.../LoopMapping.java`, `EventMapping.java`, `HandlerMapping.java` e `BoundaryMapping.java` (novos).
  - Testes: `packages/process-bpel/src/test/resources/bpel/` (novo na 20.22; o processo e o WS-BPEL esperado, lado a lado).
- **Observabilidade:** a recusa diz o bloco e o trecho da norma.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. E a linha `process_bpel_exported` da 20.22.
  - Escreve: o `bpel_no_mapping` para sinal, escalação, condição, link e cancelamento.
  - Arquivos: `packages/process-bpel/src/main/java/dev/processplatform/process/bpel/BpelRefusal.java` (novo na 20.22), SH/api/process-errors.ts.
  - Prova: teste de cada evento sem mapeamento.
  - No fechamento: exportar um processo com borda de erro e laço e ler o resultado ao lado do desenho.

| Requisito                      | Prova                                                                                                                                                               |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N14-16, N14-17, N14-18, N14-19 | teste por subprocesso de evento: `onEvent`, `onAlarm`, `catch` ou `catchAll` e `compensationHandler`, no `scope` certo                                              |
| N14-20, N14-21, N14-22         | teste: `while` ou `repeatUntil` conforme `testBefore`; `loopMaximum` com o contador, nas duas formas; `forEach` em paralelo ou em sequência conforme `isSequential` |
| N14-23, N14-24, N14-25, N14-26 | teste por evento: `receive` com `createInstance`, `receive` ou `invoke`, `wait` com `for` ou `until`, `compensate` ou `compensateScope`                             |
| N14-27, N14-28, N14-29, N14-30 | teste por fim: `empty`, `invoke`, `throw`, `compensate` e `exit`                                                                                                    |
| N14-31, N14-32, N14-33, N14-34 | teste por borda: a que não interrompe, a que interrompe com `link` para a exceção, a de compensação, várias na mesma atividade e o laço dentro do `scope`           |

### 20.25. WS-BPEL: gateways e blocos estruturados

- **Objetivo:** O desenho com decisões, caminhos paralelos e repetição sai com as estruturas do WS-BPEL, e não com desvios soltos.
- **Depende de:** 20.23; os gateways inclusivo e por eventos da parte 7, sem desenho ainda; 6.5 (caminho padrão).
- **Estimativa:** 13. Conta: reconhecer cada padrão de bloco (5), `if`, `pick`, `flow` e `sequence` (3), inclusivo com `link` (2), laço estruturado e testes (3).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpel.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (6):** N14-35, N14-36, N14-37, N14-38, N14-39, N14-40.
- **Ordem dentro da fatia:** Sequência; exclusivo; paralelo; eventos; inclusivo; laço.
- **Arquivos por camada:**
  - Lib: `packages/process-bpel/.../GatewayMapping.java` (novo) e `BlockTree.java` (novo na 20.22).
  - Testes: `packages/process-bpel/src/test/resources/bpel/` (novo na 20.22; o processo e o WS-BPEL esperado, lado a lado).
- **Observabilidade:** a recusa diz o bloco e o trecho da norma.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. E a linha `process_bpel_exported` da 20.22.
  - Escreve: o `bpel_no_mapping` para o gateway complexo.
  - Arquivos: `packages/process-bpel/src/main/java/dev/processplatform/process/bpel/BpelRefusal.java` (novo na 20.22), SH/api/process-errors.ts.
  - Prova: teste dele.
  - No fechamento: exportar um processo com os quatro gateways.

| Requisito                      | Prova                                                                                           |
| ------------------------------ | ----------------------------------------------------------------------------------------------- |
| N14-35, N14-36, N14-38, N14-39 | teste por padrão, com o resultado da seção 14.1.4; a saída padrão vira `else`                   |
| N14-37                         | teste: `flow` com um `link` por caminho, a condição na transição e o nome do `link` como NCName |
| N14-40                         | teste: o laço estruturado vira `while` ou `repeatUntil`, conforme o lugar da decisão            |

### 20.26. WS-BPEL: os cinco padrões estendidos da 14.2

- **Objetivo:** O processo que não cabe nos blocos da 14.1 sai com o mesmo comportamento, pelos padrões que o texto mostra: fins combinados, laço com decisão, laços entrelaçados, laço sem fim e atividade alcançada por dois caminhos.
- **Depende de:** 20.24 e 20.25; D07.
- **Estimativa:** 13. Conta: fins combinados, laço com decisão e laço sem fim (3), processos derivados com mensagem de ida e de volta (6), atividade repetida ou derivada (2), testes (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** process-bpel, process (o conjunto de arquivos ganha os processos derivados).
- **Requisitos da lista (1):** 01:01-511.
- **Requisitos novos (7):** N14-04, N14-46, N14-47, N14-48, N14-49, N14-50, N14-51.
- **Ordem dentro da fatia:** Fins; laços; derivados; atividade repetida.
- **Arquivos por camada:**
  - Lib: `packages/process-bpel/.../ExtendedMapping.java` e `DerivedProcesses.java` (novos).
  - Testes: `packages/process-bpel/src/test/resources/bpel/` (novo na 20.22; o processo e o WS-BPEL esperado, lado a lado).
- **Observabilidade:** a recusa diz o bloco e o trecho da norma.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota. E a linha `process_bpel_exported` da 20.22.
  - Escreve: a contagem de processos derivados, na `process_bpel_exported` e no resumo da tela.
  - Arquivos: `packages/process-bpel/src/main/java/dev/processplatform/process/bpel/BpelRefusal.java` (novo na 20.22), SH/api/process-errors.ts.
  - Prova: teste da contagem.
  - No fechamento: exportar o exemplo da Figura 14.4 e conferir os processos derivados.

| Requisito              | Prova                                                                                                                                                                    |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 01:01-511              | teste: todo elemento e todo padrão do capítulo 14 tem um caso; a lista dos sem mapeamento é a da D07, e o teste falha se um elemento novo não estiver nem num nem noutro |
| N14-04, N14-46         | teste: para cada caso, a ordem das atividades do resultado é a mesma da simulação do processo na plataforma                                                              |
| N14-47, N14-48, N14-50 | teste com os exemplos das seções 14.2.1, 14.2.2 e 14.2.4                                                                                                                 |
| N14-49, N14-51         | teste com os exemplos das seções 14.2.3 e 14.2.5: os processos derivados se chamam e respondem por mensagem                                                              |

### 20.27. A notação do 12.3, elemento por elemento

- **Objetivo:** O que a tela e a impressão desenham para cada elemento e cada combinação de atributos é o que as tabelas da seção 12.3 mostram, com um caso por linha delas.
- **Depende de:** 20.17 a 20.21; 19.4 (marcadores e bordas) e 19.11 a 19.13 (os fechos da notação); D03.
- **Estimativa:** 13. Conta: casos das 28 tabelas (12.8 a 12.35) lidos por um arquivo só (4), conferência da tela e da impressão (4), acertos de forma e de marcador (3), lista dos defeitos das tabelas e nota no ADR 0016 (2).
- **Toca arquivos do primeiro pacote da jarvis:** `model/block-notation.ts` (o texto e o símbolo que divergirem). É a única da parte que mexe nele.
- **Projetos:** contracts, backoffice, backoffice-e2e.
- **Requisitos da lista (0):** nenhum.
- **Requisitos novos (15):** N12-23, N12-24, N12-25, N12-26, N12-27, N12-28, N12-29, N12-30, N12-31, N12-32, N12-33, N12-34, N12-35, N12-36, N7-02.
- **Ordem dentro da fatia:** Casos; atividades; eventos; gateways; dados; colaboração; ligações.
- **Arquivos por camada:**
  - Casos: `packages/contracts/conformance/notation-cases.json` (novo).
  - Painel: FE/model/block-notation.ts, FE/block-symbol.tsx, FE/nodes/, FE/edges/ e o teste `notation-cases.spec.tsx` (novo).
  - Impressão: FE/print/.
  - E2E: E2E/process-notation.spec.ts (novo).
  - Documentação: ADR/0016-react-flow-no-editor-de-processos.md.
- **Observabilidade:** nenhum sinal novo: muda só o que o navegador desenha.
  - Vem sozinho: a `request_completed` do BFF e do `process` (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e as medidas por rota.
  - Escreve: nada: a divergência aparece no teste, com a tabela e a linha.
  - Arquivos: `notation-cases.spec.tsx` (novo).
  - Prova: um caso alterado de propósito que tem de falhar.
  - No fechamento: percorrer no Floci um processo com um elemento de cada tipo, nos dois temas.

| Requisito                              | Prova                                                                                                             |
| -------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| N7-02                                  | teste: a extensão da plataforma muda texto e propriedade, e nunca a forma de evento, atividade e gateway          |
| N12-23, N12-24                         | teste: a forma sai só do tipo e dos atributos, e o rótulo, do nome ou do texto que a tabela manda                 |
| N12-25, N12-26, N12-27, N12-28         | um caso por linha das tabelas de atividade, com os marcadores combinados e o marcador da tarefa global na chamada |
| N12-29, N12-30, N12-31, N12-32, N12-33 | um caso por linha das tabelas de dados, eventos, gateways, artefatos, raias e Pools                               |
| N12-34, N12-35, N12-36                 | um caso por linha das tabelas de coreografia, de conversação e de ligação                                         |

### 20.28. As três sub-classes: Descriptive, Analytic e Common Executable

- **Objetivo:** A página de conformidade mostra as três sub-classes fechadas, elemento por elemento e atributo por atributo, e a frase da plataforma passa a declarar cada uma.
- **Depende de:** 20.1 e 20.17 a 20.21; todos os requisitos das Tabelas 2.1 a 2.4: 89 da Descriptive, 230 com a Analytic e 186 da Common Executable, nas partes 1 a 19.
- **Estimativa:** 5. Conta: um processo de exemplo por sub-classe, que vai, volta e executa (3), acertos do que faltar e a declaração (2).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** contracts, process-bpmn (testes), backoffice.
- **Requisitos da lista (11):** 01:01-015, 01:01-016, 01:01-017, 01:01-018, 01:01-019, 01:01-020, 01:01-021, 01:01-043, 01:01-044, 01:01-140, 01:01-285.
- **Requisitos novos (0):** nenhum.
- **Ordem dentro da fatia:** Descriptive; Analytic; Common Executable.
- **Arquivos por camada:**
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/descriptive.bpmn`, `analytic.bpmn` e `common-executable.bpmn` (novos).
  - Matriz: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1), gerada de novo.
- **Observabilidade:** nenhum sinal novo: a prova é a matriz.
  - Vem sozinho: a entrega da página, na `request_completed` do BFF (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`).
  - Escreve: a frase nova, por sub-classe.
  - Arquivos: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1).
  - Prova: teste que tira a prova de um requisito e confere que a frase volta a "baseado na BPMN 2.0".
  - No fechamento: abrir a página no Floci e importar os três exemplos.

| Requisito                                  | Prova                                                                                                                               |
| ------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-015, 01:01-020                       | teste da matriz: cada elemento e atributo está numa sub-classe ou só na classe completa, e as três são contadas em separado         |
| 01:01-016, 01:01-017, 01:01-018, 01:01-140 | teste: todos os requisitos das Tabelas 2.1 e 2.2 têm prova, e a Analytic inclui a Descriptive; os dois exemplos vão e voltam iguais |
| 01:01-019, 01:01-285                       | teste: o exemplo executável exporta com XML Schema, WSDL e XPath, volta e executa com o mesmo resultado                             |
| 01:01-021, 01:01-043, 01:01-044            | teste da matriz: a sub-classe só fecha com todos os elementos e todos os atributos dela                                             |

### 20.29. Conformidade de modelagem de processo

- **Objetivo:** A plataforma declara a conformidade de modelagem: todos os elementos, a sintaxe, a semântica e os atributos obrigatórios à vista de quem modela.
- **Depende de:** 20.27 e 20.28; todos os requisitos das partes 1 a 17 e 19 que são de modelagem.
- **Estimativa:** 8. Conta: conferência dos atributos obrigatórios na tela, inclusive o id (3), exemplos dos modelos da 7.3 (2), desvios de semântica restantes (2), declaração (1).
- **Toca arquivos do primeiro pacote da jarvis:** a pasta `properties/` do painel, com o id do elemento só para leitura; é a última etapa, depois das partes dela.
- **Projetos:** contracts, backoffice, backoffice-e2e.
- **Requisitos da lista (14):** 01:01-006, 01:01-011, 01:01-012, 01:01-488, 01:01-489, 01:01-492, 01:01-501, 01:01-534, 01:01-535, 01:01-686, 01:01-687, 01:01-732, 04:04-116, 07:07-004.
- **Requisitos novos (0):** nenhum.
- **Ordem dentro da fatia:** Atributos; exemplos; desvios; declaração.
- **Arquivos por camada:**
  - Painel: FE/properties/ (o id do elemento, só para leitura).
  - E2E: E2E/process-required-attributes.spec.ts (novo).
  - Matriz: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1), gerada de novo.
- **Observabilidade:** nenhum sinal novo: a prova é a matriz.
  - Vem sozinho: a entrega da página, na `request_completed` do BFF (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`).
  - Escreve: a frase nova do tipo.
  - Arquivos: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1).
  - Prova: a mesma da 20.28.
  - No fechamento: criar pela tela um processo não executável, um público e um privado, e abrir a página de conformidade.

| Requisito                                             | Prova                                                                                                                                                                                                      |
| ----------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-006, 01:01-011, 01:01-012, 01:01-489, 04:04-116 | teste da matriz: todos os requisitos da seção 2.1 e dos capítulos 8 e 10 têm prova                                                                                                                         |
| 01:01-488, 01:01-501, 01:01-732                       | teste: os desvios que a conferência listou acabaram, com o caso de cada um: prazo que vence sozinho, desvio decidido por condição e junção livre; exceção de erro que interrompe e envelope cheio no envio |
| 01:01-492                                             | teste que percorre os atributos obrigatórios do metamodelo e acha o campo ou o texto de cada um na tela; e2e com o id do elemento                                                                          |
| 01:01-534, 01:01-535                                  | teste da matriz: as duas linhas da Tabela 2.5 têm um caso por elemento, com conversa e correlação (D20)                                                                                                    |
| 01:01-686, 01:01-687                                  | e2e: os três modelos básicos criados pela tela, e um processo não executável de alto nível publicado sem as regras de execução                                                                             |
| 07:07-004                                             | teste por reflexão: toda atividade tem auditoria, monitoramento, categoria, documentação e extensões, na tela e no arquivo                                                                                 |

### 20.30. Conformidade de execução e de WS-BPEL

- **Objetivo:** A plataforma declara a execução e o WS-BPEL: o que entra pelo arquivo executa com a semântica do capítulo 13 e sai no mapeamento do capítulo 14.
- **Depende de:** 20.26 e 20.28; todos os requisitos do capítulo 13 e do metamodelo, nas partes 1 a 17.
- **Estimativa:** 5. Conta: processo importado que executa com cada elemento (2), conferência do capítulo 13 na suíte (2), declaração (1).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** contracts, process-graph (testes), process-bpmn (testes), run-worker (testes).
- **Requisitos da lista (8):** 01:01-007, 01:01-008, 01:01-505, 01:01-507, 01:01-510, 01:01-512, 01:01-539, 01:01-688.
- **Requisitos novos (1):** N14-01.
- **Ordem dentro da fatia:** Importação executada; suíte; declaração.
- **Arquivos por camada:**
  - Suíte: PGT/conformance/ (casos lidos de arquivo BPMN).
  - Matriz: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1), gerada de novo.
- **Observabilidade:** nenhum sinal novo: a prova é a matriz.
  - Vem sozinho: a entrega da página, na `request_completed` do BFF (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`).
  - Escreve: a frase nova dos dois tipos.
  - Arquivos: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1).
  - Prova: a mesma da 20.28.
  - No fechamento: importar um arquivo de outra ferramenta, publicar, executar e exportar em WS-BPEL.

| Requisito                                  | Prova                                                                                                                                       |
| ------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-007, 01:01-505, 01:01-507, 01:01-539 | teste da matriz: todo requisito do capítulo 13 tem caso na suíte ou motivo registrado, e todo elemento do metamodelo tem leitura e execução |
| 01:01-510                                  | e2e: importar um processo com a colaboração definicional, publicar e executar                                                               |
| 01:01-688                                  | e2e: o processo detalhado executável, importado, executa até o fim                                                                          |
| 01:01-008, 01:01-512, N14-01               | teste da matriz: o tipo BPEL só fecha com a execução completa e com todos os requisitos do capítulo 14                                      |

### 20.31. Conformidade de coreografia, a completa e a declaração final

- **Objetivo:** A plataforma declara a conformidade completa: os quatro tipos fechados, com todo tipo de diagrama indo e voltando no arquivo.
- **Depende de:** 20.9, 20.21, 20.29 e 20.30; todos os requisitos das partes 1 a 19.
- **Estimativa:** 5. Conta: um exemplo por tipo de diagrama, que vai e volta (2), conferência da matriz inteira (2), declaração e documentação (1).
- **Toca arquivos do primeiro pacote da jarvis:** nenhum.
- **Projetos:** contracts, process-bpmn (testes), backoffice.
- **Requisitos da lista (9):** 01:01-001, 01:01-003, 01:01-010, 01:01-503, 01:01-504, 01:01-537, 01:01-538, 04:04-001, 05:05-095.
- **Requisitos novos (0):** nenhum.
- **Ordem dentro da fatia:** Exemplos; matriz; declaração.
- **Arquivos por camada:**
  - Testes: `packages/process-bpmn/src/test/resources/bpmn/` (novo na 20.9; processo, colaboração, conversa e coreografia).
  - Matriz: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1), gerada de novo.
  - Documentação: `docs/architecture/overview.md`, apps/frontend/backoffice/README.md.
- **Observabilidade:** nenhum sinal novo: a prova é a matriz.
  - Vem sozinho: a entrega da página, na `request_completed` do BFF (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`).
  - Escreve: a frase final.
  - Arquivos: `packages/contracts/conformance/bpmn-conformance.json` (novo na 20.1).
  - Prova: a mesma da 20.28, para cada tipo.
  - No fechamento: percorrer a página inteira, sem nenhum requisito aberto, e importar os quatro exemplos.

| Requisito                       | Prova                                                                                                                               |
| ------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-001, 01:01-003, 01:01-010 | teste da matriz: os quatro tipos fechados, e a frase "conforme" só com os quatro; a página mostra a prova de cada um                |
| 01:01-503, 01:01-504, 01:01-537 | teste de ida e volta com um exemplo de cada tipo de diagrama, modelo e desenho iguais; e2e da importação e da exportação dos quatro |
| 01:01-538                       | teste da matriz: a linha da notação da Tabela 2.5 aponta para os casos da 20.27                                                     |
| 04:04-001, 05:05-095            | teste da matriz: todos os requisitos dos capítulos 9 e 11 têm prova                                                                 |

## 6. Riscos

1. **O tamanho.** A parte passa de 13 para 306 pontos. O fecho (P6) depende das outras 19, e um atraso em qualquer uma o segura. A base não: por isso ela vai primeiro.
2. **Elemento novo sem forma XML.** As duas sessões criam elementos toda semana. A guarda da 20.2 falha no PR de quem criou, e a mensagem diz o que fazer: a linha na tabela ou o nome na lista de pendentes.
3. **O painel descarta o que não conhece.** Um rascunho importado e salvo por uma versão antiga do painel perde `interchange`. A 20.4 põe o membro nas duas pontas na mesma fatia, e o painel é implantado depois do serviço.
4. **O esquema oficial pode contrariar a forma gravada.** As formas vêm do texto do PDF, que tem defeitos. A 20.9 confere todas quando o pacote chegar; até lá, a D18, a D19 e a D27 dizem de onde cada uma veio.
5. **Leitura de XML na Lambda.** O `process` tem 256 MB e 29 s. A 20.4 mede com o maior arquivo aceito, no Floci, antes de fixar os tetos. Se não couber, a saída é a B da D23.
6. **Dois traçados de linha.** O serviço calcula os pontos na exportação, e o canvas, na tela. Os casos comuns da 20.3 rodam nos dois lados.
7. **Conteúdo hostil.** Entidade externa, expansão, endereço de rede e texto com marcação. As defesas estão na 4.7 e na 4.10, e cada uma tem um arquivo de recusa no conjunto da 20.9.
8. **Vazamento pelo arquivo.** Um processo exportado sai da empresa. O segredo da conexão nunca vai, e a tela de exportar mostra o que vai como extensão antes de baixar.
9. **WS-BPEL sem motor para conferir.** O comportamento igual é provado pela estrutura e pela simulação do processo (D04). Um defeito de forma que só um motor acusaria pode passar.
10. **As partes 7, 11, 12 e 13 sem desenho.** A 20.17, a 20.18, a 20.24 e a 20.25 podem mudar de tamanho quando elas forem desenhadas.

## 7. O que não foi conferido

- **O pacote oficial da OMG (DTC/2010-05-04)** e a licença dele. O site respondeu 403 ao pedido automático em 25/12/2026, e não tentei outro caminho até ele.
- **A igualdade entre os XSD da biblioteca do Camunda e os da OMG**, e se as bibliotecas em Java da D22 guardam o que não conhecem. Conferi só versão e data no Maven Central.
- **A licença dos modelos do grupo de intercâmbio da OMG.** A API do GitHub a mostra como "Other".
- **A memória e o tempo da leitura de XML** na Lambda do `process`, e o `java.xml` no build nativo. Nada foi executado.
- **As regras de outras normas**: que um `xsd:ID` precisa ser NCName, a versão do WSDL que o WS-BPEL 2.0 usa além do que o capítulo 14 escreve, e a sintaxe do WS-BPEL fora dos exemplos dele.
- **As partes 7, 11, 12 e 13**: sem desenho na `main`. Cito o elemento e os atributos do XSD, e não a forma no documento.
- **As fatias 6.2, 16.1, 16.2, 19.1 e 19.3** foram lidas pelos retornos, e não pelo código.
- **O estado de cada requisito das outras partes.** As contas da 5.1 e das sub-classes usam o que as listas da `main` dizem.
- **As figuras do PDF** dos capítulos 12 e 14. O texto extraído embaralha algumas, e a 20.24 e a 20.25 precisam abrir as páginas 478 a 503 antes de escrever os casos.
- **O número da página** de cada linha do Anexo B foi achado por script, pelo texto do PDF; tabela que atravessa página pode ter uma de diferença.
- **O comportamento em execução.** Nenhum teste, build ou tela foi rodado, como o pedido manda.

## Anexo A: os 82 requisitos da lista

Estado na `main` em `1504c5ede`. Atendido é só o que tem o código e o teste citados. "Fecha com" diz a outra parte sem a qual o requisito não fecha, porque é dela o elemento que vai no arquivo ou a conta que a declaração soma; "-" quer dizer que esta parte o fecha sozinha.

| Requisito | Estado   | Tipo      | Elemento                                                                                     | Citação                                                                                                                                                                                                                                                                                                                                                                       | O que falta                                                                                                                                                                                                | Fatia | Fecha com                                                                                           |
| --------- | -------- | --------- | -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----- | --------------------------------------------------------------------------------------------------- |
| 01:01-001 | ausente  | regra     | Conformidade BPMN 2.0 (qualquer tipo)                                                        | `FE/block-symbol.tsx:108` `* O símbolo de um bloco na notação inspirada em BPMN: a forma do elemento com o marcador dentro. É decorativo, porque o`; `FE/model/block-notation.ts:201` ``return `BPMN: ${notation.bpmnName}`;``                                                                                                                                                | Falta tudo o que está aberto nas partes 1 a 19, mais o intercâmbio desta parte. Falta também dizer quem declara, onde e a partir de que prova.                                                             | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-008 | ausente  | regra     | BPEL Process Execution Conformance                                                           | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DocumentReader.java:20` `* Lê o documento do editor do painel ({@code ProcessDocument}, versão 2) para`                                                                                                                                                 | Falta a seção 2.3 inteira: o mapeamento para WS-BPEL (capítulo 14), a execução completa e a importação de Process.                                                                                         | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-010 | ausente  | elemento  | BPMN Complete Conformance                                                                    | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:20` `* Lê o documento do editor do painel ({@code ProcessDocument}, versão 2) para`                                                                                                                                                              | Falta fechar as seções 2.1, 2.2, 2.3 e 2.4: todas as partes de 1 a 19 e, desta, o intercâmbio e o mapeamento para WS-BPEL.                                                                                 | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-503 | ausente  | regra     | Intercâmbio de definições BPMN                                                               | `PD/DocumentReader.java:20` `* Lê o documento do editor do painel ({@code ProcessDocument}, versão 2) para`; `PD/GraphDocument.java:15` `* NOTE: o modelo não guarda apresentação (posição, largura das raias, chave`                                                                                                                                                         | Falta o formato inteiro: o modelo em `definitions` e o desenho em `BPMNDiagram`, com um retângulo por elemento e os pontos de cada linha.                                                                  | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-504 | ausente  | regra     | Metamodelo de Process para portabilidade                                                     | `PG/Graph.java:16` `* sugerida sem número. Posição, tamanho e largura das raias são apresentação`; `FE/model/draft.ts:21` `readonly position: { readonly x: number; readonly y: number };`                                                                                                                                                                                    | A seção citada é a 12.1, do intercâmbio de diagramas (ver o ponto da lista). Falta o metamodelo dela: BPMNDiagram, BPMNPlane, BPMNShape, BPMNEdge, BPMNLabel e BPMNLabelStyle, com os atributos e as...    | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-510 | ausente  | regra     | Process Execution: importação de diagramas de Process                                        | `PA/in/rest/CreateProcessRequest.java:9` `@NotNull JsonNode document) {`; `PG/NodeKind.java:62` `return fromValue(value).orElse(TASK);`                                                                                                                                                                                                                                       | Falta importar um processo em BPMN 2.0, com a colaboração definicional que ele cita, e abri-lo como rascunho no editor.                                                                                    | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-511 | ausente  | elemento  | BPEL Process Execution Conformance                                                           | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DocumentReader.java:20` `* Lê o documento do editor do painel ({@code ProcessDocument}, versão 2) para`                                                                                                                                                 | Falta o mapeamento da seção 14.1, que é a citada (ver o ponto da lista): processo, atividades, eventos, gateways e dados.                                                                                  | 20.26 | partes 2 a 5, 7, 10, 11 e 13, pela 20.24 e pela 20.25                                               |
| 01:01-512 | ausente  | regra     | BPEL: exige Process Execution                                                                | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`; `PG/Semantics.java:29` `public static final Semantics CURRENT = new Semantics(FOURTH_NUMBER);`                                                                                                                                                                           | Falta fechar a conformidade de execução (01:01-007) antes de declarar a de BPEL.                                                                                                                           | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-537 | ausente  | regra     | Table 2.5: importação e exportação de diagramas                                              | `apps/backend/process/openapi/openapi.yaml:1739` `/v1/workspaces/{workspaceId}/processes:`; `FE/editor-toolbar.tsx:171` `label: 'Imprimir',`                                                                                                                                                                                                                                  | Faltam as duas direções, para os quatro tipos de conformidade. A tabela pede importar e exportar também de quem só declara execução (página 42 do PDF), e não só importar, como a seção 2.2.2.             | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 02:02-013 | ausente  | atributo  | Artifact (XML Schema tArtifact)                                                              | `PG/NodeKind.java:30` `ANNOTATION("annotation", "Anotação");`; `PD/DocumentReader.java:89` `return new Node(id, NodeKind.of(textOrNull(node.get("type"))), label,`                                                                                                                                                                                                            | Falta gravar e ler `artifact` como família: no arquivo ela fica à parte dos elementos do fluxo, e aqui a Anotação é um nó.                                                                                 | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-030 | ausente  | atributo  | Association (XML Schema tAssociation)                                                        | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`; `FE/edges/process-edge.tsx:64` `export const edgeTypes = { process: ProcessEdgeView };`                                                                                                                                                                                                  | Falta gravar e ler `association`, com as duas pontas obrigatórias por QName e a direção, `None` quando falta.                                                                                              | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-031 | ausente  | atributo  | Association (XML Schema tAssociationDirection)                                               | `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                                                                                                                                                                                                           | Falta a enumeração `None`, `One` e `Both` no arquivo.                                                                                                                                                      | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-047 | ausente  | atributo  | Group (XML Schema tGroup)                                                                    | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:89` `return new Node(id, NodeKind.of(textOrNull(node.get("type"))), label,`                                                                                                                                                                      | Falta gravar e ler `group` com `categoryValueRef` opcional.                                                                                                                                                | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-056 | ausente  | atributo  | Category (XML Schema tCategory)                                                              | `PG/Declarations.java:12` `public record Declarations(List<ItemDeclaration> itemDefinitions,`; `PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`                                                                                                                                                                           | Falta gravar e ler `category` como elemento raiz, com nome e zero ou mais valores.                                                                                                                         | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-061 | ausente  | atributo  | CategoryValue (XML Schema tCategoryValue)                                                    | `PG/Declarations.java:12` `public record Declarations(List<ItemDeclaration> itemDefinitions,`; `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                                                                                                                                                                                  | Falta gravar e ler `categoryValue`, com o texto opcional, e a referência a ele em cada elemento do fluxo.                                                                                                  | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-071 | ausente  | atributo  | TextAnnotation (XML Schema tTextAnnotation)                                                  | `PG/NodeKind.java:30` `ANNOTATION("annotation", "Anotação");`; `PD/DocumentReader.java:87` `String label = dataPath.member(LABEL).text(data.get(LABEL));`                                                                                                                                                                                                                     | Falta gravar e ler `textAnnotation`, com `text` de zero a um e `textFormat`.                                                                                                                               | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-072 | ausente  | atributo  | TextAnnotation.text (XML Schema tText)                                                       | `PD/DocumentReader.java:87` `String label = dataPath.member(LABEL).text(data.get(LABEL));`; `FE/properties/block-properties.tsx:134` `value={node.data.label}`                                                                                                                                                                                                                | Falta aceitar no `text` conteúdo misto, com um elemento de qualquer namespace, e devolvê-lo na exportação.                                                                                                 | 20.11 | parte 19: a 19.5, a 19.6, a 19.7, a 19.8 e a 19.9                                                   |
| 02:02-130 | ausente  | atributo  | CorrelationKey (XML Schema tCorrelationKey)                                                  | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`                                                                                                                                                        | Falta gravar e ler `correlationKey`, com a lista de propriedades e o nome.                                                                                                                                 | 20.13 | parte 1: a F5, a F6 e a F9; parte 14: a 14.2; parte 16: a 16.2, já feita; parte 17: a 17.6          |
| 02:02-131 | ausente  | atributo  | CorrelationProperty (XML Schema tCorrelationProperty)                                        | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`                                                                                                                                                        | Falta gravar e ler `correlationProperty` como elemento raiz, com o tipo por QName e uma ou mais expressões de extração.                                                                                    | 20.13 | parte 1: a F5, a F6 e a F9; parte 14: a 14.2; parte 16: a 16.2, já feita; parte 17: a 17.6          |
| 02:02-132 | ausente  | atributo  | CorrelationPropertyBinding (XML Schema tCorrelationPropertyBinding)                          | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`                                                                                                                                                        | Falta gravar e ler `correlationPropertyBinding`, com o caminho do dado e a propriedade, os dois obrigatórios.                                                                                              | 20.13 | parte 1: a F5, a F6 e a F9; parte 14: a 14.2; parte 16: a 16.2, já feita; parte 17: a 17.6          |
| 02:02-133 | ausente  | atributo  | CorrelationPropertyRetrievalExpression (XML Schema)                                          | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`                                                                                                                                                        | Falta gravar e ler a expressão de extração, com o caminho na mensagem e a mensagem, os dois obrigatórios.                                                                                                  | 20.13 | parte 1: a F5, a F6 e a F9; parte 14: a 14.2; parte 16: a 16.2, já feita; parte 17: a 17.6          |
| 02:02-134 | ausente  | atributo  | CorrelationSubscription (XML Schema tCorrelationSubscription)                                | `ADR/0057-eventos-mensagens-sinais-erros-e-escalacoes.md:76` `O que segue está decidido e não existe no código.`; `PD/DeclarationReader.java:61` `ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);`                                                                                                                                                        | Falta gravar e ler `correlationSubscription` dentro do processo, com a chave e os vínculos.                                                                                                                | 20.13 | parte 1: a F5, a F6 e a F9; parte 14: a 14.2; parte 16: a 16.2, já feita; parte 17: a 17.6          |
| 03:03-015 | ausente  | atributo  | FormalExpression.body (no intercâmbio XML)                                                   | `PG/Branch.java:12` `public record Branch(String id, String label, String condition,`; `PG/ActivityType.java:20` `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                                                                  | Falta gravar o corpo da expressão como conteúdo do elemento e lê-lo de volta, inclusive quando vem em CDATA ou com espaços.                                                                                | 20.14 | parte 14: da 14.1 à 14.10, a 14.13 e a 14.14                                                        |
| 03:03-016 | ausente  | atributo  | FormalExpression (exemplo XML)                                                               | `PG/Branch.java:12` `public record Branch(String id, String label, String condition,`; `PG/ItemDeclaration.java:19` `public record ItemDeclaration(String id, Kind kind, boolean collection,`                                                                                                                                                                                 | Falta escrever o tipo de retorno pelo atributo do XSD e aceitar também o elemento filho do exemplo.                                                                                                        | 20.14 | parte 14: da 14.1 à 14.10, a 14.13 e a 14.14                                                        |
| 04:04-001 | ausente  | regra     | Capítulo 9 Collaboration: conformidade                                                       | `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                     | Falta o capítulo inteiro: colaboração, participante, Pool, fluxo de mensagem, conversas e correlação.                                                                                                      | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 04:04-005 | ausente  | regra     | Collaboration (contenção)                                                                    | `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`; `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`                                                                                                                                                            | Falta a colaboração e, com ela, o contêiner que a guarda ao lado dos processos no arquivo.                                                                                                                 | 20.19 | parte 16: a 16.2, já feita, a 16.3, a 16.6, a 16.7 e da 16.9 à 16.12                                |
| 04:04-120 | ausente  | regra     | Process: contenção                                                                           | `PG/Declarations.java:7` `* As definições do processo, o que o {@code Definitions} do BPMN contém além`; `PD/DocumentReader.java:49` `.withDeclarations(DeclarationReader.read(document.get("declarations"),`                                                                                                                                                                 | Falta o contêiner com identidade e com vários elementos raiz: é o que o arquivo de troca pede.                                                                                                             | 20.2  | -                                                                                                   |
| 05:05-095 | ausente  | regra     | Choreography: conformidade                                                                   | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:47` `return level(graphPath.object(document.get("graph")), graphPath)`                                                                                                                                                                           | Falta o capítulo 11 inteiro, que é da parte 18. A dispensa para as conformidades de processo não pede nada.                                                                                                | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-003 | parcial  | elemento  | Quatro tipos de conformidade                                                                 | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:20` `* Lê o documento do editor do painel ({@code ProcessDocument}, versão 2) para`                                                                                                                                                              | Nenhum dos quatro tipos está completo. O de BPEL e o de coreografia não começaram.                                                                                                                         | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-006 | parcial  | regra     | Process Modeling Conformance                                                                 | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                                                                                                           | Falta a colaboração, as conversas, os dados, boa parte dos eventos e dos gateways e o intercâmbio, que a Tabela 2.5 também pede daqui.                                                                     | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-007 | parcial  | regra     | Process Execution Conformance                                                                | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`; `PG/RunSettle.java:67` `private static void arrive(RunFlow flow, RunPlace place) {`                                                                                                                                                                                      | Falta o resto do capítulo 13, o ciclo de vida das outras atividades e a importação do processo com a colaboração definicional.                                                                             | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-011 | parcial  | regra     | Process Modeling: pacotes core                                                               | `PG/Declarations.java:12` `public record Declarations(List<ItemDeclaration> itemDefinitions,`; `PG/BaseElement.java:15` `public interface BaseElement {`                                                                                                                                                                                                                      | Faltam Definitions e Import com os atributos deles, Message, Interface e Operation, correlação, Resource, os artefatos e o registro de elemento em nós, ligações e raias.                                  | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-012 | parcial  | regra     | Process Modeling: Process diagrams                                                           | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PC/domain/model/GraphValidator.java:59` `public List<ValidationIssue> validate(Graph graph,`                                                                                                                                                                            | Faltam os dados, parte da interação humana e muitos tipos de evento, de gateway e de atividade.                                                                                                            | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-015 | parcial  | elemento  | Sub-classes de conformidade de Process Modeling                                              | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PGT/conformance/ConformanceCases.java:17` `static List<ConformanceCase> all() {`                                                                                                                                                                                        | Falta completar cada sub-classe. A mais perto é a Descriptive.                                                                                                                                             | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-016 | parcial  | elemento  | Sub-classe Descriptive                                                                       | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Edge.java:15` `public record Edge(String id, String source, String sourcePort,`                                                                                                                                                                                      | Faltam Pool, fluxo de mensagem, Data Object, depósito, associação, grupo, Fim de mensagem e de término, Início de mensagem e de tempo com definição, sub-raia, subprocesso expandido e documentação em...  | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-017 | parcial  | elemento  | Sub-classe Analytic                                                                          | `PG/NodeTypes.java:81` `private static final List<EventDefinition.Type> ENDING_DEFINITIONS = List`; `FE/model/event-notation.ts:48` `error: { marker: 'error', bpmnName: 'Evento de fim de erro' },`                                                                                                                                                                          | Faltam, além da Descriptive, o gateway por eventos, o Início por sinal e por condição, os eventos de mensagem, de condição e de link, a borda de tempo que vence sozinha, o recebimento como tarefa e...   | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-018 | parcial  | regra     | Sub-classes Descriptive e Analytic                                                           | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `FE/model/blocks.ts:130` `export type BlockData = {`                                                                                                                                                                                                                     | Faltam os elementos visíveis que as Tabelas 2.1 e 2.2 pedem e que nenhuma fatia entregou ainda.                                                                                                            | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-019 | parcial  | elemento  | Sub-classe Common Executable                                                                 | `PG/Declarations.java:20` `public static final String TYPE_LANGUAGE = "https://json-schema.org/draft/2020-12/schema";`; `PG/ErrorDeclaration.java:16` `public record ErrorDeclaration(String id, String name, String errorCode,`                                                                                                                                              | Faltam XML Schema, WSDL e XPath, que a sub-classe obriga, e a Operation, a Message, o Resource, a especificação de entrada e saída, o Fim de mensagem e de término e o gateway por eventos.                | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-020 | parcial  | regra     | Elementos fora das sub-classes                                                               | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`                                                                                                                                                                 | Faltam transação, compensação como evento, gateway complexo, subprocesso de evento e ad hoc, tarefas globais, conversas e os atributos que as tabelas não listam.                                          | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-021 | parcial  | elemento  | Elementos de diagramas Collaboration e Process                                               | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PD/DocumentReader.java:45` `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`                                                                                                                                                                     | Falta o resto do conjunto. De Collaboration não há nada.                                                                                                                                                   | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-043 | parcial  | regra     | Sub-classe: elementos                                                                        | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PGT/conformance/ConformanceCases.java:17` `static List<ConformanceCase> all() {`                                                                                                                                                                                        | Faltam elementos em cada uma: 15 dos 24 da Descriptive, todos os 33 que a Analytic acrescenta e 18 dos 22 da Common Executable, pelas listas da `main`.                                                    | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-044 | parcial  | regra     | Sub-classe: atributos                                                                        | `FE/model/blocks.ts:130` `export type BlockData = {`; `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`                                                                                                                                                                                                                           | Faltam atributos nos outros 81.                                                                                                                                                                            | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-140 | parcial  | elemento  | Sub-classe Analytic (composição)                                                             | `PG/NodeTypes.java:81` `private static final List<EventDefinition.Type> ENDING_DEFINITIONS = List`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                       | Falta o mesmo do 01:01-016 e do 01:01-017, somados.                                                                                                                                                        | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-285 | parcial  | elemento  | Sub-classe Common Executable (finalidade)                                                    | `FE/model/document.ts:14` `export const DOCUMENT_VERSION = 2;`; `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`                                                                                                                                                                                                           | Falta emitir o modelo executável em BPMN: o XML com XML Schema, WSDL e XPath, que a sub-classe obriga (linhas 1457 a 1459).                                                                                | 20.28 | os requisitos das Tabelas 2.1 a 2.4, nas partes 1 a 19                                              |
| 01:01-488 | parcial  | regra     | Interpretação semântica do diagrama                                                          | `RW/adapters/in/engine/InterpreterWorkflow.java:856` `new RunEvent.DeadlineReached(step.step(), step.token(), null));`; `PG/RunStep.java:283` `return Boolean.TRUE.equals(node.data().flag(NodeField.AUTOMATIC));`                                                                                                                                                            | Três desvios continuam: o prazo da borda não vence sozinho; o desvio sem a marca de automático espera a escolha de uma pessoa; e as junções exigem um par.                                                 | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-489 | parcial  | regra     | Semântica do capítulo 10 na Process Modeling Conformance                                     | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`; `PG/RunSettle.java:67` `private static void arrive(RunFlow flow, RunPlace place) {`                                                                                                                                                                                      | Falta a semântica dos elementos que não existem e o que falta nos que existem.                                                                                                                             | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-492 | parcial  | regra     | Atributos obrigatórios: criar e ver                                                          | `FE/definitions/item-card.tsx:118` `value={item.id}`; `FE/properties/block-fields.tsx:264` `const fields = FIELDS_BY_KIND[kindOf(node)].filter((field) =>`                                                                                                                                                                                                                    | Falta mostrar o id de todo elemento, que é a referência no arquivo de troca, e criar e ver os atributos obrigatórios dos elementos que ainda não existem.                                                  | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-501 | parcial  | regra     | Recurso opcional implementado                                                                | `PC/domain/model/EventRules.java:155` `return List.of(nodeIssue("non-interrupting-error-exception", node,`; `FE/model/event-notation.ts:116` `adapted: type === 'error' && !interrupting,`                                                                                                                                                                                    | Restam dois desvios: a exceção de erro que não interrompe, quando ninguém declara o erro, e o envelope do envio, que devia ser cheio.                                                                      | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-505 | parcial  | regra     | Process Execution: semântica operacional e ciclo de vida de Activity                         | `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/ActivityState.java:9` `public enum ActivityState {`; `PG/RunToken.java:21` `* Parou num fim cujo erro nenhuma borda capturou; uma pessoa confirma o`                                                                                                                                         | Falta o ciclo da seção 13.2.2 em toda atividade: pronta, ativa, concluindo, concluída, falhando, falhou, terminando, terminada, retirada, compensando e compensada.                                        | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-507 | parcial  | regra     | Process Execution: metamodelo                                                                | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                                                                                                                 | Falta ligar cada elemento do modelo a um elemento do metamodelo e o que falta deles. O material tem 120 classes concretas no `bpmn.json`.                                                                  | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-534 | parcial  | regra     | Table 2.5: tipos de diagrama com representação visual                                        | `FE/model/document.ts:17` `export interface ProcessDocument<`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                                                            | Faltam o diagrama de colaboração, o de conversas e o de coreografia.                                                                                                                                       | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-535 | parcial  | regra     | Table 2.5: elementos a suportar (Process Modeling)                                           | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                                                                                          | Faltam Pool, Data Object, Message, Group, associações, fluxo de mensagem, os outros tipos de evento, o gateway por eventos e o complexo, e os marcadores de atividade. A conversa e a correlação entram... | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-538 | parcial  | regra     | Table 2.5: sintaxe e semântica gráficas                                                      | `FE/block-symbol.tsx:108` `* O símbolo de um bloco na notação inspirada em BPMN: a forma do elemento com o marcador dentro. É decorativo, porque o`; `PG/RunSettle.java:67` `private static void arrive(RunFlow flow, RunPlace place) {`                                                                                                                                      | Faltam as formas e os marcadores do BPMN no canvas e a notação de colaboração, de conversa e de coreografia.                                                                                               | 20.31 | todos os requisitos das partes 1 a 19                                                               |
| 01:01-539 | parcial  | regra     | Table 2.5: semântica de execução                                                             | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`; `PG/Semantics.java:29` `public static final Semantics CURRENT = new Semantics(FOURTH_NUMBER);`                                                                                                                                                                           | Falta o resto do capítulo 13 e, para a coreografia, decidir o que é executar uma.                                                                                                                          | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-686 | parcial  | elemento  | Três modelos básicos de processo                                                             | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`; `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`                                                                                                                                                            | Falta o tipo do processo, a marca de executável, o processo público e a coreografia.                                                                                                                       | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-687 | parcial  | elemento  | Exemplo de modelo: Atividades de Process de alto nível não executável (não é decomposição... | `PG/NodeKind.java:11` `TASK("task", "Etapa"),`; `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`                                                                                                                                                                                                            | Falta a marca de não executável, que dispensa as regras de execução na publicação.                                                                                                                         | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 01:01-688 | parcial  | elemento  | Exemplo de modelo: Process de negócio detalhado executável                                   | `PC/domain/model/GraphValidator.java:59` `public List<ValidationIssue> validate(Graph graph,`; `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`                                                                                                                                                                            | Falta executar o resto dos elementos.                                                                                                                                                                      | 20.30 | os requisitos do capítulo 13, nas partes 1 a 17                                                     |
| 01:01-732 | parcial  | regra     | Conformidade estrutural e interpretação                                                      | `PC/domain/model/ConnectionProblem.java:28` `INPUT_TAKEN("o bloco de destino aceita uma só entrada; para reunir "`; `PG/RunSettle.java:67` `private static void arrive(RunFlow flow, RunPlace place) {`                                                                                                                                                                       | Faltam as ligações que dependem de elementos ausentes, como o fluxo de mensagem, a associação e a de dados, e as regras de sequência que a plataforma aperta mais do que o BPMN.                           | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 04:04-116 | parcial  | regra     | Capítulo 10 Process: conformidade                                                            | `PG/Graph.java:19` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,`; `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                           | Falta o resto do capítulo: elementos, atributos, semântica e notação.                                                                                                                                      | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 04:04-123 | parcial  | regra     | Process: reuso entre Definitions                                                             | `PG/CalledProcess.java:9` `public record CalledProcess(String definitionId, String name, int version) {`; `apps/backend/process/openapi/openapi.yaml:2308` `/v1/workspaces/{workspaceId}/processes/{processId}/duplicates:`                                                                                                                                                   | Falta usar um processo em outro conjunto de definições: exportar, importar em outro espaço e citar por QName um processo de outro arquivo.                                                                 | 20.18 | parte 9: os papéis da tarefa global, pela 20.15; parte 12: o elemento chamável e as tarefas globais |
| 07:07-004 | parcial  | atributo  | Activity (herança)                                                                           | `PG/Node.java:13` `public record Node(String id, NodeKind kind, String label, String laneId,`; `PG/NodeField.java:15` `public enum NodeField {`                                                                                                                                                                                                                               | Faltam no bloco a auditoria, o monitoramento e a categoria, que vêm de FlowElement, e a documentação e as extensões, que vêm de BaseElement.                                                               | 20.29 | os requisitos de modelagem das partes 1 a 17 e 19                                                   |
| 07:07-157 | parcial  | semantica | UserTask (implantação independente do rendering)                                             | `PG/NodeTypes.java:151` `return attended(NodeKind.HUMAN_TASK, OutputMode.SINGLE,`; `PG/Assignee.java:17` `public record Assignee(String kind, String id) {`                                                                                                                                                                                                                   | Falta receber uma tarefa com `renderings` que a plataforma não conhece, guardá-los e executá-la com o formulário de sempre.                                                                                | 20.15 | parte 9: a 9.3, a 9.4, a 9.6 e a 9.8; parte 14: a 14.13, pela 20.14; parte 15: a F11                |
| 07:07-165 | parcial  | elemento  | Exemplo: atribuições de recurso fora do diagrama                                             | `PG/Assignee.java:17` `public record Assignee(String kind, String id) {`; `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/TaskCandidates.java:19` `public record TaskCandidates(List<TaskAssignee> assignees) {`                                                                                                                             | Falta declarar o Resource e as atribuições e gravá-los no XML do processo, sem mostrá-los no diagrama.                                                                                                     | 20.15 | parte 9: a 9.3, a 9.4, a 9.6 e a 9.8; parte 14: a 14.13, pela 20.14; parte 15: a F11                |
| 01:01-002 | parcial  | regra     | Conformidade parcial                                                                         | `FE/block-symbol.tsx:108` `* O símbolo de um bloco na notação inspirada em BPMN: a forma do elemento com o marcador dentro. É decorativo, porque o`; `FE/model/block-notation.ts:201` ``return `BPMN: ${notation.bpmnName}`;``                                                                                                                                                | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-004 | parcial  | regra     | Process Modeling x Choreography Modeling                                                     | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-005 | parcial  | regra     | Process Execution Conformance (independência)                                                | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-045 | parcial  | regra     | Sub-classe: atributos não mencionados                                                        | `FE/model/blocks.ts:130` `export type BlockData = {`                                                                                                                                                                                                                                                                                                                          | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-486 | parcial  | regra     | Convenção de marcação das especificações estruturais                                         | `FE/model/blocks.ts:130` `export type BlockData = {`                                                                                                                                                                                                                                                                                                                          | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-490 | parcial  | regra     | Semântica de execução fora da Process Modeling Conformance                                   | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-491 | parcial  | regra     | Classes de atributos                                                                         | `FE/model/blocks.ts:130` `export type BlockData = {`                                                                                                                                                                                                                                                                                                                          | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-498 | parcial  | regra     | Elementos não normativos ou informativos                                                     | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-499 | parcial  | regra     | Tipos de opcionalidade                                                                       | `FE/model/blocks.ts:130` `export type BlockData = {`                                                                                                                                                                                                                                                                                                                          | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-500 | parcial  | regra     | Suporte opcional                                                                             | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-506 | parcial  | regra     | Process Execution: elementos não operacionais                                                | `PG/Interpreter.java:85` `case RunEvent.Raise raise -> RunActions.raise(target, raise.exception(),`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-508 | parcial  | regra     | Process Execution: Choreography fora                                                         | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-509 | parcial  | regra     | Process Execution: notação gráfica livre                                                     | `FE/block-symbol.tsx:108` `* O símbolo de um bloco na notação inspirada em BPMN: a forma do elemento com o marcador dentro. É decorativo, porque o`                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-513 | parcial  | regra     | BPEL: Choreography e Modeling fora                                                           | `PG/NodeKind.java:6` `* Os 21 tipos de nó do editor de processos, com o nome que o documento grava`                                                                                                                                                                                                                                                                           | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-540 | parcial  | regra     | Palavras-chave de nível (RFC 2119)                                                           | `FE/model/blocks.ts:130` `export type BlockData = {`                                                                                                                                                                                                                                                                                                                          | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 01:01-689 | atendido | elemento  | Exemplo de modelo: Process de negócio as-is (antigo)                                         | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`; `PG/NodeKind.java:11` `TASK("task", "Etapa"),`; `E2E/process-catalog.spec.ts:52` `test('cria um processo novo, renomeia e descreve', async ({`                                                                                                            | Nada: código e teste no commit                                                                                                                                                                             | 20.1  | -                                                                                                   |
| 01:01-690 | atendido | elemento  | Exemplo de modelo: Process de negócio to-be (novo)                                           | `PC/application/service/DuplicateProcess.java:29` `public final class DuplicateProcess {`; `apps/backend/process/openapi/openapi.yaml:2308` `/v1/workspaces/{workspaceId}/processes/{processId}/duplicates:`; `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/ProcessesResourceTest.java:193` `void duplicatesTheProcessWithTheCopyName() {` | Nada: código e teste no commit                                                                                                                                                                             | 20.1  | -                                                                                                   |
| 01:01-698 | parcial  | regra     | Combinação de sub-modelos                                                                    | `PC/domain/model/ProcessDefinition.java:24` `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`                                                                                                                                                                                                                                                            | Só a prova: nenhum teste diz o que a plataforma faz com esta regra (D21)                                                                                                                                   | 20.1  | -                                                                                                   |
| 07:07-198 | atendido | regra     | Token (conceito teórico)                                                                     | `PG/RunFlow.java:219` `RunToken token = new RunToken("token-" + nextToken, place.ref(), state);`; `PGT/domain/model/InterpreterTest.java:34` `assertEquals(List.of(new RunToken("token-1", "t",`                                                                                                                                                                              | Nada: código e teste no commit                                                                                                                                                                             | 20.1  | -                                                                                                   |

## Anexo B: os requisitos que nenhuma lista tem

São 138, para a D01. O número é provisório: se entrarem, ganham o id das listas. "Definição" é o texto que diz o que o elemento é, sem palavra de obrigação; os exemplos também estão nela.

| Requisito | Seção    | Nível     | O que pede                                                                                         | Linha da especificação                                                                             | Página | Estado  | Fatia |
| --------- | -------- | --------- | -------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- | -----: | ------- | ----- |
| N7-01     | 7.6      | MUST      | Uma extensão não contradiz a semântica de nenhum elemento da BPMN                                  | L3350 `MUST NOT contradict the semantics of any BPMN element. In addition, while extensible,`      |     74 | ausente | 20.6  |
| N7-02     | 7.6      | MUST      | O desenho com extensão mantém a aparência dos elementos da norma, para quem lê a BPMN reconhecer   | L3352 `Thus the footprint of the basic flow elements (Events, Activities, and Gateways) MUST NOT`  |     74 | parcial | 20.27 |
| N7-03     | 7.6      | MUST      | A extensão marcada como obrigatória tem de ser entendida por quem recebe o arquivo                 | L3355 `declare extensions). If a mandatory extension is used, a compliant implementation MUST`     |     74 | ausente | 20.6  |
| N7-04     | 7.6      | MAY       | A extensão opcional pode ser ignorada por quem não a entende                                       | L3356 `optional extension is used, a compliant implementation MAY ignore the extension.`           |     74 | ausente | 20.6  |
| N8-01     | 8.1.1    | definição | Definitions é o objeto de fora de todo conteúdo BPMN e define o escopo e o namespace dos elementos | L3550 `The Definitions class is the outermost containing object for all BPMN elements. It`         |     81 | ausente | 20.2  |
| N8-02     | 8.1.1    | definição | Definitions.name                                                                                   | L3571 `name: string The name of the Definition.`                                                   |     83 | ausente | 20.2  |
| N8-03     | 8.1.1    | definição | Definitions.targetNamespace, o namespace dos elementos do arquivo                                  | L3573 `targetNamespace: string This attribute identifies the namespace associated with the`        |     83 | ausente | 20.2  |
| N8-04     | 8.1.1    | definição | Definitions.expressionLanguage, com XPath 1.0 como padrão, e a troca em cada expressão             | L3576 `expressionLanguage: string [0..1] This attribute identifies the formal Expression`          |     83 | ausente | 20.14 |
| N8-05     | 8.1.1    | definição | Definitions.typeLanguage, com XML Schema como padrão, e a troca em cada ItemDefinition             | L3582 `typeLanguage: string [0..1] This attribute identifies the type system used by the`          |     83 | parcial | 20.14 |
| N8-06     | 8.1.1    | definição | Definitions.rootElements: os elementos raiz, reutilizáveis e citáveis                              | L3587 `rootElements: RootElement [0..*] This attribute lists the root elements that are at the`    |     83 | parcial | 20.7  |
| N8-07     | 8.1.1    | definição | Definitions.diagrams: os BPMNDiagram do arquivo                                                    | L3591 `diagrams: BPMNDiagram [0..*] This attribute lists the BPMNDiagrams that are contained`      |     83 | ausente | 20.3  |
| N8-08     | 8.1.1    | definição | Definitions.imports: as definições de fora que o arquivo usa                                       | L3595 `imports: Import [0..*] This attribute is used to import externally defined elements and`    |     83 | ausente | 20.8  |
| N8-09     | 8.1.1    | definição | Definitions.extensions: as extensões além do atributo e do elemento                                | L3598 `extensions: Extension [0..*] This attribute identifies extensions beyond the attributes`    |     83 | ausente | 20.6  |
| N8-10     | 8.1.1    | definição | Definitions.relationships: as relações com artefatos de fora                                       | L3602 `relationships: Relationship [0..*] This attribute enables the extension and integration`    |     83 | ausente | 20.6  |
| N8-11     | 8.1.1    | definição | Definitions.exporter e exporterVersion: a ferramenta e a versão que gravaram o arquivo             | L3605 `exporter: string [0..1] This attribute identifies the tool that is exporting the bpmn`      |     83 | ausente | 20.2  |
| N8-12     | 8.1.2    | definição | Import cita um elemento de fora, que precisa ter namespace                                         | L3614 `Definitions or non-BPMN elements. Imports MUST be explicitly defined.`                      |     83 | ausente | 20.8  |
| N8-13     | 8.1.2    | MUST      | Import aceita XML Schema 1.0, WSDL 2.0 e BPMN 2.0                                                  | L3632 `Importing Xml Schema 1.0, WSDL 2.0 and BPMN 2.0 types MUST be supported.`                   |     84 | ausente | 20.12 |
| N8-14     | 8.1.2    | definição | Import.location, o endereço do que foi importado                                                   | L3634 `location: string [0..1] Identifies the location of the imported element.`                   |     84 | ausente | 20.8  |
| N8-15     | 8.1.2    | definição | Import.namespace do que foi importado                                                              | L3636 `namespace: string Identifies the namespace of the imported element.`                        |     84 | ausente | 20.8  |
| N8-16     | 8.2.1    | definição | BaseElement.id: único no escopo e obrigatório no elemento que outro cita                           | L3704 `id: string This attribute is used to uniquely identify BPMN elements. The id is`            |     86 | parcial | 20.2  |
| N8-17     | 8.2.1    | definição | BaseElement.documentation: zero ou mais textos em qualquer elemento                                | L3709 `documentation: This attribute is used to annotate the BPMN element, such as descriptions`   |     86 | parcial | 20.6  |
| N8-18     | 8.2.1    | definição | BaseElement.extensionDefinitions e extensionValues em qualquer elemento                            | L3712 `extensionDefinitions: This attribute is used to attach additional attributes and`           |     86 | ausente | 20.6  |
| N8-19     | 8.2.2    | definição | Documentation.textFormat em formato MIME, com text/plain como padrão                               | L3739 `textFormat: string This attribute identifies the format of the text. It MUST follow the`    |     86 | ausente | 20.6  |
| N8-20     | 8.2.2    | definição | No XML, o texto da Documentation é o conteúdo do elemento, com marcação permitida                  | L3743 `In the BPMN schema, the tDocumentation complexType does not contain a text attribute or`    |     86 | ausente | 20.6  |
| N8-21     | 8.2.3    | definição | Extension.mustUnderstand e a definição que ela liga                                                | L3808 `mustUnderstand: boolean This flag defines if the semantics defined by the extension`        |     88 | ausente | 20.6  |
| N8-22     | 8.2.3    | definição | ExtensionDefinition: o nome e os atributos do grupo                                                | L3831 `name: string The name of the extension. This is used as a namespace to`                     |     89 | ausente | 20.6  |
| N8-23     | 8.2.3    | definição | ExtensionAttributeDefinition: nome, tipo e se é referência                                         | L3848 `name: string The name of the extension attribute.`                                          |     89 | ausente | 20.6  |
| N8-24     | 8.2.3    | definição | ExtensionAttributeValue: o valor, contido ou citado                                                | L3865 `value: [Element [0..1] The contained attribute value, used when the associated`             |     89 | ausente | 20.6  |
| N8-25     | 8.2.3    | definição | No XML, a extensão é do XML Schema: atributo de outro namespace e extensionElements                | L3886 `<xsd:element name="extension" type="tExtension"/>`                                          |     90 | ausente | 20.6  |
| N8-26     | 8.2.4    | definição | Relationship.type, o nome do tipo da relação                                                       | L4001 `type: string The descriptive name of the element.`                                          |     93 | ausente | 20.6  |
| N8-27     | 8.2.4    | definição | Relationship.direction: None, Forward, Backward ou Both                                            | L4003 `direction: RelationshipDirection This attribute specifies the direction of the`             |     93 | ausente | 20.6  |
| N8-28     | 8.2.4    | definição | Relationship.sources e targets, com um ou mais elementos de cada lado                              | L4006 `sources: [Element [1..*] This association defines artifacts that are augmented by the`      |     93 | ausente | 20.6  |
| N12-01    | 12.1.1   | definição | O intercâmbio leva só o que muda o sentido; cor e estilo ficam fora                                | L16899 `BPMN DI does not address or define the interchange of color information. The use of`       |    397 | ausente | 20.3  |
| N12-02    | 12.1.2   | definição | O desenho viaja em XMI ou em XML, conforme o XML Schema da norma                                   | L16908 `As such, its instances can be serialized and interchanged using XMI. BPMN DI is also`      |    397 | ausente | 20.3  |
| N12-03    | 12.1.2   | definição | Vários diagramas do mesmo modelo, cada um com uma parte dele                                       | L16925 `Multiple BPMN diagrams can be exchanged referencing model elements from the same BPMN`     |    397 | ausente | 20.5  |
| N12-04    | 12.2.1   | MUST      | Cada BPMNShape e cada BPMNEdge cita exatamente um elemento do modelo                               | L16954 `BPMNPlane, BPMNShape, and BPMNEdge MUST reference exactly one abstract syntax BPMN`        |    398 | ausente | 20.3  |
| N12-05    | 12.2.1   | NOT       | Um elemento não aparece mais de uma vez no mesmo diagrama                                          | L16963 `Multiple depictions of a specific BPMN element in a single diagram is NOT allowed, except` |    398 | ausente | 20.3  |
| N12-06    | 12.2.1   | MUST      | A ordem no arquivo é a ordem das camadas no desenho                                                | L16974 `MUST order all BPMNShape(s) and BPMNEdge(s) such that the desired depiction can be`        |    398 | ausente | 20.3  |
| N12-07    | 12.2.3.1 | definição | BPMNDiagram: um plano, os estilos de rótulo, nome, documentação e resolução                        | L17008 `12.2.3.1 BPMNDiagram [Class]`                                                              |    400 | ausente | 20.3  |
| N12-08    | 12.2.3.2 | definição | BPMNPlane: cita o Process, o Sub-Process, a Collaboration ou a Choreography desenhada              | L17050 `12.2.3.2 BPMNPlane [Class]`                                                                |    401 | ausente | 20.3  |
| N12-09    | 12.2.3.3 | definição | BPMNShape com limites absolutos no plano e sem rotação                                             | L17094 `12.2.3.3 BPMNShape [Class]`                                                                |    402 | ausente | 20.3  |
| N12-10    | 12.2.3.3 | definição | BPMNShape.isHorizontal, em Pool e Lane                                                             | L17129 `• + isHorizontal : Boolean [0..1]`                                                         |    402 | ausente | 20.17 |
| N12-11    | 12.2.3.3 | definição | BPMNShape.isExpanded, em SubProcess, AdHocSubProcess, Transaction, SubChoreography e chamadas      | L17134 `• + isExpanded : Boolean [0..1]`                                                           |    403 | ausente | 20.3  |
| N12-12    | 12.2.3.3 | definição | BPMNShape.isMarkerVisible, no Exclusive Gateway                                                    | L17139 `• + isMarkerVisible : Boolean [0..1]`                                                      |    403 | ausente | 20.3  |
| N12-13    | 12.2.3.3 | definição | BPMNShape.participantBandKind, na faixa de participante                                            | L17144 `• + participantBandKind : ParticipantBandKind [0..1]`                                      |    403 | ausente | 20.21 |
| N12-14    | 12.2.3.3 | definição | BPMNShape.isMessageVisible, o envelope da faixa                                                    | L17149 `• + isMessageVisible : Boolean [0..1]`                                                     |    403 | ausente | 20.21 |
| N12-15    | 12.2.3.3 | definição | BPMNShape.choreographyActivityShape, a atividade a que a faixa pertence                            | L17154 `• + choreographyActivityShape : BPMNShape [0..1]`                                          |    403 | ausente | 20.21 |
| N12-16    | 12.2.3.4 | definição | ParticipantBandKind: os seis lugares e papéis da faixa                                             | L17193 `12.2.3.4 ParticipantBandKind [Enumeration]`                                                |    404 | ausente | 20.21 |
| N12-17    | 12.2.3.5 | definição | BPMNEdge com dois ou mais pontos                                                                   | L17225 `12.2.3.5 BPMNEdge [Class]`                                                                 |    404 | ausente | 20.3  |
| N12-18    | 12.2.3.5 | definição | BPMNEdge.sourceElement e targetElement, para a ponta que não é a do modelo                         | L17237 `The source or target definition should only be present if the edge is depicted between a`  |    405 | ausente | 20.17 |
| N12-19    | 12.2.3.6 | definição | MessageVisibleKind: o envelope do fluxo, de quem inicia ou de quem responde                        | L17295 `12.2.3.6 MessageVisibleKind [Enumeration]`                                                 |    406 | ausente | 20.19 |
| N12-20    | 12.2.3.7 | definição | BPMNLabel: rótulo com limites próprios, ou no lugar padrão sem eles                                | L17316 `12.2.3.7 BPMNLabel [Class]`                                                                |    406 | ausente | 20.3  |
| N12-21    | 12.2.3.8 | definição | BPMNLabelStyle: a fonte do rótulo, compartilhada no diagrama                                       | L17357 `12.2.3.8 BPMNLabelStyle [Class]`                                                           |    407 | ausente | 20.3  |
| N12-22    | 12.2.4   | definição | O XML Schema do BPMN DI, com os namespaces do DI e do DC                                           | L17391 `12.2.4 Complete BPMN DI XML Schema`                                                        |    408 | ausente | 20.3  |
| N12-23    | 12.3     | definição | A figura sai do tipo do elemento e dos atributos do modelo e do Shape                              | L17513 `Serializing a BPMN diagram for interchange requires the specification of a collection of`  |    410 | parcial | 20.27 |
| N12-24    | 12.3.1   | definição | O texto do rótulo sai do nome do elemento ou do que a tabela do tipo diz                           | L17535 `Both BPMNShape and BPMNEdge may have labels (e.g., its name) placed inside the`            |    411 | parcial | 20.27 |
| N12-25    | 12.3.2   | definição | Marcadores de atividade: laço, multi-instância, compensação, ad hoc e recolhido                    | L17570 `Loop Characteristic markers may need to be rendered when the referenced BPMN model`        |    412 | parcial | 20.27 |
| N12-26    | 12.3.2   | definição | A figura de cada tipo de Task                                                                      | L17714 `Table 12.9 – Depiction Resolution for Tasks`                                               |    415 | parcial | 20.27 |
| N12-27    | 12.3.2   | definição | A figura do Sub-Process recolhido e expandido, e do Event Sub-Process                              | L17841 `Ad Hoc Sub-Process - AdHocSubProcess None or`                                              |    417 | parcial | 20.27 |
| N12-28    | 12.3.2   | MUST      | A figura da Call Activity, com o marcador do tipo da tarefa global chamada                         | L18046 `A Call Activity (Calling a Global Task) must display the Task type marker of the Global`   |    421 | parcial | 20.27 |
| N12-29    | 12.3.2   | definição | A figura de Data Object, coleção, entrada, saída, Data Store e Message                             | L18126 `Data [BPMNShape]`                                                                          |    422 | ausente | 20.27 |
| N12-30    | 12.3.2   | definição | A figura de cada Event, por posição, gatilho e interrupção                                         | L18187 `Table 12.22 – Depiction Resolution for Events`                                             |    424 | parcial | 20.27 |
| N12-31    | 12.3.2   | definição | A figura de cada Gateway, com o marcador do exclusivo opcional                                     | L18517 `Table 12.23 – Depiction Resolution for Gateways`                                           |    430 | parcial | 20.27 |
| N12-32    | 12.3.2   | definição | A figura de Group e de Text Annotation                                                             | L18577 `Table 12.24 – Depiction Resolution for Artifacts`                                          |    431 | ausente | 20.27 |
| N12-33    | 12.3.2   | definição | A figura de Lane e de Pool, na horizontal e na vertical                                            | L18596 `Table 12.25 – Depiction Resolution for Lanes`                                              |    431 | ausente | 20.27 |
| N12-34    | 12.3.2   | definição | A figura das atividades de coreografia e das faixas de participante                                | L18652 `Choreography Tasks [BPMNShape]`                                                            |    432 | ausente | 20.27 |
| N12-35    | 12.3.2   | definição | A figura de Conversation, Sub-Conversation e Call Conversation                                     | L19043 `Table 12.34 – Depiction Resolution for Conversations`                                      |    440 | ausente | 20.27 |
| N12-36    | 12.3.3   | definição | A figura de cada ligação: sequência, padrão, condicional, mensagem, associação, dado e conversa    | L19071 `12.3.3 BPMNEdge`                                                                           |    440 | parcial | 20.27 |
| N12-37    | 12.4.1   | definição | Exemplo da Tabela 12.36: Sub-Process expandido no mesmo diagrama                                   | L19213 `Table 12.36 - Expanded Sub-Process BPMN DI instance`                                       |    443 | ausente | 20.9  |
| N12-38    | 12.4.1   | definição | Exemplo da Tabela 12.37: início e fim na borda do Sub-Process                                      | L19298 `Table 12.37 - Start and End Events on the Border BPMN DI instance`                         |    444 | ausente | 20.17 |
| N12-39    | 12.4.1   | definição | Exemplo da Tabela 12.38: Sub-Process recolhido                                                     | L19381 `Table 12.38 - Collapsed Sub-Process BPMN DI instance`                                      |    446 | ausente | 20.9  |
| N12-40    | 12.4.1   | definição | Exemplo da Tabela 12.39: o detalhe do Sub-Process num segundo diagrama                             | L19414 `Table 12.39 - Sub-Process Content BPMN DI instance`                                        |    447 | ausente | 20.9  |
| N12-41    | 12.4.2   | definição | Exemplo da Tabela 12.40: raias dentro de raias                                                     | L19483 `Table 12.40 - Multiple Lanes and Nested Lanes BPMN DI instance`                            |    448 | ausente | 20.17 |
| N12-42    | 12.4.3   | definição | Exemplo da Tabela 12.41: Pools na vertical com fluxo de mensagem                                   | L19530 `Table 12.41 - Vertical Collaboration BPMN DI instance`                                     |    449 | ausente | 20.19 |
| N12-43    | 12.4.4   | definição | Exemplo da Tabela 12.42: Collaboration com duas conversas e uma anotação                           | L19609 `Table 12.42 - Conversation BPMN DI instance`                                               |    450 | ausente | 20.20 |
| N12-44    | 12.4.5   | definição | Exemplo da Tabela 12.43: Choreography com faixas, envelope e Sub-Choreography                      | L19698 `Table 12.43 - Choreography BPMN DI instance`                                               |    452 | ausente | 20.21 |
| N14-01    | 14       | MUST      | O capítulo 14 é obrigatório na conformidade BPEL e na completa                                     | L20690 `Note – The contents of this chapter is REQUIRED for BPMN BPEL Process Execution`           |    475 | ausente | 20.30 |
| N14-02    | 14       | definição | Cada processo de orquestração vira um processo WS-BPEL                                             | L20698 `A Business Process Diagram can be made up of a set of (semi-) independent components,`     |    475 | ausente | 20.22 |
| N14-03    | 14       | MUST      | O processo a mapear não tem impasse nem falta de sincronização                                     | L20707 `To map a BPMN orchestration Process to WS-BPEL it MUST be sound, that is it MUST contain`  |    475 | ausente | 20.22 |
| N14-04    | 14.1     | definição | O mapeamento leva todos os atributos, e o comportamento observável é o mesmo                       | L20736 `for blocks following the patterns described here. Mapping a BPMN block to WS-BPEL`         |    476 | ausente | 20.26 |
| N14-05    | 14.1.1   | definição | Process vira process: nome, targetNamespace, linguagem, partnerLinks, variáveis e correlationSets  | L20776 `The following figure describes the mapping of a Process, represented by its defining`      |    477 | ausente | 20.22 |
| N14-06    | 14.1.2   | definição | O nome da atividade vira um NCName único                                                           | L20837 `name The name attribute of a BPMN activity is mapped to the name attribute of a WS-BPEL`   |    478 | ausente | 20.22 |
| N14-07    | 14.1.2   | definição | Service Task vira invoke                                                                           | L20846 `Service Task`                                                                              |    478 | ausente | 20.23 |
| N14-08    | 14.1.2   | definição | Receive Task vira receive, com createInstance                                                      | L20866 `Receive Task`                                                                              |    478 | ausente | 20.23 |
| N14-09    | 14.1.2   | definição | Send Task vira invoke                                                                              | L20887 `Send Task`                                                                                 |    479 | ausente | 20.23 |
| N14-10    | 14.1.2   | definição | Abstract Task vira empty                                                                           | L20908 `Abstract Task`                                                                             |    479 | ausente | 20.23 |
| N14-11    | 14.1.2   | definição | Message vira wsdl:message, em WSDL 1.1                                                             | L20926 `Message`                                                                                   |    479 | ausente | 20.22 |
| N14-12    | 14.1.2   | definição | Interface e Operation viram wsdl:portType, em WSDL 1.1                                             | L20948 `Interface and Operation`                                                                   |    480 | ausente | 20.22 |
| N14-13    | 14.1.2   | definição | Chaves e propriedades de correlação viram property, propertyAlias e correlationSet                 | L20980 `Conversations and Correlation`                                                             |    480 | ausente | 20.23 |
| N14-14    | 14.1.2   | definição | A mensagem com chave leva correlations, com o initiate certo                                       | L21029 `The mapping of Activities with an associated key-based Correlation Key is extended to`     |    481 | ausente | 20.23 |
| N14-15    | 14.1.2   | definição | Sub-Process vira scope                                                                             | L21055 `Sub-Process Mappings`                                                                      |    481 | ausente | 20.23 |
| N14-16    | 14.1.2   | definição | Event Sub-Process de mensagem que não interrompe vira onEvent                                      | L21087 `Non-interrupting Message Event Sub-Processes are mapped to WS-BPEL event handlers as`      |    482 | ausente | 20.24 |
| N14-17    | 14.1.2   | definição | Event Sub-Process de tempo que não interrompe vira onAlarm                                         | L21101 `Timer Event Sub-Processes are mapped to WS-BPEL event handlers as follows.`                |    482 | ausente | 20.24 |
| N14-18    | 14.1.2   | definição | Event Sub-Process de erro vira catch ou catchAll                                                   | L21116 `Error Event Sub-Processes are mapped to WS-BPEL fault handlers as follows.`                |    482 | ausente | 20.24 |
| N14-19    | 14.1.2   | definição | Event Sub-Process de compensação vira compensationHandler                                          | L21133 `A Compensation Event Sub-Process is mapped to a WS-BPEL compensation handler as follows.`  |    483 | ausente | 20.24 |
| N14-20    | 14.1.2   | definição | Laço padrão vira while ou repeatUntil, conforme testBefore                                         | L21160 `A standard loop with testTime= “Before” maps to WS-BPEL as follows, where p denotes the`   |    483 | ausente | 20.24 |
| N14-21    | 14.1.2   | definição | loopMaximum vira um contador na condição do laço                                                   | L21191 `When the LoopMaximum attribute is specified for an Activity, the loop requires additional` |    483 | ausente | 20.24 |
| N14-22    | 14.1.2   | definição | Multi-instância vira forEach, em paralelo ou em sequência                                          | L21268 `Multi-Instance Activities`                                                                 |    484 | ausente | 20.24 |
| N14-23    | 14.1.3   | definição | Início por mensagem vira receive que cria a instância                                              | L21298 `Message Start Events`                                                                      |    485 | ausente | 20.24 |
| N14-24    | 14.1.3   | definição | Mensagem intermediária vira receive ou invoke                                                      | L21334 `Message Intermediate Events (Non-boundary)`                                                |    486 | ausente | 20.24 |
| N14-25    | 14.1.3   | definição | Tempo intermediário vira wait, com for ou until                                                    | L21361 `Timer Intermediate Events (Non-boundary)`                                                  |    486 | ausente | 20.24 |
| N14-26    | 14.1.3   | definição | Compensação intermediária vira compensate ou compensateScope                                       | L21381 `Compensation Intermediate Events (Non-boundary)`                                           |    486 | ausente | 20.24 |
| N14-27    | 14.1.3   | definição | Fim sem resultado vira empty, e o de mensagem, invoke                                              | L21406 `None End Events`                                                                           |    487 | ausente | 20.24 |
| N14-28    | 14.1.3   | definição | Fim de erro vira throw                                                                             | L21440 `Error End Events`                                                                          |    487 | ausente | 20.24 |
| N14-29    | 14.1.3   | definição | Fim de compensação vira compensate ou compensateScope                                              | L21455 `Compensation End Events`                                                                   |    487 | ausente | 20.24 |
| N14-30    | 14.1.3   | definição | Terminate vira exit                                                                                | L21475 `Terminate End Events`                                                                      |    488 | ausente | 20.24 |
| N14-31    | 14.1.3   | definição | Borda de mensagem ou de tempo que não interrompe vira tratador de evento do scope                  | L21490 `Boundary Intermediate Events`                                                              |    488 | ausente | 20.24 |
| N14-32    | 14.1.3   | definição | Borda que interrompe vira catch, com o desvio por links                                            | L21521 `Error Boundary Events`                                                                     |    489 | ausente | 20.24 |
| N14-33    | 14.1.3   | definição | Borda de compensação vira compensationHandler                                                      | L21585 `Compensation Boundary Events`                                                              |    490 | ausente | 20.24 |
| N14-34    | 14.1.3   | definição | Várias bordas na mesma atividade, e o laço dentro do scope                                         | L21607 `Multiple Boundary Events, and Boundary Events with Loops`                                  |    490 | ausente | 20.24 |
| N14-35    | 14.1.4   | definição | Decisão exclusiva vira if, elseif e else                                                           | L21682 `Exclusive (Data-based) Decision Pattern`                                                   |    491 | ausente | 20.25 |
| N14-36    | 14.1.4   | definição | Decisão por eventos vira pick                                                                      | L21708 `Exclusive (Event-based) Decision Pattern`                                                  |    492 | ausente | 20.25 |
| N14-37    | 14.1.4   | MUST      | Decisão inclusiva vira flow com links, com nome NCName                                             | L21745 `Inclusive Decision Pattern`                                                                |    492 | ausente | 20.25 |
| N14-38    | 14.1.4   | definição | Caminhos paralelos viram flow                                                                      | L21815 `Parallel Pattern`                                                                          |    493 | ausente | 20.25 |
| N14-39    | 14.1.4   | definição | Sequência vira sequence                                                                            | L21835 `Sequence Pattern`                                                                          |    494 | ausente | 20.25 |
| N14-40    | 14.1.4   | definição | Laço estruturado vira while ou repeatUntil                                                         | L21852 `Structured Loop Patterns`                                                                  |    494 | ausente | 20.25 |
| N14-41    | 14.1.5   | definição | Data Object e Property viram variable, com o tipo do item                                          | L21922 `Data Objects`                                                                              |    495 | ausente | 20.22 |
| N14-42    | 14.1.5   | definição | InputSet e OutputSet viram wsdl:message                                                            | L21968 `Input and Output Sets`                                                                     |    496 | ausente | 20.22 |
| N14-43    | 14.1.5   | definição | Associações de dados viram toParts e fromParts                                                     | L22009 `Data Associations`                                                                         |    497 | ausente | 20.22 |
| N14-44    | 14.1.5   | MUST      | As funções XPath da BPMN viram variáveis; os argumentos são texto fixo                             | L22098 `XPath functions for context access as shown in the following table. This is possible`      |    498 | ausente | 20.22 |
| N14-45    | 14.1.5   | definição | Assignment vira assign antes e depois da chamada                                                   | L22120 `Assignments`                                                                               |    498 | ausente | 20.22 |
| N14-46    | 14.2     | MUST      | O que a 14.1 não cobre vira um processo com o mesmo comportamento observável                       | L22135 `mapping of a BPMN Process model to an executable WS-BPEL process: The observable behavior` |    499 | ausente | 20.26 |
| N14-47    | 14.2.1   | definição | Fins combinados fecham os caminhos do elemento estruturado                                         | L22139 `14.2.1 End Events`                                                                         |    499 | ausente | 20.26 |
| N14-48    | 14.2.2   | definição | Laço combinado com decisão no mesmo gateway vira while com if                                      | L22149 `14.2.2 Loop/Switch Combinations From a Gateway`                                            |    499 | ausente | 20.26 |
| N14-49    | 14.2.3   | SHALL     | Laços entrelaçados viram processos derivados, chamados e respondidos por mensagem                  | L22191 `merged back to Normal Flow, SHALL be separated from the main WSBPEL process into a set of` |    501 | ausente | 20.26 |
| N14-50    | 14.2.4   | definição | Laço sem fim vira while com condição sempre verdadeira                                             | L22238 `14.2.4 Infinite Loops`                                                                     |    502 | ausente | 20.26 |
| N14-51    | 14.2.5   | definição | Atividade alcançada por dois caminhos é repetida ou vira processo derivado                         | L22257 `14.2.5 BPMN Elements that Span Multiple WSBPEL Sub-Elements`                               |    503 | ausente | 20.26 |
| N15-01    | 15.1     | definição | Modelo incompleto pode ser trocado: o atributo obrigatório que falta não impede                    | L22299 `In practice, it is common for models to be interchanged before they are complete. This`    |    505 | ausente | 20.4  |
| N15-02    | 15.1     | definição | O XML Schema da troca incompleta ignora o uso obrigatório e o mínimo de ocorrências                | L22309 `• Disregarding missing attributes that are marked as ‘required’ in the XSD.`               |    505 | ausente | 20.4  |
| N15-03    | 15.2     | definição | Os arquivos XSD da norma: BPMN20, BPMNDI, DI, DC e Semantic                                        | L22318 `• XSD files are found under the XSD folder of the zip file, and the main file is`          |    505 | ausente | 20.9  |
| N15-04    | 15.3.1   | definição | O modelo pode vir em um ou mais arquivos                                                           | L22329 `A domain-specific set of model elements is interchanged in one or more BPMN files. The`    |    505 | ausente | 20.8  |
| N15-05    | 15.3.1   | MUST      | A raiz de cada arquivo é bpmn:definitions                                                          | L22330 `MUST be <bpmn:definitions>. The set of files MUST be self-contained, i.e., all`            |    505 | ausente | 20.2  |
| N15-06    | 15.3.1   | MUST      | O conjunto de arquivos é completo: toda referência existe nele                                     | L22331 `be imported directly or indirectly using the <bpmn:import> element.`                       |    505 | ausente | 20.8  |
| N15-07    | 15.3.1   | MUST      | Todo arquivo declara targetNamespace, e os arquivos podem ter namespaces diferentes                | L22333 `Each file MUST declare a “targetNamespace” that MAY differ between multiple files of one`  |    505 | ausente | 20.2  |
| N15-08    | 15.3.1   | MAY       | O arquivo pode importar XSD e WSDL                                                                 | L22335 `BPMN files MAY import non-BPMN files (such as XSDs and WSDLs) if the contained elements`   |    505 | ausente | 20.8  |
| N15-09    | 15.3.2   | definição | Referência por IDREF dentro do arquivo e por QName entre arquivos                                  | L22402 `The BPMN XSD utilizes IDREFs wherever possible and resorts to QName only when references`  |    507 | ausente | 20.8  |
| N15-10    | 15.4     | definição | A troca em XMI                                                                                     | L22406 `15.4 XMI`                                                                                  |    507 | ausente | 20.1  |
| N15-11    | 15.5     | definição | A transformação XSLT entre XSD e XMI                                                               | L22419 `15.5 XSLT Transformation between XSD and XMI`                                              |    507 | ausente | 20.1  |
