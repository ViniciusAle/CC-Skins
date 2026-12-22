package ccskins.servico

import ccskins.config.Skin
import ccskins.model.DadosToken

/**
 * Valida, sem tocar em Minecraft nem no banco, o que o slot cosmetico nativo do Cobblemon vai receber (spike). O Cobblemon so casa o
 * TIPO do item e a especie; aqui conferimos o que ele nao confere: que e um token nosso, integro, e da skin certa para a especie.
 * Retorna null se pode, ou o motivo da recusa. O banco (uid registrado/valido) NAO e consultado aqui: o evento e sincrono.
 */
object ValidadorSlot {
    fun validar(token: DadosToken?, catalogo: List<Skin>, especie: String): Recusa? {
        if (token == null) return Recusa.NAO_E_TOKEN
        val skin = catalogo.firstOrNull { it.id == token.id } ?: return Recusa.SKIN_DESCONHECIDA
        if (token.customModelData != skin.customModelData || token.collection != skin.colecao) return Recusa.TOKEN_ADULTERADO
        if (token.uid == null) return Recusa.TOKEN_SEM_UID
        if (especie.lowercase() !in skin.especies) return Recusa.ESPECIE_INCOMPATIVEL
        return null
    }
}
