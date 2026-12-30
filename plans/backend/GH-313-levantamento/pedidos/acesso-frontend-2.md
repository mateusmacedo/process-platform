# Pedido ao frontend: o último espaço em toda mudança, e o cliente do acesso dividido (#326 e #365, passo 6)

Leia antes `regras-comuns.md`, `../retornos/acesso-qa-7.md`, `../retornos/acesso-frontend.md` e a entrada 68 do relatório da worktree GH-322.

1. **Os quatro vermelhos** de `layout/active-workspace-recent.spec.tsx` verdes, sem derrubar os três que já passam. Uma gravação por mudança do espaço ativo, venha ela do diálogo, de um link, do voltar ou do avançar; nenhuma quando ele já é o último da conta. O aviso na tela sai só na escolha pelo diálogo; nos outros casos, a falha vai no relato.
2. **Refatoração, com os testes verdes antes e depois**: `shared/api/access-api.ts` (418 linhas) dividido por recurso (pessoas, espaços, papéis, membros), sem mudar assinatura nem comportamento.
3. `backoffice/README.md` e o guia dizem quando o último espaço é gravado, se hoje dizem outra coisa.

Limites: só `apps/frontend/backoffice`, menos specs e `*-test-kit*`, e os documentos acima. Um arquivo do Vitest por vez, pelo `heavy-run`. `tsc`, suíte inteira, `nx` e e2e são de quem orquestra. Retorno: `../retornos/acesso-frontend-2.md`.
