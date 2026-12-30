import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';

import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import { displayNameOf, type Person } from '@/shared/api/access-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { useToast } from '@/shared/ui/toast';

export interface PersonActivationProps {
  readonly api: AccessApi;
  readonly person: Person;
  /** Chamada depois de uma gravação que mudou a situação da pessoa, com a pessoa já no estado novo. */
  readonly onChanged: (person: Person) => void;
}

/** Desativar a pessoa que está ativa, reativar a que está inativa. */
export function PersonActivation({
  api,
  person,
  onChanged,
}: Readonly<PersonActivationProps>) {
  if (person.active) {
    return (
      <PersonDeactivation api={api} onChanged={onChanged} person={person} />
    );
  }
  return <PersonReactivation api={api} onChanged={onChanged} person={person} />;
}

const ALREADY_INACTIVE = 'already_inactive';
const ALREADY_ACTIVE = 'already_active';

/**
 * WHY: repetir o pedido depois de uma falha do provedor de identidade responde que a pessoa já estava no estado
 * pedido, depois de o provedor confirmar; para a tela, isso é o pedido cumprido.
 */
function alreadyThere(error: ApiError, code: string): boolean {
  return error.problem?.type === code;
}

function PersonDeactivation({
  api,
  person,
  onChanged,
}: Readonly<PersonActivationProps>) {
  const [open, setOpen] = useState(false);
  const name = displayNameOf(person);

  return (
    <>
      <CButton
        aria-label={`Desativar ${name}`}
        color="danger"
        onClick={() => setOpen(true)}
        size="sm"
        type="button"
        variant="outline"
      >
        Desativar
      </CButton>
      {open && (
        <PersonDeactivationDialog
          api={api}
          onChanged={onChanged}
          onClose={() => setOpen(false)}
          person={person}
        />
      )}
    </>
  );
}

interface PersonDeactivationDialogProps extends PersonActivationProps {
  readonly onClose: () => void;
}

function PersonDeactivationDialog({
  api,
  person,
  onChanged,
  onClose,
}: Readonly<PersonDeactivationDialogProps>) {
  const toast = useToast();
  const [deactivating, setDeactivating] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const target = { personId: person.id };
  const intent = useIntentKey(target);
  const name = displayNameOf(person);

  const confirm = async () => {
    setDeactivating(true);
    setFailure(null);
    const result = await api.deactivatePerson({
      ...target,
      idempotencyKey: intent.current(),
    });
    setDeactivating(false);
    if (!result.ok && !alreadyThere(result.error, ALREADY_INACTIVE)) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    intent.renew();
    toast.success(`${name} foi desativada.`);
    onClose();
    onChanged({ ...person, active: false });
  };

  return (
    <ConfirmModal
      busy={deactivating}
      confirmColor="danger"
      confirmLabel={deactivating ? 'Desativando…' : 'Desativar'}
      onCancel={onClose}
      onConfirm={confirm}
      title="Desativar pessoa"
      visible
    >
      <p>
        Você vai desativar <strong>{name}</strong>. As sessões abertas dela são
        encerradas agora, e ela não entra nem age na plataforma até ser
        reativada.
      </p>
      <p className="mb-0">
        A pessoa continua na lista, e os espaços de que participa não mudam.
      </p>
      {failure && (
        <div className="alert alert-danger mt-3 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}

function PersonReactivation({
  api,
  person,
  onChanged,
}: Readonly<PersonActivationProps>) {
  const toast = useToast();
  const [saving, setSaving] = useState(false);
  const target = { personId: person.id };
  const intent = useIntentKey(target);
  const name = displayNameOf(person);

  const reactivate = async () => {
    setSaving(true);
    const result = await api.reactivatePerson({
      ...target,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok && !alreadyThere(result.error, ALREADY_ACTIVE)) {
      toast.danger(accessErrorMessage(result.error));
      return;
    }
    intent.renew();
    toast.success(`${name} foi reativada e pode entrar de novo.`);
    onChanged({ ...person, active: true });
  };

  return (
    <CButton
      aria-label={`Reativar ${name}`}
      color="primary"
      disabled={saving}
      onClick={reactivate}
      size="sm"
      type="button"
      variant="outline"
    >
      {saving && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
      Reativar
    </CButton>
  );
}
