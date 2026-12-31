import type { ProposedExample } from '@/shared/api/assistance-contract';
import { fieldKeys } from '@/shared/process/field-keys';
import type { FieldValues } from '@/shared/process/fields';
import { withLevel } from '../../description/model/materialize';
import type { Graph, GraphNode } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { STEPS_ROOT } from '../../model/expression-roots';
import { graphAt } from '../../model/subprocess';
import type { ExpectationRow } from './expectation';
import { firstCondition, stepNode } from './rule-condition';

const SAMPLE_TEXT = 'Exemplo';
const CENTS = 100;

type FormField = NonNullable<GraphNode['data']['fields']>[number];

interface Form {
  readonly nodeId: string;
  readonly fields: readonly FormField[];
  /** O número que a condição compara. */
  readonly amount?: FormField;
  readonly flag?: FormField;
  /** O campo que só aparece com o sinal marcado. */
  readonly reason?: FormField;
  readonly limit?: number;
}

interface FormParams {
  readonly graph: Graph;
  readonly decision: GraphNode;
}

function numericForm({ graph }: FormParams): GraphNode | undefined {
  return graph.nodes.find((node) =>
    node.data.fields?.some((field) => field.type === 'number'),
  );
}

type FlagAndReason = Pick<Form, 'flag' | 'reason'>;

/** O par em que um campo só aparece quando outro está marcado. */
function flagAndReason(fields: readonly FormField[]): FlagAndReason {
  const keys = fieldKeys(fields);
  for (const reason of fields) {
    const flag = fields.find(
      (field) =>
        reason.visibleWhen?.trim() ===
        `formulario.${keys.get(field.id)} == true`,
    );
    if (flag !== undefined) {
      return { flag, reason };
    }
  }
  return {};
}

function formOf({ graph, decision }: FormParams): Form | undefined {
  const condition = firstCondition(decision);
  const node =
    condition === undefined
      ? numericForm({ graph, decision })
      : stepNode({ graph, stepKey: condition.read.stepKey });
  const fields = node?.data.fields ?? [];
  if (node === undefined || fields.length === 0) {
    return undefined;
  }
  const keys = fieldKeys(fields);
  const amount =
    fields.find((field) => keys.get(field.id) === condition?.read.dataKey) ??
    fields.find((field) => field.type === 'number');
  const { flag, reason } = flagAndReason(fields);
  const value = condition?.read.value;
  const limit = typeof value === 'number' ? value : undefined;
  return { nodeId: node.id, fields, amount, flag, reason, limit };
}

function sampleOf(field: FormField): string | boolean {
  if (field.type === 'checkbox') {
    return false;
  }
  return field.type === 'number' ? '1' : SAMPLE_TEXT;
}

function filled(form: Form): Record<string, unknown> {
  const values: Record<string, unknown> = {};
  for (const field of form.fields) {
    const always = field.required && field.visibleWhen === undefined;
    if (always || field === form.flag) {
      values[field.id] = sampleOf(field);
    }
  }
  return values;
}

interface RowParams {
  readonly form: Form;
  readonly id: string;
  readonly name: string;
  readonly amount: number | undefined;
  readonly flagged?: boolean;
  readonly justified?: boolean;
  readonly brokenData?: true;
}

function row({
  form,
  id,
  name,
  amount,
  flagged = false,
  justified = false,
  brokenData,
}: RowParams): ExpectationRow {
  const values = filled(form);
  if (form.amount !== undefined) {
    if (amount === undefined) {
      delete values[form.amount.id];
    } else {
      values[form.amount.id] = String(amount);
    }
  }
  if (form.flag !== undefined) {
    values[form.flag.id] = flagged;
  }
  if (form.reason !== undefined && justified) {
    values[form.reason.id] = SAMPLE_TEXT;
  }
  return {
    id,
    name,
    values: { [form.nodeId]: values as FieldValues },
    expected: null,
    ...(brokenData === undefined ? {} : { brokenData }),
  };
}

function written(amount: number): string {
  return amount.toLocaleString('pt-BR', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 20,
  });
}

interface Near {
  readonly limit: number;
  readonly cents: number;
}

function near({ limit, cents }: Near): number {
  return (Math.round(limit * CENTS) + cents) / CENTS;
}

function urgencyText(form: Form): string {
  const { flag, reason } = form;
  return flag === undefined || reason === undefined
    ? ''
    : `, ${flag.label.toLowerCase()} com ${reason.label.toLowerCase()}`;
}

