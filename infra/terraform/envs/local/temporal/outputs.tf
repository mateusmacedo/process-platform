output "address" {
  description = "Endereço do frontend do Temporal, publicado no SSM."
  value       = module.temporal.address
}

output "ssm_parameters" {
  description = "Parâmetros publicados no SSM (chave => nome completo)."
  value       = module.contract.names
}
