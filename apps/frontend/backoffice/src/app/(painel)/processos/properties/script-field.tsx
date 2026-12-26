import { CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { fieldKeys } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';

import { fieldLabel } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import { CEL_SCRIPT_FORMAT } from '../model/script-blocks';
import type { ProcessNode } from '../process-graph';
import { blockIssue } from './block-issue';
import type { Update } from './field-controls';

/** Os problemas do script, na ordem em que a tela os mostra. */
const SCRIPT_ISSUES = [
  'unsupported-script-format',
  'missing-script',
  'invalid-script',
  'script-result-missing',
  'script-result-unknown',
] as const;

const SAMPLE_KEY = 'total';

/** O mapa que o script precisa devolver, com as chaves dos resultados declarados. */
function expectedMap(fields: readonly StepField[]): string {
  const keys = [...fieldKeys(fields).values()];
  const entries = (keys.length === 0 ? [SAMPLE_KEY] : keys).map(
    (key) => `"${key}": …`,
  );
  return `{${entries.join(', ')}}`;
}

export interface ScriptFieldProps {
  readonly node: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly update: Update;
}

/**
 * O script do bloco: uma expressão CEL que devolve o mapa dos resultados. Os problemas que a validação aponta nele
 * aparecem logo abaixo, e o texto longo demais não é cortado, para a pessoa escolher o que tirar.
 */
export function ScriptField({
  node,
  issues,
  update,
}: Readonly<ScriptFieldProps>) {
  const id = useId();
  const helpId = useId();
  const problemsId = useId();
  const problems = SCRIPT_ISSUES.map((code) =>
    blockIssue({ issues, code, nodeId: node.id }),
  ).filter((issue) => issue !== undefined);
  const failed = problems.some(({ severity }) => severity === 'error');
  return (
    <div className="mb-3">
      <CFormTextarea
        id={id}
        label={fieldLabel({ kind: 'script-task', field: 'script' })}
        className="font-monospace"
        rows={6}
        required
        spellCheck={false}
        autoCapitalize="none"
        placeholder={'{"total": etapas.pedido.valor * 1.1}'}
        aria-describedby={
          problems.length === 0 ? helpId : `${helpId} ${problemsId}`
        }
        invalid={failed}
        value={node.data.script ?? ''}
        onChange={({ target }) =>
          update({
            script: target.value === '' ? undefined : target.value,
            scriptFormat: CEL_SCRIPT_FORMAT,
          })
        }
      />
      <div id={helpId} className="form-text">
        Uma expressão CEL, como as das condições, que devolve todos os
        resultados: <code>{expectedMap(node.data.fields ?? [])}</code>. Para
        usar um cálculo mais de uma vez, dê um nome a ele com{' '}
        <code>cel.bind(nome, valor, expressão)</code>.
      </div>
      {problems.length === 0 ? null : (
        <ul id={problemsId} className="list-unstyled small mb-0">
          {problems.map(({ key, message, severity }) => (
            <li
              key={key}
              className={
                severity === 'error' ? 'invalid-feedback d-block' : 'form-text'
              }
            >
              {message}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
