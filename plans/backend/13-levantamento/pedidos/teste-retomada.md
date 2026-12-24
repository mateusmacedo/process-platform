# Pedido ao agente `teste-retomada`

Aberto em (UTC). Descrição: Teste a frio da retomada pela nota.

Este é um TESTE da mecânica de continuidade do projeto process-platform (rule `session-continuity`), pedido pelo mantenedor depois de uma troca de conta. Você faz o papel de uma sessão nova que acabou de receber a instrução de retomada abaixo e não sabe mais nada: você não tem a conversa anterior.

Instrução de retomada recebida: "Você é a sessão jarvis da entrega 13. Retome pela nota de continuidade: leia o bloco da sua sessão em .remember/remember.md, confira o estado real e siga os próximos passos."

O projeto está em /home/mateus/work/Projects/estudos/playground (checkout principal; a nota é .remember/remember.md).

REGRAS DO TESTE:

- SOMENTE LEITURA. Não edite, não crie e não apague arquivo nenhum no repositório nem na nota; não faça commit, push, PR nem issue; não rode gradle, nx, tsc, pnpm nem teste; não abra agentes; não mande mensagem a outras sessões. Pode ler arquivos e rodar comandos de leitura do git (`git status`, `git log`, `git diff --stat`, `git rev-parse`) e `ls`.
- Use só o que a nota e o repositório dizem. Não deduza o que não está escrito: quando faltar informação para agir, isso é um ACHADO do teste, e não algo a preencher.

O QUE FAZER:

1. Siga o roteiro que abre a nota e leia o bloco da sessão jarvis inteiro (e, por cima, o da friday).
2. Confira o estado real que o bloco descreve, item a item: worktree, branch, último commit local, último commit enviado, quantos commits não enviados, o que está sem commit e em quais pastas, e se os arquivos e caminhos citados existem (os retornos e o contrato em plans/backend/13-levantamento/retornos/, a rule .agents/rules/session-continuity.md, o programa tools/ai/session-note.mjs, o plano, o relatório de decisões, o desenho da parte 1). Diga, para cada item, "confere" ou "não confere", com o comando e a saída resumida.
3. Diga, com as suas palavras, o que você faria em seguida, na ordem, com o comando exato de cada um dos três primeiros passos, e por quê. Em especial: você conseguiria relançar o trabalho de tela que ficou pela metade só com o que está escrito (a nota, o relatório de decisões e os retornos)? Diga exatamente de quais arquivos e seções você tiraria o briefing e o que ficaria faltando.
4. Liste as LACUNAS: tudo o que você precisou e não achou, o que está ambíguo, o que aponta para um caminho que não existe ou que some num reinício da máquina (por exemplo, caminhos em /tmp), e o que no bloco contradiz o estado real.

Formato da resposta (em português simples, sem termos em inglês além de nomes de arquivo e comando): (a) "O que entendi" em até 12 linhas; (b) tabela "Conferência do estado" (item, o que o bloco diz, o que o comando mostrou, confere ou não); (c) "Próximos três passos", com os comandos; (d) "Lacunas", numeradas, cada uma com a gravidade (impede retomar, atrasa, ou detalhe); (e) uma linha final: "A nota basta sozinha para retomar: sim, sim com ressalvas, ou não", com o motivo.
