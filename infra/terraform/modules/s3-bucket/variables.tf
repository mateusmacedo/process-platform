variable "name" {
  description = "Nome do bucket (3 a 58 caracteres: minúsculas, dígitos e hífen); o bucket do registro de acesso leva o sufixo -logs."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9][a-z0-9-]{1,56}[a-z0-9]$", var.name))
    error_message = "O nome do bucket tem de 3 a 58 caracteres: minúsculas, dígitos e hífen, sem hífen nas pontas."
  }
}

variable "force_destroy" {
  description = "Permite apagar os buckets com objetos dentro (só em ambiente descartável)."
  type        = bool
  default     = false
}

variable "noncurrent_version_retention_days" {
  description = "Dias em que a versão substituída ou apagada de um objeto continua recuperável."
  type        = number
  default     = 30

  validation {
    condition     = var.noncurrent_version_retention_days >= 1
    error_message = "A versão antiga de um objeto fica pelo menos 1 dia."
  }
}

variable "access_logs_retention_days" {
  description = "Dias de retenção do registro de acesso ao bucket."
  type        = number
  default     = 90

  validation {
    condition     = var.access_logs_retention_days >= 1
    error_message = "A retenção do registro de acesso é de pelo menos 1 dia."
  }
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
