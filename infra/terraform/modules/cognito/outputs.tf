output "user_pool_id" {
  description = "ID do user pool."
  value       = aws_cognito_user_pool.this.id
}

output "user_pool_arn" {
  description = "ARN do user pool."
  value       = aws_cognito_user_pool.this.arn
}

output "issuer" {
  description = "Emissor (claim iss) dos tokens do pool."
  value       = local.issuer
}

output "jwks_uri" {
  description = "Endereço das chaves públicas que assinam os tokens."
  value       = "${local.issuer}/.well-known/jwks.json"
}

output "client_ids" {
  description = "ID de cada app client, por nome."
  value       = { for name, client in aws_cognito_user_pool_client.this : name => client.id }
}

output "client_secrets" {
  description = "Segredo de cada app client, por nome. Vai para o Secrets Manager, nunca para o SSM."
  value       = { for name, client in aws_cognito_user_pool_client.this : name => client.client_secret }
  sensitive   = true
}

output "group_names" {
  description = "Nomes dos grupos do pool."
  value       = sort(keys(aws_cognito_user_group.this))
}

output "machine_client_ids" {
  description = "ID de cada client de máquina, por nome."
  value       = { for name, client in aws_cognito_user_pool_client.machine : name => client.id }
}

output "machine_client_secrets" {
  description = "Segredo de cada client de máquina, por nome. Vai para o Secrets Manager, nunca para o SSM."
  value       = { for name, client in aws_cognito_user_pool_client.machine : name => client.client_secret }
  sensitive   = true
}
