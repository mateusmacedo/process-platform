import { usesLimitIssues } from '../model/collaboration-issues';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import type { CollaborationPartProps } from './collaboration-change';
import { DocumentationField } from './documentation-field';
import { OptionalNameField } from './optional-name-field';

/** O nome e a documentação da conversa inteira, com os problemas que não são de um participante nem de um fluxo. */
export function CollaborationDetails({
  collaboration,
  issues,
  readOnly,
  onChange,
}: Readonly<CollaborationPartProps>) {
  return (
    <>
      <IssueList
        issues={[
          ...usesLimitIssues(issues),
          ...declarationIssues(issues, collaboration.id),
        ]}
      />
      <OptionalNameField
        label="Nome da colaboração"
        value={collaboration.name}
        readOnly={readOnly}
        onChange={(name) =>
          onChange({
            key: 'name',
            update: (current) => ({ ...current, name }),
          })
        }
      />
      <DocumentationField
        element={collaboration}
        readOnly={readOnly}
        onUpdate={(change) =>
          onChange({ key: 'documentation', update: change })
        }
      />
    </>
  );
}
