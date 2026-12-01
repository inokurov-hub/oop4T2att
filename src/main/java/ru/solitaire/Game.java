package ru.solitaire;

import java.util.List;

/** Игровая модель «Косынки». */
public final class Game {
    private final Board board;

    /**
     * Создаёт новую партию со стандартной колодой из 52 карт.
     * @param seed зерно генератора раздачи
     */
    public Game(long seed) {
        board = new Board(seed);
    }

    /**
     * Возвращает число закрытых карт столбца.
     * @param column индекс столбца от 0 до 6
     * @return число закрытых карт
     */
    public int hiddenCount(int column) {
        return board.columns.get(column).hidden;
    }

    /**
     * Даёт снимок открытой части столбца.
     * @param column индекс столбца от 0 до 6
     * @return открытые карты снизу вверх
     */
    public List<Card> visibleCards(int column) {
        var pile = board.columns.get(column);
        return List.copyOf(pile.cards.subList(pile.hidden, pile.cards.size()));
    }

    /**
     * Выполняет команду по правилам текущей позиции.
     * @param move выполняемая команда
     * @return описание хода
     * @throws InvalidMoveException если выполнить команду нельзя
     */
    public String play(Move move) {
        return move.apply(board);
    }

    /** {@return верхнюю карту сброса либо null} */
    public Card wasteTop() {
        return board.waste.peek();
    }

    /**
     * Возвращает число карт в заданном доме.
     * @param suit масть дома
     * @return количество карт от 0 до 13
     */
    public int homeSize(Card.Suit suit) {
        return board.homes.get(suit.ordinal()).size();
    }

    /** {@return количество карт в колоде} */
    public int stockSize() {
        return board.stock.size();
    }
}
