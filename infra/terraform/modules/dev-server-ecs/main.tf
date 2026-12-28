# NOTE: servidor de desenvolvimento só do ambiente local (ADR 0050): a tarefa
# monta o repositório do host, o que o Fargate da AWS recusa (volume com
# sourcePath só existe em tarefa sobre EC2). Por isso fica fora do service-ecs,
# que os envs de nuvem usam.
data "aws_region" "current" {}

locals {
  resource_name = "${var.name}-dev"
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
    sid = "PullRuntimeImage"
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

resource "aws_cloudwatch_log_group" "this" {
  name              = "/ecs/${local.resource_name}"
  retention_in_days = var.log_retention_days

  tags = var.tags
}

# WHY: compatibilidade EC2, e não FARGATE: o Floci, como a AWS, recusa volume do
# host em definição Fargate ("Fargate compatible task definitions do not support
# host volume sourcePath"), e roda a tarefa EC2 em awsvpc sem instância
# registrada. HOME em /tmp, porque o UID do host não tem casa na imagem.
resource "aws_ecs_task_definition" "this" {
  family                   = local.resource_name
  requires_compatibilities = ["EC2"]
  network_mode             = "awsvpc"
  cpu                      = var.cpu
  memory                   = var.memory
  execution_role_arn       = aws_iam_role.execution.arn

  volume {
    name      = "workspace"
    host_path = var.host_path
  }

  container_definitions = jsonencode([{
    name             = local.resource_name
    image            = var.image
    essential        = true
    user             = var.user
    workingDirectory = "${var.host_path}/${var.working_directory}"
    command          = var.command
    portMappings     = [{ containerPort = var.container_port, protocol = "tcp" }]
    mountPoints      = [{ sourceVolume = "workspace", containerPath = var.host_path, readOnly = false }]
    environment = [
      for key, value in merge({ HOME = "/tmp" }, var.environment, { PORT = tostring(var.container_port) }) :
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
  }])

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  tags = var.tags
}

# NOTE: a regra no listener fica com quem chama (o service-route), como nos
# serviços de container.
resource "aws_lb_target_group" "this" {
  name                 = local.resource_name
  vpc_id               = var.vpc_id
  target_type          = "ip"
  protocol             = "HTTP"
  port                 = var.container_port
  deregistration_delay = 5

  health_check {
    path                = var.health_check_path
    matcher             = var.health_check_matcher
    interval            = 15
    timeout             = 10
    healthy_threshold   = 2
    unhealthy_threshold = 5
  }

  tags = var.tags
}

# WHY: 0/100 na troca: o servidor velho para antes de o novo partir, porque os
# dois gravariam o mesmo cache na pasta montada. A carência cobre a primeira
# compilação, que demora.
# WORKAROUND(floci-2.7.0): com mínimo de 0%, o Floci só para a tarefa velha antes da
# nova quando as duas publicam a mesma porta do host. Aqui não publicam, e o next dev
# recusa abrir a mesma pasta duas vezes: a nova nunca sobe e a velha segue no ar.
# Apagar o serviço para as tarefas dele, então ele é recriado a cada definição nova.
resource "aws_ecs_service" "this" {
  name                               = local.resource_name
  cluster                            = var.cluster_arn
  task_definition                    = aws_ecs_task_definition.this.arn
  desired_count                      = var.running ? 1 : 0
  launch_type                        = "EC2"
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100
  health_check_grace_period_seconds  = 180
  propagate_tags                     = "SERVICE"

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = var.security_group_ids
    assign_public_ip = var.assign_public_ip
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.this.arn
    container_name   = local.resource_name
    container_port   = var.container_port
  }

  tags = var.tags

  lifecycle {
    replace_triggered_by = [aws_ecs_task_definition.this]
  }
}
