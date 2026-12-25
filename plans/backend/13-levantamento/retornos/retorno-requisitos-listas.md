# Retorno: listas de requisitos das partes 1, 2, 4 e 5

Situação: FINAL

Pedido: [requisitos-listas.md](../pedidos/requisitos-listas.md), ampliado em 25/12/2026, às 14:55, com as linhas de mensagem, as de várias definições no mesmo evento e qualquer outra das quatro listas que o código já tenha mudado. Conferido no código do commit `51eb4336`, extraído à parte: nenhuma citação vem de arquivo com mudança sem commit.

## Resultado

| Lista                              | Antes (ausentes, parciais, atendidos) | Agora      | Mudaram de seção | Soma |
| ---------------------------------- | ------------------------------------- | ---------- | ---------------: | ---: |
| Parte 1 (`mensagens-sinais-erros`) | 103, 57, 39                           | 46, 95, 58 |               67 |  199 |
| Parte 2 (`eventos-de-borda`)       | 61, 52, 16                            | 16, 47, 66 |               54 |  129 |
| Parte 4 (`eventos-intermediarios`) | 90, 40, 20                            | 52, 47, 51 |               40 |  150 |
| Parte 5 (`eventos-de-fim`)         | 55, 11, 15                            | 24, 16, 41 |               31 |   81 |

**O critério "os 29 requisitos da F4 em atendido" não está cumprido**: são 13 atendidos e 16 parciais. As 41 linhas da tarefa 2 estão todas atendidas.

Requisitos da parte 1 por fatia, agora: F1, 25 de 36 atendidos; F2, 13 de 15; F3, 6 de 8; F4, 13 de 29; F5, 1 de 46, com 45 parciais.

Arquivos alterados: as quatro listas, a coluna "A implementar" das partes 1, 2, 4 e 5 na tabela do plano (141, 63, 99 e 40) e este retorno.

## Parte 1

**Fatia F4 (29)**

- Atendidos (13): 01:01-030, 01:01-284, 01:01-467, 01:01-468, 03:03-070, 03:03-071, 03:03-072, 07:07-099, 07:07-113, 07:07-115, 07:07-116, 10:10-200, 10:10-202.
- Parciais (16):

| Requisitos                                  | O que falta                                                       | Fecha em             |
| ------------------------------------------- | ----------------------------------------------------------------- | -------------------- |
| 01:01-279, 01:01-280, 01:01-455 a 01:01-458 | a referência à Message pelas operações e pelos fluxos de mensagem | F7 e F9              |
| 01:01-466                                   | `operationRef`                                                    | F7                   |
| 01:01-571, 01:01-649                        | os dois Participants                                              | F9 e parte 16        |
| 01:01-584, 11:11-052                        | o Início por mensagem                                             | F4 da parte 3        |
| 03:03-061                                   | os Participants e o envelope como decorador do fluxo de mensagem  | F9 e parte 16        |
| 03:03-062                                   | o uso pelos fluxos de mensagem                                    | F9                   |
| 03:03-131                                   | os fluxos de mensagem e o XML                                     | F9 e parte 20        |
| 10:10-008                                   | os Pools e a tela das chaves de correlação                        | F5 (tela) e parte 16 |
| 11:11-051                                   | `operationRef` e o Início por mensagem                            | F7 e F4 da parte 3   |

**Fatias F1 a F3**: atendidos agora 09:09-104, 09:09-106, 09:09-107, 09:09-108 e 11:11-010, que esperavam a mensagem. O 11:11-002 passou a dizer que faltam seis tipos.

**Fatia F5 (46)**: o núcleo e a execução têm commit, e a tela não. Por isso 45 estão em parciais, com a citação do que existe. O 05:05-079 (troca simples de mensagens entre processos) está atendido pela F4. **Quando a tela tiver commit, estes 45 precisam de nova passagem**: 31 esperam só por ela; os outros 14 pedem também outra fatia ou parte (01:01-036, 02:02-073, 074, 076, 078, 080, 081 e 083, 05:05-005, 077, 078 e 080, 10:10-006 e 10:10-321).

