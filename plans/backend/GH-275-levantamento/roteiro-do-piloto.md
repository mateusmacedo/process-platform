# Roteiro do piloto da operação assistida (#282)

Origem: seção 5.2 do [desenho](./desenho-ajuda-e-piloto.md). O piloto só começa com a tabela abaixo preenchida pelo mantenedor (passo 7.1). Nada de dado real vai ao fornecedor antes da autorização.

## Antes de começar

| Item                                                 | Valor                                     |
| ---------------------------------------------------- | ----------------------------------------- |
| Espaço do piloto                                     | "Piloto operação assistida"               |
| Usuário A (cria, publica e acompanha)                | o mantenedor                              |
| Usuário B (revisa e conclui a tarefa)                | o mantenedor                              |
| Fornecedor do espaço (OpenAI ou Anthropic)           | Anthropic, `claude-sonnet-5-6`            |
| Envio da descrição e do desenho do processo          | sim, só dado fictício, data: 02/01/2027   |
| Envio dos campos da tarefa que a pessoa lê           | sim, só dado fictício, data: 02/01/2027   |
| Envio do título, da descrição e dos campos do cartão | sim, só dado fictício, data: 02/01/2027   |
| Retenção no fornecedor com dado real                 | não se aplica: nenhum dado real é enviado |
| Teto de gasto do espaço no mês                       | US$ 10                                    |
| Janela de datas                                      | a partir de 02/01/2027                    |

Decisão do mantenedor (01/01/2027): bastam dois usuários, e a mesma pessoa pode usar os dois (entrada 197 do [relatório](../GH-275-relatorio-de-decisoes.md)).

Permissões: A precisa criar e publicar processo, iniciar execução e ler quadro e execução; B precisa ler e concluir tarefa e ler o quadro. Nenhuma das duas precisa administrar o espaço.

## As duas tarefas equivalentes

Mesma forma e mesmo número de passos, com assuntos diferentes, para a segunda não repetir a primeira.

|                        | Sem assistência                                               | Com assistência                                            |
| ---------------------- | ------------------------------------------------------------- | ---------------------------------------------------------- |
| Assunto                | Reembolso de viagem                                           | Pedido de compra                                           |
| Entrada                | Valor, motivo e "Urgente"                                     | Valor, justificativa e "Urgente"                           |
| Decisão                | A partir de R$ 1.000,00 vai ao gerente; abaixo, ao financeiro | A partir de R$ 1.000,00 vai à diretoria; abaixo, a compras |
| Regra do campo         | Motivo obrigatório quando urgente                             | Justificativa obrigatória quando urgente                   |
| Valores de conferência | 999,99; 1.000,00; 1.000,01                                    | os mesmos                                                  |
| Tarefa de B            | Escrever o parecer do reembolso                               | Escrever o parecer da compra, com "Ajudar a preencher"     |

## Passos

1. **Conferir**: chave ligada só no espaço do piloto; pilha de observabilidade no ar; nenhuma resposta com o aviso "Resposta de teste".
2. **A, sem assistência**: criar o processo de reembolso, conferir os três valores na tabela de expectativas e publicar. Anotar início, fim e cada pedido de ajuda.
3. **B, sem assistência**: concluir a tarefa do reembolso, com o parecer escrito à mão.
4. **A, com assistência**: descrever o pedido de compra, responder às perguntas, marcar o que entra, escolher os responsáveis, conferir os três valores, publicar e abrir um pedido.
5. **B, com assistência**: na tarefa, "Ajudar a preencher", ler os trechos, inserir, revisar e concluir.
6. **A**: "Explicar caminho" no cartão; "Propor ajuste no processo" numa decisão; publicar a versão nova e conferir que o pedido em curso segue na versão dele.
7. **Reversão**: desligar a chave com uma sugestão pendente. O pedido novo é recusado, a sugestão não se aplica mais, e a edição manual e a conclusão de tarefa continuam. Religar.
8. **Revisão com A e B**: quais desenhos aceitos não representavam a intenção, e por quê.

## Medidas

| Medida                                       | Sem   | Com     | De onde sai                                                          |
| -------------------------------------------- | ----- | ------- | -------------------------------------------------------------------- |
| Tempo até a primeira simulação correta       | ___   | ___     | cronômetro; `ClientSimulationVerified` (`origin` manual e assistida) |
| Fronteira certa                              | ___/3 | ___/3   | tabela de expectativas                                               |
| Tempo da tarefa de B                         | ___   | ___     | cronômetro                                                           |
| Pedidos de ajuda técnica                     | ___   | ___     | quem acompanha                                                       |
| Correções depois de aplicar ou concluir      | ___   | ___     | quem acompanha                                                       |
| Explicações com limitação                    | n/a   | ___     | linha `path_explained`                                               |
| Aplicadas, em parte, descartadas e obsoletas | n/a   | ___     | linha `suggestion_resolved`                                          |
| Releituras que barraram                      | n/a   | ___     | `ClientRecheckBlocked`                                               |
| Custo por fluxo e total                      | n/a   | US$ ___ | gasto do mês, na tela do espaço                                      |

## Parada

Publicação que ninguém pediu, dado enviado sem autorização, texto de uma pessoa visto por outra ou teto de gasto atingido. Quem acompanha desliga a chave na página do espaço, anota a hora, o que houve e o que foi visto. Só o mantenedor religa.

## O que o piloto não prova

Dois usuários da mesma pessoa e uma ordem fixa (sem assistência primeiro) dão uma indicação, e não uma estatística: a segunda rodada também se beneficia do aprendizado da primeira.
