# Guia: imagens de container

As imagens OCI dos serviços são o artefato de EC2, ECS e EKS ([ADR 0008](../adr/0008-adapters-de-runtime.md)): construídas **uma vez**, com a tag imutável `sha-<commit>`, e promovidas sem rebuild. A Lambda continua com o zip. **Hoje as imagens são as de dois workers, a do `access`, a do BFF e a do painel**: o `run-worker`, o worker do `run` ([README](../../apps/backend/run/worker/README.md)), que nasceu do tipo `worker` do gerador `service-java`, e o `activity-worker`, o worker das atividades automáticas ([README](../../apps/backend/activity-worker/README.md), [ADR 0044](../adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)), que nasceu do tipo `worker` do `service-go`. Os dois têm `Dockerfile` e os targets `docker:*`, e o `backoffice-bff` em modo HTTP ([README](../../apps/backend/backoffice-bff/README.md)) também. A do `access` é a primeira de uma API de domínio ([README](../../apps/backend/access/README.md), [ADR 0066](../adr/0066-access-no-ecs.md)). A do painel é a do servidor standalone do Next, com os alvos no `package.json` dele. As imagens de Go e de Quarkus HTTP foram provadas com os serviços de exemplo do template, removidos depois; o `Dockerfile` e os targets deles estão no histórico do git.

## O que cada imagem é

| Projeto           | Runtime                                                                                                                      | Usuário | Porta | `GET /health`                                              | Tamanho |
| ----------------- | ---------------------------------------------------------------------------------------------------------------------------- | ------- | ----- | ---------------------------------------------------------- | ------- |
| `run-worker`      | `fast-jar` em `eclipse-temurin:21-jre-noble` (só container, sem Lambda)                                                      | `10001` | 8080  | `200` com JSON (`worker`, `temporal`, `run-inbox`)         | 357 MB  |
| `access`          | `fast-jar` em `eclipse-temurin:21-jre-noble` (o mesmo código é a Lambda, em zip)                                             | `10001` | 8080  | `200` com JSON do Quarkus, fora da API publicada           | 348 MB  |
| `activity-worker` | binário estático em `gcr.io/distroless/static-debian12:nonroot` (o mesmo binário é a Lambda da conferência de campo, em zip) | `65532` | 8080  | `204` sem corpo (e o subcomando `/activity-worker health`) | 35 MB   |
| `backoffice`      | servidor standalone do Next em `gcr.io/distroless/nodejs24-debian12:nonroot`                                                 | `65532` | 3000  | `200` com `{"status":"ok"}`, sem chamar o BFF              | 192 MB  |

Medido em 10/12/2026, só no `run-worker` (o tamanho do `activity-worker` é de 13/12/2026, sem as outras medidas): partida em 1,8 s num `docker run` direto e 5,4 s na task do ECS do Floci; de 156 a 310 MiB de memória (156 MiB com o teto de 1 GiB da task); no `SIGTERM`, drena e sai com 143 em 0,6 s, sem mensagem nem tarefa em curso.

Medido em 28/12/2026, no `backoffice`, em cinco partidas com a máquina carregada (carga 10 em 8 CPUs): de 0,7 a 1,1 s até responder em `/health`, de 0,2 a 0,3 s na primeira tela e 109 MB de memória.

As bases são fixadas por digest (`tag@sha256:...`). Para atualizar, troque tag e digest juntos; o digest do índice multi-arquitetura vem de `docker buildx imagetools inspect <imagem:tag>`.

## O que cada imagem era

| Stack   | Runtime                                                                   | Usuário | Porta | `GET /health`   | Tamanho |
| ------- | ------------------------------------------------------------------------- | ------- | ----- | --------------- | ------- |
| Go      | binário estático em `gcr.io/distroless/static-debian12:nonroot`           | `65532` | 8080  | `204` sem corpo | 11 MB   |
| Quarkus | `fast-jar` em `eclipse-temurin:21-jre-noble` (modo `-Pruntime=container`) | `10001` | 8080  | `200` com JSON  | 307 MB  |

## Comandos

```bash
pnpm nx docker:build <serviço>          # process-platform/<serviço>:<tag>
pnpm nx docker:run <serviço>            # publica a imagem no ECR do Floci e aplica o env que roda o container no ECS
pnpm nx docker:push-floci <serviço>     # constrói e publica no ECR do Floci (process-platform-<serviço>)
pnpm nx docker:test backoffice          # constrói a imagem do painel e a confere em containers descartáveis
bash tools/container/image-tag.sh        # imprime a tag, para quem precisa dela fora do Nx
```

