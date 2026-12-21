package dev.hermeskotlin.core.terminal

/**
 * Which code blocks in a reply get Run on the gateway's computer, and what goes down the terminal for one. Ported
 * from mosesgdev/jeff (MIT) web/src/lib/shellcmd.ts: shell blocks (`sh`, `bash`, `zsh`, `shell`, `console`), and a
 * block without a language that is one line starting like a command; a `console` transcript runs only its `$ ` lines.
 */
object HostRun5Command {
    private val SHELL = setOf("sh", "bash", "zsh", "shell", "console", "shell-session", "shellsession")
    private val TRANSCRIPT = setOf("console", "shell-session", "shellsession")
    private val PROMPTED = Regex("^\\s*\\$ ")

    /** First words that make a lone line without a language a command (not a sentence or a value). */
    private val CMD = Regex(
        "^(?:\\.{1,2}/|~/|/(?:usr|opt|bin)/|scripts/|(?:git|gh|cd|ls|ll|pwd|echo|cat|less|head|tail|grep|rg|find|fd|sed|awk|jq|" +
            "curl|wget|ssh|scp|rsync|open|xdg-open|pnpm|npm|npx|yarn|bun|bunx|node|deno|tsx|python3?|pip3?|uv|uvx|brew|apt|dnf|" +
            "pacman|systemctl|journalctl|make|cargo|go|docker|podman|kubectl|mkdir|rm|rmdir|mv|cp|ln|touch|chmod|chown|tar|zip|" +
            "unzip|kill|pkill|killall|ps|top|htop|lsof|du|df|free|which|export|source|sudo|zsh|bash|sh|env|code|vim|nvim|" +
            "hermes|psql|sqlite3|tmux|diff|wc|sort|xargs|date|dig|ping|nc|whoami|hostname|uname|clear|tailscale|flatpak|snap)" +
            "(?=\\s|$))",
    )

    /** The longest single line taken as a command from a block without a language. */
    private const val LONE_LINE_MAX = 400

    /** The command to run for a code block in [language] with [text], or null when it gets no Run. */
    fun of(language: String?, text: String): String? {
        val lang = language.orEmpty().trim().lowercase()
        val body = text.trimEnd('\n', '\r')
        if (body.isBlank()) return null
        if (lang in SHELL) {
            if (lang in TRANSCRIPT) {
                val lines = body.split('\n')
                if (lines.any { PROMPTED.containsMatchIn(it) }) {
                    return lines.filter { PROMPTED.containsMatchIn(it) }.joinToString("\n") { it.replaceFirst(PROMPTED, "") }
                }
            }
            return body
        }
        if (lang.isNotEmpty()) return null
        val line = body.trim().removePrefix("$ ")
        if ('\n' in body || line.length > LONE_LINE_MAX || !CMD.containsMatchIn(line)) return null
        return line
    }

    /**
     * What goes down the terminal for [command]: several lines as one bracketed paste when the shell asked for
     * bracketed paste ([bracketed]), so it takes them as one input, then Enter.
     */
    fun input(command: String, bracketed: Boolean): String {
        val body = command.replace(Regex("\r?\n"), "\r")
        return (if (bracketed && '\n' in command) "\u001b[200~${body.replace("\u001b[201~", "")}\u001b[201~" else body) + "\r"
    }

    /** Ctrl-C, what Stop sends. */
    const val INTERRUPT = "\u0003"
}
