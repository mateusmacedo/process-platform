# Módulo `cognito`

User pool do Cognito da plataforma (L1), com app clients confidenciais e grupos. O Cognito autentica e guarda só os grupos básicos; papéis por workspace ficam fora dele ([ADR 0021](../../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)).

```hcl
module "identity" {
  source = "../../../modules/cognito"

  name            = "process-platform-local"
  issuer_base_url = "http://localhost:4566"

  clients = {
    backoffice = {
      callback_urls = ["http://localhost:3000/auth/callback"]
      logout_urls   = ["http://localhost:3000/entrar"]
    }
  }

  groups = {
    platform-admins = { description = "Administram usuários, grupos e papéis", precedence = 1 }
  }
}
```

- O login é pelo e-mail, sem diferença entre maiúsculas e minúsculas, e o e-mail é confirmado com código.
- Senha com pelo menos 8 caracteres, com minúscula, maiúscula e número.
- Por padrão, só um administrador cria usuários e o pool nasce protegido contra exclusão. O ambiente local liga `self_signup_enabled` e desliga `deletion_protection`.
- Cada client é confidencial (`generate_secret`): só o servidor que guarda o segredo fala com o Cognito. O login é o código OAuth (`code`) com PKCE, pela página do provedor, mais o `REFRESH_TOKEN_AUTH` para renovar. Também liga a revogação de token e não revela se o e-mail existe.
- `password_sign_in_enabled` (padrão desligado), por client, liga o login por senha pelo servidor (`ALLOW_ADMIN_USER_PASSWORD_AUTH`), que pede credencial da AWS além do segredo do client. `password_step_validity_minutes` (padrão 10, de 3 a 15) diz por quanto tempo vale o passo de trocar a senha temporária. Os fluxos que o navegador chamaria direto continuam desligados.
- A pessoa não muda o próprio e-mail pelo provedor (`write_attributes` só com o nome): o convite a encontra pelo e-mail, e o token do login por senha permitiria a troca. Quem muda é a administração do pool. O Floci 2.7.0 guarda a restrição e não a cobra; no ambiente local quem protege é o `access`, que só usa e-mail confirmado.
- O e-mail do código de confirmação e de recuperação sai em português.
- MFA fica desligado até existir conta AWS real (gatilho do ADR 0021).
- `resource_servers` e `machine_clients` são opcionais: cada servidor de recursos declara os escopos, e cada client de máquina é confidencial e usa só as credenciais de cliente (`client_credentials`), sem URL de retorno, com os escopos no formato `<servidor>/<escopo>`. É a identidade de um serviço que consulta outro sem pessoa na ponta ([ADR 0033](../../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). Client de máquina sem escopo é recusado no `plan`.
- `domain_prefix` (padrão vazio, sem domínio) cria o domínio da página de login com o prefixo do Cognito (`https://<prefixo>.auth.<região>.amazoncognito.com`), sem domínio próprio nem DNS. Com domínio, `hosted_ui_theme_enabled` (padrão ligado) aplica o tema `theme/hosted-ui.css`, com a cor primária do painel (`#5856d6`), a todos os app clients. Não há logotipo: o repositório não tem um ativo de marca. Entrar e recuperar a senha são telas do painel; a página do provedor é a alternativa ligada por configuração ([ADR 0021](../../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)).
- **Contorno do Floci 2.6.0**: o Floci aceita o domínio (e não muda a descoberta do `/.well-known/openid-configuration`, que segue com os endereços do próprio endpoint), mas recusa o tema (`SetUICustomization` e `GetUICustomization` respondem `UnsupportedOperation`). O ambiente local liga o domínio e desliga o tema com `hosted_ui_theme_enabled = false` (`WORKAROUND(floci-2.6.0)` em `envs/local/platform/identity.tf`); numa conta AWS real o tema liga. A página de login do Floci só tem o formulário de entrar, sem criar conta, recuperar senha nem trocar a temporária.
- Saídas: `user_pool_id`, `user_pool_arn`, `issuer`, `jwks_uri`, `client_ids`, `client_secrets` (sensível, vai para o Secrets Manager), `machine_client_ids`, `machine_client_secrets` (sensível), `group_names`, `password_min_length` e `password_required_characters` (a política de senha, para quem confere a senha antes de enviá-la), `domain` e `hosted_ui_base_url` (nulos sem domínio; `hosted_ui_base_url` também é nulo com `issuer_base_url`, porque o Floci não publica o domínio, e a plataforma usa então o endpoint dele no `oauth-base-url`). Sem `issuer_base_url`, o emissor é o da AWS (`https://cognito-idp.<região>.amazonaws.com/<id>`).
