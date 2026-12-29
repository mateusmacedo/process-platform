output "id" {
  description = "ID da distribuição, pedido pela limpeza do cache."
  value       = aws_cloudfront_distribution.this.id
}

output "arn" {
  description = "ARN da distribuição."
  value       = aws_cloudfront_distribution.this.arn
}

output "domain_name" {
  description = "Nome gerado da distribuição, o alvo do registro de DNS do nome público."
  value       = aws_cloudfront_distribution.this.domain_name
}

output "access_logs_bucket_name" {
  description = "Nome do bucket que recebe o registro de acesso."
  value       = aws_s3_bucket.edge_logs.id
}
