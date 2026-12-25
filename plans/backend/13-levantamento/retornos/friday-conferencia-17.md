# Conferência da parte 17: Conversações (#172)

Entrega 13. Código conferido: `main` em `292dd0fd2`, 24/12/2026. Lista de base: `13-requisitos/conversacoes.md` (levantamento em `b1bde5205`). O detalhe de cada requisito, com o que falta por camada, as citações e as buscas, está em `conferencia-17/conferencia.json`.

## Resultado

- Nenhum elemento de conversação existe na plataforma. Os 90 requisitos continuam em aberto: 89 ausentes e 1 parcial.
- A pendência P13-02 parte de uma premissa que o texto não sustenta por inteiro: o capítulo 13 diz, sim, o que a conversa faz na criação da execução. O que falta é menor, e está no ponto do 05:05-001.
- Tudo depende do modelo de participantes e de fluxos de mensagem (fatia F9 da parte 1, #187), ainda não iniciado.
- O plano diz que a 17 depende só da 16. Ela depende também da 1 e, em parte, da 18, da 3 e da 15.

**A `main` andou durante a conferência.** O PR #229, com a base da parte 1 (F1 a F3: erros, escalações e sinais), foi mesclado em 24/12/2026 às 23:28 (commit `1504c5ede`, 574 arquivos). O pedido manda ler o código em `292dd0fd2`, e tudo aqui vale para esse commit: o código novo não foi lido. A ausência de conversação não deve mudar, porque a F9 é outra fatia, mas isso não foi conferido, e linhas citadas podem ter mudado de lugar. Para reconferir com a pasta de leitura atualizada: `buscas.py`, `montar.py`, `check_citations.py` e `confere_ids.py`, nesta ordem; os dois primeiros param com o nome do que mudou.

## Contagem

| Estado   | Levantamento | Conferência |
| -------- | -----------: | ----------: |
| atendido |            0 |           0 |
| parcial  |            1 |           1 |
| ausente  |           89 |          89 |
| total    |           90 |          90 |

- Os ids do JSON são exatamente os 90 da lista, conferidos por script. A lista tem 92 linhas que começam com `- **`: 90 requisitos e os 2 pontos que pedem decisão, que repetem ids.
- 322 citações de código conferidas com o `check_citations.py`, nenhuma divergente: 307 nos requisitos, sobre 74 pontos distintos do código, e 15 nos pré-requisitos. As 82 do mapa abaixo e as 240 da especificação passaram na mesma regra, por script próprio.
- A pasta conferida é igual ao commit: os 5.889 arquivos foram comparados com o git, e só o `gradlew.bat` difere, pelo fim de linha CRLF.

## O que mudou desde o levantamento

**Nenhum requisito mudou de estado.** As 265 citações que o levantamento deu a esta parte continuam no código, nas mesmas linhas (com a tolerância de 3 do script). Entre `b1bde5205` e `292dd0fd2` não há nenhuma linha diferente no código de produção de `process-graph`, `process-document`, `process-cel`, `contracts`, `process`, `integration` e `infra`; no `run`, só um script de teste mudou.

| Requisito | Antes | Depois | Motivo | Citação |
| --------- | ----- | ------ | ------ | ------- |
| nenhum    | -     | -      | -      | -       |

O que entrou e toca a parte, sem mudar estado:

- A raia virou retângulo fechado (issue #225, PR #227). Não é Pool, mas mostra como desenhar um contêiner atrás dos blocos (04:04-115, 05:05-002).
- A linha do editor e a da execução usam um componente comum com marca no começo (issue #231, PR #233). É onde a linha dupla do elo pode entrar (05:05-060).
- Há um terceiro desenho, a impressão (issue #232, PR #233), que reusa as linhas da execução. Hexágono e elo precisam sair nos três: editor, execução e impressão.
- A suíte de conformidade tem estrutura e índice (issue #153, PR #178). Dos 90 requisitos, 21 estão no índice, nenhum com caso.

Casos de fronteira:

- **05:05-010** fica parcial: um processo de orquestração já executa o envio (atividade do catálogo) e a espera (sinal que chega de fora). As trocas não pertencem a conversa nenhuma, e a mensagem de um processo não chega a outro. Citação: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1598`: `calls.runActivity(node, activation, attempt, connection, values)`.
- **05:05-009** fica ausente. Metade dele (o processo troca por um participante só) é o mesmo fato do 05:05-010. Quem preferir a leitura larga o passa a parcial; o que falta não muda.
- **05:05-007** fica ausente. A requisição HTTP é um pedido com resposta, mas dentro de uma atividade, sem conversa.

## Pontos que a lista marca como `pede decisão` (2)

- **05:05-001** `Conversation diagram (visão de Collaboration)`: O texto não define execução nem ciclo de vida de Conversation (só a correlação e que as trocas são executadas por um processo de orquestração), e o pedido do mantenedor exige que tudo seja executável: falta decidir o que 'executar' uma conversação significa.
  - Fato conferido: A lacuna é menor do que a lista e a pendência P13-02 dizem. A especificação dá quatro pedaços da execução: 1) a primeira mensagem preenche ao menos uma chave da conversa, e as seguintes casam por ela ou preenchem as que faltam (linhas 4613 a 4619, que falam em "Conversation instance"); 2) o Início que divide a conversa com outro só cria a execução se ela não existe para aquela conversa, e os seguintes vão para ela (linhas 19849 a 19853 e 20480 a 20482, no capítulo 13); 3) os gatilhos de mensagem do Parallel Event Gateway de início precisam ser da mesma conversa (linhas 20362 a 20365); 4) o escopo de uma execução inclui as conversas em andamento nele (linhas 13000 a 13006). O que falta é quem guarda a conversa quando há dois ou mais processos, quando ela acaba (só a junção fala em fim, linhas 6618 e 6619) e o que a tela mostra dela. O capítulo 9 não é exigido pela conformidade de execução (linhas 5761 a 5764).
- **05:05-046** `CallConversation`: Redação divergente: este requisito fala em 'conversação global ou GlobalConversation', e 05-048 e 05-050 (Table 9.12) dizem Collaboration ou GlobalConversation. Recomendação: seguir a tabela (calledCollaborationRef: Collaboration [0..1], que pode ser uma GlobalConversation).
  - Fato conferido: A linha 6703 diz "a global Conversation or a GlobalConversation", e as linhas 6705 a 6708 e a Table 9.12 (linhas 6731 e 6732) dizem GlobalConversation ou Collaboration. A Table 12.34 (linhas 19060 a 19068, página 440 do PDF) tem só esses dois casos, cada um com a sua forma, e o metamodelo dá `calledCollaborationRef: Collaboration`. A recomendação da lista se sustenta. Outra redação errada toca o elemento: a Table 10.23, da CallActivity, diz que Conversation e "GlobalCommunication" não podem ser chamadas "by the Call Conversation element" (linhas 9018 a 9021), quando fala da Call Activity.

## Pontos que a lista não marca

Vistos na conferência. Também pedem decisão antes do desenho. O texto traz os fatos; a escolha fica para o passo do desenho.

- **P17-A. De quem é o diagrama de conversação.** O texto o descreve de dois modos: visão de uma Collaboration (linhas 6403 a 6405) e visão de todas as conversações de um domínio (linhas 6469 a 6473). A colaboração definicional de um processo também leva conversações (linhas 5813 a 5816 e 7415 e 7416). O desenho da parte 1 guarda a colaboração dentro do documento de um processo (F9), e um domínio como o da Figura 9.18, com dez participantes, não cabe ali. Depende da resposta ao P16-A (onde mora a colaboração): esta parte não tem como escolher sozinha. Toca: 01:01-014, 04:04-011, 04:04-014, 04:04-146, 05:05-001, 05:05-002, 05:05-011, 05:05-054.
- **P17-B. O que é a conversa em execução: quem cria, quem guarda e quando acaba.** Ver os fatos do 05:05-001. A plataforma não tem nada acima da execução, a não ser a relação entre mãe e filha. O desenho da parte 3 (D13 e fatia F4) já prevê uma classe `Conversation` no `run`, para um processo e um valor de chave, reservada por escrita condicional e solta quando a execução acaba. Se esta parte criar outra, ficam duas conversas. Falta decidir se a da parte 3 já nasce servindo a vários processos. Seis requisitos do tipo `semantica` (05:05-015, 05:05-017, 05:05-018, 05:05-040, 05:05-062 e 05:05-071) estão no índice da suíte e não têm interpretador nas camadas da lista: a prova deles depende desta decisão. Toca: 01:01-014, 04:04-028, 05:05-001, 05:05-007, 05:05-010, 05:05-015, 05:05-017, 05:05-018, 05:05-019, 05:05-020, 05:05-024, 05:05-025, 05:05-035, 05:05-040, 05:05-062, 05:05-071, 10:10-317.
- **P17-C. Conversação sem chave.** A Conversation agrupa por conceito, por chave ou pelos dois (linhas 6659 e 6660), e a correlação é opcional ("can share", linha 6416). Sem chave não há como identificar a conversa em execução. A D20 da parte 1 entrega a mensagem sem chave só quando há uma única espera. Falta decidir se a conversação sem chave tem conversa em andamento ou se só agrupa. Toca: 01:01-035, 04:04-028, 05:05-004, 05:05-034, 05:05-035.
- **P17-D. De quem é a chave do nó e quantas são.** A Table 9.10 dá uma lista (linhas 6653 e 6654); o metamodelo e a Figura 9.22 dão a lista contida no nó; o XSD dá uma referência única, `correlationKeyRef` (linha 7157). A F9 da parte 1 guarda as chaves nas definições do processo (D26). Falta decidir se o nó tem chaves próprias ou aponta as declaradas, e como a tela mostra a soma: as do nó, as dos níveis de cima, as da colaboração e as de quem chama (linhas 4564 a 4571). Toca: 01:01-035, 04:04-014, 05:05-018, 05:05-019, 05:05-034, 05:05-045.
- **P17-E. Dois participantes, e o mesmo Pool nas duas pontas.** A Table 9.10 e a Figura 9.22 exigem dois ou mais participantes (linha 6647). A Figura 9.18 (página 156 do PDF) tem a conversa Arrival/Pickup Confirmation com os dois elos no mesmo Pool, o do Carrier, que é multi-instância. O XSD aceita zero (linha 7153). Falta decidir se o participante multi-instância conta como dois. Falta também dizer se a Sub-Conversation usa todos os participantes da de cima ("shares", linha 6677) ou parte deles ("from the list", linha 6647). Toca: 05:05-012, 05:05-031, 05:05-032, 05:05-036, 05:05-041.
- **P17-F. participantRefs e elos: qual manda, e quem pode ser ponta.** A tabela diz que a referência é vista por um elo (linhas 6647 e 6648): guardar os dois permite divergência. Na Figura 9.28 uma conversação tem três elos para o mesmo Pool, um por etapa, então elo e participante não são um para um. A Figura 9.29 (página 164) só dá Task e Event como pontas dentro do Pool; o texto (linhas 6344 e 6782), a Figura 9.28, que liga uma atividade de chamada, e o metamodelo dão qualquer atividade. Toca: 04:04-016, 05:05-028, 05:05-031, 05:05-059, 05:05-061, 05:05-065, 05:05-066.
- **P17-G. Um ou muitos, e o mínimo zero.** A linha 6529 diz que nas conversações a multiplicidade é um ou mais, e não zero ou mais. O padrão de `minimum` na Table 9.5 é 0 (linha 6147). Falta decidir o que vale para o participante sem mínimo declarado que entra numa conversação. O texto também diz que a restrição é da associação do participante à conversação (linhas 6526 e 6527), mas o marcador é do Pool: o mesmo Pool não consegue ser um numa conversa e muitos em outra. Toca: 05:05-013, 05:05-014.
- **P17-H. Quantas associações e quantas pontas.** São três respostas para a mesma pergunta. Table 9.1 e XSD: a colaboração tem zero ou mais associações (linhas 5809 e 7077); Figura 9.31 (página 166) e metamodelo: uma só. Table 9.14: de dentro [0..1] e de fora [0..*] (linhas 6918 a 6923); XSD e Figura 9.31: exatamente uma de cada lado (linhas 7104 e 7105). A leitura mais larga é a das tabelas; a importação de XML (parte 20) só traz a forma estreita. Toca: 04:04-013, 05:05-072, 05:05-073, 05:05-075, 05:05-076.
- **P17-I. O alvo da Call Conversation.** O alvo é opcional (linha 6732), mas a forma depende dele e a Table 12.34 não dá forma para o nó sem alvo. O texto não fala em versão: é a dúvida de `perguntas-em-aberto.md:32`, e a plataforma já fixa a versão ao chamar um processo. Uma Collaboration pode chamar outra que chama a primeira: na chamada de processo há um teto de cinco níveis, e o texto pede níveis sem limite (linhas 6604 e 6605). O participante chamado sem par também não tem regra: a Table 9.12 aceita a lista vazia, e a linha 6867 fala em ligar cada participante. Toca: 04:04-011, 04:04-082, 04:04-109, 05:05-021, 05:05-022, 05:05-046, 05:05-047, 05:05-048, 05:05-050, 05:05-051, 05:05-052, 05:05-054, 05:05-057, 05:05-071.
- **P17-J. Sobreposição, divisão, junção e refatoração não têm elemento.** O texto descreve os quatro como relação entre conversações (linhas 6607 a 6620), sem elemento, atributo nem marca no desenho. A sobreposição cabe no metamodelo: um fluxo pode estar em várias conversações (Figura 9.22). As outras três dizem o que acontece no tempo. Falta decidir como a pessoa declara cada uma, e se a plataforma deduz do modelo (o fluxo em comum e as chaves) ou se há um atributo próprio. Toca: 04:04-027, 05:05-023, 05:05-024, 05:05-025, 05:05-026, 05:05-033.
- **P17-K. Abrir e expandir: no mesmo desenho ou em outro nível.** Nas Figuras 9.17, 9.20 e 9.21 o conteúdo toma o lugar do hexágono entre os mesmos Pools. O painel de hoje abre o subprocesso num canvas à parte. A Table 12.34 não dá atributo de expandido para o nó de conversação (página 440), ao contrário do Sub-Process. Falta decidir se expandir é só vista e onde guardar a posição do que estava fechado. O elo não expandido (linha 6782) tem a mesma dúvida. Toca: 05:05-006, 05:05-017, 05:05-022, 05:05-039, 05:05-040, 05:05-061.
- **P17-L. A raia que representa uma conversação.** O texto usa MUST para as etapas da raia, inclusive aninhadas e chamadas (linhas 6966 e 6967). A decisão D16 da parte 15 (elemento de partição da raia, fatia F5 dela) lista Resource, Interface, Participant e CategoryValue: falta acrescentar Conversation. Pela regra dela, a raia contém os nós que referenciam o elemento, e aqui sobra decidir o que fazer com a etapa que não troca mensagem. Toca: 04:04-115.
- **P17-M. O elo até uma atividade que não envia nem recebe.** O elo indica que a atividade troca mensagem da conversação em algum nível de dentro (linhas 6782 a 6784). Falta decidir se a publicação recusa ou avisa quando nenhum nível o faz, e o que vale para atividade sem nível de dentro (uma tarefa de usuário). É o mesmo ponto 5 do lote 2 da parte 16, sobre o destino do Message Flow. Toca: 05:05-062.
- **P17-N. A ordem entre as partes 17, 18 e 3.** O plano diz que a 17 depende só da 16. Requisitos desta parte precisam da Choreography, que é da 18, para existir ou para ser provados. O 10:10-317 precisa da fatia F4 da parte 3, e o 04:04-115, da F5 da parte 15. Na outra direção, o 10:10-007, da parte 1, espera esta parte para fechar (desenho da parte 1, D33). Falta decidir se a 17 fecha depois da 18 ou se esses requisitos ficam numa fatia final, com a 18 já na main. Toca: 04:04-013, 04:04-015, 04:04-110, 05:05-008, 05:05-009, 05:05-015, 05:05-016, 05:05-051, 05:05-058, 05:05-072, 05:05-073, 05:05-074, 05:05-075, 05:05-076, 10:10-317.

## Perguntas em aberto que tocam a parte

Nenhuma das 122 perguntas cita conversação. Estas 11 tocam a parte pela mensagem, pela correlação ou pela colaboração. A ligação com os requisitos é desta conferência.

| Pergunta (texto da lista)                                                                                                                                                                  | Linha | Situação                                                                                                                                                                                                              | Toca                                       |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----: | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------ |
| Um MessageFlow sem execução do outro lado (caixa preta) exige confirmação de entrega para o fluxo de sequência seguir? (dados-participantes-artefatos#47; sem resposta no texto)           |     8 | Respondida no desenho da parte 1 (D22): o envio conclui ao enviar. Para esta parte, a conversa com participante de fora só tem um lado registrado.                                                                    | 05:05-007, 05:05-010                       |
| Um StartEvent de mensagem cria uma instância nova para cada mensagem, mesmo com instância já ativa? (dados-participantes-artefatos#50; sem resposta no texto)                              |     9 | O texto responde: cria, menos quando o Início divide uma Conversation com outros e já há execução para ela (linhas 19849 a 19853 e 20480 a 20482). A lista a dá como sem resposta. A parte 3 trata dela em D13 e D14. | 10:10-317                                  |
| Publicar um Collaboration publica todos os processos participantes juntos? (dados-participantes-artefatos#54; sem resposta no texto)                                                       |    10 | Aberta, da parte 16. Vale igual para publicar a GlobalConversation e a colaboração chamada.                                                                                                                           | 04:04-011, 05:05-001, 05:05-050, 05:05-054 |
| calledElement sem indicação de versão significa a última versão publicada ou a versão fixada na implantação? (subprocessos-chamadas-transacoes#28; sem resposta no texto)                  |    32 | Aberta, da parte 12. A mesma dúvida vale para o calledCollaborationRef.                                                                                                                                               | 05:05-050                                  |
| A Message de uma SendTask precisa ser correlacionada com a de uma ReceiveTask ou evento de captura, e por qual chave? (tarefas-lacos-recursos#10; sem resposta no texto)                   |    36 | Respondida no desenho da parte 1 (D20): pelo nome e pelas chaves. Esta parte acrescenta as chaves do nó de conversação.                                                                                               | 01:01-035, 05:05-018, 05:05-034, 05:05-035 |
| Num Collaboration com mais de um Participant executável, cada um é uma instância independente? (04-208; resposta parcial)                                                                  |    47 | Aberta, da parte 16. O exemplo da linha 6527 fala em uma instância de um participante conversando com várias de outro.                                                                                                | 05:05-010, 05:05-013                       |
| Qual é o efeito de participantMultiplicity em execução? (04-209; resposta parcial)                                                                                                         |    48 | Aberta, da parte 16.                                                                                                                                                                                                  | 05:05-013, 05:05-014                       |
| Como a mensagem (messageRef/operationRef) é correlacionada ao criar a instância? (10-327, 11-206; resposta parcial)                                                                        |    50 | Respondida no desenho da parte 1 (D03) e no da parte 3 (D13).                                                                                                                                                         | 10:10-317                                  |
| Mensagem que chega antes de o evento estar esperando deve ser guardada? (10-406, 11-256; resposta parcial)                                                                                 |    64 | Respondida no desenho da parte 1 (D18), à espera do mantenedor: guarda pelo prazo declarado na Message.                                                                                                               | 05:05-010, 05:05-023                       |
| O sinal endereçado a uma ativação (execução e activationId), sem messageRef nem correlação, atende ao que a especificação pede de um catch de mensagem? (10-407, 11-257; resposta parcial) |    65 | Respondida no desenho da parte 1 (D19): é resolução direta. Por ela a troca não entra em conversa nenhuma.                                                                                                            | 05:05-010                                  |
| O mecanismo atual, endereçado a uma ativação, corresponde a mensagem e não a sinal na especificação? (10-410; resposta parcial)                                                            |    67 | Respondida no desenho da parte 1 (D19).                                                                                                                                                                               | 05:05-010                                  |

## O que depende da parte 1 e da parte 16

No commit conferido não há nenhuma fatia da parte 1. As três primeiras (F1 a F3) entraram na `main` com o PR #229, às 23:28 de 24/12, depois dele. As issues #182 a #187 (F4 a F9) estão abertas, e são as que esta parte usa, além da base da F1. A F2 e a F3 não têm requisito desta parte que dependa delas.

| O que precisa da parte 1                                                                  | Quantos | Requisitos                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| ----------------------------------------------------------------------------------------- | ------: | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Só o modelo: a F9 (#187), e a base da F1 para gravar o elemento                           |      43 | 04:04-013, 04:04-015, 04:04-016, 04:04-027, 05:05-001, 05:05-002, 05:05-006, 05:05-008, 05:05-012, 05:05-013, 05:05-014, 05:05-015, 05:05-016, 05:05-017, 05:05-022, 05:05-027, 05:05-028, 05:05-029, 05:05-030, 05:05-031, 05:05-032, 05:05-033, 05:05-036, 05:05-038, 05:05-039, 05:05-040, 05:05-041, 05:05-044, 05:05-049, 05:05-053, 05:05-054, 05:05-055, 05:05-059, 05:05-061, 05:05-063, 05:05-064, 05:05-065, 05:05-066, 05:05-071, 05:05-072, 05:05-074, 05:05-075, 05:05-076 |
| O modelo e a chave de correlação (F5, #183), sem mensagem em execução                     |       8 | 04:04-011, 04:04-014, 04:04-146, 05:05-018, 05:05-034, 05:05-045, 05:05-050, 05:05-057                                                                                                                                                                                                                                                                                                                                                                                                  |
| O modelo e a mensagem (F4, #182), sem chave                                               |       1 | 05:05-062                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| O modelo, a mensagem e a chave (F4 e F5)                                                  |      22 | 01:01-014, 01:01-035, 04:04-028, 04:04-082, 04:04-109, 04:04-110, 04:04-115, 05:05-004, 05:05-007, 05:05-009, 05:05-010, 05:05-019, 05:05-020, 05:05-023, 05:05-024, 05:05-025, 05:05-026, 05:05-035, 05:05-046, 05:05-052, 05:05-073, 10:10-317                                                                                                                                                                                                                                        |
| Nada direto: forma, marca ou regra sobre um elemento que outro requisito desta parte cria |      16 | 05:05-003, 05:05-011, 05:05-021, 05:05-037, 05:05-042, 05:05-043, 05:05-047, 05:05-048, 05:05-051, 05:05-056, 05:05-058, 05:05-060, 05:05-067, 05:05-068, 05:05-069, 05:05-070                                                                                                                                                                                                                                                                                                          |

Da parte 16, pelo requisito dela:

| Requisito da 16 | Elemento                                              | Quantos o usam |
| --------------- | ----------------------------------------------------- | -------------: |
| 04:04-002       | Collaboration                                         |             21 |
| 04:04-090       | Message Flow                                          |             18 |
| 04:04-103       | InteractionNode                                       |              9 |
| 04:04-018       | Collaboration.participants                            |              7 |
| 04:04-021       | Collaboration.messageFlow (Message Flows)             |              6 |
| 04:04-006       | Collaboration: herança de BaseElement via RootElement |              5 |
| 04:04-034       | Pool (representação gráfica de Participant)           |              5 |
| 04:04-079       | ParticipantAssociation                                |              5 |
| 04:04-101       | MessageFlow.targetRef                                 |              5 |
| 04:04-044       | Interação entre Pools                                 |              4 |
| 04:04-053       | Participant                                           |              4 |
| 04:04-107       | MessageFlowAssociation: diagrama externo e interno    |              3 |
| 04:04-145       | Process.definitionalCollaborationRef                  |              3 |

Com um ou dois usos: 01:01-013, 04:04-007, 04:04-024, 04:04-036, 04:04-042, 04:04-045, 04:04-050, 04:04-051, 04:04-057, 04:04-062, 04:04-073, 04:04-074, 04:04-075, 04:04-080, 04:04-085, 04:04-087, 04:04-088, 04:04-093, 04:04-104, 04:04-105, 04:04-106, 04:04-112, 04:04-113, 04:04-114, 07:07-039, 07:07-040, 07:07-092, 07:07-101, 07:07-106, 07:07-118, 10:10-137.

Sem requisito direto da 16 (14): 05:05-021, 05:05-022, 05:05-030, 05:05-034, 05:05-037, 05:05-038, 05:05-042, 05:05-043, 05:05-044, 05:05-045, 05:05-047, 05:05-060, 05:05-064, 05:05-075. São atributos, formas e regras do próprio nó, que ainda assim só existe dentro da colaboração.

**Efeito no plano.** A F9 cria o modelo de participantes e fluxos, vem por último na parte 1 e espera a F4 e a F5. O lote 2 da parte 16 recomenda adiantar esse modelo. Para esta parte vale o mesmo: com ele pronto, o que é só modelo, regra e desenho pode começar antes da mensagem e da correlação.

## O que depende de outras partes

**Parte 18 (#173, Coreografia): 14 requisitos.**

- 04:04-013: O texto só usa a lista quando a colaboração referencia uma Choreography (linhas 5808 a 5811).
- 04:04-015: A metade da regra que fala da Choreography precisa do diagrama de coreografia.
- 04:04-110: O diagrama de fora é a Choreography.
- 05:05-008: O dono do requisito é o desenho da Choreography.
- 05:05-009: A perspectiva de vários participantes é a da Choreography.
- 05:05-015: A sequência das trocas é a Choreography.
- 05:05-016: O modelo que junta ou separa é o da Choreography.
- 05:05-051: A recusa só pode ser provada quando Choreography e GlobalChoreographyTask existirem.
- 05:05-058: O atributo choreographyRef da Collaboration é da parte 18 (04:04-008), e 04:04-010 é a mesma regra.
- 05:05-072: O único uso que o texto dá é a colaboração que referencia uma Choreography (linhas 6900 a 6902).
- 05:05-073: O diagrama de dentro é a Choreography (04:04-008 e 04:04-009).
- 05:05-074: Só há associação para gravar quando houver Choreography referenciada.
- 05:05-075: O nó de dentro é da Choreography.
- 05:05-076: O nó de fora só tem par quando há Choreography referenciada.

**Parte 3 (#158, Início por evento): 2 requisitos.**

- 05:05-024: A conversa nova pode criar a execução do outro participante, pelo Início por mensagem (fatia F4 da parte 3).
- 10:10-317: O mecanismo é da fatia F4 da parte 3 (Início por mensagem e Conversation), com os vários Inícios da F1 dela: 10:10-303 e 10:10-304 são a mesma regra na seção 13.1.

**Parte 15 (#170, Raias): 1 requisito.**

- 04:04-115: O elemento de partição da raia é da fatia F5 da parte 15 (04:04-172, 173, 176 e 177). A decisão D16 dela lista Resource, Interface, Participant e CategoryValue, e não lista Conversation.

**Parte 19 (#174, Notação): 1 requisito.**

- 05:05-043: O quadrado do marcador é o mesmo do subprocesso recolhido, na notação da parte 19.

Na direção contrária, esperam esta parte: o 10:10-007, da parte 1 (desenho da parte 1, D33), e, pelo lote 2 da parte 16, 04:04-079, 04:04-080, 04:04-085, 04:04-103, 04:04-106, 04:04-107, 04:04-112 e 04:04-113. Pelo texto deles, também o 02:02-095 (chaves herdadas do Conversation Node) e o 02:02-096 (Call Conversation), da parte 1, que a D33 liga só à parte 16.

## O que a plataforma tem hoje para a parte

### Catálogo e modelo

- O desenho é de um processo: nós, ligações e raias. São 20 tipos de nó, nenhum de conversação nem de participante.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeKind.java:6`: `* Os 20 tipos de nó do editor de processos, com o nome que o documento grava`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Graph.java:18`: `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`
- A única ligação é o fluxo de sequência, entre dois nós, com id e rótulo.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Edge.java:15`: `public record Edge(String id, String source, String sourcePort,`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Edge.java:16`: `String target, String targetPort, String label) {`
- A raia tem id e nome, e o nome é o papel responsável. Não há elemento de partição.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Lane.java:9`: `public record Lane(String id, String name) {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Lane.java:6`: `* Raia do processo principal: o papel responsável pelos nós dentro dela. A`
- Um tipo de nó desconhecido é lido como Etapa, sem recusa: conversação gravada como nó viraria etapa executável.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeKind.java:61`: `return fromValue(value).orElse(TASK);`
- O destinatário do envio, o evento da espera e a mensagem do Início são textos soltos, sem relação entre si.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:40`: `RECIPIENT("recipient", FieldType.TEXT, "Destinatário", "destinatário"),`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:50`: `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeField.java:23`: `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensagem que inicia",`
- A chamada a outro processo guarda id, nome e versão, com teto de cinco níveis. É o modelo mais próximo da Call Conversation.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/CalledProcess.java:9`: `public record CalledProcess(String definitionId, String name, int version) {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/SubprocessCalls.java:16`: `public static final int MAX_DEPTH = 5;`

### Documento

- Versão 2, com versão, raias e um grafo. O leitor não olha outro membro, e o serviço preserva o que não conhece.
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:32`: `static final int VERSION = 2;`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:45`: `List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentReader.java:47`: `return level(graphPath.object(document.get("graph")), graphPath)`
  - `packages/process-document/src/main/java/dev/processplatform/process/document/DocumentWriter.java:21`: `* largura das raias, chave desconhecida) fica como estava, achado pelo id de`

### Validação e publicação

- A ligação só vale entre nós do mesmo nível, com saída e entrada. O processo tem um só Início.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:49`: `return Optional.of(UNKNOWN_BLOCK);`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:60`: `if (source.type().output() == OutputMode.NONE) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ConnectionProblem.java:66`: `if (target.type().input() == InputLimit.NONE) {`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java:137`: `start.name() + ": o processo deve ter um só Início."));`
- Definição, versão, resumo e comparação são de um processo e só conhecem o grafo e as raias.
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessDefinition.java:24`: `public record ProcessDefinition(ProcessId id, WorkspaceId workspace,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/ProcessVersion.java:15`: `public record ProcessVersion(int number, Graph graph, GraphHash hash,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalGraph.java:47`: `members.put("lanes", array(lanes(graph.lanes())));`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java:28`: `public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,`
  - `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/PublishVersion.java:132`: `read.draftRevision(), document.graph(),`

### Interpretador

- Só a espera por evento recebe mensagem, e a mensagem recebida traz a etapa e a ficha, sem nome nem conteúdo.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEvent.java:85`: `record MessageReceived(String step, String token) implements RunEvent {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunSignals.java:55`: `if (target.step().kind() != NodeKind.WAIT_EVENT) {`
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunSignals.java:58`: `return RunActions.choose(target, List.of(Ports.RECEIVED), Map.of(), null,`
  - `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/DataCases.java:46`: `"A mensagem recebida não leva conteúdo para o processo",`

### Worker

- O envio chama uma atividade do catálogo, com uma conexão. Um processo só alcança outro abrindo uma execução filha.
  - `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ActivityBlocks.java:21`: `private static final Set<NodeKind> KINDS = Set.of(NodeKind.AUTOMATED_TASK,`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1598`: `calls.runActivity(node, activation, attempt, connection, values)`
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java:1532`: `RunWorkflow stub = Workflow.newChildWorkflowStub(RunWorkflow.class,`
- O sinal de fora traz o id da execução. O barramento o leva só ao `run`.
  - `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRoute.java:42`: `String runId = body.text("runId");`
  - `infra/terraform/envs/local/data/main.tf:252`: `"run.external-signal-requested.v1"     = ["run"]`

### Serviço `run`

- A espera casa pelo nome do evento, dentro da execução já identificada. Com duas esperas iguais, recusa.
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/Activation.java:242`: `return eventName.map(event::equals).orElse(true);`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/DeliverExternalSignal.java:68`: `List<ActivationId> waiting = run.activationsAwaitingSignal(`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/DeliverExternalSignal.java:74`: `return refused(Refused.Reason.ACTIVATION_AMBIGUOUS);`
- A execução nasce de um cartão (coluna, pedido manual ou automação) ou de uma execução mãe. Nada agrupa execuções além de mãe e filha.
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ProcessRun.java:78`: `public record ProcessRun(RunId id, WorkspaceId workspace, CardId card,`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/StartRequest.java:15`: `public record StartRequest(WorkspaceId workspace, RunId run, CardId card,`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/Trigger.java:10`: `AUTOMATION("automation");`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ChildStart.java:9`: `public record ChildStart(WorkspaceId workspace, RunId run, ParentRun parent,`
  - `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ParentRun.java:9`: `public record ParentRun(RunId run, ActivationId activation) {`

### Serviço `integration`

- A entrada de fora cria cartão ou sinaliza uma execução, com dois campos de texto. Nenhum webhook é de mensagem do processo.
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundKind.java:9`: `SIGNAL_RUN`
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundPayload.java:40`: `private static final Set<String> SIGNAL_FIELDS = Set.of(RUN_ID_FIELD,`
  - `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WebhookEvent.java:14`: `RUN_CLOSED("run.closed", 1);`

### Contratos e BFF

- O catálogo da API é de processos, e o documento passa como objeto aberto. O sinal é por execução. O BFF repassa uma lista fechada de rotas.
  - `apps/backend/process/openapi/openapi.yaml:1470`: `/v1/workspaces/{workspaceId}/processes:`
  - `apps/backend/process/openapi/openapi.yaml:544`: `additionalProperties: true`
  - `apps/backend/run/openapi/openapi.yaml:1722`: `/v1/workspaces/{workspaceId}/runs/{runId}/signals:`
  - `apps/backend/backoffice-bff/cmd/backoffice-bff/process_routes.go:9`: `var processRoutePatterns = []string{`
- Pedido com resposta existe só dentro da atividade de requisição HTTP.
  - `packages/contracts/activities/http.request.v1.json:4`: `"title": "Requisição HTTP",`

### Painel: documento

- O editor lê e grava só versão, raias e grafo: outro membro do documento se perde ao salvar.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:16`: `export interface ProcessDocument<`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:22`: `readonly graph: Graph<N, E>;`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/draft.ts:223`: `const document: ProcessDocument = { version: DOCUMENT_VERSION, lanes, graph };`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/draft.ts:74`: `lanes: document.lanes,`

### Painel: biblioteca e formas

- Quatro grupos de blocos e nove formas, nenhuma de hexágono. O losango é um recorte por CSS, sem traço em volta.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-specs.ts:172`: `export const BLOCK_CATEGORIES: readonly CategorySpec[] = [`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-specs.ts:180`: `export const BLOCK_SPECS: readonly BlockSpec[] = [`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:6`: `export type NotationShape =`
  - `apps/frontend/backoffice/src/app/(painel)/processos/nodes/node-types.ts:10`: `export const nodeTypes: NodeTypes = {`
  - `apps/frontend/backoffice/src/scss/_process-notation.scss:72`: `clip-path: polygon(50% 0, 100% 50%, 50% 100%, 0 50%);`
- O traço grosso (atividade de chamada e Fim), o "+" sem quadrado e as três barras existem, nenhum num hexágono.
  - `apps/frontend/backoffice/src/scss/_process-notation.scss:44`: `// Atividades: retângulo de cantos arredondados; a de chamada tem traço grosso.`
  - `apps/frontend/backoffice/src/scss/_process-notation.scss:53`: `border-width: 3px;`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:227`: `shape: 'call-activity',`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts:18`: `export type NotationMarker =`
  - `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.tsx:25`: `collapsed: '+',`
  - `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.tsx:24`: `'multi-instance': '|||',`
  - `apps/frontend/backoffice/src/scss/_process-notation.scss:56`: `// O "+" do subprocesso e as barras da multi-instância ficam na base da atividade, como no BPMN.`

### Painel: linhas

- Um tipo de linha no editor e um na execução, que a impressão reusa, com um traço só e o rótulo no meio. A borda dupla é da convergência, notação própria.
  - `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:64`: `export const edgeTypes = { process: ProcessEdgeView };`
  - `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:22`: `const [path, labelX, labelY] = getSmoothStepPath(props);`
  - `apps/frontend/backoffice/src/app/(painel)/processos/edges/process-edge.tsx:47`: `<span className="process-edge-label__text">{display.text}</span>`
  - `apps/frontend/backoffice/src/app/(painel)/processos/edges/sequence-flow-marks.tsx:51`: `<BaseEdge`
  - `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-edge.tsx:68`: `export const runEdgeTypes = { [RUN_EDGE_TYPE]: RunEdgeView };`
  - `apps/frontend/backoffice/src/app/(painel)/processos/print/print-flow.tsx:68`: `edgeTypes={runEdgeTypes}`
  - `apps/frontend/backoffice/src/scss/_custom.scss:469`: `border-style: double;`

### Painel: canvas

- O subprocesso abre num canvas à parte, com trilha de volta. As raias aparecem só no processo principal.
  - `apps/frontend/backoffice/src/app/(painel)/processos/process-canvas.tsx:164`: `{editor.path.length === 0 ? (`
  - `apps/frontend/backoffice/src/app/(painel)/processos/lanes-layer.tsx:139`: `const bands = laneBands(lanes);`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts:9`: `readonly width: number;`
- A ligação inválida é recusada no arraste, com o motivo. O seletor de processo chamado serve de modelo para o alvo da chamada.
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/connections.ts:65`: `return 'unknown-block';`
  - `apps/frontend/backoffice/src/app/(painel)/processos/model/connections.ts:70`: `if (specOf(kindOf(source)).output === 'none') {`
  - `apps/frontend/backoffice/src/app/(painel)/processos/properties/subprocess-call-field.tsx:23`: `function isOffered({ callable, called }: Readonly<OfferedParams>): boolean {`

### Painel: menu

- O menu tem o editor de processos. Não há tela que junte processos num desenho.
  - `apps/frontend/backoffice/src/layout/nav.ts:94`: `href: '/processos',`

### Suíte e e2e

- Nenhum caso da suíte e nenhum teste de tela toca conversação. O e2e mais próximo é o do sinal da espera e o do catálogo de blocos.
  - `apps/frontend/backoffice-e2e/src/process-run-signals.spec.ts:35`: `test.describe('processos: sinal da espera por evento', () => {`
  - `apps/frontend/backoffice-e2e/src/process-node-catalog.spec.ts:30`: `test.describe('editor de processos: catálogo de blocos', () => {`

## Notação, conferida nas figuras do PDF

As páginas são as do arquivo PDF; a página impressa é 30 a menos.

- **Conversation**: hexágono de linha única e fina, com vértices nos lados. Figura 9.23, página 160.
- **Sub-Conversation**: o mesmo hexágono com um quadrado pequeno e um "+" no centro da base, dentro da forma. Figura 9.24, página 161.
- **Call Conversation**: linha grossa, sem "+" para GlobalConversation (Figura 9.25) e com "+" para Collaboration (Figura 9.26), página 161. As quatro formas estão juntas na Table 12.34, página 440.
- **Conversation Link**: duas linhas finas paralelas, sem seta, com o rótulo no meio. Figura 9.27, página 162, e Table 12.35, página 442.
- **Rótulo do nó**: fora do hexágono, acima ou abaixo. A chave de correlação vem entre parênteses, embaixo do nome. Figuras 9.19 e 9.20, página 157.
- **Elo da Call Conversation**: leva o nome do participante da colaboração chamada. Figura 9.30, página 165.
- **Elo até a etapa**: atravessa a borda do Pool e termina na atividade ou no evento. Figura 9.28, página 163.
- **Tudo no mesmo desenho**: conversação, Message Flow e anotação convivem. Figura 12.14, página 450.

## Diferenças dentro da especificação

- **Mínimo de participantes**: a Table 9.10 (linha 6647) e a Figura 9.22 exigem dois; o XSD aceita zero (linha 7153).
- **Chaves do nó**: lista na Table 9.10 (linha 6654), na Figura 9.22 e no metamodelo; referência única no XSD (linha 7157).
- **ConversationAssociation**: ver o ponto P17-H.
- **Pontas do elo**: a Figura 9.29 só dá Task e Event dentro do Pool; o texto, a Figura 9.28 e o metamodelo dão qualquer atividade.
- **XSD repetido**: a Table 9.20, com o título de ConversationNode, define `tConversation` outra vez, como elemento de raiz que estende `tCallableElement` (linhas 7126 a 7142), em conflito com a Table 9.17 (linhas 7091 a 7096). A Table 9.21 traz ainda `conversationRef` (linha 7156), que nenhuma tabela descreve. Importa para a parte 20.
- **Nomes antigos**: "A Communication element" na legenda da Figura 9.23 e "GlobalCommunication" na Table 10.23 (linha 9020).
- **Pai do nó**: a Table 9.10 fala no "parent Conversation" (linha 6647); o nó do primeiro nível tem a Collaboration como pai.

## Requisitos que são a mesma regra

Convém ficarem na mesma fatia e na mesma prova. Cada id continua com prova própria.

- Agrupar fluxos e correlação: 01:01-035, 04:04-014, 04:04-027, 04:04-028, 05:05-004, 05:05-033 e 05:05-035.
- Diagrama de conversação: 01:01-014 e 05:05-001.
- Dois ou mais participantes: 05:05-012, 05:05-031, 05:05-032 e 05:05-036.
- Abrir e expandir: 05:05-006, 05:05-017 e 05:05-040.
- Hierarquia: 05:05-019, 05:05-020, 05:05-022, 05:05-039 e 05:05-045.
- Marca "+": 05:05-021, 05:05-043 e 05:05-048.
- Elo: 04:04-016, 05:05-028, 05:05-059 e 05:05-063; as pontas dele: 05:05-065 a 05:05-069.
- Participantes da chamada: 04:04-082, 05:05-052, 05:05-070 e 05:05-071.
- GlobalConversation: 04:04-011, 05:05-054, 05:05-055 e 05:05-057.
- Conversação na coreografia: 04:04-015 e 05:05-008. Mapa da coreografia: 04:04-013 e 05:05-072 a 05:05-076.
- Com outras partes: 05:05-058 e 04:04-010 (parte 18); 10:10-317, 10:10-303 e 10:10-304 (parte 3).

## Suíte de conformidade e camadas

- 21 requisitos estão no índice da suíte (`requirements.tsv`), sem caso: 04:04-082, 04:04-109, 04:04-110, 04:04-146, 05:05-007, 05:05-009, 05:05-010, 05:05-015, 05:05-017, 05:05-018, 05:05-019, 05:05-020, 05:05-023, 05:05-024, 05:05-025, 05:05-026, 05:05-040, 05:05-062, 05:05-071, 05:05-073, 10:10-317.
- 6 deles não têm interpretador nas camadas da lista: 05:05-015, 05:05-017, 05:05-018, 05:05-040, 05:05-062, 05:05-071. O critério de aceite da issue pede um caso para cada requisito de execução: falta dizer o que provar neles (P17-B).
- O 04:04-115 tem efeito na execução (MUST) e está fora do índice, porque o índice só traz o tipo `semantica`.
- Em 29 requisitos o que falta passa das camadas da lista (`gapOutsideListedLayers`): e2e (15): 05:05-029, 05:05-030, 05:05-038, 05:05-044, 05:05-045, 05:05-049, 05:05-055, 05:05-058, 05:05-063, 05:05-064, 05:05-065, 05:05-066, 05:05-074, 05:05-075, 05:05-076; interpretador (8): 05:05-015, 05:05-017, 05:05-018, 05:05-040, 05:05-045, 05:05-054, 05:05-062, 05:05-071; contratos (7): 05:05-011, 05:05-051, 05:05-053, 05:05-056, 05:05-067, 05:05-068, 05:05-069; worker (3): 05:05-015, 05:05-018, 05:05-062; catalogo (1): 05:05-011; servicos (1): 05:05-011.

## Correção da lista

A lista grava `[0.._]` no lugar de `[0..*]` em dois requisitos, 04:04-013 e 04:04-016 (linhas 12 e 15 de `conversacoes.md`). O formatador de Markdown trocou o asterisco. A matriz tem o texto certo, que é o do JSON. O mesmo aparece em listas de outras partes, como `colaboracao.md` e `coreografia.md`.

## Requisito a requisito

O que falta em cada um, por camada, está no campo `gapByLayer` do JSON.

| Requisito | Elemento                                                                     | Estado  | Parte 1, direto          | Parte 16                                              | Outras | Pontos              |
| --------- | ---------------------------------------------------------------------------- | ------- | ------------------------ | ----------------------------------------------------- | ------ | ------------------- |
| 01:01-014 | Process Modeling: Conversation diagrams                                      | ausente | F1, F9, F4, F5           | 01:01-013, 04:04-034                                  | -      | P17-A, P17-B        |
| 01:01-035 | Conversation (limitada a agrupar Message Flow e associar correlações)        | ausente | F1, F9, F4, F5           | 04:04-090, 04:04-021                                  | -      | P17-C, P17-D        |
| 04:04-011 | GlobalConversation (subtipo de Collaboration)                                | ausente | F1, F9, F5               | 04:04-002, 04:04-006, 04:04-018, 04:04-021            | -      | P17-A, P17-I        |
| 04:04-013 | Collaboration.conversationAssociations                                       | ausente | F1, F9                   | 04:04-002                                             | 18     | P17-H, P17-N        |
| 04:04-014 | Collaboration.conversations                                                  | ausente | F1, F9, F5               | 04:04-002, 04:04-021, 04:04-145                       | -      | P17-A, P17-D        |
| 04:04-015 | Conversation dentro de Collaboration e de Choreography                       | ausente | F9                       | 04:04-002                                             | 18     | P17-N               |
| 04:04-016 | Collaboration.conversationLinks                                              | ausente | F1, F9                   | 04:04-002, 04:04-034, 04:04-103                       | -      | P17-F               |
| 04:04-027 | Conversation: conjunto de Message Flows                                      | ausente | F9                       | 04:04-090, 04:04-021                                  | -      | P17-J               |
| 04:04-028 | Conversation                                                                 | ausente | F1, F9, F4, F5           | 04:04-090, 04:04-044                                  | -      | P17-B, P17-C        |
| 04:04-082 | ParticipantAssociation, uso 2: Call Conversation                             | ausente | F1, F9, F4, F5           | 04:04-079, 04:04-080, 04:04-085, 04:04-087, 04:04-088 | -      | P17-I               |
| 04:04-109 | MessageFlowAssociation, uso: Collaboration referencia Conversation           | ausente | F1, F9, F4, F5           | 04:04-106, 04:04-107, 04:04-112, 04:04-113            | -      | P17-I               |
| 04:04-110 | MessageFlowAssociation, uso: Choreography referencia Conversation            | ausente | F1, F9, F4, F5           | 04:04-106, 04:04-107                                  | 18     | P17-N               |
| 04:04-115 | Lane que representa uma Conversation                                         | ausente | F9, F4, F5               | 04:04-145, 04:04-101                                  | 15     | P17-L               |
| 04:04-146 | definitionalCollaborationRef: informação de Conversation                     | ausente | F1, F9, F5               | 04:04-145                                             | -      | P17-A               |
| 05:05-001 | Conversation diagram (visão de Collaboration)                                | ausente | F1, F9                   | 04:04-002, 01:01-013                                  | -      | lista, P17-A, P17-B |
| 05:05-002 | Participant (Pool) com Process em Conversation diagram                       | ausente | F9                       | 04:04-036, 04:04-045, 04:04-114                       | -      | P17-A               |
| 05:05-003 | ConversationNode e ConversationLink                                          | ausente | por outro requisito (F9) | 04:04-002                                             | -      | -                   |
| 05:05-004 | Conversation (conceito)                                                      | ausente | F9, F4, F5               | 04:04-090                                             | -      | P17-C               |
| 05:05-006 | Conversation expandida em Message Flows                                      | ausente | F9                       | 04:04-090, 04:04-093                                  | -      | P17-K               |
| 05:05-007 | Conversation (complexidade das trocas)                                       | ausente | F9, F4, F5, F7           | 04:04-044, 04:04-090                                  | -      | P17-B               |
| 05:05-008 | Conversation em Choreography                                                 | ausente | F9                       | 04:04-002                                             | 18     | P17-N               |
| 05:05-009 | Conversation: perspectiva de Choreography x orquestração                     | ausente | F9, F4, F5               | 04:04-044, 07:07-092, 07:07-106                       | 18     | P17-N               |
| 05:05-010 | Conversation: execução das trocas de mensagem                                | parcial | F9, F4, F5               | 04:04-044, 04:04-101, 07:07-101, 07:07-118            | -      | P17-B               |
| 05:05-011 | Conversation (hexágono)                                                      | ausente | por outro requisito (F9) | 04:04-034, 04:04-042                                  | -      | P17-A               |
| 05:05-012 | Conversation com mais de dois Participant                                    | ausente | F9                       | 04:04-053, 04:04-018                                  | -      | P17-E               |
| 05:05-013 | Conversation: multiplicidade dos Participant                                 | ausente | F9                       | 04:04-050, 04:04-051, 04:04-062, 04:04-073            | -      | P17-G               |
| 05:05-014 | Conversation diagram: restrição de multiplicidade                            | ausente | F9                       | 04:04-074, 04:04-075                                  | -      | P17-G               |
| 05:05-015 | Conversation + Choreography (comportamento)                                  | ausente | F9                       | 04:04-002                                             | 18     | P17-B, P17-N        |
| 05:05-016 | Conversation + Choreography (agrupamento de modelos)                         | ausente | F9                       | 04:04-002                                             | 18     | P17-N               |
| 05:05-017 | Sub-Conversation (detalhamento)                                              | ausente | F9                       | 04:04-090                                             | -      | P17-B, P17-K        |
| 05:05-018 | CorrelationKey nos Message Flows de uma Conversation                         | ausente | F9, F5                   | 04:04-090, 04:04-101                                  | -      | P17-B, P17-D        |
| 05:05-019 | Sub-Conversation com Conversation filha (correlação hierárquica)             | ausente | F9, F4, F5               | 04:04-101                                             | -      | P17-B, P17-D        |
| 05:05-020 | Conversation: relação pai-filho                                              | ausente | F9, F4, F5               | 04:04-090                                             | -      | P17-B               |
| 05:05-021 | Sub-Conversation / CallConversation (marcador de aninhamento)                | ausente | por outro requisito (F9) | -                                                     | -      | P17-I               |
| 05:05-022 | Conversation: níveis de aninhamento                                          | ausente | F9                       | -                                                     | -      | P17-I, P17-K        |
| 05:05-023 | Conversation: sobreposição (overlap)                                         | ausente | F9, F4, F5               | 04:04-090                                             | -      | P17-J               |
| 05:05-024 | Conversation: divisão (split)                                                | ausente | F9, F4, F5               | 04:04-090, 10:10-137                                  | 3      | P17-J, P17-B        |
| 05:05-025 | Conversation: junção (join)                                                  | ausente | F9, F4, F5               | 04:04-090                                             | -      | P17-J, P17-B        |
| 05:05-026 | Conversation: refatoração (refactor)                                         | ausente | F9, F4, F5               | 04:04-090                                             | -      | P17-J               |
| 05:05-027 | ConversationNode (abstrato)                                                  | ausente | F1, F9                   | 04:04-103                                             | -      | -                   |
| 05:05-028 | ConversationNode + ConversationLink                                          | ausente | F9                       | 04:04-034, 04:04-103                                  | -      | P17-F               |
| 05:05-029 | ConversationNode (herança)                                                   | ausente | F1, F9                   | 04:04-006                                             | -      | -                   |
| 05:05-030 | ConversationNode.name                                                        | ausente | F9                       | -                                                     | -      | -                   |
| 05:05-031 | ConversationNode.participantRefs                                             | ausente | F9                       | 04:04-018, 04:04-053                                  | -      | P17-E, P17-F        |
| 05:05-032 | ConversationNode: participantes                                              | ausente | F9                       | 04:04-018                                             | -      | P17-E               |
| 05:05-033 | ConversationNode.messageFlowRefs                                             | ausente | F9                       | 04:04-090, 04:04-101                                  | -      | P17-J               |
| 05:05-034 | ConversationNode.correlationKeys                                             | ausente | F9, F5                   | -                                                     | -      | P17-D, P17-C        |
| 05:05-035 | Conversation                                                                 | ausente | F1, F9, F4, F5           | 04:04-090, 04:04-053                                  | -      | P17-B, P17-C        |
| 05:05-036 | Conversation: participantes                                                  | ausente | F9                       | 04:04-053                                             | -      | P17-E               |
| 05:05-037 | Conversation                                                                 | ausente | por outro requisito (F9) | -                                                     | -      | -                   |
| 05:05-038 | Conversation (herança)                                                       | ausente | F1, F9                   | -                                                     | -      | -                   |
| 05:05-039 | SubConversation                                                              | ausente | F1, F9                   | 04:04-002                                             | -      | P17-K               |
| 05:05-040 | SubConversation (abrir)                                                      | ausente | F9                       | 04:04-090                                             | -      | P17-B, P17-K        |
| 05:05-041 | SubConversation: participantes                                               | ausente | F9                       | 04:04-018                                             | -      | P17-E               |
| 05:05-042 | SubConversation (forma)                                                      | ausente | por outro requisito (F9) | -                                                     | -      | -                   |
| 05:05-043 | SubConversation (marcador)                                                   | ausente | por outro requisito (F9) | -                                                     | 19     | -                   |
| 05:05-044 | SubConversation (herança)                                                    | ausente | F1, F9                   | -                                                     | -      | -                   |
| 05:05-045 | SubConversation.conversationNodes                                            | ausente | F1, F9, F5               | -                                                     | -      | P17-D               |
| 05:05-046 | CallConversation                                                             | ausente | F1, F9, F4, F5           | 04:04-002                                             | -      | lista, P17-I        |
| 05:05-047 | CallConversation chamando GlobalConversation                                 | ausente | por outro requisito (F9) | -                                                     | -      | P17-I               |
| 05:05-048 | CallConversation chamando Collaboration                                      | ausente | por outro requisito (F9) | 04:04-002                                             | -      | P17-I               |
| 05:05-049 | CallConversation (herança)                                                   | ausente | F1, F9                   | 04:04-079                                             | -      | -                   |
| 05:05-050 | CallConversation.calledCollaborationRef                                      | ausente | F1, F9, F5               | 04:04-002                                             | -      | P17-I               |
| 05:05-051 | CallConversation: alvo proibido                                              | ausente | por outro requisito (F9) | 04:04-002                                             | 18     | P17-I, P17-N        |
| 05:05-052 | CallConversation.participantAssociations                                     | ausente | F1, F9, F4, F5           | 04:04-079, 04:04-085, 04:04-087, 04:04-088            | -      | P17-I               |
| 05:05-053 | CallConversation: messageFlowRef                                             | ausente | F9                       | 04:04-090                                             | -      | -                   |
| 05:05-054 | GlobalConversation                                                           | ausente | F1, F9                   | 04:04-002                                             | -      | P17-A, P17-I        |
| 05:05-055 | GlobalConversation (herança)                                                 | ausente | F1, F9                   | 04:04-006, 04:04-007, 04:04-018, 04:04-021, 04:04-024 | -      | -                   |
| 05:05-056 | GlobalConversation: conteúdo                                                 | ausente | por outro requisito (F9) | 04:04-002                                             | -      | -                   |
| 05:05-057 | GlobalConversation: associações dispensadas                                  | ausente | F9, F5                   | 04:04-018, 04:04-021                                  | -      | P17-I               |
| 05:05-058 | GlobalConversation: choreographyRef                                          | ausente | por outro requisito (F9) | 04:04-002                                             | 18     | P17-N               |
| 05:05-059 | ConversationLink                                                             | ausente | F1, F9                   | 04:04-034                                             | -      | P17-F               |
| 05:05-060 | ConversationLink                                                             | ausente | por outro requisito (F9) | -                                                     | -      | -                   |
| 05:05-061 | ConversationLink para Activity e Event de um Process no Pool                 | ausente | F9                       | 04:04-036, 04:04-045, 04:04-103, 04:04-104, 04:04-114 | -      | P17-F, P17-K        |
| 05:05-062 | ConversationLink até Activity que não é Send nem Receive Task                | ausente | F9, F4                   | 04:04-104, 07:07-039, 07:07-040                       | -      | P17-B, P17-M        |
| 05:05-063 | ConversationLink (herança)                                                   | ausente | F1, F9                   | 04:04-006                                             | -      | -                   |
| 05:05-064 | ConversationLink.name                                                        | ausente | F9                       | -                                                     | -      | -                   |
| 05:05-065 | ConversationLink.sourceRef                                                   | ausente | F9                       | 04:04-103, 04:04-105                                  | -      | P17-F               |
| 05:05-066 | ConversationLink.targetRef                                                   | ausente | F9                       | 04:04-103, 04:04-105                                  | -      | P17-F               |
| 05:05-067 | ConversationLink: exatamente um ConversationNode                             | ausente | por outro requisito (F9) | 04:04-103                                             | -      | -                   |
| 05:05-068 | ConversationLink: sourceRef que não é ConversationNode                       | ausente | por outro requisito (F9) | 04:04-103                                             | -      | -                   |
| 05:05-069 | ConversationLink: targetRef que não é ConversationNode                       | ausente | por outro requisito (F9) | 04:04-103                                             | -      | -                   |
| 05:05-070 | ConversationLink de CallConversation                                         | ausente | por outro requisito (F9) | 04:04-057, 04:04-079                                  | -      | -                   |
| 05:05-071 | CallConversation + ParticipantAssociation (correspondência de participantes) | ausente | F9                       | 04:04-079, 04:04-080                                  | -      | P17-B, P17-I        |
| 05:05-072 | ConversationAssociation                                                      | ausente | F1, F9                   | 04:04-002, 04:04-090                                  | 18     | P17-H, P17-N        |
| 05:05-073 | ConversationAssociation (quando é usada)                                     | ausente | F9, F4, F5               | 04:04-002, 04:04-107                                  | 18     | P17-H, P17-N        |
| 05:05-074 | ConversationAssociation (herança)                                            | ausente | F1, F9                   | 04:04-006                                             | 18     | P17-N               |
| 05:05-075 | ConversationAssociation.innerConversationNodeRef                             | ausente | F9                       | -                                                     | 18     | P17-H, P17-N        |
| 05:05-076 | ConversationAssociation.outerConversationNodeRef                             | ausente | F9                       | 04:04-002                                             | 18     | P17-H, P17-N        |
| 10:10-317 | StartEvent em Conversation com outros StartEvents                            | ausente | F4, F5, F9               | 10:10-137                                             | 3      | P17-B, P17-N        |

## Buscas da ausência

Feitas com `rg`, sem distinção de caixa, sem os `.md` e sem o índice da suíte. O comando de cada uma está em `searches`, no JSON, e o `buscas.py` falha se o total mudar.

| Busca                  | Ocorrências | O que são                                                                                                                                                                                                                                                                                                                                              |
| ---------------------- | ----------: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| conversacao            |           1 | Nenhum elemento de conversação, em inglês nem em português (Conversation, Sub-Conversation, Call Conversation, Global Conversation, Conversation Node, Conversation Link e Conversation Association têm todos essa raiz). A única ocorrência é a chave "conversa" de uma tarefa num desenho de exemplo de teste ("Conversar sobre a primeira semana"). |
| hexagono               |           1 | Nenhuma forma de hexágono. A única forma recortada é o losango do desvio.                                                                                                                                                                                                                                                                              |
| linha_dupla            |           1 | Nenhuma ligação de linha dupla. A única ocorrência é a borda dupla da convergência, notação própria do painel.                                                                                                                                                                                                                                         |
| colaboracao            |           0 | Nenhuma Collaboration, nem definitionalCollaborationRef nem calledCollaborationRef.                                                                                                                                                                                                                                                                    |
| participante           |          19 | Nenhum Participant do BPMN. Todas são as pessoas de um agrupamento do diretório do access e o simulador dele no e2e.                                                                                                                                                                                                                                   |
| fluxo_de_mensagem      |           0 | Nenhum Message Flow.                                                                                                                                                                                                                                                                                                                                   |
| associacoes            |           0 | Nenhuma das três associações de mapeamento entre o diagrama de dentro e o de fora.                                                                                                                                                                                                                                                                     |
| ponta_do_elo           |           4 | Nenhum InteractionNode nem sourceRef. As quatro ocorrências de targetRef são um parâmetro da junção do motor e uma função do formulário de automações do quadro. A ligação do fluxo usa source e target, com o id de dois nós.                                                                                                                         |
| chave_de_correlacao    |          27 | Nenhuma CorrelationKey, CorrelationProperty nem CorrelationSubscription. Todas são as "chaves de correlação" dos logs: o rastro da requisição e da mensagem interna.                                                                                                                                                                                   |
| correlacao             |          82 | No modelo do processo, no documento, no serviço process e na integração não há ocorrência. Todas estão no run e são o correlationId: o rastro de um comando, e não a chave de uma mensagem.                                                                                                                                                            |
| coreografia            |           0 | Nenhuma Choreography.                                                                                                                                                                                                                                                                                                                                  |
| multiplicidade         |           0 | Nenhuma multiplicidade de participante.                                                                                                                                                                                                                                                                                                                |
| base_da_parte_1        |           0 | A base da parte 1 (o membro declarations do documento) não está no commit conferido.                                                                                                                                                                                                                                                                   |
| grupo_de_execucoes     |          22 | Nenhum grupo de execuções. As ocorrências são a versão de origem e de destino de uma execução migrada, no painel.                                                                                                                                                                                                                                      |
| raia_com_representacao |           0 | A raia só guarda o id e o nome (e a largura, no painel); nada diz o que ela representa.                                                                                                                                                                                                                                                                |
| tipos_de_ligacao       |           5 | Dois mapas de tipo de ligação, com um tipo cada: o do editor e o da execução, que a impressão reusa. Os dois desenham o fluxo de sequência.                                                                                                                                                                                                            |
| casos_da_suite         |           0 | Nenhum caso da suíte de conformidade cita um requisito desta parte.                                                                                                                                                                                                                                                                                    |

## O que não foi conferido

- Nada foi executado: nem teste, nem build, nem tela, nem Floci. O estado vem da leitura do código e das buscas.
- Não abri todos os arquivos dos serviços. A ausência vem das buscas no repositório inteiro e da leitura dos arquivos citados.
- O script confere que cada trecho está na linha citada. O que ele prova é leitura desta conferência.
- O código do PR #229, mesclado às 23:28 de 24/12, não foi lido: só o estado dele no GitHub e o desenho da parte 1. Falta conferir se a base saiu como o desenho e reconferir as citações na `main` nova.
- O desenho da parte 16 estava sendo escrito por outro agente e não foi lido. O que esta parte precisa dela vem dos resumos dos dois lotes da conferência.
- A dependência das partes 3 e 15 vem dos desenhos delas. A parte 18 ainda não tem desenho.
- A especificação 2.0.2 não foi obtida; a base é a 2.0 (formal/2011-01-03).
- As figuras foram lidas nas páginas 155 a 166, 440, 442 e 450 do PDF. A Figura 7.5, que repete o exemplo da 9.18 no capítulo 7, não foi aberta.
- A estimativa da parte no plano (13 pontos para 90 requisitos) não foi refeita: é do passo do desenho.
