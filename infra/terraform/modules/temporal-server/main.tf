data "aws_region" "current" {}

data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

locals {
  frontend_port        = 7233
  dynamic_config_path  = "/tmp/dynamicconfig.yaml"
  container_start_wait = 120

  address = "${var.name}.${var.service_discovery_namespace.name}:${local.frontend_port}"

  database_environment = {
    POSTGRES_SEEDS = var.database.address
    DB_PORT        = tostring(var.database.port)
    POSTGRES_USER  = var.database.username
  }

  # WHY: o JSON é YAML válido, e a imagem lê o dynamic config de um arquivo que
  # ela não traz; a variável leva o conteúdo, e a partida grava o arquivo.
  server_environment = merge(local.database_environment, {
    DB                       = "postgres12"
    BIND_ON_IP               = "0.0.0.0"
    NUM_HISTORY_SHARDS       = tostring(var.history_shards)
    DYNAMIC_CONFIG_FILE_PATH = local.dynamic_config_path
    TEMPORAL_DYNAMIC_CONFIG  = jsonencode({ for key, value in var.dynamic_config : key => [{ value = value }] })
    TEMPORAL_START_RETRY     = tostring(var.start_order == "retry")
  })

  # WHY: sem a ordem, a chave dependsOn nem entra na definição; uma lista vazia
  # nela faria o plan mostrar diferença a cada execução.
  ordered_start        = var.start_order == "depends_on"
  server_depends_on    = { for key, value in { dependsOn = [{ containerName = "schema", condition = "SUCCESS" }] } : key => value if local.ordered_start }
  namespace_depends_on = { for key, value in { dependsOn = [{ containerName = "temporal", condition = "HEALTHY" }] } : key => value if local.ordered_start }

  namespace_environment = {
    TEMPORAL_ADDRESS             = "127.0.0.1:${local.frontend_port}"
    TEMPORAL_NAMESPACE           = var.temporal_namespace
    TEMPORAL_NAMESPACE_RETENTION = var.namespace_retention
    TEMPORAL_SEARCH_ATTRIBUTES   = join(" ", [for name, type in var.search_attributes : "${name}=${type}"])
  }

  log_configuration = {
    logDriver = "awslogs"
    options = {
      awslogs-group         = aws_cloudwatch_log_group.this.name
      awslogs-region        = data.aws_region.current.region
      awslogs-stream-prefix = var.name
    }
  }

  # NOTE: três containers, como pede o ADR 0029 (schema, namespace e atributos
  # criados com o servidor): `schema` aplica o schema e sai; o servidor só parte
  # depois do sucesso dele (ou, no modo retry, tenta de novo até o schema
  # existir), e nunca deixa a tarefa cair por falta de schema; e `namespace`
  # cria o namespace e os atributos quando o servidor fica saudável.
  # A lista de variáveis sai de mapas, em ordem de chave, para o plan não mostrar
  # diferença.
  containers = [
    {
      name             = "schema"
      image            = var.admin_tools_image
      essential        = false
      entryPoint       = ["/bin/sh", "-c"]
      command          = [file("${path.module}/scripts/setup-schema.sh")]
      environment      = [for key, value in local.database_environment : { name = key, value = value }]
      secrets          = [{ name = "SQL_PASSWORD", valueFrom = var.database.password_secret_arn }]
      logConfiguration = local.log_configuration
    },
    merge({
      name         = "temporal"
      image        = var.server_image
      essential    = true
      startTimeout = local.container_start_wait
      stopTimeout  = 30
      entryPoint   = ["/bin/sh", "-c"]
      command      = [file("${path.module}/scripts/start-server.sh")]
      portMappings = [{ containerPort = local.frontend_port, protocol = "tcp" }]
      environment  = [for key, value in local.server_environment : { name = key, value = value }]
      secrets      = [{ name = "POSTGRES_PWD", valueFrom = var.database.password_secret_arn }]
      healthCheck = {
        command     = ["CMD", "nc", "-z", "127.0.0.1", tostring(local.frontend_port)]
        interval    = 5
        timeout     = 3
        retries     = 12
        startPeriod = 30
      }
      logConfiguration = local.log_configuration
    }, local.server_depends_on),
    merge({
      name             = "namespace"
      image            = var.admin_tools_image
      essential        = false
      startTimeout     = local.container_start_wait
      entryPoint       = ["/bin/sh", "-c"]
      command          = [file("${path.module}/scripts/create-namespace.sh")]
      environment      = [for key, value in local.namespace_environment : { name = key, value = value }]
      logConfiguration = local.log_configuration
    }, local.namespace_depends_on),
  ]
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
  name               = "${var.name}-ecs-execution"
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
    resources = ["${aws_cloudwatch_log_group.this.arn}:*"]
  }

  statement {
    sid       = "ReadDatabasePassword"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [var.database.password_secret_arn]
  }
}

resource "aws_iam_role_policy" "execution" {
  name   = "execution"
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.execution.json
}

# NOTE: a tarefa não chama nenhuma API da AWS; a senha chega pela role de
# execução, no `secrets` dos containers.
resource "aws_iam_role" "task" {
  name               = "${var.name}-ecs-task"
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
  container_definitions    = jsonencode(local.containers)

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  tags = var.tags
}

# NOTE: o nome do Cloud Map é o endereço estável do servidor; cada tarefa se
# registra com o endereço dela e sai do registro ao parar.
resource "aws_service_discovery_service" "this" {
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
}

# WHY: 100/0 na troca: o servidor velho para antes de o novo partir, e nunca há
# dois servidores contra o mesmo banco. O apply espera o serviço estável, para
# quem vem depois (os workers) achar o servidor de pé.
resource "aws_ecs_service" "this" {
  name                               = var.name
  cluster                            = var.cluster_arn
  task_definition                    = aws_ecs_task_definition.this.arn
  desired_count                      = 1
  launch_type                        = "FARGATE"
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100
  wait_for_steady_state              = true
  propagate_tags                     = "SERVICE"

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = var.security_group_ids
    assign_public_ip = var.assign_public_ip
  }

  service_registries {
    registry_arn = aws_service_discovery_service.this.arn
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  tags = var.tags
}
