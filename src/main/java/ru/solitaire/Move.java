package ru.solitaire;

import java.util.Objects;

/** Команда, содержащая параметры и способ выполнения одного хода. */
public final class Move {
    @FunctionalInterface
    private interface Action {
        String apply(Board board);
    }

    private final Action action;

    private Move(Action action) {
        this.action = action;
    }

    String apply(Board board) {
        return action.apply(board);
    }

    /** {@return команду взятия карты или переворота сброса} */
    public static Move draw() {
        return new Move(Board::draw);
    }

    /**
     * Создаёт команду переноса открытой стопки.
     * @param from исходный столбец с индексом от 0 до 6
     * @param row номер ряда от вершины, начиная с 1
     * @param to столбец назначения с индексом от 0 до 6
     * @return команда переноса
     */
    public static Move transfer(int from, int row, int to) {
        return new Move(board -> board.transfer(from, row, to));
    }

    /**
     * Создаёт команду переноса верхней карты сброса.
     * @param to столбец назначения с индексом от 0 до 6
     * @return команда переноса
     */
    public static Move fromWaste(int to) {
        return new Move(board -> board.fromWaste(to));
    }

    /**
     * Создаёт команду переноса одной карты в дом.
     * @param from индекс столбца от 0 до 6 или -1 для сброса
     * @param suit масть дома назначения
     * @return команда переноса
     */
    public static Move toHome(int from, Card.Suit suit) {
        Objects.requireNonNull(suit);
        return new Move(board -> board.toHome(from, suit));
    }
}
