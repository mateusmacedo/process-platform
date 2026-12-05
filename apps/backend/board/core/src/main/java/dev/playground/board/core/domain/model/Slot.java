package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Onde o cartão entra na coluna de destino: a posição dele, a coluna como fica
 * depois de dar o lugar e os vizinhos que mudaram de posição para abrir espaço.
 *
 * <p>
 * NOTE: a coluna muda só quando o fim dela avança, porque o cartão vai para o
 * fim ou porque o trecho redistribuído chega até ele. Os vizinhos só existem
 * quando não há chave livre entre dois cartões (ADR 0037): até {@link #REACH}
 * de cada lado da fenda recebem posições novas, distribuídas entre os cartões
 * logo fora do trecho.
 */
public record Slot(Column column, Position position, List<Card> shifted) {

  /** Quantos vizinhos de cada lado da fenda são redistribuídos. */
  public static final int REACH = 10;

  /**
   * Quantos cartões ler antes do cartão de referência para redistribuir: o
   * trecho, o cartão logo fora dele e o que está sendo movido, quando é da
   * mesma coluna.
   */
  public static final int PRECEDING_READ = REACH + 2;

  /**
   * Quantos cartões ler depois do cartão de referência, que já é o primeiro do
   * trecho de depois da fenda.
   */
  public static final int FOLLOWING_READ = REACH + 1;

  public Slot {
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(position, "position");
    shifted = List.copyOf(shifted);
  }

  /** O fim da coluna, depois de todos os cartões que ela já recebeu no fim. */
  public static Slot atEnd(Column column) {
    Column.Appended appended = column.append();
    return new Slot(appended.column(), appended.position(), List.of());
  }

  /**
   * Logo antes de {@code next} e depois de {@code previous}, ausente quando
   * {@code next} é o primeiro da coluna; vazio quando não há chave livre entre
   * os dois.
   */
  public static Optional<Slot> before(Column column, Card next,
      Optional<Card> previous) {
    Optional<Position> position = previous.isEmpty()
        ? Position.before(next.position())
        : Position.between(previous.get().position(), next.position());
    return position.map(found -> new Slot(column, found, List.of()));
  }

  /**
   * Logo antes de {@code next}, redistribuindo o trecho em volta da fenda.
   * {@code preceding} e {@code following} são os cartões antes e depois de
   * {@code next}, do mais próximo ao mais distante, lidos até
   * {@link #PRECEDING_READ} e {@link #FOLLOWING_READ}; {@code moving} sai deles
   * quando é da mesma coluna. Recusa com {@code conflict} quando nem o trecho
   * inteiro tem chaves livres.
   */
  public static Slot spreading(Column column, Card moving, Card next,
      List<Card> preceding, List<Card> following) {
    Stretch stretch = Stretch.around(next, without(moving, preceding),
        without(moving, following));
    List<Position> positions = Position
        .spread(stretch.floor(), stretch.ceiling(), stretch.size())
        .orElseThrow(() -> BoardError.conflict("Não há mais espaço entre"
            + " esses cartões da coluna " + column.name() + "."));
    List<Card> shifted = new ArrayList<>();
    int index = 0;
    for (Card earlier : stretch.earlier()) {
      shiftIfMoved(shifted, earlier, positions.get(index));
      index++;
    }
    Position chosen = positions.get(index);
    index++;
    for (Card later : stretch.later()) {
      shiftIfMoved(shifted, later, positions.get(index));
      index++;
    }
    Column placed = stretch.ceiling() == null
        ? column.extendEndTo(positions.get(positions.size() - 1))
        : column;
    return new Slot(placed, chosen, shifted);
  }

  private static void shiftIfMoved(List<Card> shifted, Card card,
      Position position) {
    if (!card.position().equals(position)) {
      shifted.add(card.shiftedTo(position));
    }
  }

  private static List<Card> without(Card moving, List<Card> cards) {
    List<Card> others = new ArrayList<>();
    for (Card card : cards) {
      if (!card.id().equals(moving.id())) {
        others.add(card);
      }
    }
    return others;
  }

  /**
   * O trecho redistribuído: {@code earlier} antes da fenda, em ordem, e
   * {@code later} depois dela, começando pelo cartão de referência.
   * {@code floor} e {@code ceiling} são as posições dos cartões logo fora do
   * trecho, nulas no começo e no fim da coluna.
   */
  private record Stretch(Position floor, List<Card> earlier, List<Card> later,
      Position ceiling) {

    static Stretch around(Card next, List<Card> before, List<Card> after) {
      List<Card> earlier = new ArrayList<>(
          before.subList(0, Math.min(REACH, before.size())));
      Collections.reverse(earlier);
      Position floor = before.size() > REACH
          ? before.get(REACH).position()
          : null;
      int laterFollowing = REACH - 1;
      List<Card> later = new ArrayList<>();
      later.add(next);
      later.addAll(after.subList(0, Math.min(laterFollowing, after.size())));
      Position ceiling = after.size() > laterFollowing
          ? after.get(laterFollowing).position()
          : null;
      return new Stretch(floor, earlier, later, ceiling);
    }

    int size() {
      return earlier.size() + 1 + later.size();
    }
  }
}
