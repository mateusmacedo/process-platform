# Pedido ao backend: a persistência da sugestão (#276, passo 1.6, parte do dado)

Leia antes `regras-comuns.md`, `../retornos/qa-276-persistencia.md`, as seções 3, 4, 5 e 7 de `../desenho-base-api.md`, as entradas 74 a 90 do relatório e os testes do qa. Como o vizinho faz: `packages/run-persistence`, inclusive a marca de espaço excluído, que agora está nesta worktree.

## O que construir

1. `DynamoSuggestions` implementa `SuggestionProgress` e `DynamoSpending` implementa `SpendReservations`, até os testes do qa passarem.
2. No núcleo, as portas que faltavam, com os casos de uso, e a implementação delas:
   - **parar**: gravar o pedido de parada (`STOP_REQUESTED`), só com a sugestão em andamento, por quem a pediu ou por quem pode cancelar a de outra pessoa;
   - **partes a partir de uma sequência** (`afterPart`);
   - **pedidos abertos** (`OPEN#<pessoa>`): reservar e liberar a vaga, no máximo 3 por pessoa e espaço, com o vencido fora da conta e a corrida resolvida pela versão;
   - **mudanças** (`gsi1`): a leitura por cursor, com a `revision` que o item precisa ter;
   - **espaço excluído**: a marca e o encerramento das sugestões abertas, na mesma forma dos outros serviços.
3. `Spending.add` sai, se nada mais o usa.

## Pontos fechados por quem orquestra

- `Spending.of` soma o reservado: diga isso no Javadoc da porta.
- O item que passa de 400 KB é erro nosso, e não da pessoa: a sugestão termina como falha, com motivo próprio e linha de log, sem `context_too_large`.
- O custo real acima do reservado é notado no **núcleo** (é regra de negócio) e o entrypoint faz a linha `ERROR` e a medida; o núcleo só o devolve.
- A API de cada porta fica na língua do domínio, e o núcleo não conhece o DynamoDB.

Para o que não tem teste do qa, escreva a assinatura e o comportamento e liste no retorno o que o qa precisa cobrir.

Seus arquivos: `src/main` de `packages/assistance-persistence` e de `apps/backend/assistance/core`. Retorno: `../retornos/backend-276-persistencia.md`.
