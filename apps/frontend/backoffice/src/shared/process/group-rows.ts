import {
  EMPTY,
  type FieldValue,
  filled,
  INVALID,
  type Reading,
  type RowProblem,
  readFile,
  readScalar,
} from './field-reading';
import {
  type CellInputValue,
  type DataCell,
  type DataRow,
  type FieldInputValue,
  fieldKey,
  type GroupRow,
  isRowList,
  MAX_GROUP_ROWS,
  MAX_ROW_TEXT,
  type StepField,
} from './fields';
import { isFileReference } from './file-reference';
import { readListLines } from './item-values';

interface CellParams {
  readonly row: GroupRow;
  readonly field: StepField;
}

function cellOf({ row, field }: CellParams): CellInputValue | undefined {
  return Object.hasOwn(row, field.id) ? row[field.id] : undefined;
}

// NOTE: a caixa desmarcada e a lista só com linhas em branco, sozinhas, não preenchem a linha.
export function isFilledCell(cell: CellInputValue | undefined): boolean {
  if (typeof cell === 'string') {
    return cell.trim() !== '';
  }
  if (Array.isArray(cell)) {
    return cell.some((line) => line.trim() !== '');
  }
  return cell === true || isFileReference(cell);
}

/** Os subcampos que valem para a linha: os que a regra mostra. */
export function subfieldsIn(
  field: StepField,
  row: GroupRow,
): readonly StepField[] {
  return field.rowFields?.(row) ?? field.fields ?? [];
}

interface FilledRow {
  /** Posição na tela, contando as linhas em branco. */
  readonly position: number;
  readonly row: GroupRow;
}

interface GroupParams {
  readonly field: StepField;
  readonly rows: readonly GroupRow[];
}

function filledRows({ field, rows }: GroupParams): readonly FilledRow[] {
  const subfields = field.fields ?? [];
  const found: FilledRow[] = [];
  for (const [position, row] of rows.entries()) {
    const filled = subfields.some((sub) =>
      isFilledCell(cellOf({ row, field: sub })),
    );
    if (filled) {
      found.push({ position, row });
    }
  }
  return found;
}

/**
 * A posição na tela de cada linha que vai no pedido, na ordem: a linha N de um endereço do serviço é a N-ésima daqui,
 * porque a linha em branco não é enviada.
 */
export function sentRowPositions(params: GroupParams): readonly number[] {
  return filledRows(params).map(({ position }) => position);
}

interface CellReading {
  readonly field: StepField;
  readonly reading: Reading;
}

/** O que impede a célula de ir; `undefined` quando ela serve. */
function problemOf(params: CellReading): RowProblem['kind'] | undefined {
  const { field, reading } = params;
  if (reading.state === 'invalid') {
    return 'invalid';
  }
  if (reading.state === 'empty') {
    return field.required ? 'missing' : undefined;
  }
  const tooLong = field.type === 'text' && reading.text.length > MAX_ROW_TEXT;
  return tooLong ? 'too-long' : undefined;
}

interface RowParams extends FilledRow {
  readonly field: StepField;
  readonly keyOf: (field: StepField) => string;
}

interface RowReading {
  readonly data: DataRow;
  /** A linha no histórico, sem o número: `Nome: Ana, Documento: 111`. */
  readonly text: string;
  readonly problems: readonly RowProblem[];
}

interface CellValueParams {
  readonly field: StepField;
  readonly value: CellInputValue | undefined;
}

function readCell({ field, value }: CellValueParams): Reading {
  if (field.type === 'file') {
    return readFile({ field, value });
  }
  if (field.type === 'list') {
    return readRowList({ field, value });
  }
  return readScalar({ field, value });
}

function readRowList({ field, value }: CellValueParams): Reading {
  if (value === undefined) {
    return EMPTY;
  }
  if (!Array.isArray(value) || field.itemType === undefined) {
    return INVALID;
  }
  const reading = readListLines({ itemType: field.itemType, lines: value });
  if (reading.state === 'filled') {
    const tooLong = value.some((line) => line.length > MAX_ROW_TEXT);
    return tooLong
      ? INVALID
      : filled({ text: reading.text, data: reading.data });
  }
  return reading.state === 'empty' ? EMPTY : INVALID;
}

