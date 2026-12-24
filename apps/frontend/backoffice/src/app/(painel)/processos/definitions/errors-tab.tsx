import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { EmptyState } from '@/shared/ui/states';

import { addError } from '../model/declaration-edits';
import type { DefinitionsTabProps } from './definitions-types';
import { ErrorCard } from './error-card';
import { ReusableDefinitions } from './reusable-definitions';

/** A aba dos erros do processo: os erros e, abaixo, as definições de evento reutilizáveis. */
export function ErrorsTab(props: Readonly<DefinitionsTabProps>) {
  const { declarations, editor, readOnly } = props;
  const add = () =>
    editor.changeDeclarations({
      update: (current) =>
        addError({ declarations: current, id: editor.createId() }),
    });
  const addButton = readOnly ? null : (
    <CButton color="primary" size="sm" onClick={add}>
      <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
      Novo erro
    </CButton>
  );
  return (
    <>
      {declarations.errors.length === 0 ? (
        <EmptyState message="Nenhum erro definido. O Fim lança um erro e a borda de uma atividade o captura.">
          {addButton}
        </EmptyState>
      ) : (
        <>
          {declarations.errors.map((error) => (
            <ErrorCard key={error.id} {...props} error={error} />
          ))}
          {addButton}
        </>
      )}
      <ReusableDefinitions {...props} />
    </>
  );
}
