mock_provider "aws" {
  override_data {
    target = data.aws_region.current
    values = { region = "us-east-1" }
  }

  mock_data "aws_iam_policy_document" {
    defaults = { json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}" }
  }

  mock_resource "aws_iam_role" {
    defaults = { arn = "arn:aws:iam::000000000000:role/backoffice-dev" }
  }

  mock_resource "aws_lb_target_group" {
    defaults = { arn = "arn:aws:elasticloadbalancing:us-east-1:000000000000:targetgroup/backoffice-dev/0123456789abcdef" }
  }
}

variables {
  name               = "backoffice"
  cluster_arn        = "arn:aws:ecs:us-east-1:000000000000:cluster/process-platform-local"
  vpc_id             = "vpc-123"
  subnet_ids         = ["subnet-1", "subnet-2"]
  security_group_ids = ["sg-1"]
  image              = "000000000000.dkr.ecr.us-east-1.localhost:4566/process-platform-backoffice-dev:24-bookworm-slim-57701ab7c5e9"
  ecr_repository_arn = "arn:aws:ecr:us-east-1:000000000000:repository/process-platform-backoffice-dev"
  host_path          = "/home/dev/process-platform"
  working_directory  = "apps/frontend/backoffice"
  user               = "1000:1000"
  command            = ["node_modules/.bin/next", "dev", "-H", "0.0.0.0"]
  environment        = { APP_STAGE = "local" }
}

run "mounts_the_host_workspace" {
  command = plan

  assert {
    condition     = one(aws_ecs_task_definition.this.volume).host_path == "/home/dev/process-platform"
    error_message = "A tarefa monta o repositório do host."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this.container_definitions)[0].mountPoints[0].containerPath == "/home/dev/process-platform"
    error_message = "O repositório fica no mesmo caminho dentro do container."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this.container_definitions)[0].workingDirectory == "/home/dev/process-platform/apps/frontend/backoffice"
    error_message = "O servidor roda na pasta do projeto."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this.container_definitions)[0].user == "1000:1000"
    error_message = "O servidor roda com o UID:GID do host."
  }

  assert {
    condition     = contains(jsondecode(aws_ecs_task_definition.this.container_definitions)[0].environment, { name = "PORT", value = "8080" })
    error_message = "A porta do servidor vai em PORT."
  }
}

run "one_server_at_a_time_behind_the_alb" {
  command = plan

  assert {
    condition     = aws_ecs_task_definition.this.requires_compatibilities == toset(["EC2"]) && aws_ecs_service.this.launch_type == "EC2"
    error_message = "A tarefa é EC2: definição Fargate não aceita volume do host."
  }

  assert {
    condition     = aws_ecs_service.this.deployment_minimum_healthy_percent == 0 && aws_ecs_service.this.deployment_maximum_percent == 100
    error_message = "Na troca, o servidor velho para antes do novo."
  }

  assert {
    condition     = aws_lb_target_group.this.target_type == "ip" && aws_lb_target_group.this.port == 8080
    error_message = "O target group aponta para o IP da tarefa, na porta do servidor."
  }
}

run "does_not_take_the_name_of_the_production_service" {
  command = plan

  assert {
    condition = alltrue([
      for name in [aws_ecs_service.this.name, aws_ecs_task_definition.this.family, trimprefix(aws_cloudwatch_log_group.this.name, "/ecs/")] :
      name == "backoffice-dev"
    ])
    error_message = "O serviço, a família da tarefa e o log levam o sufixo -dev: o nome sem ele é do serviço compilado."
  }

  assert {
    condition     = aws_ecs_service.this.desired_count == 1
    error_message = "Sem pedir, o servidor fica no ar."
  }
}

run "stopped_without_losing_the_service" {
  command = plan

  variables {
    running = false
  }

  assert {
    condition     = aws_ecs_service.this.desired_count == 0
    error_message = "Parado, o serviço continua existindo com zero cópias."
  }
}

run "starts_the_first_server" {
  override_resource {
    target = aws_ecs_service.this
    values = { id = "first-service" }
  }

  assert {
    condition     = aws_ecs_service.this.id == "first-service"
    error_message = "O primeiro serviço é criado."
  }
}

run "stops_the_old_server_before_a_new_definition" {
  variables {
    environment = { APP_STAGE = "local", APP_NAME = "Process Platform" }
  }

  override_resource {
    target = aws_ecs_service.this
    values = { id = "second-service" }
  }

  assert {
    condition     = aws_ecs_service.this.id == "second-service"
    error_message = "Com a definição da tarefa nova, o serviço é recriado, para a tarefa velha sair antes."
  }
}

run "refuses_a_relative_host_path" {
  command = plan

  variables {
    host_path = "process-platform"
  }

  expect_failures = [var.host_path]
}

run "refuses_a_user_name" {
  command = plan

  variables {
    user = "node"
  }

  expect_failures = [var.user]
}
