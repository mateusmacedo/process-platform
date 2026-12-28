data "aws_region" "current" {}

# NOTE: o atributo `endpoint` do pool vem sem esquema
# (cognito-idp.<região>.amazonaws.com/<id>), e o emissor da AWS usa https.
locals {
  has_domain = var.domain_prefix != ""

  issuer = (
    var.issuer_base_url == null
    ? "https://${aws_cognito_user_pool.this.endpoint}"
    : "${trimsuffix(var.issuer_base_url, "/")}/${aws_cognito_user_pool.this.id}"
  )
}

# WHY: o MFA fica desligado até existir conta AWS real (ADR 0021); o Floci não
# entrega SMS nem foi testado com TOTP.
resource "aws_cognito_user_pool" "this" {
  name = var.name

  username_attributes      = ["email"]
  auto_verified_attributes = ["email"]
  deletion_protection      = var.deletion_protection ? "ACTIVE" : "INACTIVE"

  mfa_configuration = "OFF"

  username_configuration {
    case_sensitive = false
  }

  password_policy {
    minimum_length                   = var.password_minimum_length
    require_lowercase                = true
    require_uppercase                = true
    require_numbers                  = true
    require_symbols                  = false
    temporary_password_validity_days = 7
  }

  admin_create_user_config {
    allow_admin_create_user_only = !var.self_signup_enabled
  }

  account_recovery_setting {
    recovery_mechanism {
      name     = "verified_email"
      priority = 1
    }
  }

  verification_message_template {
    default_email_option = "CONFIRM_WITH_CODE"
    email_subject        = "Seu código de acesso"
    email_message        = "Seu código é {####}. Digite-o na tela em que você o pediu. Se não foi você, ignore este e-mail: nada muda na sua conta."
  }

  tags = merge(var.tags, { Name = var.name })
}

# WHY: o client é confidencial porque quem fala com o provedor é o BFF, que
# guarda o segredo; o navegador nunca recebe token nem segredo (ADR 0021). O
# único fluxo de senha é o administrativo, e só no client que o pede: além do
# segredo, ele exige a permissão IAM no pool, que só a role do BFF tem. O
# USER_PASSWORD_AUTH fica desligado, porque aceitaria senha só com o segredo.
# O e-mail fica fora do que a pessoa escreve: o token do login por senha deixa
# mudar os próprios atributos, e é pelo e-mail que um convite acha a pessoa.
resource "aws_cognito_user_pool_client" "this" {
  for_each = var.clients

  name         = each.key
  user_pool_id = aws_cognito_user_pool.this.id

  generate_secret = true
  explicit_auth_flows = concat(
    ["ALLOW_REFRESH_TOKEN_AUTH"],
    each.value.password_sign_in_enabled ? ["ALLOW_ADMIN_USER_PASSWORD_AUTH"] : [],
  )
  auth_session_validity = each.value.password_sign_in_enabled ? var.password_step_validity_minutes : null

  allowed_oauth_flows_user_pool_client = true
  allowed_oauth_flows                  = ["code"]
  allowed_oauth_scopes                 = ["openid", "email", "profile"]
  supported_identity_providers         = ["COGNITO"]
  callback_urls                        = each.value.callback_urls
  logout_urls                          = each.value.logout_urls

  prevent_user_existence_errors = "ENABLED"
  enable_token_revocation       = true

  read_attributes  = ["email", "email_verified", "name"]
  write_attributes = ["name"]

  access_token_validity  = var.access_token_validity_minutes
  id_token_validity      = var.access_token_validity_minutes
  refresh_token_validity = var.refresh_token_validity_days

  token_validity_units {
    access_token  = "minutes"
    id_token      = "minutes"
    refresh_token = "days"
  }
}

resource "aws_cognito_resource_server" "this" {
  for_each = var.resource_servers

  identifier   = each.key
  name         = each.value.name
  user_pool_id = aws_cognito_user_pool.this.id

  dynamic "scope" {
    for_each = each.value.scopes
    content {
      scope_name        = scope.key
      scope_description = scope.value
    }
  }
}

# WHY: o client de máquina serve a um serviço que consulta outro sem pessoa na
# ponta (ADR 0033): só credenciais de cliente, sem URL de retorno, sem fluxo de
# pessoa e com o escopo de leitura que o serviço consultado confere.
resource "aws_cognito_user_pool_client" "machine" {
  for_each = var.machine_clients

  name         = each.key
  user_pool_id = aws_cognito_user_pool.this.id

  generate_secret     = true
  explicit_auth_flows = ["ALLOW_REFRESH_TOKEN_AUTH"]

  allowed_oauth_flows_user_pool_client = true
  allowed_oauth_flows                  = ["client_credentials"]
  allowed_oauth_scopes                 = each.value.scopes
  supported_identity_providers         = ["COGNITO"]

  prevent_user_existence_errors = "ENABLED"
  enable_token_revocation       = true

  access_token_validity = var.access_token_validity_minutes

  token_validity_units {
    access_token = "minutes"
  }

  depends_on = [aws_cognito_resource_server.this]
}

resource "aws_cognito_user_group" "this" {
  for_each = var.groups

  name         = each.key
  user_pool_id = aws_cognito_user_pool.this.id
  description  = each.value.description
  precedence   = each.value.precedence
}

# NOTE: o domínio usa o prefixo do Cognito, sem domínio próprio nem DNS. A
# página de login do provedor responde nele; criar conta, confirmar o e-mail e
# recuperar senha são telas do provedor (ADR 0021).
resource "aws_cognito_user_pool_domain" "this" {
  count = local.has_domain ? 1 : 0

  domain       = var.domain_prefix
  user_pool_id = aws_cognito_user_pool.this.id
}

# NOTE: sem `client_id`, o tema vale para todos os app clients do pool.
resource "aws_cognito_user_pool_ui_customization" "this" {
  count = local.has_domain && var.hosted_ui_theme_enabled ? 1 : 0

  user_pool_id = aws_cognito_user_pool_domain.this[0].user_pool_id
  css          = file("${path.module}/theme/hosted-ui.css")
}
