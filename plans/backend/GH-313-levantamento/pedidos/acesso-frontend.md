# Pedido ao frontend: a chave, os erros do acesso e o último espaço no painel (passo 4)

Leia antes `regras-comuns.md`, `acesso-qa-6.md`, `../retornos/acesso-qa-6.md` (testes vermelhos e o motivo de cada um), `desenho-acesso.md` (seções 2.2, 3, 4.4) e `desenho-espaco-ativo.md` (D4 a D7). Leia a rule `nextjs-16` antes de mexer em rota, proxy ou provider.

## O que entregar

- Os testes do qa verdes, sem que nenhum dos que já passavam falhe.
- A regra da chave num lugar só (o hook), usada por todas as telas de `administracao/{pessoas,espacos}`. Dois cliques rápidos não geram duas chaves.
- O texto do `503 access_unavailable` num lugar só; o que hoje o sobrescreve pelo status deixa de fazê-lo.
- O último espaço da pessoa: a ordem é endereço, aba e conta. A gravação não atrasa a troca, e a falha dela avisa e fica visível a quem opera, pelo relato do navegador que já existe.
- `backoffice/README.md`, `docs/guides/backoffice-nova-pagina.md` e o `AGENTS.md` do painel dizem o que o código passa a fazer.

- A chave só troca com sucesso ou conteúdo novo: a recusa não fica guardada no servidor, e a nova tentativa com a mesma chave é avaliada de novo (entrada 66).
- `package.json` do painel: o `openapi.yaml` do `access` entra nos `inputs` do teste, como o qa pediu.

## Limites, e por quê

- Só `apps/frontend/backoffice`, menos specs e `*-test-kit*`, e os documentos acima. Teste que parece errado vai para o retorno.
- `src/shared/api/client-events.ts` muda no PR #367: use, não edite.
- Um arquivo do Vitest por vez, pelo `heavy-run`, pode. `tsc`, suíte inteira, `nx` e e2e são de quem orquestra.

Retorno: `../retornos/acesso-frontend.md`: arquivos, decisões, a sabotagem que prova cada proteção e o que não foi rodado.
