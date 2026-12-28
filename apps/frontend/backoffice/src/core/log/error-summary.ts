import type { ServerLogLine } from './server-log';

const MAX_STACK_FRAMES = 12;

/** O código do Node (`ECONNREFUSED`) ou o que o Next dá a cada erro dele (`E394`). */
const ERROR_CODE_PATTERN = /^[A-Z][A-Z0-9_]{0,39}$/;

function errorCodeOf(error: object): string | undefined {
  const { code, __NEXT_ERROR_CODE: nextCode } = error as Record<
    string,
    unknown
  >;
  const candidate = code ?? nextCode;
  const isCode =
    typeof candidate === 'string' && ERROR_CODE_PATTERN.test(candidate);
  return isCode ? candidate : undefined;
}

function digestOf(error: object): string | undefined {
  return 'digest' in error ? String(error.digest) : undefined;
}

/** WHY: a primeira linha da pilha repete o texto do erro; só os quadros dizem onde foi sem dizer com que dado. */
function stackFramesOf(error: Error): string {
  return (error.stack ?? '')
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.startsWith('at '))
    .slice(0, MAX_STACK_FRAMES)
    .join('\n');
}

/** O que o log diz de um erro: o nome, os códigos e o lugar, sem o texto dele. */
export function summaryOf(
  error: unknown,
): Pick<ServerLogLine, 'errorName' | 'errorCode' | 'digest' | 'stack'> {
  if (!(error instanceof Error)) {
    return { errorName: 'desconhecido' };
  }
  return {
    errorName: error.name,
    errorCode: errorCodeOf(error),
    digest: digestOf(error),
    stack: stackFramesOf(error),
  };
}
