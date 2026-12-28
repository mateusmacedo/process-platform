# Identidade (ADR 0021): o Cognito autentica e guarda os grupos básicos; os
# papéis por workspace são do serviço access.
#
# NOTE: o Floci é descartável; o destroy local precisa levar o pool junto, por
# isso a proteção contra exclusão fica desligada aqui.
#
# WORKAROUND(floci-2.6.0): o Floci aceita o domínio do user pool, mas recusa o
# tema da página de login (`SetUICustomization` volta `UnsupportedOperation`).
# O tema fica desligado aqui e liga numa conta AWS real; remover a linha
# quando o Floci passar a aceitar a operação. A página de login do Floci só tem
# o formulário de entrar: no local, a pessoa entra por convite ou pela
# administração (`admin-create-user`).
#
# NOTE: o client de máquina do run lê as versões publicadas no process, para o
# worker do Temporal carregar o grafo (ADR 0030 e ADR 0033), e consulta o
# diretório no access, para achar o candidato que sai de uma expressão. Os da conferência
# de campo por API (ADR 0054): o do task chama o activity-worker, e o do
# activity-worker lê a conexão no process.
module "identity" {
  source = "../../../modules/cognito"

  name            = local.name
  issuer_base_url = var.endpoint

  deletion_protection = false
  self_signup_enabled = true

  domain_prefix           = "process-platform-local"
  hosted_ui_theme_enabled = false

  clients = {
    backoffice = {
      callback_urls            = ["${var.backoffice_url}/auth/callback"]
      logout_urls              = ["${var.backoffice_url}/entrar"]
      password_sign_in_enabled = true
    }
  }

  resource_servers = {
    process-platform-services = {
      name = "Serviços da plataforma"
      scopes = {
        "processes.read"      = "Ler versões publicadas de processos"
        "integrations.ingest" = "Enviar eventos de entrada de uma integração"
        "connections.check"   = "Conferir o valor de um campo numa conexão"
        "directory.read"      = "Consultar o diretório de um workspace"
      }
    }
  }

  machine_clients = {
    run = {
      scopes = [
        "process-platform-services/processes.read",
        "process-platform-services/directory.read",
      ]
    }
    task            = { scopes = ["process-platform-services/connections.check"] }
    activity-worker = { scopes = ["process-platform-services/processes.read"] }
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
  name                    = "process-platform/local/backoffice/cognito-client"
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

resource "aws_secretsmanager_secret" "run_cognito_client" {
  name                    = "process-platform/local/run/cognito-client"
  description             = "Cognito machine client credentials used by the run worker"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "run_cognito_client" {
  secret_id = aws_secretsmanager_secret.run_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["run"]
    client_secret = module.identity.machine_client_secrets["run"]
  })
}

resource "aws_secretsmanager_secret" "task_cognito_client" {
  name                    = "process-platform/local/task/cognito-client"
  description             = "Cognito machine client credentials used by the task API"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "task_cognito_client" {
  secret_id = aws_secretsmanager_secret.task_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["task"]
    client_secret = module.identity.machine_client_secrets["task"]
  })
}

resource "aws_secretsmanager_secret" "activity_worker_cognito_client" {
  name                    = "process-platform/local/activity-worker/cognito-client"
  description             = "Cognito machine client credentials used by the field check function"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "activity_worker_cognito_client" {
  secret_id = aws_secretsmanager_secret.activity_worker_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["activity-worker"]
    client_secret = module.identity.machine_client_secrets["activity-worker"]
  })
}
