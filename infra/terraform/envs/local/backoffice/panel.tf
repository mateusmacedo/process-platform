locals {
  panel_record_prefix = "${local.ssm_prefix}/backoffice/panel-release/"

  # NOTE: opcional, fora do contrato exigido: quem grava é este env, no fim da
  # aplicação (panel_release_record), e na primeira ele ainda não existe.
  recorded_panel_release = {
    for index, name in data.aws_ssm_parameters_by_path.contract.names :
    trimprefix(name, local.panel_record_prefix) => nonsensitive(data.aws_ssm_parameters_by_path.contract.values[index])
    if startswith(name, local.panel_record_prefix)
  }

  panel_repository = {
    url  = local.contract["backoffice/ecr-repository/url"]
    arn  = local.contract["backoffice/ecr-repository/arn"]
    name = element(split(":repository/", local.contract["backoffice/ecr-repository/arn"]), 1)
  }

  # NOTE: a tag do espelho é a de origem com os 12 primeiros caracteres do
  # digest, a mesma regra do tools/container/image.sh mirror-floci.
  panel_dev_image_tag = join("-", regex("^[^@]+:([^:@]+)@sha256:([a-f0-9]{12})", var.panel_image))

  # WHY: no repositório ainda sem imagem, o provider devolve nulo, e não vazio.
  published_panel_images     = data.aws_ecr_images.panel.image_ids == null ? [] : data.aws_ecr_images.panel.image_ids
  published_panel_image_tags = [for image in local.published_panel_images : image.image_tag if image.image_tag != null]

  panel_in_production = module.panel_release.mode == "production"
  panel_health_path   = "/health/backoffice"
  panel_static_path   = "/app/apps/frontend/backoffice/.next/static"

  panel_environment = {
    APP_NAME  = "Backoffice"
    APP_STAGE = "local"
  }
}

data "aws_ecr_images" "panel" {
  repository_name = local.panel_repository.name
}

module "panel_release" {
  source = "../../../modules/panel-release"

  requested_mode       = var.panel_mode
  requested_image_tag  = var.panel_image_tag
  recorded             = local.recorded_panel_release
  published_image_tags = local.published_panel_image_tags
}

# NOTE: o painel compilado, a mesma imagem de todo ambiente (ADR 0050). O serviço
# nasce na primeira versão publicada e, no modo de desenvolvimento, fica com zero
# cópias: a troca de modo não apaga o serviço nem o log.
# WHY: duas cópias, afinidade e os arquivos da versão anterior ao lado dos da
# atual. Durante a troca, a página de uma versão pede arquivos que a outra não
# tem; sem as três coisas juntas, a prova da troca deixou pedidos sem resposta.
module "panel_production" {
  source = "../../../modules/service-ecs"
  count  = module.panel_release.image_tag == null ? 0 : 1

  name                  = "backoffice"
  cluster_arn           = local.contract["platform/ecs-cluster/arn"]
  vpc_id                = local.contract["platform/vpc/id"]
  subnet_ids            = local.subnet_ids
  security_group_ids    = [local.contract["platform/services-security-group/id"]]
  assign_public_ip      = true
  image                 = "${local.panel_repository.url}:${module.panel_release.image_tag}"
  ecr_repository_arn    = local.panel_repository.arn
  desired_count         = local.panel_in_production ? 2 : 0
  health_check_path     = local.panel_health_path
  health_check_matcher  = "200"
  stickiness_seconds    = 86400
  deregistration_delay  = 20
  wait_for_steady_state = true
  log_retention_days    = 7

  static_assets = {
    copy_command   = ["apps/frontend/backoffice/scripts/copy-static.mjs"]
    serve_path     = local.panel_static_path
    previous_image = module.panel_release.previous_image_tag == null ? null : "${local.panel_repository.url}:${module.panel_release.previous_image_tag}"
  }

  environment = merge(local.panel_environment, { APP_VERSION = module.panel_release.image_tag })

  tags = local.tags
}

