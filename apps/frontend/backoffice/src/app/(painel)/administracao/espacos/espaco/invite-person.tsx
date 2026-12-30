'use client';

import {
  CButton,
  CFormInput,
  CFormLabel,
  CFormSelect,
  CSpinner,
} from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import {
  ACCESS_EMAIL_MAX_LENGTH,
  ACCESS_NAME_MAX_LENGTH,
  type WorkspaceDetails,
} from '@/shared/api/access-contract';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { useToast } from '@/shared/ui/toast';

export interface InvitePersonProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly onInvited: () => void;
}

/** Convida uma pessoa por e-mail: o provedor manda a senha temporária e ela fica pendente até o primeiro acesso. */
export function InvitePerson({
  api,
  workspace,
  onInvited,
}: Readonly<InvitePersonProps>) {
  const [open, setOpen] = useState(false);
  if (!open) {
    return (
      <CButton
        className="mb-4"
        color="primary"
        onClick={() => setOpen(true)}
        type="button"
        variant="outline"
      >
        Convidar pessoa
      </CButton>
    );
  }
  return (
    <InvitationForm
      onCancel={() => setOpen(false)}
      onInvited={onInvited}
      api={api}
      workspace={workspace}
    />
  );
}

interface InvitationFormProps extends InvitePersonProps {
  readonly onCancel: () => void;
}

function InvitationForm({
  api,
  workspace,
  onInvited,
  onCancel,
}: Readonly<InvitationFormProps>) {
  const emailId = useId();
  const nameId = useId();
  const roleId = useId();
  const toast = useToast();
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [role, setRole] = useState('');
  const [sending, setSending] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  useFormGuard({ value: [email, name, role] });
  const tracking = useAbandonReport({
    action: 'invite_person',
    value: [email, name, role],
  });
  const invitation = {
    workspaceId: workspace.id,
    email: email.trim(),
    name: name.trim(),
    roleId: role,
  };
  const intent = useIntentKey(invitation);
  const complete = email.trim() !== '' && role !== '';

  const submit = async (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!complete || sending) {
      return;
    }
    setSending(true);
    setFailure(null);
    const result = await api.inviteMember({
      ...invitation,
      idempotencyKey: intent.current(),
    });
    setSending(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      tracking.failed();
      return;
    }
    intent.renew();
    tracking.succeeded();
    toast.success(`Convite enviado a ${result.value.email}.`);
    onInvited();
    onCancel();
  };

  return (
    <form
      aria-label="Convidar pessoa"
      className="border rounded p-3 mb-4"
      onSubmit={submit}
    >
      <h2 className="h6">Convidar pessoa</h2>
      <div className="row g-2 align-items-end">
        <div className="col-md-4">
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
        <div className="col-md-3">
          <CFormLabel htmlFor={nameId}>Nome (opcional)</CFormLabel>
          <CFormInput
            autoComplete="off"
            id={nameId}
            maxLength={ACCESS_NAME_MAX_LENGTH}
            onChange={(event) => setName(event.target.value)}
            value={name}
          />
        </div>
        <div className="col-md-3">
          <CFormLabel htmlFor={roleId}>Papel</CFormLabel>
          <CFormSelect
            id={roleId}
            onChange={(event) => setRole(event.target.value)}
            value={role}
          >
            <option value="">Escolha um papel</option>
            {workspace.roles.map((candidate) => (
              <option key={candidate.id} value={candidate.id}>
                {candidate.name}
              </option>
            ))}
          </CFormSelect>
        </div>
        <div className="col-12 d-flex flex-wrap gap-2">
          <CButton
            color="primary"
            disabled={sending || !complete}
            type="submit"
          >
            {sending && (
              <CSpinner aria-hidden="true" className="me-2" size="sm" />
            )}
            Enviar convite
          </CButton>
          <CButton
            color="secondary"
            disabled={sending}
            onClick={onCancel}
            type="button"
            variant="ghost"
          >
            Cancelar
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
