import type { RunWaiting } from './records';

/** O fato que tira cada espera sem pessoa; a que falta aqui não é simulada. */
export const WITHDRAWN_FACTS: Readonly<Partial<Record<RunWaiting, string>>> = {
  activity: 'run.activity-withdrawn.v1',
  message: 'run.message-wait-withdrawn.v1',
  signal: 'run.signal-wait-withdrawn.v1',
  time: 'run.timer-withdrawn.v1',
};
