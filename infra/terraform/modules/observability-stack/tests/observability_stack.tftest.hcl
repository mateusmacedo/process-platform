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
      "arn:aws:logs:us-east-1:111122223333:log-group:/ecs/access*",
      "arn:aws:logs:us-east-1:111122223333:log-group:/ecs/backoffice*",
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
      for prefix in ["/aws/lambda/", "/ecs/access", "/ecs/backoffice", "/ecs/run-worker", "/ecs/activity-worker"] :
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
    condition     = jsondecode(local.grafana_dashboard_json["runs"]).uid == "execucao"
    error_message = "O painel da execução precisa chegar ao container do Grafana."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].command[0], "\"$RUNS_DASHBOARD\" | base64 -d | gzip -d > /tmp/provisioning/dashboards-json/runs.json")
    error_message = "O container precisa gravar o painel da execução antes de partir o Grafana."
  }

  assert {
    condition = alltrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      panel.datasource.uid == "loki"
    ])
    error_message = "As medidas de negócio só existem como linha de log: o painel lê o Loki."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "MessageDeliveries") && strcontains(panel.targets[0].expr, "sum by (resultado)") && strcontains(panel.targets[0].expr, "resultado=\"result\"")
    ])
    error_message = "O painel da execução precisa mostrar as mensagens por resultado."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "guardada=\"MessageRetentionTime\"") && strcontains(panel.targets[0].expr, "unwrap guardada")
    ])
    error_message = "O painel da execução precisa mostrar o tempo que a mensagem ficou guardada."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "BoundaryTriggered") && strcontains(panel.targets[0].expr, "sum by (gatilho)") && strcontains(panel.targets[0].expr, "gatilho=\"trigger\"")
    ])
    error_message = "O painel da execução precisa mostrar as bordas disparadas por gatilho."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "atraso=\"TimerFireDelay\"") && strcontains(panel.targets[0].expr, "unwrap atraso")
    ])
    error_message = "O painel da execução precisa mostrar o atraso do disparo por tempo."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "ScopeTerminated") && strcontains(panel.targets[0].expr, "sum by (nivel)") && strcontains(panel.targets[0].expr, "nivel=\"level\"")
    ])
    error_message = "O painel da execução precisa mostrar os términos por nível."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "StartOccurrences") && strcontains(panel.targets[0].expr, "sum by (gatilho, resultado)") && strcontains(panel.targets[0].expr, "gatilho=\"trigger\", resultado=\"result\"")
    ])
    error_message = "O painel da execução precisa mostrar as ocorrências dos Inícios por evento."
  }

  assert {
    condition = alltrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      try(panel.options.reduceOptions.values, false) if panel.type == "stat"
    ])
    error_message = "O total do período mostra um número por medida, e não só o da última linha."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["runs"]).panels :
      strcontains(panel.targets[0].expr, "MessageExpired")
    ])
    error_message = "O painel da execução precisa mostrar as mensagens guardadas que venceram."
  }

  assert {
    condition = alltrue([
      for measure in ["RunTransitions", "RequestRefusals", "MilestoneAnswer|CapacityExpiry", "num incidente"] :
      strcontains(local.grafana_dashboard_json["runs"], measure)
    ])
    error_message = "O painel da execução precisa mostrar encerramentos, recusas, descartes de marco e de vaga e incidentes."
  }
}

run "grafana_dashboards_travel_compressed" {
  command = plan

  assert {
    condition = alltrue([
      for name, content in local.grafana_dashboard_json :
      { for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["${upper(name)}_DASHBOARD"] == base64gzip(content)
    ])
    error_message = "O painel vai comprimido: a definição da tarefa tem de caber em 64 KiB."
  }
}

run "collector_sends_the_measures_of_each_instance" {
  command = plan

  assert {
    condition = (
      yamldecode(file("${path.module}/config/collector.yaml")).service.pipelines["metrics/instances"].receivers == ["otlp"] &&
      yamldecode(file("${path.module}/config/collector.yaml")).service.pipelines["metrics/instances"].exporters == ["otlp_http/prometheus"]
    )
    error_message = "As medidas por instância vão do serviço ao Prometheus."
  }

  assert {
    condition = alltrue([
      for step in ["filter/instance_metrics", "transform/instance_labels"] :
      contains(yamldecode(file("${path.module}/config/collector.yaml")).service.pipelines["metrics/instances"].processors, step)
    ])
    error_message = "Só a medida da JVM passa, e só com os rótulos da lista."
  }
}

run "collector_allows_the_shared_span_attributes" {
  command = plan

  assert {
    condition = yamldecode(one([
      for variable in one([
        for container in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions) :
        container if container.name == "otel-collector"
      ]).environment : variable.value if variable.name == "OTEL_CONFIG"
      ])).processors.redaction.allowed_keys == jsondecode(
      file("${path.module}/../../../../packages/contracts/telemetry/span-attributes.json")
    ).attributes
    error_message = "A lista do Collector é a do span-attributes.json, a mesma dos serviços."
  }
}

