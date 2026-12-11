variable "name" {
  description = "Nome do barramento de eventos."
  type        = string

  validation {
    condition     = can(regex("^[.A-Za-z0-9_-]{1,256}$", var.name)) && var.name != "default"
    error_message = "O nome do barramento tem de 1 a 256 caracteres entre letras, números, ponto, hífen e sublinhado, e não pode ser `default`."
  }
}

variable "rules" {
  description = "Uma regra por tipo de mensagem: a chave é o `detail-type` (e o nome da regra) e `targets` mapeia o id estável de cada alvo para o ARN da fila SQS que recebe o evento."
  type = map(object({
    targets = map(string)
  }))
  default = {}

  validation {
    condition     = alltrue([for detail_type in keys(var.rules) : can(regex("^[.A-Za-z0-9_-]{1,64}$", detail_type))])
    error_message = "O tipo da mensagem vira o nome da regra: de 1 a 64 caracteres entre letras, números, ponto, hífen e sublinhado."
  }

  validation {
    condition     = alltrue([for rule in values(var.rules) : length(rule.targets) >= 1])
    error_message = "Cada regra tem ao menos um alvo."
  }

  validation {
    condition     = alltrue(flatten([for rule in values(var.rules) : [for target_id in keys(rule.targets) : can(regex("^[.A-Za-z0-9_-]{1,64}$", target_id))]]))
    error_message = "O id de cada alvo tem de 1 a 64 caracteres entre letras, números, ponto, hífen e sublinhado."
  }
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
