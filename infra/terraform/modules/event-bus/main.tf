locals {
  targets = merge([
    for detail_type, rule in var.rules : {
      for target_id, queue_arn in rule.targets : "${detail_type}/${target_id}" => {
        detail_type = detail_type
        target_id   = target_id
        queue_arn   = queue_arn
      }
    }
  ]...)
}

resource "aws_cloudwatch_event_bus" "this" {
  name = var.name
  tags = merge(var.tags, { Name = var.name })
}

# WHY: uma regra por tipo de mensagem, com o tipo como nome e o `detail-type`
# como único critério; o roteamento fica no barramento, e o produtor não conhece
# o consumidor (ADR 0040).
resource "aws_cloudwatch_event_rule" "this" {
  for_each = var.rules

  name           = each.key
  event_bus_name = aws_cloudwatch_event_bus.this.name
  event_pattern  = jsonencode({ "detail-type" = [each.key] })

  tags = var.tags
}

# NOTE: o alvo entrega o evento inteiro do EventBridge no corpo da mensagem da
# fila, sem transformação de entrada; o consumidor lê o `detail`. A fila tem de
# aceitar a regra na própria policy (`allowed_event_rule_arns` do `sqs-queue`).
resource "aws_cloudwatch_event_target" "this" {
  for_each = local.targets

  rule           = aws_cloudwatch_event_rule.this[each.value.detail_type].name
  event_bus_name = aws_cloudwatch_event_bus.this.name
  target_id      = each.value.target_id
  arn            = each.value.queue_arn
}