/** Lê uma linha preenchida; a caixa sem toque vale `false`, para toda linha ter a mesma forma nas expressões. */
function readRow(params: RowParams): RowReading {
  const { field, position, row, keyOf } = params;
  const data: Record<string, DataCell> = {};
  const texts: string[] = [];
  const problems: RowProblem[] = [];
  const shown = subfieldsIn(field, row);
  for (const sub of shown) {
    const isBox = sub.type === 'checkbox';
    const value = cellOf({ row, field: sub }) ?? (isBox ? false : undefined);
    const reading = readCell({ field: sub, value });
    const kind = problemOf({ field: sub, reading });
    if (kind !== undefined) {
      const label = `${field.label}, linha ${position + 1}: ${sub.label}`;
      problems.push({ row: position, fieldId: sub.id, kind, label });
    }
    if (isBox) {
      data[keyOf(sub)] = value === true;
    } else if (reading.state === 'filled') {
      data[keyOf(sub)] = reading.data as DataCell;
    }
    if (reading.state === 'filled') {
      texts.push(`${sub.label}: ${reading.text}`);
    }
  }
  const onlyHidden = !shown.some((sub) =>
    isFilledCell(cellOf({ row, field: sub })),
  );
  if (onlyHidden && problems.length === 0) {
    const label = `${field.label}, linha ${position + 1}`;
    problems.push({ row: position, fieldId: '', kind: 'hidden-only', label });
  }
  return { data, text: texts.join(', '), problems };
}

/** As linhas que a pessoa preencheu; o valor que não são linhas não tem como ser lido. */
function rowsOf(
  value: FieldInputValue | undefined,
): readonly GroupRow[] | null {
  if (value === undefined) {
    return [];
  }
  return isRowList(value) ? value : null;
}

/** As linhas de um grupo como o histórico as mostra, uma por linha de texto, cada uma com o número dela. */
export function rowsText(rows: readonly string[]): string {
  return rows.map((row, index) => `Linha ${index + 1}: ${row}`).join('\n');
}

/** As linhas sem os textos em branco e sem as linhas em que nada foi preenchido, que o backend recusaria. */
export function filledGroupRows(
  rows: readonly GroupRow[],
): readonly GroupRow[] {
  const kept: GroupRow[] = [];
  for (const row of rows) {
    if (Object.values(row).some(isFilledCell)) {
      kept.push(withoutBlankCells(row));
    }
  }
  return kept;
}

function withoutBlankCells(row: GroupRow): GroupRow {
  return Object.fromEntries(
    Object.entries(row)
      .map(([id, cell]) => [id, withoutBlankLines(cell)] as const)
      .filter(([, cell]) => cell !== '' && !isEmptyList(cell)),
  );
}

function withoutBlankLines(cell: CellInputValue): CellInputValue {
  return Array.isArray(cell) ? cell.filter((line) => line.trim() !== '') : cell;
}

function isEmptyList(cell: CellInputValue): boolean {
  return Array.isArray(cell) && cell.length === 0;
}

/**
 * As linhas de um grupo lidas pelos subcampos: a linha em que nada foi preenchido não vai, e o grupo com mais de 50
 * linhas, ou com um valor que não são linhas, é recusado inteiro. O texto tem uma linha por linha enviada.
 */
export function readGroup(params: FieldValue): Reading {
  const { field, value, keyOf = fieldKey } = params;
  const rows = rowsOf(value);
  if (rows === null) {
    return INVALID;
  }
  const found = filledRows({ field, rows });
  if (found.length === 0) {
    return EMPTY;
  }
  if (found.length > MAX_GROUP_ROWS) {
    return INVALID;
  }
  const readings = found.map((one) => readRow({ ...one, field, keyOf }));
  const data = readings.map((reading) => reading.data);
  const problems = readings.flatMap((reading) => reading.problems);
  if (problems.length > 0) {
    const wrong = problems.some(
      (problem) => problem.kind !== 'missing' && problem.kind !== 'hidden-only',
    );
    return {
      state: 'invalid',
      text: '',
      problems,
      data: wrong ? undefined : data,
    };
  }
  const text = rowsText(readings.map((reading) => reading.text));
  return { state: 'filled', text, data };
}
