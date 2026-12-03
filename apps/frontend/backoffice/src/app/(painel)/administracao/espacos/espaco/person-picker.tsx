'use client';

import { CButton, CFormInput, CFormLabel, CSpinner } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';

import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import { displayNameOf, type Person } from '@/shared/api/access-contract';

/** A busca e o que ela achou até agora; `cursor` existe enquanto há mais páginas. */
interface SearchState {
  readonly query: string;
  readonly found: readonly Person[];
  readonly cursor: string | null;
}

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
  const inputId = useId();
  const [text, setText] = useState('');
  const [search, setSearch] = useState<SearchState | null>(null);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  const fetchPage = async (query: string, previous: SearchState | null) => {
    setBusy(true);
    setFailure(null);
    const result = await api.searchPeople({
      query,
      cursor: previous?.cursor ?? undefined,
    });
    setBusy(false);
    if (!result.ok) {
      setFailure(accessErrorMessage(result.error));
      return;
    }
    const earlier = previous?.found ?? [];
    setSearch({
      query,
      found: [...earlier, ...result.value.items],
      cursor: result.value.nextCursor,
    });
  };

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const query = text.trim();
    if (query === '' || busy) {
      return;
    }
    void fetchPage(query, null);
  };

  return (
    <div>
      <form onSubmit={submit}>
        <CFormLabel htmlFor={inputId}>
          Buscar pessoa por nome ou e-mail
        </CFormLabel>
        <div className="d-flex gap-2">
          <CFormInput
            id={inputId}
            onChange={(event) => setText(event.target.value)}
            type="search"
            value={text}
          />
          <CButton
            color="secondary"
            disabled={busy || text.trim() === ''}
            type="submit"
            variant="outline"
          >
            {busy && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
            Buscar
          </CButton>
        </div>
      </form>
      {failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {failure}
        </div>
      )}
      {search && (
        <SearchResults
          busy={busy}
          onMore={() => void fetchPage(search.query, search)}
          onSelect={onSelect}
          search={search}
          selected={selected}
        />
      )}
    </div>
  );
}

interface SearchResultsProps {
  readonly search: SearchState;
  readonly selected: Person | null;
  readonly busy: boolean;
  readonly onSelect: (person: Person) => void;
  readonly onMore: () => void;
}

function SearchResults({
  search,
  selected,
  busy,
  onSelect,
  onMore,
}: Readonly<SearchResultsProps>) {
  if (search.found.length === 0 && search.cursor === null) {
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
        {search.found.map((person) => (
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
      {search.cursor !== null && (
        <CButton
          className="mt-2"
          color="secondary"
          disabled={busy}
          onClick={onMore}
          type="button"
          variant="ghost"
        >
          Mostrar mais
        </CButton>
      )}
    </div>
  );
}
