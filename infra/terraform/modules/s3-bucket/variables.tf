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

variable "expiring_tag" {
  description = "Etiqueta dos objetos que expiram sozinhos, e em quantos dias desde a criação; null não expira nenhum objeto atual."
  type = object({
    key   = string
    value = string
    days  = number
  })
  default = null

  validation {
    condition     = var.expiring_tag == null ? true : var.expiring_tag.days >= 1
    error_message = "O objeto etiquetado fica pelo menos 1 dia."
  }

  validation {
    condition     = var.expiring_tag == null ? true : var.expiring_tag.key != "" && var.expiring_tag.value != ""
    error_message = "A etiqueta de expiração precisa de chave e valor: sem eles, a regra valeria para o bucket inteiro."
  }
}

variable "cloudfront_account_id" {
  description = "Conta cujas distribuições do CloudFront leem os objetos (por origin access control); null não libera nenhuma."
  type        = string
  default     = null

  validation {
    condition     = var.cloudfront_account_id == null ? true : can(regex("^[0-9]{12}$", var.cloudfront_account_id))
    error_message = "O ID da conta tem 12 dígitos."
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
