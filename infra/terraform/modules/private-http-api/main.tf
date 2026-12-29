locals {
  uses_tls   = var.listener_protocol == "https"
  has_lambda = var.lambda_function_arn != null
  integration_id = (
    var.traffic_target == "lambda"
    ? one(aws_apigatewayv2_integration.lambda[*].id)
    : aws_apigatewayv2_integration.container.id
  )
}

# NOTE: o listener é só deste serviço, e por isso encaminha tudo ao target group
# dele, sem regra por host nem por caminho: quem escolhe as rotas é a API.
resource "aws_lb_listener" "this" {
  load_balancer_arn = var.load_balancer_arn
  port              = var.listener_port
  protocol          = upper(var.listener_protocol)
  ssl_policy        = local.uses_tls ? "ELBSecurityPolicy-TLS13-1-2-2021-06" : null
  certificate_arn   = local.uses_tls ? var.certificate_arn : null

  default_action {
    type             = "forward"
    target_group_arn = var.target_group_arn
  }

  tags = var.tags
}

resource "aws_apigatewayv2_api" "this" {
  name          = var.name
  description   = "Entrada privada do ${var.name}, pelo VPC Link"
  protocol_type = "HTTP"

  tags = var.tags
}

resource "aws_apigatewayv2_integration" "container" {
  api_id                 = aws_apigatewayv2_api.this.id
  description            = "Container, pelo balanceador interno"
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  integration_uri        = aws_lb_listener.this.arn
  connection_type        = "VPC_LINK"
  connection_id          = var.vpc_link_id
  payload_format_version = "1.0"
  timeout_milliseconds   = var.integration_timeout_milliseconds
  request_parameters     = var.rewrite_request_path ? { "overwrite:path" = "$request.path" } : null

  dynamic "tls_config" {
    for_each = local.uses_tls ? [var.certificate_server_name] : []

    content {
      server_name_to_verify = tls_config.value
    }
  }
}

data "aws_iam_policy_document" "assume_by_api" {
  count = local.has_lambda ? 1 : 0

  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["apigateway.amazonaws.com"]
    }
  }
}

data "aws_iam_policy_document" "invoke_lambda" {
  count = local.has_lambda ? 1 : 0

  statement {
    sid       = "InvokeFallback"
    actions   = ["lambda:InvokeFunction"]
    resources = [var.lambda_function_arn]
  }
}

# WHY: a API chama a função por um papel próprio, e não por uma permissão gravada
# na função, que é de outro dono (o serverless.yml, ADR 0004).
resource "aws_iam_role" "invoke_lambda" {
  count = local.has_lambda ? 1 : 0

  name               = "${var.name}-api-invoke"
  assume_role_policy = data.aws_iam_policy_document.assume_by_api[0].json

  tags = var.tags
}

resource "aws_iam_role_policy" "invoke_lambda" {
  count = local.has_lambda ? 1 : 0

  name   = "invoke"
  role   = aws_iam_role.invoke_lambda[0].name
  policy = data.aws_iam_policy_document.invoke_lambda[0].json
}

# NOTE: a integração com a função fica criada mesmo sem receber pedido, para a
# volta atrás ser só a troca do destino das rotas.
resource "aws_apigatewayv2_integration" "lambda" {
  count = local.has_lambda ? 1 : 0

  api_id                 = aws_apigatewayv2_api.this.id
  description            = "Lambda, a volta atrás do container"
  integration_type       = "AWS_PROXY"
  integration_uri        = var.lambda_function_arn
  credentials_arn        = aws_iam_role.invoke_lambda[0].arn
  payload_format_version = "2.0"
  timeout_milliseconds   = var.integration_timeout_milliseconds
}

resource "aws_apigatewayv2_route" "this" {
  for_each = var.routes

  api_id    = aws_apigatewayv2_api.this.id
  route_key = each.value
  target    = "integrations/${local.integration_id}"
}

resource "aws_cloudwatch_log_group" "access" {
  name              = "/aws/apigateway/${var.name}"
  retention_in_days = var.log_retention_days

  tags = var.tags
}

# WHY: o registro leva a rota como modelo, sem o caminho, o endereço de quem
# chamou nem o token: o caminho traz ids de pessoa e de workspace.
resource "aws_apigatewayv2_stage" "default" {
  api_id      = aws_apigatewayv2_api.this.id
  name        = "$default"
  auto_deploy = true

  access_log_settings {
    destination_arn = aws_cloudwatch_log_group.access.arn
    format = jsonencode({
      time               = "$context.requestTime"
      requestId          = "$context.requestId"
      routeKey           = "$context.routeKey"
      status             = "$context.status"
      responseLatency    = "$context.responseLatency"
      integrationStatus  = "$context.integrationStatus"
      integrationLatency = "$context.integrationLatency"
      integrationError   = "$context.integrationErrorMessage"
    })
  }

  tags = var.tags
}
