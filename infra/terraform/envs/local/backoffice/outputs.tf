output "bff_address" {
  description = "Endereço do BFF em modo HTTP na rede dos containers (Cloud Map)."
  value       = module.bff.service_discovery_address
}

output "panel_url" {
  description = "Origem do painel no navegador."
  value       = local.contract["backoffice/panel/base-url"]
}
