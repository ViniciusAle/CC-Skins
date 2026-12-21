package ccskins.repo

import ccskins.model.AcaoAuditoria
import ccskins.model.RegistroAuditoria
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Persistencia do CCSkins (MySQL do Core). Tudo assincrono: nunca chamar `.get()` na thread do servidor.
 * Cada mudanca de estado do token e condicional ao estado anterior e vale so quando exatamente uma linha muda;
 * as que mexem em duas tabelas sao atomicas (tudo ou nada). Regra B: o token volta (`RETURNED`) e pode ser reaplicado.
 */
interface RepositorioSkins {
    /** Registra um token novo como `UNUSED`. False se o `uid` ja existe. */
    fun emitirToken(uid: UUID, skinId: String, dono: UUID?, servidor: String, ator: UUID?): CompletableFuture<Boolean>

    /** Status do token; null se o `uid` nao esta registrado. */
    fun statusDoToken(uid: UUID): CompletableFuture<StatusToken?>

    /**
     * Reserva o token e grava a skin no Pokemon, atomicamente: `UNUSED|RETURNED -> APPLIED` e insere em `applied`.
     * False (nada muda) se o token nao esta livre ou se o Pokemon ja tem skin dessa colecao. So um de dois pedidos simultaneos vence.
     */
    fun aplicar(aplicada: SkinAplicada): CompletableFuture<Boolean>

    /** Remove a skin e devolve o token: `APPLIED -> RETURNED`, apaga a linha de `applied` e passa o token ao `dono`. False se nao confere. */
    fun devolver(tokenUid: UUID, pokemon: UUID, dono: UUID, servidor: String): CompletableFuture<Boolean>

    /** Revoga um token que nao esta aplicado (`UNUSED|RETURNED -> REVOKED`). */
    fun revogar(tokenUid: UUID, ator: UUID?, servidor: String): CompletableFuture<Boolean>

    fun skinsDoPokemon(pokemon: UUID): CompletableFuture<List<SkinAplicada>>

    /** Acrescenta uma linha de auditoria (recusas e eventos que nao mudam estado). */
    fun auditar(acao: AcaoAuditoria, servidor: String, ator: UUID?, tokenUid: UUID?, pokemon: UUID?, skinId: String?, detalhe: String): CompletableFuture<Unit>

    /** Auditoria mais recente primeiro; filtra por token e/ou jogador (ator) quando informados. */
    fun auditoria(tokenUid: UUID?, ator: UUID?, limite: Int): CompletableFuture<List<RegistroAuditoria>>
}
