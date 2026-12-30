# Retorno do devops: pacote 1, passo 1.6 (lista única do trace, #334)

Sem commit, sem container, sem Terraform aplicado, sem implantação.

## Feito

1. **Lib `packages/go-tracing`**: `go.mod` (`module packages/go-tracing`, `go 1.26.0`, `otel`, `otel/sdk` e `otel/trace` v1.48.0), `go.sum` próprio e `project.json` (`test` com `coverage.out` e `lint`, os dois com `dependsOn contracts:sync-go`). Os `.go` são do backend e ainda não existiam ao fim deste passo.
2. **Fonte única**: `packages/contracts/telemetry/span-attributes.json` **criado por mim** (não existia): as 25 chaves do `collector.yaml`, na mesma ordem, mais `rpc.method`.
3. **Leitores**: Go (`sync-go` copia para `packages/go-tracing/`), Java (`processResources` para `dev/processplatform/tracing/span-attributes.json`), Dockerfiles (`COPY` da lib e do JSON) e coletor (marcador, `replace` no `main.tf`, script de render nos quatro scripts).
4. **Esteira**: `find apps packages` em `ci.yml`, `analyze-branch.sh` e `check-go-coverage.sh`; no `codeql.yml`, um passo copia o JSON antes do `autobuild` do Go, que compila sem o Nx.

**Desvios da minha lista**: o script novo `render-collector-config.sh`, o `packages/tracing/project.json` e o `codeql.yml`.

## Arquivos

- `.gitignore`, `.github/workflows/{ci,codeql}.yml`, `tools/ci/check-go-coverage.sh`, `tools/sonar/analyze-branch.sh`
- `packages/go-tracing/{go.mod,go.sum,project.json}` (novos)
- `packages/contracts/{project.json,telemetry/span-attributes.json}`
- `packages/tracing/{build.gradle,project.json}`
- `apps/backend/{activity-worker,backoffice-bff}/{go.mod,project.json,Dockerfile}`
- `apps/backend/{access,run}/consumer/build.gradle`
- `infra/terraform/modules/observability-stack/{main.tf,config/collector.yaml,tests/observability_stack.tftest.hcl}`
- `.../observability-stack/scripts/{render-collector-config.sh (novo),test-redaction.sh,test-log-redaction.sh,test-span-metrics.sh}`
- `infra/terraform/envs/local/observability/{project.json,scripts/validate-config.sh}`
- Cópias ignoradas pelo git, feitas à mão: `packages/go-tracing/span-attributes.json` e `apps/backend/activity-worker/internal/catalog/entries/`.

## Decisões

| Questão                                  | Opções                                                               | Escolhida                                                                   | Por quê e fonte                                                                                                                            |
| ---------------------------------------- | -------------------------------------------------------------------- | --------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| Saída do `sync-go` para a lib            | pasta da lib; só o arquivo                                           | só o arquivo                                                                | o Nx restaura `outputs` do cache, e a pasta levaria junto `go.mod` e os `.go`; recomendação da revisão, comportamento do cache não testado |
| Lista no coletor, nos scripts            | repetir o `jq` + substituição em quatro scripts; um script de render | `render-collector-config.sh`                                                | um lugar só; mesmo padrão do `render-fixture.sh`. É arquivo novo, fora da lista nominal                                                    |
| Alvos inferidos do BFF (`lint`, `build`) | repetir as listas inferidas; `"..."` do Nx                           | `"..."`                                                                     | Nx 24.1.1; conferido por `nx show project` antes e depois: só `inputs` e `dependsOn` mudam, com acréscimos                                 |
| Caminho do recurso Java                  | raiz do jar; pacote da lib                                           | `dev/processplatform/tracing/`                                              | evita colisão no classpath; avisado ao team-lead                                                                                           |
| `packages/tracing/project.json`          | não tocar; `implicitDependencies: ["contracts"]`                     | tocar                                                                       | a seção 4.1 do desenho pede; fora da linha 1.6. Vizinho: `packages/process-cel/project.json`                                               |
| Casos de conformidade no Java            | deixar para o qa; copiar já                                          | `processTestResources` copia `span-cleaning-cases.json` para `conformance/` | padrão de `packages/process-cel/build.gradle`; o arquivo ainda não existe                                                                  |
| Tags da lib Go                           | `type:lib`, `stack:go`; mais `scope:shared`                          | com `scope:shared`                                                          | as libs vizinhas levam (`packages/tracing`)                                                                                                |

