# WHY: long polling a 20 s (o máximo do SQS) evita receives vazios e a cobrança
# por eles; o consumidor em container espera a mensagem em vez de girar.
locals {
  long_polling_seconds = 20
  dlq_name             = "${var.name}-dlq"
}

# WHY: a DLQ guarda a mensagem que estourou as tentativas por mais tempo que a
# fila de origem, para dar tempo de investigar e reprocessar (ADR 0040). A
# retenção da DLQ conta desde o envio original, e não desde a chegada nela.
resource "aws_sqs_queue" "dlq" {
  name                      = local.dlq_name
  message_retention_seconds = var.dlq_message_retention_seconds
  receive_wait_time_seconds = local.long_polling_seconds
  sqs_managed_sse_enabled   = true

  tags = merge(var.tags, { Name = local.dlq_name })
}

# NOTE: a cifragem é a gerenciada pelo SQS (SSE-SQS), sem chave KMS própria.
resource "aws_sqs_queue" "this" {
  name                       = var.name
  visibility_timeout_seconds = var.visibility_timeout_seconds
  message_retention_seconds  = var.message_retention_seconds
  receive_wait_time_seconds  = local.long_polling_seconds
  sqs_managed_sse_enabled    = true

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.dlq.arn
    maxReceiveCount     = var.max_receive_count
  })

  tags = merge(var.tags, { Name = var.name })
}

# WHY: o EventBridge entrega na fila por policy de recurso, e só as regras
# dadas podem enviar (`aws:SourceArn`); o barramento e a fila ficam em L2, então
# a policy não cruza camadas (ADR 0009 e ADR 0040).
resource "aws_sqs_queue_policy" "event_rules" {
  count = length(var.allowed_event_rule_arns) > 0 ? 1 : 0

  queue_url = aws_sqs_queue.this.url

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid       = "AllowEventBridgeRules"
        Effect    = "Allow"
        Principal = { Service = "events.amazonaws.com" }
        Action    = "sqs:SendMessage"
        Resource  = aws_sqs_queue.this.arn
        Condition = {
          ArnEquals = { "aws:SourceArn" = var.allowed_event_rule_arns }
        }
      },
    ]
  })
}
