# WHY: a distribuição entra por um listener só dela, que recusa tudo o que não
# traz o cabeçalho. Assim as regras do painel e do BFF (L4) ficam como estão, e
# remover a borda devolve o endereço direto sem mexer em outra camada.
# WORKAROUND(floci-2.7.0): em HTTP, porque o CloudFront do Floci só confia nas
# autoridades públicas e recusa o certificado local. O trecho não sai do container
# do Floci; na AWS, origin_protocol é https.
resource "aws_lb_listener" "origin" {
  load_balancer_arn = local.contract["platform/alb/arn"]
  port              = var.origin_port
  protocol          = upper(var.origin_protocol)
  ssl_policy        = var.origin_protocol == "https" ? "ELBSecurityPolicy-TLS13-1-2-2021-06" : null
  certificate_arn   = var.origin_protocol == "https" ? local.contract["platform/alb/certificate-arn"] : null

  default_action {
    type = "fixed-response"

    fixed_response {
      content_type = "application/json"
      message_body = local.refusal
      status_code  = "403"
    }
  }

  lifecycle {
    precondition {
      condition     = local.contract["backoffice/panel-release/mode"] == "production"
      error_message = "A borda só serve o painel compilado, e o que está no ar é o de desenvolvimento. Rode antes `pnpm nx docker:run backoffice`."
    }
  }
}

resource "aws_lb_listener_rule" "origin" {
  for_each = {
    bff = {
      priority         = 10
      paths            = split(",", local.contract["backoffice-bff/routes/path-patterns"])
      target_group_arn = local.contract["backoffice-bff/service-target-group/arn"]
    }
    panel = {
      priority         = 100
      paths            = ["/*"]
      target_group_arn = local.contract["backoffice/service-target-group/arn"]
    }
  }

  listener_arn = aws_lb_listener.origin.arn
  priority     = each.value.priority

  action {
    type             = "forward"
    target_group_arn = each.value.target_group_arn
  }

  condition {
    path_pattern {
      values = each.value.paths
    }
  }

  condition {
    http_header {
      http_header_name = local.origin_verify_header
      values           = [for version in var.origin_verify_versions : random_password.origin_verify[version].result]
    }
  }
}

# WORKAROUND(floci-2.7.0): o Floci não filtra tráfego entre containers, e a barreira
# desta porta é só o cabeçalho. Na AWS, as duas valem, e a origem é a lista
# gerenciada do CloudFront (com.amazonaws.global.cloudfront.origin-facing).
resource "aws_vpc_security_group_ingress_rule" "origin" {
  security_group_id = local.contract["platform/alb-security-group/id"]
  description       = "CloudFront to the origin listener"
  ip_protocol       = "tcp"
  from_port         = var.origin_port
  to_port           = var.origin_port
  cidr_ipv4         = "127.0.0.1/32"
}

# WHY: as prioridades 1 e 2 vêm antes das regras do painel e do BFF (10 a 101) no
# mesmo listener: com a borda no ar, nada chega a elas pelo endereço direto.
resource "aws_lb_listener_rule" "direct_access_refused" {
  listener_arn = local.contract["platform/alb/panel-listener-arn"]
  priority     = 2

  action {
    type = "fixed-response"

    fixed_response {
      content_type = "application/json"
      message_body = local.refusal
      status_code  = "403"
    }
  }

  condition {
    path_pattern {
      values = ["/*"]
    }
  }

  depends_on = [module.distribution, aws_lb_listener_rule.origin, aws_lb_listener_rule.browser_entry]
}

# WORKAROUND(floci-2.7.0): o CloudFront do Floci só atende HTTPS com o TLS ligado
# no Floci inteiro, o que troca o emissor do Cognito e separa cada pessoa dos
# espaços dela no `access`. Aqui o balanceador termina o HTTPS do nome da borda e
# entrega ao CloudFront, que responde na porta da API do Floci, no mesmo container.
# Na AWS quem termina é a distribuição, e terminate_tls_at_load_balancer é falso.
resource "aws_lb_target_group" "browser_entry" {
  count = var.terminate_tls_at_load_balancer ? 1 : 0

  name        = "process-platform-local-edge"
  vpc_id      = local.contract["platform/vpc/id"]
  target_type = "ip"
  protocol    = "HTTP"
  port        = 4566

  health_check {
    path    = "/_floci/health"
    matcher = "200"
  }
}

resource "aws_lb_target_group_attachment" "browser_entry" {
  count = var.terminate_tls_at_load_balancer ? 1 : 0

  target_group_arn  = aws_lb_target_group.browser_entry[0].arn
  target_id         = "127.0.0.1"
  port              = 4566
  availability_zone = "all"
}

resource "aws_lb_listener_rule" "browser_entry" {
  count = var.terminate_tls_at_load_balancer ? 1 : 0

  listener_arn = local.contract["platform/alb/panel-listener-arn"]
  priority     = 1

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.browser_entry[0].arn
  }

  condition {
    host_header {
      values = [local.contract["backoffice/edge/domain-name"]]
    }
  }

  depends_on = [module.distribution, aws_lb_listener_rule.origin, aws_lb_target_group_attachment.browser_entry]
}
