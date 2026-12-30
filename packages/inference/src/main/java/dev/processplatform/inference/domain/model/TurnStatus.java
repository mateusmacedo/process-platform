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
  /** Credencial recusada ou modelo inexistente: repetir não resolve. */
  MISCONFIGURED
}
