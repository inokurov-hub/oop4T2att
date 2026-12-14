package ru.solitaire;

import java.util.ArrayList;
import java.util.List;

/** Перечисляет варианты для поиска в порядке, в котором их стоит попробовать. */
final class MoveGenerator {
    /** Все операции статические. */
    private MoveGenerator() {}

    /**
     * Сначала предлагает переносы в дома и вскрытия, затем ходы из сброса.
     * Перекладывания, которые пока ничего не открывают, оставляет на конец.
     * @param board текущая позиция
     * @return варианты без перестановки целого столбца на пустое место
     */
    static List<Move> moves(Board board) {
        List<Move> moves = new ArrayList<>();
        List<Move> later = new ArrayList<>();
        Card waste = board.waste.peek();
        if (waste != null && board.acceptsHome(waste)) {
            moves.add(Move.toHome(-1, waste.suit()));
        }
        for (int from = 0; from < Board.COLUMNS; from++) {
            Card card = board.columns.get(from).top();
            if (card != null && board.acceptsHome(card)) {
                moves.add(Move.toHome(from, card.suit()));
            }
        }

        for (int from = 0; from < Board.COLUMNS; from++) {
            Board.Column source = board.columns.get(from);
            // Открытая часть столбца всегда образует правильную последовательность.
            for (int i = source.hidden; i < source.cards.size(); i++) {
                Card base = source.cards.get(i);
                int row = source.cards.size() - i;
                boolean reveals = i == source.hidden && i > 0;
                boolean opensHome = i > source.hidden && board.acceptsHome(source.cards.get(i - 1));
                for (int to = 0; to < Board.COLUMNS; to++) {
                    Board.Column target = board.columns.get(to);
                    if (from == to || !Board.accepts(target, base)) continue;
                    if (i == 0 && target.cards.isEmpty()) continue;
                    Move move = Move.transfer(from, row, to);
                    if (reveals || opensHome || i == 0) moves.add(move);
                    else later.add(move);
                }
            }
        }

        if (waste != null) {
            for (int to = 0; to < Board.COLUMNS; to++) {
                if (Board.accepts(board.columns.get(to), waste)) moves.add(Move.fromWaste(to));
            }
        }
        if (!board.stock.isEmpty() || waste != null) moves.add(Move.draw());
        moves.addAll(later);
        return moves;
    }
}
