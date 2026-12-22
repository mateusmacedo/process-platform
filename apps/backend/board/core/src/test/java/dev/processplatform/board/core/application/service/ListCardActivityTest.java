package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import io.smallrye.mutiny.Uni;

class ListCardActivityTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final CardActivity MOVED = new CardActivity("e-2",
      "card.moved.v1", "p-ana", NOW, "request-1", Optional.of("key-1"),
      "{\"fromColumnId\":\"c-todo\",\"toColumnId\":\"c-doing\"}");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final List<CardActivities.Listing> listings = new ArrayList<>();
  private final CardActivities activities = this::page;
  private final ListCardActivity listCardActivity = new ListCardActivity(
      purchases.grants, purchases.cards, activities);

  private Uni<CardActivities.Results> page(WorkspaceId workspace,
      CardActivities.Listing listing) {
    listings.add(listing);
    return Uni.createFrom()
        .item(new CardActivities.Results(List.of(MOVED), "next"));
  }

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private CardActivities.Results list(WorkspaceId workspace, String cursor) {
    return await(listCardActivity
        .execute(new ListCardActivity.Command(workspace, COFFEE, cursor)));
  }

  @Test
  void listsAPageOfTheHistoryWithTheCursorAndTheSizeOfThePage() {
    CardActivities.Results page = list(WORKSPACE, "cursor-1");

    assertEquals(List.of(MOVED), page.entries());
    assertEquals("next", page.nextCursor());
    assertEquals(List.of(new CardActivities.Listing(COFFEE, "cursor-1",
        ListCardActivity.PAGE_SIZE)), listings);
    assertEquals(20, ListCardActivity.PAGE_SIZE);
  }

  @Test
  void listsTheHistoryOfTheArchivedCard() {
    Card read = purchases.cards.get(WORKSPACE, COFFEE);
    Authorship by = new Authorship(WORKSPACE, Actor.of(FixedGrants.ANA), NOW);
    purchases.cards.put(WORKSPACE,
        CardArchiving.archiveWith(read, read, by).state());

    assertEquals(List.of(MOVED), list(WORKSPACE, null).entries());
  }

  @Test
  void answersNotFoundForTheCardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.READ);

    assertFails(Code.NOT_FOUND, listCardActivity.execute(
        new ListCardActivity.Command(OTHER_WORKSPACE, COFFEE, null)));
    assertTrue(listings.isEmpty());
  }

  @Test
  void refusesWithoutTheReadPermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN, listCardActivity.execute(
        new ListCardActivity.Command(WORKSPACE, COFFEE, null)));
    assertTrue(listings.isEmpty());
  }
}
