# Pilha local de observabilidade (ADR 0051): Collector, Tempo e Grafana, um
# serviço ECS por componente, com as imagens oficiais sem modificação.

data "aws_region" "current" {}

data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

locals {
  components = toset(["otel-collector", "tempo", "grafana"])

  hosts = { for name in local.components : name => "${name}.${var.service_discovery_namespace.name}" }

  otlp_endpoint  = "http://${local.hosts["otel-collector"]}:4318"
  grafana_target = "grafana"

  ports = {
    "otel-collector" = [4318, 13133]
    "tempo"          = [3200, 4318]
    "grafana"        = [3000]
  }

  log_configuration = {
    for name in local.components : name => {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.this[name].name
        awslogs-region        = data.aws_region.current.region
        awslogs-stream-prefix = name
      }
    }
  }

  port_mappings = {
    for name in local.components : name => [
      for port in local.ports[name] : { containerPort = port, protocol = "tcp" }
    ]
  }

  collector_containers = [{
    name         = "otel-collector"
    image        = var.images.collector
    essential    = true
    memory       = var.collector_memory.container
    command      = ["--config=env:OTEL_CONFIG"]
    portMappings = local.port_mappings["otel-collector"]
    environment = [
      { name = "OTEL_CONFIG", value = file("${path.module}/config/collector.yaml") },
      { name = "TEMPO_OTLP_ENDPOINT", value = "http://${local.hosts["tempo"]}:4318" },
      { name = "TRACE_SAMPLING_PERCENTAGE", value = tostring(var.trace_sampling_percentage) },
      { name = "MEMORY_LIMIT_MIB", value = tostring(var.collector_memory.limit) },
      { name = "MEMORY_SPIKE_LIMIT_MIB", value = tostring(var.collector_memory.spike) },
    ]
    logConfiguration = local.log_configuration["otel-collector"]
  }]

  # WHY: a imagem do Tempo não tem shell; um container com a imagem do Grafana,
  # que a pilha já usa, grava a configuração num volume efêmero. O ponto de
  # montagem é um diretório da imagem, para o volume herdar a posse.
  tempo_containers = [
    {
      name        = "config"
      image       = var.images.grafana
      essential   = false
      memory      = 128
      entryPoint  = ["/bin/sh", "-c"]
      command     = ["printf '%s' \"$TEMPO_CONFIG\" > /var/lib/grafana/tempo.yaml"]
      environment = [{ name = "TEMPO_CONFIG", value = file("${path.module}/config/tempo.yaml") }]
      mountPoints = [{ sourceVolume = "config", containerPath = "/var/lib/grafana" }]

      logConfiguration = local.log_configuration["tempo"]
    },
    {
      name         = "tempo"
      image        = var.images.tempo
      essential    = true
      memory       = var.tempo_memory
      command      = ["-config.file=/config/tempo.yaml"]
      dependsOn    = [{ containerName = "config", condition = "SUCCESS" }]
      portMappings = local.port_mappings["tempo"]
      mountPoints  = [{ sourceVolume = "config", containerPath = "/config", readOnly = true }]

      logConfiguration = local.log_configuration["tempo"]
    },
  ]

  grafana_datasources = yamlencode({
    apiVersion = 1
    datasources = [{
      name   = "Tempo"
      uid    = "tempo"
      type   = "tempo"
      access = "proxy"
      url    = "http://${local.hosts["tempo"]}:3200"
    }]
  })

  grafana_environment = {
    DATASOURCES                           = local.grafana_datasources
    GF_PATHS_PROVISIONING                 = "/tmp/provisioning"
    GF_SERVER_ROOT_URL                    = var.grafana_root_url
    GF_SERVER_SERVE_FROM_SUB_PATH         = "true"
    GF_AUTH_ANONYMOUS_ENABLED             = "false"
    GF_USERS_ALLOW_SIGN_UP                = "false"
    GF_ANALYTICS_REPORTING_ENABLED        = "false"
    GF_ANALYTICS_CHECK_FOR_UPDATES        = "false"
    GF_PLUGINS_PREINSTALL_DISABLED        = "true"
    GF_SECURITY_COOKIE_SECURE             = "true"
    GF_SECURITY_DISABLE_GRAVATAR          = "true"
    GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES = "false"
  }

  grafana_containers = [{
    name         = local.grafana_target
    image        = var.images.grafana
    essential    = true
    memory       = var.grafana_memory
    entryPoint   = ["/bin/sh", "-c"]
    command      = ["mkdir -p /tmp/provisioning/datasources && printf '%s' \"$DATASOURCES\" > /tmp/provisioning/datasources/datasources.yaml && exec /run.sh"]
    portMappings = local.port_mappings["grafana"]
    environment  = [for name, value in local.grafana_environment : { name = name, value = value }]
    secrets = [{
      name      = "GF_SECURITY_ADMIN_PASSWORD"
      valueFrom = aws_secretsmanager_secret.grafana_admin.arn
    }]
    logConfiguration = local.log_configuration["grafana"]
  }]

  # WHY: com 256 de CPU, o Fargate só aceita 512 MiB ou mais; o teto de cada
  # container continua valendo dentro da tarefa.
  fargate_min_memory = 512

  tasks = {
    "otel-collector" = {
      containers  = local.collector_containers
      memory      = max(local.fargate_min_memory, var.collector_memory.container)
      launch_type = "FARGATE"
      volumes     = []
    }
    # WHY: `EC2` é o tipo com que o volume efêmero compartilhado foi provado no
    # Floci (#117).
    "tempo" = {
      containers  = local.tempo_containers
      memory      = var.tempo_memory + 128
      launch_type = "EC2"
      volumes     = ["config"]
    }
    "grafana" = {
      containers  = local.grafana_containers
      memory      = var.grafana_memory
      launch_type = "FARGATE"
      volumes     = []
    }
  }
}

