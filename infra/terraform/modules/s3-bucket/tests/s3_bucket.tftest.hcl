mock_provider "aws" {
  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}"
    }
  }
}

variables {
  name = "process-platform-test-files"
}

run "protected_by_default" {
  command = plan

  assert {
    condition     = !aws_s3_bucket.this.force_destroy && !aws_s3_bucket.logs.force_destroy
    error_message = "Por padrão os buckets não são apagados com objetos dentro."
  }

  assert {
    condition = alltrue([
      for block in values(aws_s3_bucket_public_access_block.this) :
      block.block_public_acls && block.block_public_policy && block.ignore_public_acls && block.restrict_public_buckets
    ])
    error_message = "Os dois buckets bloqueiam todo acesso público."
  }

  assert {
    condition = alltrue([
      for controls in values(aws_s3_bucket_ownership_controls.this) :
      one(controls.rule).object_ownership == "BucketOwnerEnforced"
    ])
    error_message = "Os dois buckets desligam as ACLs: o dono é sempre o da conta."
  }

  assert {
    condition = alltrue([
      for config in values(aws_s3_bucket_server_side_encryption_configuration.this) :
      one(one(config.rule).apply_server_side_encryption_by_default).sse_algorithm == "AES256"
    ])
    error_message = "Os dois buckets são cifrados em repouso."
  }

  assert {
    condition = alltrue([
      for versioning in values(aws_s3_bucket_versioning.this) :
      versioning.versioning_configuration[0].status == "Enabled"
    ])
    error_message = "Os dois buckets são versionados."
  }
}

run "access_logged_in_own_bucket" {
  command = plan

  assert {
    condition     = aws_s3_bucket.this.bucket == "process-platform-test-files" && aws_s3_bucket.logs.bucket == "process-platform-test-files-logs"
    error_message = "O registro de acesso vai para um bucket com o sufixo -logs."
  }

  assert {
    condition     = aws_s3_bucket_logging.this.target_prefix == "process-platform-test-files/"
    error_message = "O registro de acesso leva o nome do bucket como prefixo."
  }
}

run "keeps_current_objects_and_expires_old_versions" {
  command = plan

  assert {
    condition     = one(aws_s3_bucket_lifecycle_configuration.this.rule).noncurrent_version_expiration[0].noncurrent_days == 30
    error_message = "A versão antiga de um objeto fica 30 dias por padrão."
  }

  assert {
    condition     = length(one(aws_s3_bucket_lifecycle_configuration.this.rule).expiration) == 0
    error_message = "O objeto atual não expira."
  }

  assert {
    condition     = one(aws_s3_bucket_lifecycle_configuration.logs.rule).expiration[0].days == 90
    error_message = "O registro de acesso expira em 90 dias por padrão."
  }
}

run "expires_only_the_tagged_objects" {
  command = plan

  variables {
    expiring_tag = { key = "status", value = "pending", days = 8 }
  }

  assert {
    condition = one([
      for rule in aws_s3_bucket_lifecycle_configuration.this.rule :
      rule.expiration[0].days if rule.id == "expire-tagged-objects"
    ]) == 8
    error_message = "O objeto etiquetado expira no prazo da etiqueta."
  }

  assert {
    condition = one([
      for rule in aws_s3_bucket_lifecycle_configuration.this.rule :
      "${rule.filter[0].tag[0].key}=${rule.filter[0].tag[0].value}" if rule.id == "expire-tagged-objects"
    ]) == "status=pending"
    error_message = "A regra vale só para a etiqueta declarada."
  }

  assert {
    condition = one([
      for rule in aws_s3_bucket_lifecycle_configuration.this.rule :
      rule.noncurrent_version_expiration[0].noncurrent_days if rule.id == "expire-tagged-objects"
    ]) == 1
    error_message = "A versão que o marcador de exclusão esconde sai um dia depois."
  }

  assert {
    condition = one([
      for rule in aws_s3_bucket_lifecycle_configuration.this.rule :
      length(rule.expiration) if rule.id == "expire-noncurrent-versions"
    ]) == 0
    error_message = "O objeto sem a etiqueta continua sem expirar."
  }
}

run "disposable_environment" {
  command = plan

  variables {
    force_destroy = true
  }

  assert {
    condition     = aws_s3_bucket.this.force_destroy && aws_s3_bucket.logs.force_destroy
    error_message = "No ambiente descartável os buckets saem com os objetos."
  }
}

run "rejects_invalid_name" {
  command = plan

  variables {
    name = "ProcessPlatform_Files"
  }

  expect_failures = [var.name]
}

run "rejects_name_too_long_for_the_logs_bucket" {
  command = plan

  variables {
    name = "process-platform-local-board-attachments-with-a-name-far-too-long"
  }

  expect_failures = [var.name]
}

run "rejects_expiring_tag_without_days" {
  command = plan

  variables {
    expiring_tag = { key = "status", value = "pending", days = 0 }
  }

  expect_failures = [var.expiring_tag]
}

run "rejects_expiring_tag_without_value" {
  command = plan

  variables {
    expiring_tag = { key = "status", value = "", days = 8 }
  }

  expect_failures = [var.expiring_tag]
}

run "rejects_zero_retention" {
  command = plan

  variables {
    noncurrent_version_retention_days = 0
  }

  expect_failures = [var.noncurrent_version_retention_days]
}

run "keeps_cloudfront_out_by_default" {
  command = plan

  assert {
    condition     = length(data.aws_iam_policy_document.this.statement) == 1
    error_message = "Sem a conta informada, a política só nega o acesso sem TLS."
  }
}

run "lets_only_the_account_distributions_read" {
  command = apply

  variables {
    cloudfront_account_id = "111122223333"
  }

  assert {
    condition = alltrue([
      length(data.aws_iam_policy_document.this.statement) == 2,
      toset(data.aws_iam_policy_document.this.statement[1].actions) == toset(["s3:GetObject"]),
      toset(one(data.aws_iam_policy_document.this.statement[1].principals).identifiers) == toset(["cloudfront.amazonaws.com"]),
      toset(one(data.aws_iam_policy_document.this.statement[1].condition).values) == toset(["arn:aws:cloudfront::111122223333:distribution/*"]),
    ])
    error_message = "Só as distribuições da conta leem, e só o objeto."
  }
}

run "rejects_malformed_cloudfront_account" {
  command = plan

  variables {
    cloudfront_account_id = "minha-conta"
  }

  expect_failures = [var.cloudfront_account_id]
}
