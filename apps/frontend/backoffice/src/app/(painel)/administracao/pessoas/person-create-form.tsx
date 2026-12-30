import { CButton, CFormInput, CFormLabel, CSpinner } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import {
  ACCESS_EMAIL_MAX_LENGTH,
  ACCESS_NAME_MAX_LENGTH,
  type Person,
} from '@/shared/api/access-contract';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { useToast } from '@/shared/ui/toast';

export interface PersonCreateFormProps {
  readonly api: AccessApi;
  readonly onCreated: (person: Person) => void;
}

/** O formulário de criar pessoa: o provedor de identidade manda o convite para o e-mail e o `access` a registra. */
export function PersonCreateForm({
  api,
  onCreated,
}: Readonly<PersonCreateFormProps>) {
  const emailId = useId();
  const nameId = useId();
  const toast = useToast();
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  useFormGuard({ value: [email, name] });
  const creation = { email: email.trim(), name: name.trim() };
  const intent = useIntentKey(creation);
  const complete = email.trim() !== '' && name.trim() !== '';

  const submit = async (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!complete || saving) {
      return;
    }
    setSaving(true);
    setFailure(null);
    const result = await api.createPerson({
      ...creation,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    intent.renew();
    setEmail('');
    setName('');
    toast.success(
      `Pessoa "${result.value.name}" criada. O convite foi enviado para ${result.value.email}.`,
    );
    onCreated(result.value);
  };

  return (
    <form className="mb-4" onSubmit={submit}>
      <h2 className="h5">Criar pessoa</h2>
      <div className="row g-2 align-items-end">
        <div className="col-md-5">
          <CFormLabel htmlFor={emailId}>E-mail</CFormLabel>
          <CFormInput
            autoComplete="off"
            id={emailId}
            maxLength={ACCESS_EMAIL_MAX_LENGTH}
            onChange={(event) => setEmail(event.target.value)}
            type="email"
            value={email}
          />
        </div>
        <div className="col-md-5">
          <CFormLabel htmlFor={nameId}>Nome</CFormLabel>
          <CFormInput
            autoComplete="off"
            id={nameId}
            maxLength={ACCESS_NAME_MAX_LENGTH}
            onChange={(event) => setName(event.target.value)}
            value={name}
          />
        </div>
        <div className="col-md-2">
          <CButton
            className="w-100"
            color="primary"
            disabled={saving || !complete}
            type="submit"
          >
            {saving && (
              <CSpinner aria-hidden="true" className="me-2" size="sm" />
            )}
            Criar pessoa
          </CButton>
        </div>
      </div>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </form>
  );
}
