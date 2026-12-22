package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;

/**
 * O catálogo de tipos de cartão de um quadro, na ordem em que os tipos foram
 * criados, com as regras que olham mais de um tipo.
 *
 * <p>
 * NOTE: o nome {@value #STANDARD_NAME} é o do tipo padrão, o do cartão sem
 * tipo do catálogo, e não serve a um tipo, como no painel. Dois pedidos
 * simultâneos podem criar tipos de mesmo nome: a regra lê o catálogo, e não
 * há guarda do nome na gravação, como nas regras de várias colunas.
 */
public final class BoardCardTypes {

  public static final String STANDARD_NAME = "Cartão";
  private static final Comparator<CardType> CREATION_ORDER = Comparator
      .comparing(CardType::createdAt)
      .thenComparing(type -> type.id().value());

  private final List<CardType> types;

  public BoardCardTypes(List<CardType> types) {
    List<CardType> ordered = new ArrayList<>(types);
    ordered.sort(CREATION_ORDER);
    this.types = List.copyOf(ordered);
  }

  public List<CardType> ordered() {
    return types;
  }

  public Optional<CardType> find(CardTypeId id) {
    for (CardType type : types) {
      if (type.id().equals(id)) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }

  public CardType require(CardTypeId id) {
    return find(id).orElseThrow(
        () -> BoardError.notFound("Tipo de cartão não encontrado"));
  }

  /**
   * Recusa com {@code conflict} o nome de outro tipo do catálogo ou o do tipo
   * padrão, sem contar espaços nas pontas, maiúsculas e acentos.
   */
  public void requireNameFree(String name, Optional<CardTypeId> renamed) {
    String wanted = Text.key(name);
    if (wanted.equals(Text.key(STANDARD_NAME))) {
      throw BoardError.conflict("O nome " + STANDARD_NAME
          + " é do tipo padrão. Escolha outro nome para o tipo.");
    }
    for (CardType type : types) {
      boolean other = renamed.isEmpty() || !renamed.get().equals(type.id());
      if (other && type.nameKey().equals(wanted)) {
        throw BoardError.conflict("O quadro já tem o tipo " + type.name()
            + ". Escolha outro nome.");
      }
    }
  }
}
