package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;

/**
 * Os vínculos do quadro, cada um na versão em uso, na ordem das chaves.
 */
public record BoardBindings(List<BoardBindingVersion> current) {

  public BoardBindings {
    List<BoardBindingVersion> sorted = new ArrayList<>(current);
    sorted.sort(Comparator.comparing(binding -> binding.key().value()));
    current = List.copyOf(sorted);
  }

  public static BoardBindings none() {
    return new BoardBindings(List.of());
  }

  public Optional<BoardBindingVersion> find(BindingKey key) {
    for (BoardBindingVersion binding : current) {
      if (binding.key().equals(key)) {
        return Optional.of(binding);
      }
    }
    return Optional.empty();
  }

  /**
   * O vínculo do início manual do cartão: o da chave, que precisa existir no
   * quadro, iniciar por coluna e valer para o tipo do cartão; a recusa é
   * {@code binding_invalid}.
   */
  public BoardBindingVersion requireFor(BindingKey key, Card card) {
    Optional<BoardBindingVersion> found = find(key);
    if (found.isEmpty()) {
      throw refused("O quadro não tem o vínculo " + key.value() + ".");
    }
    if (found.get().startsByEvent()) {
      throw refused(named(key)
          + " só inicia por evento: escolha um vínculo por coluna.");
    }
    if (!found.get().trigger().cardType().accepts(card.type())) {
      throw refused(named(key)
          + " não vale para cartões deste tipo.");
    }
    return found.get();
  }

  /**
   * O vínculo que a entrada do cartão na coluna em que ele está dispara: o
   * do tipo do cartão vence o de qualquer tipo, como no painel. A coluna de
   * conclusão do quadro não dispara, nem quando virou a de conclusão depois.
   */
  public Optional<BoardBindingVersion> triggeredBy(Board board, Card card) {
    if (board.isDoneColumn(card.column())) {
      return Optional.empty();
    }
    Optional<BoardBindingVersion> anyType = Optional.empty();
    for (BoardBindingVersion binding : current) {
      BindingTrigger trigger = binding.trigger();
      if (!trigger.firesFor(card)) {
        continue;
      }
      if (trigger.cardType().isSpecific()) {
        return Optional.of(binding);
      }
      anyType = Optional.of(binding);
    }
    return anyType;
  }

  /**
   * O movimento com o início da execução, quando uma pessoa põe o cartão
   * numa coluna de gatilho. O cartão que já tem execução, o que executa
   * etapa delegada de outro cartão, o que fica na mesma coluna e o movimento
   * de uma regra do quadro seguem sem início.
   */
  public CardMove startingOnEntry(Card read, CardMove move, Board board,
      RunId run, CommandContext context, Authorship by) {
    boolean byPerson = !context.actor().isSystem();
    boolean free = read.run().isEmpty() && read.delegation().isEmpty();
    Card moved = move.card().state();
    boolean entered = !move.isEmpty() && !moved.isIn(read.column());
    if (!byPerson || !free || !entered) {
      return move;
    }
    Optional<BoardBindingVersion> binding = triggeredBy(board, moved);
    if (binding.isEmpty()) {
      return move;
    }
    CardRunning.Start start = new CardRunning.Start(run, binding.get(),
        RunTrigger.COLUMN);
    return move.andThen(
        card -> CardRunning.reserve(card, start, context, by));
  }

  /**
   * O cartão que uma pessoa cria numa coluna de gatilho nasce com a execução
   * reservada e o pedido de início, como no movimento: entrar na coluna pela
   * criação também é entrar nela.
   */
  public Change<Card> startingOnBirth(Change<Card> born, Board board,
      RunId run, CommandContext context, Authorship by) {
    if (context.actor().isSystem()) {
      return born;
    }
    Optional<BoardBindingVersion> binding = triggeredBy(board, born.state());
    if (binding.isEmpty()) {
      return born;
    }
    CardRunning.Start start = new CardRunning.Start(run, binding.get(),
        RunTrigger.COLUMN);
    return born.andThen(card -> CardRunning.reserve(card, start, context, by));
  }

  /**
   * Recusa com {@code column_in_use} a remoção da coluna que a versão em uso
   * de um vínculo cita: como gatilho, como destino de marco ou protegida.
   */
  public void requireUnused(Column column) {
    for (BoardBindingVersion binding : current) {
      if (binding.terms().references(column.id())) {
        throw BoardError.columnInUse("A coluna " + column.name()
            + " é usada pelo vínculo " + binding.key().value()
            + ": ative uma versão do vínculo sem ela antes de removê-la.");
      }
    }
  }

  /** Recusa a exclusão do quadro com um vínculo por evento em uso. */
  public void requireNoEventStart() {
    for (BoardBindingVersion binding : current) {
      if (binding.startsByEvent()) {
        throw BoardError.conflict(named(binding.key())
            + " inicia o processo por evento: remova-o antes de excluir o"
            + " quadro.");
      }
    }
  }

  private static BoardError refused(String message) {
    return BoardError.bindingInvalid(message,
        List.of(new FieldRefusal("bindingKey", message)));
  }

  private static String named(BindingKey key) {
    return "O vínculo " + key.value();
  }
}
