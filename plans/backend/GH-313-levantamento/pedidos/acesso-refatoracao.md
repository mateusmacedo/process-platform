# Pedido: tirar o caminho sem chave do `access` (#326, passo 8)

Leia antes `regras-comuns.md`, `../retornos/acesso-backend-2.md` (decisões e a lista dos testes que ainda usam o caminho antigo) e `../retornos/acesso-revisor.md`. Os testes do `access` estão verdes; este passo muda a forma, e não o comportamento.

1. Leve cada teste que chama o `execute` sem chave para o caminho com chave, com a mesma afirmação. Onde o caminho com chave se comporta de outro jeito de propósito (adoção da conta, "pendente até o primeiro acesso"), o teste passa a afirmar o comportamento novo, e o retorno diz qual mudou e por quê, com a decisão que o sustenta.
2. Tire de `src/main` o `execute` sem chave dos 18 casos de uso, os métodos de porta e de adaptador que só ele usava, e os testes que só cobriam esses métodos. Antes de tirar cada um, confira que nenhum outro ponto o usa (REST, assinatura de evento, CDI, `src/testFixtures`).
3. O que sobrar com nome que só fazia sentido com os dois caminhos ganha o nome simples.
4. A adoção da conta não pode ficar sem cobertura, nem a repetição, nem o recibo sem efeito.

Não mude rota, contrato, item da tabela nem mensagem de erro.

Seus arquivos: `apps/backend/access/{core,src}` inteiros, `src/main` e `src/test`. Retorno: `../retornos/acesso-refatoracao.md`: o que saiu, cada teste que mudou de afirmação e as sabotagens de `../retornos/acesso-sabotagens.json` cujo trecho `de` deixou de existir (corrija o JSON).
