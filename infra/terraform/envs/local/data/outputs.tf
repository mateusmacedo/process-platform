output "ssm_parameters" {
  description = "Parâmetros publicados no SSM (chave => nome completo)."
  value       = module.contract.names
}

output "access_table_name" {
  description = "Nome da tabela do serviço access."
  value       = module.access_table.name
}

output "board_table_name" {
  description = "Nome da tabela do serviço board."
  value       = module.board_table.name
}
