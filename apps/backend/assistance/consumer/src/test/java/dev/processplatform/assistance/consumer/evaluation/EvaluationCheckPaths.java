package dev.processplatform.assistance.consumer.evaluation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Percorre o desenho da resposta com um valor dado e compara as etapas por
 * onde o pedido passa.
 *
 * <p>
 * WHY: duas condições escritas ao contrário levam ao mesmo lugar, e comparar
 * operação por operação reprovaria uma delas.
 */
final class EvaluationCheckPaths {

  private static final int LONGEST_PATH = 60;
  private static final Set<String> WITHOUT_WORK = Set.of("start", "end",
      "decision", "merge");

  private final List<Map<String, Object>> operations;

  private EvaluationCheckPaths(List<Map<String, Object>> operations) {
    this.operations = operations;
  }

  static List<String> failures(List<EvaluationCase.Path> expected,
      List<Map<String, Object>> operations) {
    EvaluationCheckPaths design = new EvaluationCheckPaths(operations);
    List<String> failures = new ArrayList<>();
    for (EvaluationCase.Path wanted : expected) {
      design.compare(wanted, failures);
    }
    return failures;
  }

  private void compare(EvaluationCase.Path wanted, List<String> failures) {
    Optional<List<Map<String, Object>>> walked = walk(wanted);
    if (walked.isEmpty()) {
      failures.add(wanted.described() + ", o caminho não chega ao fim");
      return;
    }
    List<Map<String, Object>> steps = walked.get();
    List<String> kinds = steps.stream().map(step -> text(step, "kind"))
        .toList();
    List<String> wantedKinds = wanted.steps().stream()
        .map(EvaluationCase.Step::kind).toList();
    if (!wantedKinds.equals(kinds)) {
      failures.add(wanted.described() + ", as etapas são " + kinds
          + " no lugar de " + wantedKinds);
      return;
    }
    for (int index = 0; index < steps.size(); index++) {
      compareStep(wanted, index, steps.get(index), failures);
    }
  }

  private void compareStep(EvaluationCase.Path path, int index,
      Map<String, Object> step, List<String> failures) {
    EvaluationCase.Step wanted = path.steps().get(index);
    String where = path.described() + ", a etapa " + (index + 1);
    String nodeId = text(step, "id");
    String assignee = settingOf(nodeId, "setAssignee", "assignee");
    if (wanted.assignee() != null && !wanted.assignee().equals(assignee)) {
      failures.add(where + " não é de " + wanted.assignee());
    }
    if (wanted.mentions() != null
        && !mentions(text(step, "label") + "\n" + assignee,
            wanted.mentions())) {
      failures.add(where + " não cita " + wanted.mentions());
    }
    String deadline = settingOf(nodeId, "setDeadline", "value");
    if (minutesOf(wanted.deadline()) != minutesOf(deadline)) {
      failures.add(where + " não tem o prazo esperado: "
          + (wanted.deadline().isEmpty() ? "nenhum" : wanted.deadline()));
    }
  }

  private static boolean mentions(String text, String said) {
    return text.toLowerCase(Locale.ROOT)
        .contains(said.toLowerCase(Locale.ROOT));
  }

  /** As etapas com trabalho, ou vazio quando o caminho não chega ao fim. */
  private Optional<List<Map<String, Object>>> walk(
      EvaluationCase.Path wanted) {
    List<Map<String, Object>> worked = new ArrayList<>();
    List<String> approvals = new ArrayList<>(wanted.approvals());
    Optional<Map<String, Object>> current = find("addStep", "kind", "start");
    for (int step = 0; step < LONGEST_PATH && current.isPresent(); step++) {
      Map<String, Object> visited = current.get();
      String kind = text(visited, "kind");
      if ("end".equals(kind)) {
        return Optional.of(worked);
      }
      if (!WITHOUT_WORK.contains(kind)) {
        worked.add(visited);
      }
      current = next(text(visited, "id"),
          portOf(visited, wanted, approvals));
    }
    return Optional.empty();
  }

  private String portOf(Map<String, Object> visited,
      EvaluationCase.Path wanted, List<String> approvals) {
    return switch (text(visited, "kind")) {
      case "approval" ->
        approvals.isEmpty() ? "approved" : approvals.remove(0);
      case "decision" -> branchOf(text(visited, "id"), wanted.given());
      default -> "out";
    };
  }

  private Optional<Map<String, Object>> next(String nodeId, String port) {
    return ofType("connect").stream()
        .filter(link -> nodeId.equals(text(link, "nodeId"))
            && port.equals(text(link, "port")))
        .findFirst()
        .flatMap(link -> find("addStep", "id", text(link, "targetId")));
  }

  private String branchOf(String nodeId, EvaluationCase.Data given) {
    return ofType("setBranchComparison").stream()
        .filter(comparison -> nodeId.equals(text(comparison, "nodeId")))
        .filter(comparison -> holds(comparison, given)).findFirst()
        .map(comparison -> text(comparison, "branchId"))
        .orElseGet(() -> settingOf(nodeId, "setDefaultBranch", "branchId"));
  }

  private boolean holds(Map<String, Object> comparison,
      EvaluationCase.Data given) {
    if (given == null || !readsTheGivenData(comparison, given)) {
      return false;
    }
    String value = text(comparison, "value");
    int order = "number".equals(given.fieldType())
        ? new BigDecimal(given.value()).compareTo(new BigDecimal(value))
        : given.value().compareTo(value);
    return switch (text(comparison, "operator")) {
      case "==" -> order == 0;
      case "!=" -> order != 0;
      case ">" -> order > 0;
      case ">=" -> order >= 0;
      case "<" -> order < 0;
      case "<=" -> order <= 0;
      default -> false;
    };
  }

  private boolean readsTheGivenData(Map<String, Object> comparison,
      EvaluationCase.Data given) {
    return ofType("addField").stream()
        .anyMatch(field -> given.fieldType().equals(text(field, "fieldType"))
            && text(comparison, "dataNodeId").equals(text(field, "nodeId"))
            && text(comparison, "dataKey").equals(text(field, "key")));
  }

  private String settingOf(String nodeId, String type, String name) {
    return find(type, "nodeId", nodeId).map(found -> text(found, name))
        .orElse("");
  }

  private Optional<Map<String, Object>> find(String type, String name,
      String value) {
    return ofType(type).stream()
        .filter(operation -> value.equals(text(operation, name)))
        .findFirst();
  }

  private List<Map<String, Object>> ofType(String type) {
    return operations.stream()
        .filter(operation -> type.equals(operation.get("type"))).toList();
  }

  private static String text(Map<String, Object> operation, String name) {
    return String.valueOf(operation.getOrDefault(name, ""));
  }

  /** O prazo em minutos: 3 dias e 72 horas são o mesmo; zero é sem prazo. */
  private static long minutesOf(String deadline) {
    if (deadline.isEmpty()) {
      return 0;
    }
    String[] parts = deadline.split(" ");
    long amount = Long.parseLong(parts[0]);
    return switch (parts[1]) {
      case "minutes" -> amount;
      case "hours" -> amount * 60;
      case "days" -> amount * 60 * 24;
      case "weeks" -> amount * 60 * 24 * 7;
      default -> throw new IllegalArgumentException(
          "unidade de prazo desconhecida");
    };
  }
}
