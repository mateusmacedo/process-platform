# Pedido ao qa: segunda rodada da chave do `process` (pacote 2)

Leia antes `regras-comuns.md`, os retornos `../retornos/simulacao-qa-1.md` (lista da rodada 2) e `../retornos/simulacao-backend-1.md` (tabela de falhas esperadas, pendências 4 e 5) e a entrada 79 do relatório.

## Fazer

1. `DynamoDefinitionsTest`, `DynamoConnectionsTest`, `DynamoPartnersTest` e `DynamoVersionsTest`: 14 falhas, porque o recibo entrou na transação. Não basta trocar o número: cada teste passa a conferir que o recibo está **na mesma transação**, com `kind`, os dois resumos e o prazo, e que a imagem de conexão não leva o segredo.
2. Corrida no núcleo: duas tentativas simultâneas com um efeito só, em cada família (processo, rascunho, conexão, parceiro, duplicação, desativação); a perdedora relê o recibo; o documento e o segredo que ela criou são apagados; em desfecho desconhecido, nada é apagado.
3. As linhas `WARN` de limpeza (`Orphan draft document kept`, `Orphan connection secret kept`), sem segredo, chave nem nome.
4. A repetição da remoção e da troca com `removeSecret`: tira o segredo de novo só quando a conexão atual não ganhou outro.
5. Tirar de `ProcessModelTest` os casos de `IdempotencyKey` e `Receipt` do serviço, dizendo no retorno qual teste da lib `packages/idempotency` cobre cada um. O que a lib não cobrir, você acrescenta nos testes dela.

## Arquivos

Seus: `Dynamo*Test`, `MockedDynamo`, `ProcessModelTest`, testes novos em `apps/backend/process/core/src/test` e `packages/idempotency/src/test`. O backend edita ao mesmo tempo `src/main`, os fixtures novos e as matrizes de cobertura REST: não toque neles. Retorno: `../retornos/simulacao-qa-2.md`, com a sabotagem que derruba cada teste.
