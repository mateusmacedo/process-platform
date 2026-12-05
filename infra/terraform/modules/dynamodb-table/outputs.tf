output "name" {
  description = "Nome da tabela."
  value       = aws_dynamodb_table.this.name
}

output "arn" {
  description = "ARN da tabela."
  value       = aws_dynamodb_table.this.arn
}

output "stream_arn" {
  description = "ARN do stream da tabela; vazio quando o stream está desligado."
  value       = aws_dynamodb_table.this.stream_arn
}
