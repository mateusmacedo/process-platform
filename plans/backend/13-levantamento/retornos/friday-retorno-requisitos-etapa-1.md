# Retorno: a prova dos requisitos das 17 fatias da primeira etapa

Citações conferidas contra a `GH-165` no commit `a7b284904`. Nenhum teste foi rodado: "atendido" quer dizer que existe um teste que falharia se o comportamento sumisse, e que ele foi aberto e lido.

Cada fatia tem o seu JSON nesta pasta. Os 17 estão prontos para o `requisitos-fatia.py`.

> **Depois do retorno** (sessão friday, 26/12): os dois requisitos da tabela abaixo, 09:09-021 e 09:09-028, foram corrigidos no código e passaram a atendidos. A fatia 14.3 fica com 22 atendidos e 20 parciais, e o total, com 78 e 71. O resto do texto é o do agente.

## O que o escopo revisto promete e está sem prova completa

| Fatia | Requisito | O que falta                                                                                                                                                                |
| ----- | --------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 14.3  | 09:09-021 | o objeto e o item de dados podem discordar na marca de lista, e nada avisa. A especificação obriga os dois a serem iguais. É regra do desenho, sem relação com a execução. |
| 14.3  | 09:09-028 | o objeto que aponta um item de coleção, sem a marca própria, aparece sem as três barras. Tem a mesma causa do 09:09-021.                                                   |

## Contagem

| Fatia | Lista                          | Requisitos | Atendidos | Parciais | Fora |
| ----- | ------------------------------ | ---------- | --------- | -------- | ---- |
| 6.8   | fluxos-de-sequencia.md         | 1          | 1         | 0        | 0    |
| 8.2   | tarefas.md                     | 7          | 0         | 1        | 6    |
| 8.5   | tarefas.md                     | 9          | 6         | 3        | 0    |
| 8.6   | tarefas.md                     | 10         | 0         | 2        | 8    |
| 8.7   | tarefas.md                     | 16         | 14        | 2        | 0    |
| 8.8   | tarefas.md                     | 14         | 3         | 3        | 8    |
| 9.8   | recursos-e-interacao-humana.md | 11         | 1         | 1        | 9    |
| 9.4   | recursos-e-interacao-humana.md | 14         | 1         | 7        | 6    |
| 9.5   | recursos-e-interacao-humana.md | 10         | 7         | 1        | 2    |
| 10.1  | lacos-e-multi-instancia.md     | 6          | 4         | 1        | 1    |
| 10.2  | lacos-e-multi-instancia.md     | 2          | 2         | 0        | 0    |
| 10.4  | lacos-e-multi-instancia.md     | 21         | 8         | 8        | 5    |
| 10.5  | lacos-e-multi-instancia.md     | 14         | 1         | 9        | 4    |
| 10.7  | lacos-e-multi-instancia.md     | 4          | 3         | 1        | 0    |
| 14.2  | dados.md                       | 21         | 4         | 12       | 5    |
| 14.3  | dados.md                       | 82         | 20        | 22       | 40   |
| F10   | processo-raias-instancias.md   | 1          | 1         | 0        | 0    |
| Total |                                | 243        | 76        | 73       | 94   |

## Fatia 6.8

Atendidos: 01:01-667.

Decisões:

- **01:01-667.** Opções: atendido, ou parcial porque a volta passa pela Convergência e não entra direto na atividade. Escolhida: atendido. Por quê: o requisito pede a ligação a um objeto anterior, e a Convergência é um objeto anterior do fluxo. A volta direta à atividade depende das entradas múltiplas da fatia 6.4, que saiu, e a ligação ao próprio bloco e o ciclo sem limite também saíram do escopo revisto.

## Fatia 8.2

Atendidos: nenhum.

| Parcial   | O que falta                                                                                                                     |
| --------- | ------------------------------------------------------------------------------------------------------------------------------- |
| 09:09-101 | a tarefa ainda não lê os objetos de dados, que só existem no desenho, nem tem um Data Output separado dos campos do formulário. |

| Fora      | Motivo                                                                           |
| --------- | -------------------------------------------------------------------------------- |
| 01:01-074 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-075 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-076 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-333 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-334 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 08:08-199 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |

Decisões:

- **09:09-101.** Opções: atendido, porque a tarefa mostra tudo o que o escopo das expressões oferece, ou parcial. Escolhida: parcial. Por quê: o desenho da 8.2 diz que o requisito só fecha com os objetos de dados da parte 14, e eles entraram sem efeito na execução. O que o escopo revisto promete (quem aprova vê o pedido inteiro) está provado.

## Fatia 8.5

Atendidos: 07:07-132, 07:07-133, 07:07-136, 07:07-137, 07:07-242, 08:08-202.

