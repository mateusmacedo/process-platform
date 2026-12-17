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

output "domain" {
  description = "Prefixo do domínio da página de login, ou null quando o pool não tem domínio."
  value       = local.has_domain ? aws_cognito_user_pool_domain.this[0].domain : null
}

output "hosted_ui_base_url" {
  description = "Base da página de login do provedor. Null sem domínio e quando `issuer_base_url` está definido, porque o Floci não publica o domínio: o endereço dele é o do próprio endpoint."
  value = (
    local.has_domain && var.issuer_base_url == null
    ? "https://${aws_cognito_user_pool_domain.this[0].domain}.auth.${data.aws_region.current.region}.amazoncognito.com"
    : null
  )
}
