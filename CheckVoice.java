package uk.gleissner.webstarter;

final class CheckVoice {
    public static void main(String[] args) {
        String[][] shortcuts = {{"Lemon64", "https://lemon64.com"}, {"eBay UK", "https://ebay.co.uk"}};
        assert "https://lemon64.com".equals(VoiceQuery.shortcut("open Lemon sixty four", shortcuts));
        assert "https://ebay.co.uk".equals(VoiceQuery.shortcut("take me to e bay uk", shortcuts));
        assert VoiceQuery.shortcut("lemon pie", shortcuts) == null;
        assert "Chez Marie restaurant menu".equals(VoiceQuery.query("show me the menu for Chez Marie"));
        assert "Commodore 64".equals(VoiceQuery.query("look up Commodore 64"));
        assert "example.org".equals(VoiceQuery.spokenAddress("example dot org"));
    }
}