| Parcial   | O que falta                                                                                                       |
| --------- | ----------------------------------------------------------------------------------------------------------------- |
| 07:07-135 | os demais atributos de Activity: repetição, compensação, recursos, propriedades, fluxo padrão e quantidades.      |
| 07:07-138 | a validação exige o script e recusa publicar o bloco sem ele (`missing-script`), então o caso só existe no motor. |
| 09:09-103 | o script ainda não lê os objetos de dados, que só existem no desenho.                                             |

Decisões:

- **Requisitos de herança (07:07-135, 07:07-111, 07:07-094 e 07:07-083).** Opções: atendido, porque o catálogo prova os atributos que o bloco tem, ou parcial, enquanto faltar atributo de Activity. Escolhida: parcial. Por quê: a lista já trata a herança da Etapa (07:07-077) como parcial pelos mesmos atributos que faltam. O teste do catálogo citado no pedido prova o que existe, e não a herança inteira.
- **07:07-138.** Opções: atendido, pelo caso da suíte, ou parcial. Escolhida: parcial. Por quê: o caso existe, mas `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/ScriptRulesTest.java` (`asksForTheScriptAndForTheResults`) recusa o bloco sem script, e ele não chega a uma versão publicada.
- **09:09-103.** Opções: atendido ou parcial. Escolhida: parcial. Por quê: é o mesmo motivo do 09:09-101: o desenho diz que ele fecha com os objetos de dados, que não têm efeito na execução.

## Fatia 8.6

Atendidos: nenhum.

| Parcial   | O que falta                                                                                 |
| --------- | ------------------------------------------------------------------------------------------- |
| 01:01-153 | o marcador do bloco ainda não é o envelope preenchido, que é a fatia 8.1, na segunda etapa. |
| 07:07-078 | faltam a Manual Task, a Business Rule Task e o indicador próprio de um tipo novo.           |

| Fora      | Motivo                                                                           |
| --------- | -------------------------------------------------------------------------------- |
| 01:01-336 | o escopo revisto tirou o `implementation` formal.                                |
| 01:01-346 | o escopo revisto tirou o `implementation` formal.                                |
| 07:07-088 | o escopo revisto tirou o `implementation` formal.                                |
| 07:07-090 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 07:07-091 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |
| 07:07-103 | o escopo revisto tirou o `implementation` formal.                                |
| 07:07-122 | o escopo revisto tirou o `implementation` formal.                                |
| 07:07-234 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |

Decisões:

- **Requisitos que a lista já dá como atendidos (8.2, 8.6, 8.8, 9.4, 10.1, 10.4 e 10.5).** Opções: citar toda prova nova que toque no assunto, ou só entrar quando a fatia criou um caso de conformidade com o mesmo id. Escolhida: a segunda. Por quê: é uma regra só, conferida por comparação da suíte com a base da branch (84f50ebb8), e evita trocar prova boa por parecida.
- **07:07-078.** Opções: fora, porque o indicador saiu do escopo, ou parcial. Escolhida: parcial. Por quê: o texto atual da lista diz que faltam Script e Receive, e os dois agora existem. A prova diz de qual fatia cada um veio.
- **Retirada do canal de envio da tela.** Opções: abrir uma linha para ela, ou registrar só aqui. Escolhida: registrar aqui, e citar no 01:01-153. Por quê: é o que o escopo revisto promete na 8.6, mas nenhum requisito da lista fala dela. A prova existe: `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-fields-activity.spec.tsx` ("não oferece canal, destinatário nem conteúdo no envio novo").

## Fatia 8.7

Atendidos: 01:01-156, 01:01-157, 01:01-158, 07:07-104, 07:07-105, 07:07-235, 08:08-194, 08:08-195, 09:09-095, 09:09-096, 09:09-097, 09:09-098, 09:09-099, 09:09-100.

| Parcial   | O que falta                                                                                                  |
| --------- | ------------------------------------------------------------------------------------------------------------ |
| 07:07-094 | os demais atributos de Activity: repetição, recursos, propriedades, fluxo padrão e quantidades.              |
| 07:07-111 | os demais atributos de Activity: repetição, compensação, recursos, propriedades, fluxo padrão e quantidades. |

Decisões:

- **07:07-104.** Opções: atendido, ou parcial porque o bloco não nomeia o participante remetente. Escolhida: atendido. Por quê: o requisito é a tarefa que espera mensagem de fora do processo, e a suíte confere que a mensagem do próprio processo não serve. O remetente é o fluxo de mensagem da colaboração, que é de outra parte.
- **09:09-095 e 09:09-098.** Opções: atendido por construção, ou parcial porque não há InputSet e OutputSet declarados. Escolhida: atendido. Por quê: a regra limita a no máximo um, e o catálogo só tem um campo de entrada e um de saída nesses blocos.

## Fatia 8.8

Atendidos: 01:01-347, 08:08-192, 08:08-193.

