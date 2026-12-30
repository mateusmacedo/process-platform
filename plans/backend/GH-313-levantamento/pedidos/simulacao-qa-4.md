# Pedido ao qa: pacote 2, rodada 4

Leia antes `regras-comuns.md`, `../retornos/simulacao-qa-3.md`, `../retornos/simulacao-backend-3.md` e a entrada 82 do relatório.

O código das chaves de `run` e `task` está pronto e compila (só o `src/main`). Faça, nesta ordem:

1. **Pôr em dia os testes que não compilam mais** no `run-core`, `run-persistence`, `run`, `run-worker`, `task-core`, `task-persistence` e `task`: construtores com o recibo e `execute` com a chave. O fake `InMemoryFieldCheckReceipts` muda de `src/test` da aplicação para o `testFixtures` do `task-core`, para os dois usarem o mesmo.
2. **Migração** (criar plano, trocar o mapa, cancelar lote), no molde do `process`: a repetição devolve a mesma resposta sem novo efeito; o mesmo recibo com outro corpo é recusado; duas simultâneas gravam uma vez; o cancelamento interrompido no meio termina na repetição; sem cabeçalho, `400`; a linha `Request replayed` e a medida `ReplayedRequests`.
3. **Conferência de campo**: a repetição não chama o serviço externo de novo; duas simultâneas chamam uma vez e a segunda recebe `409`; a reserva vencida libera; `UNAVAILABLE`, 429 e falha liberam; a ordem permissão, recibo, tarefa; e o recibo gravado **não contém a chave nem o SHA-256 do pedido** (`ConcealedRequest`), conferido no item que vai para a tabela.
4. **Adaptadores** `DynamoMigrationReceipts`, `DynamoFieldCheckReceipts` e `DynamoSampleSets` (este no `process-persistence`), com o `MockedDynamo` dos vizinhos: condição, prazo, vencido tratado como ausente e o que é gravado.
5. **BFF**: `process_routes_test.go` ainda espera `404` em `draft/revisions/3`, rota que agora existe; e a lista das sete rotas novas.

Aprenda com a análise do PR anterior: cada teste afirma no próprio corpo; só a chamada que falha dentro do `assertThrows`; sem `throws Exception` à toa; sem `Thread.sleep`.

Para cada prova, diga a sabotagem que a derruba. Fora: painel e e2e (rodada 5, depois do frontend). O Go você roda (`go test` do BFF, pelo `heavy-run`; o `span-attributes.json` já está no lugar); Java, não. Retorno: `../retornos/simulacao-qa-4.md`.
