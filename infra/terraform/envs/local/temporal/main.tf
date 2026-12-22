locals {
  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "services"
    managed-by = "terraform"
  }

  ssm_prefix = "/process-platform/local/${var.region}"

  required_parameters = toset([
    "platform/public-subnets/ids",
    "platform/temporal-security-group/id",
    "platform/ecs-cluster/arn",
    "platform/service-discovery-namespace/id",
    "platform/service-discovery-namespace/name",
    "temporal-server/ecr-repository/url",
    "temporal-server/ecr-repository/arn",
    "temporal-admin-tools/ecr-repository/url",
    "temporal-admin-tools/ecr-repository/arn",
    "temporal/database/address",
    "temporal/database/port",
    "temporal/database/username",
    "temporal/database/secret-arn",
  ])
}

# WHY: o SSM é a única interface com a plataforma e os dados (ADR 0004 e ADR
# 0009), e o plan falha listando tudo o que falta, em vez de falhar no meio do
# apply.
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
        "Contrato SSM incompleto em %s. Faltam: %s. Aplique o infra-local-platform e o infra-local-data.",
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

  # NOTE: a tag do espelho é a de origem com os 12 primeiros caracteres do
  # digest, a mesma regra do tools/container/image.sh mirror-floci.
  server_tag      = join("-", regex("^[^@]+:([^:@]+)@sha256:([a-f0-9]{12})", var.server_image))
  admin_tools_tag = join("-", regex("^[^@]+:([^:@]+)@sha256:([a-f0-9]{12})", var.admin_tools_image))
}

# Servidor do Temporal (ADR 0029), no L4, antes dos workers do env services,
# que leem o endereço publicado aqui. As imagens são o espelho das oficiais no
# ECR do Floci, publicado antes do apply (scripts/push-images-floci.sh).
#
# NOTE: o dynamic config repete o que o `temporal server start-dev` liga (CLI
# 1.10.1), o servidor que os workers e os smokes usavam antes; são valores de
# desenvolvimento, para o ambiente local.
module "temporal" {
  source = "../../../modules/temporal-server"

  cluster_arn        = local.contract["platform/ecs-cluster/arn"]
  subnet_ids         = split(",", local.contract["platform/public-subnets/ids"])
  security_group_ids = [local.contract["platform/temporal-security-group/id"]]
  assign_public_ip   = true

  server_image      = "${local.contract["temporal-server/ecr-repository/url"]}:${local.server_tag}"
  admin_tools_image = "${local.contract["temporal-admin-tools/ecr-repository/url"]}:${local.admin_tools_tag}"
  ecr_repository_arns = [
    local.contract["temporal-server/ecr-repository/arn"],
    local.contract["temporal-admin-tools/ecr-repository/arn"],
  ]

  database = {
    address             = local.contract["temporal/database/address"]
    port                = tonumber(local.contract["temporal/database/port"])
    username            = local.contract["temporal/database/username"]
    password_secret_arn = local.contract["temporal/database/secret-arn"]
  }

  service_discovery_namespace = {
    id   = local.contract["platform/service-discovery-namespace/id"]
    name = local.contract["platform/service-discovery-namespace/name"]
  }

  temporal_namespace = var.temporal_namespace
  search_attributes  = { workspaceId = "Keyword" }
  log_retention_days = 7

  # WORKAROUND(floci-2.6.0): a tarefa só entra na rede da VPC depois de todos os
  # containers partirem, e o `dependsOn` que espera o banco nunca termina; na
  # AWS, o padrão (depends_on).
  start_order = "retry"

  dynamic_config = {
    "system.forceSearchAttributesCacheRefreshOnRead" = true
    "system.forceNexusEndpointRefreshOnRead"         = true
    "frontend.persistenceMaxQPS"                     = 10000
    "history.persistenceMaxQPS"                      = 45000
    "history.hostLevelCacheMaxSize"                  = 8096
    "frontend.namespaceRPS.visibility"               = 100
  }
}

# NOTE: o contrato do servidor (L4); os workers do env services leem daqui.
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L4"

  parameters = {
    "temporal/frontend/address" = module.temporal.address
    "temporal/namespace/name"   = var.temporal_namespace
  }
}
