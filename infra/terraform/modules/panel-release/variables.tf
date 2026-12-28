variable "requested_mode" {
  description = "Modo pedido nesta aplicação: `production` (a imagem compilada) ou `development` (o next dev). Nulo mantém o que está no ar."
  type        = string
  default     = null

  validation {
    condition     = var.requested_mode == null || try(contains(["production", "development"], var.requested_mode), false)
    error_message = "O modo do painel é `production` ou `development`."
  }
}

variable "requested_image_tag" {
  description = "Tag da imagem de produção pedida nesta aplicação. Nula mantém a que está registrada."
  type        = string
  default     = null
}

variable "recorded" {
  description = "O que a última aplicação que terminou gravou no contrato: `mode`, `image-tag` e `previous-image-tag`. Vazio na primeira."
  type        = map(string)
  default     = {}
}

variable "published_image_tags" {
  description = "Tags que existem no repositório de imagens do painel."
  type        = set(string)
  default     = []
}
