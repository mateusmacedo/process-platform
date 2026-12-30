'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { AccessApi } from '@/shared/api/access-api';
import type {
  AutomationData,
  AutomationDefinitionData,
  AutomationTemplateData,
} from '@/shared/api/automation-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import {
  type BindingsReading,
  useBoardBindings,
} from '../bindings/use-board-bindings';
import { templateHelpText } from './automation-draft';
import { AutomationEditor } from './automation-editor';
import { AutomationHistoryDialog } from './automation-history-dialog';
import { AutomationRemoveDialog } from './automation-remove-dialog';
import { AutomationTable } from './automation-table';
import { AutomationTestDialog } from './automation-test-dialog';
import { type AutomationsLoaded, useAutomations } from './use-automations';

/** A janela aberta sobre a lista; `automation` nulo cria, e `template` é o modelo de partida de uma criação. */
type AutomationDialog =
  | {
      readonly kind: 'editor';
      readonly automation: AutomationData | null;
      readonly template: AutomationTemplateData | null;
    }
  | { readonly kind: 'test'; readonly automation: AutomationData }
  | { readonly kind: 'history'; readonly automation: AutomationData }
  | { readonly kind: 'remove'; readonly automation: AutomationData };

/** A revisão não veio no `ETag`: a tela não grava sem o `If-Match` que protege a versão lida. */
const REVISION_MISSING =
  'O quadro não informou a versão da automação. Atualize a lista e tente de novo.';

export interface AutomationsContentProps {
  /** A API de acesso, de onde o editor tira o seletor de pessoas. */
  readonly access: AccessApi;
  readonly workspaceId: string;
  readonly boardId: string;
  /** Quem tem `boards:update`; quem só lê vê a lista, sem os botões de edição. */
  readonly canEdit: boolean;
}

/** A definição gravada com só o `enabled` trocado: as ações que a tela não edita seguem como foram gravadas. */
export function withEnabled(
  automation: AutomationData,
  enabled: boolean,
): AutomationDefinitionData {
  return {
    name: automation.name,
    enabled,
    trigger: automation.trigger,
    condition: automation.condition,
    actions: automation.actions,
  };
}

interface EmptyAutomationsProps {
  readonly templates: readonly AutomationTemplateData[];
  readonly canEdit: boolean;
  readonly onCreate: (template: AutomationTemplateData | null) => void;
}

function EmptyAutomations({
  templates,
  canEdit,
  onCreate,
}: Readonly<EmptyAutomationsProps>) {
  return (
    <EmptyState message="Nenhuma automação neste quadro.">
      {canEdit && (
        <div className="d-grid gap-3 text-start">
          <p className="mb-0">
            Comece por um dos modelos, ou crie a automação do zero.
          </p>
          {templates.map((template) => (
            <div key={template.key}>
              <CButton
                color="secondary"
                onClick={() => onCreate(template)}
                type="button"
                variant="outline"
              >
                {template.name}
              </CButton>
              <p className="form-text mb-0">{templateHelpText(template)}</p>
            </div>
          ))}
          <div>
            <CButton
              color="primary"
              onClick={() => onCreate(null)}
              type="button"
            >
              Criar do zero
            </CButton>
          </div>
        </div>
      )}
    </EmptyState>
  );
}

interface AutomationDialogsProps {
  readonly access: AccessApi;
  readonly workspaceId: string;
  readonly boardId: string;
  readonly ready: AutomationsLoaded;
  readonly dialog: AutomationDialog | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
  readonly bindings: BindingsReading;
  readonly canStartProcess: boolean;
}

function AutomationDialogs(props: Readonly<AutomationDialogsProps>) {
  const {
    workspaceId,
    boardId,
    access,
    ready,
    dialog,
    onClose,
    onChanged,
    bindings,
    canStartProcess,
  } = props;
  if (dialog === null) {
    return null;
  }
  if (dialog.kind === 'test') {
    return (
      <AutomationTestDialog
        automation={dialog.automation}
        board={ready.board}
        boardId={boardId}
        onClose={onClose}
        workspaceId={workspaceId}
      />
    );
  }
  if (dialog.kind === 'history') {
    return (
      <AutomationHistoryDialog
        automation={dialog.automation}
        boardId={boardId}
        onClose={onClose}
        workspaceId={workspaceId}
      />
    );
  }
  if (dialog.kind === 'remove') {
    return (
      <AutomationRemoveDialog
        automation={dialog.automation}
        boardId={boardId}
        key={dialog.automation.id}
        onClose={onClose}
        onRemoved={onChanged}
        workspaceId={workspaceId}
      />
    );
  }
  return (
    <AutomationEditor
      automation={dialog.automation}
      access={access}
      bindings={bindings}
      board={ready.board}
      boardId={boardId}
      canStartProcess={canStartProcess}
      key={dialog.automation?.id ?? dialog.template?.key ?? 'nova'}
      onClose={onClose}
      onSaved={onChanged}
      template={dialog.template}
      templates={ready.templates}
      workspaceId={workspaceId}
    />
  );
}

