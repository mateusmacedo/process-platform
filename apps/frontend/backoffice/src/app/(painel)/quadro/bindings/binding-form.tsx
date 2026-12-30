import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { BindingData } from '@/shared/api/binding-contract';
import type { OnBoard } from '@/shared/api/board-routes';
import type { ProcessStart } from '@/shared/process/process-starts';
import {
  BindingCapacityFields,
  BindingProcessFields,
  BindingTriggerFields,
} from './binding-choice-fields';
import {
  type BindingDraft,
  bindingKeyFor,
  withGuard,
  withMilestone,
  withProcess,
} from './binding-draft';
import { BindingGuardFields } from './binding-guard-fields';
import { BindingMilestoneFields } from './binding-milestone-fields';
import type { BindingRefusals } from './binding-refusals';
import { BindingStartFields } from './binding-start-fields';
import type { BoardNames } from './binding-text';
import { isTriggerReady, triggerOf } from './binding-trigger-choice';
import type { PublishedProcess } from './published-processes';
import {
  type BindingActivationState,
  useBindingActivation,
} from './use-binding-activation';
import {
  useVersionMilestones,
  type VersionMilestonesState,
} from './use-version-milestones';

export interface BindingFormProps {
  readonly on: OnBoard;
  readonly initial: BindingDraft;
  readonly names: BoardNames;
  /** Colunas que podem iniciar o processo: todas, menos a de conclusão. */
  readonly startLaneIds: readonly string[];
  readonly processes: readonly PublishedProcess[];
  /** As chaves dos vínculos que o quadro já tem, para a chave de um vínculo novo não repetir. */
  readonly takenKeys: readonly string[];
  readonly onActivated: (binding: BindingData) => void;
  readonly onCancel: () => void;
  /** O vínculo mudou em outro lugar (`412`) depois que a tela o leu. */
  readonly onStale: () => void;
}

interface FailureProps {
  readonly message?: string;
  readonly refusals: BindingRefusals;
}

function ActivationFailure({ message, refusals }: Readonly<FailureProps>) {
  if (message === undefined) {
    return null;
  }
  return (
    <div role="alert" className="small text-danger">
      <p className="mb-0">{message}</p>
      {refusals.other.map((reason) => (
        <p key={reason} className="mb-0">
          {reason}
        </p>
      ))}
    </div>
  );
}

const NO_STARTS: readonly ProcessStart[] = [];

type FormLogicParams = Pick<
  BindingFormProps,
  'on' | 'initial' | 'processes' | 'takenKeys' | 'onActivated' | 'onStale'
>;

interface BindingFormLogic {
  readonly draft: BindingDraft;
  readonly activation: BindingActivationState;
  readonly milestones: VersionMilestonesState;
  /** Os Inícios da versão escolhida; vazio até a leitura chegar. */
  readonly starts: readonly ProcessStart[];
  /** O rascunho tem coluna de início, versão, os marcos dela lidos e um gatilho que ela aceita. */
  readonly ready: boolean;
  readonly change: (next: BindingDraft) => void;
  readonly chooseProcess: (processId: string) => void;
  readonly activate: () => Promise<void>;
}

/** O rascunho, a leitura dos marcos da versão e a ativação, com as mudanças que a tela faz no rascunho. */
function useBindingForm(params: FormLogicParams): BindingFormLogic {
  const { on, initial, processes, takenKeys, onActivated, onStale } = params;
  const [draft, setDraft] = useState(initial);
  useFormGuard({ value: draft });
  const activation = useBindingActivation({ on, onStale });
  const milestones = useVersionMilestones({
    workspaceId: on.workspaceId,
    processId: draft.processId,
    version: draft.processVersion,
  });
  const { reading } = milestones;
  const starts = reading.kind === 'ready' ? reading.starts : NO_STARTS;
  const ready =
    reading.kind === 'ready' &&
    isTriggerReady({ draft, starts }) &&
    draft.processVersion > 0 &&
    draft.triggerColumnId !== '';

  function change(next: BindingDraft) {
    setDraft(next);
    activation.changed();
  }

  function chooseProcess(processId: string) {
    const chosen = processes.find((item) => item.id === processId);
    if (chosen) {
      change(withProcess({ draft, process: chosen }));
    }
  }

  async function activate() {
    if (reading.kind !== 'ready') {
      return;
    }
    const process = processes.find((item) => item.id === draft.processId);
    const bindingKey =
      draft.bindingKey ??
      bindingKeyFor({ name: process?.name ?? '', taken: takenKeys });
    const saved = await activation.activate({
      draft,
      bindingKey,
      milestones: reading.milestones,
      starts,
    });
    if (saved) {
      onActivated(saved);
    }
  }

  return {
    draft,
    activation,
    milestones,
    starts,
    ready,
    change,
    chooseProcess,
    activate,
  };
}

/**
 * O vínculo que a pessoa escolhe e ativa: o processo na versão publicada, o que o começa, o destino de cada marco, o
 * que o marco faz com a coluna cheia, as colunas protegidas e o movimento manual. A ativação grava na hora; os motivos
 * de uma recusa aparecem em cada campo.
 */
export function BindingForm(props: Readonly<BindingFormProps>) {
  const { names, startLaneIds, processes, onCancel } = props;
  const form = useBindingForm(props);
  const { draft, activation, milestones, starts, change } = form;
  const { refusals } = activation;
  const choiceProps = {
    draft,
    names,
    startLaneIds,
    processes,
    refusals,
    onChange: change,
    onProcess: form.chooseProcess,
  };
  return (
    <fieldset className="d-grid gap-2 border rounded p-2">
      <legend className="small fw-semibold mb-0">
        {draft.bindingKey ? 'Alterar o vínculo' : 'Vínculo novo'}
      </legend>
      <BindingProcessFields {...choiceProps} />
      <BindingStartFields
        draft={draft}
        starts={starts}
        refusal={refusals.start}
        onChange={change}
      />
      <BindingTriggerFields
        {...choiceProps}
        trigger={triggerOf({ draft, starts })}
      />
      <BindingMilestoneFields
        reading={milestones.reading}
        onRetry={milestones.retry}
        lanes={names.lanes}
        columns={draft.milestoneColumns}
        refusals={refusals.milestones}
        onChange={(choice) => change(withMilestone({ draft, ...choice }))}
      />
      <BindingCapacityFields {...choiceProps} />
      <BindingGuardFields
        lanes={names.lanes.filter((lane) => lane.id !== draft.triggerColumnId)}
        guardedColumnIds={draft.guardedColumnIds}
        refusals={refusals.guarded}
        onChange={(choice) => change(withGuard({ draft, ...choice }))}
      />
      <ActivationFailure message={activation.failure} refusals={refusals} />
      <div className="d-flex gap-2">
        <CButton
          type="button"
          color="primary"
          size="sm"
          disabled={!form.ready || activation.busy}
          onClick={() => void form.activate()}
        >
          {activation.busy ? (
            <CSpinner aria-hidden="true" className="me-2" size="sm" />
          ) : null}
          Ativar vínculo
        </CButton>
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          disabled={activation.busy}
          onClick={onCancel}
        >
          Cancelar
        </CButton>
      </div>
    </fieldset>
  );
}
