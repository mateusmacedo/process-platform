import { CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import type { FieldType } from '@/shared/process/fields';

import type { Option } from '../model/fields';
import { problemProps } from '../properties/problem-props';
import type { SettingProps } from './field-identity-settings';

/** Cada linha do texto é uma opção; as linhas em branco ficam enquanto se digita e saem quando o roteiro é montado. */
const OPTION_SEPARATOR = '\n';

interface TypeSettingProps
  extends Pick<SettingProps, 'field' | 'name' | 'subject' | 'onChange'> {
  readonly options: readonly Option<FieldType>[];
  /** O que há de errado com o tipo escolhido. */
  readonly message?: string;
}

export function TypeSetting({
  field,
  name,
  subject = 'campo',
  options,
  message,
  onChange,
}: Readonly<TypeSettingProps>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      label="Tipo"
      size="sm"
      aria-label={`Tipo do ${subject} ${name}`}
      {...problemProps({ controlId: id, message })}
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
  extends Pick<SettingProps, 'field' | 'name' | 'subject' | 'onChange'> {
  readonly lacksOptions: boolean;
}

export function OptionsSetting({
  field,
  name,
  subject = 'campo',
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
      aria-label={`Opções do ${subject} ${name}`}
      placeholder="Uma opção por linha"
      {...problemProps({ controlId: id, message })}
      value={(field.options ?? []).join(OPTION_SEPARATOR)}
      onChange={(event) =>
        onChange({ options: event.target.value.split(OPTION_SEPARATOR) })
      }
    />
  );
}
