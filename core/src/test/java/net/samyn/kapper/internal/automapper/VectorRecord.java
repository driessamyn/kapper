package net.samyn.kapper.internal.automapper;

import java.time.OffsetTime;
import java.util.List;
import java.util.Optional;

public record VectorRecord(Optional<List<Float>> embedding, Optional<OffsetTime> offset) {
}
