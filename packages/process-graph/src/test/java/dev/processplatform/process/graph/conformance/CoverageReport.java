package dev.processplatform.process.graph.conformance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class CoverageReport {

  private static final Path FILE = Path.of("build", "reports",
      "conformance", "coverage.md");
  private static final String HEADER = """
      # Cobertura da conformidade BPMN 2.0

      Requisitos de semântica do índice `conformance/requirements.tsv` com caso
      no interpretador puro.

      """;
  private static final String TABLE_HEADER = """
      | Parte | Com caso | Sem caso | Total |
      | ----- | -------: | -------: | ----: |
      """;

  private CoverageReport() {
  }

  static void write(List<SpecRequirement> requirements,
      List<ConformanceCase> cases, Map<String, String> withoutCase)
      throws IOException {
    Files.createDirectories(FILE.getParent());
    Files.writeString(FILE, render(requirements, cases, withoutCase));
  }

  private static String render(List<SpecRequirement> requirements,
      List<ConformanceCase> cases, Map<String, String> withoutCase) {
    Map<String, List<ConformanceCase>> byRequirement = cases.stream()
        .collect(Collectors.groupingBy(ConformanceCase::requirementId));
    Map<String, List<SpecRequirement>> byPart = requirements.stream()
        .collect(Collectors.groupingBy(SpecRequirement::part,
            LinkedHashMap::new, Collectors.toList()));
    StringBuilder report = new StringBuilder(HEADER);
    appendTotals(report, byPart, byRequirement);
    appendCovered(report, byPart, byRequirement);
    appendUncovered(report, byPart, byRequirement);
    appendWithoutCase(report, requirements, withoutCase);
    return report.toString();
  }

  private static void appendTotals(StringBuilder report,
      Map<String, List<SpecRequirement>> byPart,
      Map<String, List<ConformanceCase>> byRequirement) {
    report.append(TABLE_HEADER);
    int allCovered = 0;
    int allListed = 0;
    for (Map.Entry<String, List<SpecRequirement>> part : byPart.entrySet()) {
      int covered = coveredOf(part.getValue(), byRequirement).size();
      int listed = part.getValue().size();
      appendRow(report, part.getKey(), covered, listed);
      allCovered += covered;
      allListed += listed;
    }
    appendRow(report, "Total", allCovered, allListed);
  }

  private static void appendRow(StringBuilder report, String name,
      int covered, int listed) {
    report.append("| ").append(name)
        .append(" | ").append(covered)
        .append(" | ").append(listed - covered)
        .append(" | ").append(listed)
        .append(" |\n");
  }

  private static void appendCovered(StringBuilder report,
      Map<String, List<SpecRequirement>> byPart,
      Map<String, List<ConformanceCase>> byRequirement) {
    report.append("\n## Requisitos com caso\n");
    for (Map.Entry<String, List<SpecRequirement>> part : byPart.entrySet()) {
      List<SpecRequirement> covered = coveredOf(part.getValue(),
          byRequirement);
      if (covered.isEmpty()) {
        continue;
      }
      report.append("\n### ").append(part.getKey()).append("\n\n");
      for (SpecRequirement requirement : covered) {
        for (ConformanceCase one : byRequirement.get(requirement.id())) {
          appendItem(report, requirement.id(), one.title());
        }
      }
    }
  }

  private static void appendUncovered(StringBuilder report,
      Map<String, List<SpecRequirement>> byPart,
      Map<String, List<ConformanceCase>> byRequirement) {
    report.append("\n## Requisitos sem caso\n");
    for (Map.Entry<String, List<SpecRequirement>> part : byPart.entrySet()) {
      List<String> uncovered = part.getValue().stream()
          .map(SpecRequirement::id)
          .filter(id -> !byRequirement.containsKey(id))
          .toList();
      if (uncovered.isEmpty()) {
        continue;
      }
      report.append("\n### ").append(part.getKey()).append("\n\n`")
          .append(String.join("`, `", uncovered)).append("`\n");
    }
  }

  private static void appendWithoutCase(StringBuilder report,
      List<SpecRequirement> requirements, Map<String, String> withoutCase) {
    report.append("\n## Atendidos pela plataforma e sem caso aqui\n\n");
    for (SpecRequirement requirement : requirements) {
      String reason = withoutCase.get(requirement.id());
      if (reason != null) {
        appendItem(report, requirement.id(), reason);
      }
    }
  }

  private static void appendItem(StringBuilder report, String id,
      String text) {
    report.append("- `").append(id).append("`: ").append(text).append('\n');
  }

  private static List<SpecRequirement> coveredOf(
      List<SpecRequirement> requirements,
      Map<String, List<ConformanceCase>> byRequirement) {
    return requirements.stream()
        .filter(requirement -> byRequirement.containsKey(requirement.id()))
        .toList();
  }
}
