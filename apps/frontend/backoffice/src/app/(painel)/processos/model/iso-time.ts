/**
 * As datas e as durações em ISO 8601 das definições de tempo, como o `process` as lê: a data sem o fuso está em UTC, a
 * duração não tem sinal e cada número tem até seis algarismos.
 */

import type { Duration, DurationUnit } from './blocks';
import { formatDateTime, isDateTime, isDuration } from './fields';
import { hasOffset, untilForInput } from './timer-until';

interface UnitWord {
  readonly letter: string;
  readonly singular: string;
  readonly plural: string;
}

const CALENDAR_UNITS: readonly UnitWord[] = [
  { letter: 'Y', singular: 'ano', plural: 'anos' },
  { letter: 'M', singular: 'mês', plural: 'meses' },
  { letter: 'W', singular: 'semana', plural: 'semanas' },
  { letter: 'D', singular: 'dia', plural: 'dias' },
];

const CLOCK_UNITS: readonly UnitWord[] = [
  { letter: 'H', singular: 'hora', plural: 'horas' },
  { letter: 'M', singular: 'minuto', plural: 'minutos' },
  { letter: 'S', singular: 'segundo', plural: 'segundos' },
];

const AMOUNT = /^\d{1,6}$/;

interface ReadUnitsParams {
  readonly text: string;
  readonly units: readonly UnitWord[];
}

/** Cada quantidade com a unidade por extenso; `null` com uma letra desconhecida, repetida ou fora de ordem. */
function readUnits({ text, units }: ReadUnitsParams): readonly string[] | null {
  const words: string[] = [];
  let rest = text;
  for (const { letter, singular, plural } of units) {
    const amount = rest.slice(0, Math.max(rest.indexOf(letter), 0));
    if (AMOUNT.test(amount)) {
      const count = Number(amount);
      words.push(`${count} ${count === 1 ? singular : plural}`);
      rest = rest.slice(amount.length + letter.length);
    }
  }
  return rest === '' ? words : null;
}

function listText(words: readonly string[]): string {
  const last = words.at(-1) ?? '';
  return words.length < 2 ? last : `${words.slice(0, -1).join(', ')} e ${last}`;
}

/** A duração como a pessoa lê, "1 dia e 2 horas"; `null` quando o texto não é uma duração. */
export function durationText(text: string): string | null {
  const [calendar = '', clock, ...others] = text.trim().split('T');
  if (!calendar.startsWith('P') || clock === '' || others.length > 0) {
    return null;
  }
  const days = readUnits({ text: calendar.slice(1), units: CALENDAR_UNITS });
  const hours = readUnits({ text: clock ?? '', units: CLOCK_UNITS });
  if (days === null || hours === null || days.length + hours.length === 0) {
    return null;
  }
  return listText([...days, ...hours]);
}

const UNIT_PATTERNS: Readonly<Record<DurationUnit, RegExp>> = {
  minutes: /^PT(\d{1,6})M$/,
  hours: /^PT(\d{1,6})H$/,
  days: /^P(\d{1,6})D$/,
  weeks: /^P(\d{1,6})W$/,
};

const UNITS = Object.keys(UNIT_PATTERNS) as readonly DurationUnit[];

/**
 * A quantidade e a unidade que os campos mostram; `null` quando o texto tem mais de uma unidade, o mês ou o ano, que os
 * campos não dizem sem perda.
 */
export function readDurationFields(text: string): Duration | null {
  for (const unit of UNITS) {
    const match = UNIT_PATTERNS[unit].exec(text.trim());
    const duration = { amount: Number(match?.[1]), unit };
    if (match !== null && isDuration(duration)) {
      return duration;
    }
  }
  return null;
}

/** A duração como o documento a grava. */
export function writeDuration({ amount, unit }: Duration): string {
  switch (unit) {
    case 'minutes':
      return `PT${amount}M`;
    case 'hours':
      return `PT${amount}H`;
    case 'days':
      return `P${amount}D`;
    case 'weeks':
      return `P${amount}W`;
  }
}

const SECONDS = /^(.{16}):[0-5]\d(?:\.\d{1,9})?/;

/** O texto é uma data com o horário, com os segundos e o fuso opcionais. */
export function isMoment(text: string): boolean {
  return isDateTime(text.trim().replace(SECONDS, '$1'));
}

// WHY: o `process` lê em UTC a data sem o fuso, e o navegador a leria no horário local.
function withZone(text: string): string {
  return hasOffset(text) ? text : `${text}Z`;
}

/** O horário local que o campo de data e hora mostra; vazio quando o texto não é uma data. */
export function momentForInput(text: string): string {
  const moment = text.trim();
  return isMoment(moment) ? untilForInput(withZone(moment)) : '';
}

/** O horário está escrito sem o deslocamento: quem diz o fuso é a definição. */
export function isLocalMoment(text: string): boolean {
  const moment = text.trim();
  return isMoment(moment) && !hasOffset(moment);
}

/**
 * A data como a pessoa lê, no fuso do navegador; `null` quando o texto não é uma data com o horário. Com o fuso escrito
 * na definição, o horário sem deslocamento aparece como está.
 */
export function momentText(text: string, timeZone?: string): string | null {
  const moment = text.trim();
  if (!isMoment(moment)) {
    return null;
  }
  const written = timeZone !== undefined && isLocalMoment(moment);
  return formatDateTime(written ? moment : withZone(moment));
}
