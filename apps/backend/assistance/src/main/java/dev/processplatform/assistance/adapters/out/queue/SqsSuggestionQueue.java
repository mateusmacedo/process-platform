package dev.processplatform.assistance.adapters.out.queue;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionQueue;
import dev.processplatform.outbox.TraceParent;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

/**
 * A fila das sugestões a responder.
 *
 * <p>
 * INVARIANT: a mensagem leva só o tipo, o espaço, o identificador e o trace;
 * nada do que a pessoa escreveu.
 */
@ApplicationScoped
public class SqsSuggestionQueue implements SuggestionQueue {

  private static final String TYPE = "assistance.suggestion-requested.v1";

  private final SqsAsyncClient sqs;
  private final ObjectMapper json;
  private final String queueUrl;

  SqsSuggestionQueue(SqsAsyncClient sqs, ObjectMapper json, @ConfigProperty(
      name = "assistance.suggestions-queue-url") String queueUrl) {
    this.sqs = sqs;
    this.json = json;
    this.queueUrl = queueUrl;
  }

  @Override
  public Uni<Void> send(WorkspaceId workspace, SuggestionId id) {
    ObjectNode message = json.createObjectNode().put("type", TYPE)
        .put("workspaceId", workspace.value())
        .put("suggestionId", id.value());
    TraceParent.current()
        .ifPresent(parent -> message.put(TraceParent.FIELD, parent));
    String body = message.toString();
    return Uni.createFrom()
        .completionStage(() -> sqs.sendMessage(request -> request
            .queueUrl(queueUrl).messageBody(body)))
        .replaceWithVoid();
  }
}
