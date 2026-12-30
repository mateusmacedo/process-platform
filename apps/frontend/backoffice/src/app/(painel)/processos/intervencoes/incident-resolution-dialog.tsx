'use client';

import { CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import {
  type IncidentData,
  type IncidentResolutionKind,
  incidentKeyOf,
  type ResolutionReceipt,
} from '@/shared/api/run-incident-contract';
import type { TaskField } from '@/shared/api/task-contract';
import { AssigneeFields } from '@/shared/process/assignee-fields';
import {
  clockResolutionText,
  isBoundaryClockCause,
} from '@/shared/process/boundary-incident-text';
import { FormRuleStatus } from '@/shared/process/form-rule-status';
import {
  incidentCauseText,
  resolutionLabel,
} from '@/shared/process/incident-text';
import { incidentResolutionHelp } from '@/shared/process/instance-incident-text';
import { StepInstanceLine } from '@/shared/process/step-instance-line';
import { CheckField } from '@/shared/ui/check-field';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import { CheckOverrideChoice, ConfirmField } from './confirm-field';
import { fileFieldsOf } from './incident-fields';
import {
  type IncidentResolutionForm,
  keepsTheNote,
  useIncidentResolution,
} from './use-incident-resolution';

const NONE = '';

const CONFIRM_LABEL: Readonly<Record<IncidentResolutionKind, string>> = {
  retry: 'Repetir etapa',
  skip: 'Pular etapa',
  confirm: 'Confirmar resultado',
  reassign: 'Reatribuir',
  fail: 'Registrar falha',
};

/**
 * O rótulo do botão de confirmar; o erro sem captura e o ciclo parado têm o próprio, e na repetição do evento de borda a
 * etapa não é repetida nem pulada.
 */
function confirmLabelOf({
  kind,
  cause,
  overriding,
}: ConfirmLabelParams): string {
  if (kind === null) {
    return 'Resolver';
  }
  if (kind === 'confirm' && overriding) {
    return 'Concluir mesmo assim';
  }
  if (kind === 'confirm' && cause === 'unhandled-error') {
    return 'Encerrar caminho';
  }
  if (kind === 'retry' && cause === 'cycle-limit') {
    return 'Continuar ciclo';
  }
  return clockResolutionText({ kind, cause })?.label ?? CONFIRM_LABEL[kind];
}

interface ConfirmLabelParams {
  readonly kind: IncidentResolutionKind | null;
  readonly cause: IncidentData['cause'];
  /** A exceção à conferência está confirmada. */
  readonly overriding: boolean;
}

interface ResolutionFormProps {
  readonly form: IncidentResolutionForm;
}

interface ResolutionPartProps extends ResolutionFormProps {
  readonly incident: IncidentData;
}

function KindChoice({ incident, form }: Readonly<ResolutionPartProps>) {
  const id = useId();
  const { kind } = form;
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="O que fazer"
      value={kind ?? NONE}
      text={
        kind === null ? undefined : incidentResolutionHelp({ kind, incident })
      }
      onChange={(event) => {
        const chosen = incident.allowedResolutions.find(
          (option) => option === event.target.value,
        );
        if (chosen !== undefined) {
          form.setKind(chosen);
        }
      }}
    >
      {incident.allowedResolutions.map((option) => (
        <option key={option} value={option}>
          {resolutionLabel({ kind: option, cause: incident.cause })}
        </option>
      ))}
    </CFormSelect>
  );
}

function ExitChoice({ incident, form }: Readonly<ResolutionPartProps>) {
  const id = useId();
  if (incident.choices.length === 0) {
    return null;
  }
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="Caminho"
      value={form.exit}
      onChange={(event) => form.setExit(event.target.value)}
    >
      <option value={NONE}>Selecione</option>
      {incident.choices.map((choice) => (
        <option key={choice.id} value={choice.id}>
          {choice.name}
        </option>
      ))}
    </CFormSelect>
  );
}

interface FileNoticeProps {
  /** Os campos de arquivo que aparecem. */
  readonly fields: readonly TaskField[];
}

// NOTE: a confirmação não recebe arquivo (ADR 0053); com um obrigatório, o caminho é reabrir a tarefa.
function FileNotice({ fields }: Readonly<FileNoticeProps>) {
  if (fields.length === 0) {
    return null;
  }
  const required = fields.filter((field) => field.required);
  if (required.length === 0) {
    const names = fields.map((field) => field.label).join(', ');
    return (
      <p className="small text-body-secondary mb-0">
        O arquivo de {names} não é pedido aqui: a confirmação não recebe
        arquivo.
      </p>
    );
  }
  const names = required.map((field) => field.label).join(', ');
  return (
    <p role="alert" className="small text-danger mb-0">
      O arquivo de {names} é obrigatório, e a confirmação não recebe arquivo.
      Use "Repetir etapa" para reabrir a tarefa e enviar o arquivo nela.
    </p>
  );
}

