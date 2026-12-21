package ccskins.servico

import ccskins.api.EmissaoSkin
import ccskins.config.Skin
import ccskins.model.StatusToken
import ccskins.repo.RepositorioSkins
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture

/** O que falta para montar o item de um token livre. */
data class DadosParaStack(val skin: Skin, val especie: String, val uid: UUID)

/**
 * Logica da API publica (`ccskins.api.SkinsApi`), sem tocar em Minecraft.
 * `emitir` e idempotente por `uid`: o banco tem a chave primaria no `uid`, entao dois pedidos iguais (mesmo em dois realms)
 * nunca criam duas linhas; o segundo le a linha e compara skin/dono/especie.
 */
class ServicoApi(
    private val repo: RepositorioSkins,
    private val catalogo: () -> List<Skin>,
    private val servidor: String,
    private val bancoDisponivel: () -> Boolean,
) {
    private fun skin(id: String): Skin? = catalogo().firstOrNull { it.id == id }

    fun existe(skinId: String): Boolean = skin(skinId) != null
    fun especiesDe(skinId: String): List<String> = skin(skinId)?.especies?.toList() ?: emptyList()
    fun nomeDe(skinId: String): String = skin(skinId)?.nome ?: skinId

    private fun erro(m: String): CompletableFuture<EmissaoSkin> = completedFuture(EmissaoSkin.Erro(m))

    fun emitir(uid: UUID, skinId: String, dono: UUID, especie: String?): CompletableFuture<EmissaoSkin> {
        val skin = skin(skinId) ?: return erro("skin desconhecida: $skinId")
        val esp = especie?.lowercase() ?: skin.especies.first()
        if (esp !in skin.especies) return erro("especie $esp nao serve para ${skin.id} (${skin.especies.joinToString()})")
        if (!bancoDisponivel()) return erro("servico indisponivel agora (banco fora do ar); nada foi emitido")
        return repo.emitirToken(uid, skin.id, dono, servidor, null, esp).thenCompose { criou ->
            if (criou) completedFuture<EmissaoSkin>(EmissaoSkin.Ok(uid, skin.id, dono, esp, false))
            else repo.buscarToken(uid).thenApply { r ->
                val conf = r != null && r.skinId == skin.id && r.dono == dono && (r.especie ?: skin.especies.first()) == esp
                if (conf) EmissaoSkin.Ok(uid, skin.id, dono, esp, true)
                else EmissaoSkin.Erro("uid $uid ja foi usado em outro token (outra skin, dono ou especie)")
            }
        }.exceptionally { EmissaoSkin.Erro("falha ao registrar no banco; nada foi entregue") }
    }

    /** Dados do token se ele existe e esta livre (`UNUSED`/`RETURNED`); null caso contrario (inclui banco fora do ar). */
    fun dadosParaStack(uid: UUID): CompletableFuture<DadosParaStack?> {
        if (!bancoDisponivel()) return completedFuture(null)
        return repo.buscarToken(uid).thenApply { r ->
            val skin = r?.let { skin(it.skinId) }
            if (r == null || skin == null || (r.status != StatusToken.UNUSED && r.status != StatusToken.RETURNED)) null
            else DadosParaStack(skin, r.especie ?: skin.especies.first(), uid)
        }.exceptionally { null }
    }
}