function limitRows(form: Form): ExpectationRow[] {
  const { limit, amount } = form;
  if (limit === undefined || amount === undefined) {
    return [];
  }
  const nameOf = (value: number) => `${amount.label} ${written(value)}`;
  const below = near({ limit, cents: -1 });
  const above = near({ limit, cents: 1 });
  return [
    row({ form, id: 'below-limit', name: nameOf(below), amount: below }),
    row({
      form,
      id: 'at-limit',
      name: `${nameOf(limit)}${urgencyText(form)}`,
      amount: limit,
      flagged: true,
      justified: true,
    }),
    row({ form, id: 'above-limit', name: nameOf(above), amount: above }),
  ];
}

function exceptionRows(form: Form): ExpectationRow[] {
  const { flag, reason, amount, limit } = form;
  const usual = limit ?? 1;
  const rows: ExpectationRow[] = [];
  if (flag !== undefined && reason !== undefined) {
    const name = `${flag.label} sem ${reason.label.toLowerCase()}`;
    rows.push(
      row({
        form,
        id: 'urgent-without-justification',
        name,
        amount: usual,
        flagged: true,
      }),
    );
  }
  if (amount !== undefined) {
    const name = `${amount.label} ausente`;
    rows.push(row({ form, id: 'missing-amount', name, amount: undefined }));
  }
  rows.push(
    row({
      form,
      id: 'evaluation-error',
      name: 'Erro de avaliação',
      amount: near({ limit: usual, cents: 1 }),
      brokenData: true,
    }),
  );
  return rows;
}

interface Suggested {
  readonly form: Form;
  readonly example: ProposedExample;
  readonly number: number;
}

function suggestedRow({ form, example, number }: Suggested): ExpectationRow {
  const keys = fieldKeys(form.fields);
  const values = filled(form);
  const texts: string[] = [];
  for (const { nodeId, dataKey, value } of example.values) {
    const field = form.fields.find(
      (item) => keys.get(item.id) === dataKey || item.id === dataKey,
    );
    if (nodeId === form.nodeId && field !== undefined) {
      values[field.id] = field.type === 'checkbox' ? value === 'true' : value;
      texts.push(`${field.label}: ${value}`);
    }
  }
  return {
    id: `example-${number}`,
    name: `Sugestão ${number} (${texts.join(', ')})`,
    values: { [form.nodeId]: values as FieldValues },
    expected: null,
  };
}

export interface ProposeRowsParams {
  readonly graph: Graph;
  readonly decisionId: string;
  readonly examples?: readonly ProposedExample[];
}

/** As entradas que valem a pena testar numa decisão; o esperado fica para a pessoa. */
export function proposeRows({
  graph,
  decisionId,
  examples = [],
}: ProposeRowsParams): ExpectationRow[] {
  const decision = graph.nodes.find((node) => node.id === decisionId);
  const form = decision === undefined ? undefined : formOf({ graph, decision });
  if (form === undefined) {
    return [];
  }
  const suggested = examples.map((example, index) =>
    suggestedRow({ form, example, number: index + 1 }),
  );
  return [...limitRows(form), ...exceptionRows(form), ...suggested];
}

export interface BrokenDataParams {
  readonly document: ProcessDocument;
  readonly decisionId: string;
  readonly levelPath?: readonly string[];
}

/** A cópia com o dado da condição trocado por um que não existe; `null` quando a condição não pode falhar. */
export function brokenDataDocument({
  document,
  decisionId,
  levelPath = [],
}: BrokenDataParams): ProcessDocument | null {
  const level = graphAt({ root: document.graph, path: levelPath });
  const decision = level?.nodes.find((node) => node.id === decisionId);
  const condition = firstCondition(decision);
  if (
    level === undefined ||
    decision === undefined ||
    condition === undefined
  ) {
    return null;
  }
  const { stepKey, dataKey } = condition.read;
  const missing = dataKey === 'total' ? 'inexistente' : 'total';
  const broken = condition.expression.replace(
    `${STEPS_ROOT}.${stepKey}.${dataKey}`,
    `${STEPS_ROOT}.${stepKey}.${missing}`,
  );
  const branches = decision.data.branches?.map((branch) =>
    branch.id === condition.branchId
      ? { ...branch, condition: broken }
      : branch,
  );
  const changed = { ...decision, data: { ...decision.data, branches } };
  const nodes = level.nodes.map((node) => (node === decision ? changed : node));
  return withLevel({
    document,
    levelPath,
    before: level,
    after: { ...level, nodes },
  });
}