run "grafana_provisions_a_dashboard_per_domain" {
  command = plan

  assert {
    condition = alltrue([
      for name, uid in { BOARD = "quadro", TASKS = "tarefas", INTEGRATIONS = "integracoes", ACCESS = "autorizacao", REALTIME = "tempo-real", MESSAGES = "mensagens" } :
      jsondecode(local.grafana_dashboard_json[lower(name)]).uid == uid
      && strcontains(jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].command[0], format("\"$%s_DASHBOARD\" | base64 -d | gzip -d > /tmp/provisioning/dashboards-json/%s.json", name, lower(name)))
    ])
    error_message = "Cada domínio tem um painel, gravado antes de o Grafana partir."
  }

  assert {
    condition = alltrue([
      for name, measures in {
        BOARD        = ["CardMoveLatency", "MilestoneToCardDelay", "RequestRefusals", "card.start-requested.v1", "Waiting occurrence handled"]
        TASKS        = ["HumanWaitTime", "RequestRefusals"]
        INTEGRATIONS = ["Delivery attempt finished", "RequestRefusals", "ConnectorCallDuration", "ConnectorFailures"]
        ACCESS       = ["RequestRefusals", "mdc.code", "directory_", "jvm_cpu_recent_utilization_ratio", "jvm_memory_used_bytes", "AccessUnavailable", "ReplayedRequests", "RequestsInProgress", "UnkeptFieldVerdicts", "WorkspaceSwitches"]
        REALTIME     = ["RealtimeOpenConnections", "RealtimeConnectionDuration", "RealtimeOwnerQueries", "RealtimeEventsSent", "RequestRefusals", "ClientWebVital", "ClientScreenReady", "ClientActionAbandoned", "ClientMeasuresUnrecorded", "ClientSimulationVerified", "ClientRecheckBlocked"]
        MESSAGES     = ["MessageAge", "OutboxPending"]
        ASSISTANCE   = ["SuggestionStageMillis", "SuggestionFirstPartMillis", "ToolCalls", "PartsRejected", "SpendRefusals", "SpendHeldAtMaximum", "SpendOverrun", "SuggestionRetries", "SuggestionRefusals", "SuggestionCancellations", "SuggestionResolutions", "AccessUnavailable", "WriteDisputes", "SpendCommittedPercent", "ProviderTurns", "ProviderTurnMillis", "ProviderTokens", "ProviderCostMicros", "ProviderCircuitOpen", "RequestRefusals", "unguaranteedData", "PathExplanations", "PathExplanationLimitations", "FillContextSources", "FillContextOmittedData"]
      } :
      alltrue([for measure in measures : strcontains(local.grafana_dashboard_json[lower(name)], measure)])
    ])
    error_message = "Falta uma medida no painel do domínio dela."
  }

  assert {
    condition = alltrue([
      for expr in [
        "sum by (fronteira, origem) (count_over_time({service_name=\"backoffice-bff\"} |= `\"Name\":\"ClientSimulationVerified\"` | json fronteira=\"Boundary\", origem=\"Origin\" | __error__=`` [$__auto]))",
        "quantile_over_time(0.75, {service_name=\"backoffice-bff\"} |= `\"Name\":\"ClientSimulationVerified\"` | json fronteira=\"Boundary\", origem=\"Origin\", valor=\"ClientSimulationVerified\" | unwrap valor | __error__=`` [$__auto]) by (fronteira, origem)",
      ] :
      anytrue([
        for panel in jsondecode(local.grafana_dashboard_json["realtime"]).panels :
        try(panel.targets[0].expr, "") == expr
      ])
    ])
    error_message = "O painel do BFF mostra as verificações de regra e o tempo até elas, por fronteira e por origem."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["realtime"]).panels :
      try(panel.targets[0].expr, "") == "sum by (etapa, motivo) (count_over_time({service_name=\"backoffice-bff\"} |= `\"Name\":\"ClientRecheckBlocked\"` | json etapa=\"Stage\", motivo=\"Reason\" | __error__=`` [$__auto]))"
    ])
    error_message = "O painel do BFF mostra as releituras barradas, por etapa e por motivo."
  }

  assert {
    condition = alltrue([
      for expr in [
        "sum by (intencao) (sum_over_time({service_name=\"assistance\"} |= `\"Name\":\"FillContextSources\"` | json intencao=\"intent\", total=\"FillContextSources\" | unwrap total | __error__=`` [$__auto]))",
        "sum by (intencao) (sum_over_time({service_name=\"assistance\"} |= `\"Name\":\"FillContextOmittedData\"` | json intencao=\"intent\", total=\"FillContextOmittedData\" | unwrap total | __error__=`` [$__auto]))",
      ] :
      anytrue([
        for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels :
        try(panel.targets[0].expr, "") == expr
      ])
    ])
    error_message = "O painel da operação assistida mostra as fontes e os dados omitidos do contexto de preenchimento."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels :
      strcontains(try(panel.targets[0].expr, ""), "{service_name=\"assistance\"} |= `\"Name\":\"SuggestionResolutions\"`")
      && strcontains(try(panel.targets[0].expr, ""), "sum by (intencao, decisao)")
      && strcontains(try(panel.targets[0].expr, ""), "intencao=\"intent\", decisao=\"resolution\"")
    ])
    error_message = "O painel da operação assistida mostra, por intenção, o que a pessoa fez com a sugestão."
  }

  assert {
    condition = alltrue([
      for expr in [
        "sum by (codigo) (count_over_time({service_name=\"assistance\"} |= `\"Name\":\"RequestRefusals\"` | json codigo=\"code\" [$__auto]))",
        "sum(sum_over_time({service_name=\"assistance-consumer\"} |= `Suggestion answered` | regexp `unguaranteedData=(?P<dados>\\d+)` | unwrap dados | __error__=`` [$__auto]))",
      ] :
      anytrue([
        for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels :
        try(panel.targets[0].expr, "") == expr
      ])
    ])
    error_message = "O painel da operação assistida mostra os pedidos recusados por código e os dados não garantidos das respostas."
  }

  assert {
    condition = alltrue([
      for expr in [
        "sum by (desfecho) (count_over_time({service_name=\"assistance\"} |= `\"Name\":\"PathExplanations\"` | json desfecho=\"outcome\" [$__auto]))",
        "sum by (codigo) (sum_over_time({service_name=\"assistance\"} |= `\"Name\":\"PathExplanationLimitations\"` | json codigo=\"code\", total=\"PathExplanationLimitations\" | unwrap total | __error__=`` [$__auto]))",
      ] :
      anytrue([
        for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels :
        try(panel.targets[0].expr, "") == expr
      ])
    ])
    error_message = "O painel da operação assistida mostra as explicações de caminho por desfecho e as limitações delas por código."
  }

  assert {
    condition = alltrue([
      for expr in [
        "sum by (fornecedor, estado) (count_over_time({service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderTurns\"` | json fornecedor=\"Provider\", estado=\"Status\" [$__auto]))",
        "quantile_over_time(0.5, {service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderTurnMillis\"` | json fornecedor=\"Provider\", duracao=\"ProviderTurnMillis\" | unwrap duracao | __error__=`` [$__auto]) by (fornecedor)",
        "quantile_over_time(0.95, {service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderTurnMillis\"` | json fornecedor=\"Provider\", duracao=\"ProviderTurnMillis\" | unwrap duracao | __error__=`` [$__auto]) by (fornecedor)",
        "sum by (fornecedor, tipo) (sum_over_time({service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderTokens\"` | json fornecedor=\"Provider\", tipo=\"Kind\", tokens=\"ProviderTokens\" | unwrap tokens | __error__=`` [$__auto]))",
        "sum by (fornecedor) (sum_over_time({service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderCostMicros\"` | json fornecedor=\"Provider\", custo=\"ProviderCostMicros\" | unwrap custo | __error__=`` [$__auto]))",
        "sum by (fornecedor) (count_over_time({service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderCircuitOpen\"` | json fornecedor=\"Provider\" [$__auto]))",
      ] :
      contains(flatten([
        for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels :
        [for target in try(panel.targets, []) : try(target.expr, "")]
      ]), expr)
    ])
    error_message = "O painel da operação assistida mostra voltas, tempo, tokens por tipo, custo e recusas do disjuntor por fornecedor."
  }

  assert {
    condition = alltrue([
      for uid, expr in {
        "assistencia-fornecedor-indisponivel"     = "sum by (fornecedor) (count_over_time({service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderCircuitOpen\"` | json fornecedor=\"Provider\" [5m]))"
        "assistencia-fornecedor-sem-configuracao" = "sum by (fornecedor) (count_over_time({service_name=\"assistance-consumer\"} |= `\"Name\":\"ProviderTurns\"` | json fornecedor=\"Provider\", estado=\"Status\" | estado=\"MISCONFIGURED\" [5m]))"
      } :
      try(one([
        for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
        rule.data[0].model.expr == expr && rule.data[0].relativeTimeRange.from == 300 && rule.data[1].model.conditions[0].evaluator.type == "gt" && rule.data[1].model.conditions[0].evaluator.params[0] == 0
        if rule.uid == uid
      ]), false)
    ])
    error_message = "Faltam os alertas de fornecedor indisponível e sem configuração, por fornecedor, em 5 minutos."
  }

  assert {
    condition     = strcontains(local.grafana_dashboard_json["access"], "{service_name=~\\\"access|process|run|task\\\"} |= `\\\"Name\\\":\\\"ReplayedRequests")
    error_message = "As repetições com a mesma chave aparecem para o access, o process, o run e o task."
  }

  assert {
    condition = alltrue(flatten([
      for name in ["BOARD", "TASKS", "INTEGRATIONS", "ACCESS", "REALTIME", "MESSAGES", "ASSISTANCE"] : [
        for panel in jsondecode(local.grafana_dashboard_json[lower(name)]).panels :
        panel.type == "alertlist" || try(panel.datasource.uid, "") == "loki" || strcontains(try(panel.targets[0].expr, ""), "jvm_") || try(panel.targets[0].namespace, "") == "AWS/SQS"
      ]
    ]))
    error_message = "As medidas de negócio só existem como linha de log: o painel lê o Loki. As exceções são a medida da JVM por instância e a da própria fila."
  }

  assert {
    condition = alltrue(flatten([
      for name, measures in {
        board        = { DeletedWorkspaceRefusals = "=~\"board|board-consumer\"", WorkspaceStatusUnavailable = "=\"board-consumer\"" }
        integrations = { DeletedWorkspaceRefusals = "=~\"integration|integration-consumer\"", WorkspaceStatusUnavailable = "=~\"integration|integration-consumer\"" }
        runs         = { DeletedWorkspaceRefusals = "=\"run-worker\"", WorkspaceStatusUnavailable = "=\"run-worker\"" }
        } : [
        for measure, services in measures : anytrue([
          for panel in jsondecode(local.grafana_dashboard_json[name]).panels :
          strcontains(try(panel.targets[0].expr, ""), "{service_name${services}} |= `\"Name\":\"${measure}\"`")
          && strcontains(try(panel.targets[0].expr, ""), "sum by (effect)")
        ])
      ]
    ]))
    error_message = "Os painéis do quadro, das integrações e da execução precisam mostrar, por effect, as recusas de espaço excluído e a situação sem resposta."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["integrations"]).panels :
      strcontains(try(panel.targets[0].expr, ""), "{service_name=\"run\"} |= `\"Name\":\"FieldCheckOverrides\"`")
    ])
    error_message = "O painel das integrações precisa mostrar as exceções da conferência no incidente."
  }

  assert {
    condition = alltrue([
      for name, services in {
        access       = "=~\"assistance|assistance-consumer|board|integration|process|run|run-worker|task\""
        assistance   = "=~\"assistance|assistance-consumer\""
        board        = "=\"board\""
        integrations = "=\"integration\""
        runs         = "=~\"run|run-worker\""
        tasks        = "=\"task\""
        } : anytrue([
          for panel in jsondecode(local.grafana_dashboard_json[name]).panels :
          strcontains(try(panel.targets[0].expr, ""), "{service_name${services}} |= `\"Name\":\"AccessUnavailable\"`")
          && strcontains(try(panel.targets[0].expr, ""), "reason=\"reason\"")
      ])
    ])
    error_message = "O painel de cada serviço que consulta o access mostra, por motivo, o que ficou sem resposta; o da autorização mostra todos, inclusive o process, que não tem painel próprio."
  }
}

