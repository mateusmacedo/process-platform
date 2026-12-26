import type { NamedReference } from '../model/instance-data';

export interface ReferenceListProps {
  readonly references: readonly NamedReference[];
}

/** Os nomes que uma expressão pode ler, cada um com o que quer dizer. */
export function ReferenceList({ references }: Readonly<ReferenceListProps>) {
  return (
    <ul className="list-unstyled small mt-2 mb-0">
      {references.map(({ reference, meaning }) => (
        <li key={reference}>
          <code>{reference}</code>
          <span className="text-body-secondary">: {meaning}</span>
        </li>
      ))}
    </ul>
  );
}
