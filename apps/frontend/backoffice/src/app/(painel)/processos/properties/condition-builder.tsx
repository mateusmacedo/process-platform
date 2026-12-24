import { CFormSelect } from '@coreui/react';
import { useState } from 'react';

import {
  type ConditionOperator,
  GROUP_COMPARISONS,
  isPresence,
  operatorsFor,
  type PresenceComparison,
  readCondition,
  readPresence,
  typedValue,
  writeCondition,
  writePresence,
} from '../model/condition-builder';
import type {
  OfferedData,
  OfferedStep,
  OfferedType,
} from '../model/data-catalog';
import { STEPS_ROOT } from '../model/expression-roots';
import type { Option } from '../model/fields';
import { ConditionValueControl } from './condition-value';

/** Um dado escolhido no construtor, com o bloco e o campo de onde ele vem. */
export interface DataPick {
  readonly nodeId: string;
  readonly stepKey: string;
  readonly dataKey: string;
  readonly fieldId?: string;
}

type Comparison = ConditionOperator | PresenceComparison;

/** O que está escolhido no construtor, ainda como a pessoa escolheu ou digitou. */
interface Draft {
  /** `<chave do bloco>.<chave do dado>`; vazio enquanto nenhum dado foi escolhido. */
  readonly reference: string;
  readonly operator: Comparison;
  readonly text: string;
}

const EMPTY_DRAFT: Draft = { reference: '', operator: '==', text: '' };

function presenceDraft(expression: string): Draft | undefined {
  const presence = readPresence({ expression, root: STEPS_ROOT });
  if (presence === undefined) {
    return undefined;
  }
  const operator = presence.filled ? 'filled' : 'empty';
  return { reference: presence.path, operator, text: '' };
}

function draftOf(expression: string): Draft {
  const condition = readCondition(expression);
  if (condition === undefined) {
    return presenceDraft(expression) ?? EMPTY_DRAFT;
  }
  return {
    reference: `${condition.stepKey}.${condition.dataKey}`,
    operator: condition.operator,
    text: String(condition.value),
  };
}

interface Choice {
  readonly reference: string;
  readonly label: string;
  readonly step: OfferedStep;
  readonly data: OfferedData;
}

/** O grupo não se compara com um valor: a condição pergunta se há alguma linha. */
function comparisonsOf(type: OfferedType): readonly Option<Comparison>[] {
  return type === 'group' ? GROUP_COMPARISONS : operatorsFor(type);
}

/** A presença só serve ao grupo, e ele só se pergunta assim: o resto fica no modo de texto. */
function fits(draft: Draft, choice: Choice): boolean {
  return isPresence(draft.operator) === (choice.data.type === 'group');
}

interface ExpressionOfParams {
  readonly draft: Draft;
  readonly choice: Choice;
}

/** A expressão da escolha; `undefined` enquanto falta um valor que sirva. */
function expressionOf({
  draft,
  choice,
}: ExpressionOfParams): string | undefined {
  const stepKey = choice.step.key;
  const dataKey = choice.data.key;
  const { operator } = draft;
  if (isPresence(operator)) {
    const reference = `${STEPS_ROOT}.${stepKey}.${dataKey}`;
    return writePresence({ reference, filled: operator === 'filled' });
  }
  const value = typedValue({ type: choice.data.type, text: draft.text });
  return value === undefined
    ? undefined
    : writeCondition({ stepKey, dataKey, operator, value });
}

/**
 * WHY: a condição simples compara um valor só; a lista de valores se confere numa expressão escrita, com `size()`,
 * `in` ou as macros, como o ADR 0041 descreve.
 */
function comparable(data: OfferedData): boolean {
  return data.type !== 'list';
}

function choicesOf(steps: readonly OfferedStep[]): Choice[] {
  const choices: Choice[] = [];
  for (const step of steps) {
    for (const data of step.data.filter(comparable)) {
      choices.push({
        reference: `${step.key}.${data.key}`,
        label: `${step.name}: ${data.label}`,
        step,
        data,
      });
    }
  }
  return choices;
}

