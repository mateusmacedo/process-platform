package dev.processplatform.run.adapters.out.persistence;

import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.persistence.Outcome;
import dev.processplatform.run.persistence.Receipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Singleton;

/**
 * O fake das execuções como bean dos testes do Quarkus, com o recibo de cada
 * gravação, como a transação da tabela grava.
 *
 * <p>
 * WHY: {@code Singleton}, e não {@code ApplicationScoped}, porque este fake
 * recebe os recibos no construtor, e o Quarkus não gera o construtor sem
 * argumentos que o proxy de um bean de escopo normal exige.
 */
@Mock
@Singleton
public class InMemoryRuns
    extends
      dev.processplatform.run.core.application.service.InMemoryRuns {

  private final InMemoryReceipts receipts;

  InMemoryRuns(InMemoryReceipts receipts) {
    this.receipts = receipts;
  }

  @Override
  public Uni<ProcessRun> save(WorkspaceId workspace, Change<ProcessRun> change,
      CommandContext context) {
    return super.save(workspace, change, context)
        .invoke(saved -> receipts.store(workspace, context.actor(),
            context.key(), saved.id(), new Receipt(context.requestHash(),
                Outcome.CHANGED, saved)));
  }
}
