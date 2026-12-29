data "aws_region" "current" {}

locals {
  resource_name = "${var.name}-ecs"

  base_container = {
    name         = var.name
    image        = var.image
    essential    = true
    portMappings = [{ containerPort = var.container_port, protocol = "tcp" }]
    environment = [
      for key, value in merge(var.environment, { PORT = tostring(var.container_port) }) :
      { name = key, value = value }
    ]
    stopTimeout = 30
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.this.name
        awslogs-region        = data.aws_region.current.region
        awslogs-stream-prefix = var.name
      }
    }
  }

  # WHY: sem o comando, a chave healthCheck nem entra na definição; um null
  # nela faria o plan mostrar diferença a cada execução.
  container_health_checks = [
    for command in var.health_check_command == null ? [] : [var.health_check_command] : {
      healthCheck = {
        command     = command
        interval    = 10
        timeout     = 5
        retries     = 3
        startPeriod = 30
      }
    }
  ]

  container = merge(concat([local.base_container], local.container_health_checks, local.served_assets)...)

  assets_volume = "static-assets"

  # WHY: a versão anterior copia primeiro: no arquivo de mesmo nome vale o da
  # atual, que é a que monta as telas.
  asset_sources = [
    for source in var.static_assets == null ? [] : [
      { name = "previous-assets", image = var.static_assets.previous_image },
      { name = "own-assets", image = var.image },
    ] : source if source.image != null
  ]

  asset_copiers = [
    for index, source in local.asset_sources : merge(
      {
        name             = source.name
        image            = source.image
        essential        = false
        command          = var.static_assets.copy_command
        mountPoints      = [{ sourceVolume = local.assets_volume, containerPath = "/assets", readOnly = false }]
        logConfiguration = local.base_container.logConfiguration
      },
      [
        for previous in slice(local.asset_sources, 0, index) :
        { dependsOn = [{ containerName = previous.name, condition = "SUCCESS" }] }
      ]...
    )
  ]

  served_assets = [
    for assets in var.static_assets == null ? [] : [var.static_assets] : {
      mountPoints = [{ sourceVolume = local.assets_volume, containerPath = assets.serve_path, readOnly = true }]
      dependsOn   = [for source in local.asset_sources : { containerName = source.name, condition = "SUCCESS" }]
    }
  ]
}

data "aws_iam_policy_document" "assume_ecs_tasks" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "execution" {
  name               = "${local.resource_name}-execution"
  assume_role_policy = data.aws_iam_policy_document.assume_ecs_tasks.json

  tags = var.tags
}

data "aws_iam_policy_document" "execution" {
  statement {
    sid       = "EcrLogin"
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }

  statement {
    sid = "PullServiceImage"
    actions = [
      "ecr:BatchCheckLayerAvailability",
      "ecr:BatchGetImage",
      "ecr:GetDownloadUrlForLayer",
    ]
    resources = [var.ecr_repository_arn]
  }

  statement {
    sid       = "WriteLogs"
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.this.arn}:*"]
  }
}

resource "aws_iam_role_policy" "execution" {
  name   = "execution"
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.execution.json
}

# NOTE: role da task sem permissão nenhuma: o serviço recebe as permissões de
# que precisar aqui, identity-based, com os ARNs lidos do SSM (ADR 0009).
resource "aws_iam_role" "task" {
  name               = "${local.resource_name}-task"
  assume_role_policy = data.aws_iam_policy_document.assume_ecs_tasks.json

  tags = var.tags
}

resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${var.name}"
  retention_in_days = var.log_retention_days

  tags = var.tags
}

resource "aws_ecs_task_definition" "this" {
  family                   = var.name
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.cpu
  memory                   = var.memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.task.arn
  container_definitions    = jsonencode(concat([local.container], local.asset_copiers))

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  dynamic "volume" {
    for_each = var.static_assets == null ? [] : [local.assets_volume]

    content {
      name = volume.value
    }
  }

  tags = var.tags
}

# NOTE: sem ALB (load_balancer_enabled = false, o caso de um worker que só
# consome fila), não há target group nem regra; a saúde fica com o health check
# do container (health_check_command).
resource "aws_lb_target_group" "this" {
  count = var.load_balancer_enabled ? 1 : 0

  name                 = local.resource_name
  vpc_id               = var.vpc_id
  target_type          = "ip"
  protocol             = "HTTP"
  port                 = var.container_port
  deregistration_delay = var.deregistration_delay

  health_check {
    path                = var.health_check_path
    matcher             = var.health_check_matcher
    interval            = 10
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 3
  }

  dynamic "stickiness" {
    for_each = var.stickiness_seconds == null ? [] : [var.stickiness_seconds]

    content {
      type            = "lb_cookie"
      cookie_duration = stickiness.value
    }
  }

  tags = merge(var.tags, { stage = "ecs" })
}

