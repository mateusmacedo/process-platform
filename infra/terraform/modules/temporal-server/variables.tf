variable "name" {
  description = "Nome do serviço ECS, da família da tarefa e do serviço no Cloud Map (o endereço é <nome>.<namespace do Cloud Map>)."
  type        = string
  default     = "temporal"
}

variable "cluster_arn" {
  description = "Cluster ECS."
  type        = string
}

variable "subnet_ids" {
  description = "Subnets das tarefas."
  type        = list(string)
}

variable "security_group_ids" {
  description = "Security groups das tarefas; um deles precisa ser liberado no banco."
  type        = list(string)
}

variable "assign_public_ip" {
  description = "Dá IP público às tarefas (subnet pública sem NAT, como a do ambiente local)."
  type        = bool
  default     = false
}

variable "server_image" {
  description = "Imagem do servidor (temporalio/server ou o espelho dela)."
  type        = string
}

variable "admin_tools_image" {
  description = "Imagem das ferramentas (temporalio/admin-tools ou o espelho dela), da mesma versão do servidor."
  type        = string
}

variable "ecr_repository_arns" {
  description = "Repositórios ECR de onde a tarefa puxa as duas imagens."
  type        = list(string)
}

variable "database" {
  description = "Postgres do servidor: endereço, porta, usuário e o ARN do segredo com a senha (texto puro)."
  type = object({
    address             = string
    port                = number
    username            = string
    password_secret_arn = string
  })
}

variable "service_discovery_namespace" {
  description = "Namespace privado do Cloud Map onde a tarefa se registra."
  type = object({
    id   = string
    name = string
  })
}

variable "temporal_namespace" {
  description = "Namespace do Temporal do ambiente, criado pelo container namespace."
  type        = string
}

variable "namespace_retention" {
  description = "Retenção das execuções fechadas no namespace (formato da CLI, como 24h)."
  type        = string
  default     = "24h"
}

variable "search_attributes" {
  description = "Atributos de busca do namespace, nome => tipo (Keyword, Text, Int, Double, Bool, Datetime ou KeywordList)."
  type        = map(string)
  default     = {}

  validation {
    condition = alltrue([
      for name, type in var.search_attributes :
      can(regex("^[A-Za-z][A-Za-z0-9_]*$", name)) && contains(["Keyword", "Text", "Int", "Double", "Bool", "Datetime", "KeywordList"], type)
    ])
    error_message = "Cada atributo tem nome alfanumérico e um tipo do Temporal (Keyword, Text, Int, Double, Bool, Datetime ou KeywordList)."
  }
}

variable "history_shards" {
  description = "Shards do histórico. Fixo na criação do banco: mudar depois pede um banco novo."
  type        = number
  default     = 4
}

# NOTE: `any`, e não `map(any)`: os valores do dynamic config misturam tipos
# (booleano e número), e um mapa do Terraform pede um tipo só.
variable "dynamic_config" {
  description = "Dynamic config do servidor, chave => valor; cada valor vira [{ value = ... }]."
  type        = any
  default     = {}
}

# WORKAROUND(floci-2.6.0): a tarefa só entra na rede da VPC depois de todos os
# containers partirem, e um `dependsOn` que espera o banco (só na VPC) nunca
# termina. `retry` parte os três juntos: o servidor tenta de novo até o schema
# existir, e o namespace espera o servidor no próprio laço. Na AWS, `depends_on`.
variable "start_order" {
  description = "Ordem de partida dos containers: depends_on (schema, depois o servidor, depois o namespace) ou retry (contorno do Floci)."
  type        = string
  default     = "depends_on"

  validation {
    condition     = contains(["depends_on", "retry"], var.start_order)
    error_message = "Use depends_on ou retry."
  }
}

variable "cpu" {
  description = "CPU da tarefa (unidades do Fargate)."
  type        = number
  default     = 512
}

variable "memory" {
  description = "Memória da tarefa, em MiB (par válido do Fargate com a CPU)."
  type        = number
  default     = 1024
}

variable "log_retention_days" {
  description = "Retenção do log group."
  type        = number
  default     = 14
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
