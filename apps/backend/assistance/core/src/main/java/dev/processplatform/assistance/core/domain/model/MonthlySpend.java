package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * O que o espaço já comprometeu no mês com o modelo, o gasto e o reservado em
 * aberto, e o teto dele, em milionésimos de dólar.
 */
public record MonthlySpend(long committedMicros, long limitMicros) {

  /** O mês em que o gasto de {@code at} conta, em UTC. */
  public static YearMonth monthOf(Instant at) {
    return YearMonth.from(at.atZone(ZoneOffset.UTC));
  }

  public boolean isExhausted() {
    return committedMicros >= limitMicros;
  }

  /** Quanto do teto já está comprometido; teto zero conta como cheio. */
  public long usedPercent() {
    if (limitMicros <= 0) {
      return 100;
    }
    return committedMicros * 100 / limitMicros;
  }

  public void requireRoom() {
    if (isExhausted()) {
      throw AssistanceError.spendLimitReached();
    }
  }
}
