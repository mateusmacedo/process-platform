'use client';

import { useEffect, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { AccessApi } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';
import type {
  AutomationData,
  AutomationTemplateData,
} from '@/shared/api/automation-contract';
import type { AutomationFieldMessages } from '@/shared/api/automation-errors';
import { automationFieldMessages } from '@/shared/api/automation-errors';
import type { BoardDetails } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import type { BindingsReading } from '../bindings/use-board-bindings';
import {
  type ActionDraft,
  type AutomationDraft,
  definitionOf,
  draftOf,
  emptyDraft,
  fieldNamesOf,
} from './automation-draft';
import { AutomationEditorFields } from './automation-editor-fields';

const READY_WITHOUT_BINDINGS: BindingsReading = { kind: 'ready', bindings: [] };

export interface AutomationEditorProps {
  readonly workspaceId: string;
  readonly boardId: string;
  readonly board: BoardDetails;
  /** A API de acesso, de onde vem o seletor de pessoas. */
  readonly access: AccessApi;
  readonly templates: readonly AutomationTemplateData[];
  /** A automação a editar; sem ela, a janela cria uma. */
  readonly automation: AutomationData | null;
  /** O modelo de partida de uma criação, quando a pessoa escolheu um na lista de sugestões. */
  readonly template: AutomationTemplateData | null;
  /** Os vínculos do quadro; sem eles, a ação de início de processo não tem o que escolher. */
  readonly bindings?: BindingsReading;
  /** Quem salva a ação de início de processo precisa de `executions:start`. */
  readonly canStartProcess?: boolean;
  readonly onClose: () => void;
  readonly onSaved: () => void;
}

/** A tela não grava sem a revisão: sem o `ETag`, a alteração ficaria sem o `If-Match` que protege a versão lida. */
const REVISION_MISSING =
  'O quadro não informou a versão da automação. Feche a janela e tente de novo.';

/** A revisão da automação lida antes de a editar: o `If-Match` da gravação. */
type RevisionState =
  | { readonly kind: 'not-needed' }
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly revision: number };

function initialDraftOf(
  automation: AutomationData | null,
  template: AutomationTemplateData | null,
): AutomationDraft {
  if (automation !== null) {
    return draftOf(automation);
  }
  if (template !== null) {
    return draftOf(template.definition);
  }
  return emptyDraft();
}

/** A revisão a enviar no `If-Match`; só existe depois de a leitura chegar, e a gravação espera por ela. */
function revisionToSend(state: RevisionState): number {
  return state.kind === 'ready' ? state.revision : 0;
}

/**
 * Criar ou alterar uma automação. A alteração usa a revisão lida no `ETag` da automação, e a criação e a alteração
 * reenviam a mesma chave de idempotência enquanto a janela estiver aberta. Os campos que o `board` recusa ficam marcados
 * no próprio campo, e o texto geral da tela explica o que falhou. A gravação sai do botão de confirmar: a janela não é
 * um `<form>`, porque o seletor de pessoas traz o seu.
 */
export function AutomationEditor(props: Readonly<AutomationEditorProps>) {
  const {
    workspaceId,
    boardId,
    board,
    access,
    templates,
    automation,
    template,
    bindings,
    canStartProcess,
    onClose,
    onSaved,
  } = props;
  const { automations: api } = usePanelApi();
  const toast = useToast();
  const editing = automation !== null;
  const [draft, setDraft] = useState<AutomationDraft>(() =>
    initialDraftOf(automation, template),
  );
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const [revision, setRevision] = useState<RevisionState>(
    editing ? { kind: 'loading' } : { kind: 'not-needed' },
  );
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const [refused, setRefused] = useState<AutomationFieldMessages>({});
  const [pickedPeople, setPickedPeople] = useState<Record<string, Person>>({});
  useFormGuard({ value: draft });

  useEffect(() => {
    if (automation === null) {
      return;
    }
    let current = true;
    const readRevision = async () => {
      const result = await api.getAutomation({
        workspaceId,
        boardId,
        automationId: automation.id,
      });
      if (!current) {
        return;
      }
      if (!result.ok) {
        setRevision({
          kind: 'failed',
          message: boardErrorMessage(result.error),
        });
        return;
      }
      if (result.value.revision === null) {
        setRevision({ kind: 'failed', message: REVISION_MISSING });
        return;
      }
      setRevision({ kind: 'ready', revision: result.value.revision });
    };
    void readRevision();
    return () => {
      current = false;
    };
  }, [api, automation, boardId, workspaceId]);

  const update = (patch: Partial<AutomationDraft>) => {
    setDraft((currentDraft) => ({ ...currentDraft, ...patch }));
    setRefused({});
  };

  const applyTemplate = (chosen: AutomationTemplateData) => {
    setDraft(draftOf(chosen.definition));
    setPickedPeople({});
    setRefused({});
  };

  const changeActions = (actions: readonly ActionDraft[]) =>
    update({ actions });

  const pickPerson = (actionKey: string, person: Person) => {
    setPickedPeople((current) => ({ ...current, [actionKey]: person }));
    changeActions(
      draft.actions.map((action) =>
        action.key === actionKey
          ? { ...action, targetKind: 'fixed', targetId: person.id }
          : action,
      ),
    );
  };

  const save = async () => {
    if (saving || revision.kind === 'loading' || revision.kind === 'failed') {
      return;
    }
    setSaving(true);
    setFailure(null);
    const definition = definitionOf(draft);
    const result =
      automation === null
        ? await api.createAutomation({
            workspaceId,
            boardId,
            idempotencyKey,
            definition,
          })
        : await api.changeAutomation({
            workspaceId,
            boardId,
            automationId: automation.id,
            revision: revisionToSend(revision),
            idempotencyKey,
            definition,
          });
    setSaving(false);
    if (!result.ok) {
      setFailure(boardErrorMessage(result.error));
      setRefused(automationFieldMessages(result.error));
      return;
    }
    const verb = editing ? 'alterada' : 'criada';
    toast.success(`Automação "${result.value.automation.name}" ${verb}.`);
    onSaved();
    onClose();
  };

  const title = editing ? 'Editar automação' : 'Nova automação';
  return (
    <ConfirmModal
      busy={saving}
      confirmDisabled={
        revision.kind === 'loading' || revision.kind === 'failed'
      }
      confirmLabel={editing ? 'Salvar alterações' : 'Criar automação'}
      onCancel={onClose}
      onConfirm={save}
      title={title}
      visible
    >
      {revision.kind === 'loading' && (
        <LoadingState label="Carregando a automação…" />
      )}
      {revision.kind === 'failed' && (
        <div className="alert alert-danger" role="alert">
          {revision.message}
        </div>
      )}
      {revision.kind !== 'loading' && (
        <div>
          <AutomationEditorFields
            access={access}
            bindings={bindings ?? READY_WITHOUT_BINDINGS}
            board={board}
            canStartProcess={canStartProcess ?? false}
            draft={draft}
            fieldNames={fieldNamesOf(board)}
            messages={refused}
            onActionsChange={changeActions}
            onChange={update}
            onPickPerson={pickPerson}
            onTemplate={applyTemplate}
            pickedPeople={pickedPeople}
            templates={templates}
          />
        </div>
      )}
      {failure !== null && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
    </ConfirmModal>
  );
}
