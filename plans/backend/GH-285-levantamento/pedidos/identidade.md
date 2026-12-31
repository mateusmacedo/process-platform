# Pedido: identidade

Leia antes `comum.md`, nesta pasta. Retorno em `plans/backend/GH-285-levantamento/retornos/identidade.md`.

Partes: 1 (#286) e o lado do `access` da 7 (#292). Correção da milestone 38: #323 inteira (`access`, `task` e a remoção de comentário do `board`).

Confira em especial:

- `Membership`, `Permission`, diretório, rotas e OpenAPI do `access` depois da #326, da #322 e da #365 (espaço ativo no endereço), da chave de repetição e do `access` no ECS (ADR 0066);
- como a operação assistida guardou a chave dela por espaço (`assisted_operations`): serviço dono, tela, rota e leitura no servidor. A chave `agent_operators` foi planejada no `access`; diga se há contradição com o que nasceu;
- o catálogo de atividades em `packages/contracts` como modelo do catálogo de perfis, e quem o lê em Java e em Go;
- a página do espaço no painel, o diretório e o BFF;
- na #323: a lista exata das rotas sem `If-Match`, o padrão que `board`, `process` e `run` usam, o que o painel e o simulado do e2e mudam, e quem mais chama essas rotas.
