# Retorno devops #281 D1: configuração e observabilidade de "Explicar caminho"

Worktree GH-279. Sem commit.

## Arquivos alterados

- `apps/backend/assistance/serverless.yml`: `boardUrl`, `runUrl` e `taskUrl` (padrão pelo SSM `<svc>/api/base-url`; no local, pelo `<svc>/api/id`), as variáveis `ASSISTANCE_BOARD_URL`, `ASSISTANCE_RUN_URL` e `ASSISTANCE_TASK_URL`, o evento `httpApi` `GET /v1/workspaces/{workspaceId}/assistance/explanations` e o `NOTE` acima de `iam`. Nenhuma permissão IAM nova.
- `infra/terraform/modules/observability-stack/config/grafana-dashboard-assistance.json`: painéis 22 (Explicações de caminho por desfecho) e 23 (Limitações das explicações).
- `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`: `PathExplanations` e `PathExplanationLimitations` na lista `ASSISTANCE` e um assert com as duas consultas.
- `infra/terraform/modules/observability-stack/README.md`: o painel da Operação assistida passa a citar as explicações.
- `apps/backend/assistance/README.md`: quatro linhas no quadro de observabilidade.

## Validação

`terraform fmt -check`, `validate` e `test` do módulo, um por vez, sem rodar `init` (o diretório de dados já existia na worktree), com `TF_DATA_DIR=<worktree>/tmp/terraform/observability-stack`: 31 passaram, 0 falharam. O assert novo não foi visto falhar antes.

## Decisões

1. **Rota no gateway.** Opções: só as variáveis, como o pedido lista; incluir também o evento `httpApi`. Escolhida: incluir. Porquê: o `serverless.yml` lista as rotas uma a uma, e sem o evento o API Gateway não entrega a rota. Fonte: `apps/backend/assistance/serverless.yml` (`functions.handler.events`) e `PathExplanationsResource.java:24`.
2. **Gráfico das limitações.** Opções: `count_over_time`, como os demais; `sum_over_time` do valor. Escolhida: a soma. Porquê: cada linha traz o total por código, que pode ser maior que 1. Fonte: `PathExplanationLog.explained` e `MetricLines.count`.
3. **Alerta.** Opções: criar um; só os gráficos. Escolhida: só os gráficos. Porquê: o desenho (parte 6.4) pede gráficos.

## Não testado

- Implantação no Floci, a resolução dos parâmetros do SSM no `serverless.yml`, a rota pelo gateway e os painéis com dado real.
- `pnpm format:check` (Biome no JSON e no Markdown) e os `node tools/ai/check-*.mjs`.

## Depende de outro papel

- `docs/guides/ordem-de-implantacao.md:43` (fora da minha lista): o `assistance` passa a ler do SSM os endereços do `board`, do `run` e do `task`, além do `process`; os quatro precisam estar implantados antes dele. O guia cita só `platform`, `data` e `access`.
- Ordem em roteiro: a busca por `dependsOn`, `implicitDependencies` e `deploy` em `infra/local` e em `apps/backend/assistance/project.json` não achou nada que implante o `assistance` depois de outra API; a ordem fica só no guia. Só o BFF lê `assistance/api` do SSM (`backoffice-bff/serverless.yml:21` e `:30`), então não há ciclo.
- O `smoke` do `assistance` (`apps/backend/assistance/scripts/`, fora da minha lista) não exercita a rota nova.
