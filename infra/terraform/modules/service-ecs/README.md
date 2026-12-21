# Módulo `service-ecs`

Estágio 2 de um serviço de container ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)): task definition Fargate (`awsvpc`), serviço ECS no cluster da plataforma, target group do tipo `ip`, log group `/ecs/<serviço>`, role de execução (pull só no repositório do serviço e escrita no log group) e role da task, vazia, onde entram as permissões do serviço. A regra no ALB é do [`service-route`](../service-route/README.md).

```hcl
module "ecs" {
  source = "../../../modules/service-ecs"

  name               = "backoffice-bff"
  cluster_arn        = local.platform.ecs_cluster_arn
  vpc_id             = local.platform.vpc_id
  subnet_ids         = local.platform.subnet_ids
  security_group_ids = [local.platform.services_security_group_id]
  assign_public_ip   = true
  image              = "${local.repository_url}:sha-abc1234"
  ecr_repository_arn = local.repository_arn
}
```

- O container recebe `PORT` e as variáveis de `environment`.
- Com `service_discovery_namespace` (o namespace privado do Cloud Map da plataforma), cada tarefa se registra com o próprio endereço, e outro serviço a chama pelo nome; a saída `service_discovery_address` dá `<name>.<namespace>:<porta>`. É o caminho do serviço sem ALB que outro serviço chama, como o `backoffice-bff` do env `backoffice`, que o painel chama ([ADR 0050](../../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).
- Deploy com `minimum 100%`, `maximum 200%` e circuit breaker com rollback.
- Sem NAT, a task em subnet pública precisa de `assign_public_ip = true` para baixar a imagem.
- No Floci a task é um container real; o Floci registra o endereço do container no target group, e o `awslogs` chega ao CloudWatch Logs emulado.
- Serviço que não recebe tráfego (um worker que só consome fila, como o `run-worker`) usa `load_balancer_enabled = false`: o módulo não cria o target group, o serviço não se liga ao ALB e o `target_group_arn` sai nulo. A saúde passa ao health check do container, em `health_check_command` (o comando do ECS, `CMD` ou `CMD-SHELL`, com um executável que a imagem tenha, como o `curl` da JRE do Quarkus). O `stopTimeout` de 30 s vale nos dois modos e é o prazo da drenagem no `SIGTERM`.

```hcl
module "ecs" {
  source = "../../../modules/service-ecs"

  name                  = "run-worker"
  load_balancer_enabled = false
  health_check_command  = ["CMD", "curl", "-fsS", "-o", "/dev/null", "http://127.0.0.1:8080/health/live"]
  # ... cluster, rede, imagem e repositório como acima
}
```
