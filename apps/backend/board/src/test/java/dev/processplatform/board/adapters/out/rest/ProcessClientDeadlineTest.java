package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class ProcessClientDeadlineTest {

  /** NOTE: a primeira chamada a uma API Java fria no Floci, como a do access. */
  private static final Duration COLD_START = Duration.ofMillis(2_730);

  /** NOTE: o timeout da função no serverless.yml do board. */
  private static final Duration FUNCTION_TIMEOUT = Duration.ofSeconds(29);

  @ConfigProperty(name = "quarkus.rest-client.process.connect-timeout")
  long connectMillis;

  @ConfigProperty(name = "quarkus.rest-client.process.read-timeout")
  long readMillis;

  @ConfigProperty(name = "quarkus.rest-client.access.connect-timeout")
  long accessConnectMillis;

  @ConfigProperty(name = "quarkus.rest-client.access.read-timeout")
  long accessReadMillis;

  @Test
  void waitsForTheProcessLongerThanItsColdStart() {
    assertTrue(readMillis > COLD_START.toMillis());
  }

  @Test
  void fitsThePermissionAndTheVersionQueriesInTheFunctionTimeout() {
    long worstCase = accessConnectMillis + accessReadMillis + connectMillis
        + readMillis;

    assertTrue(worstCase < FUNCTION_TIMEOUT.toMillis());
  }
}
