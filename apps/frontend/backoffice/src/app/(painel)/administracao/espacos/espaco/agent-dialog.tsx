'use client';

import {
  type SubmitEvent,
  useCallback,
  useEffect,
  useRef,
  useState,
} from 'react';

import { useFormGuard } from '@/core/session/use-form-guard';
import {
  type AccessApi,
  AGENT_NAME_TAKEN,
  accessErrorMessage,
} from '@/shared/api/access-api';
import type { WorkspaceDetails } from '@/shared/api/access-contract';
import type { Agent, AgentProfile } from '@/shared/api/agent-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';

import {
  type AgentDraft,
  type DraftProblems,
  draftOf,
  EMPTY_DRAFT,
  missingIn,
  refusedIn,
  registrationOf,
} from './agent-draft';
import { AgentFormFields } from './agent-form-fields';
import { currentAgentText } from './agent-texts';
import { RecordRefusal } from './record-refusal';
import { changedSinceReading, isStaleRevision } from './stale-reading';
import { useKeptLoad } from './use-kept-load';

const INVALID = 400;

export interface AgentDialogProps {
  readonly api: AccessApi;
  readonly workspace: WorkspaceDetails;
  readonly profiles: readonly AgentProfile[];
  readonly onClose: () => void;
  /** Uma gravação deu certo. */
  readonly onSaved: () => void;
  /** O que a tela leu pode ter mudado: membros do espaço e lista de agentes. */
  readonly onStale: () => void;
}

export interface EditAgentDialogProps extends AgentDialogProps {
  readonly agentId: string;
}

/** O que o diálogo sabe do cadastro que altera. */
interface AgentRecord {
  readonly agent: Agent | null;
  readonly failure: string | null;
  readonly reload: () => void;
}

/** Alterar um agente: lê o cadastro completo e o relê quando a gravação é recusada por revisão velha. */
export function EditAgentDialog({
  agentId,
  ...props
}: Readonly<EditAgentDialogProps>) {
  const { api, workspace } = props;
  const workspaceId = workspace.id;
  const load = useCallback(
    () => api.agent({ workspaceId, agentId }),
    [api, workspaceId, agentId],
  );
  const { value, failure, reload } = useKeptLoad(load);

  return (
    <AgentFormDialog {...props} record={{ agent: value, failure, reload }} />
  );
}

/** Cadastrar um agente. */
export function NewAgentDialog(props: Readonly<AgentDialogProps>) {
  return <AgentFormDialog {...props} record={null} />;
}

interface AgentFormDialogProps extends AgentDialogProps {
  readonly record: AgentRecord | null;
}

function problemsOfRefusal(error: ApiError): DraftProblems {
  if (error.problem?.type === AGENT_NAME_TAKEN) {
    return { name: accessErrorMessage(error) };
  }
  return error.status === INVALID ? refusedIn(error.problem?.fields ?? []) : {};
}

interface Edit {
  readonly problems: DraftProblems;
  readonly before: AgentDraft;
  readonly after: AgentDraft;
}

/** O aviso de um campo sai quando a pessoa mexe nele; os dos outros ficam. */
function stillWrong({ problems, before, after }: Edit): DraftProblems {
  const kept = Object.entries(problems).filter(([field]) => {
    const key = field as keyof AgentDraft;
    return before[key] === after[key];
  });
  return Object.fromEntries(kept);
}

/**
 * O formulário do agente. O digitado fica aqui, fora do cadastro lido: reler o registro, recusar ou falhar não o apaga.
 */
function AgentFormDialog({
  api,
  workspace,
  profiles,
  record,
  onClose,
  onSaved,
  onStale,
}: Readonly<AgentFormDialogProps>) {
  const toast = useToast();
  const agent = record?.agent ?? null;
  const saved = agent === null ? EMPTY_DRAFT : draftOf(agent);
  const [typed, setTyped] = useState<AgentDraft | null>(null);
  const draft = typed ?? saved;
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const [problems, setProblems] = useState<DraftProblems>({});
  const [refusals, setRefusals] = useState(0);
  const form = useRef<HTMLFormElement>(null);
  useFormGuard({ value: draft, pristine: saved });
  const intent = useIntentKey({
    workspaceId: workspace.id,
    agentId: agent?.id,
    revision: agent?.revision,
    draft,
  });
  const loading = record !== null && agent === null;

  useEffect(() => {
    if (refusals > 0) {
      form.current
        ?.querySelector<HTMLElement>('[aria-invalid="true"]')
        ?.focus();
    }
  }, [refusals]);

  const show = (next: DraftProblems) => {
    setProblems(next);
    setRefusals((count) => count + 1);
  };

  const change = (next: AgentDraft) => {
    setTyped(next);
    setRefusal(null);
    setProblems(stillWrong({ problems, before: draft, after: next }));
  };

  const refused = (error: ApiError) => {
    setRefusal(error);
    show(problemsOfRefusal(error));
    if (isStaleRevision(error)) {
      record?.reload();
    }
    if (changedSinceReading(error) || error.status === INVALID) {
      onStale();
    }
  };

  const save = async () => {
    if (saving || loading) {
      return;
    }
    setTyped(draft);
    setRefusal(null);
    const registration = registrationOf(draft);
    if (registration === null) {
      show(missingIn(draft));
      return;
    }
    setProblems({});
    setSaving(true);
    const keyed = {
      workspaceId: workspace.id,
      registration,
      idempotencyKey: intent.current(),
    };
    const result =
      agent === null
        ? await api.createAgent(keyed)
        : await api.updateAgent({
            ...keyed,
            agentId: agent.id,
            revision: agent.revision,
          });
    setSaving(false);
    if (!result.ok) {
      refused(result.error);
      return;
    }
    intent.renew();
    toast.success(
      agent === null
        ? `Agente “${result.value.name}” cadastrado.`
        : `Agente “${result.value.name}” alterado.`,
    );
    onClose();
    onSaved();
  };

  const nameTaken = refusal?.problem?.type === AGENT_NAME_TAKEN;
  const missing = refusal === null && Object.keys(problems).length > 0;

  return (
    <ConfirmModal
      busy={saving}
      confirmDisabled={loading}
      confirmLabel={record === null ? 'Cadastrar' : 'Salvar alterações'}
      onCancel={onClose}
      onConfirm={save}
      title={record === null ? 'Novo agente' : 'Editar agente'}
      visible
    >
      {loading && record.failure === null && (
        <LoadingState label="Carregando o cadastro do agente…" />
      )}
      {record !== null && record.failure !== null && (
        <ErrorState message={record.failure} onRetry={record.reload} />
      )}
      {!loading && (
        <form
          noValidate
          onSubmit={(event: SubmitEvent<HTMLFormElement>) => {
            event.preventDefault();
            void save();
          }}
          ref={form}
        >
          <AgentFormFields
            disabled={saving}
            draft={draft}
            members={workspace.members}
            onChange={change}
            problems={problems}
            profiles={profiles}
          />
          <button aria-hidden="true" hidden tabIndex={-1} type="submit" />
        </form>
      )}
      {missing && (
        <div className="alert alert-danger mb-0" role="alert">
          Confira os campos marcados.
        </div>
      )}
      <RecordRefusal
        current={
          agent === null
            ? ''
            : currentAgentText({
                agent,
                profiles,
                members: workspace.members,
              })
        }
        error={nameTaken ? null : refusal}
      />
    </ConfirmModal>
  );
}