run "grafana_shows_the_field_check_batch" {
  command = plan

  assert {
    condition = alltrue([
      for measure in ["FieldCheckBatchDuration", "FieldCheckBatchAccepted", "FieldCheckBatchRefused", "FieldCheckBatchUnavailable"] : anytrue(flatten([
        for panel in jsondecode(local.grafana_dashboard_json["integrations"]).panels : [
          for target in panel.targets : strcontains(try(target.expr, ""), "{service_name=\"activity-worker\"} |= `\"Name\":\"${measure}\"`")
        ]
      ]))
    ])
    error_message = "O painel de integrações mostra os lotes por resultado, os valores por veredito e a duração da conferência em lote."
  }

  assert {
    condition = anytrue([
      for panel in jsondecode(local.grafana_dashboard_json["integrations"]).panels :
      strcontains(try(panel.targets[0].expr, ""), "|= `field_check_batch`") && strcontains(try(panel.targets[0].expr, ""), "sum by (codes)")
    ])
    error_message = "O painel mostra os motivos que a linha field_check_batch registra."
  }

  assert {
    condition = one([
      for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
      strcontains(rule.data[0].model.expr, "result!~\"rate_limited|too_many_checked_values\"") if rule.uid == "conferencia-lote-falhando"
    ])
    error_message = "O limite estourado e o teto de valores não alertam."
  }
}

