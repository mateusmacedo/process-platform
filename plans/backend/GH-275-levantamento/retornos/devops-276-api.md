# Retorno: devops, #276 passo 1.6 (publicar a API e o consumidor)

**Nada foi compilado, implantado nem rodado no Floci.** Os `build.gradle` não passaram pelo Gradle e os `serverless.yml` não passaram pelo Serverless.

## Arquivos

- `apps/backend/assistance/{build.gradle,core/build.gradle,consumer/build.gradle}`
- `apps/backend/assistance/serverless.yml` e `consumer/serverless.yml`
- `apps/backend/assistance/project.json` (alvo `smoke`) e `scripts/smoke-local.sh` (novo)
- `tools/ai/check-idempotency.mjs` e `.spec.mjs`
- `infra/terraform/modules/observability-stack/`: `main.tf`, `config/grafana-alerts.yaml`, `config/grafana-dashboard-assistance.json` (novo), `config/grafana-dashboard-access.json`, `README.md` e o `tftest`
- `docs/runbooks/dlq-da-operacao-assistida.md` (novo) e uma linha em `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md`, para onde o alerta de DLQ aponta

`packages/assistance-persistence/build.gradle` não precisou de mudança.

## Comandos para quem orquestra

Na worktree GH-276, pela trava e pelo `heavy-run`, um por vez:

```bash
./gradlew --no-daemon :assistance-core:spotlessApply :assistance-persistence:spotlessApply :assistance:spotlessApply :assistance-consumer:spotlessApply :access:spotlessApply
./gradlew --no-daemon :assistance-core:resolveAndLockAll :assistance-persistence:resolveAndLockAll :assistance:resolveAndLockAll :assistance-consumer:resolveAndLockAll --write-locks
./gradlew --no-daemon -Pruntime=container :assistance:resolveAndLockAll --write-locks
./gradlew --no-daemon --write-verification-metadata sha256 :assistance-consumer:quarkusBuild
./gradlew --no-daemon --write-verification-metadata sha256 classes testClasses spotlessCheck :assistance:quarkusBuild
./gradlew --no-daemon --write-verification-metadata sha256 -Pcoverage test :assistance:quarkusBuild -Pruntime=container
```

Esta lista vale no lugar da que mandei por mensagem (ela ganhou o último comando, o da rule `services-java`, que roda também os testes do repositório).

- O build da API gera `apps/backend/assistance/openapi/openapi.yaml`, que precisa entrar no commit. Sem ele, o `check-idempotency` falha (`contrato não encontrado`), e 2 testes do `check-idempotency.spec.mjs` também. Os outros 34 passam. O OpenAPI do `access` também é regenerado.
- Depois do merge, na conferência do Floci: `apply` de `access`, `data` e `platform` (retorno do terraform), `pnpm nx deploy assistance`, `pnpm nx deploy assistance-consumer`, `pnpm nx docker:run access`, `apply` do `infra-local-observability` e `pnpm nx smoke assistance`.

## Checagens feitas

| Checagem                                                                                  | Resultado                                  |
| ----------------------------------------------------------------------------------------- | ------------------------------------------ |
| `check-floci-only`, `check-legacy-name`, `check-instructions`, `check-workspace-deletion` | ok                                         |
| `check-idempotency`                                                                       | falha esperada: falta o OpenAPI            |
| `terraform fmt -check`, `validate`, `test` do `observability-stack`                       | 28 passaram                                |
| `biome format` dos arquivos alterados                                                     | ok                                         |
| `bash -n` e `shellcheck` do smoke                                                         | só `SC2329` (funções chamadas pelo `trap`) |

## Decisões (para o relatório da entrega)

