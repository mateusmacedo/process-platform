# Runbook: reprocessar a DLQ das filas de entrada e os lotes em `FailedBatches`

Como devolver às filas de entrada as mensagens que foram para a DLQ, preservando a identidade delas (`detail.eventId`), e o que fazer com os lotes do DynamoDB Streams que esgotaram as tentativas. A topologia está no [ADR 0040](../adr/0040-topologia-de-mensagens-da-execucao.md) e a deduplicação no [ADR 0032](../adr/0032-outbox-eventos-e-idempotencia.md).

- **Responsável**: mantenedores do repositório
- **Última revisão**: 2026-12-25
- **Ambiente**: `local` (Floci); os mesmos passos valem na AWS, sem o endpoint
- **Duração estimada**: 10 a 20 minutos

## Quando usar

- A DLQ de uma fila de entrada (`process-platform-local-board-inbox-dlq`, `process-platform-local-task-inbox-dlq`, `process-platform-local-run-inbox-dlq` ou `process-platform-local-integration-inbox-dlq`) tem mensagens (`ApproximateNumberOfMessages` maior que zero). Uma mensagem chega lá depois de 5 entregas sem sucesso (`maxReceiveCount`).
- A DLQ da fila de tentativas de entrega de webhook (`process-platform-local-integration-deliveries-dlq`) tem mensagens: o `integration-consumer` falhou antes de concluir uma tentativa (exceção ou tempo esgotado). O redrive do passo 3 vale para ela, com a ressalva da seção "Impacto". A entrega que esgotou as 8 tentativas não está nessa DLQ: ela fica com a situação "falhou" na tabela, e tem o tratamento da seção "Entrega de webhook em estado falhou".
- A fila `FailedBatches` de uma aplicação de gatilhos (`board-consumer-local-failed-batches`, `task-consumer-local-failed-batches`, `run-consumer-local-failed-batches`, `access-consumer-local-failed-batches` ou `integration-consumer-local-failed-batches`) tem mensagens: um lote do DynamoDB Streams esgotou as 5 tentativas da função `stream` ou da `publisher` (o `access-consumer` só tem a `publisher`).
- As DLQs da operação assistida (`process-platform-local-assistance-suggestions-dlq` e `process-platform-local-assistance-inbox-dlq`) têm runbook próprio: [DLQs da operação assistida](./dlq-da-operacao-assistida.md).
- No log do consumidor, a mesma mensagem falhando várias vezes: `Inbox message failed` (Lambdas `commands`) ou `Mensagem da run-inbox não concluída` (worker do `run`), com o `eventId` e o `operationId` no objeto `mdc`.

Reprocesse só depois de corrigir a causa: a mensagem que volta sem a correção falha de novo e, depois de 5 entregas, volta para a DLQ.

## Impacto

