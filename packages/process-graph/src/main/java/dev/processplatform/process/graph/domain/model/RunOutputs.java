package dev.processplatform.process.graph.domain.model;

import java.util.Map;

/**
 * O que a execução deixa para quem a chamou (ADR 0043): o que as expressões
 * do processo principal leem, pela chave do bloco, com os valores, a saída
 * ({@code saida}) e a observação ({@code parecer}) de cada etapa. A execução
 * mãe calcula com isso as saídas declaradas no subprocesso.
 */
public final class RunOutputs {

  private RunOutputs() {
  }

  public static Map<String, Map<String, Object>> offeredBy(RunLevel plan,
      RunState state) {
    return RunExpressions.scopeOf(plan, null, state.data()).steps();
  }
}
