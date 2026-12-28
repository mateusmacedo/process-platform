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
  # segundo, e devolve ao navegador o primeiro (o emissor e o logout).
  floci_from_host       = "http://localhost:4566"
  floci_from_containers = "http://floci:4566"

  required_parameters = toset([
    "platform/vpc/id",
    "platform/public-subnets/ids",
    "platform/services-security-group/id",
    "platform/backoffice-bff-security-group/id",
    "platform/ecs-cluster/arn",
    "platform/alb/panel-listener-arn",
    "platform/service-discovery-namespace/id",
    "platform/service-discovery-namespace/name",
    "platform/cognito-user-pool/id",
    "platform/cognito-user-pool/arn",
    "platform/cognito-user-pool/issuer",
    "platform/cognito-user-pool/oauth-base-url",
    "platform/cognito-user-pool/account-email-domain",
    "platform/cognito-user-pool/password-min-length",
    "platform/cognito-user-pool/password-required-characters",
    "backoffice/panel/base-url",
    "backoffice/cognito-client/id",
    "backoffice/cognito-client/secret-arn",
    "backoffice-bff/ecr-repository/url",
    "backoffice-bff/ecr-repository/arn",
    "backoffice-dev/ecr-repository/url",
    "backoffice-dev/ecr-repository/arn",
    "access/api/base-url",
    "board/api/base-url",
    "process/api/base-url",
    "run/api/base-url",
    "task/api/base-url",
    "integration/api/base-url",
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

  image_tag      = coalesce(var.image_tag, try(data.external.image_tag[0].result.tag, null))
  oauth_base_url = local.contract["platform/cognito-user-pool/oauth-base-url"]

  # NOTE: a tag do espelho é a de origem com os 12 primeiros caracteres do
  # digest, a mesma regra do tools/container/image.sh mirror-floci.
  panel_image_tag = join("-", regex("^[^@]+:([^:@]+)@sha256:([a-f0-9]{12})", var.panel_image))

  namespace = {
    id   = local.contract["platform/service-discovery-namespace/id"]
    name = local.contract["platform/service-discovery-namespace/name"]
  }

  subnet_ids = split(",", local.contract["platform/public-subnets/ids"])

  bff_environment = merge(
    local.optional_environment,
    {
      AWS_ENDPOINT_URL          = local.floci_from_containers
      AWS_REGION                = var.region
      AWS_ACCESS_KEY_ID         = "test"
      AWS_SECRET_ACCESS_KEY     = "test"
      PUBLIC_BASE_URL           = local.contract["backoffice/panel/base-url"]
      OIDC_ISSUER               = local.contract["platform/cognito-user-pool/issuer"]
      OIDC_CLIENT_ID            = local.contract["backoffice/cognito-client/id"]
      OIDC_CLIENT_SECRET_ARN    = local.contract["backoffice/cognito-client/secret-arn"]
      OIDC_LOGOUT_URL           = "${local.oauth_base_url}/logout"
      OIDC_REVOCATION_URL       = "${replace(local.oauth_base_url, local.floci_from_host, local.floci_from_containers)}/oauth2/revoke"
      OIDC_BACKCHANNEL_BASE_URL = local.floci_from_containers

      SIGN_IN_MODE                 = var.sign_in_mode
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
      } :
      variable => replace(local.contract["${service}/api/base-url"], local.floci_from_host, local.floci_from_containers)
    },
  )
}

# NOTE: o BFF em modo HTTP (ADR 0050), o mesmo binário da Lambda, porque a
# Lambda não serve /access/* nem o canal de tempo real (ADR 0045). Sem ALB: só o
# painel o chama, pelo nome no Cloud Map.
module "bff" {
  source = "../../../modules/service-ecs"

  name                        = "backoffice-bff"
  cluster_arn                 = local.contract["platform/ecs-cluster/arn"]
  vpc_id                      = local.contract["platform/vpc/id"]
  subnet_ids                  = local.subnet_ids
  security_group_ids          = [local.contract["platform/backoffice-bff-security-group/id"]]
  assign_public_ip            = true
  image                       = "${local.contract["backoffice-bff/ecr-repository/url"]}:${local.image_tag}"
  ecr_repository_arn          = local.contract["backoffice-bff/ecr-repository/arn"]
  load_balancer_enabled       = false
  service_discovery_namespace = local.namespace
  environment                 = local.bff_environment
  log_retention_days          = 7

  tags = local.tags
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

# NOTE: o painel em `next dev` (ADR 0050), com o repositório do host montado e o
# hot reload; o Next roda direto, sem o nx, porque o nx montaria o grafo pelo
# @nx/gradle, que pede o JDK que a imagem do Node não tem.
# WHY: o health check pede um arquivo que só o painel tem, e só aceita 200. O
# Floci deixa no target group o IP da tarefa que caiu, outro serviço ganha o
# mesmo IP na mesma porta, e o 404 dele passava por painel saudável: metade das
# telas voltava "not found". O arquivo é estático e não compila tela.
module "panel" {
  source = "../../../modules/dev-server-ecs"

  name                 = "backoffice"
  cluster_arn          = local.contract["platform/ecs-cluster/arn"]
  vpc_id               = local.contract["platform/vpc/id"]
  subnet_ids           = local.subnet_ids
  security_group_ids   = [local.contract["platform/services-security-group/id"]]
  image                = "${local.contract["backoffice-dev/ecr-repository/url"]}:${local.panel_image_tag}"
  ecr_repository_arn   = local.contract["backoffice-dev/ecr-repository/arn"]
  host_path            = var.workspace_root
  working_directory    = "apps/frontend/backoffice"
  user                 = var.host_user
  command              = ["node_modules/.bin/next", "dev", "--hostname", "0.0.0.0", "--port", "8080"]
  health_check_path    = "/favicon.ico"
  health_check_matcher = "200"

  environment = {
    BFF_URL                 = "http://${module.bff.service_discovery_address}"
    NEXT_PUBLIC_APP_NAME    = "Backoffice"
    NEXT_PUBLIC_STAGE       = "local"
    NEXT_TELEMETRY_DISABLED = "1"
  }

  tags = local.tags
}

# NOTE: o listener HTTPS do painel (L1) é só dele: a regra leva todo path ao
# target group, e a origem do navegador é o backoffice/panel/base-url.
module "panel_route" {
  source = "../../../modules/service-route"

  listener_arn  = local.contract["platform/alb/panel-listener-arn"]
  priority      = 100
  path_patterns = ["/*"]
  target_groups = { ecs = { arn = module.panel.target_group_arn, weight = 100 } }

  tags = local.tags
}

# NOTE: o contrato do BFF em modo HTTP (L4), para quem precisar do endereço dele
# na rede dos containers.
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L4"

  parameters = {
    "backoffice-bff/http/address" = module.bff.service_discovery_address
  }
}
