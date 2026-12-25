variable "endpoint" {
  description = "Endpoint do Floci. Só aceita loopback: este env nunca aponta para a AWS."
  type        = string
  default     = "http://localhost:4566"

  validation {
    condition     = can(regex("^http://(localhost|127\\.0\\.0\\.1)(:[0-9]+)?$", var.endpoint))
    error_message = "O env local só aceita o Floci em loopback (http://localhost:<porta>)."
  }
}

variable "region" {
  description = "Região AWS emulada."
  type        = string
  default     = "us-east-1"
}

variable "grafana_root_url" {
  description = "Endereço do Grafana no navegador: o listener HTTPS do ALB publicado no host (FLOCI_ALB_HTTPS_PORT, padrão 8443)."
  type        = string
  default     = "https://localhost:8443/grafana/"
}

variable "trace_sampling_percentage" {
  description = "Percentual dos traces que o Collector mantém."
  type        = number
  default     = 100
}

variable "data_retention_days" {
  description = "Retenção dos traces, dos logs e das medidas, em dias (1 a 30)."
  type        = number
  default     = 7
}

variable "collector_image" {
  description = "Imagem oficial do Collector (contrib), fixada por <imagem>:<tag>@sha256:<digest>; a tarefa usa o espelho dela no ECR do Floci, com a mesma tag."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.collector_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}

variable "tempo_image" {
  description = "Imagem oficial do Tempo, fixada por <imagem>:<tag>@sha256:<digest>; a tarefa usa o espelho dela no ECR do Floci, com a mesma tag."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.tempo_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}

variable "loki_image" {
  description = "Imagem oficial do Loki, fixada por <imagem>:<tag>@sha256:<digest>; a tarefa usa o espelho dela no ECR do Floci, com a mesma tag."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.loki_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}

variable "prometheus_image" {
  description = "Imagem oficial do Prometheus, fixada por <imagem>:<tag>@sha256:<digest>; a tarefa usa o espelho dela no ECR do Floci, com a mesma tag."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.prometheus_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}

variable "grafana_image" {
  description = "Imagem oficial do Grafana, fixada por <imagem>:<tag>@sha256:<digest>; a tarefa usa o espelho dela no ECR do Floci, com a mesma tag."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.grafana_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}

# WORKAROUND(floci-2.6.0): o Collector lê o CloudWatch do Floci pelo nome dele na
# rede dos containers; nulo desliga o contorno.
variable "collector_aws_endpoint_url" {
  description = "Endereço da API da AWS visto pelo Collector; nulo usa a AWS e a role da tarefa."
  type        = string
  default     = "http://floci:4566"
}
