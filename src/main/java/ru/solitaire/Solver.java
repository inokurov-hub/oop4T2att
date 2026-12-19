package ru.solitaire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Поиск в глубину с возвратом. Каждый запуск получает свою историю посещений. */
public final class Solver {
    /** Предел глубины рекурсии для консольного приложения. */
    public static final int MAX_DEPTH = 500;

    /** Бюджет одной короткой попытки, входит в общий лимит. */
    private static final int QUICK_LIMIT = 200;
    /** Четыре порядка приоритетов для каждого начального столбца. */
    private static final int MAX_TRIES = 4 * Board.COLUMNS;

    /** Причина остановки поиска. */
    public enum Outcome {
        /** Найден путь до победы. */
        SOLVED,
        /** Перебраны все доступные варианты без срабатывания лимитов. */
        EXHAUSTED,
        /** Хотя бы одна ветвь не исследована до конца. */
        LIMIT
    }

    /**
     * Итог поиска.
     * @param outcome причина завершения
     * @param moves путь до победы или пустой список
     * @param visited сумма посещений во всех попытках, без промежуточных взятий
     */
    public record Result(Outcome outcome, List<Move> moves, int visited) {}

    /** Наибольший остаток глубины, с которым уже посещали каждую позицию. */
    private final Map<Position, Integer> seen = new HashMap<>();
    /** Порядок ходов в текущей попытке. */
    private final MoveGenerator generator;
    /** Путь от начальной позиции до текущего узла. */
    private final List<Move> path = new ArrayList<>();
    /** Максимальное число исследуемых узлов. */
    private final int limit;
    /** Число уже исследованных узлов. */
    private int visited;
    /** Признак неполного перебора. */
    private boolean cutOff;

    /**
     * Готовит независимый поиск.
     * @param limit бюджет позиций этой попытки
     * @param generator порядок рассмотрения ходов
     */
    private Solver(int limit, MoveGenerator generator) {
        this.limit = limit;
        this.generator = generator;
    }

    /**
     * Ищет любое решение на копии поля, не затрагивая журнал игрока.
     * @param game текущая партия
     * @param depth максимальное число ходов, включая взятия и перевороты
     * @param limit максимальное число исследованных позиций
     * @return результат и найденные команды
     * @throws IllegalArgumentException при недопустимых ограничениях
     */
    public static Result solve(Game game, int depth, int limit) {
        if (depth < 0 || depth > MAX_DEPTH || limit < 1) {
            throw new IllegalArgumentException("Глубина от 0 до " + MAX_DEPTH + ", лимит должен быть положительным");
        }
        Board start = game.copyBoard();
        if (start.won()) return new Result(Outcome.SOLVED, List.of(), 1);
        if (game.status() == Status.DEAD_END) return new Result(Outcome.EXHAUSTED, List.of(), 1);
        if (depth < minimumMoves(start)) return new Result(Outcome.LIMIT, List.of(), 1);

        int total = 0;
        for (int attempt = 0; ; attempt++) {
            int left = limit - total;
            // Оставляем бюджет на заключительный поиск со всеми видами переносов.
            boolean quick = attempt < MAX_TRIES && left >= 2 * QUICK_LIMIT;
            MoveGenerator generator = new MoveGenerator(attempt, quick);
            Solver solver = new Solver(quick ? QUICK_LIMIT : left, generator);
            boolean won = solver.search(start, depth);
            total += solver.visited;
            if (won) return new Result(Outcome.SOLVED, List.copyOf(solver.path), total);
            if (!quick) {
                Outcome outcome = solver.cutOff ? Outcome.LIMIT : Outcome.EXHAUSTED;
                return new Result(outcome, List.of(), total);
            }
        }
    }

    /**
     * Каждая карта вне дома требует переноса, а карту в колоде нужно ещё и взять.
     * @param board текущее поле
     * @return нижняя оценка числа ходов до победы
     */
    private static int minimumMoves(Board board) {
        int minimum = 2 * board.stock.size() + board.waste.size();
        for (Board.Column column : board.columns) minimum += column.cards.size();
        return minimum;
    }

    /**
     * Проверяет позицию и по очереди пробует её продолжения.
     * @param board текущее поле
     * @param remaining сколько ходов ещё можно сделать
     * @return найден ли путь до победы
     */
    private boolean search(Board board, int remaining) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("Поиск прерван");
        }
        Position position = Position.of(board);
        if (seen.getOrDefault(position, -1) >= remaining) return false;
        // Повтор уже изученного поля не расходует бюджет даже на его границе.
        if (visited >= limit) {
            cutOff = true;
            return false;
        }
        visited++;
        if (board.won()) return true;
        seen.put(position, remaining);

        var options = generator.moves(board);
        if (options.isEmpty()) return false;
        if (remaining < minimumMoves(board)) {
            cutOff = true;
            return false;
        }
        for (MoveGenerator.Option option : options) {
            int cost = option.draws() + 1;
            if (cost > remaining) {
                cutOff = true;
                continue;
            }
            Board next = new Board(board);
            for (int i = 0; i < option.draws(); i++) {
                next.draw();
                path.add(Move.draw());
            }
            option.move().apply(next);
            path.add(option.move());
            if (search(next, remaining - cost)) return true;
            // Убираем весь вариант, включая взятия. Исходное поле осталось прежним.
            path.subList(path.size() - cost, path.size()).clear();
            if (cutOff && visited >= limit) return false;
        }
        return false;
    }
}
