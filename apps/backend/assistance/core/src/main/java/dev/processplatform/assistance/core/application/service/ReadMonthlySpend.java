package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import io.smallrye.mutiny.Uni;

/**
 * O teto e o comprometido do mês de um espaço, para acompanhar a configuração
 * dele.
 *
 * <p>
 * NOTE: recebe a configuração já lida, porque é a leitura dela que confere quem
 * pede.
 */
public final class ReadMonthlySpend {

  /** O gasto e o mês a que ele se refere. */
  public record Summary(YearMonth month, MonthlySpend spend) {
  }

  private final Spending spending;
  private final Clock clock;

  public ReadMonthlySpend(Spending spending, Clock clock) {
    this.spending = Objects.requireNonNull(spending, "spending");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Summary> execute(AssistanceSettings settings) {
    Instant now = clock.instant();
    return spending.of(settings.workspace(), now)
        .map(spend -> new Summary(MonthlySpend.monthOf(now), spend));
  }
}
