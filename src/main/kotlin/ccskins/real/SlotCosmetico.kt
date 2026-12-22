package ccskins.real

import ccskins.config.ConfigSkins
import ccskins.config.Skin
import ccskins.servico.ValidadorSlot
import com.cobblemon.mod.common.api.Priority
import com.cobblemon.mod.common.api.events.CobblemonEvents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/**
 * SPIKE: aplica a skin pelo slot cosmetico nativo do Cobblemon (segurar o token + shift e botao direito no Pokemon). As regras de
 * especie e aspect vivem em `a pasta data/ccskins/cosmetic_items (um JSON por skin)`; o Cobblemon so casa o tipo do item e a especie, entao este hook
 * (COSMETIC_ITEM_PRE, cancelavel) recusa o que nao for um token nosso valido para a especie. Nao consulta o banco (o evento e sincrono).
 */
object SlotCosmetico {
    private var registrado = false

    fun registrar(catalogo: () -> List<Skin>, config: () -> ConfigSkins, log: (String) -> Unit) {
        if (registrado) return
        registrado = true
        CobblemonEvents.COSMETIC_ITEM_PRE.subscribe(Priority.HIGHEST) { ev ->
            val oferta: ItemStack = ev.receiving
            if (oferta.isEmpty) return@subscribe   // tirar o item do slot: sempre permitido
            val base = BuiltInRegistries.ITEM.getKey(oferta.item).toString()
            if (base != config().itemBase) return@subscribe   // item de outro cosmetico nativo (oculos etc.): nao e conosco
            val motivo = ValidadorSlot.validar(TokenStack.ler(oferta), catalogo(), ev.pokemon.species.resourceIdentifier.path)
            if (motivo != null) {
                ev.cancel()
                runCatching { ev.pokemon.getOwnerPlayer()?.sendSystemMessage(Component.literal(motivo.mensagem)) }
                log("ccskins: slot cosmetico recusou (${motivo.name}) em ${ev.pokemon.species.resourceIdentifier.path}")
            }
        }
        CobblemonEvents.COSMETIC_ITEM_POST.subscribe(Priority.NORMAL) { ev ->
            val dono = runCatching { ev.pokemon.getOwnerUUID() }.getOrNull()
            val ficou = TokenStack.ler(ev.received)?.uid
            val voltou = TokenStack.ler(ev.returned)?.uid
            log("ccskins: slot cosmetico pokemon=${ev.pokemon.uuid} dono=$dono entrou=$ficou saiu=$voltou")
        }
    }
}
