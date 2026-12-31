package dev.processplatform.assistance.consumer.evaluation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A tabela da rodada por modelo e o motivo de cada falha, sem o texto gerado.
 */
final class EvaluationReport {

  private final List<Line> lines = new ArrayList<>();

  record Line(String model, String caseId, int repetition,
      List<String> failures, long millis, long inputTokens, long outputTokens,
      long costMicros) {
  }

  void add(Line line) {
    lines.add(line);
  }

  String table(long ledgerMicros) {
    StringBuilder table = new StringBuilder(
        """
            | Modelo | Aprovados | p50 (ms) | p95 (ms) | Tokens de entrada | Tokens de saída | Custo (US$) |
            | ------ | --------- | -------- | -------- | ----------------- | --------------- | ----------- |
            """);
    Map<String, List<Line>> perModel = lines.stream().collect(Collectors
        .groupingBy(Line::model, LinkedHashMap::new, Collectors.toList()));
    perModel.forEach((model, its) -> table.append(row(model, its)));
    lines.stream().filter(line -> !line.failures().isEmpty())
        .forEach(line -> table.append(line.model()).append(' ')
            .append(line.caseId()).append(" (repetição ")
            .append(line.repetition()).append("): ")
            .append(String.join("; ", line.failures())).append('\n'));
    return table.append("Livro-caixa: US$ ").append(dollars(ledgerMicros))
        .append(" de US$ ").append(dollars(SpendLedger.CEILING_MICROS))
        .append('\n').toString();
  }

  private static String row(String model, List<Line> lines) {
    List<Long> times = lines.stream().map(Line::millis).sorted().toList();
    long approved = lines.stream().filter(line -> line.failures().isEmpty())
        .count();
    return "| " + model + " | " + approved + "/" + lines.size() + " | "
        + percentile(times, 50) + " | " + percentile(times, 95) + " | "
        + lines.stream().mapToLong(Line::inputTokens).sum() + " | "
        + lines.stream().mapToLong(Line::outputTokens).sum() + " | "
        + dollars(lines.stream().mapToLong(Line::costMicros).sum()) + " |\n";
  }

  private static long percentile(List<Long> sorted, int percent) {
    int position = (int) Math.ceil(sorted.size() * percent / 100.0);
    return sorted.get(Math.max(0, position - 1));
  }

  private static String dollars(long micros) {
    return BigDecimal.valueOf(micros, 6).toPlainString();
  }
}
