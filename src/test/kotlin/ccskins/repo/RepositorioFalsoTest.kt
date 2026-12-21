package ccskins.repo

class RepositorioFalsoTest : RepositorioContrato() {
    override fun criar(): RepositorioSkins = RepositorioFalso()
}
