package dev.processplatform.process.graph.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A estrutura de um dado do processo, o {@code ItemDefinition} do BPMN: se é
 * de informação ou físico, se é uma coleção e os campos dela, no recorte de
 * JSON Schema do ADR 0035.
 *
 * <p>
 * NOTE: {@code structure} é {@code null} no item sem estrutura declarada
 * ({@code structureRef} [0..1]).
 */
public record ItemDeclaration(String id, Kind kind, boolean collection,
    Structure structure, List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  /** O {@code itemKind} do BPMN. */
  public enum Kind {
    INFORMATION("information"),
    PHYSICAL("physical");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Kind> fromValue(String value) {
      for (Kind kind : values()) {
        if (kind.value.equals(value)) {
          return Optional.of(kind);
        }
      }
      return Optional.empty();
    }
  }

  /** Os campos do objeto, na ordem em que o documento os declara. */
  public record Structure(List<ActivityField> properties) {

    public Structure {
      properties = List.copyOf(properties);
      Set<String> names = new HashSet<>();
      for (ActivityField field : properties) {
        if (!names.add(field.name())) {
          throw new IllegalArgumentException(
              "a estrutura repete o campo " + field.name());
        }
      }
    }
  }

  public ItemDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** Os campos da estrutura, vazio sem estrutura. */
  public List<ActivityField> properties() {
    return structure == null ? List.of() : structure.properties();
  }
}
