variable "name" {
  description = "Nome da fila. A DLQ leva o sufixo `-dlq`."
  type        = string

  validation {
    condition     = can(regex("^[A-Za-z0-9_-]{1,76}$", var.name))
    error_message = "O nome da fila tem de 1 a 76 caracteres entre letras, números, hífen e sublinhado, para o nome da DLQ caber nos 80 do SQS."
  }
}

variable "max_receive_count" {
  description = "Quantas vezes uma mensagem é entregue antes de ir para a DLQ."
  type        = number
  default     = 5

  validation {
    condition     = var.max_receive_count >= 1 && var.max_receive_count <= 1000
    error_message = "O número de recebimentos vai de 1 a 1000."
  }
}

variable "visibility_timeout_seconds" {
  description = "Tempo em que a mensagem recebida fica invisível para os outros consumidores. Para consumidor em Lambda, use ao menos 6 vezes o timeout da função."
  type        = number
  default     = 30

  validation {
    condition     = var.visibility_timeout_seconds >= 0 && var.visibility_timeout_seconds <= 43200
    error_message = "O tempo de visibilidade vai de 0 a 43200 segundos (12 horas)."
  }
}

variable "message_retention_seconds" {
  description = "Tempo que a fila guarda a mensagem não consumida."
  type        = number
  default     = 345600

  validation {
    condition     = var.message_retention_seconds >= 60 && var.message_retention_seconds <= 1209600
    error_message = "A retenção da fila vai de 60 segundos a 14 dias (1209600)."
  }
}

variable "dlq_message_retention_seconds" {
  description = "Tempo que a DLQ guarda a mensagem. Tem de ser maior que o da fila, porque a retenção conta desde o envio original."
  type        = number
  default     = 1209600

  validation {
    condition     = var.dlq_message_retention_seconds > var.message_retention_seconds && var.dlq_message_retention_seconds <= 1209600
    error_message = "A retenção da DLQ tem de ser maior que a da fila e de no máximo 14 dias (1209600)."
  }
}

variable "allowed_event_rule_arns" {
  description = "ARNs das regras do EventBridge autorizadas a enviar mensagens para a fila, pela `aws:SourceArn`. Vazio não cria policy na fila."
  type        = list(string)
  default     = []
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
