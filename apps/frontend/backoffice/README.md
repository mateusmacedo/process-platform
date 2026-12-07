# Backoffice

[![Quality gate](https://sonarcloud.io/api/project_badges/measure?project=mateusmacedo_process-platform&metric=alert_status)](https://sonarcloud.io/summary/overall?id=mateusmacedo_process-platform) [Métricas desta pasta no SonarQube Cloud](https://sonarcloud.io/code?id=mateusmacedo_process-platform&selected=mateusmacedo_process-platform%3Aapps%2Fbackoffice)

Painel administrativo em **Next.js 16** (App Router) e **React 19**, com o shell do **CoreUI Free 5.x**: menu lateral filtrado por permissão, cabeçalho com o espaço de trabalho em uso e tema claro, escuro e automático, breadcrumb e rodapé com o ambiente. As decisões por trás estão nos ADRs [0003](../../../docs/adr/0003-coreui-free-no-backoffice-nextjs.md) e [0006](../../../docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md).

Projeto Nx `backoffice`, com tags `scope:backoffice` e `type:app`. Os testes de ponta a ponta ficam em [`apps/frontend/backoffice-e2e`](../backoffice-e2e).

## O que o painel faz

| Rota                  | Item do menu          | O que é                                                                                                       |
| --------------------- | --------------------- | ------------------------------------------------------------------------------------------------------------- |
| `/`                   | Início                | Página inicial.                                                                                               |
| `/quadro`             | Quadro                | Quadro de tarefas: cada tarefa é um card, que pode ter cards filhos e seguir um processo. Pede `boards:read`. |
| `/processos`          | Processos › Editor    | Editor visual e catálogo de processos.                                                                        |
| `/processos/execucao` | Processos › Execuções | Lista dos processos em andamento nos cards; com `?ref=` no endereço, o diagrama de uma execução.              |
| `/processos/tarefas`  | Processos › Tarefas   | Caixa de tarefas: as etapas que esperam uma pessoa nos cards de todos os quadros.                             |
| `/sem-acesso`         | fora do menu          | Destino de quem não tem workspace e de quem abre uma área que o workspace ativo não libera.                   |

"Quadro" e "Processos" levam o selo "Beta" no menu. O processo é desenhado e publicado em `/processos` e executado nos cards de `/quadro`. As seções [Quadro](#quadro), [Processos](#processos) e [Onde os dados ficam](#onde-os-dados-ficam) detalham cada parte.

## Comandos

Todos pela raiz do repositório, via Nx:

```bash
pnpm nx dev backoffice          # servidor de desenvolvimento em http://localhost:3000
pnpm nx build backoffice        # next build (gera o artefato standalone)
pnpm nx start backoffice        # next start, depois do build
pnpm nx lint backoffice         # fronteiras do Nx (ESLint mínimo)
pnpm format:check                # Biome: formatação e lint do código
pnpm nx test backoffice         # Vitest com jsdom
pnpm nx e2e backoffice-e2e                # Playwright (Chromium por padrão)
```

## Variáveis de ambiente

Copie `.env.example` para `.env.local` e ajuste. O arquivo `.env` é ignorado pelo git.

| Variável                | Padrão       | Descrição                                                                                                                                                                             |
| ----------------------- | ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `NEXT_PUBLIC_APP_NAME`  | `Backoffice` | Nome do painel: título da aba, marca do menu e rodapé.                                                                                                                                |
| `NEXT_PUBLIC_STAGE`     | `local`      | Ambiente exibido no rodapé: `local`, `dev`, `homolog` ou `prod`. Outro valor falha o build.                                                                                           |
| `NEXT_PUBLIC_PANEL_API` | vazio        | `on` liga a API do painel, sem a qual o quadro não abre; vazio, as definições de processo ficam no navegador. Não leva endereço: a API é chamada pelo BFF. Outro valor falha o build. |

Variáveis `NEXT_PUBLIC_*` **entram no bundle do navegador** no build. Nunca coloque segredo nelas. A leitura é feita em um único lugar, `src/core/config/app-config.ts`, que expõe `appConfig` (nome, ambiente, se a API do painel está ligada e crédito do rodapé) e o enum `AppStage`.

### API do painel

Com `NEXT_PUBLIC_PANEL_API=on`, o quadro lê e grava por comandos no serviço `board`, e as definições de processo são lidas e gravadas pela API, um documento inteiro por vez, com conflito de revisão quando outra pessoa gravou antes. Sem a flag, as definições de processo ficam no `localStorage`, e o quadro não abre: `/quadro` e as telas que leem quadros dizem "Os quadros precisam da API do painel, que está desligada neste ambiente.". O detalhe está em [Onde os dados ficam](#onde-os-dados-ficam).

O painel não chama a API direto: o cliente usa a própria origem, em `/panel-api/*`, e o [`backoffice-bff`](../../backend/backoffice-bff/README.md) repassa a chamada com o token de quem está logado ([ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). No ambiente local, quem leva `/panel-api/*` ao BFF é o rewrite do `next.config.js`, com `BFF_URL`. O backend das definições de processo ainda não existe: localmente, elas são servidas pelo mock de [`apps/frontend/backoffice-mock`](../backoffice-mock/README.md), que o BFF alcança em `http://127.0.0.1:4010`:

```bash
pnpm nx run backoffice-mock:up
```

Com o mock no ar, suba o BFF e o painel como na seção [Sessão](#sessão), pondo `NEXT_PUBLIC_PANEL_API=on` na linha do `pnpm nx dev backoffice`. No modo HTTP local, o BFF já aponta `PANEL_API_BASE_URL` para o mock; no stage `local` do Floci a variável fica vazia, porque a Lambda não alcança o mock, e as rotas das definições de processo só existem no modo HTTP (`pnpm nx serve backoffice-bff`). As do quadro o BFF leva ao serviço `board` ([README do BFF](../../backend/backoffice-bff/README.md#tradução-para-o-board)), e não mais ao mock: com a API ligada, o `/quadro` lê e grava pelas rotas do `board`, no workspace ativo da sessão, e precisa do `board` implantado e do BFF no ar. O mock ignora o `Bearer`: validar o token fica para a API real.

O código da API fica em `src/shared/api`: o cliente HTTP (tempo limite, Problem Details, `ETag` e `If-Match`, `Idempotency-Key` e o download de arquivo com o nome do `Content-Disposition`), os tipos do contrato, os clientes do serviço `board`, um arquivo por capacidade, com o texto de tela de cada `code` em `board-errors.ts`, e o `usePanelApi()`, que é por onde as telas pedem a API e que devolve `null` quando a flag está desligada. O que muda com e sem a API, os cenários de falha do mock e o uso no e2e estão no [guia da API do backoffice](../../../docs/guides/backoffice-api.md); a decisão, no [ADR 0018](../../../docs/adr/0018-contrato-openapi-e-mock-da-api-do-backoffice.md).

## Quadro

A rota `/quadro` é um quadro kanban. Há vários quadros, cada um com nome e prefixo próprio no código dos cards (`QD-12`). As colunas podem ser ocultas ou bloqueadas, e os cards arquivados ficam numa coluna própria. O menu de toda coluna, menos o da coluna de conclusão, oferece o limite de cards. Por padrão, passar dele só destaca a coluna; com "Bloquear a entrada de cards com a coluna cheia", quem arrasta, move pelo teclado ou pelo painel, ou cria um card numa coluna cheia recebe o aviso e o card fica onde está. Regras do quadro e processos continuam movendo, e o histórico do card registra a entrada acima do limite. "Início automático de processo", também em "Configurar quadro", liga um tipo de card (ou qualquer tipo) e uma coluna a um processo publicado: o card que uma pessoa põe na coluna, por arraste, teclado, painel ou criação, e que não tem processo em andamento, começa o processo na versão guardada no quadro. Movimento feito por regra do quadro e card criado por um processo não iniciam, e a coluna de conclusão não entra. Quando o processo vinculado tem marcos, o mesmo vínculo mostra a coluna de destino de cada um: ao chegar ao bloco do marco, a execução registra o marco na trilha e o card vai para a coluna escolhida. Isso vale para a execução da versão vinculada em card do tipo do vínculo, iniciada pelo quadro ou pela pessoa. Marco sem coluna não move o card, coluna bloqueada não o recebe, e a regra que leva o card do processo concluído para a coluna de conclusão, quando ligada, prevalece sobre o marco do bloco de Fim. O vínculo também marca colunas protegidas: nelas, o card do tipo do vínculo só entra levado pelo processo (marco ou fim) ou por regra do quadro, e quem tenta arrastá-lo, movê-lo pelo teclado ou pelo painel, ou criar um card ali recebe o motivo e o card fica onde está. Sair da coluna protegida e mudar de posição nela continuam livres; o card que volta do arquivo e o card criado por um processo para executar uma etapa não são barrados, e a coluna de entrada do vínculo não pode ser protegida. O card tem tipo, responsável, etiquetas, prazo, checklist, comentários, anexos e histórico. Os tipos ("Pedido", "Negociação") são um catálogo de cada quadro, mantido em "Gerenciar tipos": o card sem tipo escolhido é do tipo padrão, "Cartão", e só os outros ganham selo no card. Um tipo usado por algum card, inclusive arquivado, só sai do catálogo depois que esses cards mudam de tipo. A barra do quadro tem busca (que também acha o card pelo nome do tipo) e filtro por etiqueta e por tipo. O quadro não tem desfazer, e o card não é excluído: sai do quadro pelo arquivo, de onde volta por "Restaurar". O endereço guarda o quadro e o card abertos (`?quadro=<id>&card=QD-12`), e o quadro obedece a ele: o link que chega pedindo outro quadro, como os da lista de execuções e os das relações, troca o quadro e abre o card pedido, mesmo com outro card aberto antes.

Com a API ligada, o quadro vive no serviço `board` (`ServiceKanbanBoard`, sobre a porta `BoardCommandStore`): cada ação da tela vira um comando, enviado na ordem em que foi feita, e o que espera o serviço (criar coluna, card, etiqueta, tipo, cópia e card filho) só aparece com o id que ele deu. A lista de quadros é a do workspace ativo e pode vir vazia: aí a tela diz "Nenhum quadro neste espaço." e, para quem tem `boards:create`, oferece "Criar quadro". Os cards chegam por coluna, uma página por vez, com "Carregar mais" e os avisos de carregando e de falha (com nova tentativa) no pé de cada coluna; a contagem e o limite usam o total que o serviço informa. A recusa do serviço aparece no aviso acima do quadro, com o texto do `code`; na revisão velha (`412`), a tela mostra o card relido e pede para refazer a mudança. A falha passageira para os comandos seguintes até "Tentar de novo", que repete a mesma `Idempotency-Key`. A digitação do título, da descrição e dos campos do tipo vira um comando só enquanto espera a vez; a edição já enviada não muda, para a nova tentativa repetir o mesmo pedido com a mesma chave. O painel de detalhes lê à parte, pelas leituras da porta (`BoardReadings`), os comentários (com o nome de quem escreveu; "Excluir" só aparece no comentário da própria pessoa, pelo `personId` da sessão), os anexos (o arquivo é baixado com o nome dele, e o acima de 500 KB é recusado com o texto do `413`), o histórico em frases, do mais recente ao mais antigo, as relações com as duas pontas e as pessoas do espaço, que podem ser responsáveis; cada leitura vem aos poucos, com "Carregar mais", e é relida depois do comando que a muda. O progresso dos filhos usa a contagem do serviço, e o tipo do card mostra os campos dele, com o campo recusado (`422 invalid_card_fields`) marcado e o motivo. Em "Gerenciar tipos", o botão "Campos" de cada tipo abre os campos dele: criar, editar, subir, descer e remover, nos formatos texto, número decimal, data, sim ou não e lista de opções, com rótulo, valor inicial e obrigatório. O nome do campo nos valores do card sai do rótulo e não muda depois. Cada ação grava a lista inteira e trava as outras até a resposta; a recusa do serviço aparece na parte recusada do campo e no aviso da janela. As iniciais do responsável no card da coluna, e o nome dele na lista, vêm dos membros do espaço, lidos uma vez por quadro aberto. O arquivo do quadro também vem do serviço, aos poucos (a contagem ganha "+" enquanto há mais), e é relido depois de arquivar ou restaurar. O motor de processos do navegador continua calculando a execução e grava o resultado nos campos de transição do card e do quadro; o que ele muda no quadro (mover o card, criar o card filho de uma etapa) vira comando do `board`. Sem a API, a tela diz "Os quadros precisam da API do painel, que está desligada neste ambiente." no lugar dos quadros, e o painel não guarda nada do quadro no navegador além das preferências de tela.

### Cards filhos, dependências e relações

| Recurso                  | Como funciona                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Card filho               | Um card pode ter um card pai, e o filho também pode ter filhos. Pai e filho podem estar em colunas diferentes.                                                                                                                                                                                                                                                                                                                            |
| Progresso                | O card pai mostra quantos descendentes estão na coluna de conclusão, e não só os filhos diretos: "2/5 filhos" ou, quando há netos, "2/5 descendentes". Sem coluna de conclusão no quadro, mostra só quantos filhos o card tem.                                                                                                                                                                                                            |
| Item de checklist        | "Converter em card filho" tira o item do checklist e cria o card filho na coluna do pai.                                                                                                                                                                                                                                                                                                                                                  |
| Duplicar com filhos      | Copia o card com todos os descendentes. As cópias não levam processo, dependências, relações com outros quadros nem histórico. O botão aparece no card que tem filhos.                                                                                                                                                                                                                                                                    |
| Dependência              | A seção "Dependências" do card lista quem o bloqueia e quem ele bloqueia. O quadro recusa a dependência que fecharia um ciclo. O card leva o selo "Bloqueado" enquanto houver bloqueador fora da coluna de conclusão.                                                                                                                                                                                                                     |
| Relação com outro quadro | A seção "Relações com outros quadros" do card escolhe um quadro e um card dele. A relação fica nos dois cards: o serviço `board` grava as duas pontas juntas ([ADR 0038](../../../docs/adr/0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md)). Cada relação é um link que abre o card no quadro dele, e o card leva um selo com a contagem ([ADR 0020](../../../docs/adr/0020-relacao-entre-cards-de-quadros-diferentes.md)). |

### Regras do quadro

Ficam em "Configurar quadro", todas desligadas até alguém ligar. As cinco primeiras dependem da coluna de conclusão e ficam travadas enquanto o quadro não tem uma.

| Regra                             | Efeito                                                                           |
| --------------------------------- | -------------------------------------------------------------------------------- |
| Card pai espera os filhos         | O card pai só entra na coluna de conclusão depois de todos os filhos.            |
| Card pai acompanha os filhos      | Quando o último filho chega à coluna de conclusão, o serviço leva o card pai.    |
| Conclusão espera o processo       | O card com processo em andamento não entra na coluna de conclusão.               |
| Processo concluído conclui o card | Quando o processo termina, o card vai para a coluna de conclusão.                |
| Conclusão espera as dependências  | O card bloqueado por outro ainda não concluído não entra na coluna de conclusão. |
| Card filho herda do pai           | O card filho novo recebe o responsável e as etiquetas do card pai.               |

### Visões

| Visão  | O que mostra                                                                                                                                                                                        |
| ------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quadro | As colunas com os cards. "Linhas por card pai" agrupa os cards em linhas, uma por card pai.                                                                                                         |
| Lista  | Um card por linha, com código, título, coluna, responsável, prazo, progresso, processo e etiquetas. "Lista em árvore" põe cada card abaixo do pai, com recuo por nível, e deixa recolher os filhos. |
| Etapas | As etapas pendentes dos processos em andamento nos cards, da que vence primeiro para as sem prazo, com filtro por papel e a atrasada em destaque.                                                   |

O filtro "Filtrar por hierarquia" (só cards pai, só filhos ou só de topo) soma-se à busca, às etiquetas e aos tipos. A visão escolhida, a árvore e as linhas recolhidas ficam guardadas no navegador, por quadro.

### Processo no card

A seção "Processo" do card liga o card a um processo publicado em `/processos`.

| Passo               | O que a tela faz                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| ------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Iniciar             | "Escolher processo" lista os processos publicados, cada um na última versão, e "Iniciar processo" começa a execução.                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| Etapas              | Cada etapa ativa aparece com o tipo, o papel, as instruções, o prazo e a ação do tipo dela: concluir, seguir por um caminho, aprovar ou rejeitar, registrar o evento ou uma exceção. A etapa parada numa junção só espera.                                                                                                                                                                                                                                                                                                                                                             |
| Campos              | A etapa pede os campos que o processo definiu para ela. Campo obrigatório vazio recusa a conclusão, e a rejeição de uma aprovação exige a observação.                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| Card filho de etapa | "Criar card filho para esta etapa" cria um card filho com o nome da etapa. A etapa entregue é resolvida **só no card filho**: ele ganha a seção "Etapa do processo", com as instruções, os campos e os botões, e o card pai mostra a etapa só para leitura, com o link para o filho. Resolver a etapa segue o processo do card pai e leva o filho para a coluna de conclusão. Levar o filho à conclusão à mão conclui a etapa que não pede nada; a que pede campo obrigatório ou uma escolha recusa o movimento, com o motivo. A visão "Etapas" aponta o card filho da etapa entregue. |
| Dados               | O campo com valor inicial já abre preenchido com o que as etapas anteriores produziram, e a pessoa pode alterar. "Dados do processo" lista o que cada etapa produziu até ali.                                                                                                                                                                                                                                                                                                                                                                                                          |
| Decisão automática  | A decisão marcada como automática segue sozinha pelo ramo cuja condição for atendida. Quando nenhuma condição serve, ou uma delas não pode ser calculada, a etapa espera a escolha de uma pessoa, e a trilha diz o motivo.                                                                                                                                                                                                                                                                                                                                                             |
| Trilha              | "Trilha da execução" guarda cada passo, com quem o fez, a observação e os valores dos campos.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| Diagrama            | "Ver diagrama" abre `/processos/execucao?ref=<id do quadro>:<id do card>`, com a etapa atual marcada no desenho.                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |

O processo em andamento pode ser pausado e cancelado. Pausado ("Pausar processo"), ele continua em andamento, mas nenhuma etapa avança até "Retomar processo"; os prazos continuam correndo, e a pausa e a retomada ficam na trilha, com quem e quando. O selo do card e a lista de execuções mostram "pausado". O encerrado pode ser removido do card ou dar lugar a outro. O card mostra o selo do processo, com as etapas feitas e o total, e avisa quando há etapa atrasada.

A execução fica **congelada na versão** em que começou: o quadro guarda o roteiro daquela versão. Publicar uma versão nova não muda o card, que só avisa que ela existe.

## Processos

A rota `/processos` é o editor visual de processos, feito com o React Flow ([ADR 0016](../../../docs/adr/0016-react-flow-no-editor-de-processos.md)): blocos arrastados da biblioteca para o canvas e ligados por conexões. O bloco "Aprovação" tem uma saída para aprovar e outra para rejeitar. Os blocos "Etapa", "Tarefa humana" e "Aprovação" aceitam campos a preencher (texto curto, texto longo, número, data, lista de opções e caixa de marcação), que podem ser obrigatórios. "Tarefa automatizada" e "Enviar mensagem" têm os mesmos campos com o nome "Campos do resultado": é o que a etapa registra ao ser concluída.

As raias são colunas por papel responsável, criadas no painel "Raias". A largura de cada uma muda arrastando a borda direita dela (ou com as setas, com a borda em foco), pelo campo de largura do painel, ou sozinha quando um bloco é solto além da borda sem mudar de raia. As colunas à direita acompanham com os blocos delas, e a raia nunca fica mais estreita que o que contém.

O Evento de exceção fica preso à borda de uma Tarefa humana, Aprovação, Tarefa automatizada ou Subprocesso (botão "Adicionar evento de exceção" do painel). Para a ligação não depender só da posição, o círculo traz ao lado o nome e o gatilho dele ("Tempo esgotado, após 3 dias"), e as exceções da mesma etapa empilham os rótulos. Selecionar a etapa destaca as exceções dela, e selecionar a exceção destaca a etapa. O painel de propriedades diz o mesmo em texto: a exceção mostra "Presa à etapa", a etapa lista "Exceções desta etapa" com o gatilho de cada uma, e cada nome leva a seleção ao outro bloco. O leitor de tela ouve a dona no nome do bloco ("Evento de exceção: Aprovação atrasada, presa a Aprovar a compra").

### Dados entre etapas

O que uma etapa produz fica disponível para as seguintes ([ADR 0019](../../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)). As expressões são escritas em CEL e leem um dado como `etapas.<chave do bloco>.<chave do dado>`.

| Parte              | Como funciona                                                                                                                                                                                                                                                                                                                                                                                                         |
| ------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Chave              | Todo bloco que produz dado e todo campo têm uma chave: a escrita em "Chave nas expressões" ou, com o campo vazio, a sugerida pelo nome. Toda etapa que escolhe um caminho oferece `saida`; a aprovação, também `parecer`.                                                                                                                                                                                             |
| Decisão automática | "Decidir sozinho pelas condições" faz a condição de cada ramo ser calculada. A condição pode ser escrita ou montada pelo construtor: um dado, a comparação e o valor.                                                                                                                                                                                                                                                 |
| Valor inicial      | Cada campo aceita uma expressão que calcula o valor com que ele começa.                                                                                                                                                                                                                                                                                                                                               |
| Subprocesso        | "Dados de entrada" são calculados com os dados do canvas de fora e lidos dentro como `entrada.<chave>`. "Dados de saída" são calculados com os dados de dentro e lidos fora como dados do bloco. "Desenho do subprocesso" escolhe entre desenhar aqui e chamar uma versão publicada de outro processo: a versão escolhida é copiada, congelada, para dentro do bloco, e editar o desenho de dentro desliga a chamada. |
| Dados disponíveis  | Lista o que os blocos anteriores oferecem, com a referência pronta para copiar.                                                                                                                                                                                                                                                                                                                                       |
| Problemas          | O editor aponta a chave que não serve ou se repete, o erro de escrita da expressão e o dado que não existe. Ler um bloco que pode não ter rodado antes é um aviso.                                                                                                                                                                                                                                                    |

Renomear um bloco ou um campo sem chave escrita muda a chave sugerida, e a expressão que a citava passa a ser apontada como problema. Escolher o dado no construtor ou copiá-lo de "Dados disponíveis" grava a chave, e ela deixa de mudar.

### Catálogo

O editor trabalha sobre um catálogo com vários processos. O seletor "Processo" troca o processo aberto e mostra a situação dele: "Rascunho", "Publicada vN" ou "Publicada vN, com alterações não publicadas".

| Parte              | Como funciona                                                                                                                                                                                                                                                                                                                                                                                                                      |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Rascunho           | O desenho em edição, um por processo. É gravado por "Salvar rascunho", completo ou incompleto.                                                                                                                                                                                                                                                                                                                                     |
| Versões publicadas | "Publicar versão" confere os erros do desenho, compila-o no roteiro que o quadro executa e grava a versão seguinte. A versão publicada não muda. "Versões" lista as publicadas e abre uma delas como rascunho. "Comparar revisões" mostra, entre duas versões ou entre uma versão e o rascunho salvo, os blocos, conexões e raias acrescentados, removidos e alterados, e o que mudou em cada bloco; posição e largura não contam. |
| Simulação          | "Simular", na barra do editor, roda o desenho como ele está no próprio motor, sem gravar nada e sem card: a pessoa preenche os campos, escolhe os caminhos e aciona as exceções etapa por etapa, e o diagrama mostra o caminho percorrido. O processo com erro não simula.                                                                                                                                                         |
| Marco do quadro    | "Marco do quadro", nos blocos de tarefa, aprovação, mensagem, espera, temporizador, subprocesso e fim, dá um nome ao ponto do processo. O nome vai para o roteiro publicado; no quadro, o início automático dessa versão liga cada marco a uma coluna, e o card segue para ela quando a execução chega ao bloco.                                                                                                                   |
| Arquivamento       | "Arquivar processo" tira o processo do seletor e dos processos que o quadro oferece. As versões continuam guardadas, e "Arquivados" o restaura. Não há exclusão.                                                                                                                                                                                                                                                                   |

"Novo processo" e "Ações do processo" criam, renomeiam, descrevem e duplicam um processo.

### Execuções

A rota `/processos/execucao` tem duas telas, conforme o endereço:

| Endereço                           | Tela                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| ---------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Sem `ref`, como o menu a abre      | A lista das execuções em andamento de todos os quadros: processo e versão, card, quadro, etapa atual, progresso, início e o link "Ver diagrama". As atrasadas vêm primeiro; depois, as iniciadas há mais tempo.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| `?ref=<id do quadro>:<id do card>` | O diagrama daquela execução, com cada bloco marcado como etapa atual, em espera, concluída ou com exceção acionada, e os links "Voltar ao card" e "Todas as execuções". O processo inteiro cabe na abertura. Selecionar um bloco abre, ao lado, o painel dele: a situação, os dados e os registros da etapa, e as ligações que chegam e saem, que levam ao bloco vizinho. A etapa com Evento de exceção lista as exceções dela (o gatilho, se a execução desviou por ela e para onde leva), e a exceção diz a que etapa está presa; no diagrama, selecionar uma destaca a outra. Sem seleção, o painel lista as etapas da execução. Os blocos e as bordas das raias se arrastam, e "Organizar" rearruma tudo: vale só na tela, com "Voltar ao desenho", e a versão publicada não muda. |

O diagrama mora na rota do editor, e não no card, para o quadro não carregar o React Flow ([ADR 0017](../../../docs/adr/0017-diagrama-da-execucao-em-processos-execucao.md)).

### Tarefas

A rota `/processos/tarefas` é a caixa de tarefas: uma linha para cada etapa em que um processo em andamento espera uma ação, nos cards de todos os quadros. A etapa parada numa junção não entra, porque espera os outros caminhos, e não uma pessoa. Cada linha traz a etapa, o processo e a versão, o card, o quadro, o papel da etapa, o responsável pelo card, desde quando ela espera e o prazo; o atraso, a pausa do processo e a entrega a um card filho vêm escritos na linha. As atrasadas vêm primeiro; depois, as que esperam há mais tempo.

Os filtros são por papel, por responsável (com "Sem responsável") e "Só atrasadas", e a escolha fica lembrada no navegador. O painel ainda não tem usuário autenticado, então "minhas tarefas" é o filtro de responsável. A tarefa é resolvida no card: o link da linha abre o card no quadro. A lista lê os quadros pela mesma porta da lista de execuções, nos dois modos, e também avisa quando algum quadro não pôde ser lido.

## Onde os dados ficam

| O quê                  | Sem `NEXT_PUBLIC_PANEL_API`                                                                                       | Com `NEXT_PUBLIC_PANEL_API=on`                                                                                                                     |
| ---------------------- | ----------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quadros                | Não abrem: `/quadro`, a lista de execuções, as tarefas e a leitura de quadros do editor dizem que precisam da API | No serviço `board`, no workspace ativo, lidos e gravados por comandos                                                                              |
| Definições de processo | No `localStorage`, começando pelo catálogo da loja de móveis, com o "Pedido de compra" publicado                  | Na API do painel, um documento inteiro por processo; no mock, os cinco processos dos [dados iniciais](../backoffice-mock/README.md#dados-iniciais) |

O quadro não guarda nada no navegador além das preferências de tela (a visão, a árvore, as linhas e as colunas recolhidas); o quadro e o card abertos ficam no endereço. Sem nenhum quadro no workspace, a tela diz "Nenhum quadro neste espaço." e oferece "Criar quadro" a quem tem `boards:create`.

O [guia da API do backoffice](../../../docs/guides/backoffice-api.md) compara os dois casos (gravação, mudança feita em outro lugar, releitura ao voltar para a aba) e mostra como ligar a API, subir o mock e simular falhas.

### Estados de tela com a API

| Situação          | Quadro                                                                                                            | Editor de processos                                                                                            |
| ----------------- | ----------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- |
| Carregando        | "Carregando os quadros…" e, em cada quadro, "Carregando o quadro…"                                                | "Carregando o editor…"                                                                                         |
| Erro de leitura   | "Não foi possível carregar os quadros." ou "Não foi possível carregar o quadro.", com o motivo e "Tentar de novo" | "Não foi possível carregar os processos.", com o motivo e "Tentar de novo"                                     |
| Falha de gravação | Aviso acima do quadro: as últimas mudanças só valem enquanto a página estiver aberta. Botão "Tentar de novo"      | "Falha ao salvar o rascunho. A edição continua aqui.", e o botão de salvar vira "Tentar novamente"             |
| Conflito          | O card relido, com o pedido para refazer a mudança (revisão velha, `412`)                                         | Aviso com "Recarregar do servidor" (descarta o que mudou na página) e "Manter a minha versão" (grava por cima) |

- A edição continua valendo na tela enquanto um aviso de gravação ou, no editor, de conflito está aberto.
- No editor, a ação do catálogo (criar, renomear, arquivar) que não chega ao servidor mostra "O catálogo de processos não pôde ser gravado no servidor.", com "Tentar de novo".
- No editor, se "Recarregar do servidor" falha, o aviso "Os processos não puderam ser recarregados." traz o motivo, e a tela continua com o que tinha.
- A lista de execuções e o diagrama também mostram a espera e o erro de leitura com "Tentar de novo". A lista lê todos os quadros: se um deles falha, ela mostra os outros e avisa que pode estar incompleta.
- A relação com um card de outro quadro é gravada pelo serviço `board` nas duas pontas, numa transação, e a recusa aparece no aviso do quadro.

### Aviso de saída

Com a API, o quadro não tem cópia local: a mudança que ainda não chegou ao servidor se perde se a aba fechar. Enquanto o quadro tem comando pendente ou falha de gravação, fechar ou recarregar a aba passa pelo aviso de saída do navegador, com o texto do próprio navegador. O editor não tem esse aviso: ele grava por botão, e a barra do rascunho mostra "Alterações não salvas.".

## Estrutura

```text
apps/frontend/backoffice/
├── next.config.js            # output standalone, allowedDevOrigins, Sass
├── .env.example
├── public/
└── src/
    ├── app/                  # rotas (App Router)
    │   ├── layout.tsx        # raiz: <html lang="pt-BR">, tema, estilos, providers
    │   ├── providers.tsx     # SessionProvider + ToastProvider
    │   ├── error.tsx         # erro inesperado de uma página, inclusive do painel
    │   ├── global-error.tsx  # erro do próprio layout raiz, com <html> e <body>
    │   ├── error-screen.tsx  # a tela que os dois reaproveitam (só o digest, nunca a mensagem)
    │   ├── not-found.tsx     # 404 fora do painel (sem menu)
    │   └── (painel)/         # grupo de rotas que ganha o shell
    │       ├── layout.tsx    # envolve as páginas no DefaultLayout
    │       ├── page.tsx      # início
    │       ├── quadro/       # quadro de tarefas: telas e hooks na raiz da pasta
    │       │   ├── model/    # regras puras: cards, hierarquia, dependências, regras do quadro, processo no card e o formato gravado
    │       │   ├── store/    # portas do quadro e da lista de quadros, com o adaptador por comandos do serviço board
    │       │   ├── details/  # painel do card, com as seções "Processo" e "Dependências"
    │       │   ├── dialogs/  # janelas do quadro, como "Configurar quadro"
    │       │   └── toolbar/  # busca, filtros e troca de visão
    │       ├── processos/    # editor e catálogo de processos (React Flow, ADR 0016)
    │       │   ├── model/    # regras puras do desenho, validação e compilação para o roteiro
    │       │   ├── nodes/, edges/, properties/   # blocos, conexões e painel de propriedades
    │       │   ├── viewer/   # diagrama da execução e o painel do bloco selecionado
    │       │   ├── execucao/ # rota /processos/execucao: lista de execuções e diagrama (ADR 0017)
    │       │   └── tarefas/  # rota /processos/tarefas: caixa de tarefas
    │       └── sem-acesso/   # destino de quem não tem workspace ou abre área não liberada
    ├── core/
    │   ├── config/           # configuração pública (NEXT_PUBLIC_*)
    │   └── session/          # contrato Session e SessionProvider provisório
    ├── layout/               # o shell do CoreUI
    │   ├── default-layout.tsx    # menu + cabeçalho + conteúdo + rodapé
    │   ├── nav.ts                # itens do menu, regra de permissão e regra do item ativo
    │   ├── routes.ts             # títulos do breadcrumb
    │   ├── breadcrumbs.ts        # cálculo da trilha
    │   ├── color-mode.ts         # chave do tema e script anti-flash
    │   └── app-*.tsx             # sidebar, header, breadcrumb, footer
    ├── shared/
    │   ├── api/              # cliente HTTP da API do painel, tipos do contrato e usePanelApi
    │   ├── process/          # roteiro, execução, motor, campos por etapa, catálogo e as portas entre quadro e processos
    │   ├── ui/               # EmptyState, ErrorState, LoadingState, toast, ConfirmModal, CheckField
    │   └── hooks/            # useIsClient, useColorMode, useReloadOnFocus
    ├── icons/brand.ts        # logo e signet (marca neutra)
    ├── proxy.ts              # barreira de login no servidor: sem cookie de sessão, vai para /entrar
    └── scss/                 # estilos do CoreUI, tema e ajustes
```

O alias `@/` aponta para `src/`, no TypeScript e no Vitest.

### Fronteiras

- A dependência aponta para dentro: `app` usa `layout`, `shared` e `core`, e nenhum deles importa `app`.
- `quadro` e `processos` **não se importam**, em nenhum sentido. Os dois dependem de `src/shared/process`, que não usa o React Flow nem o modelo do editor.
- O React Flow (`@xyflow/react`) só entra em `src/app/(painel)/processos`. É por isso que o diagrama da execução de um card fica em `/processos/execucao`, e o card só tem o link.
- O quadro passa pela porta por comandos de `quadro/store`, com o adaptador do serviço `board`; as execuções em andamento e as tarefas leem os quadros pelo `board` (`src/shared/process/board-runs-http.ts`). O catálogo de processos passa por uma porta com dois adaptadores, o do navegador e o da API (`src/shared/process/catalog-store.ts`). O `fetch` só existe em `src/shared/api`.
- A situação de uma execução vai do quadro para o diagrama pela porta `src/shared/process/run-view-store.ts`, que a guarda no navegador. Com a API, o diagrama lê o quadro e o processo do servidor.

## Como o shell funciona

- **Layout do painel**: toda página em `src/app/(painel)` passa por `DefaultLayout`. Rotas fora do grupo, como a 404, não têm menu nem cabeçalho.
- **Sessão**: `DefaultLayout` consulta `useSession()` e troca a página pelo estado da sessão enquanto ela não está `ready` (`loading`, `error` e `expired` mostram `LoadingState` ou `ErrorState`; sem `signIn`, a sessão expirada oferece só "Recarregar"). O `error` da sessão é um texto seguro para o usuário.
- **Menu**: `navItems` (em `nav.ts`) é filtrado por `buildNav(items, permissions, platformAdmin)`. Item sem `permission` aparece para todos, e quem administra a plataforma vê o menu inteiro; grupo sem filhos e título sem itens somem.
  - **Barreira da rota**: a `permission` do item vale também para a rota dele e para as rotas abaixo dela (`allowsRoute`, pelo mesmo item ativo de `activeHref`). O `SessionGate` leva para `/sem-acesso` quem abre a rota sem a permissão no workspace ativo, e confere de novo a cada troca de rota e de workspace. Hoje só o "Quadro" pede permissão (`boards:read`).
  - **Hierarquia**: a rota filha de outra entra como filho do grupo do pai. "Processos" é um grupo, com os filhos "Editor" (`/processos`), "Execuções" (`/processos/execucao`) e "Tarefas" (`/processos/tarefas`).
  - **Item ativo**: só um item fica ativo, o de endereço mais longo entre os que casam com a rota (`activeHref`). Em `/processos/execucao` é "Execuções", e não "Editor". O grupo abre quando um filho está ativo.
  - **Menu estreito**: enquanto o foco do teclado está dentro dele, o menu fica inteiro, para os filhos do grupo ficarem ao alcance de quem não usa o ponteiro.
- **Breadcrumb**: calculado a partir da URL e dos títulos de `routes.ts`. Segmentos `:id` aceitam qualquer valor, e a rota fixa vence a parametrizada.
- **Tema**: o hook `useColorMode` (`shared/hooks`) guarda a escolha no `localStorage` (chave `backoffice-theme`); sem escolha, o tema é automático e segue o sistema. Com o armazenamento bloqueado ou cheio, a escolha vale só na página aberta, sem derrubar o cabeçalho. Um script no `<head>` aplica o tema antes da hidratação para evitar o flash.

## Como estender

| Quero…                            | Onde mexer                                                                                                          |
| --------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Criar uma página                  | `src/app/(painel)/<rota>/page.tsx`, `nav.ts` e `routes.ts` ([guia](../../../docs/guides/backoffice-nova-pagina.md)) |
| Mostrar carregando, vazio ou erro | `LoadingState`, `EmptyState` e `ErrorState` de `@/shared/ui/states`                                                 |
| Avisar o usuário                  | `useToast()` de `@/shared/ui/toast` (`success`, `info`, `warning`, `danger`)                                        |
| Pedir confirmação                 | `ConfirmModal` de `@/shared/ui/confirm-modal`                                                                       |
| Pôr uma caixa de marcação         | `CheckField` de `@/shared/ui/check-field`, que mantém o foco na caixa depois de marcar                              |
| Rodar o painel com login          | `BFF_URL`, com o `backoffice-bff` no ar (seção "Sessão" abaixo)                                                     |
| Trocar a marca                    | `logo` e `signet` em `src/icons/brand.ts`, mantendo o formato do `@coreui/icons`                                    |
| Ajustar cores e espaçamentos      | `src/scss/_theme.scss` e `src/scss/_custom.scss`                                                                    |
| Adicionar uma variável pública    | `.env.example` e `src/core/config/app-config.ts`                                                                    |
| Ler ou gravar pela API do painel  | `usePanelApi()` de `@/shared/api/panel-api-context`; o contrato muda primeiro em `apps/frontend/backoffice-mock`    |

### Sessão

**Nenhum acesso sem login** (rule `login-required` da raiz): a sessão vem sempre do [`backoffice-bff`](../../backend/backoffice-bff/README.md), por `GET /auth/session`. Quem chega sem sessão vai para `/entrar`, que leva ao login do provedor de identidade e volta para o caminho pedido. Quando falta o cookie de sessão (`bo_access` ou `bo_refresh`), quem manda para `/entrar?returnTo=...` é o servidor, pelo `src/proxy.ts` (o `proxy` do Next 16), com um 307 antes de a tela ser entregue. Ele só confere a presença do cookie: o cookie vencido fica com o `SessionGate` e o BFF, e a casca estática servida direto por uma CDN, sem passar pelo Next, também não é coberta ([ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). O "Sair" do menu do usuário encerra a sessão no BFF e no provedor. O painel nunca vê token: os cookies são `HttpOnly` e ficam com o BFF ([ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)). Sem o BFF no ar, o painel mostra a sessão como indisponível.

O painel alcança o BFF pela **própria origem** (`/auth/*`, `/access/*` e `/panel-api/*`). No ambiente local, quem faz isso é o rewrite do `next.config.js`, com o endereço do BFF em `BFF_URL` (variável do servidor, não vai para o navegador). Para rodar o painel:

```bash
pnpm nx run infra-local:local:provision      # Floci e a plataforma, com o Cognito
pnpm nx serve backoffice-bff                 # BFF na porta 4020
BFF_URL=http://127.0.0.1:4020 pnpm nx dev backoffice
```

O e2e não usa o BFF: a fixture do `apps/frontend/backoffice-e2e` responde `/auth/session` no navegador com uma pessoa logada, grava o cookie de sessão que o `proxy.ts` exige e repassa `/panel-api/*` ao mock.

Abra o painel por `http://localhost:3000`, e não por `127.0.0.1`: o endereço de retorno cadastrado no provedor é o do `localhost`. A pessoa de teste é criada pela administração, com o comando do README do BFF.

As permissões vêm do serviço de autorização ([`access`](../../backend/access/README.md)): `permissions` são as do workspace ativo, e `platformAdmin` diz quem administra a plataforma. O cabeçalho mostra o espaço de trabalho em uso: só o nome com um, um menu para trocar com dois ou mais. A escolha fica no navegador, e se o workspace guardado não está mais na lista da pessoa, vale o primeiro. Quem não administra a plataforma e não participa de nenhum workspace vai para `/sem-acesso` em qualquer rota do painel e fica com o menu lateral vazio. Quem abre uma rota cujo item do menu pede uma permissão que o workspace ativo não dá, como `/quadro` sem `boards:read`, também vai para `/sem-acesso`, que diz qual workspace não libera a área. O filtro do menu e a barreira da rota são conveniência de interface, não segurança: a autorização de verdade precisa existir no servidor que serve os dados, e o `board` confere `boards:read` em cada leitura.

## Testes

### Unitários

Vitest com jsdom, em arquivos `*.spec.ts` e `*.spec.tsx` ao lado do código. A meta é cobertura acima de 90% em linhas e ramos, conferida quando a cobertura é pedida (`VITEST_COVERAGE=1`).

| Pasta                               | O que os testes cobrem                                                                                              |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| `src/layout`                        | Menu (permissão, hierarquia e item ativo), breadcrumb, cabeçalho, rodapé e tema                                     |
| `src/shared/api`                    | Cliente HTTP, erros como valor, revisão e `If-Match`, gravação em série                                             |
| `src/shared/process`                | Roteiro, motor da execução, campos por etapa, dados entre etapas e expressões, catálogo e as portas, nos dois modos |
| `src/app/(painel)/quadro`           | Modelo do quadro, a porta por comandos, o adaptador do serviço e as telas, sobre o serviço `board` simulado         |
| `src/app/(painel)/processos`        | Modelo do desenho, editor, catálogo, diagrama da execução, lista de execuções e caixa de tarefas                    |
| `src/shared/ui`, `src/shared/hooks` | Estados de tela, toast, modal de confirmação, caixa de marcação e os hooks                                          |
| `src/core`, `src/app`               | Configuração pública, sessão, telas de erro e página 404                                                            |

- As telas do quadro são testadas sobre o serviço `board` simulado (`createFakeBoardService`, em `quadro/store/board-service-test-kit.ts`): `renderBoard` (`quadro/board-screen-test-kit.tsx`) semeia o serviço com um quadro montado como o modelo da tela e abre `/quadro` com a API ligada e a sessão. Sem a flag `NEXT_PUBLIC_PANEL_API`, o editor de processos guarda no navegador; com ela, envolva a tela em `<PanelApiProvider>` com o `fakeDefinitionsApi` (`src/shared/process/definitions-api-fake.ts`).
- Os testes do editor no jsdom usam os mocks de `processos/react-flow-test-setup.ts`; o arraste e a conexão reais ficam no e2e.

### Amostras de conformidade

Um teste monta, com o código do painel, um documento de processo e o compara com o arquivo de `apps/frontend/backoffice-mock/samples/`, que o projeto do mock valida contra o contrato. Quando o formato gravado muda, o teste falha e diz como regravar a amostra, com `UPDATE_SAMPLES=1`. O quadro não tem amostra: o formato dele é o contrato do serviço `board`, e o e2e confere contra ele cada resposta que simula. O passo a passo está no [`README.md` do mock](../backoffice-mock/README.md#amostras-gravadas-pelo-painel).

### E2E

Playwright, em `apps/frontend/backoffice-e2e`: o shell (menu, tema e página 404), o quadro e o editor de processos. O painel do e2e roda com `NEXT_PUBLIC_PANEL_API=on`, sem BFF: o e2e simula o serviço `board` no navegador, conferindo cada resposta contra o OpenAPI dele, e repassa `/panel-api/process-definitions*` ao mock, e por isso exige o mock no ar (`pnpm nx run backoffice-mock:up`). Por padrão roda só o Chromium; `pnpm e2e:full` (`E2E_ALL_BROWSERS=1`) liga Firefox e WebKit. Localmente o servidor de desenvolvimento é acessado por `http://127.0.0.1:3000`; por isso `allowedDevOrigins` inclui esse endereço.

## Build e deploy

`next.config.js` usa `output: 'standalone'` e `outputFileTracingRoot` na raiz do monorepo, para levar as dependências do workspace pnpm junto. Esse é o artefato previsto para a AWS (Lambda ou container). O deploy do backoffice ainda não existe: está no roadmap em [`docs/architecture/overview.md`](../../../docs/architecture/overview.md).

## Cuidados com o Next.js

Esta versão do Next.js tem mudanças que o treino de assistentes pode não conhecer. Antes de escrever código novo, leia o guia correspondente em `node_modules/next/dist/docs/`.

O painel usa **Cache Components com Partial Prefetching** (`cacheComponents` e `partialPrefetching` no `next.config.js`). Dado por requisição (`cookies()`, `headers()`, `searchParams`, tempo atual) vai dentro de `<Suspense>`, e dado cacheável vai com `'use cache'`, `cacheLife` e `cacheTag`. A conferência é a tabela de rotas do `pnpm nx build backoffice`: hoje todas as rotas saem `○ (Static)`. A rota `/processos/execucao` lê o `ref` do endereço só no navegador, para continuar estática. As convenções completas estão na rule [`nextjs-16`](./.agents/rules/nextjs-16.md).

Para agentes de IA:

- o [`AGENTS.md`](./AGENTS.md) deste projeto traz as instruções do painel e, no fim, o bloco mantido pelo próprio `next dev`; o [`CLAUDE.md`](./CLAUDE.md) só o importa, para o Claude Code;
- a rule [`.agents/rules/nextjs-16.md`](./.agents/rules/nextjs-16.md) lista o que o modelo costuma escrever errado no Next 16.4 e carrega ao mexer em `src/` ou no `next.config.js`;
- o MCP `next-devtools` (`.mcp.json` da raiz, `next-devtools-mcp@0.4.0`) dá ao agente os erros, os logs e as rotas do servidor de desenvolvimento, e por isso exige o `pnpm nx dev backoffice` rodando;
- na dúvida, a documentação da versão está no Context7 (`/vercel/next.js/v16.4.5`).
