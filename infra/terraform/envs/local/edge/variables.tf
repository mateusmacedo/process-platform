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

variable "origin_domain_name" {
  description = "Nome pelo qual a distribuição chega ao balanceador; o mesmo que o compose do infra-local libera (FLOCI_SERVICES_CLOUDFRONT_ALLOWED_PRIVATE_ORIGIN_HOSTS)."
  type        = string
  default     = "panel-origin.localhost.floci.io"
}

variable "origin_port" {
  description = "Porta do listener do balanceador que só a distribuição usa."
  type        = number
  default     = 8089
}

variable "origin_protocol" {
  description = "Protocolo do trecho entre a distribuição e o balanceador."
  type        = string
  default     = "http"

  validation {
    condition     = var.origin_protocol == "https" || var.terminate_tls_at_load_balancer
    error_message = "Sem o contorno do Floci (terminate_tls_at_load_balancer), a origem precisa ser https: o cabeçalho secreto e os cookies de sessão passariam em claro."
  }
}

variable "origin_verify_versions" {
  description = "Versões do segredo que o balanceador aceita; a distribuição manda a primeira. Para trocar sem recusar pedido, aplique [\"1\", \"2\"], depois [\"2\", \"1\"] e por fim [\"2\"]."
  type        = list(string)
  default     = ["1"]

  validation {
    condition     = contains([1, 2], length(distinct(var.origin_verify_versions))) && length(var.origin_verify_versions) == length(distinct(var.origin_verify_versions))
    error_message = "origin_verify_versions leva uma versão ou, durante a troca, duas diferentes."
  }
}

variable "terminate_tls_at_load_balancer" {
  description = "Entrega o HTTPS do navegador pelo balanceador, e não pela distribuição (contorno do Floci)."
  type        = bool
  default     = true
}
