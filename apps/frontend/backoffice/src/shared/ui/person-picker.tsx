'use client';

import { CButton } from '@coreui/react';

import type { AccessApi } from '@/shared/api/access-api';
import { displayNameOf, type Person } from '@/shared/api/access-contract';
import {
  type PeopleFound,
  usePeopleSearch,
} from '@/shared/hooks/use-people-search';
import { PersonSearchForm } from '@/shared/ui/person-search-form';

export interface PersonPickerProps {
  readonly api: AccessApi;
  readonly selected: Person | null;
  readonly onSelect: (person: Person) => void;
}

/**
 * Busca de pessoas por nome ou e-mail, com a lista para escolher. Só aparece quem já entrou no painel ao menos uma
 * vez, porque é no primeiro login que o `access` conhece a pessoa.
 */
export function PersonPicker({
  api,
  selected,
  onSelect,
}: Readonly<PersonPickerProps>) {
  const search = usePeopleSearch(api);

  return (
    <div>
      <PersonSearchForm control={search} />
      {search.found && (
        <SearchResults
          busy={search.busy}
          onMore={search.more}
          onSelect={onSelect}
          found={search.found}
          selected={selected}
        />
      )}
    </div>
  );
}

interface SearchResultsProps {
  readonly found: PeopleFound;
  readonly selected: Person | null;
  readonly busy: boolean;
  readonly onSelect: (person: Person) => void;
  readonly onMore: () => void;
}

function SearchResults({
  found,
  selected,
  busy,
  onSelect,
  onMore,
}: Readonly<SearchResultsProps>) {
  if (found.people.length === 0 && found.cursor === null) {
    return (
      <p className="text-body-secondary mt-2 mb-0">
        Ninguém encontrado. A pessoa precisa ter entrado no painel ao menos uma
        vez.
      </p>
    );
  }
  return (
    <div className="mt-2">
      <ul aria-label="Pessoas encontradas" className="list-group">
        {found.people.map((person) => (
          <li className="list-group-item p-0" key={person.id}>
            <button
              aria-pressed={selected?.id === person.id}
              className={
                selected?.id === person.id
                  ? 'list-group-item list-group-item-action active border-0'
                  : 'list-group-item list-group-item-action border-0'
              }
              onClick={() => onSelect(person)}
              type="button"
            >
              <span className="d-block">{displayNameOf(person)}</span>
              {person.email && person.name && (
                <span className="small">{person.email}</span>
              )}
            </button>
          </li>
        ))}
      </ul>
      {found.cursor !== null && (
        <CButton
          className="mt-2"
          color="secondary"
          disabled={busy}
          onClick={onMore}
          type="button"
          variant="ghost"
        >
          Carregar mais
        </CButton>
      )}
    </div>
  );
}
