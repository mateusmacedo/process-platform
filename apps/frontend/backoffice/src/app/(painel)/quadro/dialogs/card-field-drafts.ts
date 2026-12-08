import type { ProblemField } from '@/shared/api/problem';
import { suggestDataKey, uniqueDataKey } from '@/shared/process/data-keys';

import type {
  CardFieldDefinition,
  CardFieldValue,
} from '../model/card-field-types';

/** O formato do campo como a pessoa escolhe; a data e a lista de opções são textos no esquema. */
export type FieldFormat = 'text' | 'number' | 'date' | 'boolean' | 'options';

export interface FieldFormatOption {
  readonly format: FieldFormat;
  readonly name: string;
}

const FORMAT_NAMES: Readonly<Record<FieldFormat, string>> = {
  text: 'Texto',
  number: 'Número decimal',
  date: 'Data',
  boolean: 'Sim ou não',
  options: 'Lista de opções',
};

const FORMAT_ORDER: readonly FieldFormat[] = [
  'text',
  'number',
  'date',
  'boolean',
  'options',
];

export const FIELD_FORMATS: readonly FieldFormatOption[] = FORMAT_ORDER.map(
  (format) => ({ format, name: FORMAT_NAMES[format] }),
);

/** O que a pessoa preenche no formulário do campo. */
export interface FieldForm {
  readonly title: string;
  readonly format: FieldFormat;
  readonly options: string;
  readonly defaultValue: string;
  readonly required: boolean;
}

export const EMPTY_FIELD_FORM: FieldForm = {
  title: '',
  format: 'text',
  options: '',
  defaultValue: '',
  required: false,
};

export function formatOf(field: CardFieldDefinition): FieldFormat {
  if (field.type === 'number') {
    return 'number';
  }
  if (field.type === 'boolean') {
    return 'boolean';
  }
  if (field.options !== undefined) {
    return 'options';
  }
  return field.date ? 'date' : 'text';
}

export function formatName(field: CardFieldDefinition): string {
  return FORMAT_NAMES[formatOf(field)];
}

export function formOf(field: CardFieldDefinition): FieldForm {
  const defaultValue = field.defaultValue;
  return {
    title: field.title,
    format: formatOf(field),
    options: (field.options ?? []).map(String).join('\n'),
    defaultValue: defaultValue === undefined ? '' : String(defaultValue),
    required: field.required,
  };
}

/** As opções escritas, uma por linha, sem as linhas vazias. */
export function optionsOf(text: string): string[] {
  const options: string[] = [];
  for (const line of text.split('\n')) {
    const option = line.trim();
    if (option !== '') {
      options.push(option);
    }
  }
  return options;
}

function defaultOf(form: FieldForm): CardFieldValue | undefined {
  const text = form.defaultValue.trim();
  if (text === '') {
    return undefined;
  }
  if (form.format === 'number') {
    return Number(text);
  }
  if (form.format === 'boolean') {
    return text === 'true';
  }
  return text;
}

function typeOf(format: FieldFormat): CardFieldDefinition['type'] {
  if (format === 'number') {
    return 'number';
  }
  return format === 'boolean' ? 'boolean' : 'string';
}

export interface FieldOfFormParams {
  readonly form: FieldForm;
  readonly name: string;
}

export function fieldOfForm({
  form,
  name,
}: FieldOfFormParams): CardFieldDefinition {
  return {
    name,
    title: form.title.trim(),
    type: typeOf(form.format),
    date: form.format === 'date' ? true : undefined,
    options: form.format === 'options' ? optionsOf(form.options) : undefined,
    defaultValue: defaultOf(form),
    required: form.required,
  };
}

/** Por que o formulário ainda não vira campo, por parte; sem nenhuma, ele vira. */
export interface FormProblems {
  readonly title?: string;
  readonly options?: string;
}

export function formProblems(form: FieldForm): FormProblems {
  const untitled = form.title.trim() === '';
  const withoutOptions =
    form.format === 'options' && optionsOf(form.options).length === 0;
  return {
    title: untitled ? 'Dê um rótulo ao campo.' : undefined,
    options: withoutOptions
      ? 'Escreva ao menos uma opção, uma por linha.'
      : undefined,
  };
}

export function hasProblems(problems: FormProblems): boolean {
  return problems.title !== undefined || problems.options !== undefined;
}

export interface FieldNameParams {
  readonly title: string;
  /** Os nomes que o tipo já usa. */
  readonly taken: ReadonlySet<string>;
}

/**
 * O nome do campo novo nos valores do card, tirado do rótulo pela mesma regra das chaves dos dados de um processo
 * ("Nota fiscal" vira `nota_fiscal`; repetido, `nota_fiscal_2`), que cabe na regra do serviço: começa por letra, só
 * letras, números e `_`, até 40 caracteres.
 */
export function fieldNameOf({ title, taken }: FieldNameParams): string {
  return uniqueDataKey({ base: suggestDataKey(title), taken });
}

/** offset `-1` sobe, `1` desce. */
export interface FieldMoveParams {
  readonly fields: readonly CardFieldDefinition[];
  readonly name: string;
  readonly offset: -1 | 1;
}

/** Os campos com o escolhido uma posição acima ou abaixo; na ponta, a mesma lista. */
export function movedField(params: FieldMoveParams): CardFieldDefinition[] {
  const { fields, name, offset } = params;
  const moved = [...fields];
  const from = moved.findIndex((field) => field.name === name);
  const to = from + offset;
  if (from < 0 || to < 0 || to >= moved.length) {
    return moved;
  }
  const [field] = moved.splice(from, 1);
  moved.splice(to, 0, field);
  return moved;
}

export interface FieldPutParams {
  readonly fields: readonly CardFieldDefinition[];
  readonly field: CardFieldDefinition;
}

/** Os campos com o campo no lugar do de mesmo nome, ou no fim, se é novo. */
export function withField({
  fields,
  field,
}: FieldPutParams): CardFieldDefinition[] {
  const next: CardFieldDefinition[] = [];
  let replaced = false;
  for (const current of fields) {
    if (current.name === field.name) {
      next.push(field);
      replaced = true;
    } else {
      next.push(current);
    }
  }
  if (!replaced) {
    next.push(field);
  }
  return next;
}

export interface FieldRemovalParams {
  readonly fields: readonly CardFieldDefinition[];
  readonly name: string;
}

export function withoutField({
  fields,
  name,
}: FieldRemovalParams): CardFieldDefinition[] {
  return fields.filter((field) => field.name !== name);
}

/** A parte do formulário de um ponto recusado do esquema. */
export type FieldPart = 'title' | 'format' | 'options' | 'defaultValue';

const PART_OF_KEYWORD: Readonly<Record<string, FieldPart>> = {
  title: 'title',
  type: 'format',
  format: 'format',
  enum: 'options',
  default: 'defaultValue',
};

/** Um ponto recusado do esquema: o campo e a parte dele, quando o caminho diz (`properties.valor.enum`). */
export interface PlacedRefusal {
  readonly name?: string;
  readonly part?: FieldPart;
  readonly message: string;
}

export function placeRefusal(refused: ProblemField): PlacedRefusal {
  const [root, name, keyword] = refused.name.split('.');
  if (root !== 'properties' || name === undefined) {
    return { message: refused.message };
  }
  const part = keyword === undefined ? undefined : PART_OF_KEYWORD[keyword];
  return { name, part, message: refused.message };
}
