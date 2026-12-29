# WHY: as rotas saem do contrato que o build do access grava (openapi.yaml): rota
# nova entra na API sem uma segunda lista, e o que não está no contrato, como o
# /health, não é publicado.
locals {
  openapi = yamldecode(file("${path.root}/../../../../../apps/backend/access/openapi/openapi.yaml"))

  routes = toset(flatten([
    for path, operations in local.openapi.paths : [
      for method in keys(operations) : "${upper(method)} ${path}"
      if contains(["get", "post", "put", "patch", "delete"], method)
    ]
  ]))
}

module "entry" {
  source = "../../../modules/private-http-api"

  name                    = "process-platform-local-access"
  routes                  = local.routes
  vpc_link_id             = local.contract["platform/private-vpc-link/id"]
  load_balancer_arn       = local.contract["platform/private-alb/arn"]
  listener_port           = local.listener_port
  listener_protocol       = var.listener_protocol
  certificate_arn         = local.contract["platform/alb/certificate-arn"]
  certificate_server_name = "localhost"
  target_group_arn        = module.service.target_group_arn
  traffic_target          = var.traffic_target
  lambda_function_arn     = local.contract["access/function/arn"]
  log_retention_days      = 7
  rewrite_request_path    = var.rewrite_request_path

  integration_timeout_milliseconds = local.request_timeout_milliseconds

  tags = local.tags
}

# NOTE: o endereço que os outros serviços leem no deploy deles; ele não muda
# quando o tráfego troca entre o ECS e a Lambda, e só é publicado com o serviço
# estável e com as permissões dele, para ninguém ler um endereço que ainda não
# atende.
module "contract" {
  source = "../../../modules/ssm-contract"

  depends_on = [module.service, aws_iam_role_policy.task]

  stage  = "local"
  region = var.region
  layer  = "L4"

  parameters = {
    "access/api/base-url" = "${local.floci_from_host}/_aws/execute-api/${module.entry.api_id}/$default"
    "access/api/id"       = module.entry.api_id
  }

  tags = local.tags
}
