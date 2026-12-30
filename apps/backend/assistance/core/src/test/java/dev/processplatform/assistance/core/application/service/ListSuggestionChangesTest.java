package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionChange;
import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.port.out.ChangedSuggestions;
import io.smallrye.mutiny.Uni;

class ListSuggestionChangesTest {

  private static final SuggestionChange MINE = change("mine", FakeGrants.ANA,
      SuggestionIntent.EDIT_BRANCH);
  private static final SuggestionChange OTHERS_EDIT = change("edit",
      FakeGrants.BRUNO, SuggestionIntent.EDIT_BRANCH);
  private static final SuggestionChange OTHERS_DESCRIPTION = change(
      "description", FakeGrants.BRUNO, SuggestionIntent.DESCRIBE_PROCESS);

  private final Scenario scenario = new Scenario();
  private final List<Optional<String>> asked = new ArrayList<>();
  private final ChangedSuggestions changed = (workspace, cursor) -> {
    asked.add(cursor);
    return Uni.createFrom().item(new SuggestionChanges(
        List.of(MINE, OTHERS_EDIT, OTHERS_DESCRIPTION), "next", true));
  };

  @Test
  void showsOnlyTheirOwnChangesToWhoeverMayNotReadSuggestions() {
    assertEquals(List.of(MINE), list().changes());
  }

  @Test
  void showsTheChangesOfOthersOnlyForTheIntentionsThePersonMayUse() {
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.READ_SUGGESTIONS,
        AssistancePermission.UPDATE_PROCESSES);

    assertEquals(List.of(MINE, OTHERS_EDIT), list().changes());
  }

  @Test
  void hidesTheirOwnChangeFromWhoeverLostThePermissionOfTheIntent() {
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.READ_PROCESSES);

    assertEquals(List.of(), list().changes());
  }

  @Test
  void keepsTheCursorOfThePageEvenWhenNothingOfItIsShown() {
    scenario.grants.allow(Scenario.WORKSPACE).actAs(new PersonId("p-caio"));

    SuggestionChanges page = list();

    assertTrue(page.changes().isEmpty());
    assertEquals("next", page.cursor());
    assertTrue(page.hasMore());
    assertEquals(List.of(Optional.of("from")), asked);
  }

  private SuggestionChanges list() {
    return awaitResult(new ListSuggestionChanges(scenario.grants, changed)
        .execute(new ListSuggestionChanges.Command(Scenario.WORKSPACE,
            Optional.of("from"))));
  }

  private static SuggestionChange change(String id, PersonId person,
      SuggestionIntent intent) {
    return new SuggestionChange(new SuggestionId(id), person, intent, 1);
  }
}
