# GH-254: relatório de decisões

Plano: [GH-254-painel-em-modo-producao.md](./GH-254-painel-em-modo-producao.md). Vale para as oito issues do tema, #254 a #261.

## O que o mantenedor decidiu

### Escopo do tema (28/12/2026, antes desta sessão)

- **Questão**: o que entra no painel em modo produção.
- **Opções**: não registradas na fonte.
- **Escolhida**: as oito issues, em duas etapas, com a prova do CloudFront decidindo se a segunda segue. **Fonte**: descrição da milestone 33.

### Onde fica o plano (28/12/2026, 10:23)

- **Questão**: o pedido dizia "na pasta docs, como em desenvolvimentos passados", e os planos passados estão em `plans/backend/`.
- **Opções**: 1) `plans/backend/`: fica junto dos anteriores e no índice; perde: não é a pasta citada; 2) `docs/`: é a pasta citada; perde: separa este plano dos demais e muda a rule `decision-report` e o `docs/README.md`.
- **Escolhida**: 1.

### Autorizações no Git e no GitHub (28/12/2026, 10:24)

- **Questão**: o que fica autorizado neste tema sem nova pergunta.
- **Opções**: 1) commit, push, PR e merge por rebase, só com os checks verdes e o Sonar em A; perde: o mantenedor não revisa cada PR antes da `main`; 2) até o PR pronto, com o merge dele; perde: a entrega para em cada PR; 3) só commits locais; perde: a esteira não roda.
- **Escolhida**: 1.

### Critério das escolhas (28/12/2026, 10:23)

- **Questão**: com que critério seguir pelos caminhos recomendados.
- **Escolhida**, nas palavras dele: "seguir ate finalizar a entrega adotando os caminhos que levem o produto sempre para um grau de maturidade, robustez, performance, qualidade, segurança e outros aspectos enterprise sob velocidade de entrega, simplicidade, facilidade de manter ou qualquer outra justificativa que não esteja de acordo com principios de tornar um produto de alto nivel; registrando como manda a regra do projeto". Lido assim: entre dois caminhos, vence o mais maduro, robusto e seguro, mesmo que demore mais.
- **O que ela não muda**: o escopo das issues e a decisão de seguir ou parar depois da #259, que a issue reserva ao mantenedor.

## O que foi escolhido pelo caminho recomendado

### Um plano e um relatório para o tema (28/12/2026, 10:28)

- **Questão**: a rule pede plano e relatório por issue de trabalho transversal, e o tema tem oito issues que dependem umas das outras.
- **Opções**: 1) um plano e um relatório, com o nome da primeira issue, como a GH-117 guardou o tema da observabilidade; 2) um par por issue: perde: dezesseis arquivos com a mesma base e decisões repetidas.
- **Escolhida**: 1. **Por quê**: as decisões atravessam as issues (porta, saúde, versão, configuração), e quem retoma lê um lugar só. **Fonte**: `GH-117-observabilidade-no-floci.md` e rule `decision-report`.

### Três pacotes de PR (28/12/2026, 10:28)

- **Questão**: como dividir oito issues em PRs.
- **Opções**: 1) três pacotes: painel sozinho, painel no Floci e borda; 2) um PR por issue: perde: oito esteiras, contra a rule `local-ci-first`; 3) um PR por etapa: perde: a #254, a #255 e a #258 esperariam a #262, de outra sessão, e o PR juntaria aplicação e infraestrutura.
- **Escolhida**: 1. **Por quê**: cada pacote volta atrás sozinho, e o primeiro não depende de ninguém. **Fonte**: "bloqueada por" das issues e rule `local-ci-first`.

### Divisão com a milestone 34 (28/12/2026, 10:24)

- **Questão**: duas sessões mexem no painel e no env `backoffice` ao mesmo tempo.
- **Opções**: 1) dividir os arquivos e pôr a #262 antes do pacote 2; 2) fazer uma milestone depois da outra: perde: o pacote 1, que não cruza com a outra, ficaria parado.
- **Escolhida**: 1, aceita pela outra sessão. **Por quê**: a #256 parte do teste de saúde e do smoke da #262. **Fonte**: mensagens entre as sessões e critério de aceite da #256.