# NOTE: o painel em `next dev` (ADR 0050), com o repositório do host montado e o
# hot reload; o Next roda direto, sem o nx, porque o nx montaria o grafo pelo
# @nx/gradle, que pede o JDK que a imagem do Node não tem.
# WHY: o health check pede um arquivo que só o painel tem, e só aceita 200. O
# Floci deixa no target group o IP da tarefa que caiu, outro serviço ganha o
# mesmo IP na mesma porta, e o 404 dele passava por painel saudável: metade das
# telas voltava "not found". O arquivo é estático e não compila tela.
module "panel_development" {
  source = "../../../modules/dev-server-ecs"

  name                 = "backoffice"
  running              = !local.panel_in_production
  cluster_arn          = local.contract["platform/ecs-cluster/arn"]
  vpc_id               = local.contract["platform/vpc/id"]
  subnet_ids           = local.subnet_ids
  security_group_ids   = [local.contract["platform/services-security-group/id"]]
  image                = "${local.contract["backoffice-dev/ecr-repository/url"]}:${local.panel_dev_image_tag}"
  ecr_repository_arn   = local.contract["backoffice-dev/ecr-repository/arn"]
  host_path            = var.workspace_root
  working_directory    = "apps/frontend/backoffice"
  user                 = var.host_user
  command              = ["node_modules/.bin/next", "dev", "--hostname", "0.0.0.0", "--port", "8080"]
  health_check_path    = "/favicon.ico"
  health_check_matcher = "200"

  environment = merge(local.panel_environment, { NEXT_TELEMETRY_DISABLED = "1" })

  tags = local.tags
}

moved {
  from = module.panel
  to   = module.panel_development
}

# NOTE: um modo por vez no mesmo endereço: a regra leva todo path que não é do
# BFF ao target group do modo ligado, e a origem do navegador é a
# mesma (backoffice/edge/base-url).
module "panel_route" {
  source = "../../../modules/service-route"

  listener_arn  = local.contract["platform/alb/panel-listener-arn"]
  priority      = 100
  path_patterns = ["/*"]
  target_groups = {
    ecs = {
      arn    = local.panel_in_production ? one(module.panel_production[*].target_group_arn) : module.panel_development.target_group_arn
      weight = 100
    }
  }

  tags = local.tags
}

# WHY: o ECS dá a troca por estável olhando as tarefas, e uma versão que cai e
# renasce passa por estável por um instante. Aqui quem confirma é a resposta que o
# navegador recebe; sem ela a aplicação falha, e o passo roda de novo na próxima.
# NOTE: o nome da borda responde com ela no ar ou não: sem ela, a regra do painel
# atende qualquer nome. Com ela, o endereço direto é recusado (env edge).
resource "terraform_data" "panel_answers" {
  triggers_replace = {
    mode      = module.panel_release.mode
    image_tag = module.panel_release.image_tag
  }

  provisioner "local-exec" {
    command = "bash ${path.module}/scripts/wait-for-panel.sh"

    environment = {
      PANEL_URL     = local.contract["backoffice/edge/base-url"]
      PANEL_VERSION = local.panel_in_production ? module.panel_release.image_tag : ""
    }
  }

  depends_on = [module.panel_production, module.panel_development, module.panel_route]
}

# WHY: o registro só muda depois que a versão responde. Se ela não sobe, a
# aplicação falha antes daqui, e a próxima ainda parte da versão que funciona.
module "panel_release_record" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L4"

  parameters = { for key, value in module.panel_release.record : "backoffice/panel-release/${key}" => value }

  depends_on = [terraform_data.panel_answers]
}

# NOTE: o que a borda (L5) precisa para encaminhar: os destinos do painel
# compilado e do BFF, e os caminhos que são do BFF.
module "edge_contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L4"

  parameters = merge(
    {
      "backoffice-bff/service-target-group/arn" = module.bff.target_group_arn
      "backoffice-bff/routes/path-patterns"     = join(",", local.bff_path_patterns)
    },
    { for arn in module.panel_production[*].target_group_arn : "backoffice/service-target-group/arn" => arn },
  )

  tags = local.tags
}
