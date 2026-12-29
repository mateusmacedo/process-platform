output "panel_url" {
  description = "Endereço do painel no navegador, com a borda no ar."
  value       = local.contract["backoffice/edge/base-url"]
}

output "distribution_id" {
  description = "ID da distribuição."
  value       = module.distribution.id
}

output "origin_protocol" {
  description = "Protocolo do listener que só a distribuição usa."
  value       = var.origin_protocol
}

output "origin_port" {
  description = "Porta do listener do balanceador que só a distribuição usa."
  value       = var.origin_port
}
