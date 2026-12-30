# Pedido ao qa: os testes do núcleo da sugestão sobre o laço (#276, passo 1.4.5)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), `../retornos/backend-276-nucleo.md` inteiro, as seções 2, 3.2, 4.4 a 4.6 e 5 do `../desenho-base-api.md` e as entradas 82 a 87 de `../../GH-275-relatorio-de-decisoes.md`.

## O que entregar

- Os testes atuais que deixaram de compilar, ajustados à assinatura nova sem perder o que cobrem.
- Os dublês das portas novas e o que a seção "O que o qa deve cobrir" lista, nascendo vermelhos na asserção. A seção "Corpos mínimos" diz o que passaria por acaso: afirme também o lado que não passa.
- Os casos de queda, entrega repetida e corrida com as portas em memória se comportando como as de verdade (escrita condicionada), e não com respostas combinadas.

## Limites, e por quê

- Só `apps/backend/assistance/core/src/test`. A `packages/inference` está sob prova, com trocas propositais de código; ela vai passar a devolver um `LoopOutcome(LoopReport report, List<ToolExchange> history)` (entrada 87): prove o ajuste pelo pedido que chega ao modelo na segunda execução, e não por essa assinatura.
- Se um caso não der para provar com o contrato atual, diga no retorno.
- Gradle quem roda é quem orquestra.

## Retorno

`../retornos/qa-276-nucleo.md`: os testes, com o que devem dar hoje e por quê; o comando; a troca de código que derruba cada proteção; defeitos vistos no contrato; decisões.
