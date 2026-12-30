# Pedido ao revisor independente: a base da operação assistida (#276)

Você não participou da construção. Procure defeito, e não confirme acerto. Só leitura: o único arquivo que você escreve é o retorno.

Escopo: `git diff 22e63f8634c0e0b949e815d9a5855467595cf748` nesta worktree (inclui o que ainda não tem commit), menos `apps/frontend` e `plans`. O que se quis fazer: a issue #276 (`gh issue view 276 -R mateusmacedo/process-platform`), o ADR 0065, `plans/backend/GH-275-partes/01-base.md`, `desenho-base-api.md` e as entradas 78 em diante do `plans/backend/GH-275-relatorio-de-decisoes.md`.

Olhe em especial:

1. **Gasto**: a reserva e a liquidação com pedidos simultâneos, queda entre uma e outra, virada do mês no meio, repetição da mensagem, custo desconhecido, estouro do teto.
2. **Isolamento**: espaço de outro cliente, sugestão alheia, permissão retirada no meio do laço, espaço excluído, ferramenta que lê além do retrato permitido.
3. **Instrução embutida**: o que o texto da pessoa, o processo e a resposta do modelo conseguem fazer: chamar ferramenta fora da lista, gravar algo, vazar dado para log, medida, trace ou outra pessoa.
4. **O laço**: todo caminho termina, dentro do prazo, com desfecho gravado; cancelar e parar em cada ponto; posse perdida; mensagem duplicada; visibilidade; partes fora de ordem ou repetidas; os limites (3 pedidos, 8 leituras, 60 partes, 70 voltas).
5. **Contrato**: o OpenAPI diz o que o código faz; as recusas têm código estável e mensagem em PT-BR; o BFF não decide nada.
6. **Infraestrutura**: permissões no mínimo, TTL, filas, alertas e consultas que casam com a linha que o código escreve.
7. **Testes que não provam**: ao menos 25 sabotagens de uma linha, prontas para eu rodar (projeto do Gradle, arquivo, texto antes, texto depois, teste esperado; o texto antes ocorre uma vez no arquivo), uma por proteção central. Diga as que você acha que nenhum teste derruba.
8. **Critérios da #276**, um a um: provado por qual teste, ou o que falta.

Cada achado: gravidade (grave, média, baixa), arquivo e linha, cenário concreto e correção sugerida. Separe o que você provou lendo do que é suspeita. Retorno: `../retornos/revisor-276.md`.
