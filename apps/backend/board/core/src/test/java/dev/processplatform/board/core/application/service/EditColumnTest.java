package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRenamed;
import dev.processplatform.board.core.domain.model.Revision;

class EditColumnTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final EditColumn editColumn = new EditColumn(purchases.grants,
      purchases.boards, purchases.columns, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static EditColumn.Command rename(Revision expected,
      Optional<String> name) {
    return new EditColumn.Command(WORKSPACE, ID, DOING, expected, name,
        REQUEST);
  }

  @Test
  void renamesOverTheRevisionReadWithTheFact() {
    Column renamed = await(
        editColumn.execute(rename(SAVED, Optional.of(" Em revisão "))));

    assertEquals("Em revisão", renamed.name());
    assertEquals(SAVED.next(), renamed.revision());
    assertEquals(List.of(new ColumnRenamed(occurrence("c-doing"),
        "Em revisão")), purchases.log.facts());
  }

  @Test
  void savesNothingWithoutANameOrWithTheSameName() {
    await(editColumn.execute(rename(SAVED, Optional.empty())));
    Column same = await(editColumn.execute(rename(SAVED,
        Optional.of("Fazendo"))));

    assertEquals(SAVED, same.revision());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void refusesAStaleRevision() {
    assertFails(Code.PRECONDITION_FAILED, editColumn
        .execute(rename(new Revision(5), Optional.of("Em revisão"))));
  }
}
