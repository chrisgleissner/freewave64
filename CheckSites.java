package uk.gleissner.webstarter;
import java.nio.file.*;
class CheckSites {
    public static void main(String[] args) throws Exception {
        byte[] data = Files.readAllBytes(Paths.get(args[0]));
        if (data.length > 16384) throw new IllegalArgumentException("Maximum 16 KiB");
        Sites.parse(new String(data, "UTF-8"));
        assert Sites.parse("# test\nExample = example.org/?q=a=b")[0][1].equals("https://example.org/?q=a=b");
        String[] shortcut = Sites.parse("@News|★|Example = example.org")[0];
        assert shortcut[0].equals("Example") && shortcut[2].equals("News") && shortcut[3].equals("★");
        for (String bad : new String[]{"", "No separator", "X=file:///etc", "X=https://a@b.com", "X=javascript:alert(1)"}) {
            try { Sites.parse(bad); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) {}
        }
    }
}
