# Backoffice

[![Quality gate](https://sonarcloud.io/api/project_badges/measure?project=mateusmacedo_process-platform&metric=alert_status)](https://sonarcloud.io/summary/overall?id=mateusmacedo_process-platform) [Métricas desta pasta no SonarQube Cloud](https://sonarcloud.io/code?id=mateusmacedo_process-platform&selected=mateusmacedo_process-platform%3Aapps%2Fbackoffice)

Painel administrativo em **Next.js 16** (App Router) e **React 19**, com o shell do **CoreUI Free 5.x**: menu lateral filtrado por permissão, cabeçalho com o espaço de trabalho em uso e tema claro, escuro e automático, breadcrumb e rodapé com o ambiente. As decisões por trás estão nos ADRs [0003](../../../docs/adr/0003-coreui-free-no-backoffice-nextjs.md) e [0006](../../../docs/adr/0006-next-16-4-6-e-allowed-dev-origins.md).

Projeto Nx `backoffice`, com tags `scope:backoffice` e `type:app`. Os testes de ponta a ponta ficam em [`apps/frontend/backoffice-e2e`](../backoffice-e2e).

## O que o painel faz

| Rota                  | Item do menu               | O que é                                                                                                       |
| --------------------- | -------------------------- | ------------------------------------------------------------------------------------------------------------- |
| `/`                   | Início                     | Página inicial.                                                                                               |
| `/quadro`             | Quadro                     | Quadro de tarefas: cada tarefa é um card, que pode ter cards filhos e seguir um processo. Pede `boards:read`. |
| `/processos`          | Processos › Editor         | Editor visual e catálogo de processos.                                                                        |
| `/processos/execucao` | Processos › Execuções      | Lista das execuções do workspace (`executions:read`); com `?run=` no endereço, o diagrama de uma execução.    |
| `/processos/tarefas`  | Processos › Minhas tarefas | "Minhas tarefas": as tarefas abertas pelas quais a pessoa responde no workspace ativo (`tasks:read`).         |
| `/sem-acesso`         | fora do menu               | Destino de quem não tem workspace e de quem abre uma área que o workspace ativo não libera.                   |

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

| Variável               | Padrão       | Descrição                                                                                   |
| ---------------------- | ------------ | ------------------------------------------------------------------------------------------- |
| `NEXT_PUBLIC_APP_NAME` | `Backoffice` | Nome do painel: título da aba, marca do menu e rodapé.                                      |
| `NEXT_PUBLIC_STAGE`    | `local`      | Ambiente exibido no rodapé: `local`, `dev`, `homolog` ou `prod`. Outro valor falha o build. |

Variáveis `NEXT_PUBLIC_*` **entram no bundle do navegador** no build. Nunca coloque segredo nelas. A leitura é feita em um único lugar, `src/core/config/app-config.ts`, que expõe `appConfig` (nome, ambiente e crédito do rodapé) e o enum `AppStage`.

### API do painel

O painel só funciona com a API: o quadro lê e grava por comandos no serviço `board`, e as definições de processo são lidas e gravadas pelo serviço `process`, com rascunho por revisão (conflito quando outra pessoa gravou antes) e versões publicadas. Não há variável que a desligue nem outro lugar para guardar quadro ou processo. O detalhe está em [Onde os dados ficam](#onde-os-dados-ficam).

O painel não chama a API direto: o cliente usa a própria origem, em `/panel-api/*`, e o [`backoffice-bff`](../../backend/backoffice-bff/README.md) repassa a chamada com o token de quem está logado ([ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). No ambiente local, quem leva `/panel-api/*` ao BFF é o rewrite do `next.config.js`, com `BFF_URL`. Suba o BFF e o painel como na seção [Sessão](#sessão). O BFF leva as rotas do quadro ao serviço `board` ([README do BFF](../../backend/backoffice-bff/README.md#tradução-para-o-board)) e as das definições de processo ao serviço `process` ([README do BFF](../../backend/backoffice-bff/README.md#tradução-para-o-process)): o `/quadro` e o editor leem e gravam pelas rotas deles, no workspace ativo da sessão, e precisam dos dois serviços implantados e do BFF no ar.

O código da API fica em `src/shared/api`: o cliente HTTP (tempo limite, Problem Details, `ETag` e `If-Match`, `Idempotency-Key` e o download de arquivo com o nome do `Content-Disposition`), os tipos do contrato, os clientes do serviço `board`, um arquivo por capacidade, com o texto de tela de cada `code` em `board-errors.ts`, e o `usePanelApi()`, que é por onde as telas pedem a API. A gravação, a mudança feita em outro lugar, a releitura ao voltar para a aba e o uso no e2e estão no [guia da API do backoffice](../../../docs/guides/backoffice-api.md); a decisão, no [ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md).

## Quadro

A rota `/quadro` é um quadro kanban. Há vários quadros, cada um com nome e prefixo próprio no código dos cards (`QD-12`). As colunas podem ser ocultas ou bloqueadas, e os cards arquivados ficam numa coluna própria. O menu de toda coluna, menos o da coluna de conclusão, oferece o limite de cards. Por padrão, passar dele só destaca a coluna; com "Bloquear a entrada de cards com a coluna cheia", quem arrasta, move pelo teclado ou pelo painel, ou cria um card numa coluna cheia recebe o aviso e o card fica onde está. Regras do quadro e processos continuam movendo, e o histórico do card registra a entrada acima do limite. "Início automático de processo", também em "Configurar quadro", liga um tipo de card (ou qualquer tipo) e uma coluna a um processo publicado: o card que uma pessoa põe na coluna, por arraste, teclado, painel ou criação, e que não tem processo em andamento, começa o processo na versão guardada no quadro. Movimento feito por regra do quadro e card criado por um processo não iniciam, e a coluna de conclusão não entra. Quando o processo vinculado tem marcos, o mesmo vínculo mostra a coluna de destino de cada um: ao chegar ao bloco do marco, a execução registra o marco na trilha e o card vai para a coluna escolhida. Isso vale para a execução da versão vinculada em card do tipo do vínculo, iniciada pelo quadro ou pela pessoa. Marco sem coluna não move o card, coluna bloqueada não o recebe, e a regra que leva o card do processo concluído para a coluna de conclusão, quando ligada, prevalece sobre o marco do bloco de Fim. O vínculo também marca colunas protegidas: nelas, o card do tipo do vínculo só entra levado pelo processo (marco ou fim) ou por regra do quadro, e quem tenta arrastá-lo, movê-lo pelo teclado ou pelo painel, ou criar um card ali recebe o motivo e o card fica onde está. Sair da coluna protegida e mudar de posição nela continuam livres; o card que volta do arquivo e o card criado por um processo para executar uma etapa não são barrados, e a coluna de entrada do vínculo não pode ser protegida. O card tem tipo, responsável, etiquetas, prazo, checklist, comentários, anexos e histórico. Os tipos ("Pedido", "Negociação") são um catálogo de cada quadro, mantido em "Gerenciar tipos": o card sem tipo escolhido é do tipo padrão, "Cartão", e só os outros ganham selo no card. Um tipo usado por algum card, inclusive arquivado, só sai do catálogo depois que esses cards mudam de tipo. A barra do quadro tem busca (que também acha o card pelo nome do tipo) e filtro por etiqueta e por tipo. O quadro não tem desfazer, e o card não é excluído: sai do quadro pelo arquivo, de onde volta por "Restaurar". O endereço guarda o quadro e o card abertos (`?quadro=<id>&card=QD-12`), e o quadro obedece a ele: o link que chega pedindo outro quadro, como os da lista de execuções e os das relações, troca o quadro e abre o card pedido, mesmo com outro card aberto antes.

O quadro vive no serviço `board` (`ServiceKanbanBoard`, sobre a porta `BoardCommandStore`): cada ação da tela vira um comando, enviado na ordem em que foi feita, e o que espera o serviço (criar coluna, card, etiqueta, tipo, cópia e card filho) só aparece com o id que ele deu. A lista de quadros é a do workspace ativo e pode vir vazia: aí a tela diz "Nenhum quadro neste espaço." e, para quem tem `boards:create`, oferece "Criar quadro". Os cards chegam por coluna, uma página por vez, com "Carregar mais" e os avisos de carregando e de falha (com nova tentativa) no pé de cada coluna; a contagem e o limite usam o total que o serviço informa. A recusa do serviço aparece no aviso acima do quadro, com o texto do `code`; na revisão velha (`412`), a tela mostra o card relido e pede para refazer a mudança. A falha passageira para os comandos seguintes até "Tentar de novo", que repete a mesma `Idempotency-Key`. A digitação do título, da descrição e dos campos do tipo vira um comando só enquanto espera a vez; a edição já enviada não muda, para a nova tentativa repetir o mesmo pedido com a mesma chave. O painel de detalhes lê à parte, pelas leituras da porta (`BoardReadings`), os comentários (com o nome de quem escreveu; "Excluir" só aparece no comentário da própria pessoa, pelo `personId` da sessão), os anexos (o arquivo é baixado com o nome dele, e o acima de 500 KB é recusado com o texto do `413`), o histórico em frases, do mais recente ao mais antigo, as relações com as duas pontas e as pessoas do espaço, que podem ser responsáveis; cada leitura vem aos poucos, com "Carregar mais", e é relida depois do comando que a muda. O progresso dos filhos usa a contagem do serviço, e o tipo do card mostra os campos dele, com o campo recusado (`422 invalid_card_fields`) marcado e o motivo. Em "Gerenciar tipos", o botão "Campos" de cada tipo abre os campos dele: criar, editar, subir, descer e remover, nos formatos texto, número decimal, data, sim ou não e lista de opções, com rótulo, valor inicial e obrigatório. O nome do campo nos valores do card sai do rótulo e não muda depois. Cada ação grava a lista inteira e trava as outras até a resposta; a recusa do serviço aparece na parte recusada do campo e no aviso da janela. As iniciais do responsável no card da coluna, e o nome dele na lista, vêm dos membros do espaço, lidos uma vez por quadro aberto. O arquivo do quadro também vem do serviço, aos poucos (a contagem ganha "+" enquanto há mais), e é relido depois de arquivar ou restaurar. O processo do card roda no backend (serviço `run`): o quadro só reserva a execução no card e mostra o que o `run` e o `task` devolvem (seção "Processo no card"). Sem a API, a tela diz "Os quadros precisam da API do painel, que está desligada neste ambiente." no lugar dos quadros, e o painel não guarda nada do quadro no navegador além das preferências de tela.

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

| Visão  | O que mostra                                                                                                                                                                                                                                                                                                       |
| ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Quadro | As colunas com os cards. "Linhas por card pai" agrupa os cards em linhas, uma por card pai.                                                                                                                                                                                                                        |
| Lista  | Um card por linha, com código, título, coluna, responsável, prazo, progresso, processo e etiquetas. "Lista em árvore" põe cada card abaixo do pai, com recuo por nível, e deixa recolher os filhos.                                                                                                                |
| Etapas | As etapas pendentes dos processos em andamento nos cards que a pessoa vê, da que espera há mais tempo para a mais nova, cada uma com quem responde por ela, com quem está e o prazo (a vencida com o selo "Vencida"), e "Decidir" só na etapa que a pessoa decidiria (regra em [Minhas tarefas](#minhas-tarefas)). |

O filtro "Filtrar por hierarquia" (só cards pai, só filhos ou só de topo) soma-se à busca, às etiquetas e aos tipos. A visão escolhida, a árvore e as linhas recolhidas ficam guardadas no navegador, por quadro.

### Processo no card

A seção "Processo" do card mostra o processo do card como o serviço `run` o devolve, e as ações vão ao `run`, ao `task` e ao `board`, pelo BFF. Ver a seção pede `executions:read`; cada ação aparece só para quem tem a permissão dela, e quem decide de verdade é o servidor.

| Parte             | O que a tela faz                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Situação          | Uma de "Movimento salvo" (nenhum processo em curso; com a última execução encerrada, o desfecho dela), "Início do processo pendente" (o card reservou a execução, que ainda não chegou ao `run`), "Aguardando sua decisão", "Processo em andamento", "Processo pausado", "Cancelamento pedido" e "Falha ao executar", cada uma com a causa, a última mudança e a próxima ação.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| Iniciar           | Com `executions:start` e sem processo em curso, "Iniciar processo" começa à mão um dos processos vinculados ao quadro que valem para o tipo do card (`POST .../cards/{cardId}/runs`, com o vínculo); a reserva aparece no card na hora, e a seção lê a execução.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| Etapas            | Cada etapa que espera uma pessoa lê a própria tarefa no `task` e mostra quem responde por ela, com quem está e o prazo (a vencida com o selo "Vencida"); a tarefa que o `task` não mostra à pessoa (`404`) aparece como "de outra pessoa ou de um papel que você não tem". "Decidir a etapa" (concluir, escolher o caminho ou acionar uma exceção, pela rota do `task`, com os campos começando pelos valores iniciais que o processo calculou, o `initialValues` da tarefa) aparece só quando o `task` aceitaria a decisão (regra em [Minhas tarefas](#minhas-tarefas)); "Delegar a um cartão filho" pede `boards:update` e `tasks:complete`. A etapa que espera um marco diz para qual marco o processo pediu levar o card; com a coluna do marco cheia, a situação do processo vira "Aguardando vaga" (coluna, ocupação, limite, desde quando e prazo, do `capacityWait` do cartão e das colunas do quadro), e a espera vencida mostra "Tentar de novo" a quem tem `boards:update`. A tarefa de um item de "Para cada" diz qual item é ("Item N: valor"). |
| Pedidos           | Com `executions:manage`, "Pausar processo", "Retomar processo" e "Cancelar processo" (com confirmação e motivo opcional) vão ao `run`; o pedido fica pendente até o motor confirmar.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| Dados do processo | "Dados do processo (N etapas)", recolhida até a pessoa abrir, lista o que cada etapa deixou (`data` da execução), com o nome da etapa e o rótulo de cada campo tirados do desenho da versão da execução (`readVersion` do `process`, pela mesma regra de chave do `run`); sem o desenho, o endereço da etapa e a chave do dado.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| Releitura do card | Quando a seção lê uma execução que começou (o card ainda mostra o início pendente) ou terminou (o card ainda tem a reserva), pede ao quadro a releitura do card (`rereadCard`), uma vez por leitura: o selo da face e o início à mão acompanham sem recarregar a página.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| Card filho        | O card que executa a etapa de outro mostra a seção "Etapa do processo": a etapa lida do `task`, a recusa anterior do processo, quando houver, o link para o card dono e "Decidir a etapa". Levar o filho à coluna de conclusão conclui a etapa que não pede dados; a que pede recusa o movimento, com o motivo (o `board` decide).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| Linha do tempo    | "Linha do tempo" lista os fatos da execução, do mais recente ao mais antigo, com a página seguinte quando a pessoa pede.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| Diagrama          | "Ver diagrama da execução" abre `/processos/execucao?run=<runId>`.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| Coluna protegida  | O arraste para uma coluna que o vínculo protege é recusado pelo `board` (`409 card_guarded_column`), e o aviso diz o que dá para fazer no lugar: decidir a etapa, cancelar o processo ou iniciar o processo no painel do card.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |

A execução roda no backend, numa versão publicada fixa: publicar uma versão nova não muda o card em curso. O selo do card diz só o que o quadro sabe: "Processo em curso", "Início do processo pendente" ou "Etapa delegada".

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

| Parte              | Como funciona                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| ------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Rascunho           | O desenho em edição, um por processo, guardado no serviço `process` com a revisão que o painel leu. É gravado por "Salvar rascunho", completo ou incompleto, e a gravação confere a revisão (`If-Match`): se outra pessoa gravou antes, a tela pergunta se recarrega o que está gravado ou mantém a edição por cima. A cada edição o desenho é validado pelo serviço, e os problemas aparecem nos blocos.                                                                                                                                                                                                                                                         |
| Versões publicadas | "Publicar versão" (permissão `processes:publish`) fica desligado enquanto a validação do desenho não volta e enquanto houver erro; o serviço grava a versão seguinte da revisão do rascunho, e a recusa dele (`invalid_graph`) aponta os blocos. A versão publicada não muda. "Versões" lista as publicadas, abre uma delas como rascunho e desativa uma versão (permissão `processes:publish`): a desativada não inicia mais card. "Comparar revisões" pede ao serviço a diferença entre duas versões ou entre uma versão e o rascunho salvo: blocos e conexões acrescentados, removidos e alterados, e o que mudou em cada bloco; posição e largura não contam. |
| Simulação          | "Simular", na barra do editor, pede ao serviço a simulação do desenho como ele está, sem gravar nada e sem card: a pessoa preenche os campos, escolhe os caminhos e aciona as exceções etapa por etapa, e cada resposta devolve o diagrama com o caminho percorrido e a trilha do que aconteceu. O processo com erro não simula.                                                                                                                                                                                                                                                                                                                                  |
| Marco do quadro    | "Marco do quadro", nos blocos de tarefa, aprovação, mensagem, espera, temporizador, subprocesso e fim, dá um nome ao ponto do processo. O nome vai para o desenho publicado; no quadro, o início automático dessa versão liga cada marco a uma coluna, e o card segue para ela quando a execução chega ao bloco.                                                                                                                                                                                                                                                                                                                                                  |
| Responsável        | Na tarefa humana e na aprovação, logo depois do papel, "Responsável" tem quatro formas: "Qualquer membro com a permissão" (sem responsável, o padrão), "Um papel do espaço" e "Uma pessoa do espaço", escolhidos na lista do workspace ativo e gravados pelo id, e "O responsável do cartão", que a execução troca pela pessoa responsável pelo card. Os papéis e os membros vêm do `access` (`GET /access/workspaces/{id}`), lidos só quando a pessoa escolhe papel ou pessoa; o papel ou a pessoa ainda sem escolha é apontado pela validação do `process` (`invalid-assignee`). O "Papel responsável" em texto, ou a raia, continua só descritivo.             |
| Prazo expirado     | Com "Tem prazo de atendimento (abre a saída Prazo expirado)", a tarefa humana e a aprovação ganham a saída "Prazo expirado", depois da saída normal ou dos pareceres; tirar o prazo apaga a conexão que saía dela. A saída precisa estar ligada para publicar: sem a ligação, a validação do `process` aponta o erro `port-unlinked:expired:<bloco>`. Na simulação, "Prazo vencido" segue por ela.                                                                                                                                                                                                                                                                |
| Arquivamento       | "Arquivar processo" tira o processo do seletor e dos processos que o quadro oferece. As versões continuam guardadas, e "Arquivados" o restaura. Não há exclusão.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |

"Novo processo" e "Ações do processo" criam, renomeiam, descrevem e duplicam um processo.

### Execuções

A rota `/processos/execucao` (item "Execuções", com `executions:read`) tem duas telas, conforme o endereço:

| Endereço                      | Tela                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Sem `run`, como o menu a abre | A lista das execuções do workspace, lida do serviço `run` (`GET .../runs?state=`), filtrada pela situação no serviço (começa em "Em andamento"): processo e versão, situação, card, quadro, início e o link "Ver diagrama", com "Carregar mais execuções" para a página seguinte.                                                                                                                                                                             |
| `?run=<runId>`                | O diagrama daquela execução sobre o desenho da versão dela: a etapa resolvida marcada como concluída, com o caminho percorrido, e a em curso como etapa atual; a situação e a última mudança; e, com `executions:manage`, "Pausar processo", "Retomar processo" e "Cancelar processo". Selecionar um bloco abre, ao lado, o painel dele. As etapas atravessadas sozinhas (início, junção, decisão automática) ficam sem marca, porque o `run` não as devolve. |

O diagrama mora na rota do editor, e não no card, para o quadro não carregar o React Flow ([ADR 0017](../../../docs/adr/0017-diagrama-da-execucao-em-processos-execucao.md)).

### Minhas tarefas

A rota `/processos/tarefas` (item "Minhas tarefas", com `tasks:read`) é a caixa de quem está logado: as tarefas abertas pelas quais a pessoa responde no workspace ativo, lidas de `GET .../me/tasks` do serviço `task`, da que espera há mais tempo para a mais nova. Cada linha mostra a etapa, o tipo, o processo e a versão, o card, o quadro, o responsável ("Qualquer membro", "Papel <nome>", o nome da pessoa ou "Você"), com quem a tarefa está ("Ninguém", "Você" ou o nome de quem assumiu), o prazo (a vencida com o selo "Vencida") e desde quando ela espera. Os nomes dos papéis e das pessoas, e os papéis de quem olha, vêm dos membros do workspace (`GET /access/workspaces/{id}`, lido uma vez).

| Ação       | Permissão        | Quando aparece                                                                                                                          |
| ---------- | ---------------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| Assumir    | `tasks:complete` | Tarefa aberta ou bloqueada pela pausa, livre, no prazo e de quem responde por ela; fica com a pessoa até ela decidir ou devolver.       |
| Decidir    | `tasks:complete` | Tarefa aberta, no prazo, de quem responde por ela e livre ou com a pessoa; abre a janela de decisão, e decidir também assume.           |
| Devolver   | `tasks:complete` | Tarefa que está com a pessoa; ela volta a quem responde por ela.                                                                        |
| Reatribuir | `tasks:assign`   | Tarefa que não terminou; a janela escolhe qualquer membro, um papel ou uma pessoa do workspace, e quem tinha assumido a tarefa a solta. |

Responde pela tarefa a pessoa dela, quem tem o papel dela no workspace ou, na tarefa sem responsável, qualquer membro: é a regra do `task`, que a tela repete para mostrar só a ação que o serviço aceitaria (`shared/process/task-handling.ts`). Sem `tasks:assign`, toda tarefa que o `task` mostra já é de quem olha; com `tasks:assign`, a pessoa vê também as dos outros, e a tela confere a pessoa da sessão e os papéis dela. A tarefa com outra pessoa e a vencida ficam sem "Assumir" e "Decidir". Cada ação manda uma `Idempotency-Key`; o aviso do resultado, ou a recusa com o texto do `code` (`task_already_claimed`, `task_expired`, `not_eligible`, `assignee_not_member`...), aparece acima da lista, que é lida de novo. A lista tem os estados de carregando, vazio ("Nenhuma tarefa para você neste espaço."), erro com nova tentativa e "Carregar mais tarefas".

## Onde os dados ficam

| O quê                  | Onde fica                                                                                                             |
| ---------------------- | --------------------------------------------------------------------------------------------------------------------- |
| Quadros                | No serviço `board`, no workspace ativo, lidos e gravados por comandos                                                 |
| Definições de processo | No serviço `process`, no workspace ativo: o rascunho (com a revisão que o `If-Match` confere) e as versões publicadas |

O quadro não guarda nada no navegador além das preferências de tela (a visão, a árvore, as linhas e as colunas recolhidas); o quadro e o card abertos ficam no endereço. Sem nenhum quadro no workspace, a tela diz "Nenhum quadro neste espaço." e oferece "Criar quadro" a quem tem `boards:create`.

O [guia da API do backoffice](../../../docs/guides/backoffice-api.md) descreve a gravação, a mudança feita em outro lugar e a releitura ao voltar para a aba, e mostra como ligar o painel ao BFF.

### Estados de tela com a API

| Situação          | Quadro                                                                                                            | Editor de processos                                                                                            |
| ----------------- | ----------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- |
| Carregando        | "Carregando os quadros…" e, em cada quadro, "Carregando o quadro…"                                                | "Carregando o editor…"                                                                                         |
| Erro de leitura   | "Não foi possível carregar os quadros." ou "Não foi possível carregar o quadro.", com o motivo e "Tentar de novo" | "Não foi possível carregar os processos.", com o motivo e "Tentar de novo"                                     |
| Falha de gravação | Aviso acima do quadro: as últimas mudanças só valem enquanto a página estiver aberta. Botão "Tentar de novo"      | "Falha ao salvar o rascunho. A edição continua aqui.", e o botão de salvar vira "Tentar novamente"             |
| Conflito          | O card relido, com o pedido para refazer a mudança (revisão velha, `412`)                                         | Aviso com "Recarregar do servidor" (descarta o que mudou na página) e "Manter a minha versão" (grava por cima) |

- A edição continua valendo na tela enquanto um aviso de gravação ou, no editor, de conflito está aberto.
- No editor, a ação do catálogo (criar, renomear, descrever, duplicar, arquivar e restaurar) que o serviço recusa mostra o motivo no diálogo (como o nome repetido) ou como aviso da página; a ação confere a revisão que a lista mostra, e a revisão velha vira o aviso de conflito.
- No editor, se "Recarregar do servidor" falha, o aviso "Os processos não puderam ser recarregados." traz o motivo, e a tela continua com o que tinha.
- Sem `processes:update`, o editor não oferece "Salvar rascunho", e a barra diz "Você só pode ler este processo: o que mudar aqui não é gravado."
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
    │       │   ├── model/    # regras puras do desenho (a validação e a avaliação das expressões são do serviço)
    │       │   ├── nodes/, edges/, properties/   # blocos, conexões e painel de propriedades
    │       │   ├── viewer/   # diagrama da execução e o painel do bloco selecionado
    │       │   ├── execucao/ # rota /processos/execucao: lista de execuções e diagrama (ADR 0017)
    │       │   └── tarefas/  # rota /processos/tarefas: "Minhas tarefas"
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
    │   ├── process/          # o que quadro e processos dividem: catálogo, campos, decisão de tarefa, pedidos à execução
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
- O quadro passa pela porta por comandos de `quadro/store`, com o adaptador do serviço `board`. As execuções vêm do serviço `run` (`shared/api/run-api.ts`) e as tarefas do `task` (`shared/api/task-api.ts`), pela `PanelApi`. O catálogo de processos é lido do serviço `process` por `useProcessCatalog` (`src/shared/process/use-process-catalog.ts`), e o rascunho do editor passa pela porta `DraftStore` (`processos/use-draft.ts`), com o adaptador do serviço em `processos/api-draft-store.ts`.
- O card leva ao diagrama pelo `runId` da execução (`src/shared/process/run-links.ts`); o diagrama lê a execução do `run` e o desenho da versão do `process`.

## Como o shell funciona

- **Layout do painel**: toda página em `src/app/(painel)` passa por `DefaultLayout`. Rotas fora do grupo, como a 404, não têm menu nem cabeçalho.
- **Sessão**: `DefaultLayout` consulta `useSession()` e troca a página pelo estado da sessão enquanto ela não está `ready` (`loading`, `error` e `expired` mostram `LoadingState` ou `ErrorState`; sem `signIn`, a sessão expirada oferece só "Recarregar"). O `error` da sessão é um texto seguro para o usuário.
- **Menu**: `navItems` (em `nav.ts`) é filtrado por `buildNav(items, permissions, platformAdmin)`. Item sem `permission` aparece para todos, e quem administra a plataforma vê o menu inteiro; grupo sem filhos e título sem itens somem.
  - **Barreira da rota**: a `permission` do item vale também para a rota dele e para as rotas abaixo dela (`allowsRoute`, pelo mesmo item ativo de `activeHref`). O `SessionGate` leva para `/sem-acesso` quem abre a rota sem a permissão no workspace ativo, e confere de novo a cada troca de rota e de workspace. Hoje só o "Quadro" pede permissão (`boards:read`).
  - **Hierarquia**: a rota filha de outra entra como filho do grupo do pai. "Processos" é um grupo, com os filhos "Editor" (`/processos`), "Execuções" (`/processos/execucao`) e "Minhas tarefas" (`/processos/tarefas`).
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
| Ler ou gravar pela API do painel  | `usePanelApi()` de `@/shared/api/panel-api-context`; o contrato muda primeiro no `openapi.yaml` do serviço          |

### Sessão

**Nenhum acesso sem login** (rule `login-required` da raiz): a sessão vem sempre do [`backoffice-bff`](../../backend/backoffice-bff/README.md), por `GET /auth/session`. Quem chega sem sessão vai para `/entrar`, que leva ao login do provedor de identidade e volta para o caminho pedido. Quando falta o cookie de sessão (`bo_access` ou `bo_refresh`), quem manda para `/entrar?returnTo=...` é o servidor, pelo `src/proxy.ts` (o `proxy` do Next 16), com um 307 antes de a tela ser entregue. Ele só confere a presença do cookie: o cookie vencido fica com o `SessionGate` e o BFF, e a casca estática servida direto por uma CDN, sem passar pelo Next, também não é coberta ([ADR 0023](../../../docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). O "Sair" do menu do usuário encerra a sessão no BFF e no provedor. O painel nunca vê token: os cookies são `HttpOnly` e ficam com o BFF ([ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)). Sem o BFF no ar, o painel mostra a sessão como indisponível.

O painel alcança o BFF pela **própria origem** (`/auth/*`, `/access/*` e `/panel-api/*`). No ambiente local, quem faz isso é o rewrite do `next.config.js`, com o endereço do BFF em `BFF_URL` (variável do servidor, não vai para o navegador). Para rodar o painel:

```bash
pnpm nx run infra-local:local:provision      # Floci e a plataforma, com o Cognito
pnpm nx serve backoffice-bff                 # BFF na porta 4020
BFF_URL=http://127.0.0.1:4020 pnpm nx dev backoffice
```

O e2e não usa o BFF: a fixture do `apps/frontend/backoffice-e2e` responde `/auth/session` no navegador com uma pessoa logada, grava o cookie de sessão que o `proxy.ts` exige e simula no navegador as rotas do BFF que as telas usam.

Abra o painel por `http://localhost:3000`, e não por `127.0.0.1`: o endereço de retorno cadastrado no provedor é o do `localhost`. A pessoa de teste é criada pela administração, com o comando do README do BFF.

As permissões vêm do serviço de autorização ([`access`](../../backend/access/README.md)): `permissions` são as do workspace ativo, e `platformAdmin` diz quem administra a plataforma. O cabeçalho mostra o espaço de trabalho em uso: só o nome com um, um menu para trocar com dois ou mais. A escolha fica no navegador, e se o workspace guardado não está mais na lista da pessoa, vale o primeiro. Quem não administra a plataforma e não participa de nenhum workspace vai para `/sem-acesso` em qualquer rota do painel e fica com o menu lateral vazio. Quem abre uma rota cujo item do menu pede uma permissão que o workspace ativo não dá, como `/quadro` sem `boards:read`, também vai para `/sem-acesso`, que diz qual workspace não libera a área. O filtro do menu e a barreira da rota são conveniência de interface, não segurança: a autorização de verdade precisa existir no servidor que serve os dados, e o `board` confere `boards:read` em cada leitura.

## Testes

### Unitários

Vitest com jsdom, em arquivos `*.spec.ts` e `*.spec.tsx` ao lado do código. A meta é cobertura acima de 90% em linhas e ramos, conferida quando a cobertura é pedida (`VITEST_COVERAGE=1`).

| Pasta                               | O que os testes cobrem                                                                                                                                            |
| ----------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `src/layout`                        | Menu (permissão, hierarquia e item ativo), breadcrumb, cabeçalho, rodapé e tema                                                                                   |
| `src/shared/api`                    | Cliente HTTP, erros como valor, revisão e `If-Match`, gravação em série                                                                                           |
| `src/shared/process`                | O que quadro e processos dividem: catálogo lido do serviço, campos por etapa, janela de decisão, pedidos à execução, textos da linha do tempo e tipos do diagrama |
| `src/app/(painel)/quadro`           | Modelo do quadro, a porta por comandos, o adaptador do serviço e as telas, sobre o serviço `board` simulado                                                       |
| `src/app/(painel)/processos`        | Modelo do desenho, editor, catálogo, diagrama da execução, lista de execuções e caixa de tarefas                                                                  |
| `src/shared/ui`, `src/shared/hooks` | Estados de tela, toast, modal de confirmação, caixa de marcação e os hooks                                                                                        |
| `src/core`, `src/app`               | Configuração pública, sessão, telas de erro e página 404                                                                                                          |

- As telas do quadro são testadas sobre o serviço `board` simulado (`createFakeBoardService`, em `quadro/store/board-service-test-kit.ts`): `renderBoard` (`quadro/board-screen-test-kit.tsx`) semeia o serviço com um quadro montado como o modelo da tela e abre `/quadro` com a API e a sessão. As telas de processos são testadas sobre o serviço `process` simulado (`fakeProcessApi`, em `src/shared/api/process-api-fake.ts`): envolva a tela em `<ProcessProviders processes={fakeProcessApi(...)}>` (`src/shared/process/process-providers-test-kit.tsx`), que entrega a sessão e a API do painel como o shell as entrega.
- Os testes do editor no jsdom usam os mocks de `processos/react-flow-test-setup.ts`; o arraste e a conexão reais ficam no e2e.

### E2E

Playwright, em `apps/frontend/backoffice-e2e`: o shell (menu, tema e página 404), o quadro e o editor de processos. O painel do e2e roda sem BFF: o e2e simula no navegador as rotas do BFF que as telas usam, conferindo cada pedido e cada resposta contra o OpenAPI do serviço dono. Por padrão roda só o Chromium; `pnpm e2e:full` (`E2E_ALL_BROWSERS=1`) liga Firefox e WebKit. Localmente o servidor de desenvolvimento é acessado por `http://127.0.0.1:3000`; por isso `allowedDevOrigins` inclui esse endereço.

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
