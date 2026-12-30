package dev.processplatform.inference;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.Function;

import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.OutputShape.ObjectOf;
import dev.processplatform.inference.domain.model.OutputShape.Text;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.InferenceTool;
import dev.processplatform.inference.domain.port.out.TurnGate;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.subscription.MultiEmitter;
import io.smallrye.mutiny.subscription.UniEmitter;

/** A porta da volta, o controle e as ferramentas falsas dos testes do laço. */
final class LoopFakes {

  static final Duration PATIENCE = Duration.ofSeconds(10);
  static final long CEILING = 700;
  static final String INSTRUCTIONS = "INSTRUCOES-FIXAS";
  static final Map<String, Object> INPUT = Map.of("text", "TEXTO-DA-PESSOA");
  static final LoopLimits LIMITS = new LoopLimits(10, 8, 60, 3,
      Duration.ofHours(1));

  private LoopFakes() {
  }

  static LoopLimits limits(int turns, int reads, int parts, int refusals) {
    return new LoopLimits(turns, reads, parts, refusals, Duration.ofHours(1));
  }

  static TurnRequest request(PastTurn... history) {
    return new TurnRequest(InferenceProvider.ANTHROPIC, INSTRUCTIONS, INPUT,
        List.of(), List.of(history), 1000, Duration.ofSeconds(45));
  }

  static Map<String, Object> id(String value) {
    return Map.of("id", value);
  }

  static ToolRequested requested(String callId, String name,
      Map<String, Object> arguments) {
    return new ToolRequested(new ToolCall(callId, name, arguments));
  }

  static InferenceUsage usage(long tokens, long costMicros) {
    return new InferenceUsage("fake", tokens, tokens, costMicros);
  }

  static TurnEnded ended(TurnStatus status, InferenceUsage usage) {
    return new TurnEnded(status, usage, Duration.ZERO);
  }

  static TurnEnded completed() {
    return ended(TurnStatus.COMPLETED, usage(1, 10));
  }

  /** Uma volta roteirizada: as chamadas e o fim bem-sucedido. */
  static List<InferenceEvent> turnWith(ToolRequested... calls) {
    List<InferenceEvent> events = new ArrayList<>(List.of(calls));
    events.add(completed());
    return events;
  }

  /**
   * Responde com as voltas roteirizadas ou, em modo manual, entrega o que o
   * teste emitir, na hora em que ele emitir.
   */
  static final class FakeInference implements TurnInference {

    final List<TurnRequest> requests = new ArrayList<>();
    final Deque<List<InferenceEvent>> scripted = new ArrayDeque<>();
    final List<String> journal;
    boolean manual;
    int cancellations;
    final CountDownLatch cancelled = new CountDownLatch(1);
    Multi<InferenceEvent> stream;
    private MultiEmitter<? super InferenceEvent> open;

    FakeInference(List<String> journal) {
      this.journal = journal;
    }

    @Override
    public Multi<InferenceEvent> turn(TurnRequest request) {
      return Multi.createFrom().deferred(() -> {
        requests.add(request);
        journal.add("turn " + (request.history().size() + 1));
        if (stream != null) {
          return stream.onCancellation().invoke(this::countCancellation);
        }
        if (manual) {
          return Multi.createFrom()
              .<InferenceEvent>emitter(emitter -> open = emitter)
              .onCancellation().invoke(this::countCancellation);
        }
        List<InferenceEvent> events = scripted.isEmpty()
            ? turnWith()
            : scripted.poll();
        return Multi.createFrom().iterable(events);
      });
    }

    @Override
    public long maxCostMicros(TurnRequest request) {
      return CEILING;
    }

    void emit(InferenceEvent event) {
      assertNotNull(open, "a volta não foi pedida ao modelo");
      open.emit(event);
      if (event instanceof TurnEnded) {
        open.complete();
      }
    }

    void emitWithoutClosing(InferenceEvent event) {
      assertNotNull(open, "a volta não foi pedida ao modelo");
      open.emit(event);
    }

