package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMigrationData;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A verificação de dados da migração feita pela regra de valor do processo
 * ({@link RunMigrationData}).
 *
 * <p>
 * WHY: se um valor não vale na versão de destino, a execução migrada teria um
 * dado que o formulário novo recusaria; a análise recusa antes do ponto sem
 * volta, com o motivo, em vez de deixar o incidente aparecer depois.
 *
 * <p>
 * NOTE: o campo que a regra dele oculta na versão de destino não é cobrado
 * (ADR 0019), e por isso a conferência precisa do motor de expressões.
 */
public final class ProcessGraphDataCheck implements MigrationDataCheck {

  private final ExpressionEngine expressions;

  public ProcessGraphDataCheck(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  @Override
  public Optional<MigrationBlock> refusal(RunLevel target,
      Map<String, RunMigrationData.Carried> carried) {
    List<RunMigrationData.Problem> problems = RunMigrationData.check(target,
        carried, expressions);
    if (problems.stream()
        .anyMatch(p -> RunMigrationData.INVALID.equals(p.code()))) {
      return Optional.of(MigrationBlock.DATA_INVALID);
    }
    if (problems.stream()
        .anyMatch(p -> RunMigrationData.MISSING.equals(p.code()))) {
      return Optional.of(MigrationBlock.DATA_MISSING);
    }
    return Optional.empty();
  }
}
