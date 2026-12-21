package dev.playground.board.consumer.adapters.in.stream;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Um registro do DynamoDB Streams: a posição dele no shard, o tipo da mudança
 * ({@code INSERT}, {@code MODIFY} ou {@code REMOVE}) e a imagem nova do item,
 * no formato do DynamoDB ({@code {"atributo": {"S": "valor"}}}).
 */
public record ChangeRecord(String sequenceNumber, String eventName,
    JsonNode newImage) {

  private static final String INSERT = "INSERT";

  public ChangeRecord {
    Objects.requireNonNull(sequenceNumber, "sequenceNumber");
    Objects.requireNonNull(eventName, "eventName");
    Objects.requireNonNull(newImage, "newImage");
  }

  /** Os registros do evento da Lambda, na ordem em que chegaram. */
  static List<ChangeRecord> allOf(JsonNode event) {
    List<ChangeRecord> records = new ArrayList<>();
    for (JsonNode streamRecord : event.path("Records")) {
      JsonNode change = streamRecord.path("dynamodb");
      records.add(new ChangeRecord(change.path("SequenceNumber").asText(),
          streamRecord.path("eventName").asText(), change.path("NewImage")));
    }
    return records;
  }

  public boolean isInsert() {
    return INSERT.equals(eventName);
  }

  /**
   * O número do atributo da imagem nova, zero quando ele falta ou não é número.
   */
  public int integer(String attribute) {
    JsonNode value = newImage.path(attribute).path("N");
    return value.isTextual() ? Integer.parseInt(value.asText()) : 0;
  }

  /**
   * O texto do atributo da imagem nova, vazio quando ele falta ou não é texto.
   */
  public Optional<String> text(String attribute) {
    JsonNode value = newImage.path(attribute).path("S");
    if (!value.isTextual()) {
      return Optional.empty();
    }
    return Optional.of(value.asText());
  }
}
