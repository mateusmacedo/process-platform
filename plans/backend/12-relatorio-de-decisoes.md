# Entrega 12: relatório de decisões

Relatório da entrega 12, aberto em 22/12/2026, às 19:13, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. Cada escolha fica registrada aqui no momento em que é feita. O progresso de cada passo fica no [plano da entrega](./12-formularios-dinamicos.md).

## Decididas pelo mantenedor nesta sessão

O pedido partiu de uma conversa do Modo IA do Google sobre formulários dinâmicos, com as escolhas do mantenedor: React, construtor de arrastar e soltar para administradores, campos condicionais, arquivos, campos repetíveis e validação por API. O assistente apresentou sete decisões, cada uma com a recomendação e a alternativa, e o mantenedor respondeu "pode começar, em worktree propria como vem sendo feito em outras entregas; tambem deve seguir os ritos do projeto com issues e milestones para dividir e progredir sem acumular tudo em uma entrega causando perda de contexto na sessão" (22/12 19:09). As seis primeiras valem para a entrega inteira.

| Quando      | Questão                     | Escolha                                                                                                                                                                                                                                                                                                                                |
| ----------- | --------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 22/12 19:09 | Onde o formulário mora      | Na etapa do processo, versionado e publicado com ele. Ficaram de fora o catálogo de formulários reutilizáveis e o formulário avulso, respondido fora de um processo                                                                                                                                                                    |
| 22/12 19:09 | Regra de exibição (parte 2) | CEL, montada por menus e avaliada no painel e no backend, com revisão do ADR 0019 e a adoção de `@bufbuild/cel`. Ficou de fora o `json-logic-js`, que seria uma segunda linguagem                                                                                                                                                      |
| 22/12 19:09 | Campo repetível (parte 3)   | Grupo com subcampos, um nível só, com teto de linhas e revisão do ADR 0041. Ficou de fora manter só a lista simples                                                                                                                                                                                                                    |
| 22/12 19:09 | Arquivos (parte 4)          | Pelo BFF, até 500 KB, como no ADR 0036, num bucket do `task`. Ficou de fora a URL pré-assinada, que pede um ADR novo                                                                                                                                                                                                                   |
| 22/12 19:09 | Validação por API (parte 5) | O campo aponta para uma conexão do workspace, e o `activity-worker` faz a chamada, com medição antes do ADR. Ficou de fora o endereço livre no formulário (SSRF)                                                                                                                                                                       |
| 22/12 19:09 | Bibliotecas do construtor   | O arraste que o painel já tem, com botões de mover para o teclado, sem React Hook Form nem Zod. Ficou de fora o `@dnd-kit/react` 0.5.4                                                                                                                                                                                                 |
| 22/12 19:09 | Como dividir                | Muda a recomendação (uma entrega com cinco fatias): o trabalho é dividido em issues e milestones, sem acumular tudo numa entrega só. O assistente leu errado, e a correção é a linha de 22:50                                                                                                                                          |
| 22/12 22:43 | Até onde levar a entrega    | Commits, push, PR em rascunho, análise do Sonar com as correções e PR marcado como pronto. O merge fica com o mantenedor. As três falhas do e2e sem causa identificada foram informadas na pergunta e aceitas como estão                                                                                                               |
| 22/12 22:50 | Milestone da entrega        | Uma só para o recurso inteiro, e não uma por issue. As que foram criadas a mais são apagadas, sem mudar o histórico, as metas nem os indicadores do Project                                                                                                                                                                            |
| 22/12 22:50 | Até onde levar a entrega    | Muda a linha de 22:43. Meta que o mantenedor gravou na sessão: "seguir ate finalizar a entrega todas issues na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto; não deve interromper mais a entrega". O assistente entende que o merge das partes desta entrega está autorizado; force push, não |

## Escolhidas pelo assistente

### Início (22/12 19:10): uma entrega por fatia (desfeita às 22:50)

Escolha errada, corrigida pelo mantenedor. O que vale é a opção 1, na entrada "Correção da divisão em entregas", no fim deste relatório. O texto abaixo fica como registro do que foi decidido na hora.

- **Questão**: como aplicar "issues e milestones para dividir e progredir sem acumular tudo em uma entrega".
- **Opções**: 1) uma milestone "12 Formulários dinâmicos" com cinco sub-issues: ganha um lugar só para acompanhar; perde, porque a entrega fica aberta por semanas, com um plano e um relatório só, e é o acúmulo que o pedido recusa. 2) cinco entregas, 12 a 16, cada uma com milestone, issue, plano, relatório, worktree, branch e PR próprios, ligadas por "bloqueada por": ganha sessões curtas e retomada pelo arquivo; perde um pouco de tempo com o rito repetido.
- **Escolhida**: 2. Milestones 17 a 21 e issues [#112](https://github.com/mateusmacedo/process-platform/issues/112) a [#116](https://github.com/mateusmacedo/process-platform/issues/116).
- **Por quê**: o pedido fala em "milestones", no plural, e a rule `github-tracking` define a milestone como a entrega do roadmap.
- **Fonte**: mensagem do mantenedor de 22/12 19:09; `.agents/rules/github-tracking.md`.

### Início (22/12 19:10): prazos, prioridades e estimativas

- **Questão**: os campos que a issue exige e que o mantenedor não informou.
- **Opções**: 1) deixar sem prazo: não promete nada; a rule pede o prazo planejado na milestone aberta. 2) prazos pelo ritmo das entregas anteriores.
- **Escolhida**: 2. Prazos em 24/12, 27/12, 30/12, 02/01 e 05/01; estimativa 8 para a 12 e 13 para as demais; prioridade P1 para a 12, que libera as outras, e P2 para as demais.
- **Por quê**: as entregas 04 a 11 levaram de um a três dias cada e usaram estimativas de 8 e 13. A 12 mexe só no painel; as outras cruzam contratos, três serviços e o painel. Os prazos são revistos quando cada entrega fechar.
- **Fonte**: Project 6 (campos `Start date`, `Target date` e `Estimate` das issues #3 a #14), lido às 19:09.

### Início (22/12 19:11): as entregas 13 a 16 já nascem com plano

- **Questão**: quando escrever os planos das entregas seguintes.
- **Opções**: 1) só na sessão de cada uma: menos texto agora; perde o levantamento já feito (ADRs a rever, lugares que repetem o tipo de campo, versões das bibliotecas). 2) escrever agora o plano curto de cada uma, com o que foi decidido, o que foi levantado e o levantamento a refazer no primeiro passo.
- **Escolhida**: 2.
- **Por quê**: o motivo do pedido é não perder contexto entre sessões, e o índice do programa manda retomar pelos planos.
- **Fonte**: `plans/backend/README.md`, seção "Como retomar numa sessão nova".

### 12.1 (22/12 19:12): como levantar o código antes do desenho

- **Questão**: quem mapeia o editor, o preenchimento da tarefa e os testes.
- **Opções**: 1) ler tudo no contexto principal: ganha detalhe; perde contexto, porque são dezenas de arquivos. 2) três leitores em paralelo, somente leitura, com um crítico que confere as afirmações no código.
- **Escolhida**: 2.
- **Por quê**: respeita o teto de três agentes da rule `agent-orchestration` e guarda o contexto principal para o desenho e a integração.
- **Fonte**: `.agents/rules/agent-orchestration.md`.

### 12.1 (22/12 19:29): trabalho em paralelo com a sessão da observabilidade

- **Questão**: outra sessão do mantenedor vai trabalhar neste repositório ao mesmo tempo (traces e logs com OpenTelemetry) e propôs cinco pontos para não colidir: o índice dos planos, a numeração dos ADRs, o Floci, a trava de validação e os lockfiles.
- **Opções**: 1) cada sessão com a própria trava, no scratchpad dela, como diz a rule `agent-orchestration`: segue a letra da rule; perde, porque uma sessão não vê a validação da outra e as duas podem rodar ao mesmo tempo. 2) uma trava comum em `/tmp/claude-1000/process-platform-validation.lock`, sempre com o `heavy-run` no limite padrão.
- **Escolhida**: 2, com os outros quatro pontos aceitos. A 12 não prevê ADR, então o 0051 fica para a outra sessão; quem for usar o Floci avisa antes e depois; quem integrar por último refaz o rebase e os lockfiles.
- **Por quê**: a rule quer uma validação pesada por vez na máquina, e só a trava comum garante isso entre sessões. É uma divergência da letra da rule, aceita só enquanto as duas sessões correm juntas.
- **Fonte**: mensagem da outra sessão, 22/12 19:27; `.agents/rules/agent-orchestration.md`.

### 12.2 (22/12 19:33): onde a edição dos campos acontece

- **Questão**: o que acontece com a lista de campos que o painel de propriedades tem hoje.
- **Opções**: 1) manter a lista editável e acrescentar o construtor: nenhum teste muda; perde, porque sobram dois lugares para a mesma edição, com código repetido, e a lista continuaria editável para quem só lê. 2) a lista vira um resumo (nome, tipo, obrigatório e problema de cada campo) com o botão "Abrir o construtor".
- **Escolhida**: 2.
- **Por quê**: um lugar só para editar, e o critério de somente leitura da issue passa a valer. Os testes que usam a lista (14 declarações positivas em 4 specs e 5 testes de e2e em 4 specs) mudam porque o controle mudou de lugar, e não para passar; as 2 declarações negativas de `block-properties-tasks.spec.tsx` são ajustadas, porque procuram o botão "Adicionar campo" e passariam sem testar nada.
- **Fonte**: retorno do crítico do levantamento; issue #112.

### 12.2 (22/12 19:33): onde a janela do construtor mora

- **Questão**: que componente guarda o estado de aberto do construtor.
- **Opções**: 1) o próprio painel de propriedades: menos ligação; perde, porque o painel desmonta quando a seleção muda, e desfazer além da edição dos campos muda a seleção. 2) os diálogos do editor (`EditorDialogs`), pelo id do bloco: o construtor continua aberto ao desfazer e fecha sozinho se o bloco sair do desenho.
- **Escolhida**: 2, numa janela que ocupa a tela inteira.
- **Por quê**: o `EditorLayout`, que usa esses diálogos, também é quem liga os atalhos do teclado, que precisam saber se o construtor está aberto.
- **Fonte**: `properties-panel.tsx:87-98`, `editor-dialogs.tsx`, `process-editor.tsx:145-155`; retorno do crítico.

### 12.2 (22/12 19:34): atalhos do editor com o construtor aberto

- **Questão**: os atalhos ouvem o documento inteiro e atravessam a janela. Com o foco perdido, Delete apagaria o bloco.
- **Opções**: 1) suspender todos: simples; perde o Ctrl+Z para desfazer uma remoção no construtor. 2) deixar só desfazer e refazer, com os botões na janela, e suspender apagar, copiar, colar e duplicar. 3) olhar a classe `modal-open` do `body`: cobre também a simulação; depende de um detalhe do CoreUI e muda o que não foi pedido.
- **Escolhida**: 2. O foco é devolvido a um controle do construtor depois de mover ou remover um campo.
- **Por quê**: o critério de aceite pede o desfazer, e a barra do editor fica coberta pela janela. A travessia dos atalhos na simulação já existia e fica como achado para o mantenedor.
- **Fonte**: `use-editor-shortcuts.ts:28-39,73-95`; retorno do crítico.

### 12.2 (22/12 19:34): mover pelo teclado

- **Questão**: como reordenar sem mouse.
- **Opções**: 1) pegar e soltar com setas e Esc, como no quadro: um padrão já conhecido; perde, porque a janela do CoreUI fecha com Esc e cancelar o movimento fecharia o construtor. 2) botões "Subir o campo X" e "Descer o campo X", como nos campos do tipo de cartão.
- **Escolhida**: 2, com o foco mantido no campo movido e o resultado anunciado ao leitor de tela.
- **Por quê**: é o que o mantenedor aprovou ("botões de mover para o teclado"), e o precedente já existe no painel.
- **Fonte**: `quadro/dialogs/card-type-field-row.tsx:43-61`; `CModal` do CoreUI 5.13.1 (o Esc é ouvido no documento).

### 12.2 (22/12 19:35): a chave do campo quando a ordem muda

- **Questão**: a ordem decide a chave pela qual as expressões leem o campo: com nomes que sugerem a mesma chave, o segundo ganha `_2`. Mover, inserir no meio ou remover pode trocar, sem aviso, o campo que uma expressão lê.
- **Opções**: 1) aceitar: nada a fazer; perde, porque a expressão passa a ler outro campo sem erro nenhum. 2) só avisar: a pessoa decide; perde, porque ela teria de achar e corrigir cada expressão. 3) gravar a chave anterior nos campos em que ela mudaria, numa passada só: resolve o caso comum; o crítico achou um contraexemplo com quatro nomes em que duas chaves ainda se trocam. 4) o mesmo, em sequência, recalculando a cada campo: nenhuma chave de campo com nome muda.
- **Escolhida**: 4, em mover, inserir e remover. O campo sem nome fica de fora.
- **Por quê**: a chave é o contrato das expressões, e só a opção 4 a garante. O campo sem nome não pode ser publicado e tem a chave pela posição ("campo_3"): gravá-la deixaria essa chave no campo depois que ele ganhasse nome.
- **Fonte**: `shared/process/field-keys.ts:29-45`; contraexemplo do crítico ("Ação", "Acao", "Acao?", "Ação 2").

### 12.2 (22/12 19:35): comando para criar o campo

- **Questão**: a paleta cria um campo de um tipo, numa posição, e o seleciona; o `addStepField` só cria texto no fim e não devolve o id.
- **Opções**: 1) comando novo ao lado do antigo: não mexe no que existe; o antigo ficaria sem uso. 2) `insertStepField({ nodeId, type, index })`, que devolve o id, no lugar do `addStepField`.
- **Escolhida**: 2. O id é gerado antes da mudança de estado.
- **Por quê**: em desenvolvimento, o React roda duas vezes a função que muda o estado; um id gerado dentro dela não bateria com o do campo inserido.
- **Fonte**: `model/step-fields.ts:177-195`, `step-field-commands.ts`; retorno do crítico.

### 12.2 (22/12 19:36): o que a prévia mostra

- **Questão**: o que fazer com campo incompleto (sem nome, lista de opções vazia, lista de valores sem tipo dos itens).
- **Opções**: 1) mostrar com um nome de reserva: a pessoa vê todos os campos; perde, porque a tarefa de verdade não os mostra. 2) usar `parseFields`, que tira os mesmos campos que o compilador do processo tira, e listar à parte os que ficam de fora.
- **Escolhida**: 2, com o `TaskFieldInput` que a tarefa usa. O valor inicial é uma expressão e o painel não a calcula: a prévia começa vazia e diz quais campos começam com valor calculado.
- **Por quê**: a prévia vale pelo que a pessoa vai ver na tarefa.
- **Fonte**: `shared/process/field-parsing.ts:68`; `RunCompiler.readable` em `packages/process-graph`; `AGENTS.md` do backoffice (o painel não avalia expressão).

### 12.2 (22/12 19:36): montagem e prévia na mesma janela

- **Questão**: como dividir a tela.
- **Opções**: 1) prévia sempre ao lado: vê-se o resultado na hora; perde espaço, com quatro colunas, e repete o nome de cada campo na tela. 2) as abas "Montagem" (três colunas: tipos, formulário e propriedades do campo) e "Prévia" (só o formulário, como na tarefa) no topo da janela.
- **Escolhida**: 2. Abaixo de `lg`, as colunas ficam uma sob a outra, como no editor.
- **Por quê**: cada modo tem uma tarefa, e a tela continua legível num notebook.
- **Fonte**: `scss/_custom.scss` (`.process-editor__body`); `CTabs` já usado em `administracao/integracoes`.

### 12.2 (22/12 19:37): somente leitura

- **Questão**: sem `processes:update`, o editor de hoje deixa mexer em tudo e só não grava. O construtor segue isso?
- **Opções**: 1) seguir: coerente com o resto do editor; contraria o critério de aceite da issue. 2) o construtor abre só para leitura: sem paleta, sem arraste e sem botões de mover e remover, com os controles desligados e um aviso.
- **Escolhida**: 2, só no construtor.
- **Por quê**: a issue #112, aprovada com o plano, diz que quem só tem `processes:read` vê o formulário e não consegue alterá-lo. O resto do editor fica como está, fora do escopo.
- **Fonte**: issue #112, critérios de aceite; `README.md:224` do backoffice.

### 12.3 (22/12 19:36): o que mora em cada arquivo do modelo

- **Questão**: `model/step-fields.ts` tem 265 linhas, perto do teto de 300 da rule `file-size-limits`, e ganharia mover e inserir.
- **Opções**: 1) crescer o mesmo arquivo: passa do teto. 2) `model/step-field-order.ts`, com inserir, mover e remover (o que muda a lista e precisa preservar as chaves), e `step-fields.ts` com a leitura e a edição de um campo.
- **Escolhida**: 2. Inserir é acrescentar no fim e mover para a posição, então a regra das chaves fica escrita uma vez só.
- **Por quê**: um conceito por arquivo (rule `file-organization`).
- **Fonte**: `.agents/rules/file-size-limits.md`, `.agents/rules/file-organization.md`.

### 12.4 (22/12 19:37): foco e seleção ao incluir um campo

- **Questão**: para onde vai o foco quando a pessoa inclui um campo pelo botão da paleta.
- **Opções**: 1) para o nome do campo novo: dá para nomear na hora; perde, porque quem inclui vários campos pelo teclado teria de voltar à paleta a cada um. 2) fica no botão, o campo novo fica selecionado (as propriedades já aparecem) e o leitor de tela anuncia a posição.
- **Escolhida**: 2. O próximo campo entra depois do selecionado; sem seleção, no fim.
- **Por quê**: o foco não muda sem a pessoa pedir, e incluir em sequência monta o formulário na ordem.
- **Fonte**: critério de aceite do teclado na issue #112.

### 12.5 (22/12 19:41): quem escreve os testes

- **Questão**: os testes unitários (modelo, editor e construtor) e o e2e cobrem três partes que não dividem arquivo.
- **Opções**: 1) tudo no contexto principal: um só estilo; gasta o contexto que a revisão e a conferência no navegador pedem. 2) três agentes com listas exclusivas (modelo e editor; construtor; e2e), cada um rodando só os próprios testes uma vez, pela trava comum.
- **Escolhida**: 2. O README e a conferência no Floci ficam no contexto principal enquanto eles trabalham.
- **Por quê**: respeita o teto de três agentes e a validação única da rule `agent-orchestration`.
- **Fonte**: `.agents/rules/agent-orchestration.md`.

### 12.8 (22/12 19:41): o painel do Floci com o código da worktree

- **Questão**: a conferência no navegador e o e2e usam o painel do Floci, que hoje monta o checkout principal; o state do env `backoffice` está lá, fora do git, e a worktree não tem nenhum.
- **Opções**: 1) aplicar da worktree sem state: tentaria criar de novo o que já existe. 2) como nas GH-39, GH-53 e GH-100: copiar o state do env `backoffice` para a worktree, com cópia de segurança em `/tmp/claude-backups/`, aplicar daqui e devolver o state ao checkout principal no fim.
- **Escolhida**: 2, só com o env `backoffice`, depois de conferir o `plan` e de avisar a outra sessão.
- **Por quê**: é o procedimento já provado no repositório e não mexe nos outros envs.
- **Fonte**: `GH-53-relatorio-de-decisoes.md`, "State do Terraform na worktree"; `GH-100-relatorio-de-decisoes.md:51`.

### 12.8 (22/12 20:01): como conferir a tela e o que ela mostrou

- **Questão 1, o navegador**: opções: 1) um contexto próprio do Playwright, com login real no Cognito do Floci e uma pessoa descartável (`gh112-form@example.test`), como na GH-53: o roteiro se repete e o arraste é o do Chromium; perde a janela visível. 2) o Chrome do mantenedor, que ele liberou às 19:47: janela real; perde, porque troca a sessão dele por uma pessoa de teste. **Escolhida**: 1. A liberação fica para o que o roteiro não alcançar.
- **Resultado**: montar pelos botões, soltar um tipo entre dois campos, arrastar um campo, mover pelo teclado com o foco mantido, desfazer com Ctrl+Z, salvar, recarregar e reabrir na mesma ordem, tudo contra os serviços reais. "Valor (R$)" e "Valor R$" mantiveram as chaves ao mover e ao remover. O Delete com o construtor aberto não apagou bloco.
- **Questão 2, o espaço entre rótulo e campo**: o CoreUI devolve o rótulo e o controle como irmãos, e o espaço da grade entrava entre os dois. Opções: 1) um `div` por propriedade; 2) margens no lugar da grade. **Escolhida**: 1, no construtor; a prévia usa a mesma grade da janela de decisão da tarefa (`gap-2`), para mostrar o que a pessoa vê.
- **Questão 3, "Confira este campo" no tema escuro**: a cor `danger-emphasis` do CoreUI quase some no fundo escuro. Opções: 1) `text-danger`: no tema claro, o contraste do texto pequeno fica abaixo de 4,5:1; 2) ícone vermelho e texto na cor normal; 3) mudar a cor do tema: mexe em telas fora da entrega. **Escolhida**: 2. O problema segue em outras telas e vai ao mantenedor como achado.
- **Questão 4, o nome provisório**: um campo sem nome aparece pela posição ("Campo 6"), e o campo novo podia nascer com o mesmo nome. Opções: 1) deixar, porque o campo sem nome já é apontado; 2) contar também o nome mostrado. **Escolhida**: 2, no `insertStepField`: dois campos com o mesmo nome acessível confundem quem usa leitor de tela.
- **Questão 5, telas estreitas**: a lista de tipos ocupava a primeira tela inteira do celular, e os cartões passavam da borda. **Escolhida**: tipos em duas ou mais colunas quando a tela é estreita, e largura mínima zerada no cartão. Alternativa: pôr o formulário antes dos tipos; perde, porque a ordem do teclado deixaria de seguir a da tela larga.
- **Fonte**: capturas em `/tmp/claude-1000/s/623182053098/scratchpad/visual/` e a saída dos roteiros.
- **Do ambiente, sem relação com a entrega**: o BFF devolveu 502 algumas vezes, com o `process` passando de 10 s para responder na máquina carregada; recarregar resolveu.

### 12.3 (22/12 20:04): a chave do vizinho de um campo sem nome

- **Questão**: o agente dos testes do modelo achou um defeito em `model/step-field-order.ts`: com "Campo 1" e um campo sem nome, subir o sem nome fazia ele tomar a chave `campo_1` (a posição dele) e, na mudança seguinte, a chave `campo_1_2` ficava escrita no "Campo 1" para sempre.
- **Opções**: 1) dar preferência aos campos com nome em `fieldKeys`: resolve também enquanto o campo está sem nome; perde, porque a regra é espelhada no `OfferedStep` da lib `process-graph`, e a entrega não muda o backend. 2) gravar chave no campo sem nome: ela ficaria nele depois de ganhar nome. 3) comparar só os campos que têm nome ou chave escrita: a posição sai da conta, e nada é gravado por causa dela.
- **Escolhida**: 3. Enquanto existe campo sem nome, a chave mostrada no vizinho ainda pode mudar, e o processo não pode ser publicado nesse estado; quando o campo ganha nome ou sai, a chave volta.
- **Por quê**: acaba com a troca gravada sem mexer na regra compartilhada.
- **Teste revisto**: "mantém a chave do campo com nome quando um sem nome passa à frente dele" pedia o que só a opção 1 daria; virou "não grava chave no campo com nome quando um sem nome passa à frente dele". O teste que cobre a troca gravada ficou como estava, e entrou um para o campo sem nome com chave escrita.
- **Fonte**: retorno do agente `testes:modelo-e-editor` (workflow `wf_f096f3c0-1f8`): 202 testes, 200 passando e 2 falhando por este defeito.

### 12.5 e 12.6 (22/12 20:04): decisões dos agentes dos testes

- **Atalhos com o construtor aberto**: testados no `ProcessEditor` montado, num arquivo próprio (`process-editor-form-builder.spec.tsx`), com um teste de controle que mostra as mesmas teclas agindo no canvas. Alternativa: testar o hook isolado; perde a ligação com o botão.
- **Testes negativos do painel** (blocos sem campos): procuram "Abrir o construtor", porque o botão antigo não existe mais e a busca por ele passaria sem testar nada.
- **E2E**: o preparo comum e o caminho publicar, vincular e abrir a decisão ficam em `support/form-builder-screen.ts`; reordenar, prévia e somente leitura partem de um rascunho semeado; a ordem na prévia e na decisão é conferida por `toMatchAriaSnapshot`. Alternativa para o preparo: criar os campos pela tela em cada teste; perde tempo, e quem só lê não conseguiria.
- **Fonte**: retornos dos agentes `testes:modelo-e-editor` e `testes:e2e`.

### 12.5 (22/12 20:18): decisões do agente dos testes do construtor

