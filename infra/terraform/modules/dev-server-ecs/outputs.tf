output "target_group_arn" {
  description = "ARN do target group, para a regra no listener."
  value       = aws_lb_target_group.this.arn
}

output "service_name" {
  description = "Nome do serviço ECS."
  value       = aws_ecs_service.this.name
}