| Parcial   | O que falta                                                                                                                |
| --------- | -------------------------------------------------------------------------------------------------------------------------- |
| 07:07-083 | os demais atributos de Activity: repetição, recursos, propriedades, fluxo padrão e quantidades.                            |
| 09:09-093 | o campo da mensagem de entrada que a atividade não tem só gera aviso, então a entrada pode não ser equivalente à mensagem. |
| 09:09-094 | o campo da mensagem de saída que a atividade não devolve só gera aviso, então a saída pode não ser equivalente à mensagem. |

| Fora      | Motivo                                                                           |
| --------- | -------------------------------------------------------------------------------- |
| 01:01-077 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-078 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-079 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-344 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 01:01-345 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 07:07-081 | já atendido na lista, e a fatia não mudou o elemento.                            |
| 07:07-231 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |
| 07:07-232 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |

Decisões:

- **09:09-093 e 09:09-094.** Opções: atendido, porque o tipo diferente é erro, ou parcial. Escolhida: parcial. Por quê: a regra pede equivalência, e o teste mostra que o campo descoberto sai com gravidade de aviso, porque a atividade genérica leva os dados do contrato dentro de um campo dela.

## Fatia 9.8

Atendidos: 07:07-154.

| Parcial   | O que falta                                                                                          |
| --------- | ---------------------------------------------------------------------------------------------------- |
| 07:07-148 | as instruções e o resultado esperado seguem com nomes próprios, e não há parâmetros de apresentação. |

| Fora      | Motivo                                                                                      |
| --------- | ------------------------------------------------------------------------------------------- |
| 01:01-424 | o escopo revisto tirou as `renderings`; o formulário dinâmico da entrega 12 faz esse papel. |
| 07:07-147 | o escopo revisto tirou o `implementation` formal.                                           |
| 07:07-149 | o que falta nela são `implementation` e `renderings`, e o escopo revisto tirou os dois.     |
| 07:07-150 | o escopo revisto tirou o `implementation` formal.                                           |
| 07:07-151 | o escopo revisto tirou as `renderings`; o formulário dinâmico da entrega 12 faz esse papel. |
| 07:07-155 | o escopo revisto tirou as `renderings`; o formulário dinâmico da entrega 12 faz esse papel. |
| 07:07-156 | o escopo revisto tirou as `renderings`; o formulário dinâmico da entrega 12 faz esse papel. |
| 07:07-158 | o escopo revisto tirou as `renderings`; o formulário dinâmico da entrega 12 faz esse papel. |
| 07:07-159 | o escopo revisto tirou as `renderings`; o formulário dinâmico da entrega 12 faz esse papel. |

Decisões:

- **07:07-148.** Opções: fora, porque ninguém o cita no escopo revisto, ou parcial. Escolhida: parcial. Por quê: a fatia acrescentou o assunto e a prioridade com os nomes do WS-HumanTask, e a lista ainda diz que nenhum deles existe.
- **Instruções e resultado esperado.** Opções: abrir uma linha para eles, ou registrar só aqui. Escolhida: registrar aqui. Por quê: o escopo revisto os promete, mas nenhum requisito da lista fala deles. A prova existe: `packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/TaskBriefsTest.java` (`carriesTheInstructionsAndTheExpectedResultAsWritten`) e `apps/frontend/backoffice-e2e/src/process-task-context.spec.ts` ("a aprovação aberta no cartão mostra as instruções e o que foi pedido, e a decisão segue dali").

## Fatia 9.4

Atendidos: 07:07-162.

| Parcial   | O que falta                                                                                                 |
| --------- | ----------------------------------------------------------------------------------------------------------- |
| 01:01-428 | o id próprio do candidato, e o elemento nas demais atividades e no processo.                                |
| 01:01-430 | o elemento Resource declarado no processo, e a referência nas demais atividades e no processo.              |
| 03:03-073 | o elemento Resource declarado no processo, o recurso que não é humano e a referência nas demais atividades. |
| 07:07-009 | os recursos nas demais atividades.                                                                          |
| 07:07-042 | o elemento Resource declarado no processo e a referência nas demais atividades.                             |
| 07:07-060 | o Performer nas demais atividades.                                                                          |
| 07:07-160 | Performer e HumanPerformer como elementos próprios.                                                         |

| Fora      | Motivo                                                                                                          |
| --------- | --------------------------------------------------------------------------------------------------------------- |
| 01:01-429 | o candidato não tem id próprio: o `id` dele é o da pessoa ou do agrupamento, e o escopo revisto não pede outro. |
| 03:03-075 | não mudou: o mesmo papel já servia a várias tarefas de pessoa, e as demais atividades seguem sem recurso.       |
| 07:07-061 | não mudou: o candidato é um valor do bloco, sem id próprio nem documentação.                                    |
| 07:07-164 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id.                                |
| 07:07-041 | a 9.4 só o prepara; quem o fecha é a 9.6, que saiu do escopo.                                                   |
| 07:07-161 | a 9.4 só o prepara; quem o fecha é a 9.6, que saiu do escopo.                                                   |

Decisões:

