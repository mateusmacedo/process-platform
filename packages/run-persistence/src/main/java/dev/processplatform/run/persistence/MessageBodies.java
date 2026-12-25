package dev.processplatform.run.persistence;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.RunFact.AboutMessage;
import dev.processplatform.run.core.domain.model.RunFact.ActivityCancelled;
import dev.processplatform.run.core.domain.model.RunFact.MessageCaught;
import dev.processplatform.run.core.domain.model.RunFact.MessageRejected;
import dev.processplatform.run.core.domain.model.RunFact.MessageRequested;
import dev.processplatform.run.core.domain.model.RunFact.MessageSent;
import dev.processplatform.run.core.domain.model.RunFact.MessageWaitStarted;
import dev.processplatform.run.core.domain.model.RunFact.MessageWaitWithdrawn;

/**
 * O corpo dos fatos de mensagem, a parte do {@link EventBodies} que trata
 * delas. Os valores da carga só vão nos dois que são mensagem do barramento, a
 * enviada e a registrada pela API.
 */
final class MessageBodies {

  private static final String ACTIVATION = "activationId";
  private static final String STEP = "step";
  private static final String STEP_NAME = "stepName";
  private static final String MESSAGE_NAME = "messageName";
  private static final String MESSAGE_ID = "messageId";
  private static final String REASON = "reason";
  private static final String VALUES = "values";

  private MessageBodies() {
  }

  /** Completa o corpo, que já traz a execução, com os campos do fato. */
  static ObjectNode fill(ObjectNode body, AboutMessage fact) {
    return switch (fact) {
      case MessageSent sent -> sentBody(body, sent);
      case MessageCaught caught -> body.put(STEP, caught.step())
          .put(STEP_NAME, caught.stepName())
          .put("exception", caught.exception())
          .put("exceptionName", caught.exceptionName())
          .put(MESSAGE_NAME, caught.messageName())
          .put("interrupting", caught.interrupting());
      case MessageWaitStarted started -> waiting(body, started);
      case MessageWaitWithdrawn withdrawn -> body
          .put(ACTIVATION, withdrawn.activationId())
          .put(REASON, withdrawn.reason());
      case MessageRequested requested -> withValues(
          body.put(ACTIVATION, requested.activationId())
              .put(MESSAGE_NAME, requested.messageName())
              .put(MESSAGE_ID, requested.messageId()),
          requested.values());
      case MessageRejected rejected -> body
          .put(ACTIVATION, rejected.activationId())
          .put(MESSAGE_NAME, rejected.messageName())
          .put(MESSAGE_ID, rejected.messageId())
          .put(REASON, rejected.reason());
      case ActivityCancelled cancelled -> body
          .put(ACTIVATION, cancelled.activationId())
          .put(STEP, cancelled.step()).put(STEP_NAME, cancelled.stepName())
          .put("activityTitle", cancelled.activityTitle())
          .put(MESSAGE_NAME, cancelled.messageName());
    };
  }

  private static ObjectNode sentBody(ObjectNode body, MessageSent sent) {
    body.put(STEP, sent.step()).put(STEP_NAME, sent.stepName())
        .put(MESSAGE_NAME, sent.messageName());
    sent.retention().ifPresent(written -> body.put("retention", written));
    return withValues(body, sent.values());
  }

  private static ObjectNode withValues(ObjectNode body, Object values) {
    body.set(VALUES, JsonText.tree(values));
    return body;
  }

  private static ObjectNode waiting(ObjectNode body,
      MessageWaitStarted started) {
    body.put(ACTIVATION, started.activationId()).put(STEP, started.step())
        .put(STEP_NAME, started.stepName());
    ArrayNode names = body.putArray("messageNames");
    started.messageNames().forEach(names::add);
    started.dueAt().ifPresent(due -> body.put("dueAt", due.toString()));
    return body;
  }
}