/**
 * As automações de um quadro: a lista com ligar, editar, testar e excluir, e o criar a partir de um modelo ou do zero.
 * A leitura do quadro, das automações e dos modelos sai junta; quem não tem `boards:update` vê só a lista.
 */
export function AutomationsContent(props: Readonly<AutomationsContentProps>) {
  const { workspaceId, boardId, canEdit, access } = props;
  const { automations: api } = usePanelApi();
  const toast = useToast();
  const session = useOptionalSession();
  const boardBindings = useBoardBindings({ workspaceId, boardId });
  const canStartProcess = sessionAllows({
    session,
    permission: 'executions:start',
  });
  const { state, reload } = useAutomations({ workspaceId, boardId });
  const [dialog, setDialog] = useState<AutomationDialog | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  useScreenReady(state.kind !== 'ready');
  if (state.kind === 'loading') {
    return <LoadingState label="Carregando as automações do quadro…" />;
  }
  if (state.kind === 'failed') {
    return <ErrorState message={state.message} onRetry={reload} />;
  }

  const toggle = async (automation: AutomationData) => {
    setBusyId(automation.id);
    setNotice(null);
    const current = await api.getAutomation({
      workspaceId,
      boardId,
      automationId: automation.id,
    });
    if (!current.ok) {
      setBusyId(null);
      setNotice(boardErrorMessage(current.error));
      return;
    }
    if (current.value.revision === null) {
      setBusyId(null);
      setNotice(REVISION_MISSING);
      return;
    }
    const change = await api.changeAutomation({
      workspaceId,
      boardId,
      automationId: automation.id,
      revision: current.value.revision,
      idempotencyKey: crypto.randomUUID(),
      definition: withEnabled(
        current.value.automation,
        !current.value.automation.enabled,
      ),
    });
    setBusyId(null);
    if (!change.ok) {
      setNotice(boardErrorMessage(change.error));
      return;
    }
    const situation = change.value.automation.enabled ? 'ligada' : 'desligada';
    toast.success(`Automação "${automation.name}" ${situation}.`);
    reload();
  };

  const ready = state;
  return (
    <>
      {state.automations.length === 0 ? (
        <EmptyAutomations
          canEdit={canEdit}
          onCreate={(template) =>
            setDialog({ kind: 'editor', automation: null, template })
          }
          templates={ready.templates}
        />
      ) : (
        <>
          {notice !== null && (
            <div className="alert alert-danger" role="alert">
              {notice}
            </div>
          )}
          {canEdit && (
            <div className="d-flex justify-content-end mb-3">
              <CButton
                color="primary"
                onClick={() =>
                  setDialog({
                    kind: 'editor',
                    automation: null,
                    template: null,
                  })
                }
                type="button"
              >
                Nova automação
              </CButton>
            </div>
          )}
          <AutomationTable
            automations={state.automations}
            busyId={busyId}
            canEdit={canEdit}
            onEdit={(automation) =>
              setDialog({ kind: 'editor', automation, template: null })
            }
            onHistory={(automation) =>
              setDialog({ kind: 'history', automation })
            }
            onRemove={(automation) => setDialog({ kind: 'remove', automation })}
            onTest={(automation) => setDialog({ kind: 'test', automation })}
            onToggle={toggle}
          />
        </>
      )}
      <AutomationDialogs
        access={access}
        bindings={boardBindings.reading}
        boardId={boardId}
        canStartProcess={canStartProcess}
        dialog={dialog}
        onChanged={reload}
        onClose={() => setDialog(null)}
        ready={ready}
        workspaceId={workspaceId}
      />
    </>
  );
}
