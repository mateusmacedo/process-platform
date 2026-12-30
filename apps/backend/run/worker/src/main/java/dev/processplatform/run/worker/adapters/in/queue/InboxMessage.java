package dev.processplatform.run.worker.adapters.in.queue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.PersonId;

/**
 * Uma mensagem da fila de entrada já lida: o envelope do ADR 0032, que chega
 * em {@code detail} do evento do EventBridge, com o corpo do tipo e o
 * contexto do comando que o caso de uso grava.
 *
 * <p>
 * NOTE: a chave do contexto é o {@code eventId}, que a lib
 * {@code run-persistence} grava na mesma transação do efeito: é ela que
 * descarta a repetição (ADR 0040). O resumo do pedido é o do {@code detail},
 * igual em toda reentrega do mesmo evento. O instante do fato
 * ({@code occurredAt}) só é exigido por quem o usa: ausente ou ilegível, ele
 * fica vazio, e a mensagem segue para a rota dela. O serviço que publicou
 * ({@code origin}) e a revisão do agregado ({@code aggregateVersion}) também só
 * são conferidos por quem os usa: ausentes ou fora do formato, ficam vazio e
 * zero.
 */
public record InboxMessage(String eventId, String type, String workspaceId,
    JsonNode body, CommandContext context, Optional<Instant> occurredAt,
    String origin, long aggregateVersion) {

  private static final String SYSTEM_ACTOR = "system";

  public InboxMessage {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(body, "body");
    Objects.requireNonNull(context, "context");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(origin, "origin");
  }

  /** A mensagem sem o que a maior parte das rotas não usa. */
  public InboxMessage(String eventId, String type, String workspaceId,
      JsonNode body, CommandContext context) {
    this(eventId, type, workspaceId, body, context, Optional.empty(), "", 0);
  }

  /** As chaves de correlação que as linhas de log da mensagem levam. */
  Map<String, String> logFields() {
    return LogContext.ofMessage(workspaceId, context.correlationId(), body);
  }

  /** Lê o corpo da mensagem do SQS; falha com {@link MalformedMessage}. */
  public static InboxMessage parse(ObjectMapper mapper, String raw) {
    JsonNode event = tree(mapper, raw);
    JsonNode detail = object(event, "detail");
    String type = text(detail, "type");
    String detailType = text(event, "detail-type");
    if (!type.equals(detailType)) {
      throw new MalformedMessage("O tipo do envelope (" + type
          + ") não é o do evento (" + detailType + ")");
    }
    String eventId = text(detail, "eventId");
    try {
      CommandContext context = new CommandContext(
          actorOf(text(detail, "actor")), new IdempotencyKey(eventId),
          digest(mapper, detail), text(detail, "correlationId"),
          CausalChain.of(chainDepthOf(detail), automationOf(detail)));
      return new InboxMessage(eventId, type, text(detail, "workspaceId"),
          object(detail, "body"), context, occurredAtOf(detail),
          detail.path("origin").asText(""), aggregateVersionOf(detail));
    } catch (RunError invalid) {
      throw new MalformedMessage(invalid.getMessage());
    }
  }

  private static Optional<Instant> occurredAtOf(JsonNode detail) {
    try {
      return Optional
          .of(Instant.parse(detail.path("occurredAt").asText("")));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  private static long aggregateVersionOf(JsonNode detail) {
    JsonNode version = detail.path("aggregateVersion");
    return version.isIntegralNumber() ? version.asLong() : 0;
  }

  private static JsonNode tree(ObjectMapper mapper, String raw) {
    try {
      return mapper.readTree(raw);
    } catch (JsonProcessingException invalid) {
      throw new MalformedMessage("O corpo não é JSON");
    }
  }

  private static JsonNode object(JsonNode parent, String field) {
    JsonNode node = parent.path(field);
    if (!node.isObject()) {
      throw new MalformedMessage("Falta o objeto " + field);
    }
    return node;
  }

  private static String text(JsonNode parent, String field) {
    JsonNode node = parent.path(field);
    if (!node.isTextual() || node.asText().isBlank()) {
      throw new MalformedMessage("Falta o texto " + field);
    }
    return node.asText();
  }

  /** Ausente vale 0, como nas mensagens de pessoa (ADR 0047). */
  private static int chainDepthOf(JsonNode detail) {
    JsonNode node = detail.path("chainDepth");
    if (node.isMissingNode() || node.isNull()) {
      return 0;
    }
    if (!node.isIntegralNumber() || !node.canConvertToInt()
        || node.asInt() < 0) {
      throw new MalformedMessage(
          "A profundidade da cadeia não é um inteiro maior ou igual a zero");
    }
    return node.asInt();
  }

  private static String automationOf(JsonNode detail) {
    JsonNode node = detail.path("automationId");
    if (node.isMissingNode() || node.isNull()) {
      return null;
    }
    if (!node.isTextual() || node.asText().isBlank()) {
      throw new MalformedMessage("A automação da cadeia não é um texto");
    }
    return node.asText();
  }

  private static Actor actorOf(String actor) {
    if (SYSTEM_ACTOR.equals(actor)) {
      return Actor.system();
    }
    return Actor.of(new PersonId(actor));
  }

  private static String digest(ObjectMapper mapper, JsonNode detail) {
    try {
      byte[] canonical = mapper.writeValueAsString(detail)
          .getBytes(StandardCharsets.UTF_8);
      byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical);
      return HexFormat.of().formatHex(hash);
    } catch (JsonProcessingException | NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