### Como a configuração chega ao navegador (#255, 28/12/2026, 10:33)

- **Questão**: os quatro valores deixam de ser gravados no build, e as telas continuam pré-montadas.
- **Opções**:
  1. O servidor lê na partida e entrega a configuração como promessa a um provedor do React; cada ponto que mostra um valor espera por ela dentro de um `Suspense`. Ganha: um pedido só, sem variável global, com a casca pronta no build. Perde: as rotas saem `◐` (casca pré-montada, com a parte da configuração na hora do pedido) em vez de `○`.
  2. Uma rota `/config.js`, carregada antes do resto. Ganha: as rotas seguem `○`. Perde: um pedido a mais que segura a tela, uma variável global, e o título da aba, que o Next escreve no servidor, fica sem o nome do painel, o que muda a tela (fora do escopo da issue).
  3. Trocar marcadores nos arquivos prontos quando o contêiner sobe. Perde: a imagem deixa de ser a mesma depois de subir, e o sistema de arquivos não pode ser só de leitura.
- **Escolhida**: 1. **Por quê**: é o caminho que a documentação do Next indica para variável lida em execução (`connection()`), e o único que mantém o título da aba sem remendo. **Fonte**: `environment-variables.md` e `generate-metadata.md` da 16.4.6; build de base de 28/12/2026, com as 18 telas `○`.
- **Conferido no build** (28/12/2026): as 18 telas saem `◐` (HTML pronto com partes na hora do pedido). No texto do HTML de `/`, `/quadro` e `/entrar`, antes e depois, só saem o nome do painel, o ambiente e o título da aba; menu, cabeçalho, trilha e rodapé continuam na casca. Um build com `APP_NAME=NomeDaMaquinaDeBuild` não gravou esse valor em nenhum arquivo da saída. **O que fica diferente**: o título da aba passa a chegar no fim da mesma resposta, e não no HTML pronto.

### Nome das variáveis da configuração (#255, 28/12/2026, 10:33)

- **Questão**: o Next grava no JavaScript o valor de toda variável com o prefixo `NEXT_PUBLIC_`, também no código do servidor.
- **Opções**: 1) nomes sem o prefixo: `APP_NAME`, `APP_STAGE`, `APP_VERSION` e `INTEGRATION_EVENTS_ORIGIN`; perde: quem já tem um `.env.local` precisa trocar os nomes; 2) manter os nomes e ler por índice (`process.env[nome]`), que o Next não troca; perde: basta alguém escrever do jeito comum para o valor voltar ao build, sem aviso.
- **Escolhida**: 1. **Por quê**: o nome passa a dizer a verdade (não é gravado no build), e o erro da opção 2 seria silencioso. **Fonte**: `environment-variables.md` da 16.4.6 e `nx.json` (as variáveis entram na chave do cache do build e saem de lá).

### Marca do menu desenhada em React (#255, 28/12/2026, 10:40)

- **Questão**: a marca do menu era um SVG em texto, com o nome do painel colado dentro, e o `CIcon` o põe na página sem escapar.
- **Opções**: 1) desenhar o mesmo SVG em componentes do React, que escapam o nome; perde: `icons/brand.ts` vira `brand.tsx`, com outra forma; 2) manter o texto e escapar o nome à mão; perde: função própria de escape para manter.
- **Escolhida**: 1. **Por quê**: o nome agora vem do ambiente em execução, e um `<` ou `&` nele viraria marcação na página. **Fonte**: `icons/brand.ts` e `@coreui/icons-react` (`dangerouslySetInnerHTML`).

### Versão no relato da tela de falha geral (#255, 28/12/2026, 10:40)

- **Questão**: a tela que substitui o layout raiz quando ele falha fica fora do provedor da configuração, e o relato de erro dela precisa da versão.
- **Opções**: 1) a escuta guarda a última versão que a aba conheceu, e a tela de falha usa essa; sem nenhuma, vai `unknown`; 2) relatar sempre sem versão; perde: o erro mais grave seria o único sem a versão.
- **Escolhida**: 1. **Fonte**: `global-error.tsx` e o padrão que o BFF aceita (`client_event_report.go`, letras, números e `._+-`).

