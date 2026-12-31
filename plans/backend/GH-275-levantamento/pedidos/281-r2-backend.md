# R2 (#281, backend): aviso `recheck_blocked` no BFF

Leia `281-r1-qa.md`, `regras-comuns.md`, `../retornos/qa-281r1.md`, `../retornos/backend-280t2.md`, a rule `services-go` e a skill `skill-go`. A worktree é a GH-279.

**Arquivos**: `apps/backend/backoffice-bff/cmd/backoffice-bff/client_event_*.go` (menos os de teste), `runtime.go`, `openapi/openapi.yaml` e o `README.md` do BFF; e os gráficos e o teste do módulo `infra/terraform/modules/observability-stack` para `ClientRecheckBlocked`, `FillContextSources` e `FillContextOmittedData`.

**Fazer**: deixar verdes os testes Go da R1, no molde de `simulation_verified`, e pôr as três medidas nos painéis (as do cliente em "Tempo real e BFF", as outras duas em "Operação assistida"), com a falha do `terraform test` vista antes.

**Retorno**: `../retornos/backend-281r2.md`.
