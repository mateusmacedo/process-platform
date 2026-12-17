'use client';

import { useState } from 'react';

import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';

/** O que a tabela mostra no lugar dos administradores: o resultado de uma busca ou a pessoa que acabou de ser criada. */
export interface PeopleFound {
  readonly title: string;
  readonly query: string;
  readonly people: readonly Person[];
  /** Existe enquanto a busca tem mais páginas. */
  readonly cursor: string | null;
}

export const SEARCH_TITLE = 'Resultado da busca';
export const CREATED_TITLE = 'Pessoa criada';

export interface PeopleSearchControl {
  readonly found: PeopleFound | null;
  readonly busy: boolean;
  readonly failure: string | null;
  readonly search: (query: string) => void;
  readonly more: () => void;
  readonly show: (title: string, people: readonly Person[]) => void;
  /** Troca, no que a tabela mostra, a pessoa de mesmo ID pela versão nova; sem ela na tabela, não faz nada. */
  readonly replace: (person: Person) => void;
  readonly clear: () => void;
}

/** A busca de pessoas por nome ou e-mail, página a página, e o que a tabela mostra por causa dela. */
export function usePeopleSearch(api: AccessApi): PeopleSearchControl {
  const [found, setFound] = useState<PeopleFound | null>(null);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  const fetchPage = async (query: string, previous: PeopleFound | null) => {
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
    setFound({
      title: SEARCH_TITLE,
      query,
      people: [...(previous?.people ?? []), ...result.value.items],
      cursor: result.value.nextCursor,
    });
  };

  return {
    found,
    busy,
    failure,
    search: (query) => void fetchPage(query, null),
    more: () => found && void fetchPage(found.query, found),
    show: (title, people) => {
      setFailure(null);
      setFound({ title, query: '', people, cursor: null });
    },
    replace: (person) =>
      setFound((current) => {
        if (!current) {
          return current;
        }
        const people = current.people.map((candidate) =>
          candidate.id === person.id ? person : candidate,
        );
        return { ...current, people };
      }),
    clear: () => {
      setFailure(null);
      setFound(null);
    },
  };
}
