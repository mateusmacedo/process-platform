package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class EvaluationReportTest {

  @Test
  void sumsEachModelAndListsTheReasonOfEachFailure() {
    EvaluationReport report = new EvaluationReport();
    for (int millis = 1; millis <= 20; millis++) {
      report.add(new EvaluationReport.Line("model-a", "B-01", millis,
          List.of(), millis * 100L, 10, 5, 1_000));
    }
    report.add(new EvaluationReport.Line("model-b", "A-01", 1,
        List.of("0 perguntas fora de 1 a 3"), 50, 1, 1, 2_000_000));

    String table = report.table(2_020_000);

    assertTrue(table.contains(
        "| model-a | 20/20 | 1000 | 1900 | 200 | 100 | 0.020000 |"), table);
    assertTrue(table.contains(
        "| model-b | 0/1 | 50 | 50 | 1 | 1 | 2.000000 |"), table);
    assertTrue(table.contains(
        "model-b A-01 (repetição 1): 0 perguntas fora de 1 a 3"), table);
    assertTrue(table.contains("Livro-caixa: US$ 2.020000 de US$ 20.000000"),
        table);
  }
}
