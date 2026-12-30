# Pedido ao qa: os casos do laço que ficaram sem teste (#276, passo 1.4.5)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), `../retornos/qa-276-ferramentas.md`, `../retornos/backend-276-laco.md` (seção "Lacunas e testes que faltam") e as entradas 81 a 84 de `../../GH-275-relatorio-de-decisoes.md`.

O código do laço já existe. Estes testes nascem depois dele, então verde não prova nada sozinho: para cada um, diga a sabotagem exata (arquivo, trecho antes e depois) que o deixa vermelho. Eu as rodo.

## O que provar

Cada item da lista de lacunas do backend. Os que valem dinheiro vêm primeiro: o prazo do roteador por volta e não por item, os eventos que esperam uma ferramenta lenta, e a interrupção durante a reserva ou a liquidação.

## Limites, e por quê

- Só `packages/inference/src/test`. Se um teste mostrar defeito no código, deixe-o vermelho e descreva no retorno: quem corrige é o backend.
- Sem espera real que dependa da carga da máquina.
- Gradle quem roda é quem orquestra.

Retorno: `../retornos/qa-276-lacunas.md`.
