package dev.processplatform.board.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * O que dispara a automação: um evento de integração, identificado pelo tipo
 * e pela versão, ou uma agenda por intervalo simples.
 *
 * <p>
 * NOTE: a agenda guarda um intervalo simples (de 1 minuto a 31 dias) e a
 * coluna de origem; a cada disparo, a varredura do consumidor leva as ações a
 * cada cartão dessa coluna (ADR 0047).
 */
public sealed interface AutomationTrigger {

  /** Eventos de integração que uma automação pode ouvir. */
  List<String> KNOWN_EVENTS = List.of("card.created.v1", "card.moved.v1",
      "card.archived.v1", "task.decided.v1", "run.closed.v1");

  record Event(String type, int version) implements AutomationTrigger {

    public Event {
      Objects.requireNonNull(type, "type");
    }

    public boolean isKnown() {
      return KNOWN_EVENTS.contains(type + ".v" + version);
    }
  }

  record Schedule(Duration interval, ColumnId sourceColumn)
      implements
        AutomationTrigger {

    public static final Duration MIN_INTERVAL = Duration.ofMinutes(1);
    public static final Duration MAX_INTERVAL = Duration.ofDays(31);

    public Schedule {
      Objects.requireNonNull(interval, "interval");
      Objects.requireNonNull(sourceColumn, "sourceColumn");
    }

    public boolean isAllowed() {
      return interval.compareTo(MIN_INTERVAL) >= 0
          && interval.compareTo(MAX_INTERVAL) <= 0;
    }

    /**
     * O primeiro instante da grade {@code anchor + k * interval} estritamente
     * depois de {@code now}. Os disparos perdidos não se acumulam: um relógio
     * atrasado ou um intervalo longo pulam para o próximo ponto da grade.
     *
     * <p>
     * WHY: a grade anda em segundos inteiros (a persistência guarda o instante
     * com segundo de precisão), e por isso âncora e agora são truncados antes
     * do cálculo. Assim, o cálculo não depende de quantos disparos passaram.
     */
    public Instant nextFireAfter(Instant anchor, Instant now) {
      if (anchor.isAfter(now)) {
        return anchor;
      }
      Instant start = anchor.truncatedTo(ChronoUnit.SECONDS);
      long intervalSeconds = interval.getSeconds();
      long elapsedSeconds = Duration.between(start,
          now.truncatedTo(ChronoUnit.SECONDS)).getSeconds();
      long steps = elapsedSeconds / intervalSeconds + 1;
      return start.plusSeconds(steps * intervalSeconds);
    }
  }
}
