output "api_id" {
  description = "ID da API."
  value       = aws_apigatewayv2_api.this.id
}

output "api_endpoint" {
  description = "Endereço da API na AWS."
  value       = aws_apigatewayv2_api.this.api_endpoint
}

output "access_log_group" {
  description = "Grupo de logs com o registro de acesso da API."
  value       = aws_cloudwatch_log_group.access.name
}
