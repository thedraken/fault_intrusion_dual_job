package org.uni.lu.devices;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

final class Votes {

    private Votes() {
    }

    static Optional<Integer> agreedResult(Collection<Integer> results, long quorum) {
        Map<Integer, Long> counts = results.stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return counts.entrySet().stream()
                .filter(entry -> entry.getValue() >= quorum)
                .map(Map.Entry::getKey)
                .findFirst();
    }
}
