# Verificação no Cobblemon 1.8.4 (NeoForge 1.21.1)

Fonte: `javap` e listagem do `Cobblemon-neoforge-1.8.4+1.21.1.jar` (o de `CC GTS/libs/`), em 2026-12-21. Nada aqui foi rodado em jogo.

## Fatos confirmados no jar

1. **Existe um slot de cosmético nativo.** `Pokemon.cosmeticItem: ItemStack` (get/set), `swapCosmeticItem(stack, boolean)`, `removeCosmeticItem()`. `swapCosmeticItem` emite os eventos `CobblemonEvents.COSMETIC_ITEM_PRE` (cancelável) e `COSMETIC_ITEM_POST`; `setCosmeticItem` envia `CosmeticItemUpdatePacket` ao cliente. Há ícone de interação (`interact_wheel_icon_cosmetic_item.png`) e de resumo (`icon_item_cosmetic.png`): o fluxo nativo é pela roda de interação / tela de resumo.
2. **O casamento do item nativo é só por tipo de item.** `data/cobblemon/cosmetic_items/*.json` tem `{ "pokemon": [...], "cosmeticItems": [{ "consumedItem": <RegistryLikeCondition<Item>>, "aspects": ["cosmetic_item-xxx"] }] }`. `CosmeticItemDefinition` só tem `consumedItem` e `aspects`: não olha `custom_data`/`custom_model_data`. Consequência: **um token em `minecraft:paper` é aceito como cosmético nativo "paper" no Pikachu** (e `stick`, `bundle`, `chest`, `compass`, `shears`, `ender_pearl`, tinturas, lingotes etc. também têm entrada). O item base do token não pode estar nessa lista. Proposta: `minecraft:amethyst_shard`.
3. **O aspect do cosmético nativo é um `species_feature` "choice"** (`cosmetic_item.json`, `aspectFormat: cosmetic_item-{{choice}}`, lista fechada de escolhas, só para as espécies de `species_feature_assignments/cosmetic_item.json`). Skins nossas não cabem nessa lista sem datapack próprio.
4. **`forcedAspects` existe e é a via para aspects arbitrários.** `Pokemon.forcedAspects: Set<String>` (get/set). `setForcedAspects(v)` grava e chama `updateAspects()`. `updateAspects()` calcula `aspects = (união dos AspectProvider) + forcedAspects`, dispara `POKEMON_ASPECTS_CHANGED` se mudou, e recalcula `form`/`species` a partir dos aspects. Qualquer string serve; não precisa de species feature.
5. **Sincronização com o cliente existe**: `AspectsUpdatePacket` (Set<String>) leva os aspects ao cliente; `CosmeticItemUpdatePacket` leva o item do slot.
6. **Dono**: `Pokemon.getOwnerUUID()`, `getOwnerPlayer()`, `isPlayerOwned()`, `getOriginalTrainer*`. `copyFrom(other)` copia `forcedAspects` (importante para clones/evolução).
7. **`persistentData: CompoundTag`** existe em `Pokemon` (`getPersistentData`), útil para marcar o Pokémon com `cc_skin` além do aspect.
8. **Itens do GTS** são serializados com `ItemStack.save` (todos os componentes) e Pokémon com `saveToNBT` (`ccgts/serial/`): token e Pokémon passam pelo mercado sem perder dados, desde que o codec do Pokémon inclua os campos abaixo (não confirmado).

## Suposições que ficaram SEM verificar

- Que `forcedAspects` e `persistentData` entram no `ROOT_CODEC`/`saveToNBT` (ou seja, sobrevivem a salvar/carregar, à PC e ao GTS). Não achei as chaves por `javap`; da memória do código-fonte, `forcedAspects` é salvo, mas **precisa de teste**: aplicar aspect, `saveToNBT` -> `loadFromNBT`, comparar. É o primeiro teste da Parte 2 do plano.
- **Resource pack no cliente**: o servidor só manda a string do aspect. Quem escolhe modelo/textura é o cliente, pelos resolvers/variações do Cobblemon (`assets/cobblemon/bedrock/pokemon/resolvers/...`), então **a skin só aparece para quem tem o resource pack com o aspect mapeado**; sem o pack o Pokémon aparece com o visual padrão (sem erro, em princípio). Não verifiquei o formato exato do resolver de 1.8.4 nem se aspect desconhecido é ignorado sem log de erro.
- O nome de evento/classe exato para o clique do jogador no Pokémon (`PokemonEntity.mobInteract`/evento do NeoForge `PlayerInteractEvent.EntityInteract`) e como a roda de interação do Cobblemon se comporta com item na mão: não verificado.
- Se `updateAspects()` com aspect forçado de espécie incompatível troca de forma (`form`) sem querer: só vale para aspects que casam com `forms` do species; nossos aspects têm prefixo próprio (`ccskin_`), então em tese não casam. A confirmar em jogo.
- Se mexer em `forcedAspects` precisa de `markFeatureDirty`/`storage` para o PC/party gravar na hora: `setForcedAspects` já chama `updateAspects`, que atualiza `aspects` (observável e com pacote); a gravação em disco segue o ciclo normal de save do Cobblemon. Não verifiquei.

## Conclusão para o desenho

Não precisamos do slot nativo (que casa só por tipo de item). O fluxo é do próprio mod: clique/comando com o token, validação no servidor, `forcedAspects += "ccskin_<id>"`. O slot nativo e `COSMETIC_ITEM_PRE` só importam para impedir que o token seja engolido por ele (base `amethyst_shard`; opcionalmente cancelar `COSMETIC_ITEM_PRE` quando o stack tiver `cc_skin`).
