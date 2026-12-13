import { CFormInput, CFormSelect } from '@coreui/react';
import { useState } from 'react';

import {
  type ConditionOperator,
  operatorsFor,
  readCondition,
  type SimpleCondition,
  typedValue,
  writeCondition,
} from '../model/condition-builder';
import type { OfferedData, OfferedStep } from '../model/data-catalog';

/** Um dado escolhido no construtor, com o bloco e o campo de onde ele vem. */
export interface DataPick {
  readonly nodeId: string;
  readonly stepKey: string;
  readonly dataKey: string;
  readonly fieldId?: string;
}

/** O que está escolhido no construtor, ainda como a pessoa escolheu ou digitou. */
interface Draft {
  /** `<chave do bloco>.<chave do dado>`; vazio enquanto nenhum dado foi escolhido. */
  readonly reference: string;
  readonly operator: ConditionOperator;
  readonly text: string;
}

const EMPTY_DRAFT: Draft = { reference: '', operator: '==', text: '' };

function draftOf(condition: SimpleCondition | undefined): Draft {
  if (condition === undefined) {
    return EMPTY_DRAFT;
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

interface ValueControlProps {
  readonly name: string;
  readonly choice: Choice;
  readonly options: readonly string[];
  readonly text: string;
  readonly onChange: (text: string) => void;
}

function ValueControl({
  name,
  choice,
  options,
  text,
  onChange,
}: Readonly<ValueControlProps>) {
  const label = `Valor da condição do ramo ${name}`;
  const { type } = choice.data;
  if (type === 'checkbox') {
    return (
      <CFormSelect
        size="sm"
        aria-label={label}
        value={text === 'false' ? 'false' : 'true'}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="true">marcado</option>
        <option value="false">desmarcado</option>
      </CFormSelect>
    );
  }
  if (type === 'choice' && options.length > 0) {
    return (
      <CFormSelect
        size="sm"
        aria-label={label}
        value={text}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">Escolha o valor</option>
        {options.map((option) => (
          <option key={option} value={option}>
            {option}
          </option>
        ))}
      </CFormSelect>
    );
  }
  let inputType = 'text';
  if (type === 'number') {
    inputType = 'number';
  } else if (type === 'date') {
    inputType = 'date';
  }
  return (
    <CFormInput
      size="sm"
      type={inputType}
      aria-label={label}
      placeholder="Valor"
      value={text}
      onChange={(event) => onChange(event.target.value)}
    />
  );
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
  const draft = pending ?? draftOf(readCondition(expression));
  const choice = choices.find((item) => item.reference === draft.reference);
  const operators = choice ? operatorsFor(choice.data.type) : [];

  function apply(next: Draft, chosen: Choice | undefined) {
    const value =
      chosen === undefined
        ? undefined
        : typedValue({ type: chosen.data.type, text: next.text });
    if (chosen === undefined || value === undefined) {
      setPending(next);
      return;
    }
    setPending(null);
    onChange(
      writeCondition({
        stepKey: chosen.step.key,
        dataKey: chosen.data.key,
        operator: next.operator,
        value,
      }),
    );
  }

  function pickReference(reference: string) {
    const chosen = choices.find((item) => item.reference === reference);
    const first = chosen ? operatorsFor(chosen.data.type).at(0) : undefined;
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
          <ValueControl
            name={name}
            choice={choice}
            options={optionsOf(choice.data.fieldId)}
            text={draft.text}
            onChange={(text) => apply({ ...draft, text }, choice)}
          />
        </div>
      ) : null}
    </div>
  );
}
