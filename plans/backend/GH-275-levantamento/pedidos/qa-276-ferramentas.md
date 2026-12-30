# Pedido ao qa: testes que falham das ferramentas de leitura (#276, passo 1.4.5)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), `../retornos/backend-276-ferramentas.md` inteiro, as seções 2, 3.1, 3.2 e 4.4 do `../desenho-base-api.md` e as entradas 78 a 82 de `../../GH-275-relatorio-de-decisoes.md`.

## O que provar

- Cada linha da tabela "Casos difíceis" do contrato, no `ToolLoop`, com a porta da volta e as ferramentas falsas suas.
- A ordem reservar, chamar, entregar e liquidar, e que nenhum caminho libera a reserva sem prova de que nada foi gerado: prazo estourado, transmissão cortada, cancelamento e queda.
- As partes chegam uma a uma, na ordem em que saem, e não todas no fim: é a exigência do mantenedor para a tela.
- Instrução escondida no conteúdo lido nunca entra nas instruções, e o modelo que obedece esbarra na lista fechada, no formato e na autorização.
- O determinístico reproduz tudo isso sem fornecedor.
- O relatório da execução não traz texto do processo, da pessoa nem do modelo.

## Limites, e por quê

- Só `packages/inference/src/test` e `src/testFixtures`. O `assistance-core` é o passo seguinte.
- Cada teste falha na asserção, e não por falta de compilação. Separe os que nascem verdes, com o motivo.
- Tempo controlado, sem espera real: teste que dorme mente quando a máquina está carregada.
- Gradle quem roda é quem orquestra. Eu confiro a sua lista contra a rodada.

## Retorno

`../retornos/qa-276-ferramentas.md`: a lista dos que devem falhar com a asserção esperada, os verdes de nascença, a sabotagem que prova cada proteção, decisões e o que não foi coberto.
