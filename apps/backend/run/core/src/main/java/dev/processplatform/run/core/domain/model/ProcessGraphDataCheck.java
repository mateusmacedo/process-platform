package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMigrationData;

/**
 * A verificação de dados da migração feita pela regra de valor do processo
 * ({@link RunMigrationData}).
 *
 * <p>
 * WHY: se um valor não vale na versão de destino, a execução migrada teria um
 * dado que o formulário novo recusaria; a análise recusa antes do ponto sem
 * volta, com o motivo, em vez de deixar o incidente aparecer depois.
 */
public final class ProcessGraphDataCheck implements MigrationDataCheck {

  @Override
  public Optional<MigrationBlock> refusal(RunLevel target, ResumeEntry entry) {
    List<RunMigrationData.Problem> problems = RunMigrationData.check(target,
        entry.data());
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