- **Estado de verdade ou simulado**: o arraste é testado sobre a montagem com comandos simulados, porque o que importa é o índice pedido; ordem, foco, anúncio e desfazer, sobre o `useProcessEditor` real com a janela.
- **Posições no jsdom**, que não tem `DragEvent` nem layout: evento criado à mão e `getBoundingClientRect` simulado pelo índice da linha, como em `process-editor.spec.tsx`.
- **Arquivos**: as propriedades ficam em dois specs (`field-settings.spec.tsx` e `field-settings-data.spec.tsx`); o `use-form-drag.spec.tsx`, com 328 linhas, fica inteiro, por ser um assunto só.
- **Sem cobertura**: dois ramos que só existem para o tipo (`?? ''` na chave e `?? type` no anúncio). A pasta fica com 100% das linhas e 98,3% dos ramos.
- **Ajustes meus sobre o retorno**: a prévia dizia "falta algo neles" também para a lista de valores do "para cada", em que nada falta, e passou a dizer "A tarefa não mostra estes campos, confira cada um"; o kit de testes ganhou o tipo de retorno, porque o `next build` o inclui e recusava o tipo inferido.
- **Fonte**: retorno do agente `testes:construtor`; `pnpm nx test backoffice` em `processos/`: 158 arquivos e 1453 testes verdes; e2e dos cinco specs: 25 verdes.

### 12.9 (22/12 20:36): como revisar a entrega

- **Opções**: 1) um revisor geral. 2) três lentes (correção; acessibilidade e aceite; convenções e Sonar), cada uma seguida de um cético que tenta refutar os achados.
- **Escolhida**: 2, com no máximo três agentes por vez, só leitura.
- **Por quê**: a lente única tende a parar no primeiro tipo de problema, e o cético evita correção de achado que não se sustenta.
- **Fonte**: workflow `wf_b65d0ac0-0ab`.

### 12.9 (22/12 20:36): o nome novo que toma a chave de outro campo

- **Questão**: com "Valor R$" no bloco (chave `valor_r`), incluir um campo acima dele e dar ao novo o nome "Valor (R$)" faz o novo ficar com `valor_r` e o antigo virar `valor_r_2`. A expressão continua válida e passa a ler o campo errado. Antes desta entrega o campo nascia sempre no fim, e isso só acontecia ao renomear um campo mais antigo.
- **Opções**:
  1. Só avisar na tela: a troca acontece do mesmo jeito.
  2. Gravar a chave ao sair do campo de nome: depende da saída, que a janela fechada com Esc pode não disparar, e a gravação precisa entrar no mesmo passo do desfazer.
  3. Resolver no modelo a cada mudança de nome e reconhecer pela aparência a chave dada pelo painel, para recalculá-la na tecla seguinte.
  4. Resolver no modelo a cada mudança de nome, com a tela mandando junto a chave que o campo tinha quando a pessoa entrou no nome: cada tecla recomeça dela, e "Valor" a caminho de "Valor total" não deixa `valor_2` gravada.
- **Escolhida**: 4, em `model/step-field-keys.ts` e em `field-settings.tsx`. O campo renomeado recebe uma chave livre, os outros ficam com a que tinham, e a regra de `fieldKeys` e o backend não mudam.
- **Por quê**: a 3 foi a primeira escolha e caiu antes de ser escrita. Escolher um dado numa expressão grava a chave do campo de propósito (`pinKeys`, em `block-properties.tsx`), e essa chave pode ser igual à que o painel daria (`valor_r_2`); recalculá-la ao renomear quebraria a expressão.
- **Fonte**: revisão de correção, confirmada pelo cético, que propôs a opção 2.

### 12.9 (22/12 20:44): os demais achados da revisão

- **Foco no corpo da página depois de desfazer ou refazer**: opções: devolver o foco só nos botões (o Ctrl+Z ficaria de fora) ou um efeito no construtor, que age quando os campos ou o histórico mudam e o foco se perdeu. Escolhida: o efeito, com o foco na lista de campos ou, na prévia, no corpo da janela.
- **Anúncio mudo quando o texto se repete**: opções: limpar o texto entre as ações ou trocar o nó a cada anúncio. Escolhida: trocar o nó. Os botões Desfazer e Refazer também passam a anunciar; o atalho Ctrl+Z não anuncia, porque é tratado no editor, fora do construtor.
- **Mensagem de erro longe do controle para o leitor de tela**: os cinco controles das propriedades ganham `aria-describedby` e `aria-invalid` por um auxiliar comum, como a expressão já fazia. Os outros painéis do editor ficam como estão.
- **Nome acessível da chave**: passa a "Chave nas expressões do campo X", com o rótulo visível dentro dele.
- **Concordância**: os textos deixam de depender do gênero e do número: "Campo incluído na posição 1: Data.", "Campo removido: Observação.", "Fora da tarefa, confira: X." e "Com valor calculado na tarefa: X.".
- **Repetições e casts**: `InsertAt` e `MoveTo` no arraste, `fieldTypeLabel` num lugar só e dois casts a menos no kit de testes.
- **E2E de teclado**: ganha o movimento com "Descer", em que o próprio cartão com o foco troca de lugar.
- **Refutado, sem mudança**: extrair a leitura do valor da prévia para um componente comum. A prévia já usa o `TaskFieldInput`, e a extração mexeria em duas janelas fora da entrega.
- **Fonte**: retornos das três lentes e dos três céticos, workflow `wf_b65d0ac0-0ab`.

### 12.9 (22/12 20:50): resultado das correções da revisão

- **Validação**: 459 testes dos arquivos alterados e dos vizinhos verdes, com 100% das linhas dos componentes do construtor; tipos do painel sem erro.
- **Teste alterado sem mudança de comportamento**: a montagem do `use-form-drag.spec.tsx` passou a dar ao hook o `editor` inteiro, porque o parâmetro mudou de nome e ganhou o histórico.
- **Arquivos de teste acima da referência de 300 linhas**: `use-form-builder.spec.tsx` (341), `use-form-drag.spec.tsx` (336), `step-field-order.spec.ts` (323), `step-fields.spec.ts` (361) e `use-process-editor.spec.ts` (883, que já tinha 807). Opções: dividir agora ou manter e propor. Escolhida: manter, porque cada um tem um assunto só e a rule `file-size-limits` pede proposta antes da divisão; a do `use-process-editor.spec.ts` vai para o fechamento.

### 12.9 (22/12 21:55): três falhas no e2e inteiro, sem causa identificada

- **Fato**: `pnpm nx e2e backoffice-e2e` contra o painel do Floci passou em 331 de 334 testes (21,5 min). Falharam `access-people.spec.ts:100`, `board.spec.ts:120` e `process-form-builder.spec.ts:109`, todos ao abrir a página e antes do primeiro passo: o servidor respondeu 200 e a tela ficou em "Carregando suas permissões…". Na primeira falha, a espera foi de quase 30 segundos.
- **Opções**: 1) repetir só os três arquivos, uma vez, e investigar a causa no log; ganha: segue a regra de carga e não esconde a falha; perde: não prova a rodada inteira verde de uma vez. 2) repetir a suíte inteira; perde: 21 minutos sem informação nova, e a regra proíbe. 3) ligar novas tentativas no Playwright local; perde: esconde a falha em vez de explicá-la.
- **Escolhida**: 1. Os três arquivos passaram (28 testes em 3,2 min).
- **Por quê**: as falhas estão em três áreas, duas delas sem código desta entrega, e na abertura da página, que é a mesma nos 334 testes.
- **O que foi descartado**: a carga (a repetição passou com carga entre 13 e 15, contra 6 a 8 na rodada inteira); a mudança da rede do host quando um contêiner sobe, que coincidia com os três horários (98 contêineres durante 40 aberturas não cancelaram nenhum pedido); e as exceções do proxy do Floci (21 na rodada, nenhuma nos três horários).
- **Limite**: a causa segue desconhecida. O Playwright só grava o rastro na primeira nova tentativa, e a execução local não tem nova tentativa, então a falha não deixou os pedidos de rede. Gravar o rastro das falhas também na máquina vai para o fechamento, como proposta.
- **Fonte**: saída da rodada inteira e da repetição, `error-context.md` dos três testes, log do painel e do Floci e `journalctl` do host entre 21:07 e 21:52.

### 12.9 (22/12 22:20): como provar o foco depois de desfazer

- **Questão**: o foco que volta ao formulário e a chave durante a digitação só tinham teste no jsdom, que não move o foco como o navegador.
- **Opções**: 1) conferir uma vez no navegador, com login e serviços reais; ganha: a tela inteira de verdade; perde: não fica registrado, e o serviço de processos respondia fora do prazo, com outra sessão usando a máquina (duas tentativas pararam aí). 2) escrever os casos no e2e, com Chromium e teclado reais e os serviços simulados; ganha: fica como teste permanente e não depende da carga dos serviços; perde: cerca de 20 segundos a mais no e2e.
- **Escolhida**: 2, com quatro casos novos em `process-form-builder.spec.ts`: botão "Desfazer" que se desliga, atalho que tira o campo com o foco, prévia aberta e nome digitado que passaria pela chave de outro campo.
- **Por quê**: o que está em dúvida é o comportamento da tela no navegador, e não o dos serviços.
- **Resultado**: 16 testes do arquivo verdes em 1,7 min. Cobertura dos 29 arquivos de produção alterados, só com os testes de `processos`: 98,8% das linhas e 96,4% dos ramos.
- **Fonte**: saída do e2e e do lcov da rodada; parecer da revisão final do plano.

### 12.9 (22/12 22:43): como dividir os commits

- **Opções**: 1) quatro commits: modelo, telas, e2e e documentos, como proposto na pergunta ao mantenedor; ganha: o modelo revisado à parte; perde: o commit do modelo não compila sozinho, porque tira `addStepField` e `removeStepField` do arquivo que os comandos do editor ainda importam. 2) três commits: painel, e2e e documentos; ganha: cada commit compila, o que importa no merge por rebase, que leva todos para a `main`; perde: um commit maior.
- **Escolhida**: 2.
- **Fonte**: `git diff` de `model/step-fields.ts` e `step-field-commands.ts`.

### Correção da divisão em entregas (22/12 23:12)

- **Questão**: o mantenedor apontou que uma milestone por issue não faz sentido, porque os formulários dinâmicos são um recurso só. O que desfazer e como organizar.
- **Opções**: 1) uma entrega, com uma milestone, uma issue da entrega e as cinco issues como sub-issues, um plano e um relatório: é o que a rule `github-tracking` manda para o trabalho que faz parte de uma entrega, e cada parte continua com branch, worktree e PR próprios. 2) uma milestone só, com as cinco issues soltas dentro dela: cria uma issue a menos; perde, porque a rule fecha a milestone quando a issue da entrega fecha, e não haveria issue da entrega. 3) usar a #112 como issue da entrega: não cria nada; perde, porque o PR da primeira parte a fecharia com quatro partes por fazer.
- **Escolhida**: 1.
- **Por quê**: segue a rule e a instrução do mantenedor. O erro foi ler "issues e milestones", no plural, como uma milestone para cada fatia, quando a opção certa já estava escrita na primeira entrada deste relatório.
- **O que foi desfeito**: a milestone 17 passou a se chamar `12 Formulários dinâmicos`, com o prazo da última parte (05/01/2027); as milestones 18 a 21 foram apagadas, depois de conferir que estavam vazias; as #113 a #116 passaram para a 17; os títulos e os corpos das cinco issues, o corpo do PR #119 e o status update das 20:20 deixaram de citar as entregas 13 a 16; os quatro planos viraram seções do plano da 12.
- **O que ficou**: as cinco issues, com número, prioridade, estimativa e "bloqueada por", porque a divisão do trabalho é a pedida; a estimativa 0 na issue da entrega, para não contar duas vezes os pontos das partes.
- **Também corrigido** (23:35): o cronograma do índice, que ainda falava em cinco entregas com milestone própria e tinha passado na primeira busca; e a #120 ganhou "bloqueada por" #5 e #7, as entregas 02 e 04 do "Depende de".
- **Conferência do histórico** (23:35, com tudo já alterado): comparação com a cópia tirada antes da mudança. As milestones 00 a 11, a `Transversal`, as de tema e a `Observabilidade` não mudaram em nenhum campo. Os 119 itens do Project continuam lá, e o único novo é a #120. Dos campos dos itens, mudaram só o título e a milestone das issues e do PR desta entrega, e o `Status` e o `Start date` da #113, que começou. O README do Project é o mesmo, e dos 17 status updates só o texto do de 20:20, desta entrega, foi corrigido, com a mesma data, o mesmo status e a mesma data-alvo.
- **Horário do registro**: as milestones foram alteradas entre 23:01 e 23:03, e esta entrada foi gravada às 23:12, porque a análise do Sonar rodava e a rule manda não editar arquivos durante uma rodada de testes.
- **Fonte**: mensagens do mantenedor de 22/12, 22:50 a 23:01; `.agents/rules/github-tracking.md`, seção "Labels, milestones e PRs"; `/tmp/claude-backups/20261222_milestones/`.

### 12.9 (22/12 23:13): o que repetir da esteira depois de mudar só os planos

- **Questão**: a análise do Sonar passou no commit `b85096ccf`, e a correção da divisão em entregas pede mais um commit, só em `plans/`. O que rodar de novo antes de marcar o PR como pronto.
- **Opções**: 1) a esteira inteira: não deixa dúvida; perde cerca de uma hora de máquina, dividida com a outra sessão, para um commit que nenhum teste lê. 2) as checagens que leem Markdown (`format:check`, instruções, Floci e nome), o `pre-push`, que roda lint, typecheck e testes afetados, e a análise do Sonar no commit novo, com a cobertura já medida.
- **Escolhida**: 2.
- **Por quê**: a rule `local-ci-first` pede cada item verde no último commit, e o que o commit muda é só texto. Build e e2e leem o mesmo código do commit anterior.
- **Fonte**: `git diff --stat b85096ccf`, só `plans/backend/`; saída do `analyze-branch.sh` das 23:12.

### 12.9 (22/12 23:35): a cobertura não sobrevive ao push

- **Questão**: a segunda análise do Sonar, no commit `fb183f344` e com `--analysis-only`, reprovou o gate, com o mesmo código que passou às 23:12.
- **Causa**: o `pre-push` roda os testes sem cobertura e apaga o `test-output/vitest/coverage/lcov.info` da rodada anterior. O log diz "No coverage information will be saved because all LCOV files cannot be found".
- **Opções**: 1) repetir só a análise, guardando antes uma cópia do relatório de cobertura: mais rápido; perde, porque a cobertura seria de outro commit. 2) rodar a análise completa, com os testes, depois do último push.
- **Escolhida**: 2. Corrige a entrada anterior, que reaproveitava a cobertura.
- **Por quê**: o número precisa ser do commit que vai para o PR. Fica a ordem para as próximas partes: push primeiro, análise completa depois.
- **Fonte**: `sonar2.log` da sessão; `tools/sonar/analyze-branch.sh`, `anchor_lcov_paths`.

### 12.9 (22/12 23:35): quem revisa antes do merge

- **Questão**: a rule `github-tracking` diz que a entrega termina com o PR aberto e que a revisão é do mantenedor. A meta da sessão pede as issues na `main`, sem parar.
- **Opções**: 1) deixar o PR pronto e esperar: segue a letra da rule; perde, porque as partes seguintes ficam paradas, que é o que a meta proíbe. 2) fazer o merge por rebase quando todos os checks e o Sonar estiverem verdes, sem contornar nenhuma proteção.
- **Escolhida**: 2, só para os PRs desta entrega.
- **Por quê**: a meta é a instrução mais recente e mais específica do mantenedor.
- **Fonte**: meta da sessão, 22/12 22:50; `.agents/rules/github-tracking.md`.

## Parte 2: campos condicionais (#113)

Todas as escolhas abaixo são do assistente, pelo caminho recomendado, como pede a linha de 22:50 da tabela do mantenedor.

### 12.10 (22/12 23:15): começar enquanto a #112 espera a fila

- **Questão**: a parte 2 depende da #112, que está na fila da análise do Sonar e do CI.
- **Opções**: 1) esperar o merge: a branch nasce da `main`; perde o tempo da fila, dividida com outra sessão. 2) abrir a worktree da ponta da branch da #112 e, depois do merge, refazer a base com `git rebase --onto origin/main`: ganha o levantamento e o desenho; a branch ainda não foi enviada, então o rebase não pede force push.
- **Escolhida**: 2.
- **Por quê**: levantamento e desenho não dependem do merge, e a branch fica com a `main` como base antes do primeiro push.
- **Fonte**: `.agents/rules/github-tracking.md`; regra do mantenedor de não ficar parado esperando.

### 12.10 (22/12 23:15): quem levanta

- **Questão**: refazer o levantamento contra o código atual.
- **Opções**: 1) ler tudo no contexto principal; 2) dois leitores em paralelo, somente leitura, um no backend e um no painel, com `arquivo:linha` em cada afirmação, e os ADRs no contexto principal.
- **Escolhida**: 2.
- **Por quê**: os dois lados não se cruzam, e o contexto principal fica para o desenho.
- **Fonte**: retornos dos dois leitores, 23:22 e 23:25.

### 12.10 (22/12 23:29): como a regra cita as respostas do formulário

- **Questão**: o dialeto só tem as raízes `etapas` e `entrada`, e o campo ainda não tem valor gravado quando a regra roda.
- **Opções**: 1) `etapas.<bloco>.<dado>`, igual às outras expressões: nenhum nome novo; perde, porque diria que o valor já foi gravado e, no laço, leria a resposta da volta anterior. 2) uma raiz nova, `formulario.<chave>`: diz de onde o valor vem; pede a raiz no `Scope`, no motor, nas mensagens e nos casos de conformidade.
- **Escolhida**: 2. `formulario` só existe na regra de exibição; nas demais expressões continua a ser um dado desconhecido.
- **Por quê**: resposta em andamento e dado gravado são coisas diferentes, e o nome separa as duas.
- **Fonte**: `ExpressionEngine.java`, `Scope`; ADR 0019, "Regras do dialeto".

### 12.10 (22/12 23:29): o que a regra pode ler

- **Questão**: só os campos do próprio formulário, ou também as etapas anteriores? E em que ordem?
- **Opções**: 1) etapas anteriores também: mais poder; perde, porque a tarefa não recebe esses dados e passaria a levá-los ao navegador de quem talvez não possa vê-los. 2) qualquer campo do mesmo formulário: precisa detectar círculo (A depende de B, que depende de A). 3) só os campos que vêm **antes** no mesmo formulário: não existe círculo, e uma passada na ordem da lista resolve tudo.
- **Escolhida**: 3. Citar um campo que vem depois, ou o próprio campo, é problema apontado na validação e impede publicar.
- **Por quê**: é como a pessoa lê o formulário, de cima para baixo, e o mesmo laço simples serve ao Java e ao TypeScript. Quem precisa de um dado de outra etapa pode trazê-lo no valor inicial de um campo anterior.
- **Fonte**: `task.dispatched.v1.json`, que não leva dados de outras etapas; `RunFieldValues.check`, que já percorre os campos na ordem.

### 12.10 (22/12 23:29): quando a regra não dá para calcular

- **Questão**: o que acontece com o campo quando a regra lê uma resposta ainda vazia, de um campo oculto ou de tipo que não combina.
- **Opções**: 1) mostrar o campo: nada some por engano; perde, porque todo campo condicional apareceria no formulário em branco. 2) ocultar em qualquer falha ou resultado que não seja verdadeiro. 3) ocultar quando falta a resposta e mostrar nos outros erros: pede que os dois motores classifiquem o erro do mesmo jeito, pela mensagem da biblioteca.
- **Escolhida**: 2. A resposta de um campo oculto conta como ausente. A caixa não marcada conta como `false`.
- **Por quê**: é uma regra só, igual nos dois lados, e "ainda não respondeu" é o caso comum. O erro de escrita e o campo que não existe já são barrados antes de publicar.
- **Fonte**: `field-validation.ts:46-48` e `RunFieldValues.readCheckbox`, que tratam a caixa sem toque de jeitos diferentes hoje.

### 12.10 (22/12 23:29): quem confere no backend

- **Questão**: o `task` hoje só confere se o obrigatório veio; tipo e opções são do interpretador, que devolve a tarefa se recusar.
- **Opções**: 1) só o interpretador avalia: o `task` não ganha dependência; perde, porque o valor oculto ficaria gravado na tarefa e no evento, e a falta de um obrigatório visível só apareceria depois, com a tarefa devolvida. 2) o `task` avalia ao concluir e o interpretador avalia de novo, com o mesmo código da lib `process-graph`.
- **Escolhida**: 2, com o limite de iterações e de tamanho que o `board` já usa.
- **Por quê**: o critério de aceite pede recusar e descartar, e a pessoa recebe a resposta na hora. O `board` já usa a mesma lib do mesmo jeito.
- **Fonte**: `TaskForm.check`, `RunFieldValues.check`, `board/build.gradle`; issue #113.

### 12.10 (22/12 23:29): como a tarefa liga a regra ao campo

- **Questão**: a regra cita a chave, e o formulário que chega à tarefa só tem o `id`.
- **Opções**: 1) trocar chave por id dentro da expressão ao despachar: nenhum campo novo no contrato; perde, porque reescrever expressão é frágil. 2) levar `key` em todo campo: simples; perde, porque muda o corpo dos formulários já publicados e o resumo das execuções abertas. 3) levar `key` e `visibleWhen` só nos formulários que têm alguma regra.
- **Escolhida**: 3.
- **Por quê**: versão publicada sem regra continua gerando exatamente o mesmo evento, que é o critério "continuam rodando como estão".
- **Fonte**: `RecordedHistoriesReplayTest`, que compara a projeção das execuções gravadas.

### 12.10 (22/12 23:29): versão da semântica e do catálogo

- **Questão**: a propriedade nova pede subir a semântica (3) ou o catálogo (5)?
- **Opções**: 1) subir a semântica: separa versões novas e antigas; perde, porque nenhum comportamento antigo muda. 2) não subir nenhuma das duas, e gravar a regra no desenho e no resumo só quando existe.
- **Escolhida**: 2.
- **Por quê**: a semântica muda quando o mesmo desenho passa a se comportar de outro jeito, e o catálogo descreve os tipos de bloco. Desenho antigo não tem regra, e o resumo dele não muda.
- **Fonte**: `Semantics.java`, `NodeTypes.java`, `CanonicalGraph.stepField`; ADR 0043.

### 12.10 (22/12 23:29): obrigatório que depende de outra resposta

- **Questão**: entra nesta parte?
- **Opções**: 1) entra, com uma segunda expressão por campo; 2) fica fora.
- **Escolhida**: 2.
- **Por quê**: não está na issue #113. Um campo com regra de exibição e marcado como obrigatório já cobre "obrigatório só quando aparece".
- **Fonte**: issue #113.

### 12.10 (22/12 23:37): em que blocos a regra vale

- **Questão**: os blocos com campos são a tarefa humana, a aprovação, a etapa e o "para cada"; a atividade automática tem campos de resultado, preenchidos pelo worker em Go.
- **Opções**: 1) só na tarefa humana; 2) em todo bloco em que uma pessoa preenche campos (`NodeType.hasStepFields`), inclusive cada item do "para cada"; 3) também no resultado da atividade automática, o que levaria o CEL ao worker em Go.
- **Escolhida**: 2.
- **Por quê**: é o mesmo formulário nos quatro blocos, e o item sem valor do "para cada" já vira `null` hoje, como o de um campo opcional vazio. O resultado da atividade não é formulário, e a 3 aciona o gatilho de revisão do ADR 0019.
- **Fonte**: `NodeType.hasStepFields`, `RunCollections.resultOf`; ADR 0019, "Gatilho de revisão".

### 12.10 (22/12 23:37): todos os lugares que cobram obrigatório

- **Questão**: o campo oculto não pode ser cobrado em nenhum caminho, e não só na conclusão da tarefa.
- **Escolhida**: a conferência passa por um ponto só, `RunFieldValues.check` com o motor de expressões, usado por concluir, escolher, confirmar incidente, simular e migrar; o `task` usa a mesma função antes do `missingField`, na API e no consumidor (que conclui pela mão do cartão filho). No painel, `validateValues` é o ponto único, e a simulação passa a tirar os ocultos do que envia.
- **Opções**: a alternativa era cada caminho decidir se filtra, e o que ficasse de fora travaria a migração com `data_missing` ou recusaria a tarefa do cartão filho.
- **Por quê**: um ponto só não deixa caminho esquecido.
- **Fonte**: `RunActions:31` e `94`, `RunMigrationData:51`, `Incidents:217`, `HumanTask.completeForChild`; revisão do desenho, 23:31.

### 12.10 (22/12 23:37): como provar que Java e TypeScript concordam

- **Questão**: o risco de divergência está em como cada lado lê o valor cru (número como texto, texto em branco, caixa sem toque, lista vazia), e não só no CEL.
- **Opções**: 1) casos só da expressão, em `expression-cases.json`; 2) um arquivo novo, `form-visibility-cases.json`, da entrada crua até os campos visíveis e os valores mantidos, rodado pelos dois lados.
- **Escolhida**: 2.
- **Por quê**: a pessoa vê o resultado da passada inteira, e é ela que precisa bater.
- **Fonte**: revisão do desenho, 23:31.

### 12.10 (22/12 23:37): o que a tela faz com a chave, a ordem e o valor de quem reaparece

