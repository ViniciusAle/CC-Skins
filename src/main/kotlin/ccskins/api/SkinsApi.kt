package ccskins.api

import ccskins.real.TokenStack
import ccskins.servico.ServicoApi
import net.minecraft.world.item.ItemStack
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture

/**
 * API publica do CCSkins para outros mods (ex.: CC Crates). Consumo: `compileOnly "ccskins:ccskins:<versao>"`.
 *
 * - Consultas (`existe`, `especiesDe`, `nomeDe`) leem o catalogo em memoria; podem ser chamadas em qualquer thread.
 *   Antes do servidor ligar o CCSkins elas respondem como "nao existe" (veja [pronto]).
 * - `emitir` e idempotente por `uid` e grava no MySQL (nunca bloqueie esperando o future na thread do servidor).
 *   O future completa numa thread de banco.
 * - `criarStack` completa na thread do servidor, onde e seguro mexer com ItemStack.
 * - `criarStackAgora` e a variante SINCRONA: so le memoria (sem banco, sem fila), segura dentro de handlers da thread do servidor.
 *   Fluxo: `emitir(...)` apos o commit do giro (enche o cache quando o future completa) e depois `criarStackAgora` no handler.
 *   Depois de reinicio o cache esta vazio: chame `preparar(uid)` antes (ex.: no login ou ao carregar entregas pendentes).
 */
object SkinsApi {
    @Volatile internal var servico: ServicoApi? = null
    @Volatile internal var noServidor: (Runnable) -> Unit = { it.run() }
    @Volatile internal var itemBase: () -> String = { "minecraft:amethyst_shard" }

    /** True quando o CCSkins terminou de ligar (catalogo e banco prontos). */
    fun pronto(): Boolean = servico != null

    fun existe(skinId: String): Boolean = servico?.existe(skinId) ?: false

    fun especiesDe(skinId: String): List<String> = servico?.especiesDe(skinId) ?: emptyList()

    /** Nome de exibicao da skin; o proprio [skinId] se desconhecida. */
    fun nomeDe(skinId: String): String = servico?.nomeDe(skinId) ?: skinId

    /**
     * Registra um token novo (`UNUSED`) para [dono]. Idempotente por [uid]: repetir com o mesmo uid/skin/dono/especie devolve
     * [EmissaoSkin.Ok] com `jaExistia = true` e nao cria outra linha; o mesmo uid com outra skin, dono ou especie e [EmissaoSkin.Erro].
     * [especie] null = a primeira da skin. Banco fora do ar = erro e nada muda.
     */
    fun emitir(uid: UUID, skinId: String, dono: UUID, especie: String?): CompletableFuture<EmissaoSkin> =
        servico?.emitir(uid, skinId, dono, especie) ?: completedFuture(EmissaoSkin.Erro("CCSkins ainda nao esta ligado"))

    /**
     * Variante sincrona de [criarStack]: monta o item so a partir da memoria. NUNCA toca no banco nem espera future.
     * Null se o token nao esta no cache (nao emitido/preparado neste processo, ou despejado) ou o CCSkins nao esta ligado:
     * o chamador deve tratar como "ainda nao pronto" (manter a entrega pendente e tentar de novo), nunca como token invalido.
     * Chamar na thread do servidor.
     */
    fun criarStackAgora(uid: UUID): ItemStack? {
        val d = servico?.dadosEmCache(uid) ?: return null
        return TokenStack.criar(d.skin, d.uid, itemBase(), d.especie)
    }

    /**
     * Garante o cache de [criarStackAgora] para um token ja emitido (le do banco, em thread de banco). True = pronto.
     * False = token inexistente, ja aplicado/revogado, ou banco fora do ar (tente depois).
     */
    fun preparar(uid: UUID): CompletableFuture<Boolean> = servico?.preparar(uid) ?: completedFuture(false)

    /**
     * O item do token ja emitido (`amethyst_shard` + `custom_data.cc_skin` + `custom_model_data`; nenhum item novo registrado).
     * Completa na thread do servidor. Null se o token nao existe, ja foi aplicado/revogado ou o banco esta fora do ar.
     */
    fun criarStack(uid: UUID): CompletableFuture<ItemStack?> {
        val s = servico ?: return completedFuture(null)
        val fim = CompletableFuture<ItemStack?>()
        s.dadosParaStack(uid).whenComplete { d, e ->
            noServidor(Runnable {
                try { fim.complete(if (e != null || d == null) null else TokenStack.criar(d.skin, d.uid, itemBase(), d.especie)) }
                catch (t: Throwable) { fim.completeExceptionally(t) }
            })
        }
        return fim
    }
}
