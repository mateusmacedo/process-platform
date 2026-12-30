# Retorno do devops: pacote 1, passos 1.4 e 1.5

Worktree `GH-322`, sem commit. Nada foi aplicado, implantado nem subido no Floci.

## O que foi feito

### 1.4: destinos, permissões e variáveis

- `envs/local/data/main.tf`: `workspace.deleted.v1` vai para `run`, `board` e `integration`. A permissão de envio às duas filas sai sozinha de `local.inbox_rule_arns`.
- `envs/local/platform/identity.tf`: escopo `workspaces.status`; clients de máquina `board` e `integration`, com segredo no Secrets Manager; o `run` ganha o escopo a mais.
- `envs/local/platform/main.tf`: SSM `{board,integration}/cognito-client/{id,secret-arn}`.
- `envs/local/access/main.tf`: `ACCESS_MACHINE_CLIENT_IDS` com os três ids (separados por vírgula) e os dois parâmetros novos no contrato exigido.
- `board/consumer/serverless.yml`: `BOARD_ACCESS_URL`, `BOARD_OAUTH_BASE_URL`, `BOARD_MACHINE_CLIENT_ID`, `BOARD_MACHINE_SECRET_ARN` e `GetSecretValue` no ARN do segredo do `board`.
- `integration/serverless.yml`: `INTEGRATION_OAUTH_BASE_URL`, `INTEGRATION_MACHINE_CLIENT_ID`, `INTEGRATION_MACHINE_SECRET_ARN` e `GetSecretValue` (o `INTEGRATION_ACCESS_URL` já existia).
- `integration/consumer/serverless.yml`: as quatro envs `INTEGRATION_*` de máquina, `INTEGRATION_COGNITO_USER_POOL_ID`, `GetSecretValue` e `cognito-idp:DeleteUserPoolClient` no pool de L1.
- `access/README.md`: a rota `GET /workspaces/{id}/status`, a linha da env e o smoke. O parágrafo do tenant de máquina (`:165`/`:166`, apontado pelo backend) segue válido e não mudou.
- `access/scripts/smoke-workspace-deletion.sh`: já existia (cobria só o `run`) e foi estendido. **Não rodou**; só `bash -n`.
- `envs/local/services`: não mudou. `board` e `integration` são Lambdas, e o `run-worker` já recebe `ACCESS_BASE_URL` (`envs/local/services/services.auto.tfvars:60`).

### 1.5: checagem

- `tools/ai/check-workspace-deletion.mjs` e `.spec.mjs`; `package.json` (`lint`), passo no job do `ci.yml` ao lado do `check-floci-only`, e o arquivo na cobertura do `vitest.config.mts`.

## O que a checagem acusa hoje

```text
apps/backend/board: tem efeito próprio (fila de entrada ...) e não consome a exclusão do workspace: falta o tipo "workspace.deleted.v1" no código de produção
apps/backend/integration: idem
```

Some quando o backend escrever o literal no código de produção (o desenho o põe no passo 1.2; o pedido do devops cita o 1.3). Ele precisa estar em `apps/backend/<svc>/**/src/main`: em `packages/` a checagem continua vermelha. Até lá, `pnpm lint`, o passo novo do CI e o caso "não acha problema no repositório" do spec ficam vermelhos. O PR precisa levar esse código junto.

## Ordem da implantação

Ambiente novo: a ordem normal (`local:provision`, `docker:run access`, `deploy` dos serviços) serve; a mensagem espera na fila.

Ambiente de pé: **não** usar `local:provision`, porque ele aplica o `data` antes dos deploys, e o `integration` antigo confirma o evento sem tratar (o evento se perde); o `board` antigo o leva à DLQ.

1. `pnpm nx run infra-local-platform:apply` (escopo, clients, segredos, SSM).
2. `pnpm nx docker:run access` (imagem e env juntas; sem isso a imagem nova lê a env nova vazia e recusa todo token de máquina, e a imagem antiga lê a env antiga, que o Terraform novo já não põe, e o `run` fica sem client aceito).
3. `pnpm nx docker:run run-worker`, depois `pnpm nx deploy board-consumer`, `pnpm nx deploy integration` e `pnpm nx deploy integration-consumer`. O passo 2 vem antes por causa da rota de situação.
4. `pnpm nx run infra-local-data:apply` (o destino, por último).

Volta, na ordem inversa: primeiro `data` sem `board` e `integration` no destino; depois os consumidores antigos; depois o `access` (imagem e env antigas juntas); por último o `platform`. Voltar o `platform` apaga os segredos sem período de recuperação, e só é seguro sem nenhum consumidor novo no ar. A marca gravada e o que foi desligado **não voltam** com o código: a credencial apagada não é recriada.

