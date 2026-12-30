import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { type SubmitEvent, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { LabelColor } from '../model/board';
import { LABEL_COLORS } from '../model/labels';

export interface NewLabel {
  name: string;
  color: LabelColor;
}

/** Textos do formulário, que serve à etiqueta e ao tipo de card. */
export interface NewLabelTexts {
  readonly nameLabel: string;
  readonly placeholder: string;
  readonly colorLabel: string;
  readonly emptyName: string;
  readonly takenName: string;
}

const LABEL_TEXTS: NewLabelTexts = {
  nameLabel: 'Nome da nova etiqueta',
  placeholder: 'Nova etiqueta',
  colorLabel: 'Cor da nova etiqueta',
  emptyName: 'Dê um nome à etiqueta.',
  takenName: 'Já existe uma etiqueta com esse nome.',
};

export interface NewLabelFormProps {
  readonly onCreate: (label: NewLabel) => Promise<boolean>;
  /** Sem eles, os textos são os da etiqueta. */
  readonly texts?: NewLabelTexts;
}

/** Nome e cor de uma etiqueta nova; `onCreate` diz se ela foi criada (nome repetido não é). */
export function NewLabelForm({
  onCreate,
  texts = LABEL_TEXTS,
}: Readonly<NewLabelFormProps>) {
  const [name, setName] = useState('');
  const [color, setColor] = useState<LabelColor>('primary');
  const [error, setError] = useState('');
  useFormGuard({ value: name, pristine: '' });

  async function createNamed() {
    const created = await onCreate({ name, color });
    if (created) {
      setName('');
      setError('');
    } else {
      setError(texts.takenName);
    }
  }

  function create(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!name.trim()) {
      setError(texts.emptyName);
      return;
    }
    void createNamed();
  }

  return (
    <form
      className="d-flex flex-wrap gap-2 align-items-start"
      onSubmit={create}
    >
      <CFormInput
        size="sm"
        className="kanban-label-name"
        aria-label={texts.nameLabel}
        placeholder={texts.placeholder}
        value={name}
        invalid={error !== ''}
        feedbackInvalid={error}
        onChange={(event) => {
          setName(event.target.value);
          setError('');
        }}
      />
      <CFormSelect
        size="sm"
        className="w-auto"
        aria-label={texts.colorLabel}
        value={color}
        onChange={(event) => setColor(event.target.value as LabelColor)}
      >
        {LABEL_COLORS.map((option) => (
          <option key={option.color} value={option.color}>
            {option.name}
          </option>
        ))}
      </CFormSelect>
      <CButton type="submit" color="secondary" variant="outline" size="sm">
        Criar
      </CButton>
    </form>
  );
}
