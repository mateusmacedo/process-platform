package dev.processplatform.process.graph.conformance;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

final class ConformanceCases {

  private static final String TASK_LIFECYCLE = "O ciclo de vida e o claim "
      + "da tarefa são do serviço task, fora do interpretador.";
  private static final String COMPENSATION = "Quem registra o que desfazer "
      + "e compensa é o workflow do serviço run, fora do interpretador.";
  private static final String AD_HOC = "A atividade avulsa é aberta e "
      + "respondida no workflow do serviço run, fora do interpretador.";
  private static final String PUBLICATION = "A estrutura do item é conferida "
      + "na publicação, antes de haver execução.";

  private ConformanceCases() {
  }

  static List<ConformanceCase> all() {
    return Stream.of(
        FlowCases.all(),
        StartEventCases.all(),
        StartOccurrenceCases.all(),
        EventGatewayCases.all(),
        ExclusiveGatewayCases.all(),
        InclusiveGatewayCases.all(),
        ParallelGatewayCases.all(),
        TaskCases.all(),
        DataCases.all(),
        HumanTaskCases.all(),
        SubprocessCases.all(),
        MultiInstanceCases.all(),
        EventCases.all(),
        FlowEventCases.all(),
        EndEventCases.all(),
        BoundaryCases.all(),
        BoundaryTriggerCases.all(),
        BoundaryCycleCases.all(),
        ErrorCases.all(),
        EscalationCases.all(),
        SignalCases.all(),
        MessageCases.all(),
        CorrelationCases.all(),
        ContextCorrelationCases.all(),
        OperationCases.all(),
        ProcessCases.all(),
        CallCases.all())
        .flatMap(List::stream)
        .toList();
  }

  // WHY: o que o interpretador sozinho não prova fica registrado com o
  // motivo, para não passar por requisito esquecido.
  static Map<String, String> withoutCase() {
    return Map.of(
        "03:03-055", PUBLICATION,
        "04:04-182", AD_HOC,
        "07:07-146", TASK_LIFECYCLE,
        "07:07-163", TASK_LIFECYCLE,
        "07:07-229", COMPENSATION,
        "08:08-188", COMPENSATION);
  }
}
