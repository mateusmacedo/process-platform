mock_provider "aws" {}

variables {
  name = "process-platform-test-domain"

  rules = {
    "run.start-requested.v1" = {
      targets = { "run-inbox" = "arn:aws:sqs:us-east-1:000000000000:process-platform-test-run-inbox" }
    }
    "task.decided.v1" = {
      targets = {
        "run-inbox"   = "arn:aws:sqs:us-east-1:000000000000:process-platform-test-run-inbox"
        "board-inbox" = "arn:aws:sqs:us-east-1:000000000000:process-platform-test-board-inbox"
      }
    }
  }
}

run "bus" {
  command = plan

  assert {
    condition     = aws_cloudwatch_event_bus.this.name == "process-platform-test-domain"
    error_message = "O barramento leva o nome dado."
  }
}

run "one_rule_per_type" {
  command = plan

  assert {
    condition     = toset(keys(aws_cloudwatch_event_rule.this)) == toset(["run.start-requested.v1", "task.decided.v1"])
    error_message = "Cada tipo vira uma regra, e só uma."
  }

  assert {
    condition     = alltrue([for detail_type, rule in aws_cloudwatch_event_rule.this : rule.name == detail_type && rule.event_bus_name == "process-platform-test-domain"])
    error_message = "A regra leva o tipo como nome e vive no barramento."
  }
}

run "pattern_matches_only_the_detail_type" {
  command = plan

  assert {
    condition     = alltrue([for detail_type, rule in aws_cloudwatch_event_rule.this : jsondecode(rule.event_pattern) == { "detail-type" = [detail_type] }])
    error_message = "O padrão da regra é só o detail-type do tipo."
  }
}

run "targets_per_rule" {
  command = plan

  assert {
    condition     = length(aws_cloudwatch_event_target.this) == 3
    error_message = "Cada alvo de cada regra vira um alvo do EventBridge."
  }

  assert {
    condition     = aws_cloudwatch_event_target.this["run.start-requested.v1/run-inbox"].arn == "arn:aws:sqs:us-east-1:000000000000:process-platform-test-run-inbox"
    error_message = "O alvo aponta para a fila dada."
  }

  assert {
    condition     = toset([for key, target in aws_cloudwatch_event_target.this : target.arn if target.rule == "task.decided.v1"]) == toset(["arn:aws:sqs:us-east-1:000000000000:process-platform-test-run-inbox", "arn:aws:sqs:us-east-1:000000000000:process-platform-test-board-inbox"])
    error_message = "Uma regra com dois alvos entrega nas duas filas."
  }

  assert {
    condition     = alltrue([for key, target in aws_cloudwatch_event_target.this : target.event_bus_name == "process-platform-test-domain"])
    error_message = "Todo alvo é do barramento."
  }
}

run "outputs" {
  command = apply

  assert {
    condition     = toset(keys(output.rule_arns)) == toset(["run.start-requested.v1", "task.decided.v1"])
    error_message = "A saída traz o ARN de cada regra, pelo tipo."
  }

  assert {
    condition     = output.arn == aws_cloudwatch_event_bus.this.arn && output.name == "process-platform-test-domain"
    error_message = "A saída traz o nome e o ARN do barramento."
  }
}

run "without_rules" {
  command = plan

  variables {
    rules = {}
  }

  assert {
    condition     = length(aws_cloudwatch_event_rule.this) == 0 && length(aws_cloudwatch_event_target.this) == 0
    error_message = "Sem regra declarada, o barramento fica sem regra e sem alvo."
  }
}

run "invalid_bus_name" {
  command = plan

  variables {
    name = "default"
  }

  expect_failures = [var.name]
}

run "rule_without_target" {
  command = plan

  variables {
    rules = { "run.closed.v1" = { targets = {} } }
  }

  expect_failures = [var.rules]
}

run "invalid_rule_name" {
  command = plan

  variables {
    rules = {
      "run closed" = {
        targets = { "task-inbox" = "arn:aws:sqs:us-east-1:000000000000:process-platform-test-task-inbox" }
      }
    }
  }

  expect_failures = [var.rules]
}
