output "name" {
  description = "Nome da fila."
  value       = aws_sqs_queue.this.name
}

output "url" {
  description = "URL da fila."
  value       = aws_sqs_queue.this.url
}

output "arn" {
  description = "ARN da fila."
  value       = aws_sqs_queue.this.arn
}

output "dlq_url" {
  description = "URL da DLQ."
  value       = aws_sqs_queue.dlq.url
}

output "dlq_arn" {
  description = "ARN da DLQ."
  value       = aws_sqs_queue.dlq.arn
}
