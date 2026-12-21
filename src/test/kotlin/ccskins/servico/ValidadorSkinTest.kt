package ccskins.servico

import ccskins.config.Skin
import ccskins.model.DadosToken
import ccskins.model.InfoPokemon
import ccskins.model.StatusToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class ValidadorSkinTest {
    private val jogador = UUID.randomUUID()
    private val uid = UUID.randomUUID()
    private val gargula = Skin("sca_01", "servindo_com_amor", setOf("gligar", "gliscor"), 2001, "servindocomamor", "Gargula Amor")
    private val catalogo = listOf(gargula)
    private val token = DadosToken("sca_01", "gligar", "servindo_com_amor", uid, 2001)
    private val pokemon = InfoPokemon("gligar", jogador, noPartyOuPc = true, emBatalha = false, anunciadoNoGts = false, aspectsForcados = emptySet())

    private fun validar(
        t: DadosToken? = token, p: InfoPokemon = pokemon, status: StatusToken? = StatusToken.UNUSED, banco: Boolean = true, quem: UUID = jogador,
    ) = ValidadorSkin.validar(t, catalogo, p, quem, status, banco)

    @Test fun `token valido devolve a skin do catalogo`() {
        assertEquals(ResultadoValidacao.Ok(gargula), validar())
    }

    @Test fun `item sem dados de token`() = assertEquals(Recusa.NAO_E_TOKEN, (validar(t = null) as ResultadoValidacao.Recusado).motivo)

    @Test fun `skin fora do catalogo`() =
        assertEquals(Recusa.SKIN_DESCONHECIDA, motivo(validar(t = token.copy(id = "xx"))))

    @Test fun `custom model data diferente do catalogo e token adulterado`() =
        assertEquals(Recusa.TOKEN_ADULTERADO, motivo(validar(t = token.copy(customModelData = 9999))))

    @Test fun `colecao diferente do catalogo e token adulterado`() =
        assertEquals(Recusa.TOKEN_ADULTERADO, motivo(validar(t = token.copy(collection = "outra"))))

    @Test fun `token sem uid e invalido`() =
        assertEquals(Recusa.TOKEN_SEM_UID, motivo(validar(t = token.copy(uid = null))))

    @Test fun `uid que o banco nao conhece e invalido`() =
        assertEquals(Recusa.TOKEN_NAO_REGISTRADO, motivo(validar(status = null)))

    @Test fun `token ja aplicado em outro Pokemon`() =
        assertEquals(Recusa.TOKEN_JA_USADO, motivo(validar(status = StatusToken.APPLIED)))

    @Test fun `token revogado`() =
        assertEquals(Recusa.TOKEN_REVOGADO, motivo(validar(status = StatusToken.REVOKED)))

    @Test fun `token devolvido pode ser usado de novo`() =
        assertEquals(ResultadoValidacao.Ok(gargula), validar(status = StatusToken.RETURNED))

    @Test fun `especie incompativel`() =
        assertEquals(Recusa.ESPECIE_INCOMPATIVEL, motivo(validar(p = pokemon.copy(especie = "pikachu"))))

    @Test fun `especie e comparada sem diferenciar maiusculas`() =
        assertEquals(ResultadoValidacao.Ok(gargula), validar(p = pokemon.copy(especie = "Gliscor")))

    @Test fun `Pokemon de outro dono`() =
        assertEquals(Recusa.NAO_E_DONO, motivo(validar(p = pokemon.copy(dono = UUID.randomUUID()))))

    @Test fun `Pokemon sem dono`() =
        assertEquals(Recusa.NAO_E_DONO, motivo(validar(p = pokemon.copy(dono = null))))

    @Test fun `Pokemon fora da party e do PC`() =
        assertEquals(Recusa.NAO_E_DONO, motivo(validar(p = pokemon.copy(noPartyOuPc = false))))

    @Test fun `Pokemon em batalha`() =
        assertEquals(Recusa.EM_BATALHA, motivo(validar(p = pokemon.copy(emBatalha = true))))

    @Test fun `Pokemon anunciado no GTS`() =
        assertEquals(Recusa.NO_GTS, motivo(validar(p = pokemon.copy(anunciadoNoGts = true))))

    @Test fun `Pokemon que ja tem skin da mesma colecao`() =
        assertEquals(Recusa.JA_TEM_SKIN, motivo(validar(p = pokemon.copy(aspectsForcados = setOf("servindocomamor")))))

    @Test fun `banco indisponivel recusa por ultimo`() {
        assertEquals(Recusa.BANCO_INDISPONIVEL, motivo(validar(banco = false)))
        // Outra recusa vem antes da do banco.
        assertEquals(Recusa.ESPECIE_INCOMPATIVEL, motivo(validar(p = pokemon.copy(especie = "pikachu"), banco = false)))
    }

    private fun motivo(r: ResultadoValidacao) = (r as ResultadoValidacao.Recusado).motivo
}
