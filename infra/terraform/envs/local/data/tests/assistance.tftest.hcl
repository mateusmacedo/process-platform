# WHY: o env é o que decide o que o índice das sugestões copia, o que cada fila
# espera e o que o contrato publica; os testes dos módulos não alcançam isso. O
# provedor é simulado: nada fala com o Floci.
mock_provider "aws" {
  mock_data "aws_ssm_parameter" {
    defaults = {
      insecure_value = "subnet-test-a,subnet-test-b"
    }
  }

  mock_data "aws_caller_identity" {
    defaults = {
      account_id = "000000000000"
    }
  }

  mock_data "aws_partition" {
    defaults = {
      partition = "aws"
    }
  }

  mock_resource "aws_sqs_queue" {
    defaults = {
      arn = "arn:aws:sqs:us-east-1:000000000000:queue"
    }
  }

  mock_resource "aws_cloudwatch_event_rule" {
    defaults = {
      arn = "arn:aws:events:us-east-1:000000000000:rule/bus/rule"
    }
  }
}

run "suggestion_index_copies_only_what_the_change_feed_reads" {
  command = plan

  assert {
    condition     = local.assistance_changes_index.name == "gsi1" && local.assistance_changes_index.hash_key == "gsi1pk" && local.assistance_changes_index.range_key == "gsi1sk"
    error_message = "O índice de mudanças é o gsi1."
  }

  assert {
    condition     = local.assistance_changes_index.projection_type == "INCLUDE"
    error_message = "O índice nunca projeta o item inteiro."
  }

  assert {
    condition     = toset(local.assistance_changes_index.non_key_attributes) == toset(["personId", "intent", "revision"])
    error_message = "O índice leva só a pessoa, a intenção e a revisão; o identificador já vem na chave."
  }

  assert {
    condition     = length(setintersection(local.assistance_changes_index.non_key_attributes, ["text", "answers", "design", "proposal", "question", "answer"])) == 0
    error_message = "O pedido, as partes e o texto da pessoa ficam fora do índice."
  }
}

run "suggestion_queue_waits_six_times_the_consumer_timeout" {
  command = plan

  assert {
    condition     = local.assistance_suggestions_visibility_timeout_seconds == 6 * 150
    error_message = "A visibilidade da fila de sugestões é 6 vezes o timeout de 150 s do consumidor."
  }

  assert {
    condition     = local.assistance_suggestions_retention_seconds == 86400
    error_message = "A fila de sugestões retém por 1 dia."
  }
}

run "assistance_receives_only_the_workspace_deletion" {
  command = plan

  assert {
    condition     = [for detail_type, services in local.message_destinations : detail_type if contains(services, "assistance")] == ["workspace.deleted.v1"]
    error_message = "A fila de entrada do assistance recebe só a exclusão do espaço."
  }

  assert {
    condition     = contains(local.inbox_services, "assistance") && length(local.inbox_rule_arns["assistance"]) == 1
    error_message = "A policy da fila de entrada libera só a regra da exclusão do espaço."
  }
}

run "contract_publishes_what_the_assistance_reads" {
  command = plan

  assert {
    condition = alltrue([
      for key in [
        "assistance/table/name",
        "assistance/table/arn",
        "assistance/suggestions-queue/url",
        "assistance/suggestions-queue/arn",
        "assistance/suggestions-dlq/url",
        "assistance/suggestions-dlq/arn",
        "assistance/inbox-queue/url",
        "assistance/inbox-queue/arn",
        "assistance/inbox-dlq/url",
        "assistance/inbox-dlq/arn",
        "assistance/openai-key/secret-arn",
        "assistance/anthropic-key/secret-arn",
      ] : contains(keys(module.contract.names), key)
    ])
    error_message = "Falta no contrato SSM um parâmetro que o assistance lê."
  }
}
