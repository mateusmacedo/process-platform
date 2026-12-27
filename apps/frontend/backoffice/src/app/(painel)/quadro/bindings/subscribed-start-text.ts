import type {
  LastOccurrence,
  SubscribedStart,
} from '@/shared/api/board-starts-contract';

/** Por que a última ocorrência não pediu o cartão, pelo código que o serviço guarda. */
const REFUSAL_REASONS: Readonly<Record<string, string>> = {
  'version-inactive': 'a versão do processo está desativada',
  'chain-too-deep': 'um processo disparou o outro além de 5 vezes seguidas',
};

function reasonOf(code: string): string {
  return Object.hasOwn(REFUSAL_REASONS, code)
    ? REFUSAL_REASONS[code]
    : `motivo que esta tela não conhece (${code})`;
}

/**
 * O fuso que este navegador conhece; `undefined` no que ele não conhece e no Início sem fuso.
 *
 * WHY: o fuso que só o serviço conhece não tira a hora da tela: ela sai no fuso do navegador, sem o nome dele.
 */
function knownTimeZone(timeZone: string | undefined): string | undefined {
  if (timeZone === undefined) {
    return undefined;
  }
  try {
    return new Intl.DateTimeFormat('pt-BR', { timeZone }).resolvedOptions()
      .timeZone;
  } catch {
    return undefined;
  }
}

interface MomentParams {
  /** O instante em ISO 8601, como o serviço o devolve. */
  readonly at: string;
  readonly timeZone?: string;
}

/** O instante em palavras, no fuso do desenho: "05/03/2026 às 09:00 (America/Sao_Paulo)". */
function momentText(params: MomentParams): string {
  const at = new Date(params.at);
  const timeZone = knownTimeZone(params.timeZone);
  const day = at.toLocaleDateString('pt-BR', { timeZone });
  const time = at.toLocaleTimeString('pt-BR', {
    timeZone,
    hour: '2-digit',
    minute: '2-digit',
  });
  const zone = timeZone === undefined ? '' : ` (${timeZone})`;
  return `${day} às ${time}${zone}`;
}

/** O que vem a seguir: o problema que o impede de disparar ou, no tempo, a próxima vez. */
function nextLines(start: SubscribedStart): readonly string[] {
  const { name, kind, nextAt, problem, timeZone } = start;
  if (problem !== undefined) {
    return [`${name}: não dispara. ${problem}`];
  }
  if (kind !== 'timer') {
    return [];
  }
  if (nextAt === undefined) {
    return [
      `${name}: não há próxima vez, porque a data passou ou a repetição acabou.`,
    ];
  }
  return [`${name}: próxima vez em ${momentText({ at: nextAt, timeZone })}.`];
}

interface LastLineParams {
  readonly start: SubscribedStart;
  readonly last: LastOccurrence;
}

function lastLine({ start, last }: LastLineParams): string {
  const when = momentText({ at: last.occurredAt, timeZone: start.timeZone });
  if (last.refusal === undefined) {
    return `${start.name}: última vez em ${when}.`;
  }
  return `${start.name}: a última vez, em ${when}, não começou o processo: ${reasonOf(last.refusal)}.`;
}

/** O próximo disparo, o problema e a última ocorrência de cada Início inscrito, uma frase por linha. */
export function subscribedStartLines(
  starts: readonly SubscribedStart[],
): readonly string[] {
  const lines: string[] = [];
  for (const start of starts) {
    lines.push(...nextLines(start));
    if (start.lastOccurrence !== undefined) {
      lines.push(lastLine({ start, last: start.lastOccurrence }));
    }
  }
  return lines;
}
