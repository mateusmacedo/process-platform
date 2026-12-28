# 13. Catálogo de nós BPMN: paleta completa e executável

Estado: concluída em 27/12/2026, com o escopo reduzido de 25/12/2026 (reaberta em 24/12/2026) | Issue da entrega: [#151](https://github.com/mateusmacedo/process-platform/issues/151) (milestone `13 Catálogo de nós BPMN`) | Depende de: 02, 03, 05, 06, 07, 12 | Relatório: [13-relatorio-de-decisoes.md](./13-relatorio-de-decisoes.md)

## Objetivo

Quem modela um processo em `/processos` tem a paleta BPMN completa e funcional: cada elemento do BPMN 2.0 é montado pela tela e executado pelo motor com todos os comportamentos, aspectos e características que a especificação define. Nada fica conceitual e nada é podado.

A primeira passagem desta entrega ([#147](https://github.com/mateusmacedo/process-platform/issues/147) e [#149](https://github.com/mateusmacedo/process-platform/issues/149), 24/12/2026) entregou só a notação visual (símbolo, legenda e busca) sobre os 20 tipos de nó que já existiam. Ela não atende o pedido, e o mantenedor reabriu a entrega no mesmo dia. O código da notação fica na `main` e serve aos elementos novos. O que foi feito naquela passagem está no fim deste arquivo.

## O que o mantenedor definiu (24/12/2026)

- O propósito é "toda a paleta de node BPMN funcionais e totalmente utilizáveis com os comportamentos que o BPMN dá pra cada um deles".
- Todos os elementos entregam 100% do funcionamento, do painel ao motor: cada comportamento, aspecto e característica é utilizável, funcional e executável. Vale também para o que a especificação chama de não operacional.
- Nada é deduzido, suposto ou pressuposto: tudo é confirmado e conferido, com confiança acima de 98%, e nada começa sem todas as informações.
- Uma milestone para o recurso inteiro, com a issue da entrega e uma issue por parte.
- Sem etapas de agentes conferindo e revisando: as checagens e a esteira do projeto acusam o erro.
- Três extras entram na entrega: a trava contra escopo não confirmado ([#154](https://github.com/mateusmacedo/process-platform/issues/154)), a suíte de conformidade BPMN ([#153](https://github.com/mateusmacedo/process-platform/issues/153)) e os achados do Escoteiro da primeira passagem ([#155](https://github.com/mateusmacedo/process-platform/issues/155)).

### Só nesta entrega (25/12/2026)

Valem até a entrega 13 terminar. Não são regra do projeto e não passam para a entrega seguinte.

- Não se cria issue, "salvo necessidade extrema caso comprometa a vida do projeto". O que for descoberto é feito na hora, no PR do trabalho aberto, com registro no relatório.
- Cada PR fecha pelo menos cinco issues, porque a esteira é cara.

## Escopo reduzido (mantenedor, 25/12/2026)

Esta seção vale no lugar do "100%" definido em 24/12 e de tudo que dependa dele neste plano: o objetivo, a tabela das partes, as decisões pendentes e os critérios de aceite. O texto de 24/12 fica como registro.

- **Critério**: uso prático. **Público**: processos internos de empresas.
- **O que fica e o que sai**, com o motivo de cada corte: [proposta de escopo](./13-levantamento/proposta-de-escopo.md), com a lista confirmada item a item.
- **A entrega 13 termina na primeira etapa** (328 pontos): eventos, inícios e fins, prazo com lembrete, gateway de eventos, chamada com dados, trabalho de pessoas, importação de contratos e o objeto de dados no desenho.
- **O resto fica na milestone 32, "BPMN: próximas etapas"**: a segunda etapa (importar e exportar BPMN, tabela de decisão, tempo por etapa, subprocesso de evento e acabamento do desenho), que é a entrega seguinte, e o que saiu, que só volta quando um cliente pedir.

| Partes           | O que a entrega 13 leva                                                | Milestone "BPMN: próximas etapas" |
| ---------------- | ---------------------------------------------------------------------- | --------------------------------- |
| 1                | #179 a #185 e #186, que vira a importação de contratos (32)            | #187                              |
| 2                | #189 a #193                                                            | #194 a #197                       |
| 3                | #198 (8), #199, #200 e #201 (13)                                       | #202 a #207                       |
| 4                | #208 a #211 e #215 (2)                                                 | #212 a #214                       |
| 5                | #216, #217, #218, #220 e #221                                          | #219, #222 e #223                 |
| 6, 8, 9 e 10     | #161 (3), #163 (28), #164 (21) e #165 (33)                             | -                                 |
| 7 e 12           | #162, só o gateway de eventos (13), e #167, só os dados na chamada (5) | -                                 |
| 11, 13 e 16 a 20 | -                                                                      | #166, #168, #171 a #175           |
| 14 e 15          | #169 (13) e #170 (5)                                                   | -                                 |

Critérios de aceite da entrega com o escopo reduzido:

- [x] Todas as issues da milestone 23 estão na `main`, cada uma com a tela junto do backend.
- [x] Cada requisito do que ficou está em "atendido", com a citação do código, e o que tem execução tem o caso da suíte de conformidade; o que saiu está marcado na lista com o destino dele.
- [x] Versões de processo já publicadas continuam rodando como estão.
- [x] Um processo por elemento foi montado, publicado e executado pelo painel no Floci, e os sinais novos foram vistos na pilha de observabilidade.

## Estado atual (com evidência)

O levantamento de 24/12/2026 tem três bases, todas com citação conferida por script (arquivo, linha e trecho):

| Base                        | O que é                                                                                                                                     | Tamanho                                                    | Citações que não batem |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- | ---------------------- |
| Mapa da plataforma          | O que o catálogo, a validação, o interpretador, o worker, os serviços e o painel modelam e executam, por elemento do metamodelo do BPMN 2.0 | 354 combinações, 3.163 citações de código                  | 0                      |
| Requisitos da especificação | Cada elemento, atributo, regra, semântica de execução e marcador dos capítulos 2, 7, 8, 9, 10, 11 e 13                                      | 3.055 requisitos e 438 respostas, 10.376 citações do texto | 0                      |
| Matriz                      | Cada requisito contra a plataforma: estado, o que falta, camadas e parte de trabalho                                                        | 3.055 linhas, 8.948 citações de código                     | 0                      |

Resultado da matriz: **368 requisitos atendidos, 778 parciais e 1.909 ausentes**. Cada requisito aparece em exatamente uma lista de [`13-requisitos/`](./13-requisitos/README.md).

Fontes do lado BPMN:

- Especificação "Business Process Model and Notation (BPMN), Version 2.0", documento OMG formal/2011-01-03, de janeiro de 2011, 538 páginas, obtida de espelho público e identificada pela folha de rosto. O site da OMG recusa o download automático (HTTP 403), e a 2.0.2 (formal/2013-12-09) não foi obtida: as diferenças entre as duas não foram conferidas.
- Metamodelo `bpmn.json` do `bpmn-io/bpmn-moddle` (licença MIT, commit `7b5ec9cf2`), para os tipos, os atributos e as enumerações.

O que o mapa provou sobre a plataforma de hoje:

- O catálogo tem 20 tipos de nó (`NodeKind`). Das 354 combinações do metamodelo, 48 executam, 72 são parciais e 234 não existem.
- O Início oferece na tela os gatilhos "Por mensagem" e "Por agendamento", que a validação confere e que nunca iniciam uma execução.
- O evento de exceção preso a uma atividade só é acionado pela decisão de uma pessoa na tarefa: o prazo desenhado nunca vence sozinho, e a falha de atividade automática abre intervenção.
- A condição de um caminho mora no ramo do nó, e não na ligação; a ligação não tem condição nem fluxo padrão.
- Não existem colaboração, pool, participante, fluxo de mensagem, conversação nem coreografia: o documento do editor só tem versão, raias e grafo.

## Partes

Cada parte é uma sub-issue da [#151](https://github.com/mateusmacedo/process-platform/issues/151), com worktree, branch e PR próprios, na ordem das dependências. "A implementar" soma os requisitos ausentes e os parciais; "Pontos a decidir" são os trechos em que o próprio texto da especificação se contradiz ou é ambíguo.

| #   | Parte                                                                                                          | Issue                                                               | Requisitos | A implementar | Pontos a decidir | Estimativa | Depende de                     | Estado         |
| --- | -------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------- | ---------- | ------------- | ---------------- | ---------- | ------------------------------ | -------------- |
| 1   | [Mensagens, sinais, erros e escalações: definições e correlação](./13-requisitos/mensagens-sinais-erros.md)    | [#156](https://github.com/mateusmacedo/process-platform/issues/156) | 199        | 141           | 6                | 128        | -                              | concluída      |
| 2   | [Eventos de borda de todos os tipos](./13-requisitos/eventos-de-borda.md)                                      | [#157](https://github.com/mateusmacedo/process-platform/issues/157) | 129        | 63            | 9                | 84         | 1                              | concluída      |
| 3   | [Eventos de início e instanciação do processo](./13-requisitos/inicio-por-evento.md)                           | [#158](https://github.com/mateusmacedo/process-platform/issues/158) | 105        | 59            | 2                | 136        | 1                              | concluída      |
| 4   | [Eventos intermediários de captura e de lançamento](./13-requisitos/eventos-intermediarios.md)                 | [#159](https://github.com/mateusmacedo/process-platform/issues/159) | 150        | 99            | 7                | 50         | 1                              | concluída      |
| 5   | [Eventos de fim e término da instância](./13-requisitos/eventos-de-fim.md)                                     | [#160](https://github.com/mateusmacedo/process-platform/issues/160) | 81         | 40            | 2                | 43         | 1, 2                           | concluída      |
| 6   | [Fluxos de sequência: condicional, padrão e regras de conexão](./13-requisitos/fluxos-de-sequencia.md)         | [#161](https://github.com/mateusmacedo/process-platform/issues/161) | 156        | 88            | 7                | 69         | 1                              | concluída      |
| 7   | [Gateways: exclusivo, inclusivo, paralelo, baseado em eventos e complexo](./13-requisitos/gateways.md)         | [#162](https://github.com/mateusmacedo/process-platform/issues/162) | 188        | 105           | 19               | 21         | 4, 6                           | concluída      |
| 8   | [Tarefas: serviço, envio, recebimento, usuário, manual, script e regra de negócio](./13-requisitos/tarefas.md) | [#163](https://github.com/mateusmacedo/process-platform/issues/163) | 103        | 77            | 9                | 87         | 1                              | concluída      |
| 9   | [Recursos e interação humana](./13-requisitos/recursos-e-interacao-humana.md)                                  | [#164](https://github.com/mateusmacedo/process-platform/issues/164) | 72         | 62            | 1                | 75         | 1                              | concluída      |
| 10  | [Laço padrão e multi-instância em qualquer atividade](./13-requisitos/lacos-e-multi-instancia.md)              | [#165](https://github.com/mateusmacedo/process-platform/issues/165) | 115        | 104           | 11               | 107        | 1                              | concluída      |
| 11  | [Subprocessos: embutido, de evento e ad hoc](./13-requisitos/subprocessos.md)                                  | [#166](https://github.com/mateusmacedo/process-platform/issues/166) | 144        | 124           | 7                | 21         | 2, 3, 5                        | fora do escopo |
| 12  | [Atividade de chamada e tarefas globais](./13-requisitos/chamada-e-globais.md)                                 | [#167](https://github.com/mateusmacedo/process-platform/issues/167) | 63         | 47            | 2                | 8          | 11                             | concluída      |
| 13  | [Compensação e transação](./13-requisitos/compensacao-e-transacao.md)                                          | [#168](https://github.com/mateusmacedo/process-platform/issues/168) | 159        | 155           | 7                | 21         | 2, 5, 11                       | fora do escopo |
| 14  | [Dados: objetos, depósitos, entradas, saídas e associações](./13-requisitos/dados.md)                          | [#169](https://github.com/mateusmacedo/process-platform/issues/169) | 314        | 310           | 36               | 188        | 1                              | concluída      |
| 15  | [Processo, raias e instâncias](./13-requisitos/processo-raias-instancias.md)                                   | [#170](https://github.com/mateusmacedo/process-platform/issues/170) | 93         | 81            | 10               | 110        | 1                              | concluída      |
| 16  | [Colaboração: pools, participantes e fluxo de mensagem](./13-requisitos/colaboracao.md)                        | [#171](https://github.com/mateusmacedo/process-platform/issues/171) | 168        | 168           | 3                | 128        | 1                              | fora do escopo |
| 17  | [Conversações](./13-requisitos/conversacoes.md)                                                                | [#172](https://github.com/mateusmacedo/process-platform/issues/172) | 90         | 90            | 2                | 110        | 1, 3, 6, 15, 16, 18            | fora do escopo |
| 18  | [Coreografia](./13-requisitos/coreografia.md)                                                                  | [#173](https://github.com/mateusmacedo/process-platform/issues/173) | 381        | 379           | 22               | 265        | 1 a 8, 10, 11, 13 a 17, 19, 20 | fora do escopo |
| 19  | [Artefatos e notação: anotação, grupo, associação e marcadores](./13-requisitos/artefatos-e-notacao.md)        | [#174](https://github.com/mateusmacedo/process-platform/issues/174) | 263        | 203           | 10               | 112        | 1                              | fora do escopo |
| 20  | [Conformidade e intercâmbio de diagramas](./13-requisitos/conformidade-e-intercambio.md)                       | [#175](https://github.com/mateusmacedo/process-platform/issues/175) | 82         | 79            | 9                | 306        | 1 a 19 no fecho                | fora do escopo |

O estado é o do escopo reduzido de 25/12/2026: "concluída" é a parte com tudo o que ficou na entrega, na `main` e conferido no Floci, e "fora do escopo" é a que foi para a milestone "BPMN: próximas etapas" (das partes 16 e 19, cinco fatias entraram antes do corte e estão marcadas nos passos). Os requisitos que as partes concluídas não atendem dizem o destino na própria lista.

Issues de apoio, também sub-issues da entrega:

| Issue                                                               | O quê                                                                            | Estimativa | Estado    |
| ------------------------------------------------------------------- | -------------------------------------------------------------------------------- | ---------- | --------- |
| [#152](https://github.com/mateusmacedo/process-platform/issues/152) | Reabrir a entrega: este plano, os requisitos por parte e os registros corrigidos | 3          | concluída |
| [#153](https://github.com/mateusmacedo/process-platform/issues/153) | Suíte de conformidade BPMN no interpretador: um caso por requisito de execução   | 8          | concluída |
| [#154](https://github.com/mateusmacedo/process-platform/issues/154) | Trava contra escopo não confirmado e milestone duplicada                         | 3          | concluída |
| [#155](https://github.com/mateusmacedo/process-platform/issues/155) | Achados do Escoteiro da primeira passagem                                        | 3          | concluída |

**Tamanho e prazo.** As 24 sub-issues somavam 446 pontos no registro. O primeiro passo das partes 1 a 5 mediu 441 pontos onde a estimativa era 102 (128, 84, 136, 50 e 43, contra 34, 21, 13, 21 e 13). As partes 6 a 20 são medidas no primeiro passo de cada uma; se a proporção se mantiver, a entrega passa de 2.000 pontos. O prazo planejado da milestone, 15/01/2027, não se sustenta com esse tamanho e é revisto quando o primeiro pacote fechar, com o ritmo medido.

## Como cada parte é feita

1. **Primeiro passo da parte**: conferir de novo, no código da `main`, os requisitos da lista da parte (o código muda entre uma parte e outra), decidir os pontos que a lista marca como "pede decisão" e as perguntas em aberto da parte, com a recomendação registrada no relatório, e dividir a parte em fatias, cada uma com o critério de aceite de observabilidade.
2. **Fatia e pacote**: a fatia é uma sub-issue da issue da parte, aberta pelo `issue-create.mjs` antes da branch. As fatias vizinhas saem em pacotes: um PR (até 100 commits) com um `Closes` por issue, enviado quando o pacote está completo, para a esteira rodar menos vezes (definição do mantenedor de 24/12/2026). Cada fatia entrega os elementos dela de ponta a ponta: catálogo e interpretador (`packages/process-graph`), validação e publicação (`process`), execução (`run` e o worker), serviços que o elemento usa, contratos OpenAPI, painel (biblioteca, canvas, propriedades, simulação e diagrama da execução) e e2e. A fatia entrega também a observabilidade do que ela cria (definição do mantenedor de 24/12/2026): o log de cada recusa, descarte e decisão do código novo, as métricas dos fatos e das falhas novas, o rastro nos caminhos novos de mensagem e de workflow e, quando houver o que acompanhar, o painel. O que a base já registra sozinha e o que pede código está no guia `docs/guides/observabilidade-de-recurso-novo.md` (entra na `main` com o pacote das issues #224 e #225), e o desenho de cada parte tem a seção "Observabilidade", com o que cada fatia entrega e o critério de aceite.
3. **Semântica**: comportamento novo vale para as versões publicadas depois, pelo atributo `semantics` da versão ([ADR 0043](../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)); as já publicadas continuam como estão.
4. **Prova**: cada requisito de execução ganha um caso na suíte de conformidade ([#153](https://github.com/mateusmacedo/process-platform/issues/153)), e a linha dele na lista da parte passa a "atendido", com a citação do código. A observabilidade da fatia é provada por teste do log e da métrica de cada caminho novo e, no fechamento, na pilha local de observabilidade ([guia](../../docs/guides/observabilidade-local.md)), com um processo por elemento.
5. **Entrada na `main`**: checagens locais da rule `local-ci-first`, PR em rascunho, esteira verde, Sonar em A e merge por rebase. A conferência pela tela no Floci roda no fim da parte, com um processo por elemento.

## Decisões pendentes do mantenedor

Cada uma é decidida quando a parte que ela bloqueia começar, pela recomendação, e registrada no relatório.

| ID     | Pendência                                                                                                                                                                        | Recomendação                                                                                                                                                 | Bloqueia       |
| ------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------- |
| P13-01 | Importar e exportar XML BPMN. O pedido original excluiu "sem necessidade confirmada"; a seção 2.2.2 da especificação exige a importação de quem declara conformidade de execução | Incluir só a importação, que a conformidade de execução exige                                                                                                | Parte 20       |
| P13-02 | Conversações e coreografia não têm semântica de execução no capítulo 13, e a conformidade de execução não as exige (seção 2.2.1). O que é "funcionar" para elas                  | Levantar as opções no primeiro passo das partes 17 e 18, a partir das regras de coerência entre a coreografia e os processos dos participantes (capítulo 11) | Partes 17 e 18 |
| P13-03 | Execução iniciada por evento (mensagem, tempo, sinal, condição) nasce sem uma pessoa mover um cartão. Ela precisa de cartão?                                                     | Levantar as opções no primeiro passo da parte 3; o pedido de início do `run` hoje carrega cartão, quadro e vínculo                                           | Parte 3        |
| P13-04 | 191 pontos em que o texto da especificação se contradiz ou é ambíguo, listados no fim de cada arquivo de `13-requisitos/`                                                        | Decidir no primeiro passo de cada parte, com as opções e a fonte                                                                                             | Cada parte     |
| P13-05 | 37 perguntas que o texto não responde e 85 com resposta parcial: [perguntas em aberto](./13-requisitos/perguntas-em-aberto.md)                                                   | Decidir no primeiro passo da parte de cada pergunta                                                                                                          | Cada parte     |
| P13-06 | A base é a especificação 2.0 (formal/2011-01-03); a 2.0.2 (formal/2013-12-09) não foi obtida                                                                                     | Conferir as diferenças quando o documento estiver disponível e ajustar as listas                                                                             | Nenhuma parte  |

No fechamento (27/12/2026): o que era das partes que ficaram foi decidido no caminho e está no relatório. A P13-01 e a P13-02 seguem com as partes 17, 18 e 20, na milestone "BPMN: próximas etapas", e a P13-06 continua em aberto.

## Passos

- [x] 13.9 Levantamento: mapa da plataforma, requisitos da especificação e matriz, com as citações conferidas por script (24/12/2026).
- [x] 13.10 Registro no GitHub: milestone 23 reaberta, issue da entrega #151 e sub-issues #152 a #175, pelo `issue-create.mjs`.
- [x] 13.11 Registro no repositório (#152): este plano, `13-requisitos/`, relatório de decisões, índice do programa e ADR 0016.
- [x] 13.12 Suíte de conformidade (#153): estrutura, relatório de cobertura e os casos do que a plataforma já atende.
- [x] 13.13 Trava contra escopo não confirmado e milestone duplicada (#154).
- [x] 13.14 Achados do Escoteiro da primeira passagem (#155).
- [x] 13.15 Parte 1 (#156): mensagens, sinais, erros e escalações, em nove fatias (128 pontos), em pacotes de PR (F1 a F3, com o código no PR #229, de 24/12/2026; F4 a F6; F7; e F8); o desenho é [13-partes/01-mensagens-sinais-erros.md](./13-partes/01-mensagens-sinais-erros.md). Concluída no PR #252. Fatias:
  - [x] F1 ([#179](https://github.com/mateusmacedo/process-platform/issues/179), 21 pontos): erros: definição, lançamento, captura e falha de atividade. Código no PR #229; 19 dos 36 requisitos atendidos. O teste de 11:11-009 entra com a correção da [#235](https://github.com/mateusmacedo/process-platform/issues/235); o estado "Failed" da atividade (07:07-216) fecha na fatia B8 da parte 2 (#196), que cria os estados da atividade; os outros 15 fecham na F4, na F7 e nas partes 2, 3, 11 e 20. Na `main` pelo PR #247.
  - [x] F2 ([#180](https://github.com/mateusmacedo/process-platform/issues/180), 8 pontos): escalações e propagação entre escopos. Código no PR #229; 13 dos 15 requisitos atendidos; os outros 2 fecham nas partes 11 e 20. Na `main` pelo PR #247.
  - [x] F3 ([#181](https://github.com/mateusmacedo/process-platform/issues/181), 13 pontos): sinais: difusão entre instâncias e entrada externa. Código no PR #229; 6 dos 8 requisitos atendidos; os outros 2 fecham nas partes 3, 11 e 17. Na `main` pelo PR #247.
  - [x] F4 ([#182](https://github.com/mateusmacedo/process-platform/issues/182), 21 pontos): mensagens: definição, envio, recebimento e dados. Na `main` pelo PR #247.
  - [x] F5 ([#183](https://github.com/mateusmacedo/process-platform/issues/183), 21 pontos): correlação por chave. Na `main` pelo PR #247.
  - [x] F6 ([#184](https://github.com/mateusmacedo/process-platform/issues/184), 13 pontos): correlação por contexto e por predicado. Na `main` pelo PR #247.
  - [x] F7 ([#185](https://github.com/mateusmacedo/process-platform/issues/185), 13 pontos): Interface e Operation. Na `main` pelo PR #248; conferida no Floci em 27/12/2026.
  - [x] F8 ([#186](https://github.com/mateusmacedo/process-platform/issues/186), 13 pontos): WSDL e EndPoint. Na `main` pelo PR #252.
  - [ ] F9 ([#187](https://github.com/mateusmacedo/process-platform/issues/187), 5 pontos): colaboração definicional: chaves e mensagens nos fluxos de mensagem. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.16 Parte 2 (#157): eventos de borda, em nove fatias (84 pontos); o desenho é [13-partes/02-eventos-de-borda.md](./13-partes/02-eventos-de-borda.md). Concluída no PR #252. Fatias:
  - [x] B1 ([#189](https://github.com/mateusmacedo/process-platform/issues/189), 13 pontos): Evento de borda em qualquer atividade, na borda inteira, com as regras de cancelActivity. Na `main` pelo PR #248; conferida no Floci em 27/12/2026.
  - [x] B2 ([#190](https://github.com/mateusmacedo/process-platform/issues/190), 13 pontos): Timer de borda por data e por duração, interrompendo ou não. Na `main` pelo PR #248; conferida no Floci em 27/12/2026.
  - [x] B3 ([#191](https://github.com/mateusmacedo/process-platform/issues/191), 13 pontos): Timer de borda cíclico e histórico longo do workflow. Na `main` pelo PR #248; conferida no Floci em 27/12/2026.
  - [x] B4 ([#192](https://github.com/mateusmacedo/process-platform/issues/192), 8 pontos): Erro e escalação na borda: correspondência por código e dados capturados. Na `main` pelo PR #248; conferida no Floci em 27/12/2026.
  - [x] B5 ([#193](https://github.com/mateusmacedo/process-platform/issues/193), 8 pontos): Mensagem e sinal na borda, interrompendo ou não. Na `main` pelo PR #248; conferida no Floci em 27/12/2026.
  - [ ] B6 ([#194](https://github.com/mateusmacedo/process-platform/issues/194), 13 pontos): Evento de borda condicional. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] B7 ([#195](https://github.com/mateusmacedo/process-platform/issues/195), 8 pontos): Multiple e Parallel Multiple na borda. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] B8 ([#196](https://github.com/mateusmacedo/process-platform/issues/196), 5 pontos): Fecho com o subprocesso de evento: Completing, Failing, Terminating e término aninhado. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] B9 ([#197](https://github.com/mateusmacedo/process-platform/issues/197), 3 pontos): Fecho com compensação e cancelamento na borda. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.17 Parte 3 (#158): eventos de início e instanciação, em dez fatias (136 pontos); o desenho é [13-partes/03-inicio-por-evento.md](./13-partes/03-inicio-por-evento.md). Concluída no PR #252. Fatias:
  - [x] F1 ([#198](https://github.com/mateusmacedo/process-platform/issues/198), 13 pontos): Vários Inícios, Início implícito e escolha do Início. Na `main` pelo PR #251.
  - [x] F2 ([#199](https://github.com/mateusmacedo/process-platform/issues/199), 21 pontos): Ativação por vínculo de evento e Início por tempo. Na `main` pelo PR #251.
  - [x] F3 ([#200](https://github.com/mateusmacedo/process-platform/issues/200), 8 pontos): Início por sinal. Na `main` pelo PR #251.
  - [x] F4 ([#201](https://github.com/mateusmacedo/process-platform/issues/201), 21 pontos): Início por mensagem e Conversation. Na `main` pelo PR #251.
  - [ ] F5 ([#202](https://github.com/mateusmacedo/process-platform/issues/202), 5 pontos): Receive Task instanciadora. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] F6 ([#203](https://github.com/mateusmacedo/process-platform/issues/203), 21 pontos): Início condicional e variáveis de ambiente. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] F7 ([#204](https://github.com/mateusmacedo/process-platform/issues/204), 13 pontos): Multiple e Parallel Multiple Start. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] F8 ([#205](https://github.com/mateusmacedo/process-platform/issues/205), 13 pontos): Event-Based Gateway instanciador exclusivo. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] F9 ([#206](https://github.com/mateusmacedo/process-platform/issues/206), 8 pontos): Event-Based Gateway instanciador paralelo. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] F10 ([#207](https://github.com/mateusmacedo/process-platform/issues/207), 13 pontos): Início do Event Sub-Process. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.18 Parte 4 (#159): eventos intermediários, em oito fatias (50 pontos); o desenho é [13-partes/04-eventos-intermediarios.md](./13-partes/04-eventos-intermediarios.md). Concluída no PR #252. Fatias:
  - [x] I1 ([#208](https://github.com/mateusmacedo/process-platform/issues/208), 5 pontos): Lançamento intermediário: nenhum (marco) e escalação. Na `main` pelo PR #250.
  - [x] I2 ([#209](https://github.com/mateusmacedo/process-platform/issues/209), 5 pontos): Mensagens no fluxo normal: captura e lançamento. Na `main` pelo PR #250.
  - [x] I3 ([#210](https://github.com/mateusmacedo/process-platform/issues/210), 3 pontos): Sinais no fluxo normal: captura e lançamento. Na `main` pelo PR #250.
  - [x] I4 ([#211](https://github.com/mateusmacedo/process-platform/issues/211), 8 pontos): Timer intermediário com TimerEventDefinition: data, duração e ciclo. Na `main` pelo PR #250.
  - [ ] I5 ([#212](https://github.com/mateusmacedo/process-platform/issues/212), 5 pontos): Captura condicional no fluxo normal. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] I6 ([#213](https://github.com/mateusmacedo/process-platform/issues/213), 13 pontos): Link: lançamento, captura, par pelo nome e salto. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] I7 ([#214](https://github.com/mateusmacedo/process-platform/issues/214), 8 pontos): Multiple e Parallel Multiple no fluxo normal. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [x] I8 ([#215](https://github.com/mateusmacedo/process-platform/issues/215), 3 pontos): Fechamento do evento intermediário e dos requisitos gerais. Na `main` pelo PR #250.
- [x] 13.19 Parte 5 (#160): eventos de fim, em oito fatias (43 pontos); o desenho é [13-partes/05-eventos-de-fim.md](./13-partes/05-eventos-de-fim.md). Concluída no PR #253. Fatias:
  - [x] T1 ([#216](https://github.com/mateusmacedo/process-platform/issues/216), 13 pontos): Terminate End Event. Na `main` pelo PR #250.
  - [x] T2 ([#217](https://github.com/mateusmacedo/process-platform/issues/217), 8 pontos): Message End Event, com dados. Na `main` pelo PR #250.
  - [x] T3 ([#218](https://github.com/mateusmacedo/process-platform/issues/218), 5 pontos): Fim de erro, de escalação e de sinal. Na `main` pelo PR #250.
  - [ ] T4 ([#219](https://github.com/mateusmacedo/process-platform/issues/219), 5 pontos): Multiple End Event e fluxos de mensagem. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [x] T5 ([#220](https://github.com/mateusmacedo/process-platform/issues/220), 5 pontos): Fim sem resultado e fim implícito. Na `main` pelo PR #253. O Fim implícito (10:10-148 e 10:10-149) saiu do escopo em 27/12/2026, por decisão do mantenedor.
  - [x] T6 ([#221](https://github.com/mateusmacedo/process-platform/issues/221), 3 pontos): Conclusão da instância por nível. Na `main` pelo PR #250.
  - [ ] T7 ([#222](https://github.com/mateusmacedo/process-platform/issues/222), 3 pontos): Os nove tipos: Cancel, compensação e Transaction. Fora da entrega 13: milestone "BPMN: próximas etapas".
  - [ ] T8 ([#223](https://github.com/mateusmacedo/process-platform/issues/223), 1 pontos): Fim de Choreography. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.20 Parte 6 (#161): fluxos de sequência, em dez fatias (69 pontos). Desenho: [13-partes/06-fluxos-de-sequencia.md](./13-partes/06-fluxos-de-sequencia.md). A dependência medida no desenho: a parte 1, da fatia 6.3 em diante (a 6.1 e a 6.2 começam sem outra parte); o fecho dos 156 requisitos pede também as partes 7, 11, 13, 14, 15, 16, 18, 19 e 20 (fatia 6.10). No escopo reduzido, na `main` pelo PR #249.
  - [x] 6.1 ([#231](https://github.com/mateusmacedo/process-platform/issues/231), 3 pontos): nome da ligação que não se perde e barra do caminho padrão nos desvios.
  - [x] 6.2 ([#239](https://github.com/mateusmacedo/process-platform/issues/239), 8 pontos): as quatro partes do elemento onde a ligação prende.
- [x] 13.21 Parte 7 (#162): gateway baseado em eventos (13 pontos, escopo reduzido). Desenho: [13-partes/07-e-12-gateway-de-eventos-e-chamada.md](./13-partes/07-e-12-gateway-de-eventos-e-chamada.md). Na `main` pelo PR #251.
- [x] 13.22 Parte 8 (#163): tarefas, em doze fatias (87 pontos, com a observabilidade). Desenho: [13-partes/08-tarefas.md](./13-partes/08-tarefas.md). A dependência medida no desenho: a parte 1; o fecho dos 103 requisitos pede também as partes 2, 6, 9, 10, 13, 14 e 18 (fatia 8.12). No escopo reduzido, na `main` pelo PR #249.
- [x] 13.23 Parte 9 (#164): recursos e interação humana, em nove fatias (75 pontos). Desenho: [13-partes/09-recursos-e-interacao-humana.md](./13-partes/09-recursos-e-interacao-humana.md). A dependência medida no desenho: a parte 1; a parte 8 só na fatia 9.9. No escopo reduzido, na `main` pelo PR #249.
  - [x] 9.1 ([#224](https://github.com/mateusmacedo/process-platform/issues/224), 5 pontos): atributos de instância e ciclo de vida da tarefa.
  - [x] 9.2 ([#228](https://github.com/mateusmacedo/process-platform/issues/228), 13 pontos): diretório do espaço e vários donos potenciais na tarefa.
- [x] 13.24 Parte 10 (#165): laço padrão e multi-instância, em doze fatias (107 pontos). Desenho: [13-partes/10-lacos-e-multi-instancia.md](./13-partes/10-lacos-e-multi-instancia.md). A dependência medida no desenho: as partes 1 e 2 (eventos); a parte 8 só na fatia 10.12; a parte 14 fecha 11 requisitos. No escopo reduzido, na `main` pelo PR #249.
- [ ] 13.25 Parte 11 (#166): subprocessos. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.26 Parte 12 (#167): dados na atividade de chamada (5 pontos, escopo reduzido). Desenho: [13-partes/07-e-12-gateway-de-eventos-e-chamada.md](./13-partes/07-e-12-gateway-de-eventos-e-chamada.md). Na `main` pelo PR #251.
- [ ] 13.27 Parte 13 (#168): compensação e transação. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.28 Parte 14 (#169): dados, em dezesseis fatias (188 pontos). Desenho: [13-partes/14-dados.md](./13-partes/14-dados.md). A dependência medida no desenho: a parte 1; a parte 8 só em nove requisitos, que fecham na fatia 14.16. No escopo reduzido, na `main` pelo PR #249.
- [x] 13.29 Parte 15 (#170): processo, raias e instâncias, em treze fatias (110 pontos, com a observabilidade). Desenho: [13-partes/15-processo-raias-instancias.md](./13-partes/15-processo-raias-instancias.md). A dependência medida no desenho: a parte 1; a parte 9 só na fatia F5. No escopo reduzido, na `main` pelo PR #249.
  - [x] F1 ([#225](https://github.com/mateusmacedo/process-platform/issues/225), 2 pontos): raia na forma do BPMN.
- [ ] 13.30 Parte 16 (#171): colaboração, em treze fatias (128 pontos, com a observabilidade). Desenho: [13-partes/16-colaboracao.md](./13-partes/16-colaboracao.md). A dependência medida no desenho: a 16.1 não pede nada; a 16.2, a 16.3, a 16.6 e a 16.7 pedem só a base da parte 1, já na `main`, e a 19.1 e a 6.2; as outras esperam a mensagem em execução (F4 a F9 da parte 1) e os eventos de mensagem das partes 2 a 5; da parte 14, só um requisito precisa, no fecho (fatia 16.13), que pede também as partes 3, 11, 15, 17, 18 e 19. O modelo de participantes e de fluxos de mensagem nasce na fatia 16.2, e a F9 da parte 1 (#187) fica com o `messageRef` e as chaves de correlação (combinado entre as duas sessões em 24/12). Saíram na entrega só as fatias abaixo, pelo PR #243; o resto está fora da entrega 13, na milestone "BPMN: próximas etapas".
  - [x] 16.1 ([#241](https://github.com/mateusmacedo/process-platform/issues/241), 8 pontos): cadastro dos parceiros do espaço.
  - [x] 16.2 ([#242](https://github.com/mateusmacedo/process-platform/issues/242), 13 pontos): participantes e fluxos de mensagem no processo, na aba Colaboração.
- [ ] 13.31 Parte 17 (#172): conversações, em catorze fatias (110 pontos, com a observabilidade). Desenho: [13-partes/17-conversacoes.md](./13-partes/17-conversacoes.md). A dependência medida no desenho: as cinco primeiras fatias (17.1 a 17.5, 46 requisitos) pedem só as fatias 16.2, 16.3, 16.6 e 16.7 da parte 16, que não esperam a mensagem em execução; as outras pedem também as chaves e a mensagem da parte 1 (F4, F5 e F9), a 16.8 e a 16.10, o Início por mensagem da parte 3 (F4), o elemento de partição da raia da parte 15 (F5), a 6.3 ou a 10.6 e, no fecho (17.14, 14 requisitos), a coreografia da parte 18. O requisito 10:10-007, da parte 1, fecha na fatia 17.9. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [ ] 13.32 Parte 18 (#173): coreografia, em trinta fatias (265 pontos, com a observabilidade), entregues em oito pacotes, sem issue nova. Desenho: [13-partes/18-coreografia.md](./13-partes/18-coreografia.md). A dependência medida no desenho (seção 5.1) vai além da parte 16: as partes 1 a 8, 10, 11, 13 a 15, 17, 19 e 20, cada uma em fatias diferentes. As treze primeiras fatias (18.1 a 18.13, 143 requisitos e 110 pontos) não esperam a mensagem em execução: pedem a 16.2, a 16.3, a 16.6 e a 16.7, e a 19.3 e a 19.4 para as formas; a primeira espera a 16.6. As fatias 16.13 e 17.14 usam a 18.1, a 18.2, a 18.4, a 18.8, a 18.9, a 18.12, a 18.14 e a 18.18. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [ ] 13.33 Parte 19 (#174): artefatos e notação, em treze fatias (112 pontos). Desenho: [13-partes/19-artefatos-e-notacao.md](./13-partes/19-artefatos-e-notacao.md). A dependência medida no desenho: a parte 1, da fatia 19.3 em diante (a 19.1 e a 19.2 começam sem outra parte); 101 requisitos fecham com as outras partes, nas fatias 19.11, 19.12 e 19.13. Saíram na entrega só as fatias abaixo, pelos PRs #233 e #243; o resto está fora da entrega 13, na milestone "BPMN: próximas etapas".
  - [x] 19.1 ([#238](https://github.com/mateusmacedo/process-platform/issues/238), 5 pontos): linhas, rótulos e pontos do diagrama.
  - [x] 19.2 ([#232](https://github.com/mateusmacedo/process-platform/issues/232), 8 pontos): impressão do diagrama em páginas, com Off-Page Connector.
  - [x] 19.3 ([#244](https://github.com/mateusmacedo/process-platform/issues/244), 13 pontos): formas da BPMN nos eventos, nas tarefas e nos desvios.
- [ ] 13.34 Parte 20 (#175): conformidade e intercâmbio, em 31 fatias (306 pontos, com a observabilidade). Desenho: [13-partes/20-conformidade-e-intercambio.md](./13-partes/20-conformidade-e-intercambio.md). A dependência medida no desenho: as nove primeiras fatias (20.1 a 20.9, 89 pontos) não esperam nenhuma parte; as do meio esperam só a fatia que cria cada elemento; as cinco do fecho (20.27 a 20.31) esperam as partes 1 a 19. O desenho acha 138 requisitos dos capítulos 12, 14 e 15 e das seções 7.6, 8.1 e 8.2 que nenhuma lista tem (Anexo B): entram com o aval do mantenedor (D01). Entrega em seis pacotes, todos dentro da #175. Fora da entrega 13: milestone "BPMN: próximas etapas".
- [x] 13.35 Fechamento: conferência no Floci com um processo por elemento, em 27/12/2026 ([roteiro e resultado](./13-levantamento/conferencia-final.md)). O status update no Project e o fechamento da milestone 23 vêm logo depois do merge do PR #253 e ficam registrados na #151.
- [x] 13.36 Continuidade entre sessões na troca de conta ([#226](https://github.com/mateusmacedo/process-platform/issues/226), trabalho transversal de 24/12/2026): nota comum com um bloco por sessão (`tools/ai/session-note.mjs`) e a rule `session-continuity`; entrou com o primeiro pacote da parte 1.

## Riscos

- **Tamanho**: 2.687 requisitos a implementar. A entrega atravessa várias sessões; a retomada é por este plano, pelo "Registro" e pelas listas de `13-requisitos/`.
- **Versões publicadas**: todo comportamento novo entra por número de semântica novo, para as versões já publicadas não mudarem.
- **Determinismo do workflow**: o interpretador não lê relógio, aleatório nem faz I/O ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)); cada mudança no workflow do Temporal precisa de marcador de versão.
- **Especificação**: a base é a 2.0, e o texto tem contradições (P13-04) e lacunas (P13-05).
- **Material do levantamento**: os arquivos com todas as citações (mapa, requisitos e matriz) estão em [13-levantamento/](./13-levantamento/README.md). O texto extraído da especificação não está no repositório, porque a licença de redistribuição não foi conferida; o guia da pasta diz de onde ele veio.

## Validação

- Por fatia: checagens locais da rule `local-ci-first` e a esteira do PR (testes, build, e2e e Sonar).
- Por parte: suíte de conformidade com os casos da parte e conferência pela tela no Floci.
- No fim: um processo por elemento montado, publicado e executado pelo painel no Floci.

## Critérios de aceite

Critérios de 24/12/2026, trocados pelos do [escopo reduzido](#escopo-reduzido-mantenedor-25122026) no dia seguinte. Ficam como registro.

- [ ] As 20 partes estão na `main`, cada uma com a tela entregue junto do backend.
- [ ] Todo requisito de `13-requisitos/` está em "atendido", com o caso da suíte de conformidade.
- [ ] Versões de processo já publicadas continuam rodando como estão.
- [ ] Um processo por elemento foi montado, publicado e executado pelo painel no Floci.

## Registro

- 24/12/2026: a entrega foi reaberta pelo mantenedor: a primeira passagem ficou só na notação visual. Levantamento refeito do zero, com tudo conferido por script: mapa da plataforma (354 combinações), requisitos da especificação BPMN 2.0 (3.055) e matriz (368 atendidos, 778 parciais e 1.909 ausentes). Milestone 23 reaberta, com prazo planejado em 15/01/2027; issue da entrega #151 e sub-issues #152 a #175. Decisões no [relatório](./13-relatorio-de-decisoes.md), seção "Retomada de 24/12/2026".
- 24/12/2026: 13.11 concluído: PR #176 na `main` (`ffd4cef94`), com 12 checks verdes e o Sonar em A; issue #152 fechada. Abertas três frentes com arquivos exclusivos: a trava (#154, branch `chore/GH-154-scope-and-milestone-guard`), a suíte de conformidade (#153, branch `test/GH-153-bpmn-conformance-suite`) e o primeiro passo da parte 1 (#156).
- 24/12/2026: 13.13 concluído: PR #177 na `main` (`5ef9ec906`), issue #154 fechada; a rule `scope-confirmation` e as duas recusas do `issue-create.mjs` valem a partir daqui. Suíte de conformidade no PR #178 (64 casos, compilada; os casos rodam na esteira). Primeiro passo da parte 1 feito: 199 requisitos conferidos de novo, nove fatias (#179 a #187) que somam 128 pontos, contra os 34 estimados; a estimativa das outras partes fica a rever no primeiro passo de cada uma. Achados do Escoteiro (#155) prontos para o PR.
- 24/12/2026: 13.12 e 13.14 concluídos: PR #178 (`8adf06af9`) e PR #188 (`c3a232c41`) na `main`; issues #153 e #155 fechadas. O mantenedor definiu às 13:58 que os PRs saem em pacotes de issues, e não um por issue. Primeiro passo das partes 2 a 5 feito, com as fatias registradas: parte 2 em #189 a #197 (84 pontos), parte 3 em #198 a #207 (136), parte 4 em #208 a #215 (50) e parte 5 em #216 a #223 (43). Núcleo da fatia F1 (#179) escrito e compilando; execução e painel em andamento na branch `feat/GH-179-bpmn-errors`, que recebe também as fatias F2 e F3 antes do PR.
- 25/12/2026: PR #247 na `main` às 19:05 (`24d72140`): F1 a F6 da parte 1, issues #179 a #184 fechadas; os critérios que dependem do Floci ficam para a conferência final.
- 25/12/2026: o mantenedor reduziu o escopo ao uso prático em processos internos de empresas. O que saiu foi para a milestone "BPMN: próximas etapas".
- 26/12/2026: PRs #248 (`84f50ebb8`, eventos de borda e interfaces de serviço), #249 (`d4b4b9aad`, fluxos, tarefas, pessoas, repetições, dados e raias) e #250 (`1b87ee450`, eventos no meio do fluxo e Fins) na `main`.
- 27/12/2026: PRs #251 (`df4ecf222`, Início por evento, gateway de eventos e dados na chamada) e #252 (`f3888b023`, importação de contratos) na `main`. Partes 1 a 4 concluídas.
- 27/12/2026: conferência no Floci, com todos os roteiros aprovados pelo painel e os sinais vistos na pilha de observabilidade. Ela achou defeitos que os testes não pegavam, corrigidos no PR #253, que fecha a parte 5 e a entrega. O resultado está em [conferencia-final.md](./13-levantamento/conferencia-final.md), e as decisões, no [relatório](./13-relatorio-de-decisoes.md).

## Primeira passagem: notação visual (#147 e #149, 24/12/2026)

O que segue é o plano da primeira passagem, como foi escrito e executado. Ela entregou o símbolo, a legenda e a busca, e ficou aquém do pedido.

Cabeçalho da época: Estado: concluída em 24/12/2026 | Issue da entrega: [#147](https://github.com/mateusmacedo/process-platform/issues/147) (milestone `13 Catálogo de nós BPMN`) | Depende de: 02, 12 | Relatório: [13-relatorio-de-decisoes.md](./13-relatorio-de-decisoes.md)

### Objetivo

Quem modela um processo em `/processos` acha e reconhece cada nó pelo símbolo da notação BPMN: na biblioteca de blocos, no seletor aberto numa conexão e no canvas. O resultado é uma **notação visual inspirada em BPMN**, sem compatibilidade com BPMN 2.0 (sem importar nem exportar XML): o grafo do produto continua sendo o contrato, e o interpretador do grafo, a única semântica (ADR 0039).

### Estado atual (com evidência)

O que já funciona e não é refeito:

- Biblioteca de blocos agrupada por categoria, com arraste e inserção pelo botão "+" (`processos/block-palette.tsx`), e seletor de bloco na conexão e na ligação solta (`processos/block-picker.tsx`).
- Catálogo de 20 tipos lido do serviço `process` (`GET /node-types`), que limita o que a biblioteca oferece e dá o limite de entrada e o modo de saída (`processos/block-catalog.ts`, `use-block-catalog.ts`).
- Nós de eventos, atividades, desvios, subprocesso e anotação no React Flow (`processos/nodes/`), com raias, exceção presa à borda (traço contínuo ou tracejado) e o símbolo dos desvios (×, ○, +, ↻).
- Regras do grafo em funções puras, sem React Flow (`processos/model/`, ADR 0016).

O que falta:

- A biblioteca e o seletor mostram só texto: sem símbolo, sem busca e sem o nome pelo qual quem conhece BPMN procura o elemento.
- "Aguardar evento" e "Temporizador" são da categoria Eventos e são desenhados como atividade (`nodes/node-types.ts`); as atividades não têm marcador de tipo.
- O ícone do Início não muda com o gatilho (mensagem, agendamento), e o do Evento de exceção não muda com o gatilho (erro, tempo esgotado) (`nodes/event-node.tsx`).

### Escopo

**Modelo do editor (`processos/model`, funções puras)**

- `block-notation.ts`: a notação de cada tipo (forma, marcador, nome equivalente em BPMN, se é adaptação do produto e termos de busca) e a notação de um nó conforme a configuração dele.
- `block-search.ts`: a busca de tipos de bloco, sem acento nem maiúsculas, por começo de palavra, no nome, na dica, no nome em BPMN e nos termos (`block-notation-keywords.ts`).
- `text-match.ts`: a normalização de texto que `search.ts` já tinha, agora com dois consumidores.

**Tela (`processos`)**

- `block-symbol.tsx`: o símbolo da notação, decorativo, usado na biblioteca, no seletor e nos nós.
- Biblioteca e seletor: símbolo, nome em BPMN e campo "Buscar bloco", com o aviso "Nenhum bloco encontrado.".
- Nós do canvas: o símbolo do tipo à esquerda do nome, dentro do bloco de sempre; "Aguardar evento" e "Temporizador" desenhados como eventos. O diagrama da execução herda os nós.
- Painel de propriedades: a legenda da notação do bloco selecionado, que segue a configuração dele.

**Serviço `process`, BFF e contrato**: sem mudança.

**Documentação**: ADR 0016 (a decisão da notação) e README do painel.

### Fora de escopo

- Importar ou exportar XML BPMN 2.0 e conformidade com a especificação.
- Tipos de nó novos; mudança de semântica, de validação, de simulação ou de publicação; campo novo no grafo.
- Troca do React Flow; formas puras do BPMN no lugar do bloco (o arranjo supõe o bloco de 180 por 64).

### Passos

- [x] 13.1 Milestone 23, issue #147 pelo `issue-create.mjs`, worktree `GH-147` e branch `feat/GH-147-bpmn-node-catalog`; plano e relatório.
- [x] 13.2 Modelo: `block-notation.ts`, `block-search.ts` e `text-match.ts`, com testes; `block-symbol.tsx` e o SCSS do símbolo, com testes.
- [x] 13.3 Biblioteca e seletor: símbolo, nome em BPMN e busca, com testes.
- [x] 13.4 Nós do canvas: símbolo e marcador por configuração; "Aguardar evento" e "Temporizador" como eventos, com testes.
- [x] 13.5 E2E do catálogo (`backoffice-e2e`) e documentação (ADR 0016 e README do painel).
- [x] 13.6 Revisão por dimensões, com conferência de cada achado, e correções.
- [x] 13.7 Checagens locais da rule `local-ci-first`, PR em rascunho, esteira verde, Sonar em A e merge.
- [x] 13.8 Conferência final no painel do Floci, com o código na `main`; issue e milestone fechadas, status update no Project e worktree removida.

### Riscos

- **Medida dos blocos**: o arranjo automático e a exceção presa à borda supõem o bloco de 180 por 64. O símbolo entra dentro do bloco, sem mudar a largura mínima.
- **Testes que procuram texto no canvas e na biblioteca**: o símbolo é decorativo (`aria-hidden`) e os nomes "Inserir <bloco>" não mudam, para os testes de unidade e o e2e que já existem continuarem valendo.
- **Tipos sem par exato no BPMN** (Laço, Aprovação): o catálogo os marca como adaptação, em vez de dar um nome BPMN que não vale.
- **Conferência visual**: o painel do Floci só mostra a mudança depois do merge; defeito visual achado ali é corrigido numa rodada só.
- **Máquina**: disco em 95%, e o painel do Floci roda da worktree `GH-116`; conferir os dois antes do 13.8.

### Validação

- Na máquina, uma vez, antes do push: `pnpm format:check`, as checagens de texto (`check-instructions`, `check-floci-only`, `check-legacy-name`), `pnpm nx sync:check`, `pnpm nx affected -t lint` e `-t typecheck` (rule `local-ci-first`). O painel não tem `typecheck` próprio: os tipos dele são conferidos pelo `next build` da esteira.
- No GitHub, desde o PR em rascunho: testes, build, e2e no Chromium e análise do Sonar.
- No Floci, uma vez, no fim: a tela `/processos` no navegador.

### Critérios de aceite

Os da issue [#147](https://github.com/mateusmacedo/process-platform/issues/147).

### Registro da primeira passagem

- 24/12/2026: plano criado e 13.1 concluído. Milestone 23 (`13 Catálogo de nós BPMN`, prazo 25/12), issue #147 (`In Progress`, P1, estimativa 5) e worktree `.claude/worktrees/GH-147`, criada da `main` remota (`16795311e`), com as dependências instaladas.
- 24/12/2026: 13.2 a 13.5 concluídos por quatro agentes com listas exclusivas de arquivos (fundação; biblioteca e seletor; nós; e2e e documentação). Validação: os specs do Vitest ligados a cada parte, todos passando; nada de suíte inteira, build ou e2e na máquina.
- 24/12/2026: 13.6 concluído. Revisão em três dimensões com conferência de cada achado: nove achados menores e um ponto extra, nenhum bloqueante. Corrigidos: busca por começo de palavra, termos das variações, legenda da notação no painel de propriedades, texto longo no bloco, contraste no seletor e auxiliares de teste; registrado que o modo do Temporizador não muda o marcador. As correções foram conferidas por um verificador independente (sete itens certos).
- 24/12/2026: checagens locais do 13.7 passando (Biome no repositório inteiro, checagens de texto, `sync:check`, `affected -t lint` e `-t typecheck` e `tsc` do painel).
- 24/12/2026: PR [#148](https://github.com/mateusmacedo/process-platform/pull/148) aberto em rascunho, com 8 commits. Os 12 checks passaram na primeira rodada, com o e2e novo; no Sonar do PR, quality gate `OK`, notas do código novo em A, cobertura do código novo em 99,3%, duplicação em 0%, sem achado aberto nem hotspot.
- 24/12/2026: 13.7 concluído. A esteira do último commit passou nos 12 checks, e o PR #148 entrou na `main` por rebase às 04:41 (`4703312a2` a `ce1ff6a62`); a issue #147 fechou com ele.
- 24/12/2026: 13.8 concluído pela issue [#149](https://github.com/mateusmacedo/process-platform/issues/149). O painel do Floci foi reaplicado do checkout principal, já na `main`, e a tela `/processos` foi conferida no navegador nos dois temas: biblioteca com símbolo, legenda e busca; os 20 tipos no canvas; legenda nas propriedades seguindo o gatilho; seletor da conexão com a busca e contraste de 4,56:1 no ponteiro. Divergência aceita: três atividades com o nome padrão ficam mais largas que os 180 px que o arranjo automático supõe, sem sobreposição. Detalhes e achados do Escoteiro no relatório de decisões.
- 25/12/2026: PR [#243](https://github.com/mateusmacedo/process-platform/pull/243) na `main` por rebase às 16:18 (77 commits, ponta `98a03b9a4`), com as fatias 6.2, 16.1, 16.2, 19.1 e 19.3, a correção da escolha de projetos da esteira ([#245](https://github.com/mateusmacedo/process-platform/issues/245)) e as lacunas de observabilidade da base. A primeira rodada reprovou só por três achados do Sonar; na segunda, os 13 checks passaram, sem achado aberto, com 99,5% de cobertura e 0% de duplicação no código novo. Fecharam #238, #239, #241, #242, #244 e #245. Faltam o `flociTest` do uso dos parceiros e a conferência no navegador, que ficam para o fim da entrega.
