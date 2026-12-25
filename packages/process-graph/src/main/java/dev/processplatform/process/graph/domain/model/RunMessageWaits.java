package dev.processplatform.process.graph.domain.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * As mensagens que a execução espera num estado: as da espera por evento e da
 * tarefa de recebimento paradas e as das bordas das atividades ativas. Quem
 * executa a versão entrega a mensagem a uma dessas ativações
 * ({@link RunEvent.MessageReceived}).
 */
public final class RunMessageWaits {

  private RunMessageWaits() {
  }

  public static List<RunMessageWait> of(RunLevel plan, RunState state) {
    return of(plan, state.tokens(), state.collections());
  }

  static List<RunMessageWait> of(RunLevel plan, List<RunToken> tokens,
      Map<String, RunCollection> collections) {
    if (!plan.semantics().runsMessageEvents()) {
      return List.of();
    }
    Set<RunMessageWait> waits = new LinkedHashSet<>();
    for (RunListening listening : RunListening.of(plan, tokens, collections)) {
      RunToken token = listening.token();
      for (RunStep.Boundary boundary : listening.boundaries()) {
        addAll(waits, token, boundary.id(), boundary.messageCatches());
      }
      addAll(waits, token, null, listening.step().messageCatches());
    }
    return List.copyOf(waits);
  }

  private static void addAll(Set<RunMessageWait> waits, RunToken token,
      String exception, List<RunStep.Catch> catches) {
    for (RunStep.Catch caught : catches) {
      waits.add(new RunMessageWait(token.ref(), token.id(), exception,
          caught.code()));
    }
  }
}
