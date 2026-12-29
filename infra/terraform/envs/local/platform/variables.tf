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

variable "backoffice_url" {
  description = "Endereço do painel, base das URLs de retorno do login: o listener HTTPS do painel no ALB (panel_https_port), publicado no host pelo compose."
  type        = string
  default     = "https://localhost:3000"
}

variable "backoffice_edge_host" {
  description = "Nome do painel atrás da borda (L5), conhecido aqui para nenhuma camada depender do nome gerado da distribuição (ADR 0009). Todo nome em .localhost é a própria máquina, sem DNS."
  type        = string
  default     = "backoffice.localhost"

  validation {
    condition     = can(regex("^[a-z0-9-]+\\.localhost$", var.backoffice_edge_host))
    error_message = "O nome da borda local termina em .localhost e não é o próprio localhost, que a API do Floci usa."
  }
}

variable "panel_https_port" {
  description = "Porta do listener HTTPS do painel no ALB, a mesma publicada no host pelo compose do infra-local (ADR 0050)."
  type        = number
  default     = 3000
}

variable "ses_sender_address" {
  description = "Remetente fixo dos e-mails da plataforma (SSM platform/ses/sender-address). No Floci, a identidade é verificada pelo seed 04-ses.sh do infra-local, com o mesmo valor."
  type        = string
  default     = "no-reply@process-platform.local"

  validation {
    condition     = can(regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", var.ses_sender_address))
    error_message = "ses_sender_address precisa ser um endereço de e-mail (nome@domínio)."
  }
}

variable "vpc_cidr" {
  description = "CIDR da VPC."
  type        = string
}

variable "public_subnets" {
  description = "Subnets públicas por zona (zona => CIDR)."
  type        = map(string)
}

variable "service_discovery_namespace" {
  description = "Domínio privado do Cloud Map na VPC, onde os serviços de container se registram."
  type        = string
  default     = "local.process-platform.internal"
}

variable "container_services" {
  description = "Serviços de container; cada um ganha o repositório ECR process-platform-<serviço>."
  type        = set(string)
}

variable "enable_eks" {
  description = "Cria o cluster EKS (estágio 3). No Floci ele é um k3s real, que consome perto de 500 MB."
  type        = bool
  default     = false
}

variable "eks_version" {
  description = "Versão do Kubernetes do cluster EKS."
  type        = string
  default     = "1.31"
}

variable "account_email_domain" {
  description = "Domínio que completa o nome da conta digitado sem `@` na tela de entrar (`admin` vira `admin@<domínio>`)."
  type        = string
  default     = "process-platform.local"

  validation {
    condition     = can(regex("^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$", var.account_email_domain))
    error_message = "account_email_domain é só o domínio, em minúsculas e sem `@`."
  }
}
