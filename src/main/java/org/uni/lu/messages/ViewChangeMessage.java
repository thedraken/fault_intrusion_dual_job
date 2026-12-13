package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.util.List;

public class ViewChangeMessage extends AbstractMessage {

    private final Long newView;
    private final String stableDigest;
    private final List<CheckpointMessage> checkpointProof;
    private final List<PreparedCertificate> prepared;

    public ViewChangeMessage(Long messageId, Long senderId, Long newView, Long stableSequence, String stableDigest,
                             List<CheckpointMessage> checkpointProof, List<PreparedCertificate> prepared) {
        super(messageId, senderId, SenderType.DRONE, stableSequence);
        this.newView = newView;
        this.stableDigest = stableDigest;
        this.checkpointProof = List.copyOf(checkpointProof);
        this.prepared = List.copyOf(prepared);
    }

    public Long getNewView() {
        return newView;
    }

    public Long getStableSequence() {
        return getSequenceNumber();
    }

    public String getStableDigest() {
        return stableDigest;
    }

    public List<CheckpointMessage> getCheckpointProof() {
        return checkpointProof;
    }

    public List<PreparedCertificate> getPrepared() {
        return prepared;
    }
}
