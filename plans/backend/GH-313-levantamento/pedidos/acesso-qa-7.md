# Pedido ao qa: o que o painel faz e nenhum teste prende (#326 e #365, passo 5)

Leia antes `regras-comuns.md`, `../retornos/acesso-frontend.md`, `../retornos/acesso-qa-6.md` e a entrada 68 do relatório da worktree GH-322.

## O que entregar

1. `shared/api/access-api-people.spec.ts`: a chamada na assinatura nova (dois casos).
2. Um teste para cada sabotagem que não derrubou nada: M3 (o sucesso troca a chave, em cada tela que continua aberta depois de gravar), M5 (limite de releitura no 401), M7 (relato da recusa) e M8 (o texto do `503` no cliente do acesso; use no servidor um texto diferente do texto do painel). Desligue cada proteção, veja o teste cair e restaure.
3. Dois cliques rápidos no mesmo botão mandam a mesma chave, ou um pedido só.
4. Vermelhos, para o frontend: o espaço ativo que muda por link, por voltar ou avançar grava o último usado, uma vez por mudança; reabrir o painel no espaço que já é o último não grava; a falha nesses casos vai só no relato, sem aviso na tela.

## Limites, e por quê

- Só specs e `*-test-kit*` de `apps/frontend/backoffice/src` e o e2e.
- Um arquivo do Vitest por vez, pelo `heavy-run`. `tsc`, suíte inteira, `nx` e e2e são de quem orquestra.

Retorno: `../retornos/acesso-qa-7.md`.
