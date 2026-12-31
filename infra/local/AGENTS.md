# infra-local (infra/local): instruções para agentes

O Floci, ambiente AWS local do repositório: `docker-compose.yml`, o bootstrap em `init/` e os `scripts/`. A regra de que o Floci é o único emulador AWS, e o caminho canônico do SSM, estão no [`AGENTS.md`](../../AGENTS.md) da raiz. Comandos, recursos criados, parâmetros publicados, rede e limitações: [`README.md`](./README.md).

- Antes de mexer aqui, leia [`docs/onboarding/local-aws-floci.md`](../../docs/onboarding/local-aws-floci.md) e o [ADR 0002](../../docs/adr/0002-floci-ambiente-aws-local.md).
- Tarefas pelo Nx, sem cache: `pnpm nx run infra-local:up`, `status`, `logs`, `down`, `reset`, `validate` e `probe` (sonda do que o Floci executa; rode a cada atualização da imagem).
- O `up` altera um arquivo interno do Floci antes de ligá-lo (`scripts/prune-task-interfaces.mjs`, testado pelo alvo `test`): as condições, as cópias e o que reconferir ao atualizar a imagem estão no [`README.md`](./README.md#subir-e-parar).
- O compose publica a 3000 do host para o listener HTTPS do painel (`FLOCI_PANEL_HTTPS_PORT`, [ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)) e libera a raiz do repositório às tarefas do ECS (`FLOCI_ECS_HOST_VOLUME_ROOTS`, que o `up` e o `reset` preenchem pelo `git rev-parse --git-common-dir`, o que cobre as worktrees em `.claude/worktrees`). Com o compose subido à mão, nenhuma pasta do host é montável.
- Seed novo entra como `init/floci/NN-nome.sh`, reaproveitando as funções de `init/floci/_common.sh` (`ssm_publish`, `ssm_resource`, `try`). O bootstrap publica nome, ARN e URL de cada recurso em `/process-platform/local/us-east-1/shared/<recurso>/<atributo>`.
- O `sample-stock/` é outro projeto Nx, o serviço de teste da operação importada: só existe no Floci, fica fora do `nx release` e não ganha regra de produto.
- Recurso ou parâmetro novo no bootstrap entra também nas tabelas "Recursos criados no bootstrap" e "Parâmetros SSM publicados" do README.
- Toda imagem do `docker-compose.yml` é fixada por `@sha256:`, e toda variável do compose existe no `.env.example`: o `validate` falha sem isso.
