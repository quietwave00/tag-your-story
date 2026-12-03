package com.tagnote.infrastructure.external.musicbrainz.genregraph;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Conservatively combines wildcard and matching product groups; never weakens either. */
final class GenreRobotsPolicy {
    private record Rule(String path, boolean allow) { }
    private record Group(List<String> agents, List<Rule> rules, long delay) { }
    private final List<Group> groups;
    private GenreRobotsPolicy(List<Group> groups) { this.groups = List.copyOf(groups); }

    static GenreRobotsPolicy parse(String text) throws IOException {
        List<Group> groups = new ArrayList<>();
        List<String> agents = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
        long delay = 2000;
        boolean directives = false;
        for (String line : text.split("\\R")) {
            String clean = line.split("#", 2)[0].strip();
            String[] parts = clean.split(":", 2);
            if (parts.length != 2) { continue; }
            String key = parts[0].strip().toLowerCase(Locale.ROOT);
            String value = parts[1].strip();
            if (key.equals("user-agent")) {
                if (directives) {
                    groups.add(new Group(List.copyOf(agents), List.copyOf(rules), delay));
                    agents.clear(); rules.clear(); delay = 2000; directives = false;
                }
                agents.add(value.toLowerCase(Locale.ROOT));
            } else if (!agents.isEmpty()) {
                directives = true;
                if ((key.equals("allow") || key.equals("disallow")) && !value.isEmpty()) {
                    rules.add(new Rule(value, key.equals("allow")));
                } else if (key.equals("crawl-delay")) {
                    try {
                        double seconds = Double.parseDouble(value);
                        if (!Double.isFinite(seconds) || seconds < 0 || seconds > 60) {
                            throw new NumberFormatException();
                        }
                        delay = Math.max(2000, (long) Math.ceil(seconds * 1000));
                    } catch (NumberFormatException exception) { throw new IOException("Unsupported crawl-delay: " + value); }
                }
            }
        }
        if (!agents.isEmpty()) { groups.add(new Group(List.copyOf(agents), List.copyOf(rules), delay)); }
        List<Group> applicable = groups.stream().filter(group -> group.agents().stream()
                .anyMatch(agent -> agent.equals("*") || "tagnotegenregraph".contains(agent))).toList();
        if (applicable.isEmpty()) { throw new IOException("No recognized robots group; review required"); }
        return new GenreRobotsPolicy(applicable);
    }

    long delayMillis() { return groups.stream().mapToLong(Group::delay).max().orElse(2000); }

    boolean allowed(String path) {
        for (Group group : groups) {
            int longest = -1;
            boolean allow = true;
            for (Rule rule : group.rules()) {
                String pattern = rule.path();
                boolean end = pattern.endsWith("$");
                if (end) { pattern = pattern.substring(0, pattern.length() - 1); }
                String regex = "^" + String.join(".*", java.util.Arrays.stream(pattern.split("\\*", -1))
                        .map(Pattern::quote).toList()) + (end ? "$" : ".*");
                if (path.matches(regex) && pattern.length() >= longest) {
                    allow = pattern.length() == longest ? allow || rule.allow() : rule.allow();
                    longest = pattern.length();
                }
            }
            if (!allow) { return false; }
        }
        return true;
    }
}
