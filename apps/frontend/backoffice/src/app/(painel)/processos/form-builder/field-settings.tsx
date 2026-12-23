import { CFormInput, CFormSelect, CFormTextarea } from '@coreui/react';
import { useId, useRef } from 'react';

import { isDataKey } from '@/shared/process/data-keys';
import { stepFieldName } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';

import type { BlockKind } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import type { StepFieldReview } from '../model/step-field-review';
import { fieldTypeOptions, type StepFieldPatch } from '../model/step-fields';
import type { FieldNameProblem } from '../model/validation-step-fields';
import { KEY_FORMAT_HELP } from '../properties/data-fields';
import { ExpressionInput, itemIssue } from '../properties/expression-input';
import { fieldRuleIssue, ItemTypeSelect } from '../properties/item-type-select';
import { problemProps } from '../properties/problem-props';

const NAME_PROBLEM_TEXT: Readonly<Record<FieldNameProblem, string>> = {
  blank: 'Dê um nome ao campo.',
  repeated: 'Já existe um campo com este nome.',
};

/** Cada linha do texto é uma opção; as linhas em branco ficam enquanto se digita e saem quando o roteiro é montado. */
const OPTION_SEPARATOR = '\n';

/** Códigos dos problemas da chave de um campo, na ordem em que a tela os mostra. */
const KEY_ISSUE_CODES: readonly string[] = [
  'field-key-format',
  'field-key-reserved',
  'field-key-repeated',
];

/** O campo de lista no resultado do "para cada", que a validação do `process` recusa. */
const LIST_IN_FOR_EACH = 'for-each-list-field';

interface SettingProps {
  readonly nodeId: string;
  readonly field: StepField;
  /** Nome do campo, para o leitor de tela. */
  readonly name: string;
  readonly issues: readonly ProcessIssue[];
  readonly onChange: (patch: StepFieldPatch) => void;
}

interface NameSettingProps {
  readonly review: StepFieldReview;
  readonly onChange: (patch: StepFieldPatch) => void;
}

/**
 * O nome do campo. Cada mudança leva junto a chave que o campo tinha quando a pessoa entrou aqui.
 *
 * WHY: um nome digitado pela metade pode sugerir a chave de outro campo, e o modelo dá outra a este. Recomeçar da chave
 * original a cada tecla não deixa gravada a chave de um nome que era só passagem ("Valor" a caminho de "Valor total").
 */
function NameSetting({ review, onChange }: Readonly<NameSettingProps>) {
  const id = useId();
  const { field, position } = review;
  const keyOnEntry = useRef(field.key);
  const message =
    review.name === null ? undefined : NAME_PROBLEM_TEXT[review.name];
  return (
    <CFormInput
      id={id}
      label="Nome"
      size="sm"
      aria-label={`Nome do campo ${position}`}
      {...problemProps({ controlId: id, message })}
      value={field.label}
      onFocus={() => {
        keyOnEntry.current = field.key;
      }}
      onChange={(event) =>
        onChange({ label: event.target.value, key: keyOnEntry.current })
      }
    />
  );
}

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

interface KeySettingProps extends SettingProps {
  /** Chave pela qual as expressões leem o campo: a escrita ou a sugerida pelo nome. */
  readonly currentKey: string;
}

function KeySetting({
  nodeId,
  field,
  name,
  issues,
  currentKey,
  onChange,
}: Readonly<KeySettingProps>) {
  const id = useId();
  const written = field.key ?? '';
  const issue = itemIssue({
    issues,
    codes: KEY_ISSUE_CODES,
    nodeId,
    itemId: field.id,
  });
  const badFormat = written.trim() !== '' && !isDataKey(written.trim());
  const explained = badFormat ? KEY_FORMAT_HELP : issue?.message;
  const message = issue === undefined ? undefined : explained;
  return (
    <CFormInput
      id={id}
      label="Chave nas expressões"
      size="sm"
      className="font-monospace"
      aria-label={`Chave nas expressões do campo ${name}`}
      placeholder={currentKey}
      spellCheck={false}
      autoCapitalize="none"
      {...problemProps({ controlId: id, message })}
      value={written}
      onChange={(event) => onChange({ key: event.target.value })}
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
}

/**
 * Propriedades de um campo: nome, tipo, o que só o tipo tem (opções ou tipo dos itens), obrigatoriedade, a chave pela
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
