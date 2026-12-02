package ru.solitaire;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

class SolitaireTest {
    private static final String VICTORY = """
            f64 f72 m412 m416 m512 f51 m622 d f02
            d d w4 d d d d w7 d
            d w6 d d d d d f03 f03
            d d w2 m512 m513 m275 m723 m347 m623
            f63 d d w4 d d f02 d w5
            d w4 d f04 f04 d d d d
            w2 d w7 d f04 f14 m441 d d
            f03 f23 d d w1 m331 f31 f01 f41
            f51 f11 f53 m763 m716 f71 w4 f03 f33
            m624 m716 f72 d w6 d f04 f14 f11
            f13 f31 f11 f33 f43 d f02 f22 f52
            f54 f62 f52 f64 f54 f14 f51 f11 f53
            f51 f62 f32 f34 f14 f42 f32 f43
            """;

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void dealsOneOpenCardPerColumn(int column) {
        Game game = new Game(11);
        assertEquals(column, game.hiddenCount(column));
        assertEquals(1, game.visibleCards(column).size());
        assertEquals(24, game.stockSize());
    }

    @ParameterizedTest
    @ValueSource(ints = {-5, 0, 14})
    void rejectsRanksOutsideStandardDeck(int rank) {
        assertThrows(IllegalArgumentException.class, () -> new Card(Card.Suit.HEARTS, rank));
    }

    @ParameterizedTest
    @EnumSource(Card.Suit.class)
    void onlyAceStartsEmptyHome(Card.Suit suit) {
        Board board = new Board(11);
        assertTrue(board.acceptsHome(new Card(suit, 1)));
        assertFalse(board.acceptsHome(new Card(suit, 2)));
    }

    @Test
    void seededBoardContains52DistinctCardsInStableOrder() {
        Board first = new Board(11);
        Board twin = new Board(11);
        List<Card> deck = new ArrayList<>(first.stock);
        assertIterableEquals(first.stock, twin.stock);
        for (int i = 0; i < Board.COLUMNS; i++) {
            assertEquals(first.columns.get(i).cards, twin.columns.get(i).cards);
            deck.addAll(first.columns.get(i).cards);
        }
        assertEquals(52, deck.size());
        assertEquals(52, new HashSet<>(deck).size());
    }

