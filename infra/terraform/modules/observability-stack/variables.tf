variable "cluster_arn" {
  description = "Cluster ECS que recebe os três serviços."
  type        = string
}

variable "vpc_id" {
  description = "VPC do target group do Grafana."
  type        = string
}

variable "subnet_ids" {
  description = "Subnets das tarefas."
  type        = list(string)
}

variable "security_group_ids" {
  description = "Security groups das tarefas."
  type        = list(string)
}

variable "assign_public_ip" {
  description = "IP público nas tarefas (subnets públicas do ambiente local)."
  type        = bool
  default     = false
}

variable "service_discovery_namespace" {
  description = "Namespace do Cloud Map onde cada componente se registra."
  type = object({
    id   = string
    name = string
  })
}

variable "images" {
  description = "Imagens dos componentes, no ECR."
  type = object({
    collector  = string
    tempo      = string
    loki       = string
    prometheus = string
    grafana    = string
  })
}

variable "ecr_repository_arns" {
  description = "ARNs dos repositórios das três imagens, para a role de execução."
  type        = list(string)
}

variable "listener_arn" {
  description = "Listener HTTPS do ALB que recebe a regra do Grafana."
  type        = string
}

variable "grafana_route_priority" {
  description = "Prioridade da rota do Grafana no listener (a regra de caminho usa a seguinte), fora das faixas dos serviços."
  type        = number
  default     = 1000
}

variable "grafana_root_url" {
  description = "Endereço do Grafana no navegador, com o sub-path."
  type        = string

  validation {
    condition     = endswith(var.grafana_root_url, "/grafana/")
    error_message = "O endereço termina em /grafana/, o sub-path da rota."
  }
}

variable "trace_sampling_percentage" {
  description = "Percentual dos traces que o Collector mantém."
  type        = number
  default     = 100

  validation {
    condition     = var.trace_sampling_percentage >= 0 && var.trace_sampling_percentage <= 100
    error_message = "O percentual fica entre 0 e 100."
  }
}

# WHY: o limite do processador fica abaixo do teto do container, para o
# Collector recusar dado antes de o kernel encerrar o processo.
variable "collector_memory" {
  description = "Teto do container do Collector e limites do memory_limiter, em MiB."
  type = object({
    container = number
    limit     = number
    spike     = number
  })
  default = {
    container = 256
    limit     = 180
    spike     = 40
  }

  validation {
    condition     = var.collector_memory.limit < var.collector_memory.container && var.collector_memory.spike < var.collector_memory.limit
    error_message = "spike < limit < container."
  }
}

variable "tempo_memory" {
  description = "Teto do container do Tempo, em MiB."
  type        = number
  default     = 512
}

# NOTE: o Grafana chega a 444 MiB nos primeiros minutos (prova da #117).
variable "loki_memory" {
  description = "Teto do container do Loki, em MiB."
  type        = number
  default     = 256
}

variable "prometheus_memory" {
  description = "Teto do container do Prometheus, em MiB."
  type        = number
  default     = 256
}

variable "log_group_prefixes" {
  description = "Grupos de log que o Collector lê, um prefixo por nome curto. Cada entrada vira um receiver. O prefixo `/ecs/backoffice` cobre o painel, o modo de desenvolvimento dele e o BFF."
  type        = map(string)
  default = {
    lambda          = "/aws/lambda/"
    access          = "/ecs/access"
    backoffice      = "/ecs/backoffice"
    run_worker      = "/ecs/run-worker"
    activity_worker = "/ecs/activity-worker"
  }

  validation {
    condition     = length(var.log_group_prefixes) > 0 && alltrue([for name in keys(var.log_group_prefixes) : can(regex("^[a-z0-9_]+$", name))])
    error_message = "Informe ao menos um prefixo, com nome em minúsculas, dígitos e sublinhado."
  }

  validation {
    condition = alltrue([
      for prefix in values(var.log_group_prefixes) : !anytrue([
        for component in ["otel-collector", "tempo", "loki", "prometheus", "grafana"] :
        startswith("/ecs/${component}", prefix) || startswith(prefix, "/ecs/${component}")
      ])
    ])
    error_message = "Um prefixo não pode alcançar os grupos da própria pilha: o Collector leria o que ele mesmo gera."
  }
}

