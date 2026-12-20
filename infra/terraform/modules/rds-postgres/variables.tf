variable "name" {
  description = "Identificador da instância; nomeia também o subnet group, o security group e o segredo."
  type        = string
}

variable "vpc_id" {
  description = "VPC do banco."
  type        = string
}

variable "subnet_ids" {
  description = "Subnets do DB subnet group; o endereço do banco fica numa delas."
  type        = list(string)

  validation {
    condition     = length(var.subnet_ids) >= 2
    error_message = "O DB subnet group pede subnets em ao menos duas zonas."
  }
}

variable "allowed_security_group_ids" {
  description = "Security groups que alcançam a porta do banco (os dos serviços que o usam)."
  type        = set(string)
}

variable "engine_version" {
  description = "Versão do Postgres, fixada: a atualização é decisão, e não automática."
  type        = string
  default     = "16.4"
}

variable "instance_class" {
  description = "Classe da instância."
  type        = string
  default     = "db.t3.micro"
}

variable "allocated_storage" {
  description = "Armazenamento inicial, em GiB."
  type        = number
  default     = 20
}

variable "username" {
  description = "Usuário mestre."
  type        = string
}

variable "port" {
  description = "Porta do banco."
  type        = number
  default     = 5432
}

variable "password_version" {
  description = "Versão da senha do usuário mestre: subir o número gera e grava uma senha nova no banco e no segredo."
  type        = number
  default     = 1
}

variable "backup_retention_days" {
  description = "Dias de backup automático; 0 desliga."
  type        = number
  default     = 7
}

variable "deletion_protection" {
  description = "Protege a instância contra exclusão, pede o snapshot final no destroy e guarda o segredo apagado por 30 dias. O ambiente local desliga, para o destroy levar tudo."
  type        = bool
  default     = true
}

# WORKAROUND(floci-2.6.0): com skip_requesting_account_id, o provider não sabe a
# conta e lê a referência ao SG de origem como "<conta>/sg-...", diferente do
# "sg-..." gravado; o plan nunca converge. Informar a conta grava a referência no
# formato lido (o mesmo contorno do módulo network). Na AWS fica null.
variable "sg_reference_account_id" {
  description = "Conta que qualifica a referência aos security groups liberados (contorno do Floci); null na AWS."
  type        = string
  default     = null
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
