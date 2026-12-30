# Pedido ao qa: testes das telas dos formulários (passo E da #352)

Valem as `regras-comuns.md` e as `formularios-regras.md` desta pasta. Worktree `GH-352`. O escopo são as listas "Casos a provar (qa)" e "Specs antigos que falham pela regra nova" de `../retornos/formularios-telas.md`.

## Arquivos exclusivos

`apps/frontend/backoffice/src/**/*.spec.ts(x)` e `apps/frontend/backoffice-e2e/src/**`. Código de produção não é seu: o defeito que achar vai no retorno, com o arquivo e a linha.

## O que entregar

1. Os casos unitários da lista. O caso 50 x 20 conta os desenhos das outras linhas, sem medir tempo.
2. Os specs antigos ajustados só onde a regra mudou de fato, com o motivo de cada um.
3. O e2e da lista e o que o serviço simulado precisa ganhar, conferido contra o OpenAPI do dono, com teste de acessibilidade como nos vizinhos.
4. O nome acessível de cada célula (campo, linha e grupo), por papel e nome.

Pode rodar um arquivo do Vitest por vez, pelo `heavy-run`. Não rode suíte, `tsc`, `nx` nem o e2e: diga o que não rodou.

Retorno: `../retornos/formularios-telas-qa.md`, com a sabotagem de uma linha de cada teste novo, as decisões e o que não foi provado.
