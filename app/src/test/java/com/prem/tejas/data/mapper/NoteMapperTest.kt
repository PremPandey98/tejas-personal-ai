package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteMapperTest {

    @Test
    fun `toDomain and toEntity round-trip preserves fields and normalizes tags`() {
        val domain = Note(
            id = 42L,
            title = "  Architecture Notes  ",
            content = "Clean Architecture + Room FTS4",
            category = NoteCategory.WORK,
            tags = listOf("kotlin", "Room", "kotlin", "  android  ", ""),
            isPinned = true,
            isArchived = false,
            isTrashed = false,
            trashedAtMillis = null,
            createdAtMillis = 1700000000000L,
            updatedAtMillis = 1700000100000L
        )

        val entity = NoteMapper.toEntity(domain)
        assertEquals("Architecture Notes", entity.title)
        assertEquals("kotlin\u001FRoom\u001Fandroid", entity.tags)

        val mappedBack = NoteMapper.toDomain(entity)
        assertEquals(42L, mappedBack.id)
        assertEquals("Architecture Notes", mappedBack.title)
        assertEquals("Clean Architecture + Room FTS4", mappedBack.content)
        assertEquals(NoteCategory.WORK, mappedBack.category)
        assertEquals(listOf("kotlin", "Room", "android"), mappedBack.tags)
        assertEquals(true, mappedBack.isPinned)
        assertEquals(1700000000000L, mappedBack.createdAtMillis)
        assertEquals(1700000100000L, mappedBack.updatedAtMillis)
    }

    @Test
    fun `decodeTags handles empty string and strips blank entries`() {
        assertEquals(emptyList<String>(), NoteMapper.decodeTags(""))
        assertEquals(listOf("idea", "sprint"), NoteMapper.decodeTags("idea\u001F\u001Fsprint\u001F"))
    }

    @Test
    fun `parseTagsInput splits comma separated tags and deduplicates case-insensitively`() {
        val parsed = NoteMapper.parseTagsInput(" Kotlin , room,kotlin,  , Jetpack Compose ")
        assertEquals(listOf("Kotlin", "room", "Jetpack Compose"), parsed)
    }

    @Test
    fun `buildFtsQuery sanitizes punctuation and appends prefix wildcard`() {
        assertEquals("kotlin* room*", NoteMapper.buildFtsQuery("  kotlin room "))
        assertEquals("sqlite_4* notes*", NoteMapper.buildFtsQuery("sqlite_4! \"notes\"*"))
        assertEquals("jetpack*", NoteMapper.buildFtsQuery("jetpack jetpack"))
        assertNull(NoteMapper.buildFtsQuery("   "))
        assertNull(NoteMapper.buildFtsQuery("--- *** ()"))
    }

    @Test
    fun `toDomain maps empty entity tags to empty list`() {
        val entity = NoteEntity(
            id = 1L,
            title = "Plain",
            content = "Body",
            category = NoteCategory.PERSONAL,
            tags = "",
            isPinned = false,
            isArchived = false,
            isTrashed = false,
            trashedAtMillis = null,
            createdAtMillis = 10L,
            updatedAtMillis = 20L
        )
        assertEquals(emptyList<String>(), NoteMapper.toDomain(entity).tags)
    }
}