    @Test
    void drawCyclePreservesDeckOrder() {
        Game game = new Game(11);
        List<Card> drawn = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            game.play(Move.draw());
            drawn.add(game.wasteTop());
        }
        assertEquals(0, game.stockSize());
        game.play(Move.draw());
        assertEquals(24, game.stockSize());
        assertNull(game.wasteTop());
        for (Card expected : drawn) {
            game.play(Move.draw());
            assertEquals(expected, game.wasteTop());
        }
    }

    @Test
    void invalidMoveLeavesBoardAndRedoUntouched() {
        Game game = new Game(11);
        game.play(Move.draw());
        Card drawn = game.wasteTop();
        assertTrue(game.undo());
        var events = game.events();
        assertThrows(InvalidMoveException.class, () -> game.play(Move.transfer(1, 2, 2)));
        assertEquals(events, game.events());
        assertEquals(24, game.stockSize());
        assertTrue(game.redo());
        assertEquals(drawn, game.wasteTop());
    }

    @Test
    void newSuccessfulMoveClearsRedo() {
        Game game = new Game(11);
        game.play(Move.draw());
        game.undo();
        game.play(Move.draw());
        assertFalse(game.redo());
    }

    @Test
    void kingsAndAlternatingRunsCanMoveAndExposeHiddenCards() {
        Board board = emptyBoard();
        Card hidden = new Card(Card.Suit.HEARTS, 4);
        Card king = new Card(Card.Suit.CLUBS, 13);
        Card queen = new Card(Card.Suit.HEARTS, 12);
        var source = board.columns.get(0);
        source.cards.addAll(List.of(hidden, king, queen));
        source.hidden = 1;

        assertThrows(InvalidMoveException.class, () -> board.transfer(0, 1, 1));
        board.transfer(0, 2, 1);
        assertEquals(List.of(king, queen), board.columns.get(1).cards);
        assertEquals(List.of(hidden), source.cards);
        assertEquals(0, source.hidden);
    }

    @Test
    void sameColorAndRankGapsAreIllegal() {
        var target = new Board.Column(List.of(new Card(Card.Suit.SPADES, 13)), 0);
        assertFalse(Board.accepts(target, new Card(Card.Suit.CLUBS, 12)));
        assertFalse(Board.accepts(target, new Card(Card.Suit.HEARTS, 11)));
        assertTrue(Board.accepts(target, new Card(Card.Suit.HEARTS, 12)));
    }

    @Test
    void shiftingWholeKingColumnDoesNotCountAsProgress() {
        Board board = emptyBoard();
        board.columns.get(0).cards.add(new Card(Card.Suit.SPADES, 13));
        assertFalse(board.hasTableauTransfer());
        board.columns.get(0).cards.add(0, new Card(Card.Suit.HEARTS, 4));
        board.columns.get(0).hidden = 1;
        assertTrue(board.hasTableauTransfer());
    }

    @Test
    void autoCollectUsesRankAndSuitOrderAndRemainsUndoable() {
        Game game = new Game(11);
        assertTrue(game.autoCollect() >= 2);
        assertTrue(game.events().get(0).contains("дом 2"));
        assertTrue(game.undo());
        assertTrue(game.redo());
    }

    @Test
    void consoleRecoversFromErrorsAndPrintsJournal() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (Scanner input = new Scanner("m\nw 8\nd\nu\nr\nq\n");
             PrintStream stream = new PrintStream(output, true, java.nio.charset.StandardCharsets.UTF_8)) {
            Main.run(new Game(11), 11, input, stream);
        }
        String text = output.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text.contains("Неверное число аргументов"));
        assertTrue(text.contains("Введите число от 1 до 7"));
        assertTrue(text.contains("Отмена: Из колоды в сброс"));
        assertTrue(text.contains("Повтор: Из колоды в сброс"));
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    @ResourceLock(Resources.SYSTEM_ERR)
    void playsSeededGameFromDealToWinSilently() {
        var originalOut = System.out;
        var originalErr = System.err;
        var captured = new ByteArrayOutputStream();

        try (var stream = new PrintStream(captured)) {
            System.setOut(stream);
            System.setErr(stream);
            try {
                Game game = new Game(11);
                for (String token : VICTORY.strip().split("\\s+")) {
                    assertEquals(Status.IN_PROGRESS, game.status(), token);
                    game.play(move(token));
                }
                assertEquals(Status.WON, game.status());
                for (Card.Suit suit : Card.Suit.values()) assertEquals(13, game.homeSize(suit));
                assertTrue(game.undo());
                assertEquals(Status.IN_PROGRESS, game.status());
                assertTrue(game.redo());
                assertEquals(Status.WON, game.status());
            } finally {
                System.setOut(originalOut);
                System.setErr(originalErr);
            }
        }
        assertEquals(0, captured.size());
    }

    @Test
    void gameReportsDeadEndWhenStockHasNoUsefulCards() {
        Board board = emptyBoard();
        board.stock.clear();
        board.stock.push(new Card(Card.Suit.CLUBS, 5));
        Game game = new Game(board);

        assertEquals(Status.DEAD_END, game.status());
        game.play(Move.draw());
        game.play(Move.draw());
        assertEquals(Status.DEAD_END, game.status());
    }

    @Test
    void playableCardBuriedInWastePreventsDeadEnd() {
        Board board = emptyBoard();
        board.stock.clear();
        board.waste.push(new Card(Card.Suit.HEARTS, 1));
        board.waste.push(new Card(Card.Suit.CLUBS, 5));
        Game game = new Game(board);

        assertEquals(Status.IN_PROGRESS, game.status());
        game.play(Move.draw());
        game.play(Move.draw());
        game.play(Move.toHome(-1, Card.Suit.HEARTS));
        assertEquals(1, game.homeSize(Card.Suit.HEARTS));
    }

    @Test
    void rejectsAceSentToWrongHome() {
        Board board = emptyBoard();
        Card ace = new Card(Card.Suit.HEARTS, 1);
        board.waste.push(ace);
        Game game = new Game(board);

        assertThrows(InvalidMoveException.class, () -> game.play(Move.toHome(-1, Card.Suit.CLUBS)));
        assertEquals(ace, game.wasteTop());
        assertEquals(0, game.homeSize(Card.Suit.CLUBS));
    }

    @Test
    void rejectsClosedRowEvenWhenSelectedCardWouldFit() {
        Board board = emptyBoard();
        var column = board.columns.get(0);
        column.cards.addAll(List.of(new Card(Card.Suit.SPADES, 13), new Card(Card.Suit.HEARTS, 12)));
        column.hidden = 1;
        Game game = new Game(board);

        assertThrows(InvalidMoveException.class, () -> game.play(Move.transfer(0, 2, 1)));
        assertEquals(1, game.hiddenCount(0));
        assertTrue(game.visibleCards(1).isEmpty());
    }

    @Test
    void undoingRecycleRestoresWasteInOriginalOrder() {
        Board board = emptyBoard();
        board.stock.clear();
        Card bottom = new Card(Card.Suit.HEARTS, 1);
        Card top = new Card(Card.Suit.CLUBS, 1);
        board.waste.push(bottom);
        board.waste.push(top);
        Game game = new Game(board);

        game.play(Move.draw());
        assertEquals(2, game.stockSize());
        assertTrue(game.undo());
        assertEquals(0, game.stockSize());
        assertEquals(top, game.wasteTop());
        game.play(Move.toHome(-1, Card.Suit.CLUBS));
        assertEquals(bottom, game.wasteTop());
    }

    @Test
    void undoingTransferHidesCardThatWasExposed() {
        Board board = emptyBoard();
        var column = board.columns.get(0);
        Card hidden = new Card(Card.Suit.HEARTS, 4);
        Card king = new Card(Card.Suit.SPADES, 13);
        column.cards.addAll(List.of(hidden, king));
        column.hidden = 1;
        Game game = new Game(board);

        game.play(Move.transfer(0, 1, 1));
        assertEquals(List.of(hidden), game.visibleCards(0));
        assertTrue(game.undo());
        assertEquals(1, game.hiddenCount(0));
        assertEquals(List.of(king), game.visibleCards(0));
        assertTrue(game.visibleCards(1).isEmpty());
    }

    @Test
    void undoRevertsOnlyLastTransferFromAutoCollect() {
        Board board = emptyBoard();
        board.columns.get(0).cards.add(new Card(Card.Suit.HEARTS, 1));
        board.columns.get(1).cards.add(new Card(Card.Suit.CLUBS, 1));
        Game game = new Game(board);

        assertEquals(2, game.autoCollect());
        assertTrue(game.undo());
        assertEquals(1, game.homeSize(Card.Suit.HEARTS));
        assertEquals(0, game.homeSize(Card.Suit.CLUBS));
        assertEquals(List.of(new Card(Card.Suit.CLUBS, 1)), game.visibleCards(1));
    }

    private static Move move(String token) {
        return switch (token.charAt(0)) {
            case 'd' -> Move.draw();
            case 'm' -> Move.transfer(digit(token, 1) - 1, digit(token, 2), digit(token, 3) - 1);
            case 'f' -> Move.toHome(digit(token, 1) - 1, Card.Suit.values()[digit(token, 2) - 1]);
            case 'w' -> Move.fromWaste(digit(token, 1) - 1);
            default -> throw new AssertionError(token);
        };
    }

    private static int digit(String token, int index) {
        return Character.digit(token.charAt(index), 10);
    }

    private static Board emptyBoard() {
        Board board = new Board(11);
        for (var column : board.columns) {
            column.cards.clear();
            column.hidden = 0;
        }
        return board;
    }
}
