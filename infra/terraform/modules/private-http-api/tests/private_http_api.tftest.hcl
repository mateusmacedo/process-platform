mock_provider "aws" {
  mock_resource "aws_lb_listener" {
    defaults = { arn = "arn:aws:elasticloadbalancing:us-east-1:111122223333:listener/app/private/0123456789abcdef/0123456789abcdef" }
  }

  mock_resource "aws_cloudwatch_log_group" {
    defaults = { arn = "arn:aws:logs:us-east-1:111122223333:log-group:/aws/apigateway/access" }
  }
}

variables {
  name                    = "access"
  routes                  = ["GET /me", "DELETE /workspaces/{id}"]
  vpc_link_id             = "vpclink-1"
  load_balancer_arn       = "arn:aws:elasticloadbalancing:us-east-1:111122223333:loadbalancer/app/private/0123456789abcdef"
  listener_port           = 9401
  certificate_arn         = "arn:aws:acm:us-east-1:111122223333:certificate/test"
  certificate_server_name = "private.example.com"
  target_group_arn        = "arn:aws:elasticloadbalancing:us-east-1:111122223333:targetgroup/access/0123456789abcdef"
}

run "container_through_the_vpc_link" {
  command = apply

  assert {
    condition = (
      aws_apigatewayv2_integration.container.connection_type == "VPC_LINK" &&
      aws_apigatewayv2_integration.container.connection_id == "vpclink-1" &&
      aws_apigatewayv2_integration.container.integration_uri == aws_lb_listener.this.arn
    )
    error_message = "A API chega ao container pelo VPC Link e pelo listener do balanceador interno."
  }

  assert {
    condition     = alltrue([for route in aws_apigatewayv2_route.this : route.target == "integrations/${aws_apigatewayv2_integration.container.id}"])
    error_message = "Toda rota vai ao container."
  }

  assert {
    condition     = aws_lb_listener.this.default_action[0].type == "forward" && aws_lb_listener.this.port == 9401
    error_message = "O listener é só do serviço e encaminha tudo a ele."
  }
}

run "publishes_only_the_given_routes" {
  command = plan

  assert {
    condition     = toset([for route in aws_apigatewayv2_route.this : route.route_key]) == toset(["GET /me", "DELETE /workspaces/{id}"])
    error_message = "A API publica só as rotas pedidas."
  }
}

run "keeps_the_path_by_default" {
  command = plan

  assert {
    condition     = length(coalesce(aws_apigatewayv2_integration.container.request_parameters, {})) == 0
    error_message = "Por padrão, o caminho segue como chegou."
  }
}

run "encrypts_and_verifies_by_default" {
  command = plan

  assert {
    condition     = aws_lb_listener.this.protocol == "HTTPS" && aws_lb_listener.this.ssl_policy == "ELBSecurityPolicy-TLS13-1-2-2021-06"
    error_message = "O trecho até o balanceador é HTTPS."
  }

  assert {
    condition     = aws_apigatewayv2_integration.container.tls_config[0].server_name_to_verify == "private.example.com"
    error_message = "A API confere o nome do certificado."
  }
}

run "rewrites_the_path_only_when_asked" {
  command = plan

  variables {
    rewrite_request_path = true
  }

  assert {
    condition     = aws_apigatewayv2_integration.container.request_parameters["overwrite:path"] == "$request.path"
    error_message = "O serviço recebe o caminho sem o estágio."
  }
}

run "logs_the_route_and_never_the_path" {
  command = plan

  assert {
    condition     = strcontains(aws_apigatewayv2_stage.default.access_log_settings[0].format, "$context.routeKey")
    error_message = "O registro de acesso diz a rota."
  }

  assert {
    condition = !anytrue([
      for field in ["$context.path", "$context.identity", "$context.authorizer"] :
      strcontains(aws_apigatewayv2_stage.default.access_log_settings[0].format, field)
    ])
    error_message = "O registro de acesso não leva o caminho nem quem chamou."
  }
}

run "refuses_a_catch_all_route" {
  command = plan

  variables {
    routes = ["ANY /{proxy+}"]
  }

  expect_failures = [var.routes]
}

run "refuses_https_without_the_certificate" {
  command = plan

  variables {
    certificate_arn         = null
    certificate_server_name = null
  }

  expect_failures = [var.certificate_arn, var.certificate_server_name]
}
