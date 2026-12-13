package org.uni.lu;

import org.junit.Test;
import org.uni.lu.devices.Behaviour.BehaviourType;
import org.uni.lu.devices.Client;
import org.uni.lu.devices.Drone;
import org.uni.lu.messages.CommitMessage;
import org.uni.lu.messages.ReplyMessage;
import org.uni.lu.messages.ViewChangeMessage;

import static org.junit.Assert.*;
import static org.uni.lu.ScenarioSupport.*;

public class DropScenarioTest {

    private static final long MAX_ROUNDS = 60000;

    @Test
    public void lightRandomLossStillCompletesCorrectly() {
        for (double dropChance : new double[]{0.01, 0.05, 0.1}) {
            for (long seed = 1; seed <= 3; seed++) {
                Simulation simulation = simulation(seed, HONEST_DS1, HONEST_DS2);
                RandomChecker loss = new RandomChecker(seed * 31);
                simulation.getNetwork().addDropRule((from, to, message, round) -> loss.randomValue() < dropChance);
                submitRequests(simulation, 4);

                assertTrue("did not finish with drop chance " + dropChance + " seed " + seed, simulation.run(MAX_ROUNDS));
                assertAllCorrect(simulation, 4);
                assertTrue(simulation.getNetwork().getDroppedMessages() > 0);
            }
        }
    }

    @Test
    public void heavyRandomLossOnlyDelaysProgress() {
        Simulation baseline = simulation(1, HONEST_DS1, HONEST_DS2);
        submitRequests(baseline, 4);
        assertTrue(baseline.run(MAX_ROUNDS));

        Simulation lossy = simulation(1, HONEST_DS1, HONEST_DS2);
        RandomChecker loss = new RandomChecker(31);
        lossy.getNetwork().addDropRule((from, to, message, round) -> loss.randomValue() < 0.3);
        submitRequests(lossy, 4);

        assertTrue(lossy.run(MAX_ROUNDS));
        assertAllCorrect(lossy, 4);
        assertTrue("30% loss should be far slower than no loss",
                lossy.getNetwork().getRound() > 10 * baseline.getNetwork().getRound());
        honestDrones(lossy, lossy.getFirstCluster()).forEach(drone -> assertTrue(drone.getView() > 0));
    }

    @Test
    public void extremeRandomLossStopsProgressWithoutWrongResults() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        RandomChecker loss = new RandomChecker(31);
        simulation.getNetwork().addDropRule((from, to, message, round) -> loss.randomValue() < 0.5);
        submitRequests(simulation, 4);

