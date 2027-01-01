package dev.processplatform.inference.domain.model;

/** Por que o laço parou. */
public enum LoopEnd {
  /** O modelo respondeu sem pedir ferramenta. */
  FINISHED,
  /** A volta não se completou; o estado dela diz o motivo. */
  PROVIDER,
  /** O serviço negou a volta ou a chamada, ou interrompeu. */
  GATE,
  TURN_LIMIT,
  PART_LIMIT,
  /** Voltas seguidas em que toda chamada foi recusada. */
  REPEATED_REFUSALS
}
