package org.uni.lu;

import org.junit.Test;
import org.uni.lu.devices.Behaviour;
import org.uni.lu.devices.Behaviour.BehaviourType;
import org.uni.lu.devices.Client;
import org.uni.lu.devices.CompletedRequest;
import org.uni.lu.messages.*;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class BuildingBlockTest {

    private final Network network = new Network();
    private final Cluster cluster = Cluster.withMinimumSize("DS1", 1, 0);
    private final Client evenRecipient = new Client(2L, network, cluster, Timeouts.defaults());
    private final Client oddRecipient = new Client(3L, network, cluster, Timeouts.defaults());

    private ReplyMessage reply(int result) {
        return new ReplyMessage(1L, 0L, SenderType.DRONE, 0L, "digest", -1L, 0L, result, 1L);
    }

    private Behaviour behaviour(BehaviourType type, double chance) {
        return new Behaviour(type, new RandomChecker(1), chance);
    }

    @Test(expected = IllegalArgumentException.class)
    public void clusterRejectsTooFewMembersForItsFaultTolerance() {
        new Cluster("small", 1, List.of(0L, 1L, 2L));
    }

    @Test
    public void clusterQuorumsMatchPbft() {
        Cluster four = Cluster.withMinimumSize("a", 1, 0);
        assertEquals(4, four.size());
        assertEquals(3, four.agreementQuorum());
        assertEquals(2, four.prepareQuorum());
        assertEquals(2, four.trustQuorum());

        Cluster seven = Cluster.withMinimumSize("b", 2, 10);
        assertEquals(List.of(10L, 11L, 12L, 13L, 14L, 15L, 16L), seven.getMemberIds());
        assertEquals(5, seven.agreementQuorum());
        assertEquals(3, seven.trustQuorum());

        Cluster oversized = new Cluster("c", 1, List.of(0L, 1L, 2L, 3L, 4L));
        assertEquals("two quorums of a 5 drone cluster must overlap in an honest drone", 4, oversized.agreementQuorum());
    }

    @Test
    public void primaryRotatesWithTheView() {
        Cluster four = Cluster.withMinimumSize("a", 1, 4);
        assertEquals(Long.valueOf(4), four.primaryFor(0));
        assertEquals(Long.valueOf(5), four.primaryFor(1));
        assertEquals(Long.valueOf(4), four.primaryFor(4));
    }

    @Test
    public void linkingClustersSetsBothDirections() {
        Cluster first = Cluster.withMinimumSize("DS1", 1, 0);
        Cluster second = Cluster.withMinimumSize("DS2", 1, 4);
        first.linkDownstream(second);
        assertTrue(first.isEntry());
        assertFalse(second.isEntry());
        assertSame(second, first.getDownstream().orElseThrow());
        assertSame(first, second.getUpstream().orElseThrow());
        assertTrue(second.getDownstream().isEmpty());
    }

    @Test
    public void dualFunctionFeedsTheFirstResultIntoTheSecond() {
        DualFunction function = new DualFunction(new Function(Function.FUNCTION_TYPE.ADD, 2, 3), Function.FUNCTION_TYPE.SUBTRACT, 1);
        assertEquals(new Function(Function.FUNCTION_TYPE.SUBTRACT, 5, 1).canonical(), function.buildSecond(5).canonical());
        assertEquals(4, function.expectedResult());
    }

    @Test
    public void requestDigestIgnoresWhichDroneForwardedIt() {
        Function second = new Function(Function.FUNCTION_TYPE.ADD, 5, 1);
        ForwardedRequestMessage fromOne = new ForwardedRequestMessage(1L, 0L, -1L, second, "origin", 1L);
        ForwardedRequestMessage fromTwo = new ForwardedRequestMessage(7L, 1L, -1L, second, "origin", 1L);
        ForwardedRequestMessage tampered = new ForwardedRequestMessage(1L, 2L, -1L, new Function(Function.FUNCTION_TYPE.ADD, 6, 1), "origin", 1L);
        assertEquals(fromOne.digest(), fromTwo.digest());
        assertNotEquals(fromOne.digest(), tampered.digest());
    }

    @Test
    public void silentDropsEverything() {
        assertTrue(behaviour(BehaviourType.SILENT, 0).apply(network, evenRecipient, reply(5)).isEmpty());
    }

    @Test
    public void droppingUsesTheFaultyChance() {
        assertTrue(behaviour(BehaviourType.DROPPING, 1.0).apply(network, evenRecipient, reply(5)).isEmpty());
        assertTrue(behaviour(BehaviourType.DROPPING, 0.0).apply(network, evenRecipient, reply(5)).isPresent());
    }

    @Test
    public void wrongResultNeverAccidentallyMatches() {
        Behaviour wrong = behaviour(BehaviourType.WRONG_RESULT, 1.0);
        for (int i = 0; i < 50; i++) {
            ReplyMessage tampered = (ReplyMessage) wrong.apply(network, evenRecipient, reply(5)).orElseThrow();
            assertNotEquals(Integer.valueOf(5), tampered.getResult());
        }
    }

    @Test
    public void colludersAllTellTheSameLie() {
        Behaviour colluding = behaviour(BehaviourType.COLLUDING, 0);
        ReplyMessage first = (ReplyMessage) colluding.apply(network, evenRecipient, reply(5)).orElseThrow();
        ReplyMessage second = (ReplyMessage) colluding.apply(network, oddRecipient, reply(5)).orElseThrow();
        assertEquals(Integer.valueOf(5 + Behaviour.COLLUDING_OFFSET), first.getResult());
        assertEquals(first.getResult(), second.getResult());
    }

    @Test
    public void equivocatingPrimarySendsANullRequestToOddDrones() {
        ClientRequestMessage request = new ClientRequestMessage(1L, -1L,
                new DualFunction(new Function(Function.FUNCTION_TYPE.ADD, 1, 1), Function.FUNCTION_TYPE.ADD, 1), 1L);
        PrePrepareMessage prePrepare = new PrePrepareMessage(1L, 0L, SenderType.DRONE, 0L, request.digest(), request, List.of(), 1L);
        Behaviour equivocating = behaviour(BehaviourType.EQUIVOCATING, 0);

        PrePrepareMessage toEven = (PrePrepareMessage) equivocating.apply(network, evenRecipient, prePrepare).orElseThrow();
        PrePrepareMessage toOdd = (PrePrepareMessage) equivocating.apply(network, oddRecipient, prePrepare).orElseThrow();
        assertEquals(request.digest(), toEven.getDigest());
        assertTrue(toOdd.isNullRequest());
        assertEquals(PrePrepareMessage.NULL_DIGEST, toOdd.getDigest());
    }

    @Test
    public void dropRulesStopDeliveryAndAreCounted() {
        Simulation simulation = new Simulation(1, ClusterSetup.honest("DS1", 1), ClusterSetup.honest("DS2", 1), 0.5, Timeouts.defaults());
        simulation.getNetwork().addDropRule((from, to, message, round) -> true);
        simulation.submit(new DualFunction(new Function(Function.FUNCTION_TYPE.ADD, 1, 1), Function.FUNCTION_TYPE.ADD, 1));

        assertEquals(1, simulation.getNetwork().getDroppedMessages());
        assertFalse(simulation.getNetwork().hasPendingMessages());
        assertFalse(simulation.getNetwork().step());

        simulation.getNetwork().clearDropRules();
        assertTrue(simulation.run(5000));
    }

    @Test
    public void sameSeedGivesTheSameRun() {
        List<Long> rounds = new ArrayList<>();
        List<List<Integer>> results = new ArrayList<>();
        for (int run = 0; run < 2; run++) {
            Simulation simulation = new Simulation(11, ClusterSetup.honest("DS1", 1).withFault(0, BehaviourType.SILENT),
                    ClusterSetup.honest("DS2", 1).withFault(2, BehaviourType.DROPPING), 0.5, Timeouts.defaults());
            RandomChecker loss = new RandomChecker(5);
            simulation.getNetwork().addDropRule((from, to, message, round) -> loss.randomValue() < 0.05);
            ScenarioSupport.submitRequests(simulation, 3);
            assertTrue(simulation.run(60000));
            rounds.add(simulation.getNetwork().getRound());
            results.add(simulation.getClient().getCompleted().stream().map(CompletedRequest::result).toList());
        }
        assertEquals(rounds.get(0), rounds.get(1));
        assertEquals(results.get(0), results.get(1));
    }

    @Test
    public void unusedMessageTypesAreIgnoredByTheClient() {
        AbstractMessage notAReply = new ClientRequestMessage(1L, -1L,
                new DualFunction(new Function(Function.FUNCTION_TYPE.ADD, 1, 1), Function.FUNCTION_TYPE.ADD, 1), 1L);
        evenRecipient.receive(notAReply);
        assertTrue(evenRecipient.getCompleted().isEmpty());
    }
}
