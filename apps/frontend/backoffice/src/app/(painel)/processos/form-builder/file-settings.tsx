import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import {
  FILE_TYPE_LABELS,
  FILE_TYPES,
  type FileType,
  MAX_FILE_BYTES,
} from '@/shared/process/file-types';
import { CheckField } from '@/shared/ui/check-field';

import { DEFAULT_FILE_RULES, type StepFieldPatch } from '../model/step-fields';
import { fieldRuleIssue } from '../properties/item-type-select';
import { problemProps } from '../properties/problem-props';
import type { SettingProps } from './field-identity-settings';
import type { GroupChangeMerge } from './group-settings';

const BYTES_PER_KB = 1024;
const MAX_KB = MAX_FILE_BYTES / BYTES_PER_KB;

const OWN_STEP: GroupChangeMerge = { discrete: true };
// WHY: só dígitos entram, para o número não mudar sob quem digita com um arredondamento dos bytes.
const WHOLE_NUMBER = /^\d*$/;

export interface FileSettingsProps extends Omit<SettingProps, 'onChange'> {
  readonly onChange: (patch: StepFieldPatch, merge: GroupChangeMerge) => void;
  readonly lacksTypes: boolean;
  readonly badSize: boolean;
}

/** O que o campo de arquivo aceita: os tipos, ao menos um, e o tamanho máximo, até 500 KB. */
export function FileSettings({
  nodeId,
  field,
  name,
  issues,
  lacksTypes,
  badSize,
  onChange,
}: Readonly<FileSettingsProps>) {
  const id = useId();
  const rules = field.file ?? DEFAULT_FILE_RULES;
  const about = { issues, nodeId, fieldId: field.id };
  const typesMessage = lacksTypes
    ? `O campo de arquivo "${name}" precisa de ao menos um tipo de arquivo da lista.`
    : fieldRuleIssue({ ...about, code: 'invalid-file-types' })?.message;
  const sizeMessage = badSize
    ? `O campo de arquivo "${name}" aceita no máximo 500 KB por arquivo.`
    : fieldRuleIssue({ ...about, code: 'invalid-file-size' })?.message;

  function choose(type: FileType, chosen: boolean) {
    const types = FILE_TYPES.filter((candidate) =>
      candidate === type ? chosen : rules.types.includes(candidate),
    );
    onChange({ file: { ...rules, types } }, OWN_STEP);
  }

  function resize(typed: string) {
    if (WHOLE_NUMBER.test(typed)) {
      const maxBytes = Number(typed) * BYTES_PER_KB;
      const mergeKey = `${field.id}:file-size`;
      onChange({ file: { ...rules, maxBytes } }, { mergeKey });
    }
  }

  return (
    <div className="d-grid gap-3">
      <fieldset aria-describedby={typesMessage ? `${id}-types` : undefined}>
        <legend className="fs-6">Tipos de arquivo aceitos</legend>
        {FILE_TYPES.map((type) => (
          <CheckField
            key={type}
            id={`${id}-${type}`}
            label={FILE_TYPE_LABELS[type]}
            checked={rules.types.includes(type)}
            invalid={typesMessage === undefined ? undefined : true}
            onChange={(chosen) => choose(type, chosen)}
          />
        ))}
        {typesMessage === undefined ? null : (
          <div id={`${id}-types`} className="invalid-feedback d-block">
            {typesMessage}
          </div>
        )}
      </fieldset>
      <CFormInput
        id={`${id}-size`}
        type="text"
        inputMode="numeric"
        size="sm"
        label="Tamanho máximo (KB)"
        aria-label={`Tamanho máximo em KB do campo ${name}`}
        text={
          sizeMessage === undefined
            ? `Até ${MAX_KB} KB por arquivo.`
            : undefined
        }
        {...problemProps({ controlId: `${id}-size`, message: sizeMessage })}
        value={
          rules.maxBytes === 0 ? '' : Math.ceil(rules.maxBytes / BYTES_PER_KB)
        }
        onChange={(event) => resize(event.target.value)}
      />
    </div>
  );
}
