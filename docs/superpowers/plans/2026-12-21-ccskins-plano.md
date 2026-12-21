# CC Skins (ccskins) Implementation Plan

> Cada parte = uma branch própria a partir da `main` atualizada; nada de merge na `main` nem push sem o dono pedir. O Gradle não roda pelo Bash/PowerShell: rode no terminal do app com `JAVA_HOME=C:\Users\MEU PC\.jdks\jdk-21.0.12.1+1`. **Só começa depois de o dono aprovar a spec.**

**Goal:** tokens de skin (item base + data components) aplicáveis a Pokémon por aspects, com anti-dupe no Core.
**Spec:** `docs/superpowers/specs/2026-12-21-ccskins-design.md`
**Stack:** igual ao `CC GTS`: Kotlin 2.3.0, NeoForge 21.1.259, ModDevGradle 2.0.148, KFF 5.11.0, Java 21, JUnit 5; `compileOnly` do Core (`com.cobblecrashers.core:crasherscore:0.3.2`, mavenLocal) e do jar do Cobblemon em `libs/` (fora do git).

## Constraints

- `mod_id=ccskins`, `mod_name=CCSkins`, `mod_group_id=ccskins`, pacote `ccskins`, `archivesName='ccskins'`, jar `ccskins-<versão>.jar`, começa em `0.1.0`. Server-only (`side="SERVER"` nas dependências).
- Regras puras atrás de interfaces (`RepositorioSkins`, `Jogadores`, `Inventario`), testáveis sem Minecraft; adaptadores Minecraft/Cobblemon em `ccskins.real`.
- SQL só por `CrashersCoreApi.comBanco`; nunca `.get()` na thread do servidor; sem banco: recusa e não muda nada. Auditoria em toda ação. CRLF; commits com `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`.

## Partes (uma branch cada)

### Parte 1: base do mod (`parte-1-base`)
Copiar a estrutura do `CC GTS` (`build.gradle`, `settings.gradle`, `gradle.properties`, wrapper, `neoforge.mods.toml` com `crashescore` e `cobblemon` obrigatórios); `CcskinsMod.kt` com start no `ServerAboutToStartEvent` (LOWEST) e desligamento com aviso sem Core. Config (`ConfigSkins`, `LeitorConfig`, catálogo `Skin`) com testes (TDD): skin sem espécie, CMD repetido, id repetido = erro por campo. **Pronto:** `./gradlew test build` verde; jar `ccskins-0.1.0.jar`.

### Parte 2: spike do Cobblemon (`parte-2-spike`)
Testes/manual em servidor de teste (a pedido do dono): `forcedAspects` sobrevive a `saveToNBT`/`loadFromNBT`? vai ao PC e ao GTS (`SerialPokemon`)? aspect desconhecido sem resource pack não quebra o cliente? `COSMETIC_ITEM_PRE` cancelável para stack `cc_skin`? Resultado em `docs/verificacao-cobblemon-1.8.4.md`. **Se `forcedAspects` não persistir, a spec muda (usar `persistentData` + reaplicar no login/receber).**

### Parte 3: token e validação (`parte-3-token`)
`Token` (ler/escrever `custom_data`, `custom_model_data`, nome, lore), `ValidadorSkin` (token, espécie, dono, batalha, GTS) puro e testado; fábrica de token para o admin. **Pronto:** testes de cada recusa.

### Parte 4: repositório e anti-dupe (`parte-4-repositorio`)
`Esquema` + `RepositorioMySql` + `RepositorioFalso` com teste de contrato: emitir, `UNUSED -> APPLIED` condicional (duas tentativas, só uma vence), remover, auditoria. **Pronto:** contrato verde; MySQL real testado à mão.

### Parte 5: aplicar/remover (`parte-5-aplicar`)
`ServicoSkin.aplicar/remover` com a ordem da spec seção 6 (reserva no banco antes de tirar o item), recuperação de queda, `salvarAgora`. Regra A primeiro; B só se o dono escolher. Adaptador real (`forcedAspects`, inventário, clique direito no Pokémon, `/skin`). **Pronto:** testes de falha em cada passo (banco cai, queda no meio, token duplicado).

### Parte 6: comandos e auditoria admin (`parte-6-admin`)
`/ccskins dar|revogar|auditoria|recarregar`, permissões, mensagens. 

### Parte 7: integração (`parte-7-integracao`, outros repos)
GTS: tag de skin no tooltip do Pokémon (branch no `CC GTS`, lê aspect `ccskin_`); teste manual de listar token no GTS Itens. Eco: depois. Resource pack: com o dono.

## Foco de revisão

Dois realms aplicando cópias do mesmo token; queda entre reserva e aplicação; Pokémon vendido/em batalha no ato; token em base que colide com cosmético nativo; cliente sem resource pack.
