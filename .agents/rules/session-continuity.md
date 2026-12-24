# Continuidade entre sessões e troca de conta

Definição do mantenedor (24/12/2026, issue #226): ele alterna entre duas contas de organizações diferentes, no mesmo projeto, com as mesmas instruções e na mesma máquina, e a troca não pode custar o contexto do trabalho. A mecânica usa o que o projeto já tem.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## O que a troca de conta faz

Conferido na documentação do Claude Code em 24/12/2026:

- Continuar numa conta a conversa que começou em outra organização mostra um aviso, pode ser recusado pela API (erro 403) e descarta o raciocínio anterior. A conversa antiga não é o caminho da retomada.
- O login é um só para todas as sessões abertas na máquina: a troca atinge todas.
- Agentes e tarefas em segundo plano não voltam numa sessão retomada.
- `/logout` apaga os logins de MCP e os segredos dos plugins. A troca é sempre por `/login`.

A documentação não diz o que acontece com os agentes em andamento no momento da troca nem se as mensagens entre sessões funcionam entre contas: trate os dois como perdidos.

## A regra

- **OBRIGATÓRIO**: o estado do trabalho vive em arquivo, e não na conversa. Cada sessão mantém:
  - o **bloco dela na nota comum** (`.remember/remember.md` do checkout principal, que entra sozinha no começo de toda sessão do projeto), gravado por `node tools/ai/session-note.mjs --session <nome>`, com o bloco no stdin;
  - os **commits por camada enviados ao GitHub**, sem esperar o fim do pacote (o envio de uma branch sem PR não dispara a esteira);
  - o **relatório de decisões** em dia (rule [`decision-report`](./decision-report.md)) e os retornos dos agentes copiados para o repositório quando lidos.
- **OBRIGATÓRIO**: o bloco é regravado a cada marco (pacote enviado, agente aberto ou encerrado, decisão do mantenedor, validação que passou ou falhou) e sempre antes de encerrar um turno.
- **OBRIGATÓRIO**: o bloco basta sozinho para uma sessão nova. Ele traz:
  - o nome da sessão, as partes dela e as da outra sessão;
  - a worktree, a branch, o último commit e o que está sem commit, com a lista de arquivos;
  - os agentes e as tarefas em andamento, com a lista de arquivos de cada agente e o caminho do retorno;
  - os próximos passos, em ordem, com os comandos de validação já conferidos;
  - as definições do mantenedor em vigor e a meta, com o texto dele;
  - o que foi alterado fora do repositório e o estado do ambiente local.
- [PROIBIÇÃO]: gravar a nota comum por outro caminho (o programa do plugin de notas direto, ou edição do arquivo): ele troca a nota inteira e apaga o bloco da outra sessão. Guardar o estado só no scratchpad da sessão, que some com a máquina.
- **MOTIVO**: em 24/12/2026, com duas sessões no mesmo projeto, a nota de uma substituiu a da outra, e o estado só existia na conversa de quem perdeu.

## Antes da troca

Quando o mantenedor avisa que vai trocar de conta, cada sessão:

1. espera os agentes dela terminarem ou os encerra, e confere a lista de agentes;
2. deixa a worktree estável: nada rodando pela metade, o que compila com commit, e o que não compila descrito no bloco, com os arquivos;
3. envia a branch ao GitHub (pela trava de validação);
4. regrava o bloco e confere que a nota tem os blocos de todas as sessões;
5. responde com "pode trocar" e a instrução de retomada abaixo, preenchida.

Numa interrupção sem aviso (limite da conta, queda da sessão), vale o último bloco gravado: por isso ele é regravado a cada marco.

## Depois da troca

O mantenedor troca com `/login`, abre uma **sessão nova** para cada papel, com o mesmo nome, e manda a instrução:

```text
Você é a sessão <nome> da entrega <NN>. Retome pela nota de continuidade: leia o bloco da sua sessão em .remember/remember.md, confira o estado real e siga os próximos passos.
```

A meta (`/goal`) é da sessão e não passa para a nova: o texto dela está no bloco, e o mantenedor a fixa de novo.

A sessão nova:

1. lê o bloco dela inteiro e, por cima, o das outras sessões; se a nota não veio no contexto, lê o arquivo;
2. confere o estado real antes de agir: `git status` e `git log` da worktree, a branch remota, a lista de agentes (os da sessão anterior não existem) e as tarefas em segundo plano;
3. relança o que estava em andamento a partir dos arquivos: o agente que não terminou vira um agente novo, com a mesma lista de arquivos e o que já está escrito;
4. avisa a outra sessão de que voltou e regrava o bloco no primeiro marco.

## Alternativa que fica com o mantenedor

Um diretório de configuração por conta (`CLAUDE_CONFIG_DIR`) mantém as duas contas logadas ao mesmo tempo, mas as instruções, os ganchos e os plugins de `~/.claude` deixam de carregar no segundo diretório, a menos que sejam ligados à mão. É mudança na conta do mantenedor: esta rule não a aplica (rule [`instruction-scope`](./instruction-scope.md)).
