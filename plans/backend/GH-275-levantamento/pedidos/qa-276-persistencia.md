# Pedido ao qa: testes da persistência da sugestão (#276, passo 1.6, parte do dado)

Leia antes `regras-comuns.md`, as seções 3, 4, 5 e 7 de `../desenho-base-api.md`, as entradas 74 a 90 de `plans/backend/GH-275-relatorio-de-decisoes.md`, as portas de `apps/backend/assistance/core/src/main/**/port/out/` e o que já existe em `packages/assistance-persistence`. Como o vizinho faz: `packages/run-persistence` e as escritas condicionais dele.

As portas do núcleo já dizem as assinaturas. Escreva os testes, vermelhos, de cada uma que o DynamoDB implementa:

| O quê                                  | O que os testes provam                                                                                                                                                                                          |
| -------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Partes (`PART#<seq>`)                  | cada parte é um item; a ordem é a da sequência; a mesma parte entregue duas vezes não duplica; leitura a partir de `afterPart`, com paginação do DynamoDB; quem perdeu a posse não grava                        |
| Chamadas e reserva (`CALL#`, `SPEND#`) | duas reservas simultâneas não passam do teto; liquidar com o valor real devolve a diferença; liquidar duas vezes conta uma; a não liquidada continua contando como gasta; mês da reserva, e não o da liquidação |
| Posse e estado                         | tomar a tentativa, renovar, parar, concluir e cancelar, cada um com a condição e a corrida dele; estado final não volta                                                                                         |
| Pedidos abertos (`OPEN#<pessoa>`)      | no máximo 3 por pessoa e espaço; o quarto é recusado; o que passou do prazo não conta; duas criações simultâneas não passam juntas; terminar libera a vaga                                                      |
| `gsi1`                                 | só o que mudou aparece; a projeção não leva o pedido, as partes nem o texto da pessoa                                                                                                                           |
| Espaço excluído                        | nada é gravado depois da marca, pela mesma forma dos outros serviços                                                                                                                                            |
| Validade e tamanho                     | cada item tem o vencimento certo; o que passa de 400 KB é recusado antes da escrita, com erro que diz o motivo                                                                                                  |

Se o núcleo ainda não tem a porta de que um item precisa (pedidos abertos, `gsi1`, marca do espaço), não a invente: diga no retorno a assinatura que falta, com o lugar e o motivo, e siga com os outros.

Seus arquivos: `src/test` e `src/testFixtures` de `packages/assistance-persistence`. Retorno: `../retornos/qa-276-persistencia.md`, com a tabela teste, motivo da falha esperada e sabotagem que o derruba.
