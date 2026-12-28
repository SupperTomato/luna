package dev.hermeskotlin.ui.files

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class FilesCanvasBlocksTest {

    @Test
    fun codeBlocksAndTablesAreFoundThenTheWholeReply() {
        val reply = """
            Here:

            ```kotlin
            val x = 1
            ```

            | Name | Age |
            | --- | ---: |
            | Ann | 3 |
            | Bo \| Jo | 4 |

            Done.
        """.trimIndent()
        val blocks = filesCanvasBlocks(reply)
        assertEquals(3, blocks.size)
        assertEquals(FilesCanvasBlock.Code("kotlin", "val x = 1"), blocks[0])
        assertEquals(FilesCanvasBlock.Table(listOf(listOf("Name", "Age"), listOf("Ann", "3"), listOf("Bo | Jo", "4"))), blocks[1])
        assertIs<FilesCanvasBlock.Document>(blocks[2])
    }

    @Test
    fun aLongerFenceIsClosedOnlyByOneAsLong() {
        val reply = "````md\n```\ninner\n```\n````"
        assertEquals(FilesCanvasBlock.Code("md", "```\ninner\n```"), filesCanvasBlocks(reply).first())
    }

    @Test
    fun aPlainReplyIsOnlyADocument() {
        assertEquals(listOf<FilesCanvasBlock>(FilesCanvasBlock.Document("Just words.")), filesCanvasBlocks("Just words."))
    }

    @Test
    fun blocksOfOneKindAreToldApartByHowTheyBegin() {
        assertEquals("val x = 1", filesBlockName(FilesCanvasBlock.Code("kotlin", "\n\n  val x = 1\nval y = 2")))
        assertEquals("Bed, Crop", filesBlockName(FilesCanvasBlock.Table(listOf(listOf("Bed", "", "Crop"), listOf("North", "", "Beans")))))
        assertEquals(120, filesBlockName(FilesCanvasBlock.Code("js", "a".repeat(50_000)))?.length)
    }

    @Test
    fun aBlockWithNothingToKnowItByHasNoName() {
        assertNull(filesBlockName(FilesCanvasBlock.Code("", " \n\t")))
        assertNull(filesBlockName(FilesCanvasBlock.Table(listOf(listOf("", " "), listOf("1", "2")))))
        assertNull(filesBlockName(FilesCanvasBlock.Document("Just words.")))
    }

    @Test
    fun editedPartsGoBackAsMarkdown() {
        assertEquals("| A | B |\n| --- | --- |\n| 1 \\| 2 |  |", filesTableMarkdown(listOf(listOf("A", "B"), listOf("1 | 2"))))
        assertEquals("```py\nprint(1)\n```", filesCodeMarkdown("py", "print(1)\n"))
        assertEquals("~~~~\na ``` b\n~~~~", filesCodeMarkdown("", "a ``` b"))
    }
}
