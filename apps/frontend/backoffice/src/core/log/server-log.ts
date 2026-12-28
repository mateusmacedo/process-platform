export type LogLevel = 'info' | 'warn' | 'error';

/**
 * Os campos de uma linha de log do servidor do painel, além dos mínimos comuns aos serviços (`time` e `level`) e da
 * versão do painel.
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
  readonly status?: number;
  readonly durationMs?: number;
  readonly errorName?: string;
  readonly errorCode?: string;
  /** O código que a tela de falha mostra à pessoa, para o suporte achar esta linha. */
  readonly digest?: string;
  readonly stack?: string;
}

/**
 * WHY: a versão vai em toda linha porque duas atendem ao mesmo tempo durante uma troca. Sai direto do ambiente, e não da
 * configuração do painel, porque a linha que diz que a configuração é inválida também passa por aqui.
 */
export function writeServerLog(level: LogLevel, line: ServerLogLine): void {
  const entry = {
    time: new Date().toISOString(),
    level,
    version: process.env.APP_VERSION,
    ...line,
  };
  process.stdout.write(`${JSON.stringify(entry)}\n`);
}
