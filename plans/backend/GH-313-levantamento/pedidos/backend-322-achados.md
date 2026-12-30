# Pedido ao backend: correção dos achados do revisor (#322)

Leia antes `regras-comuns.md`, `../retornos/revisor-pacote-1.md` (M1 a M5, B1, B7 e B8, com arquivo e linha) e `../retornos/qa-322-achados.md` (os testes já escritos e as assinaturas que eles pedem). Worktree `GH-322`.

## O que corrigir

| #   | Resultado esperado                                                                                                                                                                                                                                                                               |
| --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| M2  | Agenda e admissão de ocorrência perguntam a situação uma vez por espaço em cada rodada. O aviso de `access` sem resposta sai mesmo quando a rodada estoura o prazo                                                                                                                               |
| M3  | Falha ao ler a marca na admissão conta como falha, com log e medida, e a ocorrência continua na fila                                                                                                                                                                                             |
| M4  | Execução (início, filha, por assinatura, por migração) e cartão são gravados com a condição de a marca não existir, na mesma transação. Recusa pela marca é a de espaço excluído; disputa repete até 3 vezes. Padrão a seguir: `packages/board-persistence` e `packages/integration-persistence` |
| M5  | Evento externo depois do consumo: a mesma resposta 403 a quem chamou, com log e medida de espaço excluído                                                                                                                                                                                        |
| B1  | O reconciliador tira as esperas de espaço excluído antes de cortar em 100                                                                                                                                                                                                                        |
| B7  | `Automations.saveForShutdown` sem `default` na porta: todo adaptador é obrigado a implementar                                                                                                                                                                                                    |
| B8  | A reentrega de migração já encerrada não conta de novo; a falha da varredura sai em uma linha só                                                                                                                                                                                                 |
| M1  | Só o que o teste do qa mostrar faltando                                                                                                                                                                                                                                                          |

Em M4, confira o limite de 100 itens da transação do DynamoDB em cada gravação antes de acrescentar a condição, e diga no retorno a conta de cada uma. Se alguma passar, pare naquela e me diga.

## Limites, e por quê

Só `src/main` de `board`, `integration` e `run` (com `core`, `consumer` e `worker`) e de `packages/{board,integration,run}-persistence`. Você não altera teste: teste que parece errado vai para o retorno. Gradle quem roda é quem orquestra, porque só essa rodada prova algo e a máquina aguenta uma por vez.

## Retorno

`../retornos/backend-322-achados.md`: arquivos, o que cada correção faz e onde, as decisões com opções, a conta das transações, a sabotagem de cada proteção e o que não foi rodado.