## Passou

- `terraform fmt -check`, `validate` e `test` do `observability-stack`: 28/28, com o teste novo que compara a lista decodificada com o JSON.
- YAML renderizado igual ao anterior em tudo, menos a chave `rpc.method` a mais.
- `nx show project`: o JSON está nos `inputs` de `test`, `lint` e `build` dos dois serviços, do `test` do coletor (`terraformModuleTests`) e do namedInput `terraform` (`fmt`, `validate`, `lint`), do `sync-go` e do `processResources` da `tracing` (o `test` Java o alcança pelas saídas das tarefas anteriores).
- Simulação fora do repositório, com um `.go` de mentira na lib importado pelos dois serviços: `go list -deps` com `-mod=readonly` resolve, sem faltar `go.sum`.
- `lint-actions.sh`, `check-floci-only`, `check-instructions`, `check-legacy-name`, Biome nos JSON e `bash -n`.

## Não testado

- **`go vet` e `go test` da lib**: não há `.go`. É esperado que `lint` e `test` do `go-tracing` falhem até o backend escrever (não conferido).
- Gradle: nada rodou.
- Scripts `test-*.sh` e `validate-config.sh`: pedem container. O render foi testado sozinho.
- `docker build` dos dois Dockerfiles.
- O passo novo do CodeQL: só roda no GitHub.
- Reexecução de fato ao mudar só o JSON (provada pelos `inputs`, não por execução).

## Depende de outro papel

- **backend**: escrever os `.go` na raiz de `packages/go-tracing` (`//go:embed span-attributes.json`) e usar nos dois `tracing.go`; ler o recurso Java no caminho acima; criar `conformance/span-cleaning-cases.json`.
- **backend**: não rodar `go mod tidy` nos serviços antes de importar a lib, porque ele apaga o `require`. Depois de importar, rodar o `tidy` nos três módulos.
- **qa**: a lib entra na cobertura com mínimo de 90% (`check-go-coverage.sh`, `analyze-branch.sh`).
- **orquestrador**: `--write-locks` de `access-consumer` e `run-consumer` (as `testFixtures` de `tracing` trazem o Awaitility); depois `:tracing:test`, `go test` dos dois serviços e da lib, e o `validate-config` uma vez na entrega.
- **arquiteto**: o `packages/contracts/README.md` não lista `telemetry/`; `apps/backend/activity-worker/AGENTS.md:12` diz que não há lib Go; o parágrafo de trace do `apps/backend/AGENTS.md`; `docs/guides/observabilidade-de-recurso-novo.md:47` e `observabilidade-local.md:238` apontam a lista no `collector.yaml`, e as âncoras de linha daquele guia para o `collector.yaml` andaram (o arquivo encurtou depois da linha 58).
- **Achado anterior, não corrigido**: o `autobuild` do CodeQL também não tem as `entries/` do `activity-worker` (cópia ignorada do `sync-go`); o efeito na análise não foi conferido.
- **Imagens Java**: `access` e `run-worker` copiam `packages/` inteiro, e o `.dockerignore` não exclui `contracts`; o JSON chega ao build (conferido nos arquivos, sem `docker build`).
- **Fora da minha linha**: não toquei no `packages/machine-client/build.gradle`, citado no fim do desenho.

## Item a mais, pedido pelo team-lead: `DescribeUserPool`

- `cognito-idp:DescribeUserPool` ao lado do `DeleteUserPoolClient`, só no ARN do pool lido do SSM (`platform/cognito-user-pool/arn`), em `apps/backend/integration/serverless.yml` e `apps/backend/integration/consumer/serverless.yml`.
- **Documentos**: busca por `cognito-idp`, `UserPoolClient` e `DescribeUserPool` nos `*.md` de `apps/backend/integration`, `docs/adr` e `docs/guides` sem resultado: nenhuma lista de permissões a atualizar.
- **Não testado**: não há validação do `serverless.yml` nem implantação rodada; que o Floci aceite e aplique a permissão não foi conferido.
