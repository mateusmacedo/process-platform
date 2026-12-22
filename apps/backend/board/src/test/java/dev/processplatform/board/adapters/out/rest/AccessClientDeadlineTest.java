package dev.processplatform.board.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AccessClientDeadlineTest {

  /**
   * NOTE: a primeira chamada ao access frio, medida no Floci, onde o build é
   * JVM; com o prazo de 2 s, o board respondia 500 nessa chamada.
   */
  private static final Duration ACCESS_COLD_START = Duration.ofMillis(2_730);

  /** NOTE: o timeout da função no serverless.yml do board. */
  private static final Duration FUNCTION_TIMEOUT = Duration.ofSeconds(29);

  /** NOTE: pôr o responsável consulta o /me e o membro, uma depois da outra. */
  private static final int QUERIES_PER_COMMAND = 2;

  @ConfigProperty(name = "quarkus.rest-client.access.connect-timeout")
  long connectMillis;

  @ConfigProperty(name = "quarkus.rest-client.access.read-timeout")
  long readMillis;

  @Test
  void waitsForTheAccessLongerThanItsColdStart() {
    assertTrue(readMillis > ACCESS_COLD_START.toMillis());
  }

  @Test
  void fitsTheQueriesOfACommandInTheFunctionTimeout() {
    long worstCase = QUERIES_PER_COMMAND * (connectMillis + readMillis);

    assertTrue(worstCase < FUNCTION_TIMEOUT.toMillis());
  }
}
