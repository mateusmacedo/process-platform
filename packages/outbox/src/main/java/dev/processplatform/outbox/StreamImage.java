package dev.processplatform.outbox;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * A imagem de um registro do DynamoDB Streams no evento da Lambda, no formato
 * do DynamoDB ({@code {"atributo": {"S": "valor"}}}), lida como o item do SDK.
 * Só o texto e o número entram, os dois tipos que o item da outbox usa.
 */
final class StreamImage {

  private StreamImage() {
  }

  static Map<String, AttributeValue> itemOf(JsonNode image) {
    Map<String, AttributeValue> item = new HashMap<>();
    for (Map.Entry<String, JsonNode> attribute : image.properties()) {
      JsonNode text = attribute.getValue().path("S");
      JsonNode number = attribute.getValue().path("N");
      if (text.isTextual()) {
        item.put(attribute.getKey(), AttributeValue.fromS(text.asText()));
      } else if (number.isTextual()) {
        item.put(attribute.getKey(), AttributeValue.fromN(number.asText()));
      }
    }
    return item;
  }
}