        assertFalse(simulation.run(20000));
        assertNoWrongResultAccepted(simulation);
        simulation.getDrones(simulation.getSecondCluster()).forEach(drone -> assertEquals(0, drone.getLastExecuted()));
    }

    @Test
    public void temporaryPartitionBetweenClustersHealsThroughF2Retransmission() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        simulation.getNetwork().addDropRule((from, to, message, round) -> round < 800 && betweenClusters(from, to));
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 3);
        assertTrue(simulation.getNetwork().getRound() > 800);
        simulation.getDrones().forEach(drone -> assertEquals("a partition should not change any leader", 0, drone.getView()));
    }

    @Test
    public void permanentPartitionLeavesFirstCheckpointButNoSecond() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        simulation.getNetwork().addDropRule((from, to, message, round) -> betweenClusters(from, to));
        submitRequests(simulation, 3);

        assertFalse(simulation.run(5000));
        assertTrue(simulation.getClient().getCompleted().isEmpty());
        simulation.getDrones(simulation.getFirstCluster()).forEach(drone -> assertEquals(1, drone.getStableSequence()));
        simulation.getDrones(simulation.getSecondCluster()).forEach(drone -> assertEquals(0, drone.getLastExecuted()));
        long droppedSoFar = simulation.getNetwork().getDroppedMessages();
        simulation.run(10000);
        assertTrue("DS1 should keep retransmitting F2", simulation.getNetwork().getDroppedMessages() > droppedSoFar);
    }

    @Test
    public void lostRepliesToClientAreResentFromCacheWithoutReExecuting() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        simulation.getNetwork().addDropRule((from, to, message, round) -> round < 1000 && to instanceof Client);
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 3);
        assertTrue(simulation.getNetwork().getRound() > 1000);
        simulation.getDrones().forEach(drone -> {
            assertEquals(3, drone.getLastExecuted());
            assertEquals(0, drone.getView());
        });
    }

    @Test
    public void lostSecondClusterRepliesAreRecoveredByRetransmittingF2() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        simulation.getNetwork().addDropRule((from, to, message, round) ->
                round < 1000 && message instanceof ReplyMessage && betweenClusters(from, to));
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 3);
        simulation.getDrones(simulation.getSecondCluster()).forEach(drone ->
                assertEquals("DS2 should resend cached replies, not execute F2 again", 3, drone.getLastExecuted()));
    }

    @Test
    public void lostCommitsAreRecoveredByAViewChange() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        simulation.getNetwork().addDropRule((from, to, message, round) -> round < 300 && message instanceof CommitMessage);
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 3);
        simulation.getDrones(simulation.getFirstCluster()).forEach(drone -> assertTrue(drone.getView() >= 1));
    }

    @Test
    public void clientThatCannotReachThePrimaryIsRelayedByBackups() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        Drone primary = simulation.getDrone(simulation.getFirstCluster(), 0);
        simulation.getNetwork().addDropRule((from, to, message, round) -> from instanceof Client && to == primary);
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 3);
        simulation.getDrones().forEach(drone -> assertEquals(0, drone.getView()));
    }

    @Test
    public void isolatedDroneCatchesUpFromAStableCheckpoint() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        Drone isolated = simulation.getDrone(simulation.getFirstCluster(), 3);
        simulation.getNetwork().addDropRule((from, to, message, round) -> round < 60 && touches(from, to, isolated));
        submitRequests(simulation, 6);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 6);
        Drone reference = simulation.getDrone(simulation.getFirstCluster(), 0);
        assertEquals(6, isolated.getLastExecuted());
        assertEquals(6, isolated.getStableSequence());
        assertEquals(reference.getStateDigest(), isolated.getStateDigest());
    }

    @Test
    public void droppingDroneWithinFaultToleranceIsTolerated() {
        for (long seed = 1; seed <= 3; seed++) {
            Simulation simulation = simulation(seed,
                    HONEST_DS1.withFault(2, BehaviourType.DROPPING),
                    HONEST_DS2.withFault(1, BehaviourType.DROPPING));
            submitRequests(simulation, 4);

            assertTrue(simulation.run(MAX_ROUNDS));
            assertAllCorrect(simulation, 4);
        }
    }

    @Test
    public void silentPrimaryWithRandomLossStillRecovers() {
        Simulation simulation = simulation(1, HONEST_DS1.withFault(0, BehaviourType.SILENT), HONEST_DS2);
        RandomChecker loss = new RandomChecker(9);
        simulation.getNetwork().addDropRule((from, to, message, round) -> loss.randomValue() < 0.05);
        submitRequests(simulation, 4);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 4);
        honestDrones(simulation, simulation.getFirstCluster()).forEach(drone -> assertTrue(drone.getView() >= 1));
    }

    @Test
    public void lostViewChangesRecoverOnlyOnceTheMutedDroneBecomesLeader() {
        Simulation simulation = simulation(1, HONEST_DS1.withFault(0, BehaviourType.SILENT), HONEST_DS2);
        Drone muted = simulation.getDrone(simulation.getFirstCluster(), 3);
        simulation.getNetwork().addDropRule((from, to, message, round) -> from == muted && to != muted && message instanceof ViewChangeMessage);
        submitRequests(simulation, 2);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 2);
        honestDrones(simulation, simulation.getFirstCluster()).forEach(drone ->
                assertEquals("views 1 and 2 cannot gather 2f+1 view changes", 3, drone.getView()));
        assertEquals(muted.getId(), simulation.getFirstCluster().primaryFor(3));
    }
}
