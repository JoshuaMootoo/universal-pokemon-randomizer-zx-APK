/*
 * The patches folder (1.5.0), on a plain folder of the PC (no ROM, no phone).
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class FolderPatchesTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FileNode(val f: File) : PatchNode {
        override val id get() = f.path
        override val name get() = f.name
        override val isDir get() = f.isDirectory
        override val size get() = f.length()
        override val modified get() = f.lastModified()
        override fun children() = (f.listFiles() ?: throw IOException("gone")).map { FileNode(it) }
        override fun openInput() = f.inputStream()
        override fun openOutput() = f.outputStream()
        override fun createDir(name: String) = FileNode(File(f, name).apply { if (!mkdir()) throw IOException("exists") })
        override fun createFile(name: String) = FileNode(File(f, name).apply { if (!createNewFile()) throw IOException("exists") })
        override fun rename(name: String) = FileNode(File(f.parentFile, name).also { if (it.exists() || !f.renameTo(it)) throw IOException("exists") })
        override fun delete() { if (!f.deleteRecursively()) throw IOException("cannot delete") }
    }

    private val game = "Pokemon Platinum (U Rev 1)"
    private val folder by lazy { tmp.newFolder("Patches") }
    private val mine by lazy { File(folder, "Pokemon Platinum (USA, revision 1)") }
    private fun patches(game: String = this.game) = FolderPatches(FileNode(folder), game, tmp.root.resolve("scratch"),
        tmp.root.resolve("order/" + FolderPatches.folderName(game) + ".txt"))
    private fun patch(body: String) = tmp.newFile().apply { writeText("BPS1$body") }
    private fun put(path: String, body: String) = File(mine, path).apply { parentFile!!.mkdirs(); writeText("BPS1$body") }
    private fun names() = patches().read().patches.map { it.name }

    @Test fun makesAnEmptyFolderForEachGameOnce() {
        val games = listOf(game, "Emerald (U)", "Emerald (U)", "Ruby (U/E) 1.2")
        repeat(2) { FolderPatches.gameFolders(FileNode(folder), games) }
        assertEquals(listOf("Pokemon Emerald (USA)", "Pokemon Platinum (USA, revision 1)", "Pokemon Ruby (USA and Europe, version 1.2)"),
            folder.list()!!.sorted())
        assertTrue(folder.listFiles()!!.all { it.list()!!.isEmpty() })
        assertTrue(patches().read().let { it.patches.isEmpty() && it.groups.isEmpty() })
    }

    /** Two games in one folder would mix their patches. Names the engine lists twice are one game. */
    @Test fun everyKnownGameHasItsOwnFolder() {
        val games = (1..7).flatMap { gen ->
            val text = javaClass.getResourceAsStream("/com/dabomstew/pkrandom/config/gen${gen}_offsets.ini")!!.bufferedReader().readText()
            Regex("^\\[(.+)]", RegexOption.MULTILINE).findAll(text).map { if (gen == 3) it.groupValues[1] else "Pokemon " + it.groupValues[1] }
        }.distinct()
        val same = games.groupBy { FolderPatches.folderName(it).lowercase() }.filter { it.value.size > 1 }
        assertTrue(same.toString(), same.isEmpty())
        games.forEach { g -> assertEquals(FolderPatches.folderName(g), FolderPatches.safe(FolderPatches.folderName(g))) }
    }

    @Test fun foldersMadeInAFileExplorerAreGroups() {
        put("loose.bps", "1")
        put("Renegade/main.bps", "2")
        put("Renegade/extras/shiny.bps", "3")
        File(mine, "Renegade/readme.txt").writeText("read me")
        File(mine, "Empty").mkdir()
        val r = patches().read()
        assertEquals(listOf("Empty", "Renegade"), r.groups)
        assertEquals(mapOf("loose" to null, "main" to "Renegade", "shiny" to "Renegade"), r.patches.associate { it.name to it.group })
        assertEquals("BPS12", patches().get("main").readText())
    }

    @Test fun theSameFileNameInTwoGroupsIsToldApart() {
        put("A/main.bps", "1")
        put("B/main.bps", "2")
        put("B/main.ups", "3")
        assertEquals(listOf("main (A)", "main (B)", "main (B) (2)"), names())
        assertEquals("BPS12", patches().get("main (B)").readText())
    }

    @Test fun groupsMadeInTheAppAreFolders() {
        assertEquals("Hacks", patches().createGroup("Hacks"))
        assertEquals("Hacks", patches().createGroup("hacks"))
        assertEquals("one", patches().add("one", patch("1"), "Hacks"))
        assertEquals("two", patches().add("two", patch("2"), null))
        assertEquals("two (2)", patches().add("two", patch("3"), null))
        assertEquals("two", patches().find(patch("2")))
        assertNull(patches().find(patch("9")))
        assertTrue(File(mine, "Hacks/one.bps").isFile)
        patches().setGroup("two", "New")
        assertEquals("BPS12", File(mine, "New/two.bps").readText())
        assertFalse(File(mine, "two.bps").exists())
        patches().setGroup("two", null)
        assertTrue(File(mine, "two.bps").isFile)
        assertThrows(IOException::class.java) { patches().add("rom", tmp.newFile().apply { writeText("NOPE!") }, null) }
    }

    @Test fun deletingAGroupKeepsEveryFile() {
        put("readme.txt.bps", "0")
        File(mine, "readme.txt").writeText("mine")
        put("G/one.bps", "1")
        put("G/deep/two.bps", "2")
        File(mine, "G/readme.txt").writeText("theirs")
        patches().deleteGroup("G")
        assertEquals(listOf("one.bps", "readme (2).txt", "readme.txt", "readme.txt.bps", "two.bps"), mine.list()!!.sorted())
        assertEquals("mine", File(mine, "readme.txt").readText())
        assertEquals("theirs", File(mine, "readme (2).txt").readText())
    }

    @Test fun renamesFilesAndFolders() {
        put("G/one.bps", "1")
        put("G/two.bps", "2")
        assertEquals("first", patches().rename("one", "first"))
        assertTrue(File(mine, "G/first.bps").isFile)
        assertEquals("First", patches().rename("first", "First"))
        assertThrows(IOException::class.java) { patches().rename("First", "TWO") }
        patches().createGroup("H")
        assertThrows(IOException::class.java) { patches().renameGroup("G", "h") }
        assertEquals("g", patches().renameGroup("G", "g"))
        assertEquals(listOf("g", "H"), patches().read().groups)
        patches().delete("two")
        assertEquals(listOf("First.bps"), File(mine, "g").list()!!.toList())
    }

    @Test fun theOrderFollowsRenamesAndMoves() {
        listOf("a", "b", "c").forEach { put("G/$it.bps", it) }
        patches().arrange(listOf("c", "a", "b"))
        assertEquals(listOf("c", "a", "b"), names())
        patches().rename("c", "z")
        patches().renameGroup("G", "K")
        assertEquals(listOf("z", "a", "b"), names())
        patches().setGroup("a", null)
        assertEquals(listOf("z", "a", "b"), names())
        put("K/new.bps", "n") // from a file explorer: at the end
        assertEquals(listOf("z", "a", "b", "new"), names())
    }

    /** Ticks follow the file, not the name: another patch may have that name. */
    @Test fun aMovedPatchCanBeFollowed() {
        put("same.bps", "1")
        put("G/same.bps", "2")
        val p = patches()
        p.setGroup("same", "G")
        val moved = p.follow("same.bps")
        assertEquals("G/same (2).bps", moved)
        assertEquals("G/same.bps", p.follow("G/same.bps"))
        p.renameGroup("G", "H")
        assertEquals("H/same (2).bps", p.follow("same.bps"))
        put("same.bps", "3")
        p.deleteGroup("H")
        val now = p.read().patches.associate { it.key to it.name }
        assertEquals("BPS11", p.get(now.getValue(p.follow("same.bps"))).readText())
        assertEquals("BPS12", p.get(now.getValue(p.follow("G/same.bps"))).readText())
        p.followed() // the caller has the new keys: a new file at an old place is not the moved one
        assertEquals("same.bps", p.follow("same.bps"))
    }

    @Test fun patchesInTheAppMoveIn() {
        val app = tmp.newFolder("app")
        val old = PatchStore.forGame(app, game)
        old.add("main", patch("1"), "Renegade")
        old.add("shiny: 1/2", patch("2"), "Renegade")
        old.add("alone", patch("3"), null)
        old.createGroup("Later")
        old.arrange(listOf("shiny: 1/2", "main", "alone"))
        PatchStore.forGame(app, "Emerald (U)").add("em", patch("4"), null)
        put("already.bps", "3") // the same patch as "alone"
        PatchStore(app).add("unknown", patch("5"), null)
        assertEquals(4, FolderPatches.moveIn(app) { patches(it) })
        val r = patches().read()
        assertEquals(listOf("shiny_ 1_2" to "Renegade", "main" to "Renegade", "already" to null), r.patches.map { it.name to it.group })
        assertEquals(listOf("Later", "Renegade"), r.groups)
        assertEquals(listOf("em"), patches("Emerald (U)").read().patches.map { it.name })
        assertEquals(listOf("unknown"), PatchStore.unsorted(app))
        assertTrue(PatchStore.games(app).isEmpty())
        assertEquals(0, FolderPatches.moveIn(app) { patches(it) })
    }

    @Test fun aFailedMoveKeepsThePatchesInTheApp() {
        val app = tmp.newFolder("app")
        PatchStore.forGame(app, game).add("main", patch("1"), "G")
        folder.deleteRecursively()
        assertThrows(IOException::class.java) { FolderPatches.moveIn(app) { patches(it) } }
        assertEquals(listOf("main"), PatchStore.forGame(app, game).names())
    }

    @Test fun aFolderThatIsGoneIsAnErrorNotAnEmptyList() {
        folder.deleteRecursively()
        assertThrows(IOException::class.java) { patches().read() }
    }
}
