package uk.gleissner.webstarter

import java.io.File
import uk.gleissner.webstarter.shortcuts.Sites
import uk.gleissner.webstarter.video.VideoLinks
import uk.gleissner.webstarter.voice.VoiceQuery

fun main(args: Array<String>) {
    val input = File(args.single())
    require(input.length() <= 16384)
    checkThemes(Sites.parse(input.readText()))
    checkShortcuts()
    checkVoice()
    checkVideo()
    println("Shortcut, voice and video tests passed.")
}

private fun checkThemes(bundled: Array<Array<String>>) {
    for ((theme, sites) in bundled.groupBy { it[2] }) {
        val names = sites.map { it[0] }
        check(names == names.sortedBy(String::lowercase)) { "Sort the $theme shortcuts by name" }
    }
}

private fun checkShortcuts() {
    check(Sites.parse("# test\nExample = example.org/?q=a=b")[0][1] == "https://example.org/?q=a=b")
    check(Sites.parse("@News|★|Example = example.org")[0].contentEquals(
        arrayOf("Example", "https://example.org", "News", "★")
    ))
    check(Sites.parse("Example=http://example.org/path")[0][1] == "http://example.org/path")
    val full = (1..Sites.MAX).joinToString("\n") { "Site $it=example.org/$it" }
    check(Sites.parse(full).size == Sites.MAX)
    for (bad in listOf("", "No separator", "X=file:///etc", "X=https://a@b.com",
        "X=javascript:alert(1)", "@Category||=example.org", "$full\nToo many=example.org")) {
        check(runCatching { Sites.parse(bad) }.isFailure) { "Should reject: $bad" }
    }
}

private fun checkVoice() {
    val shortcuts = arrayOf(arrayOf("Lemon64", "https://lemon64.com"), arrayOf("eBay UK", "https://ebay.co.uk"))
    check(VoiceQuery.shortcut("open Lemon sixty four", shortcuts) == "https://lemon64.com")
    check(VoiceQuery.shortcut("Lemon six four", shortcuts) == "https://lemon64.com")
    check(VoiceQuery.shortcut("take me to e bay uk", shortcuts) == "https://ebay.co.uk")
    check(VoiceQuery.shortcut("lemon pie", shortcuts) == null)
    check(VoiceQuery.query("show me the menu for Chez Marie") == "Chez Marie restaurant menu")
    check(VoiceQuery.query("look up Commodore 64") == "Commodore 64")
    check(VoiceQuery.spokenAddress("example dot org") == "example.org")
    check(VoiceQuery.spokenAddress("example punkt org") == "example.org")
    check(VoiceQuery.wakeCommand("Free wave, open Lemon64") == "open Lemon64")
    check(VoiceQuery.wakeCommand("freewave stop listening") == "stop listening")
    check(VoiceQuery.wakeCommand("open Lemon64") == null)
}

private fun checkVideo() {
    val id = "aqz-KE-bpKQ"
    check(VideoLinks.id("https://youtu.be/$id") == id)
    check(VideoLinks.id("https://www.youtube.com/shorts/$id") == id)
    check(VideoLinks.id("https://www.google.com/url?q=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3D$id") == id)
    for (bad in listOf("https://youtu.be.evil.example/$id", "https://youtu.be/too-short",
        "https://user@youtu.be/$id", "file:///watch?v=$id", "https://www.youtube.com/channel/$id")) {
        check(VideoLinks.id(bad) == null) { "Should reject: $bad" }
    }
    check(VideoLinks.spokenSearch("find a video on how to fix a leaking tap") == "how to fix a leaking tap")
    check(VideoLinks.spokenSearch("menu for Chez Marie") == null)
    for (phrase in listOf("search YouTube for fast car", "search on you tube for fast car",
        "youtube fast car", "find fast car on YouTube", "search for fast car on you tube",
        "find videos of fast car on youtube")) {
        check(VideoLinks.spokenSearch(phrase) == "fast car") { "Should search videos: $phrase" }
    }
    check(VideoLinks.playQuery("play fast car on youtube") == "fast car")
    for (phrase in listOf("open youtube", "youtube", "search for youtube")) {
        check(VideoLinks.spokenSearch(phrase) == null) { "Should not search videos: $phrase" }
    }
    check(VideoLinks.search("fix a tap").contains("site%3Ayoutube.com%2Fwatch+fix+a+tap"))
    check(VideoLinks.playQuery("play Tracy Chapman Fast Car") == "Tracy Chapman Fast Car")
    check(VideoLinks.playQuery("show weather") == null)
    check(VideoLinks.isPlayerPage(VideoLinks.player(id)))
    val songs = listOf("https://youtu.be/$id" to "Big Buck Bunny",
        "https://youtu.be/A8K5YkKfloo" to "Tracy Chapman - Fast Car (Official Music Video)")
    check(VideoLinks.bestMatch("tracey chapman fast car", songs) == "A8K5YkKfloo")
    check(VideoLinks.bestMatch("Mozart requiem", songs) == null)
    check(VideoLinks.bestMatch(null, songs) == id)
    check(!VideoLinks.isSearchPage("https://www.google.com/search?q=weather"))
    check(VideoLinks.isSearchPage(VideoLinks.search("cats")))
    check(VideoLinks.isPlayFirst("play the first result"))
    check(!VideoLinks.isPlayFirst("play the next result"))
    check(VideoLinks.isAutoplay(VideoLinks.player(id, autoplay = true)))
    check(!VideoLinks.isAutoplay(VideoLinks.player(id)))
    check(!VideoLinks.isAutoplay("https://other.example/watch.html?v=$id&play=1"))
}