- **07:07-162.** Opções: atendido, ou parcial porque não há o elemento com o nome PotentialOwner. Escolhida: atendido. Por quê: o que a lista dizia faltar (combinar várias pessoas e papéis e distinguir do responsável direto) existe do desenho à caixa de tarefas.
- **07:07-041 e 07:07-161.** Opções: parcial na 9.4, ou fora. Escolhida: fora. Por quê: o pedido diz que o requisito citado em duas fatias entra só na que o fecha, e a 9.6 saiu.
- **Aviso da tarefa sem ninguém.** Opções: abrir uma linha para ele, ou registrar só aqui. Escolhida: registrar aqui. Por quê: o escopo revisto o promete, mas nenhum requisito da lista fala dele. A prova existe: `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflowCandidatesTest.java` (`theTaskOfACardWithoutAnAssigneeOpensToNobodyWithAWarning`) e `apps/frontend/backoffice-e2e/src/process-task-candidates.spec.ts` ("a etapa sem candidato pede a indicação, e quem distribui a resolve pelo cartão").

## Fatia 9.5

Atendidos: 01:01-431, 07:07-043, 07:07-044, 07:07-045, 07:07-048, 07:07-049, 07:07-051.

| Parcial   | O que falta                                                                    |
| --------- | ------------------------------------------------------------------------------ |
| 07:07-050 | a expressão é um texto do candidato, sem o id e a documentação de BaseElement. |

| Fora      | Motivo                                                                   |
| --------- | ------------------------------------------------------------------------ |
| 07:07-152 | o escopo revisto tirou os atributos formais da instância nas expressões. |
| 07:07-153 | o escopo revisto tirou os atributos formais da instância nas expressões. |

Decisões:

- **07:07-043 e 07:07-045.** Opções: atendido, ou parcial porque a regra é do modelo e o teste da validação usa outros formatos inválidos. Escolhida: atendido. Por quê: o teste do modelo cobre a referência com a expressão, e a validação recusa todo candidato que o modelo diz não ser válido.

## Fatia 10.1

Atendidos: 08:08-145, 08:08-146, 08:08-148, 08:08-150.

| Parcial   | O que falta                                                                                                        |
| --------- | ------------------------------------------------------------------------------------------------------------------ |
| 08:08-147 | em sequência, ou com teto, o total conta também os itens que ainda não abriram, e não só as instâncias já criadas. |

| Fora      | Motivo                                                                           |
| --------- | -------------------------------------------------------------------------------- |
| 08:08-149 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |

Decisões:

- **08:08-147.** Opções: atendido, ou parcial pela leitura do total em sequência. Escolhida: parcial. Por quê: a lista já anota o ponto aberto entre o 08:08-147 e o 08:08-152, e o caso da suíte mostra total 3 com 2 instâncias criadas.

## Fatia 10.2

Atendidos: 08:08-111, 08:08-245.

Decisões:

- **08:08-111 e 08:08-245.** Opções: atendido, ou parcial pelo teto de 100 instâncias abertas. Escolhida: atendido. Por quê: o que faltava era o teto de 10. Cem é o limite de tamanho da plataforma, e não uma forma diferente de executar. No Para cada, a lista maior que cem abre o resto conforme as primeiras terminam (`packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/InterpreterForEachTest.java` (`opensAHundredItemsAtOnceAndOneByOneAboveTheLimit`)).

## Fatia 10.4

Atendidos: 07:07-071, 08:08-120, 08:08-121, 08:08-123, 08:08-241, 08:08-242, 08:08-243, 08:08-261.

| Parcial   | O que falta                                                                     |
| --------- | ------------------------------------------------------------------------------- |
| 01:01-161 | a repetição no serviço, no envio, no subprocesso e na chamada.                  |
| 01:01-162 | o atributo nas demais atividades.                                               |
| 01:01-421 | no Para cada a escolha continua no teto de itens, que nasce em 1, em sequência. |
| 07:07-072 | no Para cada com um item por vez o marcador continua com três linhas verticais. |
| 08:08-096 | o laço padrão como a outra característica, e a repetição nas demais atividades. |
| 08:08-112 | a entrada de dados ligada por Data Association.                                 |
| 08:08-118 | o id e a documentação de BaseElement.                                           |
| 08:08-119 | no Para cada a escolha continua no teto de itens, que nasce em 1, em sequência. |

| Fora      | Motivo                                                                                  |
| --------- | --------------------------------------------------------------------------------------- |
| 01:01-420 | a repetição não tem id próprio: é um campo do bloco, e o escopo revisto não pede outro. |
| 08:08-137 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id.        |
| 08:08-244 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id.        |
| 08:08-250 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id.        |
| 08:08-258 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id.        |

Decisões:

