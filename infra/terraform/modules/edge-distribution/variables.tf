variable "name" {
  description = "Nome da distribuição e prefixo dos recursos dela; os buckets de registro levam os sufixos -edge-logs e -s3-access-logs."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9][a-z0-9-]{1,51}[a-z0-9]$", var.name))
    error_message = "O nome tem de 3 a 53 caracteres: minúsculas, dígitos e hífen, sem hífen nas pontas."
  }
}

variable "domain_name" {
  description = "Nome público por onde o navegador chega, conhecido em L1; nunca o nome gerado da distribuição (ADR 0009)."
  type        = string
}

variable "certificate_arn" {
  description = "Certificado do ACM que cobre o nome público. Na AWS, em us-east-1."
  type        = string
}

variable "origin" {
  description = "Origem das telas e da API: o balanceador. O protocolo é o do trecho entre a distribuição e ele."
  type = object({
    domain_name = string
    port        = number
    protocol    = optional(string, "https")
  })

  validation {
    condition     = contains(["https", "http"], var.origin.protocol)
    error_message = "O protocolo da origem é https ou http."
  }
}

variable "origin_read_timeout_seconds" {
  description = "Segundos sem nenhum byte até a distribuição desistir da origem. O canal de tempo real manda um batimento a cada 15 s (ADR 0045)."
  type        = number
  default     = 60

  validation {
    condition     = var.origin_read_timeout_seconds > 15 && var.origin_read_timeout_seconds <= 60
    error_message = "O prazo fica entre o batimento do tempo real (15 s) e os 60 s que a AWS aceita sem pedido de cota."
  }
}

variable "origin_verify_header" {
  description = "Cabeçalho que só a distribuição manda, e que o balanceador exige."
  type = object({
    name  = string
    value = string
  })
  sensitive = true

  validation {
    condition     = length(var.origin_verify_header.value) >= 32
    error_message = "O valor do cabeçalho tem pelo menos 32 caracteres."
  }
}

variable "static_bucket_domain_name" {
  description = "Endereço regional do bucket com os arquivos estáticos."
  type        = string
}

variable "static_paths" {
  description = "Caminhos que saem do bucket, com cache; todo o resto vai à origem, sem cache."
  type        = list(string)

  validation {
    condition     = length(var.static_paths) > 0 && alltrue([for path in var.static_paths : startswith(path, "/")])
    error_message = "Informe ao menos um caminho, e cada um começa com /."
  }
}

variable "access_logs_retention_days" {
  description = "Dias de retenção do registro de acesso."
  type        = number
  default     = 90
}

variable "access_logs_force_destroy" {
  description = "Permite apagar o bucket do registro com objetos dentro (só em ambiente descartável)."
  type        = bool
  default     = false
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
