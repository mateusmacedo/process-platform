import { fireEvent, screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import type { BlockData } from '../model/blocks';
import type { IssueSeverity, ProcessIssue } from '../model/issues';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const NODE_ID = 'conta';

const total: StepField = {
  id: 'f-total',
  label: 'Total',
  type: 'number',
  required: false,
};

const dueDate: StepField = {
  id: 'f-prazo',
  label: 'Prazo final',
  type: 'date',
  required: false,
};

interface RenderScriptParams {
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
}

function renderScript({ data, issues }: Readonly<RenderScriptParams> = {}) {
  return renderBlock({
    graph: {
      nodes: [block({ id: NODE_ID, type: 'script-task', data })],
      edges: [],
    },
    nodeId: NODE_ID,
    issues,
  });
}

function issueOf(code: string, severity: IssueSeverity): ProcessIssue {
  return {
    key: `${code}:${NODE_ID}`,
    nodeId: NODE_ID,
    severity,
    message: `problema ${code}`,
  };
}

function area(): HTMLTextAreaElement {
  return screen.getByLabelText<HTMLTextAreaElement>('Script');
}

function describedBy(): string {
  const ids = area().getAttribute('aria-describedby') ?? '';
  return ids
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent)
    .join(' ');
}

describe('ScriptField', () => {
  it('grava o script com o formato que a plataforma executa', () => {
    const commands = renderScript({ data: { scriptFormat: 'text/python' } });
    const script = '{\n  "total": 10.0\n}';

    fireEvent.change(area(), { target: { value: script } });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: NODE_ID,
      patch: { script, scriptFormat: 'text/x-cel' },
    });
  });

  it('tira o script do bloco quando a pessoa apaga o texto', () => {
    const commands = renderScript({ data: { script: '{}' } });

    fireEvent.change(area(), { target: { value: '' } });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: NODE_ID,
      patch: { script: undefined, scriptFormat: 'text/x-cel' },
    });
  });

  it('mostra o mapa que o script devolve, com as chaves dos resultados', () => {
    renderScript({ data: { fields: [total, dueDate] } });

    expect(describedBy()).toContain('{"total": …, "prazo_final": …}');
  });

  it('dá um exemplo de mapa enquanto não há resultado declarado', () => {
    renderScript();

    expect(describedBy()).toContain('{"total": …}');
    expect(area().getAttribute('aria-invalid')).not.toBe('true');
  });

  it('mostra embaixo do script todos os problemas dele, na ordem', () => {
    renderScript({
      issues: [
        issueOf('script-result-unknown', 'error'),
        issueOf('invalid-script', 'error'),
        issueOf('script-without-results', 'error'),
      ],
    });

    expect(area().className).toContain('is-invalid');
    expect(describedBy()).toMatch(
      /problema invalid-script\s*problema script-result-unknown$/,
    );
  });

  it('mostra o aviso sem marcar o script como errado', () => {
    renderScript({ issues: [issueOf('invalid-script', 'warning')] });

    expect(area().className).not.toContain('is-invalid');
    expect(describedBy()).toContain('problema invalid-script');
  });

  it('pede os resultados antes do script e oferece os dados das etapas anteriores', () => {
    renderScript();
    const results = screen.getByRole('group', { name: 'Resultados do script' });

    expect(
      results.compareDocumentPosition(area()) &
        Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(screen.getByText('Dados disponíveis')).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Adicionar evento de borda' }),
    ).toBeTruthy();
  });
});