- **07:07-071.** Opções: atendido, ou parcial porque o serviço e o envio não se repetem. Escolhida: atendido. Por quê: o requisito é o desenho do marcador, e quem se repete em paralelo o leva. O que falta de atividades está no 01:01-161.
- **01:01-421 e 08:08-119.** Opções: atendido, porque a tarefa tem o modo, ou parcial pelo Para cada. Escolhida: parcial. Por quê: o Para cada também é multi-instância, e nele a escolha continua num número.
- **08:08-241.** Opções: parcial, como os dois de cima, ou atendido. Escolhida: atendido. Por quê: o requisito é o efeito, e nos dois blocos as instâncias abrem em paralelo pleno ou em sequência. O caso da suíte leva este id.

## Fatia 10.5

Atendidos: 08:08-265.

| Parcial   | O que falta                                                                             |
| --------- | --------------------------------------------------------------------------------------- |
| 01:01-419 | o id próprio da repetição e o item como um dado declarado.                              |
| 01:01-422 | a lista de origem num elemento de dados declarado, e não numa expressão.                |
| 01:01-423 | o item como um dado declarado, com nome próprio.                                        |
| 08:08-124 | a referência a um elemento de dados (Data Object ou Data Input), no lugar da expressão. |
| 08:08-127 | a referência a um elemento de dados de coleção.                                         |
| 08:08-130 | o inputDataItem como Data Input declarado, ligável por associação de dados.             |
| 08:08-132 | o outputDataItem como Data Output declarado, ligável por associação de dados.           |
| 08:08-262 | a passagem por uma DataInputAssociation.                                                |
| 08:08-264 | a passagem por um outputDataItem e uma DataOutputAssociation.                           |

| Fora      | Motivo                                                                           |
| --------- | -------------------------------------------------------------------------------- |
| 08:08-131 | o escopo revisto tirou o tipo formal do item.                                    |
| 08:08-133 | o escopo revisto tirou o tipo formal do item.                                    |
| 08:08-263 | o escopo revisto tirou as transformações dos dados do item.                      |
| 08:08-267 | já atendido na lista, e a fatia não criou caso de conformidade novo com este id. |

Decisões:

- **Dados da repetição sem os elementos formais (01:01-422, 08:08-124, 127, 130, 132, 262 e 264).** Opções: atendido, porque o efeito existe, ou parcial. Escolhida: parcial. Por quê: a lista pede os elementos de dados do BPMN, e a plataforma tem expressões e campos. O escopo revisto fica com o efeito.
- **08:08-257 (a condição lê os pareceres já dados).** Opções: pôr no JSON, ou só registrar aqui. Escolhida: registrar aqui. Por quê: o caso existe na suíte (`packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/AttendedRepetitionCases.java` (`twoOutOfThreeApprove`)), mas o requisito não está nas fatias da primeira etapa.

## Fatia 10.7

Atendidos: 08:08-142, 08:08-151, 08:08-246.

| Parcial   | O que falta                                                                                          |
| --------- | ---------------------------------------------------------------------------------------------------- |
| 08:08-152 | em sequência, ou com teto, as instâncias que ainda não abriram contam no total e ficam fora da soma. |

Decisões:

- **08:08-152.** Opções: atendido, ou parcial pelo mesmo motivo do 08:08-147. Escolhida: parcial. Por quê: o e2e mostra "1 aberta, 1 encerrada, 3 no total" na repetição em sequência, e a soma não fecha.

## Fatia 14.2

Atendidos: 01:01-447, 03:03-048, 03:03-056, 03:03-058.

| Parcial   | O que falta                                                                                      |
| --------- | ------------------------------------------------------------------------------------------------ |
| 01:01-446 | a estrutura definida em XML Schema.                                                              |
| 01:01-448 | a estrutura definida em XML Schema e a referência ao arquivo importado.                          |
| 03:03-049 | o XML Schema como padrão da estrutura.                                                           |
| 03:03-050 | escolher outra linguagem e o XML Schema como padrão.                                             |
| 03:03-051 | guardar no processo a localização e o tipo do arquivo: a importação copia a estrutura.           |
| 03:03-052 | os campos dos formulários e das atividades têm tipo próprio, sem apontar um item.                |
| 03:03-054 | recusar a coleção marcada à mão num item cujo tipo real não é uma lista.                         |
| 03:03-057 | nenhum teste confere o padrão, que no código é o de informação.                                  |
| 03:03-060 | a coleção não vai em mensagem, erro, escalação nem sinal, e nenhum teste confere o padrão falso. |
| 03:03-129 | a forma XML do elemento, que depende da exportação em BPMN (20.7), e o teste dos padrões.        |
| 03:03-130 | a forma XML da enumeração, que depende da exportação em BPMN (20.7).                             |
| 09:09-001 | o objeto do desenho não guarda nem lê o dado na execução.                                        |