### Onde a imagem do painel é construída (#254, 28/12/2026, 10:38)

- **Questão**: o `Dockerfile` constrói o painel ou só copia o que o Nx já construiu na máquina.
- **Opções**: 1) construir dentro do `Dockerfile`, com as versões do `pnpm-lock.yaml`; perde: repete a instalação e o build (o cache das camadas cobre a repetição); 2) copiar o `.next/standalone` da máquina; perde: a imagem depende do que estiver na pasta, inclusive de um `.env.local` lido no build, e o `.dockerignore` deixa `.next` de fora de propósito.
- **Escolhida**: 1. **Por quê**: a mesma revisão dá a mesma imagem em qualquer máquina. **Fonte**: `run-worker/Dockerfile` e `backoffice-bff/Dockerfile`, que também constroem dentro, e o `.dockerignore`.

### Base da imagem do painel (#254, 28/12/2026, 10:38)

- **Questão**: sobre o que o servidor roda.
- **Opções**: 1) `gcr.io/distroless/nodejs24-debian12:nonroot`: sem shell nem gerenciador de pacotes, usuário 65532; perde: não dá para abrir um terminal no contêiner; 2) `node:24-bookworm-slim`, a do painel de desenvolvimento: traz shell, `npm` e `apt`, que o servidor não usa e que aumentam o que há para atacar e corrigir.
- **Escolhida**: 1, fixada por digest, com o build na `node:24-bookworm-slim` (mesmo Debian 12). **Por quê**: é a família do BFF e do `activity-worker`. **Fonte**: Dockerfiles dos dois, guia de imagens e digests lidos por `docker buildx imagetools inspect`.

### Porta e saúde da imagem do painel (#254, 28/12/2026, 10:38)

- **Questão**: porta padrão da imagem e o que `GET /health` responde.
- **Opções de porta**: 1) 3000, a do Next; 2) 8080, a do BFF; perde: no ECS o Floci reaproveita endereços IP, e um teste de saúde na mesma porta e no mesmo caminho pode passar com o contêiner errado (#262).
- **Escolhida**: 3000, trocável por `PORT`. A ligação com o balanceador é do pacote 2.
- **Saúde**: `200` com `{"status":"ok"}` e `Cache-Control: no-store`, montado a cada pedido, para uma borda com cache nunca responder no lugar do servidor. Fica fora da barreira de login e não chama o BFF: com o BFF fora do ar, reiniciar o painel não resolve nada.
- **Conexões**: a imagem fixa `KEEP_ALIVE_TIMEOUT` em 65 s, acima dos 60 s de espera do ALB. Com os 5 s padrão do Node, o painel fecharia a conexão que o balanceador ainda ia usar, e o pedido sairia como 502. **Fonte**: `server.js` do standalone (lê `PORT`, `HOSTNAME` e `KEEP_ALIVE_TIMEOUT`) e módulo `alb` (sem `idle_timeout`, padrão de 60 s).

### Identificação da imagem do painel (#254, 28/12/2026, 10:38)

- **Questão**: a tag das imagens só olha os arquivos do backend; mudar o painel não mudaria a tag dele.
- **Opções**: 1) o `image-tag.sh` recebe o projeto e usa os arquivos dele; sem projeto, segue como hoje; 2) somar os arquivos do painel à lista comum; perde: mexer numa tela trocaria a tag de todos os serviços e os implantaria de novo.
- **Escolhida**: 1. **Fonte**: `tools/container/image-tag.sh` e os envs `backoffice` e `services`, que o chamam sem argumento.

### Teste da imagem na esteira (#254, 28/12/2026, 10:38)

- **Questão**: como provar os critérios de aceite da imagem, agora e nas próximas mudanças.
- **Opções**: 1) um teste que constrói a imagem, a sobe sem rede e sem porta publicada, confere cada critério e a remove, como alvo do Nx e como passo do job `E2E`, que já é obrigatório; perde: alguns minutos na esteira quando o painel muda; 2) conferir à mão uma vez; perde: a próxima mudança pode quebrar a imagem, e isso só apareceria na implantação.
- **Escolhida**: 1. **Fonte**: `infra/terraform/modules/observability-stack/scripts/test-redaction.sh`, que já testa contêiner com `--rm --network none`, e o ruleset da `main`.

