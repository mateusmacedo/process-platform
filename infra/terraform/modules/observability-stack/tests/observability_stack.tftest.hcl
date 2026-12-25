mock_provider "aws" {
  override_during = plan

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

  mock_resource "aws_secretsmanager_secret" {
    defaults = { arn = "arn:aws:secretsmanager:us-east-1:111122223333:secret:grafana-admin-AbCdEf" }
  }
}

variables {
  cluster_arn         = "arn:aws:ecs:us-east-1:111122223333:cluster/process-platform-local"
  vpc_id              = "vpc-1"
  subnet_ids          = ["subnet-1", "subnet-2"]
  security_group_ids  = ["sg-observability"]
  listener_arn        = "arn:aws:elasticloadbalancing:us-east-1:111122223333:listener/app/alb/1/2"
  grafana_root_url    = "https://localhost:8443/grafana/"
  ecr_repository_arns = ["arn:aws:ecr:us-east-1:111122223333:repository/process-platform-tempo"]

  images = {
    collector  = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-otel-collector:0.160.0"
    tempo      = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-tempo:3.0.0"
    loki       = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-loki:3.7.7"
    prometheus = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-prometheus:v3.14.0"
    grafana    = "111122223333.dkr.ecr.us-east-1.amazonaws.com/process-platform-grafana:13.2.1"
  }

  service_discovery_namespace = {
    id   = "ns-123"
    name = "local.process-platform.internal"
  }
}

run "one_service_per_component" {
  command = plan

  assert {
    condition     = toset(keys(aws_ecs_service.this)) == toset(["otel-collector", "tempo", "loki", "prometheus", "grafana"])
    error_message = "Um serviço ECS por componente."
  }

  assert {
    condition     = toset([for name, discovery in aws_service_discovery_service.this : discovery.name]) == toset(["otel-collector", "tempo", "loki", "prometheus", "grafana"])
    error_message = "Cada componente tem nome no Cloud Map."
  }

  assert {
    condition     = output.otlp_endpoint == "http://otel-collector.local.process-platform.internal:4318"
    error_message = "O endereço OTLP é o nome do Cloud Map na porta 4318."
  }
}

run "collector_runs_the_versioned_config_at_info_level" {
  command = plan

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].command == ["--config=env:OTEL_CONFIG", "--config=env:LOG_SOURCES_CONFIG"]
    error_message = "A configuração chega por variável de ambiente."
  }

  assert {
    condition     = yamldecode(jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment[0].value).service.telemetry.logs.level == "info"
    error_message = "O Collector não roda em debug."
  }

  assert {
    condition     = !contains(keys(yamldecode(jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment[0].value).exporters), "debug")
    error_message = "A pilha não tem exportador de depuração."
  }

  assert {
    condition     = yamldecode(jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment[0].value).processors.redaction.allow_all_keys == false
    error_message = "A lista de atributos é fechada."
  }

  assert {
    condition     = { for variable in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment : variable.name => variable.value }["TRACE_SAMPLING_PERCENTAGE"] == "100"
    error_message = "A amostragem padrão é 100%."
  }
}

run "tempo_config_is_written_before_tempo_starts" {
  command = plan

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["tempo"].container_definitions)[1].dependsOn == [{ containerName = "config", condition = "SUCCESS" }]
    error_message = "O Tempo só parte com a configuração gravada."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["tempo"].container_definitions)[0].image == var.images.grafana
    error_message = "A gravação reaproveita a imagem do Grafana."
  }
}

run "grafana_requires_login_behind_the_https_listener" {
  command = plan

  assert {
    condition = alltrue([
      for name, expected in { GF_AUTH_ANONYMOUS_ENABLED = "false", GF_USERS_ALLOW_SIGN_UP = "false", GF_SERVER_SERVE_FROM_SUB_PATH = "true" } :
      { for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }[name] == expected
    ])
    error_message = "Sem acesso anônimo, sem cadastro e servindo no sub-path."
  }

  assert {
    condition     = !contains([for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name], "GF_SECURITY_ADMIN_PASSWORD")
    error_message = "A senha nunca entra como variável de ambiente em texto."
  }
}

run "fargate_tasks_have_an_accepted_size" {
  command = plan

  assert {
    condition = alltrue([
      for name, task in aws_ecs_task_definition.this :
      task.cpu == "256" && contains(["512", "1024", "2048"], task.memory)
      if contains(task.requires_compatibilities, "FARGATE")
    ])
    error_message = "Com 256 de CPU, o Fargate aceita 512, 1024 ou 2048 MiB."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].memory == 256
    error_message = "O teto do container do Collector não acompanha o da tarefa."
  }
}

run "no_container_asks_for_root" {
  command = plan

  assert {
    condition = alltrue(flatten([
      for name, task in aws_ecs_task_definition.this : [
        for container in jsondecode(task.container_definitions) : !contains(keys(container), "user") && !contains(keys(container), "privileged")
      ]
    ]))
    error_message = "Os containers usam o usuário sem root da imagem oficial."
  }
}

run "rejects_memory_limit_above_the_container" {
  command = plan

  variables {
    collector_memory = { container = 256, limit = 300, spike = 40 }
  }

  expect_failures = [var.collector_memory]
}

run "rejects_small_grafana" {
  command = plan

  variables {
    grafana_memory = 384
  }

  expect_failures = [var.grafana_memory]
}

