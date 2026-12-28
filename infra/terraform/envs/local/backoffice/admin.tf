# WHY: a primeira pessoa que administra a plataforma nasce no apply deste env,
# que o `pnpm nx dev backoffice` roda a cada subida: quem abre o painel local
# entra sem criar conta à mão. O Terraform cria a conta quando ela não existe e
# refaz a que alguém apagou, desativou ou tirou do grupo. Ela entra pelo mesmo
# login de todas (rule login-required) e só existe no Floci.
#
# NOTE: o pool identifica a pessoa pelo e-mail, então o nome da conta é a parte
# antes do @.
resource "aws_cognito_user" "admin" {
  user_pool_id   = local.contract["platform/cognito-user-pool/id"]
  username       = var.admin_email
  password       = var.admin_password
  message_action = "SUPPRESS"

  attributes = {
    email          = var.admin_email
    email_verified = "true"
    name           = "Admin"
  }
}

resource "aws_cognito_user_in_group" "admin" {
  user_pool_id = local.contract["platform/cognito-user-pool/id"]
  group_name   = "platform-admins"
  username     = aws_cognito_user.admin.username
}
