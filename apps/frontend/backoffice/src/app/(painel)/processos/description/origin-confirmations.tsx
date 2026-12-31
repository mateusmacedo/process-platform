import { CButton } from '@coreui/react';

import type { ItemRef } from './model/item-ref';
import { itemKey } from './model/item-ref';
import type { ItemOrigin } from './model/materialize';
import { originQuestions } from './model/origin-questions';

export interface OriginConfirmationsProps {
  readonly origins: readonly ItemOrigin[];
  readonly excluded: readonly ItemRef[];
  readonly onInclude: (ref: ItemRef, included: boolean) => void;
}

interface ConfirmationProps
  extends Omit<OriginConfirmationsProps, 'origins' | 'excluded'> {
  readonly text: string;
  readonly items: readonly ItemOrigin[];
  readonly kept: boolean;
}

function Confirmation({
  text,
  items,
  kept,
  onInclude,
}: Readonly<ConfirmationProps>) {
  const removable = items.filter((item) => item.ref.branchId === undefined);
  const decide = (included: boolean) => {
    for (const item of removable) {
      onInclude(item.ref, included);
    }
  };
  return (
    <li className="mb-2">
      <p className="small mb-1">{text}</p>
      {removable.length > 0 ? (
        <span className="d-flex gap-2">
          <CButton
            type="button"
            size="sm"
            color="secondary"
            variant={kept ? undefined : 'outline'}
            aria-pressed={kept}
            onClick={() => decide(true)}
          >
            Manter
          </CButton>
          <CButton
            type="button"
            size="sm"
            color="secondary"
            variant={kept ? 'outline' : undefined}
            aria-pressed={!kept}
            onClick={() => decide(false)}
          >
            Tirar
          </CButton>
        </span>
      ) : null}
    </li>
  );
}

/** As perguntas "Manter?" do que não vem do texto; Início, Fim e Convergência entram numa só. */
export function OriginConfirmations({
  origins,
  excluded,
  onInclude,
}: Readonly<OriginConfirmationsProps>) {
  const gone = new Set(excluded.map(itemKey));
  const questions = originQuestions(origins);
  if (questions.length === 0) {
    return null;
  }
  return (
    <ul className="list-unstyled mt-2 mb-0">
      {questions.map((question) => {
        const items =
          question.kind === 'item' ? [question.item] : question.items;
        const text =
          question.kind === 'item'
            ? `Isto não está na descrição. Manter? (${question.item.label})`
            : 'Estes blocos fecham o fluxo e não vêm do texto. Manter?';
        return (
          <Confirmation
            key={itemKey(items[0]?.ref ?? { nodeId: '' })}
            text={text}
            items={items}
            kept={!items.some((item) => gone.has(itemKey(item.ref)))}
            onInclude={onInclude}
          />
        );
      })}
    </ul>
  );
}
