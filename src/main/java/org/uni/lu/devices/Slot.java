package org.uni.lu.devices;

import org.uni.lu.messages.CommitMessage;
import org.uni.lu.messages.PrePrepareMessage;
import org.uni.lu.messages.PrepareMessage;
import org.uni.lu.messages.PreparedCertificate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class Slot {

    private final long sequence;
    private final Map<Long, PrepareMessage> prepares = new HashMap<>();
    private final Map<Long, CommitMessage> commits = new HashMap<>();
    private PrePrepareMessage prePrepare;
    private PreparedCertificate certificate;
    private boolean prepared;
    private boolean committed;

    Slot(long sequence) {
        this.sequence = sequence;
    }

    long getSequence() {
        return sequence;
    }

    PrePrepareMessage getPrePrepare() {
        return prePrepare;
    }

    void acceptPrePrepare(PrePrepareMessage prePrepare) {
        this.prePrepare = prePrepare;
        this.prepared = false;
        this.committed = false;
    }

    void addPrepare(PrepareMessage prepare) {
        prepares.put(prepare.getSenderId(), prepare);
    }

    void addCommit(CommitMessage commit) {
        commits.put(commit.getSenderId(), commit);
    }

    List<PrepareMessage> getPrepares() {
        return new ArrayList<>(prepares.values());
    }

    List<CommitMessage> getCommits() {
        return new ArrayList<>(commits.values());
    }

    PreparedCertificate getCertificate() {
        return certificate;
    }

    boolean isPrepared() {
        return prepared;
    }

    void markPrepared(PreparedCertificate certificate) {
        this.certificate = certificate;
        this.prepared = true;
    }

    boolean isCommitted() {
        return committed;
    }

    void markCommitted() {
        this.committed = true;
    }
}
