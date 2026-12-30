# Pedido ao qa: segunda rodada da persistência da sugestão (#276, passo 1.6)

Leia antes `regras-comuns.md`, `../retornos/backend-276-persistencia.md` (as pendências e a lista do que está sem teste) e a entrada 91 de `plans/backend/GH-275-relatorio-de-decisoes.md`.

1. Teste tudo o que a seção "O que o qa precisa cobrir" lista. O código existe: os testes devem dar verde, e o retorno traz a sabotagem que derruba cada um.
2. Vermelhos, para o próximo passo do backend:
   - a criação da sugestão reserva a vaga, e cancelar, concluir, falhar e vencer a liberam; o quarto pedido é recusado sem gravar nem enfileirar;
   - criar sugestão e gravar a configuração exigem o espaço aberto na mesma transação; espaço excluído recusa com o erro que os outros serviços usam;
   - a tentativa que toma a sugestão de um espaço excluído encerra sem chamar o fornecedor;
   - o gasto do mês usa `committed` (com o reservado) e `spent` (o liquidado);
   - a vaga que perde cinco disputas gera a linha de disputa.
3. Leve `InMemoryAssistance` e os quatro testes de `add` do `DynamoSpendingTest` para reserva e liquidação, para `Spending.add` poder sair.

Seus arquivos: `src/test` e `src/testFixtures` de `packages/assistance-persistence` e de `apps/backend/assistance/core`. Retorno: `../retornos/qa-276-persistencia-2.md`, com as assinaturas que o código precisa ganhar, o que ficará vermelho e o que não compila até lá, separado por arquivo.
