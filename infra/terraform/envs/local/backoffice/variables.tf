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

variable "panel_mode" {
  description = "Modo do painel: `production` (a imagem compilada) ou `development` (o next dev). Nulo mantém o que está no ar; na primeira aplicação, desenvolvimento."
  type        = string
  default     = null
}

variable "panel_image_tag" {
  description = "Tag da imagem de produção do painel, já publicada no ECR. Nula mantém a última que entrou no ar."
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

variable "admin_email" {
  description = "E-mail da conta que administra a plataforma no ambiente local, criada a cada subida quando não existe."
  type        = string
  default     = "admin@process-platform.local"
}

# NOTE: senha fictícia do ambiente local, definida pelo mantenedor (28/12/2026);
# o endpoint deste env só aceita loopback, e ela não vale em outro lugar.
variable "admin_password" {
  description = "Senha da conta que administra a plataforma no ambiente local."
  type        = string
  default     = "Admin*321!"
  sensitive   = true
}

variable "bff_autoscaling" {
  description = "Mínimo e máximo de instâncias do BFF e a CPU média alvo, em %."
  type = object({
    min        = number
    max        = number
    cpu_target = number
  })
  default = { min = 1, max = 3, cpu_target = 70 }
}
