package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.model.WriteSubject;
import io.smallrye.mutiny.Uni;

/** Quando a repetição da gravação vira uma disputa contada, e quando não. */
class WriteAttemptsTest {

  private static final WriteSubject SUBJECT = WriteSubject.ofCard(WORKSPACE,
      new CardId("card-1"));
  private static final String BUSY = "O cartão está disputado.";

  private final List<WriteDispute> disputes = new ArrayList<>();
  private int attempts;

  /** A gravação que perde a disputa nas primeiras vezes e depois vale. */
  private Uni<String> losing(int times) {
    return WriteAttempts.retrying(disputes::add, SUBJECT, () -> {
      attempts++;
      if (attempts <= times) {
        return WriteAttempts.stale(Uni.createFrom()
            .failure(BoardError.preconditionFailed("mudou")));
      }
      return Uni.createFrom().item("gravado");
    }, BUSY);
  }

  @Test
  void countsNothingWhenTheFirstWriteIsAccepted() {
    assertEquals("gravado", await(losing(0)));

    assertEquals(List.of(), disputes);
  }

  @Test
  void countsOnceTheWriteAcceptedAfterRepeating() {
    assertEquals("gravado", await(losing(2)));

    assertEquals(List.of(new WriteDispute(SUBJECT, 3, false)), disputes);
  }

  @Test
  void countsTheLastAttemptAsGivingUp() {
    assertFails(Code.CONFLICT, losing(WriteAttempts.ATTEMPTS));

    assertEquals(List.of(new WriteDispute(SUBJECT, WriteAttempts.ATTEMPTS,
        true)), disputes);
  }

  @Test
  void countsTheRepetitionThatEndedInAnotherRefusalWithoutGivingUp() {
    Uni<String> refused = WriteAttempts.retrying(disputes::add, SUBJECT,
        () -> {
          attempts++;
          if (attempts == 1) {
            return WriteAttempts.stale(Uni.createFrom()
                .failure(BoardError.preconditionFailed("mudou")));
          }
          return Uni.createFrom().failure(BoardError.notFound("saiu"));
        }, BUSY);

    assertFails(Code.NOT_FOUND, refused);
    assertEquals(List.of(new WriteDispute(SUBJECT, 2, false)), disputes);
  }

  @Test
  void countsNothingWhenTheFirstAttemptIsRefusedByAnotherReason() {
    assertFails(Code.PRECONDITION_FAILED,
        WriteAttempts.retrying(disputes::add, SUBJECT,
            () -> Uni.createFrom()
                .failure(BoardError.preconditionFailed("If-Match antigo")),
            BUSY));

    assertEquals(List.of(), disputes);
  }

  @Test
  void countsTheAttemptsOfEachExecutionApart() {
    Uni<String> write = losing(1);
    await(write);

    await(write);

    assertEquals(List.of(new WriteDispute(SUBJECT, 2, false)), disputes);
  }
}
