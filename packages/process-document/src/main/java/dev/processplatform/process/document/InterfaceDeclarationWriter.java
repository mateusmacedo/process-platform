package dev.processplatform.process.document;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;

/**
 * Escreve as interfaces de serviço e as referências às que o processo oferece,
 * no formato que o {@link InterfaceDeclarationReader} lê.
 *
 * <p>
 * NOTE: escreve do zero, sem partir do que o documento já trazia: a leitura
 * estrita não deixa membro nenhum fora do modelo.
 */
final class InterfaceDeclarationWriter {

  private static final String INTERFACES = "interfaces";
  private static final String SUPPORTED = "supportedInterfaceRefs";
  private static final String IMPLEMENTATION_REF = "implementationRef";

  private InterfaceDeclarationWriter() {
  }

  /**
   * WHY: sem interfaces, ou sem referências a elas, o membro não é criado, para
   * o documento que não o trazia voltar igual.
   */
  static void write(ObjectNode written, Declarations declarations) {
    List<InterfaceDeclaration> interfaces = declarations.interfaces();
    if (!interfaces.isEmpty() || written.has(INTERFACES)) {
      ArrayNode items = written.putArray(INTERFACES);
      interfaces.forEach(declared -> items.add(declaration(declared)));
    }
    List<String> supported = declarations.supportedInterfaceRefs();
    if (!supported.isEmpty() || written.has(SUPPORTED)) {
      written.set(SUPPORTED, DeclarationWriter.texts(supported));
    }
  }

  private static ObjectNode declaration(InterfaceDeclaration declared) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put("id", declared.id());
    written.put("name", declared.name());
    DocumentWriter.putOrRemove(written, IMPLEMENTATION_REF,
        declared.implementationRef());
    ArrayNode operations = written.putArray("operations");
    for (OperationDeclaration operation : declared.operations()) {
      operations.add(operation(operation));
    }
    DeclarationWriter.baseElement(written, declared);
    return written;
  }

  private static ObjectNode operation(OperationDeclaration operation) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put("id", operation.id());
    written.put("name", operation.name());
    DocumentWriter.putOrRemove(written, IMPLEMENTATION_REF,
        operation.implementationRef());
    written.put("inMessageRef", operation.inMessageRef());
    DocumentWriter.putOrRemove(written, "outMessageRef",
        operation.outMessageRef());
    written.set("errorRefs", DeclarationWriter.texts(operation.errorRefs()));
    DeclarationWriter.baseElement(written, operation);
    return written;
  }
}
