# Identidade (ADR 0021): o Cognito autentica e guarda os grupos básicos; os
# papéis por workspace são do serviço access.
#
# NOTE: o Floci é descartável; o destroy local precisa levar o pool junto, por
# isso a proteção contra exclusão fica desligada aqui.
#
# NOTE: o client de máquina do run lê as versões publicadas no process, para o
# worker do Temporal carregar o grafo (ADR 0030 e ADR 0033), e consulta o
# diretório no access, para achar o candidato que sai de uma expressão. Os da conferência
# de campo por API (ADR 0054): o do task e o run-field-check, da API do run,
# chamam o activity-worker, cada um com o seu segredo, e o do activity-worker lê a
# conexão no process. O run-field-check é separado do client do worker do run para a
# API não herdar os escopos dele. Os do board e do integration só
# consultam no access a situação do workspace, com um escopo próprio, para não
# lerem o diretório; o run pede o mesmo escopo antes de um efeito. O do
# assistance consulta no access as permissões de quem pediu a sugestão e a
# situação do workspace.
module "identity" {
  source = "../../../modules/cognito"

  name            = local.name
  issuer_base_url = var.endpoint

  deletion_protection = false
  self_signup_enabled = true

  domain_prefix = "process-platform-local"

  clients = {
    backoffice = {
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
        "workspaces.status"   = "Consultar se um workspace foi excluído"
        "permissions.read"    = "Consultar as permissões de um membro num workspace"
      }
    }
  }

  machine_clients = {
    run = {
      scopes = [
        "process-platform-services/processes.read",
        "process-platform-services/directory.read",
        "process-platform-services/workspaces.status",
      ]
    }
    task            = { scopes = ["process-platform-services/connections.check"] }
    run-field-check = { scopes = ["process-platform-services/connections.check"] }
    activity-worker = { scopes = ["process-platform-services/processes.read"] }
    board           = { scopes = ["process-platform-services/workspaces.status"] }
    integration     = { scopes = ["process-platform-services/workspaces.status"] }
    assistance = {
      scopes = [
        "process-platform-services/permissions.read",
        "process-platform-services/workspaces.status",
      ]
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

resource "aws_secretsmanager_secret" "run_field_check_client" {
  name                    = "process-platform/local/run/field-check-client"
  description             = "Cognito machine client credentials used by the run API to check fields"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "run_field_check_client" {
  secret_id = aws_secretsmanager_secret.run_field_check_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["run-field-check"]
    client_secret = module.identity.machine_client_secrets["run-field-check"]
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

resource "aws_secretsmanager_secret" "board_cognito_client" {
  name                    = "process-platform/local/board/cognito-client"
  description             = "Cognito machine client credentials used by the board consumer"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "board_cognito_client" {
  secret_id = aws_secretsmanager_secret.board_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["board"]
    client_secret = module.identity.machine_client_secrets["board"]
  })
}

resource "aws_secretsmanager_secret" "integration_cognito_client" {
  name                    = "process-platform/local/integration/cognito-client"
  description             = "Cognito machine client credentials used by the integration API and consumer"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "integration_cognito_client" {
  secret_id = aws_secretsmanager_secret.integration_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["integration"]
    client_secret = module.identity.machine_client_secrets["integration"]
  })
}

resource "aws_secretsmanager_secret" "assistance_cognito_client" {
  name                    = "process-platform/local/assistance/cognito-client"
  description             = "Cognito machine client credentials used by the assistance consumer"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "assistance_cognito_client" {
  secret_id = aws_secretsmanager_secret.assistance_cognito_client.id
  secret_string = jsonencode({
    client_id     = module.identity.machine_client_ids["assistance"]
    client_secret = module.identity.machine_client_secrets["assistance"]
  })
}
