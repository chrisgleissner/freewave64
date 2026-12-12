package uk.gleissner.webstarter

import java.io.File

fun main(args: Array<String>) {
    val input = File(args.single())
    require(input.length() <= 16384)
    Sites.parse(input.readText())
    check(Sites.parse("# test\nExample = example.org/?q=a=b")[0][1] == "https://example.org/?q=a=b")
    check(Sites.parse("@News|★|Example = example.org")[0].contentEquals(
        arrayOf("Example", "https://example.org", "News", "★")
    ))
    for (bad in listOf("", "No separator", "X=file:///etc", "X=https://a@b.com", "X=javascript:alert(1)")) {
        check(runCatching { Sites.parse(bad) }.isFailure) { bad }
    }
    val shortcuts = arrayOf(arrayOf("Lemon64", "https://lemon64.com"), arrayOf("eBay UK", "https://ebay.co.uk"))
    check(VoiceQuery.shortcut("open Lemon sixty four", shortcuts) == "https://lemon64.com")
    check(VoiceQuery.shortcut("take me to e bay uk", shortcuts) == "https://ebay.co.uk")
    check(VoiceQuery.shortcut("lemon pie", shortcuts) == null)
    check(VoiceQuery.query("show me the menu for Chez Marie") == "Chez Marie restaurant menu")
    check(VoiceQuery.query("look up Commodore 64") == "Commodore 64")
    check(VoiceQuery.spokenAddress("example dot org") == "example.org")
    check(VideoLinks.id("https://youtu.be/aqz-KE-bpKQ") == "aqz-KE-bpKQ")
    check(VideoLinks.id("https://www.google.com/url?q=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3Daqz-KE-bpKQ") == "aqz-KE-bpKQ")
    check(VideoLinks.id("https://youtu.be.evil.example/aqz-KE-bpKQ") == null)
    check(VideoLinks.spokenSearch("find a video on how to fix a leaking tap") == "how to fix a leaking tap")
    check(VideoLinks.isAutoplay(VideoLinks.player("aqz-KE-bpKQ", true)))
}
