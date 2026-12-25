package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * As mensagens que a execução espera num estado: as da espera por evento e da
 * tarefa de recebimento paradas e as das bordas das atividades ativas. Quem
 * executa a versão entrega a mensagem a uma dessas ativações
 * ({@link RunEvent.MessageReceived}), escolhida pelo nome e pelas chaves de
 * correlação ({@link MessageCorrelation}).
 */
public final class RunMessageWaits {

  private RunMessageWaits() {
  }

  public static List<RunMessageWait> of(RunLevel plan, RunState state) {
    return of(plan, state.tokens(), state.collections(), state.keys());
  }

  static List<RunMessageWait> of(RunLevel plan, List<RunToken> tokens,
      Map<String, RunCollection> collections, List<RunKeyValue> keys) {
    if (!plan.semantics().runsMessageEvents()) {
      return List.of();
    }
    Set<RunMessageWait> waits = new LinkedHashSet<>();
    for (RunListening listening : RunListening.of(plan, tokens, collections)) {
      RunToken token = listening.token();
      for (RunStep.Boundary boundary : listening.boundaries()) {
        waits.addAll(waitsOf(plan, keys, token, boundary.id(),
            boundary.messageCatches()));
      }
      waits.addAll(waitsOf(plan, keys, token, null,
          listening.step().messageCatches()));
    }
    return List.copyOf(waits);
  }

  private static List<RunMessageWait> waitsOf(RunLevel plan,
      List<RunKeyValue> keys, RunToken token, String exception,
      List<RunStep.Catch> catches) {
    List<RunMessageWait> waits = new ArrayList<>();
    for (RunStep.Catch caught : catches) {
      waits.add(new RunMessageWait(token.ref(), token.id(), exception,
          caught.code(), RunCorrelations.criteriaOf(plan, keys,
              RunRefs.scopeOf(token.ref()), caught.code())));
    }
    return waits;
  }
}
