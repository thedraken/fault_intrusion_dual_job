package org.uni.lu.devices;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.uni.lu.Network;
import org.uni.lu.SenderType;
import org.uni.lu.messages.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class Drone extends AbstractSender {

    private static final Logger log = LoggerFactory.getLogger(Drone.class);

    private final Behaviour behaviour;
    private final Set<AbstractMessage> messagesReceived;
    /**
     * The latest request timestamp t accepted from each client, keyed by client ID
     */
    private final Map<Long, Long> lastRequestTimestampPerClient;

    public Drone(Long id, Behaviour startingBehaviour, Network network) {
        super(id, SenderType.DRONE, network);
        this.messagesReceived = new HashSet<>();
        this.lastRequestTimestampPerClient = new HashMap<>();
        this.behaviour = startingBehaviour;
    }

    public void updateBehaviour(Behaviour.BehaviourType behaviourType) {
        this.behaviour.setBehaviourType(behaviourType);
    }

    public Set<AbstractMessage> getMessagesReceived() {
        return new HashSet<>(messagesReceived);
    }

    public Behaviour getBehaviour() {
        return behaviour;
    }

    @Override
    public void receive(AbstractMessage message) {
        log.debug("Message of type {} received by drone {}", message.getClass().getSimpleName(), this.getId());
        messagesReceived.add(message);
        switch (message) {
            case ClientRequestMessage m -> onClientRequest(m);
            case PrePrepareMessage m -> onPrePrepare(m);
            case PrepareMessage m -> onPrepare(m);
            case CommitMessage m -> onCommit(m);
            default ->
                    log.warn("Drone {} received unexpected message type {}", this.getId(), message.getClass().getSimpleName());
        }
    }

    private void onClientRequest(ClientRequestMessage request) {
        Long clientId = request.getSenderId();
        Long timestamp = request.getSequenceNumber();
        Long lastTimestamp = lastRequestTimestampPerClient.get(clientId);

        if (lastTimestamp != null && timestamp < lastTimestamp) {
            log.info("Drone {} ignoring request {} from client {}: timestamp {} is older than the latest {}",
                    this.getId(), request.getMessageId(), clientId, timestamp, lastTimestamp);
            return;
        }
        if (timestamp.equals(lastTimestamp)) {
            // TODO: retransmission, resend the cached reply for this client if the request was already executed
            log.info("Drone {} received retransmission of request {} from client {} (timestamp {})",
                    this.getId(), request.getMessageId(), clientId, timestamp);
            return;
        }

        lastRequestTimestampPerClient.put(clientId, timestamp);
        log.info("Drone {} processing request {} from client {} (timestamp {})",
                this.getId(), request.getMessageId(), clientId, timestamp);
        // TODO: primary assigns sequence number n and broadcasts a PrePrepareMessage
    }

    private void onPrePrepare(PrePrepareMessage prePrepare) {
        // TODO: validate view, primary, digest and slot, then broadcast a PrepareMessage
    }

    private void onPrepare(PrepareMessage prepare) {
        // TODO: once 2f matching prepares are collected, broadcast a CommitMessage
    }

    private void onCommit(CommitMessage commit) {
        // TODO: once 2f+1 matching commits are collected, execute in order and reply to the client
    }
}
