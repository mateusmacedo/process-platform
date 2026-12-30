package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import io.smallrye.mutiny.Uni;

/** O gasto que acompanha a configuração. */
class ReadMonthlySpendTest {

  private static final Instant LAST_SECOND = Instant
      .parse("2027-01-31T23:59:59Z");

  @Test
  void readsTheSpendOfTheCurrentMonthOfTheWorkspaceInUtc() {
    List<String> asked = new ArrayList<>();
    Spending spending = (workspace, at) -> {
      asked.add(workspace.value() + " " + at);
      return Uni.createFrom().item(new MonthlySpend(1_200, 10_000_000));
    };

    ReadMonthlySpend.Summary summary = awaitResult(new ReadMonthlySpend(
        spending, Clock.fixed(LAST_SECOND, ZoneOffset.ofHours(3)))
        .execute(AssistanceSettings.untouched(Scenario.WORKSPACE)));

    assertEquals(new ReadMonthlySpend.Summary(YearMonth.of(2027, 1),
        new MonthlySpend(1_200, 10_000_000)), summary);
    assertEquals(List.of(Scenario.WORKSPACE.value() + " " + LAST_SECOND),
        asked);
  }
}
