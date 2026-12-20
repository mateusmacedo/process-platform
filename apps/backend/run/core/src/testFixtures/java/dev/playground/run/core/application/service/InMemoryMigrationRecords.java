package dev.playground.run.core.application.service;

import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.MigrationPlanId;
import dev.playground.run.core.domain.model.MigrationRecord;
import dev.playground.run.core.domain.model.OpenMigration;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class InMemoryMigrationRecords implements MigrationRecords {

  private record Key(MigrationPlanId plan, RunId run) {
  }

  private final Map<Key, OpenMigration> records = new ConcurrentHashMap<>();

  @Override
  public Uni<Optional<MigrationRecord>> find(WorkspaceId workspace,
      MigrationPlanId plan, RunId run) {
    return Uni.createFrom()
        .item(Optional.ofNullable(records.get(new Key(plan, run)))
            .map(OpenMigration::record));
  }

  @Override
  public Uni<List<MigrationRecord>> listUnfinished(WorkspaceId workspace,
      MigrationPlanId plan) {
    return Uni.createFrom().item(records.values().stream()
        .map(OpenMigration::record)
        .filter(record -> record.plan().equals(plan))
        .filter(record -> !record.stage().terminal())
        .collect(Collectors.toList()));
  }

  @Override
  public Uni<List<OpenMigration>> listOpen() {
    return Uni.createFrom().item(records.values().stream()
        .filter(open -> !open.record().stage().terminal())
        .collect(Collectors.toList()));
  }

  /**
   * Confere a revisão como o adaptador de DynamoDB: a revisão zero só cria o
   * registro, e as outras exigem a revisão anterior gravada.
   */
  @Override
  public Uni<MigrationRecord> save(WorkspaceId workspace,
      MigrationRecord record) {
    Key key = new Key(record.plan(), record.run());
    OpenMigration stored = records.get(key);
    long expected = record.revision().value() - 1;
    boolean fits = record.revision().value() == 0
        ? stored == null
        : stored != null && stored.record().revision().value() == expected;
    if (!fits) {
      return Uni.createFrom().failure(RunError.conflict(
          "O registro de migração mudou desde a leitura. Recarregue e tente de novo."));
    }
    records.put(key, new OpenMigration(workspace, record));
    return Uni.createFrom().item(record);
  }

  public void clear() {
    records.clear();
  }
}
