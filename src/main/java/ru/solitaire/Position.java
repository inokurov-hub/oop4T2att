package ru.solitaire;

import java.util.ArrayList;
import java.util.List;

/**
 * Снимок для сохранения и сравнения позиций при поиске.
 * Списки сравниваются по картам с учётом их порядка.
 * @param columns столбцы от основания к вершине
 * @param hidden число закрытых карт каждого столбца
 * @param homes дома от вершины к основанию
 * @param stock колода, следующая карта первая
 * @param waste сброс, открытая карта первая
 */
record Position(List<List<Card>> columns, List<Integer> hidden, List<List<Card>> homes,
                List<Card> stock, List<Card> waste) {
    /**
     * Копирует содержимое стопок. Сами карты неизменяемы.
     * @param board игровое поле
     * @return снимок, независимый от последующих ходов
     */
    static Position of(Board board) {
        List<List<Card>> columns = new ArrayList<>();
        List<Integer> hidden = new ArrayList<>();
        for (Board.Column column : board.columns) {
            columns.add(List.copyOf(column.cards));
            hidden.add(column.hidden);
        }
        List<List<Card>> homes = board.homes.stream().map(List::copyOf).toList();
        return new Position(List.copyOf(columns), List.copyOf(hidden), homes,
                List.copyOf(board.stock), List.copyOf(board.waste));
    }
}
