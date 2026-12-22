package dev.processplatform.integration.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/** A aplicação sobe com o handler e as dependências dele montados pelo CDI. */
@QuarkusTest
class StreamHandlerWiringTest {

  @Inject
  @Named("stream")
  StreamHandler handler;

  @Test
  void answersTheBatchThroughTheBeanOfTheApplication() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    handler.handleRequest(new ByteArrayInputStream(
        "{\"Records\":[]}".getBytes(StandardCharsets.UTF_8)), output, null);

    assertEquals("{\"batchItemFailures\":[]}",
        output.toString(StandardCharsets.UTF_8));
  }
}
