package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals

/** The way to the folder shown, as the words under a page's title: which folders it names, and where each leads. */
class FolderCrumbsTest {
    @Test
    fun theWayStartsAtHomeOrAtTheTop() {
        assertEquals(
            listOf(FolderCrumb("~", "~/"), FolderCrumb("notes", "~/notes"), FolderCrumb("trips", "~/notes/trips")),
            folderCrumbs("~/notes/trips"),
        )
        assertEquals(
            listOf(FolderCrumb("/", "/"), FolderCrumb("srv", "/srv"), FolderCrumb("app", "/srv/app")),
            folderCrumbs("/srv/app/"),
        )
    }

    @Test
    fun theFirstFolderIsAWayOfOneWord() {
        assertEquals(listOf(FolderCrumb("~", "~/")), folderCrumbs("~"))
        assertEquals(listOf(FolderCrumb("/", "/")), folderCrumbs("/"))
    }

    @Test
    fun aPageThatKeepsToOneFolderStartsWithIt() {
        val trip = FolderCrumb("trip", "/srv/trip")
        assertEquals(listOf(trip, FolderCrumb("photos", "/srv/trip/photos")), folderCrumbs("/srv/trip/photos", root = "/srv/trip/"))
        assertEquals(listOf(trip), folderCrumbs("/srv/trip", root = "/srv/trip"))
    }

    @Test
    fun aFolderOutsideThatOneShowsItsWholeWay() {
        assertEquals(listOf("/", "etc", "app"), folderCrumbs("/etc/app", root = "/srv/trip").map { it.name })
    }
}
