# Continuidade entre sessões e troca de conta

Definição do mantenedor (24/12/2026, issue #226): ele alterna entre duas contas de organizações diferentes, no mesmo projeto, com as mesmas instruções e na mesma máquina, e a troca não pode custar o contexto do trabalho. A mecânica usa o que o projeto já tem.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## O que a troca de conta faz

Conferido na documentação do Claude Code em 24/12/2026:

- Continuar numa conta a conversa que começou em outra organização mostra um aviso, pode ser recusado pela API (erro 403) e descarta o raciocínio anterior. A conversa antiga não é o caminho da retomada.
- O login é um só para todas as sessões abertas na máquina: a troca atinge todas.
- Agentes e tarefas em segundo plano não voltam numa sessão retomada.
- `/logout` apaga os logins de MCP e os segredos dos plugins. A troca é sempre por `/login`.

A documentação não diz o que acontece com a conversa aberta, com os agentes em andamento nem com as mensagens entre sessões no momento da troca.

Observado na troca de 24/12/2026 (`/login` com duas sessões abertas): as duas conversas continuaram, sem aviso e sem erro; as tarefas em segundo plano e um workflow que rodavam terminaram e avisaram; as mensagens entre as sessões seguiram funcionando; `git`, `gh` e o envio não mudaram. É uma observação, e não uma garantia: a preparação abaixo vale sempre, como se a conversa fosse se perder.

## A regra

- **OBRIGATÓRIO**: o estado do trabalho vive em arquivo, e não na conversa. Cada sessão mantém:
  - o **bloco dela na nota comum** (`.remember/remember.md` do checkout principal, que entra sozinha no começo de toda sessão do projeto), gravado por `node tools/ai/session-note.mjs --session <nome>`, com o bloco no stdin;
  - os **commits por camada enviados ao GitHub**, sem esperar o fim do pacote (o envio de uma branch sem PR não dispara a esteira);
  - o **relatório de decisões** em dia (rule [`decision-report`](./decision-report.md)) e os retornos dos agentes copiados para o repositório quando lidos.
- **OBRIGATÓRIO**: o bloco é regravado a cada marco (pacote enviado, agente aberto ou encerrado, decisão do mantenedor, validação que passou ou falhou) e sempre antes de encerrar um turno.
- **OBRIGATÓRIO**: o bloco basta sozinho para uma sessão nova. Ele traz:
  - o nome da sessão, as partes dela e as da outra sessão;
  - a linha `Issues em andamento: #<n>, #<n>` (ou `nenhuma`), com toda issue que já teve algum passo, inclusive só o desenho: ao gravar, o programa a soma às issues das worktrees e acerta o Status e o `Start date` no Project. Sem a linha, ou com o GitHub fora, a nota é gravada e o programa termina com erro, que se resolve na hora;
  - a worktree (caminho a partir da raiz do checkout principal), a branch, o último commit local, o último enviado e o que está sem commit, com o comando que lista os arquivos;
  - para cada trabalho pela metade: o que está pronto e o que falta em cada tarefa, o que já foi conferido (compila, quais testes passaram) e o que rodar antes do commit;
  - os agentes e as tarefas em andamento, com a lista de arquivos de cada agente, o arquivo do pedido feito a ele e o caminho do retorno;
  - os arquivos que a outra sessão edita, em lista ou pelo comando que os mostra;
  - os próximos passos, em ordem, com os comandos de validação já conferidos, e o que fazer quando um passo depende da outra sessão;
  - a entrada do relatório de decisões de cada escolha em aberto, pelo título exato dela;
  - as definições do mantenedor em vigor e a meta, com o texto dele;
  - o que foi alterado fora do repositório e o estado do ambiente local.
- **OBRIGATÓRIO**: o que a retomada precisa não fica só em pasta temporária (`/tmp` some no reinício da máquina). Vai para o repositório, na worktree da entrega, antes de ser usado: o pedido feito a cada agente (`plans/backend/<NN>-levantamento/pedidos/<agente>.md`, gravado antes de o agente abrir), o retorno de cada agente (`.../retornos/`, copiado quando lido), o texto do PR em preparo e o número de toda medição citada no relatório de decisões. O log bruto pode ficar no scratchpad: o relatório leva o resultado.
- Enquanto a rule e o programa da nota não estão na `main`, o bloco diz em qual worktree eles estão.
- [PROIBIÇÃO]: gravar a nota comum por outro caminho (o programa do plugin de notas direto, ou edição do arquivo): ele troca a nota inteira e apaga o bloco da outra sessão. Guardar o estado só no scratchpad da sessão, que some com a máquina.
- **MOTIVO**: em 24/12/2026, com duas sessões no mesmo projeto, a nota de uma substituiu a da outra, e o estado só existia na conversa de quem perdeu.

## Antes da troca

Quando o mantenedor avisa que vai trocar de conta, cada sessão:

1. **regrava o bloco primeiro**, com o estado daquele instante, antes de esperar qualquer coisa;
2. encerra os agentes dela ou espera os que terminam em instantes, e confere a lista de agentes;
3. deixa a worktree estável: o que compila e passou nos testes com commit, e o que ficou pela metade descrito no bloco;
4. envia a branch ao GitHub (pela trava de validação);
5. regrava o bloco de novo, confere que a nota tem os blocos de todas as sessões e responde com "pode trocar" e a instrução de retomada abaixo, preenchida.

Quando o aviso é "imediatamente" (a cota está acabando), só o passo 1 é obrigatório antes de responder; os demais seguem se houver tempo.

Numa interrupção sem aviso (limite da conta, queda da sessão), vale o último bloco gravado: por isso ele é regravado a cada marco.

- **MOTIVO**: em 24/12/2026, com o aviso "imediatamente, vai acabar a cota", a sessão ainda esperou uma rodada de testes antes de gravar o bloco, e o mantenedor precisou interromper.

## Depois da troca

O mantenedor troca com `/login`. Se a conversa de uma sessão continuar respondendo, ela segue: confere a conta, a lista de agentes e as tarefas em segundo plano, relança o que encerrou antes da troca e regrava o bloco. Só para a sessão que não responder ele abre uma **sessão nova**, com o mesmo nome, e manda a instrução:

```text
Você é a sessão <nome> da entrega <NN>. Retome pela nota de continuidade: leia o bloco da sua sessão em .remember/remember.md, confira o estado real e siga os próximos passos.
```

A meta (`/goal`) é da sessão e não passa para a nova: o texto dela está no bloco, e o mantenedor a fixa de novo.

A sessão nova:

1. lê o bloco dela inteiro e, por cima, o das outras sessões; se a nota não veio no contexto, lê o arquivo;
2. confere o estado real antes de agir: `git status` e `git log` da worktree, a branch remota, a lista de agentes e de sessões (se a sessão anterior com o mesmo nome ainda responde, as duas se falam antes de qualquer edição, para não haver dois agentes nos mesmos arquivos) e as tarefas em segundo plano;
3. relança o que estava em andamento a partir dos arquivos: o agente que não terminou vira um agente novo, com a mesma lista de arquivos e o que já está escrito;
4. avisa a outra sessão de que voltou e regrava o bloco no primeiro marco.

## Alternativa que fica com o mantenedor

Um diretório de configuração por conta (`CLAUDE_CONFIG_DIR`) mantém as duas contas logadas ao mesmo tempo, mas as instruções, os ganchos e os plugins de `~/.claude` deixam de carregar no segundo diretório, a menos que sejam ligados à mão. É mudança na conta do mantenedor: esta rule não a aplica (rule [`instruction-scope`](./instruction-scope.md)).
