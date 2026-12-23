output "otlp_endpoint" {
  description = "Endereço OTLP/HTTP do Collector, publicado no SSM."
  value       = module.observability.otlp_endpoint
}

output "grafana_url" {
  description = "Endereço do Grafana no navegador."
  value       = module.observability.grafana_url
}

output "grafana_admin_secret_arn" {
  description = "ARN do segredo com a senha do usuário admin do Grafana."
  value       = module.observability.grafana_admin_secret_arn
}

output "ssm_parameters" {
  description = "Parâmetros publicados no SSM (chave => nome completo)."
  value       = module.contract.names
}