ephemeral "random_password" "grafana_admin" {
  length  = 32
  special = false
}

# NOTE: o segredo é desta pilha e morre com ela, sem janela de recuperação, para
# o próximo apply criar outro com o mesmo nome.
resource "aws_secretsmanager_secret" "grafana_admin" {
  name                    = "process-platform/local/observability/grafana-admin"
  description             = "Grafana admin password of the local observability stack"
  recovery_window_in_days = 0

  tags = var.tags
}

resource "aws_secretsmanager_secret_version" "grafana_admin" {
  secret_id                = aws_secretsmanager_secret.grafana_admin.id
  secret_string_wo         = ephemeral.random_password.grafana_admin.result
  secret_string_wo_version = 1
}

# NOTE: só o ECS desta conta e desta região assume as roles (confused deputy).
data "aws_iam_policy_document" "assume_ecs_tasks" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [data.aws_caller_identity.current.account_id]
    }

    condition {
      test     = "ArnLike"
      variable = "aws:SourceArn"
      values   = ["arn:${data.aws_partition.current.partition}:ecs:${data.aws_region.current.region}:${data.aws_caller_identity.current.account_id}:*"]
    }
  }
}

resource "aws_iam_role" "execution" {
  for_each = local.components

  name               = "${each.key}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.assume_ecs_tasks.json

  tags = var.tags
}

data "aws_iam_policy_document" "execution" {
  for_each = local.components

  statement {
    sid       = "EcrLogin"
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }

  statement {
    sid = "PullImages"
    actions = [
      "ecr:BatchCheckLayerAvailability",
      "ecr:BatchGetImage",
      "ecr:GetDownloadUrlForLayer",
    ]
    resources = var.ecr_repository_arns
  }

  statement {
    sid       = "WriteLogs"
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.this[each.key].arn}:*"]
  }

  dynamic "statement" {
    for_each = each.key == "grafana" ? [aws_secretsmanager_secret.grafana_admin.arn] : []

    content {
      sid       = "ReadAdminPassword"
      actions   = ["secretsmanager:GetSecretValue"]
      resources = [statement.value]
    }
  }
}

resource "aws_iam_role_policy" "execution" {
  for_each = local.components

  name   = "execution"
  role   = aws_iam_role.execution[each.key].id
  policy = data.aws_iam_policy_document.execution[each.key].json
}

# NOTE: nenhum componente chama API da AWS; a role da tarefa não tem política.
resource "aws_iam_role" "task" {
  for_each = local.components

  name               = "${each.key}-ecs-task"
  assume_role_policy = data.aws_iam_policy_document.assume_ecs_tasks.json

  tags = var.tags
}

resource "aws_cloudwatch_log_group" "this" {
  for_each = local.components

  name              = "/ecs/${each.key}"
  retention_in_days = var.log_retention_days

  tags = var.tags
}

# NOTE: nenhum `user` na definição: as três imagens oficiais já partem sem root
# (10001 no Collector e no Tempo, 472 no Grafana).
resource "aws_ecs_task_definition" "this" {
  for_each = local.tasks

  family                   = each.key
  requires_compatibilities = [each.value.launch_type]
  network_mode             = "awsvpc"
  cpu                      = 256
  memory                   = each.value.memory
  execution_role_arn       = aws_iam_role.execution[each.key].arn
  task_role_arn            = aws_iam_role.task[each.key].arn
  container_definitions    = jsonencode(each.value.containers)

  dynamic "volume" {
    for_each = each.value.volumes

    content {
      name = volume.value
    }
  }

  tags = var.tags
}

# NOTE: o nome do Cloud Map é o endereço estável de cada componente, o que os
# serviços usam para o OTLP e o Grafana para o Tempo.
resource "aws_service_discovery_service" "this" {
  for_each = local.components

  name = each.key

  dns_config {
    namespace_id   = var.service_discovery_namespace.id
    routing_policy = "MULTIVALUE"

    dns_records {
      type = "A"
      ttl  = 10
    }
  }

  tags = var.tags
}

resource "aws_lb_target_group" "grafana" {
  name                 = "local-grafana"
  port                 = 3000
  protocol             = "HTTP"
  target_type          = "ip"
  vpc_id               = var.vpc_id
  deregistration_delay = 5

  health_check {
    path                = "/grafana/api/health"
    interval            = 10
    healthy_threshold   = 2
    unhealthy_threshold = 3
  }

  tags = var.tags
}

module "grafana_route" {
  source = "../service-route"

  listener_arn  = var.listener_arn
  priority      = var.grafana_route_priority
  path_patterns = ["/grafana", "/grafana/*"]
  target_groups = { ecs = { arn = aws_lb_target_group.grafana.arn, weight = 100 } }

  tags = var.tags
}

resource "aws_ecs_service" "this" {
  for_each = local.tasks

  name                               = each.key
  cluster                            = var.cluster_arn
  task_definition                    = aws_ecs_task_definition.this[each.key].arn
  desired_count                      = 1
  launch_type                        = each.value.launch_type
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100
  wait_for_steady_state              = true
  propagate_tags                     = "SERVICE"

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = var.security_group_ids
    assign_public_ip = each.value.launch_type == "FARGATE" ? var.assign_public_ip : null
  }

  service_registries {
    registry_arn = aws_service_discovery_service.this[each.key].arn
  }

  dynamic "load_balancer" {
    for_each = each.key == local.grafana_target ? [aws_lb_target_group.grafana.arn] : []

    content {
      target_group_arn = load_balancer.value
      container_name   = local.grafana_target
      container_port   = 3000
    }
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  tags = var.tags

  depends_on = [module.grafana_route]
}
