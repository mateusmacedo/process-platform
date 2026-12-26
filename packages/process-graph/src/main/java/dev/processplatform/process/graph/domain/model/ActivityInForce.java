package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * A atividade que vale num bloco: a do catálogo, com os campos e as falhas
 * dela, ou, na guiada por operação, a mesma atividade com os campos das
 * mensagens da operação que o bloco escolheu.
 *
 * <p>
 * WHY: quem confere a entrada, oferece o resultado ou compila o bloco lê daqui,
 * e não do catálogo, para a atividade guiada não parecer uma sem campos.
 */
public final class ActivityInForce {

  private ActivityInForce() {
  }

  /**
   * A atividade como o bloco a usa. Vazio quando o catálogo não a tem e quando
   * a guiada está sem uma operação do processo: sem ela, não há campo a
   * conferir nem resultado a oferecer.
   */
  public static Optional<ActivityType> of(Node node, Declarations declarations,
      ActivityTypes activities) {
    return ActivityBlocks.activityOf(node).flatMap(activities::find)
        .flatMap(activity -> activity.guidedByOperation()
            ? operationOf(node, declarations).map(
                operation -> shapedBy(operation, declarations, activity))
            : Optional.of(activity));
  }

  /** A operação de uma interface do processo que o bloco escolheu. */
  public static Optional<OperationDeclaration> operationOf(Node node,
      Declarations declarations) {
    return OperationRefs.declaredBy(node).flatMap(declarations::operation);
  }

  /**
   * O vínculo pelo qual a atividade chama a operação. Vazio na operação sem
   * vínculo e na que tem o de outro transporte.
   */
  public static Optional<ServiceBinding> bindingOf(
      OperationDeclaration operation, Declarations declarations,
      ActivityType activity) {
    return declarations.bindingOf(operation).filter(binding -> binding
        .transport().activityName().equals(activity.ref().name()));
  }

  /** Os campos que a chamada leva: os simples, sem objeto nem lista. */
  static List<ActivityField> carriedFields(Declarations declarations,
      String messageRef) {
    List<ActivityField> carried = new ArrayList<>();
    for (ItemField field : declarations.messageFields(messageRef)) {
      if (field instanceof ActivityField simple) {
        carried.add(simple);
      }
    }
    return carried;
  }

  /** O código do erro do processo, vazio sem ele declarado ou sem código. */
  static Optional<String> errorCodeOf(Declarations declarations,
      String errorRef) {
    return declarations.error(errorRef)
        .map(error -> RunStep.filled(error.errorCode()));
  }

  private static ActivityType shapedBy(OperationDeclaration operation,
      Declarations declarations, ActivityType activity) {
    return new ActivityType(activity.ref(), activity.title(),
        activity.category(), activity.connectionType(),
        carriedFields(declarations, operation.inMessageRef()),
        carriedFields(declarations, operation.outMessageRef()),
        failuresOf(operation, declarations, activity), true);
  }

  private static List<String> failuresOf(OperationDeclaration operation,
      Declarations declarations, ActivityType activity) {
    Set<String> codes = new LinkedHashSet<>(activity.failureCodes());
    List<String> errorRefs = bindingOf(operation, declarations, activity)
        .map(binding -> binding.transport().errorRefs()).orElse(List.of());
    for (String errorRef : errorRefs) {
      errorCodeOf(declarations, errorRef).ifPresent(codes::add);
    }
    return List.copyOf(codes);
  }
}
