const OFFSET = /(Z|[+-]\d{2}:\d{2})$/;
const MINUTE_MS = 60_000;
const LOCAL_LENGTH = 'AAAA-MM-DDTHH:MM'.length;

/** Se o instante já traz o deslocamento do fuso (`Z` ou `±HH:MM`). */
export function hasOffset(value: string): boolean {
  return OFFSET.test(value);
}

function offsetText(minutesEast: number): string {
  const sign = minutesEast < 0 ? '-' : '+';
  const absolute = Math.abs(minutesEast);
  const hours = String(Math.floor(absolute / 60)).padStart(2, '0');
  const minutes = String(absolute % 60).padStart(2, '0');
  return `${sign}${hours}:${minutes}`;
}

/**
 * Grava o horário local de `<input type="datetime-local">` com o deslocamento que o navegador tem naquele instante:
 * `2026-12-01T09:00` vira `2026-12-01T09:00-03:00`. O que já traz deslocamento ou não é um horário local fica como está.
 */
export function untilWithOffset(local: string): string {
  if (hasOffset(local)) {
    return local;
  }
  const date = new Date(local);
  if (Number.isNaN(date.getTime())) {
    return local;
  }
  return `${local}${offsetText(-date.getTimezoneOffset())}`;
}

/**
 * O horário local `AAAA-MM-DDTHH:MM` que o campo `datetime-local` mostra: o valor com deslocamento vira o mesmo
 * instante no fuso do navegador, e o valor sem deslocamento (rascunho de antes) já é o horário local.
 */
export function untilForInput(value: string): string {
  if (!hasOffset(value)) {
    return value;
  }
  const instant = Date.parse(value);
  if (Number.isNaN(instant)) {
    return value;
  }
  const minutesWest = new Date(instant).getTimezoneOffset();
  const wallClock = new Date(instant - minutesWest * MINUTE_MS);
  return wallClock.toISOString().slice(0, LOCAL_LENGTH);
}

/** O horário do relógio local, `AAAA-MM-DDTHH:MM`, sem o deslocamento. */
export function localDateTime(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  const hours = String(date.getHours()).padStart(2, '0');
  const minutes = String(date.getMinutes()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}T${hours}:${minutes}`;
}

/** Amanhã às 09:00 no horário local, ponto de partida de um campo de data e horário, sem o deslocamento. */
export function tomorrowMorning(): string {
  const date = new Date();
  date.setDate(date.getDate() + 1);
  date.setHours(9, 0);
  return localDateTime(date);
}
