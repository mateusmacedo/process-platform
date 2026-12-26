import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import type { SchemaOmission } from '@/shared/api/schema-conversion-contract';
import { CheckField } from '@/shared/ui/check-field';

import { fieldsOf } from '../model/structure-fields';
import type { ImportedStructure } from './imported-structure';
import { StructureOutline } from './structure-outline';
import type { ConvertedSchema } from './use-schema-conversion';

interface OmissionListProps {
  readonly omissions: readonly SchemaOmission[];
}

/** O que ficou de fora, com o caminho no arquivo e o motivo que o serviço escreveu. */
function OmissionList({ omissions }: Readonly<OmissionListProps>) {
  const titleId = useId();
  if (omissions.length === 0) {
    return <p className="small mb-2">Tudo o que o arquivo traz coube.</p>;
  }
  return (
    <>
      <p id={titleId} className="small fw-semibold mb-1">
        O que não coube
      </p>
      <ul aria-labelledby={titleId} className="small mb-2">
        {omissions.map(({ code, path, message }) => (
          <li key={`${code}:${path}:${message}`}>
            <code>{path === '' ? 'raiz do arquivo' : path}</code>
            {`: ${message}`}
          </li>
        ))}
      </ul>
    </>
  );
}

export interface ImportPreviewProps {
  readonly converted: ConvertedSchema;
  /** O item já tem uma estrutura, que a do arquivo troca. */
  readonly replaces: boolean;
  /** O item já tem um texto de documentação. */
  readonly documented: boolean;
  readonly onUse: (imported: ImportedStructure) => void;
}

/** O que o arquivo vai pôr no item e o que não coube, antes de a pessoa aceitar. */
export function ImportPreview({
  converted,
  replaces,
  documented,
  onUse,
}: Readonly<ImportPreviewProps>) {
  const { structure, collection, description, omissions } = converted;
  const describeId = useId();
  const [describes, setDescribes] = useState(!documented);
  const fields = fieldsOf(structure);

  function accept() {
    const documentation =
      describes && description !== null ? description : undefined;
    onUse({ structure, collection, documentation });
  }

  return (
    <>
      {fields.length === 0 ? (
        <p className="small mb-2">
          Nenhum campo do arquivo coube na estrutura.
        </p>
      ) : (
        <>
          <p className="small mb-1">
            {collection
              ? 'É uma coleção: a raiz do arquivo é uma lista, e o item guarda vários valores.'
              : 'Não é uma coleção: o item guarda um valor só.'}
          </p>
          <p className="small fw-semibold mb-1">Estrutura que vai entrar</p>
          <StructureOutline label="Estrutura que vai entrar" fields={fields} />
        </>
      )}
      <OmissionList omissions={omissions} />
      {description === null || fields.length === 0 ? null : (
        <CheckField
          id={describeId}
          className="mb-2"
          label={`Usar a descrição do arquivo como documentação: "${description}"`}
          checked={describes}
          onChange={setDescribes}
        />
      )}
      {replaces && fields.length > 0 ? (
        <p className="small fw-semibold mb-2">
          Este item já tem uma estrutura: ela será trocada inteira pela do
          arquivo.
        </p>
      ) : null}
      {fields.length === 0 ? null : (
        <CButton color="primary" size="sm" className="mb-2" onClick={accept}>
          Usar esta estrutura
        </CButton>
      )}
    </>
  );
}