run "grafana_alerts_on_failure_queues_outbox_incidents_and_panel_errors" {
  command = plan

  assert {
    condition     = toset([for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules : rule.uid]) == toset(["outbox-parada", "incidente-aberto", "erro-servidor-painel", "access-instancia-fora", "access-indisponivel", "tela-lenta", "interacao-lenta", "assistencia-falhas", "assistencia-gasto-perto-do-teto", "assistencia-teto-de-gasto", "assistencia-fornecedor-indisponivel", "assistencia-fornecedor-sem-configuracao", "conferencia-lote-falhando", "conferencia-lote-indisponivel"])
    error_message = "A outbox parada, o incidente aberto, o erro no servidor do painel, a falta de instância do access, a falta de resposta dele, a tela lenta para carregar ou responder, a falha e o gasto da operação assistida e a conferência em lote que falha ou fica sem resposta têm alerta."
  }

  assert {
    condition = alltrue([
      for rule in concat(
        jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules,
        jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["QUEUE_ALERT"]).groups[0].rules,
      ) : rule.noDataState == "OK" && rule.execErrState == "Error"
    ])
    error_message = "A falta de dado não é alerta, porque os serviços podem não estar no ar; a consulta que falha é."
  }

  assert {
    condition = alltrue([
      for uid, vital in { "tela-lenta" = "LCP", "interacao-lenta" = "INP" } : one([
        for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules : rule.data[0].model.expr if rule.uid == uid
      ]) == "quantile_over_time(0.75, {service_name=\"backoffice-bff\"} |= `\"Name\":\"ClientWebVital\"` | json medida=\"Name\", rota=\"Route\", valor=\"ClientWebVital\" | medida=\"${vital}\" | unwrap valor | __error__=`` [15m]) by (rota) and sum by (rota) (count_over_time({service_name=\"backoffice-bff\"} |= `\"Name\":\"ClientWebVital\"` | json medida=\"Name\", rota=\"Route\" | medida=\"${vital}\" | __error__=`` [15m])) >= 10"
    ])
    error_message = "A tela lenta só alerta com pelo menos 10 amostras da rota em 15 minutos."
  }

  assert {
    condition = alltrue([
      for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
      anytrue([
        for name in ["runs", "messages", "logs", "access", "realtime", "assistance", "integrations"] :
        jsondecode(local.grafana_dashboard_json[name]).uid == rule.dashboardUid
        && contains([for panel in jsondecode(local.grafana_dashboard_json[name]).panels : panel.id], rule.panelId)
      ])
    ])
    error_message = "O alerta leva a um gráfico que existe."
  }

  assert {
    condition = one([
      for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
      rule.data[0].model.expr if rule.uid == "access-indisponivel"
    ]) == "sum by (service_name) (count_over_time({service_name=~\".+\"} |= `Access unavailable service=` [10m]))"
    error_message = "O alerta lê a linha que os serviços e o worker escrevem quando o access não responde."
  }

  assert {
    condition = strcontains(one([
      for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
      rule.data[0].model.expr if rule.uid == "assistencia-falhas"
    ]), "and sum(count_over_time({service_name=\"assistance-consumer\"} |= `Suggestion answered` | regexp `outcome=(?P<outcome>\\w+)` | outcome!~\"already_concluded|in_progress\" [15m])) >= 5")
    error_message = "A taxa de falha da operação assistida só alerta com 5 sugestões ou mais na janela."
  }

  assert {
    condition = length(regexall("in_progress", one([
      for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
      rule.data[0].model.expr if rule.uid == "assistencia-falhas"
    ]))) == 3
    error_message = "A entrega repetida em andamento fica fora da falha, do total e do mínimo de sugestões."
  }

  assert {
    condition = alltrue([
      for line in ["Suggestion not answered", "Workspace not closed"] : anytrue([
        for panel in jsondecode(local.grafana_dashboard_json["messages"]).panels :
        panel.title == "Mensagens que falharam" && strcontains(panel.targets[0].expr, line)
      ])
    ])
    error_message = "O painel das mensagens que falharam conta as linhas de falha do consumidor do assistance."
  }

  # WHY: o run-worker repete a linha no máximo a cada 4 minutos enquanto a etapa
  # espera; uma janela de 5 minutos fecharia o alerta a um atraso da repetição.
  assert {
    condition = one([
      for rule in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["ALERT_RULES"]).groups[0].rules :
      rule.data[0].relativeTimeRange.from if rule.uid == "access-indisponivel"
    ]) == 600
    error_message = "O alerta do access olha os últimos 10 minutos, para não se apagar com a etapa ainda parada."
  }

  assert {
    condition     = one(jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["QUEUE_ALERT"]).groups[0].rules).data[0].model.dimensions.QueueName == ["QUEUE_NAME"]
    error_message = "A regra da fila de falha é um modelo, preenchido na partida."
  }

  assert {
    condition = alltrue([
      for entry in [
        "board-inbox=process-platform-local-board-inbox-dlq",
        "task-inbox=process-platform-local-task-inbox-dlq",
        "run-inbox=process-platform-local-run-inbox-dlq",
        "integration-inbox=process-platform-local-integration-inbox-dlq",
        "integration-deliveries=process-platform-local-integration-deliveries-dlq",
        "assistance-inbox=process-platform-local-assistance-inbox-dlq",
        "assistance-suggestions=process-platform-local-assistance-suggestions-dlq",
        "access-batches=access-consumer-local-failed-batches",
        "board-batches=board-consumer-local-failed-batches",
        "integration-batches=integration-consumer-local-failed-batches",
        "run-batches=run-consumer-local-failed-batches",
        "task-batches=task-consumer-local-failed-batches",
      ] : contains(split(" ", { for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["FAILURE_QUEUES"]), entry)
    ])
    error_message = "Toda fila de falha do runbook tem alerta."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].command[0], "> \"/tmp/provisioning/alerting/$${entry%%=*}.yaml\"; done && exec /run.sh")
    error_message = "O container precisa gravar uma regra por fila antes de partir o Grafana."
  }
}

