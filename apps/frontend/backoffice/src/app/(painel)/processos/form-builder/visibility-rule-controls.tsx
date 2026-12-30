import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import {
  fieldKeys,
  stepFieldName,
  subfieldKeys,
} from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';
import { FORM_ROOT, ROW_ROOT } from '../model/expression-roots';
import type { RuleState } from '../model/field-visibility';
import {
  comparisonsFor,
  needsValue,
  type RuleComparison,
  ruleFor,
  writeRootedRule,
} from '../model/field-visibility-rule';
import { ConditionValueControl } from '../properties/condition-value';
import type { FieldRuleChange } from './visibility-settings';

/** O que os controles mostram; vale enquanto a expressão do campo é a que o produziu. */
interface Draft {
  readonly expression: string;
  readonly citedId: string;
  readonly comparison: RuleComparison;
  readonly text: string;
  /** Falso enquanto falta escolher algo, e a regra do campo ainda não é esta. */
  readonly complete: boolean;
}

interface DraftOfParams {
  readonly state: RuleState;
  readonly expression: string;
}

function draftOf({ state, expression }: DraftOfParams): Draft {
  if (state.kind === 'simple') {
    const { rule, comparison, cited } = state;
    const text = rule.kind === 'compare' ? String(rule.value) : '';
    return { expression, citedId: cited.id, comparison, text, complete: true };
  }
  const cited = state.kind === 'broken' ? state.cited : undefined;
  const kept = state.kind === 'broken' ? state.comparison : undefined;
  return {
    expression,
    citedId: cited?.id ?? '',
    comparison: kept ?? firstComparison(cited),
    text: '',
    complete: state.kind !== 'always',
  };
}

function firstComparison(cited: StepField | undefined): RuleComparison {
  const comparisons = cited === undefined ? [] : comparisonsFor(cited.type);
  return comparisons.at(0)?.value ?? '==';
}

export interface VisibilityRuleControlsProps {
  readonly fields: readonly StepField[];
  /** Campos anteriores, os únicos que a regra pode citar. */
  readonly previous: readonly StepField[];
  /** Nome do campo que a regra mostra, para os rótulos. */
  readonly name: string;
  readonly expression: string;
  readonly state: RuleState;
  readonly onRuleChange: (change: FieldRuleChange) => void;
  /** Os campos são os subcampos de um grupo. */
  readonly row?: boolean;
}

/** Monta a regra sem escrever: um campo anterior, a comparação e o valor. */
export function VisibilityRuleControls({
  fields,
  previous,
  name,
  expression,
  state,
  onRuleChange,
  row,
}: Readonly<VisibilityRuleControlsProps>) {
  const hintId = useId();
  const [pending, setPending] = useState<Draft | null>(null);
  const incomplete = pending?.expression === expression && !pending.complete;
  useFormGuard({ value: incomplete, pristine: false });
  const draft =
    pending?.expression === expression
      ? pending
      : draftOf({ state, expression });
  const cited = previous.find((item) => item.id === draft.citedId);
  const options = (cited?.options ?? [])
    .map((item) => item.trim())
    .filter((item) => item !== '');

  function apply(next: Draft, discrete: boolean) {
    const target = previous.find((item) => item.id === next.citedId);
    const key = (row ? subfieldKeys : fieldKeys)(fields).get(next.citedId);
    if (target === undefined || key === undefined) {
      setPending({ ...next, complete: false });
      return;
    }
    const rule = ruleFor({
      name: key,
      type: target.type,
      comparison: next.comparison,
      text: next.text,
    });
    if (rule === undefined) {
      setPending({ ...next, complete: false });
      return;
    }
    const visibleWhen = writeRootedRule({
      rule,
      root: row ? ROW_ROOT : FORM_ROOT,
    });
    const pinned = target.key?.trim() ? undefined : { fieldId: target.id, key };
    setPending({ ...next, expression: visibleWhen, complete: true });
    onRuleChange({ visibleWhen, pinned, discrete });
  }

  function pickField(citedId: string) {
    const target = previous.find((item) => item.id === citedId);
    const comparison = firstComparison(target);
    apply({ ...draft, expression, citedId, comparison, text: '' }, true);
  }

  if (previous.length === 0) {
    return null;
  }
  const describedBy = draft.complete ? undefined : hintId;
  return (
    <>
      <CFormSelect
        size="sm"
        aria-label={`Campo que decide se ${name} aparece`}
        aria-describedby={describedBy}
        value={draft.citedId}
        onChange={(event) => pickField(event.target.value)}
      >
        <option value="">Escolha um campo anterior</option>
        {previous.map((item, index) => (
          <option key={item.id} value={item.id}>
            {stepFieldName({ field: item, position: index + 1 })}
          </option>
        ))}
      </CFormSelect>
      {cited === undefined ? null : (
        <CFormSelect
          size="sm"
          aria-label={`Comparação da regra do campo ${name}`}
          aria-describedby={describedBy}
          value={draft.comparison}
          onChange={(event) => {
            const comparison = comparisonsFor(cited.type).find(
              (item) => item.value === event.target.value,
            )?.value;
            if (comparison) {
              apply({ ...draft, expression, comparison }, true);
            }
          }}
        >
          {comparisonsFor(cited.type).map((item) => (
            <option key={item.value} value={item.value}>
              {item.label}
            </option>
          ))}
        </CFormSelect>
      )}
      {cited !== undefined && needsValue(draft.comparison) ? (
        <ConditionValueControl
          label={`Valor da regra do campo ${name}`}
          describedBy={describedBy}
          type={cited.type}
          options={options}
          text={draft.text}
          onChange={(text) =>
            apply(
              { ...draft, expression, text },
              cited.type === 'choice' && options.length > 0,
            )
          }
        />
      ) : null}
      {draft.complete ? null : (
        <p id={hintId} className="small text-body-secondary mb-0">
          {expression === ''
            ? 'Falta completar a escolha. Até lá, o campo aparece sempre.'
            : 'Falta completar a escolha. Até lá, vale a regra anterior.'}
        </p>
      )}
    </>
  );
}
