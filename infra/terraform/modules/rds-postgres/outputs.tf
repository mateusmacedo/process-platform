output "address" {
  description = "Endereço do banco."
  value       = aws_db_instance.this.address
}

output "port" {
  description = "Porta do banco."
  value       = aws_db_instance.this.port
}

output "arn" {
  description = "ARN da instância."
  value       = aws_db_instance.this.arn
}

output "username" {
  description = "Usuário mestre."
  value       = aws_db_instance.this.username
}

output "secret_arn" {
  description = "ARN do segredo com a senha do usuário mestre (texto puro)."
  value       = aws_secretsmanager_secret.master.arn
}

output "security_group_id" {
  description = "Security group do banco."
  value       = aws_security_group.this.id
}
