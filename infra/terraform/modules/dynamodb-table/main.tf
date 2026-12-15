locals {
  index_only_keys = setsubtract(
    toset(flatten([for index in var.global_secondary_indexes : [index.hash_key, index.range_key]])),
    [var.hash_key, var.range_key],
  )
}

# WHY: sob demanda, porque o volume ainda não foi medido; a tabela guarda dado
# que sobrevive ao código, então nasce protegida contra exclusão, cifrada e com
# recuperação a um ponto no tempo (ADR 0004).
# NOTE: a proteção é a da própria API (`deletion_protection_enabled`), e não o
# `prevent_destroy` do Terraform, porque só ela pode ser desligada por variável
# no ambiente descartável.
resource "aws_dynamodb_table" "this" {
  name         = var.name
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = var.hash_key
  range_key    = var.range_key

  deletion_protection_enabled = var.deletion_protection

  stream_enabled   = var.stream_view_type != null
  stream_view_type = var.stream_view_type

  attribute {
    name = var.hash_key
    type = "S"
  }

  attribute {
    name = var.range_key
    type = "S"
  }

  dynamic "attribute" {
    for_each = local.index_only_keys
    content {
      name = attribute.value
      type = "S"
    }
  }

  dynamic "global_secondary_index" {
    for_each = var.global_secondary_indexes
    content {
      name               = global_secondary_index.value.name
      projection_type    = global_secondary_index.value.projection_type
      non_key_attributes = global_secondary_index.value.non_key_attributes

      key_schema {
        attribute_name = global_secondary_index.value.hash_key
        key_type       = "HASH"
      }

      key_schema {
        attribute_name = global_secondary_index.value.range_key
        key_type       = "RANGE"
      }
    }
  }

  dynamic "ttl" {
    for_each = var.ttl_attribute == null ? [] : [var.ttl_attribute]
    content {
      attribute_name = ttl.value
      enabled        = true
    }
  }

  server_side_encryption {
    enabled = true
  }

  point_in_time_recovery {
    enabled = var.point_in_time_recovery
  }

  tags = merge(var.tags, { Name = var.name })
}
