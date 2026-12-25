/**
 * O prazo em que a mensagem que chega antes da espera fica guardada, como o processo o declara: um intervalo ISO 8601
 * (`PT24H`, `P2D`).
 */

export type RetentionUnit = 'minutes' | 'hours' | 'days';

export interface RetentionTime {
  readonly amount: number;
  readonly unit: RetentionUnit;
}

/** O maior número que o `process` aceita em cada unidade: 30 dias. O menor prazo é de 1 minuto. */
export const RETENTION_LIMITS: Readonly<Record<RetentionUnit, number>> = {
  minutes: 43_200,
  hours: 720,
  days: 30,
};

const UNIT_TEXT: Readonly<Record<RetentionUnit, readonly [string, string]>> = {
  minutes: ['minuto', 'minutos'],
  hours: ['hora', 'horas'],
  days: ['dia', 'dias'],
};

const WRITTEN = /^P(?:(\d{1,5})D)?(?:T(?:(\d{1,5})H)?(?:(\d{1,5})M)?)?$/i;
const MINUTES_IN_HOUR = 60;
const MINUTES_IN_DAY = 24 * MINUTES_IN_HOUR;

function isAccepted({ amount, unit }: RetentionTime): boolean {
  return amount >= 1 && amount <= RETENTION_LIMITS[unit];
}

/** NOTE: o prazo com mais de uma unidade (`P1DT12H`) vira minutos, a unidade que o diz sem perda. */
function timeOf(parts: RegExpExecArray): RetentionTime {
  const days = Number(parts[1] ?? 0);
  const hours = Number(parts[2] ?? 0);
  const minutes = Number(parts[3] ?? 0);
  if (hours === 0 && minutes === 0) {
    return { amount: days, unit: 'days' };
  }
  if (days === 0 && minutes === 0) {
    return { amount: hours, unit: 'hours' };
  }
  const total = days * MINUTES_IN_DAY + hours * MINUTES_IN_HOUR + minutes;
  return { amount: total, unit: 'minutes' };
}

/** O prazo escrito no documento; `null` quando ele não se lê ou sai do que o `process` aceita. */
export function parseRetention(text: string): RetentionTime | null {
  const parts = WRITTEN.exec(text.trim());
  if (parts === null) {
    return null;
  }
  const time = timeOf(parts);
  return isAccepted(time) ? time : null;
}

/** O prazo como o documento o grava. */
export function writeRetention({ amount, unit }: RetentionTime): string {
  switch (unit) {
    case 'minutes':
      return `PT${amount}M`;
    case 'hours':
      return `PT${amount}H`;
    case 'days':
      return `P${amount}D`;
  }
}

/** O prazo como a pessoa lê, "24 horas"; vazio quando ele não se lê. */
export function retentionText(text: string): string {
  const time = parseRetention(text);
  if (time === null) {
    return '';
  }
  const [singular, plural] = UNIT_TEXT[time.unit];
  return `${time.amount} ${time.amount === 1 ? singular : plural}`;
}
