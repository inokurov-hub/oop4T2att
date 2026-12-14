package ru.solitaire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Поиск в глубину с возвратом. Каждый запуск получает свою историю посещений. */
public final class Solver {
    /** Предел глубины рекурсии для консольного приложения. */
    public static final int MAX_DEPTH = 500;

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
     * @param visited количество исследованных позиций с учётом повторов с большим запасом глубины
     */
    public record Result(Outcome outcome, List<Move> moves, int visited) {}

    /** Наибольший остаток глубины, с которым уже посещали каждую позицию. */
    private final Map<Position, Integer> seen = new HashMap<>();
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
     * @param limit бюджет позиций
     */
    private Solver(int limit) {
        this.limit = limit;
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
        Solver solver = new Solver(limit);
        boolean won = solver.search(game.copyBoard(), depth);
        Outcome outcome = won ? Outcome.SOLVED : solver.cutOff ? Outcome.LIMIT : Outcome.EXHAUSTED;
        return new Result(outcome, List.copyOf(solver.path), solver.visited);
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

        List<Move> options = MoveGenerator.moves(board);
        if (options.isEmpty()) return false;
        // Каждая карта вне дома требует переноса. Карту в колоде нужно ещё и взять.
        int minimum = 2 * board.stock.size() + board.waste.size();
        for (Board.Column column : board.columns) minimum += column.cards.size();
        if (remaining < minimum) {
            cutOff = true;
            return false;
        }
        for (Move move : options) {
            Board next = new Board(board);
            move.apply(next);
            path.add(move);
            if (search(next, remaining - 1)) return true;
            // После неудачи исходное поле осталось прежним. Убираем ход из пути.
            path.remove(path.size() - 1);
            if (cutOff && visited >= limit) return false;
        }
        return false;
    }
}
