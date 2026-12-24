import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  changeError,
  errorUsage,
  removeError,
} from '../model/declaration-edits';
import type { ErrorDeclaration, ItemDefinition } from '../model/declarations';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import { type DefinitionsTabProps, inUseMessage } from './definitions-types';
import { DocumentationField } from './documentation-field';

/** O tamanho que os campos de nome e de código aceitam na tela. */
const NAME_LIMIT = 120;
const CODE_LIMIT = 80;

interface StructureSelectProps {
  readonly error: ErrorDeclaration;
  readonly items: readonly ItemDefinition[];
  readonly readOnly: boolean;
  readonly onChange: (structureRef: string | undefined) => void;
}

/**
 * A estrutura dos dados que o erro leva. Só itens que não são coleção; a referência gravada que não serve continua à
 * vista, para o problema apontado ter o que mostrar.
 */
function StructureSelect({
  error,
  items,
  readOnly,
  onChange,
}: Readonly<StructureSelectProps>) {
  const id = useId();
  const offered = items.filter((item) => item.collection !== true);
  const { structureRef } = error;
  const stray =
    structureRef !== undefined &&
    offered.every((item) => item.id !== structureRef);
  return (
    <CFormSelect
      id={id}
      label="Dados que o erro leva"
      size="sm"
      className="mb-2"
      disabled={readOnly}
      value={structureRef ?? ''}
      onChange={(event) => onChange(event.target.value || undefined)}
    >
      <option value="">Nenhum dado</option>
      {offered.map((item) => (
        <option key={item.id} value={item.id}>
          {item.id}
        </option>
      ))}
      {stray ? (
        <option value={structureRef}>{`${structureRef} (inválido)`}</option>
      ) : null}
    </CFormSelect>
  );
}

export interface ErrorCardProps extends DefinitionsTabProps {
  readonly error: ErrorDeclaration;
}

/** Um erro do processo: nome, código, dados que leva e documentação. */
export function ErrorCard({
  error,
  declarations,
  graph,
  issues,
  editor,
  readOnly,
}: Readonly<ErrorCardProps>) {
  const headingId = useId();
  const nameId = useId();
  const codeId = useId();
  const codeHelpId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);

  function update(
    change: (current: ErrorDeclaration) => ErrorDeclaration,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key: typing === undefined ? undefined : `error:${error.id}:${typing}`,
      update: (current) =>
        changeError({ declarations: current, id: error.id, change }),
    });
  }

  function remove() {
    const usage = errorUsage({ graph, declarations, errorId: error.id });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) => removeError({ declarations: current, id: error.id }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h3
        id={headingId}
        className="h6"
      >{`Erro ${error.name || 'sem nome'}`}</h3>
      <CFormInput
        id={nameId}
        label="Nome"
        size="sm"
        className="mb-2"
        maxLength={NAME_LIMIT}
        disabled={readOnly}
        value={error.name}
        onChange={(event) => {
          const name = event.target.value;
          update((current) => ({ ...current, name }), 'name');
        }}
      />
      <CFormInput
        id={codeId}
        label="Código"
        size="sm"
        className="font-monospace"
        maxLength={CODE_LIMIT}
        aria-describedby={codeHelpId}
        disabled={readOnly}
        value={error.errorCode ?? ''}
        onChange={(event) => {
          const errorCode = event.target.value || undefined;
          update((current) => ({ ...current, errorCode }), 'errorCode');
        }}
      />
      <div id={codeHelpId} className="form-text mb-2">
        É pelo código que a borda captura o erro. O Fim que lança o erro exige o
        código.
      </div>
      <StructureSelect
        error={error}
        items={declarations.itemDefinitions}
        readOnly={readOnly}
        onChange={(structureRef) =>
          update((current) => ({ ...current, structureRef }))
        }
      />
      <DocumentationField
        element={error}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={declarationIssues(issues, error.id)} />
      {refusal === null ? null : (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      )}
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o erro ${error.name || 'sem nome'}`}
          onClick={remove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
          Remover erro
        </CButton>
      )}
    </section>
  );
}