- O reprocessamento não reaplica o que já foi aplicado: o consumidor descarta o `eventId` que já tem recibo. O recibo dura 30 dias (`RECEIPT_LIFETIME` nas libs `board-persistence`, `run-persistence` e `task-persistence`), acima do pior caso de uma mensagem: 4 dias na fila de entrada, 14 na DLQ e mais 4 na fila depois do redrive. No `run-inbox`, quem deduplica é o Temporal (início pelo `workflowId` igual ao `runId`, decisão e resolução como update com o `eventId` como identificador).
- Nas filas do `integration`, a idempotência não passa pelo recibo de 30 dias. O fan-out da `integration-inbox` é idempotente pelo id derivado do par (inscrição, evento), então repetir uma mensagem não cria entrega duplicada. A tentativa da `integration-deliveries` só age se a posição dela ainda for a esperada (replace condicional sobre estado, tentativas e instante): uma tentativa já superada não envia de novo. Mesmo assim, uma tentativa reenviada pode chegar ao destino outra vez, com o mesmo `webhook-id`, e o destinatário deve deduplicar por esse id.
- As mensagens da entrada externa (`card.create-requested.v1` na `board-inbox` e `run.external-signal-requested.v1` na `run-inbox`) são seguras de reprocessar: o `board` descarta o `eventId` que já tem recibo e também a chave `integrationId:senderKey` do pedido (a repetição cria um cartão só), e o `run` usa a mesma chave como identificador do sinal. Uma mensagem recusada de propósito (quadro ou coluna inexistente, execução que não existe ou que não espera o evento) é reconhecida e não vai para a DLQ. A idempotência de quem envia pela rota pública dura 7 dias (a janela da outbox e das recepções): repetir a mesma `Idempotency-Key` depois disso é um pedido novo.
- As mensagens do início por evento (`binding.activated.v1` e `binding.removed.v1` na `run-inbox`, `card.start-requested.v1` na `board-inbox`) são seguras de reprocessar. O `run` confere a versão do vínculo e ignora a que já foi superada, sem reabrir as inscrições antigas. O `board` reconhece o `occurrenceId` repetido: a mesma ocorrência cria um cartão e uma execução só. A mensagem de ativação parada na DLQ deixa o vínculo sem iniciar nada: os eventos que ocorrerem até o reprocessamento não abrem execução.
- As mensagens de sinal difundido na `run-inbox` (`run.signal-thrown.v1`, do sinal que uma execução lança, e `run.signal-publication-requested.v1`, do que a integração publica) são seguras de reprocessar: cada execução guarda o identificador de cada entrega (o `eventId` no primeiro, `integrationId:senderKey` no segundo) e descarta a repetição, com a linha `Sinal difundido descartado` e o motivo `repeated`. A mensagem que falhou no meio da difusão volta inteira, e só quem ainda não tinha recebido reage. A ressalva é o destino: quem escuta o sinal é lido na hora da entrega, e não na do lançamento. A execução que passou a escutá-lo depois do lançamento também recebe o sinal reprocessado, e a que terminou nesse meio-tempo já não o recebe. Se o sinal antigo não deve mais chegar a ninguém, não reprocesse essa mensagem.
- As três mensagens de mensagem do processo na `run-inbox` são seguras de reprocessar. A `run.message-sent.v1` (a que uma execução envia) e a `run.message-publication-requested.v1` (a que a integração publica) voltam só às esperas que ainda não a receberam: o worker grava as escolhidas antes de entregar e, depois, as que receberam (`WS#<workspaceId>#MESSAGE#<messageId>`, 30 dias), com o `eventId` no primeiro caso e `integrationId:senderKey` no segundo. A `run.message-requested.v1` (a que uma pessoa manda pela tela) já leva a ativação. A execução que já recebeu responde o mesmo e descarta a repetição, com a linha `Mensagem descartada` e o motivo `repeated`; quando todas já a tinham recebido, a mensagem nem chega às execuções, e a linha `Mensagem do processo consumida` sai com `resultado=repeated`. A ressalva é a que falhou antes da escolha: quem espera o nome é lido no reprocessamento, e a mensagem antiga pode ir a uma execução que passou a esperá-la depois. Se ela não deve mais chegar a ninguém, não a reprocesse. A que ninguém espera é guardada pelo prazo dela, contado da primeira vez em que foi guardada; se ela já venceu e foi apagada (linha `Mensagem guardada venceu sem ninguém a esperar`), o reprocessamento a guarda de novo pelo prazo inteiro. A cópia da `run.message-sent.v1` na `integration-inbox` segue a regra do fan-out acima.
- A mensagem reprocessada é aplicada na ordem em que chega, não na ordem dos fatos. Os casos de uso conferem a ordem pelo estado e pela revisão: o pedido de marco mais velho que a resposta que o cartão já deu responde `milestone_superseded` sem mover o cartão; a pausa ou a retomada mais velha que a última aplicada não muda a tarefa; a mensagem que depende de outra que ainda não chegou (a retirada de uma tarefa que ainda não abriu) falha e volta pela fila.
- A mensagem com mais de 14 dias na DLQ já foi apagada pelo SQS e não volta; o efeito dela precisa ser refeito pela tela ou por um comando novo.

## Pré-requisitos

- [ ] AWS CLI v2 com o `start-message-move-task` (`aws sqs start-message-move-task help`).
- [ ] No ambiente local, o Floci no ar (`http://localhost:4566`) e as credenciais fictícias:

  ```bash
  export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1 AWS_ENDPOINT_URL=http://localhost:4566
  ```

