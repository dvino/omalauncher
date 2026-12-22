package dev.omalauncher.apps

import android.content.ComponentName
import android.os.Parcel
import android.os.UserHandle
import dev.omalauncher.widgets.lang.Budget
import dev.omalauncher.widgets.lang.Compiler
import dev.omalauncher.widgets.lang.Env
import dev.omalauncher.widgets.lang.Global
import dev.omalauncher.widgets.lang.Host
import dev.omalauncher.widgets.lang.Lst
import dev.omalauncher.widgets.lang.Null
import dev.omalauncher.widgets.lang.Obj
import dev.omalauncher.widgets.lang.Str
import dev.omalauncher.widgets.lang.Value
import dev.omalauncher.widgets.lang.bool
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PrivateDrawerTest {
    private val user = UserHandle(Parcel.obtain())
    private val component = ComponentName("example.notes", "example.notes.Main")
    private val shortcut = ShortcutRef("example.notes", "new-note")

    private fun app(profile: Long? = null, clone: Boolean = false, privateSpace: Boolean = false) =
        AppHit.Android(AndroidApp("Notes", component, user, profile, clone = clone, privateSpace = privateSpace))

    private fun shortcut(profile: Long? = null, clone: Boolean = false, privateSpace: Boolean = false) =
        AppHit.Shortcut(AndroidShortcut("New note", shortcut, user, profile, clone = clone, privateSpace = privateSpace))

    @Test fun drawerProfilesArePreservedForAppsAndShortcuts() {
        for (make in listOf<(Long?, Boolean, Boolean) -> AppHit>(::app, ::shortcut)) {
            for ((profile, clone, privateSpace, expected) in listOf(
                Profile(null, false, false, null),
                Profile(12L, false, false, "work"),
                Profile(13L, true, false, "clone"),
                Profile(14L, false, true, "private"),
            )) {
                val hit = make(profile, clone, privateSpace)
                assertEquals(expected, hit.profileKind)
                assertEquals(expected?.let { "${hit.label} $it" }, hit.alias)
            }
        }
    }

    private data class Profile(val serial: Long?, val clone: Boolean, val privateSpace: Boolean, val word: String?)

    @Test fun stockDrawerOnlyListsPrivateAppsInTheirUnlockedSection() {
        val privateHits = listOf(app(14L, privateSpace = true), shortcut(14L, privateSpace = true))
        val personal = app()
        val work = app(12L)
        val clone = app(13L, clone = true)
        val entries = (listOf(personal, work, clone) + privateHits).mapIndexed { i, hit ->
            Obj(mapOf("key" to Str("test:$i"), "name" to Str(hit.label), "kind" to Str(hit.kind), "profile" to (hit.profileKind?.let(::Str) ?: Null)))
        }
        val p = Compiler.compile(File("src/main/assets/widgets/drawer.owl").readText())

        for (locked in listOf(false, true)) {
            val d = Obj(mapOf(
                "apps" to Lst(entries),
                "privateSpace" to Obj(mapOf("locked" to bool(locked))),
                "hidePrivateAppsWhenLocked" to bool(true),
            ))
            val host = object : Host {
                override val budget = Budget()
                override fun read(slot: Int): Value = when (val g = p.globals[slot]) {
                    is Global.Let -> g.value(Env.root(this))
                    else -> when (g.name) {
                        "tab" -> Str("personal")
                        "d" -> d
                        else -> Null
                    }
                }
                override fun write(slot: Int, value: Value) {}
                override fun theme(name: String): Int? = null
                override fun time() = 0.0
                override fun act(name: String, args: List<Value>) {}
            }
            fun get(name: String): Value = host.read(p.globals.indexOfFirst { it.name == name })
            fun section(id: String): List<Value> = (get("sections") as Lst).items
                .map { it as Obj }.single { it.fields["id"] == Str(id) }
                .let { it.fields["apps"] as Lst }.items

            assertEquals(listOf(entries[0], entries[2]), section("android"))
            assertEquals(if (locked) emptyList() else entries.takeLast(2), section("private"))
            assertEquals(if (locked) entries.take(3) else entries, (get("searchable") as Lst).items)
        }
    }
}
