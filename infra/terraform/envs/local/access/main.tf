locals {
  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "services"
    managed-by = "terraform"
  }

  name       = "access"
  ssm_prefix = "/process-platform/local/${var.region}"

  # NOTE: o endereço do Floci como o host e as Lambdas o veem, e como a rede dos
  # containers o vê; o emissor do token segue com o do contrato.
  floci_from_host       = "http://localhost:4566"
  floci_from_containers = "http://floci:4566"

  # WHY: porta só do access, e não a 8080 comum: o Floci deixa no target group o IP
  # da tarefa que caiu, e outro serviço que o herdasse passaria pela saúde.
  container_port = 8081
  listener_port  = 9401

  # NOTE: o prazo do pedido na API é menor que o da drenagem, para a tarefa que sai
  # terminar o que já recebeu.
  request_timeout_milliseconds = 29000
  drain_seconds                = 30

  required_parameters = toset([
    "platform/vpc/id",
    "platform/public-subnets/ids",
    "platform/ecs-cluster/arn",
    "platform/private-services-security-group/id",
    "platform/private-alb/arn",
    "platform/private-vpc-link/id",
    "platform/alb/certificate-arn",
    "platform/cognito-user-pool/id",
    "platform/cognito-user-pool/arn",
    "platform/cognito-user-pool/issuer",
    "backoffice/cognito-client/id",
    "run/cognito-client/id",
    "board/cognito-client/id",
    "integration/cognito-client/id",
    "assistance/cognito-client/id",
    "access/ecr-repository/url",
    "access/ecr-repository/arn",
    "access/table/name",
    "access/table/arn",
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
        "Contrato SSM incompleto em %s. Faltam: %s. Aplique o infra-local-platform e o infra-local-data (ordem de implantação).",
        local.ssm_prefix,
        join(", ", sort(setsubtract(
          local.required_parameters,
          [for name in self.names : trimprefix(name, "${local.ssm_prefix}/")],
        ))),
      )
    }
  }
}

# WHY: a tag sai da mesma regra do push (tools/container/image-tag.sh), então o
# apply roda sem argumento e nunca pede ao ECR uma tag que o docker:push-floci
# não publicou.
data "external" "image_tag" {
  count = var.image_tag == null ? 1 : 0

  program = [
    "bash", "-c", "printf '{\"tag\":\"%s\"}' \"$(bash \"$0\")\"",
    "${abspath(path.root)}/../../../../../tools/container/image-tag.sh",
  ]
}

locals {
  # NOTE: o provider marca values como sensível por cobrir SecureString; a marca
  # sai só das chaves que este env usa, todas String com identificadores.
  contract = {
    for index, name in data.aws_ssm_parameters_by_path.contract.names :
    trimprefix(name, "${local.ssm_prefix}/") => nonsensitive(data.aws_ssm_parameters_by_path.contract.values[index])
    if contains(local.required_parameters, trimprefix(name, "${local.ssm_prefix}/"))
  }

  # WHY: opcionais, fora do contrato exigido: sem o endereço do Collector (ADR
  # 0052), o serviço sobe sem traces nem medidas; sem o nível, o log é info.
  optional_parameters = {
    "observability/otlp/endpoint" = "OTEL_EXPORTER_OTLP_ENDPOINT"
    "access/config/log-level"     = "LOG_LEVEL"
  }

  optional_environment = {
    for index, name in data.aws_ssm_parameters_by_path.contract.names :
    local.optional_parameters[trimprefix(name, "${local.ssm_prefix}/")] => nonsensitive(data.aws_ssm_parameters_by_path.contract.values[index])
    if contains(keys(local.optional_parameters), trimprefix(name, "${local.ssm_prefix}/"))
  }

  image_tag = coalesce(var.image_tag, try(data.external.image_tag[0].result.tag, null))

  environment = merge(
    { LOG_LEVEL = "info" },
    local.optional_environment,
    {
      AWS_ENDPOINT_URL      = local.floci_from_containers
      AWS_REGION            = var.region
      AWS_ACCESS_KEY_ID     = "test"
      AWS_SECRET_ACCESS_KEY = "test"

      ACCESS_TABLE_NAME           = local.contract["access/table/name"]
      ACCESS_COGNITO_USER_POOL_ID = local.contract["platform/cognito-user-pool/id"]
      ACCESS_JWT_ISSUER           = local.contract["platform/cognito-user-pool/issuer"]
      ACCESS_JWT_CLIENT_ID        = local.contract["backoffice/cognito-client/id"]
      ACCESS_MACHINE_CLIENT_IDS = join(",", [
        for service in ["run", "board", "integration", "assistance"] : local.contract["${service}/cognito-client/id"]
      ])
      ACCESS_JWT_GROUPS_CLAIM_PATH = "\"cognito:groups\""
      ACCESS_JWT_CLIENT_CLAIM      = "client_id"
      ACCESS_JWT_TOKEN_USE_CLAIM   = "token_use"
      ACCESS_JWT_TOKEN_USE         = "access"
      ACCESS_OIDC_URL              = "${local.floci_from_containers}/${local.contract["platform/cognito-user-pool/id"]}"
    },
  )
}

# NOTE: a API de autorização no ECS (ADR 0066).
module "service" {
  source = "../../../modules/service-ecs"

  name               = local.name
  cluster_arn        = local.contract["platform/ecs-cluster/arn"]
  vpc_id             = local.contract["platform/vpc/id"]
  subnet_ids         = split(",", local.contract["platform/public-subnets/ids"])
  security_group_ids = [local.contract["platform/private-services-security-group/id"]]
  assign_public_ip   = true
  image              = "${local.contract["access/ecr-repository/url"]}:${local.image_tag}"
  ecr_repository_arn = local.contract["access/ecr-repository/arn"]
  container_port     = local.container_port
  health_check_path  = "/health/ready"

  health_check_grace_period = 60

  environment        = local.environment
  cpu                = 1024
  memory             = 2048
  autoscaling        = var.autoscaling
  log_retention_days = 7

  deregistration_delay  = local.drain_seconds
  wait_for_steady_state = true

  tags = local.tags
}

# WHY: só as ações que o access usa, e só na tabela e no diretório de pessoas dele.
data "aws_iam_policy_document" "task" {
  statement {
    sid = "ReadAndWriteTheTable"
    actions = [
      "dynamodb:GetItem",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:DeleteItem",
      "dynamodb:Query",
      "dynamodb:Scan",
    ]
    resources = [local.contract["access/table/arn"]]
  }

  statement {
    sid       = "QueryTheIndex"
    actions   = ["dynamodb:Query"]
    resources = ["${local.contract["access/table/arn"]}/index/gsi1"]
  }

  statement {
    sid = "AdministerPeople"
    actions = [
      "cognito-idp:AdminCreateUser",
      "cognito-idp:AdminGetUser",
      "cognito-idp:AdminDisableUser",
      "cognito-idp:AdminEnableUser",
      "cognito-idp:AdminUserGlobalSignOut",
      "cognito-idp:AdminAddUserToGroup",
      "cognito-idp:AdminRemoveUserFromGroup",
      "cognito-idp:ListUsersInGroup",
    ]
    resources = [local.contract["platform/cognito-user-pool/arn"]]
  }
}

resource "aws_iam_role_policy" "task" {
  name   = local.name
  role   = module.service.task_role_name
  policy = data.aws_iam_policy_document.task.json
}
