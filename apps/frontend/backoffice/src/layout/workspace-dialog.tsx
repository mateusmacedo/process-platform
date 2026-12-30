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
import { type FocusEvent, useEffect, useId, useState } from 'react';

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

/** Uma troca de espaço à espera da resposta sobre o que não foi salvo. */
export interface UnsavedSwitch {
  readonly pending: readonly SwitchGuard[];
  readonly proceed: () => void;
}

export interface WorkspaceDialogProps {
  readonly onClose: () => void;
  /** A troca pedida fora do diálogo, como pelo voltar do navegador: ele abre direto na pergunta. */
  readonly interrupted?: UnsavedSwitch;
}

/**
 * Troca de espaço: busca, lista e, quando uma tela tem alteração não salva, a pergunta antes de descartá-la. Monte só
 * enquanto estiver aberto; ao desmontar, o foco volta a quem o tinha.
 *
 * WHY: na recusa, o endereço ainda pede o espaço alheio; escolher o que está em uso também precisa navegar.
 */
export function WorkspaceDialog({
  onClose,
  interrupted,
}: Readonly<WorkspaceDialogProps>) {
  const titleId = useId();
  const router = useRouter();
  const pathname = usePathname();
  const guards = useSwitchGuards();
  const { activeWorkspace } = useSession();
  const [chosen, setChosen] = useState<UnsavedSwitch>();
  const [saving, setSaving] = useState(false);
  const [saveFailed, setSaveFailed] = useState(false);
  const question = interrupted ?? chosen;

  useEffect(() => guards?.openDialog(), [guards]);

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
    setChosen({ pending, proceed: () => switchTo(workspaceId) });
  }

  function discardAndProceed({ proceed }: UnsavedSwitch) {
    guards?.clear();
    proceed();
  }

  async function saveAndProceed(answered: UnsavedSwitch) {
    setSaving(true);
    setSaveFailed(false);
    const results = await Promise.all(
      answered.pending.map((guard) => guard.save?.()),
    );
    setSaving(false);
    if (results.every(Boolean)) {
      discardAndProceed(answered);
      return;
    }
    setSaveFailed(true);
  }

  const canSave = question?.pending.every((guard) => guard.save !== undefined);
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
          {question ? 'Alterações não salvas' : 'Trocar de espaço'}
        </CModalTitle>
      </CModalHeader>
      <CModalBody>
        {question ? (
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
        ) : (
          <WorkspaceList onChoose={choose} />
        )}
      </CModalBody>
      {question && (
        <UnsavedFooter
          onCancel={onClose}
          onDiscard={() => discardAndProceed(question)}
          onSave={
            canSave
              ? () => {
                  void saveAndProceed(question);
                }
              : undefined
          }
          saving={saving}
        />
      )}
    </CModal>
  );
}
