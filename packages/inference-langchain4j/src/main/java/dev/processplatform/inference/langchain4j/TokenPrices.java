package dev.processplatform.inference.langchain4j;

/**
 * Os preços de um modelo, em milionésimos de dólar por um milhão de tokens:
 * US$ 2 por milhão é {@code 2_000_000}. O custo é arredondado para cima.
 */
public record TokenPrices(long input, long cacheWrite, long cacheRead,
    long output, LongContext longContext) {

  private static final long TOKENS_PER_PRICE = 1_000_000;
  private static final long FULL_PERCENT = 100;

  public TokenPrices {
    if (input < 1 || output < 1 || cacheWrite < 0 || cacheRead < 0) {
      throw new IllegalArgumentException("o modelo precisa de preço");
    }
  }

  public TokenPrices(long input, long cacheWrite, long cacheRead, long output) {
    this(input, cacheWrite, cacheRead, output, null);
  }

  /** {@code inputTokens} é o total, com o cache lido e escrito. */
  public long costMicros(long inputTokens, long cacheReadTokens,
      long cacheWriteTokens, long outputTokens) {
    long uncached = Math.max(0,
        inputTokens - cacheReadTokens - cacheWriteTokens);
    long inputCost = uncached * input + cacheReadTokens * cacheRead
        + cacheWriteTokens * cacheWrite;
    long outputCost = outputTokens * output;
    boolean isLong = longContext != null
        && inputTokens > longContext.aboveInputTokens();
    long inputPercent = isLong ? longContext.inputPercent() : FULL_PERCENT;
    long outputPercent = isLong ? longContext.outputPercent() : FULL_PERCENT;
    return Math.ceilDiv(
        inputCost * inputPercent + outputCost * outputPercent,
        TOKENS_PER_PRICE * FULL_PERCENT);
  }

  /** O teto: toda a entrada na tarifa de entrada mais cara. */
  public long ceilingMicros(long inputTokens, long maxOutputTokens) {
    long dearest = Math.max(input, cacheWrite);
    return new TokenPrices(dearest, dearest, dearest, output, longContext)
        .costMicros(inputTokens, 0, 0, maxOutputTokens);
  }

  /**
   * A tarifa do pedido grande: acima de {@code aboveInputTokens}, a entrada e a
   * saída custam os percentuais dados sobre o preço normal.
   */
  public record LongContext(long aboveInputTokens, int inputPercent,
      int outputPercent) {
  }
}
