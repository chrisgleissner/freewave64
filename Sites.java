package uk.gleissner.webstarter;

import java.net.URI;
import java.util.ArrayList;

final class Sites {
    static String[][] parse(String text) {
        ArrayList<String[]> rows = new ArrayList<>();
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split("=", 2);
            if (parts.length != 2 || parts[0].trim().isEmpty()) throw new IllegalArgumentException();
            String url = parts[1].trim();
            if (!url.contains("://")) url = "https://" + url;
            URI uri = URI.create(url);
            if (uri.getHost() == null || uri.getUserInfo() != null ||
                !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())))
                throw new IllegalArgumentException();
            String label = parts[0].trim();
            String category = "", icon = "";
            if (label.startsWith("@") && label.chars().filter(c -> c == '|').count() == 2) {
                String[] fields = label.substring(1).split("\\|", -1);
                category = fields[0].trim();
                icon = fields[1].trim();
                label = fields[2].trim();
                if (label.isEmpty()) throw new IllegalArgumentException();
            }
            rows.add(new String[]{label, url, category, icon});
        }
        if (rows.isEmpty() || rows.size() > 64) throw new IllegalArgumentException();
        return rows.toArray(new String[0][]);
    }
}