### Configuração inválida encerra o processo (#255, 28/12/2026, 10:59)

- **Questão**: o primeiro desenho lançava o erro no `register`, e o teste da imagem mostrou que o Next **não** encerra: ele registra o erro, continua no ar e responde 500 a tudo.
- **Opções**: 1) registrar a linha em JSON e encerrar com código 1; 2) deixar o 500 para o teste de saúde do balanceador derrubar; perde: o motivo some no meio dos reinícios e a partida não é impedida, como a issue pede.
- **Escolhida**: 1. **Fonte**: contêiner com `APP_STAGE=producao`, no ar por 9 minutos respondendo 500 em `/health`; `start-server.js` da 16.4.6.
- **Correção no teste**: ele passou por engano, porque o contêiner só saiu quando eu o parei. Agora exige a saída com código 1 em até 30 s.

### Uma linha por erro, e sem o texto do erro (#258, 28/12/2026, 10:59)

- **Questão**: além de chamar o `onRequestError`, o Next escreve o mesmo erro no console, em texto solto, até duas vezes e com a mensagem crua. O critério pede uma linha e nenhum token.
- **Opções**:
  1. O painel assume o console do servidor: o que o Next escreve vira uma linha em JSON, e o erro que o `onRequestError` já registrou não se repete. Perde: um arquivo pequeno para manter, que depende de o Next escrever pelo `console`.
  2. A biblioteca `next-logger`, que faz a mesma troca com o `pino`. Perde: é dependência nova (precisa da escolha do mantenedor), e a repetição do erro continua.
  3. Filtrar no Collector. Perde: o token já saiu do contêiner, e em outro ambiente o filtro pode não existir.
- **Escolhida**: 1. **Fonte**: log do contêiner com um pedido de cabeçalho `next-router-state-tree` inválido (três registros do mesmo erro).
- **O texto do erro fica fora da linha**: vão o nome do erro, o `digest` (o código que a tela mostra à pessoa), os quadros da pilha e a rota como modelo. Opção descartada: escrever o texto e apagar dele os valores do pedido; perde: um erro de leitura de JSON traz só um pedaço do valor, que a busca exata não acha. É a mesma regra do relato de erro do navegador no BFF.

### Cabeçalhos de segurança do painel (#258, 28/12/2026, 11:00)

- **Questão**: onde escrever os cinco cabeçalhos e com que valores.
- **Onde**: 1) `headers()` do `next.config.js`, que vale para telas, estáticos e `public/`; 2) no `proxy.ts`; perde: ele não passa pelos estáticos; 3) no balanceador; perde: só existe no ambiente com ALB, e a imagem sozinha ficaria sem eles. **Escolhida**: 1.
- **Valores**: `Strict-Transport-Security: max-age=63072000; includeSubDomains` (dois anos, sem `preload`, que é um cadastro público e difícil de desfazer); `X-Content-Type-Options: nosniff`; `Referrer-Policy: same-origin`, porque o endereço das telas leva o id de cards e execuções; `Permissions-Policy` sem câmera, microfone, localização, pagamento e USB, que o painel não usa; e `Content-Security-Policy: frame-ancestors 'none'` com `X-Frame-Options: DENY` para navegador antigo. A política de scripts continua fora, como diz a issue.
- **Ambiente local**: revisto às 11:59, na entrada "`Strict-Transport-Security` nunca sai para o `localhost`".

### Alerta de erro do servidor do painel (#258, 28/12/2026, 11:00)

- **Questão**: o que dispara o alerta e onde ele aparece.
- **Opções**: 1) qualquer linha `ERROR` do painel nos últimos 15 minutos, com um gráfico novo no dashboard `Tempo real e BFF`; 2) só os erros de pedido (`onRequestError`); perde: o erro fora de um pedido e a partida recusada ficariam sem aviso; 3) dashboard próprio; perde: um dashboard para um gráfico só.
- **Escolhida**: 1, no formato do `incidente-aberto`. **Fonte**: `grafana-alerts.yaml` e `grafana-dashboard-realtime.json`.

