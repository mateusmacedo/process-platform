# Retorno: rota de lote e o `run` como segundo cliente da conferência (passo D1 do pacote 3), #352

## Estado

Escrito e conferido só no que é leve. Nada foi aplicado, implantado nem executado contra o Floci.

## Arquivos

- `apps/backend/activity-worker/serverless.yml`: evento `POST /v1/workspaces/{workspaceId}/field-check-batches`, variável `RUN_CLIENT_ID` e o comentário do topo. O prazo da função (10 s) já cobre os 7,5 s do handler do lote (`cmd/activity-worker/check_batch_routes.go:65`, `check_routes.go:22`).
- `apps/backend/run/serverless.yml`: parâmetros `oauthUrl` e `activityWorkerUrl`, quatro variáveis, `secretsmanager:GetSecretValue` só do segredo dele.
- `infra/terraform/envs/local/platform/identity.tf`: client `run-field-check`, só com `connections.check`, e o segredo `process-platform/local/run/field-check-client`.
- `infra/terraform/envs/local/platform/main.tf`: SSM `run/field-check-client/{id,secret-arn}`.
- `infra/terraform/modules/observability-stack/`: quatro painéis no dashboard de Integrações, dois alertas, um `run` de teste novo e o README.
- `apps/backend/activity-worker/scripts/smoke-check-batch.sh` (novo).
- `apps/backend/task/serverless.yml`: **sem mudança**. O lote usa o mesmo endereço, client e segredo, e o prazo de leitura de 8 s já está no `application.properties`.

## Para o backend (D2): nomes exatos

Lambda do `run` (molde do `task`):

| Variável                  | Origem                                                                                                               |
| ------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| `RUN_ACTIVITY_WORKER_URL` | parâmetro `activityWorkerUrl` (SSM `activity-worker/api/base-url`; no `local`, montado com `activity-worker/api/id`) |
| `RUN_OAUTH_BASE_URL`      | parâmetro `oauthUrl` (SSM `platform/cognito-user-pool/oauth-base-url`)                                               |
| `RUN_MACHINE_CLIENT_ID`   | SSM `run/field-check-client/id`                                                                                      |
| `RUN_MACHINE_SECRET_ARN`  | SSM `run/field-check-client/secret-arn`                                                                              |

- Na aplicação do `run`, faltam as linhas de `quarkus.oidc-client.*`, `quarkus.rest-client` e `machine-client.secret-arn` (as do `task` em `application.properties`, escopo `process-platform-services/connections.check`, `token-path=/oauth2/token`), com os valores de `%test`, e a dependência do cliente OIDC no `build.gradle`: a API do `run` hoje não tem client de máquina (não há `oidc-client` em `apps/backend/run/src/main` nem no `build.gradle`).
- `RUN_MACHINE_*` é também o nome que o worker do `run` usa (`run/worker`), mas lá aponta para `run/cognito-client/*`. São aplicações separadas.

`activity-worker`:

- Variável nova `RUN_CLIENT_ID` (SSM `run/field-check-client/id`). O Go ainda **não a lê**: hoje o verificador aceita um client só (`machineauth/verifier.go:116`, `TASK_CLIENT_ID`). Falta aceitar os dois, exigir a variável na partida (`check_config.go:28`), registrar o chamador na linha do lote e atualizar o README do serviço (linha das variáveis) e o comentário de `CheckScope`, que diz "só o client de máquina do task".

## Para quem orquestra ou o dono do arquivo

- `apps/backend/activity-worker/project.json`: falta o alvo `smoke` (`bash {projectRoot}/scripts/smoke-check-batch.sh`), no molde de `task/project.json`. Fora da minha lista.
- `docs/`: a matriz e o guia de observabilidade não citam o client novo nem os painéis (passo F).

## Implantação e volta atrás

- A ordem **não muda**: `infra-local-platform:apply` e, depois, `activity-worker` antes de `task` e de `run` (`docs/guides/ordem-de-implantacao.md`, bloco de comandos). O que muda é que o `run` agora **depende** disso: sem `activity-worker/api/*` e `run/field-check-client/*` no SSM, o deploy dele falha.
- O smoke precisa também do `sample-stock` implantado. O guia de ordem não o lista no bloco que conferi.
- Volta: reverter os `serverless.yml` e reimplantar; o client e o segredo podem ficar sem uso ou sair no `apply` seguinte (`recovery_window_in_days = 0`, sem dado). Só retirar o client depois de `run` e `activity-worker` voltarem.
- Painéis e alertas exigem `apply` do `infra-local-observability` (opcional).

## Decisões

1. **Client do `run`.** Opções: (a) client novo `run-field-check`; perde: um nome fora do padrão `<serviço>/cognito-client`; (b) dar `connections.check` ao client `run` existente; perde: a Lambda passaria a ler o segredo do worker, com `processes.read`, `directory.read` e `workspaces.status`, e o worker passaria a ser aceito na conferência. **Escolhida**: (a). Fonte: pedido ("cliente próprio"), `identity.tf` (`machine_clients`), desenho 5.
2. **Nome do client e do SSM.** (a) `run/field-check-client/*`; (b) `run-api/cognito-client/*`, que inventa um domínio `run-api`. **Escolhida**: (a), no padrão `<domínio>/<recurso>/<atributo>`.
3. **Nomes das variáveis.** (a) `RUN_MACHINE_CLIENT_ID` e `RUN_MACHINE_SECRET_ARN`, no molde do `task`; (b) `RUN_CHECK_CLIENT_ID`, que evita a homonímia com o worker e foge do molde. **Escolhida**: (a), pelo pedido.
4. **Onde ficam os painéis.** (a) no dashboard de Integrações, onde estão as conexões e os conectores; (b) dashboard novo, que aumenta a definição da tarefa do Grafana (teto de 64 KiB) e a lista do `main.tf`. **Escolhida**: (a).
5. **Alertas.** O desenho diz "alerta não é pedido" e o pedido pede alertas: segui o pedido. Opções: (a) falha do lote, fora `rate_limited` e `too_many_checked_values` (recusas de quem pede), e valor indisponível por mais de 5 min; (b) alertar qualquer falha ou recusa, com ruído. **Escolhida**: (a). Valor recusado pela API não alerta.
6. **Smoke.** (a) script novo no `activity-worker`, direto na rota, com os dois clients; (b) dentro do smoke do `task` e do `run`, que exigiria tarefa e incidente, e os clientes Java ainda não existem. **Escolhida**: (a). Destino: `sample-stock` (`A-10` responde 200 e `Z-00`, 404).

## O que rodou

- `terraform test`: `observability-stack` 29 passaram, `cognito` 14 passaram (sem mudança no módulo).
- `terraform validate` em `envs/local/platform` (`init -backend=false`): válido. O env não tem teste.
- `terraform fmt -check -recursive`: sem diferença.
- `bash -n` e `shellcheck` no smoke: só os avisos informativos SC2329 nas funções chamadas pelo `trap`.
- `biome format` nos arquivos JSON, YAML e Markdown alterados; `check-floci-only` e `check-legacy-name`: ok.
- O teste novo do módulo **não foi visto falhar**.

## Não provado

- `apply`, deploy, a rota na Lambda, a leitura do segredo pela role e o smoke.
- Consultas dos painéis e dos alertas contra o Loki (o teste só confere o texto).
- O smoke falha no chamador `run/field-check-client` (403) até o D2 aceitar o segundo client, e depende de o papel `Administrador` criar conexão (não conferido).
- O `403` do token de pessoa sai da leitura de `verifier.go`, sem execução.
