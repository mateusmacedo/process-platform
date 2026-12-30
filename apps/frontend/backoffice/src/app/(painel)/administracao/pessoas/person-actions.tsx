import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';

import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import { displayNameOf, type Person } from '@/shared/api/access-contract';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

import { PersonActivation } from './person-activation';

export interface PersonActionsProps {
  readonly api: AccessApi;
  readonly person: Person;
  readonly administers: boolean;
  /** Chamada depois de uma gravação, com a pessoa já no estado novo (a situação muda; a administração vem da lista de administradores). */
  readonly onChanged: (person: Person) => void;
}

/** As ações da linha de uma pessoa: a administração da plataforma e a desativação ou reativação. */
export function PersonActions({
  api,
  person,
  administers,
  onChanged,
}: Readonly<PersonActionsProps>) {
  return (
    <div className="d-flex flex-wrap gap-2">
      {administers ? (
        <PlatformAdminRevoke api={api} onChanged={onChanged} person={person} />
      ) : (
        <PlatformAdminGrant api={api} onChanged={onChanged} person={person} />
      )}
      <PersonActivation api={api} onChanged={onChanged} person={person} />
    </div>
  );
}

type PlatformAdminActionProps = Omit<PersonActionsProps, 'administers'>;

function PlatformAdminGrant({
  api,
  person,
  onChanged,
}: Readonly<PlatformAdminActionProps>) {
  const toast = useToast();
  const [saving, setSaving] = useState(false);
  const target = { personId: person.id };
  const intent = useIntentKey(target);
  const name = displayNameOf(person);

  const grant = async () => {
    setSaving(true);
    const result = await api.grantPlatformAdmin({
      ...target,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      toast.danger(accessErrorMessage(result.error));
      return;
    }
    intent.renew();
    toast.success(`${name} agora administra a plataforma.`);
    onChanged(person);
  };

  return (
    <CButton
      aria-label={`Conceder a administração da plataforma a ${name}`}
      color="primary"
      disabled={saving}
      onClick={grant}
      size="sm"
      type="button"
      variant="outline"
    >
      {saving && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
      Conceder administração
    </CButton>
  );
}

function PlatformAdminRevoke({
  api,
  person,
  onChanged,
}: Readonly<PlatformAdminActionProps>) {
  const [open, setOpen] = useState(false);
  const name = displayNameOf(person);

  return (
    <>
      <CButton
        aria-label={`Retirar a administração da plataforma de ${name}`}
        color="danger"
        onClick={() => setOpen(true)}
        size="sm"
        type="button"
        variant="outline"
      >
        Retirar administração
      </CButton>
      {open && (
        <PlatformAdminRevokeDialog
          api={api}
          onChanged={onChanged}
          onClose={() => setOpen(false)}
          person={person}
        />
      )}
    </>
  );
}

interface PlatformAdminRevokeDialogProps extends PlatformAdminActionProps {
  readonly onClose: () => void;
}

function PlatformAdminRevokeDialog({
  api,
  person,
  onChanged,
  onClose,
}: Readonly<PlatformAdminRevokeDialogProps>) {
  const toast = useToast();
  const [revoking, setRevoking] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const target = { personId: person.id };
  const intent = useIntentKey(target);
  const name = displayNameOf(person);

  const confirm = async () => {
    setRevoking(true);
    setFailure(null);
    const result = await api.revokePlatformAdmin({
      ...target,
      idempotencyKey: intent.current(),
    });
    setRevoking(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    intent.renew();
    toast.success(`${name} não administra mais a plataforma.`);
    onClose();
    onChanged(person);
  };

  return (
    <ConfirmModal
      busy={revoking}
      confirmColor="danger"
      confirmLabel={revoking ? 'Retirando…' : 'Retirar administração'}
      onCancel={onClose}
      onConfirm={confirm}
      title="Retirar a administração da plataforma"
      visible
    >
      <p>
        Você vai retirar de <strong>{name}</strong> a administração da
        plataforma. A pessoa deixa de criar espaços e de administrar pessoas; em
        espaços de que participa, vale só o papel que tiver neles.
      </p>
      <p className="mb-0">
        A plataforma precisa de ao menos uma pessoa administradora.
      </p>
      {failure && (
        <div className="alert alert-danger mt-3 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