- **Questão**: três comportamentos da tela que a regra cria.
- **Escolhida**: montar a regra pelo menu grava a chave do campo citado, no mesmo passo do desfazer; mover um campo citado para baixo deixa a regra inválida, o cartão aponta na hora e a validação do serviço confirma; o que a pessoa digitou, ou o valor inicial, volta quando o campo reaparece, e nunca é enviado enquanto ele está oculto.
- **Opções**: gravar a chave em dois passos do desfazer, como faz o montador da condição do ramo; impedir o movimento que quebra a regra; limpar o valor ao ocultar.
- **Por quê**: um clique é um passo; impedir o arraste sem explicar parece defeito; limpar castiga quem marca uma opção por engano e volta atrás.
- **Fonte**: `block-properties.tsx:71-94`; relatório da parte 1, regra das chaves.

### 12.10 (22/12 23:37): a etapa seguinte que lê um campo que pode ficar oculto

- **Questão**: a expressão de uma etapa seguinte pode ler um campo que não foi preenchido. A validação avisa?
- **Opções**: 1) aviso novo na validação; 2) nada novo.
- **Escolhida**: 2.
- **Por quê**: é o mesmo caso do campo opcional vazio, que hoje não gera aviso, e o ADR 0019 já define o que acontece: sem o dado, a escolha fica com uma pessoa. Avisar só no condicional trataria dois casos iguais de jeitos diferentes.
- **Fonte**: ADR 0019, "Quando uma regra não decide"; `DataRules`.

### 12.10 (22/12 23:37): nota sobre os horários

As duas primeiras entradas da parte 2 trazem 23:15, a hora da escolha, e foram gravadas às 23:29, depois de criada a worktree que tem este relatório.

### 12.12 (22/12 23:46): o teto da regra de exibição

- **Questão**: o motor do `task` teria teto de tamanho e de iterações, como o do `board`, e o do interpretador não tem teto. A mesma regra poderia mostrar o campo num e ocultar no outro.
- **Opções**: 1) teto só no `task`; 2) teto em toda expressão do interpretador, que mudaria o resultado de versões já publicadas; 3) teto sempre igual, aplicado dentro do `CelExpressionEngine` a toda avaliação com o grupo `formulario`, com a validação recusando a regra com mais de 500 caracteres.
- **Escolhida**: 3.
- **Por quê**: o resultado é o mesmo em todo serviço, e as expressões que já existem não mudam.
- **Fonte**: `CelExpressionEngine`, construtor com `maxIterations`; `AutomationUseCases` do `board`.

### 12.14 (22/12 23:46): como o painel carrega o CEL

- **Questão**: a biblioteca só serve ao formulário que tem regra.
- **Opções**: 1) import direto, que pesa em toda tela com tarefa; 2) carregar sob demanda, que cria dois estados a mais: carregando e falha ao carregar.
- **Escolhida**: 2. Enquanto carrega, os campos com regra não aparecem e o botão de concluir espera; se falhar, a tela diz o que houve e oferece tentar de novo.
- **Por quê**: a maior parte dos formulários não tem regra. Mostrar todos os campos na falha pediria à pessoa o que não se aplica a ela.
- **Fonte**: ADR 0019, revisão de 22/12/2026.

### 12.12 (22/12 23:46): quem escreve o código

- **Questão**: a parte 2 cruza três libs, três serviços e quatro formulários.
- **Opções**: 1) o assistente escreve tudo em sequência; 2) agentes com listas de arquivos que não se cruzam.
- **Escolhida**: 2, com três ao mesmo tempo: libs e `process`; formulários do painel (`shared/process`, tarefa, intervenção e simulação); construtor. O `run` e o `task` começam quando as libs terminam. As validações completas ficam com o assistente, uma por vez.
- **Por quê**: as assinaturas entre as partes já estão escritas, e o teto da rule `agent-orchestration` é de três agentes.
- **Fonte**: `.agents/rules/agent-orchestration.md`.

### 12.12 (22/12 23:46): o código Java não espera mais a #118

- **Questão**: estava combinado começar o Java depois da #118, que entraria antes.
- **Opções**: esperar a #118 ou começar já.
- **Escolhida**: começar já.
- **Por quê**: a ordem do merge mudou (a #119 entra primeiro), e os arquivos das duas não se cruzam. A branch é refeita sobre a `main` antes do primeiro push.
- **Fonte**: mensagem da sessão que cuida da #118, 22/12 23:34.

### 12.9 (22/12 23:58): a worktree da parte 1 sai só no fim da entrega

- **Questão**: a rule `github-tracking` manda remover a worktree assim que o PR entra na `main`. O PR [#119](https://github.com/mateusmacedo/process-platform/pull/119) entrou às 23:55, a árvore está limpa e os cinco commits estão na `main`, mas a sessão que cuida da entrega e os servidores auxiliares dela rodam a partir dessa pasta.
- **Opções**: 1) remover já, e perder as ferramentas da sessão no meio da parte 2; 2) remover no fechamento da entrega.
- **Escolhida**: 2.
- **Por quê**: remover agora pararia a entrega, que é o que a meta proíbe. Nada mais usa a pasta, e o painel do Floci já monta a de outra branch.
- **Fonte**: `git cherry`, `docker inspect` e a pasta de trabalho dos processos, 22/12 23:57.

### 12.14 (23/12 01:28): decisões do agente dos formulários do painel

Origem: retorno final do agente `panel-forms`, lido às 01:28 de 23/12.

- **Questão**: por qual nome o painel envia os valores, agora que a tarefa traz também a chave do campo.
- **Opções**: 1) a chave do campo; 2) o id, como hoje.
- **Escolhida**: 2.
- **Por quê**: o `task` e o `run` leem a decisão pelo id; com a chave, a decisão quebraria.
- **Fonte**: `TaskForm.java:348`, `RunFieldValues.java:148`.

- **Questão**: onde tirar o campo oculto da conferência.
- **Opções**: 1) dentro de `validateValues`; 2) em quem chama, que passa só os campos visíveis.
- **Escolhida**: 2.
- **Por quê**: cada formulário tem um ponto só que decide o que está visível, e a conferência continua sem saber de regra.
- **Fonte**: desenho combinado no briefing da parte 2.

- **Questão**: como o tamanho de texto e de lista vira decimal no painel, igual ao backend.
- **Opções**: 1) reescrever a expressão, como o `DecimalSizes` do Java; 2) sobrepor a função `size` da biblioteca.
- **Escolhida**: 2.
- **Por quê**: o resultado é o mesmo nos 32 casos comuns, sem montar nós da expressão à mão.
- **Fonte**: `packages/contracts/conformance/form-visibility-cases.json`; `cel-form-rules.ts`.

- **Questão**: o que fica bloqueado enquanto as regras carregam ou falham.
- **Opções**: 1) deixar enviar mesmo assim; 2) bloquear só o que leva valores.
- **Escolhida**: 2. Acionar uma exceção e mudar o prazo continuam liberados.
- **Por quê**: só a decisão com valores depende das regras.
- **Fonte**: briefing da parte 2, passo 8.

- **Questão**: como testar o carregamento sob demanda.
- **Opções**: 1) simular o módulo inteiro; 2) um carregador opcional em `useFormRules`.
- **Escolhida**: 2.
- **Por quê**: o teste exercita o próprio hook, com carga lenta e com falha.
- **Fonte**: `use-form-rules.ts`.

- **Questão**: como conferir os tipos dos testes, já que o painel não tem alvo de typecheck.
- **Opções**: 1) `next build`, que não lê os testes; 2) `tsc` direto com o `tsconfig.spec.json`.
- **Escolhida**: 2.
- **Por quê**: só ele lê os testes. Dos 21 erros, 20 já existiam e um é do construtor, que o corrige.
- **Fonte**: saída do `tsc`, 23/12 01:10.

### 12.14 (23/12 01:28): o painel aplica o mesmo teto do backend

- **Questão**: o agente avisou que o painel não aplica o teto da regra (500 caracteres e 10.000 iterações). Uma regra com laços aninhados sobre uma lista para no backend, que oculta o campo, mas travaria a aba de quem preenche a tarefa.
- **Opções**: 1) deixar só no backend, com a validação recusando a regra longa, que não pega a curta com laços aninhados; 2) proibir laço aninhado na validação, que tira do autor algo que o ADR permite; 3) aplicar no adaptador do painel os mesmos dois tetos, contando as voltas.
- **Escolhida**: 3, com o agente que escreveu o adaptador.
- **Por quê**: o ADR 0019 pede o mesmo resultado no painel e no backend, e a aba da pessoa não pode travar por causa de uma regra.
- **Fonte**: `cel-form-rules.ts`; entrada 12.12 (22/12 23:46), "o teto da regra de exibição".

### 12.12 (23/12 01:30): decisões do agente das libs e do `process`

Origem: retorno final do agente `libs-process`, lido às 01:30 de 23/12.

- **Questão**: como o escopo da expressão diz que é uma regra de formulário.
- **Opções**: 1) o mapa de respostas sempre presente; 2) nulo fora da regra.
- **Escolhida**: 2.
- **Por quê**: a regra também roda sem nenhuma resposta, e um mapa vazio não diria qual teto aplicar.
- **Fonte**: `ExpressionEngine.Scope`.

- **Questão**: onde moram os números do teto.
- **Opções**: 1) no adaptador do CEL; 2) na porta `ExpressionEngine`.
- **Escolhida**: 2.
- **Por quê**: o núcleo do `process` recusa a regra longa sem depender da biblioteca do CEL.
- **Fonte**: `FieldVisibilityRules.java:31`.

- **Questão**: como o motor enxerga o grupo `formulario`.
- **Opções**: 1) declarar o grupo no dialeto que já existe; 2) um dialeto próprio, que só enxerga `formulario`.
- **Escolhida**: 2.
- **Por quê**: as expressões que já existem não mudam, e os dois grupos de dados nunca se misturam.
- **Fonte**: `CelExpressionEngine`.

- **Questão**: onde a regra em branco vira nenhuma regra.
- **Opções**: 1) em cada leitor; 2) no construtor de `StepField`.
- **Escolhida**: 2.
- **Por quê**: cobre de uma vez a leitura do desenho, o resumo da versão e a comparação.
- **Fonte**: `StepField`; `GraphHashTest`, com os valores antigos intactos.

- **Questão**: como conferir os casos comuns, já que `RunFieldValues` é interna.
- **Opções**: 1) torná-la pública; 2) uma ponte só para testes.
- **Escolhida**: 2 (`FormOutcome`, nos test fixtures).
- **Por quê**: a API da lib não cresce por causa de teste.
- **Fonte**: `FormVisibilityConformanceTest`.

- **Questão**: onde fica a validação da regra.
- **Opções**: 1) dentro de `DataRules`, que já tinha 397 linhas; 2) classe própria.
- **Escolhida**: 2 (`FieldVisibilityRules`), com um problema por campo e o código `field-visibility`.
- **Por quê**: o arquivo passou do tamanho de referência, e a regra é um assunto à parte.
- **Fonte**: rule `file-size-limits`.

- **Questão**: o que fazer com a conferência antiga da migração enquanto o `run` não passa o motor de expressões.
- **Opções**: 1) remover já, e o `run` deixa de compilar; 2) manter marcada para remoção.
- **Escolhida**: 2, e ela sai nesta mesma parte, quando o `run` trocar a chamada.
- **Por quê**: as libs puderam ser validadas sozinhas.
- **Fonte**: `RunMigrationData`.

### 12.14 (23/12 01:30): decisões do agente do construtor

Origem: retorno final do agente `panel-builder`, lido às 01:30 de 23/12.

- **Questão**: que nome a regra cita quando o campo não tem chave gravada.
- **Opções**: 1) a chave sugerida pelo nome; 2) a chave gravada ou, sem ela, o id.
- **Escolhida**: 2, e o menu grava a chave ao montar a regra.
- **Por quê**: é o que o motor lê.
- **Fonte**: `shared/process/fields.ts:63`; caso "sem chave escrita" dos casos comuns.

- **Questão**: que comparação o menu oferece para lista e texto longo.
- **Opções**: 1) o tamanho igual a zero; 2) "tem algum item" e "foi preenchido".
- **Escolhida**: 2.
- **Por quê**: lista vazia conta como resposta que falta, então a comparação com zero nunca mostraria o campo.
- **Fonte**: casos comuns.

- **Questão**: quantos passos do desfazer uma escolha no menu gera, já que ela também grava a chave do campo citado.
- **Opções**: 1) dois comandos; 2) um comando com as duas mudanças.
- **Escolhida**: 2. A escolha no menu não se junta à anterior; a digitação do valor se junta.
- **Por quê**: um clique da pessoa é um passo.
- **Fonte**: `step-field-commands.ts`.

- **Questão**: o que acontece com a regra quando a chave do campo citado muda.
- **Opções**: 1) não reescrever, e a regra passa a apontar para nada; 2) reescrever a regra simples.
- **Escolhida**: 2. Se durante a digitação a chave passar pela de outro campo anterior, a regra não é mexida, porque o nome fica ambíguo; se quem passar por uma chave repetida for o próprio campo citado, a regra para de acompanhar e o cartão aponta o problema.
- **Por quê**: a pessoa não precisa refazer a regra a cada renomeação, e a regra nunca troca de campo sozinha.
- **Fonte**: `withStepFields`.

- **Questão**: a chave escrita que a tarefa não aceita, como "Tipo".
- **Opções**: 1) tratar a regra como válida; 2) avisar que o campo está sem chave válida.
- **Escolhida**: 2.
- **Por quê**: a leitura do desenho descarta essa chave, e a regra não acharia a resposta.
- **Fonte**: `parseFields`.

- **Questão**: como mostrar a expressão escrita à mão.
- **Opções**: 1) sempre visível; 2) recolhida em "Escrever a expressão", aberta quando a regra foi escrita à mão ou tem problema.
- **Escolhida**: 2.
- **Por quê**: a maior parte das regras sai do menu, e a tela fica mais curta.
- **Fonte**: `visibility-settings.tsx`.

- **Questão**: o primeiro campo, que não tem campo anterior para citar.
- **Opções**: 1) os controles desligados; 2) uma frase explicando.
- **Escolhida**: 2. Se o campo já tinha regra e subiu para o começo, os controles ficam, para o foco do teclado não se perder.
- **Por quê**: controle desligado sem motivo não diz o que fazer.
- **Fonte**: briefing da parte 2.

### 12.12 (23/12 01:30): a conferência da migração lê os valores pela chave

- **Questão**: a execução guarda os valores da etapa pela chave do campo, e a conferência da migração os procurava pelo id. Como todo campo ganha chave quando o processo é compilado, a migração de uma execução com um obrigatório já preenchido era recusada como se o dado faltasse, e um valor de tipo errado passava. O defeito é anterior a esta entrega e foi confirmado por teste.
- **Opções**: 1) deixar como está e só relatar, com a regra de exibição lendo pela chave e a cobrança pelo id, no mesmo método; 2) corrigir aqui, num commit próprio, com a conferência item a item no "para cada", em que cada campo guarda uma lista.
- **Escolhida**: 2.
- **Por quê**: a parte 2 reescreve esse método, e a cobrança do obrigatório condicional na migração só funciona com a leitura certa. Os testes que passavam os valores pelo id descreviam o formato errado e mudam com a correção.
- **Fonte**: `OfferedStep.fieldKeys` em `RunCompiler.java:209`; `RunCollections.resultOf`; `TmpMigrationKeyDefectTest`, na primeira rodada das libs.

### 12.14 (23/12 01:32): botões de rádio nativos em "Quando mostrar"

- **Questão**: o agente do construtor usou o `CFormCheck` do CoreUI em "Sempre" e "Só quando...". O componente recria o `<input>` a cada renderização, e quem troca a opção pelas setas perde o foco.
- **Opções**: 1) manter; 2) um componente em `shared/ui`, como o `CheckField`; 3) o elemento nativo com as classes do tema, junto da única tela que o usa.
- **Escolhida**: 3.
- **Por quê**: o `AGENTS.md` do painel já proíbe o `CFormCheck` pelo mesmo motivo, e com um só consumidor o componente fica perto de quem usa.
- **Fonte**: `CFormCheck.js:19` do `@coreui/react`; rule `file-organization`.

### 12.14 (23/12 01:56): como o painel para no teto e como os formulários esperam a regra

- **Questão**: como encerrar a regra que passa de 10.000 voltas sem o `||` absorver o erro; como contar as voltas; como testar a espera e a falha nos três formulários.
- **Opções**: para o teto, 1) lançar erro ou 2) a condição do laço responder `false` e o resultado ser descartado pelo contador; para contar, 1) montar o nó da árvore à mão ou 2) reaproveitar o nó de um `parse`; para o teste, 1) um mock por spec ou 2) um substituto comum no kit.
- **Escolhida**: 2 nos três casos.
- **Por quê**: o erro seria absorvido pelo `||`; o nó pronto dispensa outra dependência, e o nome `@count_iteration` não pode ser escrito numa regra; o substituto comum evita o mesmo mock em três specs.
- **Limite**: não foi conferido se o painel e o Java contam igual quando o laço para antes do fim, perto do teto.
- **Fonte**: retorno do agente `panel-forms` de 23/12 01:55 (6 arquivos, 115 testes; `eval.js` e `planner.js` do `@bufbuild/cel`).

### 12.15 (23/12 01:58): o que fazer com os achados da revisão das libs e do construtor

O agente `review-libs-builder` leu as libs, o `process` e o construtor e apontou 9 achados: 5 médios e 4 baixos. Todos são corrigidos antes do PR, como manda a rule `github-tracking`.

- **Nome do campo na regra (1 e 2)**. O construtor citava o campo pela chave escrita ou pelo id, e o backend, pela chave escrita ou pela **sugerida pelo nome** (`RunCompiler.java:209-213`). A entrada 12.14 de 01:30, que escolheu "a chave gravada ou, sem ela, o id", partiu de uma leitura errada e deixa de valer. Opções: 1) manter o id e obrigar a chave escrita; 2) usar a mesma `fieldKeys` que o resto do painel já usa. **Escolhida**: 2, porque é a regra do backend e já existe no painel.
- **Opção renomeada ou tipo trocado (3)**. A regra seguia publicável e o campo nunca mais aparecia. Opções: 1) avisar só no construtor; 2) avisar também na validação do `process`; 3) reescrever a regra junto com a opção. **Escolhida**: 1. O construtor é onde a opção muda, e a validação do backend precisaria interpretar a comparação dentro de uma expressão livre. A 3 adivinharia a intenção quando a opção é trocada por outra.
- **Teto de voltas (4)**. No Java, o `||` absorve o erro do teto e o campo aparece; no painel, ele fica oculto. Opções: 1) o painel passa a tratar o teto como erro absorvível; 2) o Java recusa a regra inteira quando o teto passa. **Escolhida**: 2, porque um teto que o próprio texto da regra contorna não é teto. O caso entra no arquivo comum de conformidade.
- **Contagem de itens na migração do "para cada" (5)**. **Escolhida**: contar pelos valores levados, e não só pelos campos que o destino ainda tem. Opções não registradas na fonte.
- **Escolha incompleta no menu (6)**. Opções: 1) apagar a regra enquanto falta o valor; 2) manter a regra e dizer isso junto do controle. **Escolhida**: 2, porque apagar faria o campo aparecer sempre no meio de uma troca.
- **Opção com espaço na ponta (7)**. **Escolhida**: aparar as opções no menu, como o compilador do desenho faz. Opções não registradas na fonte.
- **Etapa que terminou sem formulário (8) e saída de execução filha (9)**, os dois antigos, no método da migração. Opções: 1) abrir issue; 2) corrigir no commit da migração. **Escolhida**: 2. O método foi reescrito nesta parte, e com a leitura pela chave a migração passa a chegar nesses casos.
- **Fonte**: retorno do agente `review-libs-builder` de 23/12 01:46.

### 12.12 (23/12 02:18): como a migração sabe que a etapa terminou sem formulário

- **Questão**: a etapa que terminou pelo prazo, ou por uma intervenção que seguiu sem os valores, guarda os dados vazios, igual à que foi enviada em branco. Cobrar o obrigatório prende a execução até numa versão idêntica; não cobrar deixa passar o obrigatório novo.
- **Opções**: 1) não conferir etapa sem nenhum valor; 2) gravar no estado da execução como a etapa terminou; 3) levar a etapa de origem para a conferência, e não cobrar quando falta também o que a própria origem exigia.
- **Escolhida**: 3. A análise passa ao `MigrationDataCheck` cada etapa levada com a de origem (`RunMigrationData.Carried`).
- **Por quê**: a 1 perderia o caso comum do campo obrigatório novo em etapa já concluída, que o ADR 0049 manda recusar; a 2 muda o estado gravado e não vale para as execuções em curso.
- **Limite**: numa etapa cuja origem não exigia nada, o término sem formulário continua igual ao envio em branco, e o obrigatório novo é cobrado.
- **Fonte**: `RunActions.java:118` e `:175`; ADR 0049, limite (f); `RunMigrationAnalyzer.java`.

### 12.15 (23/12 02:51): o `board` cobra campo oculto ao concluir a etapa pelo cartão filho

- **Questão**: o `board` olha só `required` para dizer que a etapa "ainda pede dados". Um obrigatório que a regra oculta prende o cartão filho, embora o `task` aceite concluir a etapa.
- **Opções**: 1) o `task` devolver no contrato se a etapa pede dados; 2) o `board` ler `key`, `visibleWhen` e o tipo, que o contrato já traz, e usar a mesma `FormVisibility`; 3) deixar como está, porque a pessoa ainda conclui pela tarefa.
- **Escolhida**: 2.
- **Por quê**: não muda o contrato do `task`, e o `board` já depende da `process-graph` e do CEL por causa das automações. A 3 contraria a decisão de que o obrigatório oculto não é cobrado.
- **Fonte**: revisão `review-run-forms`, achado 1; `TaskServiceTasks.java:70`; `board/build.gradle:32`.

### 12.15 (23/12 02:51): construções do CEL que dão resultado diferente no painel e no Java

- **Questão**: `string(numero)`, `double(texto)` e o acesso por posição (`itens[0]`) calculam diferente nas duas bibliotecas. O backend pode cobrar um campo que a tela não mostra.
- **Opções**: 1) sobrepor no painel cada função divergente; 2) aceitar na regra só uma lista fechada de operadores e funções, igual nos dois lados, com os casos comuns provando cada um; 3) recusar só as três construções achadas.
- **Escolhida**: 2. Ficam os operadores de comparação, lógica, soma, subtração, multiplicação e divisão, o `in`, a condicional, `size`, `contains`, `startsWith`, `endsWith`, `matches`, `has` e as macros de lista. O resto é erro na validação e oculta o campo nos dois lados.
- **Por quê**: a 1 e a 3 corrigem só o que a revisão achou; a lista fechada protege também contra a divergência que ninguém viu e contra a troca de versão de uma das bibliotecas.
- **Perde**: a regra escrita à mão não converte tipo nem lê item por posição. O construtor não gera nenhuma das duas.
- **Fonte**: revisão `review-run-forms`, achado 2; `expression-cases.json:328` e `:333`.

### 12.15 (23/12 02:51): demais achados da segunda revisão

- **Memória do build nativo do `task-consumer`**. Opções: 1) manter 2 GB; 2) usar 3 GB de heap e 4 GB de container, como os outros serviços com CEL. **Escolhida**: 2, porque 2 GB já não bastaram no `process` e no `board-consumer`. O build nativo do `task-consumer` não foi medido nesta entrega.
- **Versão antiga lendo o que a nova gravou**. Opções: 1) tornar os leitores tolerantes; 2) documentar a ordem de implantação. **Escolhida**: 2. Não existe ambiente implantado fora do Floci, e o leitor tolerante trocaria uma falha visível por uma regra ignorada em silêncio.
- **Foco perdido em "Tentar de novo"**. Opções: 1) manter o botão desabilitado; 2) levar o foco à área do aviso, que continua na tela. **Escolhida**: 2, porque o botão também some quando as regras carregam.
- **Valor oculto no pedido de resolução de um incidente**. Opções: 1) levar o CEL para a API do `run` e filtrar; 2) dizer no ADR que o pedido registra o que foi enviado e que os dados da etapa não recebem o valor. **Escolhida**: 2. O painel não envia o valor, o interpretador o descarta, e a 1 acrescenta uma dependência à API para um caso de cliente direto.
- **Teto por regra, e não por formulário**. Opções: 1) somar um teto por formulário; 2) manter. **Escolhida**: 2, porque as outras expressões do processo, escritas pelas mesmas pessoas, não têm teto nenhum no worker.
- **Valor já gravado de um campo que o destino da migração oculta**. Opções: 1) apagar ao migrar; 2) manter. **Escolhida**: 2, porque ele foi respondido quando o campo aparecia, e migrar não apaga dado.
- **Fonte**: revisão `review-run-forms`, achados 3 a 6 e suspeitas.

### 12.15 (23/12 03:11): validação, e2e da intervenção e divisão dos commits

