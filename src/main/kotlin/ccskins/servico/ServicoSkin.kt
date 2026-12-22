package ccskins.servico

import ccskins.config.ConfigSkins
import ccskins.config.Skin
import ccskins.model.AcaoAuditoria
import ccskins.model.DadosToken
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import ccskins.repo.RepositorioSkins
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture
import java.util.concurrent.Executor

sealed class ResultadoAcao {
    data class Ok(val skin: Skin) : ResultadoAcao()
    data class Recusado(val motivo: Recusa) : ResultadoAcao()
}

/**
 * Aplicar, remover e reconciliar skins (regra B: o token volta ao remover). Chamar da thread do servidor; as respostas do banco
 * voltam a ela por [noServidor]. Ordem que evita dupe: o banco reserva o token ANTES de qualquer mudanca no mundo; qualquer falha
 * depois disso desfaz a reserva. Prefere perda auditada a dupe.
 */
class ServicoSkin(
    private val repo: RepositorioSkins,
    private val portas: PortasSkins,
    private val catalogo: () -> List<Skin>,
    @Suppress("unused") private val config: () -> ConfigSkins,
    private val servidor: String,
    private val bancoDisponivel: () -> Boolean,
    private val noServidor: Executor,
    private val log: (String) -> Unit,
) {
    private fun recusa(m: Recusa): ResultadoAcao = ResultadoAcao.Recusado(m)

    private fun falhou(e: Throwable): ResultadoAcao {
        log("ccskins: erro interno: ${(e.cause ?: e).message}")
        return recusa(Recusa.ERRO_INTERNO)
    }

    fun aplicar(jogador: UUID, pokemon: UUID, token: DadosToken?): CompletableFuture<ResultadoAcao> {
        val info = portas.info(jogador, pokemon) ?: return completedFuture(recusa(Recusa.NAO_E_DONO))
        // Sem banco nao ha status do token: recusa logo, em vez de uma mensagem enganosa de "token nao registrado".
        if (!bancoDisponivel()) return completedFuture(recusa(Recusa.BANCO_INDISPONIVEL))
        val uid = token?.uid
        val status = if (uid != null) repo.statusDoToken(uid) else completedFuture(null)
        return status.thenComposeAsync({ st ->
            when (val v = ValidadorSkin.validar(token, catalogo(), info, jogador, st, bancoDisponivel())) {
                is ResultadoValidacao.Recusado ->
                    auditarRecusa(jogador, uid, pokemon, token?.id, v.motivo).thenApply { recusa(v.motivo) }
                is ResultadoValidacao.Ok -> reservar(jogador, pokemon, v.skin, uid!!, info.especie)
            }
        }, noServidor).exceptionally { falhou(it) }
    }

    private fun auditarRecusa(jogador: UUID, uid: UUID?, pokemon: UUID, skinId: String?, m: Recusa) =
        if (bancoDisponivel()) repo.auditar(AcaoAuditoria.RECUSADO, servidor, jogador, uid, pokemon, skinId, m.name).exceptionally { }
        else completedFuture(Unit)

    private fun reservar(jogador: UUID, pokemon: UUID, skin: Skin, uid: UUID, especie: String): CompletableFuture<ResultadoAcao> =
        repo.aplicar(SkinAplicada(pokemon, skin.colecao, skin.id, uid, jogador, servidor)).thenComposeAsync({ reservou ->
            if (!reservou) return@thenComposeAsync completedFuture(recusa(Recusa.TOKEN_JA_USADO))
            efetivar(jogador, pokemon, skin, uid, especie)
        }, noServidor)

    /** Roda na thread do servidor, com o token ja reservado no banco. */
    private fun efetivar(jogador: UUID, pokemon: UUID, skin: Skin, uid: UUID, especie: String): CompletableFuture<ResultadoAcao> {
        val atual = portas.info(jogador, pokemon)
        val motivo = when {
            atual == null || atual.dono != jogador -> Recusa.NAO_E_DONO
            atual.emBatalha -> Recusa.EM_BATALHA
            else -> null
        }
        if (motivo != null) return desfazer(jogador, pokemon, uid).thenApply { recusa(motivo) }
        if (!portas.tirarToken(jogador, uid)) return desfazer(jogador, pokemon, uid).thenApply { recusa(Recusa.ITEM_SUMIU) }
        if (!portas.aplicarAspect(pokemon, skin.aspect)) {
            // O item ja saiu do inventario: devolve a reserva e o token.
            return desfazer(jogador, pokemon, uid).thenApply { portas.entregarToken(jogador, skin, uid, especie); recusa(Recusa.ERRO_INTERNO) }
        }
        portas.marcarSkin(pokemon, skin, uid)
        portas.salvarAgora(jogador).exceptionally { false }
        return completedFuture(ResultadoAcao.Ok(skin))
    }

    private fun desfazer(jogador: UUID, pokemon: UUID, uid: UUID): CompletableFuture<Boolean> =
        repo.devolver(uid, pokemon, jogador, servidor).exceptionally { e -> log("ccskins: nao consegui desfazer a reserva de $uid: ${e.message}"); false }

    /** Remove a skin da [colecao] (ou a unica, se null) e devolve o token ao jogador. */
    fun remover(jogador: UUID, pokemon: UUID, colecao: String?): CompletableFuture<ResultadoAcao> {
        val info = portas.info(jogador, pokemon)
        when {
            info == null || info.dono != jogador -> return completedFuture(recusa(Recusa.NAO_E_DONO))
            info.emBatalha -> return completedFuture(recusa(Recusa.EM_BATALHA))
            info.anunciadoNoGts -> return completedFuture(recusa(Recusa.NO_GTS))
            !bancoDisponivel() -> return completedFuture(recusa(Recusa.BANCO_INDISPONIVEL))
        }
        return repo.skinsDoPokemon(pokemon).thenComposeAsync({ linhas ->
            val linha = linhas.firstOrNull { colecao == null || it.colecao == colecao }
                ?: return@thenComposeAsync completedFuture(recusa(Recusa.SEM_SKIN))
            val skin = catalogo().firstOrNull { it.id == linha.skinId }
                ?: return@thenComposeAsync completedFuture(recusa(Recusa.SKIN_DESCONHECIDA))
            repo.devolver(linha.tokenUid, pokemon, jogador, servidor).thenCompose { ok ->
                if (!ok) completedFuture<ResultadoAcao>(recusa(Recusa.SEM_SKIN))
                else repo.skinsDoPokemon(pokemon).thenApplyAsync({ restantes ->
                    val aspectEmUso = restantes.any { r -> catalogo().firstOrNull { it.id == r.skinId }?.aspect == skin.aspect }
                    if (!aspectEmUso) portas.removerAspect(pokemon, skin.aspect)
                    val sobrou = restantes.lastOrNull()
                    val skinSobrou = sobrou?.let { r -> catalogo().firstOrNull { it.id == r.skinId } }
                    if (sobrou != null && skinSobrou != null) portas.marcarSkin(pokemon, skinSobrou, sobrou.tokenUid) else portas.limparMarca(pokemon)
                    portas.entregarToken(jogador, skin, linha.tokenUid, info.especie)
                    portas.salvarAgora(jogador).exceptionally { false }
                    ResultadoAcao.Ok(skin) as ResultadoAcao
                }, noServidor)
            }
        }, noServidor).exceptionally { falhou(it) }
    }

    /**
     * O banco e a verdade: se ele diz que o Pokemon tem a skin e o aspect nao esta la (queda no meio da aplicacao), poe o aspect.
     * Nunca tira aspect (ele pode vir de outra fonte). True se mudou algo.
     */
    /**
     * Tira do inventario o token que o banco ja deu como APPLIED: sobra de uma queda entre a reserva e a retirada do item
     * (sem isso o stack seria vendavel no GTS e inutil para o comprador). So age com banco; devolve quantos tirou.
     */
    fun limparFantasmas(jogador: UUID): CompletableFuture<Int> {
        if (!bancoDisponivel()) return completedFuture(0)
        val uids = portas.tokensNoInventario(jogador).distinct()
        if (uids.isEmpty()) return completedFuture(0)
        val consultas = uids.map { uid -> repo.statusDoToken(uid).thenApply { uid to it } }
        return CompletableFuture.allOf(*consultas.toTypedArray()).thenApplyAsync({
            var tirados = 0
            consultas.map { it.join() }.filter { it.second == StatusToken.APPLIED }.forEach { (uid, _) ->
                while (portas.tirarToken(jogador, uid)) { tirados++; log("ccskins: token fantasma $uid removido do inventario de $jogador") }
            }
            tirados
        }, noServidor).exceptionally { e -> log("ccskins: limpar fantasmas falhou: ${e.message}"); 0 }
    }

    fun reconciliar(jogador: UUID, pokemon: UUID): CompletableFuture<Boolean> {
        if (!bancoDisponivel()) return completedFuture(false)
        return repo.skinsDoPokemon(pokemon).thenApplyAsync({ linhas ->
            val atuais = portas.info(jogador, pokemon)?.aspectsForcados ?: return@thenApplyAsync false
            var mudou = false
            linhas.forEach { l ->
                val skin = catalogo().firstOrNull { it.id == l.skinId } ?: return@forEach
                if (skin.aspect !in atuais && portas.aplicarAspect(pokemon, skin.aspect)) mudou = true
            }
            mudou
        }, noServidor).exceptionally { e -> log("ccskins: reconciliar falhou: ${e.message}"); false }
    }
}
