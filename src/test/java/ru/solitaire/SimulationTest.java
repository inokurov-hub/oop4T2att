package ru.solitaire;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

/** Проверки статистики, порядка результатов и многопоточности. */
class SimulationTest {
    /** В долю решений попадают только подтверждённые победы. */
    @Test
    void countsOnlyConfirmedSolutions() {
        Simulation.Result result = new Simulation.Result(List.of(Solver.Outcome.SOLVED,
                Solver.Outcome.EXHAUSTED, Solver.Outcome.LIMIT, Solver.Outcome.LIMIT), 10);
        assertEquals(25.0, result.percentage());
        assertEquals(2, result.count(Solver.Outcome.LIMIT));
    }

    /** Первый элемент относится к зерну 1, следующие идут по порядку. */
    @Test
    void usesSeedsFromOneInOrder() {
        Simulation.Result result = new Simulation(5, 180, 200).sequential();
        assertEquals(5, result.outcomes().size());
        for (int seed = 1; seed <= 5; seed++) {
            assertEquals(Solver.solve(new Game(seed), 180, 200).outcome(), result.outcomes().get(seed - 1));
        }
    }

    /** При изменении числа потоков сохраняются исходы всех раздач. */
    @Test
    void resultsDoNotDependOnWorkerCount() throws Exception {
        Simulation simulation = new Simulation(12, 180, 250);
        List<Solver.Outcome> expected = simulation.sequential().outcomes();
        assertTrue(expected.contains(Solver.Outcome.SOLVED));
        assertTrue(expected.contains(Solver.Outcome.LIMIT));
        assertEquals(expected, simulation.parallel(1).outcomes());
        assertEquals(expected, simulation.parallel(4).outcomes());
        assertEquals(expected, simulation.sequential().outcomes());
    }

    /** Все 1000 задач завершаются при бюджете в один узел. */
    @Test
    void processesThousandSeedsOnSmallBudget() throws Exception {
        Simulation simulation = new Simulation(1000, 180, 1);
        assertEquals(1000, simulation.parallel(4).count(Solver.Outcome.LIMIT));
    }

    /** Нельзя задать некорректное число партий, потоков или позиций. */
    @Test
    void rejectsInvalidExperiment() {
        assertThrows(IllegalArgumentException.class, () -> new Simulation(0, 10, 10));
        assertThrows(IllegalArgumentException.class, () -> new Simulation(10, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> new Simulation(10, 10, 0));
        Simulation simulation = new Simulation(10, 10, 10);
        assertThrows(IllegalArgumentException.class, () -> simulation.parallel(0));
        assertThrows(IllegalArgumentException.class, () -> simulation.parallel(Simulation.MAX_THREADS + 1));
    }

    /** Консольные эксперименты не изменяют текущую партию. */
    @Test
    void consoleRunsSolverAndBothExperimentsWithoutChangingGame() {
        Game game = new Game(11);
        String commands = "solve 180 2000\nstats 10 100 20\nbenchmark 10 180 2 200\nq";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Main.run(game, 11, new Scanner(commands), new PrintStream(output));
        String text = output.toString();
        assertTrue(text.contains("Решение найдено"));
        assertTrue(text.contains("Результаты совпадают для каждого зерна"));
        assertTrue(text.contains("Ускорение"));
        assertTrue(game.commands().isEmpty());
    }
}
