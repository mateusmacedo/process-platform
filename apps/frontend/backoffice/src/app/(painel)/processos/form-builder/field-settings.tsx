import { CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { stepFieldName } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';

import type { BlockKind } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import type { StepFieldReview } from '../model/step-field-review';
import { fieldTypeOptions, type StepFieldPatch } from '../model/step-fields';
import { ExpressionInput, itemIssue } from '../properties/expression-input';
import { fieldRuleIssue, ItemTypeSelect } from '../properties/item-type-select';
import { problemProps } from '../properties/problem-props';
import {
  KeySetting,
  NameSetting,
  type SettingProps,
} from './field-identity-settings';
import {
  type FieldRuleChange,
  VisibilitySettings,
} from './visibility-settings';

/** Cada linha do texto é uma opção; as linhas em branco ficam enquanto se digita e saem quando o roteiro é montado. */
const OPTION_SEPARATOR = '\n';

/** O campo de lista no resultado do "para cada", que a validação do `process` recusa. */
const LIST_IN_FOR_EACH = 'for-each-list-field';

interface TypeSettingProps extends SettingProps {
  readonly kind: BlockKind;
}

function TypeSetting({
  kind,
  nodeId,
  field,
  name,
  issues,
  onChange,
}: Readonly<TypeSettingProps>) {
  const id = useId();
  const options = fieldTypeOptions({ kind, current: field.type });
  const issue = fieldRuleIssue({
    issues,
    code: LIST_IN_FOR_EACH,
    nodeId,
    fieldId: field.id,
  });
  return (
    <CFormSelect
      id={id}
      label="Tipo"
      size="sm"
      aria-label={`Tipo do campo ${name}`}
      {...problemProps({ controlId: id, message: issue?.message })}
      value={field.type}
      onChange={(event) => {
        const chosen = options.find(
          (option) => option.value === event.target.value,
        );
        if (chosen) {
          onChange({ type: chosen.value });
        }
      }}
    >
      {options.map((option) => (
        <option key={option.value} value={option.value}>
          {option.label}
        </option>
      ))}
    </CFormSelect>
  );
}

interface OptionsSettingProps
  extends Pick<SettingProps, 'field' | 'name' | 'onChange'> {
  readonly lacksOptions: boolean;
}

function OptionsSetting({
  field,
  name,
  lacksOptions,
  onChange,
}: Readonly<OptionsSettingProps>) {
  const id = useId();
  const message = lacksOptions ? 'Escreva ao menos uma opção.' : undefined;
  return (
    <CFormTextarea
      id={id}
      label="Opções"
      className="form-control-sm"
      rows={4}
      aria-label={`Opções do campo ${name}`}
      placeholder="Uma opção por linha"
      {...problemProps({ controlId: id, message })}
      value={(field.options ?? []).join(OPTION_SEPARATOR)}
      onChange={(event) =>
        onChange({ options: event.target.value.split(OPTION_SEPARATOR) })
      }
    />
  );
}

export interface FieldSettingsProps {
  readonly nodeId: string;
  readonly kind: BlockKind;
  readonly review: StepFieldReview;
  /** Chave pela qual as expressões leem o campo: a escrita ou a sugerida pelo nome. */
  readonly currentKey: string;
  /** Problemas do bloco; os do campo aparecem junto do controle. */
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onChange: (patch: StepFieldPatch) => void;
  /** Todos os campos do formulário, de onde a regra de exibição escolhe um anterior. */
  readonly fields: readonly StepField[];
  readonly onRuleChange: (change: FieldRuleChange) => void;
}

/**
 * Propriedades de um campo: nome, tipo, o que só o tipo tem (opções ou tipo dos itens), obrigatoriedade, quando mostrar, a chave pela
 * qual as expressões leem o valor e a expressão do valor inicial.
 */
export function FieldSettings({
  nodeId,
  kind,
  review,
  currentKey,
  issues,
  readOnly,
  onChange,
  fields,
  onRuleChange,
}: Readonly<FieldSettingsProps>) {
  const requiredId = useId();
  const { field, position, lacksOptions } = review;
  const name = stepFieldName({ field, position });
  const setting = { nodeId, field, name, issues, onChange };
  return (
    <fieldset className="d-grid gap-3" disabled={readOnly}>
      <div>
        <NameSetting review={review} onChange={onChange} />
      </div>
      <div>
        <TypeSetting {...setting} kind={kind} />
      </div>
      {field.type === 'choice' ? (
        <div>
          <OptionsSetting {...setting} lacksOptions={lacksOptions} />
        </div>
      ) : null}
      {field.type === 'list' ? (
        <div>
          <ItemTypeSelect {...setting} />
        </div>
      ) : null}
      <CheckField
        id={requiredId}
        label="Obrigatório"
        accessibleName={`Campo ${name} obrigatório`}
        checked={field.required}
        onChange={(required) => onChange({ required })}
      />
      <VisibilitySettings
        key={field.id}
        {...setting}
        fields={fields}
        onRuleChange={onRuleChange}
      />
      <div>
        <KeySetting {...setting} currentKey={currentKey} />
      </div>
      <ExpressionInput
        name={`Valor inicial do campo ${name}`}
        label="Valor inicial"
        placeholder="Por exemplo: etapas.<bloco>.<dado>"
        value={field.initial ?? ''}
        issue={itemIssue({
          issues,
          codes: ['field-initial'],
          nodeId,
          itemId: field.id,
        })}
        onChange={(initial) => onChange({ initial })}
      />
    </fieldset>
  );
}
