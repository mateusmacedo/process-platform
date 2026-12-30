# Pilha local de observabilidade (ADR 0051): Collector, Tempo, Loki, Prometheus
# e Grafana, um serviço ECS por componente, com as imagens oficiais sem
# modificação.

data "aws_region" "current" {}

data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

locals {
  components = toset(["otel-collector", "tempo", "loki", "prometheus", "grafana"])

  hosts = { for name in local.components : name => "${name}.${var.service_discovery_namespace.name}" }

  otlp_endpoint  = "http://${local.hosts["otel-collector"]}:4318"
  grafana_target = "grafana"

  ports = {
    "otel-collector" = [4318, 13133]
    "tempo"          = [3200, 4318]
    "loki"           = [3100]
    "prometheus"     = [9090]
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

  # WHY: a lista de atributos de span é a mesma que os serviços aplicam na origem.
  span_attributes = jsondecode(file("${path.module}/../../../../packages/contracts/telemetry/span-attributes.json")).attributes

  # NOTE: `replace`, e não `templatefile`: o YAML tem `$` e `%` que o modelo
  # interpretaria.
  collector_config = replace(file("${path.module}/config/collector.yaml"), "__SPAN_ATTRIBUTES__", jsonencode(local.span_attributes))

  log_sources_config = templatefile("${path.module}/config/log-sources.yaml.tftpl", {
    sources = var.log_group_prefixes
    region  = data.aws_region.current.region
  })

  # WORKAROUND(floci-2.6.0): o receiver fala com o Floci por endereço e
  # credenciais fictícias; com `aws_endpoint_url` nulo, usa a AWS e a role.
  collector_endpoint_environment = var.aws_endpoint_url == null ? [] : [
    { name = "AWS_ENDPOINT_URL", value = var.aws_endpoint_url },
    { name = "AWS_ACCESS_KEY_ID", value = "test" },
    { name = "AWS_SECRET_ACCESS_KEY", value = "test" },
  ]

  log_group_arn_prefix = "arn:${data.aws_partition.current.partition}:logs:${data.aws_region.current.region}:${data.aws_caller_identity.current.account_id}:log-group:"

  # WHY: os dados dos serviços só entram na pilha pelo Collector. Um vigia ao lado
  # dele sai quando o disco da máquina chega ao limite e, por ser essencial, para a
  # tarefa: o Tempo, o Loki e o Prometheus deixam de recebê-los e seguem no ar para
  # a consulta e apagando pelo prazo. O ECS recria a tarefa, e o Collector só parte
  # com o vigia saudável, ou seja, com espaço.
  # NOTE: o limite é o mesmo do `disk_full_threshold` do Loki. O que o Prometheus
  # coleta sozinho continua, sob o teto em bytes dele.
  disk_guard_container = {
    name       = "disk-guard"
    image      = var.images.grafana
    essential  = true
    memory     = 64
    entryPoint = ["/bin/sh", "-c"]
    command    = [file("${path.module}/config/disk-guard.sh")]
    environment = [
      { name = "DISK_LIMIT_PERCENT", value = "93" },
      { name = "DISK_CHECK_SECONDS", value = "15" },
      { name = "DISK_READY_FILE", value = "/tmp/disk-has-room" },
    ]
    healthCheck      = { command = ["CMD-SHELL", "test -f /tmp/disk-has-room"], interval = 5, timeout = 2, retries = 3 }
    logConfiguration = local.log_configuration["otel-collector"]
  }

  collector_containers = [{
    name         = "otel-collector"
    image        = var.images.collector
    essential    = true
    memory       = var.collector_memory.container
    command      = ["--config=env:OTEL_CONFIG", "--config=env:LOG_SOURCES_CONFIG"]
    dependsOn    = [{ containerName = "disk-guard", condition = "HEALTHY" }]
    portMappings = local.port_mappings["otel-collector"]
    environment = concat([
      { name = "OTEL_CONFIG", value = local.collector_config },
      { name = "LOG_SOURCES_CONFIG", value = local.log_sources_config },
      { name = "LOKI_OTLP_ENDPOINT", value = "http://${local.hosts["loki"]}:3100/otlp" },
      { name = "PROMETHEUS_OTLP_ENDPOINT", value = "http://${local.hosts["prometheus"]}:9090/api/v1/otlp" },
      { name = "TEMPO_OTLP_ENDPOINT", value = "http://${local.hosts["tempo"]}:4318" },
      { name = "TRACE_SAMPLING_PERCENTAGE", value = tostring(var.trace_sampling_percentage) },
      { name = "MEMORY_LIMIT_MIB", value = tostring(var.collector_memory.limit) },
      { name = "MEMORY_SPIKE_LIMIT_MIB", value = tostring(var.collector_memory.spike) },
    ], local.collector_endpoint_environment)
    logConfiguration = local.log_configuration["otel-collector"]
  }, local.disk_guard_container]

  data_retention = "${var.data_retention_days * 24}h"

  # NOTE: o caminho é o diretório de dados que cada imagem oficial traz, e o dono é
  # o usuário com que ela roda.
  data_stores = {
    tempo      = { path = "/var/tempo", owner = 10001 }
    loki       = { path = "/loki", owner = 10001 }
    prometheus = { path = "/prometheus", owner = 65534 }
  }

  data_mounts = {
    for name, store in local.data_stores : name => { sourceVolume = "data", containerPath = store.path, readOnly = false }
  }

  # WHY: no Floci o padrão são 5 s, pouco para o componente gravar no volume o que
  # está na memória.
  data_store_stop_timeout = 30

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
      command      = ["-config.file=/config/tempo.yaml", "-config.expand-env=true"]
      environment  = [{ name = "DATA_RETENTION", value = local.data_retention }]
      dependsOn    = [{ containerName = "config", condition = "SUCCESS" }]
      stopTimeout  = local.data_store_stop_timeout
      portMappings = local.port_mappings["tempo"]
      mountPoints  = [{ sourceVolume = "config", containerPath = "/config", readOnly = true }, local.data_mounts["tempo"]]

      logConfiguration = local.log_configuration["tempo"]
    },
  ]

  # WHY: a imagem do Loki também não tem shell; o mesmo gravador do Tempo.
  loki_containers = [
    {
      name        = "config"
      image       = var.images.grafana
      essential   = false
      memory      = 128
      entryPoint  = ["/bin/sh", "-c"]
      command     = ["printf '%s' \"$LOKI_CONFIG\" > /var/lib/grafana/loki.yaml"]
      environment = [{ name = "LOKI_CONFIG", value = file("${path.module}/config/loki.yaml") }]
      mountPoints = [{ sourceVolume = "config", containerPath = "/var/lib/grafana" }]

      logConfiguration = local.log_configuration["loki"]
    },
    {
      name      = "loki"
      image     = var.images.loki
      essential = true
      memory    = var.loki_memory
      command   = ["-config.file=/config/loki.yaml", "-config.expand-env=true"]
      environment = [
        { name = "DATA_RETENTION", value = local.data_retention },
        { name = "MAX_CHUNK_AGE", value = "${var.data_retention_days * 48}h" },
      ]
      dependsOn    = [{ containerName = "config", condition = "SUCCESS" }]
      stopTimeout  = local.data_store_stop_timeout
      portMappings = local.port_mappings["loki"]
      mountPoints  = [{ sourceVolume = "config", containerPath = "/config", readOnly = true }, local.data_mounts["loki"]]

      logConfiguration = local.log_configuration["loki"]
    },
  ]

  prometheus_config = templatefile("${path.module}/config/prometheus.yaml.tftpl", {
    scrape_targets = {
      tempo = "${local.hosts["tempo"]}:3200"
      loki  = "${local.hosts["loki"]}:3100"
    }
  })

  # NOTE: a imagem tem shell, e o próprio container grava a configuração antes de
  # partir o processo. A amostra zero no começo de cada série faz o `rate()` contar
  # o primeiro pedido. O teto em bytes apaga os blocos mais velhos antes do prazo,
  # para as medidas não encherem o disco da máquina.
  prometheus_start = join(" ", [
    "printf '%s' \"$PROMETHEUS_CONFIG\" > /tmp/prometheus.yml && exec /bin/prometheus",
    "--config.file=/tmp/prometheus.yml",
    "--storage.tsdb.path=${local.data_stores.prometheus.path}",
    "--storage.tsdb.retention.time=${var.data_retention_days}d",
    "--storage.tsdb.retention.size=1GB",
    "--web.enable-otlp-receiver",
    "--enable-feature=exemplar-storage,created-timestamp-zero-ingestion",
  ])

  prometheus_containers = [{
    name             = "prometheus"
    image            = var.images.prometheus
    essential        = true
    memory           = var.prometheus_memory
    entryPoint       = ["/bin/sh", "-c"]
    command          = [local.prometheus_start]
    environment      = [{ name = "PROMETHEUS_CONFIG", value = local.prometheus_config }]
    stopTimeout      = local.data_store_stop_timeout
    portMappings     = local.port_mappings["prometheus"]
    mountPoints      = [local.data_mounts["prometheus"]]
    logConfiguration = local.log_configuration["prometheus"]
  }]

  # NOTE: no provisionamento, o Grafana lê `$$` como `$` literal.
  grafana_dollar = "$$"

  # WORKAROUND(floci-2.7.0): a profundidade das filas de falha vem do CloudWatch do
  # Floci, por endereço e credenciais fictícias; com `aws_endpoint_url` nulo, o
  # Grafana usa a AWS e a role da tarefa.
  uses_emulator          = var.aws_endpoint_url != null
  cloudwatch_connection  = local.uses_emulator ? tomap({ authType = "keys", endpoint = var.aws_endpoint_url }) : tomap({ authType = "default" })
  cloudwatch_credentials = local.uses_emulator ? tomap({ accessKey = "test", secretKey = "test" }) : tomap({})

  grafana_datasources = yamlencode({
    apiVersion = 1
    datasources = [{
      name   = "Tempo"
      uid    = "tempo"
      type   = "tempo"
      access = "proxy"
      url    = "http://${local.hosts["tempo"]}:3200"
      jsonData = {
        tracesToLogsV2 = {
          datasourceUid      = "loki"
          spanStartTimeShift = "-5m"
          spanEndTimeShift   = "5m"
          customQuery        = true
          query              = "{service_name=~\".+\"} |= \"${local.grafana_dollar}{__trace.traceId}\""
        }
      }
      }, {
      name   = "Loki"
      uid    = "loki"
      type   = "loki"
      access = "proxy"
      url    = "http://${local.hosts["loki"]}:3100"
      jsonData = {
        derivedFields = [{
          name          = "traceId"
          matcherRegex  = "\"traceId\"\\s*:\\s*\"(\\w+)\""
          datasourceUid = "tempo"
          url           = "${local.grafana_dollar}{__value.raw}"
        }]
      }
      }, {
      name   = "Prometheus"
      uid    = "prometheus"
      type   = "prometheus"
      access = "proxy"
      url    = "http://${local.hosts["prometheus"]}:9090"
      jsonData = {
        timeInterval                = "15s"
        exemplarTraceIdDestinations = [{ name = "trace_id", datasourceUid = "tempo" }]
      }
      }, {
      name           = "CloudWatch"
      uid            = "cloudwatch"
      type           = "cloudwatch"
      jsonData       = merge({ defaultRegion = data.aws_region.current.region }, local.cloudwatch_connection)
      secureJsonData = local.cloudwatch_credentials
    }]
  })

  # WHY: um painel por arquivo `grafana-dashboard-<nome>.json`, que chega ao
  # container em `<NOME>_DASHBOARD`. O JSON vai comprimido, porque a definição da
  # tarefa inteira tem de caber em 64 KiB.
  grafana_dashboards = ["logs", "services", "service", "stack", "runs", "board", "tasks", "integrations", "access", "realtime", "messages", "assistance"]

  # NOTE: o painel que lê a fila traz `"WAITING_QUEUE_NAMES"` no lugar dos nomes
  # de `waiting_queues`.
  grafana_waiting_queue_names = join(",", [for queue in var.waiting_queues : jsonencode(queue.name)])

  grafana_dashboard_json = {
    for name in local.grafana_dashboards :
    name => jsonencode(jsondecode(replace(
      file("${path.module}/config/grafana-dashboard-${name}.json"),
      "\"WAITING_QUEUE_NAMES\"",
      local.grafana_waiting_queue_names,
    )))
  }

  grafana_waiting_queue_alerts = jsonencode({
    apiVersion = 1
    groups = [
      for key, queue in var.waiting_queues : yamldecode(replace(replace(replace(
        file("${path.module}/config/grafana-waiting-queue-alert.yaml"),
        "QUEUE_KEY", key),
        "QUEUE_NAME", queue.name),
      "QUEUE_STALLED_AFTER", tostring(queue.stalled_after_seconds)))
    ]
  })

  grafana_dashboard_variables = {
    for name, content in local.grafana_dashboard_json : "${upper(name)}_DASHBOARD" => base64gzip(content)
  }

  grafana_dashboard_commands = [
    for name in local.grafana_dashboards :
    format("printf '%%s' \"$%s_DASHBOARD\" | base64 -d | gzip -d > /tmp/provisioning/dashboards-json/%s.json", upper(name), name)
  ]

  # NOTE: uma cópia da regra por fila, na partida; o par `<nome curto>=<fila>` chega
  # em FAILURE_QUEUES.
  grafana_queue_alerts_command = join(" ", [
    "for entry in $FAILURE_QUEUES; do",
    "printf '%s' \"$QUEUE_ALERT\" | sed \"s/QUEUE_KEY/$${entry%%=*}/g; s/QUEUE_NAME/$${entry#*=}/g\"",
    "> \"/tmp/provisioning/alerting/$${entry%%=*}.yaml\"; done",
  ])

  grafana_environment = merge(local.grafana_dashboard_variables, {
    ALERT_RULES                           = jsonencode(yamldecode(file("${path.module}/config/grafana-alerts.yaml")))
    WAITING_QUEUE_ALERTS                  = local.grafana_waiting_queue_alerts
    QUEUE_ALERT                           = jsonencode(yamldecode(file("${path.module}/config/grafana-queue-alert.yaml")))
    FAILURE_QUEUES                        = join(" ", [for name, queue in var.failure_queues : "${name}=${queue}"])
    DATASOURCES                           = local.grafana_datasources
    DASHBOARD_PROVIDERS                   = file("${path.module}/config/grafana-dashboards.yaml")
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
  })

  grafana_start = join(" && ", concat(
    [
      "mkdir -p /tmp/provisioning/datasources /tmp/provisioning/dashboards /tmp/provisioning/dashboards-json /tmp/provisioning/alerting",
      "printf '%s' \"$DATASOURCES\" > /tmp/provisioning/datasources/datasources.yaml",
      "printf '%s' \"$DASHBOARD_PROVIDERS\" > /tmp/provisioning/dashboards/providers.yaml",
      "printf '%s' \"$ALERT_RULES\" > /tmp/provisioning/alerting/rules.yaml",
      "printf '%s' \"$WAITING_QUEUE_ALERTS\" > /tmp/provisioning/alerting/waiting-queues.yaml",
    ],
    local.grafana_dashboard_commands,
    [local.grafana_queue_alerts_command, "exec /run.sh"],
  ))

  grafana_containers = [{
    name         = local.grafana_target
    image        = var.images.grafana
    essential    = true
    memory       = var.grafana_memory
    entryPoint   = ["/bin/sh", "-c"]
    command      = [local.grafana_start]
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
      memory      = max(local.fargate_min_memory, var.collector_memory.container + local.disk_guard_container.memory)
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
    "loki" = {
      containers  = local.loki_containers
      memory      = var.loki_memory + 128
      launch_type = "EC2"
      volumes     = ["config"]
    }
    "prometheus" = {
      containers  = local.prometheus_containers
      memory      = max(local.fargate_min_memory, var.prometheus_memory)
      launch_type = "FARGATE"
      volumes     = []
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

# NOTE: só dois componentes chamam a API da AWS: o Collector, para ler os grupos de
# log dos serviços, e o Grafana, para ler a profundidade das filas de falha. Os
# demais têm a role da tarefa sem política.
resource "aws_iam_role" "task" {
  for_each = local.components

  name               = "${each.key}-ecs-task"
  assume_role_policy = data.aws_iam_policy_document.assume_ecs_tasks.json

  tags = var.tags
}

data "aws_iam_policy_document" "collector_logs" {
  statement {
    sid       = "DiscoverLogGroups"
    actions   = ["logs:DescribeLogGroups"]
    resources = ["${local.log_group_arn_prefix}*"]
  }

  statement {
    sid       = "ReadServiceLogs"
    actions   = ["logs:FilterLogEvents"]
    resources = [for prefix in values(var.log_group_prefixes) : "${local.log_group_arn_prefix}${prefix}*"]
  }
}

resource "aws_iam_role_policy" "collector_logs" {
  name   = "read-service-logs"
  role   = aws_iam_role.task["otel-collector"].id
  policy = data.aws_iam_policy_document.collector_logs.json
}

# NOTE: o `cloudwatch:GetMetricData` não aceita restrição por recurso.
data "aws_iam_policy_document" "grafana_metrics" {
  statement {
    sid       = "ReadQueueMetrics"
    actions   = ["cloudwatch:GetMetricData"]
    resources = ["*"]
  }
}

resource "aws_iam_role_policy" "grafana_metrics" {
  name   = "read-queue-metrics"
  role   = aws_iam_role.task["grafana"].id
  policy = data.aws_iam_policy_document.grafana_metrics.json
}

resource "aws_cloudwatch_log_group" "this" {
  for_each = local.components

  name              = "/ecs/${each.key}"
  retention_in_days = var.log_retention_days

  tags = var.tags
}

# WHY: a retenção só vale se o dado sobreviver à tarefa, e o EFS é o volume que o
# Floci mantém de uma tarefa para a outra; ele o sustenta com um volume Docker.
# NOTE: sem `prevent_destroy`, porque o dado é da pilha e morre com ela, e sem mount
# target, que o Floci dispensa: numa conta real, a tarefa precisaria de um por
# subnet, e o Prometheus não aceita EFS.
resource "aws_efs_file_system" "data" {
  creation_token = "process-platform-observability"
  encrypted      = true

  tags = merge(var.tags, { Name = "process-platform-observability" })
}

resource "aws_efs_access_point" "data" {
  for_each = local.data_stores

  file_system_id = aws_efs_file_system.data.id

  posix_user {
    uid = each.value.owner
    gid = each.value.owner
  }

  root_directory {
    path = "/${each.key}"

    creation_info {
      owner_uid   = each.value.owner
      owner_gid   = each.value.owner
      permissions = "0700"
    }
  }

  tags = merge(var.tags, { Name = "process-platform-observability-${each.key}" })
}

# NOTE: nenhum `user` na definição: as três imagens oficiais já partem sem root
# (10001 no Collector, no Tempo e no
# Loki, 65534 no Prometheus, 472 no Grafana).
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

  dynamic "volume" {
    for_each = contains(keys(local.data_stores), each.key) ? [aws_efs_access_point.data[each.key].id] : []

    content {
      name = "data"

      efs_volume_configuration {
        file_system_id     = aws_efs_file_system.data.id
        transit_encryption = "ENABLED"

        authorization_config {
          access_point_id = volume.value
        }
      }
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
