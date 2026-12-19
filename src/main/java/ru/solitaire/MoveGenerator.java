package ru.solitaire;

import java.util.ArrayList;
import java.util.List;

/** Подбирает варианты для одной попытки поиска. Реальные номера столбцов не меняются. */
final class MoveGenerator {
    /**
     * Несколько команд d и один перенос. Например, два взятия и w 4.
     * @param draws число взятий, включая переворот сброса
     * @param move перенос после них
     */
    record Option(int draws, Move move) {}

    /** Порядок обхода столбцов в этой попытке. */
    private final List<Integer> order = new ArrayList<>();
    /** В короткой попытке пропускаем перестановки без немедленной пользы. */
    private final boolean quick;
    /** Стоит ли сначала попробовать колоду, сохранив карты на столе. */
    private final boolean delayHome;
    /** Стоит ли в первую очередь искать в колоде опору для открытой стопки. */
    private final boolean preferSupport;

    /**
     * Чередует четыре сочетания двух приоритетов и сдвигает начальный столбец.
     * @param attempt номер попытки от нуля
     * @param quick использовать ли сокращённый перебор
     */
    MoveGenerator(int attempt, boolean quick) {
        this.quick = quick;
        delayHome = attempt % 2 == 1;
        preferSupport = attempt % 4 >= 2;
        for (int i = Board.COLUMNS - 1; i >= 0; i--) {
            order.add((i + attempt) % Board.COLUMNS);
        }
    }

    /**
     * Сначала рассматривает безопасные ходы в дома и вскрытия карт.
     * @param board текущая позиция
     * @return продолжения в порядке проверки
     */
    List<Option> moves(Board board) {
        List<Option> options = new ArrayList<>();
        List<Option> homes = new ArrayList<>();
        List<Option> later = new ArrayList<>();
        Card waste = board.waste.peek();
        for (int from = -1; from < Board.COLUMNS; from++) {
            Card card = from == -1 ? waste : board.columns.get(from).top();
            if (card == null || !board.acceptsHome(card)) continue;
            Option home = new Option(0, Move.toHome(from, card.suit()));
            if (safeHome(board, card)) return List.of(home);
            if (from >= 0) homes.add(home); // Сброс рассмотрим вместе с колодой.
        }

        addTransfers(board, options, later);
        if (!delayHome) options.addAll(homes);

        // Один круг. Уже видимую карту сброса можно сыграть без взятия.
        if (waste != null) addCard(board, waste, 0, options, later);
        int draws = 0;
        for (Card card : board.stock) addCard(board, card, ++draws, options, later);
        draws++; // Отдельная команда d переворачивает сброс.
        var bottomFirst = board.waste.descendingIterator();
        while (bottomFirst.hasNext()) {
            Card card = bottomFirst.next();
            if (!card.equals(waste)) addCard(board, card, ++draws, options, later);
        }
        if (delayHome) options.addAll(homes);
        options.addAll(later);
        return options;
    }

    /**
     * Подбирает переносы между столбцами, пробуя только одно из равнозначных пустых мест.
     * @param board текущее поле
     * @param options ходы, вскрывающие карту, освобождающие столбец или открывающие путь в дом
     * @param later остальные перестановки для заключительной попытки
     */
    private void addTransfers(Board board, List<Option> options, List<Option> later) {
        for (int from : order) {
            Board.Column source = board.columns.get(from);
            for (int i = source.hidden; i < source.cards.size(); i++) {
                boolean useful = i == source.hidden || board.acceptsHome(source.cards.get(i - 1));
                if (quick && !useful) continue;
                Card base = source.cards.get(i);
                int row = source.cards.size() - i;
                for (int to : order) {
                    Board.Column target = board.columns.get(to);
                    if (from == to || !Board.accepts(target, base)) continue;
                    if (i == 0 && target.cards.isEmpty()) continue;
                    Option transfer = new Option(0, Move.transfer(from, row, to));
                    if (useful) options.add(transfer);
                    else later.add(transfer);
                    if (target.cards.isEmpty()) break;
                }
            }
        }
    }

    /**
     * Находит все назначения карты, которая окажется на вершине сброса.
     * @param board поле до прокрутки
     * @param card рассматриваемая карта
     * @param draws число команд d до карты
     * @param options первоочередные варианты
     * @param later отложенные варианты
     */
    private void addCard(Board board, Card card, int draws, List<Option> options, List<Option> later) {
        if (board.acceptsHome(card)) {
            Option home = new Option(draws, Move.toHome(-1, card.suit()));
            if (delayHome && !safeHome(board, card)) later.add(home);
            else options.add(home);
        }
        for (int to : order) {
            Board.Column target = board.columns.get(to);
            if (!Board.accepts(target, card)) continue;
            Option transfer = new Option(draws, Move.fromWaste(to));
            if (preferSupport && !supportsRun(board, card)) later.add(transfer);
            else options.add(transfer);
            if (target.cards.isEmpty()) break;
        }
    }

    /**
     * Проверяет, можно ли сразу положить на карту открытую часть одного из столбцов.
     * @param board текущее поле
     * @param card потенциальная опора
     * @return подходит ли карта хотя бы одной стопке
     */
    private static boolean supportsRun(Board board, Card card) {
        for (Board.Column column : board.columns) {
            if (!column.cards.isEmpty() && Board.follows(card, column.cards.get(column.hidden))) return true;
        }
        return false;
    }

    /**
     * Тузов можно сразу убирать в дома. На двойку можно положить только туза.
     * Для старших карт проверяем оба дома противоположного цвета.
     * @param board текущее поле
     * @param card карта, уже подходящая в свой дом
     * @return можно ли гарантированно обойтись без этой карты на столе
     */
    private static boolean safeHome(Board board, Card card) {
        if (card.rank() <= 2) return true;
        for (Card.Suit suit : Card.Suit.values()) {
            if (suit.isRed() != card.suit().isRed()
                    && board.homes.get(suit.ordinal()).size() < card.rank() - 1) return false;
        }
        return true;
    }
}
