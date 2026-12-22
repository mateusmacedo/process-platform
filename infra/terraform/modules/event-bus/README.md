# Módulo `event-bus`

Barramento EventBridge da camada de dados (L2), com uma regra por tipo de mensagem e os alvos SQS de cada regra.

```hcl
module "domain_bus" {
  source = "../../../modules/event-bus"

  name = "process-platform-local-domain"
  rules = {
    "run.start-requested.v1" = {
      targets = { "run-inbox" = module.run_inbox.arn }
    }
    "task.decided.v1" = {
      targets = {
        "run-inbox"   = module.run_inbox.arn
        "board-inbox" = module.board_inbox.arn
      }
    }
  }
}
```

- O barramento e as regras são do Terraform, e o serviço só os consome pelo SSM ([ADR 0004](../../../../docs/adr/0004-serverless-e-terraform.md), [ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)).
- `rules` tem uma regra por tipo de mensagem: a chave é o `detail-type` e também o nome da regra, e o padrão é só `{"detail-type": ["<tipo>"]}`. Dois tipos não dividem uma regra, e o mesmo tipo não tem duas.
- `targets` de cada regra mapeia o id do alvo (estável, para o `apply` não recriar o alvo quando a lista muda) para o ARN de uma fila SQS. Toda regra tem ao menos um alvo.
- O alvo entrega o evento inteiro do EventBridge no corpo da mensagem, sem transformação de entrada. A fila precisa liberar o envio das regras na própria policy: passe `rule_arns` ao `allowed_event_rule_arns` do módulo [`sqs-queue`](../sqs-queue/README.md).
- O tipo vira o nome da regra: de 1 a 64 caracteres entre letras, números, ponto, hífen e sublinhado. Nome fora disso e regra sem alvo são recusados no `plan`.
- Este módulo não cria DLQ do alvo: o EventBridge repete a entrega com falha por até 24 horas.
- Saídas: `name`, `arn` e `rule_arns` (mapa do tipo para o ARN da regra).
