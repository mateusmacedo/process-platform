import { render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  PROCESS_PERMISSION_NAMES,
  panelApiOf,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import {
  DESCRIBE_RULE,
  ruleDocument,
} from './assisted-rule/assisted-rule-test-kit';
import { panelNodeTypes } from './block-catalog-test-kit';
import { sampleProcess } from './model/sample-process';
import { ProcessWorkspace } from './process-workspace';
import { mockReactFlow } from './react-flow-test-setup';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

const ADDRESS = '/processos?processo=p-compras&etapa=alcada&ajuste=1&versao=3';
const NOTICE = 'Ajuste pedido a partir de uma explicação';

interface Opening {
  readonly address?: string;
  readonly permissions?: readonly string[];
}

async function open({
  address = ADDRESS,
  permissions = PROCESS_PERMISSION_NAMES,
}: Opening = {}) {
  const processes = fakeProcessApi([
    { id: 'p-outro', name: 'Outro', document: ruleDocument() },
    {
      id: 'p-compras',
      name: 'Compras',
      document: ruleDocument(),
      versions: [{}, {}, {}],
    },
  ]);
  processes.setNodeTypes(panelNodeTypes());
  const assistance = createFakeAssistanceApi();
  assistance.enable('w-1');
  const requestSuggestion = vi.spyOn(assistance, 'requestSuggestion');
  window.history.replaceState(null, '', address);
  render(
    <SessionProvider value={testSession('w-1', permissions)}>
      <PanelApiProvider value={{ ...panelApiOf(processes), assistance }}>
        <SwitchGuardProvider>
          <ProcessWorkspace
            sample={sampleProcess}
            activeStore={{ load: () => null, save: () => undefined }}
          />
        </SwitchGuardProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  await screen.findByLabelText('Canvas do processo');
  return { requestSuggestion };
}

function openedName() {
  const select = screen.getByLabelText('Processo') as HTMLSelectElement;
  return select.selectedOptions[0]?.textContent;
}

describe('ProcessWorkspace: propor ajuste a partir da explicação', () => {
  it('abre o processo no bloco pedido, com o aviso e a ação de regra', async () => {
    await open();

    const notice = await screen.findByRole('note', { name: NOTICE });
    expect(notice.textContent).toContain('Alçada');
    expect(notice.textContent).toContain('versão 3');
    expect(openedName()).toContain('Compras');
    expect(
      await screen.findAllByRole('button', { name: DESCRIBE_RULE }),
    ).not.toHaveLength(0);
  });

  it('não pede nada ao modelo sem a pessoa escrever e enviar', async () => {
    const { requestSuggestion } = await open();

    await screen.findByRole('note', { name: NOTICE });

    expect(requestSuggestion).not.toHaveBeenCalled();
  });

  it('com o bloco fora do rascunho, diz que a etapa mudou desde a versão', async () => {
    await open({ address: ADDRESS.replace('etapa=alcada', 'etapa=sumiu') });

    expect(
      (await screen.findByRole('note', { name: NOTICE })).textContent,
    ).toContain('A etapa mudou desde a versão 3');
    expect(screen.queryByRole('button', { name: DESCRIBE_RULE })).toBeNull();
  });

  it('sem processes:update, abre o processo sem o aviso nem a ação', async () => {
    await open({ permissions: ['processes:read'] });

    expect(openedName()).toContain('Compras');
    expect(screen.queryByRole('note', { name: NOTICE })).toBeNull();
    expect(screen.queryByRole('button', { name: DESCRIBE_RULE })).toBeNull();
  });
});
