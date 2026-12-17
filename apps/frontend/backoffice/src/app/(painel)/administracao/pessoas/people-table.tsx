import { CBadge } from '@coreui/react';

import type { AccessApi } from '@/shared/api/access-api';
import { displayNameOf, type Person } from '@/shared/api/access-contract';

import { PersonActions } from './person-actions';

export interface PeopleTableProps {
  readonly api: AccessApi;
  readonly caption: string;
  readonly people: readonly Person[];
  readonly administratorIds: ReadonlySet<string>;
  readonly onChanged: (person: Person) => void;
}

/** Tabela de pessoas: nome e e-mail, os selos de quem administra a plataforma e de quem está inativa e a coluna das ações de cada uma. */
export function PeopleTable({
  api,
  caption,
  people,
  administratorIds,
  onChanged,
}: Readonly<PeopleTableProps>) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle mb-0">
        <caption className="visually-hidden">{caption}</caption>
        <thead>
          <tr>
            <th scope="col">Pessoa</th>
            <th scope="col">Situação</th>
            <th scope="col">
              <span className="visually-hidden">Ações</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {people.map((person) => {
            const administers = administratorIds.has(person.id);
            return (
              <tr key={person.id}>
                <td>
                  <span className="d-block">{displayNameOf(person)}</span>
                  {person.name !== '' && person.email !== '' && (
                    <span className="small text-body-secondary">
                      {person.email}
                    </span>
                  )}
                </td>
                <td>
                  {administers ? (
                    <CBadge color="primary">Administra a plataforma</CBadge>
                  ) : (
                    <span className="text-body-secondary">
                      Sem administração
                    </span>
                  )}
                  {!person.active && (
                    <CBadge className="ms-2" color="secondary">
                      Inativa
                    </CBadge>
                  )}
                </td>
                <td className="text-nowrap">
                  <PersonActions
                    administers={administers}
                    api={api}
                    onChanged={onChanged}
                    person={person}
                  />
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
