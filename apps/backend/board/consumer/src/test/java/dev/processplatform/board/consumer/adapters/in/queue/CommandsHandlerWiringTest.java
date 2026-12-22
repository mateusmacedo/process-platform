package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.inject.Named;

@QuarkusTest
class CommandsHandlerWiringTest {

  @Inject
  @Named("commands")
  CommandsHandler handler;

  @Test
  void answersTheBatchThroughTheBeanOfTheApplication() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    handler.handleRequest(new ByteArrayInputStream(
        "{\"Records\":[]}".getBytes(StandardCharsets.UTF_8)), output, null);

    assertEquals("{\"batchItemFailures\":[]}",
        output.toString(StandardCharsets.UTF_8));
  }
}
