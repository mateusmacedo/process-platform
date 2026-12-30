import { readAnswer } from './field-validation';
import {
  type DataCell,
  type DataRow,
  type DataValue,
  type FieldValues,
  fieldKey,
  type GroupRow,
  type StepField,
} from './fields';
import { type FileReference, isFileReference } from './file-reference';

/** Uma célula de grupo como a regra a lê: o arquivo é o nome dele. */
type RuleCell = Exclude<DataCell, FileReference>;

type RuleRow = Readonly<Record<string, RuleCell>>;

/** Uma resposta como a regra a lê: o arquivo é o nome dele, também na célula de um grupo. */
export type RuleAnswer =
  | Exclude<DataValue, FileReference | readonly DataRow[]>
  | readonly RuleRow[];

export interface FormRuleParams {
  readonly rule: string;
  /** Respostas dos campos anteriores que aparecem, pela chave deles: é o `formulario` da regra. */
  readonly answers: Readonly<Record<string, RuleAnswer>>;
  /** Só na regra de um subcampo: respostas anteriores da mesma linha, o `linha` da regra. */
  readonly row?: Readonly<Record<string, RuleAnswer>>;
}

/** Porta do cálculo da regra: `true` só quando ela resulta em verdadeiro; erro e outro resultado dão `false`. */
export interface FormRuleEngine {
  matches(params: FormRuleParams): boolean;
}

export interface VisibleFieldsParams<F extends StepField> {
  readonly fields: readonly F[];
  readonly values: FieldValues;
  readonly rules: FormRuleEngine;
}

/** O campo tem regra de exibição; a regra em branco não conta. */
export function hasFormRule(field: StepField): boolean {
  return (field.visibleWhen?.trim() ?? '') !== '';
}

export function hasFormRules(fields: readonly StepField[]): boolean {
  return fields.some(
    (field) => hasFormRule(field) || (field.fields ?? []).some(hasFormRule),
  );
}

function asRuleCell(cell: DataCell): RuleCell {
  return isFileReference(cell) ? cell.name : cell;
}

function asRuleRow(row: DataRow): RuleRow {
  const read: Record<string, RuleCell> = {};
  for (const [key, cell] of Object.entries(row)) {
    read[key] = asRuleCell(cell);
  }
  return read;
}

function isRowList(answer: DataValue): answer is readonly DataRow[] {
  return Array.isArray(answer) && typeof answer[0] === 'object';
}

// NOTE: a regra lê o arquivo pelo nome, como as expressões do backend (ADR 0053).
function asRuleAnswer(answer: DataValue): RuleAnswer {
  if (isRowList(answer)) {
    return answer.map(asRuleRow);
  }
  return isFileReference(answer) ? answer.name : answer;
}

interface AnswerParams {
  readonly field: StepField;
  readonly values: FieldValues;
  readonly answers: Record<string, RuleAnswer>;
}

function keepAnswer({ field, values, answers }: AnswerParams): void {
  const value = Object.hasOwn(values, field.id) ? values[field.id] : undefined;
  const answer = readAnswer({ field, value });
  if (answer !== undefined) {
    answers[fieldKey(field)] = asRuleAnswer(answer);
  }
}

interface RowFieldsParams<F extends StepField> {
  readonly subfields: readonly F[];
  readonly row: GroupRow;
  readonly outer: Readonly<Record<string, RuleAnswer>>;
  readonly rules: FormRuleEngine;
}

/** Os subcampos que aparecem numa linha: cada regra lê o topo anterior ao grupo e a linha até ali. */
function shownInRow<F extends StepField>(
  params: RowFieldsParams<F>,
): readonly F[] {
  const { subfields, row, outer, rules } = params;
  const inRow: Record<string, RuleAnswer> = {};
  const shown: F[] = [];
  for (const sub of subfields) {
    const rule = sub.visibleWhen ?? '';
    if (
      hasFormRule(sub) &&
      !rules.matches({ rule, answers: outer, row: inRow })
    ) {
      continue;
    }
    shown.push(sub);
    keepAnswer({ field: sub, values: row, answers: inRow });
  }
  return shown;
}

interface GroupParams<F extends StepField> {
  readonly field: F;
  readonly outer: Readonly<Record<string, RuleAnswer>>;
  readonly rules: FormRuleEngine;
}

/** O grupo com regra em subcampo passa a saber o que cada linha mostra. */
function withRowRules<F extends StepField>({
  field,
  outer,
  rules,
}: GroupParams<F>): F {
  const subfields = field.fields;
  if (subfields === undefined || !subfields.some(hasFormRule)) {
    return field;
  }
  return {
    ...field,
    rowFields: (row: GroupRow) => shownInRow({ subfields, row, outer, rules }),
  };
}

/**
 * Os campos que aparecem, numa passada na ordem do formulário: cada regra lê só as respostas dos anteriores que
 * aparecem (ADR 0019). O grupo leva a mesma avaliação para os subcampos de cada linha.
 */
export function visibleFields<F extends StepField>(
  params: VisibleFieldsParams<F>,
): readonly F[] {
  const { fields, values, rules } = params;
  const answers: Record<string, RuleAnswer> = {};
  const visible: F[] = [];
  for (const field of fields) {
    const rule = field.visibleWhen ?? '';
    if (hasFormRule(field) && !rules.matches({ rule, answers })) {
      continue;
    }
    visible.push(withRowRules({ field, outer: { ...answers }, rules }));
    keepAnswer({ field, values, answers });
  }
  return visible;
}
