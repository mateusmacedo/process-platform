package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * Um parceiro do workspace: a empresa ({@code PartnerEntity} do BPMN) ou o
 * papel ({@code PartnerRole}) com que os processos conversam, com o nome
 * (até 80 caracteres), a descrição (até 2.000) e os valores de extensão.
 *
 * <p>
 * NOTE: {@code description} falta ({@code null}) quando vazia. O nome é único
 * entre os parceiros do mesmo tipo no workspace, e a porta {@code Partners} o
 * reserva. {@code revision} é a revisão gravada, que a gravação seguinte
 * confere; o parceiro novo nasce na 1.
 */
public record Partner(PartnerId id, WorkspaceId workspace, PartnerType type,
    String name, String description, PartnerExtensions extensions,
    Instant createdAt, Instant updatedAt, long revision) {

  static final int MAX_NAME_LENGTH = 80;
  static final int MAX_DESCRIPTION_LENGTH = 2_000;

  public Partner {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(extensions, "extensions");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    if (revision < 1) {
      throw new IllegalArgumentException(
          "a revisão do parceiro começa em 1: " + revision);
    }
    name = requireName(name);
    description = tidyDescription(description);
  }

  public static Partner create(PartnerId id, WorkspaceId workspace,
      PartnerType type, String name, String description,
      PartnerExtensions extensions, Instant now) {
    return new Partner(id, workspace, type, name, description, extensions, now,
        now, 1);
  }

  /**
   * O parceiro com as mudanças, na revisão seguinte; o mesmo parceiro quando
   * nada muda. O tipo não muda.
   */
  public Partner change(PartnerChanges changes, Instant now) {
    Partner changed = new Partner(id, workspace, type,
        keepOrReplace(changes.name(), name),
        keepOrReplace(changes.description(), description),
        keepOrReplace(changes.extensions(), extensions), createdAt, now,
        revision + 1);
    if (changed.saysTheSameAs(this)) {
      return this;
    }
    return changed;
  }

  /**
   * Recusa com {@code precondition_failed} a mudança feita sobre uma revisão
   * que já não é a gravada.
   */
  public void requireRevision(long expected) {
    if (revision != expected) {
      throw ProcessError.preconditionFailed("O parceiro mudou desde a última "
          + "leitura. Recarregue e tente de novo.");
    }
  }

  /** O nome sem espaços nas pontas e sem diferença de maiúsculas. */
  public String nameKey() {
    return Names.key(name);
  }

  private boolean saysTheSameAs(Partner other) {
    return name.equals(other.name)
        && Objects.equals(description, other.description)
        && extensions.equals(other.extensions);
  }

  private static <T> T keepOrReplace(T change, T current) {
    return change == null ? current : change;
  }

  private static String requireName(String name) {
    if (Names.isBlank(name)) {
      throw ProcessError.invalidInput("Informe o nome do parceiro.");
    }
    String trimmed = Names.trim(name);
    if (trimmed.length() > MAX_NAME_LENGTH) {
      throw ProcessError.invalidInput("O nome do parceiro tem no máximo "
          + MAX_NAME_LENGTH + " caracteres.");
    }
    return trimmed;
  }

  private static String tidyDescription(String description) {
    if (Names.isBlank(description)) {
      return null;
    }
    String trimmed = Names.trim(description);
    if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
      throw ProcessError.invalidInput("A descrição do parceiro tem no máximo "
          + MAX_DESCRIPTION_LENGTH + " caracteres.");
    }
    return trimmed;
  }
}
