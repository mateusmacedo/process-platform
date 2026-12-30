'use client';

import { useCallback } from 'react';
import { RECOVER_PASSWORD_PAGE } from '@/core/session/session-routes';
import type { AccessApi } from '@/shared/api/access-api';
import { displayNameOf, type Me } from '@/shared/api/access-contract';
import { permissionLabel } from '@/shared/api/permission-labels';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { defaultAccessApi } from '../administracao/access-api-default';
import { useAccessLoad } from '../administracao/use-access-load';

export interface ProfileScreenProps {
  readonly api?: AccessApi;
}

/** Quem está logado, lido do `GET /me` do `access`: nome, e-mail, os espaços e as permissões em cada um. */
export function ProfileScreen({
  api = defaultAccessApi,
}: Readonly<ProfileScreenProps>) {
  const load = useCallback(() => api.me(), [api]);
  const { state, reload } = useAccessLoad(load);

  useScreenReady(state.status !== 'ready');
  if (state.status === 'loading') {
    return <LoadingState label="Carregando seu perfil…" />;
  }
  if (state.status === 'error') {
    return <ErrorState message={state.message} onRetry={reload} />;
  }
  return <ProfileDetails me={state.value} />;
}

interface ProfileDetailsProps {
  readonly me: Me;
}

function ProfileDetails({ me }: Readonly<ProfileDetailsProps>) {
  return (
    <>
      <dl className="row">
        <dt className="col-sm-3">Nome</dt>
        <dd className="col-sm-9">{displayNameOf(me)}</dd>
        <dt className="col-sm-3">E-mail</dt>
        <dd className="col-sm-9">
          {me.email === '' ? 'Não informado' : me.email}
        </dd>
        {me.platformAdmin && (
          <>
            <dt className="col-sm-3">Plataforma</dt>
            <dd className="col-sm-9">Administra a plataforma</dd>
          </>
        )}
      </dl>
      <h2 className="h5">Espaços de trabalho</h2>
      <WorkspaceAccessList workspaces={me.workspaces} />
      <h2 className="h5 mt-4">Senha</h2>
      <p className="text-body-secondary">
        Para trocar a senha, peça um código por e-mail. Depois da troca, as
        sessões abertas são encerradas.
      </p>
      <a className="btn btn-outline-primary" href={RECOVER_PASSWORD_PAGE}>
        Trocar a senha
      </a>
    </>
  );
}

interface WorkspaceAccessListProps {
  readonly workspaces: Me['workspaces'];
}

function WorkspaceAccessList({
  workspaces,
}: Readonly<WorkspaceAccessListProps>) {
  if (workspaces.length === 0) {
    return (
      <EmptyState message="Você ainda não participa de nenhum espaço de trabalho." />
    );
  }
  return (
    <ul aria-label="Espaços de trabalho" className="list-group">
      {workspaces.map((workspace) => (
        <li className="list-group-item" key={workspace.id}>
          <div className="fw-semibold">{workspace.name}</div>
          <div className="small text-body-secondary">
            {workspace.permissions.length === 0
              ? 'Sem permissões neste espaço.'
              : workspace.permissions.map(permissionLabel).join(', ')}
          </div>
        </li>
      ))}
    </ul>
  );
}
