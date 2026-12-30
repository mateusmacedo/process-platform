# Pedido ao revisor independente: pacote 2 (backend, BFF e infraestrutura)

Você não participou da construção. Procure defeito, e não confirme acerto. Só leitura do código do repositório: nenhum arquivo de código muda.

Escopo: `git diff 087c62f49..HEAD` nesta branch, menos `apps/frontend`. O que se quis fazer está nas entradas 46 em diante do `plans/backend/GH-313-relatorio-de-decisoes.md` que citam a #353, a #325 e a #355, e no ADR 0032 e no 0039.

Olhe em especial:

1. **Chave de repetição** no `process`, `run` e `task`: duas chamadas iguais ao mesmo tempo; queda entre a gravação e o recibo; recibo vencido; mesma chave com outro conteúdo, outra pessoa, outro espaço ou outra rota; resposta gravada que uma versão nova não sabe ler; permissão retirada entre a primeira e a repetição.
2. **Conferência de campo** (`ConcealedRequest`): o valor digitado não fica recuperável no recibo, no log, na medida nem no trace; a reserva presa depois de uma queda.
3. **Volta a uma revisão do rascunho e conjuntos de exemplo**: `If-Match`, limite de 20 com pedidos simultâneos, validade de 90 dias, espaço de outro cliente, tamanho máximo, conteúdo malformado.
4. **Medidas do navegador no BFF**: entrada sem limite, valor fora do intervalo, texto livre chegando ao log, volume por pessoa.
5. **Infraestrutura**: permissões novas no mínimo, TTL, alertas que tocam à toa ou nunca tocam, consulta que não acha a linha que o código escreve.
6. **Testes que não provam**: para cada proteção central, diga a sabotagem de uma linha que deveria derrubar um teste e, pela leitura, se algum derruba. Liste ao menos 15, prontas para eu rodar (arquivo, texto antes, texto depois, teste esperado).

Cada achado: gravidade (grave, média, baixa), arquivo e linha, cenário concreto e a correção sugerida. Separe o que você provou lendo do que é suspeita. Retorno: `../retornos/simulacao-revisor.md`.
