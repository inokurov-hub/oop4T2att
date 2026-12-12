package ru.solitaire;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** Положение карт и правила изменения поля за один ход. */
final class Board {
    /** Количество игровых столбцов. */
    static final int COLUMNS = 7;

    /** Столбцы в порядке их номеров на поле. */
    final List<Column> columns = new ArrayList<>();
    /** Дома, индексированные порядком мастей. */
    final List<Deque<Card>> homes = new ArrayList<>();
    /** Колода с очередной картой в начале очереди. */
    final Deque<Card> stock = new ArrayDeque<>();
    /** Сброс с последней открытой картой в начале очереди. */
    final Deque<Card> waste = new ArrayDeque<>();

    /**
     * Раздаёт 52 карты после перемешивания.
     * @param seed зерно воспроизводимой раздачи
     */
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


    /**
     * Копирует стопки и границы открытых карт для истории ходов.
     * @param other исходная позиция
     */
    Board(Board other) {
        other.columns.forEach(column -> columns.add(new Column(column.cards, column.hidden)));
        other.homes.forEach(home -> homes.add(new ArrayDeque<>(home)));
        stock.addAll(other.stock);
        waste.addAll(other.waste);
    }

    /**
     * Открывает карту или переворачивает сброс в пустую колоду.
     * @return запись для журнала
     * @throws InvalidMoveException если обе стопки пусты
     */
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

    /**
     * Переносит открытый ряд между столбцами и при необходимости вскрывает карту.
     * @param from индекс исходного столбца от 0 до 6
     * @param row номер нижней карты ряда от вершины, начиная с 1
     * @param to индекс столбца назначения от 0 до 6
     * @return описание переноса и вскрытия
     * @throws InvalidMoveException при недопустимом переносе
     */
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

    /**
     * Переносит открытую карту сброса на столбец.
     * @param to индекс столбца назначения
     * @return запись для журнала
     * @throws InvalidMoveException если ход невозможен
     */
    String fromWaste(int to) {
        Column target = column(to);
        Card card = waste.peek();
        require(card != null && accepts(target, card), "Сброс нельзя перенести в этот столбец");
        target.cards.add(waste.pop());
        return "Сброс → столбец " + (to + 1) + ": " + card;
    }

    /**
     * Кладёт верхнюю карту источника в дом указанной масти.
     * @param from индекс столбца или -1 для сброса
     * @param suit масть дома
     * @return запись для журнала
     * @throws InvalidMoveException если источник или карта не подходят
     */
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

    /** {@return собраны ли все четыре дома} */
    boolean won() {
        return homes.stream().allMatch(home -> home.size() == 13);
    }

    /** {@return существует ли полезный перенос между столбцами, кроме перестановки целого столбца на пустое место} */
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

    /**
     * Проверяет очередность заполнения дома масти карты.
     * @param card проверяемая карта
     * @return следует ли карта за вершиной дома или начинает пустой дом
     */
    boolean acceptsHome(Card card) {
        return card.rank() == homes.get(card.suit().ordinal()).size() + 1;
    }

    /**
     * Проверяет основание переносимой стопки по вершине столбца.
     * @param target столбец назначения
     * @param card нижняя карта переносимой стопки
     * @return разрешено ли положить карту в столбец
     */
    static boolean accepts(Column target, Card card) {
        Card top = target.top();
        return top == null ? card.rank() == 13 : follows(top, card);
    }

    /**
     * Проверяет соседство карт по убыванию ранга и чередованию цвета.
     * @param lower нижняя карта
     * @param upper верхняя карта
     * @return образуют ли карты допустимую пару
     */
    private static boolean follows(Card lower, Card upper) {
        return lower.rank() == upper.rank() + 1 && lower.suit().isRed() != upper.suit().isRed();
    }

    /**
     * Открывает верхнюю карту, если все оставшиеся карты закрыты.
     * @param column исходный столбец после переноса
     * @return дополнение к журналу или пустая строка
     */
    private static String reveal(Column column) {
        if (column.hidden > 0 && column.hidden == column.cards.size()) {
            column.hidden--;
            return ". Открыта " + column.top();
        }
        return "";
    }

    /**
     * Находит столбец по внутреннему индексу.
     * @param index индекс от 0 до 6
     * @return игровой столбец
     * @throws InvalidMoveException если индекс вне диапазона
     */
    private Column column(int index) {
        require(index >= 0 && index < COLUMNS, "Столбец должен быть от 1 до 7");
        return columns.get(index);
    }

    /**
     * Проверяет условие допустимости хода.
     * @param valid результат проверки
     * @param message причина отказа
     * @throws InvalidMoveException если условие ложно
     */
    private static void require(boolean valid, String message) {
        if (!valid) throw new InvalidMoveException(message);
    }

    /** Карты столбца и граница его закрытой части. */
    static final class Column {
        /** Карты в порядке от основания к вершине. */
        final List<Card> cards;
        /** Количество закрытых карт у основания. */
        int hidden;

        /** {@return верхнюю карту либо null для пустого столбца} */
        Card top() {
            return cards.isEmpty() ? null : cards.get(cards.size() - 1);
        }

        /**
         * Создаёт столбец с собственным списком карт.
         * @param cards карты от основания к вершине
         * @param hidden число закрытых карт у основания
         */
        Column(List<Card> cards, int hidden) {
            this.cards = new ArrayList<>(cards);
            this.hidden = hidden;
        }
    }
}
