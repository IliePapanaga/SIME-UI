package md.sime.agenda

import androidx.compose.ui.graphics.Color
import md.sime.agenda.model.ThemeMode
import md.sime.agenda.ui.components.getSubjectAccentColor
import md.sime.agenda.ui.components.getSubjectAccentIndex
import md.sime.agenda.ui.theme.DarkPalette
import md.sime.agenda.ui.theme.LightPalette
import md.sime.agenda.ui.theme.gradeColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeMigrationTest {

    @Test
    fun themeModeEntries_hasExactlyThreeCanonicalThemesAndNoAmoled() {
        val entries = ThemeMode.entries
        assertEquals(3, entries.size)
        assertEquals(listOf(ThemeMode.SYSTEM, ThemeMode.DARK, ThemeMode.LIGHT), entries)
        assertEquals(listOf("system", "dark", "light"), entries.map { it.id })
        assertEquals(listOf("Sistem", "Întunecat", "Luminos"), entries.map { it.label })

        assertTrue(entries.none { it.name.contains("AMOLED", ignoreCase = true) })
        assertTrue(entries.none { it.id.contains("amoled", ignoreCase = true) })
    }

    @Test
    fun themeModeFromId_migratesAmoledAndNormalizesInputs() {
        val cases = listOf(
            "amoled" to ThemeMode.DARK,
            "AMOLED" to ThemeMode.DARK,
            " amoled " to ThemeMode.DARK,
            " AMOLED " to ThemeMode.DARK,
            "dark" to ThemeMode.DARK,
            " DARK " to ThemeMode.DARK,
            "light" to ThemeMode.LIGHT,
            " LIGHT " to ThemeMode.LIGHT,
            "system" to ThemeMode.SYSTEM,
            " SYSTEM " to ThemeMode.SYSTEM,
            "" to ThemeMode.SYSTEM,
            "   " to ThemeMode.SYSTEM,
            null to ThemeMode.SYSTEM,
            "unknown" to ThemeMode.SYSTEM,
            "slate" to ThemeMode.SYSTEM
        )

        cases.forEach { (rawId, expected) ->
            assertEquals("Failed for rawId=$rawId", expected, ThemeMode.fromId(rawId))
        }
    }

    @Test
    fun subjectAccentIndex_isDeterministicDiacriticsStableAndBounded() {
        assertEquals(0, getSubjectAccentIndex(""))
        assertEquals(0, getSubjectAccentIndex("   "))
        assertEquals(DarkPalette.subjectAccents[0], getSubjectAccentColor("", DarkPalette))
        assertEquals(LightPalette.subjectAccents[0], getSubjectAccentColor("   ", LightPalette))

        val equivalentGroups = listOf(
            listOf("Educație", "Educaţie", "Educatie", "  EDUCAȚIE  "),
            listOf("Educație fizică", "Educaţie fizică", "educatie fizica"),
            listOf("Științe", "Ştiinţe", "Stiinte"),
            listOf("Limba română", "Limba romana", "LIMBA ROMÂNĂ")
        )
        equivalentGroups.forEach { variants ->
            val expectedIdx = getSubjectAccentIndex(variants.first())
            assertTrue("Index out of range for ${variants.first()}", expectedIdx in 0..4)
            variants.forEach { variant ->
                val idx = getSubjectAccentIndex(variant)
                assertEquals("Diacritics/whitespace mismatch for '$variant'", expectedIdx, idx)
                assertEquals(DarkPalette.subjectAccents[expectedIdx], getSubjectAccentColor(variant, DarkPalette))
                assertEquals(LightPalette.subjectAccents[expectedIdx], getSubjectAccentColor(variant, LightPalette))
            }
        }

        val subjects = listOf(
            "Matematică", "Limba engleză", "Biologie", "Chimie",
            "Fizica. Astronomia", "Informatica", "Istoria", "Geografie"
        )
        subjects.forEach { subject ->
            val idx = getSubjectAccentIndex(subject)
            assertTrue("Index $idx out of 0..4 for $subject", idx in 0..4)
            assertEquals(idx, getSubjectAccentIndex(subject))
        }
    }

    @Test
    fun palettesAndGradeColors_matchConsolidatedTrueBlackAndLightTokens() {
        assertTrue(DarkPalette.isDark)
        assertEquals(Color(0xFF000000), DarkPalette.background)
        assertEquals(5, DarkPalette.subjectAccents.size)

        assertFalse(LightPalette.isDark)
        assertEquals(Color(0xFFF4F4F5), LightPalette.background)
        assertEquals(5, LightPalette.subjectAccents.size)

        listOf(DarkPalette, LightPalette).forEach { palette ->
            assertEquals(palette.green, gradeColor(10, palette))
            assertEquals(palette.green, gradeColor(9, palette))
            assertEquals(palette.textPrimary, gradeColor(8, palette))
            assertEquals(palette.textPrimary, gradeColor(7, palette))
            assertEquals(palette.orange, gradeColor(6, palette))
            assertEquals(palette.orange, gradeColor(5, palette))
            assertEquals(palette.red, gradeColor(4, palette))
            assertEquals(palette.red, gradeColor(1, palette))
            assertEquals(palette.textSecondary, gradeColor(null, palette))
        }
    }
}
