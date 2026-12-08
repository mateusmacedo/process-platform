const NOT_FOUND = 404;

/** O motivo da recusa: o código do contrato e a mensagem. */
export interface RefusalReason {
  readonly code: string;
  readonly message: string;
}

export interface RefusalParams extends RefusalReason {
  readonly status: number;
}

/** A recusa do `board`, que o fake devolve no corpo de erro do contrato (`{"error":{"code","message"}}`). */
export class BoardRefusal extends Error {
  readonly status: number;
  readonly code: string;

  constructor({ status, code, message }: RefusalParams) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export function notFound(message: string): BoardRefusal {
  return new BoardRefusal({ status: NOT_FOUND, code: 'not_found', message });
}
