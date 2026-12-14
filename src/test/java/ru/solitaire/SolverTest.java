package ru.solitaire;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Проверки поиска и условий его остановки. */
class SolverTest {
    /** {@return поле с четырьмя собранными домами} */
    private Board finished() {
        Board board = new Board(0);
        board.stock.clear();
        for (Board.Column column : board.columns) {
            column.cards.clear();
            column.hidden = 0;
        }
        for (Card.Suit suit : Card.Suit.values()) {
            for (int rank = 1; rank <= 13; rank++) {
                board.homes.get(suit.ordinal()).push(new Card(suit, rank));
            }
        }
        return board;
    }

    /** Победа распознаётся даже при исчерпанной глубине. */
    @Test
    void acceptsVictoryAtDepthZero() {
        Solver.Result result = Solver.solve(new Game(finished()), 0, 1);
        assertEquals(Solver.Outcome.SOLVED, result.outcome());
        assertTrue(result.moves().isEmpty());
    }

    /** Последний разрешённый ход может привести к победе. */
    @Test
    void winsOnLastAllowedMove() {
        Board board = finished();
        board.waste.push(board.homes.get(0).pop());
        Game game = new Game(board);
        assertEquals(Solver.Outcome.LIMIT, Solver.solve(game, 0, 10).outcome());
        Solver.Result result = Solver.solve(game, 1, 2);
        assertEquals(Solver.Outcome.SOLVED, result.outcome());
        assertEquals("f 0 1", result.moves().get(0).command());
    }

    /** Взятие из колоды расходует один ход. */
    @Test
    void drawCountsTowardsDepth() {
        Board board = finished();
        board.stock.push(board.homes.get(0).pop());
        Game game = new Game(board);
        assertEquals(Solver.Outcome.LIMIT, Solver.solve(game, 1, 10).outcome());
        assertEquals(Solver.Outcome.SOLVED, Solver.solve(game, 2, 10).outcome());
    }

    /** Лимит узлов не доказывает невозможность победы. */
    @Test
    void nodeLimitIsNotProofOfDefeat() {
        Solver.Result result = Solver.solve(new Game(11), 180, 1);
        assertEquals(Solver.Outcome.LIMIT, result.outcome());
        assertEquals(1, result.visited());
        assertTrue(result.moves().isEmpty());
    }

    /** Закрытый валет не позволяет отправить даму в дом. */
    @Test
    void detectsDeadEndWithBlockedQueen() {
        Board board = finished();
        Card king = board.homes.get(0).pop();
        Card queen = board.homes.get(0).pop();
        Card jack = board.homes.get(0).pop();
        board.columns.set(0, new Board.Column(List.of(king, jack, queen), 2));
        Game game = new Game(board);
        assertEquals(Status.DEAD_END, game.status());
        assertEquals(Solver.Outcome.EXHAUSTED, Solver.solve(game, 50, 100).outcome());
    }

    /** Возврат к той же колоде прекращает перебор. */
    @Test
    void stopsOnRepeatedStockCycle() {
        Board board = finished();
        board.homes.forEach(home -> home.clear());
        board.stock.push(new Card(Card.Suit.HEARTS, 5));
        Solver.Result result = Solver.solve(new Game(board), 100, 10);
        assertEquals(Solver.Outcome.EXHAUSTED, result.outcome());
        assertEquals(2, result.visited());
    }

    /** Снимок различает видимость и порядок карт. */
    @Test
    void positionKeyIncludesHiddenCardsAndStockOrder() {
        Board first = new Board(11);
        Board second = new Board(first);
        assertEquals(Position.of(first), Position.of(second));
        second.columns.get(1).hidden--;
        assertNotEquals(Position.of(first), Position.of(second));
        second.columns.get(1).hidden++;
        second.stock.addLast(second.stock.pop());
        assertNotEquals(Position.of(first), Position.of(second));
    }

    /** Поиск не изменяет историю игрока. */
    @Test
    void searchLeavesUndoAndRedoIntact() {
        Game game = new Game(11);
        game.play(Move.draw());
        game.undo();
        Position before = Position.of(game.copyBoard());
        List<String> events = game.events();
        Solver.solve(game, 180, 2000);
        assertEquals(before, Position.of(game.copyBoard()));
        assertEquals(events, game.events());
        assertTrue(game.redo());
    }

    /** При возврате из неудачных ветвей остаётся только победный путь. */
    @Test
    void backtracksAndProducesPlayableCommands() {
        Game game = new Game(2);
        Solver.Result result = Solver.solve(game, 180, 2000);
        assertEquals(Solver.Outcome.SOLVED, result.outcome());
        assertTrue(result.visited() > result.moves().size() + 1);
        result.moves().forEach(game::play);
        assertEquals(Status.WON, game.status());
        assertEquals(Status.WON, Game.replay(2, game.commands()).status());
    }

    /** Решение раздачи 11 приводит к победе через обычные ходы. */
    @Test
    void findsCompleteSolutionForSeedEleven() {
        Game game = new Game(11);
        Solver.Result result = Solver.solve(game, 180, 2000);
        assertEquals(Solver.Outcome.SOLVED, result.outcome());
        assertTrue(result.moves().size() <= 180);
        result.moves().forEach(game::play);
        assertEquals(Status.WON, game.status());
    }

    /** Недопустимые параметры поиска отклоняются. */
    @Test
    void rejectsInvalidLimits() {
        Game game = new Game(11);
        assertThrows(IllegalArgumentException.class, () -> Solver.solve(game, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> Solver.solve(game, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> Solver.solve(game, Solver.MAX_DEPTH + 1, 1));
    }

    /** Известная позиция не требует нового узла при исчерпанном бюджете. */
    @Test
    void repeatedPositionDoesNotConsumeLastNode() {
        Board board = finished();
        board.homes.forEach(home -> home.clear());
        board.stock.push(new Card(Card.Suit.HEARTS, 5));
        Solver.Result result = Solver.solve(new Game(board), 100, 2);
        assertEquals(Solver.Outcome.EXHAUSTED, result.outcome());
        assertEquals(2, result.visited());
    }

    /** На старте даже без перекладываний требуется минимум 76 ходов. */
    @Test
    void openingDealNeedsAtLeastSeventySixMoves() {
        Solver.Result result = Solver.solve(new Game(11), 75, 2000);
        assertEquals(Solver.Outcome.LIMIT, result.outcome());
        assertEquals(1, result.visited());
    }
}
