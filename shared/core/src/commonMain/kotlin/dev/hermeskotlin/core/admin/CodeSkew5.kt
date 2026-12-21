package dev.hermeskotlin.core.admin

/**
 * "Hermes was updated but this gateway still runs the code from before": stock Hermes refuses model reads and writes
 * then, so a post-update model name isn't resolved against stale modules (hermes-agent `gateway/code_skew.py`):
 * JSON-RPC error 5098 from `model.options` and `model.save_key` (tui_gateway/methods_complete.py `_model_skew_err`),
 * and HTTP 503 "Restart required: …" from `GET /api/model/options` and `POST /api/model/set`
 * (hermes_cli/web_routers/models.py, `_dashboard_code_skew_guard`). A restart loads the new code.
 */
object CodeSkew5 {
    const val RPC_CODE = 5098

    /** How often a screen showing it asks again (alx-kap/float-for-hermes, MIT, ChatStore.swift). */
    const val RECHECK_MS = 20_000L

    fun isRpc(code: Int?): Boolean = code == RPC_CODE

    /** A REST refusal for the same reason. */
    fun isRest(status: Int, message: String): Boolean = status == 503 && message.trimStart().startsWith("Restart required")
}
