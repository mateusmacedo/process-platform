import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { EmptyState } from '@/shared/ui/states';

import { addDeclaration } from '../model/declaration-edits';
import type { EventDefinitionType } from '../model/declarations';
import { declaredOfType, EVENT_TYPE_SPECS } from '../model/event-types';
import { DeclarationCard } from './declaration-card';
import { DECLARATION_TEXTS } from './declaration-texts';
import type { DefinitionsTabProps } from './definitions-types';
import { ReusableDefinitions } from './reusable-definitions';

export interface DeclarationsTabProps extends DefinitionsTabProps {
  readonly type: EventDefinitionType;
}

/** A aba de um tipo: os erros, sinais, mensagens ou escalações do processo e, abaixo, as definições reutilizáveis dele. */
export function DeclarationsTab({
  type,
  ...props
}: Readonly<DeclarationsTabProps>) {
  const { declarations, editor, readOnly } = props;
  const declared = declaredOfType(declarations, type);
  const add = () =>
    editor.changeDeclarations({
      update: (current) =>
        addDeclaration({
          declarations: current,
          type,
          id: editor.createId(),
        }),
    });
  const addButton = readOnly ? null : (
    <CButton color="primary" size="sm" onClick={add}>
      <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
      {EVENT_TYPE_SPECS[type].createButton}
    </CButton>
  );
  return (
    <>
      {declared.length === 0 ? (
        <EmptyState message={DECLARATION_TEXTS[type].empty}>
          {addButton}
        </EmptyState>
      ) : (
        <>
          {declared.map((declaration) => (
            <DeclarationCard
              key={declaration.id}
              {...props}
              type={type}
              declaration={declaration}
            />
          ))}
          {addButton}
        </>
      )}
      <ReusableDefinitions {...props} type={type} />
    </>
  );
}
