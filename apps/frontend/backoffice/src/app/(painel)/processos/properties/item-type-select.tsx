import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { StepField } from '@/shared/process/fields';

import type { ProcessIssue } from '../model/issues';
import { ITEM_TYPE_OPTIONS, type StepFieldPatch } from '../model/step-fields';
import { problemProps } from './problem-props';

/** Valor do tipo dos itens que falta: a lista de valores sem tipo dos itens, que a validação aponta. */
const NO_ITEM_TYPE = '';
const MISSING_ITEM_TYPE = 'invalid-list-item-type';

export interface FieldRuleIssueParams {
  readonly issues: readonly ProcessIssue[];
  readonly code: string;
  readonly nodeId: string;
  readonly fieldId: string;
}

/**
 * O problema de uma regra dos campos da etapa, como `invalid-list-item-type`.
 *
 * NOTE: essas regras do `process` (`StepFieldRules`) põem o campo antes do bloco na chave (`<código>:<campo>:<bloco>`),
 * ao contrário das regras da chave e do valor inicial, que o `itemIssue` procura.
 */
export function fieldRuleIssue({
  issues,
  code,
  nodeId,
  fieldId,
}: FieldRuleIssueParams): ProcessIssue | undefined {
  const key = `${code}:${fieldId}:${nodeId}`;
  return issues.find((issue) => issue.key === key);
}

export interface ItemTypeSelectProps {
  /** Nome do campo, para o leitor de tela. */
  readonly name: string;
  readonly nodeId: string;
  readonly field: StepField;
  /** Problemas do bloco; o da lista sem tipo dos itens aparece aqui. */
  readonly issues: readonly ProcessIssue[];
  readonly onChange: (patch: StepFieldPatch) => void;
}

/**
 * O tipo dos itens da lista de valores (texto, número ou data), com o problema da validação do processo quando a lista
 * está sem ele.
 */
export function ItemTypeSelect({
  name,
  nodeId,
  field,
  issues,
  onChange,
}: Readonly<ItemTypeSelectProps>) {
  const id = useId();
  const value = field.itemType ?? NO_ITEM_TYPE;
  const issue = fieldRuleIssue({
    issues,
    code: MISSING_ITEM_TYPE,
    nodeId,
    fieldId: field.id,
  });
  return (
    <CFormSelect
      id={id}
      label="Tipo dos itens"
      size="sm"
      aria-label={`Tipo dos itens do campo ${name}`}
      {...problemProps({ controlId: id, message: issue?.message })}
      value={value}
      onChange={(event) => {
        const chosen = ITEM_TYPE_OPTIONS.find(
          (option) => option.value === event.target.value,
        );
        if (chosen) {
          onChange({ itemType: chosen.value });
        }
      }}
    >
      {value === NO_ITEM_TYPE ? (
        <option value={NO_ITEM_TYPE}>Escolha o tipo dos itens</option>
      ) : null}
      {ITEM_TYPE_OPTIONS.map((option) => (
        <option key={option.value} value={option.value}>
          Itens: {option.label}
        </option>
      ))}
    </CFormSelect>
  );
}