O serviço com imagem declara os três targets no próprio `project.json`. O `docker:build` e o `docker:push-floci` chamam `tools/container/image.sh`, que concentra o nome da imagem e o push; a tag vem de `tools/container/image-tag.sh`. O `docker:run` não roda container no Docker do host ([ADR 0050](../adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)): publica a imagem no ECR do Floci e aplica o env Terraform que a roda no ECS, o `infra-local-services` nos dois workers (o `apply` dele publica antes as imagens dos dois) e o `infra-local-backoffice` no `backoffice-bff`. A task do ECS tem 30 s de prazo de parada (`stopTimeout`). O `docker:push-floci` depende do `docker:build`, roda sem cache e faz tudo sozinho: login no ECR do Floci, retag e push. Se o repositório não existe, ele para e manda rodar `pnpm nx apply infra-local-platform`.

Imagem de terceiro, sem build nosso (hoje, o servidor do Temporal e o `admin-tools`), entra no ECR do Floci pelo `image.sh mirror-floci <projeto> <imagem>:<tag>@sha256:<digest>`: puxa a origem fixada por digest e a publica em `process-platform-<projeto>` com a tag de origem seguida dos 12 primeiros caracteres do digest (um digest novo na mesma tag vira tag nova, mesmo num repositório IMMUTABLE). O `pnpm nx run infra-local-temporal:images:push-floci` chama o espelho com as imagens fixadas no `images.auto.tfvars` do env `temporal`, que o Renovate acompanha.

## Decisões

