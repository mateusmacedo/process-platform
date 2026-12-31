# Pedido P6: testes dos adaptadores da OpenAI e da Anthropic (#277, qa)

Leia inteiros: `regras-comuns.md` (desta pasta), `../desenho-adaptadores.md` (seções 1.2, 2, 3, 5 e 6), `../retornos/adaptadores-p5-backend.md`, a suíte de `packages/inference/src/testFixtures` e o código de `packages/inference-langchain4j/src/main`.

## Entregar (vermelho primeiro)

- `packages/inference-langchain4j/src/test/**`: o `FakeProvider` (servidor HTTP do próprio JDK, em porta livre do `localhost`, que o teste abre e fecha), as duas classes que herdam a suíte de contrato e os casos H1 a H14 da seção 3.
- `TokenPrices` e `ProviderSettings` já estão prontos: teste por valores escritos à mão, inclusive H11 (1790), o arredondamento para cima e a tarifa acima do limite de contexto.
- O `FakeProvider` grava o caminho, os cabeçalhos e o corpo que recebeu, e reproduz o formato de eventos documentado por cada fornecedor. O retorno cita a página da documentação oficial de cada formato; o que não achou, diz "não conferido".
- Casos que não podem faltar: a recusa lida dos eventos crus; `reasoning.encrypted_content` pedido e devolvido na volta seguinte; nenhum redirecionamento seguido; cancelamento antes da resposta fecha a conexão; a chave não aparece em log, exceção nem `toString`; 401 chama `invalidate`; 429 e 5xx são falha transitória; corpo cortado no meio.
- Para cada teste: a sabotagem de uma linha que o derruba, em tabela.

## Regras

- Nenhuma chave com cara de real; nenhuma chamada a fornecedor de verdade.
- Um comportamento por teste, nome em inglês, sem `sleep`: espera por sinal, com prazo.
- Só `packages/inference-langchain4j/src/test/**`. Defeito de produção vai no retorno.
- Nada de Gradle, `nx`, `javac`, JUnit, commit, `git add` ou subagente.
- Retorno em `../retornos/adaptadores-p6-qa.md`, gravado antes de encerrar.