| Questão                                     | Opções                                                                 | Escolhida e porquê                                                                                                                                                                                                                |
| ------------------------------------------- | ---------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Onde ficam `suggestions` e `inbox`          | no `serverless.yml` da API; no do consumidor                           | no do consumidor: é outro artefato (ADR 0008), como o `integration`                                                                                                                                                               |
| `type` do consumidor                        | `sqs`; manter `dynamodb-stream`                                        | manter: Java só aceita `http`, `dynamodb-stream` e `worker` (`JAVA_SERVICE_TYPES`, `tools/serverless/src/shared/constants.ts:23-27`). O nome não descreve as filas                                                                |
| Role por função                             | plugin; `AWS::IAM::Role` à mão; `functions.<nome>.iam.role.statements` | a terceira, nativa no Serverless 4.46.0; a role da função recebe sozinha as permissões de log (documentação do Serverless pelo Context7, tabela "Auto-added permissions for per-function roles"; texto no `sf-core.js` instalado) |
| Segredo na role do `inbox`                  | sem `GetSecretValue`; com                                              | com: o artefato é o mesmo (`consumer/src/main/resources/application.properties:41-52`). `early-tokens-acquisition=false` adia o token, mas não provei que o segredo não é lido na partida. Candidata a sair                       |
| `gsi1` no consumidor                        | só a tabela (`desenho-base-api.md:241`); tabela e `gsi1`               | tabela e `gsi1`, como o backend pediu (`backend-276-api.md`, "Para o devops")                                                                                                                                                     |
| Lote do `inbox`                             | 5, como o `integration`; 1                                             | 1: o handler espera até 50 s por mensagem (`InboxHandler.java`) e o timeout é 60 s                                                                                                                                                |
| Ambiente das duas funções                   | separado por função; o mesmo no `provider`                             | o mesmo: a aplicação resolve toda a configuração na partida                                                                                                                                                                       |
| Item 3 (cliente de máquina)                 | refazer; conferir                                                      | já estava no Terraform (`envs/local/platform/identity.tf:59-64`, `envs/local/access/main.tf:124-126`); nada mudou                                                                                                                 |
| Teste "serviço novo" do `check-idempotency` | manter `assistance`; outro nome                                        | `reporting`: o `assistance` passou a ser serviço listado, e o teste deixaria de provar o caso                                                                                                                                     |
| Alerta de DLQ                               | regra nova; o que já existe                                            | o que já existe (`observability-stack/variables.tf:161-162` tem as duas filas)                                                                                                                                                    |
| Taxa de falha                               | qualquer desfecho diferente de `ready`; só as falhas do serviço        | só as falhas: fora cancelamento, espaço desligado ou excluído, permissão retirada e teto. Limiar de 20% em 15 min (valor meu, sem fonte: ajustar)                                                                                 |
| "Gasto perto do teto"                       | medida nova no código; alerta na recusa                                | alerta em `SpendRefusals`: não há medida do gasto acumulado. **O "perto" não está atendido**                                                                                                                                      |
| Painel da autorização                       | só o painel novo; juntar o `assistance`                                | juntar a API, que emite `AccessUnavailable` (`assistance/config/UseCases.java:132`), como o `tftest` exige de quem consulta o `access`                                                                                            |
| Fila do smoke                               | só as recusas; um pedido até `ready`                                   | até `ready`, que prova fila, consumidor, credencial de máquina e `access`                                                                                                                                                         |

## Checagem de exclusão de espaço

`check-workspace-deletion` passa sem edição: a função `inbox` declara `- sqs:` (o que a checagem procura, `tools/ai/check-workspace-deletion.mjs:27`), o código trata `workspace.deleted.v1` (`InboxHandler.java`) e o `assistance` já está em `inbox_services`. Não entrou em `EXCEPTIONS`.

## Não testado

- Resolução das dependências e compilação.
- Implantação dos dois serviços; a role por função e o `maximumConcurrency` no Floci 2.7.0. O Floci pode não aplicar IAM, então o mínimo das roles fica sem prova.
- O smoke inteiro (só a sintaxe). Ele não cobre a fila de entrada (espaço excluído) nem cancelar e parar.
- As consultas do painel e dos alertas contra o Loki: os nomes das medidas e das dimensões vieram do código, e os valores, não.
- Os passos do runbook no Floci.

## Para outros papéis

- **Backend**: o consumidor não emite a medida `AccessUnavailable` e escreve `Access unavailable workspaceId=` (`AccessMemberPermissions.java:62`), que o alerta `access-indisponivel` não casa (ele procura `Access unavailable service=`). Falta a medida e a linha no padrão.
- **Backend ou orquestrador**: gasto perto do teto pede uma medida do gasto acumulado do mês no consumidor. É mudança em `src`, não feita.
- **Fora dos meus arquivos**: `apps/backend/assistance/consumer/README.md` (e o da API) ainda descrevem o esqueleto de stream; `docs/README.md` não lista o runbook novo (uma linha na tabela de tarefas).
- **Passo 1.7**: juntar `assistance/api/base-url` em `envs/local/backoffice/main.tf`; o parâmetro nasce no `deploy` da API.
