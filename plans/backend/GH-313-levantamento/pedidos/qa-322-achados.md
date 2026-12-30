# Pedido ao qa: vermelho dos achados do revisor (#322)

Leia antes `regras-comuns.md` e, inteiro, `../retornos/revisor-pacote-1.md` (achados A3, M1 a M5 e B1, com arquivo e linha) e `../retornos/backend-1-3c.md` (construtores removidos e testes a adaptar). Worktree `GH-322`.

## 1. Adaptar os testes aos construtores removidos

Todo teste que chamava um construtor curto passa a conferência de forma explícita (o substituto que já existe nos testes, como `NoWorkspaceDeleted.check()`). Só a chamada muda: nenhuma afirmação sai ou afrouxa.

## 2. Testes novos, que devem nascer vermelhos onde o código não cumpre

| #   | O que provar                                                                                                                                                                                                                                                                                                                                | Hoje      |
| --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------- |
| A3  | A ligação de produção confere o espaço: em `board/consumer`, `integration/consumer` e `run/worker`, o caso de uso montado por `UseCases` recusa o efeito quando a porta do `access` diz excluído                                                                                                                                            | sem teste |
| M1  | O relatório do núcleo do `board` leva o espaço recusado e o sem resposta, no reconciliador e na agenda, e o handler os transforma em log e medida, de ponta a ponta                                                                                                                                                                         | sem teste |
| M2  | A agenda pergunta a situação uma vez por espaço em cada rodada; e, quando a rodada estoura o prazo, o aviso de `access` sem resposta já saiu                                                                                                                                                                                                | vermelho  |
| M3  | Falha ao ler a marca na admissão da ocorrência conta como falha, com log e medida, e a ocorrência continua na fila                                                                                                                                                                                                                          | vermelho  |
| M4  | A criação da execução (início, filha, por assinatura, por migração) e a do cartão são gravadas com a condição da marca: marcado entre a conferência e a gravação, nada nasce, e a recusa é a de espaço excluído; disputa com a marca repete até 3 vezes. Siga o padrão de `packages/board-persistence` e `packages/integration-persistence` | vermelho  |
| M5  | Evento externo depois do consumo da exclusão: mesma resposta 403 a quem chamou, com o log e a medida de espaço excluído                                                                                                                                                                                                                     | vermelho  |
| B1  | O reconciliador tira as esperas de espaço excluído antes de cortar em 100, e as de espaço ativo não atrasam                                                                                                                                                                                                                                 | vermelho  |

O teste compila contra o código de hoje: quando o vermelho pede assinatura que não existe, diga no retorno qual é e deixe o teste pronto num bloco do próprio retorno, em vez de quebrar a compilação dos vizinhos.

## Limites, e por quê

Só `src/test` e `src/testFixtures`. Você não roda Gradle nem compila Java por outro caminho: quem roda é quem orquestra, porque só essa rodada prova algo e a máquina aguenta uma por vez.

## Retorno

`../retornos/qa-322-achados.md`: arquivos, cada teste com o vermelho esperado e por quê, a sabotagem de cada proteção, as decisões e o que não foi rodado.
