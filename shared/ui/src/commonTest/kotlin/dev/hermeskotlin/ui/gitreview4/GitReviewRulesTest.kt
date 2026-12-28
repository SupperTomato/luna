package dev.hermeskotlin.ui.gitreview4

import dev.hermeskotlin.core.chat.DiffLineKind
import dev.hermeskotlin.core.gitreview4.GitPullRequest
import dev.hermeskotlin.core.gitreview4.GitRemote
import dev.hermeskotlin.core.gitreview4.GitReviewFile
import dev.hermeskotlin.core.gitreview4.GitReviewPhase
import dev.hermeskotlin.core.gitreview4.GitReviewState
import dev.hermeskotlin.core.gitreview4.GitShipInfo
import dev.hermeskotlin.core.gitreview4.GitStatus
import dev.hermeskotlin.core.gitreview4.GitStatusFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What Git review's one lit key does next, and how its lists read a repository. */
class GitReviewRulesTest {

    private val status = GitStatus(
        branch = "fix/blank-lines", defaultBranch = "main", upstream = "origin/fix/blank-lines", pushRemote = "origin", confirmedShip = true,
        remotes = listOf(GitRemote("origin", "https://git.fixture.example/team/app.git")),
    )

    private fun next(status: GitStatus, ship: GitShipInfo? = GitShipInfo(ghReady = true)) =
        gitNext(GitReviewState(phase = GitReviewPhase.Ready, status = status, ship = ship))

    @Test
    fun changesAreCommittedBeforeAnythingIsPushed() {
        assertEquals(GitNext.Commit, next(status.copy(changed = 2, ahead = 3)))
        assertEquals(GitNext.Push, next(status.copy(ahead = 3)))
        // A branch the remote doesn't have yet goes there even without a commit of its own.
        assertEquals(GitNext.Push, next(status.copy(upstream = null)))
    }

    @Test
    fun aPullRequestIsOfferedOnceEverythingIsPushed() {
        assertEquals(GitNext.PullRequest, next(status))
        val open = GitPullRequest("https://git.fixture.example/team/app/pull/7", "OPEN", 7)
        assertEquals(GitNext.Nothing, next(status, GitShipInfo(ghReady = true, pr = open)))
        assertEquals(GitNext.PullRequest, next(status, GitShipInfo(ghReady = true, pr = open.copy(state = "MERGED"))))
        assertEquals(GitNext.Nothing, next(status, GitShipInfo(ghReady = false)))
        assertEquals(GitNext.Nothing, next(status, ship = null))
        assertEquals(GitNext.Nothing, next(status.copy(branch = "main")))
    }

    @Test
    fun withoutAKnownRemoteNothingButACommitIsNext() {
        val unknown = status.copy(remotes = null, upstream = null, pushRemote = null, ahead = 3)
        assertEquals(GitNext.Nothing, next(unknown))
        assertEquals(GitNext.Commit, next(unknown.copy(changed = 1)))
    }

    @Test
    fun aFileChangedOnBothSidesIsOnlyPartlyStaged() {
        val file = GitReviewFile("src/Parser.kt", staged = true)
        assertTrue(gitHasUnstaged(status.copy(files = listOf(GitStatusFile("src/Parser.kt", staged = true, unstaged = true))), file))
        assertFalse(gitHasUnstaged(status.copy(files = listOf(GitStatusFile("src/Parser.kt", staged = true))), file))
        // A long status lists only its first files: then the list's own word counts.
        assertFalse(gitHasUnstaged(status, file))
        assertTrue(gitHasUnstaged(status, file.copy(staged = false)))
    }

    @Test
    fun aPathIsItsFolderAndItsName() {
        assertEquals("src/main" to "Parser.kt", gitPathParts("src/main/Parser.kt"))
        assertEquals("" to "README.md", gitPathParts("README.md"))
        assertEquals("notes" to "drafts/", gitPathParts("notes/drafts/"))
    }

    @Test
    fun aDiffKeepsItsLinesAndLeavesOutTheHeadersThatOnlyNameTheFile() {
        val lines = gitDiffLines(
            """
            diff --git a/src/Parser.kt b/src/Parser.kt
            index 1a2b3c4..5d6e7f8 100644
            --- a/src/Parser.kt
            +++ b/src/Parser.kt
            @@ -12,2 +12,2 @@ class Parser {
             fun parse()
            -    old()
            +    fresh()
            """.trimIndent(),
        )
        assertEquals(listOf(DiffLineKind.Hunk, DiffLineKind.Context, DiffLineKind.Removed, DiffLineKind.Added), lines.map { it.kind })
        assertEquals(13, lines.last().newNumber)
    }

    @Test
    fun aChangeWithoutLinesStillSaysWhatItIs() {
        val lines = gitDiffLines("diff --git a/logo.png b/logo.png\nindex 1a2b3c4..5d6e7f8 100644\nBinary files a/logo.png and b/logo.png differ\n")
        assertEquals(listOf("Binary files a/logo.png and b/logo.png differ"), lines.map { it.text })
        assertTrue(gitDiffLines("").isEmpty())
    }
}
