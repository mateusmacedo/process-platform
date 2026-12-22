package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;

/** Leitura das issues da validação para os testes do núcleo. */
final class TestIssues {

  private TestIssues() {
  }

  static List<String> keys(List<ValidationIssue> issues) {
    List<String> keys = new ArrayList<>();
    for (ValidationIssue issue : issues) {
      keys.add(issue.key());
    }
    return keys;
  }

  static ValidationIssue issue(List<ValidationIssue> issues, String key) {
    for (ValidationIssue issue : issues) {
      if (issue.key().equals(key)) {
        return issue;
      }
    }
    return fail("sem a issue " + key + " em " + keys(issues));
  }
}
