package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.StreamChanges;
import io.smallrye.mutiny.Uni;

class StreamHandlerTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String ONE_RECORD = """
      {"Records":[{"eventName":"INSERT","dynamodb":{"SequenceNumber":"1",
      "NewImage":{"pk":{"S":"item-1"}}}}]}
      """;

  @Test
  void reportsTheRecordThatTheChangesFailedOn() throws IOException {
    StreamChanges failing = change -> Uni.createFrom()
        .failure(new IllegalStateException("falhou"));
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    new StreamHandler(JSON, failing).handleRequest(
        new ByteArrayInputStream(ONE_RECORD.getBytes(StandardCharsets.UTF_8)),
        output, null);

    assertEquals("{\"batchItemFailures\":[{\"itemIdentifier\":\"1\"}]}",
        output.toString(StandardCharsets.UTF_8));
  }

  @Test
  void requiresTheMapperAndTheChanges() {
    StreamChanges changes = change -> Uni.createFrom().voidItem();

    assertThrows(NullPointerException.class,
        () -> new StreamHandler(null, changes));
    assertThrows(NullPointerException.class,
        () -> new StreamHandler(JSON, null));
  }
}
