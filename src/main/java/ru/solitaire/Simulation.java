package ru.solitaire;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Последовательная и параллельная проверка одних и тех же раздач. */
public final class Simulation {
    /** Максимум рабочих потоков для одного запуска. */
    public static final int MAX_THREADS = 32;

    /**
     * Результаты эксперимента.
     * @param outcomes результаты для зерён от 1 до размера списка, строго по порядку
     * @param nanos продолжительность всего запуска в наносекундах
     */
    public record Result(List<Solver.Outcome> outcomes, long nanos) {
        /**
         * Считает партии с указанным исходом.
         * @param outcome интересующий исход
         * @return число партий
         */
        public long count(Solver.Outcome outcome) {
            return outcomes.stream().filter(value -> value == outcome).count();
        }

        /** {@return процент раздач, для которых найдено решение} */
        public double percentage() {
            return 100.0 * count(Solver.Outcome.SOLVED) / outcomes.size();
        }
    }

    /** Число раздач. */
    private final int games;
    /** Глубина поиска на одну раздачу. */
    private final int depth;
    /** Бюджет позиций на одну раздачу. */
    private final int limit;

    /**
     * Задаёт одинаковые параметры для обоих способов запуска.
     * @param games количество раздач
     * @param depth глубина перебора
     * @param limit бюджет позиций
     * @throws IllegalArgumentException при недопустимых параметрах
     */
    public Simulation(int games, int depth, int limit) {
        if (games < 1 || games > 100000 || depth < 0 || depth > Solver.MAX_DEPTH || limit < 1) {
            throw new IllegalArgumentException("Проверьте число партий, глубину и лимит");
        }
        this.games = games;
        this.depth = depth;
        this.limit = limit;
    }

    /**
     * Запускает независимый поиск и проверяет найденный путь на исходной игре.
     * @param seed зерно раздачи
     * @return исход поиска
     */
    private Solver.Outcome solve(long seed) {
        Game game = new Game(seed);
        Solver.Result result = Solver.solve(game, depth, limit);
        if (result.outcome() == Solver.Outcome.SOLVED) {
            // До включения в статистику проверяем весь путь обычными командами модели.
            result.moves().forEach(game::play);
            if (game.status() != Status.WON) {
                throw new IllegalStateException("Ошибка решения для зерна " + seed);
            }
        }
        return result.outcome();
    }

    /** {@return результаты перебора в вызывающем потоке} */
    public Result sequential() {
        long start = System.nanoTime();
        List<Solver.Outcome> results = new ArrayList<>();
        for (int seed = 1; seed <= games; seed++) {
            results.add(solve(seed));
        }
        return new Result(List.copyOf(results), System.nanoTime() - start);
    }

    /**
     * Отправляет по одной задаче на каждое зерно и читает ответы в порядке отправки.
     * @param threads число рабочих потоков
     * @return исходы в том же порядке, что и при последовательном запуске
     * @throws InterruptedException при прерывании ожидания результатов
     * @throws ExecutionException при ошибке в рабочем потоке
     */
    public Result parallel(int threads) throws InterruptedException, ExecutionException {
        if (threads < 1 || threads > MAX_THREADS) {
            throw new IllegalArgumentException("Количество потоков от 1 до " + MAX_THREADS);
        }
        long start = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Solver.Outcome> results = new ArrayList<>();
        try {
            List<Future<Solver.Outcome>> tasks = new ArrayList<>();
            for (int seed = 1; seed <= games; seed++) {
                int currentSeed = seed;
                tasks.add(pool.submit(() -> solve(currentSeed)));
            }
            for (Future<Solver.Outcome> task : tasks) {
                results.add(task.get());
            }
        } finally {
            pool.shutdownNow();
        }
        return new Result(List.copyOf(results), System.nanoTime() - start);
    }
}