run "grafana_shows_and_alerts_on_the_waiting_queues_of_the_assistance" {
  command = plan

  assert {
    condition = alltrue([
      for metric in ["ApproximateNumberOfMessagesVisible", "ApproximateAgeOfOldestMessage"] : anytrue([
        for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels :
        try(panel.datasource.uid, "") == "cloudwatch"
        && try(panel.targets[0].namespace, "") == "AWS/SQS"
        && try(panel.targets[0].metricName, "") == metric
        && try(toset(panel.targets[0].dimensions.QueueName), toset([])) == toset(["process-platform-local-assistance-suggestions", "process-platform-local-assistance-inbox"])
      ])
    ])
    error_message = "O painel mostra as mensagens visíveis e a idade da mais antiga das duas filas do consumidor."
  }

  assert {
    condition = { for group in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["WAITING_QUEUE_ALERTS"]).groups : group.rules[0].uid => [
      group.rules[0].data[0].model.dimensions.QueueName[0],
      group.rules[0].data[0].model.metricName,
      tostring(group.rules[0].data[1].model.conditions[0].evaluator.params[0]),
      ] } == {
      "parada-assistance-suggestions" = ["process-platform-local-assistance-suggestions", "ApproximateAgeOfOldestMessage", "300"]
      "parada-assistance-inbox"       = ["process-platform-local-assistance-inbox", "ApproximateAgeOfOldestMessage", "900"]
    }
    error_message = "Cada fila do consumidor tem alerta de fila parada, acima do tempo de uma geração e de uma nova entrega."
  }

  assert {
    condition = alltrue([
      for group in jsondecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["WAITING_QUEUE_ALERTS"]).groups :
      group.rules[0].noDataState == "OK" && group.rules[0].execErrState == "Error"
      && length(group.rules[0].annotations.summary) > 0
      && group.rules[0].dashboardUid == jsondecode(local.grafana_dashboard_json["assistance"]).uid
      && contains([for panel in jsondecode(local.grafana_dashboard_json["assistance"]).panels : panel.id if try(panel.targets[0].metricName, "") == "ApproximateAgeOfOldestMessage"], group.rules[0].panelId)
    ])
    error_message = "O alerta de fila parada diz o que fazer, leva ao gráfico da idade e não toca sem dado."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].command[0], "printf '%s' \"$WAITING_QUEUE_ALERTS\" > /tmp/provisioning/alerting/waiting-queues.yaml")
    error_message = "A regra de fila parada precisa ser gravada antes de o Grafana partir."
  }

  assert {
    condition     = length(aws_ecs_task_definition.this["grafana"].container_definitions) < 65536
    error_message = "A definição da tarefa do Grafana tem de caber em 64 KiB."
  }
}

