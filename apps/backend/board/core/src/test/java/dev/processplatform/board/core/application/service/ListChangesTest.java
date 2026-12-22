package dev.processplatform.board.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.ChangeScope;
import dev.processplatform.board.core.domain.model.ResourceChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Changes;
import io.smallrye.mutiny.Uni;

class ListChangesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final ResourceChange CHANGED = new ResourceChange(
      "card", "x-1", 4,
      new ChangeScope(Optional.of("b-1"), Optional.of("c-1"),
          Optional.empty(), Optional.empty()),
      "card.moved.v1", Instant.parse("2026-12-15T11:59:30Z"));
  private static final Changes.Page PAGE = new Changes.Page(List.of(CHANGED),
      "cursor-2", true);

  private record Reading(WorkspaceId workspace, Optional<String> after) {
  }

  private final FixedGrants grants = new FixedGrants().allow(WORKSPACE,
      BoardPermission.READ);
  private final List<Reading> readings = new ArrayList<>();
  private final Changes changes = (workspace, after) -> {
    readings.add(new Reading(workspace, after));
    return Uni.createFrom().item(PAGE);
  };
  private final ListChanges listChanges = new ListChanges(grants, changes);

  private Changes.Page list(ListChanges.Command command) {
    return listChanges.execute(command).await().atMost(PATIENCE);
  }

  private BoardError.Code refusal(ListChanges.Command command) {
    return assertThrows(BoardError.class, () -> list(command)).code();
  }

  @Test
  void answersThePageTheLogGivesAfterTheCursor() {
    Changes.Page page = list(
        new ListChanges.Command(WORKSPACE, Optional.of("cursor-1")));

    assertEquals(PAGE, page);
    assertEquals(List.of(new Reading(WORKSPACE, Optional.of("cursor-1"))),
        readings);
  }

  @Test
  void asksTheLogForTheCurrentPositionWithoutACursor() {
    list(new ListChanges.Command(WORKSPACE, Optional.empty()));

    assertEquals(List.of(new Reading(WORKSPACE, Optional.empty())),
        readings);
  }

  @Test
  void refusesWithoutTheReadPermission() {
    grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertEquals(BoardError.Code.FORBIDDEN,
        refusal(new ListChanges.Command(WORKSPACE, Optional.empty())));
    assertEquals(BoardError.Code.FORBIDDEN, refusal(
        new ListChanges.Command(WORKSPACE, Optional.of("cursor-1"))));
    assertTrue(readings.isEmpty());
  }

  @Test
  void refusesTheWorkspaceWhereThePersonHasNoPermission() {
    ListChanges.Command elsewhere = new ListChanges.Command(
        new WorkspaceId("w-2"), Optional.of("cursor-1"));

    assertEquals(BoardError.Code.FORBIDDEN, refusal(elsewhere));
    assertTrue(readings.isEmpty());
  }
}
