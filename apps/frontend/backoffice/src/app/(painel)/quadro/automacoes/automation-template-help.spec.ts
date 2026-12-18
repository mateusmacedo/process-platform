import { fakeTemplate } from '@/shared/api/automation-api-fake';
import { TRIGGER_EVENTS, templateHelpText } from './automation-draft';

describe('templateHelpText', () => {
  it('acrescenta a dica de um por nível ao modelo do pai', () => {
    const text = templateHelpText(
      fakeTemplate({
        key: 'parentFollowsChildren',
        description: 'Move o pai.',
      }),
    );

    expect(text.startsWith('Move o pai. ')).toBe(true);
    expect(text).toContain('Um por nível da hierarquia');
  });

  it('mostra só a descrição do serviço quando o modelo não tem dica', () => {
    expect(
      templateHelpText(
        fakeTemplate({ key: 'childInherits', description: 'Herda do pai.' }),
      ),
    ).toBe('Herda do pai.');
  });
});

describe('TRIGGER_EVENTS', () => {
  it('oferece o gatilho de cartão arquivado', () => {
    expect(TRIGGER_EVENTS).toContainEqual({
      type: 'card.archived',
      label: 'Cartão arquivado',
    });
  });
});
