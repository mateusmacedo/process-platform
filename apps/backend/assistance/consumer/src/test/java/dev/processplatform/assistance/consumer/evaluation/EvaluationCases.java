package dev.processplatform.assistance.consumer.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Os casos de avaliação: um arquivo por caso, mais as rodadas dos dois casos de
 * referência, que têm formato próprio.
 */
final class EvaluationCases {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Set<String> REFERENCE_FILES = Set.of("D-01.json",
      "F-01.json");

  private EvaluationCases() {
  }

  static List<EvaluationCase> all() {
    List<EvaluationCase> cases = new ArrayList<>(describeRounds());
    cases.addAll(fillRounds());
    cases.addAll(singleCases());
    cases.sort(Comparator.comparing(EvaluationCase::id));
    return List.copyOf(cases);
  }

  private static List<EvaluationCase> singleCases() {
    try (Stream<Path> files = Files.list(folder())) {
      return files
          .filter(file -> !REFERENCE_FILES
              .contains(file.getFileName().toString()))
          .map(EvaluationCases::read).toList();
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static Path folder() {
    try {
      return Path.of(
          EvaluationCases.class.getResource("/evaluation/cases").toURI());
    } catch (URISyntaxException unreadable) {
      throw new IllegalStateException("casos de avaliação ilegíveis");
    }
  }

  private static EvaluationCase read(Path file) {
    try {
      return JSON.readValue(file.toFile(), EvaluationCase.class);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  private static List<EvaluationCase> describeRounds() {
    DescribeProcessCase reference = DescribeProcessCase.read();
    return reference.rounds().stream()
        .map(round -> new EvaluationCase(reference.id() + "/" + round.id(),
            reference.intent(), reference.design(), reference.text(), null,
            round.answers().stream()
                .map(given -> new EvaluationCase.Given(given.question(),
                    given.answer()))
                .toList(),
            null, List.of(),
            round.script().stream()
                .map(turn -> new EvaluationCase.Turn(turn.calls().stream()
                    .map(call -> new EvaluationCase.Call(call.name(),
                        call.arguments()))
                    .toList(), ""))
                .toList(),
            expectationOf(round.expect())))
        .toList();
  }

  private static EvaluationCase.Expectation expectationOf(
      DescribeProcessCase.Expectation expected) {
    return new EvaluationCase.Expectation(expected.status(),
        expected.stepKinds(),
        expected.operations().stream()
            .map(operation -> new EvaluationCase.Operation(operation.type(),
                operation.matches()))
            .toList(),
        List.of(), false, expected.minQuestions(), expected.maxQuestions(),
        expected.questionContains(), expected.questionExcludes(),
        expected.understandingContains(), List.of(), false, null, null,
        List.of());
  }

  private static List<EvaluationCase> fillRounds() {
    FillFieldCase reference = FillFieldCase.read();
    return reference.rounds().stream()
        .map(round -> new EvaluationCase(reference.id() + "/" + round.id(),
            reference.intent(), null, reference.text(), null, List.of(),
            reference.field(), round.sources(),
            round.script().stream()
                .map(turn -> new EvaluationCase.Turn(turn.calls().stream()
                    .map(call -> new EvaluationCase.Call(call.name(),
                        call.arguments()))
                    .toList(), ""))
                .toList(),
            fillExpectation(round.expect())))
        .toList();
  }

  private static EvaluationCase.Expectation fillExpectation(
      FillFieldCase.Expectation expected) {
    return new EvaluationCase.Expectation("accepted", null, List.of(),
        List.of(),
        true, 0, 0, List.of(), List.of(), List.of(), List.of(), false,
        expected.hasValue(), expected.hasLimitation(),
        expected.valueExcludes());
  }
}
