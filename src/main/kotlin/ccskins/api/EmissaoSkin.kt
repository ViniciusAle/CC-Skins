package ccskins.api

import java.util.UUID

/** Resultado de [SkinsApi.emitir]. Tipo estavel da API publica (sem tipos do Minecraft). */
sealed class EmissaoSkin {
    /** Token registrado no banco. [jaExistia] e true quando a chamada repetiu um `uid` ja emitido (nada novo foi gravado). */
    data class Ok(val uid: UUID, val skinId: String, val dono: UUID, val especie: String, val jaExistia: Boolean) : EmissaoSkin()

    /** Recusa; nada foi emitido por esta chamada. */
    data class Erro(val motivo: String) : EmissaoSkin()
}