run "collector_reads_only_the_service_log_groups" {
  command = plan

  assert {
    condition     = toset(flatten([for statement in data.aws_iam_policy_document.collector_logs.statement : statement.actions])) == toset(["logs:DescribeLogGroups", "logs:FilterLogEvents"])
    error_message = "A role do Collector só lista e lê log."
  }

  assert {
    condition = toset(data.aws_iam_policy_document.collector_logs.statement[1].resources) == toset([
      "arn:aws:logs:us-east-1:111122223333:log-group:/aws/lambda/*",
      "arn:aws:logs:us-east-1:111122223333:log-group:/ecs/backoffice-bff*",
      "arn:aws:logs:us-east-1:111122223333:log-group:/ecs/run-worker*",
      "arn:aws:logs:us-east-1:111122223333:log-group:/ecs/activity-worker*",
    ])
    error_message = "A leitura vale só para os grupos dos serviços."
  }

  assert {
    condition     = !contains([for variable in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment : variable.name], "AWS_ENDPOINT_URL")
    error_message = "Sem a variável, o Collector não recebe endereço nem credencial fixa."
  }

  assert {
    condition = alltrue([
      for prefix in ["/aws/lambda/", "/ecs/backoffice-bff", "/ecs/run-worker", "/ecs/activity-worker"] :
      strcontains({ for variable in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment : variable.name => variable.value }["LOG_SOURCES_CONFIG"], "prefix: ${prefix}")
    ])
    error_message = "Falta um receiver para um dos prefixos."
  }
}

run "floci_endpoint_is_opt_in" {
  command = plan

  variables {
    aws_endpoint_url = "http://floci:4566"
  }

  assert {
    condition     = { for variable in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].environment : variable.name => variable.value }["AWS_ENDPOINT_URL"] == "http://floci:4566"
    error_message = "O endereço do emulador não chegou ao Collector."
  }
}

run "grafana_links_logs_and_traces" {
  command = plan

  assert {
    condition = alltrue([
      for text in ["{__value.raw}", "{__trace.traceId}"] :
      strcontains({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["DATASOURCES"], format("%s%s", "$$", text))
    ])
    error_message = "A variável do link precisa chegar ao provisionamento com o cifrão dobrado."
  }
}

run "grafana_provisions_the_run_dashboard" {
  command = plan

  assert {
    condition     = jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["RUNS_DASHBOARD"]).uid == "execucao"
    error_message = "O painel da execução precisa chegar ao container do Grafana."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].command[0], "\"$RUNS_DASHBOARD\" > /tmp/provisioning/dashboards-json/runs.json")
    error_message = "O container precisa gravar o painel da execução antes de partir o Grafana."
  }

  assert {
    condition = alltrue([
      for panel in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["RUNS_DASHBOARD"]).panels :
      panel.datasource.uid == "loki"
    ])
    error_message = "As medidas de negócio só existem como linha de log: o painel lê o Loki."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["RUNS_DASHBOARD"]).panels :
      strcontains(panel.targets[0].expr, "MessageDeliveries") && strcontains(panel.targets[0].expr, "sum by (resultado)") && strcontains(panel.targets[0].expr, "resultado=\"result\"")
    ])
    error_message = "O painel da execução precisa mostrar as mensagens por resultado."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["RUNS_DASHBOARD"]).panels :
      strcontains(panel.targets[0].expr, "guardada=\"MessageRetentionTime\"") && strcontains(panel.targets[0].expr, "unwrap guardada")
    ])
    error_message = "O painel da execução precisa mostrar o tempo que a mensagem ficou guardada."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["RUNS_DASHBOARD"]).panels :
      strcontains(panel.targets[0].expr, "MessageExpired")
    ])
    error_message = "O painel da execução precisa mostrar as mensagens guardadas que venceram."
  }
}

run "rejects_a_prefix_that_reaches_the_stack_itself" {
  command = plan

  variables {
    log_group_prefixes = { all_ecs = "/ecs/" }
  }

  expect_failures = [var.log_group_prefixes]
}

run "loki_keeps_writing_while_the_disk_has_room" {
  command = plan

  assert {
    condition     = yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[0].environment : variable.name => variable.value }["LOKI_CONFIG"]).ingester.wal.disk_full_threshold == 0.93
    error_message = "O Loki precisa gravar com o disco acima de 90% e parar antes de ele acabar para o usuário, em 95%."
  }
}

run "prometheus_receives_otlp_and_keeps_exemplars" {
  command = plan

  assert {
    condition = alltrue([
      for flag in ["--web.enable-otlp-receiver", "--enable-feature=exemplar-storage,created-timestamp-zero-ingestion", "--storage.tsdb.retention.time=24h"] :
      strcontains(jsondecode(aws_ecs_task_definition.this["prometheus"].container_definitions)[0].command[0], flag)
    ])
    error_message = "Falta uma opção de partida do Prometheus."
  }

  assert {
    condition     = strcontains({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["DATASOURCES"], "exemplarTraceIdDestinations")
    error_message = "O datasource do Prometheus precisa ligar o exemplo ao trace."
  }

  assert {
    condition     = length(jsonencode(jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions))) < 65536
    error_message = "A definição da tarefa do Grafana passou do limite do ECS."
  }
}
