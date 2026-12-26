import { useId } from 'react';

import {
  type CollectionItem,
  collectionItemText,
} from '@/shared/process/collection-item';
import type { StepProgress } from '@/shared/process/step-marks';

export interface RunStepItemsProps {
  readonly items: readonly CollectionItem[];
  /** Os itens concluídos e o total; sem ele, a lista fica sem as contagens. */
  readonly progress?: StepProgress;
}

interface ItemTextParams {
  readonly item: CollectionItem;
  readonly progress: StepProgress | undefined;
}

/** O item como quem acompanha o lê: "Item 3 de 12: Caixa C"; sem o andamento, "Item 3: Caixa C". */
function itemText({ item, progress }: ItemTextParams): string {
  return progress === undefined
    ? collectionItemText(item)
    : `Item ${item.index + 1} de ${progress.total}: ${item.value}`;
}

interface CountsTextParams {
  readonly active: number;
  readonly progress: StepProgress;
}

/** As contagens em uma linha: "2 ativos, 1 concluído, 12 no total". */
function countsText({ active, progress }: CountsTextParams): string {
  const { done, total } = progress;
  const activeWord = active === 1 ? 'ativo' : 'ativos';
  const doneWord = done === 1 ? 'concluído' : 'concluídos';
  return `${active} ${activeWord}, ${done} ${doneWord}, ${total} no total`;
}

/** Os itens do "para cada" em curso na etapa, um por ativação, na ordem da lista de origem, com as contagens dela. */
export function RunStepItems({ items, progress }: Readonly<RunStepItemsProps>) {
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
      {progress === undefined ? null : (
        <p className="small text-body-secondary mb-1">
          {countsText({ active: items.length, progress })}
        </p>
      )}
      <ul className="list-unstyled small mb-0">
        {ordered.map((item) => (
          <li key={item.index}>{itemText({ item, progress })}</li>
        ))}
      </ul>
    </section>
  );
}
