# ADR 0016: React Flow no editor de processos

- **Status**: Aceito
- **Data**: 2026-11-23

## Contexto

O backoffice ganha um editor visual de processos (`/processos`): blocos de eventos (Início, Aguardar evento, Temporizador, Evento de exceção e Fim), de atividades (Etapa, Tarefa humana, Aprovação, Tarefa automatizada, Para cada, Enviar mensagem e Subprocesso), de desvios (Decisão exclusiva, Convergência de alternativas, Decisão inclusiva, Junção inclusiva, Abertura paralela, Sincronização paralela e Laço) e de Anotação, ligados por conexões direcionais num canvas com zoom, navegação, seleção, desfazer e refazer. Construir do zero o canvas, o arraste com zoom, o desenho das conexões e o uso por teclado é muito código, e muitos defeitos de interação que bibliotecas maduras já resolveram. O CoreUI Free ([ADR 0003](./0003-coreui-free-no-backoffice-nextjs.md)) não tem componente de diagrama.

## Decisão

- Usar o **React Flow** (`@xyflow/react`, licença MIT) na versão **13.0.2**, pelo catálogo do pnpm, só no editor de processos (`apps/frontend/backoffice/src/app/(painel)/processos`).
- As regras de edição do processo (o que pode conectar, histórico, ramos e duplicação) ficam em funções puras em `processos/model`, sem importar o React Flow; a validação do grafo é do serviço `process` ([ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)). A biblioteca desenha e emite eventos; trocar a camada visual não reescreve as regras.
- Desfazer e refazer são nossos, por instantâneos do grafo, porque o React Flow não traz o recurso pronto (o exemplo oficial é do plano pago).
- O selo "React Flow" fica visível no canvas. A licença MIT permite tirá-lo, mas a documentação do React Flow associa a remoção à assinatura do plano Pro.
- As cores do canvas vêm das variáveis de tema do React Flow (`--xy-*`) presas às do CoreUI, em `src/scss/_custom.scss`. A versão 13 tirou a prop `colorMode` e usa `light-dark()`, que o pipeline de CSS do Next converte para seguir a preferência do sistema, e não o tema escolhido no painel.
- Alternativa descartada: implementação própria com SVG e Pointer Events, sem dependência nova, pelo custo de código e de testes de interação.
- Os blocos usam símbolos **inspirados na notação BPMN**: uma forma e um marcador por tipo, na biblioteca, no seletor de bloco e no canvas. A legenda com o nome do elemento equivalente em BPMN aparece na biblioteca, no seletor e no painel de propriedades do bloco selecionado, onde ela segue a configuração do bloco (o gatilho, a interrupção e o processo chamado). A busca de tipos de bloco casa o começo das palavras do nome, da dica, do nome em BPMN e dos termos de quem conhece a notação. O que não tem par exato aparece como próprio da plataforma, com o elemento mais próximo: o Laço, a Aprovação e o Evento de exceção por erro que não interrompe a atividade, porque no BPMN o evento de borda de erro sempre interrompe. A conexão do caminho padrão de um desvio leva a barra diagonal do BPMN no começo da linha, no editor e no diagrama da execução.
- **O diagrama imprime em folhas**, pelo navegador e sem biblioteca nova (`processos/print/`): o desenho é dividido pelo papel, pela orientação e pela escala, cada folha é uma cópia parada do React Flow, e a ligação que passa para outra folha leva o Off-Page Connector do BPMN nas duas, com a mesma letra e o número da outra. Nada disso é gravado no documento.
- A notação fica em funções puras de `processos/model` (`block-notation`), sem importar o React Flow. Os símbolos são formas em CSS e ícones do CoreUI, sem biblioteca nova.
- A notação é a camada visual dos tipos de nó do catálogo do serviço `process`: tipo novo no catálogo ganha a notação dele. O editor não importa nem exporta XML BPMN, e o grafo do produto continua sendo o contrato ([ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)).
- Alternativas descartadas para a notação: `bpmn-js` (a licença do bpmn.io exige manter a marca d'água dele no diagrama) e `bpmn-moddle` (lê e grava XML BPMN, e só faz sentido se importar e exportar virar requisito).

## Consequências

- **Ganhos**: canvas, zoom, minimapa, arraste, pontos de conexão, reconexão e navegação por teclado prontos, com os textos de acessibilidade traduzidos para PT-BR (`ariaLabelConfig`). Quem conhece BPMN acha e reconhece os blocos pelo símbolo e pelo nome.
- **Custos**: 20 pacotes transitivos (entre eles `zustand` e `d3`), carregados só na rota `/processos`. Os testes no jsdom precisam dos mocks do guia de testes do React Flow (`processos/react-flow-test-setup.ts`); arraste e conexão reais ficam no e2e. Tipo de bloco novo precisa também da notação dele (forma, marcador, nome em BPMN e termos de busca).
- **Atenção**: a 13.0.0 saiu em 16/11/2026 e mudou APIs da 12: o `onNodesChange` recebe um `NodeChangeset`, o `useStore` foi dividido e a prop `colorMode` saiu. A maior parte da documentação e dos exemplos ainda descreve a 12, então o código segue os tipos instalados. Se aparecer defeito bloqueante, a saída é fixar a 12.12.1 e registrar a mudança num ADR novo.
- **Gatilho de revisão**: defeito bloqueante na 13, necessidade de recurso exclusivo do plano Pro, ou um segundo editor visual no painel, o que pede promover o editor para `src/shared`; para a notação, importar ou exportar BPMN virar requisito.