run "rejects_a_waiting_queue_name_longer_than_the_rule_uid" {
  command = plan

  variables {
    waiting_queues = { "nome-curto-que-passa-do-limite-do-uid" = { name = "fila", stalled_after_seconds = 1 } }
  }

  expect_failures = [var.waiting_queues]
}

run "grafana_reads_the_queue_depth_with_the_task_role" {
  command = plan

  assert {
    condition     = one([for source in yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["DATASOURCES"]).datasources : source.jsonData.authType if source.uid == "cloudwatch"]) == "default"
    error_message = "Sem o endereço do emulador, o Grafana usa a role da tarefa."
  }

  assert {
    condition     = one([for source in yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["DATASOURCES"]).datasources : length(source.secureJsonData) if source.uid == "cloudwatch"]) == 0
    error_message = "Sem o endereço do emulador, o Grafana não recebe credencial fixa."
  }

  assert {
    condition     = one(data.aws_iam_policy_document.grafana_metrics.statement).actions == toset(["cloudwatch:GetMetricData"])
    error_message = "A role do Grafana só lê medida."
  }
}

run "grafana_reads_the_queue_depth_from_the_emulator" {
  command = plan

  variables {
    aws_endpoint_url = "http://floci:4566"
  }

  assert {
    condition     = one([for source in yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["grafana"].container_definitions)[0].environment : variable.name => variable.value }["DATASOURCES"]).datasources : source.jsonData.endpoint if source.uid == "cloudwatch"]) == "http://floci:4566"
    error_message = "O endereço do emulador não chegou ao datasource do CloudWatch."
  }
}

