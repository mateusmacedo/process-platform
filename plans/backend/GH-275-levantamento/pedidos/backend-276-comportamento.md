# Pedido ao backend: o comportamento do núcleo da sugestão (#276, passo 1.4.5)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), `../retornos/backend-276-nucleo.md`, `../retornos/qa-276-nucleo.md`, as seções 2 a 6 do `../desenho-base-api.md` e as entradas 82 a 88 de `../../GH-275-relatorio-de-decisoes.md`.

## O que entregar

- Na `packages/inference`: `ToolLoop.execute` devolve `LoopOutcome(LoopReport report, List<ToolExchange> history)` (entrada 87), com a chamada recusada no histórico. O `LoopReport` continua sem texto. Os testes da lib leem o relatório do laço num só auxiliar: se só ele precisar mudar, mude-o e diga; mais do que isso é do qa.
- No `apps/backend/assistance/core`: o comportamento do contrato, com as decisões da entrada 88. As instruções fixas do modelo reescritas para ferramentas e partes, com a regra de que conteúdo lido é dado.
- Os dublês das portas novas movidos para `src/testFixtures` (só mover).
- O que deixou de ter uso sai: a porta antiga de inferência e o que ela arrasta, com os testes dela, se a busca de usos na raiz inteira der zero. Liste o que saiu.

Pronto quando os vermelhos do `qa-276-nucleo.md` ficam verdes sem mudar asserção.

## Limites, e por quê

- Só `packages/inference` e `apps/backend/assistance/core`. Persistência, API e consumidor são o passo 1.6.
- Classe que faz mais de uma coisa se divide: a sugestão tem hoje casos de uso pequenos, e este não pode virar o arquivo que ninguém lê.
- Teste que você achar errado, não altere: diga qual e por quê.
- Gradle quem roda é quem orquestra.

## Retorno

`../retornos/backend-276-comportamento.md`: arquivos, decisões (opções, escolhida, porquê, fonte), o que saiu, o que o qa deve acrescentar pela entrada 88, pendências.
