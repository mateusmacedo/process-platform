mock_provider "aws" {
  override_data {
    target = data.aws_region.current
    values = { region = "us-east-1" }
  }

  mock_data "aws_iam_policy_document" {
    defaults = { json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}" }
  }

  mock_resource "aws_iam_role" {
    defaults = { arn = "arn:aws:iam::111122223333:role/mock" }
  }

  mock_resource "aws_lb_target_group" {
    defaults = { arn = "arn:aws:elasticloadbalancing:us-east-1:111122223333:targetgroup/mock/0123456789abcdef" }
  }

  mock_resource "aws_ecs_task_definition" {
    defaults = { arn = "arn:aws:ecs:us-east-1:111122223333:task-definition/mock:1" }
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
    condition     = !aws_ecs_service.this[0].network_configuration[0].assign_public_ip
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
    condition     = length(aws_lb_target_group.this) == 1 && length(aws_ecs_service.this[0].load_balancer) == 1
    error_message = "Por padrão, o serviço fica atrás do ALB, com target group."
  }

  assert {
    condition     = aws_ecs_service.this[0].health_check_grace_period_seconds == 30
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
    condition     = length(aws_lb_target_group.this) == 0 && length(aws_ecs_service.this[0].load_balancer) == 0
    error_message = "Sem ALB, não há target group nem ligação do serviço a ele."
  }

  assert {
    condition     = aws_ecs_service.this[0].health_check_grace_period_seconds == null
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

run "keeps_what_the_other_services_had" {
  command = plan

  assert {
    condition     = length(jsondecode(aws_ecs_task_definition.this.container_definitions)) == 1 && length(aws_ecs_task_definition.this.volume) == 0
    error_message = "Sem pedir os estáticos, a task tem um container só e nenhum volume."
  }

  assert {
    condition     = aws_lb_target_group.this[0].health_check[0].matcher == "200-299" && length(aws_lb_target_group.this[0].stickiness) == 0
    error_message = "Sem pedir, o target group aceita 200 a 299 e não guarda a cópia de cada navegador."
  }

  assert {
    condition     = aws_ecs_service.this[0].wait_for_steady_state == false
    error_message = "Sem pedir, o apply não espera a troca terminar."
  }
}

run "replaced_without_a_drop" {
  command = plan

  variables {
    desired_count         = 2
    health_check_matcher  = "200"
    stickiness_seconds    = 3600
    wait_for_steady_state = true
    static_assets = {
      copy_command   = ["copy-static.mjs"]
      serve_path     = "/app/static"
      previous_image = "registry/panel:sha-previous"
    }
  }

  assert {
    condition     = aws_lb_target_group.this[0].stickiness[0].type == "lb_cookie" && aws_lb_target_group.this[0].stickiness[0].cookie_duration == 3600
    error_message = "A afinidade é a do cookie do ALB, com a duração pedida."
  }

  assert {
    condition     = aws_lb_target_group.this[0].health_check[0].matcher == "200" && aws_ecs_service.this[0].wait_for_steady_state
    error_message = "O matcher e a espera seguem o que foi pedido."
  }

  assert {
    condition = [
      for container in jsondecode(aws_ecs_task_definition.this.container_definitions) : [container.name, container.image, container.essential]
      ] == [
      ["backoffice-bff", var.image, true],
      ["previous-assets", "registry/panel:sha-previous", false],
      ["own-assets", var.image, false],
    ]
    error_message = "Só o serviço é essencial; cada versão copia os próprios arquivos, com a própria imagem."
  }

  assert {
    condition = {
      for container in jsondecode(aws_ecs_task_definition.this.container_definitions) :
      container.name => [for dependency in try(container.dependsOn, []) : "${dependency.containerName}:${dependency.condition}"]
      } == {
      "backoffice-bff"  = ["previous-assets:SUCCESS", "own-assets:SUCCESS"]
      "previous-assets" = []
      "own-assets"      = ["previous-assets:SUCCESS"]
    }
    error_message = "A versão atual copia depois da anterior, e o serviço só sobe depois das duas."
  }

  assert {
    condition = {
      for container in jsondecode(aws_ecs_task_definition.this.container_definitions) :
      container.name => "${container.mountPoints[0].containerPath}:${container.mountPoints[0].readOnly}"
      } == {
      "backoffice-bff"  = "/app/static:true"
      "previous-assets" = "/assets:false"
      "own-assets"      = "/assets:false"
    }
    error_message = "O serviço só lê os arquivos que as cópias gravaram."
  }
}

run "first_version_has_no_previous_assets" {
  command = plan

  variables {
    static_assets = {
      copy_command = ["copy-static.mjs"]
      serve_path   = "/app/static"
    }
  }

  assert {
    condition     = [for container in jsondecode(aws_ecs_task_definition.this.container_definitions) : container.name] == ["backoffice-bff", "own-assets"]
    error_message = "Sem versão anterior, só a atual copia os arquivos."
  }
}

run "refuses_a_stickiness_the_alb_does_not_accept" {
  command = plan

  variables {
    stickiness_seconds = 604801
  }

  expect_failures = [var.stickiness_seconds]
}

run "fixed_count_without_autoscaling" {
  command = plan

  variables {
    desired_count = 2
  }

  assert {
    condition     = aws_ecs_service.this[0].desired_count == 2 && length(aws_ecs_service.autoscaled) == 0
    error_message = "Sem escala, a quantidade é a pedida."
  }

  assert {
    condition     = length(aws_appautoscaling_target.this) == 0 && length(aws_appautoscaling_policy.cpu) == 0
    error_message = "Sem escala, nenhum alvo nem política."
  }
}

run "autoscaled_by_cpu" {
  command = apply

  variables {
    autoscaling = { min = 2, max = 6, cpu_target = 60 }
  }

  assert {
    condition     = length(aws_ecs_service.this) == 0 && aws_ecs_service.autoscaled[0].desired_count == 2
    error_message = "Com escala, o serviço nasce no mínimo."
  }

  assert {
    condition     = aws_appautoscaling_target.this[0].resource_id == "service/process-platform-local/backoffice-bff"
    error_message = "O alvo da escala é o serviço no cluster."
  }

  assert {
    condition     = aws_appautoscaling_target.this[0].min_capacity == 2 && aws_appautoscaling_target.this[0].max_capacity == 6
    error_message = "A escala respeita o mínimo e o máximo."
  }

  assert {
    condition = (
      aws_appautoscaling_policy.cpu[0].target_tracking_scaling_policy_configuration[0].target_value == 60 &&
      aws_appautoscaling_policy.cpu[0].target_tracking_scaling_policy_configuration[0].predefined_metric_specification[0].predefined_metric_type == "ECSServiceAverageCPUUtilization"
    )
    error_message = "A escala segue a CPU média do serviço."
  }

  assert {
    condition     = length(aws_ecs_service.autoscaled[0].load_balancer) == 1 && aws_ecs_service.autoscaled[0].deployment_circuit_breaker[0].rollback
    error_message = "O serviço com escala tem o balanceador e o desfazer da troca, como o outro."
  }
}

run "keeps_the_count_chosen_by_the_autoscaling" {
  command = plan

  variables {
    autoscaling = { min = 3, max = 6, cpu_target = 60 }
  }

  assert {
    condition     = aws_ecs_service.autoscaled[0].desired_count == 2
    error_message = "Uma aplicação não reescreve a quantidade em uso."
  }
}

run "refuses_a_maximum_below_the_minimum" {
  command = plan

  variables {
    autoscaling = { min = 3, max = 2, cpu_target = 60 }
  }

  expect_failures = [var.autoscaling]
}
