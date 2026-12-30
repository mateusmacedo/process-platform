import { CFormInput, CFormTextarea } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import {
  MAX_TASK_CANDIDATES,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';
import { CandidateChoices } from '@/shared/process/task-candidates-fields';
import type { Registration } from '@/shared/process/use-registration';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import type { AdHocDraft } from './use-ad-hoc-activities';

const NAME_MAX_LENGTH = 200;
const INSTRUCTIONS_MAX_LENGTH = 5000;
const NO_CANDIDATES: readonly TaskCandidate[] = [];

/** O instante do horário local que a pessoa escolheu; `undefined` sem prazo ou com um horário que não existe. */
function instantOf(local: string): string | undefined {
  const date = new Date(local);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

export interface AdHocDialogProps {
  readonly adding: Registration<true, AdHocDraft>;
}

function AdHocForm({ adding }: Readonly<AdHocDialogProps>) {
  const nameId = useId();
  const instructionsId = useId();
  const dueId = useId();
  const [name, setName] = useState('');
  const [instructions, setInstructions] = useState('');
  const [due, setDue] = useState('');
  const [chosen, setChosen] = useState(NO_CANDIDATES);
  useFormGuard({ value: [name, instructions, due, chosen] });

  const draft: AdHocDraft = {
    name: name.trim(),
    instructions: instructions.trim() || undefined,
    dueAt: instantOf(due),
    candidates: chosen,
  };
  return (
    <ConfirmModal
      visible
      title="Adicionar atividade avulsa"
      confirmLabel="Adicionar"
      busy={adding.busy}
      confirmDisabled={draft.name === '' || chosen.length > MAX_TASK_CANDIDATES}
      onConfirm={() => adding.confirm(draft)}
      onCancel={adding.close}
    >
      <p className="small text-body-secondary">
        A atividade não está no desenho e não muda o caminho do processo. Ele só
        termina depois que ela for concluída ou cancelada.
      </p>
      <CFormInput
        id={nameId}
        label="O que fazer"
        className="mb-3"
        maxLength={NAME_MAX_LENGTH}
        required
        value={name}
        onChange={(event) => setName(event.target.value)}
      />
      <CFormTextarea
        id={instructionsId}
        label="Instruções (opcional)"
        className="mb-3"
        rows={3}
        maxLength={INSTRUCTIONS_MAX_LENGTH}
        value={instructions}
        onChange={(event) => setInstructions(event.target.value)}
      />
      <CFormInput
        id={dueId}
        type="datetime-local"
        label="Prazo (opcional)"
        text="O prazo só informa: depois dele, a atividade continua aberta."
        className="mb-3"
        value={due}
        onChange={(event) => setDue(event.target.value)}
      />
      <CandidateChoices
        chosen={chosen}
        current={NO_CANDIDATES}
        onChange={setChosen}
      />
      {chosen.length === 0 ? (
        <p className="small text-body-secondary mb-0">
          Sem ninguém escolhido, a atividade espera até quem distribui as
          tarefas indicar quem a faz.
        </p>
      ) : null}
      {adding.problem ? (
        <p role="alert" className="small text-danger mb-0">
          {adding.problem}
        </p>
      ) : null}
    </ConfirmModal>
  );
}

/** A janela de adicionar uma atividade avulsa à execução; fechada, não guarda o que foi preenchido. */
export function AdHocDialog({ adding }: Readonly<AdHocDialogProps>) {
  return adding.wait === null ? null : <AdHocForm adding={adding} />;
}