- [ ] Na AWS, um perfil com `sqs:GetQueueUrl`, `sqs:GetQueueAttributes`, `sqs:ReceiveMessage`, `sqs:StartMessageMoveTask`, `sqs:ListMessageMoveTasks` e `sqs:CancelMessageMoveTask` na DLQ e `sqs:SendMessage` na fila de destino. Sem `AWS_ENDPOINT_URL`.
- [ ] A causa da falha corrigida e implantada (`pnpm nx deploy <projeto>`; no worker do `run`, a imagem nova).
- [ ] O nome da fila: `process-platform-<stage>-<serviço>-inbox` e a DLQ com o sufixo `-dlq`.

## Passos

1. Ache a DLQ e a fila de entrada, com os ARNs.

   ```bash
   DLQ_URL=$(aws sqs get-queue-url --queue-name process-platform-local-board-inbox-dlq --query QueueUrl --output text)
   INBOX_URL=$(aws sqs get-queue-url --queue-name process-platform-local-board-inbox --query QueueUrl --output text)
   DLQ_ARN=$(aws sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names QueueArn --query Attributes.QueueArn --output text)
   INBOX_ARN=$(aws sqs get-queue-attributes --queue-url "$INBOX_URL" --attribute-names QueueArn --query Attributes.QueueArn --output text)
   aws sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names ApproximateNumberOfMessages
   ```

   Esperado: os dois ARNs preenchidos e a contagem de mensagens da DLQ.

2. Veja as mensagens da DLQ sem apagá-las. A leitura esconde a mensagem por 30 s e depois ela volta; não apague nada aqui.

   ```bash
   aws sqs receive-message --queue-url "$DLQ_URL" --max-number-of-messages 10 --visibility-timeout 30 \
     --message-system-attribute-names ApproximateReceiveCount SentTimestamp \
     --query 'Messages[].Body' --output text \
     | jq -c '{type: .["detail-type"], eventId: .detail.eventId, workspaceId: .detail.workspaceId, operationId: .detail.correlationId, aggregateVersion: .detail.aggregateVersion, occurredAt: .detail.occurredAt}'
   ```

   Esperado: uma linha por mensagem, com o tipo, o `eventId` e o workspace. Anote os `eventId` para a verificação. Procure o motivo no log do consumidor pelo `eventId` (ou pelo `operationId`, que liga a mensagem à operação que a causou).

3. Mova as mensagens de volta para a fila de entrada pelo redrive nativo, que mantém o corpo (e o `detail.eventId`); o SQS dá a cada uma um `messageId` novo.

   ```bash
   aws sqs start-message-move-task --source-arn "$DLQ_ARN" --destination-arn "$INBOX_ARN" \
     --max-number-of-messages-per-second 10
   ```

   Esperado: um `TaskHandle`. Sem `--destination-arn`, o SQS devolve cada mensagem à fila de onde ela veio.

4. Acompanhe a tarefa até o fim.

   ```bash
   aws sqs list-message-move-tasks --source-arn "$DLQ_ARN" --max-results 1
   ```

   Esperado: `Status` igual a `COMPLETED` e `ApproximateNumberOfMessagesMoved` igual à contagem do passo 1.

5. Na AWS, o mesmo pode ser feito pelo console do SQS, na DLQ, em "Start DLQ redrive" com o destino "Redrive to source queue(s)". Os passos 1, 2 e 4 continuam valendo, sem o endpoint.

## Verificação

1. A DLQ ficou vazia e a fila de entrada não tem mensagem parada:

   ```bash
   aws sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names ApproximateNumberOfMessages
   aws sqs get-queue-attributes --queue-url "$INBOX_URL" --attribute-names ApproximateNumberOfMessages ApproximateNumberOfMessagesNotVisible
   ```

   Esperado: `0` na DLQ; na fila de entrada, `0` depois de alguns segundos.

