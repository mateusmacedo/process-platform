package dev.processplatform.inference;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Responde as voltas com os roteiros do serviço, sem modelo nem rede (ADR
 * 0065).
 *
 * <p>
 * NOTE: vale o primeiro roteiro que serve à entrada, e a volta é a da posição
 * do tamanho do histórico, para a nova tentativa continuar de onde parou.
 * Depois da última, o modelo termina sem chamadas; sem roteiro, recusa.
 */
public final class DeterministicTurnInference implements TurnInference {

  public static final String MODEL_VERSION = "deterministic";

  private static final InferenceUsage NO_COST = new InferenceUsage(
      MODEL_VERSION, 0, 0, 0);

  private final List<ScriptedConversation> conversations;
  private final long turnCeilingMicros;

  public DeterministicTurnInference(List<ScriptedConversation> conversations,
      long turnCeilingMicros) {
    this.conversations = List.copyOf(conversations);
    this.turnCeilingMicros = turnCeilingMicros;
  }

  @Override
  public Multi<InferenceEvent> turn(TurnRequest request) {
    for (ScriptedConversation conversation : conversations) {
      if (InputPath.matches(request.input(), conversation.when())) {
        return follow(conversation, request.history());
      }
    }
    return onlyEnd(TurnStatus.REFUSED);
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    return turnCeilingMicros;
  }

  private static Multi<InferenceEvent> follow(
      ScriptedConversation conversation, List<PastTurn> history) {
    int position = history.size();
    if (position >= conversation.turns().size()) {
      return onlyEnd(TurnStatus.COMPLETED);
    }
    ScriptedTurn turn = conversation.turns().get(position);
    return paced(eventsOf(turn, history), turn.pause());
  }

  private static Multi<InferenceEvent> onlyEnd(TurnStatus status) {
    return Multi.createFrom()
        .<InferenceEvent>item(new TurnEnded(status, NO_COST, Duration.ZERO));
  }

  private static List<InferenceEvent> eventsOf(ScriptedTurn turn,
      List<PastTurn> history) {
    List<InferenceEvent> events = new ArrayList<>();
    if (wasRead(turn.afterReading(), history)) {
      for (ScriptedCall call : turn.calls()) {
        String callId = "call-" + (history.size() + 1) + "-"
            + (events.size() + 1);
        events.add(new ToolRequested(
            new ToolCall(callId, call.name(), call.arguments())));
      }
    }
    events.add(new TurnEnded(turn.status(), turn.usage(), Duration.ZERO));
    return events;
  }

  private static boolean wasRead(String expected, List<PastTurn> history) {
    if (expected.isEmpty()) {
      return true;
    }
    return history.stream()
        .flatMap(turn -> turn.exchanges().stream())
        .map(exchange -> String.valueOf(exchange.result().value()))
        .anyMatch(read -> lower(read).contains(lower(expected)));
  }

  private static Multi<InferenceEvent> paced(List<InferenceEvent> events,
      Duration pause) {
    Multi<InferenceEvent> answered = Multi.createFrom().iterable(events);
    if (pause.isZero()) {
      return answered;
    }
    return answered.onItem().transformToUniAndConcatenate(
        event -> Uni.createFrom().item(event).onItem().delayIt().by(pause));
  }

  private static String lower(String text) {
    return text.toLowerCase(Locale.ROOT);
  }
}
