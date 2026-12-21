package dev.hermeskotlin.wearlink

import kotlinx.serialization.Serializable

/*
 * watchwake5: the keyword model (listen4's, Listen4KeywordWake.kt) hears the wake phrase on the watch too. The phone
 * sets it with the watch's other wake settings ([WatchWakeSettings.listenWith]); the model reaches the watch from the
 * phone, which downloaded and checked it (Listen4Packs.keywords): the watch asks for the files it lacks
 * ([WatchKeywordModelWant]) and the phone sends each one down its own channel ([WatchKeywordModelPaths.file]). The watch
 * checks every file against the same pinned sizes and SHA-256 hashes ([WatchKeywordModelFiles]) before using it.
 */

/** What hears the wake phrase on the watch. */
@Serializable
enum class WatchWakeListenWith {
    /** The watch's own on-device speech recognizer (talkwatch4): the default, and the fallback. */
    Recognizer,

    /** listen4's keyword model, run on the watch, with the recognizer as fallback. */
    KeywordModel,
}

/** The keyword model's Data Layer paths, under [WearPaths.PREFIX]. */
object WatchKeywordModelPaths {
    /** Watch → phone: send me these model files ([WatchKeywordModelWant]). */
    const val WANT = "/luna/ww5/model/want"

    /** Phone → watch: one model file per channel, its name after this. */
    const val FILE_PREFIX = "/luna/ww5/model/file/"

    fun file(name: String): String = FILE_PREFIX + name

    /** The model file a channel path carries, or null when it isn't one of [WatchKeywordModelFiles]. */
    fun parseFile(path: String): String? =
        path.takeIf { it.startsWith(FILE_PREFIX) }?.removePrefix(FILE_PREFIX)?.takeIf { name -> WatchKeywordModelFiles.files.any { it.name == name } }
}

/** The watch asks for the model at [revision]: [files] by name (empty: all of them). */
@Serializable
data class WatchKeywordModelWant(val revision: String, val files: List<String> = emptyList())

/** One pinned model file: its [name], size in [bytes] and lowercase hex [sha256]. */
data class WatchKeywordModelFile(val name: String, val bytes: Long, val sha256: String)

/**
 * The keyword model's files, pinned exactly as the phone's pack (core Listen4Packs.keywords; a core test keeps the two
 * the same): k2-fsa's GigaSpeech KWS Zipformer, 3.3M parameters, Apache-2.0.
 */
object WatchKeywordModelFiles {
    const val REVISION = "e8ca74a794ce66e38a100e7c60c0214189ff4100"
    const val ENCODER = "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val DECODER = "decoder-epoch-12-avg-2-chunk-16-left-64.onnx"
    const val JOINER = "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val TOKENS = "tokens.txt"

    /** The sentencepiece model typed phrases are spelled with ([Listen4KeywordTokens]). */
    const val SPELLING = "bpe.model"

    val files: List<WatchKeywordModelFile> = listOf(
        WatchKeywordModelFile(ENCODER, 4_807_159, "1e721676515bcd42a186979733981213c66c80db680e1cc582dfedf3be76e678"),
        WatchKeywordModelFile(DECODER, 1_063_189, "f61ebd3eed3773a44d088d53dfae92dbb6aec4839f4dcaee2d402414741663a3"),
        WatchKeywordModelFile(JOINER, 163_380, "eae9da0c7e1e6c6a3f4cc42d167899c388f6c6701b94cb96320e4f55df79624c"),
        WatchKeywordModelFile(TOKENS, 5_006, "fd2ded4050a55d2b1578870ba8697d02371980217806b7558bd0a5cc60f3ba53"),
        WatchKeywordModelFile(SPELLING, 244_837, "c8a2a0129c4ab8e463164c142f82d25649661b122c8cd0b7aab5c9e80b90ad24"),
    )

    val totalBytes: Long get() = files.sumOf { it.bytes }
}
