'use client';

import {
  CAlert,
  CBadge,
  CButton,
  CFormInput,
  CListGroup,
  CListGroupItem,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
  CSpinner,
} from '@coreui/react';
import { usePathname, useRouter } from 'next/navigation';
import { type FocusEvent, useId, useState } from 'react';

import { WORKSPACE_PARAM } from '@/core/session/panel-address';
import { useSession } from '@/core/session/session-context';
import {
  type SwitchGuard,
  useSwitchGuards,
} from '@/core/session/switch-guards';

import { switchTarget } from './switch-target';
import { workspaceChoices } from './workspace-choices';

const SAVE_FAILED =
  'Não foi possível salvar. Tente de novo ou troque sem salvar.';

interface WorkspaceListProps {
  readonly onChoose: (workspaceId: string) => void;
}

function WorkspaceList({ onChoose }: Readonly<WorkspaceListProps>) {
  const {
    workspaces = [],
    activeWorkspace,
    recentWorkspaceIds = [],
  } = useSession();
  const [query, setQuery] = useState('');
  const resultsId = useId();
  const choices = workspaceChoices({
    workspaces,
    recentIds: recentWorkspaceIds,
    query,
  });
  return (
    <search aria-label="Busca de espaço de trabalho">
      <CFormInput
        aria-controls={resultsId}
        aria-label="Buscar espaço de trabalho"
        className="mb-3"
        data-autofocus
        onChange={(event) => setQuery(event.target.value)}
        placeholder="Nome do espaço"
        type="search"
        value={query}
      />
      <div aria-live="polite" id={resultsId}>
        {choices.length === 0 ? (
          <p className="text-body-secondary mb-0">Nada encontrado.</p>
        ) : (
          <CListGroup aria-label="Espaços de trabalho">
            {choices.map((workspace) => {
              const current = workspace.id === activeWorkspace?.id;
              return (
                <CListGroupItem
                  aria-current={current ? 'true' : undefined}
                  as="button"
                  className="d-flex justify-content-between align-items-center text-start"
                  key={workspace.id}
                  onClick={() => onChoose(workspace.id)}
                  type="button"
                >
                  <span className="text-break">{workspace.name}</span>
                  {current && <CBadge color="primary">Em uso</CBadge>}
                </CListGroupItem>
              );
            })}
          </CListGroup>
        )}
      </div>
    </search>
  );
}

/** WHY: o `CModal` foca a própria caixa ao abrir; quem abriu a troca quer digitar o nome. */
function focusSearch(event: FocusEvent<HTMLElement>): void {
  if (event.target === event.currentTarget) {
    event.currentTarget.querySelector<HTMLElement>('[data-autofocus]')?.focus();
  }
}

interface UnsavedFooterProps {
  readonly saving: boolean;
  readonly onCancel: () => void;
  readonly onDiscard: () => void;
  /** Ausente quando alguma tela pendente não sabe gravar. */
  readonly onSave?: () => void;
}

function UnsavedFooter({
  saving,
  onCancel,
  onDiscard,
  onSave,
}: Readonly<UnsavedFooterProps>) {
  return (
    <CModalFooter>
      <CButton
        color="secondary"
        disabled={saving}
        onClick={onCancel}
        type="button"
      >
        Cancelar
      </CButton>
      <CButton
        color="danger"
        disabled={saving}
        onClick={onDiscard}
        type="button"
        variant="outline"
      >
        Trocar sem salvar
      </CButton>
      {onSave && (
        <CButton
          color="primary"
          disabled={saving}
          onClick={onSave}
          type="button"
        >
          {saving && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
          Salvar e trocar
        </CButton>
      )}
    </CModalFooter>
  );
}

export interface WorkspaceDialogProps {
  readonly onClose: () => void;
}

/**
 * Troca de espaço: busca, lista e, quando uma tela tem alteração não salva, a pergunta antes de descartá-la. Monte só
 * enquanto estiver aberto; ao desmontar, o foco volta a quem o tinha.
 *
 * WHY: na recusa, o endereço ainda pede o espaço alheio; escolher o que está em uso também precisa navegar.
 */
export function WorkspaceDialog({ onClose }: Readonly<WorkspaceDialogProps>) {
  const titleId = useId();
  const router = useRouter();
  const pathname = usePathname();
  const guards = useSwitchGuards();
  const { activeWorkspace } = useSession();
  const [chosenId, setChosenId] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [saveFailed, setSaveFailed] = useState(false);
  const [unsaved, setUnsaved] = useState<readonly SwitchGuard[]>([]);

  function switchTo(workspaceId: string) {
    guards?.clear();
    const { search } = window.location;
    router.push(switchTarget({ pathname, search, workspaceId }));
    onClose();
  }

  function choose(workspaceId: string) {
    const requested = new URLSearchParams(window.location.search).get(
      WORKSPACE_PARAM,
    );
    if (workspaceId === activeWorkspace?.id && requested === workspaceId) {
      onClose();
      return;
    }
    const pending = guards?.pending() ?? [];
    if (pending.length === 0) {
      switchTo(workspaceId);
      return;
    }
    setUnsaved(pending);
    setChosenId(workspaceId);
  }

  async function saveAndSwitch(workspaceId: string) {
    setSaving(true);
    setSaveFailed(false);
    const results = await Promise.all(unsaved.map((guard) => guard.save?.()));
    setSaving(false);
    if (results.every(Boolean)) {
      switchTo(workspaceId);
      return;
    }
    setSaveFailed(true);
  }

  const canSave = unsaved.every((guard) => guard.save !== undefined);
  return (
    <CModal
      aria-labelledby={titleId}
      backdrop={saving ? 'static' : true}
      keyboard={!saving}
      onClose={onClose}
      onFocus={focusSearch}
      scrollable
      visible
    >
      <CModalHeader closeButton={!saving}>
        <CModalTitle id={titleId}>
          {chosenId === null ? 'Trocar de espaço' : 'Alterações não salvas'}
        </CModalTitle>
      </CModalHeader>
      <CModalBody>
        {chosenId === null ? (
          <WorkspaceList onChoose={choose} />
        ) : (
          <>
            <p className="mb-0">
              Há alterações que ainda não foram salvas neste espaço. Se trocar
              sem salvar, elas são descartadas.
            </p>
            {saveFailed && (
              <CAlert className="mt-3 mb-0" color="danger">
                {SAVE_FAILED}
              </CAlert>
            )}
          </>
        )}
      </CModalBody>
      {chosenId !== null && (
        <UnsavedFooter
          onCancel={onClose}
          onDiscard={() => switchTo(chosenId)}
          onSave={
            canSave
              ? () => {
                  void saveAndSwitch(chosenId);
                }
              : undefined
          }
          saving={saving}
        />
      )}
    </CModal>
  );
}
