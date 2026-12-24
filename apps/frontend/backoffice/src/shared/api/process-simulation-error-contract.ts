/** Os acontecimentos da trilha sobre erros BPMN: lançado, capturado, sem captura e subindo para quem chamou. */
import type { UnknownRecord } from '@/shared/process/stored-values';

/** De onde o erro veio: um Fim de erro, a falha de uma atividade ou o subprocesso chamado. */
export type ErrorOrigin = 'event' | 'activity' | 'child';

export interface ErrorThrownEffect {
  readonly type: 'error-thrown';
  readonly step: string;
  readonly name: string;
  readonly errorCode: string | null;
  readonly errorName: string;
  readonly origin: ErrorOrigin;
}

export interface ErrorCaughtEffect {
  readonly type: 'error-caught';
  readonly step: string;
  readonly name: string;
  /** O id da borda que capturou. */
  readonly exception: string;
  readonly exceptionName: string;
  readonly errorCode: string | null;
}

export interface ErrorUnresolvedEffect {
  readonly type: 'error-unresolved';
  readonly step: string;
  readonly name: string;
  readonly token: string;
  readonly errorCode: string | null;
  readonly errorName: string;
  readonly origin: ErrorOrigin;
}

export interface ErrorPropagatedEffect {
  readonly type: 'error-propagated';
  readonly errorCode: string | null;
  readonly errorName: string;
  /** A carga do erro, que sobe com ele. */
  readonly values: UnknownRecord;
}

export type ErrorEffect =
  | ErrorThrownEffect
  | ErrorCaughtEffect
  | ErrorUnresolvedEffect
  | ErrorPropagatedEffect;