## Decisões

| Questão                                                                       | Opções                                                                    | Escolhida e porquê                                                                                                    | Fonte                             |
| ----------------------------------------------------------------------------- | ------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- | --------------------------------- |
| Envs do `integration-consumer` que a aplicação ainda não lê (pool do Cognito) | pôr já; esperar o 1.2                                                     | já, com o IAM de apagar client: o desenho lista as duas, e evita outra rodada no Terraform                            | desenho, seção 6                  |
| Endereço do provedor na API do `integration`                                  | reusar `INTEGRATION_COGNITO_OAUTH_BASE_URL`; `oauthUrl` próprio           | próprio: o primeiro é o endereço mostrado ao remetente e no local é `localhost`                                       | desenho, seção 6                  |
| Teste do módulo                                                               | criar mudança de módulo para testar; rodar os testes existentes           | rodar os existentes: nenhum módulo mudou, e os envs não têm `tests/`                                                  | `infra/terraform/modules/*/tests` |
| Reconhecer evento de função sem parser de YAML                                | dependência de YAML; expressão sobre item de lista `- schedule:`/`- sqs:` | expressão: a checagem é só Node; o `- sqs:SendMessage` do IAM e o `type: sqs` do `onFailure` não casam (caso no spec) | desenho, seção 3                  |
| Smoke                                                                         | arquivo novo; estender o que existe                                       | estender: é o mesmo caminho real, com o mesmo alvo do Nx                                                              | `access/project.json`             |
| Token de máquina no smoke                                                     | pular a rota de situação; usar o client do `board`                        | usar o do `board`, lendo o segredo local no Secrets Manager, para provar 204 e depois 404 `not_found`                 | desenho, seção 6                  |
| Prova no smoke                                                                | linhas de log; estado durável                                             | estado durável (marca, itens desligados, client apagado, DLQs, 403): as linhas de log do 1.2 ainda não existem        | retorno do backend                |
| Webhook do smoke                                                              | assinar `card.moved.v1`; assinar `task.decided.v1`                        | `task.decided.v1`, para nada sair para `example.com`                                                                  | roteiro                           |

## Conferência

- `terraform fmt -check -recursive`: ok. `validate` em `platform`, `data` e `access`: ok.
- `terraform test`: `cognito` 14, `event-bus` 9, `sqs-queue` 9, `ssm-contract` 2, todos passando.
- Spec (`heavy-run`, Vitest): 11 passam; o caso do repositório real reprova, como descrito acima. Cobertura do arquivo, sem esse caso: linhas 98,85%, ramos 93,87%.
- `biome check tools/ai package.json access/README.md`: ok. `check-floci-only` e `check-instructions`: ok. `lint-actions.sh`: ok. YAML dos três `serverless.yml`: lido pelo `yq`.
- `check-legacy-name`: ok na árvore atual (uma rodada anterior acusou caminhos absolutos em `pedidos/`, que já não aparecem).

## Não testado

- `serverless package`/`print`, `terraform plan`/`apply`, deploy e o smoke. No `plan` do `platform`, o client do `run` deve mudar no lugar: se for recriado, o id muda no SSM e o `access` precisa ser reaplicado.
- A leitura da lista `ACCESS_MACHINE_CLIENT_IDS` separada por vírgula (o backend já marcou como não conferida).
- Que o Floci emite token para os clients novos e aceita `DeleteUserPoolClient` pela role.
- No smoke: a gravação da marca, o atributo `enabled` e o `404` seguem o desenho; o código do 1.2 pode pedir ajuste.

## Depende de outro papel

- **backend**: o literal `workspace.deleted.v1` no `board` e no `integration` (a checagem); `integration.identity.user-pool-id` e os prazos do Cognito no `integration/consumer/application.properties`; no `run/worker`, o escopo `workspaces.status` e a URL `access-status` (o Terraform já concede o escopo).
- **arquiteto (1.7)**: ADR 0046 (limite da checagem: serviço só com HTTP não é visto; exceções `access` e `task`) e `local-ci-first`.
- **sem dono no desenho**: a tabela de envs dos READMEs de `board` e `integration`.
- **ordem de deploy**: os `project.json` não declaram a ordem; o guia `docs/guides/ordem-de-implantacao.md` já põe o `access` (via `local:provision`) antes do `board-consumer` e do `integration`. Para ambiente de pé, vale a ordem acima.
- **quem orquestra**: o OpenAPI, as travas do Gradle e o `check-legacy-name`.
