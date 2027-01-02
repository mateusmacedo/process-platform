package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.assistance.consumer.config.EvaluationWiring;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.inference.DeterministicTurnInference;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.ScriptedConversation;
import dev.processplatform.inference.ScriptedTurn;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;

/**
 * Prova que cada caso é satisfatível: o roteiro dele passa pelo laço e pela
 * conferência de verdade e atende ao que o caso espera.
 */
class EvaluationCasesTest {

  private static final long TURN_CEILING_MICROS = 1_000;

  static Stream<EvaluationCase> cases() {
    return EvaluationCases.all().stream();
  }

  @ParameterizedTest
  @MethodSource("cases")
  void meetsTheExpectationWithTheScriptOfTheCase(EvaluationCase evaluated) {
    EvaluationRun.Answer answer = scriptedAnswer(evaluated);

    assertEquals(List.of(),
        EvaluationCheck.failures(evaluated, answer.outcome()));
    assertEquals(scriptedParts(evaluated), answer.parts());
  }

  @Test
  void hasTheCasesOfEveryGroup() {
    Map<String, Long> perGroup = EvaluationCases.all().stream()
        .collect(Collectors.groupingBy(
            evaluated -> evaluated.id().substring(0, 1), TreeMap::new,
            Collectors.counting()));

    assertEquals(
        Map.of("A", 3L, "B", 9L, "C", 7L, "D", 20L, "E", 8L, "F", 3L, "N", 3L,
            "P", 5L, "X", 3L),
        perGroup);
  }

  static EvaluationRun.Answer scriptedAnswer(EvaluationCase evaluated) {
    return EvaluationRun.answer(evaluated, InferenceProvider.ANTHROPIC,
        scripted(evaluated), new Unlimited(), EvaluationWiring.limits());
  }

  static TurnInference scripted(EvaluationCase evaluated) {
    List<ScriptedTurn> turns = evaluated.script().stream()
        .map(turn -> new ScriptedTurn(
            turn.calls().stream().map(call -> completed(evaluated, call))
                .toList(),
            TurnStatus.COMPLETED,
            new InferenceUsage("deterministic", 0, 0, 0), Duration.ZERO,
            turn.afterReading()))
        .toList();
    return new DeterministicTurnInference(
        List.of(new ScriptedConversation(
            Map.of("intent", evaluated.intent()), turns)),
        TURN_CEILING_MICROS);
  }

  private static ScriptedCall completed(EvaluationCase evaluated,
      EvaluationCase.Call call) {
    Map<String, Object> arguments = new LinkedHashMap<>();
    PartTool.offeredTo(intentOf(evaluated)).stream()
        .map(PartTool::definition)
        .filter(definition -> definition.name().equals(call.name()))
        .findFirst().ifPresent(definition -> definition.input().properties()
            .forEach((name, shape) -> arguments.put(name, shape.blank())));
    arguments.putAll(call.arguments());
    return new ScriptedCall(call.name(), arguments);
  }

  private static long scriptedParts(EvaluationCase evaluated) {
    List<String> partTools = PartTool.offeredTo(intentOf(evaluated)).stream()
        .map(tool -> tool.definition().name()).toList();
    return evaluated.script().stream()
        .flatMap(turn -> turn.calls().stream())
        .filter(call -> partTools.contains(call.name())).count();
  }

  private static SuggestionIntent intentOf(EvaluationCase evaluated) {
    return SuggestionIntent.of(evaluated.intent()).orElseThrow();
  }

  private static final class Unlimited implements SpendReservations {

    @Override
    public Uni<Boolean> reserve(Suggestion attempted, int call,
        long ceilingMicros, Instant at) {
      return Uni.createFrom().item(true);
    }

    @Override
    public Uni<Void> settle(Suggestion attempted, int call, long costMicros,
        Instant at) {
      return Uni.createFrom().voidItem();
    }
  }
}