### Código do erro na linha de log (#258, 28/12/2026, 11:07)

- **Questão**: sem o texto do erro, a linha de um erro fora de um pedido só trazia o nome `Error` e a pilha, e quem lê não sabia o que houve.
- **Opções**: 1) acrescentar o código do erro, o do Node (`ECONNREFUSED`) ou o que o Next dá a cada erro dele (`E394`), só no formato de letras maiúsculas e números; 2) escrever o texto do erro com uma lista de trocas; descartada acima; 3) deixar como estava; perde: a investigação começa pela pilha de código compilado.
- **Escolhida**: 1.
- **Aceito como está**: as cinco primeiras linhas da partida do Next (`Ready`, endereço e versão) saem em texto, porque ele as escreve antes de chamar o `register`. Não trazem dado de pedido nem nível.

### Erro provocado no teste da imagem (#258, 28/12/2026, 11:07)

- **Questão**: o critério pede um erro provocado no servidor, e a imagem não tem rota que falhe.
- **Opções**: 1) mandar um cabeçalho de navegação do Next mal formado (`next-router-state-tree`), que o servidor não trata e responde 500; 2) uma rota de teste dentro da imagem; perde: código de teste em produção; 3) só o teste de unidade; perde: não prova o que o Next escreve por conta própria.
- **Escolhida**: 1. **Resultado**: `pnpm nx docker:test backoffice`, 10 casos em 31 s, inclusive uma linha só por erro, com o `requestId` e sem o token falso, e os cinco cabeçalhos em tela, estático, favicon e redirecionamento.

### `docker:run` que o Nx criaria sozinho (#254, 28/12/2026, 11:08)

- **Questão**: com o `Dockerfile`, o plugin `@nx/docker` passou a inferir no painel um `docker:run` que chama `docker run` no host, o que a rule `floci-only` proíbe. O alvo certo, que sobe no ECS do Floci, é da #256.
- **Opções**: 1) deixar o painel fora do plugin (`exclude` no `nx.json`), com os alvos de imagem declarados no `package.json`; 2) declarar um `docker:run` provisório que só falha; perde: um alvo que não faz nada até o pacote 2; 3) deixar o inferido; perde: fere a rule, e a checagem não o vê porque ele não está escrito em arquivo nenhum.
- **Escolhida**: 1. **Fonte**: `nx show project backoffice --json`.

### Quando o teste da imagem roda na esteira (#254, 28/12/2026, 11:08)

- **Questão**: o passo do `ci.yml` e a mudança que só toca `tools/container`.
- **Opções**: 1) `nx affected -t docker:test`, com `tools/container` e o `.dockerignore` entre as entradas do alvo, e a rodada completa no `release.yml`; 2) rodar em todo PR; perde: minutos em mudança que não toca o painel; 3) só no release; perde: a imagem quebrada só aparece na hora de publicar.
- **Escolhida**: 1.

### Como o e2e do CI sobe o painel (#254, 28/12/2026, 11:11)

- **Questão**: declarei um alvo `start` que sobe o standalone, e a checagem `check-floci-only` o reprovou. Exceção nova nela é decisão do mantenedor.
- **Opções**: 1) o `playwright.config.mts` constrói o painel e chama o script do standalone direto, só no CI, sem alvo do Nx; 2) pedir a exceção; perde: uma porta aberta para subir o painel no host; 3) voltar ao `next start`; perde: o e2e deixa de provar o servidor que vai para produção, e o Next avisa que ele não serve ao standalone.
- **Escolhida**: 1. A exceção que já existia para esse arquivo saiu, porque ninguém mais chama o `start`, e o script recusa rodar sem a variável `CI`.
- **Por quê**: o e2e passa a provar o mesmo servidor que a imagem leva, e a regra de não subir servidor no host continua sem exceção.
- **Fonte**: saída do `node tools/ai/check-floci-only.mjs` sobre o `package.json` do painel, às 11:05.

