import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { type ReactNode, useId } from 'react';

import { EmptyState } from '@/shared/ui/states';

export interface CorrelationSectionProps {
  readonly title: string;
  readonly help: string;
  readonly empty: string;
  readonly createLabel: string;
  /** Falso quando a pessoa só lê ou quando ainda falta o que a definição nova precisa referir. */
  readonly canCreate: boolean;
  readonly onCreate: () => void;
  /** Os cartões do que já foi declarado; vazia, a seção mostra o texto de vazio. */
  readonly children: readonly ReactNode[];
}

/** Uma parte da aba da correlação: o que ela é, os cartões e o botão de criar mais um. */
export function CorrelationSection({
  title,
  help,
  empty,
  createLabel,
  canCreate,
  onCreate,
  children,
}: Readonly<CorrelationSectionProps>) {
  const headingId = useId();
  const createButton = canCreate ? (
    <CButton color="primary" size="sm" onClick={onCreate}>
      <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
      {createLabel}
    </CButton>
  ) : null;
  return (
    <section aria-labelledby={headingId} className="mb-4">
      <h3 id={headingId} className="h6">
        {title}
      </h3>
      <p className="small text-body-secondary">{help}</p>
      {children.length === 0 ? (
        <EmptyState message={empty}>{createButton}</EmptyState>
      ) : (
        <>
          {children}
          {createButton}
        </>
      )}
    </section>
  );
}
