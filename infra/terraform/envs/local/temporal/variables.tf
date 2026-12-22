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

variable "temporal_namespace" {
  description = "Namespace do Temporal do ambiente (um por ambiente, ADR 0029)."
  type        = string
  default     = "process-platform-local"
}

variable "server_image" {
  description = "Imagem oficial do servidor, fixada por <imagem>:<tag>@sha256:<digest>; a tarefa usa o espelho dela no ECR do Floci, com a mesma tag."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.server_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}

variable "admin_tools_image" {
  description = "Imagem oficial das ferramentas, da mesma versão do servidor, fixada por <imagem>:<tag>@sha256:<digest>."
  type        = string

  validation {
    condition     = can(regex("^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$", var.admin_tools_image))
    error_message = "Use <imagem>:<tag>@sha256:<digest>."
  }
}
