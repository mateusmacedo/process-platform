package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class TaskClientDeadlineTest {

  private static final Duration FUNCTION_TIMEOUT = Duration.ofSeconds(29);

  @ConfigProperty(name = "quarkus.rest-client.task.connect-timeout")
  long connectMillis;

  @ConfigProperty(name = "quarkus.rest-client.task.read-timeout")
  long readMillis;

  @ConfigProperty(name = "quarkus.rest-client.access.connect-timeout")
  long accessConnectMillis;

  @ConfigProperty(name = "quarkus.rest-client.access.read-timeout")
  long accessReadMillis;

  @Test
  void fitsThePermissionAndTheTaskQueriesInTheFunctionTimeout() {
    long worstCase = accessConnectMillis + accessReadMillis + connectMillis
        + readMillis;

    assertTrue(worstCase < FUNCTION_TIMEOUT.toMillis());
  }
}
