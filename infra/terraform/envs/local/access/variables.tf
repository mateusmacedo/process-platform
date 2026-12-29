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

variable "image_tag" {
  description = "Tag da imagem do access; nula usa a do tools/container/image-tag.sh, a mesma do docker:push-floci."
  type        = string
  default     = null
}

variable "traffic_target" {
  description = "Quem passa a atender o access: `container` (ECS) ou `lambda`, a volta atrás. Nulo mantém quem está atendendo e, na primeira aplicação, é o container (runbook access-no-ecs)."
  type        = string
  default     = null
}

variable "autoscaling" {
  description = "Mínimo e máximo de instâncias e a CPU média alvo, em %."
  type = object({
    min        = number
    max        = number
    cpu_target = number
  })
  default = { min = 2, max = 6, cpu_target = 60 }

  validation {
    condition     = var.autoscaling.min >= 2
    error_message = "O access responde a permissão de todos os serviços: são pelo menos duas instâncias."
  }
}

# WORKAROUND(floci-2.7.0): em HTTP, porque a API Gateway do Floci chama o listener
# por dentro do próprio container, sem TLS. O trecho não sai dele; na AWS, https.
variable "listener_protocol" {
  description = "Protocolo do trecho entre a API e o balanceador interno."
  type        = string
  default     = "http"
}

# WORKAROUND(floci-2.7.0): no endereço /_aws/execute-api/<id>/$default, o Floci
# repassa o estágio ao container (/$default/me), que não conhece essa rota.
variable "rewrite_request_path" {
  description = "Tira o estágio do caminho repassado ao container; na AWS, false."
  type        = bool
  default     = true
}
