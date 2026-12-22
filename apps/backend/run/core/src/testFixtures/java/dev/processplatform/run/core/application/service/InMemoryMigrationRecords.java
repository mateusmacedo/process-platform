package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Uni;

public class InMemoryMigrationRecords implements MigrationRecords {

  private record Key(MigrationPlanId plan, RunId run) {
  }

  private final Map<Key, OpenMigration> records = new ConcurrentHashMap<>();

  @Override
  public Uni<Optional<MigrationRecord>> find(WorkspaceId workspace,
      MigrationPlanId plan, RunId run) {
    return Uni.createFrom()
        .item(Optional.ofNullable(records.get(new Key(plan, run)))
            .map(OpenMigration::migrationRecord));
  }

  @Override
  public Uni<List<MigrationRecord>> listUnfinished(WorkspaceId workspace,
      MigrationPlanId plan) {
    return Uni.createFrom().item(records.values().stream()
        .map(OpenMigration::migrationRecord)
        .filter(migrationRecord -> migrationRecord.plan().equals(plan))
        .filter(migrationRecord -> !migrationRecord.stage().terminal())
        .collect(Collectors.toList()));
  }

  @Override
  public Uni<List<OpenMigration>> listOpen() {
    return Uni.createFrom().item(records.values().stream()
        .filter(open -> !open.migrationRecord().stage().terminal())
        .collect(Collectors.toList()));
  }

  /**
   * Confere a revisão como o adaptador de DynamoDB: a revisão zero só cria o
   * registro, e as outras exigem a revisão anterior gravada.
   */
  @Override
  public Uni<MigrationRecord> save(WorkspaceId workspace,
      MigrationRecord migrationRecord) {
    Key key = new Key(migrationRecord.plan(), migrationRecord.run());
    OpenMigration stored = records.get(key);
    long expected = migrationRecord.revision().value() - 1;
    boolean fits = migrationRecord.revision().value() == 0
        ? stored == null
        : stored != null
            && stored.migrationRecord().revision().value() == expected;
    if (!fits) {
      return Uni.createFrom().failure(RunError.conflict(
          "O registro de migração mudou desde a leitura. Recarregue e tente de novo."));
    }
    records.put(key, new OpenMigration(workspace, migrationRecord));
    return Uni.createFrom().item(migrationRecord);
  }

  public void clear() {
    records.clear();
  }
}
