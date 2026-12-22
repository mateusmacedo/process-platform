package dev.processplatform.task.adapters.out.persistence;

import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.persistence.Outcome;
import dev.processplatform.task.persistence.Receipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Singleton;

/**
 * O fake das tarefas como bean dos testes do Quarkus, com o recibo de cada
 * gravação, como a transação da tabela grava.
 *
 * <p>
 * WHY: {@code Singleton}, e não {@code ApplicationScoped}, porque este fake
 * recebe os recibos no construtor, e o Quarkus não gera o construtor sem
 * argumentos que o proxy de um bean de escopo normal exige.
 */
@Mock
@Singleton
public class InMemoryTasks
    extends
      dev.processplatform.task.core.application.service.InMemoryTasks {

  private final InMemoryReceipts receipts;

  InMemoryTasks(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  @Override
  public Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context) {
    return super.save(workspace, change, context)
        .invoke(saved -> receipts.store(workspace, context.actor(),
            context.key(), saved.id(), new Receipt(context.requestHash(),
                Outcome.CHANGED, saved)));
  }
}