# NOTE: o nome no Cloud Map é o endereço estável do serviço sem ALB que outro
# serviço chama; cada tarefa entra com o próprio endereço e sai ao parar.
# WHY: o create_before_destroy só muda a ordem da remoção. Sem ele, o Terraform
# apaga o nome antes de tirar o serviço dele, e o Cloud Map recusa um nome que
# ainda tem tarefa registrada.
resource "aws_service_discovery_service" "this" {
  count = var.service_discovery_namespace == null ? 0 : 1

  name = var.name

  dns_config {
    namespace_id   = var.service_discovery_namespace.id
    routing_policy = "MULTIVALUE"

    dns_records {
      type = "A"
      ttl  = 10
    }
  }

  tags = var.tags

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_ecs_service" "this" {
  count = var.autoscaling == null ? 1 : 0

  name                               = var.name
  cluster                            = var.cluster_arn
  task_definition                    = aws_ecs_task_definition.this.arn
  desired_count                      = var.desired_count
  launch_type                        = "FARGATE"
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  health_check_grace_period_seconds  = var.load_balancer_enabled ? var.health_check_grace_period : null
  propagate_tags                     = "SERVICE"
  wait_for_steady_state              = var.wait_for_steady_state

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = var.security_group_ids
    assign_public_ip = var.assign_public_ip
  }

  dynamic "service_registries" {
    for_each = aws_service_discovery_service.this

    content {
      registry_arn = service_registries.value.arn
    }
  }

  dynamic "load_balancer" {
    for_each = aws_lb_target_group.this

    content {
      target_group_arn = load_balancer.value.arn
      container_name   = var.name
      container_port   = var.container_port
    }
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  tags = merge(var.tags, { stage = "ecs" })
}

# WHY: quem muda a quantidade deste serviço é a escala, e uma aplicação a
# devolveria ao mínimo no meio de um pico. O ignore_changes não aceita condição,
# e o serviço sem escala precisa que a quantidade dele seja aplicada: por isso são
# dois recursos, iguais no resto.
resource "aws_ecs_service" "autoscaled" {
  count = var.autoscaling == null ? 0 : 1

  name                               = var.name
  cluster                            = var.cluster_arn
  task_definition                    = aws_ecs_task_definition.this.arn
  desired_count                      = var.autoscaling.min
  launch_type                        = "FARGATE"
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  health_check_grace_period_seconds  = var.load_balancer_enabled ? var.health_check_grace_period : null
  propagate_tags                     = "SERVICE"
  wait_for_steady_state              = var.wait_for_steady_state

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = var.security_group_ids
    assign_public_ip = var.assign_public_ip
  }

  dynamic "service_registries" {
    for_each = aws_service_discovery_service.this

    content {
      registry_arn = service_registries.value.arn
    }
  }

  dynamic "load_balancer" {
    for_each = aws_lb_target_group.this

    content {
      target_group_arn = load_balancer.value.arn
      container_name   = var.name
      container_port   = var.container_port
    }
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  tags = merge(var.tags, { stage = "ecs" })

  lifecycle {
    ignore_changes = [desired_count]
  }
}

locals {
  ecs_service_name = one(concat(aws_ecs_service.this[*].name, aws_ecs_service.autoscaled[*].name))
  cluster_name     = element(split("/", var.cluster_arn), 1)
}

resource "aws_appautoscaling_target" "this" {
  count = var.autoscaling == null ? 0 : 1

  service_namespace  = "ecs"
  scalable_dimension = "ecs:service:DesiredCount"
  resource_id        = "service/${local.cluster_name}/${local.ecs_service_name}"
  min_capacity       = var.autoscaling.min
  max_capacity       = var.autoscaling.max

  tags = var.tags
}

# NOTE: sobe em um minuto e desce em cinco: faltar instância custa mais do que
# sobrar.
resource "aws_appautoscaling_policy" "cpu" {
  count = var.autoscaling == null ? 0 : 1

  name               = "${local.resource_name}-cpu"
  policy_type        = "TargetTrackingScaling"
  service_namespace  = aws_appautoscaling_target.this[0].service_namespace
  scalable_dimension = aws_appautoscaling_target.this[0].scalable_dimension
  resource_id        = aws_appautoscaling_target.this[0].resource_id

  target_tracking_scaling_policy_configuration {
    target_value       = var.autoscaling.cpu_target
    scale_out_cooldown = 60
    scale_in_cooldown  = 300

    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
  }
}

# WHY: o serviço ganhou count com a escala automática; sem o movimento, quem já
# usa o módulo teria o serviço recriado.
moved {
  from = aws_ecs_service.this
  to   = aws_ecs_service.this[0]
}
