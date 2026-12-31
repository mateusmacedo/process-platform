import { useId } from 'react';
import { stepFieldName } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';
import type { BlockKind } from '../model/blocks';
import { addSubfield } from '../model/group-fields';
import type { ProcessIssue } from '../model/issues';
import type { StepRepetition } from '../model/repetition';
import { returnsResults } from '../model/script-blocks';
import type { StepFieldReview } from '../model/step-field-review';
import {
  fieldTypeOptions,
  hasPerson,
  type StepFieldPatch,
} from '../model/step-fields';
import { countChecks } from '../model/validation-step-fields';
import { ExpressionInput, itemIssue } from '../properties/expression-input';
import { fieldRuleIssue, ItemTypeSelect } from '../properties/item-type-select';
import { CheckSettings } from './check-settings';
import { KeySetting, NameSetting } from './field-identity-settings';
import { OptionsSetting, TypeSetting } from './field-type-settings';
import { FileSettings } from './file-settings';
import { type GroupChangeMerge, GroupSettings } from './group-settings';
import { RepetitionData } from './repetition-data';
import {
  type FieldRuleChange,
  VisibilitySettings,
} from './visibility-settings';

/** O que a validação do `process` aponta no tipo do campo. */
const TYPE_ISSUES = [
  'for-each-list-field',
  'script-result-type',
  'file-without-person',
  'file-initial',
] as const;

export interface FieldSettingsProps {
  readonly nodeId: string;
  readonly kind: BlockKind;
  /** Como a etapa de pessoa se repete; sem ela, a etapa abre uma tarefa só. */
  readonly repetition?: StepRepetition;
  readonly review: StepFieldReview;
  /** Chave pela qual as expressões leem o campo: a escrita ou a sugerida pelo nome. */
  readonly currentKey: string;
  /** Problemas do bloco; os do campo aparecem junto do controle. */
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onChange: (patch: StepFieldPatch, merge?: GroupChangeMerge) => void;
  /** Id novo para um subcampo do grupo. */
  readonly createId: () => string;
  /** Todos os campos do formulário, de onde a regra de exibição escolhe um anterior. */
  readonly fields: readonly StepField[];
  readonly onRuleChange: (change: FieldRuleChange) => void;
}

interface RequiredSettingProps {
  readonly name: string;
  readonly isGroup: boolean;
  readonly checked: boolean;
  readonly onChange: (required: boolean) => void;
}

function RequiredSetting({
  name,
  isGroup,
  checked,
  onChange,
}: Readonly<RequiredSettingProps>) {
  const id = useId();
  return (
    <CheckField
      id={id}
      label={isGroup ? 'Pelo menos uma linha' : 'Obrigatório'}
      accessibleName={
        isGroup
          ? `Pelo menos uma linha no campo ${name}`
          : `Campo ${name} obrigatório`
      }
      checked={checked}
      onChange={onChange}
    />
  );
}

/**
 * Propriedades de um campo: nome, tipo, o que só o tipo tem (opções, tipo dos itens ou subcampos), obrigatoriedade,
 * quando mostrar, a chave pela qual as expressões leem o valor e, fora do grupo, a expressão do valor inicial.
 */
export function FieldSettings({
  nodeId,
  kind,
  repetition,
  review,
  currentKey,
  issues,
  readOnly,
  onChange,
  fields,
  onRuleChange,
  createId,
}: Readonly<FieldSettingsProps>) {
  const { field, position, lacksOptions } = review;
  const name = stepFieldName({ field, position });
  const setting = { nodeId, field, name, issues, onChange };
  const isGroup = field.type === 'group';
  const typeIssue = TYPE_ISSUES.map((code) =>
    fieldRuleIssue({ issues, code, nodeId, fieldId: field.id }),
  ).find((issue) => issue !== undefined);

  function changeType(patch: StepFieldPatch) {
    onChange(
      patch.type === 'group'
        ? { ...patch, fields: addSubfield({ fields: [], id: createId() }) }
        : patch,
    );
  }
  return (
    <fieldset className="d-grid gap-3" disabled={readOnly}>
      <div>
        <NameSetting review={review} onChange={onChange} />
      </div>
      <div>
        <TypeSetting
          {...setting}
          onChange={changeType}
          options={fieldTypeOptions({
            kind,
            repeated: repetition !== undefined,
            current: field.type,
          })}
          message={typeIssue?.message}
        />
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
      {field.type === 'file' ? (
        <FileSettings
          {...setting}
          lacksTypes={review.lacksFileTypes}
          badSize={review.badFileSize}
        />
      ) : null}
      {review.group === undefined ? null : (
        <GroupSettings
          {...setting}
          problems={review.group}
          checks={countChecks(fields)}
          readOnly={readOnly}
          createId={createId}
        />
      )}
      {field.type === 'text' && (hasPerson(kind) || field.check) ? (
        <CheckSettings
          {...setting}
          problems={review.check}
          others={countChecks(fields) - (field.check ? 1 : 0)}
        />
      ) : null}
      {returnsResults(kind) ? null : (
        <>
          <RequiredSetting
            name={name}
            isGroup={isGroup}
            checked={field.required}
            onChange={(required) => onChange({ required })}
          />
          <VisibilitySettings
            key={field.id}
            {...setting}
            fields={fields}
            onRuleChange={onRuleChange}
          />
        </>
      )}
      <div>
        <KeySetting {...setting} currentKey={currentKey} />
      </div>
      {isGroup || field.type === 'file' || returnsResults(kind) ? null : (
        <ExpressionInput
          name={`Valor inicial do campo ${name}`}
          label="Valor inicial"
          placeholder="Por exemplo: etapas.<bloco>.<dado>"
          value={field.initial ?? ''}
          issue={itemIssue({
            issues,
            codes: field.initial
              ? ['field-initial', 'choice-option']
              : ['field-initial'],
            nodeId,
            itemId: field.id,
          })}
          onChange={(initial) => onChange({ initial })}
        />
      )}
      <RepetitionData kind={kind} repetition={repetition} type={field.type} />
    </fieldset>
  );
}
