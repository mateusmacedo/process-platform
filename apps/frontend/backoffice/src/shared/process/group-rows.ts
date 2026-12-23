import {
  EMPTY,
  type FieldValue,
  INVALID,
  type Reading,
  type RowProblem,
  readScalar,
} from './field-reading';
import {
  type DataRow,
  type FieldInputValue,
  fieldKey,
  type GroupRow,
  isRowList,
  MAX_GROUP_ROWS,
  MAX_ROW_TEXT,
  type StepField,
} from './fields';

interface CellParams {
  readonly row: GroupRow;
  readonly field: StepField;
}

function cellOf({ row, field }: CellParams): GroupRow[string] | undefined {
  return Object.hasOwn(row, field.id) ? row[field.id] : undefined;
}

// NOTE: a caixa desmarcada, sozinha, não preenche a linha.
function isFilledCell(cell: string | boolean | undefined): boolean {
  return typeof cell === 'string' ? cell.trim() !== '' : cell === true;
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

/** Lê uma linha preenchida; a caixa sem toque vale `false`, para toda linha ter a mesma forma nas expressões. */
function readRow(params: RowParams): RowReading {
  const { field, position, row, keyOf } = params;
  const data: Record<string, DataRow[string]> = {};
  const texts: string[] = [];
  const problems: RowProblem[] = [];
  for (const sub of field.fields ?? []) {
    const isBox = sub.type === 'checkbox';
    const value = cellOf({ row, field: sub }) ?? (isBox ? false : undefined);
    const reading = readScalar({ field: sub, value });
    const kind = problemOf({ field: sub, reading });
    if (kind !== undefined) {
      const label = `${field.label}, linha ${position + 1}: ${sub.label}`;
      problems.push({ row: position, fieldId: sub.id, kind, label });
    }
    if (isBox) {
      data[keyOf(sub)] = value === true;
    } else if (reading.state === 'filled') {
      data[keyOf(sub)] = reading.data as DataRow[string];
    }
    if (reading.state === 'filled') {
      texts.push(`${sub.label}: ${reading.text}`);
    }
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
    Object.entries(row).filter(([, cell]) => cell !== ''),
  );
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
    const wrong = problems.some((problem) => problem.kind !== 'missing');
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
