package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalDeclarations.base;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.putText;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * A forma canônica dos contratos de serviço importados e dos pontos de acesso
 * deles, com o nome, a origem e a chave de origem, que também são o documento.
 */
final class CanonicalContracts {

  private static final String NAME = "name";
  private static final String INPUT = "input";
  private static final String OUTPUT = "output";
  private static final String FAULTS = "faults";
  private static final String FIELD = "field";
  private static final String ERROR_REF = "errorRef";
  private static final String VERSION = "version";

  private CanonicalContracts() {
  }

  /**
   * WHY: sem contrato importado, os membros ficam de fora, para o resumo das
   * versões já publicadas não mudar.
   */
  static void put(Map<String, String> members, Declarations declarations) {
    if (!declarations.endPoints().isEmpty()) {
      members.put("endPoints", each(declarations.endPoints(),
          CanonicalContracts::endPoint));
    }
    if (!declarations.serviceContracts().isEmpty()) {
      members.put("serviceContracts", each(declarations.serviceContracts(),
          CanonicalContracts::contract));
    }
  }

  private static <T> String each(List<T> items, Function<T, String> text) {
    return array(items.stream().map(text).toList());
  }

  private static String endPoint(EndPointDeclaration endPoint) {
    Map<String, String> members = base(endPoint);
    putText(members, "connectionId", endPoint.connectionId());
    putText(members, NAME, endPoint.name());
    return object(members);
  }

  private static String contract(ServiceContract contract) {
    Map<String, String> members = base(contract);
    members.put("bindings",
        each(contract.bindings(), CanonicalContracts::binding));
    putText(members, "endPointRef", contract.endPointRef());
    putText(members, NAME, contract.name());
    members.put("source", source(contract.source()));
    return object(members);
  }

  private static String source(ServiceContract.Source source) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "format", source.format());
    putText(members, "title", source.title());
    putText(members, VERSION, source.version());
    return object(members);
  }

  private static String binding(ServiceBinding binding) {
    ServiceBinding.Transport transport = binding.transport();
    Map<String, String> members = base(binding);
    putText(members, "sourceKey", binding.sourceKey());
    putText(members, "transport", transport.value());
    members.put(transport.value(), switch (transport) {
      case HttpBinding http -> http(http);
      case SoapBinding soap -> soap(soap);
    });
    return object(members);
  }

  private static String http(HttpBinding http) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "contentType", http.contentType());
    members.put(FAULTS, each(http.faults(), CanonicalContracts::httpFault));
    members.put(INPUT, each(http.input(), CanonicalContracts::inputField));
    putText(members, "method", http.method().name());
    members.put(OUTPUT, each(http.output(), CanonicalContracts::outputField));
    putText(members, "path", http.path());
    return object(members);
  }

  private static String inputField(HttpBinding.InputField input) {
    Map<String, String> members = new TreeMap<>();
    putText(members, FIELD, input.field());
    putText(members, "in", input.place().value());
    putText(members, NAME, input.name());
    return object(members);
  }

  private static String outputField(HttpBinding.OutputField output) {
    Map<String, String> members = new TreeMap<>();
    putText(members, FIELD, output.field());
    putText(members, NAME, output.name());
    return object(members);
  }

  private static String httpFault(HttpBinding.Fault fault) {
    Map<String, String> members = new TreeMap<>();
    putText(members, ERROR_REF, fault.errorRef());
    members.put("status", String.valueOf(fault.status()));
    return object(members);
  }

  private static String soap(SoapBinding soap) {
    Map<String, String> members = new TreeMap<>();
    putText(members, "action", soap.action());
    members.put(FAULTS, each(soap.faults(), CanonicalContracts::soapFault));
    members.put(INPUT, message(soap.input()));
    if (soap.output() != null) {
      members.put(OUTPUT, message(soap.output()));
    }
    putText(members, VERSION, soap.version().value());
    return object(members);
  }

  private static String message(SoapBinding.Message message) {
    Map<String, String> members = new TreeMap<>();
    members.put("element", object(element(message.element())));
    members.put("parts", each(message.parts(), CanonicalContracts::part));
    return object(members);
  }

  private static String part(SoapBinding.Part part) {
    Map<String, String> members = element(part.element());
    putText(members, "path", part.path());
    return object(members);
  }

  private static String soapFault(SoapBinding.Fault fault) {
    Map<String, String> members = new TreeMap<>();
    members.put("element", object(element(fault.element())));
    putText(members, ERROR_REF, fault.errorRef());
    return object(members);
  }

  private static Map<String, String> element(SoapBinding.ElementName element) {
    Map<String, String> members = new TreeMap<>();
    putText(members, NAME, element.name());
    putText(members, "namespace", element.namespace());
    return members;
  }
}
