locals {
  name = "process-platform-local"

  tags = {
    app        = "process-platform"
    stage      = "local"
    layer      = "platform"
    managed-by = "terraform"
  }
}

# WORKAROUND(floci-2.6.0): sg_reference_account_id é a conta fixa do Floci; sem
# ela, a regra services_from_alb aparece alterada em todo plan.
module "network" {
  source = "../../../modules/network"

  name                    = local.name
  cidr_block              = var.vpc_cidr
  public_subnets          = var.public_subnets
  alb_listener_ports      = [443, 80, var.panel_https_port]
  sg_reference_account_id = "000000000000"
}

module "ecr" {
  source = "../../../modules/ecr"

  repositories = toset([for svc in var.container_services : "process-platform-${svc}"])
  force_delete = true
}

# NOTE: sem domínio no ambiente local, o certificado é autoassinado para
# `localhost` e para o nome da borda, e importado no ACM do Floci; numa conta real ele vem do ACM com
# validação por DNS. O smoke confia nele pela chave pública (output).
resource "tls_private_key" "alb" {
  algorithm   = "ECDSA"
  ecdsa_curve = "P256"
}

resource "tls_self_signed_cert" "alb" {
  private_key_pem       = tls_private_key.alb.private_key_pem
  dns_names             = ["localhost", var.backoffice_edge_host]
  validity_period_hours = 24 * 365
  early_renewal_hours   = 24 * 30
  allowed_uses          = ["digital_signature", "key_encipherment", "server_auth"]

  subject {
    common_name  = "localhost"
    organization = "process-platform"
  }
}

resource "aws_acm_certificate" "alb" {
  private_key      = tls_private_key.alb.private_key_pem
  certificate_body = tls_self_signed_cert.alb.cert_pem

  lifecycle {
    create_before_destroy = true
  }
}

module "alb" {
  source = "../../../modules/alb"

  name               = local.name
  subnet_ids         = module.network.public_subnet_ids
  security_group_ids = [module.network.alb_security_group_id]
  certificate_arn    = aws_acm_certificate.alb.arn

  additional_https_ports = [var.panel_https_port]

  # NOTE: o Floci é descartável; o destroy local precisa levar os logs junto.
  access_logs_force_destroy = true
}

resource "aws_ecs_cluster" "this" {
  name = local.name
}

# NOTE: os nomes dos serviços de container na VPC (Cloud Map), resolvidos pelo
# DNS da VPC; o servidor do Temporal registra as tarefas nele (ADR 0029).
# NOTE: o security group do servidor do Temporal é fundação de rede (L1), para o
# banco do L2 aceitar só ele (ADR 0009: o L2 lê o L1). O servidor aceita a 7233
# só dos serviços de container, os workers.
resource "aws_security_group" "temporal" {
  name        = "${local.name}-temporal"
  description = "Temporal server: gRPC frontend only from the container services"
  vpc_id      = module.network.vpc_id

  tags = { Name = "${local.name}-temporal" }
}

# WORKAROUND(floci-2.6.0): com skip_requesting_account_id, o provider lê a
# referência ao SG de origem como "<conta>/sg-..."; a conta fixa do Floci no
# formato lido evita a diferença em todo plan, como no módulo network.
resource "aws_vpc_security_group_ingress_rule" "temporal_from_services" {
  security_group_id            = aws_security_group.temporal.id
  description                  = "Temporal gRPC from the container services"
  ip_protocol                  = "tcp"
  from_port                    = 7233
  to_port                      = 7233
  referenced_security_group_id = "000000000000/${module.network.services_security_group_id}"
}