- **Validação dos achados da segunda revisão**. Os testes de `process-cel`, `process-graph`, `run-core` e `process-core`, os da migração e das histórias gravadas do `run-worker` e os de tarefa e delegação do `board` passaram. Os 48 casos comuns dão o mesmo resultado no painel e no Java. A segunda rodada do agente `run-task` desistiu depois de 3000 s na fila. Opções: 1) relançar; 2) deixar para a esteira completa, que roda os mesmos testes depois do rebase. **Escolhida**: 2, para não ocupar a trava duas vezes com a mesma coisa.
- **E2E da intervenção**. A revisão apontou que só a tarefa tinha e2e de campo condicional. Opções: 1) aceitar a lacuna, coberta por teste de componente; 2) um caso em `process-incidents.spec.ts`, com o formulário do estorno trocado. **Escolhida**: 2, porque a intervenção é o outro lugar em que o valor sai para o backend. A simulação e o cartão filho ficam com os testes de unidade.
- **Correção da migração no commit das libs**. A entrada de 01:58 previa um commit próprio. Opções: 1) commit separado; 2) junto da mudança da `process-graph`. **Escolhida**: 2, porque a assinatura de `RunFieldValues.check` mudou, e o commit separado deixaria um ponto do histórico sem compilar. O corpo do commit cita a correção.
- **Fonte**: `val-review.log` de 23/12 03:10; retorno do agente `review-run-forms`.

### 12.13 (23/12 03:20): decisões do agente do `run` e do `task`

- **Onde a chave e a regra ficam de fora no formulário sem regra**. Opções: 1) em cada saída; 2) só na projeção do efeito (`EffectViews`). **Escolhida**: 2. Todo campo compilado tem chave, e levá-la sempre mudaria o resumo da projeção das execuções abertas.
- **Onde o `task` tira os campos ocultos**. Opções: 1) em cada caso de uso; 2) no agregado (`HumanTask`, `TaskForm`). **Escolhida**: 2, porque cobre a API, o cartão filho e o acionamento de exceção.
- **Como o motor de expressões chega ao agregado**. Opções: 1) guardado nele; 2) por parâmetro, com o CEL ligado na configuração, como no `board`. **Escolhida**: 2, porque a 1 mistura estado e serviço.
- **Número em "Campo N" na recusa**. Opções: 1) contar só os visíveis; 2) contar a lista inteira. **Escolhida**: 2, porque na 1 o número mudaria conforme as respostas.
- **Regra malformada na mensagem `task.dispatched.v1`**. Opções: 1) ignorar a regra; 2) recusar a mensagem. **Escolhida**: 2, porque a 1 cobraria um campo que devia ficar oculto.
- **Tamanho da regra no contrato**. Opções: 1) repetir o teto de 500 no esquema; 2) só exigir texto não vazio. **Escolhida**: 2, porque o teto já vive na porta `ExpressionEngine`.
- **Locks do Gradle**. Opções: 1) regenerar todos; 2) só os dos três projetos do `task`. **Escolhida**: 2, os únicos com dependência nova.
- **Recomendação que não segui**: ligar o CEL na API do `run` para não registrar o valor oculto na resolução de um incidente. A entrada 12.15 de 02:51 já decidiu dizer isso no ADR 0019.
- **Validação**: a segunda rodada do agente, que a entrada 12.15 anterior dá como desistência, foi relançada por ele e passou às 03:18 (`spotlessCheck` dos 8 projetos, `TaskFormTest`, `ContractSchemasTest`, `TaskDecisionsResourceTest`).
- **Fonte**: retorno do agente `run-task` de 23/12 03:19; `EffectViews.java:240`, `HumanTask.java:484`.

### 12.15 (23/12 03:20): o que faltava provar depois dos commits

- **Expressão regular**. A lista fechada aceita `matches`, com um só caso comum. As duas bibliotecas usam a RE2 (`com.google.re2j` no Java e `@bufbuild/re2` no painel), que recusa olhar adiante e repetição de grupo. Opções: 1) tirar `matches` da lista; 2) manter e provar com casos comuns. **Escolhida**: 2, com três casos novos (sem âncora, olhar adiante e repetição de grupo). São 51 ao todo.
- **Chave do campo no `board`**. Ele monta o campo sem o nome, e a dúvida era se a chave sugerida faria falta. Não faz: o `run-worker` manda a chave já resolvida em todo campo do formulário com regra (`EffectViews.java:247`), e sem chave o código usa o id (`RunFieldValues.java:133`).
- **Fonte**: segunda leitura do conjunto, depois dos commits; `std/logic.js:19` do `@bufbuild/cel`.

### 12.15 (23/12 05:06): o `sync:check` da #113 passou do tempo ao montar o grafo do Gradle

- **Questão**: o primeiro `pnpm nx sync:check` depois do rebase parou nos 120 s que o plugin do Gradle espera pelo grafo, com a máquina carregada (carga 7,8 em 8 CPUs). Nenhuma divergência foi apontada.
- **Opções**: 1) repetir com `NX_GRADLE_PROJECT_GRAPH_TIMEOUT=300`, a saída que o próprio Nx indica e que a entrega 03 já usou; 2) `NX_GRADLE_DISABLE=true`, que tiraria os projetos Java da conferência; 3) esperar a máquina ficar livre, sem prazo, porque outra sessão divide a fila.
- **Escolhida**: 1, só nos comandos locais da entrega, e retomando do passo que falhou.
- **Fonte**: saída do `sync:check`; `03-relatorio-de-decisoes.md`, no mesmo caso.

### 12.15 (23/12 05:19): a `main` recebeu a #121 com a esteira da #113 no começo

- **Questão**: a pilha de observabilidade da outra sessão entrou na `main` às 05:16, com o `format` e o `sync:check` da #113 já verdes e o resto da esteira por rodar.
- **Opções**: 1) terminar a esteira sobre a base antiga e rebasear só se o GitHub pedisse, o que obrigaria a repetir tudo; 2) parar, rebasear já e recomeçar do primeiro passo.
- **Escolhida**: 2. O rebase passou sem conflito, e só dois passos curtos se repetem.
- **Fonte**: `git log origin/main` (ponta `c8f6dd65e`); rule `local-ci-first`, que pede a esteira verde no último commit.

### 12.15 (23/12 08:14): a implantação da #113 segura a trava uma vez só

- **Questão**: a implantação no Floci tem nove passos, e cada um entrava no fim da fila de validação, hoje com seis pedidos na frente.
- **Opções**: 1) uma vez na fila por passo: intercala com as outras validações e leva horas, com o ambiente a meio caminho entre duas versões; 2) uma vez na fila para os nove passos, ainda um por vez e com o limite de memória de cada um.
- **Escolhida**: 2. O Floci fica menos tempo com serviços de versões diferentes, e a máquina continua com uma tarefa pesada por vez.
- **Fonte**: `deploy-lane.sh` e a fila das 08:14.

### 12.15 (23/12 09:01): o primeiro roteiro no navegador parou num nome repetido

- **Questão**: logo depois da implantação, a criação do processo pelo roteiro recebeu `502` do BFF, e a repetição com a mesma `Idempotency-Key` recebeu `409 name_taken`.
- **Causa**: a partida fria passou do prazo do BFF, e a primeira criação ainda rodava quando a repetição chegou. O registro da chave só é gravado na transação do comando, e o nome é lido antes dela: a repetição não achou a chave e achou o nome. O `CreateProcess` já era assim antes desta entrega.
- **Opções**: 1) corrigir no `process` agora: muda a idempotência de um serviço inteiro dentro de uma parte de outro assunto; 2) aquecer os serviços no roteiro e relatar o defeito.
- **Escolhida**: 2. O campo condicional não depende disso, e o defeito vai na lista do Escoteiro.
- **Fonte**: `p113-real.log`, `CreateProcess.java` e `DynamoTransactions.java`.

### 12.15 (23/12 09:13): a causa das falhas do e2e ao abrir a página

- **Questão**: três casos do e2e falharam ao abrir a tela (`access-admin`, `automations-access` e `automations-history`), como os três da #112, que tinham ficado sem causa conhecida.
- **Causa**: o painel do Floci roda em modo de desenvolvimento e compila cada rota na primeira visita. O log do contêiner recém-criado mostra 5,5 s em `/administracao/espacos`, 5,4 s em `/quadro/automacoes` e 17,9 s em `/quadro`, e o teste espera 5 s pela tela.
- **Opções**: 1) aumentar o tempo de espera do teste: a rule `testing-conventions` proíbe; 2) um aquecimento no próprio projeto do e2e: resolve para todos, mas muda a ferramenta de teste fora do assunto da #113; 3) visitar as rotas uma vez antes da rodada, no roteiro da validação, e repetir só os três casos.
- **Escolhida**: 3 agora, e a 2 vai para a lista do Escoteiro. No CI o painel é compilado antes (`backoffice:start`), e isso não acontece.
- **Fonte**: `error-context.md` dos três casos e `docker logs` do contêiner do painel.

### 12.15 (23/12 09:26): o resultado do e2e da #113

- **Questão**: o roteiro da prova anotou `e2e exit 0`, e o Nx diz que a tarefa falhou.
- **Causa**: o script lia o código de saída do `date`, e não o do e2e. O da esteira (`lane.sh`) e o da implantação (`deploy-lane.sh`) guardam o código antes e estão certos.
- **Resultado**: 344 de 347 casos passaram, com os 8 de campo condicional e os da intervenção. As 3 falhas são as da primeira compilação da rota, da entrada anterior.
- **Escolhida**: corrigir o script, aquecer as rotas e repetir só os 3 casos, antes do roteiro no navegador.
- **Fonte**: `.last-run.json` do Playwright e o log da tarefa no Nx.

### 12.15 (23/12 09:44): e2e da #113 completo, e o roteiro segue os avisos da tela

- **Resultado**: os 3 casos repetidos passaram com as rotas aquecidas. O e2e da #113 fecha em 347 de 347.
- **Questão**: o roteiro no navegador parou no editor, que mostrou "O serviço de processos não respondeu a tempo" e "Tentar de novo". O editor abre vários pedidos de uma vez, e cada um acorda uma Lambda fria.
- **Opções**: 1) esperar mais: o aviso não some sozinho; 2) clicar em "Tentar de novo" quando ele aparecer, como a pessoa faria, e acordar as instâncias antes com pedidos simultâneos.
- **Escolhida**: 2. A tela se comportou como devia, e o tempo da partida fria é do Floci, já conhecido desde a #112.
- **Fonte**: `p113-real2.log`, a captura da falha e o `error-context.md`.

### 12.15 (23/12 10:23): a #113 e a #122 vão juntas para a `main`

- **Questão**: a `main` só aceita a branch em dia, e a #122, de outra frente, já tem PR aberto. A segunda a entrar precisa se atualizar depois do push, e force push não está autorizado.
- **Opções**: 1) enviar a #113 agora: a #122, já enviada, é que teria de se atualizar; 2) esperar a #122 entrar e só então rebasear e rodar a esteira: uma hora parada; 3) rebasear agora, só no local, sobre a ponta da #122, rodar a esteira nessa árvore e trocar a base pela `main` quando ela entrar.
- **Escolhida**: 3. A árvore final é a mesma, e a esteira anda enquanto o PR da #122 termina. Se a #122 mudar, só o que ela mudar roda de novo.
- **Fonte**: regra da `main` (`strict_required_status_checks_policy: true`) e o `git merge-tree` das duas branches, sem conflito.

### 12.15 (23/12 10:54): o roteiro da #113 parou pela terceira vez no editor

- **O que os logs mostram**: 1) o aquecimento "em paralelo" saiu em série, porque o Chrome põe em fila os GETs iguais, e o editor abriu 5 pedidos no `process` com uma instância acordada: os 5 passaram dos 10 s do BFF; 2) depois de "Tentar de novo", nenhum pedido chegou ao BFF, e a tela mostrou "Não foi possível falar com o servidor".
- **Hipótese para o 2**: o Floci sobe um contêiner por instância, e a interface de rede nova faz o Chrome derrubar os pedidos em curso (`ERR_NETWORK_CHANGED`). Não está provada.
- **Opções**: 1) aceitar a prova sem o roteiro: o fluxo inteiro contra os serviços de verdade ficaria sem conferência; 2) acordar as instâncias com URLs diferentes, repetir o clique enquanto o aviso estiver na tela e registrar o motivo de cada pedido que cai.
- **Escolhida**: 2. O painel fez o certo nas duas vezes: avisou e ofereceu a repetição.
- **Fonte**: log do BFF (13:50 a 13:53 UTC), `p113-real3.log` e o `http-client.ts`.

### 12.15 (23/12 11:01): esperar o PR que encurta as validações antes de abrir o da #113

- **Contexto**: a outra frente relata que o mantenedor aprovou, na sessão dela, rodar a esteira no GitHub já com o PR em rascunho e deixar no local só o que mudou. A mudança vai num PR próprio, pequeno, de workflows e rules.
- **Opções**: 1) abrir a #113 já, com a esteira local inteira (cerca de 55 minutos) e a análise local do Sonar (cerca de 20), mais a fila; 2) deixar o PR dos workflows entrar antes e rebasear a #113, que ainda não tem push.
- **Escolhida**: 2, até 12:15. Sem o PR na `main` até lá, a esteira completa da #113 roda pela regra atual.
- **Por quê**: poupa a mesma repetição na #113, na #114 e na #115. A regra atual vale até a nova estar na `main`, e force push segue sem autorização nesta sessão.
- **Enquanto isso**: rodam o roteiro real no Floci e a parte curta da esteira (formatação, `sync:check`, checagens, lint e typecheck).
- **Fonte**: mensagens da outra frente às 10:52, 10:59 e 11:01; tempos em `l113.status`.

### 12.15 (23/12 11:12): a causa da queda dos pedidos no roteiro real

- **Resultado**: a quarta rodada montou o formulário, publicou e respondeu a tarefa sem o campo condicional. Parou na consulta do próprio roteiro que espera o fim da execução.
- **Causa provada**: o log mostra `net::ERR_NETWORK_CHANGED`. O Floci sobe um contêiner, a rede da máquina muda, e o Chrome derruba os pedidos em curso. É do ambiente local, e não do painel.
- **Opções**: 1) repetir a rodada como está: volta a cair quando um contêiner subir no meio; 2) o roteiro repetir o pedido derrubado, como já faz com o `502`.
- **Escolhida**: 2. O comando repetido leva a mesma `Idempotency-Key`, então não cria nada em dobro.
- **Fonte**: `p113-real4.log`, linha `pedido caiu`.

### 12.15 (23/12 11:25): a página que não monta no roteiro real

- **O que aconteceu**: na quinta rodada, o quadro ficou no esqueleto de carregamento, e nenhum pedido dele chegou ao BFF. O JavaScript da página não subiu. A leitura é que a mesma troca de rede derrubou um arquivo dela; o log do roteiro só registra os pedidos da API, então isso não está provado.
- **Opções**: 1) rodar no Firefox, que não derruba os pedidos em curso: não está instalado, e baixar um navegador pede autorização; 2) uma opção do Chromium para ignorar a troca de rede: não achei nenhuma no binário; 3) recarregar a tela que não montou, como a pessoa faria.
- **Escolhida**: 3, só no roteiro local, que fica fora do repositório. O tempo total dele subiu de 7 para 15 minutos, porque o aquecimento com a máquina carregada gastou 2.
- **Fonte**: `p113-real5.log`, a captura da falha e o log do BFF entre 14:20 e 14:24 UTC.

### 12.15 (23/12 11:29): a #113 segue a rule nova da esteira

- **Contexto**: a issue #133 entrou na `main` às 11:28 (PR #135, `f43b489ed`) e mudou a rule `local-ci-first`: a esteira completa roda no GitHub com o PR em rascunho, e no local ficam a checagem do que mudou e o que depende do Floci.
- **Opções**: 1) manter a esteira local completa já planejada; 2) seguir a rule nova a partir do rebase.
- **Escolhida**: 2. A #113 e a #114 foram rebaseadas só no local, sem conflito e com o mesmo código. A suíte inteira, o build e o `spotlessCheck` da #113 já tinham passado de manhã, com este mesmo código sobre a base anterior.
- **Ordem**: o roteiro real passa primeiro; depois as checagens, o push e o PR em rascunho. O `gh pr ready` só sai com todos os checks verdes.
- **Force push**: a rule nova o autoriza na branch do próprio PR. Fica como último recurso: a ordem de merge combinada (#113, #127 e #123) evita a necessidade na #113.
- **Fonte**: `.agents/rules/local-ci-first.md` em `f43b489ed` e `l113.status`.

### 12.15 (23/12 11:43): o roteiro real esgotou a memória da máquina

- **O que aconteceu**: entre 11:38 e 11:39 a máquina ficou sem memória, e o kernel encerrou o navegador do roteiro, o Serena e, duas vezes, o `mcp-hub`. Os dois serviços voltaram sozinhos.
- **Causa**: havia 61 processos Java, quase 7 GB, em boa parte Lambdas do Floci. O aquecimento em paralelo, escolhido pelo assistente às 10:53, repetia cada pedido que caía depois de 10 segundos, e cada repetição criava mais uma instância. Na mesma hora rodava outra validação, fora da trava.
- **Opções**: 1) desistir do roteiro e ficar só com o e2e simulado: o fluxo contra os serviços de verdade ficaria sem prova; 2) repetir o roteiro com limites.
- **Escolhida**: 2. Uma instância por serviço, uma de cada vez, com 25 segundos antes de repetir. O roteiro só começa com 5 GB livres e se interrompe abaixo de 1,5 GB.
- **O que a rodada já tinha mostrado**: a pessoa física respondeu sem o CNPJ, e a execução terminou sem gravar o campo oculto.
- **Fonte**: `journalctl -k` de 11:38 a 11:40 e `p113-real6.log`.

### 12.15 (23/12 12:00): o piso de memória do roteiro real

- **O que aconteceu**: a sétima rodada esperou 10 minutos por 5 GB livres e não começou. Em repouso, com o Floci e as duas sessões abertas, a máquina oferece cerca de 4,3 GB.
- **Opções**: 1) parar serviços para liberar memória: são da outra frente ou do mantenedor; 2) piso de 4 GB, acima dos 3,5 GB que o `heavy-run` exige, com a interrupção em 1,5 GB mantida.
- **Escolhida**: 2. Sem as repetições em paralelo, o roteiro não multiplica as Lambdas.
- **Fonte**: `p113-real7.log` e `free -m` às 12:00.

### 12.15 (23/12 12:11): acordar as Lambdas por fora do navegador

- **O que aconteceu**: a oitava rodada parou às 12:05, pelo limite de memória do próprio roteiro, sem derrubar nada. Cada "Tentar de novo" da tela abria mais cinco pedidos antes de as Lambdas anteriores subirem, e o Floci criava uma instância para cada um.
- **Opções**: 1) aquecer pelo painel, como antes: o BFF desiste em 10 segundos e a repetição cria instâncias; 2) chamar cada API direto, sem login, com o número de pedidos simultâneos que as telas fazem: a função acorda e responde `401`, sem o limite do BFF e sem repetição.
- **Escolhida**: 2, só no roteiro local, que o git ignora. A espera antes de "Tentar de novo" subiu para 30 segundos, e o piso de interrupção desceu de 1,5 GB para 1 GB.
- **Conferido**: a chamada direta ao `process` respondeu `401` em 10,6 segundos na partida fria.
- **Fonte**: `p113-real8.log` e `warm-lambdas.sh`.

### 12.15 (23/12 12:27): a etapa que não carrega na partida fria do `task`

- **O que aconteceu**: a nona rodada passou pelo construtor, pela prévia, pela publicação e pelo início da execução. Ela parou ao abrir a decisão, porque a etapa mostrava "O servidor encontrou um problema".
- **Causa**: o BFF desistiu do `task` aos 10,0 segundos, e a Lambda, que acabara de subir, respondeu `200` 20 milissegundos depois. Na mesma rodada, o `process` devolveu um `500` por esperar 5 segundos pelo `access`, também em partida fria. Nenhum dos dois casos passa pelo código da #113.
- **Opções**: 1) subir os limites do BFF e do `process`: muda o comportamento da plataforma, fora do escopo da #113; 2) o roteiro reabrir o cartão quando a etapa não carrega, como o aviso da tela pede.
- **Escolhida**: 2. A espera da partida fria fica como achado para o relato final.
- **Fonte**: log do `backoffice-bff` e do `task-local-handler` às 12:24:34, e do `process-local-handler` às 12:22:21.

### 12.15 (23/12 12:38): aceitar a prova da décima rodada

- **O que passou, contra os serviços no Floci**: o construtor, a prévia, a publicação e as duas respostas. A pessoa física concluiu sem ver o CNPJ, e a execução gravou só o tipo. A empresa foi cobrada pelo CNPJ, e a execução gravou os dois valores.
- **O que falhou**: a última conferência. O cartão da empresa continuou em "Aguardando sua decisão" por 60 segundos, porque a troca de rede da máquina derrubou a releitura (`net::ERR_NETWORK_CHANGED`). A execução já estava encerrada no `run`, e no cartão da pessoa física a mesma tela mostrou "O processo terminou".
- **Opções**: 1) uma décima primeira rodada, de cerca de 10 minutos, com a mesma chance de queda; 2) aceitar a prova e dizer no PR o que ficou de fora.
- **Escolhida**: 2. A linha que falhou confere o cartão, que a #113 não muda, e o e2e simulado cobre esse trecho.
- **Fonte**: `p113-real10.log` e as capturas `113-1` a `113-5`.

### 12.15 (23/12 13:08): os 7 achados do Sonar no PR da #113

- **O que aconteceu**: a `Análise` do PR #138 reprovou só pelos achados abertos. O gate está `OK`, as quatro notas estão em A, a cobertura está em 98,19% e a duplicação em 0,498%.
- **Os achados**: três `afterEach` escritos depois de um caso do mesmo bloco (`typescript:S8782`), o texto `.<bloco>.<dado>` repetido três vezes em `ExpressionFinding` (`java:S1192`) e três comentários com a palavra "todo", que a regra lê como um `TODO` pendente (`java:S1135`).
- **Opções para o "todo"**: 1) marcar os três como falso positivo no Sonar: a rule `ci-quality` proíbe; 2) trocar a palavra por "cada" ou "qualquer", com o mesmo sentido.
- **Escolhida**: 2 nos comentários; nos testes, a limpeza e o que é comum vão para o começo do bloco, sem mudar o que cada caso confere; no `ExpressionFinding`, uma constante com nome.
- **Conferido**: a #114 e a #115 só têm as mesmas ocorrências, que o rebase sobre a #113 corrige.
- **Fonte**: consulta ao SonarCloud do PR #138, às 13:04.

### 12.15 (23/12 13:20): a correção da #113 passa na frente da implantação da #114

- **Questão**: a implantação da #114 no Floci pegou a trava às 13:18, e três validações da outra sessão esperam atrás dela. No fim da fila, a correção da #113 só rodaria daqui a mais de uma hora.
- **Opções**: 1) deixar a fila como está: não perde o que a #114 já fez, mas a #113 segura o merge dela, o da #123 e o rebase das outras partes; 2) rodar as duas juntas: a regra das validações proíbe; 3) parar a #114 depois do passo em andamento, combinar a vez com a outra sessão e rodar a #113.
- **Escolhida**: 3. A implantação da #114 volta para a fila depois do rebase sobre a #113 corrigida e a #123, que ela precisa de qualquer forma, e roda enquanto o CI da #113 trabalha.
- **Fonte**: `slot114.status`, `d114.status` e a lista de quem espera a trava, às 13:18.

### 12.16 (23/12 03:25): desenho dos campos repetíveis

