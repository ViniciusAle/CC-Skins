package ccskins.command

import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.neoforged.neoforge.server.permission.PermissionAPI
import net.neoforged.neoforge.server.permission.nodes.PermissionNode
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes

/** Nos de permissao. Sem mod de permissoes: `admin` exige op nivel 3; `usar` e liberada. */
object Permissoes {
    private fun no(nome: String, titulo: String, descricao: String, padrao: PermissionNode.PermissionResolver<Boolean>): PermissionNode<Boolean> {
        val n = PermissionNode("ccskins", nome, PermissionTypes.BOOLEAN, padrao)
        n.setInformation(Component.literal(titulo), Component.literal(descricao))
        return n
    }

    val ADMIN = no("admin", "Administrar o CCSkins", "/ccskins dar, revogar, auditoria, listar, recarregar") { p, _, _ -> p?.hasPermissions(3) ?: false }
    val USAR = no("usar", "Usar skins", "/skin aplicar e /skin remover") { _, _, _ -> true }
    val TODOS = listOf(ADMIN, USAR)

    fun pode(source: CommandSourceStack, no: PermissionNode<Boolean>): Boolean {
        val jogador = source.player ?: return no != ADMIN || source.hasPermission(3)
        return PermissionAPI.getPermission(jogador, no)
    }
}
