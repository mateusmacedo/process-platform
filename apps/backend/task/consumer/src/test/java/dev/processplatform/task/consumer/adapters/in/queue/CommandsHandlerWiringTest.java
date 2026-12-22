package dev.processplatform.task.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.port.out.Tasks;
import dev.processplatform.task.persistence.DynamoTasks;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A aplicação sobe com o handler da fila de entrada e os casos de uso dele
 * montados pelo CDI, sobre as tarefas da lib {@code task-persistence}.
 */
@QuarkusTest
class CommandsHandlerWiringTest {

  @Inject
  @Named("commands")
  CommandsHandler handler;

  @Inject
  Tasks tasks;

  @Test
  void answersTheBatchThroughTheBeanOfTheApplication() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    handler.handleRequest(new ByteArrayInputStream(
        "{\"Records\":[]}".getBytes(StandardCharsets.UTF_8)), output, null);

    assertEquals("{\"batchItemFailures\":[]}",
        output.toString(StandardCharsets.UTF_8));
  }

  @Test
  void changesTheTasksThroughTheTableOfTheLib() {
    assertInstanceOf(DynamoTasks.class, ClientProxy.unwrap(tasks));
  }
}
