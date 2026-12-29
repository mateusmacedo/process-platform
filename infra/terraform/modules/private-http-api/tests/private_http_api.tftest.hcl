mock_provider "aws" {
  mock_data "aws_iam_policy_document" {
    defaults = { json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}" }
  }

  mock_resource "aws_iam_role" {
    defaults = { arn = "arn:aws:iam::111122223333:role/mock" }
  }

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
  lambda_function_arn     = "arn:aws:lambda:us-east-1:111122223333:function:access"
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
    error_message = "Por padrão, toda rota vai ao container."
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

run "goes_back_to_the_lambda_without_a_new_api" {
  command = apply

  variables {
    traffic_target = "lambda"
  }

  assert {
    condition     = alltrue([for route in aws_apigatewayv2_route.this : route.target == "integrations/${aws_apigatewayv2_integration.lambda[0].id}"])
    error_message = "Na volta atrás, toda rota vai à função."
  }

  assert {
    condition     = output.api_id == run.container_through_the_vpc_link.api_id
    error_message = "A troca não muda o endereço da API."
  }

  assert {
    condition     = aws_apigatewayv2_integration.lambda[0].credentials_arn == aws_iam_role.invoke_lambda[0].arn
    error_message = "A API chama a função pelo papel dela."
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

run "without_the_lambda" {
  command = plan

  variables {
    lambda_function_arn = null
  }

  assert {
    condition     = length(aws_apigatewayv2_integration.lambda) == 0 && length(aws_iam_role.invoke_lambda) == 0
    error_message = "Sem a função, não sobra integração nem papel."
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

run "refuses_the_lambda_without_the_function" {
  command = plan

  variables {
    traffic_target      = "lambda"
    lambda_function_arn = null
  }

  expect_failures = [var.traffic_target]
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
