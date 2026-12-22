# Módulo `sqs-queue`

Fila SQS padrão da camada de dados (L2), com a DLQ (`<nome>-dlq`) e o redrive, long polling de 20 segundos e cifragem gerenciada pelo SQS (SSE-SQS).

```hcl
module "run_inbox" {
  source = "../../../modules/sqs-queue"

  name                       = "process-platform-local-run-inbox"
  visibility_timeout_seconds = 360
  allowed_event_rule_arns    = [module.domain_bus.rule_arns["run.start-requested.v1"]]
}
```

- A fila e a DLQ são do Terraform, e o serviço só as consome pelo SSM ([ADR 0004](../../../../docs/adr/0004-serverless-e-terraform.md), [ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)).
- `max_receive_count` (padrão 5) é quantas vezes a mensagem é entregue antes de ir para a DLQ. O consumidor precisa ser idempotente, porque a entrega é ao menos uma vez ([ADR 0032](../../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)).
- `visibility_timeout_seconds` (padrão 30): para consumidor em Lambda, use ao menos 6 vezes o timeout da função.
- `message_retention_seconds` (padrão 4 dias) e `dlq_message_retention_seconds` (padrão 14 dias): a DLQ tem de guardar por mais tempo que a fila, porque a retenção conta desde o envio original da mensagem. Valor fora disso é recusado no `plan`.
- `allowed_event_rule_arns` é opcional: com ARNs de regras do EventBridge, a fila ganha uma policy que libera `sqs:SendMessage` para `events.amazonaws.com` só quando a `aws:SourceArn` é uma dessas regras. Sem ARN, a fila não tem policy. O corpo da mensagem entregue é o evento inteiro do EventBridge (`detail-type`, `detail` e os demais campos).
- Saídas: `name`, `url`, `arn`, `dlq_url` e `dlq_arn`.
