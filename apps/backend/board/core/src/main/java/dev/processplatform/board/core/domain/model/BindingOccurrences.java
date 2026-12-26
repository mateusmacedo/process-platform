package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * O que houve com as ocorrências de um vínculo que não viraram cartão:
 * quantas esperam vaga na coluna e as recusadas, por código.
 */
public record BindingOccurrences(int waiting, List<Refused> refused) {

  /** Quantas o quadro recusou com esse código e quando foi a última. */
  public record Refused(String code, int count, Instant lastAt) {
    public Refused {
      Objects.requireNonNull(code, "code");
      Objects.requireNonNull(lastAt, "lastAt");
    }
  }

  public BindingOccurrences {
    refused = List.copyOf(refused);
  }

  public static BindingOccurrences none() {
    return new BindingOccurrences(0, List.of());
  }

  /** O vínculo sem nada a mostrar sobre as ocorrências dele. */
  public boolean isEmpty() {
    return waiting == 0 && refused.isEmpty();
  }
}
