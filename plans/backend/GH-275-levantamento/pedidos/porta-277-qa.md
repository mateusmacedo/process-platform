# Pedido ao qa: suíte de contrato da porta de inferência (passo P3 da #277)

Valem as `regras-comuns.md` desta pasta e o `desenho-adaptadores.md` (seções 2.1 e 3) com a entrada 106 do `GH-275-relatorio-de-decisoes.md`. Worktree `GH-276`.

Um backend escreve ao mesmo tempo o `packages/inference/src/main/**`. A assinatura combinada é a da seção 2.1: `TurnContinuation`, `PastTurn(exchanges, continuation)`, `TurnEnded(status, usage, retryAfter, continuation)` e `InferenceUsage` com `cacheReadTokens` e `cacheWriteTokens`; os construtores antigos continuam valendo.

## Arquivos exclusivos

`packages/inference/src/{testFixtures,test}/**`. O `build.gradle` do pacote não é seu: se faltar o `java-test-fixtures`, diga no retorno.

## O que entregar

1. `TurnInferenceContract`, abstrata, em `testFixtures`, com os casos C1 a C12, e a subclasse do determinístico. Cada caso prova comportamento observável da porta, e a subclasse só monta o cenário.
2. A continuação no laço: a volta seguinte recebe a continuação da anterior, sem alteração e na ordem; a volta sem continuação segue válida; o ajuste da resposta fora do contrato vai sem continuação.
3. A continuação nunca aparece em `toString`, exceção nem no que o laço entrega para gravar.
4. Os tokens de cache somados no gasto e o teto (`maxCostMicros`) nunca menor que o custo de uma volta.

Java não se roda: escreva, diga que não rodou, e liste por teste o motivo esperado da falha antes da implementação e a sabotagem de uma linha que o derruba.

Retorno: `../retornos/porta-277-qa.md`, com as decisões e o que não foi provado.
