package dev.playground.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.application.service.FollowDoneChildren;
import dev.playground.board.core.application.service.Reaction;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Checklist;
import dev.playground.board.core.domain.model.ChildCounts;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxFactsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String EVENT = "8f8c1a52-7c1e-4a6e-9a51-1c2f6c1f0a01";
  private static final Duration TIMEOUT = Duration.ofSeconds(1);

  private final FollowDoneChildren follow = mock(FollowDoneChildren.class);
  private final OutboxFacts facts = new OutboxFacts(follow, JSON);

  @BeforeEach
  void answerWithNothingToDo() {
    when(follow.execute(any())).thenReturn(Uni.createFrom().item(
        new Reaction(Reaction.Kind.NONE, Optional.empty(), Optional.empty())));
  }

  /** O item da outbox como o stream o entrega, com o corpo do fato. */
  private static ObjectNode outbox(String type, String body) {
    ObjectNode image = JSON.createObjectNode();
    text(image, "pk", "WS#w-1#OUTBOX#" + EVENT);
    text(image, "sk", "EVENT");
    text(image, "eventId", EVENT);
    text(image, "type", type);
    text(image, "workspaceId", "w-1");
    text(image, "aggregateId", "card-c");
    text(image, "correlationId", "correlation-9");
    text(image, "body", body);
    image.putObject("aggregateVersion").put("N", "4");
    return image;
  }

  private static void text(ObjectNode image, String attribute, String value) {
    image.putObject(attribute).put("S", value);
  }

  private static ChangeRecord inserted(JsonNode image) {
    return new ChangeRecord("100", "INSERT", image);
  }

  private static String moved(String from, String to) {
    return "{\"fromColumnId\":\"" + from + "\",\"toColumnId\":\"" + to
        + "\",\"position\":\"a1\"}";
  }

  private void apply(ChangeRecord record) {
    assertNull(facts.apply(record).await().atMost(TIMEOUT));
  }

  private FollowDoneChildren.Command sentCommand() {
    ArgumentCaptor<FollowDoneChildren.Command> sent = ArgumentCaptor
        .forClass(FollowDoneChildren.Command.class);
    verify(follow).execute(sent.capture());
    return sent.getValue();
  }

  private static CardView movedParent() {
    Card parent = new Card(new CardId("card-p"), new BoardId("b-1"),
        new ColumnId("c-done"), 1, Position.first(), "Mudança", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), Optional.empty(), List.of(),
        ChildCounts.none(), 0, new Revision(2));
    return new CardView(parent, "QD-1", List.of(), 0);
  }

  @Test
  void sendsTheChildThatChangedColumnToThePolicyWithTheFactCause() {
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));

    FollowDoneChildren.Command command = sentCommand();
    assertEquals(new WorkspaceId("w-1"), command.workspace());
    assertEquals(new CardId("card-c"), command.child());
    assertEquals(new IdempotencyKey(EVENT), command.cause());
    assertEquals("correlation-9", command.correlationId());
  }

  @Test
  void ignoresTheMoveInsideTheSameColumn() {
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-done", "c-done"))));

    verify(follow, never()).execute(any());
  }

  @Test
  void sendsTheArchivedCardThatWasChosenButNotItsDescendants() {
    apply(inserted(outbox(OutboxFacts.ARCHIVED,
        "{\"columnId\":\"c-todo\",\"with\":null}")));
    apply(inserted(outbox(OutboxFacts.ARCHIVED, "{\"columnId\":\"c-todo\","
        + "\"with\":{\"cardId\":\"card-r\",\"title\":\"Raiz\"}}")));
    apply(inserted(outbox(OutboxFacts.ARCHIVED, "{\"columnId\":\"c-todo\"}")));

    verify(follow, times(2)).execute(any());
  }

  @Test
  void ignoresWhatIsNotTheInsertOfAFactThePolicyFollows() {
    apply(inserted(outbox("card.created.v1", "{}")));
    apply(new ChangeRecord("101", "MODIFY",
        outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));
    ObjectNode card = outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"));
    text(card, "sk", "CARD");
    apply(inserted(card));
    ObjectNode activity = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    text(activity, "pk", "WS#w-1#CARD#card-c");
    apply(inserted(activity));
    ObjectNode untyped = outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"));
    untyped.remove("type");
    apply(inserted(untyped));
    apply(inserted(JSON.createObjectNode()));

    verify(follow, never()).execute(any());
  }

  @Test
  void discardsTheMalformedFact() {
    ObjectNode withoutEvent = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    withoutEvent.remove("eventId");
    apply(inserted(withoutEvent));
    ObjectNode blankCorrelation = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    text(blankCorrelation, "correlationId", " ");
    apply(inserted(blankCorrelation));
    apply(inserted(outbox(OutboxFacts.MOVED, "{not json")));
    ObjectNode invalidKey = outbox(OutboxFacts.MOVED,
        moved("c-doing", "c-done"));
    text(invalidKey, "eventId", "event with spaces");
    apply(inserted(invalidKey));

    verify(follow, never()).execute(any());
  }

  @Test
  void completesAfterThePolicyMovedOrWasRefused() {
    when(follow.execute(any())).thenReturn(
        Uni.createFrom().item(new Reaction(Reaction.Kind.MOVED,
            Optional.of(movedParent()), Optional.empty())),
        Uni.createFrom()
            .item(new Reaction(Reaction.Kind.REFUSED, Optional.empty(),
                Optional.of(BoardError.cardBlocked("bloqueado")))));

    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));
    apply(inserted(outbox(OutboxFacts.MOVED, moved("c-doing", "c-done"))));

    verify(follow, times(2)).execute(any());
  }

  @Test
  void failsTheRecordWhenThePolicyFails() {
    when(follow.execute(any())).thenReturn(
        Uni.createFrom().failure(BoardError.conflict("ocupado")));

    ChangeRecord record = inserted(
        outbox(OutboxFacts.MOVED, moved("c-doing", "c-done")));

    assertThrows(BoardError.class,
        () -> facts.apply(record).await().atMost(TIMEOUT));
  }

  @Test
  void requiresThePolicyAndTheReader() {
    assertThrows(NullPointerException.class,
        () -> new OutboxFacts(null, JSON));
    assertThrows(NullPointerException.class,
        () -> new OutboxFacts(follow, null));
  }
}
