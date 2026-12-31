import { useId, useState } from 'react';

import type { StepField } from '@/shared/process/fields';

import { AssistedRule } from '../assisted-rule/assisted-rule';
import { ruleState } from '../model/field-visibility';
import type { ProcessIssue } from '../model/issues';
import type { PinnedKey } from '../model/step-fields';
import { ExpressionInput, itemIssue } from '../properties/expression-input';
import { FieldRuleNote } from '../properties/field-rule-note';
import { VisibilityRuleControls } from './visibility-rule-controls';

export interface FieldRuleChange {
  readonly visibleWhen: string;
  readonly pinned?: PinnedKey;
  /** Escolha num menu, e não digitação. */
  readonly discrete: boolean;
}

export interface VisibilitySettingsProps {
  readonly nodeId: string;
  readonly fields: readonly StepField[];
  readonly field: StepField;
  /** Nome do campo, para o leitor de tela. */
  readonly name: string;
  readonly issues: readonly ProcessIssue[];
  readonly onRuleChange: (change: FieldRuleChange) => void;
  /** Os campos são os subcampos de um grupo, e a regra vale em cada linha. */
  readonly row?: boolean;
}

interface ModeOptionProps {
  /** Nome do grupo de opções. */
  readonly group: string;
  readonly label: string;
  readonly checked: boolean;
  readonly onChoose: () => void;
}

/**
 * Uma opção de "Quando mostrar".
 *
 * WHY: o `CFormCheck` do CoreUI recria o `<input>` a cada renderização, e quem troca de opção pelas setas perde o
 * foco.
 */
function ModeOption({
  group,
  label,
  checked,
  onChoose,
}: Readonly<ModeOptionProps>) {
  const id = useId();
  return (
    <div className="form-check form-check-inline">
      <input
        id={id}
        type="radio"
        className="form-check-input"
        name={group}
        checked={checked}
        onChange={onChoose}
      />
      <label htmlFor={id} className="form-check-label">
        {label}
      </label>
    </div>
  );
}

/** Quando o campo aparece: sempre, ou só quando a resposta de um campo anterior atende à regra. */
export function VisibilitySettings({
  nodeId,
  fields,
  field,
  name,
  issues,
  onRuleChange,
  row,
}: Readonly<VisibilitySettingsProps>) {
  const groupName = useId();
  const expression = field.visibleWhen ?? '';
  const state = ruleState({ fields, fieldId: field.id, row });
  const [open, setOpen] = useState(false);
  const [startedWithRule] = useState(expression !== '');
  const [advanced, setAdvanced] = useState(state.kind === 'custom');
  const previous = fields.slice(
    0,
    fields.findIndex((item) => item.id === field.id),
  );
  const conditional = open || expression !== '';
  const issue = itemIssue({
    issues,
    codes: ['field-visibility', 'choice-option'],
    nodeId,
    itemId: field.id,
  });

  if (previous.length === 0 && !conditional && !startedWithRule) {
    return (
      <div>
        <p className="form-label mb-1">Quando mostrar</p>
        <p className="small text-body-secondary mb-0">
          Sempre. É o primeiro campo, e não há resposta anterior para decidir.
        </p>
      </div>
    );
  }

  function showAlways() {
    setOpen(false);
    setAdvanced(false);
    if (expression !== '') {
      onRuleChange({ visibleWhen: '', discrete: true });
    }
  }

  function write(visibleWhen: string) {
    setOpen(true);
    setAdvanced(true);
    onRuleChange({ visibleWhen, discrete: false });
  }

  return (
    <fieldset>
      <legend className="form-label fs-6 mb-1">Quando mostrar</legend>
      <ModeOption
        group={groupName}
        label="Sempre"
        checked={!conditional}
        onChoose={showAlways}
      />
      <ModeOption
        group={groupName}
        label="Só quando..."
        checked={conditional}
        onChoose={() => setOpen(true)}
      />
      {conditional ? (
        <div className="d-grid gap-2 mt-2">
          <VisibilityRuleControls
            fields={fields}
            previous={previous}
            name={name}
            expression={expression}
            state={state}
            onRuleChange={onRuleChange}
            row={row}
          />
          <details
            open={advanced || issue !== undefined}
            onToggle={(event) => setAdvanced(event.currentTarget.open)}
          >
            <summary className="small">Escrever a expressão</summary>
            <ExpressionInput
              name={`Expressão que mostra o campo ${name}`}
              placeholder={`Por exemplo: ${row ? 'linha' : 'formulario'}.tipo == "PJ"`}
              value={expression}
              issue={issue}
              onChange={write}
            />
          </details>
          <div className="small text-body-secondary">
            <FieldRuleNote state={state} />
            {field.required && state.kind !== 'always' ? (
              <span className="d-block">
                Por ser obrigatório, ele só é cobrado quando aparece.
              </span>
            ) : null}
          </div>
        </div>
      ) : null}
      {row ? null : (
        <AssistedRule target={{ kind: 'field', nodeId, fieldId: field.id }} />
      )}
    </fieldset>
  );
}