run "rejects_a_failure_queue_name_longer_than_the_rule_uid" {
  command = plan

  variables {
    failure_queues = { "nome-curto-que-passa-do-limite-do-uid" = "fila" }
  }

  expect_failures = [var.failure_queues]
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

run "data_is_kept_for_seven_days_by_default" {
  command = plan

  assert {
    condition = alltrue([
      for name in ["tempo", "loki"] :
      { for variable in jsondecode(aws_ecs_task_definition.this[name].container_definitions)[1].environment : variable.name => variable.value }["DATA_RETENTION"] == "168h"
      && contains(jsondecode(aws_ecs_task_definition.this[name].container_definitions)[1].command, "-config.expand-env=true")
    ])
    error_message = "O Tempo e o Loki guardam 7 dias e leem o prazo do ambiente."
  }

  assert {
    condition     = yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["tempo"].container_definitions)[0].environment : variable.name => variable.value }["TEMPO_CONFIG"]).overrides.defaults.compaction.block_retention == "$${DATA_RETENTION:-168h}"
    error_message = "O Tempo precisa apagar o bloco pelo prazo da variável."
  }

  assert {
    condition     = yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[0].environment : variable.name => variable.value }["LOKI_CONFIG"]).limits_config.retention_period == "$${DATA_RETENTION:-168h}"
    error_message = "O Loki precisa apagar a linha pelo prazo da variável."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["prometheus"].container_definitions)[0].command[0], "--storage.tsdb.retention.time=7d --storage.tsdb.retention.size=1GB")
    error_message = "O Prometheus guarda 7 dias, com teto em disco."
  }
}

run "the_loki_accepts_lines_as_old_as_the_retention" {
  command = plan

  variables {
    data_retention_days = 3
  }

  assert {
    condition     = { for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[1].environment : variable.name => variable.value } == { DATA_RETENTION = "72h", MAX_CHUNK_AGE = "144h" }
    error_message = "O Loki aceita a linha de até metade de max_chunk_age: ele vale o dobro da retenção."
  }

  assert {
    condition     = yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[0].environment : variable.name => variable.value }["LOKI_CONFIG"]).ingester.max_chunk_age == "$${MAX_CHUNK_AGE:-336h}"
    error_message = "O max_chunk_age precisa acompanhar a retenção."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["prometheus"].container_definitions)[0].command[0], "--storage.tsdb.retention.time=3d")
    error_message = "A retenção do Prometheus acompanha a variável."
  }
}

