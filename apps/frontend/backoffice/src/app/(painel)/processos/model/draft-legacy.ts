import type {
  Duration,
  DurationUnit,
  EndOutcome,
  MessageChannel,
} from './blocks';
import { ABSENT, DROPPED, kept, type Reading, readText } from './draft-reading';
import { isChannel, isDuration, isOutcome } from './fields';

function normalized(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
    .trim();
}

interface LegacyUnit {
  readonly pattern: RegExp;
  readonly unit: DurationUnit;
}

const LEGACY_UNITS: readonly LegacyUnit[] = [
  { pattern: /^min(uto)?s?$/, unit: 'minutes' },
  { pattern: /^h(ora)?s?$/, unit: 'hours' },
  { pattern: /^dias?$/, unit: 'days' },
  { pattern: /^semanas?$/, unit: 'weeks' },
];

/** Converte o texto livre da versão 1 ("48 horas", "2 dias") em duração; o que não casar fica de fora. */
export function legacyDuration(text: string): Duration | undefined {
  const match = /^(\d+)\s*([a-z]+)$/.exec(normalized(text));
  if (!match) {
    return undefined;
  }
  const word = match[2] ?? '';
  const unit = LEGACY_UNITS.find((entry) => entry.pattern.test(word))?.unit;
  if (unit === undefined) {
    return undefined;
  }
  const duration: Duration = { amount: Number(match[1]), unit };
  return isDuration(duration) ? duration : undefined;
}

/**
 * Valor que o canal de aplicativo de mensagens tinha quando levava o nome de um produto. Só a leitura de rascunho
 * antigo o conhece: a tela e o formato atual usam `messaging-app`.
 */
export const LEGACY_MESSAGING_APP_CHANNEL = 'whatsapp';

const LEGACY_CHANNELS: Readonly<Record<string, MessageChannel>> = {
  email: 'email',
  'e-mail': 'email',
  sms: 'sms',
  [LEGACY_MESSAGING_APP_CHANNEL]: 'messaging-app',
  'aplicativo de mensagens': 'messaging-app',
  notificacao: 'in-app',
  'notificacao no sistema': 'in-app',
};

const LEGACY_OUTCOMES: Readonly<Record<string, EndOutcome>> = {
  concluido: 'completed',
  recusado: 'rejected',
  cancelado: 'cancelled',
  expirado: 'expired',
};

export function readDuration(value: unknown): Reading<Duration> {
  if (value === undefined || value === '') {
    return value === '' ? DROPPED : ABSENT;
  }
  if (isDuration(value)) {
    return kept(value);
  }
  const converted =
    typeof value === 'string' ? legacyDuration(value) : undefined;
  return { value: converted, adjusted: true };
}

export function readChannel(value: unknown): Reading<MessageChannel> {
  if (value === undefined || isChannel(value)) {
    return value === undefined ? ABSENT : kept(value);
  }
  const known =
    typeof value === 'string' ? LEGACY_CHANNELS[normalized(value)] : undefined;
  return { value: known, adjusted: true };
}

interface OutcomeReading {
  readonly outcome: Reading<EndOutcome>;
  readonly outcomeLabel: Reading<string>;
}

export function readOutcome(raw: Record<string, unknown>): OutcomeReading {
  const value = raw.outcome;
  const label = readText(raw.outcomeLabel);
  if (value === undefined || isOutcome(value)) {
    const outcome = value === undefined ? ABSENT : kept(value);
    return { outcome, outcomeLabel: label };
  }
  if (typeof value !== 'string' || value.trim() === '') {
    return { outcome: DROPPED, outcomeLabel: label };
  }
  const known = LEGACY_OUTCOMES[normalized(value)];
  if (known !== undefined) {
    return { outcome: { value: known, adjusted: true }, outcomeLabel: label };
  }
  return {
    outcome: { value: 'other', adjusted: true },
    outcomeLabel: kept(value.trim()),
  };
}
