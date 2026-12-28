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

output "password_min_length" {
  description = "Tamanho mínimo da senha, como o pool cobra."
  value       = aws_cognito_user_pool.this.password_policy[0].minimum_length
}

output "password_required_characters" {
  description = "Tipos de caractere que a senha precisa ter, como o pool cobra: `lowercase`, `uppercase`, `number` e `symbol`."
  value = compact([
    aws_cognito_user_pool.this.password_policy[0].require_lowercase ? "lowercase" : "",
    aws_cognito_user_pool.this.password_policy[0].require_uppercase ? "uppercase" : "",
    aws_cognito_user_pool.this.password_policy[0].require_numbers ? "number" : "",
    aws_cognito_user_pool.this.password_policy[0].require_symbols ? "symbol" : "",
  ])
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
  description = "Prefixo do domínio do provedor, ou null quando o pool não tem domínio."
  value       = local.has_domain ? aws_cognito_user_pool_domain.this[0].domain : null
}

output "oauth_base_url" {
  description = "Base do endereço em que os clients de máquina pegam o token. Null sem domínio e quando `issuer_base_url` está definido, porque o Floci não publica o domínio: o endereço dele é o do próprio endpoint."
  value = (
    local.has_domain && var.issuer_base_url == null
    ? "https://${aws_cognito_user_pool_domain.this[0].domain}.auth.${data.aws_region.current.region}.amazoncognito.com"
    : null
  )
}
