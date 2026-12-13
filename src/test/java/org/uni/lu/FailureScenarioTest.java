package org.uni.lu;

import org.junit.Test;
import org.uni.lu.devices.Behaviour;
import org.uni.lu.devices.Behaviour.BehaviourType;
import org.uni.lu.devices.CompletedRequest;
import org.uni.lu.devices.Drone;
import org.uni.lu.messages.ViewChangeMessage;

import java.util.List;

import static org.junit.Assert.*;
import static org.uni.lu.ScenarioSupport.*;

public class FailureScenarioTest {

    private static final long MAX_ROUNDS = 20000;

    private static void assertAllOffByCollusion(List<CompletedRequest> completed) {
        assertEquals(3, completed.size());
        completed.forEach(request -> {
            assertFalse(request.isCorrect());
            assertEquals(request.function().expectedResult() + Behaviour.COLLUDING_OFFSET, request.result());
        });
    }

    @Test
    public void moreThanFSilentDronesInFirstClusterHaltEverything() {
        Simulation simulation = simulation(1,
                HONEST_DS1.withFault(0, BehaviourType.SILENT).withFault(1, BehaviourType.SILENT),
                HONEST_DS2);
        submitRequests(simulation, 2);

        assertFalse(simulation.run(MAX_ROUNDS));
        assertTrue(simulation.getClient().getCompleted().isEmpty());
        simulation.getDrones().forEach(drone -> assertEquals(0, drone.getLastExecuted()));
        honestDrones(simulation, simulation.getFirstCluster()).forEach(drone ->
                assertTrue("honest drones should be stuck mid view change", drone.isViewChanging()));
    }

    @Test
    public void moreThanFSilentDronesInSecondClusterStallAfterTheFirstCheckpoint() {
        Simulation simulation = simulation(1,
                HONEST_DS1,
                HONEST_DS2.withFault(0, BehaviourType.SILENT).withFault(1, BehaviourType.SILENT));
        submitRequests(simulation, 2);

        assertFalse(simulation.run(MAX_ROUNDS));
        assertTrue(simulation.getClient().getCompleted().isEmpty());
        simulation.getDrones(simulation.getFirstCluster()).forEach(drone -> assertEquals(1, drone.getStableSequence()));
        simulation.getDrones(simulation.getSecondCluster()).forEach(drone -> assertEquals(0, drone.getStableSequence()));
    }

    @Test
    public void moreThanFRandomVotersCauseEndlessViewChanges() {
        Simulation simulation = simulation(1,
                HONEST_DS1.withFault(1, BehaviourType.RANDOM_VOTES).withFault(2, BehaviourType.RANDOM_VOTES),
                HONEST_DS2);
        submitRequests(simulation, 2);

        assertFalse(simulation.run(5000));
        assertTrue(simulation.getClient().getCompleted().isEmpty());
        simulation.getDrones(simulation.getFirstCluster()).forEach(drone -> {
            assertEquals(0, drone.getLastExecuted());
            assertTrue("leaders should keep being replaced", drone.getView() > 5);
        });
    }

    @Test
    public void fColludingDronesPerClusterAreHarmless() {
        Simulation simulation = simulation(1,
                HONEST_DS1.withFault(1, BehaviourType.COLLUDING),
                HONEST_DS2.withFault(1, BehaviourType.COLLUDING));
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllCorrect(simulation, 3);
    }

    @Test
    public void fPlusOneColludersInSecondClusterBreakSafetyWhenTheirRepliesArriveFirst() {
        Simulation colludersFirst = simulation(1, HONEST_DS1,
                HONEST_DS2.withFault(0, BehaviourType.COLLUDING).withFault(1, BehaviourType.COLLUDING));
        submitRequests(colludersFirst, 3);
        assertTrue(colludersFirst.run(MAX_ROUNDS));
        assertAllOffByCollusion(colludersFirst.getClient().getCompleted());

        Simulation honestFirst = simulation(1, HONEST_DS1,
                HONEST_DS2.withFault(2, BehaviourType.COLLUDING).withFault(3, BehaviourType.COLLUDING));
        submitRequests(honestFirst, 3);
        assertTrue(honestFirst.run(MAX_ROUNDS));
        assertAllCorrect(honestFirst, 3);
    }

    @Test
    public void colludingMajorityInSecondClusterAlwaysWins() {
        Simulation simulation = simulation(1, HONEST_DS1,
                HONEST_DS2.withFault(1, BehaviourType.COLLUDING)
                        .withFault(2, BehaviourType.COLLUDING)
                        .withFault(3, BehaviourType.COLLUDING));
        submitRequests(simulation, 3);

        assertTrue(simulation.run(MAX_ROUNDS));
        assertAllOffByCollusion(simulation.getClient().getCompleted());
    }

    @Test
    public void fPlusOneColludersInFirstClusterGetATamperedF2CertifiedAndStall() {
        Simulation simulation = simulation(1,
                HONEST_DS1.withFault(0, BehaviourType.COLLUDING).withFault(1, BehaviourType.COLLUDING),
                HONEST_DS2);
        submitRequests(simulation, 3);

        assertFalse(simulation.run(MAX_ROUNDS));
        assertTrue(simulation.getClient().getCompleted().isEmpty());
        simulation.getDrones(simulation.getSecondCluster()).forEach(drone ->
                assertTrue("DS2 should have executed the tampered F2", drone.getLastExecuted() >= 1));
    }

    @Test
    public void silentPrimaryPlusAnUnheardHonestDroneExceedsF() {
        Simulation simulation = simulation(1, HONEST_DS1.withFault(0, BehaviourType.SILENT), HONEST_DS2);
        Drone unheard = simulation.getDrone(simulation.getFirstCluster(), 2);
        simulation.getNetwork().addDropRule((from, to, message, round) -> from == unheard && message instanceof ViewChangeMessage);
        submitRequests(simulation, 2);

        assertFalse(simulation.run(MAX_ROUNDS));
        assertTrue(simulation.getClient().getCompleted().isEmpty());
    }

    @Test
    public void clientGivesUpAtTheRoundLimitWithPartialResults() {
        Simulation simulation = simulation(1, HONEST_DS1, HONEST_DS2);
        submitRequests(simulation, 5);

        assertFalse(simulation.run(60));
        assertEquals(60, simulation.getNetwork().getRound());
        List<CompletedRequest> completed = simulation.getClient().getCompleted();
        assertTrue(completed.size() > 0 && completed.size() < 5);
        assertNoWrongResultAccepted(simulation);
    }
}
