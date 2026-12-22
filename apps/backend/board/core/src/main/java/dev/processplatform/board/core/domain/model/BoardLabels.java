package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;

/**
 * O catálogo de etiquetas de um quadro, na ordem em que foram criadas, com as
 * regras que olham mais de uma etiqueta.
 *
 * <p>
 * NOTE: o nome é único no catálogo, sem contar espaços nas pontas, maiúsculas
 * e acentos, como no painel; o teto de {@value #MAX_LABELS} etiquetas deixa o
 * item do quadro, que guarda o catálogo, longe dos 400 KB do DynamoDB.
 */
public record BoardLabels(List<Label> ordered) {

  public static final int MAX_LABELS = 50;

  public BoardLabels {
    ordered = List.copyOf(ordered);
  }

  public static BoardLabels none() {
    return new BoardLabels(List.of());
  }

  public Optional<Label> find(LabelId id) {
    for (Label label : ordered) {
      if (label.id().equals(id)) {
        return Optional.of(label);
      }
    }
    return Optional.empty();
  }

  public Label require(LabelId id) {
    return find(id)
        .orElseThrow(() -> BoardError.notFound("Etiqueta não encontrada"));
  }

  public boolean has(LabelId id) {
    return find(id).isPresent();
  }

  /**
   * A etiqueta com o nome, sem contar espaços nas pontas, maiúsculas e
   * acentos.
   */
  public Optional<Label> named(String name) {
    String wanted = Text.key(name);
    for (Label label : ordered) {
      if (label.nameKey().equals(wanted)) {
        return Optional.of(label);
      }
    }
    return Optional.empty();
  }

  /** O catálogo com a etiqueta nova no fim. */
  BoardLabels with(Label label) {
    if (ordered.size() >= MAX_LABELS) {
      throw BoardError.conflict(
          "O quadro tem no máximo " + MAX_LABELS + " etiquetas.");
    }
    requireNameFree(label);
    List<Label> grown = new ArrayList<>(ordered);
    grown.add(label);
    return new BoardLabels(grown);
  }

  /** O catálogo com a etiqueta trocada no mesmo lugar. */
  BoardLabels replaced(Label label) {
    requireNameFree(label);
    List<Label> changed = new ArrayList<>();
    for (Label current : ordered) {
      changed.add(current.id().equals(label.id()) ? label : current);
    }
    return new BoardLabels(changed);
  }

  BoardLabels without(LabelId id) {
    List<Label> kept = new ArrayList<>();
    for (Label current : ordered) {
      if (!current.id().equals(id)) {
        kept.add(current);
      }
    }
    return new BoardLabels(kept);
  }

  private void requireNameFree(Label label) {
    for (Label current : ordered) {
      boolean other = !current.id().equals(label.id());
      if (other && current.nameKey().equals(label.nameKey())) {
        throw BoardError.conflict("O quadro já tem a etiqueta "
            + current.name() + ". Escolha outro nome.");
      }
    }
  }
}
