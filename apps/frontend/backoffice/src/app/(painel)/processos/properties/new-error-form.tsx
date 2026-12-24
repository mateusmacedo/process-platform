import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

export interface NewError {
  readonly name: string;
  readonly errorCode: string;
}

export interface NewErrorFormProps {
  /** O Fim só lança o erro que tem código. */
  readonly codeRequired: boolean;
  readonly onCreate: (error: NewError) => void;
  readonly onCancel: () => void;
}

/** O erro novo, criado sem sair das propriedades do evento; a estrutura dele se escolhe em Definições. */
export function NewErrorForm({
  codeRequired,
  onCreate,
  onCancel,
}: Readonly<NewErrorFormProps>) {
  const nameId = useId();
  const codeId = useId();
  const [name, setName] = useState('');
  const [errorCode, setErrorCode] = useState('');
  const complete =
    name.trim() !== '' && (!codeRequired || errorCode.trim() !== '');
  return (
    <fieldset className="border rounded p-2 mt-1">
      <legend className="fs-6 float-none w-auto px-1 mb-0">Erro novo</legend>
      <CFormInput
        id={nameId}
        label="Nome do erro novo"
        size="sm"
        className="mb-2"
        required
        value={name}
        onChange={(event) => setName(event.target.value)}
      />
      <CFormInput
        id={codeId}
        label={codeRequired ? 'Código' : 'Código (opcional)'}
        size="sm"
        className="mb-2 font-monospace"
        required={codeRequired}
        value={errorCode}
        onChange={(event) => setErrorCode(event.target.value)}
      />
      <div className="d-flex gap-2">
        <CButton
          color="primary"
          size="sm"
          disabled={!complete}
          onClick={() => onCreate({ name, errorCode })}
        >
          Criar e usar
        </CButton>
        <CButton color="secondary" variant="ghost" size="sm" onClick={onCancel}>
          Cancelar
        </CButton>
      </div>
    </fieldset>
  );
}
