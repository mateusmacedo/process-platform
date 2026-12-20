resource "aws_db_subnet_group" "this" {
  name        = var.name
  description = "Subnets do banco ${var.name}."
  subnet_ids  = var.subnet_ids

  tags = var.tags
}

resource "aws_security_group" "this" {
  name        = "${var.name}-db"
  description = "Entrada do banco ${var.name}, só a partir dos serviços que o usam."
  vpc_id      = var.vpc_id

  tags = var.tags
}

resource "aws_vpc_security_group_ingress_rule" "from_services" {
  for_each = var.allowed_security_group_ids

  security_group_id            = aws_security_group.this.id
  referenced_security_group_id = var.sg_reference_account_id == null ? each.value : "${var.sg_reference_account_id}/${each.value}"
  ip_protocol                  = "tcp"
  from_port                    = var.port
  to_port                      = var.port
  description                  = "Postgres a partir de ${each.value}."

  tags = var.tags
}

# WHY: sem caracteres especiais, a senha entra em DSN e em variável de ambiente
# sem escape; o RDS recusa /, @, " e espaço. Efêmera, ela não fica no state: só
# o banco e o segredo a recebem, pelos atributos só de escrita.
ephemeral "random_password" "master" {
  length  = 32
  special = false
}

# NOTE: a senha mora no Secrets Manager (rule security), em texto puro, para a
# tarefa ECS recebê-la inteira pelo `secrets` com `valueFrom` no ARN.
resource "aws_secretsmanager_secret" "master" {
  name                    = "${var.name}/master-password"
  description             = "Senha do usuário mestre do banco ${var.name}."
  recovery_window_in_days = var.deletion_protection ? 30 : 0

  tags = var.tags
}

resource "aws_secretsmanager_secret_version" "master" {
  secret_id                = aws_secretsmanager_secret.master.id
  secret_string_wo         = ephemeral.random_password.master.result
  secret_string_wo_version = var.password_version
}

# WHY: o banco guarda dado que sobrevive ao código (ADR 0004): nasce cifrado,
# privado, com backup e protegido pela API contra exclusão, que, ao contrário do
# `prevent_destroy`, desliga por variável no ambiente descartável.
resource "aws_db_instance" "this" {
  identifier     = var.name
  engine         = "postgres"
  engine_version = var.engine_version
  instance_class = var.instance_class
  port           = var.port

  allocated_storage = var.allocated_storage
  storage_encrypted = true

  username            = var.username
  password_wo         = ephemeral.random_password.master.result
  password_wo_version = var.password_version

  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [aws_security_group.this.id]
  publicly_accessible    = false

  auto_minor_version_upgrade = false
  backup_retention_period    = var.backup_retention_days
  copy_tags_to_snapshot      = true
  deletion_protection        = var.deletion_protection
  skip_final_snapshot        = !var.deletion_protection
  final_snapshot_identifier  = var.deletion_protection ? "${var.name}-final" : null
  delete_automated_backups   = !var.deletion_protection
  apply_immediately          = true

  tags = var.tags
}
