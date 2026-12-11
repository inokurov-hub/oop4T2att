package ru.solitaire;

import java.util.Objects;

/** Команда, содержащая параметры и способ выполнения одного хода. */
public final class Move {
    /** Действие над игровым полем с описанием результата. */
    @FunctionalInterface
    private interface Action {
        /**
         * Выполняет действие на заданном поле.
         * @param board изменяемое поле
         * @return запись для журнала
         */
        String apply(Board board);
    }

    /** Действие с параметрами, выбранными при создании команды. */
    private final Action action;

    /** Запись для повторного выполнения, с нумерацией как в консоли. */
    private final String command;

    /** {@return команду с параметрами для журнала и подсказок} */
    public String command() {
        return command;
    }

    /**
     * Сохраняет действие для последующего выполнения.
     * @param command команда для журнала
     * @param action операция над полем
     */
    private Move(String command, Action action) {
        this.command = command;
        this.action = action;
    }

    /**
     * Применяет команду к переданной позиции.
     * @param board изменяемое поле
     * @return описание выполненного хода
     * @throws InvalidMoveException при нарушении правил
     */
    String apply(Board board) {
        return action.apply(board);
    }

    /** {@return команду взятия карты или переворота сброса} */
    public static Move draw() {
        return new Move("d", Board::draw);
    }

    /**
     * Создаёт команду переноса открытой стопки.
     * @param from исходный столбец с индексом от 0 до 6
     * @param row номер ряда от вершины, начиная с 1
     * @param to столбец назначения с индексом от 0 до 6
     * @return команда переноса
     */
    public static Move transfer(int from, int row, int to) {
        return new Move("m " + (from + 1) + " " + row + " " + (to + 1),
                board -> board.transfer(from, row, to));
    }

    /**
     * Создаёт команду переноса верхней карты сброса.
     * @param to столбец назначения с индексом от 0 до 6
     * @return команда переноса
     */
    public static Move fromWaste(int to) {
        return new Move("w " + (to + 1), board -> board.fromWaste(to));
    }

    /**
     * Создаёт команду переноса одной карты в дом.
     * @param from индекс столбца от 0 до 6 или -1 для сброса
     * @param suit масть дома назначения
     * @return команда переноса
     */
    public static Move toHome(int from, Card.Suit suit) {
        Objects.requireNonNull(suit);
        return new Move("f " + (from + 1) + " " + (suit.ordinal() + 1),
                board -> board.toHome(from, suit));
    }
}
