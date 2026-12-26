package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Uma versão imutável de uma atividade automática do catálogo de
 * {@code packages/contracts} (ADR 0044): versão nova é entrada nova, e as
 * duas convivem.
 *
 * <p>
 * NOTE: {@code input} e {@code output} são os esquemas no recorte do ADR 0035,
 * como árvores JSON de mapas, listas e valores simples, devolvidas como
 * estão a quem lê o catálogo. {@code failureCodes} são os códigos de falha que
 * a atividade pode devolver. Na atividade {@code guidedByOperation}, os
 * esquemas são vazios: os campos são os da operação que o bloco escolheu.
 */
public record ActivityType(String name, int version, String title,
    String description, ActivityCategory category,
    ConnectionType connectionType, String profile, boolean safeToRepeat,
    int timeoutSeconds, int heartbeatSeconds, Retry retry,
    Map<String, Object> input, Map<String, Object> output,
    List<String> failureCodes, boolean guidedByOperation) {

  /** A política de tentativa do Temporal para a falha transitória. */
  public record Retry(int initialIntervalSeconds, double backoffCoefficient,
      int maximumIntervalSeconds, int maximumAttempts) {
  }

  public ActivityType {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(connectionType, "connectionType");
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(retry, "retry");
    Objects.requireNonNull(input, "input");
    Objects.requireNonNull(output, "output");
    failureCodes = List.copyOf(failureCodes);
    if (version < 1) {
      throw new IllegalArgumentException(
          "a versão da atividade começa em 1: " + version);
    }
  }

  /** A atividade com a entrada, a saída e as falhas do próprio catálogo. */
  public ActivityType(String name, int version, String title,
      String description, ActivityCategory category,
      ConnectionType connectionType, String profile, boolean safeToRepeat,
      int timeoutSeconds, int heartbeatSeconds, Retry retry,
      Map<String, Object> input, Map<String, Object> output,
      List<String> failureCodes) {
    this(name, version, title, description, category, connectionType, profile,
        safeToRepeat, timeoutSeconds, heartbeatSeconds, retry, input, output,
        failureCodes, false);
  }

  /** A atividade cuja entrada no catálogo não diz os códigos de falha. */
  public ActivityType(String name, int version, String title,
      String description, ActivityCategory category,
      ConnectionType connectionType, String profile, boolean safeToRepeat,
      int timeoutSeconds, int heartbeatSeconds, Retry retry,
      Map<String, Object> input, Map<String, Object> output) {
    this(name, version, title, description, category, connectionType, profile,
        safeToRepeat, timeoutSeconds, heartbeatSeconds, retry, input, output,
        List.of());
  }

  /** O nome versionado, que é o nome da atividade no Temporal. */
  public String key() {
    return name + ".v" + version;
  }
}
