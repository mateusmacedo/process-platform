# Runbook: DLQs da operação assistida

- **Responsável**: mantenedor do repositório
- **Última revisão**: 2026-12-30
- **Ambiente**: `local` (Floci); os mesmos passos valem na AWS, sem o endpoint
- **Duração estimada**: 10 minutos

## Quando usar

O alerta de fila de falhas `assistance-suggestions` ou `assistance-inbox` disparou no Grafana. São duas filas, com causas e efeitos diferentes:

| DLQ                                                 | O que parou nela                                                         |
| --------------------------------------------------- | ------------------------------------------------------------------------ |
| `process-platform-local-assistance-suggestions-dlq` | Pedido de sugestão que o consumidor não conseguiu encerrar em 5 entregas |
| `process-platform-local-assistance-inbox-dlq`       | Aviso de espaço excluído (`workspace.deleted.v1`) que não foi tratado    |

## Impacto

- **Sugestões**: a pessoa vê o pedido sem resposta até ele ser encerrado ou vencer. Reprocessar não repete o gasto de um pedido já encerrado. Passado o prazo da resposta, o reprocessamento encerra o pedido como `timed_out`, sem chamar o fornecedor.
- **Espaço excluído**: as sugestões pendentes do espaço não são encerradas e os dados dele não seguem o fechamento. Reprocessar o aviso é seguro: o fechamento se reconhece na repetição.
- A DLQ guarda a mensagem por 14 dias. Depois disso ela se perde.

## Pré-requisitos

- [ ] Floci no ar e o `access` e o `assistance-consumer` implantados.
- [ ] AWS CLI v2 com o `start-message-move-task`.
- [ ] No ambiente local:

  ```bash
  export AWS_ENDPOINT_URL=http://localhost:4566 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION=us-east-1
  ```

## Passos

1. Escolha a fila (`suggestions` ou `inbox`) e confira quantas mensagens há na DLQ.

   ```bash
   QUEUE=suggestions
   DLQ_URL=$(aws sqs get-queue-url --queue-name "process-platform-local-assistance-$QUEUE-dlq" --query QueueUrl --output text)
   QUEUE_URL=$(aws sqs get-queue-url --queue-name "process-platform-local-assistance-$QUEUE" --query QueueUrl --output text)
   DLQ_ARN=$(aws sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names QueueArn --query Attributes.QueueArn --output text)
   QUEUE_ARN=$(aws sqs get-queue-attributes --queue-url "$QUEUE_URL" --attribute-names QueueArn --query Attributes.QueueArn --output text)
   aws sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names ApproximateNumberOfMessages
   ```

   Esperado: `ApproximateNumberOfMessages` maior que zero.

2. Ache a causa antes de mover. No painel **Logs** do Grafana, filtre o serviço `assistance-consumer` nos níveis `WARN` e `ERROR`, no horário do alerta. A mensagem traz só o identificador, o espaço e o trace; o texto da pessoa não aparece nem na fila nem no log.

3. Corrija a causa (configuração, permissão, `access` fora do ar, tabela) e implante a correção.

4. Mova as mensagens de volta.

   ```bash
   aws sqs start-message-move-task --source-arn "$DLQ_ARN" --destination-arn "$QUEUE_ARN"
   ```

   Esperado: um `TaskHandle`.

## Verificação

```bash
aws sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names ApproximateNumberOfMessages
aws sqs get-queue-attributes --queue-url "$QUEUE_URL" --attribute-names ApproximateNumberOfMessages ApproximateNumberOfMessagesNotVisible
```

Esperado: as duas filas voltam a zero. No Logs do `assistance-consumer` aparece `Suggestion answered` (fila de sugestões) ou `Workspace closed` (fila de entrada).

## Rollback

A tarefa em curso pode ser parada com `aws sqs cancel-message-move-task --task-handle <TaskHandle>`. O que já foi movido fica na fila de destino e é processado; o encerramento de uma sugestão não tem volta, e a pessoa faz o pedido de novo.

## Problemas conhecidos

| Sintoma                                   | Causa provável                          | O que fazer                                                            |
| ----------------------------------------- | --------------------------------------- | ---------------------------------------------------------------------- |
| A mensagem volta para a DLQ               | A causa não foi corrigida               | Releia o log do passo 2 antes de mover de novo                         |
| `start-message-move-task` recusa a origem | ARN errado ou já há uma tarefa em curso | Confira o passo 1 e `aws sqs list-message-move-tasks --source-arn ...` |

## Escalonamento

Abra uma issue em `mateusmacedo/process-platform` (rule `github-tracking`), com o horário, a fila, a contagem e as linhas de log (sem dado de pessoa).

## Histórico

| Data       | Quem       | O que mudou |
| ---------- | ---------- | ----------- |
| 2026-12-30 | mantenedor | Criação.    |
