package dev.processplatform.assistance.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.assistance.core.application.service.ReadMonthlySpend;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;

/**
 * A configuração do espaço; sem escolha, sem fornecedor.
 *
 * <p>
 * NOTE: o teto e o comprometido são do mês {@code spendMonth}, em milionésimos
 * de dólar, e os três faltam para quem não tem {@code workspace:manage} e
 * quando o gasto não pôde ser lido.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SettingsResponse(boolean enabled, String provider,
    @Schema(
        description = SettingsResponse.SPEND_LIMIT) Long spendLimitMicrosUsd,
    @Schema(
        description = SettingsResponse.SPEND_COMMITTED) Long spendCommittedMicrosUsd,
    @Schema(description = SettingsResponse.SPEND_MONTH) String spendMonth) {

  private static final String ONLY_ADMINISTRATOR = " Só vai para quem tem workspace:manage.";

  static final String SPEND_LIMIT = "Teto de gasto do mês, em milionésimos de dólar."
      + ONLY_ADMINISTRATOR;
  static final String SPEND_COMMITTED = "Gasto e reservado do mês, em milionésimos de dólar."
      + ONLY_ADMINISTRATOR;
  static final String SPEND_MONTH = "Mês dos valores, aaaa-mm, em UTC."
      + ONLY_ADMINISTRATOR;

  static SettingsResponse of(AssistanceSettings settings,
      ReadMonthlySpend.Summary summary) {
    String provider = settings.provider() == null
        ? null
        : settings.provider().value();
    if (summary == null) {
      return new SettingsResponse(settings.enabled(), provider, null, null,
          null);
    }
    return new SettingsResponse(settings.enabled(), provider,
        summary.spend().limitMicros(), summary.spend().committedMicros(),
        summary.month().toString());
  }
}
