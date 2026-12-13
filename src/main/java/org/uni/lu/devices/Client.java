package org.uni.lu.devices;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.uni.lu.*;
import org.uni.lu.messages.AbstractMessage;
import org.uni.lu.messages.ClientRequestMessage;
import org.uni.lu.messages.ReplyMessage;

import java.util.*;

public class Client extends AbstractSender {

    private static final Logger log = LoggerFactory.getLogger(Client.class);

    private final Cluster entryCluster;
    private final Timeouts timeouts;
    private final Deque<DualFunction> queued = new ArrayDeque<>();
    private final List<CompletedRequest> completed = new ArrayList<>();
    private final Map<Long, ReplyMessage> replies = new HashMap<>();
    private ClientRequestMessage current;
    private long deadline = Long.MAX_VALUE;
    private long knownView = 0;

    public Client(Long id, Network network, Cluster entryCluster, Timeouts timeouts) {
        super(id, SenderType.CLIENT, network);
        this.entryCluster = entryCluster;
        this.timeouts = timeouts;
    }

    public void submit(DualFunction function) {
        queued.add(function);
        if (current == null) {
            sendNext();
        }
    }

    public boolean isFinished() {
        return current == null && queued.isEmpty();
    }

    public List<CompletedRequest> getCompleted() {
        return List.copyOf(completed);
    }

    @Override
    public void receive(AbstractMessage message) {
        if (!(message instanceof ReplyMessage reply)) {
            log.warn("Client {} received unexpected message type {}", getId(), message.getClass().getSimpleName());
            return;
        }
        if (current == null
                || !getId().equals(reply.getClientId())
                || !current.getTimestamp().equals(reply.getSequenceNumber())
                || !entryCluster.contains(reply.getSenderId())) {
            return;
        }

        replies.put(reply.getSenderId(), reply);
        Optional<Integer> agreed = Votes.agreedResult(replies.values().stream().map(ReplyMessage::getResult).toList(),
                entryCluster.trustQuorum());
        agreed.ifPresent(this::accept);
    }

    @Override
    public void tick(long round) {
        if (current != null && round >= deadline) {
            log.warn("Client {} timed out waiting for request t={}, broadcasting it to every drone in {}",
                    getId(), current.getTimestamp(), entryCluster);
            deadline = round + timeouts.client();
            broadcast(entryCluster, current);
        }
    }

    private void accept(int result) {
        long round = getNetwork().getRound();
        knownView = replies.values().stream()
                .filter(reply -> reply.getResult() == result)
                .mapToLong(ReplyMessage::getViewId)
                .max()
                .orElse(knownView);
        CompletedRequest done = new CompletedRequest(current.getFunction(), current.getTimestamp(), result, round);
        completed.add(done);
        log.info("Client {} accepted result {} for request t={} at round {}: {} for {}",
                getId(), result, current.getTimestamp(), round, done.isCorrect() ? "correct" : "WRONG", current.getFunction());
        current = null;
        replies.clear();
        deadline = Long.MAX_VALUE;
        sendNext();
    }

    private void sendNext() {
        DualFunction function = queued.poll();
        if (function == null) {
            return;
        }
        current = new ClientRequestMessage(getNextMessageId(), getId(), function, incrementSequenceNumber());
        deadline = getNetwork().getRound() + timeouts.client();
        Long primaryId = entryCluster.primaryFor(knownView);
        log.info("Client {} sending request t={} {} to {} primary {}", getId(), current.getTimestamp(), function, entryCluster, primaryId);
        getNetwork().getDevice(SenderType.DRONE, primaryId).ifPresent(primary -> send(primary, current));
    }
}
