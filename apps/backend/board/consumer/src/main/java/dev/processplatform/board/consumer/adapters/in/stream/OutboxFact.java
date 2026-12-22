package dev.processplatform.board.consumer.adapters.in.stream;

import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

/** O envelope de um fato da outbox que chegou pelo stream, com o corpo lido. */
record OutboxFact(String eventId, String type, String workspaceId,
    String aggregateId, String correlationId, JsonNode body, int chainDepth,
    String automationId) {

  /** O texto do campo do corpo, vazio quando ele falta ou está em branco. */
  Optional<String> text(String field) {
    JsonNode value = body.path(field);
    if (!value.isTextual() || value.asText().isBlank()) {
      return Optional.empty();
    }
    return Optional.of(value.asText());
  }

  /** Diz se o movimento levou o cartão para outra coluna. */
  boolean changesColumn() {
    String from = body.path("fromColumnId").asText();
    String to = body.path("toColumnId").asText();
    return !from.equals(to);
  }

  /**
   * Diz se o arquivamento é do cartão escolhido, e não de um descendente que
   * saiu junto com ele ({@code with}).
   */
  boolean isChosenRoot() {
    JsonNode with = body.path("with");
    return with.isMissingNode() || with.isNull();
  }
}
