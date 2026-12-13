import { useId } from 'react';

import {
  type CollectionItem,
  collectionItemText,
} from '@/shared/process/collection-item';

export interface RunStepItemsProps {
  readonly items: readonly CollectionItem[];
}

/** Os itens do "para cada" em curso na etapa, um por ativação, na ordem da lista de origem. */
export function RunStepItems({ items }: Readonly<RunStepItemsProps>) {
  const titleId = useId();
  if (items.length === 0) {
    return null;
  }
  const ordered = [...items].sort((left, right) => left.index - right.index);
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Itens em curso
      </h4>
      <ul className="list-unstyled small mb-0">
        {ordered.map((item) => (
          <li key={item.index}>{collectionItemText(item)}</li>
        ))}
      </ul>
    </section>
  );
}
