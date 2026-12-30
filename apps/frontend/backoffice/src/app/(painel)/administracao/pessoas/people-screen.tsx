'use client';

import { CButton, CSpinner } from '@coreui/react';
import { useCallback, useMemo } from 'react';
import type { AccessApi } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';
import {
  CREATED_TITLE,
  type PeopleSearchControl,
  usePeopleSearch,
} from '@/shared/hooks/use-people-search';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { PersonSearchForm } from '@/shared/ui/person-search-form';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { defaultAccessApi } from '../access-api-default';
import { type AccessLoadControl, useAccessLoad } from '../use-access-load';
import { PeopleTable } from './people-table';
import { PersonCreateForm } from './person-create-form';

export interface PeopleScreenProps {
  readonly api?: AccessApi;
}

/** Quem administra a plataforma, a busca de pessoas e o formulário de criar pessoa, só para quem administra a plataforma. */
export function PeopleScreen({
  api = defaultAccessApi,
}: Readonly<PeopleScreenProps>) {
  const loadAdministrators = useCallback(() => api.platformAdmins(), [api]);
  const administrators = useAccessLoad(loadAdministrators);
  const search = usePeopleSearch(api);

  return (
    <>
      <PersonCreateForm
        api={api}
        onCreated={(person) => search.show(CREATED_TITLE, [person])}
      />
      <PersonSearchForm className="mb-4" control={search} />
      <Listing administrators={administrators} api={api} search={search} />
    </>
  );
}

interface ListingProps {
  readonly api: AccessApi;
  readonly administrators: AccessLoadControl<readonly Person[]>;
  readonly search: PeopleSearchControl;
}

function Listing({ api, administrators, search }: Readonly<ListingProps>) {
  const { state, reload } = administrators;
  const administratorIds = useMemo(
    () => new Set(state.status === 'ready' ? state.value.map((p) => p.id) : []),
    [state],
  );

  if (search.found) {
    return (
      <section aria-labelledby="listing-title">
        <div className="d-flex justify-content-between align-items-center mb-2">
          <h2 className="h5 mb-0" id="listing-title">
            {search.found.title}
          </h2>
          <CButton
            color="secondary"
            onClick={search.clear}
            size="sm"
            type="button"
            variant="ghost"
          >
            Voltar aos administradores
          </CButton>
        </div>
        <FoundPeople
          administratorIds={administratorIds}
          api={api}
          onChanged={(person) => {
            reload();
            search.replace(person);
          }}
          search={search}
        />
      </section>
    );
  }
  return (
    <section aria-labelledby="listing-title">
      <h2 className="h5" id="listing-title">
        Quem administra a plataforma
      </h2>
      <Administrators
        api={api}
        control={administrators}
        administratorIds={administratorIds}
      />
    </section>
  );
}

interface AdministratorsProps {
  readonly api: AccessApi;
  readonly control: AccessLoadControl<readonly Person[]>;
  readonly administratorIds: ReadonlySet<string>;
}

function Administrators({
  api,
  control,
  administratorIds,
}: Readonly<AdministratorsProps>) {
  const { state, reload } = control;
  useScreenReady(state.status !== 'ready');
  if (state.status === 'loading') {
    return <LoadingState label="Carregando quem administra a plataforma…" />;
  }
  if (state.status === 'error') {
    return <ErrorState message={state.message} onRetry={reload} />;
  }
  if (state.value.length === 0) {
    return (
      <EmptyState message="Nenhuma pessoa administra a plataforma ainda." />
    );
  }
  return (
    <PeopleTable
      administratorIds={administratorIds}
      api={api}
      caption="Pessoas que administram a plataforma"
      onChanged={reload}
      people={state.value}
    />
  );
}

interface FoundPeopleProps {
  readonly api: AccessApi;
  readonly search: PeopleSearchControl;
  readonly administratorIds: ReadonlySet<string>;
  readonly onChanged: (person: Person) => void;
}

function FoundPeople({
  api,
  search,
  administratorIds,
  onChanged,
}: Readonly<FoundPeopleProps>) {
  const found = search.found;
  if (!found) {
    return null;
  }
  if (found.people.length === 0 && found.cursor === null) {
    return <EmptyState message="Ninguém encontrado." />;
  }
  return (
    <>
      <PeopleTable
        administratorIds={administratorIds}
        api={api}
        caption={found.title}
        onChanged={onChanged}
        people={found.people}
      />
      {found.cursor !== null && (
        <CButton
          className="mt-2"
          color="secondary"
          disabled={search.busy}
          onClick={search.more}
          type="button"
          variant="ghost"
        >
          {search.busy && (
            <CSpinner aria-hidden="true" className="me-2" size="sm" />
          )}
          Carregar mais
        </CButton>
      )}
    </>
  );
}
