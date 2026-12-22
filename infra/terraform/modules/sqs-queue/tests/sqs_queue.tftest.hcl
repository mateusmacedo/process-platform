mock_provider "aws" {}

variables {
  name = "process-platform-test-run-inbox"
}

run "dead_letter_queue_and_redrive" {
  command = apply

  assert {
    condition     = aws_sqs_queue.dlq.name == "process-platform-test-run-inbox-dlq"
    error_message = "A DLQ leva o nome da fila com o sufixo -dlq."
  }

  assert {
    condition     = jsondecode(aws_sqs_queue.this.redrive_policy).deadLetterTargetArn == aws_sqs_queue.dlq.arn
    error_message = "A fila redireciona para a própria DLQ."
  }

  assert {
    condition     = jsondecode(aws_sqs_queue.this.redrive_policy).maxReceiveCount == 5
    error_message = "A mensagem vai para a DLQ no quinto recebimento por padrão."
  }
}

run "long_polling_and_encryption" {
  command = plan

  assert {
    condition     = aws_sqs_queue.this.receive_wait_time_seconds == 20 && aws_sqs_queue.dlq.receive_wait_time_seconds == 20
    error_message = "A fila e a DLQ usam long polling de 20 segundos."
  }

  assert {
    condition     = aws_sqs_queue.this.sqs_managed_sse_enabled && aws_sqs_queue.dlq.sqs_managed_sse_enabled
    error_message = "A fila e a DLQ são cifradas pelo SQS."
  }
}

run "dlq_keeps_messages_longer" {
  command = plan

  assert {
    condition     = aws_sqs_queue.dlq.message_retention_seconds > aws_sqs_queue.this.message_retention_seconds
    error_message = "A DLQ guarda a mensagem por mais tempo que a fila."
  }
}

run "settings_by_variable" {
  command = apply

  variables {
    max_receive_count          = 3
    visibility_timeout_seconds = 360
    message_retention_seconds  = 86400
  }

  assert {
    condition     = aws_sqs_queue.this.visibility_timeout_seconds == 360
    error_message = "O tempo de visibilidade vem da variável."
  }

  assert {
    condition     = jsondecode(aws_sqs_queue.this.redrive_policy).maxReceiveCount == 3
    error_message = "O número de recebimentos vem da variável."
  }

  assert {
    condition     = aws_sqs_queue.this.message_retention_seconds == 86400
    error_message = "A retenção da fila vem da variável."
  }
}

run "no_policy_by_default" {
  command = plan

  assert {
    condition     = length(aws_sqs_queue_policy.event_rules) == 0
    error_message = "Sem regra autorizada, a fila não ganha policy."
  }
}

run "event_rules_policy" {
  command = apply

  variables {
    allowed_event_rule_arns = [
      "arn:aws:events:us-east-1:000000000000:rule/process-platform-test-domain/run.start-requested.v1",
      "arn:aws:events:us-east-1:000000000000:rule/process-platform-test-domain/task.decided.v1",
    ]
  }

  assert {
    condition     = length(aws_sqs_queue_policy.event_rules) == 1
    error_message = "Com regra autorizada, a fila ganha uma policy."
  }

  assert {
    condition     = jsondecode(aws_sqs_queue_policy.event_rules[0].policy).Statement[0].Principal.Service == "events.amazonaws.com"
    error_message = "Só o EventBridge é o principal da policy."
  }

  assert {
    condition     = jsondecode(aws_sqs_queue_policy.event_rules[0].policy).Statement[0].Action == "sqs:SendMessage"
    error_message = "A policy libera só o envio de mensagem."
  }

  assert {
    condition     = jsondecode(aws_sqs_queue_policy.event_rules[0].policy).Statement[0].Resource == aws_sqs_queue.this.arn
    error_message = "A policy vale para a própria fila."
  }

  assert {
    condition     = tolist(jsondecode(aws_sqs_queue_policy.event_rules[0].policy).Statement[0].Condition.ArnEquals["aws:SourceArn"]) == var.allowed_event_rule_arns
    error_message = "O envio só vale para as regras dadas, pela aws:SourceArn."
  }
}

run "invalid_name" {
  command = plan

  variables {
    name = "process-platform.test.run-inbox"
  }

  expect_failures = [var.name]
}

run "invalid_max_receive_count" {
  command = plan

  variables {
    max_receive_count = 0
  }

  expect_failures = [var.max_receive_count]
}

run "dlq_retention_shorter_than_queue" {
  command = plan

  variables {
    message_retention_seconds     = 604800
    dlq_message_retention_seconds = 345600
  }

  expect_failures = [var.dlq_message_retention_seconds]
}
