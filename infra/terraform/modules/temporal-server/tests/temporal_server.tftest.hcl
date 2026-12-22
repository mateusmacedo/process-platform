mock_provider "aws" {
  override_data {
    target = data.aws_region.current
    values = { region = "us-east-1" }
  }

  override_data {
    target = data.aws_caller_identity.current
    values = { account_id = "111122223333" }
  }

  override_data {
    target = data.aws_partition.current
    values = { partition = "aws" }
  }

  mock_data "aws_iam_policy_document" {
    defaults = { json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}" }
  }
}

variables {
  cluster_arn         = "arn:aws:ecs:us-east-1:111122223333:cluster/process-platform-local"
  subnet_ids          = ["subnet-1", "subnet-2"]
  security_group_ids  = ["sg-services"]
  server_image        = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-temporal-server:1.32.4"
  admin_tools_image   = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-temporal-admin-tools:1.32.4"
  ecr_repository_arns = ["arn:aws:ecr:us-east-1:111122223333:repository/process-platform-temporal-server"]
  temporal_namespace  = "process-platform-local"
  search_attributes   = { workspaceId = "Keyword" }
  dynamic_config      = { "system.forceSearchAttributesCacheRefreshOnRead" = true }

  database = {
    address             = "process-platform-local-temporal.abc.us-east-1.rds.amazonaws.com"
    port                = 5432
    username            = "temporal"
    password_secret_arn = "arn:aws:secretsmanager:us-east-1:111122223333:secret:process-platform-local-temporal/master-password-AbCdEf"
  }

  service_discovery_namespace = {
    id   = "ns-123"
    name = "local.process-platform.internal"
  }
}

run "schema_then_server_then_namespace" {
  command = plan

  assert {
    condition     = [for container in jsondecode(aws_ecs_task_definition.this.container_definitions) : container.name] == ["schema", "temporal", "namespace"]
    error_message = "A tarefa tem os containers schema, temporal e namespace."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this.container_definitions)[1].dependsOn == [{ containerName = "schema", condition = "SUCCESS" }]
    error_message = "O servidor só parte depois do sucesso do schema."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this.container_definitions)[2].dependsOn == [{ containerName = "temporal", condition = "HEALTHY" }]
    error_message = "O namespace espera o servidor saudável."
  }

  assert {
    condition     = [for container in jsondecode(aws_ecs_task_definition.this.container_definitions) : container.essential] == [false, true, false]
    error_message = "Só o servidor é essencial: schema e namespace saem depois de terminar."
  }
}

run "floci_starts_all_containers_and_retries" {
  command = plan

  variables {
    start_order = "retry"
  }

  assert {
    condition = !anytrue([
      for container in jsondecode(aws_ecs_task_definition.this.container_definitions) : contains(keys(container), "dependsOn")
    ])
    error_message = "No modo retry, nenhum container espera outro na partida."
  }

  assert {
    condition     = { for variable in jsondecode(aws_ecs_task_definition.this.container_definitions)[1].environment : variable.name => variable.value }["TEMPORAL_START_RETRY"] == "true"
    error_message = "No modo retry, o servidor tenta de novo até o schema existir."
  }
}

run "rejects_unknown_start_order" {
  command = plan

  variables {
    start_order = "parallel"
  }

  expect_failures = [var.start_order]
}

run "database_password_only_from_the_secret" {
  command = plan

  assert {
    condition = alltrue([
      for container in slice(jsondecode(aws_ecs_task_definition.this.container_definitions), 0, 2) :
      length(container.secrets) == 1 && container.secrets[0].valueFrom == var.database.password_secret_arn
    ])
    error_message = "O schema e o servidor recebem a senha só pelo segredo."
  }

  assert {
    condition = !anytrue([
      for container in jsondecode(aws_ecs_task_definition.this.container_definitions) :
      contains([for variable in container.environment : variable.name], "POSTGRES_PWD")
    ])
    error_message = "A senha nunca entra como variável de ambiente em texto."
  }
}

run "server_environment_and_dynamic_config" {
  command = plan

  assert {
    condition     = { for variable in jsondecode(aws_ecs_task_definition.this.container_definitions)[1].environment : variable.name => variable.value }["NUM_HISTORY_SHARDS"] == "4"
    error_message = "O servidor nasce com 4 shards por padrão."
  }

  assert {
    condition     = jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this.container_definitions)[1].environment : variable.name => variable.value }["TEMPORAL_DYNAMIC_CONFIG"]) == { "system.forceSearchAttributesCacheRefreshOnRead" = [{ value = true }] }
    error_message = "Cada chave do dynamic config vira uma lista com o valor."
  }

  assert {
    condition     = { for variable in jsondecode(aws_ecs_task_definition.this.container_definitions)[2].environment : variable.name => variable.value }["TEMPORAL_SEARCH_ATTRIBUTES"] == "workspaceId=Keyword"
    error_message = "O namespace recebe os atributos como nome=Tipo."
  }
}

run "one_server_at_a_time_and_stable_name" {
  command = plan

  assert {
    condition     = aws_ecs_service.this.deployment_maximum_percent == 100 && aws_ecs_service.this.deployment_minimum_healthy_percent == 0
    error_message = "A troca para o servidor velho antes de partir o novo: nunca dois contra o mesmo banco."
  }

  assert {
    condition     = aws_ecs_service.this.wait_for_steady_state
    error_message = "O apply espera o servidor estável."
  }

  assert {
    condition     = aws_service_discovery_service.this.name == "temporal" && output.address == "temporal.local.process-platform.internal:7233"
    error_message = "O endereço é o nome do Cloud Map na porta 7233."
  }

  assert {
    condition     = aws_cloudwatch_log_group.this.name == "/ecs/temporal"
    error_message = "O log group é /ecs/<nome>."
  }
}

run "rejects_unknown_attribute_type" {
  command = plan

  variables {
    search_attributes = { workspaceId = "Uuid" }
  }

  expect_failures = [var.search_attributes]
}
