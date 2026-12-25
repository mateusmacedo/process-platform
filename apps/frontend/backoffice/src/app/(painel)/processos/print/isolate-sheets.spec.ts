import { isolateSheets } from './isolate-sheets';

function addToBody(className: string): HTMLElement {
  const element = document.createElement('div');
  element.className = className;
  document.body.append(element);
  return element;
}

describe('isolateSheets', () => {
  afterEach(() => {
    document.body.replaceChildren();
    document.body.removeAttribute('class');
    document.body.removeAttribute('style');
  });

  it('tira do papel tudo o que está ao lado das folhas e solta a rolagem', () => {
    const panel = addToBody('wrapper d-flex');
    const dialog = addToBody('modal');
    const sheets = addToBody('process-print');

    isolateSheets(sheets);

    expect(panel.className).toBe('wrapper d-flex d-print-none');
    expect(dialog.className).toBe('modal d-print-none');
    expect(sheets.className).toBe('process-print');
    expect(document.body.className).toBe('overflow-visible');
  });

  it('devolve a página como estava, sem mexer no estilo que a janela escreveu', () => {
    const panel = addToBody('wrapper d-flex');
    const sidebar = addToBody('sidebar d-print-none');
    const sheets = addToBody('process-print');
    document.body.style.overflow = 'hidden';

    const restore = isolateSheets(sheets);
    restore();

    expect(panel.className).toBe('wrapper d-flex');
    expect(sidebar.className).toBe('sidebar d-print-none');
    expect(document.body.className).toBe('');
    expect(document.body.style.overflow).toBe('hidden');
  });
});
