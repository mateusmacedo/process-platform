locals {
  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "edge"
    managed-by = "terraform"
  }

  ssm_prefix = "/process-platform/local/${var.region}"

  required_parameters = toset([
    "platform/vpc/id",
    "platform/alb/arn",
    "platform/alb/certificate-arn",
    "platform/alb/panel-listener-arn",
    "platform/alb-security-group/id",
    "backoffice/edge/domain-name",
    "backoffice/edge/base-url",
    "backoffice/static-bucket/domain-name",
    "backoffice/panel-release/mode",
    "backoffice/service-target-group/arn",
    "backoffice-bff/service-target-group/arn",
    "backoffice-bff/routes/path-patterns",
  ])
}

# WHY: o SSM é a única interface com as camadas de baixo (ADR 0004 e ADR 0009), e
# o plan falha listando tudo o que falta, em vez de falhar no meio do apply.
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
        "Contrato SSM incompleto em %s. Faltam: %s. Aplique o infra-local-platform e o infra-local-data e publique o painel compilado (pnpm nx docker:run backoffice).",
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

  origin_verify_header = "X-Origin-Verify"

  # WHY: cada arquivo ou pasta da raiz de `public` vira um caminho da borda. O
  # arquivo novo passa a sair do bucket sem ninguém lembrar desta lista. O arquivo
  # ou a pasta com ponto na frente (`.gitkeep`) é do repositório e não é publicado.
  public_files = [
    for file in fileset("${path.module}/../../../../../apps/frontend/backoffice/public", "**") :
    file if !can(regex("(^|/)[.]", file))
  ]
  public_paths = distinct([
    for file in local.public_files :
    length(split("/", file)) > 1 ? "/${split("/", file)[0]}/*" : "/${file}"
  ])

  refusal = jsonencode({ message = "O painel atende pela borda, em ${local.contract["backoffice/edge/base-url"]}" })
}

# WHY: o segredo fica no state e nos dois recursos que o usam; ninguém mais o lê.
resource "random_password" "origin_verify" {
  for_each = toset(var.origin_verify_versions)

  length  = 48
  special = false
}

module "distribution" {
  source = "../../../modules/edge-distribution"

  name            = "process-platform-local-panel"
  domain_name     = local.contract["backoffice/edge/domain-name"]
  certificate_arn = local.contract["platform/alb/certificate-arn"]

  origin = {
    domain_name = var.origin_domain_name
    port        = var.origin_port
    protocol    = var.origin_protocol
  }

  origin_verify_header = {
    name  = local.origin_verify_header
    value = random_password.origin_verify[var.origin_verify_versions[0]].result
  }

  static_bucket_domain_name = local.contract["backoffice/static-bucket/domain-name"]
  static_paths              = concat(["/_next/static/*"], local.public_paths)

  # NOTE: o Floci é descartável; o destroy local leva os logs junto.
  access_logs_force_destroy = true
}

# NOTE: o que a limpeza do cache e o modo de desenvolvimento conferem para saber
# se a borda está no ar.
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L5"

  parameters = {
    "backoffice/edge-distribution/id"          = module.distribution.id
    "backoffice/edge-distribution/domain-name" = module.distribution.domain_name
  }
}
