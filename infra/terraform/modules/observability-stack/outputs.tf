output "otlp_endpoint" {
  description = "Endereço OTLP/HTTP do Collector, pelo nome do Cloud Map."
  value       = local.otlp_endpoint
}

output "grafana_url" {
  description = "Endereço do Grafana no navegador."
  value       = var.grafana_root_url
}

output "grafana_admin_secret_arn" {
  description = "ARN do segredo com a senha do usuário admin do Grafana."
  value       = aws_secretsmanager_secret.grafana_admin.arn
}
