# Módulo `temporal-server`

Servidor do Temporal auto-hospedado ([ADR 0029](../../../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)) como serviço ECS Fargate, com o banco Postgres do L2, o endereço estável no Cloud Map e o schema, o namespace e os atributos de busca criados com o servidor.

```hcl
module "temporal" {
  source = "../../../modules/temporal-server"

  cluster_arn                 = local.platform.ecs_cluster_arn
  subnet_ids                  = local.platform.subnet_ids
  security_group_ids          = [local.platform.services_security_group_id]
  server_image                = "<ecr>/process-platform-temporal-server:1.32.4"
  admin_tools_image           = "<ecr>/process-platform-temporal-admin-tools:1.32.4"
  ecr_repository_arns         = [local.contract["temporal-server/ecr-repository/arn"], local.contract["temporal-admin-tools/ecr-repository/arn"]]
  database                    = { address = "...", port = 5432, username = "temporal", password_secret_arn = "..." }
  service_discovery_namespace = { id = "...", name = "local.process-platform.internal" }
  temporal_namespace          = "process-platform-local"
  search_attributes           = { workspaceId = "Keyword" }
}
```

- A tarefa tem três containers. `schema` (`admin-tools`) cria os bancos `temporal` e `temporal_visibility` e aplica o schema, de forma idempotente, e sai ([scripts/setup-schema.sh](./scripts/setup-schema.sh)). O servidor (`temporal`) só parte depois do sucesso dele (`dependsOn` `SUCCESS`), e por isso nunca fica em laço por falta de schema. `namespace` (`admin-tools`) espera o servidor saudável (`dependsOn` `HEALTHY`) e cria o namespace e os atributos de busca, também de forma idempotente ([scripts/create-namespace.sh](./scripts/create-namespace.sh)). Tudo se refaz a cada partida da tarefa.
- O `namespace` fala com o servidor por `127.0.0.1:7233`, como no Fargate, onde os containers de uma tarefa dividem a rede. No Floci isso pede `FLOCI_SERVICES_ECS_SHARED_TASK_NETWORK=true`.
- O endereço estável é `<nome>.<namespace do Cloud Map>:7233` (saída `address`): o serviço registra cada tarefa no Cloud Map (`service_registries`).
- A senha do banco chega ao `schema` e ao servidor só pelo `secrets` (`valueFrom` no ARN do segredo), lido pela role de execução; nunca como variável em texto.
- O dynamic config vai numa variável de ambiente (JSON, que é YAML válido), e a partida grava o arquivo que a imagem `temporalio/server` exige e não traz.
- `history_shards` (padrão 4) fica fixo na criação do banco: mudar depois pede um banco novo.
- A troca é 100/0 (o servidor velho para antes de o novo partir, nunca dois contra o mesmo banco), e o `apply` espera o serviço estável (`wait_for_steady_state`).
- Saídas: `address`, `service_name`, `discovery_service_arn` e `log_group_name`.

## No Floci 2.6.0

- `start_order = "retry"` (`WORKAROUND(floci-2.6.0)`): a tarefa só entra na rede da VPC depois de todos os containers partirem, e o banco, só alcançável na VPC, fica fora de alcance enquanto um `dependsOn` espera; o Floci também não repassa o health check do container ao ECS. No modo `retry`, os três containers partem juntos, o servidor tenta de novo a cada 3 s até o schema existir ([scripts/start-server.sh](./scripts/start-server.sh), que repassa o SIGTERM), e o `namespace` espera o servidor no próprio laço. Na AWS, o padrão `depends_on`.
- A troca 100/0 parte a tarefa nova antes de parar a velha: os dois servidores ficam juntos por cerca de 4 s.
- Uma tarefa que cai sozinha deixa o registro no Cloud Map até o reinício do Floci, e o DNS devolve o endereço morto junto; o modo `retry` evita a queda por falta de schema, e o `infra/local/scripts/temporal-address.sh` usa só o endereço que aceita conexão.

## Antes de uma conta AWS

O módulo atende ao ambiente local. Para uma conta real, ainda faltam: TLS entre o servidor e o Postgres e no frontend gRPC, um autorizador no frontend, um usuário do banco próprio do Temporal no lugar do mestre, subnets privadas sem IP público e a rotação do segredo.
