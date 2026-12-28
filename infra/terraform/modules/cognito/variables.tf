variable "name" {
  description = "Nome do user pool."
  type        = string
}

variable "self_signup_enabled" {
  description = "Permite que a pessoa crie a própria conta (SignUp). Desligado, só um administrador cria usuários."
  type        = bool
  default     = false
}

variable "deletion_protection" {
  description = "Impede apagar o user pool. Desligar só faz sentido em ambiente descartável, como o local."
  type        = bool
  default     = true
}

variable "password_minimum_length" {
  description = "Tamanho mínimo da senha. A política exige também minúscula, maiúscula e número."
  type        = number
  default     = 8

  validation {
    condition     = var.password_minimum_length >= 8
    error_message = "A senha precisa de pelo menos 8 caracteres."
  }
}

variable "issuer_base_url" {
  description = "Base do emissor dos tokens. Sem valor, vale o emissor da AWS (https://<endpoint do pool>); no Floci, o endpoint dele."
  type        = string
  default     = null
}

variable "domain_prefix" {
  description = "Prefixo do domínio da página de login (https://<prefixo>.auth.<região>.amazoncognito.com). Vazio, o pool não tem domínio. O prefixo é único na região e não leva `aws`, `amazon` nem `cognito`."
  type        = string
  default     = ""

  validation {
    condition     = var.domain_prefix == "" || can(regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$", var.domain_prefix))
    error_message = "O prefixo usa minúsculas, números e hífen, sem começar nem terminar em hífen."
  }
}

variable "hosted_ui_theme_enabled" {
  description = "Aplica o tema da página de login (theme/hosted-ui.css). Só vale com `domain_prefix`. Desligar onde o provedor não aceita o tema, como no Floci."
  type        = bool
  default     = true
}

variable "clients" {
  description = "App clients confidenciais (com segredo), por nome, com as URLs do fluxo OAuth. `password_sign_in_enabled` liga a entrada com usuário e senha pelo servidor."
  type = map(object({
    callback_urls            = list(string)
    logout_urls              = list(string)
    password_sign_in_enabled = optional(bool, false)
  }))
}

variable "password_step_validity_minutes" {
  description = "Tempo para trocar a senha temporária depois de entrar com ela, em minutos. Vale nos clients com `password_sign_in_enabled`."
  type        = number
  default     = 10

  validation {
    condition     = var.password_step_validity_minutes >= 3 && var.password_step_validity_minutes <= 15
    error_message = "Use de 3 a 15 minutos."
  }
}

variable "resource_servers" {
  description = "Servidores de recursos do pool, pelo identificador, com os escopos que os clients de máquina podem pedir."
  type = map(object({
    name   = string
    scopes = map(string)
  }))
  default = {}
}

variable "machine_clients" {
  description = "App clients de máquina (credenciais de cliente, com segredo), por nome, com os escopos no formato `<servidor>/<escopo>`."
  type = map(object({
    scopes = list(string)
  }))
  default = {}

  validation {
    condition     = alltrue([for client in values(var.machine_clients) : length(client.scopes) > 0])
    error_message = "Todo client de máquina pede pelo menos um escopo."
  }
}

variable "access_token_validity_minutes" {
  description = "Validade do access token e do ID token, em minutos."
  type        = number
  default     = 60

  validation {
    condition     = var.access_token_validity_minutes >= 5 && var.access_token_validity_minutes <= 1440
    error_message = "Use de 5 a 1440 minutos."
  }
}

variable "refresh_token_validity_days" {
  description = "Validade do refresh token, em dias."
  type        = number
  default     = 30

  validation {
    condition     = var.refresh_token_validity_days >= 1 && var.refresh_token_validity_days <= 3650
    error_message = "Use de 1 a 3650 dias."
  }
}

variable "groups" {
  description = "Grupos do pool por nome. A precedência menor vence quando a pessoa está em mais de um."
  type = map(object({
    description = string
    precedence  = number
  }))
  default = {}
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
