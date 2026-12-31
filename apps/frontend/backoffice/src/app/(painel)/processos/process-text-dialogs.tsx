import { CButton, CFormInput, CFormTextarea } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import type { ActionRefusal } from './catalog-actions';

const NAME_REQUIRED = 'Informe o nome do processo.';

export interface ProcessNameDialogProps {
  readonly title: string;
  readonly confirmLabel: string;
  readonly initialName: string;
  /** A janela cria um processo, e o abandono dela é contado. */
  readonly creating?: boolean;
  /** Faz a ação com o nome; devolve o motivo da recusa do serviço, que o diálogo mostra, ou `null` quando foi feita. */
  readonly onSave: (name: string) => Promise<ActionRefusal>;
  readonly onCancel: () => void;
  /** Oferece a criação pela descrição no lugar desta. */
  readonly onDescribe?: () => void;
}

/**
 * Nome de um processo novo ou do aberto. O nome vazio é recusado enquanto se digita; o resto (nome repetido, sem
 * diferenciar maiúsculas e contando os arquivados) é do serviço, e a recusa dele aparece sob o campo. NOTE: o botão de
 * envio escondido faz o Enter no campo enviar o formulário.
 */
export function ProcessNameDialog({
  title,
  confirmLabel,
  initialName,
  onSave,
  onCancel,
  creating = false,
  onDescribe,
}: Readonly<ProcessNameDialogProps>) {
  const inputId = useId();
  const feedbackId = useId();
  const [name, setName] = useState(initialName);
  const [touched, setTouched] = useState(false);
  const [saving, setSaving] = useState(false);
  useFormGuard({ value: name, pristine: initialName });
  const tracking = useAbandonReport({
    action: 'create_process',
    value: creating ? name : initialName,
    pristine: initialName,
  });
  const [serviceRefusal, setServiceRefusal] = useState<ActionRefusal>(null);
  const emptyRefusal = name.trim() === '' ? NAME_REQUIRED : null;
  const refusal = emptyRefusal ?? serviceRefusal;
  const showRefusal = refusal !== null && (touched || name !== '');

  async function save(event?: SubmitEvent<HTMLFormElement>) {
    event?.preventDefault();
    if (emptyRefusal !== null) {
      setTouched(true);
      return;
    }
    if (saving) {
      return;
    }
    setSaving(true);
    const refused = await onSave(name.trim());
    if (refused === null) {
      tracking.succeeded();
    } else {
      tracking.failed();
    }
    setServiceRefusal(refused);
    setSaving(false);
  }

  return (
    <ConfirmModal
      visible
      title={title}
      confirmLabel={confirmLabel}
      confirmDisabled={emptyRefusal !== null || saving}
      onConfirm={() => void save()}
      onCancel={onCancel}
    >
      <form onSubmit={(event) => void save(event)}>
        <CFormInput
          id={inputId}
          label="Nome do processo"
          value={name}
          invalid={showRefusal}
          aria-invalid={showRefusal ? true : undefined}
          aria-describedby={showRefusal ? feedbackId : undefined}
          onChange={(event) => {
            setName(event.target.value);
            setServiceRefusal(null);
            setTouched(true);
          }}
        />
        {showRefusal ? (
          <div id={feedbackId} className="invalid-feedback d-block">
            {refusal}
          </div>
        ) : null}
        <button type="submit" hidden aria-hidden="true" tabIndex={-1} />
        {onDescribe ? (
          <CButton
            type="button"
            color="link"
            size="sm"
            className="px-0"
            onClick={onDescribe}
          >
            Descrever processo
          </CButton>
        ) : null}
      </form>
    </ConfirmModal>
  );
}

export interface ProcessDescriptionDialogProps {
  readonly initialDescription: string;
  readonly onSave: (description: string) => void;
  readonly onCancel: () => void;
}

/** Descrição do processo aberto: texto livre e opcional. */
export function ProcessDescriptionDialog({
  initialDescription,
  onSave,
  onCancel,
}: Readonly<ProcessDescriptionDialogProps>) {
  const textareaId = useId();
  const [description, setDescription] = useState(initialDescription);
  useFormGuard({ value: description, pristine: initialDescription });
  return (
    <ConfirmModal
      visible
      title="Editar descrição"
      confirmLabel="Salvar descrição"
      onConfirm={() => onSave(description.trim())}
      onCancel={onCancel}
    >
      <CFormTextarea
        id={textareaId}
        label="Descrição do processo"
        rows={3}
        value={description}
        onChange={(event) => setDescription(event.target.value)}
      />
    </ConfirmModal>
  );
}
