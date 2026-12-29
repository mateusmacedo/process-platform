# Módulo `private-http-api`

Entrada de um serviço de container que só outros serviços chamam ([ADR 0066](../../../../docs/adr/0066-access-no-ecs.md)): o listener do serviço no balanceador interno da plataforma, uma HTTP API do API Gateway com VPC Link até ele, as rotas do serviço e o log de acesso.

```hcl
module "entry" {
  source = "../../../modules/private-http-api"

  name              = "process-platform-local-access"
  routes            = local.routes
  vpc_link_id       = local.contract["platform/private-vpc-link/id"]
  load_balancer_arn = local.contract["platform/private-alb/arn"]
  listener_port     = 9401
  target_group_arn  = module.service.target_group_arn

  certificate_arn         = local.contract["platform/alb/certificate-arn"]
  certificate_server_name = "localhost"

  traffic_target      = "container"
  lambda_function_arn = local.contract["access/function/arn"]
}
```

- **Rotas**: só as de `routes` existem; o resto recebe `404` da própria API. O env as tira do `openapi.yaml` do serviço, e o `/health` do container fica de fora.
- **Listener próprio**: cada serviço usa uma porta da faixa liberada ao VPC Link (9400 a 9499), e o listener encaminha tudo ao target group. Quem escolhe a rota é a API.
- **Troca e volta** (`traffic_target`): com `lambda_function_arn`, a API guarda as duas integrações, e trocar é mudar o destino das rotas. O endereço não muda. A função é chamada por uma role só desta API, com `lambda:InvokeFunction` só nela.
- **Log de acesso**: uma linha em JSON por pedido, com a rota, o status, a demora e o erro da integração. O caminho com identificadores e quem chamou ficam fora.
- **HTTPS até o balanceador** (`listener_protocol = "https"`, o padrão): a API confere o nome do certificado. No Floci 2.7.0 o valor é `http`, porque a API do emulador chama o listener por dentro do próprio container, sem TLS.
- `rewrite_request_path` tira o estágio do caminho que chega ao serviço. Só o Floci 2.7.0 precisa dele; na AWS, o estágio `$default` não entra no caminho.
