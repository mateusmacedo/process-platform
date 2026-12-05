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

variable "stream_view_type" {
  description = "Liga o DynamoDB Streams com o que cada registro leva: KEYS_ONLY, NEW_IMAGE, OLD_IMAGE ou NEW_AND_OLD_IMAGES. `null` deixa o stream desligado."
  type        = string
  default     = null

  validation {
    condition     = var.stream_view_type == null ? true : contains(["KEYS_ONLY", "NEW_IMAGE", "OLD_IMAGE", "NEW_AND_OLD_IMAGES"], var.stream_view_type)
    error_message = "O stream aceita KEYS_ONLY, NEW_IMAGE, OLD_IMAGE ou NEW_AND_OLD_IMAGES."
  }
}

variable "ttl_attribute" {
  description = "Atributo numérico com o instante em que o item expira, em segundos desde 1970 (Unix epoch). `null` deixa o TTL desligado."
  type        = string
  default     = null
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
