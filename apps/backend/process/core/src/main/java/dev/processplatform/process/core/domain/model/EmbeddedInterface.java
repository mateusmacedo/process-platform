package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.OperationRefs;

/**
 * Uma interface de serviço que a plataforma já oferece, sem ninguém a declarar
 * (ADR 0044): a das atividades do catálogo, com uma operação por versão de
 * atividade, e a que envia e recebe as mensagens do processo.
 *
 * <p>
 * NOTE: a segunda vem sem operações, porque as dela são do processo, uma por
 * mensagem declarada ({@link OperationRefs#ofMessage}).
 */
public record EmbeddedInterface(String id, String name,
    List<Operation> operations) {

  /**
   * A atividade como operação: a entrada é a mensagem de entrada, a saída é a
   * de saída, e os códigos de falha são os erros.
   */
  public record Operation(String id, String name, Map<String, Object> input,
      Map<String, Object> output, List<String> errors) {

    public Operation {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(input, "input");
      Objects.requireNonNull(output, "output");
      errors = List.copyOf(errors);
    }

    static Operation of(ActivityType activity) {
      return new Operation(activity.key(), activity.title(), activity.input(),
          activity.output(), activity.failureCodes());
    }
  }

  public EmbeddedInterface {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    operations = List.copyOf(operations);
  }

  /**
   * As interfaces embutidas, com as atividades na ordem do catálogo. A guiada
   * fica de fora: ela não é operação, e sim o meio de chamar a do processo.
   */
  public static List<EmbeddedInterface> of(List<ActivityType> activities) {
    return List.of(
        new EmbeddedInterface(OperationRefs.CATALOG_INTERFACE,
            "Atividades do catálogo",
            activities.stream()
                .filter(activity -> !activity.guidedByOperation())
                .map(Operation::of).toList()),
        new EmbeddedInterface(OperationRefs.PLATFORM_INTERFACE,
            "Mensagens da plataforma", List.of()));
  }
}
