mock_provider "aws" {}

variables {
  name                       = "process-platform-local-temporal"
  vpc_id                     = "vpc-123"
  subnet_ids                 = ["subnet-1", "subnet-2"]
  allowed_security_group_ids = ["sg-services"]
  username                   = "temporal"
}

run "private_encrypted_and_protected_by_default" {
  command = plan

  assert {
    condition     = aws_db_instance.this.storage_encrypted && !aws_db_instance.this.publicly_accessible
    error_message = "O banco nasce cifrado e privado."
  }

  assert {
    condition     = aws_db_instance.this.deletion_protection && !aws_db_instance.this.skip_final_snapshot && aws_db_instance.this.final_snapshot_identifier == "process-platform-local-temporal-final"
    error_message = "Por padrão, a instância é protegida contra exclusão e pede o snapshot final."
  }

  assert {
    condition     = aws_secretsmanager_secret.master.recovery_window_in_days == 30
    error_message = "Por padrão, o segredo apagado fica recuperável por 30 dias."
  }

  assert {
    condition     = aws_db_instance.this.engine == "postgres" && aws_db_instance.this.engine_version == "16.4" && !aws_db_instance.this.auto_minor_version_upgrade
    error_message = "O Postgres tem a versão fixada, sem atualização automática."
  }

  assert {
    condition     = aws_db_instance.this.backup_retention_period == 7
    error_message = "O backup automático guarda 7 dias por padrão."
  }
}

run "password_only_through_write_only_attributes" {
  command = plan

  assert {
    condition     = aws_db_instance.this.password == null && aws_db_instance.this.password_wo_version == 1
    error_message = "A senha chega ao banco só pelo atributo só de escrita, na versão 1."
  }

  assert {
    condition     = aws_secretsmanager_secret_version.master.secret_string == null && aws_secretsmanager_secret_version.master.secret_string_wo_version == 1
    error_message = "A senha chega ao segredo só pelo atributo só de escrita, na mesma versão."
  }
}

run "only_allowed_groups_reach_the_port" {
  command = plan

  variables {
    allowed_security_group_ids = ["sg-a", "sg-b"]
    port                       = 6543
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.from_services) == 2
    error_message = "Uma regra de entrada por security group liberado."
  }

  assert {
    condition     = alltrue([for rule in aws_vpc_security_group_ingress_rule.from_services : rule.from_port == 6543 && rule.to_port == 6543 && rule.ip_protocol == "tcp"])
    error_message = "A entrada libera só a porta do banco, em TCP."
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.from_services["sg-a"].referenced_security_group_id == "sg-a"
    error_message = "A origem da regra é o security group liberado."
  }
}

run "floci_reads_the_group_reference_with_the_account" {
  command = plan

  variables {
    sg_reference_account_id = "000000000000"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.from_services["sg-services"].referenced_security_group_id == "000000000000/sg-services"
    error_message = "Com a conta informada, a referência vai no formato que o Floci lê."
  }
}

run "disposable_environment_drops_the_protection" {
  command = plan

  variables {
    deletion_protection   = false
    backup_retention_days = 0
  }

  assert {
    condition     = !aws_db_instance.this.deletion_protection && aws_db_instance.this.skip_final_snapshot && aws_db_instance.this.final_snapshot_identifier == null
    error_message = "Sem a proteção, o destroy apaga a instância sem snapshot final."
  }

  assert {
    condition     = aws_secretsmanager_secret.master.recovery_window_in_days == 0 && aws_db_instance.this.delete_automated_backups
    error_message = "Sem a proteção, o segredo e os backups automáticos saem junto."
  }
}

run "needs_two_subnets" {
  command = plan

  variables {
    subnet_ids = ["subnet-1"]
  }

  expect_failures = [var.subnet_ids]
}
