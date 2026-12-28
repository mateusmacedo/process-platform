import { stripVTControlCharacters } from 'node:util';

import { summaryOf } from './error-summary';
import { type LogLevel, writeServerLog } from './server-log';

/** O tempo para o `onRequestError` registrar, com a rota e o pedido, o erro que o Next já escreveu no console. */
const REQUEST_LOG_WAIT_MS = 1_000;

const logged = new WeakSet<object>();
const waiting = new Set<Error>();

function writeOnce(error: Error): void {
  waiting.delete(error);
  if (logged.has(error)) {
    return;
  }
  logged.add(error);
  writeServerLog('error', {
    message: 'Erro registrado pelo servidor do Next',
    ...summaryOf(error),
  });
}

function writeWaiting(): void {
  for (const error of waiting) {
    writeOnce(error);
  }
}

/** O erro já tem a linha dele; o que o console disser sobre ele depois é repetição. */
export function markAsLogged(error: unknown): void {
  if (error instanceof Error) {
    logged.add(error);
  }
}

function logLater(error: Error): void {
  if (logged.has(error) || waiting.has(error)) {
    return;
  }
  waiting.add(error);
  setTimeout(writeOnce, REQUEST_LOG_WAIT_MS, error).unref();
}

/** WHY: a query de um endereço pode trazer dado de quem pediu; o resto do texto é do próprio Next. */
function withoutQueries(text: string): string {
  return stripVTControlCharacters(text).replaceAll(/\?\S*/g, '').trim();
}

function writeFromConsole(level: LogLevel, values: readonly unknown[]): void {
  const error = values.find((value) => value instanceof Error);
  if (error !== undefined) {
    logLater(error);
    return;
  }
  const texts = values.filter((value) => typeof value === 'string');
  const message = withoutQueries(texts.join(' '));
  if (message !== '') {
    writeServerLog(level, { message });
  }
}

/** O pedaço do `console` que o Next usa para escrever. */
export type ServerConsole = Pick<
  Console,
  'debug' | 'error' | 'info' | 'log' | 'warn'
>;

/**
 * Faz tudo o que o servidor escreve no console sair no formato de log do projeto, uma linha por fato.
 *
 * WHY: o Next escreve os erros dele no console em texto solto, mais de uma vez e com a mensagem crua, além de chamar o
 * `onRequestError`. O erro espera um instante aqui: se for de um pedido, vale a linha do `onRequestError`, que diz a
 * rota; se não for, sai por aqui, inclusive quando o processo está encerrando.
 */
export function structureConsole(target: ServerConsole): void {
  target.debug = (...values) => writeFromConsole('info', values);
  target.info = (...values) => writeFromConsole('info', values);
  target.log = (...values) => writeFromConsole('info', values);
  target.warn = (...values) => writeFromConsole('warn', values);
  target.error = (...values) => writeFromConsole('error', values);
  process.once('exit', writeWaiting);
}
