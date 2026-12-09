const NOT_FOUND = 404;

/** O motivo da recusa: o código do contrato e a mensagem. */
export interface RefusalReason {
  readonly code: string;
  readonly message: string;
  /** Campos a mais do corpo de erro, como os `issues` do `422 invalid_graph`. */
  readonly details?: Readonly<Record<string, unknown>>;
}

export interface RefusalParams extends RefusalReason {
  readonly status: number;
}

/** A recusa do serviço, que o fake devolve no corpo de erro do contrato (`{"error":{"code","message"}}`). */
export class ServiceRefusal extends Error {
  readonly status: number;
  readonly code: string;
  readonly details?: Readonly<Record<string, unknown>>;

  constructor({ status, code, message, details }: RefusalParams) {
    super(message);
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

export function notFound(message: string): ServiceRefusal {
  return new ServiceRefusal({ status: NOT_FOUND, code: 'not_found', message });
}