**Fatias F6, F7 e F9**: 01:01-278, 04:04-012 e 10:10-325 passaram de ausentes a parciais; o texto de 02:02-079 e 03:03-135 (parciais) e de 01:01-281, 07:07-121 e 11:11-153 (ausentes) foi acertado.

Das 497 citações que já estavam na lista, 147 estavam em outra linha e 5 tinham o trecho mudado; as que ficaram foram realinhadas.

## Partes 2, 4 e 5

- **Mensagem, para atendidos**: 01:01-193 a 01:01-203, 10:10-231 e 10:10-270 (parte 2); 01:01-189 a 01:01-192 e 01:01-393 a 01:01-400 (parte 4); 01:01-118 a 01:01-121 e 01:01-382 a 01:01-387 (parte 5).
- **Mensagem, parciais**: 01:01-188 e 01:01-392 (`operationRef`, F7); 01:01-185 e 01:01-389 (tela das chaves, F5, e a marca de notação adaptada na espera com prazo, I2); 10:10-156 (Participant, F9 e parte 16).
- **Várias definições, para atendidos**: o lançamento, 10:10-044, 10:10-226 e 11:11-057.
- **Várias definições, para parciais**: a captura, 10:10-034, 10:10-224, 10:10-225 e 11:11-056 (I7), 10:10-258 e 11:11-058 (B7); o Fim, 10:10-172 e 11:11-055 (T4); e 01:01-594 e 11:11-004, também pelo Início (F7 da parte 3). **O código já atende a captura por qualquer uma das definições e o Fim com todas, mas nenhum teste prova isso.**
- **Várias definições, ausentes como estavam**: as de Parallel Multiple (01:01-595, 10:10-228, 10:10-229, 10:10-261, 11:11-067 a 11:11-070), porque `parallelMultiple` não existe, e 10:10-183 e 10:10-184, que dependem de fluxo de mensagem.
- **Erro, escalação e sinal, para atendidos, além das 41**: 01:01-219, 01:01-223, 01:01-405 a 01:01-411, 02:02-144 a 02:02-146, 02:02-155 a 02:02-157, 10:10-238, 10:10-254, 10:10-255, 10:10-272 e 10:10-277 (parte 2); 02:02-154, 10:10-194, 10:10-206, 01:01-601 e 10:10-192 (parte 4); 02:02-142, 02:02-153 e 10:10-170 (parte 5).
- **De ausentes para parciais**: 10:10-239 (a borda nova nasce interrompendo, B4) e 10:10-278 (Cancel, B9 e parte 13); 01:01-587 e 01:01-592 (o Início, partes 3 e 11) e 10:10-197 (o evento intermediário sem definição, I1); 11:11-199 e 11:11-203 (compensação e cancelamento, T7 e parte 13).
- **Só o texto do "Falta" refeito**: 26 parciais da parte 2, 24 da parte 4 e 7 da parte 5.

## Decisões de critério

1. **Requisito cuja coluna "Falta" pede mais do que o texto dele** (01:01-279, 280, 455 a 458 e 03:03-062). Opções: (a) atendido, porque o atributo em si existe; (b) parcial, porque a coluna pede a referência por operações e fluxos. Escolhida: (b). Por quê: é o critério da marcação das F1 a F3 (decisão 1 do `retorno-179-requisitos.md`). **Com (a), 7 dos 16 parciais da F4 passariam a atendidos.**
2. **Participants**. Opções: tratar a execução como participante; esperar a F9 e a parte 16. Escolhida: esperar, em 01:01-571, 01:01-649, 03:03-061 e 10:10-156, que definem a comunicação ou o destino por eles. O 10:10-231 cita o participante só como origem da mensagem, e o "Falta" dele não o pede: atendido.
3. **01:01-284 sem `messageRef` no Início**: marcado. O texto fala de "vários message Events", e o Início tem requisito próprio (01:01-117, parte 3), citado na linha.
4. **`dataInputAssociations` e `dataOutputAssociations`** (01:01-382, 387, 389, 394, 395, 400, 405 e 411). Opções: esperar a parte 14; aceitar a chave da saída e as expressões da entrada como a associação com os dados da execução. Escolhida: a segunda, que é a decisão D16 do desenho da parte 4. **Corrige a minha primeira rodada**, que tinha deixado 01:01-405 e 01:01-411 parciais. A linha diz que Data Object e transformação ficam na parte 14.
5. **Comportamento com código e sem teste** (várias definições na captura e no Fim). Opções: atendido pelo código; parcial até haver o teste. Escolhida: parcial, como o 11:11-009 ficou até ganhar o teste dele.
6. **Requisitos da F5 sem a tela**. Opções: deixar como ausentes até a fatia fechar; parciais já. Escolhida: parciais, porque o "Falta" dizia que a chave não existe, e ela existe.
7. **Tipo de evento sem o Início** (01:01-587, 592 e 594): parcial, como o 01:01-584 e o 01:01-586, cujo "Falta" já citava o Início.
8. **Vizinha que mudou de estado**: muda também de seção, na ordem do identificador, porque o README diz que o estado é o título da seção.

