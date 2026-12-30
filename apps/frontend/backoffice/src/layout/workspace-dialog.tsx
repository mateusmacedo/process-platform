'use client';

import {
  CBadge,
  CFormInput,
  CListGroup,
  CListGroupItem,
  CModal,
  CModalBody,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { usePathname, useRouter } from 'next/navigation';
import { type FocusEvent, useEffect, useId, useState } from 'react';

import { WORKSPACE_PARAM } from '@/core/session/panel-address';
import { useSession } from '@/core/session/session-context';
import { useSwitchGuards } from '@/core/session/switch-guards';

import { switchTarget } from './switch-target';
import {
  type UnsavedLabels,
  UnsavedQuestion,
  type UnsavedSwitch,
  useUnsavedAnswer,
} from './unsaved-changes';
import { useRememberWorkspace } from './use-remember-workspace';
import { workspaceChoices } from './workspace-choices';

const LABELS: UnsavedLabels = {
  warning:
    'Há alterações que ainda não foram salvas neste espaço. Se trocar sem salvar, elas são descartadas.',
  discard: 'Trocar sem salvar',
  save: 'Salvar e trocar',
  saveFailed: 'Não foi possível salvar. Tente de novo ou troque sem salvar.',
};

function resultsSummary(count: number): string {
  if (count === 1) {
    return '1 espaço encontrado';
  }
  return `${count} espaços encontrados`;
}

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
      <p aria-live="polite" className="visually-hidden">
        {resultsSummary(choices.length)}
      </p>
      <div id={resultsId}>
        {choices.length === 0 ? (
          <p className="text-body-secondary mb-0">Nada encontrado.</p>
        ) : (
          <CListGroup aria-label="Espaços de trabalho">
            {choices.map((workspace) => {
              const current = workspace.id === activeWorkspace?.id;
              return (
                <CListGroupItem as="li" className="p-0" key={workspace.id}>
                  <button
                    aria-current={current ? 'true' : undefined}
                    className="list-group-item list-group-item-action border-0 d-flex justify-content-between align-items-center text-start"
                    onClick={() => onChoose(workspace.id)}
                    type="button"
                  >
                    <span className="text-break">{workspace.name}</span>
                    {current && <CBadge color="primary">Em uso</CBadge>}
                  </button>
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
  const answer = useUnsavedAnswer();
  const rememberWorkspace = useRememberWorkspace({ announcesFailure: true });
  const question = interrupted ?? chosen;

  useEffect(() => guards?.openDialog(), [guards]);

  function switchTo(workspaceId: string) {
    guards?.clear();
    rememberWorkspace(workspaceId);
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

  return (
    <CModal
      aria-labelledby={titleId}
      backdrop={answer.busy ? 'static' : true}
      keyboard={!answer.busy}
      onClose={onClose}
      onFocus={focusSearch}
      scrollable
      visible
    >
      <CModalHeader ariaCloseLabel="Fechar" closeButton={!answer.busy}>
        <CModalTitle id={titleId}>
          {question ? 'Alterações não salvas' : 'Trocar de espaço'}
        </CModalTitle>
      </CModalHeader>
      {question ? (
        <UnsavedQuestion
          answer={answer}
          labels={LABELS}
          onCancel={onClose}
          question={question}
        />
      ) : (
        <CModalBody>
          <WorkspaceList onChoose={choose} />
        </CModalBody>
      )}
    </CModal>
  );
}
