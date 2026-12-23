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

output "board_attachments_bucket_name" {
  description = "Nome do bucket dos anexos do serviço board."
  value       = module.board_attachments.name
}

output "task_files_bucket_name" {
  description = "Nome do bucket dos arquivos do formulário, do serviço task."
  value       = module.task_files.name
}

output "process_table_name" {
  description = "Nome da tabela do serviço process."
  value       = module.process_table.name
}

output "process_drafts_bucket_name" {
  description = "Nome do bucket dos rascunhos do serviço process."
  value       = module.process_drafts.name
}
