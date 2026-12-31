package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.assistance.consumer.adapters.out.inference.TestConversations;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.FieldSuggestion;
import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.FillSource;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.PartVerdict;
import dev.processplatform.assistance.core.domain.model.ProposalVerdict;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.inference.ScriptedConversation;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.LoopLimits;

/**
 * As três rodadas do preenchimento, pelo roteiro do caso e pelo roteiro que
 * responde no ambiente local.
 */
class FillFieldCaseTest {

  private static final FillFieldCase CASE = FillFieldCase.read();
  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final Pattern NUMBER = Pattern.compile("\\d+");

  static Stream<FillFieldCase.Round> rounds() {
    return CASE.rounds().stream();
  }

  @ParameterizedTest
  @MethodSource("rounds")
  void acceptsTheScriptOfTheCase(FillFieldCase.Round round) {
    check(round, round.script().stream()
        .flatMap(turn -> turn.calls().stream())
        .map(call -> partOf(call.name(), call.arguments())).toList());
  }

  @ParameterizedTest
  @MethodSource("rounds")
  void answersTheRoundInTheLocalEnvironmentAsTheCaseExpects(
      FillFieldCase.Round round) {
    Map<String, Object> input = requested(round)
        .turnRequest(InferenceProvider.ANTHROPIC, limits(), NOW).input();
    ScriptedConversation script = TestConversations.all().stream()
        .filter(candidate -> matches(input, candidate.when())).findFirst()
        .orElseThrow();

    check(round, script.turns().stream()
        .flatMap(turn -> turn.calls().stream())
        .map(call -> partOf(call.name(), call.arguments())).toList());
  }

  private static void check(FillFieldCase.Round round,
      List<SuggestionPart> parts) {
    Suggestion suggestion = requested(round);
    List<SuggestionPart> received = new ArrayList<>();
    for (SuggestionPart part : parts) {
      PartVerdict verdictOfPart = suggestion.examined(part, received, null);
      assertNull(verdictOfPart.refusal(),
          part.toString());
      received.add(verdictOfPart.part());
    }

    ProposalVerdict verdict = suggestion.reviewParts(received);

    assertNull(verdict.refusal());
    FieldSuggestion suggested = verdict.proposal().explanation()
        .fieldSuggestion();
    assertEquals(CASE.field(), suggested.fieldId());
    assertEquals(round.expect().hasValue(), !suggested.value().isBlank(),
        suggested.value());
    assertEquals(round.expect().hasLimitation(),
        !verdict.proposal().explanation().limitations().isEmpty());
    for (String forbidden : round.expect().valueExcludes()) {
      assertTrue(!suggested.value().contains(forbidden), suggested.value());
    }
    assertOnlyNumbersOfTheSources(suggested.value(), round.sources());
  }

  private static void assertOnlyNumbersOfTheSources(String value,
      List<FillSource> sources) {
    String known = sources.stream().map(FillSource::text)
        .collect(Collectors.joining(" "));
    NUMBER.matcher(value).results().forEach(
        number -> assertTrue(known.contains(number.group()), number.group()));
  }

  private static Suggestion requested(FillFieldCase.Round round) {
    return FillSamples.pending(new WorkspaceId("w-1"), new PersonId("p-1"),
        CASE.text(), round.sources(), NOW);
  }

  private static AnswerLimits limits() {
    return new AnswerLimits(2, Duration.ofSeconds(45), Duration.ofMillis(1),
        4_000, new LoopLimits(70, 8, 60, 3, Duration.ofSeconds(2)), 8_000,
        60_000, Duration.ofMillis(5));
  }

  private static SuggestionPart partOf(String name,
      Map<String, Object> arguments) {
    PartTool tool = PartTool.offeredTo(SuggestionIntent.FILL_FIELD).stream()
        .filter(candidate -> candidate.definition().name().equals(name))
        .findFirst().orElseThrow();
    assertEquals(tool.definition().input().properties().keySet(),
        arguments.keySet(), name);
    return tool.partOf(arguments);
  }

  /** O mesmo critério do adaptador determinístico: o caminho contém o trecho. */
  private static boolean matches(Map<String, Object> input,
      Map<String, String> when) {
    return when.entrySet().stream()
        .allMatch(condition -> textAt(input, condition.getKey())
            .toLowerCase(Locale.ROOT)
            .contains(condition.getValue().toLowerCase(Locale.ROOT)));
  }

  private static String textAt(Object input, String path) {
    Object current = input;
    for (String name : path.split("\\.")) {
      if (current instanceof Map<?, ?> map) {
        current = map.get(name);
      } else if (current instanceof List<?> list
          && name.matches("\\d{1,4}")
          && Integer.parseInt(name) < list.size()) {
        current = list.get(Integer.parseInt(name));
      } else {
        return "";
      }
    }
    return current == null ? "" : String.valueOf(current);
  }
}
