mock_provider "aws" {
  override_data {
    target = data.aws_region.current
    values = { region = "us-east-1" }
  }

  mock_data "aws_iam_policy_document" {
    defaults = { json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}" }
  }
}

variables {
  name               = "backoffice-bff"
  cluster_arn        = "arn:aws:ecs:us-east-1:111122223333:cluster/process-platform-local"
  vpc_id             = "vpc-123"
  subnet_ids         = ["subnet-1", "subnet-2"]
  security_group_ids = ["sg-1"]
  image              = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-backoffice-bff:sha-abc1234"
  ecr_repository_arn = "arn:aws:ecr:us-east-1:111122223333:repository/process-platform-backoffice-bff"
}

run "fargate_with_logs" {
  command = plan

  assert {
    condition     = aws_ecs_task_definition.this.network_mode == "awsvpc" && contains(aws_ecs_task_definition.this.requires_compatibilities, "FARGATE")
    error_message = "A task é Fargate com awsvpc."
  }

  assert {
    condition     = !aws_ecs_service.this.network_configuration[0].assign_public_ip
    error_message = "Sem pedir, as tasks ficam sem IP público."
  }

  assert {
    condition     = aws_cloudwatch_log_group.this.name == "/ecs/backoffice-bff"
    error_message = "O log group é /ecs/<serviço>."
  }

  assert {
    condition     = aws_lb_target_group.this[0].target_type == "ip"
    error_message = "O ECS registra IPs no target group."
  }

  assert {
    condition     = strcontains(aws_ecs_task_definition.this.container_definitions, "\"PORT\"")
    error_message = "O container recebe PORT."
  }
}

run "behind_the_alb_by_default" {
  command = plan

  assert {
    condition     = length(aws_lb_target_group.this) == 1 && length(aws_ecs_service.this.load_balancer) == 1
    error_message = "Por padrão, o serviço fica atrás do ALB, com target group."
  }

  assert {
    condition     = aws_ecs_service.this.health_check_grace_period_seconds == 30
    error_message = "Atrás do ALB, a task ganha 30 s antes do primeiro health check."
  }

  assert {
    condition     = !strcontains(aws_ecs_task_definition.this.container_definitions, "healthCheck")
    error_message = "Sem comando, o container não tem health check próprio."
  }
}

run "worker_without_the_alb" {
  command = plan

  variables {
    name                  = "run-worker"
    load_balancer_enabled = false
    health_check_command  = ["CMD", "curl", "-fsS", "-o", "/dev/null", "http://127.0.0.1:8080/health/live"]
  }

  assert {
    condition     = length(aws_lb_target_group.this) == 0 && length(aws_ecs_service.this.load_balancer) == 0
    error_message = "Sem ALB, não há target group nem ligação do serviço a ele."
  }

  assert {
    condition     = aws_ecs_service.this.health_check_grace_period_seconds == null
    error_message = "O prazo do health check do ALB só vale com ALB."
  }

  assert {
    condition     = strcontains(aws_ecs_task_definition.this.container_definitions, "\"healthCheck\"") && strcontains(aws_ecs_task_definition.this.container_definitions, "/health/live")
    error_message = "Sem ALB, a saúde fica com o health check do container."
  }

  assert {
    condition     = output.target_group_arn == null
    error_message = "Sem ALB, o módulo não devolve target group."
  }
}

run "refuses_a_health_check_that_is_not_an_ecs_command" {
  command = plan

  variables {
    health_check_command = ["curl", "http://127.0.0.1:8080/health"]
  }

  expect_failures = [var.health_check_command]
}

run "registered_in_cloud_map" {
  command = plan

  variables {
    load_balancer_enabled = false
    service_discovery_namespace = {
      id   = "ns-test"
      name = "local.process-platform.internal"
    }
  }

  assert {
    condition     = length(aws_service_discovery_service.this) == 1 && aws_service_discovery_service.this[0].dns_config[0].namespace_id == "ns-test"
    error_message = "Com o namespace, o serviço entra no Cloud Map."
  }

  assert {
    condition     = output.service_discovery_address == "backoffice-bff.local.process-platform.internal:8080"
    error_message = "O endereço é <name>.<namespace>:<porta>."
  }
}