function ConfirmFields({ incident, form }: Readonly<ResolutionPartProps>) {
  if (incident.cause === 'unhandled-error') {
    return null;
  }
  if (incident.fields.length === 0) {
    return (
      <>
        <p className="small text-body-secondary mb-0">
          A etapa não pede valores: ela conclui sem dados.
        </p>
        <ExitChoice incident={incident} form={form} />
      </>
    );
  }
  return (
    <>
      <FileNotice fields={fileFieldsOf(form.fields)} />
      {form.fields
        .filter((field) => field.type !== 'file')
        .map((field) => (
          <ConfirmField key={field.id} field={field} form={form} />
        ))}
      {form.refused.length > 0 ? <CheckOverrideChoice form={form} /> : null}
      <FormRuleStatus
        status={form.rules.status}
        fields={incident.fields}
        visible={form.fields}
        onRetry={form.rules.retry}
      />
      <ExitChoice incident={incident} form={form} />
    </>
  );
}

function RepeatAcknowledgement({ form }: Readonly<ResolutionFormProps>) {
  const id = useId();
  return (
    <CheckField
      id={id}
      label="Entendo que o efeito pode acontecer duas vezes"
      checked={form.repeatAcknowledged}
      required
      onChange={form.setRepeatAcknowledged}
    />
  );
}

function KindFields({ incident, form }: Readonly<ResolutionPartProps>) {
  if (form.needsRepeatAck) {
    return <RepeatAcknowledgement form={form} />;
  }
  if (form.kind === 'skip') {
    return incident.repetition === undefined ? (
      <ExitChoice incident={incident} form={form} />
    ) : null;
  }
  if (form.kind === 'confirm') {
    return <ConfirmFields incident={incident} form={form} />;
  }
  if (form.kind === 'reassign') {
    return <AssigneeFields draft={form.assignee} onChange={form.setAssignee} />;
  }
  return null;
}

export interface IncidentResolutionDialogProps {
  /** O incidente a resolver; `null` com a janela fechada. */
  readonly incident: IncidentData | null;
  readonly workspaceId: string;
  readonly onClose: () => void;
  /** O serviço aceitou a resolução, e o processo a aplica depois. */
  readonly onResolved: (receipt: ResolutionReceipt) => void;
}

interface ResolutionModalProps
  extends Omit<IncidentResolutionDialogProps, 'incident'> {
  readonly incident: IncidentData;
}

function hasCheck(fields: readonly TaskField[]): boolean {
  return fields.some(
    (field) =>
      field.check !== undefined ||
      (field.fields?.some((sub) => sub.check !== undefined) ?? false),
  );
}

function requiresFile(fields: readonly TaskField[]): boolean {
  return fileFieldsOf(fields).some((field) => field.required);
}

function ResolutionModal({
  incident,
  workspaceId,
  onClose,
  onResolved,
}: Readonly<ResolutionModalProps>) {
  const noteId = useId();
  const form = useIncidentResolution({ incident, workspaceId });

  async function confirm() {
    const receipt = await form.submit();
    if (receipt) {
      onResolved(receipt);
    }
  }

  return (
    <ConfirmModal
      visible
      title={`Resolver: ${incident.stepName}`}
      confirmLabel={
        form.busy && form.kind === 'confirm' && hasCheck(form.fields)
          ? 'Conferindo…'
          : confirmLabelOf({
              kind: form.kind,
              cause: incident.cause,
              overriding: form.override.confirmed,
            })
      }
      busy={form.busy}
      confirmDisabled={
        form.kind === null ||
        (form.needsRepeatAck && !form.repeatAcknowledged) ||
        (form.kind === 'confirm' &&
          (form.rules.status !== 'ready' || requiresFile(form.fields)))
      }
      onConfirm={confirm}
      onCancel={onClose}
    >
      <div className="d-grid gap-2">
        <StepInstanceLine instance={incident.repetition} />
        <p className="small text-body-secondary mb-0">
          {incidentCauseText(incident)}
        </p>
        <KindChoice incident={incident} form={form} />
        <KindFields incident={incident} form={form} />
        {keepsTheNote(form.kind) && !isBoundaryClockCause(incident.cause) ? (
          <CFormTextarea
            id={noteId}
            label="Observação"
            rows={2}
            value={form.note}
            onChange={(event) => form.setNote(event.target.value)}
          />
        ) : null}
        {form.problem ? (
          <p role="alert" className="small text-danger mb-0">
            {form.problem}
          </p>
        ) : null}
      </div>
    </ConfirmModal>
  );
}

/**
 * A janela de resolver um incidente: repetir a etapa, pulá-la (pelo caminho escolhido, quando ela tem escolhas),
 * confirmar o resultado (com os campos da etapa) ou reatribuir a tarefa. Só oferece as resoluções que o serviço
 * permite para o incidente.
 */
export function IncidentResolutionDialog(
  props: Readonly<IncidentResolutionDialogProps>,
) {
  const { incident } = props;
  if (incident === null) {
    return null;
  }
  return (
    <ResolutionModal
      key={incidentKeyOf(incident)}
      {...props}
      incident={incident}
    />
  );
}
