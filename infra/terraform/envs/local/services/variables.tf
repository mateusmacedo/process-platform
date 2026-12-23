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

variable "domain_name" {
  description = "Domínio dos hosts dos serviços no ALB (<serviço>.<domínio>)."
  type        = string
  default     = "process-platform.local"
}

variable "image_tag" {
  description = "Tag das imagens (L3). Nula usa tools/container/image-tag.sh, a mesma regra do docker:push-floci."
  type        = string
  default     = null
}

variable "services" {
  description = <<-EOT
    Serviços de container (L4) e o estágio de cada um. Em stages, a chave é o
    destino (ec2, ecs ou eks) e o valor é o peso no ALB: duas chaves ao mesmo
    tempo fazem o blue/green, peso 0 deixa o destino implantado fora da regra e
    tirar a chave o destrói. priority é o início da faixa reservada do serviço
    no ALB (registro em services.auto.tfvars). load_balancer = false é o
    serviço sem tráfego (worker de fila): só no estágio ecs, sem priority, sem
    regra no ALB e com a saúde em health_check_command. environment_parameters
    leva ao container o valor de uma chave do contrato SSM (variável => chave),
    com parameter_host trocando, nesses valores, o endereço do Floci visto do
    host (from) pelo visto da rede dos containers (to); task_permissions dá à
    role da task as ações sobre os ARNs de chaves do contrato, com conditions
    opcionais (operador, chave de condição e os valores de chaves do
    contrato);
    optional_environment_parameters faz o mesmo com chaves que podem não ter
    sido publicadas: sem a chave, a variável não vai ao container.
    image_tag_variable é a variável do container que recebe a tag da imagem
    (o build id do Worker Versioning do run-worker).
  EOT
  type = map(object({
    stages                          = map(number)
    priority                        = optional(number)
    load_balancer                   = optional(bool, true)
    port                            = optional(number, 8080)
    health_check_path               = optional(string, "/health")
    health_check_command            = optional(list(string))
    image_tag                       = optional(string)
    image_tag_variable              = optional(string)
    node_port                       = optional(number)
    cpu                             = optional(number, 256)
    memory                          = optional(number, 512)
    environment                     = optional(map(string), {})
    environment_parameters          = optional(map(string), {})
    optional_environment_parameters = optional(map(string), {})
    parameter_host = optional(object({
      from = string
      to   = string
    }))
    task_permissions = optional(list(object({
      actions             = list(string)
      resource_parameters = list(string)
      conditions = optional(list(object({
        test             = string
        variable         = string
        value_parameters = list(string)
      })), [])
    })), [])
  }))

  validation {
    condition = alltrue(flatten([
      for svc in values(var.services) : [for stage in keys(svc.stages) : contains(["ec2", "ecs", "eks"], stage)]
    ]))
    error_message = "Os estágios válidos são ec2, ecs e eks."
  }

  validation {
    condition     = alltrue([for svc in values(var.services) : length(svc.stages) > 0 && sum(values(svc.stages)) > 0])
    error_message = "Cada serviço precisa de pelo menos um estágio com peso maior que zero."
  }

  validation {
    condition     = alltrue([for svc in values(var.services) : !svc.load_balancer || svc.priority != null])
    error_message = "O serviço atrás do ALB precisa de priority."
  }

  validation {
    condition = length(distinct([for svc in values(var.services) : svc.priority if svc.load_balancer])) == length(
      [for svc in values(var.services) : svc if svc.load_balancer]
    )
    error_message = "Cada serviço tem a própria faixa de prioridade no ALB."
  }

  validation {
    condition     = alltrue([for svc in values(var.services) : svc.load_balancer || (length(svc.stages) == 1 && contains(keys(svc.stages), "ecs"))])
    error_message = "O serviço sem ALB (load_balancer = false) só roda no estágio ecs."
  }

  validation {
    condition     = alltrue([for svc in values(var.services) : !contains(keys(svc.stages), "eks") || svc.node_port != null])
    error_message = "O estágio eks exige node_port."
  }
}

variable "ec2_ami_id" {
  description = "AMI do estágio EC2. No Floci, ami-alpine vira um container Alpine."
  type        = string
  default     = "ami-alpine"
}

variable "ec2_registry_alias" {
  description = "Host da rede Docker que atende o ECR dentro da instância do Floci."
  type        = string
  default     = "floci"
}
