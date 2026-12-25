package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.OperationRefs;

/**
 * As interfaces de serviço declaradas no processo: nome único, ao menos uma
 * operação, as mensagens e os erros de cada operação existentes, ids fora da
 * forma reservada às interfaces embutidas e as interfaces que o processo diz
 * oferecer entre as declaradas.
 */
final class InterfaceRules {

  private InterfaceRules() {
  }

  /** As interfaces e as operações, que dividem os ids com as demais. */
  static List<BaseElement> elementsOf(Declarations declarations) {
    List<BaseElement> elements = new ArrayList<>(declarations.interfaces());
    for (InterfaceDeclaration declared : declarations.interfaces()) {
      elements.addAll(declared.operations());
    }
    return elements;
  }

  static List<ValidationIssue> of(Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (InterfaceDeclaration declared : declarations.interfaces()) {
      issues.addAll(interfaceIssues(declared, names));
      Set<String> operationNames = new HashSet<>();
      for (OperationDeclaration operation : declared.operations()) {
        String where = " da interface " + quoted(declared.name());
        issues.addAll(nameIssues(operation, where, operationNames));
        issues.addAll(referenceIssues(declarations, operation,
            "A operação " + quoted(operation.name()) + where));
      }
    }
    issues.addAll(supportedIssues(declarations));
    issues.addAll(OperationRules.ofDeclared(declarations));
    return issues;
  }

  private static List<ValidationIssue> interfaceIssues(
      InterfaceDeclaration declared, Set<String> names) {
    List<ValidationIssue> issues = new ArrayList<>();
    String name = Names.trim(declared.name());
    if (name.isEmpty()) {
      issues.add(issue("missing-interface-name", declared,
          "Uma interface está sem nome."));
    } else if (!names.add(name)) {
      issues.add(issue("repeated-interface-name", declared,
          "Mais de uma interface se chama " + quoted(name) + "."));
    }
    if (OperationRefs.isReserved(declared.id())) {
      issues.add(issue("reserved-interface-id", declared,
          "O id " + quoted(declared.id()) + " da interface " + quoted(name)
              + " é reservado às interfaces da plataforma."));
    }
    if (declared.operations().isEmpty()) {
      issues.add(issue("interface-without-operations", declared,
          "A interface " + quoted(name)
              + " precisa de ao menos uma operação."));
    }
    return issues;
  }

  private static List<ValidationIssue> nameIssues(
      OperationDeclaration operation, String where, Set<String> names) {
    List<ValidationIssue> issues = new ArrayList<>();
    String name = Names.trim(operation.name());
    if (name.isEmpty()) {
      issues.add(issue("missing-operation-name", operation,
          "Uma operação" + where + " está sem nome."));
    } else if (!names.add(name)) {
      issues.add(issue("repeated-operation-name", operation,
          "Mais de uma operação" + where + " se chama " + quoted(name)
              + "."));
    }
    if (OperationRefs.isReserved(operation.id())) {
      issues.add(issue("reserved-operation-id", operation,
          "O id " + quoted(operation.id()) + " da operação " + quoted(name)
              + " é reservado às operações da plataforma."));
    }
    return issues;
  }

  /** {@code subject} é a operação, como a mensagem a nomeia. */
  private static List<ValidationIssue> referenceIssues(
      Declarations declarations, OperationDeclaration operation,
      String subject) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (Names.isBlank(operation.inMessageRef())) {
      issues.add(issue("missing-operation-input", operation,
          subject + " precisa de uma mensagem de entrada."));
    } else if (declarations.message(operation.inMessageRef()).isEmpty()) {
      issues.add(issue("unknown-operation-input", operation,
          subject + " refere uma mensagem de entrada que não existe."));
    }
    if (operation.outMessageRef() != null
        && declarations.message(operation.outMessageRef()).isEmpty()) {
      issues.add(issue("unknown-operation-output", operation,
          subject + " refere uma mensagem de saída que não existe."));
    }
    if (operation.errorRefs().stream()
        .anyMatch(ref -> declarations.error(ref).isEmpty())) {
      issues.add(issue("unknown-operation-error", operation,
          subject + " refere um erro que não existe."));
    }
    if (repeats(operation.errorRefs())) {
      issues.add(issue("repeated-operation-error", operation,
          subject + " refere o mesmo erro mais de uma vez."));
    }
    return issues;
  }

  private static List<ValidationIssue> supportedIssues(
      Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> unknown = new HashSet<>();
    for (String ref : declarations.supportedInterfaceRefs()) {
      if (declarations.declaredInterface(ref).isEmpty() && unknown.add(ref)) {
        issues.add(ValidationIssue.ofDeclaration("unknown-supported-interface",
            ref, "O processo diz oferecer uma interface que não existe."));
      }
    }
    if (repeats(declarations.supportedInterfaceRefs())) {
      issues.add(ValidationIssue.ofProcess("repeated-supported-interface",
          "O processo diz oferecer a mesma interface mais de uma vez."));
    }
    return issues;
  }

  private static boolean repeats(List<String> refs) {
    return new HashSet<>(refs).size() < refs.size();
  }

  private static ValidationIssue issue(String code, BaseElement element,
      String message) {
    return ValidationIssue.ofDeclaration(code, element.id(), message);
  }

  private static String quoted(String name) {
    return "\"" + Names.trim(name) + "\"";
  }
}
