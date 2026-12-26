package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * A chamada de cada bloco guiado por operação, tirada do vínculo que o contrato
 * importado guarda.
 *
 * <p>
 * NOTE: a falha ligada a um erro sem código e o lugar de um campo que a
 * mensagem não tem ficam de fora; a publicação os recusa, e a simulação os
 * encontra no rascunho.
 */
final class OperationCallCompiler {

  private OperationCallCompiler() {
  }

  /**
   * A chamada do bloco, ou {@code null} no que não executa uma atividade guiada
   * na semântica dada e no que está sem operação com vínculo do transporte
   * dela.
   */
  static OperationCall of(Node node, Declarations declarations,
      Semantics semantics, ActivityTypes activities) {
    if (!ActivityBlocks.runsActivity(node, semantics)) {
      return null;
    }
    return ActivityInForce.of(node, declarations, activities)
        .filter(ActivityType::guidedByOperation)
        .flatMap(activity -> ActivityInForce.operationOf(node, declarations)
            .flatMap(operation -> ActivityInForce
                .bindingOf(operation, declarations, activity)
                .map(binding -> new OperationCall(operation.id(),
                    activity.input(), activity.output(),
                    transportOf(binding, activity, declarations)))))
        .orElse(null);
  }

  private static OperationCall.Transport transportOf(ServiceBinding binding,
      ActivityType activity, Declarations declarations) {
    List<ItemField> input = activity.input();
    List<ItemField> output = activity.output();
    return switch (binding.transport()) {
      case HttpBinding http -> httpOf(http, input, output, declarations);
      case SoapBinding soap -> soapOf(soap, input, output, declarations);
    };
  }

  private static OperationCall.Http httpOf(HttpBinding http,
      List<ItemField> input, List<ItemField> output,
      Declarations declarations) {
    List<OperationCall.HttpFault> faults = new ArrayList<>();
    for (HttpBinding.Fault fault : http.faults()) {
      ActivityInForce.errorCodeOf(declarations, fault.errorRef())
          .map(code -> new OperationCall.HttpFault(fault.status(), code))
          .ifPresent(faults::add);
    }
    return new OperationCall.Http(http.method(), http.path(),
        http.contentType(),
        http.input().stream().filter(place -> declares(input, place.field()))
            .toList(),
        http.output().stream()
            .filter(place -> declares(output, place.field())).toList(),
        faults);
  }

  private static OperationCall.Soap soapOf(SoapBinding soap,
      List<ItemField> input, List<ItemField> output,
      Declarations declarations) {
    List<OperationCall.SoapFault> faults = new ArrayList<>();
    for (SoapBinding.Fault fault : soap.faults()) {
      ActivityInForce.errorCodeOf(declarations, fault.errorRef())
          .map(code -> new OperationCall.SoapFault(fault.element(), code))
          .ifPresent(faults::add);
    }
    return new OperationCall.Soap(soap.version(), soap.action(),
        carried(soap.input(), input), carried(soap.output(), output), faults);
  }

  private static SoapBinding.Message carried(SoapBinding.Message message,
      List<ItemField> fields) {
    if (message == null) {
      return null;
    }
    return new SoapBinding.Message(message.element(), message.parts().stream()
        .filter(part -> StructurePath.of(fields, part.names()).field()
            .isPresent())
        .toList());
  }

  private static boolean declares(List<ItemField> fields, String name) {
    return fields.stream().anyMatch(field -> field.name().equals(name));
  }
}
