mock_provider "aws" {}

variables {
  name = "process-platform-test-access"
}

run "protected_by_default" {
  command = plan

  assert {
    condition     = aws_dynamodb_table.this.deletion_protection_enabled
    error_message = "A tabela nasce protegida contra exclusão."
  }

  assert {
    condition     = aws_dynamodb_table.this.point_in_time_recovery[0].enabled
    error_message = "A recuperação a um ponto no tempo fica ligada."
  }

  assert {
    condition     = aws_dynamodb_table.this.server_side_encryption[0].enabled
    error_message = "A tabela é cifrada em repouso."
  }

  assert {
    condition     = aws_dynamodb_table.this.billing_mode == "PAY_PER_REQUEST"
    error_message = "A cobrança é sob demanda."
  }

  assert {
    condition     = aws_dynamodb_table.this.hash_key == "pk" && aws_dynamodb_table.this.range_key == "sk"
    error_message = "A chave padrão é pk e sk."
  }
}

run "without_indexes_by_default" {
  command = plan

  assert {
    condition     = length(aws_dynamodb_table.this.global_secondary_index) == 0
    error_message = "Sem índice declarado, a tabela não ganha índice."
  }
}

run "global_secondary_index" {
  command = apply

  variables {
    global_secondary_indexes = [
      { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
      { name = "by_sk", hash_key = "sk", range_key = "pk" },
    ]
  }

  assert {
    condition     = length(aws_dynamodb_table.this.global_secondary_index) == 2
    error_message = "Cada índice declarado vira um índice da tabela."
  }

  assert {
    condition     = alltrue([for index in aws_dynamodb_table.this.global_secondary_index : index.projection_type == "ALL"])
    error_message = "O índice projeta todos os atributos."
  }

  assert {
    condition     = toset([for attribute in aws_dynamodb_table.this.attribute : attribute.name]) == toset(["pk", "sk", "gsi1pk", "gsi1sk"])
    error_message = "Cada chave é declarada uma vez, mesmo quando o índice reusa a chave da tabela."
  }
}

run "included_projection" {
  command = apply

  variables {
    global_secondary_indexes = [
      { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk" },
      {
        name               = "gsi5"
        hash_key           = "gsi5pk"
        range_key          = "gsi5sk"
        projection_type    = "INCLUDE"
        non_key_attributes = ["type", "occurredAt"]
      },
    ]
  }

  assert {
    condition     = one([for index in aws_dynamodb_table.this.global_secondary_index : index.projection_type if index.name == "gsi5"]) == "INCLUDE"
    error_message = "O índice declarado com INCLUDE projeta só o que lista."
  }

  assert {
    condition     = toset(one([for index in aws_dynamodb_table.this.global_secondary_index : index.non_key_attributes if index.name == "gsi5"])) == toset(["type", "occurredAt"])
    error_message = "O índice INCLUDE projeta os atributos listados."
  }

  assert {
    condition     = one([for index in aws_dynamodb_table.this.global_secondary_index : index.projection_type if index.name == "gsi1"]) == "ALL"
    error_message = "O índice sem projeção declarada continua projetando todos os atributos."
  }
}

run "invalid_projection" {
  command = plan

  variables {
    global_secondary_indexes = [
      { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk", projection_type = "SOME" },
    ]
  }

  expect_failures = [var.global_secondary_indexes]
}

run "included_projection_without_attributes" {
  command = plan

  variables {
    global_secondary_indexes = [
      { name = "gsi1", hash_key = "gsi1pk", range_key = "gsi1sk", projection_type = "INCLUDE" },
    ]
  }

  expect_failures = [var.global_secondary_indexes]
}

run "disposable_environment" {
  command = plan

  variables {
    deletion_protection    = false
    point_in_time_recovery = false
  }

  assert {
    condition     = !aws_dynamodb_table.this.deletion_protection_enabled
    error_message = "O ambiente descartável pode apagar a tabela."
  }
}

run "stream_and_ttl_off_by_default" {
  command = plan

  assert {
    condition     = !aws_dynamodb_table.this.stream_enabled
    error_message = "Sem stream_view_type, a tabela não tem stream."
  }
}

run "stream_and_ttl" {
  command = plan

  variables {
    stream_view_type = "NEW_AND_OLD_IMAGES"
    ttl_attribute    = "expiresAt"
  }

  assert {
    condition     = aws_dynamodb_table.this.stream_enabled && aws_dynamodb_table.this.stream_view_type == "NEW_AND_OLD_IMAGES"
    error_message = "O stream liga com o tipo de registro pedido."
  }

  assert {
    condition     = aws_dynamodb_table.this.ttl[0].enabled && aws_dynamodb_table.this.ttl[0].attribute_name == "expiresAt"
    error_message = "O TTL liga no atributo pedido."
  }
}

run "invalid_stream_view_type" {
  command = plan

  variables {
    stream_view_type = "ALL"
  }

  expect_failures = [var.stream_view_type]
}
