/** Tipo dos itens de um campo de lista: texto, número ou data. */
export type ListItemType = 'text' | 'number' | 'date';

/** Tipos dos itens, na ordem em que a tela os oferece. */
export const LIST_ITEM_TYPES: readonly ListItemType[] = [
  'text',
  'number',
  'date',
];

/** O máximo de itens de uma lista, como o processo aceita (ADR 0041). */
export const MAX_LIST_ITEMS = 100;

/** Item de uma lista nos dados: o texto (a data vai como `AAAA-MM-DD`) ou o número. */
export type DataItem = string | number;

/** Um valor simples aceito: o texto para leitura e o valor que vai nos dados. */
export interface ItemReading {
  readonly text: string;
  readonly data: DataItem;
}

const DATE_ONLY = /^(\d{4})-(\d{2})-(\d{2})$/;

/** Data `AAAA-MM-DD` que existe no calendário, no formato `DD/MM/AAAA`; `undefined` quando não é uma. */
export function calendarDate(text: string): string | undefined {
  const match = DATE_ONLY.exec(text);
  if (!match) {
    return undefined;
  }
  const date = new Date(`${text}T00:00:00Z`);
  const exists =
    !Number.isNaN(date.getTime()) && date.toISOString().startsWith(text);
  if (!exists) {
    return undefined;
  }
  const [, year, month, day] = match;
  return `${day}/${month}/${year}`;
}

export interface ItemTextParams {
  readonly type: ListItemType;
  /** O texto já aparado e não vazio. */
  readonly text: string;
}

/**
 * O texto lido no tipo dado, como um campo simples o lê: número finito, data do calendário (lida em `DD/MM/AAAA` e
 * guardada como `AAAA-MM-DD`) ou o próprio texto; `undefined` quando o texto foge do tipo.
 *
 * NOTE: nos dados a data segue como `AAAA-MM-DD`, que compara certo como texto.
 */
export function readItem({
  type,
  text,
}: ItemTextParams): ItemReading | undefined {
  if (type === 'number') {
    const amount = Number(text);
    return Number.isFinite(amount) ? { text, data: amount } : undefined;
  }
  if (type === 'date') {
    const date = calendarDate(text);
    return date === undefined ? undefined : { text: date, data: text };
  }
  return { text, data: text };
}

/** A lista lida: sem item preenchido, recusada (um item fora do tipo ou itens demais) ou aceita. */
export type ListReading =
  | { readonly state: 'empty' }
  | { readonly state: 'invalid' }
  | {
      readonly state: 'filled';
      /** Os itens juntos, separados por vírgula, como o histórico e a trilha mostram. */
      readonly text: string;
      readonly data: readonly DataItem[];
    };

export interface ListLinesParams {
  readonly itemType: ListItemType;
  /** As linhas que a pessoa preencheu, na ordem da tela. */
  readonly lines: readonly string[];
}

/** As linhas aparadas, sem as em branco, que a lista não leva. */
export function filledLines(lines: readonly string[]): string[] {
  const filled: string[] = [];
  for (const line of lines) {
    const text = line.trim();
    if (text !== '') {
      filled.push(text);
    }
  }
  return filled;
}

/**
 * As linhas de uma lista lidas no tipo dos itens: a linha em branco não vai (o processo recusaria a lista inteira), e
 * a lista com um item fora do tipo, ou com mais de 100 itens, é recusada inteira, como o processo faz.
 */
export function readListLines({
  itemType,
  lines,
}: ListLinesParams): ListReading {
  const filled = filledLines(lines);
  if (filled.length === 0) {
    return { state: 'empty' };
  }
  if (filled.length > MAX_LIST_ITEMS) {
    return { state: 'invalid' };
  }
  const texts: string[] = [];
  const data: DataItem[] = [];
  for (const line of filled) {
    const item = readItem({ type: itemType, text: line });
    if (item === undefined) {
      return { state: 'invalid' };
    }
    texts.push(item.text);
    data.push(item.data);
  }
  return { state: 'filled', text: texts.join(', '), data };
}
