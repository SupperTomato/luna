package dev.hermeskotlin.core.chat

import kotlin.test.Test
import kotlin.test.assertEquals

class ChatLists5Test {
    @Test
    fun codeBlocksFollowCommonMarkFences() {
        val text = """
            Intro
            ```kotlin title=Main.kt
            fun main() = println("hi")
            ```
            ~~~
            plain words
            ~~~
              ```python
              x = 1
              ```
            ````md
            ```
            inner
            ```
            ````
            ```

            ```
            ```sh
            echo left open
        """.trimIndent()
        assertEquals(
            listOf(
                CodeBlock5("kotlin", "fun main() = println(\"hi\")"),
                CodeBlock5(null, "plain words"),
                CodeBlock5("python", "  x = 1"),
                CodeBlock5("md", "```\ninner\n```"),
                CodeBlock5("sh", "echo left open"),
            ),
            codeBlocksIn5(text),
        )
        assertEquals(emptyList(), codeBlocksIn5("no code here, just `inline`"))
    }

    @Test
    fun linksAreTheRepliesOwnInOrderAndOnce() {
        val text = "See [the docs](https://docs.fixture.example/a) and https://fixture.example/b, then https://docs.fixture.example/a again."
        assertEquals(listOf("https://docs.fixture.example/a", "https://fixture.example/b"), linksIn5(text))
    }

    @Test
    fun theWholeChatCountsOnlyReplies() {
        val messages = listOf(
            ChatMessage.User("u1", "my link https://mine.fixture.example\n```\nmine\n```"),
            ChatMessage.Assistant("a1", "https://one.fixture.example\n```js\nlet a\n```"),
            ChatMessage.Notice("n", "https://notice.fixture.example"),
            ChatMessage.Assistant("a2", "https://two.fixture.example and https://one.fixture.example\n```\nb\n```"),
        )
        assertEquals(listOf("https://one.fixture.example", "https://two.fixture.example"), chatLinks5(messages))
        assertEquals(listOf(CodeBlock5("js", "let a"), CodeBlock5(null, "b")), chatCodeBlocks5(messages))
    }
}
