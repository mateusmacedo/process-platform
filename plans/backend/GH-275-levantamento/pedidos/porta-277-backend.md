# Pedido ao backend: a porta de inferência pronta para os adaptadores (passos P1 e P4 da #277)

Valem as `regras-comuns.md` desta pasta e o `desenho-adaptadores.md` (seções 2.1, 2.3 e 2.4) com a entrada 106 do `GH-275-relatorio-de-decisoes.md`. Worktree `GH-277`.

## Arquivos exclusivos

`packages/inference/{src/main/**,README.md,build.gradle}`, e em `apps/backend/assistance/**/src/main/**` e `packages/assistance-persistence/src/main/**` só o que a mudança da porta obrigar. Testes não são seus: um qa escreve ao mesmo tempo `packages/inference/src/{testFixtures,test}/**`.

## O que entregar

1. As assinaturas da seção 2.1, primeiro, para o qa compilar contra elas; os construtores antigos continuam valendo, e o que existe não muda de comportamento.
2. O laço guarda a continuação da volta e a devolve na seguinte; o ajuste da resposta fora do contrato vai sem ela. A continuação é opaca, vive só em memória e nunca chega à tabela, à fila, ao log nem ao span.
3. `cacheReadTokens` e `cacheWriteTokens` no consumo, somados e registrados na linha da sugestão e nas medidas, no padrão do que já existe para entrada e saída. `inputTokens` é o total, com o cache dentro.
4. O `java-test-fixtures` no `build.gradle` do pacote, se faltar. Nenhuma dependência nova: a biblioteca dos fornecedores entra em outro passo.
5. O README do pacote.

Java não se roda: escreva, diga que não rodou e liste o que rodar.

Retorno: `../retornos/porta-277-backend.md`, com as decisões, com opções, e o que não foi provado.
