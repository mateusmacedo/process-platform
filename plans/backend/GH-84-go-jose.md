# GH-84. O go-jose do backoffice-bff na 4.1.6

Estado: concluído, PR [#90](https://github.com/mateusmacedo/process-platform/pull/90) mesclado em 21/12/2026 (`47b32df3f`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#84](https://github.com/mateusmacedo/process-platform/issues/84) (milestone `Security and Quality`) | Relatório: [GH-84-relatorio-de-decisoes.md](./GH-84-relatorio-de-decisoes.md)

## Objetivo

Fechar os alertas #1, #2 e #3 do Dependabot, levando o `github.com/go-jose/go-jose/v4` do `backoffice-bff` da 4.1.4 para a 4.1.6.

## Estado atual (com evidência)

- `apps/backend/backoffice-bff/go.mod:11` requer `github.com/go-jose/go-jose/v4 v4.1.4`, ao lado do `github.com/coreos/go-oidc/v3`, que valida o token do Cognito com ele.
- Os avisos: negação de serviço ao ler JWKs com chaves RSA (`<= 4.1.5`, corrigido na 4.1.6), panic no CBC-HMAC e panics na leitura de JSON (`< 4.1.5`).

## Escopo

- `go get github.com/go-jose/go-jose/v4@v4.1.6` e `go mod tidy` no `backoffice-bff`.
- Os testes do `backoffice-bff`.

## Validação

- A esteira local (`pnpm format:check`, `gofmt -l` no serviço, `pnpm nx sync:check` e os afetados `lint`, `typecheck`, `test` e `build`) e a análise local do Sonar sobre o delta.
- Depois do merge: os alertas #1, #2 e #3 fechados pelo Dependabot.

## Como voltar atrás

Reverter o commit devolve a 4.1.4.
