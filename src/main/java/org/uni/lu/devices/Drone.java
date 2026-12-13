package org.uni.lu.devices;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.uni.lu.*;
import org.uni.lu.messages.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.LongSupplier;

public class Drone extends AbstractSender {

    private static final Logger log = LoggerFactory.getLogger(Drone.class);
    private static final String GENESIS_STATE = "GENESIS";
    private static final long LOG_WINDOW = 1000;

    private final Behaviour behaviour;
    private final Cluster cluster;
    private final Timeouts timeouts;
    private final Set<AbstractMessage> messagesReceived = new HashSet<>();
    private final TreeMap<Long, Slot> slots = new TreeMap<>();
    private final Map<String, Long> assignedSequences = new HashMap<>();
    private final Map<String, PendingRequest> pendingRequests = new LinkedHashMap<>();
    private final Map<Long, Map<Long, CheckpointMessage>> checkpointVotes = new HashMap<>();
    private final Map<Long, String> executionNotes = new HashMap<>();
    private final Map<Long, Map<Long, ViewChangeMessage>> viewChangeVotes = new HashMap<>();
    private final Set<Long> newViewsAnnounced = new HashSet<>();
    private final Map<Long, Long> lastExecutedTimestampPerClient = new HashMap<>();
    private final Map<Long, ReplyMessage> lastReplyPerClient = new HashMap<>();
    private final Map<String, Map<Long, ForwardedRequestMessage>> forwardsReceived = new HashMap<>();
    private final Map<RequestKey, DownstreamWait> awaitingDownstream = new HashMap<>();

    private long view = 0;
    private long targetView = 0;
    private boolean viewChanging = false;
    private long viewChangeDeadline = Long.MAX_VALUE;
    private long nextSequence = 0;
    private long lastExecuted = 0;
    private String stateDigest = GENESIS_STATE;
    private long stableSequence = 0;
    private String stableDigest = GENESIS_STATE;
    private List<CheckpointMessage> stableProof = List.of();

