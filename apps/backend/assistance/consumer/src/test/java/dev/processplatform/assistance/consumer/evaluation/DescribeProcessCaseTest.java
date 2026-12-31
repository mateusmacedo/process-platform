package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.assistance.consumer.adapters.out.inference.TestConversations;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.GivenAnswer;
import dev.processplatform.assistance.core.domain.model.PartKind;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.PartVerdict;
import dev.processplatform.assistance.core.domain.model.ProposalVerdict;
import dev.processplatform.assistance.core.domain.model.RequestLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.ScriptedConversation;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.process.graph.domain.model.Graph;

/**
 * As quatro rodadas do exemplo de referência, pelo roteiro do caso e pelo
 * roteiro que responde no ambiente local.
 */
class DescribeProcessCaseTest {

  private static final DescribeProcessCase CASE = DescribeProcessCase.read();
  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  static Stream<DescribeProcessCase.Round> rounds() {
    return CASE.rounds().stream();
  }

  @ParameterizedTest
  @MethodSource("rounds")
  void acceptsTheScriptOfTheCase(DescribeProcessCase.Round round) {
    check(round, round.script().stream()
        .flatMap(turn -> turn.calls().stream())
        .map(call -> partOf(call.name(), completed(call))).toList());
  }

  @ParameterizedTest
  @MethodSource("rounds")
  void answersTheRoundInTheLocalEnvironmentAsTheCaseExpects(
      DescribeProcessCase.Round round) {
    Map<String, Object> input = requested(round)
        .turnRequest(InferenceProvider.ANTHROPIC, limits(), NOW).input();
    ScriptedConversation script = TestConversations.all().stream()
        .filter(candidate -> matches(input, candidate.when())).findFirst()
        .orElseThrow();

    check(round, script.turns().stream()
        .flatMap(turn -> turn.calls().stream())
        .map(call -> partOf(call.name(), call.arguments())).toList());
  }

  @Test
  void asksWhereARefusalGoesBeforeDrawingWhenTheAnswerWasAThousand() {
    assertTrue(questionsOf("1", "2").anyMatch(
        question -> question.contains("recus")));
  }

  @Test
  void asksWhereARefusalGoesBeforeDrawingWhenTheAnswerWasAboveAThousand() {
    assertTrue(questionsOf("1", "2-above").anyMatch(
        question -> question.contains("recus")));
  }

  private static Stream<String> questionsOf(String... rounds) {
    return CASE.rounds().stream()
        .filter(round -> List.of(rounds).contains(round.id()))
        .flatMap(round -> round.script().stream())
        .flatMap(turn -> turn.calls().stream())
        .filter(call -> call.name().equals("ask_question"))
        .map(call -> String.valueOf(call.arguments().get("question")));
  }

  /** Cada parte passa como no laço, e depois o conjunto inteiro. */
  private static void check(DescribeProcessCase.Round round,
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
    DescribeProcessCase.Expectation expected = round.expect();
    List<Map<?, ?>> operations = ((List<?>) verdict.proposal().toValues()
        .get("operations")).stream().<Map<?, ?>>map(Map.class::cast)
        .toList();
    assertEquals(expected.stepKinds(),
        operations.stream()
            .filter(operation -> "addStep".equals(operation.get("type")))
            .map(operation -> String.valueOf(operation.get("kind"))).sorted()
            .toList());
    for (DescribeProcessCase.Operation wanted : expected.operations()) {
      assertTrue(operations.stream().anyMatch(
          operation -> wanted.type().equals(operation.get("type"))
              && operation.entrySet().containsAll(wanted.matches().entrySet())),
          wanted + " em " + operations);
    }
    checkQuestions(expected, received);
    for (String said : expected.understandingContains()) {
      assertTrue(received.stream()
          .anyMatch(part -> part.understanding().contains(said)), said);
    }
  }

  private static void checkQuestions(DescribeProcessCase.Expectation expected,
      List<SuggestionPart> received) {
    List<String> questions = received.stream()
        .filter(part -> part.kind() == PartKind.QUESTION)
        .map(part -> part.question().question()).toList();
    assertTrue(questions.size() >= expected.minQuestions()
        && questions.size() <= expected.maxQuestions(), questions.toString());
    for (String said : expected.questionContains()) {
      assertTrue(questions.stream().anyMatch(one -> one.contains(said)),
          said + " em " + questions);
    }
    for (String unsaid : expected.questionExcludes()) {
      assertTrue(questions.stream().noneMatch(one -> one.contains(unsaid)),
          unsaid + " em " + questions);
    }
  }

  private static Suggestion requested(DescribeProcessCase.Round round) {
    WorkspaceId workspace = new WorkspaceId("w-1");
    PersonId person = new PersonId("p-1");
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, person,
            new IdempotencyKey("chave-do-pedido-1")),
        workspace, person, "hash-1");
    SuggestionRequest request = new SuggestionRequest(
        SuggestionIntent.DESCRIBE_PROCESS, CASE.text(),
        round.answers().stream()
            .map(given -> new GivenAnswer(given.question(), given.answer()))
            .toList(),
        new SuggestionBase("processo-1", 1, 0, List.of()),
        SuggestionSelection.nothing());
    Duration minute = Duration.ofMinutes(1);
    return Suggestion.requested(origin, request, Graph.empty(),
        new RequestLimits(4_000, 100_000, minute, minute), NOW);
  }

  private static AnswerLimits limits() {
    return new AnswerLimits(2, Duration.ofSeconds(45), Duration.ofMillis(1),
        4_000, new LoopLimits(70, 8, 60, 3, Duration.ofSeconds(2)), 8_000,
        60_000, Duration.ofMillis(5));
  }

  private static SuggestionPart partOf(String name,
      Map<String, Object> arguments) {
    PartTool tool = toolNamed(name);
    assertEquals(tool.definition().input().properties().keySet(),
        arguments.keySet(), name);
    return tool.partOf(arguments);
  }

  private static PartTool toolNamed(String name) {
    return PartTool.offeredTo(SuggestionIntent.DESCRIBE_PROCESS).stream()
        .filter(tool -> tool.definition().name().equals(name)).findFirst()
        .orElseThrow();
  }

  private static Map<String, Object> completed(DescribeProcessCase.Call call) {
    Map<String, Object> arguments = new LinkedHashMap<>();
    toolNamed(call.name()).definition().input().properties().keySet()
        .forEach(name -> arguments.put(name, blank(name)));
    arguments.putAll(call.arguments());
    return arguments;
  }

  private static Object blank(String name) {
    return switch (name) {
      case "required" -> false;
      case "options" -> List.of();
      default -> "";
    };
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
