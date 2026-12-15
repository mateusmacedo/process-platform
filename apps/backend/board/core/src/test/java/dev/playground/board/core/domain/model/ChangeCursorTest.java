package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ChangeCursorTest {

  private static final Instant AT = Instant
      .parse("2026-12-15T12:00:00.123456789Z");

  @Test
  void readsBackTheCursorItWrote() {
    ChangeCursor cursor = new ChangeCursor(AT, "e#1");

    assertEquals(cursor, ChangeCursor.parse(cursor.encode()));
  }

  @Test
  void startsAnInstantWithAnEmptyEventId() {
    ChangeCursor start = ChangeCursor.startingAt(AT);

    assertEquals(new ChangeCursor(AT, ""), start);
    assertEquals(start, ChangeCursor.parse(start.encode()));
  }

  @Test
  void writesAnOpaqueTextSafeForTheQueryString() {
    String text = new ChangeCursor(AT, "e-1").encode();

    assertFalse(text.contains("+") || text.contains("/")
        || text.contains("=") || text.contains("#"));
  }
}
