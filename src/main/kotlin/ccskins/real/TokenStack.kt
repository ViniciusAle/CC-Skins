package ccskins.real

import ccskins.config.Skin
import ccskins.model.DadosToken
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData
import net.minecraft.world.item.component.CustomModelData
import net.minecraft.world.item.component.ItemLore
import java.util.UUID

/**
 * Token <-> ItemStack: item base + `custom_data.cc_skin` + `custom_model_data` inteiro (1.21.1 nao tem `item_model`) + nome e lore.
 * Ainda sem teste automatizado (precisa dos registros do Minecraft); sera exercitado no servidor de teste.
 */
object TokenStack {
    const val RAIZ = "cc_skin"

    /** Le os dados do token; null se o item nao tem `cc_skin` completo. */
    fun ler(stack: ItemStack): DadosToken? {
        val tag = stack.get(DataComponents.CUSTOM_DATA)?.copyTag()?.getCompound(RAIZ)?.takeIf { it.contains("id") } ?: return null
        val cmd = stack.get(DataComponents.CUSTOM_MODEL_DATA)?.value() ?: 0
        return DadosToken(
            id = tag.getString("id"),
            species = tag.getString("species"),
            collection = tag.getString("collection"),
            uid = runCatching { UUID.fromString(tag.getString("uid")) }.getOrNull(),
            customModelData = cmd,
        )
    }

    /** Monta o token novo de uma skin. [especie] e a primeira do catalogo quando o admin nao escolhe. */
    fun criar(skin: Skin, uid: UUID, itemBase: String, especie: String = skin.especies.first()): ItemStack {
        val item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemBase))
        val stack = ItemStack(item)
        val cc = CompoundTag().apply {
            putString("id", skin.id); putString("species", especie); putString("collection", skin.colecao); putString("uid", uid.toString())
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(CompoundTag().apply { put(RAIZ, cc) }))
        stack.set(DataComponents.CUSTOM_MODEL_DATA, CustomModelData(skin.customModelData))
        stack.set(DataComponents.ITEM_NAME, Component.literal(skin.nome))
        stack.set(DataComponents.LORE, ItemLore(skin.lore.map { Component.literal(it) }))
        return stack
    }
}