| Fora      | Motivo                                                                                                               |
| --------- | -------------------------------------------------------------------------------------------------------------------- |
| 01:01-286 | o escopo revisto tirou o XML Schema.                                                                                 |
| 01:01-475 | o escopo revisto tirou o XML Schema.                                                                                 |
| 03:03-053 | a importação de JSON Schema copia a estrutura, e o item não guarda referência ao arquivo; o escopo revisto não pede. |
| 03:03-055 | não existe a conferência de coleção incoerente no item, que a especificação deixa como opcional.                     |
| 03:03-059 | o item não tem o atributo de importação: a estrutura do arquivo é copiada para ele.                                  |

Decisões:

- **O item de dados que já existia antes da fatia (natureza, coleção, id e documentação).** Opções: fora, porque a F1 da parte 1 o criou, ou registrar aqui. Escolhida: registrar aqui. Por quê: só a 14.2 cita estes requisitos, e a lista ainda os dá como ausentes, embora o código e os testes existam.
- **01:01-446 e 01:01-448.** Opções: atendido com JSON Schema, ou parcial. Escolhida: parcial. Por quê: a nota da tabela pede um tipo complexo de XSD, e o desenho (D12) já dizia que só com JSON Schema o 01:01-448 ficava sem entrega.
- **03:03-051, 03:03-053 e 03:03-059.** Opções: os três parciais, os três fora, ou só o 03:03-051 parcial. Escolhida: só o 03:03-051 parcial. Por quê: importar o arquivo existe, mas nenhum atributo do item diz de onde a estrutura veio.
- **03:03-057, 03:03-060 e 03:03-129.** Opções: atendido, porque o leitor aplica os padrões, ou parcial. Escolhida: parcial. Por quê: nenhum teste falharia se o padrão da natureza ou da coleção mudasse.

## Fatia 14.3

Atendidos: 01:01-092, 01:01-093, 01:01-094, 01:01-138, 01:01-363, 01:01-364, 01:01-365, 01:01-366, 01:01-544, 01:01-552, 01:01-719, 02:02-021, 02:02-022, 09:09-007, 09:09-013, 09:09-014, 09:09-020, 09:09-138, 09:09-142, 09:09-166.

| Parcial   | O que falta                                                                                                    |
| --------- | -------------------------------------------------------------------------------------------------------------- |
| 01:01-029 | não existem o Data Input nem o Data Output.                                                                    |
| 01:01-135 | a forma XML das duas associações, e a ponta na etapa em vez de num Data Input ou Data Output.                  |
| 01:01-362 | o objeto não guarda nem entrega o dado na execução.                                                            |
| 01:01-370 | o nome, as atribuições e a cópia do dado na execução.                                                          |
| 01:01-373 | na gravação a origem é a etapa, e não um elemento de dados, e a execução não lê a ligação.                     |
| 01:01-374 | na leitura o destino é a etapa, e não um elemento de dados, e a execução não lê a ligação.                     |
| 03:03-018 | as atividades de coreografia.                                                                                  |
| 03:03-027 | as atividades de coreografia.                                                                                  |
| 03:03-047 | o objeto só documenta o dado: não o guarda nem o entrega na execução.                                          |
| 09:09-006 | o objeto não guarda nem entrega o dado na execução.                                                            |
| 09:09-009 | as extensões, e a documentação com formato e em mais de um texto.                                              |
| 09:09-010 | entradas, saídas e campos das etapas têm tipo próprio, sem apontar um item.                                    |
| 09:09-012 | o ciclo de vida e as regras de acesso do dado, porque o objeto não tem valor na execução.                      |
| 09:09-019 | a auditoria, o monitoramento e as categorias de FlowElement, e o estado do dado.                               |
| 09:09-021 | a regra que recusa o objeto e o item com marcas de lista diferentes.                                           |
| 09:09-028 | as barras saem só da marca do objeto: o objeto sem ela que aponta um item de coleção aparece como dado único.  |
| 09:09-152 | a documentação e as extensões da ligação.                                                                      |
| 09:09-155 | na gravação a origem é a etapa, e não um elemento de dados.                                                    |
| 09:09-156 | na leitura o destino é a etapa, e não um elemento de dados.                                                    |
| 09:09-163 | a transformação, a atribuição, a documentação e as extensões, e a cópia do dado na execução.                   |
| 09:09-165 | a transformação, a atribuição, a documentação e as extensões, e a cópia do dado na execução.                   |
| 01:01-371 | não há regra que recuse duas ligações com o mesmo id, e a execução usa o mapeamento da etapa, e não a ligação. |

