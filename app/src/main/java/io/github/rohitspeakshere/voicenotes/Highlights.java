package io.github.rohitspeakshere.voicenotes;

import java.util.*;
import java.util.regex.*;

/** Surface exact sentences. No generated names, decisions or invented deadlines. */
final class Highlights {
    private static final Pattern NEXT =
            Pattern.compile(
                    "(?i)\\b(will|we['’]ll|I['’]ll|need to|needs to|let['’]s|follow up|remember"
                        + " to|action"
                        + " item|please)\\b|^(?i:ask|send|book|schedule|call|remind|move|check|confirm|email|review|prepare)\\b");
    private static final Pattern DECISION =
            Pattern.compile(
                    "(?i)\\b(agreed|decided|approved|confirmed|cancelled|canceled|rescheduled|postponed|settled"
                        + " on)\\b");
    private static final Pattern SPLIT = Pattern.compile("(?<=[.!?])\\s+|[\\r\\n]+");
    final List<String> decisions = new ArrayList<>(), next = new ArrayList<>();
    final String title;

    Highlights(String content) {
        String first = "";
        Set<String> seen = new HashSet<>();
        for (String line : SPLIT.split(content.trim())) {
            String s = line.trim();
            if (s.length() < 3) continue;
            if (first.isEmpty()) first = s;
            if (s.length() > 280 || s.endsWith("?")) continue;
            // Collapse stuttered letters for deduplication only. Never rewrite the quotation.
            String key =
                    s.toLowerCase(Locale.ROOT)
                            .replaceFirst("[.!]+$", "")
                            .replaceAll("([a-z])\\1{2,}", "$1$1");
            if (!seen.add(key)) continue;
            if (DECISION.matcher(s).find()
                    && !s.toLowerCase(Locale.ROOT)
                            .matches(".*\\b(not|never|haven[’']t|didn[’']t)\\b.*")) {
                if (decisions.size() < 3 && !decisions.contains(s)) decisions.add(s);
            } else if (NEXT.matcher(s).find() && next.size() < 5 && !next.contains(s)) next.add(s);
        }
        String subject = decisions.isEmpty() ? first : decisions.get(0);
        if (subject.length() > 68)
            subject = subject.substring(0, 65).replaceFirst("\\s+\\S*$", "") + "…";
        title = subject.replaceFirst("[.]$", "");
    }

    String excerpt() {
        List<String> all = new ArrayList<>(decisions);
        all.addAll(next);
        return String.join("\n\n", all);
    }
}
