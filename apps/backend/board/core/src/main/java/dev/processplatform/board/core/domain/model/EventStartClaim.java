package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * O que um vínculo por evento em uso segura no workspace: o processo, que só
 * um vínculo por evento inicia, e cada nome de mensagem dos Inícios dele, que
 * só um processo recebe. O sinal não tem dono e pode iniciar vários
 * processos.
 */
public record EventStartClaim(Subject subject, String name, BoardId board,
    BindingKey key) {

  public enum Subject {
    PROCESS,
    MESSAGE
  }

  public EventStartClaim {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(key, "key");
  }

  /** O que o vínculo da chave segura com esses Inícios do processo. */
  public static List<EventStartClaim> of(BoardId board, BindingKey key,
      String processId, List<ProcessStart> starts) {
    List<EventStartClaim> claims = new ArrayList<>();
    claims.add(new EventStartClaim(Subject.PROCESS, processId, board, key));
    Set<String> messages = new LinkedHashSet<>();
    for (ProcessStart start : starts) {
      start.messageName().ifPresent(messages::add);
    }
    for (String message : messages) {
      claims.add(new EventStartClaim(Subject.MESSAGE, message, board, key));
    }
    return List.copyOf(claims);
  }

  /** Diz se os dois pedem o mesmo processo ou a mesma mensagem. */
  public boolean isAbout(EventStartClaim other) {
    return subject == other.subject && name.equals(other.name);
  }

  private boolean hasOwnerOf(EventStartClaim other) {
    return board.equals(other.board) && key.equals(other.key);
  }

  /**
   * O que a gravação de uma versão muda nas reservas do workspace: as que a
   * versão nova segura e as que só a anterior segurava.
   */
  public record Changes(List<EventStartClaim> held,
      List<EventStartClaim> released) {

    public Changes {
      held = List.copyOf(held);
      released = List.copyOf(released);
    }

    /** A gravação que não toca reserva nenhuma, como a de um vínculo por coluna. */
    public static Changes none() {
      return new Changes(List.of(), List.of());
    }

    public static Changes between(Optional<BoardBindingVersion> previous,
        BoardBindingVersion next) {
      List<EventStartClaim> held = next.claims();
      List<EventStartClaim> released = new ArrayList<>(
          previous.map(BoardBindingVersion::claims).orElse(List.of()));
      released.removeAll(held);
      return new Changes(held, released);
    }
  }

  /** O que outro vínculo já segura, com o nome do quadro dele. */
  public record Held(EventStartClaim claim, String boardName) {
    public Held {
      Objects.requireNonNull(claim, "claim");
      Objects.requireNonNull(boardName, "boardName");
    }

    /** Diz se a reserva é de outro vínculo e impede uma das pedidas. */
    boolean blocks(List<EventStartClaim> wanted) {
      for (EventStartClaim each : wanted) {
        if (claim.isAbout(each) && !claim.hasOwnerOf(each)) {
          return true;
        }
      }
      return false;
    }
  }
}
