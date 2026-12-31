import type { TaskData } from '@/shared/api/task-contract';

import { isRecord } from './stored-values';

const TASK_SOURCE = 'Tarefa';
const INSTRUCTION_SOURCE = 'Sua instrução';
const NOT_FOUND = 'Fonte não localizada';

export interface CardText {
  readonly title: string;
  readonly description: string;
  readonly fields: readonly {
    readonly label: string;
    readonly value: string;
  }[];
}

export interface FieldSourcesParams {
  readonly excerpt: string;
  readonly task: TaskData;
  readonly card?: CardText;
  /** O rótulo do campo pedido, que o serviço também envia como parte da tarefa. */
  readonly fieldLabel?: string;
  /** A instrução enviada no pedido. */
  readonly instruction?: string;
}

interface Source {
  readonly label: string;
  readonly text: string | undefined;
}

function scalarText(value: unknown): string | undefined {
  if (typeof value === 'boolean') {
    return value ? 'sim' : 'não';
  }
  return typeof value === 'string' || typeof value === 'number'
    ? String(value)
    : undefined;
}

/**
 * O valor no texto em que o serviço `assistance` o envia ao modelo.
 *
 * WHY: o trecho citado é procurado nesse texto, e não no que a tela formata: data fica como `2026-12-20`, booleano como
 * `sim` ou `não`, lista separada por vírgula, e linha de grupo fica de fora.
 */
export function sourceTextOf(value: unknown): string | undefined {
  if (!Array.isArray(value)) {
    return scalarText(value);
  }
  const items: string[] = [];
  for (const item of value) {
    const text = scalarText(item);
    if (text !== undefined) {
      items.push(text);
    }
  }
  return items.length > 0 ? items.join(', ') : undefined;
}

export interface CardRead {
  readonly title: string;
  readonly description: string;
  readonly fields: unknown;
}

/** O texto do cartão lido no `board`, com os campos pela chave, na ordem em que o serviço os envia. */
export function cardTextOf({ title, description, fields }: CardRead): CardText {
  const texts: { label: string; value: string }[] = [];
  const entries = isRecord(fields) ? Object.entries(fields) : [];
  for (const [label, raw] of entries.sort(([a], [b]) => a.localeCompare(b))) {
    const value = sourceTextOf(raw);
    if (value !== undefined) {
      texts.push({ label, value });
    }
  }
  return { title, description, fields: texts };
}

function taskSources(task: TaskData, fieldLabel?: string): Source[] {
  const texts = [
    task.stepName,
    fieldLabel,
    task.instructions,
    task.expectedResult,
    task.description,
  ];
  return texts.map((text) => ({
    label: TASK_SOURCE,
    text: text ?? undefined,
  }));
}

function processSources({ processData }: TaskData): Source[] {
  if (processData === undefined) {
    return [];
  }
  const fields = [
    ...processData.inputs,
    ...processData.steps.flatMap((step) => step.fields),
  ];
  return fields.map((field) => ({
    label: `Dados do processo: ${field.label}`,
    text: sourceTextOf(field.value),
  }));
}

function cardSources(card?: CardText): Source[] {
  if (card === undefined) {
    return [];
  }
  const fields = card.fields.map((field) => ({
    label: `Cartão: ${field.label}`,
    text: field.value,
  }));
  return [
    { label: 'Cartão: Título', text: card.title },
    { label: 'Cartão: Descrição', text: card.description },
    ...fields,
  ];
}

/** Onde o trecho usado foi encontrado; a fonte só é afirmada quando o texto dela o contém. */
export function fieldSourcesOf({
  excerpt,
  task,
  card,
  fieldLabel,
  instruction,
}: FieldSourcesParams): readonly string[] {
  const sources = [
    ...taskSources(task, fieldLabel),
    ...processSources(task),
    ...cardSources(card),
    { label: INSTRUCTION_SOURCE, text: instruction },
  ];
  const found = new Set<string>();
  for (const { label, text } of sources) {
    if (text?.includes(excerpt)) {
      found.add(label);
    }
  }
  return found.size > 0 ? [...found] : [NOT_FOUND];
}