# NOTE: as filas de falha do runbook reprocessar-dlq-e-falhas-de-lote: a DLQ de
# cada fila de entrada e a de lotes do stream de cada consumidor.
variable "failure_queues" {
  description = "Filas de falha que têm alerta, um nome curto por fila. Cada entrada vira uma regra do Grafana."
  type        = map(string)
  default = {
    "board-inbox"            = "process-platform-local-board-inbox-dlq"
    "task-inbox"             = "process-platform-local-task-inbox-dlq"
    "run-inbox"              = "process-platform-local-run-inbox-dlq"
    "integration-inbox"      = "process-platform-local-integration-inbox-dlq"
    "integration-deliveries" = "process-platform-local-integration-deliveries-dlq"
    "assistance-inbox"       = "process-platform-local-assistance-inbox-dlq"
    "assistance-suggestions" = "process-platform-local-assistance-suggestions-dlq"
    "access-batches"         = "access-consumer-local-failed-batches"
    "board-batches"          = "board-consumer-local-failed-batches"
    "integration-batches"    = "integration-consumer-local-failed-batches"
    "run-batches"            = "run-consumer-local-failed-batches"
    "task-batches"           = "task-consumer-local-failed-batches"
  }

  validation {
    condition     = alltrue([for name in keys(var.failure_queues) : can(regex("^[a-z0-9-]{1,35}$", name))])
    error_message = "O nome curto tem até 35 minúsculas, dígitos e hífens: ele entra no uid da regra, que o Grafana limita a 40."
  }
}

# WHY: o limite fica acima do que uma fila saudável chega a ter. Nas sugestões,
# 300 s é o dobro do timeout de 150 s da função; no inbox, 900 s passa de duas
# entregas com a visibilidade de 360 s.
variable "waiting_queues" {
  description = "Filas de entrada com alerta de fila parada e gráfico de espera, um nome curto por fila, com a idade em segundos da mensagem mais antiga a partir da qual a fila está parada."
  type        = map(object({ name = string, stalled_after_seconds = number }))
  default = {
    "assistance-suggestions" = { name = "process-platform-local-assistance-suggestions", stalled_after_seconds = 300 }
    "assistance-inbox"       = { name = "process-platform-local-assistance-inbox", stalled_after_seconds = 900 }
  }

  validation {
    condition     = alltrue([for name in keys(var.waiting_queues) : can(regex("^[a-z0-9-]{1,33}$", name))])
    error_message = "O nome curto tem até 33 minúsculas, dígitos e hífens: ele entra no uid da regra, que o Grafana limita a 40."
  }
}

variable "aws_endpoint_url" {
  description = "Endereço da API da AWS para o Collector e o Grafana, com credenciais fictícias; só para o emulador local. Nulo usa a AWS."
  type        = string
  default     = null
}

variable "grafana_memory" {
  description = "Teto do container do Grafana, em MiB."
  type        = number
  default     = 512

  validation {
    condition     = contains([512, 1024, 2048], var.grafana_memory)
    error_message = "Com 256 de CPU, o Fargate aceita 512, 1024 ou 2048 MiB; abaixo de 512, o Grafana não tem folga para partir."
  }
}

variable "data_retention_days" {
  description = "Retenção dos traces, dos logs e das medidas no Tempo, no Loki e no Prometheus, em dias."
  type        = number
  default     = 7

  validation {
    condition     = var.data_retention_days >= 1 && var.data_retention_days <= 30 && floor(var.data_retention_days) == var.data_retention_days
    error_message = "A retenção é um número inteiro de 1 a 30 dias."
  }
}

variable "log_retention_days" {
  description = "Retenção dos log groups dos componentes da pilha, em dias."
  type        = number
  default     = 7
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
