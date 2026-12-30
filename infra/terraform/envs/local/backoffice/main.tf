locals {
  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "services"
    managed-by = "terraform"
  }

  ssm_prefix = "/process-platform/local/${var.region}"

  # NOTE: o endereço do Floci como o host e o navegador o veem, e como a rede dos
  # containers o vê: o BFF chama as APIs, o provedor e o Secrets Manager pelo
  # segundo; o emissor do token segue com o primeiro.
  floci_from_host       = "http://localhost:4566"
  floci_from_containers = "http://floci:4566"

  required_parameters = toset([
    "platform/vpc/id",
    "platform/public-subnets/ids",
    "platform/services-security-group/id",
    "platform/backoffice-bff-security-group/id",
    "platform/ecs-cluster/arn",
    "platform/alb/panel-listener-arn",
    "platform/cognito-user-pool/id",
    "platform/cognito-user-pool/arn",
    "platform/cognito-user-pool/issuer",
    "platform/cognito-user-pool/account-email-domain",
    "platform/cognito-user-pool/password-min-length",
    "platform/cognito-user-pool/password-required-characters",
    "backoffice/edge/base-url",
    "backoffice/cognito-client/id",
    "backoffice/cognito-client/secret-arn",
    "backoffice-bff/ecr-repository/url",
    "backoffice-bff/ecr-repository/arn",
    "backoffice/ecr-repository/url",
    "backoffice/ecr-repository/arn",
    "backoffice-dev/ecr-repository/url",
    "backoffice-dev/ecr-repository/arn",
    "access/api/base-url",
    "board/api/base-url",
    "process/api/base-url",
    "run/api/base-url",
    "task/api/base-url",
    "integration/api/base-url",
    "assistance/api/base-url",
  ])
}

# WHY: o SSM é a única interface com a plataforma e com as APIs (ADR 0004 e ADR
# 0009), e o plan falha listando tudo o que falta, em vez de falhar no meio do
# apply. As APIs vêm dos deploys do Serverless: este env roda depois deles.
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
        "Contrato SSM incompleto em %s. Faltam: %s. Aplique o infra-local-platform e implante as APIs (ordem de implantação).",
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

  # WHY: opcional, fora do contrato exigido (ADR 0052): a pilha de observabilidade
  # pode não estar aplicada, e sem o parâmetro o BFF sobe sem tracing.
  optional_environment = {
    for index, name in data.aws_ssm_parameters_by_path.contract.names :
    "OTEL_EXPORTER_OTLP_ENDPOINT" => nonsensitive(data.aws_ssm_parameters_by_path.contract.values[index])
    if name == "${local.ssm_prefix}/observability/otlp/endpoint"
  }

  image_tag = coalesce(var.image_tag, try(data.external.image_tag[0].result.tag, null))

  subnet_ids = split(",", local.contract["platform/public-subnets/ids"])

  bff_path_patterns = ["/auth/*", "/access/*", "/panel-api/*"]

  bff_environment = merge(
    local.optional_environment,
    {
      AWS_ENDPOINT_URL          = local.floci_from_containers
      AWS_REGION                = var.region
      AWS_ACCESS_KEY_ID         = "test"
      AWS_SECRET_ACCESS_KEY     = "test"
      PUBLIC_BASE_URL           = local.contract["backoffice/edge/base-url"]
      OIDC_ISSUER               = local.contract["platform/cognito-user-pool/issuer"]
      OIDC_CLIENT_ID            = local.contract["backoffice/cognito-client/id"]
      OIDC_CLIENT_SECRET_ARN    = local.contract["backoffice/cognito-client/secret-arn"]
      OIDC_BACKCHANNEL_BASE_URL = local.floci_from_containers

      COGNITO_USER_POOL_ID         = local.contract["platform/cognito-user-pool/id"]
      ACCOUNT_EMAIL_DOMAIN         = local.contract["platform/cognito-user-pool/account-email-domain"]
      PASSWORD_MIN_LENGTH          = local.contract["platform/cognito-user-pool/password-min-length"]
      PASSWORD_REQUIRED_CHARACTERS = local.contract["platform/cognito-user-pool/password-required-characters"]
    },
    {
      for variable, service in {
        ACCESS_BASE_URL      = "access"
        BOARD_BASE_URL       = "board"
        PROCESS_BASE_URL     = "process"
        RUN_BASE_URL         = "run"
        TASK_BASE_URL        = "task"
        INTEGRATION_BASE_URL = "integration"
        ASSISTANCE_BASE_URL  = "assistance"
      } :
      variable => replace(local.contract["${service}/api/base-url"], local.floci_from_host, local.floci_from_containers)
    },
  )
}

# NOTE: o BFF em modo HTTP (ADR 0050), o mesmo binário da Lambda, porque a
# Lambda não serve /access/* nem o canal de tempo real (ADR 0045).
# WHY: a saúde é pedida pelo caminho com o nome do serviço. O painel e os
# workers também respondem em /health na 8080, e o Floci deixa no target group o
# IP da tarefa que caiu: com o caminho comum, outro serviço passaria por BFF.
module "bff" {
  source = "../../../modules/service-ecs"

  name               = "backoffice-bff"
  cluster_arn        = local.contract["platform/ecs-cluster/arn"]
  vpc_id             = local.contract["platform/vpc/id"]
  subnet_ids         = local.subnet_ids
  security_group_ids = [local.contract["platform/backoffice-bff-security-group/id"]]
  assign_public_ip   = true
  image              = "${local.contract["backoffice-bff/ecr-repository/url"]}:${local.image_tag}"
  ecr_repository_arn = local.contract["backoffice-bff/ecr-repository/arn"]
  health_check_path  = "/health/backoffice-bff"
  environment        = local.bff_environment
  autoscaling        = var.bff_autoscaling
  log_retention_days = 7

  wait_for_steady_state = true

  tags = local.tags
}

# WHY: com a escala automática, o módulo usa outro recurso para o serviço; sem o
# movimento, o BFF seria apagado e criado de novo, e o painel ficaria fora.
moved {
  from = module.bff.aws_ecs_service.this[0]
  to   = module.bff.aws_ecs_service.autoscaled[0]
}

data "aws_iam_policy_document" "bff_task" {
  statement {
    sid       = "ReadOidcClientSecret"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [local.contract["backoffice/cognito-client/secret-arn"]]
  }

  statement {
    sid = "SignInWithPassword"
    actions = [
      "cognito-idp:AdminInitiateAuth",
      "cognito-idp:AdminRespondToAuthChallenge",
      "cognito-idp:AdminUserGlobalSignOut",
    ]
    resources = [local.contract["platform/cognito-user-pool/arn"]]
  }
}

resource "aws_iam_role_policy" "bff_task" {
  name   = "backoffice-bff"
  role   = module.bff.task_role_name
  policy = data.aws_iam_policy_document.bff_task.json
}

# NOTE: as rotas do BFF saem direto do listener do painel, na mesma origem, nos
# dois modos do painel (ADR 0023). A prioridade vem antes da regra do painel, que
# pega todo o resto.
module "bff_route" {
  source = "../../../modules/service-route"

  listener_arn  = local.contract["platform/alb/panel-listener-arn"]
  priority      = 10
  path_patterns = local.bff_path_patterns
  target_groups = { ecs = { arn = module.bff.target_group_arn, weight = 100 } }

  tags = local.tags
}
