/** O tipo da conexão: o que o destino dela é e quais atividades do catálogo podem usá-la. */
export type ConnectionType = 'http' | 'email';

export const CONNECTION_TYPES: readonly ConnectionType[] = ['http', 'email'];

export const CONNECTION_NAME_MAX_LENGTH = 80;
export const CONNECTION_CAPACITY_MIN = 1;
export const CONNECTION_CAPACITY_MAX = 100;
export const CONNECTION_CAPACITY_DEFAULT = 5;
export const CONNECTION_RATE_MIN = 1;
export const CONNECTION_RATE_MAX = 600;
export const CONNECTION_RATE_DEFAULT = 60;
export const CONNECTION_DOMAINS_MAX = 20;

/**
 * Uma conexão do espaço de trabalho, como o `process` a devolve. O segredo nunca vem: `secretConfigured` só diz se há
 * um guardado.
 */
export interface ConnectionData {
  readonly connectionId: string;
  readonly workspaceId: string;
  readonly name: string;
  readonly type: ConnectionType;
  /**
   * `http`: a URL absoluta que as chamadas alcançam. `email`: o endereço que recebe as respostas; o remetente é sempre o
   * da plataforma.
   */
  readonly destination: string;
  /** Quantas chamadas ao destino podem estar em andamento ao mesmo tempo. */
  readonly capacity: number;
  /** Quantas chamadas a conexão aceita por minuto. */
  readonly ratePerMinute: number;
  /** Só `email`: os domínios que os destinatários podem ter; vazia aceita qualquer destinatário. Sempre vazia em `http`. */
  readonly allowedRecipientDomains: readonly string[];
  /** Só `http`: o nome do cabeçalho que leva a chave de idempotência da chamada. */
  readonly idempotencyHeader: string | null;
  /** Só `http`: o nome do cabeçalho que leva o segredo. */
  readonly authHeader: string | null;
  readonly secretConfigured: boolean;
  readonly createdAt: string;
  readonly updatedAt: string;
  /** A revisão lida, enviada em `If-Match` ao alterar ou remover. */
  readonly revision: number;
}