export interface ConditionBuilderProps {
  /** Nome do ramo, para os rótulos. */
  readonly name: string;
  readonly expression: string;
  /** Blocos cujos dados a condição pode ler. */
  readonly steps: readonly OfferedStep[];
  /** Opções de cada campo de lista, pelo id do campo. */
  readonly optionsOf: (fieldId: string | undefined) => readonly string[];
  readonly onChange: (expression: string) => void;
  /** Avisa o dado escolhido, para o editor fixar as chaves que a condição passa a citar. */
  readonly onPick: (pick: DataPick) => void;
}

/**
 * Monta a condição de um ramo sem escrever: um dado de um bloco anterior, a comparação e o valor. A condição escrita
 * à mão em outro formato continua valendo; o construtor só não a mostra.
 *
 * NOTE: `pending` guarda a escolha incompleta (dado sem valor), que ainda não é uma condição: ela fica só no componente
 * até completar.
 */
export function ConditionBuilder({
  name,
  expression,
  steps,
  optionsOf,
  onChange,
  onPick,
}: Readonly<ConditionBuilderProps>) {
  const [pending, setPending] = useState<Draft | null>(null);
  const [seen, setSeen] = useState(expression);
  if (seen !== expression) {
    setSeen(expression);
    setPending(null);
  }
  const choices = choicesOf(steps);
  if (choices.length === 0) {
    return (
      <p className="small text-body-secondary mt-1 mb-0">
        Nenhum bloco anterior oferece dados para montar a condição.
      </p>
    );
  }
  const draft = pending ?? draftOf(expression);
  const choice = choices.find(
    (item) => item.reference === draft.reference && fits(draft, item),
  );
  const operators = choice ? comparisonsOf(choice.data.type) : [];

  function apply(next: Draft, chosen: Choice | undefined) {
    const written =
      chosen === undefined
        ? undefined
        : expressionOf({ draft: next, choice: chosen });
    if (written === undefined) {
      setPending(next);
      return;
    }
    setPending(null);
    onChange(written);
  }

  function pickReference(reference: string) {
    const chosen = choices.find((item) => item.reference === reference);
    const first = chosen ? comparisonsOf(chosen.data.type).at(0) : undefined;
    const text = chosen?.data.type === 'checkbox' ? 'true' : '';
    if (chosen) {
      onPick({
        nodeId: chosen.step.nodeId,
        stepKey: chosen.step.key,
        dataKey: chosen.data.key,
        fieldId: chosen.data.fieldId,
      });
    }
    apply({ reference, operator: first?.value ?? '==', text }, chosen);
  }

  return (
    <div className="d-grid gap-1 mt-1">
      <CFormSelect
        size="sm"
        aria-label={`Dado da condição do ramo ${name}`}
        value={choice ? draft.reference : ''}
        onChange={(event) => pickReference(event.target.value)}
      >
        <option value="">Montar com um dado…</option>
        {choices.map((item) => (
          <option key={item.reference} value={item.reference}>
            {item.label}
          </option>
        ))}
      </CFormSelect>
      {choice ? (
        <div className="d-flex gap-1">
          <CFormSelect
            size="sm"
            aria-label={`Comparação da condição do ramo ${name}`}
            value={draft.operator}
            onChange={(event) => {
              const chosen = operators.find(
                (option) => option.value === event.target.value,
              );
              if (chosen) {
                apply({ ...draft, operator: chosen.value }, choice);
              }
            }}
          >
            {operators.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </CFormSelect>
          {isPresence(draft.operator) ? null : (
            <ConditionValueControl
              label={`Valor da condição do ramo ${name}`}
              type={choice.data.type}
              options={choice.data.options ?? optionsOf(choice.data.fieldId)}
              text={draft.text}
              onChange={(text) => apply({ ...draft, text }, choice)}
            />
          )}
        </div>
      ) : null}
    </div>
  );
}
