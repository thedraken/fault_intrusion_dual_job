package org.uni.lu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

public class Cluster {

    private static final Logger log = LoggerFactory.getLogger(Cluster.class);

    private final String name;
    private final long faultsTolerated;
    private final List<Long> memberIds;
    private Cluster upstream;
    private Cluster downstream;

    public Cluster(String name, long faultsTolerated, List<Long> memberIds) {
        if (memberIds.size() < 3 * faultsTolerated + 1) {
            String message = String.format("%s needs at least %d members to tolerate %d faults", name, 3 * faultsTolerated + 1, faultsTolerated);
            log.error(message);
            throw new IllegalArgumentException(message);
        }
        this.name = name;
        this.faultsTolerated = faultsTolerated;
        this.memberIds = List.copyOf(memberIds);
    }

    public static Cluster withMinimumSize(String name, long faultsTolerated, long firstId) {
        List<Long> ids = LongStream.range(firstId, firstId + 3 * faultsTolerated + 1).boxed().toList();
        return new Cluster(name, faultsTolerated, ids);
    }

    public void linkDownstream(Cluster next) {
        this.downstream = next;
        next.upstream = this;
    }

    public String getName() {
        return name;
    }

    public long getFaultsTolerated() {
        return faultsTolerated;
    }

    public List<Long> getMemberIds() {
        return memberIds;
    }

    public int size() {
        return memberIds.size();
    }

    public boolean contains(Long id) {
        return memberIds.contains(id);
    }

    public Long primaryFor(long view) {
        return memberIds.get((int) Math.floorMod(view, (long) memberIds.size()));
    }

    public long agreementQuorum() {
        return (memberIds.size() + faultsTolerated) / 2 + 1;
    }

    public long prepareQuorum() {
        return agreementQuorum() - 1;
    }

    public long trustQuorum() {
        return faultsTolerated + 1;
    }

    public Optional<Cluster> getUpstream() {
        return Optional.ofNullable(upstream);
    }

    public Optional<Cluster> getDownstream() {
        return Optional.ofNullable(downstream);
    }

    public boolean isEntry() {
        return upstream == null;
    }

    @Override
    public String toString() {
        return name;
    }
}
