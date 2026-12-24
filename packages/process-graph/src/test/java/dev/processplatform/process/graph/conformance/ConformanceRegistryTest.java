package dev.processplatform.process.graph.conformance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class ConformanceRegistryTest {

  @Test
  void everyCasePointsToARequirementOfTheIndex() throws IOException {
    Set<String> known = knownIds();

    List<String> unknown = ConformanceCases.all().stream()
        .map(ConformanceCase::requirementId)
        .filter(id -> !known.contains(id))
        .toList();

    assertEquals(List.of(), unknown);
  }

  @Test
  void noRequirementHasTwoCasesWithTheSameTitle() {
    Set<String> seen = new HashSet<>();

    List<String> repeated = ConformanceCases.all().stream()
        .map(ConformanceCase::displayName)
        .filter(name -> !seen.add(name))
        .toList();

    assertEquals(List.of(), repeated);
  }

  @Test
  void theRequirementsLeftWithoutCaseExistAndHaveNone() throws IOException {
    Set<String> known = knownIds();
    Set<String> covered = ConformanceCases.all().stream()
        .map(ConformanceCase::requirementId)
        .collect(Collectors.toSet());

    List<String> wrong = ConformanceCases.withoutCase().keySet().stream()
        .filter(id -> !known.contains(id) || covered.contains(id))
        .toList();

    assertEquals(List.of(), wrong);
  }

  private static Set<String> knownIds() throws IOException {
    return SpecRequirement.index().stream()
        .map(SpecRequirement::id)
        .collect(Collectors.toSet());
  }
}
