/** O relógio dos eventos de borda na simulação: o que está armado na etapa aberta e o que a trilha conta dele. */

/** O tempo de um relógio, com a expressão já calculada: a data, a duração ou a repetição, em ISO 8601. */
export interface BoundaryClock {
  readonly timeDate: string | null;
  readonly timeDuration: string | null;
  readonly timeCycle: string | null;
  /** O número da ocorrência que o relógio espera, a partir de 1; só a repetição tem. */
  readonly occurrence: number | null;
}

/** Um evento de borda de tempo que espera vencer enquanto a etapa está aberta. */
export interface OpenBoundaryTimer extends BoundaryClock {
  /** O id do evento de borda. */
  readonly id: string;
  readonly name: string;
  readonly interrupting: boolean;
}

/** O relógio começou a contar; na repetição, há um destes por ocorrência. */
export interface BoundaryTimerArmedEffect extends BoundaryClock {
  readonly type: 'boundary-timer-armed';
  readonly step: string;
  readonly token: string;
  readonly exception: string;
  readonly exceptionName: string;
}

/** A etapa reabriu, ou passou ao item seguinte do "para cada", e o relógio seguiu com o vencimento que já tinha. */
export interface BoundaryTimerCarriedEffect {
  readonly type: 'boundary-timer-carried';
  readonly step: string;
  readonly token: string;
  readonly exception: string;
}

/** O gatilho do evento de borda aconteceu sem ninguém o acionar. */
export interface BoundaryTriggeredEffect {
  readonly type: 'boundary-triggered';
  readonly step: string;
  readonly name: string;
  readonly exception: string;
  readonly exceptionName: string;
  readonly interrupting: boolean;
  /** As atividades automáticas que o disparo mandou cancelar. */
  readonly cancelledActivities: readonly string[];
  /** Os itens do "para cada" que não terminaram. */
  readonly cancelledItems: number;
  readonly occurrence: number | null;
}

export type BoundaryTrailEffect =
  | BoundaryTimerArmedEffect
  | BoundaryTimerCarriedEffect
  | BoundaryTriggeredEffect;
