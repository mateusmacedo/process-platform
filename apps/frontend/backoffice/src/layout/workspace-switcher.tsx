'use client';

import {
  CDropdown,
  CDropdownHeader,
  CDropdownItem,
  CDropdownMenu,
  CDropdownToggle,
} from '@coreui/react';

import { useSession } from '@/core/session/session-context';

const WORKSPACE_LABEL = 'Espaço de trabalho';

interface WorkspaceNameProps {
  readonly name: string;
}

function WorkspaceName({ name }: Readonly<WorkspaceNameProps>) {
  return (
    <>
      <span className="visually-hidden">{`${WORKSPACE_LABEL}: `}</span>
      {name}
    </>
  );
}

/**
 * Mostra o workspace em uso e, com dois ou mais, deixa trocar. Com um só, mostra o nome sem abrir menu. Some na
 * sessão sem workspaces (a fixa) e enquanto a sessão não fica pronta.
 *
 * NOTE: renderiza um item de lista, para ficar dentro de um `CHeaderNav`.
 */
export function WorkspaceSwitcher() {
  const { status, workspaces, activeWorkspace, selectWorkspace } = useSession();

  if (status !== 'ready' || !workspaces) {
    return null;
  }
  if (!activeWorkspace) {
    return (
      <li className="nav-item navbar-text text-body-secondary">
        Nenhum espaço de trabalho
      </li>
    );
  }
  if (workspaces.length === 1 || !selectWorkspace) {
    return (
      <li className="nav-item navbar-text fw-semibold">
        <WorkspaceName name={activeWorkspace.name} />
      </li>
    );
  }
  return (
    <CDropdown placement="bottom-start" variant="nav-item">
      <CDropdownToggle
        aria-label={`${WORKSPACE_LABEL}: ${activeWorkspace.name}`}
        className="fw-semibold"
      >
        {activeWorkspace.name}
      </CDropdownToggle>
      <CDropdownMenu>
        <CDropdownHeader className="fw-semibold">
          {WORKSPACE_LABEL}
        </CDropdownHeader>
        {workspaces.map((workspace) => (
          <CDropdownItem
            active={workspace.id === activeWorkspace.id}
            as="button"
            key={workspace.id}
            onClick={() => selectWorkspace(workspace.id)}
            type="button"
          >
            {workspace.name}
          </CDropdownItem>
        ))}
      </CDropdownMenu>
    </CDropdown>
  );
}
