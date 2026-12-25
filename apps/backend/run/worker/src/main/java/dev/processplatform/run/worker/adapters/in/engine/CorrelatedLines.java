package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import dev.processplatform.outbox.LogContext;
import io.temporal.common.interceptors.ActivityInboundCallsInterceptor;
import io.temporal.common.interceptors.ActivityInboundCallsInterceptorBase;
import io.temporal.common.interceptors.WorkerInterceptorBase;
import io.temporal.common.interceptors.WorkflowInboundCallsInterceptor;
import io.temporal.common.interceptors.WorkflowInboundCallsInterceptorBase;

/**
 * Põe no MDC de cada thread do workflow e de cada atividade as chaves da
 * entrada ({@link CorrelatedInput}): o workspace, a execução e a operação, o
 * {@code requestId} do pedido que a causou. A linha da falha de uma atividade,
 * que é do SDK do Temporal, também sai com elas.
 *
 * <p>
 * INVARIANT: só lê a entrada e escreve no MDC da thread. Não gera comando, não
 * guarda nada no histórico e não registra linha, então o replay passa por aqui
 * sem efeito.
 *
 * <p>
 * NOTE: as chaves não são tiradas no fim, porque a linha da falha vem depois do
 * interceptor; o SDK limpa o MDC quando a thread termina o trabalho.
 */
public final class CorrelatedLines extends WorkerInterceptorBase {

  @Override
  public WorkflowInboundCallsInterceptor interceptWorkflow(
      WorkflowInboundCallsInterceptor next) {
    return new WorkflowLines(next);
  }

  @Override
  public ActivityInboundCallsInterceptor interceptActivity(
      ActivityInboundCallsInterceptor next) {
    return new ActivityLines(next);
  }

  /** As chaves da primeira entrada que as tem; nenhuma, sem ela. */
  private static Map<String, String> keysOf(Object[] arguments) {
    for (Object argument : arguments) {
      if (argument instanceof CorrelatedInput input) {
        return input.logFields();
      }
    }
    return Map.of();
  }

  /**
   * WHY: o SDK roda o método do workflow numa thread e cada sinal, update e
   * retorno de atividade em outra; as chaves da entrada entram em todas. O
   * sinal que chega antes da entrada roda sem elas.
   */
  private static final class WorkflowLines
      extends
        WorkflowInboundCallsInterceptorBase {

    private Map<String, String> keys = Map.of();

    WorkflowLines(WorkflowInboundCallsInterceptor next) {
      super(next);
    }

    @Override
    public WorkflowOutput execute(WorkflowInput input) {
      keys = keysOf(input.getArguments());
      LogContext.fill(keys);
      return super.execute(input);
    }

    @Override
    public Object newCallbackThread(Runnable runnable, String name) {
      return super.newCallbackThread(() -> {
        LogContext.fill(keys);
        runnable.run();
      }, name);
    }
  }

  private static final class ActivityLines
      extends
        ActivityInboundCallsInterceptorBase {

    ActivityLines(ActivityInboundCallsInterceptor next) {
      super(next);
    }

    @Override
    public ActivityOutput execute(ActivityInput input) {
      LogContext.fill(keysOf(input.getArguments()));
      return super.execute(input);
    }
  }
}
