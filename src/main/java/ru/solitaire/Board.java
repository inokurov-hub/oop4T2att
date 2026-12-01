package ru.solitaire;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

final class Board {
    static final int COLUMNS = 7;

    final List<Column> columns = new ArrayList<>();
    final List<Deque<Card>> homes = new ArrayList<>();
    final Deque<Card> stock = new ArrayDeque<>();
    final Deque<Card> waste = new ArrayDeque<>();

    Board(long seed) {
        List<Card> deck = new ArrayList<>();
        for (Card.Suit suit : Card.Suit.values()) {
            homes.add(new ArrayDeque<>());
            for (int rank = 1; rank <= 13; rank++) {
                deck.add(new Card(suit, rank));
            }
        }
        Collections.shuffle(deck, new Random(seed));
        int next = 0;
        for (int column = 0; column < COLUMNS; column++) {
            columns.add(new Column(deck.subList(next, next + column + 1), column));
            next += column + 1;
        }
        for (Card card : deck.subList(next, deck.size())) {
            stock.push(card);
        }
    }


    Board(Board other) {
        other.columns.forEach(column -> columns.add(new Column(column.cards, column.hidden)));
        other.homes.forEach(home -> homes.add(new ArrayDeque<>(home)));
        stock.addAll(other.stock);
        waste.addAll(other.waste);
    }

    String draw() {
        if (!stock.isEmpty()) {
            Card card = stock.pop();
            waste.push(card);
            return "Из колоды в сброс: " + card;
        }
        require(!waste.isEmpty(), "Колода и сброс пусты");
        while (!waste.isEmpty()) stock.push(waste.pop());
        return "Сброс возвращён в колоду";
    }

    String transfer(int from, int row, int to) {
        Column source = column(from);
        Column target = column(to);
        require(from != to, "Укажите другой столбец");
        require(row >= 1 && row <= source.cards.size() - source.hidden, "Выберите открытый ряд");
        int start = source.cards.size() - row;
        Card base = source.cards.get(start);
        require(accepts(target, base), "Столбец не принимает " + base);
        List<Card> run = source.cards.subList(start, source.cards.size());
        for (int i = 1; i < run.size(); i++) {
            require(follows(run.get(i - 1), run.get(i)), "Выбранные карты не образуют стопку");
        }
        target.cards.addAll(run);
        run.clear();
        return "Столбец " + (from + 1) + " → столбец " + (to + 1) + ": " + base + reveal(source);
    }

    String fromWaste(int to) {
        Column target = column(to);
        Card card = waste.peek();
        require(card != null && accepts(target, card), "Сброс нельзя перенести в этот столбец");
        target.cards.add(waste.pop());
        return "Сброс → столбец " + (to + 1) + ": " + card;
    }

    String toHome(int from, Card.Suit suit) {
        Column source = from == -1 ? null : column(from);
        Card card = source == null ? waste.peek() : source.top();
        require(card != null && card.suit() == suit && acceptsHome(card), "Карта не подходит в этот дом");
        if (source == null) {
            waste.pop();
        } else {
            source.cards.remove(source.cards.size() - 1);
        }
        homes.get(suit.ordinal()).push(card);
        String label = source == null ? "Сброс" : "Столбец " + (from + 1);
        return label + " → дом " + (suit.ordinal() + 1) + ": " + card
                + (source == null ? "" : reveal(source));
    }

    boolean hasTableauTransfer() {
        for (Column source : columns) {
            for (int i = source.cards.size() - 1; i >= source.hidden; i--) {
                Card base = source.cards.get(i);
                if (i + 1 < source.cards.size() && !follows(base, source.cards.get(i + 1))) break;
                for (Column target : columns) {
                    if (target != source && !(i == 0 && target.cards.isEmpty()) && accepts(target, base)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    boolean acceptsHome(Card card) {
        return card.rank() == homes.get(card.suit().ordinal()).size() + 1;
    }

    static boolean accepts(Column target, Card card) {
        Card top = target.top();
        return top == null ? card.rank() == 13 : follows(top, card);
    }

    private static boolean follows(Card lower, Card upper) {
        return lower.rank() == upper.rank() + 1 && lower.suit().isRed() != upper.suit().isRed();
    }

    private static String reveal(Column column) {
        if (column.hidden > 0 && column.hidden == column.cards.size()) {
            column.hidden--;
            return ". Открыта " + column.top();
        }
        return "";
    }

    private Column column(int index) {
        require(index >= 0 && index < COLUMNS, "Столбец должен быть от 1 до 7");
        return columns.get(index);
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new InvalidMoveException(message);
    }

    static final class Column {
        final List<Card> cards;
        int hidden;

        Card top() {
            return cards.isEmpty() ? null : cards.get(cards.size() - 1);
        }

        Column(List<Card> cards, int hidden) {
            this.cards = new ArrayList<>(cards);
            this.hidden = hidden;
        }
    }
}