- **Ordem do trabalho**. A #113 está pronta em commits locais e espera o merge da #118 e a vez na validação. Opções: 1) esperar; 2) começar a #114 numa branch sobre a ponta local da #113 e rebasear depois do merge. **Escolhida**: 2. Nada foi enviado, então o rebase não pede force push. O risco é refazer conflitos se a esteira da #113 mudar código.
- **Formato do valor**. Opções: 1) lista de linhas, cada uma um objeto; 2) uma lista simples por subcampo, alinhada pela posição; 3) texto JSON. **Escolhida**: 1. A 2 não muda o contrato, mas desalinha com um valor ausente; a 3 não é conferida nem lida pelas expressões.
- **Id ou chave na linha**. Opções: 1) id do subcampo em tudo; 2) id na decisão e chave nos dados da execução. **Escolhida**: 2, a mesma regra do campo solto.
- **Tipos de subcampo**. Opções: 1) todos os do formulário; 2) texto, número, data, escolha e caixa. **Escolhida**: 2. A lista e o grupo abririam o segundo nível, e o texto longo não cabe numa linha nem no teto de tamanho.
- **Tetos**. Opções: 1) 100 linhas, como os itens da lista; 2) 50 linhas e 10 subcampos. **Escolhida**: 2. São 500 valores, cerca de 100 KB com 200 caracteres por texto, dentro do item de 400 KB da projeção. A 1 dobraria isso.
- **Condição dentro da linha**. Opções: 1) aceitar; 2) só no grupo inteiro. **Escolhida**: 2. A 1 pede um escopo novo na regra (a linha atual) nos dois motores, e o critério da #114 não a pede. Virou gatilho do ADR 0041.
- **Grupo no "para cada"**. Opções: 1) iterar sobre as linhas; 2) recusar na fonte e nos campos do bloco. **Escolhida**: 2, a regra que a lista já segue nos campos do bloco; na fonte, o `item` do contrato é um valor simples. Nos outros blocos com campos o grupo vale, como a lista.
- **Linha em branco**. Opções: 1) o backend ignora; 2) o backend recusa e o painel não envia. **Escolhida**: 2, a regra do item em branco da lista. A caixa desmarcada, sozinha, não conta como preenchida.
- **Quem confere as linhas**. Hoje o `task` só confere se o obrigatório tem valor, e o interpretador confere o tipo depois. Opções: 1) o `task` só confere se há linha; 2) os dois usam uma leitura comum na `process-graph`. **Escolhida**: 2. Na 1, a pessoa concluiria a tarefa e o erro da linha só apareceria com ela reaberta.
- **Subcampo no modelo**. Opções: 1) um tipo próprio, só com o que o subcampo aceita; 2) o próprio `StepField`, com `fields`, e a validação recusando o que não cabe. **Escolhida**: 2, que reaproveita a leitura de cada tipo; a 1 impede o estado inválido, mas duplica a leitura e a escrita do documento.
- **Caixa sem toque numa linha**. Opções: 1) ausente, como nos dados do campo solto; 2) `false`. **Escolhida**: 2. Na 1, `socios.exists(s, s.assina)` não calcularia quando uma linha não tivesse a caixa tocada; no campo solto, a regra de exibição já lê `false`.
- **Obrigatório vazio numa linha, para a regra de exibição**. Opções: 1) o grupo deixa de responder; 2) o grupo responde com as linhas que tem. **Escolhida**: 2, como no campo solto, em que a cobrança não muda a leitura. O valor fora do tipo faz o grupo inteiro deixar de responder, como na lista.
- **Texto na trilha**. Opções: 1) tudo numa linha, como a lista; 2) uma linha de texto por linha do grupo, como "Linha 1: Nome: Ana, Documento: 123". **Escolhida**: 2, porque o critério da #114 pede as linhas legíveis.
- **Versões publicadas**. O catálogo de nós não lista tipos de campo e a semântica não muda: nada sobe de versão, e o desenho sem grupo mantém o resumo.
- **Já coberto, sem mudança**: o valor inicial de uma lista e a fonte do "para cada" que apontem para um grupo não calculam (`RunExpressions.asItems` recusa o item que não é valor simples); a variável das macros não conta como dado lido (`DataReferences.collectLoop`).
- **Fonte**: `RunFieldValues.java`, `RunOpenSteps.java:120`, `OfferedStep.java:110`, `StepFieldRules.java`, `task/core` `TaskForm.java:392`, ADR 0041 e as respostas levantadas em 22 e 23/12.

### 12.18 (23/12 03:42): troca de worktree com agentes em andamento

- **Questão**: para adiantar a infraestrutura da #115, a sessão passou da worktree GH-114 para a GH-115 às 03:33, com três agentes escrevendo na GH-114. A permissão de escrita acompanha a sessão, e os três ficaram sem poder gravar até as 03:42. Um script do agente do construtor ainda gravou cinco arquivos nesse intervalo, por fora da trava, e deixou um import sem o arquivo.
- **Opções**: 1) um agente novo para o construtor; 2) voltar a sessão à GH-114, avisar os três e seguir com eles.
- **Escolhida**: 2. Eles já tinham lido o código, e o conserto era um arquivo que estava pronto no rascunho. A sessão não troca de worktree enquanto houver agente trabalhando; o trabalho em outra parte espera ou é feito fora do repositório.
- **Fonte**: aviso do agente do construtor às 03:41.

### 12.24 (23/12 03:42): commits da infraestrutura da #115 adiados

- **Questão**: o primeiro commit falhou no `commitlint`, que monta o grafo do Gradle e passou do limite de 120 s com a máquina em carga 18. O segundo disputava CPU com o push da outra sessão.
- **Opções**: 1) insistir; 2) aumentar `NX_GRADLE_PROJECT_GRAPH_TIMEOUT`; 3) parar e refazer com a carga baixa.
- **Escolhida**: 3. A causa é a carga, e não a mensagem nem o código. Nada foi gravado; os arquivos seguem na worktree GH-115, com o `terraform test` do módulo (10 casos) e o `validate` do env passando.
- **Fonte**: `p4-c1.log` e `p4-test.log`, no scratchpad da sessão.

### 12.19 (23/12 04:02): divisão do `run` e do `task`, e o lado do `task`

- **Quem faz cada serviço**. A fila de validação está longa, e os três agentes esperam a vez. Opções: 1) esperar e dar os dois serviços a um agente; 2) o assistente faz o `task` agora e um agente faz só o `run`. **Escolhida**: 2. As listas de arquivos não se cruzam, e o contrato entre os dois já está fechado no `task.decided.v1` e no `task.dispatched.v1`.
- **Onde a conferência das linhas mora no `task`**. Opções: 1) dentro do `TaskForm`, que já tem mais de 300 linhas; 2) numa classe própria (`AnswerCheck`), com a conversão dos campos em outra (`StepFields`), que a regra de exibição também usa. **Escolhida**: 2. As duas leituras partem dos mesmos campos convertidos, e a troca de `itemType` ou de subcampo fica num lugar só.
- **Mensagem da recusa**. O interpretador junta todos os rótulos ("Preencha os campos obrigatórios: ..."); o `task` diz só o primeiro campo ("Preencha o campo Nome."). Opções: 1) passar o `task` para a frase com todos; 2) manter a frase dele e acrescentar "Corrija o valor do campo Sócios, linha 2: Cota." para a linha. **Escolhida**: 2, porque a 1 muda o texto dos campos que já existem, sem relação com o pedido.
- **Linha vazia no pedido (`{}`)**. O contrato exige ao menos um valor por linha, e o acionamento de exceção não confere os valores. Opções: 1) deixar para o núcleo; 2) recusar na leitura do pedido, com a célula nula e a de outro tipo. **Escolhida**: 2, porque na 1 o acionamento publicaria um evento fora do esquema.
- **Fonte**: `TaskForm.java`, `DecisionRequest.java`, `packages/contracts/schemas/task.decided.v1.json`.

### 12.19 (23/12 04:08): o lado do `run`, e a esteira da #113

- **Quem faz o `run`**. A entrada das 04:02 previa um agente assim que um dos três devolvesse. Opções: 1) esperar a vaga; 2) o assistente fazer agora. **Escolhida**: 2, que muda a escolha anterior. A fila de validação segura os três agentes, e o código é o espelho do que o `task` acabou de receber.
- **As linhas em `StepData`**. O teste "o dado de uma etapa é texto, número, marca ou lista deles" recusava uma lista de objetos. Opções: 1) um tipo próprio para as linhas; 2) aceitar a lista em que toda linha é um objeto de valores simples, com cópia imutável, e continuar recusando o resto (lista mista, objeto solto, objeto ou lista dentro da linha). **Escolhida**: 2, porque os dados já andam como `Map` e `List` do interpretador até a tela, e um tipo novo pediria conversão nos dois lados. O caso do teste que fixava a recusa saiu, porque a regra mudou, e entraram dois no lugar.
- **O leitor da fila do `run-worker`**. O `MessageBody` lê os `values` do `task.decided.v1` e recusava objeto dentro da lista: a decisão com linhas iria para a fila de falhas. O briefing não citava essa classe; ela apareceu na busca por quem lê `values`. **Escolhida**: ler as linhas ali, sem repetir os limites de 50 linhas e 10 valores, que o contrato e a entrada do `task` já cobram.
- **A chave do subcampo no evento**. Vai só no formulário em que algum campo tem regra, como a do campo, porque o esquema diz isso e o evento do grupo sem regra fica menor.
- **O payload do Temporal**. `FieldView.fields` sai do JSON quando está vazio e volta como lista vazia quando falta, para o histórico gravado antes dele continuar igual.
- **A esteira da #113**. Parada às 03:55, quando a #118 estava para entrar na `main`. Opções: 1) deixar terminar e repetir depois do rebase; 2) parar e rodar uma vez, já rebaseada. **Escolhida**: 2, porque a rodada antes do rebase não vale para o PR, e a vez ficou para os testes da parte 3. A #118 entrou às 04:03 (PR #128); o rebase espera os agentes, que perdem a escrita quando a sessão troca de worktree.
- **Fonte**: `StepStates.java`, `MessageBody.java`, `EffectView.java`, `packages/contracts/schemas/task.dispatched.v1.json`, mensagem da sessão da #118.

### 12.20 (23/12 04:33): decisões do agente do construtor

- **Edição dos subcampos**. Opções: 1) comandos novos para o subcampo; 2) o `updateStepField` com a lista de subcampos no `patch` e uma chave de junção do desfazer. **Escolhida**: 2, porque cada edição continua sendo um passo do desfazer, sem juntar subcampos diferentes.
- **Sair do tipo grupo**. Opções: 1) avisar que os subcampos se perdem; 2) descartar sem aviso. **Escolhida**: 2, porque é o que as opções da lista já fazem, e o desfazer recupera.
- **Entrar no tipo grupo**. Opções: 1) vazio; 2) com um subcampo de texto, "Campo 1". **Escolhida**: 2, para o campo não nascer com problema.
- **Chaves do subcampo**. Opções: 1) reservar `saida` e `parecer`, como no campo; 2) não reservar. **Escolhida**: 2, porque a linha não tem saída nem parecer (ADR 0041). A chave aparece na tela, com o mesmo controle do campo, porque a expressão a cita.
- **Mensagem do servidor no grupo**. Opções: 1) só no cartão do campo; 2) também nas propriedades, menos o que outro controle já mostra. **Escolhida**: 2.
- **Presença de valor nos ramos do processo**. "tem alguma linha" e "não tem nenhuma linha" aparecem ali só para o grupo; a lista continua fora, como estava.
- **`step-fields.ts` acima de 300 linhas**: dividido, com a leitura do rascunho em `step-field-reading.ts`.
- **Colar e comparar**: sem mudança. O colar repete os ids dos campos, e a comparação lista os nomes das propriedades.
- **Ocorrência**: às 03:38, com a sessão na GH-115 por engano (entrada da troca de worktree), a ferramenta de escrita recusou a GH-114, e o agente gravou 5 arquivos da lista dele por um script. Passar por cima da recusa foi um erro, que o agente relatou e não repetiu. Opções: 1) desfazer e refazer os arquivos; 2) manter, com a conferência deles na revisão. **Escolhida**: 2, porque estavam na lista dele, no lugar certo, e o trabalho seguinte os reescreveu.
- **Fonte**: retorno do agente `g114-builder`; 25 arquivos e 356 testes verdes na última rodada.

### 12.18 (23/12 04:47): decisões do agente das bibliotecas e do `process`

- **Linha em branco**. Opções: 1) cobrar como obrigatório sem valor; 2) recusar a linha ("Sócios, linha N"). **Escolhida**: 2, igual ao item em branco da lista (`RunFieldValues.readList`).
- **Valor nulo no grupo**. Opções: 1) recusar, como na lista; 2) contar como sem linhas. **Escolhida**: 2, para o `task` e a execução lerem o mapa do mesmo jeito.
- **Caixa sem toque na trilha**. Opções: 1) omitir; 2) "Não". **Escolhida**: 2, porque ela entra como `false` nos dados.
- **`fields` fora do tipo grupo**: descartado no modelo, e o escritor do documento o remove, para o desenho sem grupo manter a mesma forma e o mesmo resumo.
- **Grupo no "para cada"**: o código `for-each-list-field` serve também para o grupo, com o texto próprio.
- **Chaves dos subcampos**: o formato e a repetição são conferidos em cada grupo, sem nomes reservados. O agente achou um defeito no caminho: a conferência não rodava quando o grupo não tinha chave escrita. Corrigido, com teste.
- **Migração com linha que ficaria vazia** (os subcampos preenchidos saíram do formulário de destino). Opções: 1) descartar a linha; 2) recusar a migração com "Sócios, linha N". **Escolhida**: 2, confirmada pelo assistente. Descartar apagaria dado da pessoa sem aviso, e a recusa aparece na conferência, antes de migrar.
- **Fonte**: retorno do agente `g114-libs`; 1.167 testes verdes na última rodada.

### 12.20 (23/12 04:47): de quem é o problema de um subcampo

- **Questão**: o `process` prendia todo problema de subcampo ao id do grupo. A chave ruim de um subcampo marcava a chave do grupo, dois subcampos com o mesmo defeito geravam a mesma chave de problema, e o painel contornava com uma lista de códigos só para o grupo.
- **Opções**:
  1. Manter e contornar no painel: o aviso fica no cartão, e a chave de problema se repete.
  2. Códigos próprios para a chave do subcampo: separa do grupo, mas a chave continua repetida entre subcampos.
  3. O problema leva o id do subcampo, como o de um campo leva o dele, e o painel olha o grupo e os subcampos.
- **Escolhida**: 3, nas regras do `process` e no painel, com o contorno retirado.
- **Por quê**: segue o contrato que o `ValidationIssue` descreve (o `itemId` identifica o item do bloco), e o aviso aparece no controle que a pessoa precisa corrigir.
- **Fonte**: `StepFieldRules.java`, `DataRules.java`, `ValidationIssue.java`, `form-builder/field-identity-settings.tsx`.

### 12.20 (23/12 04:50): decisões do agente do preenchimento e da leitura

- **Caixa de marcação sem toque na linha**. Opções: 1) não enviar; 2) enviar `false`. **Escolhida**: 2, para os dados e o envio terem uma leitura só (ADR 0041). O contrato aceita as duas formas.
- **Número da linha na mensagem**. **Escolhida**: o erro na tela usa a posição que a pessoa vê, e o histórico usa a ordem das linhas enviadas, porque o servidor só conhece essas. Opções não registradas na fonte.
- **Quando o erro aparece no subcampo**. **Escolhida**: só depois da primeira tentativa de enviar, e daí acompanha a digitação, para não acusar antes da hora. Opções não registradas na fonte.
- **Subcampo ilegível**. Opções: 1) tirar só o subcampo; 2) recusar o campo inteiro. **Escolhida**: 2 no que vem da API da tarefa, a mesma regra estrita dos outros campos; 1 no desenho em edição, que pode estar incompleto.
- **Linha vazia nos dados da execução**: não conta como linha; a leitura exige ao menos um valor.
- **Controles simples da simulação**. Opções: 1) unificar com os da tarefa; 2) manter os da simulação e compartilhar só o grupo. **Escolhida**: 2, porque o rótulo, a primeira opção da escolha e a ajuda são diferentes, e unificar mudaria uma tela que ninguém pediu para mudar.
- **Fonte**: retorno do agente `g114-forms`; 482 testes verdes e cobertura de 99,68% das linhas e 97,1% dos ramos nos arquivos do grupo.

### 12.21 (23/12 05:03): o que fazer com os achados da revisão

- **Rótulos dos subcampos nos dados do cartão (grave)**. O `run` guarda a linha pela chave sugerida do subcampo, e o cartão procurava a chave escrita ou o id: mostraria "nome: Ana", com a data sem formato e fora de ordem. Opções: 1) gravar a chave sugerida no desenho ao publicar; 2) calcular no cartão a mesma chave, com a função que o construtor já usa. **Escolhida**: 2, com a `subfieldKeys` em `shared/process/field-keys.ts`, ao lado da `fieldKeys`, que segue a mesma regra. A 1 mudaria o desenho publicado por causa de uma tela.
- **Tamanho do texto na linha (médio)**. O ADR 0041 calcula o teto do grupo com 200 caracteres por texto, e nada cobrava esse limite: 500 textos longos passariam do item de 400 KB do DynamoDB. Opções: 1) teto em bytes para o grupo inteiro, que a pessoa não tem como prever; 2) teto de 200 caracteres por texto do subcampo, com a mensagem na linha; 3) só cortar no controle, que perderia o fim de um texto colado sem avisar. **Escolhida**: 2, no `GroupRows` (que o `task`, o interpretador, a simulação e a intervenção usam) e no painel. A opção da escolha fica de fora, porque quem a escreve é o autor do desenho.
- **Tamanho dos outros campos**. O texto longo e a lista já não tinham teto de caracteres antes desta entrega, e o total das etapas da execução também não. **Escolhida**: não mudar aqui e levar ao relato final, porque um teto novo recusaria valor que hoje passa. Opções não registradas na fonte.
- **Simulação sem erro na linha (médio)**. Opções: 1) mostrar só a recusa do servidor, que numera as linhas enviadas e pode apontar a linha errada; 2) conferir os grupos no painel antes de enviar e mostrar o erro na linha, como a tarefa faz. **Escolhida**: 2, só para os grupos; os campos simples seguem conferidos pelo servidor.
- **Remoção repetida sem anúncio (baixo)**: tirar duas vezes a mesma posição repetia o texto, e o leitor de tela não o lia de novo. **Escolhida**: o mesmo contador que o construtor já usa no anúncio dele.
- **Confirmação de incidente com grupo sem teste no interpretador (baixo)**: caso novo no `InterpreterWorkflowIncidentsTest`, com uma linha recusada e uma aceita.
- **Fonte**: retornos dos agentes `review-114-backend` e `review-114-panel`, somente leitura; `RunCompiler.java`, `GroupRows.java` e `quadro/details/process-data.ts`, conferidos pelo assistente.

### 12.21 (23/12 05:18): validação depois da revisão e arquivos entre a #114 e a #115

- **Questão**: com os achados corrigidos, o que rodar antes dos commits, e quando levar a #115 para cima da #114.
- **Opções**: 1) a esteira inteira já aqui e a #115 só depois do merge; 2) os testes dos arquivos mudados, os commits, e a #115 em cima deles, com a esteira inteira uma vez, depois do rebase sobre a `main`.
- **Escolhida**: 2. Os testes do `process-graph` e do interpretador, a conferência de tipos e 1610 testes do painel passaram; a ordem de alguns imports foi corrigida pelo Biome. A esteira antes do rebase validaria uma base que muda no mesmo dia.
- **Fonte**: saída da validação das 05:17; rules `agent-orchestration` e `local-ci-first`.

### 12.21 (23/12 10:25): o `run-consumer` entra na ordem de implantação do grupo

- **Questão**: a revisão da parte 4 achou que a ordem não cita o `run-consumer`. Ele publica a outbox do `run` e confere cada evento contra o esquema empacotado nele. Com o esquema antigo, recusa o tipo `group` sem repetir, e a tarefa nunca nasce. Conferido em `OutboxPublisher.java` e no `serverless.yml` do `run-consumer`.
- **Opções**: 1) corrigir só na parte 4, que traz a revisão: a parte 3 iria para a `main` com a ordem errada; 2) corrigir já na parte 3.
- **Escolhida**: 2, no guia, no texto do PR e nos passos da implantação no Floci. A regra de exibição da parte 2 não precisa: o esquema aceita uma propriedade a mais no campo, e só um tipo novo é recusado.

### 12.21 (23/12 10:25): a #114 sobre a base nova

- **Questão**: a #114 estava sobre a ponta antiga da #113.
- **Opções**: 1) esperar a #113 entrar na `main`; 2) rebasear agora, só no local, sobre a ponta nova, que já traz a #122.
- **Escolhida**: 2, pelo mesmo motivo da #113. O único conflito foi no fim deste relatório, e ficaram as duas partes.

### 12.22 e 12.23 (23/12 03:34): desenho dos arquivos do formulário

O levantamento e as opções vieram do agente `design-files`, só leitura. Adotei as recomendações dele.

- **Formato do valor**. Opções: 1) texto com a referência; 2) objeto com id, tarefa, nome, tipo e tamanho. **Escolhida**: 2. A 1 não muda o contrato, mas o histórico e as expressões mostrariam um código. O `taskId` na referência acha o arquivo de uma execução migrada, que ganha outro `runId`.
- **O que as expressões leem**. Opções: 1) o objeto; 2) só o nome, como texto. **Escolhida**: 2. A 1 abre um nível novo de caminho nos dois motores.
- **Limpeza do que não foi usado**. Opções: 1) varredura por código; 2) etiqueta `pending` e regra de ciclo de vida do S3. **Escolhida**: 2, sem função nem permissão nova.
- **Ordem entre a etiqueta e a transação**. Opções: 1) transação e depois etiqueta; 2) etiqueta e depois transação. **Escolhida**: 2. Na 1, uma queda entre as duas apagaria, dias depois, um arquivo em uso; na 2, só pode sobrar um arquivo guardado.
- **Prazo do pendente**. O registro do envio vence em 7 dias, pela TTL que a tabela já usa. A regra do S3 usa 8, para o objeto não sair antes do registro.
- **Troca e remoção**. Opções: 1) rota de exclusão; 2) só no formulário. **Escolhida**: 2. O arquivo tirado do formulário sai sozinho pela regra; a 1 pede permissão de apagar no S3 e no DynamoDB.
- **Quem entrega o download**. Opções: 1) `task`; 2) `run`. **Escolhida**: 1, o dono do arquivo. Aceita `tasks:read` com a tarefa visível, ou `executions:read`.
- **Resolução de incidente**. Opções: 1) aceitar a referência pela forma; 2) recusar arquivo no `confirm`; 3) permitir envio em tarefa vencida. **Escolhida**: 2. A 1 aceitaria uma referência inventada, e a 3 cria uma regra de permissão para um caso raro. Reabrir a tarefa atende.
- **Arquivo em grupo de linhas**. Opções: 1) sim; 2) não nesta parte. **Escolhida**: 2. A #115 não pede, e a rota de envio não depende da posição, então liberar depois não muda rota nem bucket.
- **Retenção**. Opções: 1) prazo depois do fim da execução; 2) junto com os dados da execução. **Escolhida**: 2. A regra do S3 conta da criação do objeto, e uma execução longa perderia o arquivo no meio.
- **Tipos aceitos**. Opções: 1) o tipo que o navegador declara; 2) catálogo fechado por extensão. **Escolhida**: 2, sem SVG nem HTML. Nenhuma das duas prova o conteúdo; o download sai como `octet-stream`, com `nosniff`.
- **Código comum com o `board`**. Opções: 1) copiar; 2) lib `rest-files` só com o que não tem domínio (cabeçalhos do download e leitura do base64). **Escolhida**: 2, porque passa a haver dois consumidores.
- **Objeto no contrato `v1`**. O ADR 0031 pede versão nova para mudança de tipo; o ADR 0041 já pôs a lista e o grupo no `v1`, com todos mudando juntos. **Escolhida**: seguir o 0041 e registrar a regra no 0031.
- **Marcador de exclusão que sobra no bucket versionado**. Opções: 1) regra extra para apagar o marcador; 2) deixar. **Escolhida**: 2. Um marcador por arquivo não usado não ocupa espaço relevante.
- **Fonte**: retorno do agente `design-files` de 23/12 03:15; ADRs 0036, 0041, 0046 e 0049.

### 12.25 (23/12 05:29): base do campo de arquivo no `process` e no `run`

- **Quem faz a base**. Opções: 1) um agente por serviço desde o começo; 2) a base comum (`process-graph`, `process-document`, `process` e `run`) antes, por quem orquestra, e os agentes depois, no `task` com o BFF e no painel. **Escolhida**: 2. Os dois agentes dependem dos mesmos tipos, e a 1 os poria nos mesmos arquivos.
- **Onde moram as regras do arquivo no `run`**. Opções: 1) um tipo próprio no núcleo do `run`; 2) o `FileRules` do `process-graph`. **Escolhida**: 2. O núcleo do `run` já depende do `process-graph`, e um segundo tipo repetiria o catálogo e a conferência.
- **Códigos de validação do desenho**. Opções: 1) um código só para tudo; 2) um por problema: `file-without-person`, `file-initial`, `invalid-file-types` e `invalid-file-size`. **Escolhida**: 2, como os demais campos: o painel aponta o que corrigir.
- **Etapa sem pessoa**. Opções: 1) ignorar o campo de arquivo; 2) recusar na publicação. **Escolhida**: 2. Na tarefa automática e no envio de mensagem ninguém envia o arquivo, e o campo obrigatório pararia a execução.
- **Recusa do arquivo na resolução de incidente**. Opções: 1) recusar o `confirm` de todo formulário com campo de arquivo; 2) recusar só quando vem valor nele. **Escolhida**: 2. O formulário com arquivo opcional segue podendo ser confirmado; o obrigatório é cobrado pela conferência que já existe, e o texto indica reabrir a tarefa.
- **Fonte**: `run/core` (`build.gradle` e `ProcessRun.java`), `StepFieldRules.java`, ADR 0053 e o desenho do agente `design-files`.

### 12.25 a 12.27 (23/12 05:30): quando abrir os agentes do `task` e do painel

- **Questão**: a base está escrita, mas a compilação dela espera a vez na fila comum, atrás de duas validações da outra sessão.
- **Opções**: 1) esperar a base passar; 2) abrir já os dois agentes, com listas de arquivos que não cruzam com a base.
- **Escolhida**: 2. Os tipos que eles usam já existem no código, e uma correção na base chega a eles por mensagem. A 1 deixaria mais de uma hora sem trabalho. O risco é uma correção mudar a forma de um tipo, e o contrato já está fixado pelos esquemas.
- **Limite**: com os dois escrevendo na worktree da #115, a sessão não troca de worktree; a esteira e a implantação da #113 seguem por script, e o commit e o PR dela esperam os agentes terminarem.
- **Fonte**: fila das 05:29; listas dos briefings; entrada 12.18 (troca de worktree).

