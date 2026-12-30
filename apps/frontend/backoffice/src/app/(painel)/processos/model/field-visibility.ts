import {
  fieldKeys,
  stepFieldName,
  subfieldKeys,
} from '@/shared/process/field-keys';
import type { FieldType, StepField } from '@/shared/process/fields';

import { FORM_ROOT, ROW_ROOT } from './expression-roots';
import {
  comparisonOf,
  type FieldRule,
  needsValue,
  type RuleComparison,
  readRootedRule,
  valueSuits,
  writeRootedRule,
} from './field-visibility-rule';

const STRING_LITERAL = /"(?:[^"\\]|\\.)*"|'(?:[^'\\]|\\.)*'/g;

function citedNames(expression: string, root: string): readonly string[] {
  const code = expression.replace(STRING_LITERAL, '""');
  const reference = new RegExp(
    String.raw`(?<![\w.])${root}\.([A-Za-z_]\w*)`,
    'g',
  );
  return Array.from(code.matchAll(reference), ([, name = '']) => name);
}

/** O nome do campo na tela, pela posição dele no formulário. */
function nameAt(fields: readonly StepField[], index: number): string {
  return stepFieldName({ field: fields[index], position: index + 1 });
}

/** A regra que o menu representa, com o campo que ela cita. */
export interface SimpleFieldRule {
  readonly kind: 'simple';
  readonly rule: FieldRule;
  readonly comparison: RuleComparison;
  readonly cited: StepField;
  readonly citedName: string;
}

/** A regra que deixou de valer; o campo e a comparação vêm quando só o valor não serve mais. */
export interface BrokenRule {
  readonly kind: 'broken';
  readonly message: string;
  readonly cited?: StepField;
  readonly comparison?: RuleComparison;
}

export type RuleState =
  | { readonly kind: 'always' }
  | { readonly kind: 'custom' }
  | BrokenRule
  | SimpleFieldRule;

interface ReferenceParams {
  readonly name: string;
  readonly fields: readonly StepField[];
  /** Chave de cada campo, na ordem do formulário. */
  readonly keys: readonly string[];
  readonly index: number;
}

function referenceProblem(params: ReferenceParams): string | undefined {
  const { name, fields, keys, index } = params;
  const position = keys.indexOf(name);
  if (position === -1) {
    return `A regra cita "${name}", que não está mais no formulário. Escolha outro campo ou mostre sempre.`;
  }
  if (position < index) {
    return undefined;
  }
  if (position === index) {
    return 'A regra cita o próprio campo. Escolha um campo anterior.';
  }
  const later = nameAt(fields, position);
  return `A regra cita "${later}", que vem depois deste campo. Mova "${later}" para antes ou escolha outro.`;
}

/** A chave de cada campo, na ordem do formulário: a escrita ou, sem ela, a sugerida pelo nome, como no backend. */
function keysOf(fields: readonly StepField[], row: boolean): readonly string[] {
  const keys = row ? subfieldKeys(fields) : fieldKeys(fields);
  return fields.map((field) => keys.get(field.id) ?? '');
}

export interface RuleStateParams {
  readonly fields: readonly StepField[];
  readonly fieldId: string;
  /** Os campos são os subcampos de um grupo, e a regra cita os anteriores da linha. */
  readonly row?: boolean;
}

/** Como a regra do campo está no formulário: sem regra, no menu, escrita à mão ou já sem valer. */
export function ruleState({
  fields,
  fieldId,
  row = false,
}: RuleStateParams): RuleState {
  const root = row ? ROW_ROOT : FORM_ROOT;
  const index = fields.findIndex((item) => item.id === fieldId);
  const expression = fields[index]?.visibleWhen?.trim() ?? '';
  if (expression === '') {
    return { kind: 'always' };
  }
  const keys = keysOf(fields, row);
  for (const name of citedNames(expression, root)) {
    const message = referenceProblem({ name, fields, keys, index });
    if (message !== undefined) {
      return { kind: 'broken', message };
    }
  }
  return menuState({ expression, fields, keys, root });
}

interface MenuStateParams {
  readonly expression: string;
  readonly fields: readonly StepField[];
  readonly keys: readonly string[];
  readonly root: string;
}

function menuState(params: MenuStateParams): RuleState {
  const { expression, fields, keys, root } = params;
  const rule = readRootedRule({ expression, root });
  const position = rule === undefined ? -1 : keys.indexOf(rule.name);
  if (rule === undefined || position === -1) {
    return { kind: 'custom' };
  }
  const cited = fields[position];
  const citedName = nameAt(fields, position);
  const comparison = comparisonOf({ rule, type: cited.type });
  const message = valueProblem({ rule, cited, citedName });
  if (message !== undefined) {
    return { kind: 'broken', message, cited, comparison };
  }
  return comparison === undefined
    ? { kind: 'custom' }
    : { kind: 'simple', rule, comparison, cited, citedName };
}

