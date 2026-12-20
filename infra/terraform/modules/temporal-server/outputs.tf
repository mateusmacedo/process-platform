output "address" {
  description = "Endereço do frontend gRPC (<nome>.<namespace do Cloud Map>:7233)."
  value       = local.address
}

output "service_name" {
  description = "Nome do serviço ECS."
  value       = aws_ecs_service.this.name
}

output "discovery_service_arn" {
  description = "ARN do serviço no Cloud Map."
  value       = aws_service_discovery_service.this.arn
}

output "log_group_name" {
  description = "Log group dos três containers."
  value       = aws_cloudwatch_log_group.this.name
}
