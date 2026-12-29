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
- Com `service_discovery_namespace` (o namespace privado do Cloud Map da plataforma), cada tarefa se registra com o próprio endereço, e outro serviço a chama pelo nome; a saída `service_discovery_address` dá `<name>.<namespace>:<porta>`. É o caminho do serviço sem ALB que outro serviço chama. O serviço que passa do Cloud Map ao ALB muda numa aplicação só: o nome sai depois da troca, com `wait_for_steady_state` ligado, porque o Cloud Map recusa apagar um nome com tarefa registrada.
- Deploy com `minimum 100%`, `maximum 200%` e circuit breaker com rollback. Com `wait_for_steady_state`, a aplicação só termina com a troca estável. No Floci 2.7.0, a tarefa que não chega a subir (imagem ausente) falha a aplicação e deixa a versão anterior no ar, mas uma versão que cai e renasce pode ser dada por estável: quem precisa da garantia confere a resposta pela origem pública, como o env `backoffice` faz.
- `autoscaling` (mínimo, máximo e CPU alvo) liga a escala automática. Com ela, a quantidade em uso é da escala, e aplicar de novo não a muda; sem ela, vale `desired_count`. O Floci executa a escala, mas não publica a CPU do serviço: lá, a métrica precisa ser enviada ao CloudWatch à mão.
- `health_check_grace_period` (padrão 30 s) é o tempo que a tarefa nova tem para subir antes de o balanceador poder derrubá-la: o serviço em JVM pede mais.
- `health_check_matcher` (padrão `200-299`) estreita o status que conta como saudável; com um `health_check_path` que só o serviço responde, o endereço de tarefa que passou a ser de outro serviço deixa de contar.
- `stickiness_seconds` liga a afinidade do balanceador: cada navegador fica na mesma cópia.
- `static_assets` serve a app web que grava o nome dos arquivos no build. A tarefa nova roda o `copy_command` com a imagem anterior (`previous_image`, quando há) e com a dela, num volume que o container principal lê em `serve_path`: durante a troca, a cópia nova entrega também os arquivos que as páginas antigas pedem. A imagem precisa declarar `/assets` como `VOLUME`, com o dono do processo.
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