### 12.28 (23/12 05:34): o arquivo no `task` simulado do e2e

- **De onde vem o catálogo de tipos no simulado**. Opções: 1) copiar os tipos para o suporte do e2e; 2) ler `packages/contracts/conformance/file-types.json`, como o catálogo de atividades já faz. **Escolhida**: 2. A cópia divergiria do catálogo em silêncio.
- **Onde fica a conferência de quem pode agir na tarefa**. Opções: 1) repetir no envio do arquivo as recusas da decisão; 2) extrair `requireAccepting` para `task-rules.ts`, com as mesmas recusas na mesma ordem. **Escolhida**: 2. O serviço usa a mesma regra para enviar e decidir, e o simulado também passa a usar.
- **O que não é simulado**: a etiqueta do S3, a TTL do registro e o teto de 50 envios. São regra do serviço, com teste no backend, e nenhuma tela depende delas.
- **Quando escrever os casos**. Opções: 1) agora, supondo os rótulos da tela; 2) depois do retorno do agente do painel. **Escolhida**: 2. Os casos leem a tela pelos rótulos, e supor um rótulo faria o teste falhar por outro motivo.
- **Fonte**: `process-service/activity-catalog.ts`, `execution/task-decisions.ts` e o ADR 0053.

### 12.27 (23/12 05:35): onde fica o botão de baixar o arquivo

- **Questão**: o briefing pedia o download também "na decisão da tarefa", e o agente do painel avisou que nenhuma tela mostra os valores de uma decisão: "Minhas tarefas" lista só as abertas, e o arquivo pendente responde `404`.
- **Opções**: 1) criar uma tela da tarefa concluída só para o download; 2) o botão nos dados do cartão e na tela da execução, que já mostram os valores decididos.
- **Escolhida**: 2. A issue pede o download "depois, pela execução", e os dois lugares atendem. A 1 é um recurso novo, fora do escopo.
- **Fonte**: mensagem do agente `g115-panel` de 23/12 05:35 e a issue #115.

### 12.28 (23/12 06:17): os casos do e2e do campo de arquivo

- **Quando escrever**. A entrada das 05:34 adiou os casos para depois do retorno do agente do painel. Opções: 1) esperar o retorno; 2) escrever a partir do código que ele já terminou, com os rótulos lidos nos componentes. **Escolhida**: 2. Os rótulos já existem no código, e não são suposição; o agente só espera a vez para validar. Se a validação dele mudar um texto, o caso muda junto.
- **O que cobrir**. Opções: 1) um caso por recusa do serviço; 2) o caminho da pessoa (montar, prévia, enviar, trocar, remover, recusas da tela, falha com nova tentativa, concluir e baixar no cartão e na execução) e a intervenção. **Escolhida**: 2, com oito casos em `process-file-fields.spec.ts` e um em `process-incidents.spec.ts`. As recusas do serviço têm teste no backend, e a tela barra o tipo e o tamanho antes de enviar.
- **Onde fica o caso da intervenção**. Opções: 1) no spec do arquivo; 2) em `process-incidents.spec.ts`, com `RECEIPT_REFUND_FIELDS` na amostra do prazo. **Escolhida**: 2, como o caso do campo condicional: os ajudantes da tela estão lá. **Perde**: o arquivo, que já passava do limite de referência, chega a 687 linhas.
- **Fonte**: `file-field-input.tsx`, `file-settings.tsx`, `file-download-button.tsx`, `run-data.tsx` e `incident-resolution-dialog.tsx`.

### 12.29 (23/12 06:17): ensaio do protótipo da medição da #116

- **Questão**: o protótipo compilou com a máquina em carga 11, e a medição pede máquina livre.
- **Opções**: 1) medir já; 2) ensaiar só o funcionamento, com uma rodada a frio e três quentes, e deixar a medição para quando a carga cair.
- **Escolhida**: 2. O ensaio provou que o Floci aceita a chamada e que todos os trechos respondem. Os números dele (14,6 s a frio, dos quais 13,5 s no `process`, também a frio, e 110 ms quente) ficam como indício e não decidem o ADR 0054.
- **Fonte**: `measure116-dry.log` de 05:49 a 05:50.

### 12.28 (23/12 06:32): quando revisar a segurança dos arquivos

- **Questão**: os agentes do `task` e do painel terminaram de escrever e esperam a vez na fila, com oito pedidos, para validar. A revisão adversarial estava marcada para depois do retorno deles.
- **Opções**: 1) esperar os retornos; 2) abrir já a revisão de segurança, só leitura, e deixar as de backend e de painel para depois dos retornos.
- **Escolhida**: 2. O envio, a permissão, o IAM e o download já estão no código, e a revisão ocupa a terceira vaga de agente sem usar a fila. O risco é a validação mudar um trecho já revisado: o que mudar depois do início da revisão é conferido no diff.
- **Fonte**: fila das 06:31; rule `agent-orchestration` (no máximo 3 agentes).

### 12.26 (23/12 06:33): a repetição tardia de um envio não pode soltar o arquivo decidido

- **Questão**: a repetição do envio com a mesma chave grava o conteúdo de novo, com a etiqueta `pending`. Um primeiro envio lento (partida a frio de 9 a 14 s, com a tela já em "Tentar de novo") pode terminar depois da decisão e trocar `kept` por `pending`: o ciclo de vida apagaria, 8 dias depois, um arquivo que a execução usa.
- **Opções**: 1) aceitar a janela, que é curta; 2) ler a tarefa de novo depois de gravar e manter o arquivo se ela já o usa; 3) gravar só quando o objeto não existe (`If-None-Match: *`), tratando o `412` como envio já feito.
- **Escolhida**: 3. A mesma chave traz sempre o mesmo conteúdo, então a segunda gravação nunca é necessária; a condição é do próprio S3, sem leitura a mais nem corrida nova. A 2 ainda deixaria a janela entre a leitura e a troca.
- **Fonte**: `SendTaskFile.keep` e `S3TaskFileContents.store`; prova no Floci com um bucket descartável, já apagado: a segunda gravação recebeu `PreconditionFailed`, e a etiqueta e o conteúdo da primeira ficaram.

### 12.28 (23/12 07:17): as rodadas da #115 vão para o fim da fila

- **Questão**: a outra sessão tem a #122 pronta para o push, com a esteira dela atrás de três rodadas da #115, e pediu a vez. Em troca, segura as rodadas da #123 e da #127 e deixa o build da #113 passar na frente delas.
- **Opções**: 1) manter a ordem; 2) devolver as três rodadas ao fim da fila; 3) devolver só as duas que ainda não começaram.
- **Escolhida**: 3. A #115 só entra na `main` depois da #113 e da #114, então a espera não atrasa a entrega, e o build da #113 ganha a vez. A repetição dos testes do `process` já rodava e fica: parar no meio gastaria o que já foi feito.
- **Fonte**: lista de processos às 07:17 e mensagem da outra sessão.

### 12.28 (23/12 07:25): os achados da revisão de segurança dos arquivos

O agente `security` leu a entrega inteira e trouxe quatro achados, todos por leitura. Conferi cada um no código antes de decidir.

- **1. A decisão que falha pode soltar o arquivo da decisão que venceu (média)**. Opções: 1) manter o `restore` depois da falha, que lê a tarefa e solta o que ela não usa; 2) marcar os usados, gravar e soltar os demais só depois da gravação com sucesso. **Escolhida**: 2. O `restore` podia ler a tarefa antes de a outra decisão confirmar e soltar o arquivo dela. Com a 2, a falha deixa, no pior caso, um arquivo sem uso guardado, que é o que o ADR 0053 aceita. A correção tira código.
- **2. A repetição do envio devolve a `pending` um arquivo já decidido (média)**. Já decidido às 06:33, com `If-None-Match: *`; a revisão chegou ao mesmo defeito e à mesma correção. O `412` conta como envio feito. A dúvida dela, se o Floci aceita a condição, já estava respondida pela prova daquela entrada.
- **3. A role do `task` não tem `dynamodb:UpdateItem` (média)**. Opções: 1) trocar o contador por um `Put` condicional; 2) acrescentar a ação à role. **Escolhida**: 2. O contador por `Update` na transação é o que limita os envios sem corrida, e a ação vale só para a tabela do serviço. O Floci não aplica IAM, então nenhum teste local acusaria; a conferência é por leitura.
- **4. O nome do arquivo aceita caractere de controle (baixa)**. Opções: 1) deixar; 2) recusar, como o anexo do cartão já faz. **Escolhida**: 2, porque o nome vai para o histórico, as expressões, o evento e os webhooks.
- **Dúvidas que ficam como estão**: o download de um objeto que sumiu responde 500, e não 404, porque o arquivo decidido não deveria sumir e o erro precisa aparecer no log; o tamanho do corpo na chamada direta fica no limite da plataforma, como no `board`; o `force_destroy` segue os outros buckets do env local.
- **Fonte**: relatório do agente `g115-sec`, `DecisionFiles`, `SendTaskFile`, `DynamoTaskFiles`, `serverless.yml` do `task` e `Attachment` do `board`.

### 12.28 (23/12 07:35): a revisão do painel começa antes do retorno do autor

- **Questão**: às 06:32 a revisão do painel ficou para depois do retorno do agente dele. O código já passou por uma rodada inteira (434 testes, `run2.log`), e a segunda espera a vez há mais de uma hora.
- **Opções**: 1) esperar o retorno; 2) revisar agora e conferir no diff o que mudar depois.
- **Escolhida**: 2, pelo mesmo motivo da revisão de segurança, que já terminou e liberou a vaga. A revisão do backend espera, porque o `task` está sendo corrigido.
- **Fonte**: `run2.log` do agente `g115-panel` e a fila das 07:35.

### 12.28 (23/12 08:59): os achados da revisão do painel dos arquivos

O agente `g115-rev-panel` trouxe sete achados, por leitura. Conferi no código os que mudam comportamento.

- **1. A resposta atrasada de um campo que saiu da tela grava o arquivo errado (média)**. Opções: 1) cancelar o pedido em curso ao desmontar; 2) só descartar a resposta, avançando o contador da escolha na limpeza do efeito. **Escolhida**: 2, que já é o jeito de o código descartar a resposta de um arquivo trocado; o arquivo enviado e não usado vence sozinho. Entra teste de desmontagem.
- **2 e 3. Dois casos do e2e falhariam (média)**: um procurava "O campo não aceita" e a tela diz "Este campo não aceita"; o outro escolhia "Tentar de novo", e a opção se chama "Repetir a etapa". Corrigidos nos specs, porque o erro era do teste.
- **4. O caso da recusa não provava que a tela recusa antes de enviar (baixa)**. Passa a contar os pedidos de envio e a exigir zero.
- **5. Escolher um arquivo recusado apagava o que já estava enviado (baixa)**. Opções: 1) manter e explicar na mensagem; 2) conferir antes de trocar, e a recusa deixa o arquivo anterior. **Escolhida**: 2: um clique errado não tira um contrato já enviado.
- **6. O foco se perdia em "Tentar de novo" (baixa)**: vai para o campo, como já faz o "Remover".
- **7. "Desfazer" juntava mudanças de tipos e de tamanho (baixa)**: cada caixa vira um passo, e o tamanho tem a própria chave de junção, como no grupo.
- **Dúvidas que viraram correção**: o `409 conflict` do envio oferece "Tentar de novo", porque a mesma chave é segura; a chave reaproveitada tem texto de envio, e não de decisão; o tamanho só aceita KB inteiro; o botão mostra só "Baixar", com o tamanho ao lado, para o nome acessível conter o texto visível.
- **Dúvida que fica como limite**: a chamada do painel para em 15 s, e o BFF também limita a leitura do pedido, então uma conexão muito lenta não termina o envio de 500 KB. Aumentar só um dos lados não resolve, e o teto de 500 KB já foi escolhido para caber nesses prazos.
- **Fonte**: relatório do agente, `use-file-upload.ts`, `file-field-input.tsx`, `file-settings.tsx`, `task-errors.ts`, `incident-text.ts` e `runtime.go` do BFF.

### 12.27 (23/12 08:59): decisões do agente do painel dos arquivos

Tiradas do retorno do agente `g115-panel` (569 testes verdes nos 59 arquivos de spec que mudaram ou dependem do que mudou). Onde ele não disse as alternativas, a entrada diz "opções não registradas na fonte".

- **Valor do campo na tela**: a referência inteira, e não só o id. **Por quê**: a tela mostra nome e tamanho sem outra leitura; a decisão envia só o `fileId` (ADR 0053).
- **Onde baixar**: no cartão e na tela da execução. A tela da decisão não ganhou download, porque nenhuma tela mostra os valores já decididos.
- **Campo de arquivo sem tipo conhecido ou com tamanho fora do limite**: fica fora do contrato que o painel lê, porque o `task` também não o aceitaria. Opções não registradas na fonte.
- **Regra de exibição que cita um arquivo**: só "foi preenchido" e "não foi preenchido", o que a decisão das expressões já pedia.
- **"Concluir etapa" com envio em andamento**: desabilitado, com aviso. Opções não registradas na fonte.
- **Escolha recusada ou remoção apaga o arquivo anterior**: vale para a remoção; para a escolha recusada, foi **revista** na entrada dos achados da revisão do painel.
- **Simulação e prévia**: usam ids fixos e não enviam nada.
- **Ícone na paleta**: nenhum, porque nenhum tipo de campo tem.
- **Textos de recusa**: saem do código do erro; o de tamanho não repete os bytes; o `404` do download diz "O arquivo não está mais disponível.".
- **Nome da resolução na intervenção**: o briefing dizia "Tentar de novo", e a tela diz "Repetir a etapa"; vale o nome da tela.
- **Cobertura**: 94,3% de linhas e 88,8% de ramos nos arquivos alterados, com código antigo junto. A meta de 90% vale para o projeto inteiro e para o código novo no Sonar, e é conferida lá.
- **Fonte**: retorno do agente e `run4.log`.

### 12.28 (23/12 09:04): a revisão do backend dos arquivos começa antes da validação do `task`

- **Questão**: o código do `task` está escrito, com os achados de segurança aplicados, e a rodada de testes dele espera na fila.
- **Opções**: 1) abrir a revisão depois dos testes: ela lê a versão final, e a fila atrasa tudo; 2) abrir agora, avisando que o arquivo pode mudar por erro de compilação.
- **Escolhida**: 2, como já foi feito no painel. A revisão é só de leitura e não disputa a máquina com os testes.
- **Fonte**: estado da fila e o histórico do agente `g115-task`.

### 12.29 (23/12 09:26): os erros da conferência, no rascunho do briefing da #116

- **Questão**: o desenho da parte 5 não fixava os códigos de erro que o painel lê. O briefing foi escrito enquanto a fila de validação anda, e só vale depois da medição e do ADR 0054.
- **Opções para a recusa ao concluir**: 1) `400 invalid_input`, sem código novo: o painel não separa a recusa da API de um campo mal preenchido; 2) `422 field_check_refused`, como o `422 assignee_not_member`, que também é um pedido bem formado que a regra recusa.
- **Escolhida**: 2. Junto dela, `409 field_check_unavailable` quando o campo é `block` e a API não respondeu, e `429 too_many_checks` para os limites.
- **Por quê**: cada caso pede um texto e uma ação diferentes da pessoa: corrigir, esperar a API ou esperar um minuto.
- **Fonte**: `TaskError.java`, o `ErrorMapper` do `task` e o desenho da parte 5.

### 12.24 (23/12 09:44): retorno do agente do `task`

- **Resultado**: os 4 achados de segurança corrigidos; `rest-files` 5 de 5, `task-core` 233 de 233, `task` 110 de 110, `task-consumer` 34 de 34 e o que falhou no `task-persistence` corrigido e verde. O `flociTest` não rodou: fica para a prova no Floci.
- **Decisões do agente, aceitas**: a referência entra no lugar do `fileId` no serviço, e `TaskForm.accept` recusa o texto que sobrar; o registro do envio é gravado antes do conteúdo, e só o dono do registro grava; o teto de 50 envios é um contador na mesma transação; o download sai dos valores decididos, e não do registro de 7 dias; o envio num campo oculto naquele momento é aceito, porque a visibilidade depende de respostas ainda não enviadas; a lib expõe só `FileDownloads` e `Base64Content`. As opções de cada uma estão no retorno.
- **Fonte**: `ret-g115-task.md`.

### 12.28 (23/12 09:44): a revisão do backend da #115

- **Achado 1, alto**: a ordem de implantação não cita o `run-consumer`, que publica a outbox do `run`. Ele confere cada evento contra o esquema empacotado nele e, na recusa, tira o item da varredura: a tarefa nunca nasce, e a execução espera para sempre. Conferido em `OutboxPublisher.java` e no `serverless.yml` do `run-consumer`.
  - **Opções**: 1) citar o `run-consumer` no guia, no texto dos PRs e nos passos da implantação; 2) fazer o publicador repetir o evento recusado: muda uma regra do ADR 0040 e só adia o problema.
  - **Escolhida**: 1, para o `group` e para o `file`. O `visibleWhen` não precisa: o esquema aceita uma propriedade a mais no campo, e só um tipo novo é recusado.
- **Achado 2, baixo**: o `gradle-container.lockfile` do `task` não tem o cliente do S3. **Escolhida**: regravar.
- **Achado 3, baixo**: o S3 pode responder `409` a dois envios simultâneos da mesma chave, e a documentação manda repetir. **Opções**: deixar o `500`, que a repetição da pessoa resolve; repetir até 2 vezes no adaptador. **Escolhida**: repetir.
- **Achado 4, baixo**: a falha ao soltar um arquivo some sem registro. **Escolhida**: um WARN no adaptador, com a chave, como o `board` já faz.
- **Dúvidas aceitas, sem mudança**: a soltura atrasada que alcança uma decisão posterior pede S3 lento e janela de segundos; até 49 solturas em sequência podem estourar o prazo da resposta, e a repetição com a mesma chave cai no recibo; o arquivo de uma etapa reaberta por exceção, só pela API, pode responder `404`.
- **Fonte**: relatório do `g115-rev-back`, por mensagem.

### 12.28 (23/12 11:00): as escolhas do agente nas sete correções da revisão do painel

- **Recusa do arquivo na própria tela** (tipo ou tamanho errado). Opções: 1) usar o mesmo estado do envio: a recusa apagaria um envio em curso; 2) um estado à parte. **Escolhida**: 2, para o envio em curso continuar visível.
- **Conflito no envio**. Opções não registradas na fonte. **Escolhida**: `conflict` mostra "Não foi possível guardar o arquivo agora." com "Tentar de novo"; `idempotency_key_reused` pede para escolher o arquivo de novo, sem nova tentativa, porque repetir a chave daria a mesma recusa.
- **Tamanho máximo no construtor**. Opções: 1) campo numérico: aceita decimais, e o arredondamento mudaria o valor sob quem digita; 2) campo de texto que só aceita dígitos. **Escolhida**: 2. Um limite que não é múltiplo de 1024 aparece arredondado para cima, sem mudar o guardado.
- **Botão de baixar durante o download**. Opções: 1) `disabled`: o foco do teclado se perde; 2) `aria-disabled`: nenhum `.tsx` do projeto usa; 3) `aria-busy`, ignorando o segundo clique. **Escolhida**: 3.
- **Nome e tamanho do arquivo no histórico**. Opções: 1) no texto do valor e no botão: o nome sairia duas vezes; 2) só junto do botão. **Escolhida**: 2.
- **Correção no trabalho do agente**: dois comentários `WHY:` estavam dentro do corpo de funções. Um foi para cima da constante `WHOLE_NUMBER`; o outro, para a documentação do hook `useFileUpload`.
- **Validação do agente**: Biome e `tsc` limpos e 31 de 31 testes, antes de os dois comentários mudarem de lugar.
- **Fonte**: retorno do `g115-panel` e `g115-panel/run6.log`.

### 12.24 (23/12 12:38): as três correções finais do agente do `task`

- **Lockfile de container**: a dependência do S3 entrou no `task`, e o `gradle-container.lockfile` foi regravado; o diff só acrescenta 9 linhas. O do `board` não mudou, e o `task/consumer` não tem esse arquivo. Opções: não registradas na fonte.
- **Conflito `409` ao guardar o arquivo**: o S3 devolve `409` quando dois envios da mesma chave se cruzam. Opções: 1) repetir a cada falha: esconderia erro de verdade; 2) repetir só no `409`, até duas vezes. **Escolhida**: 2. O `412` continua valendo como envio já feito.
- **Falha ao soltar um arquivo**: sai em WARN (`task_file_not_released`), com o bucket e a chave e sem o nome do arquivo, e a falha segue adiante. Com a chave, dá para soltar o objeto à mão. Opções: não registradas na fonte.
- **Validação**: `resolveAndLockAll` do `task` e do `board`, `spotlessApply` e `S3TaskFileContentsTest`, 10 de 10.
- **Fonte**: retorno do agente e `g115-task-validate6.log`. O agente foi encerrado depois da leitura.

### 12.21 (23/12 12:50): a #123 usa o Floci antes da #114

- **Contexto**: o Floci é um só, e as duas frentes precisam dele. A #123 já tem o PR verde e só espera a #113 e a prova; a #114 ainda não tem PR.
- **Opções**: 1) a #114 primeiro, enquanto o CI da #113 roda: seguraria um PR pronto por cerca de 20 minutos; 2) a #123 primeiro, sobre a ponta da #113, e a #114 logo depois, já rebaseada sobre a #123.
- **Escolhida**: 2, proposta pela outra frente. A #114 teria de ser rebaseada sobre a #123 de todo jeito, porque as duas mexem nos lockfiles do `task`, e assim a prova dela já sai sobre a base final.
- **Rebase da #115**: feito sobre a #114, com conflito só no índice de ADRs, no `settings.gradle`, no `README.md` e no guia de implantação; ficaram os dois lados. As linhas acrescentadas e removidas no código são as mesmas de antes.
- **Fonte**: mensagens entre as sessões e a comparação de `f7166ec48..992ce08fb` com o diff atual.

### 12.21 (23/12 13:29): corrigir antes do PR o que o Sonar apontaria na #114

- **Questão**: a `Análise` da #113 reprovou por achados pequenos, e cada volta do CI custa cerca de 20 minutos. A #114 tem os mesmos padrões?
- **O que a leitura achou**: três textos escritos três vezes no mesmo arquivo de produção (`DataRules`, `DocumentValueWriter` e `StepField`) e quatro `assertEquals` com `true` ou `false` em `GroupFieldRunTest`.
- **Opções**: 1) abrir o PR e corrigir o que o CI apontar; 2) rodar a análise do Sonar na máquina: a rule `local-ci-first` a reserva para investigar um achado do CI; 3) corrigir agora o que a leitura achou, com constantes e com `assertTrue` e `assertFalse`.
- **Escolhida**: 3. Não muda o comportamento e poupa uma volta do CI. A leitura procurou só alguns padrões, e o CI ainda pode apontar outros.
- **Fonte**: `sonar114.py` e os achados do PR #138.

### 12.21 (23/12 13:36): abrir o PR da #114 antes do roteiro real

- **Questão**: a implantação e o roteiro real da #114 levam cerca de 50 minutos, e o CI, cerca de 20. A branch local está sobre a #123, que ainda não entrou na `main` e que o ambiente local precisa ter para o `task` manter os traces.
- **Opções**: 1) enviar só depois do roteiro: o e2e e o Sonar da #114, que nunca rodaram, só dariam retorno no fim; 2) enviar a branch como está: o PR levaria os commits e as labels da #123; 3) enviar uma cópia dos commits da #114 aplicada direto sobre a `main`, com `git replay`, e implantar a partir da worktree.
- **Escolhida**: 3, assim que a #113 entrar. O PR fica em rascunho até o roteiro real passar. Quando a #123 entrar, a branch é rebaseada e reenviada com `--force-with-lease`, como a rule `local-ci-first` autoriza, e a esteira roda de novo sobre a `main` atual.
- **Fonte**: rule `local-ci-first` ("O PR em rascunho" e "Force push na branch do PR") e o combinado com a outra sessão às 13:28.

### 12.21 (23/12 13:42): o mantenedor pede o código na `main` e as verificações no fim

- **Definição do mantenedor (23/12, 13:38, dada na outra sessão para as duas)**: o processo ainda está lento; colocar todo o código na `main`, fazer as verificações só no fim e corrigir de uma vez.
- **Questão**: como cumprir, se a `main` só aceita PR com os checks verdes e a #116 ainda não tem código?
- **Opções**: 1) um PR único com a #114, a #115 e a #116: uma esteira só, mas as duas prontas esperariam horas pela #116; 2) um PR com a #114 e a #115 agora, e outro com a #116; 3) seguir um PR por parte: uma esteira e um rebase a mais.
- **Escolhida**: 2. A proteção da `main` continua como está. Na máquina ficam só a compilação do que mudou, as checagens curtas e o hook do push. A implantação e o roteiro no navegador saem do caminho de cada parte e rodam uma vez, no fim, com as cinco partes juntas.
- **O que muda no que já estava decidido**: a implantação da #114 antes do PR e o envio por `git replay` (entrada das 13:36) deixam de valer.
- **Risco aceito**: um defeito que só aparece no Floci é achado depois do merge e corrigido num PR de fechamento.
- **Fonte**: mensagem do mantenedor na outra sessão, conferida no registro dela.

