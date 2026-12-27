package dev.processplatform.run.worker.adapters.out.engine;

import java.util.function.Supplier;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.TimerEnd;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartTimers;
import dev.processplatform.run.worker.adapters.in.engine.TimerStartClosing;
import dev.processplatform.run.worker.adapters.in.engine.TimerStartInput;
import dev.processplatform.run.worker.adapters.in.engine.TimerStartWorkflow;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.common.SearchAttributes;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os agendamentos dos Inícios por tempo sobre o Temporal: um workflow por Início
 * do vínculo, de id {@code start-timer#<ws>#<quadro>#<vínculo>#<nó>}, com o
 * {@code workspaceId} como atributo de busca (ADR 0033).
 *
 * <p>
 * NOTE: armar é um sinal com início, que abre o workflow ou entrega ao aberto a
 * versão nova do vínculo. O id do que já acabou é usado de novo, porque o
 * vínculo pode voltar a ter o Início. As chamadas ao Temporal bloqueiam e rodam
 * no pool de workers do Mutiny.
 */
@ApplicationScoped
public class TemporalStartTimers implements StartTimers {

  private static final String PREFIX = "start-timer";
  private static final String SEPARATOR = "#";

  private final WorkflowClient client;
  private final TemporalSettings settings;

  public TemporalStartTimers(WorkflowClient client,
      TemporalSettings settings) {
    this.client = client;
    this.settings = settings;
  }

  @Override
  public Uni<Void> arm(StartBinding binding, StartSubscription timer,
      int occurrences, String correlationId) {
    TimerStartInput input = TimerStartInput.of(binding, timer, occurrences,
        correlationId);
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setWorkflowId(idOf(binding.workspace(), binding.board(),
            binding.binding(), timer.node()))
        .setTaskQueue(settings.taskQueue())
        .setTypedSearchAttributes(SearchAttributes.newBuilder()
            .set(TemporalExecutionEngine.WORKSPACE, binding.workspace().value())
            .build())
        .build();
    return blocking(() -> WorkflowStub
        .fromTyped(client.newWorkflowStub(TimerStartWorkflow.class, options))
        .signalWithStart(TimerStartWorkflow.REARM_SIGNAL, new Object[]{input},
            new Object[]{input}))
        .replaceWithVoid();
  }

  @Override
  public Uni<Void> close(WorkspaceId workspace, BoardId board,
      BindingRef binding, String node, TimerEnd reason) {
    TimerStartClosing closing = new TimerStartClosing(binding.version(),
        reason.value());
    String workflowId = idOf(workspace, board, binding, node);
    return blocking(() -> {
      client.newUntypedWorkflowStub(workflowId)
          .signal(TimerStartWorkflow.CLOSE_SIGNAL, closing);
      return workflowId;
    }).replaceWithVoid().onFailure(WorkflowNotFoundException.class)
        .recoverWithNull();
  }

  static String idOf(WorkspaceId workspace, BoardId board, BindingRef binding,
      String node) {
    return String.join(SEPARATOR, PREFIX, workspace.value(), board.value(),
        binding.key(), node);
  }

  private static <T> Uni<T> blocking(Supplier<T> call) {
    return Uni.createFrom().item(call)
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
  }
}
