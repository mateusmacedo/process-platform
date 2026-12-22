package dev.processplatform.task.consumer.adapters.in.queue;

import java.nio.charset.StandardCharsets;

import com.amazonaws.services.lambda.runtime.ClientContext;
import com.amazonaws.services.lambda.runtime.CognitoIdentity;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * As mensagens da fila de entrada como o SQS as entrega à Lambda: o evento do
 * EventBridge no corpo, com o envelope do ADR 0032 em {@code detail}.
 */
final class InboxEvents {

  static final ObjectMapper JSON = new ObjectMapper();
  static final String WORKSPACE = "w-1";
  static final String RUN = "r-1";
  static final String TASK = "r-1.token-1";

  private InboxEvents() {
  }

  /** O evento com o envelope e o corpo, como o publicador da outbox envia. */
  static ObjectNode event(String type, String eventId, long version,
      ObjectNode body) {
    ObjectNode event = JSON.createObjectNode();
    event.put("version", "0");
    event.put("id", "eb-" + eventId);
    event.put("detail-type", type);
    event.put("source", "dev.processplatform.run");
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("type", type);
    detail.put("workspaceId", WORKSPACE);
    detail.put("aggregateId", RUN);
    detail.put("aggregateVersion", version);
    detail.put("actor", "system");
    detail.put("correlationId", "corr-1");
    detail.put("causationId", "cause-1");
    detail.put("origin", "run");
    detail.put("occurredAt", "2026-12-10T14:05:31.25Z");
    detail.set("body", body);
    return event;
  }

  /** O corpo do pedido de tarefa de uma aprovação, com uma exceção. */
  static ObjectNode dispatched(String token) {
    ObjectNode body = JSON.createObjectNode();
    body.put("taskId", RUN + "." + token);
    body.put("runId", RUN);
    body.put("activationId", token);
    body.put("cardId", "c-1");
    body.put("boardId", "b-1");
    body.put("processId", "p-buy");
    body.put("processVersion", 2);
    body.put("step", "n-approve");
    body.put("stepName", "Aprovar compra");
    body.put("nodeKind", "approval");
    body.put("resolution", "choose");
    ArrayNode choices = body.putArray("choices");
    choices.addObject().put("id", "x-ok").put("name", "Aprovar");
    choices.addObject().put("id", "x-no").put("name", "Recusar");
    body.putArray("exceptions").addObject().put("id", "e-late")
        .put("name", "Atrasou");
    ArrayNode fields = body.putArray("fields");
    fields.addObject().put("id", "f-note").put("label", "Nota")
        .put("type", "text").put("required", true);
    ObjectNode kind = fields.addObject().put("id", "f-kind").put("label", "")
        .put("type", "choice").put("required", false);
    kind.putArray("options").add("Compra").add("Serviço");
    return body;
  }

  /** O corpo do pedido de tarefa de uma etapa que só pede para concluir. */
  static ObjectNode plainDispatched(String token) {
    ObjectNode body = dispatched(token);
    body.put("nodeKind", "task");
    body.put("resolution", "complete");
    body.putArray("choices");
    body.putArray("exceptions");
    body.putArray("fields");
    return body;
  }

  /**
   * O pedido de conclusão que o {@code board} grava quando a pessoa leva o
   * cartão filho para a conclusão, com ela no {@code actor}.
   */
  static ObjectNode completionRequested(String eventId, String run) {
    ObjectNode body = JSON.createObjectNode().put("taskId", TASK)
        .put("runId", run).put("cardId", "c-child").put("cardTitle", "Revisar");
    ObjectNode event = event("task.completion-requested.v1", eventId, 4, body);
    ObjectNode detail = (ObjectNode) event.path("detail");
    detail.put("aggregateId", "c-child");
    detail.put("actor", "p-ana");
    detail.put("origin", "board");
    return event;
  }

  static ObjectNode ofRun() {
    return JSON.createObjectNode().put("runId", RUN);
  }

  static ObjectNode rejected(String reason) {
    return JSON.createObjectNode().put("taskId", TASK).put("runId", RUN)
        .put("reason", reason);
  }

  /** O aviso de que a etapa da tarefa fechou sem a decisão da pessoa. */
  static ObjectNode withdrawn(String token, String reason) {
    return JSON.createObjectNode().put("taskId", RUN + "." + token)
        .put("runId", RUN).put("activationId", token).put("reason", reason);
  }

  /** O lote do SQS: cada corpo numa mensagem com o próprio id. */
  static byte[] batch(String... bodies) {
    ObjectNode batch = JSON.createObjectNode();
    ArrayNode records = batch.putArray("Records");
    for (int index = 0; index < bodies.length; index++) {
      records.addObject().put("messageId", "m-" + (index + 1))
          .put("body", bodies[index]).put("eventSource", "aws:sqs");
    }
    return batch.toString().getBytes(StandardCharsets.UTF_8);
  }

  /** O contexto da invocação com o tempo que resta à função. */
  static Context remaining(int millis) {
    return new Context() {

      @Override
      public String getAwsRequestId() {
        return "req-1";
      }

      @Override
      public String getLogGroupName() {
        return null;
      }

      @Override
      public String getLogStreamName() {
        return null;
      }

      @Override
      public String getFunctionName() {
        return "task-consumer-local-commands";
      }

      @Override
      public String getFunctionVersion() {
        return null;
      }

      @Override
      public String getInvokedFunctionArn() {
        return null;
      }

      @Override
      public CognitoIdentity getIdentity() {
        return null;
      }

      @Override
      public ClientContext getClientContext() {
        return null;
      }

      @Override
      public int getRemainingTimeInMillis() {
        return millis;
      }

      @Override
      public int getMemoryLimitInMB() {
        return 256;
      }

      @Override
      public LambdaLogger getLogger() {
        return null;
      }
    };
  }
}