run "each_store_keeps_its_data_in_its_own_efs_access_point" {
  command = plan

  override_resource {
    target          = aws_efs_file_system.data
    values          = { id = "fs-observability" }
    override_during = plan
  }

  override_resource {
    target          = aws_efs_access_point.data["tempo"]
    values          = { id = "fsap-tempo" }
    override_during = plan
  }

  override_resource {
    target          = aws_efs_access_point.data["loki"]
    values          = { id = "fsap-loki" }
    override_during = plan
  }

  override_resource {
    target          = aws_efs_access_point.data["prometheus"]
    values          = { id = "fsap-prometheus" }
    override_during = plan
  }

  assert {
    condition     = toset(keys(aws_efs_access_point.data)) == toset(["tempo", "loki", "prometheus"])
    error_message = "Só o Tempo, o Loki e o Prometheus guardam dado."
  }

  assert {
    condition = alltrue([
      for name, owner in { tempo = 10001, loki = 10001, prometheus = 65534 } :
      aws_efs_access_point.data[name].posix_user[0].uid == owner
      && aws_efs_access_point.data[name].posix_user[0].gid == owner
      && aws_efs_access_point.data[name].root_directory[0].creation_info[0].owner_uid == owner
      && aws_efs_access_point.data[name].root_directory[0].creation_info[0].owner_gid == owner
    ])
    error_message = "O dono do diretório é o usuário da imagem; com outro, o componente não grava."
  }

  assert {
    condition = alltrue([
      for name in ["tempo", "loki", "prometheus"] :
      one([for volume in aws_ecs_task_definition.this[name].volume : volume.efs_volume_configuration[0].authorization_config[0].access_point_id if volume.name == "data"]) == "fsap-${name}"
      && one([for volume in aws_ecs_task_definition.this[name].volume : volume.efs_volume_configuration[0].file_system_id if volume.name == "data"]) == "fs-observability"
      && one([for volume in aws_ecs_task_definition.this[name].volume : volume.efs_volume_configuration[0].transit_encryption if volume.name == "data"]) == "ENABLED"
    ])
    error_message = "Cada tarefa monta o access point dela, com o trânsito cifrado que o ECS exige."
  }

  assert {
    condition = alltrue([
      for name in ["otel-collector", "grafana"] :
      length([for volume in aws_ecs_task_definition.this[name].volume : volume.name if volume.name == "data"]) == 0
    ])
    error_message = "O Collector e o Grafana não guardam dado."
  }

  assert {
    condition = alltrue([
      for name, path in { tempo = "/var/tempo", loki = "/loki", prometheus = "/prometheus" } :
      contains(
        [
          for mount in one([for container in jsondecode(aws_ecs_task_definition.this[name].container_definitions) : container if container.name == name]).mountPoints :
          "${mount.sourceVolume}:${mount.containerPath}"
        ],
        "data:${path}",
      )
    ])
    error_message = "O volume é montado no diretório em que o componente grava."
  }

  assert {
    condition = alltrue([
      for name in ["tempo", "loki", "prometheus"] :
      one([for container in jsondecode(aws_ecs_task_definition.this[name].container_definitions) : container if container.name == name]).stopTimeout == 30
    ])
    error_message = "O componente precisa de tempo para gravar o que está na memória antes de parar."
  }

  assert {
    condition = (
      yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[0].environment : variable.name => variable.value }["LOKI_CONFIG"]).common.path_prefix == "/loki"
      && startswith(yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["tempo"].container_definitions)[0].environment : variable.name => variable.value }["TEMPO_CONFIG"]).storage.trace.local.path, "/var/tempo/")
      && startswith(yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["tempo"].container_definitions)[0].environment : variable.name => variable.value }["TEMPO_CONFIG"]).storage.trace.wal.path, "/var/tempo/")
      && strcontains(jsondecode(aws_ecs_task_definition.this["prometheus"].container_definitions)[0].command[0], "--storage.tsdb.path=/prometheus ")
    )
    error_message = "A configuração precisa gravar dentro do volume."
  }

  assert {
    condition     = tonumber(trimsuffix(yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[0].environment : variable.name => variable.value }["LOKI_CONFIG"]).ingester.wal.replay_memory_ceiling, "MB")) < var.loki_memory
    error_message = "O Loki relê o WAL na partida, e a releitura precisa caber na memória do container."
  }

  assert {
    condition     = aws_efs_file_system.data.encrypted
    error_message = "O sistema de arquivos é cifrado."
  }
}

run "nothing_is_written_when_the_machine_disk_is_full" {
  command = plan

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[0].dependsOn == [{ containerName = "disk-guard", condition = "HEALTHY" }]
    error_message = "O Collector só parte com espaço em disco."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].name == "disk-guard" && jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].essential
    error_message = "O vigia é essencial: a saída dele para o Collector, por onde entram os dados dos serviços."
  }

  assert {
    condition     = strcontains(jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].command[0], "df -P /") && endswith(trimspace(jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].command[0]), "exit 1")
    error_message = "O vigia mede o disco e sai com falha no limite."
  }

  assert {
    condition     = format("0.%s", { for variable in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].environment : variable.name => variable.value }["DISK_LIMIT_PERCENT"]) == format("%.2f", yamldecode({ for variable in jsondecode(aws_ecs_task_definition.this["loki"].container_definitions)[0].environment : variable.name => variable.value }["LOKI_CONFIG"]).ingester.wal.disk_full_threshold)
    error_message = "O vigia e o Loki param no mesmo limite."
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].healthCheck.command[1] == format("test -f %s", { for variable in jsondecode(aws_ecs_task_definition.this["otel-collector"].container_definitions)[1].environment : variable.name => variable.value }["DISK_READY_FILE"])
    error_message = "A saúde do vigia é o arquivo que ele cria quando há espaço."
  }
}

run "rejects_a_fractional_retention" {
  command = plan

  variables {
    data_retention_days = 1.5
  }

  expect_failures = [var.data_retention_days]
}

run "prometheus_receives_otlp_and_keeps_exemplars" {
  command = plan

  assert {
    condition = alltrue([
      for flag in ["--web.enable-otlp-receiver", "--enable-feature=exemplar-storage,created-timestamp-zero-ingestion"] :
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
