package dev.processplatform.process.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.process.core.domain.model.PartnerChanges;
import dev.processplatform.process.core.domain.model.PartnerExtensions;

/**
 * O que muda no parceiro: o campo que falta fica como está; {@code null} ou o
 * texto vazio tiram a descrição, e {@code null} ou o objeto vazio tiram as
 * extensões, que são trocadas inteiras. O tipo não muda e, quando vem, precisa
 * ser o do parceiro.
 *
 * <p>
 * WHY: classe com setters, e não record, porque o Jackson só chama o setter do
 * campo que veio no corpo: a descrição ausente fica nula (mantém) e o
 * {@code null} explícito vira texto vazio (tira), sem {@code Optional}; as
 * extensões seguem a mesma ideia.
 */
public final class ChangePartnerRequest {

  @Schema(nullable = true)
  private String type;

  @Schema(nullable = true)
  private String name;

  @Schema(nullable = true)
  private String description;

  @Schema(nullable = true)
  private Map<String, Object> extensionElements;

  public String type() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public void setName(String name) {
    this.name = name;
  }

  public void setDescription(String description) {
    this.description = description == null ? "" : description;
  }

  public void setExtensionElements(Map<String, Object> extensionElements) {
    this.extensionElements = extensionElements == null
        ? Map.of()
        : extensionElements;
  }

  PartnerChanges changes() {
    PartnerExtensions extensions = extensionElements == null
        ? null
        : PartnerExtensions.of(extensionElements);
    return new PartnerChanges(name, description, extensions);
  }
}
