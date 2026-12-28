# Módulo `cognito`

User pool do Cognito da plataforma (L1), com app clients confidenciais e grupos. O Cognito autentica e guarda só os grupos básicos; papéis por workspace ficam fora dele ([ADR 0021](../../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)).

```hcl
module "identity" {
  source = "../../../modules/cognito"

  name            = "process-platform-local"
  issuer_base_url = "http://localhost:4566"

  clients = {
    backoffice = { password_sign_in_enabled = true }
  }

  groups = {
    platform-admins = { description = "Administram usuários, grupos e papéis", precedence = 1 }
  }
}
```

- O login é pelo e-mail, sem diferença entre maiúsculas e minúsculas, e o e-mail é confirmado com código.
- Senha com pelo menos 8 caracteres, com minúscula, maiúscula e número.
- Por padrão, só um administrador cria usuários e o pool nasce protegido contra exclusão. O ambiente local liga `self_signup_enabled` e desliga `deletion_protection`.
- Cada client é confidencial (`generate_secret`): só o servidor que guarda o segredo fala com o Cognito. Ele não tem fluxo OAuth, escopo nem endereço de volta: sem pedir mais nada, só renova (`REFRESH_TOKEN_AUTH`), sem rotação do refresh token. Também liga a revogação de token e não revela se o e-mail existe.
- `password_sign_in_enabled` (padrão desligado), por client, liga o login por senha pelo servidor (`ALLOW_ADMIN_USER_PASSWORD_AUTH`), que pede credencial da AWS além do segredo do client. `password_step_validity_minutes` (padrão 10, de 3 a 15) diz por quanto tempo vale o passo de trocar a senha temporária. Os fluxos que o navegador chamaria direto continuam desligados.
- A pessoa não muda o próprio e-mail pelo provedor (`write_attributes` só com o nome): o convite a encontra pelo e-mail, e o token do login por senha permitiria a troca. Quem muda é a administração do pool. O Floci 2.7.0 guarda a restrição e não a cobra; no ambiente local quem protege é o `access`, que só usa e-mail confirmado.
- O e-mail do código de confirmação e de recuperação sai em português.
- MFA fica desligado até existir conta AWS real (gatilho do ADR 0021).
- `resource_servers` e `machine_clients` são opcionais: cada servidor de recursos declara os escopos, e cada client de máquina é confidencial e usa só as credenciais de cliente (`client_credentials`), sem URL de retorno, com os escopos no formato `<servidor>/<escopo>`. É a identidade de um serviço que consulta outro sem pessoa na ponta ([ADR 0033](../../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). Client de máquina sem escopo é recusado no `plan`.
- `domain_prefix` (padrão vazio, sem domínio) cria o domínio em que os clients de máquina pegam o token (`https://<prefixo>.auth.<região>.amazoncognito.com/oauth2/token`), com o prefixo do Cognito, sem domínio próprio nem DNS. Pessoa entra e recupera a senha pela tela do painel ([ADR 0021](../../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)). O Floci aceita o domínio, mas responde no próprio endpoint.
- Saídas: `user_pool_id`, `user_pool_arn`, `issuer`, `jwks_uri`, `client_ids`, `client_secrets` (sensível, vai para o Secrets Manager), `machine_client_ids`, `machine_client_secrets` (sensível), `group_names`, `password_min_length` e `password_required_characters` (a política de senha, para quem confere a senha antes de enviá-la), `domain` e `oauth_base_url` (nulos sem domínio; `oauth_base_url` também é nulo com `issuer_base_url`, porque o Floci não publica o domínio, e a plataforma usa então o endpoint dele no `oauth-base-url`). Sem `issuer_base_url`, o emissor é o da AWS (`https://cognito-idp.<região>.amazonaws.com/<id>`).