- **Tag** (`tools/container/image-tag.sh`, a mesma para o build, o push e o Terraform): `sha-<7 caracteres do commit>` quando as entradas do build coincidem com o commit, e `sha-<7>-dirty-<12 hex do conteúdo>` quando não. O hash cobre o caminho e o conteúdo de `apps/backend` e `packages` (sem os `.md`), do Gradle da raiz, de `tools/java` e do `.dockerignore`; outras pastas não mexem na tag. O mesmo conteúdo dá a mesma tag, e conteúdo diferente nunca reaproveita uma tag já publicada. `IMAGE_TAG` no ambiente sobrescreve. O commit inteiro vai no rótulo `org.opencontainers.image.revision`.
- **Contexto de build**: a raiz do workspace, com o `.dockerignore` da raiz. O `@nx/docker` infere `docker:build` com a **pasta do projeto** como contexto e nomeia a imagem pelo caminho; por isso o `project.json` de cada serviço sobrescreve `docker:build` e `docker:run`, e zera o `dependsOn` (o `build` do Nx gera o zip de Lambda, que a imagem não usa).
- **Jar do Quarkus dentro da imagem**: o Gradle roda na etapa `build` do `Dockerfile`, com o cache do Gradle num cache mount. O `build` do Nx escreve o zip de Lambda na mesma pasta `build/`, e trocar o `runtime` ali sobrescreveria o artefato do deploy. A etapa copia `apps/backend` e `packages` inteiros, porque o Gradle 9 recusa um projeto do `settings.gradle` sem a pasta dele; por isso `packages` entra no hash da tag.
- **Catálogo do `activity-worker`**: o `go:embed` lê as entradas de `internal/catalog/entries/`, cópia ignorada pelo git que o `contracts:sync-go` faz de `packages/contracts/activities`. O `Dockerfile` copia as entradas direto da fonte (`COPY packages/contracts/activities/*.v[0-9]*.json`), com o mesmo critério do `sync-go`, para a imagem não depender de o `sync-go` ter rodado no host; `packages` já entra no hash da tag.
- **Heap do Quarkus**: `JAVA_OPTS` padrão `-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError`, pensado para uma EC2 micro de 1 GiB. Sobrescreva por ambiente, sem novo build. Medido: cerca de 100 MB de RSS e 2,3 s até responder, com 1 GiB e 1 CPU.
- **Imagem do painel**: o `next build` roda dentro do `Dockerfile`, com o contexto na raiz do workspace, só com as dependências do painel. O `standalone` leva o servidor e os módulos que ele usa; `.next/static` e `public` são copiados à parte, porque o Next não os inclui. A configuração do ambiente (`APP_NAME`, `APP_STAGE`, `APP_VERSION` e `INTEGRATION_EVENTS_ORIGIN`) é lida na partida, e com o ambiente inválido o processo encerra com código 1 e o motivo no log. A tag cobre só o que entra nela: o painel, `packages/contracts` e os manifestos da raiz.
- **`docker:run` do painel**: publica a imagem no ECR do Floci, envia ao S3 os arquivos estáticos que saem dela, põe o painel compilado no ar no ECS e confere ([ADR 0050](../adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). O `docker:rollback` volta à versão anterior sem construir nada. Os estáticos da versão que saiu ficam no bucket por 30 dias, para quem ainda tem a página dela aberta. O painel fica fora do plugin `@nx/docker`, que criaria um alvo que o subiria no Docker do host.
- **A tag do painel vai no build**: ela é o `deploymentId` do Next, gravado nas telas, e é por ela que a aba aberta percebe a troca de versão. Por isso o `Dockerfile` recusa construir sem ela (`tools/container/image.sh` a passa).
- **`/assets` do painel**: a imagem leva o `scripts/copy-static.mjs` e um volume para os estáticos que as duas versões dividem durante a troca (`static_assets` do módulo `service-ecs`).
- **Teste da imagem do painel** (`scripts/image.spec.mjs`, no job `E2E` do CI quando o painel é afetado): containers sem rede, com disco só de leitura e sem privilégio, conferem usuário, `/health`, barreira de login, estáticos, cabeçalhos de segurança, dois ambientes com a mesma imagem, partida recusada, a versão nas telas e no log de cada pedido, a cópia dos estáticos, log de erro sem o token falso e o fim dos pedidos em andamento no `SIGTERM`.

## Push no ECR do Floci

O repositório é do Terraform (`process-platform-<projeto>`, criado pelo `apply` do `infra-local-platform`); o script não cria repositório. Ele resolve o URI com `aws ecr describe-repositories`, faz `docker login` com `aws ecr get-login-password`, retagueia e publica.

- O script só fala com o Floci: recusa endpoint que não seja loopback (`AWS_ENDPOINT_URL`, padrão `http://localhost:4566`) e força as credenciais `test`.
- Em repositório `IMMUTABLE` (o caso dos repositórios atuais), o Floci recusa até o re-push do mesmo manifest; como a tag identifica o conteúdo, se ela já existe o script avisa e não publica.
- Os URIs saem como `000000000000.dkr.ecr.us-east-1.localhost:4566/<repositório>`. Um daemon com o containerd image store (padrão do Docker Engine 29 em instalações novas) só confia em `localhost` e `127.0.0.1` por HTTP; ali o Floci precisa de `floci.services.ecr.uri-style: path`. Este caminho, descrito na documentação do Floci, **não foi testado** aqui: o daemon do ambiente usa `overlay2`.

```bash
aws --endpoint-url http://localhost:4566 ecr list-images --repository-name process-platform-<serviço>
```

## Operação

- **ALB**: os serviços Go (o `backoffice-bff` e os gerados pelo `service-go`) devolvem `204` em `/health`; o matcher do target group deve aceitar `200-204`, porque o padrão do ALB é só `200`. Os probes do Kubernetes aceitam 200 a 399.
- **ECS sem ALB** (o worker, que não recebe tráfego): `load_balancer = false` no `services.auto.tfvars` do `infra-local-services` (módulo `service-ecs` com `load_balancer_enabled = false`), sem target group nem regra, e a saúde no health check do container (`health_check_command`: o `curl` da JRE em `/health/live` no `run-worker`, e `["CMD", "/activity-worker", "health"]` no `activity-worker`, porque o distroless não tem `curl`). O Floci roda a task, repõe a parada e, desde a 2.7.0, repassa o health check ao Docker: o `healthStatus` chega a `HEALTHY`.
- **Rootfs somente leitura**: o Go sobe assim; o Quarkus precisa de `/tmp` gravável (`--tmpfs /tmp` no Docker, `emptyDir` no pod). Sem isso ele falha na partida.
- **SIGTERM**: o Go sai com código 0 e o Quarkus com 143 (convenção da JVM, 128 + 15), os dois em menos de 1 s e com o desligamento registrado no log.
- **Sem `HEALTHCHECK`** na imagem: o Go roda em distroless, sem shell nem `curl`. Quem checa a saúde é o orquestrador (ALB, health check do container no ECS, probe). O worker Go (`--type=worker`) leva o subcomando `<binário> health`, que consulta o `/health` do processo no ar com prazo de 3 s e sai com `0` ou `1`, para o health check do ECS e o probe de `exec` usarem sem `curl`.

## Fora do escopo hoje

- Imagem do executável nativo do Quarkus.
- Imagem `arm64` em execução: o Go constrói para `arm64` sem emulação (`docker buildx build --platform linux/arm64 --load`, imagem `arm64` de 10,6 MB confirmada), mas só a imagem `amd64` do host foi executada. O Quarkus só foi construído para o host.
- Publicação no GHCR e a tag semântica no release ([ADR 0010](../adr/0010-versionamento-e-publicacao-no-github.md)): o `@nx/docker` inferia o target `nx-release-publish` nos projetos com imagem, que ficavam fora dos grupos de imagem do `nx.json` (sem as tags `release:image` ou `publishable`).
