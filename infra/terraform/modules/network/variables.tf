variable "name" {
  description = "Prefixo dos nomes dos recursos, por exemplo process-platform-local."
  type        = string
}

variable "cidr_block" {
  description = "CIDR da VPC."
  type        = string
}

variable "public_subnets" {
  description = "Subnets públicas por zona de disponibilidade (zona => CIDR). O ALB exige pelo menos duas zonas."
  type        = map(string)

  validation {
    condition     = length(var.public_subnets) >= 2
    error_message = "O ALB exige subnets em pelo menos duas zonas de disponibilidade."
  }
}

variable "alb_listener_ports" {
  description = "Portas dos listeners do ALB abertas no security group dele (HTTPS e o redirecionamento HTTP)."
  type        = list(number)
  default     = [443, 80]
}

variable "alb_ingress_cidrs" {
  description = "CIDRs que alcançam o listener do ALB."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

variable "service_port_range" {
  description = "Faixa de portas que o ALB alcança nos serviços (container, instância ou NodePort)."
  type = object({
    from = number
    to   = number
  })
  default = {
    from = 8080
    to   = 32767
  }
}

# WORKAROUND(floci-2.6.0): com skip_requesting_account_id, o provider não sabe a
# conta e lê a referência ao SG do ALB como "<conta>/sg-...", diferente do
# "sg-..." gravado; o plan nunca converge. Informar a conta grava a referência no
# formato lido. Na AWS fica null.
variable "sg_reference_account_id" {
  description = "Conta que qualifica a referência ao SG do ALB na regra dos serviços (contorno do Floci); null na AWS."
  type        = string
  default     = null
}

variable "tags" {
  description = "Tags adicionais."
  type        = map(string)
  default     = {}
}
