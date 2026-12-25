# Retorno: requisitos das fatias F1, F2 e F3 na lista da parte 1

Situação: FINAL

Pedido: [requisitos-179.md](../pedidos/requisitos-179.md). Conferido no código da branch em `63790fa43`, sem alteração local em `apps` nem em `packages`.

## Resultado

| Fatia     | Requisitos | Marcados | Não marcados |
| --------- | ---------: | -------: | -----------: |
| F1 (#179) |         36 |       19 |           17 |
| F2 (#180) |         15 |       13 |            2 |
| F3 (#181) |          8 |        6 |            2 |
| Total     |         59 |       38 |           21 |

**O primeiro critério de aceite das três issues não está cumprido como está escrito**: ele pede 36, 15 e 8 requisitos em "atendido", e são 19, 13 e 6.

Contagens da lista: antes, 148 ausentes, 51 parciais e 0 atendidos; agora, **114 ausentes, 47 parciais e 38 atendidos** (199 no total). Saíram 34 dos ausentes e 4 dos parciais.

Arquivos alterados: `plans/backend/13-requisitos/mensagens-sinais-erros.md` e este retorno.

## Marcados

- **F1 (19)**: 01:01-459, 01:01-460, 01:01-461, 02:02-136, 02:02-138, 02:02-139, 02:02-140, 02:02-141, 07:07-233, 09:09-105, 10:10-005, 10:10-012, 10:10-041, 10:10-042, 10:10-158, 10:10-159, 10:10-160, 10:10-243, 11:11-034.
- **F2 (13)**: 02:02-147, 02:02-148, 02:02-149, 02:02-150, 02:02-151, 02:02-152, 10:10-011, 10:10-013, 10:10-014, 10:10-161, 10:10-162, 10:10-163, 11:11-036.
- **F3 (6)**: 10:10-009, 10:10-219, 10:10-220, 10:10-221, 10:10-222, 11:11-072.

## Não marcados

Siglas de caminho: as do desenho da parte 1. A coluna "Fecha em" é proposta, tirada do desenho e do plano.

### F1 (17)

| Requisito | O que falta                                                                                                                                                                                                  | Onde olhei                                                                                                                                                                                    | Fecha em                                           |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------- |
| 02:02-135 | O erro é conteúdo do evento, mas não é o Fault de uma Operation: não há Operation                                                                                                                            | busca por `Operation` em `PG`, `PD` e `PC`, sem ocorrência; ADR 0057, "Decidido e ainda não implementado"                                                                                     | F7                                                 |
| 02:02-137 | A falha da atividade gera o erro (`PG/RunErrors.java:66`); a falha de uma Operation não, porque ela não existe                                                                                               | os mesmos; o caso 02:02-137 da suíte prova só a metade da atividade                                                                                                                           | F7                                                 |
| 03:03-122 | `Error` tem os três atributos no documento JSON; faltam o uso pelas operações e o intercâmbio em XML, que a coluna "Falta" pede                                                                              | `PD/DeclarationReader.java:295`; busca por BPMN em XML, sem ocorrência                                                                                                                        | F7 e parte 20                                      |
| 07:07-216 | A atividade sai do estado ativo, mas não há estado Failed: capturada, ela sai como `interrupted`; sem captura, fica ativa com o incidente                                                                    | `RC/domain/model/StepStates.java:36-38` (`active`, `waiting` e `done`); `InterpreterWorkflowErrorsTest.java:188`; `FAILED` da ficha só no Fim e na etapa de chamada (`PG/RunErrors.java:172`) | sem dono: nenhum desenho o cita além do da parte 1 |
| 09:09-104 | Falta `Message` entre os elementos com `ItemDefinition`                                                                                                                                                      | `PG/EventDefinition.java:22-25` (erro, escalação e sinal)                                                                                                                                     | F4                                                 |
| 09:09-106 | O mesmo: o par vale para erro, escalação e sinal                                                                                                                                                             | o mesmo; `PC/EventRules.java:367`                                                                                                                                                             | F4                                                 |
| 09:09-107 | O mesmo: não há lançamento de mensagem                                                                                                                                                                       | o mesmo; `CF/ErrorCases.java:59`                                                                                                                                                              | F4                                                 |
| 09:09-108 | O mesmo: a espera por mensagem não tem carga                                                                                                                                                                 | o mesmo; `CF/ErrorCases.java:62`                                                                                                                                                              | F4                                                 |
| 10:10-031 | As referências existem na espera e na borda; faltam no Início e no temporizador, que também capturam                                                                                                         | `PG/NodeTypes.java:135-141` e `:220-226`                                                                                                                                                      | partes 2 e 3                                       |
| 10:10-032 | O mesmo, com as definições contidas                                                                                                                                                                          | o mesmo                                                                                                                                                                                       | partes 2 e 3                                       |
| 11:11-001 | O Início e o temporizador ainda têm o gatilho em campos soltos                                                                                                                                               | o mesmo                                                                                                                                                                                       | partes 2 e 3                                       |
| 11:11-002 | Há 3 dos 10 subtipos; faltam Cancel, Compensation, Conditional, Message, Link, Terminate e Timer                                                                                                             | `PG/EventDefinition.java:22-25`                                                                                                                                                               | F4 e outras partes                                 |
| 11:11-005 | O catálogo diz os tipos por posição e a validação recusa os outros, mas os subconjuntos ainda não são os da especificação, e o Início não tem nenhum                                                         | `PG/NodeTypes.java:81-87`; `PC/EventRules.java:137`                                                                                                                                           | F4 e outras partes                                 |
| 11:11-008 | A definição contida e a reutilizável existem; o temporizador, que é o exemplo do texto, continua em campos soltos                                                                                            | `PG/Declarations.java:13`; `PG/NodeTypes.java:220-226`                                                                                                                                        | parte 2                                            |
| 11:11-009 | **Só falta o teste.** O código está pronto (`PG/EventDefinition.java:17`, `PD/DeclarationReader.java:137-139` e a tela), mas nenhum teste confere a documentação nem as extensões de uma definição de evento | busca por `documentation` em todos os testes; `definitions-dialog.spec.tsx:327` preenche a documentação e não a confere                                                                       | um teste, já neste PR se quiserem                  |
| 11:11-010 | Falta a `Message` referida pela `MessageEventDefinition`                                                                                                                                                     | `PG/EventDefinition.java:22-25`                                                                                                                                                               | F4                                                 |
| 11:11-033 | Falta o uso no subprocesso de evento, que a coluna "Falta" pede                                                                                                                                              | busca por subprocesso de evento em `PG`, sem ocorrência; desenho, 4.2                                                                                                                         | parte 11                                           |

### F2 (2)

| Requisito | O que falta                        | Onde olhei                                                             | Fecha em |
| --------- | ---------------------------------- | ---------------------------------------------------------------------- | -------- |
| 03:03-123 | O intercâmbio em XML               | `PD/DeclarationReader.java:340`; busca por BPMN em XML, sem ocorrência | parte 20 |
| 11:11-035 | A captura no subprocesso de evento | como em 11:11-033                                                      | parte 11 |

### F3 (2)

| Requisito | O que falta                                                                   | Onde olhei                                                    | Fecha em      |
| --------- | ----------------------------------------------------------------------------- | ------------------------------------------------------------- | ------------- |
| 10:10-007 | As Conversations que agrupam os eventos publicados. O desenho já previa (D33) | busca por `Conversation` em `PG`, `PD` e `PC`, sem ocorrência | parte 17      |
| 11:11-071 | A captura no Início e no subprocesso de evento                                | `PG/NodeTypes.java:135-141`; desenho, 4.2                     | partes 3 e 11 |

Dos 21, 11 estão em "Ausentes" e 10 em "Parciais". Os 11 ausentes já têm parte do código e seriam parciais: 03:03-122, 03:03-123, 09:09-104, 09:09-106, 09:09-107, 10:10-007, 10:10-031, 11:11-009, 11:11-010, 11:11-035 e 11:11-071. O pedido manda deixar a linha onde está, e não os movi. Reclassificados, a lista ficaria com 103 ausentes, 58 parciais e 38 atendidos.

## Decisões

1. **O que é "atendido por inteiro"**. Opções: (a) o texto vale para os tipos que já existem; (b) tudo o que a coluna "Falta" pede existe, e também todo elemento que o texto exige. Escolhida: (b). Por quê: o README define "Falta" como o que precisa existir para o requisito ficar atendido de ponta a ponta. Fonte: `13-requisitos/README.md`, linha 13.
2. **Requisitos que citam Message ao lado de Error, Escalation e Signal** (09:09-104, 106, 107, 108 e 11:11-010). Opções: marcar, com três dos quatro prontos; não marcar. Escolhida: não marcar. Por quê: falta parte, e a F4 cria a mensagem. Fonte: ADR 0057, "Decidido e ainda não implementado".
3. **Operation em 02:02-135 e 02:02-137**. Opções: tratar a atividade do catálogo como Operation (D13, opção A); esperar a F7. Escolhida: esperar. Por quê: a equivalência está desenhada e não existe no código. Se vocês aceitarem a equivalência já, 02:02-137 pode ser marcado sem código novo. Fonte: desenho, D13 e F7.
4. **11:11-008**. Opções: marcar, porque as duas formas existem; não marcar. Escolhida: não marcar. Por quê: o temporizador é o exemplo do próprio texto e continua em campos soltos. Fonte: `PG/NodeTypes.java:220-226`.
5. **07:07-233 marcado sem o estado Failed**. Opções: segurar junto com 07:07-216; marcar. Escolhida: marcar. Por quê: a coluna "Falta" dele pede só o erro interruptivo capturado pela borda sem ação de uma pessoa, e isso está provado; o estado é o 07:07-216. Fonte: `InterpreterWorkflowErrorsTest.java:172`.
6. **"Entre Pools" em 10:10-009 e 10:10-219**. Opções: segurar até a parte 16; marcar. Escolhida: marcar. Por quê: o texto descreve o uso típico, a coluna "Falta" está cumprida, a difusão alcança execuções de qualquer processo do workspace, e a D33 não lista os dois entre os que dependem de outra parte. Fonte: `RP/RunTable.java:70-75`; desenho, D33.
7. **Forma da linha**. Opções: "Provado de novo na fatia", da parte 9; "Falta: nada. Atendido na fatia", da parte 15. Escolhida: a segunda. Por quê: a da parte 9 é de requisito que já nasceu atendido; a da parte 15 é de linha que mudou de seção. Fonte: commit `718f4955`, requisitos 04:04-158 e 04:04-159.
8. **Trecho da linha também nos testes**. Opções: só no código, como na parte 15; em todas as citações. Escolhida: em todas, porque o pedido define a citação assim. `:linha` sozinho repete o arquivo da citação anterior, como no modelo.
9. **Frase no cabeçalho sobre os 21 que ficaram**. Opções: só as contagens; contagens e motivo. Escolhida: a segunda, como o cabeçalho da parte 9 explica as mudanças dele.

## O que mudaria no desenho e no plano (não editados)

Desenho, `13-partes/01-mensagens-sinais-erros.md`:

- Linha 9: acrescentar "Depois das fatias F1 a F3: 114 ausentes, 47 parciais e 38 atendidos."
- Linhas 812, 836 e 859 (requisitos de F1, F2 e F3): acrescentar "Atendidos: 19", "Atendidos: 13" e "Atendidos: 6", e onde fecham os demais.
- D33 (linha 396): hoje cita só o 10:10-007 destas fatias. Entrariam também 03:03-122, 03:03-123, 10:10-031, 10:10-032, 11:11-001, 11:11-002, 11:11-005, 11:11-008, 11:11-033, 11:11-035 e 11:11-071.
- Linhas 55 e 415 e o anexo descrevem o levantamento e não mudariam.

Plano, `13-catalogo-de-nos-bpmn.md`:

- Linha 51 (parte 1, "A implementar"): 199 passaria a 161. As linhas das partes 9 e 15 ainda têm os números do levantamento, mesmo com fatia entregue; mudar só esta deixaria a tabela desigual.
- Linha 184: "2.687 requisitos a implementar" passaria a 2.649, contando só esta lista.
- Linhas 113 a 115: F1, F2 e F3 estão marcadas como feitas, com 21 requisitos ainda abertos. Convém dizer onde eles fecham.
- Linhas 30 e 205 são o resultado do levantamento e não mudariam.

## O que não foi conferido

- Nenhum teste, build ou formatador rodou. Que os testes passam vem da esteira verde citada no relatório de decisões (24/12 22:20). Falta o `pnpm format:check` sobre a lista.
- Os testes de 10:10-041 cobrem o documento, a validação, a ordem das referências e a tela. Nenhum executa um processo cujo evento lança por definição referida.
- 09:09-105 não tem e2e de edição com mais de uma definição; o e2e citado mostra uma espera com dois sinais.
- O texto da especificação não foi relido: usei a descrição da lista.
- As linhas valem para `63790fa43`. Mudança de código antes do merge pode deslocá-las.

Conferido por programa: as 328 citações foram relidas do texto gravado, cada trecho na linha citada; as 161 linhas não marcadas e a seção de pontos a decidir estão iguais às de antes; os 199 identificadores aparecem uma vez cada.
