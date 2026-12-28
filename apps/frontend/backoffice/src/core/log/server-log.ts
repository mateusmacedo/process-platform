export type LogLevel = 'info' | 'warn' | 'error';

/**
 * Os campos de uma linha de log do servidor do painel, além dos mínimos comuns aos serviços (`time` e `level`).
 *
 * WHY: a lista é fechada de propósito. O texto de um erro, a query, os cabeçalhos e os cookies podem trazer dado de
 * quem usa o painel, e nenhum deles tem lugar aqui.
 */
export interface ServerLogLine {
  readonly message: string;
  readonly reason?: string;
  readonly requestId?: string;
  readonly method?: string;
  /** O modelo da rota, como `/processos/execucao`, e nunca o endereço pedido. */
  readonly route?: string;
  readonly kind?: string;
  readonly errorName?: string;
  readonly errorCode?: string;
  /** O código que a tela de falha mostra à pessoa, para o suporte achar esta linha. */
  readonly digest?: string;
  readonly stack?: string;
}

export function writeServerLog(level: LogLevel, line: ServerLogLine): void {
  const entry = { time: new Date().toISOString(), level, ...line };
  process.stdout.write(`${JSON.stringify(entry)}\n`);
}
