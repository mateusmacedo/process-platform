# Pedido ao devops: publicar a API e o consumidor (#276, passo 1.6)

Leia antes `regras-comuns.md`, `api-276.md`, a lista "Para o devops" de `../retornos/backend-276-api.md`, a seção de infraestrutura de `../desenho-base-api.md`, `apps/backend/AGENTS.md`, `infra/terraform/AGENTS.md` e os vizinhos `integration` e `access`.

1. `build.gradle` de `assistance`, `assistance/core`, `assistance/consumer` e `packages/assistance-persistence`, sem versão fora do BOM. Lock e checksum não se geram à mão: diga no retorno o comando, que eu rodo. **Comece por aqui e me avise por mensagem quando compilar for possível.**
2. `serverless.yml` do `assistance`: as oito rotas, as funções da API, `suggestions` e `inbox`, gatilhos, variáveis, roles separadas (a da API e a de cada função) com o mínimo da lista, inclusive `ConditionCheckItem`. O stream gerado sai.
3. Cliente de máquina com `permissions.read` e o id dele em `ACCESS_MACHINE_CLIENT_IDS`, pelo caminho que o `integration` usa.
4. `ASSISTANCE` em `SERVICES` do `check-idempotency.mjs` e em `check-workspace-deletion`, o que mais as checagens de `tools/ai` exigirem, o `smoke-local.sh` e o `project.json`.
5. Alerta e painel locais da seção 6 do desenho e o runbook das duas DLQs, no modelo de `docs/runbooks/TEMPLATE.md`.

Seus arquivos: `build.gradle`, `gradle.lockfile`, `serverless.yml`, `project.json`, `scripts/` do `assistance`, `infra/`, `tools/ai/check-*.mjs` com os testes, `docs/runbooks`. `src/` é de outro agente. Não rode `nx`, `gradlew`, `serverless` nem container; `terraform fmt`, `validate` e `test` e os `node tools/ai/*` pode. Retorno: `../retornos/devops-276-api.md`.