## Conferência das citações

| Lista   | Citações | Resultado contra o commit |
| ------- | -------: | ------------------------- |
| Parte 1 |     1130 | todas batem               |
| Parte 2 |      712 | todas batem               |
| Parte 4 |      581 | todas batem               |
| Parte 5 |      327 | todas batem               |

Dois programas deram o mesmo resultado: o `realinha-lista.py`, sem alteração, sobre a cópia do commit, e um conferidor próprio que lê cada arquivo por `git show`. O próprio também confere que o texto da especificação, as camadas e a seção de pontos a decidir estão iguais aos de antes, que cada identificador aparece uma vez e que os títulos batem com a contagem.

**Atenção ao próximo commit**: contra os arquivos ainda sem commit, 227 citações mudam de linha, e nenhum trecho deixa de existir. Quando esses arquivos tiverem commit, rode o `realinha-lista.py` com `--apply` nas quatro listas.

## Sem certeza: ficaram onde estavam

- **10:10-198 e 11:11-062** (evento sem definição só no fluxo normal), ausentes: o bloco de lançamento não se prende a uma atividade, mas nenhuma regra nem teste diz isso.
- **02:02-143** (lançamento de erro no fluxo normal), ausente: não existe, e depende da decisão D01 da parte 4.

Duas linhas foram movidas com uma ressalva que vale a sua leitura:

- **07:07-236 e 08:08-196** ("só um receive ativo por chave"): duas esperas com a mesma chave podem abrir; a mensagem que casa com as duas não vai a nenhuma. Tratei como cumprido pela decisão D03 do desenho, e a linha diz o que acontece.
- **02:02-087** (o valor da mensagem seguinte tem de coincidir): a recebida é recusada; a enviada com outro valor sai, e a divergência só é apontada.

## Fora destas listas

- **Texto do plano que ficou velho e não editei**: linha 113, F1 com 25 dos 36 atendidos (e não 19), e os outros 11 fecham na F7 e nas partes 2, 3, 4, 5, 11, 13 e 20; linhas 116 e 117, F4 com 13 dos 29 e F5 com 1 dos 46; e "2.687 requisitos a implementar", em "Riscos". As linhas das outras partes na tabela continuam com os números do levantamento.
- **Texto da tela que diverge da execução**: `event-definitions.tsx:39` diz que, sem evento escolhido, "a borda só é acionada por uma pessoa", mas a borda sem definição que interrompe captura qualquer erro (`InterpreterErrorsTest`, `theBoundaryWithoutDefinitionCatchesAnyError`).
- **Listas das outras partes** (8, 14, 16 e 17, por exemplo) não foram lidas e podem ter o mesmo atraso.

## O que não foi conferido

- Nenhum teste, build ou formatador rodou; falta a checagem de formatação das listas e do plano.
- O texto da especificação foi relido só para os requisitos da F4 e os de várias definições; nos demais usei a descrição da lista.
- Sem e2e próprio, com prova em teste de unidade e do interpretador: o fim de sinal e o de mensagem, o lançamento intermediário de escalação e a borda de sinal montados na tela, e a borda de mensagem que não interrompe.
- O fim de mensagem e o de sinal dentro de subprocesso têm o mesmo código do nível do processo, mas nenhum teste próprio; as linhas 08:08-213 e 11:11-203 dizem isso.
