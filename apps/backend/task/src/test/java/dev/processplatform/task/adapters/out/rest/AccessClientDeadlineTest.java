package dev.processplatform.task.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AccessClientDeadlineTest {

  /**
   * NOTE: a primeira chamada ao access frio, medida no Floci, onde o build é
   * JVM.
   */
  private static final Duration ACCESS_COLD_START = Duration.ofMillis(2_730);

  /** NOTE: o timeout da função no serverless.yml do task. */
  private static final Duration FUNCTION_TIMEOUT = Duration.ofSeconds(29);

  /**
   * NOTE: o comando consulta o /me e o membro (quem pede, para os papéis, ou
   * a pessoa escolhida na reatribuição), cada um uma vez por requisição.
   */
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
