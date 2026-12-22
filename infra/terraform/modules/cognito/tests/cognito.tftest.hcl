mock_provider "aws" {
  mock_resource "aws_cognito_user_pool" {
    defaults = {
      id       = "us-east-1_example"
      endpoint = "cognito-idp.us-east-1.amazonaws.com/us-east-1_example"
    }
  }

  mock_data "aws_region" {
    defaults = {
      region = "us-east-1"
    }
  }
}

variables {
  name = "process-platform-test"
  clients = {
    backoffice = {
      callback_urls = ["https://painel.example.com/auth/callback"]
      logout_urls   = ["https://painel.example.com/entrar"]
    }
  }
  groups = {
    platform-admins = { description = "Administradores", precedence = 1 }
  }
}

run "secure_defaults" {
  command = plan

  assert {
    condition     = aws_cognito_user_pool.this.deletion_protection == "ACTIVE"
    error_message = "O pool nasce protegido contra exclusão."
  }

  assert {
    condition     = aws_cognito_user_pool.this.admin_create_user_config[0].allow_admin_create_user_only
    error_message = "Sem pedido explícito, só um administrador cria usuários."
  }

  assert {
    condition     = aws_cognito_user_pool.this.password_policy[0].minimum_length == 12
    error_message = "A senha exige 12 caracteres por padrão."
  }

  assert {
    condition     = aws_cognito_user_pool_client.this["backoffice"].generate_secret
    error_message = "O app client é confidencial: o segredo fica no servidor."
  }

  assert {
    condition     = aws_cognito_user_pool_client.this["backoffice"].explicit_auth_flows == toset(["ALLOW_REFRESH_TOKEN_AUTH"])
    error_message = "Nenhum fluxo de senha por API: o login é o de código com PKCE."
  }

  assert {
    condition     = aws_cognito_user_pool_client.this["backoffice"].prevent_user_existence_errors == "ENABLED"
    error_message = "O login não revela se o e-mail existe."
  }

  assert {
    condition     = aws_cognito_user_pool_client.this["backoffice"].enable_token_revocation
    error_message = "O refresh token pode ser revogado no sair."
  }

  assert {
    condition     = aws_cognito_user_group.this["platform-admins"].precedence == 1
    error_message = "O grupo leva a precedência pedida."
  }
}

run "aws_issuer" {
  command = apply

  assert {
    condition     = output.issuer == "https://cognito-idp.us-east-1.amazonaws.com/us-east-1_example"
    error_message = "Sem base, o emissor é o da AWS, com https."
  }

  assert {
    condition     = output.jwks_uri == "https://cognito-idp.us-east-1.amazonaws.com/us-east-1_example/.well-known/jwks.json"
    error_message = "O JWKS fica sob o emissor."
  }
}

run "local_issuer" {
  command = apply

  variables {
    issuer_base_url     = "http://localhost:4566/"
    self_signup_enabled = true
    deletion_protection = false
  }

  assert {
    condition     = output.issuer == "http://localhost:4566/us-east-1_example"
    error_message = "No Floci, o emissor é o endpoint dele seguido do ID do pool."
  }

  assert {
    condition     = !aws_cognito_user_pool.this.admin_create_user_config[0].allow_admin_create_user_only
    error_message = "Com o cadastro ligado, a pessoa cria a própria conta."
  }

  assert {
    condition     = aws_cognito_user_pool.this.deletion_protection == "INACTIVE"
    error_message = "O ambiente descartável pode apagar o pool."
  }
}

run "short_password_rejected" {
  command = plan

  variables {
    password_minimum_length = 8
  }

  expect_failures = [var.password_minimum_length]
}

run "without_machine_clients_by_default" {
  command = plan

  assert {
    condition     = length(aws_cognito_user_pool_client.machine) == 0 && length(aws_cognito_resource_server.this) == 0
    error_message = "Sem client de máquina declarado, o pool não ganha client nem servidor de recursos."
  }
}

run "machine_client_uses_client_credentials_only" {
  command = apply

  variables {
    resource_servers = {
      process-platform-services = {
        name   = "Serviços da plataforma"
        scopes = { "processes.read" = "Ler versões publicadas de processos" }
      }
    }
    machine_clients = {
      run = { scopes = ["process-platform-services/processes.read"] }
    }
  }

  assert {
    condition     = aws_cognito_user_pool_client.machine["run"].allowed_oauth_flows == toset(["client_credentials"])
    error_message = "O client de máquina usa só credenciais de cliente."
  }

  assert {
    condition     = aws_cognito_user_pool_client.machine["run"].generate_secret
    error_message = "O client de máquina é confidencial."
  }

  assert {
    condition     = length(aws_cognito_user_pool_client.machine["run"].callback_urls) == 0
    error_message = "O client de máquina não tem URL de retorno."
  }

  assert {
    condition     = aws_cognito_user_pool_client.machine["run"].allowed_oauth_scopes == toset(["process-platform-services/processes.read"])
    error_message = "O client de máquina pede só os escopos declarados."
  }

  assert {
    condition     = aws_cognito_user_pool_client.this["backoffice"].allowed_oauth_flows == toset(["code"])
    error_message = "O client de pessoa continua só com o fluxo de código."
  }
}

run "machine_client_without_scope_rejected" {
  command = plan

  variables {
    machine_clients = {
      run = { scopes = [] }
    }
  }

  expect_failures = [var.machine_clients]
}

run "no_domain_by_default" {
  command = apply

  assert {
    condition     = length(aws_cognito_user_pool_domain.this) == 0 && length(aws_cognito_user_pool_ui_customization.this) == 0
    error_message = "Sem prefixo, o pool não tem domínio nem tema."
  }

  assert {
    condition     = output.domain == null && output.hosted_ui_base_url == null
    error_message = "Sem domínio, as saídas do domínio são nulas."
  }
}

run "domain_and_theme_on_aws" {
  command = apply

  variables {
    domain_prefix = "process-platform-test"
  }

  assert {
    condition     = aws_cognito_user_pool_domain.this[0].domain == "process-platform-test"
    error_message = "O domínio usa o prefixo pedido."
  }

  assert {
    condition     = length(aws_cognito_user_pool_ui_customization.this) == 1 && strcontains(aws_cognito_user_pool_ui_customization.this[0].css, ".submitButton-customizable")
    error_message = "Com domínio, o tema da página de login é aplicado."
  }

  assert {
    condition     = output.hosted_ui_base_url == "https://process-platform-test.auth.us-east-1.amazoncognito.com"
    error_message = "Na AWS, a base da página de login vem do domínio."
  }
}

run "theme_can_be_turned_off" {
  command = apply

  variables {
    domain_prefix           = "process-platform-test"
    hosted_ui_theme_enabled = false
  }

  assert {
    condition     = length(aws_cognito_user_pool_domain.this) == 1 && length(aws_cognito_user_pool_ui_customization.this) == 0
    error_message = "Com o tema desligado, só o domínio existe."
  }
}

run "floci_keeps_its_own_hosted_ui_address" {
  command = apply

  variables {
    domain_prefix           = "process-platform-test"
    hosted_ui_theme_enabled = false
    issuer_base_url         = "http://localhost:4566"
  }

  assert {
    condition     = output.hosted_ui_base_url == null && output.domain == "process-platform-test"
    error_message = "Com o emissor do Floci, a base da página de login não é publicada pelo domínio."
  }
}

run "invalid_domain_prefix_rejected" {
  command = plan

  variables {
    domain_prefix = "ProcessPlatform_Test"
  }

  expect_failures = [var.domain_prefix]
}
