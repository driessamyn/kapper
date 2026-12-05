package net.samyn.kapper.internal.automapper;

import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

public record TagRecord(List<String> labels, Optional<List<String>> alternateLabels) {
    public record LinkedTags(LinkedList<String> labels) {
    }

    public record WildcardPayload(Optional<?> payload) {
    }

    public static final class CustomList extends LinkedList<String> {
    }

    public record CustomTags(CustomList labels) {
    }
}