| Fora      | Motivo                                                                                                                        |
| --------- | ----------------------------------------------------------------------------------------------------------------------------- |
| 01:01-136 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-137 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-372 | a ligação de dados não tem nome: o painel dela não oferece rótulo.                                                            |
| 01:01-432 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-433 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-434 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-435 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-436 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-437 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-438 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-439 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-440 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-441 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-442 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-443 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-444 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 01:01-445 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-015 | não existe a referência a objeto de dados: cada objeto desenhado é um elemento próprio.                                       |
| 09:09-016 | não existe a referência a objeto de dados: cada objeto desenhado é um elemento próprio.                                       |
| 09:09-022 | não existe a referência a objeto de dados: cada objeto desenhado é um elemento próprio.                                       |
| 09:09-023 | não existe a referência a objeto de dados: cada objeto desenhado é um elemento próprio.                                       |
| 09:09-029 | não dá para pôr o mesmo objeto em dois lugares do desenho: dois objetos podem apontar o mesmo item, mas são dados diferentes. |
| 09:09-030 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |
| 09:09-031 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |
| 09:09-032 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |
| 09:09-033 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |
| 09:09-058 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-061 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-062 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-066 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-073 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-074 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-078 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-082 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-087 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-088 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-092 | não existe o conjunto de entradas e saídas (ioSpecification) nem Data Input ou Data Output: o objeto entrou só no desenho.    |
| 09:09-145 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |
| 09:09-151 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |
| 09:09-186 | o objeto de dados não tem efeito na execução, pelo escopo revisto.                                                            |

Decisões:

- **Como contar o que o objeto "só no desenho" cumpre.** Opções: tudo parcial, porque nada executa; tudo atendido, porque o elemento existe; ou separar o que é forma, atributo e desenho do que é comportamento do dado. Escolhida: separar. Por quê: a forma, os atributos e a linha estão prontos e testados; o elemento que a especificação exige para executar (01:01-362 e 01:01-370) fica parcial, porque o objeto não guarda o dado.
- **01:01-373, 01:01-374, 09:09-155 e 09:09-156.** Opções: atendido, porque a ligação tem origem e destino, ou parcial. Escolhida: parcial. Por quê: a especificação pede um elemento de dados nas duas pontas, e uma delas é sempre a etapa.
- **09:09-163 e 09:09-165.** Opções: fora, porque nada é copiado, ou parcial. Escolhida: parcial. Por quê: a leitura e a gravação são desenhadas como dois sentidos, com id, origem e destino, e faltam os outros atributos herdados.
- **01:01-138.** Opções: fora, parcial ou atendido. Escolhida: atendido. Por quê: o requisito é não haver direção na associação de dados, e o teste compara a ligação inteira, que só tem o id e as pontas.
- **09:09-007.** Opções: parcial, porque entradas e saídas não apontam item, ou atendido. Escolhida: atendido. Por quê: a regra é a estrutura poder faltar, e ela pode: no objeto sem item e no item sem estrutura.
- **09:09-021 e 09:09-028.** Opções: atendido, porque a marca de lista existe e aparece, ou parcial. Escolhida: parcial. Por quê: o código não compara a marca do objeto com a do item, e o desenho só olha a do objeto.
- **01:01-371.** Opções: atendido, porque a ligação tem id e ele vai e volta no documento, ou parcial. Escolhida: parcial. Por quê: a lista pede também o id único por associação e o id usado na execução, e nenhum dos dois existe.
- **09:09-138.** Opções: parcial, porque o mapeamento que falha ainda para a etapa num incidente, ou atendido. Escolhida: atendido. Por quê: o requisito é da associação de dados, que agora existe no desenho e não leva ficha nem muda o plano: há um caso da suíte com este id. O mapeamento é outra coisa, e a falha dele não mudou.

## Fatia F10

Atendidos: 04:04-182.

Decisões:

- **04:04-182.** Opções: atendido, ou parcial porque só a tarefa de pessoa entra (sem evento avulso). Escolhida: atendido, como o pedido indica. Por quê: a prova cobre a atividade fora do desenho até o fim da execução. O evento avulso e o `isClosed` ficaram fora do escopo da F10.

## O que cada fatia promete e onde está a prova