### 12.28 (23/12 13:46): a #114 e a #115 num PR só

- **Contexto**: a definição do mantenedor das 13:38 (código na `main`, verificações no fim). A #115 já estava sobre a #114, e o rebase das duas sobre a `main` não teve conflito.
- **Opções**: 1) dois PRs em sequência: duas esteiras de 20 minutos e um rebase entre elas; 2) um PR com as duas issues, pela branch da #115, com um `Closes` para cada.
- **Escolhida**: 2. O título leva a #115, que é a branch, e o corpo fecha as duas. O conferidor do PR só exige que a issue do título esteja entre as que o corpo fecha.
- **Junto foram**: as constantes da entrada das 13:29, com o texto do valor inicial de `StepFieldRules`, que a #115 repetia três vezes, e a ordem dos imports em 16 arquivos Java. O comportamento não muda.
- **O que roda antes do envio**: a compilação dos projetos Java alterados, com os testes compilados e não executados, a formatação, as checagens de texto e o hook do push.
- **Fonte**: `check-pr.mjs`, `rb115.log` e a varredura do diff contra a `main`.

### 12.21 (23/12 13:45): quem escreve o modo de trabalho novo nas instruções

- **Contexto**: o mantenedor pediu "alinha com o friday atualização nas instruções do assistente sobre manter esse modo de trabalho de agora em diante". As duas frentes têm PR a caminho, e a da observabilidade já muda as mesmas rules na #134.
- **Opções**: 1) cada frente escreve um pedaço: conflito nas mesmas linhas; 2) esta frente escreve no PR da #114 com a #115; 3) a frente da observabilidade escreve, junto com a #134, e esta revisa.
- **Escolhida**: 3. Só uma frente edita as rules.
- **Ajustes pedidos na revisão**: o que está pronto sai sem esperar o que ainda vai ser escrito; a memória mínima é a que o `heavy-run` confere, e não um número novo; e o teste leve continua permitido enquanto se escreve.
- **Fonte**: a mensagem do mantenedor, o rascunho da outra frente e as mensagens entre as sessões.

### 12.29 (23/12 13:56): começar a base da #116 antes da medição

- **Questão**: o plano manda medir antes de escrever o ADR, e a medição espera a vez na trava.
- **Opções**: 1) esperar a medição para começar qualquer código; 2) começar pelo que é igual em qualquer caminho de chamada (o contrato, o desenho do campo e as regras do serviço `process`) e deixar para depois da medição o que depende dela (a entrada HTTP do `activity-worker` e o cliente do `task`).
- **Escolhida**: 2. A medição decide como o `task` chega ao `activity-worker`, e não o que o campo declara. Se ela reprovar o caminho, a base continua valendo.
- **Fonte**: `ret-design-api-check.md`, seções 2 e 8.

### 12.30 (23/12 13:57): uma fonte só para o caminho, o valor e o status

- **Questão**: a mesma regra roda em três linguagens: o `process` (Java) e o painel conferem o caminho desenhado, e o `activity-worker` (Go) monta o endereço e lê o status.
- **Opções**: 1) cada um com os próprios exemplos: é por onde as três divergem; 2) um arquivo de casos comuns em `contracts`, como o da regra de exibição (parte 2) e o dos tipos de arquivo (parte 4).
- **Escolhida**: 2, em `field-check-cases.json`, escrito antes dos agentes.
- **Fechado junto**: o texto fixo do caminho não aceita `%`. Aceitar pediria decodificar para achar `%2e%2e` e `%2f`; quem precisa codificar é só o valor, e isso é do `activity-worker`. O valor é codificado por inteiro, menos letras, números e `-._~`, e o valor com `..`, só com um ponto ou com caractere de controle é recusado sem chamada.
- **Fonte**: `form-visibility-cases.json`, `file-types.json` e a seção 5 do desenho.

### 12.29 (23/12 14:06): a medição passa quente e estoura a frio, e o caminho fica

- **Medido**: quente, p95 de 244 ms, contra os 500 ms do critério. A frio, 0,7 a 1,8 s com o `process` quente, e 11,7 s com ele também frio, acima dos 10 s do BFF, que era o segundo critério.
- **Opções**: 1) trocar de caminho: os outros também leem a conexão no `process`, onde estão 10,9 dos 11,7 s, e o workflow vazio no Temporal já leva 204 ms no p95; 2) manter o `process` sempre quente, com uma chamada agendada: custo fixo, para um caso que o nativo da AWS deve resolver; 3) manter o caminho e tratar o estouro como API indisponível, com um prazo de 8 s no `task`.
- **Escolhida**: 3. A conferência ao preencher acorda a cadeia, e a da decisão chega segundos depois. Quem não aceita concluir sem conferência usa "Não deixar concluir".
- **O que muda no desenho**: o prazo do pedido do `task` sobe de 4 para 8 s; o da API fica em 3 s.
- **Fica de aviso**: o segundo critério não foi cumprido, e o ADR 0054 diz isso com os números. A partida do `process` nativo não foi medida.
- **Fonte**: `m116-final.log`, das 14:02 às 14:05, com carga de 7 a 12.

### 12.33 (23/12 14:06): os processos zumbis do registro de imagens do Floci

- **Pedido do mantenedor, às 14:01**: "esses processos zumbis precisam de atuação na causa raiz não pode ficar acontecendo isso, degradando o ambiente".
- **Causa**: a varredura do ECR do Floci 2.6.0 roda `timeout` dentro do registro, uma vez por repositório, e o primeiro processo do contêiner não recolhe os filhos (floci-io/floci#10139). Eram 10.622 às 14:00.
- **Opções**: 1) reiniciar o registro de tempos em tempos: só limpa, e volta a acumular; 2) `"init": true` no Docker da máquina: resolve só aqui, fora do repositório e com senha de administrador; 3) imagem própria do registro com um init: mais uma coisa para manter, para um defeito já corrigido; 4) subir o Floci para a 2.7.0, que corrige.
- **Escolhida**: 4, com issue própria (#140) e o commit no PR da #116. A troca acontece antes da conferência final, que assim já prova a versão nova.
- **Risco**: a 2.7.0 traz centenas de mudanças em outros serviços. Por isso a cópia dos dados antes da troca, a sonda do projeto depois dela e a conferência completa no fim.
- **Resultado da troca (14:11 a 14:20)**: dados do Floci, banco do Temporal e os states do Terraform copiados antes. Depois da subida, o inventário ficou igual (28 Lambdas, 7 tabelas, 17 filas, 8 buckets, 141 parâmetros, 11 repositórios, 10 serviços do ECS de pé), e o registro subiu com `init=true`.
- **Terraform**: `plan -refresh-only` nos 6 envs mostra só `tags = {}` nas definições de tarefa e a regra da porta 9090, que já era da issue #134.
- **Fonte**: `docker events` do registro, a issue e as notas da 2.7.0, `floci270.status`.

### 12.28 (23/12 14:24): as falhas da esteira do PR #139

- **O que reprovou**: 9 testes do e2e e 22 achados do Sonar. Os testes unitários passaram, com 98,9% de cobertura no código novo.
- **Causa do e2e**: os testes do grupo e do arquivo semeavam o processo sem dizer ao `run` simulado por quais etapas ele passa. Corrigido no teste, que estava errado: o `run` do e2e não interpreta o desenho.
- **Achado `java:S6218`, dois records com o conteúdo do arquivo num `byte[]`**: 1) escrever `equals`, `hashCode` e `toString` em cada record; 2) um value object `FileContent`, comparado pelos bytes, usado pelos dois.
- **Escolhida**: 2, no modelo do `AttachmentContent` do `board`. O `toString` mostra só o tamanho, para o arquivo da pessoa não parar num log.
- **Achado `java:S1845`**: `StepField.FILE` passa a se chamar `FILE_TYPE`, porque só diferia do componente `file` pela caixa.
- **Como validar**: na máquina, só os testes das classes mudadas. A esteira do PR roda o resto.
- **Fonte**: log do job `E2E` e lista de achados do PR no SonarCloud.

### 12.28 (23/12 14:57): o último teste do e2e do PR #139

- **O que reprovou**: `process-group-fields.spec.ts`, na segunda linha de sócio: o painel enviou `"s-adm": false`, e o teste esperava a linha sem essa chave. Os outros 363 passaram.
- **Opções**: 1) o painel deixa de enviar a caixa sem toque; 2) o teste passa a esperar `false`.
- **Escolhida**: 2. A decisão "Caixa sem toque numa linha" da parte 3 já diz que toda linha tem a mesma forma, e o teste a contrariava.
- **Fonte**: log do job `E2E` da ponta `874bfac09` e `group-rows.ts`.

### 12.31 (23/12 14:57): retorno do agente do `activity-worker` (`g116-worker`)

- **Escopo do cliente de máquina no `process`**: 1) um próprio; 2) o `processes.read` que já existe. **Escolhida**: 2, porque o `@OpenToActivityWorker` já o limita a ler uma conexão.
- **Taxa da conferência ao preencher**: 1) metade da taxa; 2) metade, com o mínimo de 1. **Escolhida**: 2. Com a 1, a conexão de 1 chamada por minuto nunca conferiria.
- **Valor recusado sem chamada (`..` ou caractere de controle)**: 1) `400`; 2) `200` com `refused`. **Escolhida**: 2, como na tabela de `field-check-cases.json`.
- **Valor com `/` no começo do primeiro segmento**: 1) aceitar; 2) recusar. **Escolhida**: 2, porque o endereço viraria `//host`.
- **Chave do cache**: 1) conexão e valor; 2) conexão, caminho e valor. **Escolhida**: 2, para dois campos na mesma conexão não trocarem de resposta.
- **Log da falha**: 1) o texto do erro; 2) só o código do passo. **Escolhida**: 2, porque o texto cita o endereço, que leva o valor da pessoa.
- **Prazo da Lambda**: 10 s, acima dos 7,5 s em que ela responde. Opções não registradas na fonte.
- **Destino da rede interna no Floci**: 1) a Lambda sem `HTTP_PRIVATE_ALLOWLIST`; 2) aceitar o `localhost.floci.io` que o Floci injeta e preencher a lista só no stage local. **Escolhida**: 2. Na 1, a conferência só alcançaria endereço público no ambiente local, e a prova no navegador ficaria sem destino. Fora do stage local, a partida continua recusando a lista.
- **Correção de quem orquestra**: uma condição sempre verdadeira em `httpcall/check.go` saiu.
- **Escrita depois de uma recusa**: um hook barrou um comando que trazia o código de `check_function.go`, por citar a leitura do segredo. O agente gravou o arquivo com a ferramenta de escrita, sem esperar a resposta. O conteúdo foi lido e fica: ele não traz segredo.
- **Fonte**: retorno do agente às 14:39 e às 14:43, e o ambiente das Lambdas no ar.

### 12.32 (23/12 14:57): retorno do agente do painel (`g116-panel`)

- **Conexões no construtor**: 1) pedir de novo; 2) usar a leitura que o editor já faz. **Escolhida**: 2, uma leitura só.
- **Etapas automática e de mensagem**: 1) mostrar a opção de conferir; 2) escondê-la. **Escolhida**: 2, porque ninguém preenche esses campos.
- **Quando conferir de novo**: 1) a cada saída do campo; 2) só com valor novo, com o botão "Conferir de novo" quando não houve resposta. **Escolhida**: 2, para não gastar o limite da pessoa.
- **Valor acima de 200 caracteres ou com erro local**: não é conferido.
- **"Concluir" enquanto o campo é conferido**: 1) travar; 2) deixar. **Escolhida**: 2. O servidor confere de novo ao concluir.
- **Marca "Não conferido na API" no cartão e na execução**: 1) o `run` passa a levar `uncheckedFields` pelas chaves de dado; 2) pelos ids; 3) a marca fica na tarefa e no histórico dela. **Escolhida**: 3. O ADR 0054 põe o registro na decisão e no histórico. As opções 1 e 2 mudam o evento `task.decided.v1`, o estado do `run` e o contrato dele para repetir o que a tarefa já mostra.
- **Fonte**: retorno do agente às 14:15 e às 14:43.

### 12.33 (23/12 15:06): o que a documentação diz do Floci 2.7.0

- **O que passou na 2.7.0**: a sonda `infra-local:probe` e os smokes da plataforma, do Temporal e da observabilidade. O registro não deixou mais nenhum processo zumbi.
- **O que mudou**: o `healthStatus` das tarefas do ECS com health check agora chega a `HEALTHY`. A documentação dizia que ficava `UNKNOWN`.
- **Questão**: a versão aparece em mais de 60 trechos, entre frases da versão fixada, medições datadas e contornos do Terraform.
- **Opções**: 1) trocar o número em todos; 2) trocar só a versão fixada e as linhas que as sondas refizeram.
- **Escolhida**: 2. Trocar o número de uma medição de 2.6.0 diria que ela foi refeita. Os contornos marcados `WORKAROUND(floci-2.6.0)` ficam no código, porque ninguém provou que a 2.7.0 os dispensa.
- **Fonte**: `probe270.status`, `docker inspect` e `aws ecs describe-tasks` às 15:06.

### 12.28 (23/12 15:16): juntar o PR #139 e o PR #137 num merge só

- **Questão**: a frente da observabilidade propôs levar os commits do #139 dentro do #137, para poupar uma esteira de 18 minutos.
- **Opções**: 1) um merge só, pelo #137, com o #139 fechado sem merge; 2) o #139 entra primeiro, e o #137 faz o rebase, como combinado.
- **Escolhida**: 2. Na 1, um PR fecharia seis issues de duas milestones, o #139 ficaria no histórico como PR recusado, e uma falha de uma frente seguraria a outra. O tempo poupado não adianta a entrega: a #116 entra depois do #137 e ainda está sendo escrita.
- **Fonte**: mensagem da sessão da observabilidade às 15:15.

### 12.32 (23/12 15:17): a marca "Não conferido na API" precisa de uma tela

- **Questão**: a escolha das 14:59 deixava a marca só na tarefa decidida e no histórico dela. O painel lista apenas tarefas abertas (`use-my-tasks.ts`), então ninguém a veria.
- **Opções**: 1) o `run` leva os campos não conferidos até os dados da etapa, pelas chaves, e o cartão e a execução mostram a marca; 2) uma tela de tarefas decididas; 3) manter como estava.
- **Escolhida**: 1, no lugar da escolha anterior. Quem confere o que foi preenchido olha os dados do processo no cartão. A 2 é um recurso novo, fora desta entrega, e a 3 grava uma informação que ninguém lê.
- **O que muda**: `task.decided.v1` ganha `uncheckedFields`, opcional, e o `run` guarda a lista junto dos valores da etapa.
- **Fonte**: `use-my-tasks.ts:22`, `task-history.tsx` e a rule `frontend-delivery`.

### 12.28 (23/12 15:39): criar o bucket de arquivos no Floci antes do merge

- **Questão**: a frente da observabilidade vai implantar no Floci as APIs com o código do #139, e o `task` pede um bucket que ainda não existia lá.
- **Opções**: 1) aplicar já o `infra-local-data` com o código do #139; 2) deixar o `task` fora da implantação dela e criar o bucket só depois do merge.
- **Escolhida**: 1. O plano só criava (17 recursos, nada a mudar ou destruir), e o #139 já tinha o e2e e a análise verdes. A 2 obrigaria a implantar o `task` duas vezes.
- **Voltar atrás**: o state anterior está em `/tmp/claude-backups/`, e o bucket está vazio.
- **Fonte**: `data115.log` e `data115-apply.log`.

### 12.31 (23/12 15:47): os achados da revisão de segurança da conferência

A revisão não achou falha alta. A decisão de cada achado:

- **Valor da pessoa resumido sem chave no cache**: 1) manter o SHA-256; 2) guardar o valor cifrado; 3) HMAC com chave. **Escolhida**: 3. Quem lê a tabela descobriria um CPF em segundos, testando todos. A chave sai do segredo do client de máquina, que a função já lê; a 2 pede uma chave a mais para um dado que ninguém precisa ler de volta.
- **Conexão que troca de destino reaproveita o resultado antigo**: 1) apagar o cache na troca; 2) pôr o destino na chave. **Escolhida**: 2, porque a 1 depende de um aviso do `process`.
- **Recusa sem rastro, e provedor fora do ar respondido como token inválido**: 1) só registrar no log; 2) registrar e responder 503 quando as chaves não chegam. **Escolhida**: 2. Com 401, uma queda do provedor pareceria credencial errada.
- **Log da conferência sem a pessoa**: 1) deixar sem; 2) levar o id interno. **Escolhida**: 2, para achar quem testa muitos valores.
- **Teto diário por pessoa**: 1) criar agora; 2) ficar com os 20 por minuto. **Escolhida**: 2. Um teto por dia pode barrar quem trabalha com volume, e o número certo é uma decisão do mantenedor.
- **Token de máquina seguindo redirecionamento**: 1) seguir só no mesmo servidor; 2) não seguir. **Escolhida**: 2, porque o `process` não redireciona.
- **Campo desconhecido no pedido**: 1) recusar; 2) ignorar, como os serviços Java do repositório. **Escolhida**: 2. A recusa pararia a conferência quando o `task` subisse antes com um campo novo. O formato dos ids, que entram na chave da tabela, passou a ser conferido.
- **Função alcança a tabela inteira**: 1) tabela própria; 2) condição por prefixo na role. **Escolhida**: 2. As vagas e as taxas precisam ser as mesmas do worker. O Floci não aplica IAM, então a condição só foi conferida por leitura.
- **Sem limite de chamadas no API Gateway**: 1) configurar agora; 2) deixar como os demais serviços. **Escolhida**: 2. Não há stage na AWS, e o caso vale para todos.
- **Resposta 403, 414 ou 429 da API conta como "sem resposta"**: 1) tratar como recusa; 2) manter e avisar. **Escolhida**: 2. Um 403 costuma ser credencial vencida, e a recusa travaria todo mundo. O risco está no ADR 0054, e a tela indica "Não deixar concluir" para o valor que precisa ser conferido.
- **Barra solta ou `..` codificado no valor**: 1) recusar toda barra; 2) recusar só a do começo, a do fim e a repetida, e o `..` depois de decodificado. **Escolhida**: 2, porque o CNPJ digitado com pontuação tem barra. No parâmetro, a barra é texto e passa.
- **Conferido no `task`**: o 429 vira `too_many_checks`, e nunca "sem resposta"; o valor com mais de 200 caracteres é recusado antes da chamada; a conexão e o caminho saem da tarefa guardada, e não do navegador.
- **Fonte**: retorno do agente `security` às 15:18, `HttpFieldChecker.java`, `CheckedValue.java` e `go test ./...` às 15:46.

### 12.31 (23/12 15:48): retorno do agente do `task` (`g116-task`)

- **O que a tarefa devolve da conferência**: 1) só a mensagem e o `whenUnavailable`; 2) os quatro campos. **Escolhida**: 2, a forma que o painel já lê. Quem preenche passa a ver o id da conexão e o caminho, sem segredo nenhum.
- **Conflito de gravação ao concluir**: 1) conferir de novo; 2) guardar o veredito durante o pedido. **Escolhida**: 2, para não repetir a chamada externa nem gastar o limite.
- **Valor com mais de 200 caracteres ou que não é texto**: 1) deixar o `activity-worker` recusar, o que viraria "sem resposta"; 2) `400 invalid_input` no `task`. **Escolhida**: 2, para ninguém passar um valor pelo tamanho.
- **Um campo recusado e outro bloqueado sem resposta**: a recusa (`422`) vence o `409`, porque a pessoa já pode corrigir o valor. Opções não registradas na fonte.
- **Cartão delegado**: conclui sem valores, então não há o que conferir. Opções não registradas na fonte.
- **Bibliotecas do cliente de máquina no `task`**: são as que o `run-worker` já usa. Opções não registradas na fonte.
- **Execução pausada**: a conferência ao preencher é recusada, como a decisão. Opções não registradas na fonte.
- **Formulário do incidente**: o `run` devolve a conferência do campo, para o painel avisar que ali ela não acontece. Opções não registradas na fonte.
- **`uncheckedFields` fora do evento**: o agente seguiu o briefing antigo. A escolha das 15:17 vale, e ele recebe a mudança agora.
- **Fonte**: `ret-g116-task.md`, às 15:47.

### 12.31 (23/12 15:48): o leitor do segredo do client de máquina em dois serviços

- **Questão**: o `MachineSecret` do `task` é cópia do que está no `run-worker` e ficou sem teste, porque um hook recusou a escrita dele.
- **Opções**: 1) manter a cópia e deixá-la sem teste; 2) escrever o teste por outro caminho; 3) levar a classe e o teste do `run-worker` para uma lib em `packages/`, com cada serviço só ligando o ARN dele.
- **Escolhida**: 3. A rule `file-organization` manda promover o código com dois consumidores, e o teste que já existe passa a cobrir os dois. A 2 contornaria a recusa.
- **Fonte**: `MachineSecret.java` dos dois serviços e `MachineSecretTest.java`.

### 12.31 (23/12 15:55): os traces na conferência de campo

- **Questão**: o PR #137 leva os traces ao `activity-worker` só pelo Temporal. A conferência chega por HTTP e ficaria fora do trace do `task`.
- **Opções**: 1) deixar sem trace e abrir uma issue; 2) continuar o trace do `task`, com a política do ADR 0052.
- **Escolhida**: 2. A cadeia tem quatro serviços e um prazo de 8 s, e sem o trace não se vê onde o tempo foi gasto.
- **O que segue o ADR 0052**: desligado sem o endereço do Collector, envio em lote, `/health` sem span, contexto repassado só ao `process`, e nunca à API externa nem ao provedor de identidade. O teste confere os quatro destinos e que o valor não entra no span.
- **Antes do rebase**: o `activity-worker` desta branch já traz a versão dele do #137, para o código novo compilar e ser testado agora. Quando o #137 entrar na `main`, o rebase fica com esta versão da pasta.
- **Fonte**: ADR 0052, `tracing.go` do `backoffice-bff` e `go test ./...` às 15:55.

### 12.28 (23/12 15:58): o último achado do Sonar no PR #139 e o merge

- **Questão**: a segunda esteira terminou com um achado `S6878` no `task`, que pede padrão de registro no lugar do `instanceof` seguido dos acessos.
- **Opções**: opções não registradas na fonte; a correção foi a que a regra pede.
- **Escolhida**: comparar o conteúdo do arquivo com o padrão de registro (`refactor(task): compare the content of a form file with a record pattern`).
- **Resultado**: a terceira esteira ficou verde e o PR entrou na `main` às 15:42, com 27 commits. A conferência no Floci e no navegador fica para o fim da entrega, com as cinco partes juntas.
- **Fonte**: commits e data do merge lidos no GitHub.

### 12.31 (23/12 15:58): a rodada repetida do agente do `task`

- **Questão**: o `g116-task` pôs na fila da trava uma segunda rodada dos testes do `task`, atrás da prova da outra frente, e só leria a segunda parte do trabalho depois dela.
- **Opções**: 1) esperar a rodada; 2) interromper o turno, tirar a rodada da fila e juntar os testes à validação da segunda parte.
- **Escolhida**: 2. A segunda parte muda os mesmos arquivos, e a rodada de agora teria de ser repetida.
- **Fonte**: registro do agente e fila da trava às 15:57.

### 12.31 (23/12 16:25): retorno do agente da base (`g116-base`)

- **`whenUnavailable` ausente no documento**: 1) deixar nulo; 2) ler como `allow`. **Escolhida**: 2, o padrão do contrato, com um só resumo de versão. O documento regravado passa a trazer `allow`.
- **Conferência num campo que não a aceita**: 1) descartar na leitura, como o tipo `file` faz com o que sobra; 2) ler e recusar na validação. **Escolhida**: 2, para quem desenha ver o motivo.
- **Conferência no bloco de atividade automática**: 1) recusar; 2) ignorar. **Escolhida**: 2, como as demais regras de campo ali; não conta como uso da conexão.
- **Onde mora a regra das conexões**: 1) `StepFieldRules`; 2) `GraphValidator`, que já recebe as conexões do espaço. **Escolhida**: 2, e a regra vale no rascunho e na publicação.
- **Acesso do cliente de máquina do `activity-worker` no `process`**: 1) reusar a anotação do `run`; 2) uma própria. **Escolhida**: 2, só a leitura de uma conexão. O acesso do `run` não mudou.
- **Teste dos caminhos comuns**: 1) na `process-graph`; 2) na `process-cel`, que já lê a pasta `conformance/`. **Escolhida**: 2, sem dependência nova.
- **Marca na simulação**: 1) devolver a conferência inteira; 2) só o booleano `unchecked`. **Escolhida**: 2.
- **Correção no teste dele**: um caso esperava o problema do campo dentro do subprocesso, mas a validação resume o canvas interno em `inner-issues`. A expectativa estava errada; o código de produção não mudou.
- **Conferido**: 5 testes na `process-graph`, 7 na `process-document`, 1 na `process-cel`, 41 no núcleo e 55 na API do `process`, todos verdes.
- **Fonte**: `ret-g116-base.md`, saídas das 16:14 e das 16:24.

