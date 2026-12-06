output "name" {
  description = "Nome do bucket."
  value       = aws_s3_bucket.this.id
}

output "arn" {
  description = "ARN do bucket."
  value       = aws_s3_bucket.this.arn
}

output "logs_bucket_name" {
  description = "Nome do bucket que recebe o registro de acesso."
  value       = aws_s3_bucket.logs.id
}
