# ccskins — regras do projeto

Mod do CC Skins (id `ccskins`, nome exibido `CCSkins`, jar `ccskins-<versão>.jar`): tokens de cosméticos (skins) para Pokémon, só de servidor, com persistência e trava anti-dupe via Crashers Core (`crashescore`) e visual aplicado por aspects do Cobblemon 1.8.4. Minecraft 1.21.1, NeoForge, Kotlin, Java 21. Requisitos originais: `docs/requisitos_do_mod_cc_skins.md`. Spec e plano: `docs/superpowers/specs/` e `docs/superpowers/plans/`. Verificação do Cobblemon: `docs/verificacao-cobblemon-1.8.4.md`.

## Antes de começar: confira se há atualizações no GitHub

Em toda sessão, **antes de planejar ou mexer em qualquer arquivo**:

1. `git fetch --all --prune` e `git status -sb` (enquanto não houver remote, só o `git status -sb`).
2. Se a branch está atrás do remoto (`behind`), atualize com `git pull --ff-only`. Se não der para avançar sem conflito, pare e avise o dono: não force nada.
3. Veja o que chegou (`git log --oneline HEAD..origin/main`) e leia os commits novos que toquem na área em que vai trabalhar.
4. Trabalho novo começa numa branch criada a partir da `main` já atualizada. Nunca faça `push --force`.

## Regras do ccskins

- Só servidor: o jogador não instala o ccskins. O visual vem de um resource pack (texturas dos tokens e aspects/resolvers do Pokémon).
- Token = item base + data components (`custom_data` com `cc_skin`, `custom_model_data` inteiro). **Não** se registra item novo por skin. No 1.21.1 não existe o componente `item_model`.
- O cliente nunca é confiável: toda aplicação/remoção é revalidada no servidor (token válido, espécie compatível, dono do Pokémon).
- Anti-dupe multi-realm: o MySQL é a fonte da verdade, via `CrashersCoreApi.comBanco` (nunca na thread do servidor; nunca `.get()` bloqueante). Banco indisponível = recusa a operação e não muda nada. Toda aplicação/remoção gera log de auditoria.
- Tudo configurável por arquivo (coleções, skins, regra de remoção).

## Como desenvolvemos (fluxo e skills)

Trabalhamos com o Claude Code e o plugin de skills `superpowers`: `superpowers:brainstorming` (spec), `superpowers:writing-plans` (plano), `superpowers:test-driven-development` (nenhum código de produção sem teste que falhou antes), `superpowers:systematic-debugging`, `superpowers:verification-before-completion` (rode o build e leia a saída antes de dizer que está pronto), `superpowers:requesting-code-review`.

Regras do grupo:

- Uma branch por parte do plano; nada de commit direto na `main`.
- Commits pequenos, mensagem curta no imperativo, terminando com `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>` quando o Claude escreveu o código.
- Nenhum merge na `main` e nenhum push sem o dono pedir.
- Arquivos do repositório usam CRLF. Não versione `libs/`, `run-server/`, `logs/`, `build/`, jars (exceto `gradle-wrapper.jar`), `eula.txt`, senhas ou tokens.
- Não aceite o EULA da Mojang por outra pessoa: o `eula.txt` do servidor de teste é de cada um e não vai para o git.
- O Gradle não roda pelas ferramentas Bash/PowerShell do app: rode no terminal do app com `JAVA_HOME` apontando para o JDK 21 (`C:\Users\MEU PC\.jdks\jdk-21.0.12.1+1`) ou peça ao dono.
- Resposta e documentação em português.

## Jar novo vai para a instância de teste

Sempre que um build que passou nos testes gerar jar novo (`build/libs/ccskins-<versão>.jar`), copie para `%APPDATA%\PrismLauncher\instances\Craftmoba\minecraft\mods`, tirando antes os jars antigos do mesmo mod. Para o servidor de teste (`CC Server\mods`), só se o dono pedir. Não copie jar de build que falhou.