### 12.33 (23/12 16:25): a ordem dos merges depois do PR #137

- **Questão**: o #137 entrou na `main` às 16:23, e a outra frente tem um PR de documentação pronto para entrar durante a esteira da #116.
- **Opções**: 1) deixá-lo entrar quando ficar verde; 2) pedir que espere o merge da #116.
- **Escolhida**: 2. A `main` exige a branch em dia, e um merge no meio repetiria uma esteira de 20 minutos. A outra frente concordou às 16:25.

### 12.32 (23/12 16:45): retorno da segunda parte do agente do `task` (`g116-task`)

- **Onde o `run` guarda a marca**: 1) no dado da etapa, na `process-graph`; 2) num mapa do workflow, fora do interpretador. **Escolhida**: 2. A marca é do motor, e não da regra do processo.
- **Como a marca some quando a etapa é refeita**: 1) limpar em cada caminho; 2) prendê-la à instância do dado que a decisão criou. **Escolhida**: 2, porque não há caminho a esquecer.
- **Execuções já gravadas**: 1) `Workflow.getVersion`; 2) nenhuma versão. **Escolhida**: 2. A marca não cria comando novo, e o teste de replay dos históricos gravados passou.
- **"Para cada" e Laço**: a marca é a união das voltas, gravada quando a coleção termina. A exceção que não interrompe mantém o que foi juntado; o descarte só acontece quando a coleção sai do estado. A primeira versão apagava as marcas nas duas situações, e o agente a corrigiu na revisão, com teste. Opções não registradas na fonte.
- **Lib `machine-client`**: 1) um bean por serviço, herdado de uma base; 2) um bean na lib, com o ARN na configuração. **Escolhida**: 2, porque cada aplicação tem um só cliente de máquina. Variáveis de ambiente e `serverless.yml` não mudaram.
- **Do id para a chave**: a chave do campo, ou o id quando ela falta, a mesma regra do interpretador.
- **Sem teste**: a marca perdida quando o dado é refeito.
- **Risco**: pela leitura do Quarkus, sem conferir, o Secrets Manager fora do ar na partida derrubaria a função do `task`, como já vale para o `run-worker`.
- **Conferido**: 438 testes dos dez projetos verdes, `quarkusBuild` do `task`, do `run` e do `run-worker` e `validate` dos contratos.
- **Fonte**: `ret-g116-task.md`, seção "Segunda parte", às 16:44.

### 12.32 (23/12 16:45): a migração de execução perde a marca "Não conferido na API"

- **Questão**: a execução nova nasce dos dados das etapas, sem a marca. O valor continua e o cartão passa a mostrá-lo como se a API o tivesse conferido. O histórico da tarefa mantém o registro.
- **Opções**: 1) aceitar e documentar; 2) segurar o PR da #116 até corrigir, com cerca de sete arquivos no `run` e na `run-persistence`; 3) enviar a #116 agora e corrigir enquanto a esteira roda, no mesmo PR se houver outra rodada, ou no de fechamento da entrega (#120).
- **Escolhida**: 3. A 1 deixaria a tela dizer o que não aconteceu. A 2 atrasa a esteira sem necessidade, porque só afeta quem migra uma execução com campo não conferido.
- **Fonte**: `ret-g116-task.md`, "Lacuna para decidir".

### 12.32 (23/12 17:04): a marca na migração entra já no PR da #116

- **Questão**: a decisão anterior deixava a correção para depois do envio. Pelo que o agente estimou, seriam sete arquivos, com a marca no registro da migração e na entrada do workflow.
- **Opções**: 1) manter a decisão e corrigir enquanto a esteira roda; 2) levar a marca na própria entrada de retomada (`ResumeEntry`), ao lado dos dados já remapeados, antes do envio.
- **Escolhida**: 2. A análise já troca o endereço dos dados ali, e o registro da migração já guarda essa entrada. São cinco arquivos de produção, sem mexer no `MigrationRecord` nem no `RunInput`. O agente evitou esse caminho porque a `process-graph` não estava na lista dele. A vaga de envio ainda não tinha começado, e o custo foi nenhum.
- **Execuções já gravadas**: a entrada sem o campo novo é lida como "tudo conferido".
- **Fonte**: `RunMigrationAnalyzer`, `MigrationVerdicts` e `UncheckedMarks`.

### 12.33 (23/12 17:01): conflitos do rebase sobre a `main` com os traces

- **Questão**: a branch da #116 e o PR #137 mudaram os mesmos trechos do `task` e do `activity-worker`.
- **Opções**: 1) resolver ficando com um dos lados; 2) juntar os dois, com cada acréscimo no lugar novo.
- **Escolhida**: 2. No `task/serverless.yml` ficam as variáveis dos traces e as da conferência; no `TaskForm`, a regra dos arquivos (`requireFileRules`) passa a morar no `FormField`, onde a conferência também está; os locks do `task` foram gerados de novo; no `activity-worker`, vale a versão desta branch, que já importava a lib de traces. O índice dos ADRs ficou em ordem, com o 0054 entre os da observabilidade.
- **Fonte**: `git rebase` das 17:01, sobre `a02ddeb1d`, e a compilação dos 16 projetos Java depois dele.

### 12.33 (17:29): a primeira esteira do PR [#142](https://github.com/mateusmacedo/process-platform/pull/142) reprovou um teste de 370

- **Questão**: "o campo que exige a conferência segura a conclusão até a API voltar" esperava a frase "A API não respondeu.", com ponto final, e não a achou nas três tentativas.
- **Opções**: 1) mudar a tela para a frase do teste; 2) corrigir o teste; 3) rodar de novo.
- **Escolhida**: 2. A tela está certa: o campo que não pode concluir sem a conferência diz "A API não respondeu, e a etapa não conclui sem essa conferência", e o teste repetia a frase do outro caso, em que a etapa pode concluir. A expectativa nova confere a frase própria desse caso. Não foi falha de tempo, então rodar de novo não mudaria nada.
- **Conferência antes do push**: o teste parava ali, e o resto dele nunca tinha rodado. O painel desta worktree foi aplicado no Floci às 17:29 e o arquivo rodou na máquina: cinco dos seis testes passaram, entre eles o corrigido. O do construtor estourou os 30 s com outra prova ocupando a máquina; ele passou no CI nesta mesma ponta e não foi repetido.
- **Fonte**: log do job `E2E` e `checked-field-input.tsx`.

### 12.33 (17:29): ordem dos merges com o PR #143

- **Questão**: o combinado era o PR final da observabilidade (#143) esperar a #116. Ele ficou verde às 17:26, e a #116 reprovou.
- **Opções**: 1) manter a ordem, e o #143 repete a esteira depois; 2) o #143 entra primeiro, e a correção da #116 já sai sobre a `main` nova.
- **Escolhida**: 2, proposta pela sessão friday. A #116 precisa de outro push de qualquer jeito, e assim nenhuma esteira se repete por causa da ordem.
- **Fonte**: mensagens das duas sessões e os checks dos dois PRs.

### 12.33 (17:47): a contagem dos contratos e um push antes do rebase

- **Questão**: `Checks` e `Análise` do PR #142 reprovaram pelo mesmo teste: `check-contracts.spec.ts` fixa 278 exemplos, e a branch traz 284. A `Análise` parou aí, e o Sonar não chegou a rodar.
- **A contagem**: os seis a mais são os exemplos da conferência (dois válidos e quatro inválidos), conferidos pelo `git diff`. O número foi atualizado, como nas mudanças de contrato das outras partes. A alternativa, tirar a contagem do teste, deixaria passar um exemplo que o validador não lê.
- **Opções para o envio**: 1) esperar o #143 entrar e enviar tudo junto, descobrindo os achados do Sonar só depois; 2) enviar já as duas correções, para a análise rodar no GitHub enquanto o #143 não entra, e levar o que ela apontar no push do rebase.
- **Escolhida**: 2. O número de pushes é o mesmo se o Sonar apontar algo, e ele apontou na primeira passada do PR #139.
- **Fonte**: logs dos três jobs, `git diff --name-status` dos contratos.

### 12.33 (18:12): os dez achados do Sonar na segunda esteira do PR #142

- **Questão**: na ponta `d17dc593b`, `Checks`, `E2E` e `Format` passaram, e o gate ficou em `OK`, com 97,7% de cobertura nova. A `Análise` reprovou, porque a regra é nenhum achado aberto, e havia dez. Oito têm uma correção só: um nome, uma constante que já existia, um padrão de record, um encadeamento opcional, um comentário e três funções divididas por papel. Dois pediam escolha de desenho.
- **O `InterpreterWorkflow` com 21 dependências, uma acima do teto** (`java:S6539`): a que passou do teto é o `UncheckedMarks`, desta branch. Opções: 1) trocar a forma de citar um tipo antigo, para a ferramenta contar 20; 2) tirar do workflow outra responsabilidade, sem relação com a #116; 3) passar as marcas para o `RunActivityCalls`. **Escolhida**: 3. As marcas só servem à projeção, e quem monta o pedido da projeção é o `RunActivityCalls`, que já recebe a entrada da execução, com as marcas da migração dentro. O workflow só avisa a decisão aceita. A 1 calaria a ferramenta, e a 2 mexeria em código que os históricos gravados repetem.
- **O `DecideTask` com oito parâmetros** (`java:S107`, também no `UseCases`): opções: 1) um objeto só para juntar parâmetros; 2) receber pronto o `DecisionFiles`, que o construtor já montava com dois deles. **Escolhida**: 2. O `FieldChecks` já é um bean assim, e nenhum tipo novo aparece.
- **Fonte**: API de achados do SonarCloud, que lista cada uso contado no S6539.

### 12.33 (18:57): dois jobs do PR #142 estouraram o tempo do runner

- **Questão**: na ponta `89caf9e28`, a `Análise` passou sem achado, e dois jobs caíram por tempo. O `PR rules` parou depois de 11 minutos montando o grafo do Nx, que chama o Gradle. O `Checks` bateu no teto de 30 minutos com todas as tarefas verdes: `Verificar sync` levou 5 minutos, contra 12 segundos na ponta anterior, e o passo das tarefas, 24, contra 14.
- **Opções**: 1) aumentar o teto dos jobs; 2) repetir só os dois jobs, no mesmo commit; 3) um commit novo para disparar tudo de novo.
- **Escolhida**: 2, como manda a rule `local-ci-first` para falha de infraestrutura. O `PR rules` passou em 1m27s na repetição. O teto fica como está: a causa é o cache do Gradle do runner, que restaura 175 MB e deixa o resto para o Maven Central, e isso é assunto de outra mudança.
- **Fonte**: tempos dos passos na API do GitHub Actions e log do job.

### 12.21, 12.28 e 12.33 (20:04): o roteiro da conferência final usa o botão de reler da tela

- **Questão**: com a `main` implantada no Floci (`1b620ad31`), o roteiro da #116 parou no construtor. O Chrome derrubou a leitura das conexões com `ERR_NETWORK_CHANGED`, porque a rede do Docker muda quando uma Lambda sobe, e a tela mostrou o motivo com o botão "Ler as conexões de novo". O roteiro só sabia usar o "Tentar de novo".
- **Opções**: 1) o painel repetir sozinho a leitura que caiu; 2) o roteiro clicar no botão que a tela oferece, como a pessoa faria.
- **Escolhida**: 2. O painel se comportou como foi desenhado: disse o que houve e deixou reler sem perder o que já estava no formulário. Repetir sozinho mudaria todas as leituras do painel por causa de uma queda que é da rede da máquina.
- **Fonte**: `final-real-116.log` e a captura da tela na falha.

### 12.21, 12.28 e 12.33 (20:18): teto de instâncias das Lambdas durante a conferência

- **Questão**: o roteiro da #120 parou com 968 MB de memória livre. Havia 17 instâncias do `access` e 10 do `board`. Com a máquina carregada, a partida fria passa do prazo de quem chama, a tela relê, e cada releitura sobe outra instância; a subida muda a rede do Docker, que derruba mais leituras.
- **Opções**: 1) repetir até dar certo; 2) teto geral de contêineres no `infra/local` (`service-max-containers` do Floci), que muda o ambiente de todos e pede recriar o Floci; 3) concorrência reservada por função, posta pela API do Floci só durante a conferência e retirada no fim, com as instâncias aquecidas antes.
- **Escolhida**: 3. Acima do teto a chamada é recusada na hora, em vez de subir outra instância, e a retirada é um comando por função. O teto permanente do ambiente fica como sugestão ao mantenedor.
- **Fonte**: contagem de contêineres e memória às 20:12 e a documentação da Lambda do Floci ("Concurrency enforcement").

### 12.33 (20:26): a conferência final achou um defeito que nenhum teste via

- **Questão**: no Floci, com o teto de instâncias, o roteiro da #120 chegou à conferência do CNPJ, e a tela disse que a API não respondeu. O `activity-worker` tinha respondido `refused` em 352 ms; o `task` falhou ao ler a resposta, com `ContextNotActiveException`. A causa é o `BodyCapture` do `task`: um interceptador de leitura com `@Provider`, que o Quarkus aplica também às respostas dos clientes REST. O contexto do pedido falta quando duas coisas se somam: a tarefa lida do DynamoDB segue numa thread do SDK da AWS, e o cliente busca o token de máquina antes de chamar. Nenhum teste viu porque todos trocavam o cliente por um simulado, com o cliente OIDC desligado.
- **Opções**: 1) restringir o interceptador ao servidor (`@ConstrainedTo`), que é a anotação do Jakarta REST para isso; 2) desligar a descoberta automática de interceptadores no cliente (`provider-autodiscovery`), que vale para todos os clientes; 3) o interceptador ignorar a falta do contexto, o que esconde a causa.
- **Escolhida**: 1, com um teste que faz a conferência inteira por HTTP, com o segredo, o token e a resposta servidos pelo próprio teste. O `run` e o `board` têm a mesma classe, mas nenhum cliente deles busca token de máquina; ficam fora desta correção, como sugestão ao mantenedor.
- **Como o teste chegou à causa**: a primeira versão passou sem a correção, porque o fake das tarefas respondia na thread do Vert.x. Com o fake respondendo noutra thread, como o SDK, os três casos falharam com a mesma exceção do Floci. A leitura do papel no `access`, na mesma thread do SDK e sem o token, passou.
- **Conferido e descartado**: que as respostas do `access` trocassem o corpo usado no hash da chave de idempotência. Os três serviços calculam o hash antes da chamada.
- **Fonte**: logs das duas Lambdas às 20:23:58, `BodyCapture.java`, `Commands.java` dos três serviços e os fontes do cliente REST do Quarkus.

### 12.33 (21:02): os roteiros restantes com menos Lambdas, e o PR em rascunho antes deles

- **Questão**: com o `task` corrigido, o roteiro da #120 passou às 20:56. O da #116 e o da #113 foram interrompidos pela guarda de memória (967 MB e 997 MB livres), sem falha do produto. Havia 19 Lambdas das APIs e 17 dos consumidores no ar, e o navegador do mantenedor também estava aberto.
- **Opções**: 1) repetir do mesmo jeito e contar com a sorte; 2) baixar a guarda de 1 GB, com o risco de esgotar a memória de novo; 3) esperar as Lambdas ociosas saírem (5 minutos) e subir menos de cada uma: `access` 4, `process` 3, `board`, `run` e `task` 2.
- **Escolhida**: 3. O teto do `access` fica maior porque as outras APIs também o chamam. O pedido acima do teto recebe 503, e a tela oferece tentar de novo.
- **Ordem do trabalho**: a correção vai já para um PR em rascunho, e o GitHub a valida enquanto os roteiros rodam aqui. A documentação do fechamento entra num segundo push, depois deles. Perde uma rodada a mais da esteira; ganha os 25 minutos de espera e mostra cedo um achado do Sonar.
- **Fonte**: `final-real-116.log`, `final-real-113.log`, `docker ps` e a documentação do Floci (`container-idle-timeout-seconds: 300`).

### 12.21 e 12.28 (21:49): conferência enxuta no lugar dos dois últimos roteiros (decisão do mantenedor)

- **Questão**: os roteiros da #116 (21:25) e da #113 (21:38) passaram. O da #114 ficou 10 minutos parado, à espera de 3 GB livres, e o mantenedor pediu opções para acelerar.
- **Opções**: 1) trocar os roteiros da #114 e da #115 por uma checagem curta, que baixa o arquivo enviado no roteiro da #120 e compara o conteúdo; 2) mesclar já a correção e deixar a documentação e os dois roteiros para outro PR; 3) liberar memória e rodar os dois inteiros, com 15 a 25 minutos a mais.
- **Escolhida pelo mantenedor**: 1.
- **O que cobre o resto**: o roteiro da #120 montou o grupo com dois subcampos, gravou as duas linhas e enviou o arquivo; o `FlociTaskFilesTest` passou nos 3 casos contra o bucket real. Ficam sem conferência no Floci o subcampo obrigatório do grupo e o nome de arquivo com acento, que têm teste na esteira.
- **Erro do assistente nessa espera**: a condição de partida dos roteiros pedia 3 GB livres, ou 1,7 GB com 14 Lambdas das APIs no ar. Com o teto reduzido às 21:02, o máximo passou a ser 13, e o atalho nunca valia. Corrigido para 8.
- **Fonte**: resposta do mantenedor à pergunta das 21:48, `final-real-114.log` e `real116.sh`.

### 12.28 (22:12): a checagem do download vale como passou, sem uma quarta rodada

- **Questão**: a checagem que substituiu os dois roteiros rodou três vezes e terminou vermelha nas três. O download passou na primeira, às 21:51: o arquivo veio com o nome e o conteúdo certos. A falha era da conferência seguinte, a dos nomes dos campos nos dados do processo.
- **Causa**: duas, nenhuma do produto. O texto procurado tinha os dois-pontos, que a tela põe por CSS e não estão no texto da página. E o teto temporário de quatro Lambdas do `access` recusava pedidos com `503`, que os serviços devolviam como `500`; sem o desenho da versão, a tela mostra a chave no lugar do nome, como foi desenhada (`use-version-steps.ts`, com teste). Na terceira rodada, medida a cada instante, os nomes apareceram sempre que a leitura valeu.
- **Opções**: 1) corrigir a checagem, tirar o teto e rodar de novo, com mais uns 7 minutos; 2) aceitar o que as três rodadas já provaram e fechar.
- **Escolhida**: 2. O que faltava provar (download, linhas do grupo e nomes) apareceu nas rodadas, e o mantenedor pediu a conferência enxuta. O último passo da checagem, o `404` de um arquivo que não existe, não rodou no Floci; ele tem teste na esteira.
- **Fonte**: `final-real-download.log` das três rodadas e os logs de `process`, `board`, `task` e `run` no Floci.

### 12.33 (22:39): a máquina ficou sem memória, e o fechamento segue sem nova conferência no Floci

- **O que houve**: às 22:08 o teto temporário das Lambdas foi retirado, e às 22:10 a máquina tinha 1,4 GB livres. Entre 22:11 e 22:17 o sistema encerrou processos por falta de memória; no último registro havia 73 processos Java, com cerca de 10 GB. A máquina foi reiniciada duas vezes, e o fechamento desta entrega parou antes do commit.
- **Causa**: provável, pela ordem dos fatos e pela contagem de processos. Nada limita quantas Lambdas o Floci sobe ao mesmo tempo, e o teto que as continha saiu com a memória já baixa, sem esperar as ociosas terminarem.
- **Erro do assistente**: o mantenedor já tinha avisado, às 14:01, que o ambiente não podia continuar degradando. Retirar o teto não era necessário naquele momento.
- **O que se perdeu**: a pasta temporária da sessão, com os roteiros de apoio e os `final-real-*.log` citados como fonte nas entradas de 21:02 em diante. O código, os três documentos sem commit e a branch estão íntegros (`git fsck`, `git status`).
- **Opções**: 1) repetir os roteiros no Floci para refazer os registros; 2) seguir com o que já estava provado e registrado, sem abrir o painel nem os roteiros, com um passo pesado por vez.
- **Escolhida**: 2. Os resultados já estavam no relatório, e repetir os roteiros é o que esgotou a memória.
- **Fica para o mantenedor**: um limite permanente para as Lambdas do Floci. Ele fica fora do PR #144, porque muda a infraestrutura local e não o formulário.
- **Fonte**: `journalctl` do boot encerrado às 22:17 (`oom-kill` às 22:11:57, 22:16:20, 22:16:49 e 22:17:06) e a transcrição da sessão interrompida.

## Fechamento, depois do merge do PR #144

As entradas abaixo foram decididas entre 22:49 e 23:20 de 23/12/2026 e escritas às 23:22. Elas ficaram antes num comentário da [#120](https://github.com/mateusmacedo/process-platform/issues/120), e não aqui no momento da escolha, como a rule `decision-report` pede. Este registro corrige isso.

### 12.33 (23:09): a análise cancelada do Sonar não foi refeita

- **Questão**: a análise da `main` no merge do PR #142 (`1b620ad31`) terminou como cancelada. O passo dos testes TypeScript, que leva 6 minutos, ficou 40 parado, e o job passou do limite de 45. O runner não enviou o log.
- **Opções**: 1) refazer aquela análise; 2) esperar a do commit seguinte (`ed57038bc`), que contém o mesmo código.
- **Escolhida**: 2. O passo levou 6 minutos e a análise passou, com gate `OK`, notas A, 98,1% de linhas, 94,3% de ramos e 1,1% de duplicação. Se tivesse parado de novo, a causa seria nossa e pediria investigação.
- **Cuidado que ficou**: `check-quality-gate.sh main` sem o commit leu a análise anterior e respondeu "metas atendidas". Só vale com a revisão informada.
- **Fonte**: execuções 51452283876 e 51485778846 do `sonar.yml`.

### 12.33 (23:17): quatro worktrees removidas e uma mantida

- **Questão**: a rule `github-tracking` manda remover a worktree do trabalho concluído. A da #114 tinha 5 arquivos soltos, e a da #116 está montada no painel que roda no Floci.
- **Opções para a #114**: 1) manter até o mantenedor olhar; 2) conferir cada linha contra a `main` e remover. **Escolhida**: 2. De 43 linhas acrescentadas, 42 estão na `main`; a que falta é a lista de tipos de campo de antes do tipo arquivo. A pasta foi para a lixeira, de onde pode voltar.
- **Opções para a #116**: 1) reaplicar o painel a partir do checkout principal e remover já; 2) manter até o painel mudar de pasta. **Escolhida**: 2. Reaplicar mexeria no ambiente logo depois da falta de memória.
- **Estado do Terraform**: o da worktree da #112 era uma cópia antiga (serial 32); o que está em uso fica no checkout principal (serial 61) e não foi tocado.
- **Branches apagadas**: `feat/GH-112-visual-form-builder` (`518685965`), `feat/GH-113-conditional-fields` (`0957ab017`), `feat/GH-114-repeatable-fields` (`265330cbe`), `feat/GH-115-form-files` (`1f3011f6d`) e `feat/GH-116-api-field-check` (`89caf9e28`), sem commit fora da `main`.
- **Referências de backup apagadas**: `gh113-1023` (`0a58287f0`), `gh113-1130` (`6848198f0`), `gh114-1024` (`f7166ec48`), `gh114-1326` (`7e690888b`), `gh115-1250` (`992ce08fb`), `gh115-1345` (`35a0a7ba9`), `gh116-1701` (`92433e36a`) e `gh116-1808` (`d17dc593b`).
- **Fonte**: `git cherry`, `git diff` e `docker inspect` do painel.

### 12.33 (23:17): os dados de teste ficam no Floci

- **Questão**: sobraram o bucket `gh116-field-check`, uma pessoa de teste e o espaço "Conferência GH-112".
- **Opções**: 1) apagar tudo, o que passa pelas APIs e sobe Lambdas; 2) apagar só a pessoa e o bucket, o que deixa o espaço sem quem o apague pela tela; 3) deixar.
- **Escolhida**: 3. São locais e pequenos, e a memória da máquina pesa mais agora.

### 12.33 (23:20): os critérios foram marcados antes de a prova estar completa

- **O que houve**: os critérios da #113 à #116 e da #120 foram marcados de uma vez, com a prova de parte deles. A conferência feita em seguida achou a dos que faltavam: a simulação do campo condicional, o segredo da conexão e as versões já publicadas.
- **Opções**: 1) desmarcar os que ainda não tinham prova; 2) procurar a prova de cada um e publicá-la na issue, com o que não está coberto. **Escolhida**: 2, porque todos tinham prova.
- **Sem cobertura completa**: nenhum teste procura o segredo da conexão no log do `activity-worker`; a simulação não tem e2e de campo condicional; e nenhuma execução antiga em curso foi conferida no Floci, só os 16 históricos gravados.
- **Fonte**: comentários da #113, da #114, da #115, da #116 e da #120.

### 12.33 (23:21): este registro vai num PR próprio

- **Opções**: 1) deixar as decisões só no comentário da #120; 2) um PR só de documentação, com issue própria. **Escolhida**: 2 ([#145](https://github.com/mateusmacedo/process-platform/issues/145)). Custa uma esteira a mais; mantém o relatório completo, como a regra exige.
