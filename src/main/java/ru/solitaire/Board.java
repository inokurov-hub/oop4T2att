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

    static final class Column {
        final List<Card> cards;
        int hidden;

        Column(List<Card> cards, int hidden) {
            this.cards = new ArrayList<>(cards);
            this.hidden = hidden;
        }
    }
}
