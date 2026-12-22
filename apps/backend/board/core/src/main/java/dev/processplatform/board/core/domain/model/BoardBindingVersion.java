package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BindingFact.BindingRemoved;

/**
 * Uma versão do vínculo entre coluna e processo no quadro, a partir de 1. A
 * ativação com outro conteúdo grava a seguinte, e a anterior fica como
 * estava, para a execução que começou nela seguir com ela até o fim. A
 * remoção grava a seguinte inativa, com os termos da que estava em uso: o
 * vínculo deixa de iniciar e de proteger colunas, e o histórico continua.
 *
 * <p>
 * NOTE: na versão inativa, {@code activatedBy} e {@code activatedAt} dizem
 * quem removeu o vínculo, e quando.
 */
public record BoardBindingVersion(BoardId board, BindingKey key, int version,
    BindingTerms terms, String activatedBy, Instant activatedAt,
    boolean active) {

  public BoardBindingVersion {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(terms, "terms");
    Objects.requireNonNull(activatedBy, "activatedBy");
    Objects.requireNonNull(activatedAt, "activatedAt");
    if (version < 1) {
      throw new IllegalArgumentException(
          "a versão do vínculo começa em 1: " + version);
    }
  }

  /** Uma versão em uso, a que a ativação grava. */
  public BoardBindingVersion(BoardId board, BindingKey key, int version,
      BindingTerms terms, String activatedBy, Instant activatedAt) {
    this(board, key, version, terms, activatedBy, activatedAt, true);
  }

  /**
   * A versão como revisão, a que sai no {@code ETag} e volta no {@code If-Match}.
   */
  public Revision revision() {
    return new Revision(version);
  }

  public BindingTrigger trigger() {
    return terms.trigger();
  }

  public ProcessVersionRef process() {
    return terms.process();
  }

  /** O id do vínculo nos fatos: o quadro e a chave. */
  public String aggregateId() {
    return board.value() + "/" + key.value();
  }

  /**
   * A versão seguinte, inativa, com os termos desta; a versão que já está
   * inativa não muda nada.
   */
  public Change<BoardBindingVersion> removed(Authorship by) {
    if (!active) {
      return Change.none(this);
    }
    BoardBindingVersion removal = new BoardBindingVersion(board, key,
        version + 1, terms, by.actor().value(), by.at(), false);
    return Change.of(removal,
        new BindingRemoved(by.occurrence(removal.aggregateId()), board.value(),
            key.value(), removal.version));
  }
}
