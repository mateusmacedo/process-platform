import { ServiceRefusal } from './service-refusal';

const BAD_REQUEST = 400;
const PRECONDITION_FAILED = 412;
const PRECONDITION_REQUIRED = 428;
const FIRST_REVISION = 1;
const UNREADABLE = -1;

interface Revised {
  readonly revision?: number;
}

export interface RevisionCheck {
  /** O `If-Match` do pedido: `null` sem o cabeçalho, `-1` quando não é um número. */
  readonly ifMatch: number | null;
  readonly current: number;
}

export function revisionOf(record: Revised): number {
  return record.revision ?? FIRST_REVISION;
}

export function nextRevision(record: Revised): number {
  return revisionOf(record) + 1;
}

/** Como o `access` e o `task`: sem o cabeçalho `428`, ilegível `400` e sobre uma revisão que já mudou `412`. */
export function requireRevision({ ifMatch, current }: RevisionCheck): void {
  if (ifMatch === null) {
    throw new ServiceRefusal({
      status: PRECONDITION_REQUIRED,
      code: 'precondition_required',
      message: 'O cabeçalho If-Match é obrigatório',
    });
  }
  if (ifMatch === UNREADABLE) {
    throw new ServiceRefusal({
      status: BAD_REQUEST,
      code: 'invalid_input',
      message: 'O cabeçalho If-Match é inválido',
    });
  }
  if (ifMatch !== current) {
    throw new ServiceRefusal({
      status: PRECONDITION_FAILED,
      code: 'precondition_failed',
      message: 'O registro mudou desde a leitura',
    });
  }
}
