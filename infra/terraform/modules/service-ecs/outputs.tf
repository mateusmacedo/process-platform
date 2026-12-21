output "target_group_arn" {
  description = "Target group do estágio ECS, para a regra do serviço no ALB; nulo sem ALB."
  value       = try(aws_lb_target_group.this[0].arn, null)
}

output "service_name" {
  description = "Nome do serviço ECS."
  value       = aws_ecs_service.this.name
}

output "task_definition_arn" {
  description = "ARN da revisão da task definition em uso."
  value       = aws_ecs_task_definition.this.arn
}

output "task_role_arn" {
  description = "Role da task, onde entram as permissões do serviço."
  value       = aws_iam_role.task.arn
}

output "task_role_name" {
  description = "Nome da role da task, para a policy com as permissões do serviço."
  value       = aws_iam_role.task.name
}

output "image" {
  description = "Imagem que as tasks rodam."
  value       = var.image
}

output "service_discovery_address" {
  description = "Endereço do serviço no Cloud Map (<name>.<namespace>:<porta>), ou null sem registro."
  value       = var.service_discovery_namespace == null ? null : "${var.name}.${var.service_discovery_namespace.name}:${var.container_port}"
}