interface ValueProblemParams {
  readonly rule: FieldRule;
  readonly cited: StepField;
  readonly citedName: string;
}

/** O valor que o campo citado nunca responde: a opção que saiu da lista ou um valor de outro tipo. */
function valueProblem(params: ValueProblemParams): string | undefined {
  const { rule, cited, citedName } = params;
  if (rule.kind === 'presence') {
    return undefined;
  }
  if (!valueSuits({ rule, type: cited.type })) {
    return `A regra compara "${citedName}" com um valor que não é do tipo dele. Escolha a comparação de novo.`;
  }
  const options = cited.options?.map((option) => option.trim());
  const missing =
    cited.type === 'choice' && !options?.includes(String(rule.value));
  return missing
    ? `A regra espera a opção "${rule.value}", que não está mais em "${citedName}". Escolha outra opção.`
    : undefined;
}

const PHRASES: Readonly<Record<RuleComparison, string>> = {
  '==': 'for igual a',
  '!=': 'for diferente de',
  '>': 'for maior que',
  '>=': 'for maior ou igual a',
  '<': 'for menor que',
  '<=': 'for menor ou igual a',
  checked: 'estiver marcada',
  unchecked: 'não estiver marcada',
  filled: 'estiver preenchido',
  empty: 'não estiver preenchido',
};

const LIST_PHRASES: Readonly<Partial<Record<RuleComparison, string>>> = {
  filled: 'tiver algum item',
  empty: 'não tiver nenhum item',
};

const GROUP_PHRASES: Readonly<Partial<Record<RuleComparison, string>>> = {
  filled: 'tiver alguma linha',
  empty: 'não tiver nenhuma linha',
};

/** As frases próprias de um tipo de campo, no lugar das comuns. */
const TYPE_PHRASES: Readonly<
  Partial<Record<FieldType, Readonly<Partial<Record<RuleComparison, string>>>>>
> = { list: LIST_PHRASES, group: GROUP_PHRASES };

const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/;

function valueText({ rule, comparison }: SimpleFieldRule): string {
  if (rule.kind !== 'compare' || !needsValue(comparison)) {
    return '';
  }
  return ` ${String(rule.value).replace(ISO_DATE, '$3/$2/$1')}`;
}

/** A regra em uma frase; `undefined` para o campo que aparece sempre. */
export function ruleSummary(state: RuleState): string | undefined {
  if (state.kind === 'always') {
    return undefined;
  }
  if (state.kind === 'broken') {
    return state.message;
  }
  if (state.kind === 'custom') {
    return 'Aparece conforme uma regra escrita.';
  }
  const { cited, citedName, comparison } = state;
  const phrase = TYPE_PHRASES[cited.type]?.[comparison] ?? PHRASES[comparison];
  return `Aparece quando ${citedName} ${phrase}${valueText(state)}.`;
}

export interface FollowedRulesParams {
  readonly before: readonly StepField[];
  readonly after: readonly StepField[];
}

interface FollowedRuleParams extends FollowedRulesParams {
  readonly row: boolean;
}

function followedRule(
  field: StepField,
  { before, after, row }: FollowedRuleParams,
): StepField {
  const root = row ? ROW_ROOT : FORM_ROOT;
  const rule = readRootedRule({ expression: field.visibleWhen ?? '', root });
  if (rule === undefined) {
    return field;
  }
  const position = keysOf(before, row).indexOf(rule.name);
  if (position === -1) {
    return field;
  }
  const keys = row ? subfieldKeys(after) : fieldKeys(after);
  const name = keys.get(before[position].id);
  return name === undefined || name === rule.name
    ? field
    : {
        ...field,
        visibleWhen: writeRootedRule({ rule: { ...rule, name }, root }),
      };
}

/** O grupo com as condições dos subcampos acompanhando os subcampos e os campos do topo que elas citam. */
function followedGroup(
  group: StepField,
  params: FollowedRulesParams,
): StepField {
  const { fields = [] } = group;
  if (fields.length === 0) {
    return group;
  }
  const earlier = params.before.find((field) => field.id === group.id);
  const rows = { before: earlier?.fields ?? [], after: fields, row: true };
  const followed = fields.map((subfield) =>
    followedRule(followedRule(subfield, rows), { ...params, row: false }),
  );
  const unchanged = followed.every((item, index) => item === fields[index]);
  return unchanged ? group : { ...group, fields: followed };
}

/**
 * Os campos com as regras do menu acompanhando o campo que citam quando a chave dele muda; a regra escrita à mão fica
 * como está.
 */
export function withFollowedRules(
  params: FollowedRulesParams,
): readonly StepField[] {
  const followed = params.after.map((field) =>
    followedGroup(followedRule(field, { ...params, row: false }), params),
  );
  const unchanged = followed.every(
    (item, index) => item === params.after[index],
  );
  return unchanged ? params.after : followed;
}
