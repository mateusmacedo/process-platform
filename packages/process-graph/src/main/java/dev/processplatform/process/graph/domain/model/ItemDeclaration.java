package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A estrutura de um dado do processo, o {@code ItemDefinition} do BPMN: se é
 * de informação ou físico, se é uma coleção e os campos dela, no recorte de
 * JSON Schema do ADR 0035. A estrutura é a de cada valor, e {@code collection}
 * diz que há vários: a marca nunca contradiz o tipo do dado.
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
  public record Structure(List<? extends ItemField> fields) {

    public Structure {
      fields = ItemFields.withoutRepeatedNames(fields);
    }
  }

  public ItemDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** Os campos da estrutura, de qualquer tipo; vazio sem estrutura. */
  public List<ItemField> fields() {
    return structure == null ? List.of() : List.copyOf(structure.fields());
  }

  /**
   * Só os campos simples da raiz da estrutura, os que uma chave de correlação
   * compara. O objeto e a lista ficam de fora: quem precisa de cada campo lê
   * {@link #fields()}.
   */
  public List<ActivityField> properties() {
    List<ActivityField> simple = new ArrayList<>();
    for (ItemField field : fields()) {
      if (field instanceof ActivityField property) {
        simple.add(property);
      }
    }
    return List.copyOf(simple);
  }
}
