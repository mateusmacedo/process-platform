variable "name" {
  description = "Nome do servidor de desenvolvimento: família da tarefa, serviço ECS e prefixo dos recursos."
  type        = string
}

variable "running" {
  description = "Mantém o servidor no ar. Falso para o servidor e preserva o serviço, o target group e o log."
  type        = bool
  default     = true
}

variable "cluster_arn" {
  description = "ARN do cluster ECS da plataforma."
  type        = string
}

variable "vpc_id" {
  description = "VPC do target group."
  type        = string
}

variable "subnet_ids" {
  description = "Subnets da tarefa."
  type        = list(string)
}

variable "security_group_ids" {
  description = "Security groups da tarefa."
  type        = list(string)
}

variable "assign_public_ip" {
  description = "IP público na tarefa, como nos outros serviços do ambiente local, para puxar a imagem do ECR do Floci."
  type        = bool
  default     = true
}

variable "image" {
  description = "Imagem do runtime (o Node espelhado no ECR do Floci), que roda o código montado do host."
  type        = string
}

variable "ecr_repository_arn" {
  description = "Repositório da imagem, para a permissão de pull da execution role."
  type        = string
}

variable "host_path" {
  description = "Caminho absoluto do repositório no host, montado no mesmo caminho dentro do container. Muda por máquina e por worktree; o Floci só monta o que está em FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS."
  type        = string

  validation {
    condition     = startswith(var.host_path, "/")
    error_message = "O host_path é um caminho absoluto."
  }
}

variable "working_directory" {
  description = "Pasta do servidor, relativa ao host_path (por exemplo apps/frontend/backoffice)."
  type        = string
}

variable "user" {
  description = "UID:GID do host, para os arquivos que o servidor grava na pasta montada (cache, tipos gerados) ficarem com o dono de quem desenvolve."
  type        = string

  validation {
    condition     = can(regex("^[0-9]+:[0-9]+$", var.user))
    error_message = "O user é UID:GID numérico."
  }
}

variable "command" {
  description = "Comando do servidor, na working_directory."
  type        = list(string)
}

variable "container_port" {
  description = "Porta do servidor no container (PORT), dentro da faixa que o SG dos serviços aceita do ALB."
  type        = number
  default     = 8080
}

variable "health_check_path" {
  description = "Path do health check do target group; num servidor que compila sob demanda, um arquivo estático que só ele tem, para não compilar página nem aceitar a resposta de outro serviço."
  type        = string
  default     = "/"
}

variable "health_check_matcher" {
  description = "Códigos HTTP que contam como saudável no health check."
  type        = string
  default     = "200-399"
}

variable "environment" {
  description = "Variáveis de ambiente do servidor."
  type        = map(string)
  default     = {}
}

variable "cpu" {
  description = "CPU da tarefa, em unidades."
  type        = number
  default     = 1024
}

variable "memory" {
  description = "Memória da tarefa, em MiB: o servidor de desenvolvimento compila sob demanda e passa do padrão de 512."
  type        = number
  default     = 3072
}

variable "log_retention_days" {
  description = "Retenção do log group."
  type        = number
  default     = 7
}

variable "tags" {
  description = "Tags dos recursos."
  type        = map(string)
  default     = {}
}
