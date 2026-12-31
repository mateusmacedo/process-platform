# T2 (#280, backend): aviso `simulation_verified` no BFF

Leia `../desenho-regras-e-teste.md` inteiro, `regras-comuns.md` e a entrada 126 do relatório `../../GH-275-relatorio-de-decisoes.md`. A worktree é a GH-279.

A seção 3.7 manda. Leia `../retornos/qa-280t1.md`, a rule `services-go` e a skill `skill-go`.

**Arquivos**: `apps/backend/backoffice-bff/cmd/backoffice-bff/client_event_*.go` (menos os de teste), `runtime.go`, `openapi/openapi.yaml` e o `README.md` do BFF.

**Fazer**: o aviso novo e a ação `verify_rule`, com lista fechada de valores, recusa de campo extra e as chaves novas legíveis no log. Deixar verdes os testes Go da T1 (`go test` e `go vet` do serviço pelo `heavy-run`).

**Retorno**: `../retornos/backend-280t2.md`.
