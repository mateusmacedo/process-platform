package dev.processplatform.assistance.consumer.adapters.in.queue;

import static io.restassured.RestAssured.given;

import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Entrega um lote do SQS à função pelo servidor de eventos de teste. */
final class SqsEvents {

  private SqsEvents() {
  }

  static List<String> failuresOf(String body) {
    Map<String, Object> event = Map.of("Records",
        List.of(Map.of("messageId", "m-1", "receiptHandle", "r-1", "body",
            body, "eventSource", "aws:sqs", "eventSourceARN",
            "arn:aws:sqs:us-east-1:000000000000:suggestions", "attributes",
            Map.of("ApproximateReceiveCount", "1"))));
    return given().contentType("application/json").body(text(event)).post()
        .then().statusCode(200).extract().jsonPath()
        .getList("batchItemFailures.itemIdentifier", String.class);
  }

  private static String text(Object value) {
    try {
      return new ObjectMapper().writeValueAsString(value);
    } catch (JsonProcessingException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
