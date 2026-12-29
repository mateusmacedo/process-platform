variable "name" {
  description = "Nome da API, também o do grupo de logs dela."
  type        = string
}

variable "routes" {
  description = "Rotas da API, no formato `GET /recurso/{id}`. O que não está na lista recebe 404 da própria API Gateway."
  type        = set(string)

  validation {
    condition     = length(var.routes) > 0 && alltrue([for route in var.routes : can(regex("^(GET|POST|PUT|PATCH|DELETE) /\\S*$", route))])
    error_message = "Cada rota é um método em maiúsculas e um caminho, como `GET /recurso/{id}`; ANY e $default abririam o que o serviço não publica."
  }
}

variable "vpc_link_id" {
  description = "VPC Link por onde a API alcança o balanceador interno."
  type        = string
}

variable "load_balancer_arn" {
  description = "ARN do balanceador interno que recebe o listener do serviço."
  type        = string
}

variable "listener_port" {
  description = "Porta do listener do serviço no balanceador interno, uma por serviço, na faixa liberada ao VPC Link."
  type        = number
}

variable "listener_protocol" {
  description = "Protocolo do trecho entre a API e o balanceador: https, ou http só onde o emulador não aceita o certificado."
  type        = string
  default     = "https"

  validation {
    condition     = contains(["https", "http"], var.listener_protocol)
    error_message = "O protocolo do listener é https ou http."
  }
}

variable "certificate_arn" {
  description = "ARN do certificado do listener HTTPS."
  type        = string
  default     = null

  validation {
    condition     = var.listener_protocol == "http" || var.certificate_arn != null
    error_message = "O listener https exige certificate_arn."
  }
}

variable "certificate_server_name" {
  description = "Nome que a API confere no certificado do listener HTTPS."
  type        = string
  default     = null

  validation {
    condition     = var.listener_protocol == "http" || var.certificate_server_name != null
    error_message = "O listener https exige certificate_server_name: sem ele, a API não confere quem responde."
  }
}

variable "target_group_arn" {
  description = "Target group do serviço de container."
  type        = string
}

variable "traffic_target" {
  description = "Quem atende a API: `container` ou `lambda`, a função que o container substitui."
  type        = string
  default     = "container"

  validation {
    condition     = contains(["container", "lambda"], var.traffic_target)
    error_message = "O destino é container ou lambda."
  }

  validation {
    condition     = var.traffic_target == "container" || var.lambda_function_arn != null
    error_message = "Para atender pela Lambda, informe lambda_function_arn."
  }
}

variable "lambda_function_arn" {
  description = "ARN da função que fica pronta para a volta atrás; nulo quando ela não existe mais."
  type        = string
  default     = null
}

variable "integration_timeout_milliseconds" {
  description = "Prazo da resposta do serviço; o limite da HTTP API é 30 s."
  type        = number
  default     = 29000

  validation {
    condition     = var.integration_timeout_milliseconds >= 50 && var.integration_timeout_milliseconds <= 30000
    error_message = "O prazo vai de 50 a 30000 ms."
  }
}

variable "rewrite_request_path" {
  description = "Manda ao serviço o caminho do pedido sem o estágio. Na AWS o estágio $default já não entra no caminho; só o emulador precisa disto."
  type        = bool
  default     = false
}

variable "log_retention_days" {
  description = "Dias de retenção do registro de acesso da API."
  type        = number
  default     = 30
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
