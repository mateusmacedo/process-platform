# Pedido ao qa: painel e BFF com a chave, os erros do acesso e o último espaço (passo 4)

Leia antes `regras-comuns.md`, `desenho-acesso.md` (seções 2.2, 3, 4.4 e 7), `desenho-espaco-ativo.md` (D5 e D7), `../retornos/acesso-backend-4.md` ("O que o cliente recebe") e as entradas 49, 50 e 60 do relatório da worktree GH-322. O código da #365 já está nesta branch.

## O que entregar

Testes novos, vermelhos, que digam o comportamento que falta:

1. **Chave.** As 18 escritas de `access-api.ts` e `access-directory-api.ts` levam `Idempotency-Key`. A chave nasce quando a pessoa confirma a ação; erro seguido de novo clique reusa a mesma; sucesso ou conteúdo mudado troca. O desenho propõe um hook `useIntentKey`; teste a regra nele e, em cada tela de `administracao/{pessoas,espacos}`, que o segundo clique depois de um erro repete a chave. Uma escrita nova sem chave tem de reprovar sozinha: um teste que percorra as rotas do contrato serve.
2. **Erros.** `503 access_unavailable` mostra o texto do desenho em qualquer tela, sem sair da página; `401` volta ao `/entrar`; `403` mostra a mensagem do servidor. Procure os `*-errors.ts` que hoje sobrescrevem a mensagem pelo status.
3. **Último espaço por pessoa.** `GET /auth/session` traz `recentWorkspaceIds`. Sem espaço no endereço nem na aba, o painel abre no primeiro deles que a pessoa ainda alcança. A troca grava com `PUT /me/recent-workspaces/{workspaceId}` e chave; falha ao gravar não impede a troca e avisa na tela. O BFF repassa a rota e a lista (`apps/backend/backoffice-bff`, `go test`).
4. **e2e.** O `access` simulado de `backoffice-e2e/src/support` recusa escrita sem chave com o código do contrato, guarda os últimos espaços e responde `503` quando o teste pede. Um cenário cobre abrir em outro navegador e cair no último espaço.

## Limites, e por quê

- Só specs, `*-test-kit*`, `apps/frontend/backoffice-e2e/src` e os `*_test.go` do BFF.
- O contrato do `access` ainda não tem a rota do último espaço: outro agente a acrescenta depois. Escreva pelo desenho e diga no retorno o que depende dela.
- Um arquivo do Vitest ou o `go test` do BFF, pelo `heavy-run`, pode. `tsc`, suíte inteira, `nx`, Gradle e e2e são de quem orquestra.

Retorno: `../retornos/acesso-qa-6.md`: a falha esperada e a vista por teste, as decisões e o que ficou sem cobrir.
