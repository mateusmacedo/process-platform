package dev.processplatform.board.core.domain.model;

/**
 * Os tipos de campo do recorte de JSON Schema do tipo de cartão (ADR 0035).
 *
 * <p>
 * NOTE: no esquema, texto é {@code type: string}; número decimal,
 * {@code type: number}; data, {@code type: string} com {@code format: date};
 * sim ou não, {@code type: boolean}; e lista de opções, {@code type: string}
 * com {@code enum}.
 */
public enum CardFieldKind {
  TEXT,
  NUMBER,
  DATE,
  BOOLEAN,
  OPTIONS
}
