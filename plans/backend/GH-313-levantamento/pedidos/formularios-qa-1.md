# Pedido ao qa: testes da opção citada na expressão (pacote 3, passo A)

Leia `formularios-regras.md`, `regras-comuns.md` e as seções 1 e 2 (3.1) do desenho. O backend entrega a assinatura combinada ao mesmo tempo, em outros arquivos: escreva contra ela.

## Escrever

1. `process-cel`: cada operador, com a constante dos dois lados quando cabe; aspas, escape e acento no literal; `in` com lista; o uso dentro de `all`, `exists`, `filter` e `map` sobre um grupo; comparação entre dois campos e com valor calculado, que não entram.
2. `process-core`: opção renomeada e opção removida reprovam a validação e a publicação, com o código, o nó, o item, o rótulo do campo e o valor. **Um caso por lugar da lista "Onde vale" do desenho**, parametrizado quando o cenário for o mesmo. Diferença só de maiúscula reprova; opção existente passa; campo que não é de escolha não é conferido; processo já publicado continua abrindo.
3. `process`: o erro na API de publicação, com os campos do contrato, e a linha e a medida da recusa, sem o texto da expressão nem o valor.

Diga, por teste, a falha esperada hoje. O que você achar já coberto não se repete: cite o teste.

Seus arquivos: `src/test` de `packages/process-cel`, `packages/process-graph`, `apps/backend/process/core` e `apps/backend/process`. Retorno: `../retornos/formularios-qa-1.md`.
