package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.CommandContext;
import io.smallrye.mutiny.Uni;

class CreateCardFromIntegrationTest {

  private static final String INTEGRATION = "5c6d7e8f-9a0b-4c1d-8e2f-3a4b5c6d7e8f";
  private static final BoardId MISSING_BOARD = new BoardId("b-inexistente");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ReceiptedCards cards = new ReceiptedCards(purchases);
  private final AtomicInteger nextCard = new AtomicInteger();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private CreateCardFromIntegration useCase;

  @BeforeEach
  void wireTheUseCase() {
    useCase = new CreateCardFromIntegration(new CreateCard(purchases.grants,
        purchases.boards, purchases.columns, cards,
        new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
        () -> new CardId("card-" + nextCard.incrementAndGet()), CLOCK),
        new DeletedWorkspaces(closures, status));
  }

  @Test
  void createsTheCardInTheRequestedColumn() {
    Handling handling = run(command(ID, "pedido-1", "Novo contato", null));

    assertEquals(Handling.Kind.APPLIED, handling.kind());
    assertEquals(1, cards.created());
  }

  @Test
  void repeatsWithTheSameKeyWithoutCreatingAnotherCard() {
    long before = nextNumber();

    Handling first = run(command(ID, "pedido-2", "Novo contato", "Site"));
    Handling repeated = run(command(ID, "pedido-2", "Novo contato", "Site"));

    assertEquals(Handling.Kind.APPLIED, first.kind());
    assertEquals(Handling.Kind.APPLIED, repeated.kind());
    assertEquals(1, cards.created());
    assertEquals(before + 1, nextNumber());
  }

  @Test
  void refusesAKeyReusedWithAnotherBody() {
    run(command(ID, "pedido-3", "Novo contato", null));

    Handling reused = run(command(ID, "pedido-3", "Outro título", null));

    assertEquals(Handling.Kind.REFUSED, reused.kind());
    assertEquals(BoardError.Code.IDEMPOTENCY_KEY_REUSED.value(),
        reused.detail());
  }

  @Test
  void refusesAMissingBoard() {
    Handling handling = run(command(MISSING_BOARD, "pedido-4", "Título", null));

    assertEquals(Handling.Kind.REFUSED, handling.kind());
    assertEquals(BoardError.Code.NOT_FOUND.value(), handling.detail());
  }

  @Test
  void refusesABlankTitle() {
    Handling handling = run(command(ID, "pedido-5", "   ", null));

    assertEquals(Handling.Kind.REFUSED, handling.kind());
  }

  @Test
  void propagatesAFailureThatIsNotARefusal() {
    cards.failNextCreateWith(new IllegalStateException("banco"));

    var request = command(ID, "pedido-6", "Título", null);
    assertThrows(IllegalStateException.class, () -> run(request));
  }

  @Test
  void propagatesAConflictSoItIsRetried() {
    cards
        .failNextCreateWith(BoardError.conflict("outro pedido mudou o quadro"));

    CreateCardFromIntegration.Command command = command(ID, "pedido-7",
        "Título", null);
    assertThrows(BoardError.class, () -> run(command));
  }

  @Test
  void createsNoCardForAMarkedWorkspace() {
    await(
        closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
            "evt-9", CLOCK.instant())));

    Handling handling = run(command(ID, "pedido-8", "Título", null));

    assertEquals(Handling.refused("workspace_deleted"), handling);
    assertEquals(0, cards.created());
  }

  @Test
  void createsNoCardForAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    Handling handling = run(command(ID, "pedido-9", "Título", null));

    assertEquals(Handling.refused("workspace_deleted"), handling);
    assertEquals(0, cards.created());
  }

  @Test
  void failsSoTheQueueDeliversAgainWhenTheStatusIsNotAnswered() {
    status.unavailable();

    CreateCardFromIntegration.Command command = command(ID, "pedido-10",
        "Título", null);

    assertThrows(IllegalStateException.class, () -> run(command));
    assertEquals(0, cards.created());
  }

  private Handling run(CreateCardFromIntegration.Command command) {
    return await(useCase.execute(command));
  }

  private long nextNumber() {
    Board board = purchases.boards.get(WORKSPACE, ID);
    return board.nextNumber();
  }

  private static CreateCardFromIntegration.Command command(BoardId board,
      String senderKey, String title, String description) {
    return new CreateCardFromIntegration.Command(WORKSPACE, board, TODO,
        INTEGRATION, senderKey, title, description, "correlation-1");
  }

  /**
   * WHY: o adaptador real grava o recibo na mesma transação e devolve o cartão
   * já criado na repetição; a fixture em memória não tem recibo, então este
   * subtipo guarda o mesmo comportamento para o teste da idempotência.
   */
  private static final class ReceiptedCards extends InMemoryCards {

    private final Map<String, Card> receipts = new HashMap<>();
    private final Map<String, String> hashes = new HashMap<>();
    private int creations;
    private RuntimeException nextFailure;

    ReceiptedCards(PurchasesBoard purchases) {
      super(purchases.boards, purchases.columns, purchases.cardTypes,
          purchases.log);
    }

    void failNextCreateWith(RuntimeException failure) {
      nextFailure = failure;
    }

    int created() {
      return creations;
    }

    @Override
    public Uni<Card> create(NewCard creation, CommandContext context) {
      if (nextFailure != null) {
        RuntimeException failure = nextFailure;
        nextFailure = null;
        return Uni.createFrom().failure(failure);
      }
      String key = context.idempotencyKey().value();
      if (receipts.containsKey(key)) {
        return replay(key, context.requestHash());
      }
      creations++;
      return super.create(creation, context).invoke(card -> {
        receipts.put(key, card);
        hashes.put(key, context.requestHash());
      });
    }

    private Uni<Card> replay(String key, String requestHash) {
      if (!hashes.get(key).equals(requestHash)) {
        return Uni.createFrom().failure(BoardError
            .idempotencyKeyReused("a chave já foi usada com outro pedido"));
      }
      return Uni.createFrom().item(receipts.get(key));
    }
  }
}
