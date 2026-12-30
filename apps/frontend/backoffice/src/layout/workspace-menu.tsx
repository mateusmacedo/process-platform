'use client';

import { cilSwapHorizontal } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CDropdownDivider, CDropdownItem } from '@coreui/react';

import { useSession } from '@/core/session/session-context';

export interface WorkspaceMenuProps {
  /** Pede o diálogo de troca. */
  readonly onSwitch: () => void;
}

/** O trecho do menu do usuário com o espaço em uso e a troca, quando há outro para escolher. */
export function WorkspaceMenu({ onSwitch }: Readonly<WorkspaceMenuProps>) {
  const {
    status,
    workspaces,
    activeWorkspace,
    refusedWorkspaceId,
    selectWorkspace,
  } = useSession();
  if (status !== 'ready' || !workspaces) {
    return null;
  }
  const hasAnother = workspaces.length > 1 || refusedWorkspaceId !== undefined;
  const canSwitch = hasAnother && selectWorkspace !== undefined;
  return (
    <>
      <div className="px-3 py-2">
        <span className="d-block small text-body-secondary">
          Espaço de trabalho
        </span>
        <span className="fw-semibold">
          {activeWorkspace?.name ?? 'Nenhum espaço de trabalho'}
        </span>
      </div>
      {canSwitch && (
        <CDropdownItem as="button" onClick={onSwitch} type="button">
          <CIcon className="me-2" icon={cilSwapHorizontal} />
          Trocar de espaço
        </CDropdownItem>
      )}
      <CDropdownDivider />
    </>
  );
}
