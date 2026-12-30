# Pedido ao qa: testes do `process` (pacote 2: #353, #325; passo A1)

Leia antes `regras-comuns.md`, `../desenho-pacote-2.md` inteiro (vale o desenho; as questões da seção 10 ficam na opção recomendada, exceto quando a lista abaixo disser outra coisa) e, como exemplo, o que o pacote do acesso já entregou nesta mesma worktree: `packages/idempotency`, `apps/backend/access` (recibo na mesma transação, repetição, medida e linha) e `tools/ai/check-idempotency.mjs`.

## Fechado por quem orquestra

- Os conjuntos de exemplo vencem em 90 dias. A repetição que não achou recibo e perdeu a corrida não reserva nada.
- A chave vem primeiro (é a base), depois as revisões, depois os conjuntos de exemplo: separe os testes em arquivos por parte, para o backend entregar uma por vez.
- O recibo entra na mesma transação do efeito. Rota cujo efeito passa pelo S3 (rascunho): a repetição devolve a mesma resposta sem gravar outro objeto.

## O que provar

1. **Chave** em cada rota que grava: sem chave `400`; repetida com o mesmo corpo devolve a primeira resposta, com o mesmo `ETag`, sem segundo efeito nem segundo evento; corpo ou caminho diferente `409 idempotency_key_reused`; chave de outra pessoa não é a mesma; recibo vencido conta como ausente; duas tentativas simultâneas têm um efeito só; comando recusado não deixa recibo.
2. **Revisões**: paginação, leitura de uma, volta que cria revisão nova com `restoredFrom`, `412` na volta concorrente, revisão com referência que não existe mais é aceita, comparação com `r<número>`.
3. **Conjuntos de exemplo**: cada limite e cada erro da seção 2.1, o conjunto de outro processo ou espaço (`404`), o vencimento, o que nunca aparece na lista (os valores), no log e na medida.
4. **Espaço excluído**: nenhuma gravação nova nasce sem a conferência de espaço aberto.
5. **Contrato**: cada rota nova conferida contra o OpenAPI.

Seus arquivos: `src/test` e `src/testFixtures` de `apps/backend/process` e `apps/backend/process/core`. Retorno: `../retornos/simulacao-qa-1.md`: as assinaturas que o código precisa ganhar, teste a teste a falha esperada e a sabotagem que o derruba, separado pelas três partes.
