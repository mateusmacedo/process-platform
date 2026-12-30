# Pedido ao backend: o código das ferramentas de leitura (#276, passo 1.4.5)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), `../retornos/backend-276-ferramentas.md`, `../retornos/qa-276-ferramentas.md` e as entradas 78 a 83 de `../../GH-275-relatorio-de-decisoes.md`. A 83 fecha o que o contrato não dizia.

## O que entregar

O código de `ToolLoop`, `DeterministicTurnInference`, `TurnInferenceByProvider` e dos valores, até os 53 testes do qa ficarem verdes, com os antigos ainda verdes. O contrato já existe: mude assinatura só se ela impedir o comportamento, e diga qual e por quê.

## O que mais importa

- O dinheiro: nenhum caminho devolve a reserva sem prova de que nada foi gerado.
- A entrega: cada parte sai assim que chega, uma por vez, na ordem.
- O prazo do roteador vale para a volta inteira, e não por item: o qa avisou que o teste dele não distingue os dois.
- Nada do que o modelo leu entra nas instruções, e nada do texto dele entra no relatório.

## Limites, e por quê

- Só `packages/inference/src/main` e o `README.md` da lib.
- Você não altera teste: quem precisa que ele passe não pode ser quem o muda. Teste que parece errado, ou lacuna que você achar, vai para o retorno.
- Gradle quem roda é quem orquestra, porque só essa rodada prova algo e a máquina aguenta uma validação pesada por vez.

Retorno: `../retornos/backend-276-laco.md`, com as decisões, o que não foi provado e os testes que faltam.
