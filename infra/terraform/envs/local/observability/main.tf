locals {
  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "services"
    managed-by = "terraform"
  }

  ssm_prefix = "/process-platform/local/${var.region}"

  required_parameters = toset([
    "platform/vpc/id",
    "platform/public-subnets/ids",
    "platform/observability-security-group/id",
    "platform/ecs-cluster/arn",
    "platform/alb/https-listener-arn",
    "platform/service-discovery-namespace/id",
    "platform/service-discovery-namespace/name",
    "otel-collector/ecr-repository/url",
    "otel-collector/ecr-repository/arn",
    "tempo/ecr-repository/url",
    "tempo/ecr-repository/arn",
    "loki/ecr-repository/url",
    "loki/ecr-repository/arn",
    "prometheus/ecr-repository/url",
    "prometheus/ecr-repository/arn",
    "grafana/ecr-repository/url",
    "grafana/ecr-repository/arn",
  ])
}

# WHY: o SSM é a única interface com a plataforma (ADR 0004 e ADR 0009), e o
# plan falha listando tudo o que falta, em vez de falhar no meio do apply.
data "aws_ssm_parameters_by_path" "contract" {
  path      = local.ssm_prefix
  recursive = true

  lifecycle {
    postcondition {
      condition = length(setsubtract(
        local.required_parameters,
        [for name in self.names : trimprefix(name, "${local.ssm_prefix}/")],
      )) == 0
      error_message = format(
        "Contrato SSM incompleto em %s. Faltam: %s. Aplique o infra-local-platform.",
        local.ssm_prefix,
        join(", ", sort(setsubtract(
          local.required_parameters,
          [for name in self.names : trimprefix(name, "${local.ssm_prefix}/")],
        ))),
      )
    }
  }
}

locals {
  # NOTE: o provider marca values como sensível por cobrir SecureString; a marca
  # sai só das chaves que este env usa, todas String com identificadores.
  contract = {
    for index, name in data.aws_ssm_parameters_by_path.contract.names :
    trimprefix(name, "${local.ssm_prefix}/") => nonsensitive(data.aws_ssm_parameters_by_path.contract.values[index])
    if contains(local.required_parameters, trimprefix(name, "${local.ssm_prefix}/"))
  }

  images = {
    "otel-collector" = var.collector_image
    "tempo"          = var.tempo_image
    "loki"           = var.loki_image
    "prometheus"     = var.prometheus_image
    "grafana"        = var.grafana_image
  }

  # NOTE: a tag do espelho é a de origem com os 12 primeiros caracteres do
  # digest, a mesma regra do tools/container/image.sh mirror-floci.
  mirrored = {
    for name, image in local.images :
    name => "${local.contract["${name}/ecr-repository/url"]}:${join("-", regex("^[^@]+:([^:@]+)@sha256:([a-f0-9]{12})", image))}"
  }
}

# Pilha local de observabilidade (ADR 0051), no L4 e fora do provisionamento
# padrão. As imagens são o espelho das oficiais no ECR do Floci, publicado antes
# do apply (scripts/push-images-floci.sh).
module "observability" {
  source = "../../../modules/observability-stack"

  cluster_arn        = local.contract["platform/ecs-cluster/arn"]
  vpc_id             = local.contract["platform/vpc/id"]
  subnet_ids         = split(",", local.contract["platform/public-subnets/ids"])
  security_group_ids = [local.contract["platform/observability-security-group/id"]]
  assign_public_ip   = true
  listener_arn       = local.contract["platform/alb/https-listener-arn"]

  images = {
    collector  = local.mirrored["otel-collector"]
    tempo      = local.mirrored["tempo"]
    loki       = local.mirrored["loki"]
    prometheus = local.mirrored["prometheus"]
    grafana    = local.mirrored["grafana"]
  }
  ecr_repository_arns = [for name in keys(local.images) : local.contract["${name}/ecr-repository/arn"]]

  service_discovery_namespace = {
    id   = local.contract["platform/service-discovery-namespace/id"]
    name = local.contract["platform/service-discovery-namespace/name"]
  }

  grafana_root_url          = var.grafana_root_url
  trace_sampling_percentage = var.trace_sampling_percentage
  data_retention_days       = var.data_retention_days
  aws_endpoint_url          = var.collector_aws_endpoint_url
}

# NOTE: nenhum serviço pode depender deste endereço para subir: a pilha é
# opcional (ADR 0051).
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L4"

  parameters = {
    "observability/otlp/endpoint" = module.observability.otlp_endpoint
  }
}
