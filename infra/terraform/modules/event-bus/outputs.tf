output "name" {
  description = "Nome do barramento."
  value       = aws_cloudwatch_event_bus.this.name
}

output "arn" {
  description = "ARN do barramento."
  value       = aws_cloudwatch_event_bus.this.arn
}

output "rule_arns" {
  description = "ARN de cada regra, por tipo de mensagem (`detail-type`)."
  value       = { for detail_type, rule in aws_cloudwatch_event_rule.this : detail_type => rule.arn }
}
