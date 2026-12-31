# R0c (#279, frontend): contrato e assinaturas do painel

Leia `../desenho-regras-e-teste.md` inteiro, `regras-comuns.md`, `../retornos/backend-279a.md` e `../retornos/qa-279d.md`, o `AGENTS.md` do backoffice e a rule `nextjs-16`. A worktree é a GH-279.

**Arquivos**: `apps/frontend/backoffice/src/shared/api/assistance-contract.ts` (e os leitores ao lado dele, se o tipo exigir), `processos/assisted-rule/model/**` (novo), `processos/description/model/**` e `processos/model/condition-builder.ts`. Nada de teste nem de `.tsx`.

**Fazer**: só tipos e assinaturas do que os passos R4 e R5 precisam: `editDeadline`, `setDeadline`, `unguaranteedData`, `advanced_expression`, `out_of_dialect`; a troca só do operador no texto original; a materialização da condição com a chave fixada no bloco de origem (D11), a da regra de campo e a do prazo; e o modelo de tela da seção 2.7 (o que mostrar antes e depois, valor interpretado, aviso do dado não garantido, expressão avançada). Função sem comportamento lança `Error('GH-279')` e não é chamada pelo código de hoje.

**Retorno**: `../retornos/frontend-279c.md`, com cada assinatura (arquivo:linha) e a semântica para o teste, e cada decisão com opções.