    private void countCancellation() {
      cancellations++;
      cancelled.countDown();
    }

    void end() {
      assertNotNull(open, "a volta não foi pedida ao modelo");
      open.complete();
    }

    void breakOff(RuntimeException failure) {
      assertNotNull(open, "a volta não foi pedida ao modelo");
      open.fail(failure);
    }
  }

  static final class FakeGate implements TurnGate {

    final List<Integer> admittedTurns = new ArrayList<>();
    final List<Long> ceilings = new ArrayList<>();
    final List<String> askedCalls = new ArrayList<>();
    final List<Integer> settledTurns = new ArrayList<>();
    final List<TurnEnded> settled = new ArrayList<>();
    final List<String> journal;
    Function<Integer, Uni<Admission>> turnAdmission = turn -> admitted();
    Function<ToolCall, Uni<Admission>> callAdmission = call -> admitted();
    Function<Integer, Uni<Void>> settlement = turn -> Uni.createFrom()
        .voidItem();
    String stopped;
    private UniEmitter<? super Admission> stop;

    FakeGate(List<String> journal) {
      this.journal = journal;
    }

    static Uni<Admission> admitted() {
      return Uni.createFrom().item(Admission.admitted());
    }

    static Uni<Admission> denied(String reason) {
      return Uni.createFrom().item(Admission.denied(reason));
    }

    @Override
    public Uni<Admission> admitTurn(TurnRequest request, int turn,
        long maxCostMicros) {
      return Uni.createFrom().deferred(() -> {
        admittedTurns.add(turn);
        ceilings.add(maxCostMicros);
        journal.add("reserve " + turn);
        return turnAdmission.apply(turn);
      });
    }

    @Override
    public Uni<Admission> admitCall(ToolCall call) {
      return Uni.createFrom().deferred(() -> {
        askedCalls.add(call.callId());
        return callAdmission.apply(call);
      });
    }

    @Override
    public Uni<Void> turnEnded(int turn, TurnEnded ended) {
      return Uni.createFrom().deferred(() -> {
        settledTurns.add(turn);
        settled.add(ended);
        journal.add("settle " + turn);
        return settlement.apply(turn);
      });
    }

    @Override
    public Uni<Admission> interrupted() {
      if (stopped != null) {
        return denied(stopped);
      }
      return Uni.createFrom().emitter(emitter -> stop = emitter);
    }

    void interrupt(String reason) {
      assertNotNull(stop, "o laço não está ouvindo a interrupção");
      stop.complete(Admission.denied(reason));
    }
  }

  static final class FakeTool implements InferenceTool {

    final List<Map<String, Object>> calls = new ArrayList<>();
    final String name;
    final ToolKind kind;
    final List<String> journal;
    Function<Map<String, Object>, Uni<ToolResult>> answer = arguments -> Uni
        .createFrom().item(ToolResult.of(Map.of("ok", true)));

    FakeTool(String name, ToolKind kind, List<String> journal) {
      this.name = name;
      this.kind = kind;
      this.journal = journal;
    }

    @Override
    public ToolDefinition definition() {
      return new ToolDefinition(name, "ferramenta falsa", kind,
          new ObjectOf("argumentos",
              Map.of("id", new Text("o identificador"))));
    }

    @Override
    public Uni<ToolResult> call(Map<String, Object> arguments) {
      return Uni.createFrom().deferred(() -> {
        calls.add(arguments);
        journal.add("call " + name);
        return answer.apply(arguments);
      });
    }
  }

  /** O laço montado com uma ferramenta de leitura e uma de parte. */
  static final class Bench {

    final List<String> journal = new ArrayList<>();
    final FakeInference inference = new FakeInference(journal);
    final FakeGate gate = new FakeGate(journal);
    final FakeTool read = new FakeTool("read_step", ToolKind.READ, journal);
    final FakeTool part = new FakeTool("add_step", ToolKind.PART, journal);

    ToolLoop loop(LoopLimits limits) {
      return new ToolLoop(inference, List.of(read, part), gate, limits);
    }
  }
}