### O alerta leva à linha do log, e não a um gráfico novo (#258, 28/12/2026, 11:14)

- **Questão**: com o alerta e o gráfico novo, a definição da tarefa do Grafana chegou a 66.211 caracteres e passou do limite de 64 KiB do ECS; o `terraform test` do módulo reprovou.
- **Opções**: 1) sem gráfico novo: o alerta abre o dashboard Logs, onde está a linha com a rota, o `requestId` e o código; 2) comprimir os dashboards na variável de ambiente; ganha: acaba com o limite; perde: reescreve boa parte dos testes do módulo, fora do escopo da issue; 3) encurtar textos de outros dashboards; perde: mexe no que não é desta entrega e só adia.
- **Escolhida**: 1. Troca a decisão anterior, que punha um gráfico no `Tempo real e BFF`.
- **Por quê**: quem recebe o alerta quer a linha, e não a contagem.
- **Fonte**: `terraform test` do módulo `observability-stack`, com o tamanho da definição medido pela mensagem do teste.
- **A reportar ao mantenedor**: a definição do Grafana já estava a menos de 1 KB do limite; o próximo dashboard precisa da opção 2.

### Montagem assíncrona no teste do layout inteiro (#255, 28/12/2026, 11:41)

- **Questão**: com a configuração lida por `use`, o teste do layout do painel ficava em "Carregando suas permissões…". O `act` síncrono do `render` da Testing Library larga na fila de teste o trabalho que sobra quando um componente chama `use`, e a sessão chega sem a tela mudar.
- **Opções**: 1) montar dentro de um `act` aguardado, só nesse arquivo; 2) entregar a configuração como valor, e não como promessa; perde: o layout raiz espera por ela e as telas deixam de sair prontas do build, o que a issue pede para manter; 3) aumentar o tempo do teste; não resolve: com 4,5 s a tela continuava parada.
- **Escolhida**: 1. A causa é só do ambiente de teste.
- **Fonte**: a mesma árvore montada sem o `act`, com o agendador do navegador, chega à página com a promessa já cumprida e com ela pendente por 200 ms; com o `render` síncrono, não chega.

### `Strict-Transport-Security` nunca sai para o `localhost` (#258, 28/12/2026, 11:59)

- **Questão**: o `headers()` do Next vale também no `next dev` e na imagem que sobe no Floci, os dois em `https://localhost:3000`. O navegador guarda a regra por nome, em qualquer porta: por dois anos, `http://localhost:4566` (o login do Floci) e todo outro projeto da máquina seriam forçados para HTTPS, e uma correção no código não apaga o que o navegador guardou.
- **Opções**: 1) confiar no certificado autoassinado, que faz o navegador ignorar o cabeçalho; perde: basta alguém marcar o certificado como confiável; 2) mandar só com `NODE_ENV=production`; perde: a imagem de produção também sobe em `localhost`; 3) mandar por pedido, em todo endereço menos `localhost`, com o `missing` do `headers()`; 4) passar o cabeçalho para o balanceador; perde: a imagem sozinha fica sem ele.
- **Escolhida**: 3.
- **Por quê**: é a única que continua certa se o certificado passar a ser confiável, e a imagem segue uma só. A conferência nos navegadores deixa de ser necessária: o cabeçalho não chega a eles.
- **Fonte**: `curl` sem `-k` em `https://localhost:3000/entrar` recusado com "self-signed certificate (18)"; comparação do endereço sem a porta em `prepare-destination.js` do Next 16.4.6.

### Texto da página lido por analisador no teste da imagem (#254, 28/12/2026, 11:59)

- **Questão**: o CodeQL reprovou o PR com três achados na função que tira as marcações da página por expressão regular.
- **Opções**: 1) ler a página com o `jsdom`, que a raiz já declara; 2) procurar o rodapé direto no HTML; perde: o React põe comentários no meio do texto, e o teste passa a depender disso.
- **Escolhida**: 1.
- **Por quê**: corrige a causa com o que o repositório já tem, sem calar a ferramenta.
- **Fonte**: alertas 4, 5 e 6 do CodeQL no PR #268.
