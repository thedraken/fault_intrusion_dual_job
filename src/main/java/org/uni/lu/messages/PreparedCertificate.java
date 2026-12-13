package org.uni.lu.messages;

import java.util.List;

public record PreparedCertificate(PrePrepareMessage prePrepare, List<PrepareMessage> prepares) {

    public PreparedCertificate {
        prepares = List.copyOf(prepares);
    }

    public long sequence() {
        return prePrepare.getSequenceNumber();
    }

    public long view() {
        return prePrepare.getViewId();
    }

    public String digest() {
        return prePrepare.getDigest();
    }
}
