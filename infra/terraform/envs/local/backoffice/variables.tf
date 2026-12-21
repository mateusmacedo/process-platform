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
  description = "Tag da imagem do backoffice-bff; null usa a do tools/container/image-tag.sh, a mesma do docker:push-floci."
  type        = string
  default     = null
}

variable "panel_image" {
  description = "Imagem do Node que roda o painel em desenvolvimento, tag@digest, espelhada no ECR do Floci (images.auto.tfvars)."
  type        = string
}

variable "workspace_root" {
  description = "Caminho absoluto do repositório no host, montado na tarefa do painel; o alvo apply do Nx passa o da worktree em uso (git rev-parse --show-toplevel)."
  type        = string
}

variable "host_user" {
  description = "UID:GID de quem desenvolve, para os arquivos que o painel grava na pasta montada; o alvo apply do Nx passa o do host (id -u e id -g)."
  type        = string
}