2. O efeito aconteceu uma vez. O consumidor do `board` e o do `task` gravam o recibo do `eventId` e os fatos do efeito com o `causationId` igual ao `eventId`; os fatos são contados na outbox (`sk` igual a `EVENT`), que guarda 7 dias:

   ```bash
   EVENT_ID=<eventId do passo 2>; WS=<workspaceId do passo 2>
   aws dynamodb get-item --table-name process-platform-local-board --consistent-read \
     --key "{\"pk\":{\"S\":\"WS#$WS#IDEMPOTENCY#system#$EVENT_ID\"},\"sk\":{\"S\":\"RECEIPT\"}}" \
     --query 'Item.expiresAt.N'
   aws dynamodb scan --table-name process-platform-local-board --select COUNT \
     --filter-expression "causationId = :e AND sk = :s" \
     --expression-attribute-values "{\":e\":{\"S\":\"$EVENT_ID\"},\":s\":{\"S\":\"EVENT\"}}"
   ```

   Esperado: o recibo existe, com `expiresAt` cerca de 30 dias depois da primeira aplicação, e a contagem não cresce com o reprocessamento (no `board`, um `card.milestone-applied.v1` por pedido de marco). No `task`, a tabela é `process-platform-local-task` e o `sk` do recibo é `TASK#<taskId>`; a pessoa que pediu a conclusão pelo cartão filho assina o recibo no lugar de `system`.

3. No `run-inbox`, confira na linha do tempo da execução (`GET /v1/workspaces/{workspaceId}/runs/{runId}/timeline`, na tela da execução) que a decisão, o sinal ou a resolução aparece uma vez. No sinal difundido, a captura (`run.signal-caught.v1`) aparece uma vez em cada execução que o escutava, e a linha `Sinal difundido` ou `Sinal externo difundido` do `run-worker`, achada pelo `eventId`, diz quantas execuções estavam inscritas, quantas receberam e quais já tinham terminado.

4. O teste de integração `appliesTheMilestoneOnceWhenTheMessageComesBackFromTheDlq` (`FlociCommandsTest` do `board-consumer`) faz o mesmo caminho no Floci: aplica um pedido de marco, põe a mensagem numa DLQ temporária, reprocessa com o `StartMessageMoveTask`, aplica de novo e confere um movimento, uma resposta e o recibo acima de 22 dias. Roda com `pnpm nx run board-consumer:flociTest`, com o Floci e a infraestrutura local no ar.

Para as filas do `integration`, o item 2 não se aplica, porque ele fala do recibo e da outbox do `board` e do `task`. Confira o efeito pela tela de Integrações: cada evento aparece uma vez nas entregas da inscrição.

## Entrega de webhook em estado "falhou"

Uma entrega do `integration` (o registro `DLV#` da tabela da inscrição) fica "falhou" quando o consumidor esgota as 8 tentativas dela (`RetryPolicy.MAX_ATTEMPTS`). A varredura `delivery-sweep`, a cada minuto, republica só as tentativas vencidas; uma entrega "falhou" não tem tentativa seguinte.

- Uma entrega "falhou" não se reprocessa pela DLQ, porque ela não está lá. O reenvio é manual, pelo painel, em Integrações, na inscrição da entrega (rota `POST /v1/workspaces/{workspaceId}/webhooks/{webhookId}/deliveries/{deliveryId}/redeliveries`, que responde `202`).
- O reenvio reutiliza o mesmo `webhook-id` da entrega original, para o destinatário reconhecer a repetição. Confira antes que a causa foi corrigida: o destino volta a responder e a URL continua aceita pela proteção de destino (IP privado e de metadados são recusados).
- A entrega reenviada entra na fila de entregas e segue o caminho normal de tentativas.

## `FailedBatches`

A mensagem de `FailedBatches` guarda só a posição do lote no stream (shard e números de sequência), e não os itens. O DynamoDB Streams guarda os registros por 24 horas: depois disso, a posição não serve para ler de novo. Nenhum caso pede reler o stream:

| Função                                                                                                                                                         | O que o lote perdido deixou de fazer                                                  | Caminho                                                                                                                                                                                                                                                                                                                                                                                                       |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `publisher` (as três aplicações)                                                                                                                               | Publicar no barramento os eventos da outbox                                           | Nada a fazer: o item continua pendente no índice `gsi3` até ser publicado, e a função `sweep` republica a cada minuto o que está pendente há mais de 2 minutos. Confira a medida `OutboxPending` (namespace `ProcessPlatform`) ou a linha `Outbox sweep done found=...` no log voltar a zero. O item cujo corpo o esquema recusa fica com `rejectedAt` e `rejection` e não é republicado: corrija o produtor. |
| `stream` do `board`, nos fatos `card.moved.v1`, `card.archived.v1`, `column.wip-limit-set.v1`, `column.wip-limit-removed.v1` e `card.capacity-wait-retried.v1` | Admitir os cartões que esperam vaga na coluna que abriu vaga                          | Nada a fazer: a função `reconciler` admite a cada minuto as esperas cuja vaga abriu e vence as de prazo vencido.                                                                                                                                                                                                                                                                                              |
| `stream` do `board`, nos fatos `card.moved.v1` (com troca de coluna) e `card.archived.v1` (raiz escolhida)                                                     | Levar o cartão pai para a conclusão quando os filhos chegam lá (`FollowDoneChildren`) | Sem reconciliador: ache o cartão pai pelo `operationId` ou pelo `cardId` do log da falha e mova-o pela tela do quadro.                                                                                                                                                                                                                                                                                        |
| `stream` do `run`, do `task` e do `integration`                                                                                                                | Só o log de cada mudança (`LoggedChanges`)                                            | Nada a fazer.                                                                                                                                                                                                                                                                                                                                                                                                 |

Depois de conferir, apague as mensagens de `FailedBatches` lidas (`aws sqs purge-queue --queue-url <url>`), para o próximo alerta mostrar só o que é novo.

## Rollback

- A tarefa em curso pode ser parada: `aws sqs cancel-message-move-task --task-handle <TaskHandle>`. O que já foi movido fica na fila de entrada.
- Não há como devolver à DLQ o que já foi movido. Se a causa não estava corrigida, a mensagem falha de novo e volta sozinha para a DLQ depois de 5 entregas; nada é aplicado duas vezes, pelo recibo.

## Problemas conhecidos

| Sintoma                                                        | Causa provável                                                                                                 | O que fazer                                                                             |
| -------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| A mensagem volta para a DLQ logo depois do redrive             | A causa não foi corrigida ou a correção não foi implantada                                                     | Leia o log pelo `eventId`, corrija, implante e repita do passo 3.                       |
| `start-message-move-task` recusa a origem                      | O ARN não é de uma DLQ (nenhuma fila a aponta no `RedrivePolicy`) ou já há uma tarefa em curso na mesma origem | Confira o ARN do passo 1 e o `list-message-move-tasks`; espere a tarefa em curso.       |
| O pedido de marco reprocessado responde `milestone_superseded` | O cartão já respondeu um pedido mais novo da mesma execução                                                    | Comportamento esperado: a execução segue, e o cartão fica na coluna do marco mais novo. |
| A retirada de uma tarefa falha até ir para a DLQ               | A abertura da tarefa (`task.dispatched.v1`) não chegou                                                         | Reprocesse primeiro a DLQ com a abertura; a retirada aplica na entrega seguinte.        |
| Uma mensagem com mais de 30 dias aplica de novo                | O recibo expirou                                                                                               | Não reprocesse mensagem tão velha: confira o efeito pela tela e descarte-a da DLQ.      |

## Escalonamento

Mantenedor do repositório, por issue no GitHub (`mateusmacedo/process-platform`, label `Bug`). Leve a saída dos passos 1, 2 e 4, os `eventId`, o horário, o stage e as linhas do log do consumidor com o `operationId`.

## Histórico

| Data       | Quem         | O que mudou                                                                                                                             |
| ---------- | ------------ | --------------------------------------------------------------------------------------------------------------------------------------- |
| 2026-12-15 | mantenedores | Criação.                                                                                                                                |
| 2026-12-18 | mantenedores | Filas de entrada e de entregas do `integration`, o `FailedBatches` do `integration-consumer` e a entrega de webhook em estado "falhou". |
| 2026-12-24 | mantenedores | As duas mensagens de sinal difundido na `run-inbox`.                                                                                    |
| 2026-12-25 | mantenedores | As mensagens do processo guardadas sem ninguém a esperar.                                                                               |