| Fatia | O que fica, pelo escopo revisto                                                    | Requisito com a prova                                                                                                                                                                                                                                                                                                                        |
| ----- | ---------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 6.8   | voltar a uma etapa anterior, com teto de voltas                                    | 01:01-667                                                                                                                                                                                                                                                                                                                                    |
| 8.2   | quem aprova vê o pedido inteiro na tarefa                                          | 09:09-101 (o que foi feito)                                                                                                                                                                                                                                                                                                                  |
| 8.5   | calcular entre etapas, sem serviço                                                 | 07:07-133 e 07:07-242                                                                                                                                                                                                                                                                                                                        |
| 8.6   | tirar da tela o canal que nada envia                                               | 01:01-153 (o que foi feito) e a decisão da fatia                                                                                                                                                                                                                                                                                             |
| 8.7   | enviar e receber mensagem com dados                                                | 08:08-194 e 08:08-195                                                                                                                                                                                                                                                                                                                        |
| 8.8   | serviço por operação, com o erro tratado no desenho                                | 01:01-347 e 08:08-193                                                                                                                                                                                                                                                                                                                        |
| 9.8   | prioridade e assunto no desenho; instruções e resultado esperado para quem executa | 07:07-154 e 07:07-148; as instruções, na decisão da fatia                                                                                                                                                                                                                                                                                    |
| 9.4   | um ou mais candidatos, e o aviso de tarefa sem ninguém                             | 07:07-162; o aviso, na decisão da fatia                                                                                                                                                                                                                                                                                                      |
| 9.5   | expressão que escolhe quem recebe                                                  | 07:07-044 e 07:07-048                                                                                                                                                                                                                                                                                                                        |
| 10.1  | "Item 3 de 12" na tela, e o número do item nos campos                              | 08:08-145 e 08:08-146                                                                                                                                                                                                                                                                                                                        |
| 10.2  | doze ao mesmo tempo                                                                | 08:08-245                                                                                                                                                                                                                                                                                                                                    |
| 10.4  | tarefa humana e aprovação repetidas por uma lista, em paralelo ou em sequência     | 08:08-241 e 08:08-261                                                                                                                                                                                                                                                                                                                        |
| 10.5  | a lista das respostas segue para a próxima etapa                                   | 08:08-265 e 08:08-264 (o que foi feito)                                                                                                                                                                                                                                                                                                      |
| 10.7  | "basta a primeira resposta" e "dois de três aprovam"                               | 08:08-142 e 08:08-246                                                                                                                                                                                                                                                                                                                        |
| 14.2  | item com objeto e lista, e a importação de JSON Schema                             | 03:03-058, e 03:03-049 e 03:03-051 (o que foi feito)                                                                                                                                                                                                                                                                                         |
| 14.3  | o objeto de dados no desenho, sem efeito na execução                               | 09:09-014, 09:09-166 e 09:09-138; a marca de lista está na tabela do topo                                                                                                                                                                                                                                                                    |
| F10   | a tarefa avulsa, com histórico                                                     | 04:04-182; o histórico, em `apps/backend/run/core/src/test/java/dev/processplatform/run/core/domain/model/ProcessRunAdHocTest.java` (`theRequestKeepsTheRunAsItIsAndGoesToTheWorker`) e `apps/frontend/backoffice-e2e/src/process-ad-hoc-activity.spec.ts` ("cancelar a atividade a tira da execução, e a linha do tempo conta o que houve") |

## Decisões que valem para todas as fatias

- **Requisito que a lista já dá como atendido.** Opções: citar de novo todos, nenhum, ou só os que ganharam prova melhor. Escolhida: só os que ganharam um caso novo da suíte de conformidade com o mesmo id. Por quê: é o critério do pedido ("só entra se a fatia trouxe prova melhor"), aplicado do mesmo jeito em todas. São três: 08:08-243, 08:08-261 e 08:08-265.
- **Teste de navegador (e2e) como prova.** Opções: aceitar sozinho, ou só ao lado de outro teste quando o requisito é de execução. Escolhida: só ao lado de outro teste. Por quê: no e2e os serviços são simulados, então ele prova a tela e o documento gravado, e não a execução.
- **Requisito de atributos herdados (BaseElement, Activity, FlowElement).** Opções: atendido quando o elemento existe, ou parcial enquanto faltar um atributo herdado. Escolhida: parcial. Por quê: o texto do requisito é a herança inteira, e a falta fica dita em uma frase.
- **Requisito citado em mais de uma fatia.** Opções: repetir, ou pôr só na que o fecha. Escolhida: só na que o fecha. Por quê: é a regra do pedido, e o `confere.py` acusa a repetição.
- **Objeto de dados nas outras fatias (09:09-101 e 09:09-103).** Opções: atendido com a 14.3 no desenho, ou parcial. Escolhida: parcial. Por quê: a tarefa e o script não leem o objeto, que não tem valor na execução.
- **Ordem das provas em cada texto.** Opções: a ordem em que foram achadas, ou a do pedido. Escolhida: a do pedido (suíte de conformidade, serviço, painel e e2e). Por quê: quem lê acha primeiro a prova mais forte.

## Conferência

- `confere.py`, por último: 17 arquivos, 149 requisitos, 405 citações de arquivo, 523 nomes de teste, zerado.
- O que ele confere: JSON válido, id na lista da fatia, id em uma fatia só, arquivo que existe na `GH-165`, nome do teste no arquivo citado, sem caminho absoluto e sem travessão, e nenhum id ao mesmo tempo fora e com prova. Com nome de teste, arquivo e id trocados de propósito, ele acusou os três.
- Os 88 arquivos citados e as seis listas estavam iguais ao commit `a7b284904`.
- Ensaio do `requisitos-fatia.py`: os 17 JSON rodaram na cópia de `ensaio/`, sem erro. Cada um mudou a sua lista, cada requisito ficou na seção esperada, nenhum id sumiu e nenhum passou de atendido a parcial. A pasta `ensaio/` ficou no lugar e pode ir para a lixeira.
- A contagem do ensaio parte das listas como estavam nesse commit, sem nenhuma das 17 fatias marcada.
- Não confere: se os testes passam. Nenhum foi rodado.
