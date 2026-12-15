package dev.playground.task.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.ChangeCursor;
import dev.playground.task.core.domain.model.ChangeScope;
import dev.playground.task.core.domain.model.TaskPermission;
import dev.playground.task.core.domain.model.ResourceChange;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.task.core.domain.port.out.Changes;
import io.smallrye.mutiny.Uni;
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

class ListChangesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final ChangeCursor LAST = new ChangeCursor(
      NOW.minusSeconds(30), "e-2");
  private static final ResourceChange CHANGED = new ResourceChange(
      "task", "x-1", 4,
      new ChangeScope(Optional.of("b-1"), Optional.of("c-1"),
          Optional.empty(), Optional.empty()),
      "task.claimed.v1", NOW.minusSeconds(30));

  private record Reading(WorkspaceId workspace, ChangeCursor after,
      Instant until, int limit) {
  }

  private final FakeGrants grants = new FakeGrants().allow(WORKSPACE,
      TaskPermission.READ);
  private final List<Reading> readings = new ArrayList<>();
  private Changes.Page answer = new Changes.Page(List.of(CHANGED),
      Optional.of(LAST), true);
  private final Changes changes = (workspace, after, until, limit) -> {
    readings.add(new Reading(workspace, after, until, limit));
    return Uni.createFrom().item(answer);
  };
  private final ListChanges listChanges = new ListChanges(grants, changes,
      CLOCK);

  private ListChanges.Result list(Optional<String> after) {
    return listChanges.execute(new ListChanges.Command(WORKSPACE, after))
        .await().atMost(PATIENCE);
  }

  private TaskError.Code refusal(Optional<String> after) {
    return assertThrows(TaskError.class, () -> list(after)).code();
  }

  private static String encoded(String text) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void startsAtTheEndOfTheLogBeforeTheMarginWithoutReadingIt() {
    ListChanges.Result result = list(Optional.empty());

    assertEquals(List.of(), result.changes());
    assertEquals(ChangeCursor.startingAt(NOW.minusSeconds(1)),
        ChangeCursor.parse(result.cursor()));
    assertEquals(false, result.hasMore());
    assertTrue(readings.isEmpty());
  }

  @Test
  void readsAPageAfterTheCursorOlderThanTheMargin() {
    ChangeCursor after = new ChangeCursor(NOW.minusSeconds(60), "e-1");

    ListChanges.Result result = list(Optional.of(after.encode()));

    assertEquals(List.of(CHANGED), result.changes());
    assertEquals(LAST.encode(), result.cursor());
    assertTrue(result.hasMore());
    assertEquals(List.of(new Reading(WORKSPACE, after, NOW.minusSeconds(1),
        100)), readings);
    assertEquals(100, ListChanges.PAGE_SIZE);
    assertEquals(Duration.ofSeconds(1), ListChanges.SETTLING);
  }

  @Test
  void keepsTheSameCursorWhenNothingChanged() {
    answer = new Changes.Page(List.of(), Optional.empty(), false);
    String after = new ChangeCursor(NOW.minusSeconds(60), "e-1").encode();

    ListChanges.Result result = list(Optional.of(after));

    assertEquals(List.of(), result.changes());
    assertEquals(after, result.cursor());
    assertEquals(false, result.hasMore());
  }

  @Test
  void readsTheCursorAtTheEdgeOfTheRetention() {
    ChangeCursor edge = new ChangeCursor(NOW.minus(Duration.ofDays(7)), "e-1");

    list(Optional.of(edge.encode()));

    assertEquals(edge, readings.get(0).after());
  }

  @Test
  void answersExpiredForACursorOlderThanTheRetention() {
    ChangeCursor old = new ChangeCursor(
        NOW.minus(Duration.ofDays(7)).minusNanos(1), "e-1");

    assertEquals(TaskError.Code.CHANGES_CURSOR_EXPIRED,
        refusal(Optional.of(old.encode())));
    assertTrue(readings.isEmpty());
  }

  @Test
  void refusesACursorItCannotRead() {
    assertEquals(TaskError.Code.INVALID_INPUT, refusal(Optional.of("%%%")));
    assertEquals(TaskError.Code.INVALID_INPUT,
        refusal(Optional.of(encoded("2026-12-15T11:00:00Z"))));
    assertEquals(TaskError.Code.INVALID_INPUT,
        refusal(Optional.of(encoded("yesterday#e-1"))));
    assertTrue(readings.isEmpty());
  }

  @Test
  void refusesWithoutTheReadPermission() {
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);

    assertEquals(TaskError.Code.FORBIDDEN, refusal(Optional.empty()));
    assertEquals(TaskError.Code.FORBIDDEN,
        refusal(Optional.of(LAST.encode())));
    assertTrue(readings.isEmpty());
  }

  @Test
  void refusesTheWorkspaceWhereThePersonHasNoPermission() {
    ListChanges.Command elsewhere = new ListChanges.Command(
        new WorkspaceId("w-2"), Optional.of(LAST.encode()));

    TaskError refused = assertThrows(TaskError.class,
        () -> listChanges.execute(elsewhere).await().atMost(PATIENCE));

    assertEquals(TaskError.Code.FORBIDDEN, refused.code());
    assertTrue(readings.isEmpty());
  }
}
