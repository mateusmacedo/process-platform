package dev.processplatform.inference.domain.model;

/** Como terminou uma volta. */
public enum TurnStatus {
  COMPLETED,
  REFUSED,
  TRUNCATED,
  /** O fornecedor mandou uma chamada que não se deixa ler. */
  OUT_OF_SHAPE,
  LIMITED,
  UNAVAILABLE,
  /** Credencial, cobrança ou modelo recusado: repetir não resolve. */
  MISCONFIGURED
}
