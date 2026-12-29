package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.ChangeLog.Position;
import dev.processplatform.outbox.ChangeLog.Scope;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

class ChangeFeedTest {

  private static final String WORKSPACE = "w-1";
  private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
  private static final Instant AT = Instant
      .parse("2026-12-15T12:00:00.123456789Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final Duration ONE_SECOND = Duration.ofSeconds(1);
  private static final Position LAST = new Position(NOW.minusSeconds(30),
      "e-2");
  private static final ChangeLogReader.Change CHANGED = new ChangeLogReader.Change(
      LAST, "card", "x-1", 4, Scope.NONE.withBoard("b-1").withCard("c-1"),
      "card.moved.v1", NOW.minusSeconds(30));
  private static final ChangeFeed.Refusals REFUSALS = new ChangeFeed.Refusals(
      IllegalArgumentException::new, IllegalStateException::new);

  private record Reading(String workspaceId, Position after, Instant until,
      int limit) {
  }

  private final List<Reading> readings = new ArrayList<>();
  private ChangeLogReader.Page answer = new ChangeLogReader.Page(
      List.of(CHANGED), Optional.of(LAST), true);
  private final ChangeFeed feed = new ChangeFeed(
      (workspaceId, after, until, limit) -> {
        readings.add(new Reading(workspaceId, after, until, limit));
        return Uni.createFrom().item(answer);
      }, CLOCK, REFUSALS);

  private ChangeFeed.Page read(Optional<String> cursor) {
    return feed.read(WORKSPACE, cursor).await().atMost(PATIENCE);
  }

  private RuntimeException refusal(Optional<String> cursor) {
    UniAwait<ChangeFeed.Page> reading = feed.read(WORKSPACE, cursor).await();
    return assertThrows(RuntimeException.class,
        () -> reading.atMost(PATIENCE));
  }

  private static String encoded(String text) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void startsAtTheEndOfTheLogBeforeTheMarginWithoutReadingIt() {
    ChangeFeed.Page page = read(Optional.empty());

    assertEquals(List.of(), page.changes());
    assertEquals(Optional.of(new Position(NOW.minusSeconds(1), "")),
        ChangeFeed.positionOf(page.cursor()));
    assertFalse(page.hasMore());
    assertTrue(readings.isEmpty());
  }

  @Test
  void readsAPageAfterTheCursorOlderThanTheMargin() {
    Position after = new Position(NOW.minusSeconds(60), "e-1");

    ChangeFeed.Page page = read(Optional.of(ChangeFeed.cursorOf(after)));

    assertEquals(List.of(CHANGED), page.changes());
    assertEquals(ChangeFeed.cursorOf(LAST), page.cursor());
    assertTrue(page.hasMore());
    assertEquals(List.of(new Reading(WORKSPACE, after, NOW.minusSeconds(1),
        100)), readings);
    assertEquals(100, ChangeFeed.PAGE_SIZE);
    assertEquals(ONE_SECOND, ChangeFeed.SETTLING);
  }

  @Test
  void keepsTheSameCursorWhenNothingChanged() {
    answer = new ChangeLogReader.Page(List.of(), Optional.empty(), false);
    String after = ChangeFeed
        .cursorOf(new Position(NOW.minusSeconds(60), "e-1"));

    ChangeFeed.Page page = read(Optional.of(after));

    assertEquals(List.of(), page.changes());
    assertEquals(after, page.cursor());
    assertFalse(page.hasMore());
  }

  @Test
  void readsTheCursorAtTheEdgeOfTheRetention() {
    Position edge = new Position(NOW.minus(Duration.ofDays(7)), "e-1");

    read(Optional.of(ChangeFeed.cursorOf(edge)));

    assertEquals(edge, readings.get(0).after());
  }

  @Test
  void answersExpiredForACursorOlderThanTheRetention() {
    Position old = new Position(NOW.minus(Duration.ofDays(7)).minusNanos(1),
        "e-1");

    RuntimeException refused = refusal(
        Optional.of(ChangeFeed.cursorOf(old)));

    assertEquals(IllegalStateException.class, refused.getClass());
    assertEquals(ChangeFeed.EXPIRED, refused.getMessage());
    assertTrue(readings.isEmpty());
  }

  @Test
  void refusesACursorItCannotRead() {
    for (String unreadable : List.of("%%%", encoded("2026-12-15T11:00:00Z"),
        encoded("yesterday#e-1"))) {
      RuntimeException refused = refusal(Optional.of(unreadable));

      assertEquals(IllegalArgumentException.class, refused.getClass());
      assertEquals(ChangeFeed.INVALID, refused.getMessage());
    }
    assertTrue(readings.isEmpty());
  }

  @Test
  void readsBackTheCursorItWrote() {
    Position position = new Position(AT, "e#1");

    assertEquals(Optional.of(position),
        ChangeFeed.positionOf(ChangeFeed.cursorOf(position)));
  }

  @Test
  void readsBackTheStartOfAnInstantWithAnEmptyEventId() {
    Position start = new Position(AT, "");

    assertEquals(Optional.of(start),
        ChangeFeed.positionOf(ChangeFeed.cursorOf(start)));
  }

  @Test
  void writesAnOpaqueTextSafeForTheQueryString() {
    String text = ChangeFeed.cursorOf(new Position(AT, "e-1"));

    assertFalse(text.contains("+") || text.contains("/")
        || text.contains("=") || text.contains("#"));
  }
}
