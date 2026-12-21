package ccskins.servico

import ccskins.config.Skin
import ccskins.model.DadosToken
import ccskins.model.InfoPokemon
import ccskins.model.StatusToken
import java.util.UUID

/** Motivo da recusa; `mensagem` e o texto que o jogador ve. */
enum class Recusa(val mensagem: String) {
    NAO_E_TOKEN("Isso nao e um token de skin."),
    SKIN_DESCONHECIDA("Essa skin nao existe mais no catalogo."),
    TOKEN_ADULTERADO("Token invalido (dados nao conferem com o catalogo)."),
    TOKEN_SEM_UID("Token invalido (sem identificador)."),
    TOKEN_NAO_REGISTRADO("Token nao registrado no banco."),
    TOKEN_JA_USADO("Esse token ja esta em uso em outro Pokemon."),
    TOKEN_REVOGADO("Esse token foi revogado."),
    ESPECIE_INCOMPATIVEL("Essa skin nao serve para essa especie."),
    NAO_E_DONO("Esse Pokemon nao e seu."),
    EM_BATALHA("O Pokemon esta em batalha."),
    NO_GTS("O Pokemon esta anunciado no GTS."),
    JA_TEM_SKIN("O Pokemon ja tem uma skin dessa colecao; remova antes."),
    SEM_SKIN("O Pokemon nao tem skin aplicada."),
    ITEM_SUMIU("O token saiu do seu inventario; nada foi aplicado."),
    ERRO_INTERNO("Erro ao aplicar; nada foi cobrado nem perdido. Tente de novo."),
    BANCO_INDISPONIVEL("Servico de skins indisponivel agora; tente de novo em instantes."),
}

sealed class ResultadoValidacao {
    data class Ok(val skin: Skin) : ResultadoValidacao()
    data class Recusado(val motivo: Recusa) : ResultadoValidacao()
}

/** Valida a aplicacao de um token (spec secao 3), sem tocar em Minecraft nem no banco: quem chama traz os fatos ja lidos. */
object ValidadorSkin {
    /**
     * @param token dados lidos do item (null = nao e token).
     * @param statusNoBanco status do `uid` no banco (null = desconhecido); lido antes, de forma assincrona.
     */
    fun validar(
        token: DadosToken?,
        catalogo: List<Skin>,
        pokemon: InfoPokemon,
        jogador: UUID,
        statusNoBanco: StatusToken?,
        bancoDisponivel: Boolean,
    ): ResultadoValidacao {
        fun no(m: Recusa) = ResultadoValidacao.Recusado(m)
        if (token == null) return no(Recusa.NAO_E_TOKEN)
        val skin = catalogo.firstOrNull { it.id == token.id } ?: return no(Recusa.SKIN_DESCONHECIDA)
        if (token.customModelData != skin.customModelData || token.collection != skin.colecao) return no(Recusa.TOKEN_ADULTERADO)
        if (token.uid == null) return no(Recusa.TOKEN_SEM_UID)
        when (statusNoBanco) {
            null -> return no(Recusa.TOKEN_NAO_REGISTRADO)
            StatusToken.APPLIED -> return no(Recusa.TOKEN_JA_USADO)
            StatusToken.REVOKED -> return no(Recusa.TOKEN_REVOGADO)
            StatusToken.UNUSED, StatusToken.RETURNED -> {}
        }
        if (pokemon.especie.lowercase() !in skin.especies) return no(Recusa.ESPECIE_INCOMPATIVEL)
        if (pokemon.dono != jogador || !pokemon.noPartyOuPc) return no(Recusa.NAO_E_DONO)
        if (pokemon.emBatalha) return no(Recusa.EM_BATALHA)
        if (pokemon.anunciadoNoGts) return no(Recusa.NO_GTS)
        if (skin.aspect in pokemon.aspectsForcados) return no(Recusa.JA_TEM_SKIN)
        if (!bancoDisponivel) return no(Recusa.BANCO_INDISPONIVEL)
        return ResultadoValidacao.Ok(skin)
    }
}
