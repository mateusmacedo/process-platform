# Identidade (ADR 0021): o Cognito autentica e guarda os grupos básicos; os
# papéis por workspace são do serviço access.
#
# NOTE: o Floci é descartável; o destroy local precisa levar o pool junto, por
# isso a proteção contra exclusão fica desligada aqui.
module "identity" {
  source = "../../../modules/cognito"

  name            = local.name
  issuer_base_url = var.endpoint

  deletion_protection = false
  self_signup_enabled = true

  clients = {
    backoffice = {
      callback_urls = ["${var.backoffice_url}/auth/callback"]
      logout_urls   = ["${var.backoffice_url}/entrar"]
    }
  }

  groups = {
    platform-admins = {
      description = "Administram usuários, grupos e papéis"
      precedence  = 1
    }
  }
}

# NOTE: o segredo do app client vai para o Secrets Manager; o SSM publica só o
# ARN dele (ADR 0004).
resource "aws_secretsmanager_secret" "backoffice_cognito_client" {
  name                    = "playground/local/backoffice/cognito-client"
  description             = "Cognito app client credentials used by the backoffice server"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "backoffice_cognito_client" {
  secret_id = aws_secretsmanager_secret.backoffice_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.client_ids["backoffice"]
    client_secret = module.identity.client_secrets["backoffice"]
  })
}
