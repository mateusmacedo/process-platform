# Pedido ao agente `retirada-painel`: o painel sem a página do provedor

## Objetivo

O login por senha já está na `main`. Retirar do painel e dos testes de ponta a ponta o caminho pela página do provedor de identidade. Issue #266 (`gh issue view 266 -R mateusmacedo/process-platform`). O desenho está em `plans/backend/GH-262-login-e-acesso-ao-painel.md` ("Retirada do login antigo") e as decisões 43 a 47 em `plans/backend/GH-262-relatorio-de-decisoes.md`.

## Onde

Worktree `.claude/worktrees/GH-266`, branch `refactor/GH-266-retire-provider-sign-in`. Caminhos absolutos. Sem commit, push nem `git stash`.

**Arquivos seus, e só estes**: `apps/frontend/backoffice/**` e `apps/frontend/backoffice-e2e/**`. Ao mesmo tempo, outro agente trabalha em `apps/backend/backoffice-bff/**`, e quem orquestra em `infra`, `docs`, `plans` e `.agents`. Outra sessão, em outra branch, muda em `sign-in-card.tsx` só a leitura do nome do painel: não mexa nessa leitura. O que você precisar fora da sua lista vai no retorno.

## O contrato muda assim (o agente do BFF altera o `openapi.yaml`; não o edite)

- `GET /auth/sign-in` responde só `{ "passwordRule": {...} }`: o campo `mode` sai.
- `POST /auth/logout` responde `204`, sem corpo. O painel vai para `/entrar`.
- `GET /auth/login` e `GET /auth/callback` deixam de existir, e nada mais volta para `/entrar?erro=...`.

## Leia antes

`AGENTS.md` da raiz, de `apps/frontend`, do `backoffice` e do `backoffice-e2e`; rules `login-required`, `testing-conventions`, `typescript`, `error-handling` e `nextjs-16`; skills `skill-react-best-practices` e `skill-react-component-structure`.

## O que fazer

1. Retirar: `provider-password-note.tsx`, o link para o provedor em `sign-in-card.tsx`, `SignInMode` e `mode`, `SIGN_IN_ROUTE` e `signInRouteUrl`, os textos de `?erro=`, `logoutUrl` em `session-api.ts` e em `use-bff-session.ts`, e o que ficar sem uso. Busque também em textos, mocks e no `proxy.ts`.
2. Sair: depois da resposta, boa ou não, a pessoa vai para `/entrar` com carga completa da página, como hoje. Se o BFF não respondeu, a pessoa continua sabendo o que aconteceu do mesmo jeito que hoje: confira o comportamento atual antes de mudar e não o piore.
3. A tela de entrar ainda lê `GET /auth/sign-in` para quê? Se, sem o `mode`, `/entrar` não usa mais nada da resposta, ela deixa de fazer a leitura e o formulário aparece direto, sem espera. As telas que pedem senha nova continuam lendo a regra.
4. E2E: retirar o caso do modo `provider` e ajustar o BFF simulado ao contrato novo. Entrar, recuperar, primeiro acesso e sair continuam cobertos; se sair não tiver teste, escreva um.
5. `README.md` e `AGENTS.md` do painel e do e2e no estado final, sem citar o caminho retirado.

## Regras

- Comentário só acima da declaração, nunca no corpo, e só o porquê. Nenhum comentário cita plano ou issue.
- Sem biblioteca nova. Use o que já existe em `shared/api/api-test-kit.ts` e `sign-in-test-kit.ts`.
- Conta, senha e código só no corpo do pedido, nunca em endereço, armazenamento, console ou relato de erro.
- Achados que o Sonar já reprovou aqui: `role="status"` em vez de `<output>`, tipo obsoleto do React, objeto literal como valor padrão de parâmetro, senha escrita em arquivo que não é `*.spec.*`.
- Teste do que saiu, sai junto; teste do que fica não muda para passar.
- Exclusão de arquivo com `trash`.

## Validação

Pode rodar, sem a trava: `pnpm exec biome check --write <arquivos>` e, em `apps/frontend/backoffice`, `~/.claude/bin/heavy-run 'pnpm exec vitest run src/app/entrar src/shared/api src/shared/hooks src/core/session src/app/bff-session-provider.spec.tsx --maxWorkers=2'`. Mais nada pesado: o `typecheck` e o e2e ficam para quem orquestra e para a esteira. Espere cada tarefa dentro do seu turno, com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/GH-262-levantamento/retornos/retirada-painel.md`: o que mudou por arquivo, cada decisão (opções, escolhida, porquê), o que não foi testado e o que precisa mudar fora da sua lista. Na mensagem final, só um resumo de até 30 linhas.
