package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * O que a cadeia de chamada de uma execução filha captura (ADR 0043): qualquer
 * erro ({@code anyCode}) ou os códigos de {@code codes}, sem repetição e em
 * ordem crescente. A falha de atividade só sobe da filha quando a cadeia
 * captura o código dela.
 */
public record CaughtByCaller(boolean anyCode, List<String> codes) {

  /** O resumo de quem não captura nada. */
  public static final CaughtByCaller NONE = new CaughtByCaller(false,
      List.of());

  public CaughtByCaller {
    codes = codes == null
        ? List.of()
        : codes.stream().distinct().sorted().toList();
  }

  public boolean catches(String code) {
    return anyCode || codes.contains(code);
  }

  /**
   * O que captura o erro que sobe da etapa {@code stepRef} do plano de quem
   * chama: as bordas de erro dela e dos subprocessos que a envolvem, somadas
   * ao que captura quem chamou o próprio plano.
   */
  public static CaughtByCaller around(RunLevel plan, String stepRef) {
    boolean anyCode = plan.caughtByCaller().anyCode();
    List<String> codes = new ArrayList<>(plan.caughtByCaller().codes());
    for (RunStep.Catch caught : RunHandlers.reachable(plan,
        RunPlace.locate(plan, stepRef), RunStep.Boundary::catches)) {
      if (caught.code() == null) {
        anyCode = true;
      } else {
        codes.add(caught.code());
      }
    }
    return new CaughtByCaller(anyCode, codes);
  }
}
