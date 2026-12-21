package dev.hermeskotlin.ui.sync5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sync5.Sync5DraftOffer
import dev.hermeskotlin.core.sync5.Sync5Stashed
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.ui.chatnav4.COVER_H
import dev.hermeskotlin.ui.chatnav4.COVER_W
import dev.hermeskotlin.ui.chatnav4.chatNav4Modes
import dev.hermeskotlin.ui.chatnav4.chatNav4Snapshot
import dev.hermeskotlin.ui.sessions.ChatListSortChips
import dev.hermeskotlin.ui.sessions.ChatSort
import dev.hermeskotlin.ui.sessions.RowStatus
import kotlin.test.Test

/** sync5's new views in Night and Dawn, at phone width and on the 340x350 cover screen. Invented chats and drafts. */
class Sync5SnapshotsTest {
    private val nowMs = System.currentTimeMillis()
    private val now = nowMs / 1000.0
    private val sizes = listOf(Triple("phone", 360, 780), Triple("cover", COVER_W, COVER_H))

    @Test
    fun settingsRows() {
        for ((mode, scheme) in chatNav4Modes) {
            chatNav4Snapshot("sync5-settings-$mode", scheme, widthDp = 360, heightDp = 560) {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Sync5NotificationRows(on = false) {}
                    Sync5DraftRows(on = true) {}
                }
            }
        }
    }

    @Test
    fun draftOffer() {
        val offer = Sync5DraftOffer("k", "Can you move the dentist to Thursday afternoon and tell Sam I'll be late?", files = 2, atMillis = nowMs)
        for ((mode, scheme) in chatNav4Modes) {
            for ((size, w, h) in sizes) {
                chatNav4Snapshot("sync5-draft-offer-$size-$mode", scheme, widthDp = w, heightDp = 260) {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Sync5DraftOfferCard(offer, onUse = {}, onDismiss = {})
                        Sync5DraftOfferCard(offer.copy(text = null), onUse = {}, onDismiss = {})
                    }
                }
            }
        }
    }

    @Test
    fun doneToday() {
        val rows = listOf(
            SessionSummary("a", title = "Weekly report", preview = "Here's the summary of this week's numbers.", lastActive = now - 600),
            SessionSummary("b", title = "Flight check-in", preview = "Checked in; seat 14C, boarding pass saved.", lastActive = now - 3_000),
            SessionSummary("c", title = "Garden watering plan", preview = "Water the beds at 7:00 on dry days.", lastActive = now - 5_000),
        )
        val statuses = rows.associate { it.id to RowStatus(unread = true) }
        for ((mode, scheme) in chatNav4Modes) {
            chatNav4Snapshot("sync5-done-chip-$mode", scheme, widthDp = 480, heightDp = 80) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChatListSortChips(ChatSort.Recent, changed = false, onClick = {}, catchUp = 3, onCatchUp = {})
                    Sync5DoneTodayEntry(rows, statuses) {}
                }
            }
            for ((size, w, h) in sizes) {
                chatNav4Snapshot("sync5-done-list-$size-$mode", scheme, widthDp = w, heightDp = h) {
                    BottomSheet(visible = true, onDismiss = {}) { Sync5DoneTodayList(rows, onOpen = {}) }
                }
            }
        }
    }

    @Test
    fun stash() {
        val items = listOf(
            Sync5Stashed("1", "Ask about the lease renewal terms before Friday", nowMs - 120_000, title = "Apartment"),
            Sync5Stashed("2", "Draft a polite reply to the school about the trip", nowMs - 3_600_000, title = "Family"),
            Sync5Stashed("3", "Compare the two quotes for the roof", nowMs - 86_400_000),
        )
        for ((mode, scheme) in chatNav4Modes) {
            for ((size, w, h) in sizes) {
                chatNav4Snapshot("sync5-stash-list-$size-$mode", scheme, widthDp = w, heightDp = h) {
                    BottomSheet(visible = true, onDismiss = {}) { Sync5StashList(items, onPick = {}, onRemove = {}) }
                }
                chatNav4Snapshot("sync5-stash-rows-$size-$mode", scheme, widthDp = w, heightDp = if (size == "phone") 420 else h) {
                    BottomSheet(visible = true, onDismiss = {}) {
                        SheetHeader("Add to message", "Up to 10 files")
                        Sync5StashRowsView(canStash = true, stashed = 3, onStash = {}, onList = {})
                    }
                }
            }
        }
    }
}
