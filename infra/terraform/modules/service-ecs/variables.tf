variable "name" {
  description = "Nome do serviço (por exemplo backoffice-bff); vira prefixo dos recursos."
  type        = string

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{0,27}$", var.name))
    error_message = "Use minúsculas, dígitos e hífen, com até 28 caracteres."
  }
}

variable "cluster_arn" {
  description = "Cluster ECS da plataforma (L1), lido do SSM."
  type        = string
}

variable "vpc_id" {
  description = "VPC do target group."
  type        = string
}

variable "subnet_ids" {
  description = "Subnets das tasks (awsvpc)."
  type        = list(string)
}

variable "security_group_ids" {
  description = "Security groups das tasks."
  type        = list(string)
}

variable "assign_public_ip" {
  description = "Endereço público nas tasks: necessário em subnet pública sem NAT, para o pull da imagem."
  type        = bool
  default     = false
}

variable "image" {
  description = "Referência completa da imagem OCI, <repositório>:sha-<commit> (artefato único, ADR 0008)."
  type        = string
}

variable "ecr_repository_arn" {
  description = "ARN do repositório ECR da imagem; restringe a permissão de pull da task."
  type        = string
}

variable "container_port" {
  description = "Porta em que o serviço escuta (variável PORT do contrato de execução)."
  type        = number
  default     = 8080
}

variable "health_check_path" {
  description = "Path de health do contrato de execução, usado pelo target group do ALB."
  type        = string
  default     = "/health"
}

variable "health_check_matcher" {
  description = "Códigos HTTP que o target group aceita como saudáveis."
  type        = string
  default     = "200-299"
}

variable "stickiness_seconds" {
  description = "Tempo, em segundos, em que o ALB leva o mesmo navegador à mesma cópia (cookie do ALB). Nulo distribui cada pedido sem lembrar a cópia."
  type        = number
  default     = null

  validation {
    condition     = var.stickiness_seconds == null || try(var.stickiness_seconds >= 1 && var.stickiness_seconds <= 604800, false)
    error_message = "A afinidade vai de 1 segundo a 7 dias (604800), o limite do ALB."
  }
}

variable "wait_for_steady_state" {
  description = "Faz o apply esperar a troca terminar, e falhar quando a versão nova não sobe. Falso devolve o controle assim que o ECS aceita a mudança."
  type        = bool
  default     = false
}

variable "static_assets" {
  description = "Arquivos estáticos que o serviço entrega, com os da versão anterior ao lado dos da versão atual, para a aba aberta antes da troca continuar achando os dela. Antes de o serviço subir, a imagem anterior e a atual rodam `copy_command`, que grava os próprios arquivos em /assets; o serviço lê o resultado em `serve_path`. Sem `previous_image`, só os da versão atual."
  type = object({
    copy_command   = list(string)
    serve_path     = string
    previous_image = optional(string)
  })
  default = null
}

variable "load_balancer_enabled" {
  description = "Cria o target group e liga o serviço ao ALB. Falso para o serviço que não recebe tráfego (worker de fila): sem target group, sem regra e sem health check do ALB."
  type        = bool
  default     = true
}

variable "health_check_command" {
  description = "Health check do container (comando do ECS, como [\"CMD\", \"curl\", \"-fsS\", \"http://127.0.0.1:8080/health/live\"]); a imagem precisa ter o executável. Nulo deixa a saúde só com o ALB."
  type        = list(string)
  default     = null

  validation {
    condition     = var.health_check_command == null || try(contains(["CMD", "CMD-SHELL"], var.health_check_command[0]), false)
    error_message = "O comando começa por CMD ou CMD-SHELL, como pede o ECS."
  }
}

variable "environment" {
  description = "Variáveis de ambiente do container, além de PORT."
  type        = map(string)
  default     = {}
}

variable "cpu" {
  description = "CPU da task em unidades (par válido do Fargate com memory)."
  type        = number
  default     = 256
}

variable "memory" {
  description = "Memória da task em MiB (par válido do Fargate com cpu)."
  type        = number
  default     = 512
}

variable "desired_count" {
  description = "Quantidade de tasks do serviço sem escala automática."
  type        = number
  default     = 1
}

variable "autoscaling" {
  description = "Escala automática por CPU: mínimo e máximo de tasks e a CPU média alvo, em %. Sem ela, a quantidade é a de desired_count."
  type = object({
    min        = number
    max        = number
    cpu_target = number
  })
  default = null

  validation {
    condition = var.autoscaling == null ? true : (
      var.autoscaling.min >= 1 &&
      var.autoscaling.max >= var.autoscaling.min &&
      var.autoscaling.cpu_target >= 10 && var.autoscaling.cpu_target <= 90
    )
    error_message = "A escala pede min de pelo menos 1, max não menor que min e cpu_target de 10 a 90."
  }
}

variable "log_retention_days" {
  description = "Retenção do log group da task, em dias."
  type        = number
  default     = 14
}

variable "health_check_grace_period" {
  description = "Segundos, a partir do início da tarefa, em que a reprovação na saúde do ALB não a derruba; maior que a partida do serviço."
  type        = number
  default     = 30
}

variable "deregistration_delay" {
  description = "Segundos de drenagem ao tirar um alvo do target group."
  type        = number
  default     = 10
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}

variable "service_discovery_namespace" {
  description = "Namespace privado do Cloud Map onde cada tarefa se registra com o próprio endereço, para outro serviço achá-la pelo nome (<name>.<namespace>); null não registra."
  type = object({
    id   = string
    name = string
  })
  default = null
}
