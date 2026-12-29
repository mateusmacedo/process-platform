package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.net.ConnectException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

class UnansweredQueriesTest {

  private static final Duration PATIENCE = Duration.ofSeconds(5);

  private int asked;

  static Stream<Exception> unanswered() {
    return Stream.of(new WebApplicationException(502),
        new WebApplicationException(503), new WebApplicationException(504),
        new ConnectException("refused"),
        new IOException("Connection was closed"));
  }

  static Stream<Exception> answered() {
    return Stream.of(new WebApplicationException(400),
        new WebApplicationException(401), new WebApplicationException(403),
        new WebApplicationException(404), new WebApplicationException(500),
        new TimeoutException("read timeout"), new IllegalStateException("bug"));
  }

  @ParameterizedTest
  @MethodSource("unanswered")
  void asksAgainWhenNobodyAnswered(Exception failure) {
    assertEquals("ana", await(replying(failure, "ana")));
    assertEquals(2, asked);
  }

  @ParameterizedTest
  @MethodSource("answered")
  void keepsTheFailureThatIsAnAnswer(Exception failure) {
    Uni<String> query = replying(failure, "ana");

    assertSame(failure, failureOf(query));
    assertEquals(1, asked);
  }

  @ParameterizedTest
  @MethodSource("unanswered")
  void givesUpAfterTheSecondAttempt(Exception last) {
    Uni<String> query = replying(new WebApplicationException(503), last,
        "ana");

    assertSame(last, failureOf(query));
    assertEquals(2, asked);
  }

  @Test
  void asksOnceWhenTheFirstAnswerIsGood() {
    assertEquals("ana", await(replying("ana", "bia")));
    assertEquals(1, asked);
  }

  private Uni<String> replying(Object... replies) {
    Deque<Object> pending = new ArrayDeque<>(List.of(replies));
    return UnansweredQueries.askedAgain("access", () -> {
      asked++;
      Object reply = pending.remove();
      return reply instanceof Exception failure
          ? Uni.createFrom().failure(failure)
          : Uni.createFrom().item((String) reply);
    });
  }

  private static Throwable failureOf(Uni<String> query) {
    return query.onItemOrFailure().transform((answer, failure) -> failure)
        .await().atMost(PATIENCE);
  }

  private static String await(Uni<String> query) {
    return query.await().atMost(PATIENCE);
  }
}
