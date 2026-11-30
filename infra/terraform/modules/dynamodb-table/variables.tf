variable "name" {
  description = "Nome da tabela."
  type        = string
}

variable "hash_key" {
  description = "Atributo da chave de partição."
  type        = string
  default     = "pk"
}

variable "range_key" {
  description = "Atributo da chave de ordenação."
  type        = string
  default     = "sk"
}

variable "global_secondary_indexes" {
  description = "Índices secundários globais, com chave de partição e de ordenação do tipo string e todos os atributos projetados."
  type = list(object({
    name      = string
    hash_key  = string
    range_key = string
  }))
  default = []
}

variable "deletion_protection" {
  description = "Impede apagar a tabela. Desligar só faz sentido em ambiente descartável, como o local."
  type        = bool
  default     = true
}

variable "point_in_time_recovery" {
  description = "Liga a recuperação a um ponto no tempo (backup contínuo de 35 dias)."
  type        = bool
  default     = true
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
