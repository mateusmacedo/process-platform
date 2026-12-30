import { CFormInput, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { CheckField } from '@/shared/ui/check-field';
import type {
  CardFieldDefinition,
  CardFieldValue,
} from '../model/card-field-types';

export interface CardFieldInputProps {
  readonly field: CardFieldDefinition;
  /** O valor gravado no card; sem ele, o valor inicial do campo. */
  readonly value: CardFieldValue | undefined;
  /** Por que o serviço recusou o valor; com ele, o campo fica marcado. */
  readonly refusal?: string;
  /** Grava o valor; `null` tira o valor do campo. */
  readonly onSave: (value: CardFieldValue | null) => void;
}

function labelOf(field: CardFieldDefinition): string {
  return field.required ? `${field.title} (obrigatório)` : field.title;
}

function inputTypeOf(field: CardFieldDefinition): string {
  if (field.date) {
    return 'date';
  }
  return field.type === 'number' ? 'number' : 'text';
}

function textOf(value: CardFieldValue | undefined): string {
  return value === undefined ? '' : String(value);
}

interface OptionFieldProps extends CardFieldInputProps {
  readonly options: readonly CardFieldValue[];
}

/** Campo de lista de opções: o valor é uma delas, ou nenhum. */
function OptionField({
  field,
  value,
  refusal,
  options,
  onSave,
}: Readonly<OptionFieldProps>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      label={labelOf(field)}
      value={textOf(value)}
      invalid={refusal !== undefined}
      feedbackInvalid={refusal}
      onChange={(event) => {
        const chosen = options.find(
          (option) => String(option) === event.target.value,
        );
        onSave(chosen ?? null);
      }}
    >
      <option value="">Sem valor</option>
      {options.map((option) => (
        <option key={String(option)} value={String(option)}>
          {String(option)}
        </option>
      ))}
    </CFormSelect>
  );
}

/**
 * Campo de texto, data ou número: grava ao sair do campo, só quando o valor mudou. O campo de número do navegador só
 * entrega número válido ou vazio.
 */
function TypedField({
  field,
  value,
  refusal,
  onSave,
}: Readonly<CardFieldInputProps>) {
  const id = useId();
  const [draft, setDraft] = useState(textOf(value));
  useFormGuard({ value: draft, pristine: textOf(value) });

  function save() {
    const text = draft.trim();
    if (text === textOf(value)) {
      return;
    }
    if (text === '') {
      onSave(null);
      return;
    }
    onSave(field.type === 'number' ? Number(text) : text);
  }

  return (
    <CFormInput
      id={id}
      type={inputTypeOf(field)}
      label={labelOf(field)}
      value={draft}
      invalid={refusal !== undefined}
      feedbackInvalid={refusal}
      onChange={(event) => setDraft(event.target.value)}
      onBlur={save}
    />
  );
}

/** Um campo do tipo do card, na forma do valor: caixa de marcação, lista de opções, data, número ou texto. */
export function CardFieldInput(props: Readonly<CardFieldInputProps>) {
  const id = useId();
  const { field, value, refusal, onSave } = props;
  if (field.type === 'boolean') {
    return (
      <div>
        <CheckField
          id={id}
          label={labelOf(field)}
          checked={value === true}
          onChange={(checked) => onSave(checked)}
        />
        {refusal ? (
          <p className="small text-danger mb-0" role="alert">
            {refusal}
          </p>
        ) : null}
      </div>
    );
  }
  if (field.options !== undefined && field.options.length > 0) {
    return <OptionField {...props} options={field.options} />;
  }
  return <TypedField {...props} />;
}
