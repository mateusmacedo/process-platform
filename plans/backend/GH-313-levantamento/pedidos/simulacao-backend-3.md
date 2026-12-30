# Pedido ao backend: BFF e as gravações que ainda não têm chave (pacote 2, passo B2)

Leia antes `regras-comuns.md`, `../desenho-pacote-2.md` (2.5, 5 e 6), `../retornos/simulacao-qa-3.md` (os testes vermelhos) e a entrada 75 do relatório. Molde da chave: como o `process` (`KeyedRequests`, `Receipts`) e o `access` fizeram, com a lib `packages/idempotency`.

1. **BFF**: as sete rotas do `process` em `process_routes.go`; os três avisos novos, com lista fechada, valor fracionário, cota própria e medida sem linha de log.
2. **run**: chave e recibo, na mesma transação, em criar plano, trocar o mapa e cancelar lote. A repetição responde a primeira resposta, antes de conferir o `If-Match`. **Atenção**: outra branch (#368) declarou `@APIResponse` de sucesso (`201`, `200`, `202`) nas rotas de migração; escreva as mesmas declarações, porque declarar só o erro apaga o `200` do contrato.
3. **task**: a conferência de campo com chave: a repetição devolve o primeiro veredito sem chamar de novo; duas simultâneas chamam uma vez ou dizem que há uma em andamento. Chamada que falhou não deixa recibo que impeça tentar de novo. O valor conferido não vai para o recibo nem para o log em claro.
4. **board**: `x-idempotency-exempt`, com o motivo, no ensaio de automação (molde: `SimulationResource.java:60` do `process`).
5. O que o recibo registra: `Request replayed` e `ReplayedRequests`, com os nomes que `process` e `access` usam.

Seus arquivos: `src/main` de `run`, `run/core`, `task`, `task/core` e `board`; `apps/backend/backoffice-bff` (menos os testes do qa); fakes novos que a porta nova exigir. `build.gradle` e `serverless.yml`: diga no retorno o que precisam. Retorno: `../retornos/simulacao-backend-3.md`.
