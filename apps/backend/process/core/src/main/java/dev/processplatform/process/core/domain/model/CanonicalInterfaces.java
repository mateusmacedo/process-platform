package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.putText;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.string;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;

/**
 * A forma canônica das interfaces de serviço e das que o processo oferece.
 */
final class CanonicalInterfaces {

  private static final String IMPLEMENTATION_REF = "implementationRef";

  private CanonicalInterfaces() {
  }

  /**
   * WHY: sem interfaces, ou sem referências a elas, o membro fica de fora, para
   * o resumo das versões já publicadas não mudar.
   */
  static void put(Map<String, String> members, Declarations declarations) {
    List<String> interfaces = new ArrayList<>();
    for (InterfaceDeclaration declared : declarations.interfaces()) {
      interfaces.add(declaration(declared));
    }
    if (!interfaces.isEmpty()) {
      members.put("interfaces", array(interfaces));
    }
    if (!declarations.supportedInterfaceRefs().isEmpty()) {
      members.put("supportedInterfaceRefs",
          texts(declarations.supportedInterfaceRefs()));
    }
  }

  private static String declaration(InterfaceDeclaration declared) {
    Map<String, String> members = CanonicalDeclarations.base(declared);
    putText(members, IMPLEMENTATION_REF, declared.implementationRef());
    members.put("name", string(declared.name()));
    List<String> operations = new ArrayList<>();
    for (OperationDeclaration operation : declared.operations()) {
      operations.add(operation(operation));
    }
    members.put("operations", array(operations));
    return object(members);
  }

  private static String operation(OperationDeclaration operation) {
    Map<String, String> members = CanonicalDeclarations.base(operation);
    members.put("errorRefs", texts(operation.errorRefs()));
    putText(members, IMPLEMENTATION_REF, operation.implementationRef());
    members.put("inMessageRef", string(operation.inMessageRef()));
    members.put("name", string(operation.name()));
    putText(members, "outMessageRef", operation.outMessageRef());
    return object(members);
  }

  private static String texts(List<String> values) {
    List<String> written = new ArrayList<>();
    for (String value : values) {
      written.add(string(value));
    }
    return array(written);
  }
}