resource "aws_vpc_security_group_egress_rule" "temporal_all" {
  security_group_id = aws_security_group.temporal.id
  description       = "Database, image pulls and AWS APIs"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

# NOTE: o BFF em modo HTTP no ECS (ADR 0050) aceita só o balanceador, que leva a
# ele as rotas /auth, /access e /panel-api; a porta é a padrão dos serviços (PORT
# do service-ecs). A descrição ainda cita os serviços de container porque a AWS
# não deixa mudá-la: seria preciso recriar o grupo, que está em uso.
resource "aws_security_group" "backoffice_bff" {
  name        = "${local.name}-backoffice-bff"
  description = "Backoffice BFF in HTTP mode: only from the container services (the panel)"
  vpc_id      = module.network.vpc_id

  tags = { Name = "${local.name}-backoffice-bff" }
}

# WORKAROUND(floci-2.6.0): a mesma referência "<conta>/sg-..." da regra do
# Temporal acima.
resource "aws_vpc_security_group_ingress_rule" "backoffice_bff_from_alb" {
  security_group_id            = aws_security_group.backoffice_bff.id
  description                  = "BFF HTTP from the load balancer"
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
  referenced_security_group_id = "000000000000/${module.network.alb_security_group_id}"
}

resource "aws_vpc_security_group_egress_rule" "backoffice_bff_all" {
  security_group_id = aws_security_group.backoffice_bff.id
  description       = "Domain APIs, identity provider and AWS APIs"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

# NOTE: um security group para a pilha local de observabilidade (ADR 0051): o
# OTLP vem dos serviços de container e do BFF, o Grafana só do ALB, e os
# componentes falam entre si.
resource "aws_security_group" "observability" {
  name        = "${local.name}-observability"
  description = "Local observability stack: OTLP from the services, Grafana from the ALB"
  vpc_id      = module.network.vpc_id

  tags = { Name = "${local.name}-observability" }
}

# WORKAROUND(floci-2.6.0): a mesma referência "<conta>/sg-..." da regra do
# Temporal acima.
resource "aws_vpc_security_group_ingress_rule" "observability_otlp" {
  for_each = {
    services       = module.network.services_security_group_id
    backoffice_bff = aws_security_group.backoffice_bff.id

    private_services = aws_security_group.private_services.id
  }

  security_group_id            = aws_security_group.observability.id
  description                  = "OTLP over HTTP from ${each.key}"
  ip_protocol                  = "tcp"
  from_port                    = 4318
  to_port                      = 4318
  referenced_security_group_id = "000000000000/${each.value}"
}

# NOTE: a porta do Loki fica abaixo da faixa interna da pilha, por isso a regra
# própria.
resource "aws_vpc_security_group_ingress_rule" "observability_loki" {
  security_group_id            = aws_security_group.observability.id
  description                  = "Loki traffic inside the observability stack"
  ip_protocol                  = "tcp"
  from_port                    = 3100
  to_port                      = 3100
  referenced_security_group_id = "000000000000/${aws_security_group.observability.id}"
}

resource "aws_vpc_security_group_ingress_rule" "observability_prometheus" {
  security_group_id            = aws_security_group.observability.id
  description                  = "Prometheus traffic inside the observability stack"
  ip_protocol                  = "tcp"
  from_port                    = 9090
  to_port                      = 9090
  referenced_security_group_id = "000000000000/${aws_security_group.observability.id}"
}

resource "aws_vpc_security_group_ingress_rule" "observability_grafana_from_alb" {
  security_group_id            = aws_security_group.observability.id
  description                  = "Grafana traffic and health checks from the ALB"
  ip_protocol                  = "tcp"
  from_port                    = 3000
  to_port                      = 3000
  referenced_security_group_id = "000000000000/${module.network.alb_security_group_id}"
}

resource "aws_vpc_security_group_ingress_rule" "observability_internal" {
  security_group_id            = aws_security_group.observability.id
  description                  = "Collector, Tempo and Grafana among themselves"
  ip_protocol                  = "tcp"
  from_port                    = 3200
  to_port                      = 4318
  referenced_security_group_id = "000000000000/${aws_security_group.observability.id}"
}

resource "aws_vpc_security_group_egress_rule" "observability_all" {
  security_group_id = aws_security_group.observability.id
  description       = "Image pulls and AWS APIs"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

resource "aws_service_discovery_private_dns_namespace" "this" {
  name        = var.service_discovery_namespace
  description = "Nomes dos serviços de container na VPC ${local.name}."
  vpc         = module.network.vpc_id
}

data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

# NOTE: as identidades de envio do SES são fundação da conta (ADR 0004). O
# remetente é um só, o da plataforma (ses_sender_address); o curinga cobre a
# identidade que o SES confere (o endereço ou o domínio dele), e a role de quem
# envia fica presa ao remetente pela condição ses:FromAddress (ADR 0044).
locals {
  ses_identities_arn = "arn:${data.aws_partition.current.partition}:ses:${var.region}:${data.aws_caller_identity.current.account_id}:identity/*"
}

# NOTE: o contrato da plataforma (L1); o env services lê só daqui (ADR 0004).
# O `oauth-base-url` é a base do `/oauth2/token`, de onde os clients de máquina
# tiram o token: no Floci é o próprio endpoint (o módulo não publica o domínio
# quando o emissor é o do Floci); numa conta real vem do domínio do user pool.
module "contract" {
  source = "../../../modules/ssm-contract"

  stage  = "local"
  region = var.region
  layer  = "L1"

  parameters = merge(
    {
      "platform/vpc/id"                  = module.network.vpc_id
      "platform/vpc/cidr"                = module.network.vpc_cidr_block
      "platform/public-subnets/ids"      = join(",", module.network.public_subnet_ids)
      "platform/alb/arn"                 = module.alb.arn
      "platform/alb/dns-name"            = module.alb.dns_name
      "platform/alb/https-listener-arn"  = module.alb.https_listener_arn
      "platform/alb/https-listener-port" = tostring(module.alb.https_listener_port)
      "platform/alb/panel-listener-arn"  = module.alb.additional_https_listener_arns[tostring(var.panel_https_port)]
      "platform/alb/panel-listener-port" = tostring(var.panel_https_port)
      "platform/alb/certificate-arn"     = aws_acm_certificate.alb.arn
      "platform/alb-security-group/id"   = module.network.alb_security_group_id
      "platform/private-alb/arn"         = module.private_alb.arn
      "platform/private-vpc-link/id"     = aws_apigatewayv2_vpc_link.private.id

      "platform/private-services-security-group/id" = aws_security_group.private_services.id

      "platform/services-security-group/id"       = module.network.services_security_group_id
      "platform/temporal-security-group/id"       = aws_security_group.temporal.id
      "platform/backoffice-bff-security-group/id" = aws_security_group.backoffice_bff.id
      "platform/observability-security-group/id"  = aws_security_group.observability.id
      "platform/ecs-cluster/name"                 = aws_ecs_cluster.this.name
      "platform/ecs-cluster/arn"                  = aws_ecs_cluster.this.arn
      "platform/service-discovery-namespace/id"   = aws_service_discovery_private_dns_namespace.this.id
      "platform/service-discovery-namespace/arn"  = aws_service_discovery_private_dns_namespace.this.arn
      "platform/service-discovery-namespace/name" = aws_service_discovery_private_dns_namespace.this.name
      "platform/cognito-user-pool/id"             = module.identity.user_pool_id
      "platform/cognito-user-pool/arn"            = module.identity.user_pool_arn
      "platform/cognito-user-pool/issuer"         = module.identity.issuer
      "platform/cognito-user-pool/jwks-uri"       = module.identity.jwks_uri
      "platform/cognito-user-pool/oauth-base-url" = coalesce(module.identity.oauth_base_url, "${var.endpoint}/cognito-idp")

      "platform/cognito-user-pool/account-email-domain"         = var.account_email_domain
      "platform/cognito-user-pool/password-min-length"          = tostring(module.identity.password_min_length)
      "platform/cognito-user-pool/password-required-characters" = join(",", module.identity.password_required_characters)

      "backoffice/panel/base-url"                 = var.backoffice_url
      "backoffice/edge/domain-name"               = var.backoffice_edge_host
      "backoffice/edge/base-url"                  = "https://${var.backoffice_edge_host}:${var.panel_https_port}"
      "backoffice/cognito-client/id"              = module.identity.client_ids["backoffice"]
      "backoffice/cognito-client/secret-arn"      = aws_secretsmanager_secret.backoffice_cognito_client.arn
      "run/cognito-client/id"                     = module.identity.machine_client_ids["run"]
      "run/cognito-client/secret-arn"             = aws_secretsmanager_secret.run_cognito_client.arn
      "run/field-check-client/id"                 = module.identity.machine_client_ids["run-field-check"]
      "run/field-check-client/secret-arn"         = aws_secretsmanager_secret.run_field_check_client.arn
      "task/cognito-client/id"                    = module.identity.machine_client_ids["task"]
      "task/cognito-client/secret-arn"            = aws_secretsmanager_secret.task_cognito_client.arn
      "activity-worker/cognito-client/id"         = module.identity.machine_client_ids["activity-worker"]
      "activity-worker/cognito-client/secret-arn" = aws_secretsmanager_secret.activity_worker_cognito_client.arn
      "board/cognito-client/id"                   = module.identity.machine_client_ids["board"]
      "board/cognito-client/secret-arn"           = aws_secretsmanager_secret.board_cognito_client.arn
      "integration/cognito-client/id"             = module.identity.machine_client_ids["integration"]
      "integration/cognito-client/secret-arn"     = aws_secretsmanager_secret.integration_cognito_client.arn
      "assistance/cognito-client/id"              = module.identity.machine_client_ids["assistance"]
      "assistance/cognito-client/secret-arn"      = aws_secretsmanager_secret.assistance_cognito_client.arn
      "platform/ses-identities/arn"               = local.ses_identities_arn
      "platform/ses/sender-address"               = var.ses_sender_address
    },
    merge([
      for svc in var.container_services : {
        "${svc}/ecr-repository/name" = module.ecr.repositories["process-platform-${svc}"].name
        "${svc}/ecr-repository/arn"  = module.ecr.repositories["process-platform-${svc}"].arn
        "${svc}/ecr-repository/url"  = module.ecr.repositories["process-platform-${svc}"].url
      }
    ]...),
    var.enable_eks ? {
      "platform/eks-cluster/name"        = aws_eks_cluster.this[0].name
      "platform/eks-deployer/secret-arn" = aws_secretsmanager_secret.eks_deployer[0].arn
    } : {},
  )
}