    public Drone(Long id, Behaviour startingBehaviour, Network network, Cluster cluster, Timeouts timeouts) {
        super(id, SenderType.DRONE, network);
        if (!cluster.contains(id)) {
            String message = String.format("Drone %d is not a member of %s", id, cluster);
            log.error(message);
            throw new IllegalArgumentException(message);
        }
        this.behaviour = startingBehaviour;
        this.cluster = cluster;
        this.timeouts = timeouts;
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

    private static String shortDigest(String digest) {
        return digest.length() > 12 ? digest.substring(0, 12) : digest;
    }

    public Cluster getCluster() {
        return cluster;
    }

    public long getView() {
        return view;
    }

    public boolean isViewChanging() {
        return viewChanging;
    }

    public long getLastExecuted() {
        return lastExecuted;
    }

    public long getStableSequence() {
        return stableSequence;
    }

    public String getStateDigest() {
        return stateDigest;
    }

    @Override
    public void receive(AbstractMessage message) {
        log.debug("Message of type {} received by {} drone {}", message.getClass().getSimpleName(), cluster, this.getId());
        messagesReceived.add(message);
        switch (message) {
            case ClientRequestMessage m -> onClientRequest(m);
            case ForwardedRequestMessage m -> onForwardedRequest(m);
            case PrePrepareMessage m -> onPrePrepare(m);
            case PrepareMessage m -> onPrepare(m);
            case CommitMessage m -> onCommit(m);
            case CheckpointMessage m -> onCheckpoint(m);
            case ViewChangeMessage m -> onViewChange(m);
            case NewViewMessage m -> onNewView(m);
            case ReplyMessage m -> onDownstreamReply(m);
            default -> log.warn("{} received unexpected message type {}", label(), message.getClass().getSimpleName());
        }
    }

    @Override
    public void tick(long round) {
        if (viewChanging) {
            if (round >= viewChangeDeadline) {
                log.warn("{} timed out waiting for view {} to start", label(), targetView);
                startViewChange(targetView + 1);
            }
        } else if (!isPrimary() && pendingRequests.values().stream().anyMatch(pending -> round >= pending.deadline)) {
            log.warn("{} timed out waiting for a request to execute in view {}", label(), view);
            startViewChange(view + 1);
        }

        cluster.getDownstream().ifPresent(downstream -> awaitingDownstream.values().forEach(wait -> {
            if (round >= wait.deadline) {
                wait.deadline = round + timeouts.downstream();
                log.warn("{} has no agreed result from {} for client {} t={}, sending F2 again",
                        label(), downstream, wait.forwarded.getClientId(), wait.forwarded.getTimestamp());
                broadcast(downstream, wait.forwarded);
            }
        }));
    }

    private void onClientRequest(ClientRequestMessage request) {
        if (!cluster.isEntry()) {
            log.warn("{} ignoring client request, only the entry cluster accepts them", label());
            return;
        }
        if (alreadyExecuted(request)) {
            resendCachedReply(request, () -> sendToClient(request.getClientId(), lastReplyPerClient.get(request.getClientId())));
            return;
        }

        log.info("{} received request t={} from client {}", label(), request.getTimestamp(), request.getClientId());
        acceptRequest(request, List.of());
        if (!isPrimary()) {
            sendToDrone(cluster.primaryFor(view), request);
        }
    }

    private void onForwardedRequest(ForwardedRequestMessage forwarded) {
        Optional<Cluster> upstream = cluster.getUpstream();
        if (upstream.isEmpty() || !upstream.get().contains(forwarded.getSenderId())) {
            log.warn("{} ignoring forwarded request from drone {} outside its upstream cluster", label(), forwarded.getSenderId());
            return;
        }
        if (alreadyExecuted(forwarded)) {
            resendCachedReply(forwarded, () -> sendToDrone(forwarded.getSenderId(), lastReplyPerClient.get(forwarded.getClientId())));
            return;
        }

        Map<Long, ForwardedRequestMessage> copies = forwardsReceived.computeIfAbsent(forwarded.digest(), k -> new LinkedHashMap<>());
        copies.putIfAbsent(forwarded.getSenderId(), forwarded);
        if (copies.size() >= upstream.get().trustQuorum()) {
            if (!pendingRequests.containsKey(forwarded.digest())) {
                log.info("{} has {} matching copies of F2 {} for client {} t={} from {}",
                        label(), copies.size(), forwarded.getFunction().canonical(), forwarded.getClientId(),
                        forwarded.getTimestamp(), upstream.get());
            }
            acceptRequest(forwarded, List.copyOf(copies.values()));
        }
    }

    private void acceptRequest(AbstractRequestMessage request, List<ForwardedRequestMessage> proof) {
        PendingRequest pending = pendingRequests.computeIfAbsent(request.digest(),
                k -> new PendingRequest(request, proof, now() + timeouts.request()));
        if (isPrimary() && !viewChanging) {
            assignSequence(pending);
        }
    }

    private void assignSequence(PendingRequest pending) {
        String digest = pending.request.digest();
        if (assignedSequences.containsKey(digest) || alreadyExecuted(pending.request)) {
            return;
        }
        long sequence = nextSequence + 1;
        if (sequence > stableSequence + LOG_WINDOW) {
            log.warn("{} cannot assign sequence {} outside the log window", label(), sequence);
            return;
        }
        nextSequence = sequence;
        assignedSequences.put(digest, sequence);
        log.info("{} (primary, view {}) assigning sequence {} to client {} t={}",
                label(), view, sequence, pending.request.getClientId(), pending.request.getTimestamp());
        broadcast(cluster, new PrePrepareMessage(getNextMessageId(), getId(), SenderType.DRONE, view, digest,
                pending.request, pending.proof, sequence));
    }

    private void onPrePrepare(PrePrepareMessage prePrepare) {
        if (!cluster.contains(prePrepare.getSenderId()) || viewChanging || prePrepare.getViewId() != view) {
            return;
        }
        if (!prePrepare.getSenderId().equals(cluster.primaryFor(view))) {
            log.warn("{} rejecting pre-prepare from drone {}, which is not the primary of view {}", label(), prePrepare.getSenderId(), view);
            return;
        }
        acceptPrePrepare(prePrepare);
    }

    private void acceptPrePrepare(PrePrepareMessage prePrepare) {
        long sequence = prePrepare.getSequenceNumber();
        if (outWindow(sequence)) {
            return;
        }
        if (isNotWellFormed(prePrepare)) {
            log.warn("{} rejecting malformed pre-prepare for sequence {}", label(), sequence);
            return;
        }

        Slot slot = slots.computeIfAbsent(sequence, Slot::new);
        PrePrepareMessage existing = slot.getPrePrepare();
        if (existing != null && existing.getViewId().equals(prePrepare.getViewId())) {
            if (!existing.getDigest().equals(prePrepare.getDigest())) {
                log.warn("{} received a conflicting pre-prepare for sequence {} in view {}", label(), sequence, view);
            }
            return;
        }

        slot.acceptPrePrepare(prePrepare);
        if (!prePrepare.isNullRequest() && !alreadyExecuted(prePrepare.getRequestMessage())) {
            pendingRequests.putIfAbsent(prePrepare.getDigest(),
                    new PendingRequest(prePrepare.getRequestMessage(), prePrepare.getProof(), now() + timeouts.request()));
        }
        if (!isPrimary()) {
            broadcast(cluster, new PrepareMessage(getNextMessageId(), getId(), SenderType.DRONE, view, prePrepare.getDigest(), getId(), sequence));
        }
        evaluate(slot);
    }

    private void onPrepare(PrepareMessage prepare) {
        if (!cluster.contains(prepare.getSenderId()) || outWindow(prepare.getSequenceNumber())) {
            return;
        }
        Slot slot = slots.computeIfAbsent(prepare.getSequenceNumber(), Slot::new);
        slot.addPrepare(prepare);
        evaluate(slot);
    }

    private void onCommit(CommitMessage commit) {
        if (!cluster.contains(commit.getSenderId()) || outWindow(commit.getSequenceNumber())) {
            return;
        }
        Slot slot = slots.computeIfAbsent(commit.getSequenceNumber(), Slot::new);
        slot.addCommit(commit);
        evaluate(slot);
    }

    private void evaluate(Slot slot) {
        PrePrepareMessage prePrepare = slot.getPrePrepare();
        if (prePrepare == null || viewChanging || prePrepare.getViewId() != view) {
            return;
        }

        if (!slot.isPrepared()) {
            Long primary = cluster.primaryFor(prePrepare.getViewId());
            List<PrepareMessage> matching = slot.getPrepares().stream()
                    .filter(prepare -> !prepare.getSenderId().equals(primary))
                    .filter(prepare -> prepare.getViewId().equals(prePrepare.getViewId()))
                    .filter(prepare -> prepare.getDigest().equals(prePrepare.getDigest()))
                    .toList();
            if (matching.size() >= cluster.prepareQuorum()) {
                slot.markPrepared(new PreparedCertificate(prePrepare, matching));
                log.debug("{} prepared sequence {} in view {}", label(), slot.getSequence(), view);
                broadcast(cluster, new CommitMessage(getNextMessageId(), getId(), SenderType.DRONE, view, prePrepare.getDigest(), getId(), slot.getSequence()));
            }
        }

        if (slot.isPrepared() && !slot.isCommitted()) {
            long commits = slot.getCommits().stream()
                    .filter(commit -> commit.getViewId().equals(prePrepare.getViewId()))
                    .filter(commit -> commit.getDigest().equals(prePrepare.getDigest()))
                    .count();
            if (commits >= cluster.agreementQuorum()) {
                slot.markCommitted();
                log.debug("{} committed sequence {} in view {}", label(), slot.getSequence(), view);
                executeReady();
            }
        }
    }

    private void executeReady() {
        Slot next = slots.get(lastExecuted + 1);
        while (next != null && next.isCommitted()) {
            execute(next);
            next = slots.get(lastExecuted + 1);
        }
    }

    private void execute(Slot slot) {
        PrePrepareMessage prePrepare = slot.getPrePrepare();
        long sequence = slot.getSequence();
        String outcome;
        String note;
        if (prePrepare.isNullRequest()) {
            outcome = "NULL";
            note = "null request";
        } else {
            AbstractRequestMessage request = prePrepare.getRequestMessage();
            pendingRequests.remove(prePrepare.getDigest());
            if (alreadyExecuted(request)) {
                outcome = "DUPLICATE";
                note = "duplicate of client " + request.getClientId() + " t=" + request.getTimestamp();
            } else {
                lastExecutedTimestampPerClient.put(request.getClientId(), request.getTimestamp());
                outcome = switch (request) {
                    case ClientRequestMessage m -> executeFirstStage(m);
                    case ForwardedRequestMessage m -> executeSecondStage(m);
                    default -> {
                        String message = String.format("Unknown request type %s", request.getClass().getSimpleName());
                        log.error(message);
                        throw new IllegalStateException(message);
                    }
                };
                note = (cluster.isEntry() ? "agreed F1 and F2" : "agreed F2 can be worked on")
                        + " for client " + request.getClientId() + " t=" + request.getTimestamp();
            }
        }

        lastExecuted = sequence;
        stateDigest = DigestMessageFunction.sha256Hex((stateDigest + "|" + sequence + "|" + prePrepare.getDigest() + "|" + outcome)
                .getBytes(StandardCharsets.UTF_8));
        executionNotes.put(sequence, note);
        broadcast(cluster, new CheckpointMessage(getNextMessageId(), getId(), stateDigest, lastExecutedTimestampPerClient, sequence));
    }

    private String executeFirstStage(ClientRequestMessage request) {
        Cluster downstream = cluster.getDownstream()
                .orElseThrow(() -> {
                    String message = String.format("%s has no downstream cluster to send F2 to", cluster);
                    log.error(message);
                    return new IllegalStateException(message);
                });
        int firstResult = request.getFunction().first().solve();
        Function second = request.getFunction().buildSecond(firstResult);
        ForwardedRequestMessage forwarded = new ForwardedRequestMessage(getNextMessageId(), getId(), request.getClientId(),
                second, request.digest(), request.getTimestamp());
        awaitingDownstream.put(new RequestKey(request.getClientId(), request.getTimestamp()),
                new DownstreamWait(forwarded, request.digest(), now() + timeouts.downstream()));
        log.info("{} executed F1 {} = {} for client {} t={}, sending F2 {} to {}",
                label(), request.getFunction().first().canonical(), firstResult, request.getClientId(),
                request.getTimestamp(), second.canonical(), downstream);
        broadcast(downstream, forwarded);
        return String.valueOf(firstResult);
    }

    private String executeSecondStage(ForwardedRequestMessage request) {
        Cluster upstream = cluster.getUpstream()
                .orElseThrow(() -> {
                    String message = String.format("%s has no upstream cluster to reply to", cluster);
                    log.error(message);
                    return new IllegalStateException(message);
                });
        int result = request.getFunction().solve();
        ReplyMessage reply = new ReplyMessage(getNextMessageId(), getId(), SenderType.DRONE, view, request.digest(),
                request.getClientId(), getId(), result, request.getTimestamp());
        lastReplyPerClient.put(request.getClientId(), reply);
        forwardsReceived.remove(request.digest());
        log.info("{} executed F2 {} = {} for client {} t={}, replying to {}",
                label(), request.getFunction().canonical(), result, request.getClientId(), request.getTimestamp(), upstream);
        broadcast(upstream, reply);
        return String.valueOf(result);
    }

    private void onDownstreamReply(ReplyMessage reply) {
        Optional<Cluster> downstream = cluster.getDownstream();
        if (downstream.isEmpty() || !downstream.get().contains(reply.getSenderId())) {
            log.warn("{} ignoring reply from drone {} outside its downstream cluster", label(), reply.getSenderId());
            return;
        }
        RequestKey key = new RequestKey(reply.getClientId(), reply.getSequenceNumber());
        DownstreamWait wait = awaitingDownstream.get(key);
        if (wait == null || !reply.getDigest().equals(wait.forwarded.digest())) {
            return;
        }

        wait.results.put(reply.getSenderId(), reply.getResult());
        Votes.agreedResult(wait.results.values(), downstream.get().trustQuorum()).ifPresent(result -> {
            awaitingDownstream.remove(key);
            ReplyMessage toClient = new ReplyMessage(getNextMessageId(), getId(), SenderType.DRONE, view, wait.originDigest,
                    reply.getClientId(), getId(), result, reply.getSequenceNumber());
            lastReplyPerClient.put(reply.getClientId(), toClient);
            log.info("{} has {} agreeing on result {} for client {} t={}, replying to the client",
                    label(), downstream.get(), result, reply.getClientId(), reply.getSequenceNumber());
            sendToClient(reply.getClientId(), toClient);
        });
    }

    private void onCheckpoint(CheckpointMessage checkpoint) {
        long sequence = checkpoint.getSequenceNumber();
        if (!cluster.contains(checkpoint.getSenderId()) || sequence <= stableSequence) {
            return;
        }
        Map<Long, CheckpointMessage> votes = checkpointVotes.computeIfAbsent(sequence, k -> new HashMap<>());
        votes.put(checkpoint.getSenderId(), checkpoint);
        List<CheckpointMessage> matching = votes.values().stream().filter(checkpoint::matches).toList();
        if (matching.size() >= cluster.agreementQuorum()) {
            makeStable(sequence, checkpoint.getStateDigest(), matching);
        }
    }

    private void makeStable(long sequence, String digest, List<CheckpointMessage> proof) {
        if (sequence <= stableSequence) {
            return;
        }
        stableSequence = sequence;
        stableDigest = digest;
        stableProof = List.copyOf(proof);

        if (lastExecuted < sequence) {
            log.warn("{} is behind at sequence {}, adopting the stable checkpoint at sequence {}", label(), lastExecuted, sequence);
            lastExecuted = sequence;
            stateDigest = digest;
            if (!proof.isEmpty()) {
                proof.getFirst().getClientTimestamps().forEach((client, timestamp) ->
                        lastExecutedTimestampPerClient.merge(client, timestamp, Math::max));
            }
            pendingRequests.values().removeIf(pending -> alreadyExecuted(pending.request));
        }

        String note = executionNotes.getOrDefault(sequence, "state transferred");
        log.info("{} CHECKPOINT stable at sequence {} ({}), state {}", label(), sequence, note, shortDigest(digest));
        slots.headMap(sequence, true).clear();
        checkpointVotes.keySet().removeIf(s -> s <= sequence);
        executionNotes.keySet().removeIf(s -> s <= sequence);
        executeReady();
    }

    private void startViewChange(long newView) {
        if (newView <= view || (viewChanging && newView <= targetView)) {
            return;
        }
        long attempts = newView - view;
        viewChanging = true;
        targetView = newView;
        viewChangeDeadline = now() + timeouts.request() * attempts;

        List<PreparedCertificate> prepared = slots.values().stream()
                .map(Slot::getCertificate)
                .filter(Objects::nonNull)
                .toList();
        log.warn("{} starting view change to view {} (new primary {})", label(), newView, cluster.primaryFor(newView));
        broadcast(cluster, new ViewChangeMessage(getNextMessageId(), getId(), newView, stableSequence, stableDigest, stableProof, prepared));
    }

    private void onViewChange(ViewChangeMessage viewChange) {
        if (!cluster.contains(viewChange.getSenderId()) || viewChange.getNewView() <= view) {
            return;
        }
        if (!isValidViewChange(viewChange)) {
            log.warn("{} rejecting invalid view change from drone {}", label(), viewChange.getSenderId());
            return;
        }
        viewChangeVotes.computeIfAbsent(viewChange.getNewView(), k -> new HashMap<>())
                .put(viewChange.getSenderId(), viewChange);
        joinIfEnoughViewChanges();
        announceNewViewIfReady(viewChange.getNewView());
    }

    private void joinIfEnoughViewChanges() {
        long current = viewChanging ? targetView : view;
        Map<Long, Long> lowestViewPerSender = new HashMap<>();
        viewChangeVotes.forEach((newView, votes) -> {
            if (newView > current) {
                votes.keySet().forEach(sender -> lowestViewPerSender.merge(sender, newView, Math::min));
            }
        });
        if (lowestViewPerSender.size() >= cluster.trustQuorum()) {
            startViewChange(Collections.min(lowestViewPerSender.values()));
        }
    }

    private void announceNewViewIfReady(long newView) {
        if (!getId().equals(cluster.primaryFor(newView)) || newViewsAnnounced.contains(newView)
                || !viewChanging || targetView != newView) {
            return;
        }
        Map<Long, ViewChangeMessage> votes = viewChangeVotes.get(newView);
        if (votes == null || votes.size() < cluster.agreementQuorum()) {
            return;
        }

        newViewsAnnounced.add(newView);
        List<ViewChangeMessage> proof = List.copyOf(votes.values());
        NewViewPlan plan = planNewView(newView, proof, this::getNextMessageId);
        log.info("{} announcing view {} with {} view changes and {} re-issued pre-prepares",
                label(), newView, proof.size(), plan.prePrepares().size());
        broadcast(cluster, new NewViewMessage(getNextMessageId(), getId(), newView, proof, plan.prePrepares()));
        enterView(newView, plan);
    }

    private void onNewView(NewViewMessage newViewMessage) {
        long newView = newViewMessage.getNewView();
        if (newView <= view) {
            return;
        }
        if (!newViewMessage.getSenderId().equals(cluster.primaryFor(newView))) {
            log.warn("{} rejecting new view {} from drone {}, which is not its primary", label(), newView, newViewMessage.getSenderId());
            return;
        }

        List<ViewChangeMessage> viewChanges = newViewMessage.getViewChanges();
        boolean allValid = viewChanges.stream().allMatch(vc -> vc.getNewView() == newView
                && cluster.contains(vc.getSenderId()) && isValidViewChange(vc));
        long distinctSenders = viewChanges.stream().map(AbstractMessage::getSenderId).distinct().count();
        if (!allValid || distinctSenders != viewChanges.size() || distinctSenders < cluster.agreementQuorum()) {
            log.warn("{} rejecting new view {}: it does not carry {} valid view changes", label(), newView, cluster.agreementQuorum());
            startViewChange(newView + 1);
            return;
        }

        NewViewPlan expected = planNewView(newView, viewChanges, () -> 0L);
        if (!samePlan(expected.prePrepares(), newViewMessage.getPrePrepares())) {
            log.warn("{} rejecting new view {}: its pre-prepares do not follow from its view changes", label(), newView);
            startViewChange(newView + 1);
            return;
        }
        enterView(newView, new NewViewPlan(expected.checkpointSource(), newViewMessage.getPrePrepares()));
    }

    private NewViewPlan planNewView(long newView, List<ViewChangeMessage> viewChanges, LongSupplier messageIds) {
        ViewChangeMessage checkpointSource = viewChanges.stream()
                .max(Comparator.comparing(ViewChangeMessage::getStableSequence))
                .orElseThrow();
        long minSequence = checkpointSource.getStableSequence();

        TreeMap<Long, PreparedCertificate> chosen = new TreeMap<>();
        viewChanges.forEach(vc -> vc.getPrepared().stream()
                .filter(certificate -> certificate.sequence() > minSequence)
                .forEach(certificate -> chosen.merge(certificate.sequence(), certificate,
                        (kept, other) -> other.view() > kept.view() ? other : kept)));
        long maxSequence = chosen.isEmpty() ? minSequence : Math.max(minSequence, chosen.lastKey());

        Long primary = cluster.primaryFor(newView);
        List<PrePrepareMessage> prePrepares = new ArrayList<>();
        for (long sequence = minSequence + 1; sequence <= maxSequence; sequence++) {
            PreparedCertificate certificate = chosen.get(sequence);
            if (certificate == null) {
                prePrepares.add(new PrePrepareMessage(messageIds.getAsLong(), primary, SenderType.DRONE, newView,
                        PrePrepareMessage.NULL_DIGEST, null, List.of(), sequence));
            } else {
                PrePrepareMessage original = certificate.prePrepare();
                prePrepares.add(new PrePrepareMessage(messageIds.getAsLong(), primary, SenderType.DRONE, newView,
                        original.getDigest(), original.getRequestMessage(), original.getProof(), sequence));
            }
        }
        return new NewViewPlan(checkpointSource, prePrepares);
    }

    private boolean samePlan(List<PrePrepareMessage> expected, List<PrePrepareMessage> received) {
        if (expected.size() != received.size()) {
            return false;
        }
        for (int i = 0; i < expected.size(); i++) {
            PrePrepareMessage e = expected.get(i);
            PrePrepareMessage r = received.get(i);
            if (!e.getSequenceNumber().equals(r.getSequenceNumber()) || !e.getDigest().equals(r.getDigest())
                    || !e.getViewId().equals(r.getViewId()) || !e.getSenderId().equals(r.getSenderId()) || isNotWellFormed(r)) {
                return false;
            }
        }
        return true;
    }

    private void enterView(long newView, NewViewPlan plan) {
        view = newView;
        targetView = newView;
        viewChanging = false;
        viewChangeDeadline = Long.MAX_VALUE;
        viewChangeVotes.keySet().removeIf(v -> v <= newView);
        assignedSequences.clear();

        ViewChangeMessage source = plan.checkpointSource();
        if (source.getStableSequence() > stableSequence) {
            makeStable(source.getStableSequence(), source.getStableDigest(), source.getCheckpointProof());
        }

        long highest = Math.max(stableSequence, lastExecuted);
        for (PrePrepareMessage prePrepare : plan.prePrepares()) {
            highest = Math.max(highest, prePrepare.getSequenceNumber());
            if (!prePrepare.isNullRequest()) {
                assignedSequences.put(prePrepare.getDigest(), prePrepare.getSequenceNumber());
            }
            acceptPrePrepare(prePrepare);
        }
        nextSequence = highest;

        pendingRequests.values().removeIf(pending -> alreadyExecuted(pending.request));
        long deadline = now() + timeouts.request();
        pendingRequests.values().forEach(pending -> pending.deadline = deadline);
        log.info("{} entered view {} (primary {})", label(), view, cluster.primaryFor(view));

        if (isPrimary()) {
            List.copyOf(pendingRequests.values()).forEach(this::assignSequence);
        } else if (cluster.isEntry()) {
            pendingRequests.values().stream()
                    .filter(pending -> !assignedSequences.containsKey(pending.request.digest()))
                    .forEach(pending -> sendToDrone(cluster.primaryFor(view), pending.request));
        }
        slots.values().forEach(this::evaluate);
    }

    private boolean isValidViewChange(ViewChangeMessage viewChange) {
        if (viewChange.getStableSequence() > 0) {
            long proofSenders = viewChange.getCheckpointProof().stream()
                    .filter(checkpoint -> cluster.contains(checkpoint.getSenderId()))
                    .filter(checkpoint -> checkpoint.getSequenceNumber().equals(viewChange.getStableSequence()))
                    .filter(checkpoint -> checkpoint.getStateDigest().equals(viewChange.getStableDigest()))
                    .map(AbstractMessage::getSenderId)
                    .distinct()
                    .count();
            if (proofSenders < cluster.agreementQuorum()) {
                return false;
            }
        }
        return viewChange.getPrepared().stream().allMatch(certificate ->
                certificate.sequence() > viewChange.getStableSequence()
                        && certificate.view() < viewChange.getNewView()
                        && isValidCertificate(certificate));
    }

    private boolean isValidCertificate(PreparedCertificate certificate) {
        PrePrepareMessage prePrepare = certificate.prePrepare();
        Long primary = cluster.primaryFor(prePrepare.getViewId());
        if (!prePrepare.getSenderId().equals(primary) || isNotWellFormed(prePrepare)) {
            return false;
        }
        long prepares = certificate.prepares().stream()
                .filter(prepare -> cluster.contains(prepare.getSenderId()) && !prepare.getSenderId().equals(primary))
                .filter(prepare -> prepare.getViewId().equals(prePrepare.getViewId()))
                .filter(prepare -> prepare.getSequenceNumber().equals(prePrepare.getSequenceNumber()))
                .filter(prepare -> prepare.getDigest().equals(prePrepare.getDigest()))
                .map(AbstractMessage::getSenderId)
                .distinct()
                .count();
        return prepares >= cluster.prepareQuorum();
    }

    private boolean isNotWellFormed(PrePrepareMessage prePrepare) {
        if (prePrepare.isNullRequest()) {
            return !PrePrepareMessage.NULL_DIGEST.equals(prePrepare.getDigest());
        }
        AbstractRequestMessage request = prePrepare.getRequestMessage();
        return !request.digest().equals(prePrepare.getDigest()) || !isValidRequest(request, prePrepare.getProof());
    }

    private boolean isValidRequest(AbstractRequestMessage request, List<ForwardedRequestMessage> proof) {
        if (cluster.isEntry()) {
            return request instanceof ClientRequestMessage;
        }
        if (!(request instanceof ForwardedRequestMessage)) {
            return false;
        }
        Cluster upstream = cluster.getUpstream().orElseThrow();
        String digest = request.digest();
        long matchingSenders = proof.stream()
                .filter(copy -> upstream.contains(copy.getSenderId()))
                .filter(copy -> copy.digest().equals(digest))
                .map(AbstractMessage::getSenderId)
                .distinct()
                .count();
        return matchingSenders >= upstream.trustQuorum();
    }

    private boolean alreadyExecuted(AbstractRequestMessage request) {
        Long last = lastExecutedTimestampPerClient.get(request.getClientId());
        return last != null && request.getTimestamp() <= last;
    }

    private void resendCachedReply(AbstractRequestMessage request, Runnable resend) {
        ReplyMessage cached = lastReplyPerClient.get(request.getClientId());
        if (cached != null && cached.getSequenceNumber().equals(request.getTimestamp())) {
            log.info("{} resending cached reply for client {} t={}", label(), request.getClientId(), request.getTimestamp());
            resend.run();
        }
    }

    private boolean outWindow(long sequence) {
        return sequence <= stableSequence || sequence > stableSequence + LOG_WINDOW;
    }

    private boolean isPrimary() {
        return getId().equals(cluster.primaryFor(view));
    }

    private long now() {
        return getNetwork().getRound();
    }

    private void sendToDrone(Long droneId, AbstractMessage message) {
        getNetwork().getDevice(SenderType.DRONE, droneId).ifPresent(drone -> send(drone, message));
    }

    private void sendToClient(Long clientId, AbstractMessage message) {
        getNetwork().getDevice(SenderType.CLIENT, clientId).ifPresent(client -> send(client, message));
    }

    private String label() {
        return cluster + " drone " + getId();
    }

    private record RequestKey(Long clientId, Long timestamp) {
    }

    private record NewViewPlan(ViewChangeMessage checkpointSource, List<PrePrepareMessage> prePrepares) {
    }

    private static final class PendingRequest {
        private final AbstractRequestMessage request;
        private final List<ForwardedRequestMessage> proof;
        private long deadline;

        private PendingRequest(AbstractRequestMessage request, List<ForwardedRequestMessage> proof, long deadline) {
            this.request = request;
            this.proof = List.copyOf(proof);
            this.deadline = deadline;
        }
    }

    private static final class DownstreamWait {
        private final ForwardedRequestMessage forwarded;
        private final String originDigest;
        private final Map<Long, Integer> results = new HashMap<>();
        private long deadline;

        private DownstreamWait(ForwardedRequestMessage forwarded, String originDigest, long deadline) {
            this.forwarded = forwarded;
            this.originDigest = originDigest;
            this.deadline = deadline;
        }
    }
}
