package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.util.Map;

public class CheckpointMessage extends AbstractMessage {

    private final String stateDigest;
    private final Map<Long, Long> clientTimestamps;

    public CheckpointMessage(Long messageId, Long senderId, String stateDigest, Map<Long, Long> clientTimestamps, Long sequenceNumber) {
        super(messageId, senderId, SenderType.DRONE, sequenceNumber);
        this.stateDigest = stateDigest;
        this.clientTimestamps = Map.copyOf(clientTimestamps);
    }

    public String getStateDigest() {
        return stateDigest;
    }

    public Map<Long, Long> getClientTimestamps() {
        return clientTimestamps;
    }

    public boolean matches(CheckpointMessage other) {
        return getSequenceNumber().equals(other.getSequenceNumber())
                && stateDigest.equals(other.stateDigest)
                && clientTimestamps.equals(other.clientTimestamps);
    }
}
