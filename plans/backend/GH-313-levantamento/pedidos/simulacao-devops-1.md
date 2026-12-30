# Pedido ao devops: pacote 2

Leia antes `regras-comuns.md`, os retornos `simulacao-backend-*.md` e `simulacao-qa-*.md`, as entradas 78 a 83 do relatório e o guia de observabilidade de recurso novo.

1. **IAM e TTL**: confira no `serverless.yml` do `run` e do `task` (e no do `process`) se a role cobre o que os adaptadores novos chamam (transação com o recibo, `DeleteItem`, `s3:DeleteObject` do conjunto de exemplo) e, no Terraform, se as tabelas têm o TTL em `expiresAt`. Corrija o que faltar, com o mínimo de permissão.
2. **Roteiros de fumaça**: todo comando que passou a exigir `Idempotency-Key` (rotas do `process`, planos, mapas e cancelamento do `run`, conferência de campo do `task`) manda a chave em todos os `*.sh` que os chamam, inclusive `infra/local/scripts` e os dos outros serviços. O `smoke-migration.sh` já foi. No `smoke-local.sh` do `process`, acrescente a volta a uma revisão do rascunho e o conjunto de exemplo (criar, listar, abrir, apagar).
3. **Observabilidade**: o painel "Navegador" (ou o que já tem as medidas do navegador) ganha `web_vital`, `screen_ready` e `action_abandoned`, com os nomes e dimensões do `realtime_metrics.go`/`metrics.go` do BFF; `ReplayedRequests` do `run`, `task` e `process` onde o `access` já aparece; e `ClientMeasuresUnrecorded`. Alerta só no que uma pessoa sente, no padrão dos que existem, com o teste do módulo.
4. **Documentação sua**: o guia da observabilidade local, nas linhas do que acrescentar.

Seus arquivos: `serverless.yml` dos serviços, `infra/**`, `**/scripts/*.sh`, `tools/**` se preciso e o guia citado. Você roda `terraform fmt`, `validate` e `test`, `bash -n` e os `node tools/ai/*`; nada de Gradle, `nx` nem container. Retorno: `../retornos/simulacao-devops-1.md`.
