package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;

/**
 * Lê as interfaces de serviço declaradas no processo, com as operações de cada
 * uma, com a mesma leitura estrita do {@link DeclarationReader}.
 */
final class InterfaceDeclarationReader {

  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String OPERATIONS = "operations";
  private static final String IN_MESSAGE_REF = "inMessageRef";
  private static final String OUT_MESSAGE_REF = "outMessageRef";
  private static final String ERROR_REFS = "errorRefs";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final String IMPLEMENTATION_REF = "implementationRef";
  private static final Set<String> INTERFACE_MEMBERS = Set.of(ID, NAME,
      OPERATIONS, DOCUMENTATION, EXTENSIONS, IMPLEMENTATION_REF);
  private static final Set<String> OPERATION_MEMBERS = Set.of(ID, NAME,
      IN_MESSAGE_REF, OUT_MESSAGE_REF, ERROR_REFS, DOCUMENTATION, EXTENSIONS,
      IMPLEMENTATION_REF);

  private InterfaceDeclarationReader() {
  }

  /** As interfaces, ou nenhuma quando o documento não traz o membro. */
  static List<InterfaceDeclaration> interfaces(JsonNode json,
      DocumentPath path) {
    List<InterfaceDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(declaration(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static InterfaceDeclaration declaration(JsonNode json,
      DocumentPath path) {
    JsonNode declaration = DeclarationReader.closed(json, path,
        INTERFACE_MEMBERS);
    return new InterfaceDeclaration(
        path.member(ID).text(declaration.get(ID)),
        path.member(NAME).text(declaration.get(NAME)),
        operations(declaration.get(OPERATIONS), path.member(OPERATIONS)),
        DeclarationReader.documentation(declaration.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(declaration.get(EXTENSIONS),
            path.member(EXTENSIONS)),
        path.member(IMPLEMENTATION_REF)
            .optionalText(declaration.get(IMPLEMENTATION_REF)));
  }

  private static List<OperationDeclaration> operations(JsonNode json,
      DocumentPath path) {
    List<OperationDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(operation(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static OperationDeclaration operation(JsonNode json,
      DocumentPath path) {
    JsonNode operation = DeclarationReader.closed(json, path,
        OPERATION_MEMBERS);
    return new OperationDeclaration(path.member(ID).text(operation.get(ID)),
        path.member(NAME).text(operation.get(NAME)),
        path.member(IN_MESSAGE_REF).text(operation.get(IN_MESSAGE_REF)),
        path.member(OUT_MESSAGE_REF)
            .optionalText(operation.get(OUT_MESSAGE_REF)),
        DeclarationReader.texts(operation.get(ERROR_REFS),
            path.member(ERROR_REFS)),
        DeclarationReader.documentation(operation.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(operation.get(EXTENSIONS),
            path.member(EXTENSIONS)),
        path.member(IMPLEMENTATION_REF)
            .optionalText(operation.get(IMPLEMENTATION_REF)));
  }
}
