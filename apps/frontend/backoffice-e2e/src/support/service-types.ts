export interface BinaryAnswer {
  readonly content: Buffer;
  readonly mediaType: string;
  readonly name: string;
}

/** A resposta do handler: status, corpo JSON e, nas escritas, a revisão nova que vai no `ETag`. */
export interface ServiceAnswer {
  readonly status: number;
  readonly body?: unknown;
  readonly revision?: number;
  /** O `ETag` das revisões que são um id, e não um número, como a do rascunho; vale sobre `revision`. */
  readonly etag?: string;
  readonly binary?: BinaryAnswer;
  /** O serviço não guarda o recibo: a mesma chave volta a rodar o comando. */
  readonly releasesKey?: boolean;
}

/** O pedido já casado com o contrato, como cada handler do fake o recebe. */
export interface ServiceRequest<World> {
  readonly world: World;
  readonly params: Readonly<Record<string, string>>;
  readonly query: URLSearchParams;
  /** O corpo JSON lido, ou `undefined` sem corpo. */
  readonly body: unknown;
  /** A revisão de `If-Match`, ou `null` sem o cabeçalho. */
  readonly ifMatch: number | null;
  /** O valor de `If-Match` sem as aspas, ou `null` sem o cabeçalho: a revisão que é um id usa este. */
  readonly ifMatchText: string | null;
  /** O valor de `Idempotency-Key`, ou `null` sem o cabeçalho. */
  readonly idempotencyKey: string | null;
}

export type ServiceHandler<World> = (
  request: ServiceRequest<World>,
) => ServiceAnswer;

/** Os handlers pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export type ServiceHandlers<World> = Readonly<
  Record<string, ServiceHandler<World>>
>;
