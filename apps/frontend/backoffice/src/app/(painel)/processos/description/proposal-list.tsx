import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { kindName } from './block-phrases';
import type { ItemRef } from './model/item-ref';
import { itemKey } from './model/item-ref';
import type { ItemOrigin, PendingItem } from './model/materialize';

export interface ProposalListProps {
  readonly origins: readonly ItemOrigin[];
  readonly pending: readonly PendingItem[];
  readonly excluded: readonly ItemRef[];
  /** O item em que a montagem está; vazio fora da geração. */
  readonly assemblingId: string;
  readonly onInclude: (ref: ItemRef, included: boolean) => void;
}

function pendingText(item: PendingItem): string {
  if (item.kind === 'condition') {
    return 'Condição pendente';
  }
  return item.text === ''
    ? 'Responsável pendente'
    : `Responsável pendente: ${item.text}`;
}

interface ProposalItemProps extends Omit<ProposalListProps, 'origins'> {
  readonly origin: ItemOrigin;
}

function ProposalItem({
  origin,
  pending,
  excluded,
  assemblingId,
  onInclude,
}: Readonly<ProposalItemProps>) {
  const id = useId();
  const key = itemKey(origin.ref);
  const included = !excluded.some((ref) => itemKey(ref) === key);
  const mine = pending.filter(
    (item) => item.kind !== 'connection' && itemKey(item.ref) === key,
  );
  return (
    <li className="list-group-item px-2 py-1">
      {origin.ref.branchId === undefined ? (
        <CheckField
          id={id}
          label={origin.label}
          checked={included}
          onChange={(checked) => onInclude(origin.ref, checked)}
        />
      ) : (
        <span>{origin.label}</span>
      )}
      <span className="d-block small text-body-secondary">
        {kindName(origin.kind)}
        {origin.sourceExcerpt ? (
          <>
            {': '}
            <q>{origin.sourceExcerpt}</q>
          </>
        ) : null}
      </span>
      {mine.map((item) => (
        <span key={item.kind} className="d-block small">
          {pendingText(item)}
        </span>
      ))}
      {origin.id === assemblingId ? (
        <span className="badge text-bg-info">montando</span>
      ) : null}
    </li>
  );
}

/** A prévia em texto: o caminho completo por teclado, com o trecho de origem e as pendências de cada item. */
export function ProposalList(props: Readonly<ProposalListProps>) {
  const { origins, ...item } = props;
  return (
    <ul className="list-group list-group-flush">
      {origins.map((origin) => (
        <ProposalItem key={origin.id} origin={origin} {...item} />
      ))}
    </ul>
  );
}
