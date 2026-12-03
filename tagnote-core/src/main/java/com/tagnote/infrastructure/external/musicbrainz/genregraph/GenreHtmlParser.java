package com.tagnote.infrastructure.external.musicbrainz.genregraph;

import com.tagnote.application.genregraph.GenreGraphSource.Listing;
import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreRelationNormalizer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GenreHtmlParser {
    private static final Pattern GENRE = Pattern.compile("/genre/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})");
    private final GenreRelationNormalizer normalizer = new GenreRelationNormalizer();

    public Listing list(String html) throws IOException {
        Document document = Jsoup.parse(html);
        rejectVerificationPage(document);
        Element heading = document.selectFirst("#content > h1");
        if (heading == null || !heading.text().equals("Genre list")) { throw new IOException("Genre list DOM missing"); }
        Map<UUID, Node> nodes = new LinkedHashMap<>();
        List<Diagnostic> diagnostics = new ArrayList<>();
        for (Element link : document.select("#content > ul > li > a")) {
            Node node = node(link, diagnostics);
            if (node != null) { nodes.putIfAbsent(node.mbid(), node); }
        }
        if (nodes.isEmpty()) { throw new IOException("Genre list contains no valid nodes"); }
        return new Listing(List.copyOf(nodes.values()), diagnostics);
    }

    public Page detail(UUID expected, String html, Instant collectedAt) throws IOException {
        Document document = Jsoup.parse(html);
        rejectVerificationPage(document);
        List<Diagnostic> diagnostics = new ArrayList<>();
        Element title = document.selectFirst("#content .genreheader h1 > a");
        Node current = title == null ? null : node(title, diagnostics);
        if (current == null || !current.mbid().equals(expected)) { throw new IOException("Genre header identity mismatch"); }
        Element heading = document.selectFirst("#content > h2.relationships");
        if (heading == null) { throw new IOException("Relationships DOM missing; cannot assume empty graph"); }
        List<Node> references = new ArrayList<>();
        List<Relation> relations = new ArrayList<>();
        Element sibling = heading.nextElementSibling();
        boolean recognizedBody = false;
        while (sibling != null && !sibling.tagName().equals("h2")) {
            if (sibling.tagName().equals("table") && sibling.hasClass("details")) {
                recognizedBody = true;
                for (Element row : sibling.select("tr")) {
                    Element label = row.selectFirst("th");
                    List<Element> links = row.select("td a[href^=/genre/]");
                    if (links.isEmpty()) {
                        if (!row.select(".genrelink").isEmpty() || (label != null
                                && normalizer.normalize(expected, expected, label.text()).isPresent())) {
                            diagnostics.add(new Diagnostic("MISSING_GENRE_LINK", row.text()));
                        }
                        continue;
                    }
                    String rawLabel = label == null ? "" : label.text();
                    for (Element link : links) {
                        Node target = node(link, diagnostics);
                        if (target == null) { continue; }
                        references.add(target);
                        Optional<Edge> edge = normalizer.normalize(expected, target.mbid(), rawLabel);
                        if (edge.isPresent()) {
                            relations.add(new Relation(edge.get(), new Evidence(expected, current.url(), rawLabel, collectedAt)));
                        } else { diagnostics.add(new Diagnostic("UNKNOWN_RELATION", rawLabel + " -> " + target.mbid())); }
                    }
                }
            } else if (sibling.tagName().equals("p") && sibling.text().equals("This genre has no relationships.")) {
                recognizedBody = true;
            }
            sibling = sibling.nextElementSibling();
        }
        if (!recognizedBody) { throw new IOException("Relationships body missing"); }
        return new Page(current, references, relations, diagnostics, collectedAt);
    }

    private Node node(Element link, List<Diagnostic> diagnostics) {
        Matcher match = GENRE.matcher(link.attr("href"));
        if (!match.matches() || link.text().isBlank()) {
            diagnostics.add(new Diagnostic("INVALID_GENRE_LINK", link.outerHtml()));
            return null;
        }
        return new Node(UUID.fromString(match.group(1)), link.text());
    }

    private void rejectVerificationPage(Document document) throws IOException {
        if (document.title().equalsIgnoreCase("Verifying your browser")) {
            throw new IOException("MusicBrainz returned a browser verification page instead of genre HTML; collection stopped without a complete export");
        }
    }
}
